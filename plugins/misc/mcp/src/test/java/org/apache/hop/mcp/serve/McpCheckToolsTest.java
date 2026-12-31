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
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.apache.hop.core.CheckResult;
import org.apache.hop.core.ICheckResult;
import org.apache.hop.core.annotations.Action;
import org.apache.hop.core.annotations.Transform;
import org.apache.hop.core.database.DatabaseMeta;
import org.apache.hop.core.encryption.Encr;
import org.apache.hop.core.exception.HopException;
import org.apache.hop.core.logging.LogChannel;
import org.apache.hop.core.plugins.ActionPluginType;
import org.apache.hop.core.plugins.TransformPluginType;
import org.apache.hop.core.row.IRowMeta;
import org.apache.hop.core.variables.IVariables;
import org.apache.hop.core.variables.Variables;
import org.apache.hop.execution.ExecutionInfoLocation;
import org.apache.hop.execution.IExecutionInfoLocation;
import org.apache.hop.execution.caching.CachingFileExecutionInfoLocation;
import org.apache.hop.execution.remote.RemoteExecutionInfoLocation;
import org.apache.hop.mcp.McpTestEnvironment;
import org.apache.hop.mcp.config.McpConfiguration;
import org.apache.hop.mcp.harvest.McpHarvester;
import org.apache.hop.metadata.api.IHopMetadataProvider;
import org.apache.hop.metadata.serializer.json.JsonMetadataProvider;
import org.apache.hop.pipeline.PipelineHopMeta;
import org.apache.hop.pipeline.PipelineMeta;
import org.apache.hop.pipeline.transform.BaseTransformMeta;
import org.apache.hop.pipeline.transform.TransformMeta;
import org.apache.hop.pipeline.transforms.dummy.Dummy;
import org.apache.hop.pipeline.transforms.dummy.DummyData;
import org.apache.hop.server.HopServerMeta;
import org.apache.hop.workflow.WorkflowHopMeta;
import org.apache.hop.workflow.WorkflowMeta;
import org.apache.hop.workflow.action.ActionMeta;
import org.apache.hop.workflow.actions.dummy.ActionDummy;
import org.apache.hop.workflow.actions.start.ActionStart;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

@Timeout(value = 60, unit = TimeUnit.SECONDS)
class McpCheckToolsTest {
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Duration WAIT = Duration.ofSeconds(20);
  private static final Duration SHORT_WAIT = Duration.ofMillis(300);
  private static final String SECRET = "s3cret-value";

  @TempDir Path tempDir;

  private Path home;
  private IVariables variables;
  private IHopMetadataProvider metadataProvider;
  private HttpServer http;
  private McpCheckTools tools;

  /** Finds what its name says. */
  @Transform(id = "McpTestChecks", name = "MCP test checks")
  public static class ChecksMeta extends BaseTransformMeta<Dummy, DummyData> {
    static volatile CountDownLatch answer = new CountDownLatch(0);
    static volatile boolean canceled;

    @Override
    public void check(
        List<ICheckResult> remarks,
        PipelineMeta pipelineMeta,
        TransformMeta transformMeta,
        IRowMeta prev,
        String[] input,
        String[] output,
        IRowMeta info,
        IVariables variables,
        IHopMetadataProvider metadataProvider) {
      switch (transformMeta.getName()) {
        case "hangs" -> {
          try {
            answer.await();
          } catch (InterruptedException e) {
            // As a driver that doesn't listen
          }
        }
        case "breaks" -> throw new IllegalStateException("No check for " + SECRET);
        case "finds" -> {
          remarks.add(new CheckResult(ICheckResult.TYPE_RESULT_OK, "It connects", transformMeta));
          remarks.add(
              new CheckResult(
                  ICheckResult.TYPE_RESULT_WARNING,
                  "Loads " + variables.resolve("${DAY} with ${DB_PASSWORD}"),
                  transformMeta));
        }
        case "calls" ->
            remarks.add(
                new CheckResult(
                    ICheckResult.TYPE_RESULT_WARNING,
                    "Calls with " + variables.resolve("${API_KEY}"),
                    transformMeta));
        default ->
            remarks.add(
                new CheckResult(ICheckResult.TYPE_RESULT_ERROR, "No such table", transformMeta));
      }
    }

    @Override
    public void cancelQueries() {
      canceled = true;
    }
  }

  @Action(id = "McpTestChecksAction", name = "MCP test checks action")
  public static class ChecksAction extends ActionDummy {
    public ChecksAction() {
      setPluginId("McpTestChecksAction");
    }

    @Override
    public void check(
        List<ICheckResult> remarks,
        WorkflowMeta workflowMeta,
        IVariables variables,
        IHopMetadataProvider metadataProvider) {
      remarks.add(new CheckResult(ICheckResult.TYPE_RESULT_ERROR, "No such host", this));
    }
  }

  @BeforeAll
  static void beforeAll() throws HopException {
    McpTestEnvironment.init();
    TransformPluginType.getInstance().registerClassPathPlugin(ChecksMeta.class);
    ActionPluginType.getInstance().registerClassPathPlugin(ChecksAction.class);
  }

  @BeforeEach
  void setUp() throws Exception {
    home = Files.createDirectories(tempDir.resolve("project"));
    variables = new Variables();
    variables.setVariable(McpHarvester.VARIABLE_PROJECT_HOME, home.toString());
    variables.setVariable("DB_PASSWORD", SECRET);
    metadataProvider =
        new JsonMetadataProvider(Encr.getEncoder(), home.resolve("metadata").toString(), variables);
    ChecksMeta.answer = new CountDownLatch(1);
    ChecksMeta.canceled = false;
    http = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
    tools = tools(WAIT);
  }

  @AfterEach
  void tearDown() {
    ChecksMeta.answer.countDown();
    http.stop(0);
  }

  private McpCheckTools tools(Duration wait) {
    McpRedactor redactor = new McpRedactor(McpConfiguration.DEFAULT_REDACT_PATTERNS);
    return new McpCheckTools(
        home.toString(),
        Pattern.compile("archive/.*"),
        variables,
        metadataProvider,
        redactor,
        LogChannel.GENERAL,
        new McpConnections(variables, metadataProvider, redactor, wait));
  }

  /** A pipeline of transforms in a row. */
  private void pipeline(String path, String... names) throws Exception {
    PipelineMeta meta = new PipelineMeta();
    meta.setName("checked");
    meta.addParameterDefinition("DAY", "monday", "The day to load");
    meta.addParameterDefinition("API_KEY", "key-0f-the-file", "");
    TransformMeta previous = null;
    for (String name : names) {
      TransformMeta transform = new TransformMeta("McpTestChecks", name, new ChecksMeta());
      meta.addTransform(transform);
      if (previous != null) {
        meta.addPipelineHop(new PipelineHopMeta(previous, transform));
      }
      previous = transform;
    }
    write(path, meta.getXml(variables));
  }

  private void write(String path, String xml) throws Exception {
    Path file = home.resolve(path);
    Files.createDirectories(file.getParent());
    Files.writeString(file, xml, StandardCharsets.UTF_8);
  }

  private static JsonNode verify(McpCheckTools tools, String path) throws Exception {
    return JSON.valueToTree(tools.verifyFile(Map.of("path", path), null));
  }

  private JsonNode test(String type, String name) throws Exception {
    return test(tools, type, name);
  }

  private static JsonNode test(McpCheckTools tools, String type, String name) throws Exception {
    return JSON.valueToTree(tools.testConnection(Map.of("type", type, "name", name), "alice"));
  }

  private static String refused(Executable call) {
    return assertThrows(Exception.class, call).getMessage().trim();
  }

  private static List<String> findings(JsonNode result) {
    List<String> findings = new ArrayList<>();
    result
        .path("findings")
        .forEach(
            finding ->
                findings.add(
                    finding.path("severity").asText()
                        + " in "
                        + finding.path("part").asText("the file")
                        + ": "
                        + finding.path("message").asText()));
    return findings;
  }

  @Test
  void aPipelineTellsWhatItsTransformsFind() throws Exception {
    pipeline("load.hpl", "finds", "misses");
    JsonNode result = verify(tools, "load.hpl");
    assertEquals(
        List.of(
            // With the default of the parameter, and without the password
            "warning in transform 'finds' (McpTestChecks): Loads monday with ********",
            "error in transform 'misses' (McpTestChecks): No such table"),
        findings(result),
        result.toString());
    assertTrue(result.path("complete").asBoolean());
    assertEquals(1, result.path("errors").asInt());
    assertEquals(1, result.path("warnings").asInt());
    assertFalse(result.has("note"));
  }

  /** It is no variable of the project. */
  @Test
  void theSecretInAParameterIsntTold() throws Exception {
    pipeline("load.hpl", "calls");
    assertEquals(
        List.of("warning in transform 'calls' (McpTestChecks): Calls with ********"),
        findings(verify(tools, "load.hpl")));
  }

  @Test
  void aWorkflowTellsWhatItsActionsFind() throws Exception {
    WorkflowMeta meta = new WorkflowMeta();
    meta.setName("checked");
    ActionMeta start = new ActionMeta(new ActionStart("Start"));
    ChecksAction action = new ChecksAction();
    action.setName("ping");
    ActionMeta ping = new ActionMeta(action);
    meta.addAction(start);
    meta.addAction(ping);
    meta.addWorkflowHop(new WorkflowHopMeta(start, ping));
    write("main.hwf", meta.getXml(variables));
    JsonNode result = verify(tools, "main.hwf");
    assertTrue(
        findings(result).contains("error in action 'ping' (McpTestChecksAction): No such host"),
        result.toString());
    assertTrue(result.path("complete").asBoolean());
  }

  @Test
  void aCheckThatHangsIsLeftBehind() throws Exception {
    pipeline("load.hpl", "misses", "hangs", "finds");
    JsonNode result = verify(tools(SHORT_WAIT), "load.hpl");
    assertFalse(result.path("complete").asBoolean());
    assertEquals(
        "The check of transform 'hangs' (McpTestChecks) didn't end within 0 seconds: what comes"
            + " after it isn't checked",
        result.path("note").asText());
    // What was found before it is told
    assertEquals(
        List.of("error in transform 'misses' (McpTestChecks): No such table"), findings(result));
    assertTrue(ChecksMeta.canceled);
  }

  @Test
  void aCheckThatBreaksIsTold() throws Exception {
    pipeline("load.hpl", "misses", "breaks");
    JsonNode result = verify(tools, "load.hpl");
    assertFalse(result.path("complete").asBoolean());
    assertEquals("The checks stopped halfway: No check for ********", result.path("note").asText());
    assertEquals(1, result.path("errors").asInt());
  }

  @Test
  void onlyAFewAreCheckedAtTheSameTime() throws Exception {
    // Of a database driver that waits forever
    http.createContext("/", exchange -> pause());
    http.start();
    server("silent", http.getAddress().getPort());
    McpCheckTools impatient = tools(SHORT_WAIT);
    for (int i = 0; i < McpConnections.MAX_AT_ONCE; i++) {
      JsonNode result = test(impatient, "server", "silent");
      assertFalse(result.path("ok").asBoolean());
      assertEquals("CONNECTIVITY", result.path("category").asText());
      assertEquals("It didn't answer within 0 seconds", result.path("message").asText());
    }
    assertEquals(
        "Nothing was checked: this server is busy with 4 other checks, the most it can do at the"
            + " same time. Try again later",
        refused(() -> test(impatient, "server", "silent")));
    ChecksMeta.answer.countDown();
    http.stop(0);
    // They end now, and leave room for others
    sqlite("orders", tempDir.resolve("orders.db").toString(), null);
    JsonNode result = null;
    while (result == null) {
      try {
        result = test(impatient, "rdbms", "orders");
      } catch (IllegalArgumentException e) {
        TimeUnit.MILLISECONDS.sleep(20);
      }
    }
    assertTrue(result.path("ok").asBoolean(), result.toString());
  }

  private static void pause() {
    try {
      ChecksMeta.answer.await();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  @Test
  void onlyAFileOfTheProjectIsVerified() throws Exception {
    pipeline("archive/old.hpl", "finds");
    assertEquals("the project has no file 'none.hpl'", refused(() -> verify(tools, "none.hpl")));
    assertEquals(
        "'notes.txt' is no pipeline (.hpl) or workflow (.hwf)",
        refused(() -> verify(tools, "notes.txt")));
    for (String path : List.of("archive/old.hpl", "../load.hpl", "/load.hpl")) {
      assertFalse(refused(() -> verify(tools, path)).isEmpty(), path);
    }
  }

  private void sqlite(String name, String file, String password) throws HopException {
    metadataProvider
        .getSerializer(DatabaseMeta.class)
        .save(new DatabaseMeta(name, "SQLITE", "Native", null, file, null, null, password));
  }

  private void server(String name, int port) throws HopException {
    metadataProvider
        .getSerializer(HopServerMeta.class)
        .save(new HopServerMeta(name, "localhost", Integer.toString(port), "cluster", SECRET));
  }

  private void location(String name, IExecutionInfoLocation location) throws HopException {
    metadataProvider
        .getSerializer(ExecutionInfoLocation.class)
        .save(new ExecutionInfoLocation(name, null, "100", "200", null, null, location));
  }

  @Test
  void aDatabaseTellsWhatItIs() throws Exception {
    sqlite("orders", tempDir.resolve("orders.db").toString(), null);
    JsonNode result = JSON.valueToTree(tools.testConnection(Map.of("name", "orders"), null));
    assertTrue(result.path("ok").asBoolean(), result.toString());
    assertEquals("rdbms", result.path("type").asText());
    assertTrue(result.path("product").asText().startsWith("SQLite 3"), result.toString());
  }

  @Test
  void aDatabaseThatCantBeReachedTellsWhy() throws Exception {
    sqlite("lost", tempDir.resolve("none/orders.db").toString(), null);
    JsonNode result = test("rdbms", "lost");
    assertFalse(result.path("ok").asBoolean(), result.toString());
    // What the driver says, and nothing of what Hop puts around it
    assertEquals(
        "[SQLITE_CANTOPEN] Unable to open the database file (unable to open database file)",
        result.path("message").asText());
    assertTrue(result.has("category"));
  }

  /** The password that is saved with a connection isn't in any variable. */
  @Test
  void theOwnPasswordOfAConnectionIsntTold() throws Exception {
    DatabaseMeta lost =
        new DatabaseMeta("lost", "SQLITE", "Native", null, "", null, null, "0ther-secret");
    lost.getIDatabase().setManualUrl("jdbc:none:0ther-secret/" + SECRET);
    metadataProvider.getSerializer(DatabaseMeta.class).save(lost);
    assertEquals(
        "No suitable driver found for jdbc:none:********/********",
        test("rdbms", "lost").path("message").asText());
  }

  @Test
  void aServerAnswersOrTellsWhyNot() throws Exception {
    http.createContext(
        "/hop/status/",
        exchange -> {
          byte[] status = "<serverstatus><statusdesc>Online</statusdesc></serverstatus>".getBytes();
          exchange.sendResponseHeaders(200, status.length);
          exchange.getResponseBody().write(status);
          exchange.close();
        });
    http.start();
    server("up", http.getAddress().getPort());
    assertEquals(
        Map.of("type", "server", "name", "up", "ok", true),
        tools.testConnection(Map.of("type", "server", "name", "up"), null));

    http.removeContext("/hop/status/");
    http.createContext(
        "/hop/status/",
        exchange -> {
          exchange.sendResponseHeaders(401, -1);
          exchange.close();
        });
    JsonNode refused = test("server", "up");
    assertEquals("AUTHENTICATION", refused.path("category").asText(), refused.toString());
    assertTrue(refused.path("message").asText().startsWith("HTTP Status 401"), refused.toString());

    try (ServerSocket socket = new ServerSocket(0)) {
      server("down", socket.getLocalPort());
    }
    JsonNode down = test("server", "down");
    assertFalse(down.path("ok").asBoolean());
    assertEquals("CONNECTIVITY", down.path("category").asText(), down.toString());
  }

  @Test
  void aLocationIsRead() throws Exception {
    CachingFileExecutionInfoLocation files = new CachingFileExecutionInfoLocation();
    files.setRootFolder(tempDir.resolve("executions").toString());
    location("files", files);
    assertTrue(test("execution-info-location", "files").path("ok").asBoolean());

    try (ServerSocket socket = new ServerSocket(0)) {
      server("down", socket.getLocalPort());
    }
    RemoteExecutionInfoLocation remote = new RemoteExecutionInfoLocation();
    remote.setServerName("down");
    remote.setLocationName("files");
    location("behind", remote);
    JsonNode result = test("execution-info-location", "behind");
    assertFalse(result.path("ok").asBoolean());
    assertEquals("CONNECTIVITY", result.path("category").asText(), result.toString());
  }

  @Test
  void onlyAConnectionOfTheProjectIsTested() throws Exception {
    assertEquals("The project has no rdbms 'other'", refused(() -> test("rdbms", "other")));
    sqlite("orders", tempDir.resolve("orders.db").toString(), null);
    assertEquals(
        "The project has no rdbms 'other', only: orders", refused(() -> test("rdbms", "other")));
    assertEquals(
        "'type' has to be one of: rdbms, server, execution-info-location",
        refused(() -> test("rest-connection", "orders")));
  }
}
