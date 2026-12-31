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
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.apache.commons.vfs2.FileSystemException;
import org.apache.hop.core.exception.HopException;
import org.apache.hop.core.failure.FailureClassifier;
import org.apache.hop.core.logging.ILogChannel;
import org.apache.hop.core.logging.LogLevel;
import org.apache.hop.core.logging.LoggingObjectType;
import org.apache.hop.core.logging.SimpleLoggingObject;
import org.apache.hop.core.parameters.INamedParameterDefinitions;
import org.apache.hop.core.parameters.INamedParameters;
import org.apache.hop.core.variables.IVariables;
import org.apache.hop.core.vfs.HopVfs;
import org.apache.hop.execution.ExecutionInfoLocation;
import org.apache.hop.metadata.api.IHopMetadata;
import org.apache.hop.metadata.api.IHopMetadataProvider;
import org.apache.hop.metadata.api.IHopMetadataSerializer;
import org.apache.hop.pipeline.PipelineMeta;
import org.apache.hop.pipeline.config.IPipelineEngineRunConfiguration;
import org.apache.hop.pipeline.config.PipelineRunConfiguration;
import org.apache.hop.pipeline.engine.IPipelineEngine;
import org.apache.hop.pipeline.engine.PipelineEngineFactory;
import org.apache.hop.pipeline.engines.local.LocalPipelineRunConfiguration;
import org.apache.hop.pipeline.engines.remote.RemotePipelineRunConfiguration;
import org.apache.hop.server.HopServerMeta;
import org.apache.hop.server.IRemoteCapableRunConfiguration;
import org.apache.hop.workflow.WorkflowMeta;
import org.apache.hop.workflow.config.IWorkflowEngineRunConfiguration;
import org.apache.hop.workflow.config.WorkflowRunConfiguration;
import org.apache.hop.workflow.engine.IWorkflowEngine;
import org.apache.hop.workflow.engine.WorkflowEngineFactory;
import org.apache.hop.workflow.engines.local.LocalWorkflowRunConfiguration;
import org.apache.hop.workflow.engines.remote.RemoteWorkflowRunConfiguration;
import org.apache.hop.www.RemoteHopServer;

/**
 * The tools of the {@code run} scope: start_execution runs a pipeline or workflow of the active
 * project as {@code hop run} does, in this process or on a Hop server, and stop_execution stops one
 * that the same caller started.
 *
 * <p>A flow does whatever Hop can: it writes data, and runs SQL, scripts and programs. How it went
 * is read from the execution information location its run configuration names, with the tools of
 * {@link McpExecutionTools}, so nothing is started without one. One of those is in this scope, too:
 * get_execution_rows, as it gives data.
 *
 * <p>The scope also has the tools of {@link McpCheckTools} and {@link McpDatabaseTools}, which run
 * nothing but reach the same systems.
 */
public final class McpRunTools implements AutoCloseable {
  public static final String START_EXECUTION = "start_execution";
  public static final String STOP_EXECUTION = "stop_execution";

  /** How long a call waits until the execution is recorded: its transforms can have to connect. */
  static final Duration START_WAIT = Duration.ofSeconds(15);

  /** How long its location gets to show an execution: a search engine needs a second for it. */
  static final Duration SHOW_WAIT = Duration.ofSeconds(3);

  /** How long a call waits until an execution has stopped. */
  static final Duration STOP_WAIT = Duration.ofSeconds(10);

  /** How long a call waits for the end of an execution that couldn't start, to say so. */
  private static final Duration SETTLE_WAIT = Duration.ofMillis(100);

  private static final String ID = "id";
  private static final String PATH = "path";
  private static final String RUN_CONFIGURATION = "runConfiguration";
  private static final String PARAMETERS = "parameters";
  private static final String RUNNING = "running";
  private static final String NOTHING_STARTED = "Nothing was started: ";

  private final String projectHome;
  private final Pattern excludedFiles;
  private final IVariables variables;
  private final IHopMetadataProvider metadataProvider;
  private final McpRedactor redactor;
  private final ILogChannel log;
  private final Duration startWait;
  private final McpExecutionTools executions;
  private final McpRuns runs;
  private final McpConnections connections;
  private final McpCheckTools checks;
  private final McpDatabaseTools databases;
  private final String owner;

  /**
   * @param projectHome the home folder of the active project
   * @param excludedFiles the files, relative to the project home, that can't be started; null for
   *     none
   * @param variables the variables of the active project, which every execution gets
   * @param metadataProvider the metadata of the active project
   * @param redactor what keeps secrets out
   * @param log where everything that is started or stopped is logged
   */
  public McpRunTools(
      String projectHome,
      Pattern excludedFiles,
      IVariables variables,
      IHopMetadataProvider metadataProvider,
      McpRedactor redactor,
      ILogChannel log) {
    this(
        projectHome,
        excludedFiles,
        variables,
        metadataProvider,
        redactor,
        log,
        START_WAIT,
        new McpExecutionTools(projectHome, excludedFiles, variables, metadataProvider, redactor));
  }

  /**
   * @param startWait how long a call waits until an execution is recorded, and twice as long for
   *     one on a Hop server
   * @param executions what finds the executions of a Hop server, and serves them
   */
  McpRunTools(
      String projectHome,
      Pattern excludedFiles,
      IVariables variables,
      IHopMetadataProvider metadataProvider,
      McpRedactor redactor,
      ILogChannel log,
      Duration startWait,
      McpExecutionTools executions) {
    this(
        projectHome,
        excludedFiles,
        variables,
        metadataProvider,
        redactor,
        log,
        startWait,
        executions,
        new McpRuns(log),
        new McpConnections(variables, metadataProvider, redactor, McpConnections.WAIT),
        null);
  }

  private McpRunTools(
      String projectHome,
      Pattern excludedFiles,
      IVariables variables,
      IHopMetadataProvider metadataProvider,
      McpRedactor redactor,
      ILogChannel log,
      Duration startWait,
      McpExecutionTools executions,
      McpRuns runs,
      McpConnections connections,
      String owner) {
    this.projectHome = projectHome;
    this.excludedFiles = excludedFiles;
    this.variables = variables;
    this.metadataProvider = metadataProvider;
    this.redactor = redactor;
    this.log = log;
    this.startWait = startWait;
    this.executions = executions;
    this.runs = runs;
    this.connections = connections;
    this.checks =
        new McpCheckTools(
            projectHome, excludedFiles, variables, metadataProvider, redactor, log, connections);
    this.databases = new McpDatabaseTools(variables, redactor, log, connections);
    this.owner = owner;
  }

  /**
   * The same tools for one caller over HTTP, who can only stop what it started.
   *
   * @param owner who calls, such as the subject of an access token
   */
  public McpRunTools forOwner(String owner) {
    return new McpRunTools(
        projectHome,
        excludedFiles,
        variables,
        metadataProvider,
        redactor,
        log,
        startWait,
        executions,
        runs,
        connections,
        owner);
  }

  /** Stop what every caller started, and wait a moment for it. */
  @Override
  public void close() {
    runs.close();
  }

  /** The tools. */
  public List<SyncToolSpecification> specifications(McpJsonMapper jsonMapper) {
    List<SyncToolSpecification> specifications = new ArrayList<>(runSpecifications(jsonMapper));
    specifications.addAll(checks.specifications(jsonMapper, owner));
    specifications.addAll(databases.specifications(jsonMapper, owner));
    return specifications;
  }

  private List<SyncToolSpecification> runSpecifications(McpJsonMapper jsonMapper) {
    return List.of(
        McpTools.projectSpecification(
            jsonMapper,
            START_EXECUTION,
            "Start a pipeline or workflow of the active Hop project, as it is now. It does what the"
                + " file says, such as write data, run SQL and scripts or reach other systems: only"
                + " start one the person asked for or agreed to. Returns the id of the execution"
                + " without waiting for its end; get_execution tells how it goes. 'running' is"
                + " false when it has ended already, such as when it couldn't start. Hop records it"
                + " in the execution information location its run configuration has to name. One"
                + " with the remote engine runs it on a Hop server, which is sent the metadata and"
                + " the variables of the project. You can have %d executions running at the same"
                + " time, and this server stops them when it".formatted(McpRuns.MAX_RUNNING)
                + " ends.",
            """
            {"type": "object",
             "properties": {
               "path": {"type": "string",
                 "description": "The pipeline (.hpl) or workflow (.hwf), relative to the project home, such as pipelines/load.hpl"},
               "runConfiguration": {"type": "string",
                 "description": "The pipeline run configuration for a pipeline, the workflow run configuration for a workflow. Left out, the default one of the project"},
               "parameters": {"type": "object", "additionalProperties": {"type": "string"},
                 "description": "Values for parameters the file declares; the others keep their default"}},
             "required": ["path"]}
            """,
            McpTools.RUNS_PROJECT,
            null,
            redactor,
            this::startExecution),
        McpTools.projectSpecification(
            jsonMapper,
            STOP_EXECUTION,
            "Stop an execution you started with start_execution, as the stop button of Hop GUI"
                + " does. What it did until then stays done. Returns when it has stopped, or after"
                + " %d seconds with 'running' true when it takes longer."
                    .formatted(STOP_WAIT.toSeconds()),
            """
            {"type": "object",
             "properties": {
               "id": {"type": "string", "description": "The id start_execution returned"}},
             "required": ["id"]}
            """,
            McpTools.STOPS_RUN,
            null,
            redactor,
            this::stopExecution),
        new McpExecutionTools(projectHome, excludedFiles, variables, metadataProvider, redactor)
            .rowsSpecification(jsonMapper));
  }

  Map<String, Object> startExecution(Map<String, Object> arguments) throws HopException {
    McpProposeTools.ProjectFile file =
        existingFile(
            projectHome, excludedFiles, variables, McpTools.text(arguments, PATH), NOTHING_STARTED);
    boolean pipeline = isPipeline(file.path());
    Map<String, String> parameters = parameters(arguments);
    String filename = HopVfs.getFilename(file.file());
    RunConfiguration configuration;
    McpRuns.Engine engine;
    if (pipeline) {
      configuration =
          runConfiguration(
              arguments, PipelineRunConfiguration.class, McpRunTools::describe, "pipeline");
      engine = pipelineEngine(filename, configuration, parameters);
    } else {
      configuration =
          runConfiguration(
              arguments, WorkflowRunConfiguration.class, McpRunTools::describe, "workflow");
      engine = workflowEngine(filename, configuration, parameters);
    }

    String type = pipeline ? McpProposeTools.TYPE_PIPELINE : McpProposeTools.TYPE_WORKFLOW;
    if (configuration.remote() == null) {
      try {
        // Hop runs a workflow without a word when it can't record it
        ask(
            configuration.location(),
            () -> {
              executions.requireLocation(configuration.location());
              return null;
            });
      } catch (HopException e) {
        throw new HopException(NOTHING_STARTED + e.getMessage().strip());
      }
    }
    McpRuns.Run run =
        runs.start(
            owner,
            type + " '" + file.path() + "' with run configuration '" + configuration.name() + "'",
            engine);
    // A server has to be reached first, and can be slower
    Duration wait = configuration.remote() == null ? startWait : startWait.multipliedBy(2);
    boolean recorded = run.awaitRecorded(wait);
    if (run.id() == null) {
      String whyGivenUp = engine.whyGivenUp(wait);
      run.stop();
      throw notStarted(run, type, whyGivenUp);
    }
    log.logBasic("Started " + run);
    boolean shown = recorded && isShown(configuration.location(), run);
    Map<String, Object> result = new LinkedHashMap<>();
    result.put(ID, run.id());
    result.put("location", configuration.location());
    result.put("type", type);
    result.put(PATH, file.path());
    result.put(RUN_CONFIGURATION, configuration.name());
    result.put(RUNNING, !run.awaitEnd(SETTLE_WAIT));
    if (!recorded) {
      result.put(
          "note",
          "It is still getting ready, such as connecting to a database: get_execution finds it once"
              + " that is done");
    } else if (!shown) {
      result.put(
          "note",
          "Execution information location '"
              + configuration.location()
              + "' doesn't show it. Either that takes longer, or Hop can't record it there: then"
              + " the log of this server says why, and nothing else tells how it goes");
    }
    return result;
  }

  /** Why there is no execution to follow, without what the settings say. */
  private static HopException notStarted(McpRuns.Run run, String type, String whyGivenUp) {
    Throwable failure = run.failure();
    if (failure instanceof McpRuns.NotStartedException) {
      return new HopException(NOTHING_STARTED + failure.getMessage());
    }
    if (failure != null) {
      return new HopException(
          "The "
              + type
              + " couldn't be started ["
              + FailureClassifier.classify(failure)
              + "]: the log of this server says why");
    }
    return new HopException("The " + type + " is stopped, as " + whyGivenUp);
  }

  private static String neverGotGoing(Duration waited) {
    return "it didn't get going within "
        + waited.toSeconds()
        + " seconds: the log of this server can say why";
  }

  private boolean isShown(String location, McpRuns.Run run) {
    try {
      return ask(location, () -> executions.shows(location, run.id(), SHOW_WAIT));
    } catch (HopException e) {
      // It could be read just before, and why it can't be now is logged
      return false;
    }
  }

  /** Ask a location something, but not wait for minutes for one that is on a silent server. */
  private <T> T ask(String location, Callable<T> question) throws HopException {
    FutureTask<T> answer = new FutureTask<>(question);
    Thread thread = new Thread(answer, "mcp-location");
    thread.setDaemon(true);
    thread.start();
    try {
      return answer.get(startWait.toMillis(), TimeUnit.MILLISECONDS);
    } catch (TimeoutException e) {
      throw new HopException(
          "Execution information location '"
              + location
              + "' didn't answer within "
              + startWait.toSeconds()
              + " seconds");
    } catch (ExecutionException e) {
      // It is logged: with the cause, the client would get the message twice
      throw new HopException(e.getCause().getMessage().strip());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new HopException("This server is ending");
    }
  }

  Map<String, Object> stopExecution(Map<String, Object> arguments) {
    String id = McpTools.text(arguments, ID).trim();
    McpRuns.Run run = runs.get(owner, id);
    if (run == null) {
      throw new IllegalArgumentException(
          "You have no execution running with id '"
              + id
              + "': it has ended, or you didn't start it"
              + " with "
              + START_EXECUTION);
    }
    run.stop();
    log.logBasic("Asked to stop " + run);
    boolean ended = run.awaitEnd(STOP_WAIT);
    Map<String, Object> result = new LinkedHashMap<>();
    result.put(ID, id);
    result.put(RUNNING, !ended);
    return result;
  }

  /**
   * A pipeline or workflow of the project.
   *
   * @param refusal what a message starts with when there is no such file
   */
  static McpProposeTools.ProjectFile existingFile(
      String projectHome, Pattern excludedFiles, IVariables variables, String path, String refusal)
      throws HopException {
    if (!isPipeline(path)
        && !Strings.CI.endsWith(path.trim(), McpProposeTools.WORKFLOW_EXTENSION)) {
      throw new IllegalArgumentException(
          refusal + "'" + path + "' is no pipeline (.hpl) or workflow (.hwf)");
    }
    McpProposeTools.ProjectFile file =
        McpProposeTools.projectFile(projectHome, excludedFiles, variables, path, null);
    try {
      if (!file.file().isFile()) {
        throw new IllegalArgumentException(
            refusal + "the project has no file '" + file.path() + "'");
      }
    } catch (FileSystemException e) {
      throw new HopException("Unable to read '" + file.path() + "'", e);
    }
    return file;
  }

  static boolean isPipeline(String path) {
    return Strings.CI.endsWith(path.trim(), McpProposeTools.PIPELINE_EXTENSION);
  }

  /** The values for parameters, as texts. */
  private static Map<String, String> parameters(Map<String, Object> arguments) {
    Map<String, String> parameters = new LinkedHashMap<>();
    Object given = arguments.get(PARAMETERS);
    if (given instanceof Map<?, ?> values) {
      values.forEach(
          (name, value) -> parameters.put(name.toString(), Objects.toString(value, null)));
    } else if (given != null) {
      throw new IllegalArgumentException(
          NOTHING_STARTED
              + "'"
              + PARAMETERS
              + "' has to be an object with the value of each parameter, such as {\"DAY\":"
              + " \"2026-12-31\"}");
    }
    if (McpProposeTools.holdsPlaceholder(parameters)) {
      throw new IllegalArgumentException(
          NOTHING_STARTED
              + "a parameter holds "
              + McpRedactor.REDACTED
              + ", which this server shows in place of a secret");
    }
    return parameters;
  }

  /**
   * What matters here of a pipeline or workflow run configuration.
   *
   * @param remote its settings when it uses the remote engine, or else null
   */
  private record RunConfiguration(
      String name,
      String location,
      boolean isDefault,
      boolean isLocal,
      IRemoteCapableRunConfiguration remote) {}

  private static RunConfiguration describe(PipelineRunConfiguration configuration) {
    IPipelineEngineRunConfiguration engine = configuration.getEngineRunConfiguration();
    return new RunConfiguration(
        configuration.getName(),
        configuration.getExecutionInfoLocationName(),
        configuration.isDefaultSelection(),
        engine instanceof LocalPipelineRunConfiguration,
        engine instanceof RemotePipelineRunConfiguration remote ? remote : null);
  }

  private static RunConfiguration describe(WorkflowRunConfiguration configuration) {
    IWorkflowEngineRunConfiguration engine = configuration.getEngineRunConfiguration();
    return new RunConfiguration(
        configuration.getName(),
        configuration.getExecutionInfoLocationName(),
        configuration.isDefaultSelection(),
        engine instanceof LocalWorkflowRunConfiguration,
        engine instanceof RemoteWorkflowRunConfiguration remote ? remote : null);
  }

  /** The run configuration to use, when executions with it can be started and followed. */
  private <T extends IHopMetadata> RunConfiguration runConfiguration(
      Map<String, Object> arguments,
      Class<T> metadataClass,
      Function<T, RunConfiguration> describe,
      String type)
      throws HopException {
    IHopMetadataSerializer<T> serializer = metadataProvider.getSerializer(metadataClass);
    List<String> locations =
        metadataProvider.getSerializer(ExecutionInfoLocation.class).listObjectNames();
    List<String> servers = metadataProvider.getSerializer(HopServerMeta.class).listObjectNames();
    String asked = StringUtils.trimToNull(Objects.toString(arguments.get(RUN_CONFIGURATION), null));
    List<RunConfiguration> all = serializer.loadAll().stream().map(describe).toList();
    // By its name: loadAll() leaves out what it can't load, as when the engine isn't installed
    RunConfiguration found =
        (asked == null
                ? all.stream().filter(RunConfiguration::isDefault).findFirst()
                : Optional.ofNullable(serializer.load(asked)).map(describe))
            .orElse(null);
    String problem;
    if (found != null) {
      problem = problem(found, all, locations, servers);
      if (problem == null) {
        return new RunConfiguration(
            found.name(),
            variables.resolve(found.location()),
            found.isDefault(),
            found.isLocal(),
            found.remote());
      }
      problem = type + " run configuration '" + found.name() + "' " + problem;
    } else if (asked == null) {
      problem = "'" + RUN_CONFIGURATION + "' is required, as the project has no default one";
    } else {
      problem = "the project has no " + type + " run configuration '" + asked + "'";
    }
    List<String> usable =
        all.stream()
            .filter(c -> problem(c, all, locations, servers) == null)
            .map(RunConfiguration::name)
            .sorted()
            .toList();
    throw new IllegalArgumentException(
        NOTHING_STARTED
            + problem
            + ". "
            + (usable.isEmpty()
                ? "The project has no "
                    + type
                    + " run configuration that can be used: one that uses the local or remote"
                    + " engine and names an execution information location"
                : "These can be used: " + String.join(", ", usable)));
  }

  /** What keeps an execution with this run configuration from being followed, or null. */
  private String problem(
      RunConfiguration configuration,
      List<RunConfiguration> all,
      List<String> locations,
      List<String> servers) {
    IRemoteCapableRunConfiguration remote = configuration.remote();
    if (!configuration.isLocal() && remote == null) {
      return "doesn't use the local or remote engine of Hop";
    }
    String location = variables.resolve(configuration.location());
    if (StringUtils.isBlank(location)) {
      return "names no execution information location, so nothing would tell how it went";
    }
    if (!locations.contains(location)) {
      return "names an execution information location that doesn't exist, '" + location + "'";
    }
    if (remote == null) {
      return null;
    }
    String server = variables.resolve(remote.getHopServerName());
    if (StringUtils.isBlank(server)) {
      return "names no Hop server";
    }
    if (!servers.contains(server)) {
      return "names a Hop server that doesn't exist, '" + server + "'";
    }
    String there = variables.resolve(remote.getRunConfigurationName());
    if (StringUtils.isBlank(there)) {
      return "names no run configuration to use on the server";
    }
    // One that only the server knows is left to the server
    boolean recordsNothing =
        all.stream()
            .anyMatch(
                c ->
                    there.equals(c.name()) && StringUtils.isBlank(variables.resolve(c.location())));
    return recordsNothing
        ? "uses '"
            + there
            + "' on the server, which names no execution information location, so nothing would"
            + " tell how it went"
        : null;
  }

  private McpRuns.Engine pipelineEngine(
      String filename, RunConfiguration configuration, Map<String, String> parameters)
      throws HopException {
    PipelineMeta meta = new PipelineMeta(filename, metadataProvider, variables);
    refuseUndeclared(meta, parameters);
    IPipelineEngine<PipelineMeta> pipeline =
        PipelineEngineFactory.createPipelineEngine(
            variables, configuration.name(), metadataProvider, meta);
    pipeline.setLogLevel(LogLevel.BASIC);
    give(pipeline, parameters);
    pipeline.activateParameters(pipeline);
    return configuration.remote() == null
        ? new PipelineRun(pipeline)
        : remoteRun(new McpRemoteRun.PipelineFlow(pipeline), pipeline, configuration, filename);
  }

  private McpRuns.Engine workflowEngine(
      String filename, RunConfiguration configuration, Map<String, String> parameters)
      throws HopException {
    WorkflowMeta meta = new WorkflowMeta(variables, filename, metadataProvider);
    refuseUndeclared(meta, parameters);
    SimpleLoggingObject parent =
        new SimpleLoggingObject(START_EXECUTION, LoggingObjectType.GENERAL, null);
    parent.setLogLevel(LogLevel.BASIC);
    IWorkflowEngine<WorkflowMeta> workflow =
        WorkflowEngineFactory.createWorkflowEngine(
            variables, configuration.name(), metadataProvider, meta, parent);
    workflow.getWorkflowMeta().setInternalHopVariables(workflow);
    workflow.copyParametersFromDefinitions(meta);
    give(workflow, parameters);
    workflow.activateParameters(workflow);
    return configuration.remote() == null
        ? new WorkflowRun(workflow)
        : remoteRun(new McpRemoteRun.WorkflowFlow(workflow), workflow, configuration, filename);
  }

  private McpRuns.Engine remoteRun(
      McpRemoteRun.Flow flow, IVariables engine, RunConfiguration configuration, String filename)
      throws HopException {
    HopServerMeta server =
        metadataProvider
            .getSerializer(HopServerMeta.class)
            .load(variables.resolve(configuration.remote().getHopServerName()));
    return new McpRemoteRun(
        flow,
        new RemoteHopServer(server),
        engine,
        executions,
        configuration.location(),
        filename,
        log);
  }

  private static void refuseUndeclared(
      INamedParameterDefinitions definitions, Map<String, String> parameters) {
    List<String> declared = Arrays.stream(definitions.listParameters()).sorted().toList();
    for (String name : parameters.keySet()) {
      if (!declared.contains(name)) {
        throw new IllegalArgumentException(
            NOTHING_STARTED
                + "the file declares no parameter '"
                + name
                + "'"
                + (declared.isEmpty() ? "" : ", only: " + String.join(", ", declared)));
      }
    }
  }

  private static void give(INamedParameters parameters, Map<String, String> values)
      throws HopException {
    for (Map.Entry<String, String> value : values.entrySet()) {
      parameters.setParameterValue(value.getKey(), value.getValue());
    }
  }

  private static final class PipelineRun implements McpRuns.Engine {
    private final IPipelineEngine<PipelineMeta> pipeline;
    private final String idBefore;
    private volatile boolean recorded;

    PipelineRun(IPipelineEngine<PipelineMeta> pipeline) {
      this.pipeline = pipeline;
      this.idBefore = pipeline.getLogChannelId();
    }

    @Override
    public String id() {
      String id = pipeline.getLogChannelId();
      return Objects.equals(id, idBefore) ? null : id;
    }

    @Override
    public void run() throws HopException {
      try {
        pipeline.prepareExecution();
      } finally {
        // Also one that can't be prepared
        recorded = true;
      }
      pipeline.startThreads();
      pipeline.waitUntilFinished();
    }

    @Override
    public boolean isRecorded() {
      return recorded;
    }

    @Override
    public String whyGivenUp(Duration waited) {
      return neverGotGoing(waited);
    }

    @Override
    public void stop() {
      pipeline.stopAll();
    }
  }

  private static final class WorkflowRun implements McpRuns.Engine {
    private final IWorkflowEngine<WorkflowMeta> workflow;
    private final String idBefore;

    WorkflowRun(IWorkflowEngine<WorkflowMeta> workflow) {
      this.workflow = workflow;
      this.idBefore = workflow.getLogChannelId();
    }

    @Override
    public String id() {
      String id = workflow.getLogChannelId();
      return Objects.equals(id, idBefore) ? null : id;
    }

    @Override
    public void run() {
      workflow.startExecution();
    }

    @Override
    public boolean isRecorded() {
      // Active once the listeners that record it are done
      return workflow.isActive() || workflow.isFinished();
    }

    @Override
    public String whyGivenUp(Duration waited) {
      return neverGotGoing(waited);
    }

    @Override
    public void stop() {
      workflow.stopExecution();
    }
  }
}
