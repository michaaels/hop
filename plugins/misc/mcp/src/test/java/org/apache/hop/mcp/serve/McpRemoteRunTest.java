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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.apache.hop.core.annotations.Transform;
import org.apache.hop.core.encryption.Encr;
import org.apache.hop.core.exception.HopException;
import org.apache.hop.core.logging.LogChannel;
import org.apache.hop.core.logging.LogLevel;
import org.apache.hop.core.plugins.TransformPluginType;
import org.apache.hop.core.variables.IVariables;
import org.apache.hop.core.variables.Variables;
import org.apache.hop.execution.ExecutionInfoLocation;
import org.apache.hop.execution.IExecutionInfoLocation;
import org.apache.hop.execution.caching.CachingFileExecutionInfoLocation;
import org.apache.hop.execution.local.FileExecutionInfoLocation;
import org.apache.hop.execution.remote.RemoteExecutionInfoLocation;
import org.apache.hop.mcp.config.McpConfiguration;
import org.apache.hop.mcp.harvest.McpHarvester;
import org.apache.hop.mcp.serve.McpRunToolsTest.EndlessAction;
import org.apache.hop.mcp.serve.McpRunToolsTest.EndlessMeta;
import org.apache.hop.mcp.serve.McpRunToolsTest.Says;
import org.apache.hop.mcp.serve.McpRunToolsTest.SaysMeta;
import org.apache.hop.metadata.api.IHopMetadataProvider;
import org.apache.hop.metadata.serializer.json.JsonMetadataProvider;
import org.apache.hop.pipeline.Pipeline;
import org.apache.hop.pipeline.PipelineMeta;
import org.apache.hop.pipeline.config.PipelineRunConfiguration;
import org.apache.hop.pipeline.engine.IPipelineEngine;
import org.apache.hop.pipeline.engine.PipelineEngineFactory;
import org.apache.hop.pipeline.engines.local.LocalPipelineRunConfiguration;
import org.apache.hop.pipeline.engines.remote.RemotePipelineRunConfiguration;
import org.apache.hop.pipeline.transform.BaseTransform;
import org.apache.hop.pipeline.transform.BaseTransformData;
import org.apache.hop.pipeline.transform.BaseTransformMeta;
import org.apache.hop.pipeline.transform.ITransformMeta;
import org.apache.hop.pipeline.transform.TransformMeta;
import org.apache.hop.server.HopServerMeta;
import org.apache.hop.workflow.WorkflowHopMeta;
import org.apache.hop.workflow.WorkflowMeta;
import org.apache.hop.workflow.action.ActionMeta;
import org.apache.hop.workflow.actions.start.ActionStart;
import org.apache.hop.workflow.config.WorkflowRunConfiguration;
import org.apache.hop.workflow.engines.local.LocalWorkflowRunConfiguration;
import org.apache.hop.workflow.engines.remote.RemoteWorkflowRunConfiguration;
import org.apache.hop.www.HopServerConfig;
import org.apache.hop.www.HopServerObjectEntry;
import org.apache.hop.www.PipelineMap;
import org.apache.hop.www.RemoteHopServer;
import org.apache.hop.www.WebServer;
import org.apache.hop.www.WorkflowMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

/** Runs pipelines and workflows of a project on a Hop server, which runs next to the tests. */
@Timeout(value = 60, unit = TimeUnit.SECONDS)
class McpRemoteRunTest {
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String HOST_NAME = "localhost";
  private static final Pattern EXCLUDED = Pattern.compile("archive/.*");

  @TempDir Path tempDir;

  private Path home;
  private IVariables variables;
  private IHopMetadataProvider metadataProvider;
  private PipelineMap pipelineMap;
  private WorkflowMap workflowMap;
  private WebServer webServer;
  private int port;
  private McpExecutionTools executions;
  private McpRunTools tools;

  /** Can't get ready, as one that has no database to connect to. */
  @Transform(id = "McpTestUnready", name = "MCP test unready")
  public static class UnreadyMeta extends BaseTransformMeta<Unready, UnreadyData> {}

  public static class UnreadyData extends BaseTransformData {}

  public static class Unready extends BaseTransform<UnreadyMeta, UnreadyData> {
    public Unready(
        TransformMeta transformMeta,
        UnreadyMeta meta,
        UnreadyData data,
        int copyNr,
        PipelineMeta pipelineMeta,
        Pipeline pipeline) {
      super(transformMeta, meta, data, copyNr, pipelineMeta, pipeline);
    }

    @Override
    public boolean init() {
      logError("No database");
      return false;
    }
  }

  @BeforeAll
  static void beforeAll() throws HopException {
    McpRunToolsTest.beforeAll();
    TransformPluginType.getInstance().registerClassPathPlugin(UnreadyMeta.class);
  }

  @BeforeEach
  void setUp() throws Exception {
    home = Files.createDirectories(tempDir.resolve("project"));
    variables = new Variables();
    variables.setVariable(McpHarvester.VARIABLE_PROJECT_HOME, home.toString());
    variables.setVariable("REGION", "north");
    try (ServerSocket socket = new ServerSocket(0)) {
      port = socket.getLocalPort();
    }
    metadataProvider =
        new JsonMetadataProvider(Encr.getEncoder(), home.resolve("metadata").toString(), variables);
    server("mini", port, "cluster");
    location(metadataProvider, "audit", audit("on-mini"));
    location(metadataProvider, "audit-of-mini", auditOf("mini"));
    location(metadataProvider, "elsewhere", audit("elsewhere"));
    local("recorded", "audit");
    remote("on-mini", "audit-of-mini", "mini", "recorded");

    startServer();

    pipeline("says.hpl", "McpTestSays", new SaysMeta());
    pipeline("endless.hpl", "McpTestEndless", new EndlessMeta());
    pipeline("unready.hpl", "McpTestUnready", new UnreadyMeta());
    workflow("endless.hwf");
    Says.SAID.clear();
    tools = tools(McpRunTools.START_WAIT);
  }

  @AfterEach
  void tearDown() {
    tools.close();
    webServer.stop();
  }

  /** The settings of the server are its own: it knows the location by itself. */
  private void startServer() throws Exception {
    IHopMetadataProvider own =
        new JsonMetadataProvider(
            Encr.getEncoder(), tempDir.resolve("server-metadata").toString(), variables);
    location(own, "audit", audit("on-mini"));
    HopServerConfig serverConfig =
        new HopServerConfig(new HopServerMeta("mini", HOST_NAME, "0", "cluster", "secret"));
    serverConfig.getMetadataProvider().getProviders().add(own);
    pipelineMap = new PipelineMap();
    pipelineMap.setHopServerConfig(serverConfig);
    workflowMap = new WorkflowMap();
    workflowMap.setHopServerConfig(serverConfig);
    listen();
  }

  private void listen() throws Exception {
    webServer = new WebServer(new LogChannel("mini"), pipelineMap, workflowMap, HOST_NAME, port);
    webServer.start();
  }

  private McpRunTools tools(Duration startWait) {
    return tools(startWait, McpServerWait.ANSWER_WAIT);
  }

  private McpRunTools tools(Duration startWait, Duration answerWait) {
    McpRedactor redactor = new McpRedactor(McpConfiguration.DEFAULT_REDACT_PATTERNS);
    executions =
        new McpExecutionTools(
            home.toString(),
            EXCLUDED,
            variables,
            metadataProvider,
            redactor,
            new McpServerWait(variables, answerWait));
    return new McpRunTools(
        home.toString(),
        EXCLUDED,
        variables,
        metadataProvider,
        redactor,
        LogChannel.GENERAL,
        startWait,
        executions);
  }

  private void server(String name, int port, String user) throws HopException {
    metadataProvider
        .getSerializer(HopServerMeta.class)
        .save(new HopServerMeta(name, HOST_NAME, Integer.toString(port), user, "secret"));
  }

  private IExecutionInfoLocation audit(String folder) {
    CachingFileExecutionInfoLocation location = new CachingFileExecutionInfoLocation();
    location.setRootFolder(tempDir.resolve(folder).toString());
    location.setPersistenceDelay("200");
    return location;
  }

  /** What a Hop server recorded, by asking that. */
  private static IExecutionInfoLocation auditOf(String server) {
    RemoteExecutionInfoLocation location = new RemoteExecutionInfoLocation();
    location.setServerName(server);
    location.setLocationName("audit");
    return location;
  }

  private static void location(
      IHopMetadataProvider provider, String name, IExecutionInfoLocation location)
      throws HopException {
    provider
        .getSerializer(ExecutionInfoLocation.class)
        .save(new ExecutionInfoLocation(name, null, "100", "200", null, null, location));
  }

  private void local(String name, String location) throws HopException {
    metadataProvider
        .getSerializer(PipelineRunConfiguration.class)
        .save(
            new PipelineRunConfiguration(
                name,
                null,
                location,
                new ArrayList<>(),
                new LocalPipelineRunConfiguration(),
                null,
                false));
    metadataProvider
        .getSerializer(WorkflowRunConfiguration.class)
        .save(
            new WorkflowRunConfiguration(
                name, null, location, new LocalWorkflowRunConfiguration(), false));
  }

  private void remote(String name, String location, String server, String there)
      throws HopException {
    RemotePipelineRunConfiguration pipeline = new RemotePipelineRunConfiguration();
    pipeline.setHopServerName(server);
    pipeline.setRunConfigurationName(there);
    metadataProvider
        .getSerializer(PipelineRunConfiguration.class)
        .save(
            new PipelineRunConfiguration(
                name, null, location, new ArrayList<>(), pipeline, null, false));
    RemoteWorkflowRunConfiguration workflow = new RemoteWorkflowRunConfiguration();
    workflow.setHopServerName(server);
    workflow.setRunConfigurationName(there);
    metadataProvider
        .getSerializer(WorkflowRunConfiguration.class)
        .save(new WorkflowRunConfiguration(name, null, location, workflow, false));
  }

  private void pipeline(String path, String pluginId, ITransformMeta transform) throws Exception {
    PipelineMeta meta = new PipelineMeta();
    meta.setName(path.replace(".hpl", ""));
    meta.addParameterDefinition("DAY", "monday", "The day to load");
    meta.addTransform(new TransformMeta(pluginId, "Do it", transform));
    Files.writeString(home.resolve(path), meta.getXml(variables), StandardCharsets.UTF_8);
  }

  private void workflow(String path) throws Exception {
    WorkflowMeta meta = new WorkflowMeta();
    meta.setName(path.replace(".hwf", ""));
    ActionMeta start = new ActionMeta(new ActionStart("Start"));
    EndlessAction action = new EndlessAction();
    action.setName("Go on");
    ActionMeta endless = new ActionMeta(action);
    meta.addAction(start);
    meta.addAction(endless);
    meta.addWorkflowHop(new WorkflowHopMeta(start, endless));
    Files.writeString(home.resolve(path), meta.getXml(variables), StandardCharsets.UTF_8);
  }

  private JsonNode start(String path, String runConfiguration) throws Exception {
    return JSON.valueToTree(
        tools.startExecution(Map.of("path", path, "runConfiguration", runConfiguration)));
  }

  private Object stop(JsonNode started) {
    return tools.stopExecution(Map.of("id", started.path("id").asText())).get("running");
  }

  /** What get_execution tells once the execution has ended. */
  private JsonNode ended(JsonNode started) throws Exception {
    Map<String, Object> arguments =
        Map.of("id", started.path("id").asText(), "location", started.path("location").asText());
    JsonNode execution;
    do {
      TimeUnit.MILLISECONDS.sleep(50);
      execution = JSON.valueToTree(executions.getExecution(arguments));
    } while (!execution.has("endedAt"));
    return execution;
  }

  private static String refused(Executable call) {
    return assertThrows(Exception.class, call).getMessage().trim();
  }

  @Test
  void aPipelineRunsOnTheServerAndTellsHowItWent() throws Exception {
    JsonNode started =
        JSON.valueToTree(
            tools.startExecution(
                Map.of(
                    "path",
                    "says.hpl",
                    "runConfiguration",
                    "on-mini",
                    "parameters",
                    Map.of("DAY", "sunday"))));
    assertEquals("audit-of-mini", started.path("location").asText(), started.toString());
    // The server doesn't know its file, and archive/.* is excluded
    JsonNode execution = ended(started);
    assertEquals("Finished", execution.path("status").asText(), execution.toString());
    assertEquals("says.hpl", execution.path("path").asText());
    assertEquals("recorded", execution.path("runConfiguration").asText());
    assertEquals(List.of("sunday north"), Says.SAID);
  }

  @Test
  void aWorkflowRunsOnTheServerUntilItIsStopped() throws Exception {
    JsonNode started = start("endless.hwf", "on-mini");
    assertTrue(started.path("running").asBoolean(), started.toString());
    assertEquals(false, stop(started));
    JsonNode execution = ended(started);
    assertEquals("Stopped", execution.path("status").asText(), execution.toString());
    assertTrue(refused(() -> stop(started)).startsWith("You have no execution running with id"));
  }

  @Test
  void aPipelineThatTheServerCantGetReadyTellsWhy() throws Exception {
    JsonNode started = start("unready.hpl", "on-mini");
    assertFalse(started.path("running").asBoolean(), started.toString());
    JsonNode execution = ended(started);
    assertTrue(execution.path("failed").asBoolean(), execution.toString());
    assertEquals("INIT", execution.path("failure").path("phase").asText(), execution.toString());
    assertEquals("Do it", execution.path("failure").path("component").path("name").asText());
  }

  /** This location only lists what has a parent when it is asked for it. */
  @Test
  void aFileLocationShowsItToo() throws Exception {
    location(
        metadataProvider, "files", new FileExecutionInfoLocation(tempDir.resolve("f").toString()));
    local("in-files", "files");
    remote("into-files", "files", "mini", "in-files");
    assertEquals("Finished", ended(start("says.hpl", "into-files")).path("status").asText());
  }

  /** The server tells what it is recorded as, so no other execution is looked at. */
  @Test
  void itIsFoundAmongManyExecutions() throws Exception {
    Path audit = Files.createDirectories(tempDir.resolve("on-mini"));
    ended(start("says.hpl", "on-mini"));
    Path one;
    try (Stream<Path> files = Files.list(audit)) {
      one = files.findFirst().orElseThrow();
    }
    String json = Files.readString(one, StandardCharsets.UTF_8);
    String id = one.getFileName().toString().replace(".json", "");
    FileTime later = FileTime.from(Instant.now().plus(1, ChronoUnit.DAYS));
    for (int i = 0; i < 150; i++) {
      String other = UUID.randomUUID().toString();
      Path file = audit.resolve(other + ".json");
      Files.writeString(file, json.replace(id, other), StandardCharsets.UTF_8);
      Files.setLastModifiedTime(file, later);
    }
    assertEquals("Finished", ended(start("says.hpl", "on-mini")).path("status").asText());
    JsonNode workflow = start("endless.hwf", "on-mini");
    assertEquals(false, stop(workflow));
    assertEquals("Stopped", ended(workflow).path("status").asText());
  }

  /** A server older than this doesn't tell what it is recorded as. */
  private record Untold(McpRemoteRun.Flow flow) implements McpRemoteRun.Flow {
    @Override
    public void send() throws HopException {
      flow.send();
    }

    @Override
    public void start() throws HopException {
      flow.start();
    }

    @Override
    public String containerId() {
      return flow.containerId();
    }

    @Override
    public String executionId(RemoteHopServer server, IVariables variables) {
      return null;
    }

    @Override
    public boolean hasEnded(RemoteHopServer server, IVariables variables) throws Exception {
      return flow.hasEnded(server, variables);
    }

    @Override
    public void stop(RemoteHopServer server, IVariables variables) throws Exception {
      flow.stop(server, variables);
    }
  }

  @Test
  void whatAnOlderServerRunsIsFoundByItsContainer() throws Exception {
    // More than are read at a time
    for (int i = 0; i < 12; i++) {
      ended(start("says.hpl", "on-mini"));
    }
    String filename = home.resolve("says.hpl").toString();
    IPipelineEngine<PipelineMeta> pipeline =
        PipelineEngineFactory.createPipelineEngine(
            variables,
            "on-mini",
            metadataProvider,
            new PipelineMeta(filename, metadataProvider, variables));
    pipeline.setLogLevel(LogLevel.BASIC);
    McpRemoteRun run =
        new McpRemoteRun(
            new Untold(new McpRemoteRun.PipelineFlow(pipeline)),
            new RemoteHopServer(metadataProvider.getSerializer(HopServerMeta.class).load("mini")),
            variables,
            executions,
            "audit-of-mini",
            filename,
            LogChannel.GENERAL);
    run.run();
    Map<String, Object> found = Map.of("id", run.id(), "location", "audit-of-mini");
    assertEquals("Finished", executions.getExecution(found).get("status"));
    assertEquals(13, Says.SAID.size());
  }

  @Test
  void anotherExecutionOfTheServerDoesntTellItsFile() throws Exception {
    JsonNode started = start("says.hpl", "on-mini");
    ended(started);
    Map<String, Object> location = Map.of("location", "audit-of-mini");
    assertEquals(
        1, JSON.valueToTree(executions.listExecutions(location)).path("executions").size());
    // As after a restart: it could be of an excluded file
    tools(McpRunTools.START_WAIT);
    assertEquals(
        0, JSON.valueToTree(executions.listExecutions(location)).path("executions").size());
    assertTrue(refused(() -> ended(started)).contains("isn't known"));
  }

  @Test
  void aServerThatDoesntAnswerOrRefusesTheLoginGetsNothing() throws Exception {
    server("stranger", port, "nobody");
    remote("as-nobody", "audit-of-mini", "stranger", "recorded");
    assertEquals(
        "Nothing was started: Hop server 'stranger' answers with HTTP status 401: the log of this"
            + " server says more",
        refused(() -> start("says.hpl", "as-nobody")));
    webServer.stop();
    for (String path : List.of("says.hpl", "endless.hwf")) {
      assertEquals(
          "Nothing was started: Hop server 'mini' can't be reached [CONNECTIVITY]: the log of this"
              + " server says more",
          refused(() -> start(path, "on-mini")));
    }
    assertEquals(List.of(), Says.SAID);
  }

  @Test
  void whatTheLocationDoesntShowIsStopped() throws Exception {
    remote("lost", "elsewhere", "mini", "recorded");
    tools.close();
    tools = tools(Duration.ofMillis(500));
    for (String path : List.of("endless.hpl", "endless.hwf")) {
      String message = refused(() -> start(path, "lost"));
      assertTrue(
          message.contains(
              "is stopped, as execution information location 'elsewhere' didn't show it within 1"
                  + " seconds"),
          message);
    }
    awaitNothingRuns();
  }

  @Test
  void theEndOfThisServerStopsWhatRunsOnTheOther() throws Exception {
    JsonNode pipeline = start("endless.hpl", "on-mini");
    JsonNode workflow = start("endless.hwf", "on-mini");
    tools.close();
    assertNothingRuns();
    assertEquals("Finished", ended(pipeline).path("status").asText());
    assertEquals("Stopped", ended(workflow).path("status").asText());
  }

  @Test
  void itIsStillFollowedAfterTheServerWasSilent() throws Exception {
    JsonNode pipeline = start("endless.hpl", "on-mini");
    JsonNode workflow = start("endless.hwf", "on-mini");
    webServer.stop();
    // Every answer says that what runs there isn't lost, not only the first
    for (int i = 0; i < 3; i++) {
      assertEquals(
          "Unable to read execution information location 'audit-of-mini': Hop server 'mini' can't"
              + " be reached. What runs there can go on meanwhile. Try again later",
          refused(() -> ended(pipeline)));
    }
    // Longer than the remote engines of Hop follow it
    TimeUnit.SECONDS.sleep(3);
    listen();
    assertEquals(false, stop(pipeline));
    assertEquals(false, stop(workflow));
    assertNothingRuns();
  }

  /** As behind a connection that is down: nothing comes back, not even a refusal. */
  @Test
  void aServerThatSaysNothingIsntWaitedForForLong() throws Exception {
    tools.close();
    tools = tools(McpRunTools.START_WAIT, Duration.ofMillis(500));
    try (ServerSocket silent = new ServerSocket(0)) {
      server("silent", silent.getLocalPort(), "cluster");
      remote("on-silent", "audit-of-mini", "silent", "recorded");
      for (String path : List.of("says.hpl", "endless.hwf")) {
        assertEquals(
            "Nothing was started: Hop server 'silent' doesn't answer",
            refused(() -> start(path, "on-silent")));
      }
      location(metadataProvider, "audit-of-silent", auditOf("silent"));
      Map<String, Object> arguments = Map.of("location", "audit-of-silent", "id", "some-id");
      for (Executable read :
          List.<Executable>of(
              () -> executions.listExecutions(arguments),
              () -> executions.getExecution(arguments),
              () -> executions.getExecutionLog(arguments))) {
        assertEquals(
            "Unable to read execution information location 'audit-of-silent': Hop server 'silent'"
                + " doesn't answer. What runs there can go on meanwhile. Try again later",
            refused(read));
      }
    }
  }

  @Test
  void aServerThatTakesTooLongDoesntStartIt() throws Exception {
    tools.close();
    tools = tools(Duration.ofMillis(100), Duration.ofSeconds(10));
    try (ServerSocket slow = new ServerSocket(0)) {
      server("slow", slow.getLocalPort(), "cluster");
      remote("on-slow", "audit-of-mini", "slow", "recorded");
      assertEquals(
          "The pipeline is stopped, as Hop server 'slow' didn't start it within 0 seconds. A slow"
              + " server can need another attempt",
          refused(() -> start("says.hpl", "on-slow")));
    }
    assertEquals(List.of(), Says.SAID);
  }

  @Test
  void whatIsSlowIsWaitedForAsLongAsTheServerAnswers() throws Exception {
    McpServerWait wait = new McpServerWait(variables, Duration.ofMillis(200));
    RemoteHopServer server =
        new RemoteHopServer(metadataProvider.getSerializer(HopServerMeta.class).load("mini"));
    assertEquals(
        "read",
        wait.read(
            () -> server,
            () -> {
              TimeUnit.SECONDS.sleep(1);
              return "read";
            }));
    assertEquals(
        "Hop server 'mini' doesn't answer",
        refused(
            () ->
                wait.ask(
                    server,
                    () -> {
                      TimeUnit.SECONDS.sleep(1);
                      return "too late";
                    })));
  }

  /** The connections it took before stay without an answer. */
  @Test
  void aServerIsAskedAgainWhatItNeverAnswered() throws Exception {
    tools.close();
    tools = tools(McpRunTools.START_WAIT, Duration.ofSeconds(1));
    JsonNode pipeline = start("endless.hpl", "on-mini");
    JsonNode workflow = start("endless.hwf", "on-mini");
    webServer.stop();
    List<Socket> unanswered = new ArrayList<>();
    try {
      try (ServerSocket silent = new ServerSocket(port)) {
        unanswered.add(silent.accept());
        unanswered.add(silent.accept());
      }
      listen();
      assertEquals(false, stop(pipeline));
      assertEquals(false, stop(workflow));
      assertNothingRuns();
    } finally {
      for (Socket socket : unanswered) {
        socket.close();
      }
    }
  }

  @Test
  void whatTheServerForgotIsForgotten() throws Exception {
    JsonNode started = start("endless.hpl", "on-mini");
    HopServerObjectEntry entry = pipelineMap.getPipelineObjects().get(0);
    var pipeline = pipelineMap.getPipeline(entry);
    pipelineMap.removePipeline(entry);
    String message;
    do {
      TimeUnit.MILLISECONDS.sleep(100);
      message = stopped(started);
    } while (message == null);
    assertTrue(message.startsWith("You have no execution running with id"), message);
    pipeline.stopAll();
  }

  /** What stop_execution refuses, or null. */
  private String stopped(JsonNode started) {
    try {
      stop(started);
      return null;
    } catch (IllegalArgumentException e) {
      return e.getMessage();
    }
  }

  private void awaitNothingRuns() throws Exception {
    while (running()) {
      TimeUnit.MILLISECONDS.sleep(50);
    }
  }

  private void assertNothingRuns() {
    assertFalse(running());
  }

  private boolean running() {
    return pipelineMap.getPipelineObjects().stream()
            .map(pipelineMap::getPipeline)
            .anyMatch(pipeline -> !pipeline.isFinished())
        || workflowMap.getWorkflowObjects().stream()
            .map(workflowMap::getWorkflow)
            .anyMatch(workflow -> workflow.isActive());
  }

  @Test
  void theRunConfigurationNamesAServerThatRecords() throws Exception {
    local("unrecorded", null);
    remote("no-server", "audit-of-mini", null, "recorded");
    remote("other-server", "audit-of-mini", "maxi", "recorded");
    remote("no-configuration", "audit-of-mini", "mini", null);
    remote("records-nothing", "audit-of-mini", "mini", "unrecorded");
    remote("shows-nothing", null, "mini", "recorded");
    Map<String, String> problems =
        Map.of(
            "no-server",
            "names no Hop server",
            "other-server",
            "names a Hop server that doesn't exist, 'maxi'",
            "no-configuration",
            "names no run configuration to use on the server",
            "records-nothing",
            "uses 'unrecorded' on the server, which names no execution information location, so"
                + " nothing would tell how it went",
            "shows-nothing",
            "names no execution information location, so nothing would tell how it went");
    problems.forEach(
        (name, problem) -> {
          assertEquals(
              "Nothing was started: pipeline run configuration '"
                  + name
                  + "' "
                  + problem
                  + ". These can be used: on-mini, recorded",
              refused(() -> start("says.hpl", name)));
          assertEquals(
              "Nothing was started: workflow run configuration '"
                  + name
                  + "' "
                  + problem
                  + ". These can be used: on-mini, recorded",
              refused(() -> start("endless.hwf", name)));
        });
  }

  /** Only the server has the run configuration: it is left to the server whether it records. */
  @Test
  void aRunConfigurationOfTheServerItselfCanBeUsed() throws Exception {
    pipelineMap
        .getHopServerConfig()
        .getMetadataProvider()
        .getSerializer(PipelineRunConfiguration.class)
        .save(
            new PipelineRunConfiguration(
                "own",
                null,
                "audit",
                new ArrayList<>(),
                new LocalPipelineRunConfiguration(),
                null,
                false));
    remote("own-of-mini", "audit-of-mini", "mini", "own");
    assertEquals("Finished", ended(start("says.hpl", "own-of-mini")).path("status").asText());
  }
}
