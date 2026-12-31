/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.apache.hop.mcp.serve;

import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.hop.core.ICheckResult;
import org.apache.hop.core.ICheckResultSource;
import org.apache.hop.core.IProgressMonitor;
import org.apache.hop.core.database.Database;
import org.apache.hop.core.database.DatabaseMeta;
import org.apache.hop.core.encryption.Encr;
import org.apache.hop.core.exception.HopException;
import org.apache.hop.core.failure.FailureCategory;
import org.apache.hop.core.failure.FailureClassifier;
import org.apache.hop.core.logging.ILogChannel;
import org.apache.hop.core.logging.LoggingObjectType;
import org.apache.hop.core.logging.SimpleLoggingObject;
import org.apache.hop.core.parameters.INamedParameterDefinitions;
import org.apache.hop.core.parameters.NamedParameters;
import org.apache.hop.core.variables.IVariables;
import org.apache.hop.core.variables.Variables;
import org.apache.hop.core.vfs.HopVfs;
import org.apache.hop.execution.ExecutionInfoLocation;
import org.apache.hop.execution.IExecutionInfoLocation;
import org.apache.hop.metadata.api.IHopMetadata;
import org.apache.hop.metadata.api.IHopMetadataProvider;
import org.apache.hop.pipeline.PipelineMeta;
import org.apache.hop.pipeline.transform.TransformMeta;
import org.apache.hop.server.HopServerMeta;
import org.apache.hop.workflow.WorkflowMeta;
import org.apache.hop.workflow.action.ActionMeta;
import org.apache.hop.workflow.action.IAction;
import org.apache.hop.www.RemoteHopServer;

/**
 * The tools of the {@code run} scope that try something out: verify_file runs the checks behind the
 * Verify button of Hop GUI, and test_connection tries a connection of the project.
 *
 * <p>Both reach other systems, and a transform or action can run code that it holds to check it,
 * such as a script. So they work on what is in the project, and not on a proposal. What they answer
 * with quotes settings, such as the name of a table or a server.
 *
 * <p>What they call can hang, as on a server that doesn't answer. It gets a thread of its own, and
 * the call doesn't wait for it for long.
 */
final class McpCheckTools {
  static final String VERIFY_FILE = "verify_file";
  static final String TEST_CONNECTION = "test_connection";

  /** How long a call waits. Hop gives a database 30 seconds to connect. */
  static final Duration WAIT = Duration.ofSeconds(45);

  /** The most that are checked at the same time, together with what hangs. */
  static final int MAX_AT_ONCE = 4;

  static final int MAX_FINDINGS = 200;
  private static final int MAX_MESSAGE_CHARACTERS = 2_000;

  private static final String PATH = "path";
  private static final String TYPE = "type";
  private static final String NAME = "name";
  private static final String CATEGORY = "category";
  private static final String MESSAGE = "message";
  private static final String NOTE = "note";
  private static final String OK = "ok";

  private static final String DATABASE = "rdbms";
  private static final String SERVER = "server";
  private static final String LOCATION = "execution-info-location";

  /** How the client for a Hop server says that the server refuses the user name or password. */
  private static final Pattern LOGIN_REFUSED = Pattern.compile("HTTP Status 40[13]\\b");

  private final String projectHome;
  private final Pattern excludedFiles;
  private final IVariables variables;
  private final IHopMetadataProvider metadataProvider;
  private final McpRedactor redactor;
  private final ILogChannel log;
  private final Duration wait;
  private final Semaphore atOnce = new Semaphore(MAX_AT_ONCE);

  /**
   * @param projectHome the home folder of the active project
   * @param excludedFiles the files, relative to the project home, that can't be verified; null for
   *     none
   * @param variables the variables of the active project
   * @param metadataProvider the metadata of the active project, with its connections
   * @param redactor what keeps secrets out
   * @param log where everything that is verified or tested is logged
   * @param wait how long a call waits
   */
  McpCheckTools(
      String projectHome,
      Pattern excludedFiles,
      IVariables variables,
      IHopMetadataProvider metadataProvider,
      McpRedactor redactor,
      ILogChannel log,
      Duration wait) {
    this.projectHome = projectHome;
    this.excludedFiles = excludedFiles;
    this.variables = variables;
    this.metadataProvider = metadataProvider;
    this.redactor = redactor;
    this.log = log;
    this.wait = wait;
  }

  /**
   * The tools.
   *
   * @param owner who calls, for the log, or null for the one client over STDIO
   */
  List<SyncToolSpecification> specifications(McpJsonMapper jsonMapper, String owner) {
    return List.of(
        McpTools.projectSpecification(
            jsonMapper,
            VERIFY_FILE,
            "Verify a pipeline or workflow of the active Hop project, as the Verify button of Hop"
                + " GUI does. Each transform and action checks its settings. For that it can"
                + " connect to databases and other systems, such as to see whether a table has the"
                + " fields it writes, and run code it holds, such as a script. It doesn't run the"
                + " pipeline or workflow. validate_file looks at the file alone and reaches"
                + " nothing: use that first. Returns the number of errors and warnings, and each"
                + " finding with its severity, the transform or action it is about (part) and a"
                + " message. 'complete' is false when it took more than "
                + wait.toSeconds()
                + " seconds: a note says what it was busy with then.",
            """
            {"type": "object",
             "properties": {
               "path": {"type": "string",
                 "description": "The pipeline (.hpl) or workflow (.hwf), relative to the project home, such as pipelines/load.hpl"}},
             "required": ["path"]}
            """,
            McpTools.CHECKS_PROJECT,
            null,
            redactor,
            arguments -> verifyFile(arguments, owner)),
        McpTools.projectSpecification(
            jsonMapper,
            TEST_CONNECTION,
            "Test a connection of the active Hop project as it is saved: connect to a database"
                + " (type rdbms), ask a Hop server for its status (server) or read an execution"
                + " information location (execution-info-location). It changes nothing. Returns"
                + " 'ok', and for a database its product. When it isn't ok, the category says what"
                + " kind of problem it is, such as CONNECTIVITY or AUTHENTICATION, and the message"
                + " what the other side or the driver answered. A changed connection has to be"
                + " applied before it can be tested.",
            """
            {"type": "object",
             "properties": {
               "type": {"type": "string", "enum": ["rdbms", "server", "execution-info-location"],
                 "description": "The metadata type of the connection, rdbms when left out"},
               "name": {"type": "string", "description": "The name of the connection"}},
             "required": ["name"]}
            """,
            McpTools.REACHES_OUT,
            null,
            redactor,
            arguments -> testConnection(arguments, owner)));
  }

  /** A pipeline or workflow that can be verified, with the variables it has then. */
  private record Checked(List<String> parts, IVariables variables, Check check, Runnable cancel) {
    /** Hop's own checks, which add what they find to the remarks. */
    interface Check {
      void run(List<ICheckResult> remarks, IProgressMonitor monitor);
    }
  }

  Map<String, Object> verifyFile(Map<String, Object> arguments, String owner) throws HopException {
    McpProposeTools.ProjectFile file =
        McpRunTools.existingFile(
            projectHome, excludedFiles, variables, McpTools.text(arguments, PATH), "");
    Checked checked = checked(file);
    log.logBasic("Verifying '" + file.path() + "'" + by(owner));

    List<ICheckResult> remarks = Collections.synchronizedList(new ArrayList<>());
    Progress progress = new Progress();
    String note = null;
    try {
      call(
          () -> {
            checked.check().run(remarks, progress);
            return null;
          });
    } catch (TimeoutException e) {
      progress.canceled = true;
      checked.cancel().run();
      int done = progress.done;
      note =
          (done < checked.parts().size()
                  ? "The check of " + checked.parts().get(done)
                  : "The last of the checks")
              + " didn't end within "
              + wait.toSeconds()
              + " seconds: what comes after it isn't checked";
    } catch (ExecutionException e) {
      note = "The checks stopped halfway: " + reason(e.getCause());
      log.logError("Unable to verify '" + file.path() + "'", e.getCause());
    }
    List<ICheckResult> found;
    synchronized (remarks) {
      found = List.copyOf(remarks);
    }
    // The default value of a parameter can be a secret as well
    return result(file.path(), found, note, redactor.secretValues(checked.variables()));
  }

  private Checked checked(McpProposeTools.ProjectFile file) throws HopException {
    String filename = HopVfs.getFilename(file.file());
    IVariables own = new Variables();
    own.initializeFrom(variables);
    if (McpRunTools.isPipeline(file.path())) {
      PipelineMeta meta = new PipelineMeta(filename, metadataProvider, own);
      meta.setInternalHopVariables(own);
      giveDefaults(meta, own);
      return new Checked(
          meta.getTransforms().stream().map(McpCheckTools::part).toList(),
          own,
          (remarks, monitor) ->
              meta.checkTransforms(remarks, false, monitor, own, metadataProvider),
          () -> cancelQueries(meta));
    }
    WorkflowMeta meta = new WorkflowMeta(own, filename, metadataProvider);
    meta.setInternalHopVariables(own);
    giveDefaults(meta, own);
    return new Checked(
        meta.getActions().stream().map(McpCheckTools::partOf).toList(),
        own,
        (remarks, monitor) -> meta.checkActions(remarks, false, monitor, own, metadataProvider),
        () -> {});
  }

  /** The parameters have their defaults, as when it is run without other values. */
  private static void giveDefaults(INamedParameterDefinitions definitions, IVariables variables) {
    NamedParameters parameters = new NamedParameters();
    parameters.copyParametersFromDefinitions(definitions);
    parameters.activateParameters(variables);
  }

  /** What Hop GUI does when someone cancels the checks. */
  private void cancelQueries(PipelineMeta meta) {
    try {
      meta.cancelQueries();
    } catch (Exception e) {
      log.logError("Unable to cancel the queries of pipeline '" + meta.getName() + "'", e);
    }
  }

  private Map<String, Object> result(
      String path, List<ICheckResult> remarks, String note, Set<String> secrets) {
    List<Map<String, Object>> findings = new ArrayList<>();
    int errors = 0;
    int warnings = 0;
    for (ICheckResult remark : remarks) {
      boolean error = remark.getType() == ICheckResult.TYPE_RESULT_ERROR;
      if (!error && remark.getType() != ICheckResult.TYPE_RESULT_WARNING) {
        continue;
      }
      if (error) {
        errors++;
      } else {
        warnings++;
      }
      if (findings.size() < MAX_FINDINGS) {
        Map<String, Object> finding = new LinkedHashMap<>();
        finding.put("severity", error ? "error" : "warning");
        String part = part(remark.getSourceInfo());
        if (part != null) {
          finding.put("part", redactor.redactXml(part));
        }
        finding.put(MESSAGE, served(remark.getText(), secrets));
        findings.add(finding);
      }
    }
    Map<String, Object> result = new LinkedHashMap<>();
    result.put(PATH, path);
    result.put("complete", note == null);
    result.put("errors", errors);
    result.put("warnings", warnings);
    result.put("findings", findings);
    if (errors + warnings > findings.size()) {
      result.put("more", true);
    }
    if (note != null) {
      result.put(NOTE, served(note, secrets));
    }
    return result;
  }

  /** What a finding is about, as validate_file names it, or null for the file as a whole. */
  private static String part(ICheckResultSource source) {
    if (source instanceof TransformMeta transform) {
      return "transform '" + transform.getName() + "' (" + transform.getTransformPluginId() + ")";
    }
    if (source instanceof IAction action) {
      return "action '" + action.getName() + "' (" + action.getPluginId() + ")";
    }
    return source == null ? null : source.getName();
  }

  private static String partOf(ActionMeta action) {
    // Without one when its plugin is missing
    return action.getAction() == null
        ? "action '" + action.getName() + "'"
        : part(action.getAction());
  }

  /** What a test does. It returns what there is to say about a connection that is fine. */
  private interface Test {
    Map<String, Object> run() throws Exception;
  }

  Map<String, Object> testConnection(Map<String, Object> arguments, String owner)
      throws HopException {
    String type =
        StringUtils.defaultIfBlank(Objects.toString(arguments.get(TYPE), null), DATABASE).trim();
    String name = McpTools.text(arguments, NAME).trim();
    Set<String> secrets = redactor.secretValues(variables);
    Test test;
    switch (type) {
      case DATABASE -> {
        DatabaseMeta database = connection(DatabaseMeta.class, type, name);
        addSecret(secrets, database.getPassword());
        test = () -> testDatabase(database);
      }
      case SERVER -> {
        HopServerMeta server = connection(HopServerMeta.class, type, name);
        addSecret(secrets, server.getPassword());
        test = () -> testServer(server);
      }
      case LOCATION -> {
        ExecutionInfoLocation location = connection(ExecutionInfoLocation.class, type, name);
        test = () -> testLocation(location);
      }
      default ->
          throw new IllegalArgumentException(
              "'type' has to be one of: " + String.join(", ", DATABASE, SERVER, LOCATION));
    }
    log.logBasic("Testing " + type + " '" + name + "'" + by(owner));

    Map<String, Object> result = new LinkedHashMap<>();
    result.put(TYPE, type);
    result.put(NAME, name);
    try {
      Map<String, Object> details = call(test::run);
      result.put(OK, true);
      result.putAll(details);
    } catch (TimeoutException e) {
      result.put(OK, false);
      result.put(CATEGORY, FailureCategory.CONNECTIVITY.name());
      result.put(MESSAGE, "It didn't answer within " + wait.toSeconds() + " seconds");
    } catch (ExecutionException e) {
      Throwable failure = e.getCause();
      result.put(OK, false);
      result.put(CATEGORY, category(failure).name());
      result.put(MESSAGE, served(reason(failure), secrets));
      log.logError("Tested " + type + " '" + name + "'" + by(owner), failure);
    }
    return result;
  }

  private <T extends IHopMetadata> T connection(Class<T> metadataClass, String type, String name)
      throws HopException {
    List<String> names = metadataProvider.getSerializer(metadataClass).listObjectNames();
    if (!names.contains(name)) {
      throw new IllegalArgumentException(
          "The project has no "
              + type
              + " '"
              + name
              + "'"
              + (names.isEmpty()
                  ? ""
                  : ", only: " + String.join(", ", names.stream().sorted().toList())));
    }
    return metadataProvider.getSerializer(metadataClass).load(name);
  }

  /** The password of a connection isn't in a variable when it is saved with the connection. */
  private void addSecret(Set<String> secrets, String password) {
    String value = Encr.decryptPasswordOptionallyEncrypted(variables.resolve(password));
    if (StringUtils.isNotBlank(value)) {
      secrets.add(value);
    }
  }

  private Map<String, Object> testDatabase(DatabaseMeta meta) throws Exception {
    SimpleLoggingObject parent =
        new SimpleLoggingObject(TEST_CONNECTION, LoggingObjectType.GENERAL, null);
    try (Database database = new Database(parent, variables, meta)) {
      database.connect();
      DatabaseMetaData product = database.getConnection().getMetaData();
      return Map.of(
          "product", product.getDatabaseProductName() + " " + product.getDatabaseProductVersion());
    }
  }

  private Map<String, Object> testServer(HopServerMeta server) throws Exception {
    new RemoteHopServer(server).requestServerStatus(variables);
    return Map.of();
  }

  /** On a copy: a metadata provider in memory gives every call the same location. */
  private Map<String, Object> testLocation(ExecutionInfoLocation meta) throws Exception {
    IExecutionInfoLocation location = meta.getExecutionInfoLocation().clone();
    try {
      location.initialize(variables, metadataProvider);
      location.getExecutionIds(false, 1);
    } finally {
      location.close();
    }
    return Map.of();
  }

  /** Call something in a thread of its own. When it takes too long, it is asked to give up. */
  private <T> T call(Callable<T> call) throws HopException, TimeoutException, ExecutionException {
    if (!atOnce.tryAcquire()) {
      throw new IllegalArgumentException(
          "Nothing was checked: this server is busy with "
              + MAX_AT_ONCE
              + " other checks, the most it can do at the same time. Try again later");
    }
    FutureTask<T> task = new FutureTask<>(call);
    Thread thread =
        new Thread(
            () -> {
              try {
                task.run();
              } finally {
                atOnce.release();
              }
            },
            "mcp-check");
    thread.setDaemon(true);
    thread.start();
    try {
      return task.get(wait.toNanos(), TimeUnit.NANOSECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      task.cancel(true);
      throw new HopException("The check was interrupted: this server is ending", e);
    } catch (TimeoutException e) {
      thread.interrupt();
      throw e;
    }
  }

  private static FailureCategory category(Throwable failure) {
    return LOGIN_REFUSED.matcher(ExceptionUtils.getStackTrace(failure)).find()
        ? FailureCategory.AUTHENTICATION
        : FailureClassifier.classify(failure);
  }

  /**
   * What went wrong, without the exceptions around it: what the database answered, and what is
   * below that, or else what everything started with.
   */
  private static String reason(Throwable failure) {
    Throwable root = Objects.requireNonNullElse(ExceptionUtils.getRootCause(failure), failure);
    int sql = ExceptionUtils.indexOfType(failure, SQLException.class);
    Throwable answer = sql < 0 ? root : ExceptionUtils.getThrowables(failure)[sql];
    String message = message(answer);
    return answer == root
        ? message
        : message + " " + root.getClass().getSimpleName() + ": " + message(root);
  }

  private static String message(Throwable failure) {
    String message =
        failure instanceof HopException hop ? hop.getSuperMessage() : failure.getMessage();
    return StringUtils.isBlank(message) ? failure.getClass().getSimpleName() : message.trim();
  }

  private String served(String text, Set<String> secrets) {
    return StringUtils.abbreviate(
        redactor.redactLog(StringUtils.defaultString(text).trim(), secrets),
        MAX_MESSAGE_CHARACTERS);
  }

  private static String by(String owner) {
    return owner == null ? "" : " for " + owner;
  }

  /** How far Hop's checks are: they tell after each transform or action. */
  private static final class Progress implements IProgressMonitor {
    private volatile int done;
    private volatile boolean canceled;

    @Override
    public void beginTask(String message, int nrWorks) {
      done = 0;
    }

    @Override
    @SuppressWarnings("java:S3078") // only the thread that checks counts
    public void worked(int work) {
      done++;
    }

    @Override
    public boolean isCanceled() {
      return canceled;
    }

    @Override
    public void subTask(String message) {
      // In the language of the server, so it isn't told
    }

    @Override
    public void done() {
      // Nothing to do
    }

    @Override
    public void setTaskName(String taskName) {
      // Nothing to do
    }
  }
}
