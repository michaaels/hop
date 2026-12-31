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

package org.apache.hop.mcp.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;
import org.apache.commons.lang3.StringUtils;
import org.apache.hop.core.encryption.Encr;
import org.apache.hop.core.exception.HopException;
import org.apache.hop.core.gui.CanvasChanges;
import org.apache.hop.core.logging.LogChannel;
import org.apache.hop.core.variables.IVariables;
import org.apache.hop.core.variables.Variables;
import org.apache.hop.mcp.McpTestEnvironment;
import org.apache.hop.mcp.harvest.McpHarvester;
import org.apache.hop.mcp.serve.McpScope;
import org.apache.hop.mcp.serve.McpStdioServer;
import org.apache.hop.mcp.serve.McpToolSet;
import org.apache.hop.metadata.serializer.json.JsonMetadataProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/** An agent that proposes changes, and a person who decides on them in Hop GUI. */
@Timeout(value = 30, unit = TimeUnit.SECONDS)
class McpReviewTest {
  private static final ObjectMapper JSON = new ObjectMapper();

  @TempDir Path tempDir;

  private Path home;
  private Path folder;
  private McpToolSet toolSet;
  private McpReviewClient client;
  private McpReviewServer hopGui;

  /** What Hop GUI is told about decisions. */
  private final BlockingQueue<String> told = new LinkedBlockingQueue<>();

  @BeforeAll
  static void beforeAll() throws HopException {
    McpTestEnvironment.init();
  }

  @BeforeEach
  void setUp() throws Exception {
    home = Files.createDirectories(tempDir.resolve("project"));
    folder = tempDir.resolve("mcp-review");
    IVariables variables = new Variables();
    variables.setVariable(McpHarvester.VARIABLE_PROJECT_HOME, home.toString());
    // Without the apply scope: only the person can apply
    toolSet =
        McpToolSet.builder()
            .scopes(List.of(McpScope.PROPOSE))
            .projectName("sales")
            .projectHome(home.toString())
            .variables(variables)
            .metadataProvider(
                new JsonMetadataProvider(
                    Encr.getEncoder(), home.resolve("metadata").toString(), variables))
            .build();
    client =
        new McpReviewClient(
            folder, 50, home.toString(), "for-ai", toolSet.getReview(), LogChannel.GENERAL);
    client.setClient("agent 1.0");
    client.start();
  }

  @AfterEach
  void tearDown() {
    client.close();
    if (hopGui != null) {
      hopGui.close();
    }
  }

  private McpReviewServer openHopGui(String projectHome) throws HopException {
    McpReviewServer server =
        new McpReviewServer(
            folder,
            projectHome,
            new McpReviewServer.Listener() {
              @Override
              public void changed() {
                // The tests ask for it
              }

              @Override
              public void decided(McpReviewedProposal proposal, boolean applied, String error) {
                told.add(
                    (applied ? "applied " : "rejected ")
                        + proposal.path()
                        + (error == null ? "" : ": " + error));
              }
            },
            LogChannel.GENERAL);
    server.start();
    return server;
  }

  /** What the agent gets back from a tool. */
  private JsonNode call(String tool, Map<String, Object> arguments) throws Exception {
    CallToolResult result =
        toolSet.tools(new McpStdioServer().getJsonMapper()).stream()
            .filter(specification -> tool.equals(specification.tool().name()))
            .findFirst()
            .orElseThrow()
            .callHandler()
            .apply(null, new CallToolRequest(tool, arguments));
    String text = ((TextContent) result.content().get(0)).text();
    if (Boolean.TRUE.equals(result.isError())) {
      return JSON.getNodeFactory().textNode(text);
    }
    return JSON.readTree(text.replaceAll("(?s).*<project-data-[0-9a-f]+>|</project-data-.*", ""));
  }

  private JsonNode propose(String path) throws Exception {
    return call(
        "propose_pipeline_change",
        Map.of(
            "path",
            path,
            "create",
            true,
            "edits",
            List.of(
                Map.of(
                    "op",
                    "add_transform",
                    "pluginId",
                    "Dummy",
                    "name",
                    "Read",
                    "x",
                    100,
                    "y",
                    100))));
  }

  private static void await(BooleanSupplier condition) throws InterruptedException {
    while (!condition.getAsBoolean()) {
      TimeUnit.MILLISECONDS.sleep(10);
    }
  }

  private List<String> shown() {
    List<String> paths = new ArrayList<>();
    for (McpReviewServer.Agent agent : hopGui.agents()) {
      agent.proposals().forEach(proposal -> paths.add(proposal.path()));
    }
    return paths;
  }

  @Test
  void aPersonAppliesOrRejectsWhatAnAgentProposes() throws Exception {
    hopGui = openHopGui(home.toString());
    await(() -> hopGui.agents().size() == 1);
    JsonNode proposed = propose("load.hpl");
    assertTrue(proposed.path("review").asText().startsWith("Hop GUI shows"), proposed.toString());
    JsonNode other = propose("copy.hpl");
    await(() -> shown().equals(List.of("load.hpl", "copy.hpl")));
    McpReviewServer.Agent agent = hopGui.agents().get(0);
    assertEquals("agent 1.0", agent.client());
    assertEquals("for-ai", agent.configuration());
    McpReviewedProposal load = agent.proposals().get(0);
    assertTrue(load.create());
    assertEquals(
        List.of(new McpReviewedProposal.Part("Read", CanvasChanges.Change.ADDED)), load.parts());
    assertTrue(load.diff().contains("+    <name>Read</name>"), load.diff());

    agent.decide(load, true);
    assertEquals("applied load.hpl", told.take());
    assertTrue(Files.readString(home.resolve("load.hpl")).contains("<name>Read</name>"));
    await(() -> shown().equals(List.of("copy.hpl")));
    agent.decide(agent.proposals().get(0), false);
    assertEquals("rejected copy.hpl", told.take());
    assertFalse(Files.exists(home.resolve("copy.hpl")));
    await(() -> shown().isEmpty());

    // The agent finds out when it asks
    JsonNode list = call("list_proposals", Map.of());
    assertEquals(0, list.path("proposals").size());
    assertEquals(
        List.of(
            "A person applied proposal '"
                + proposed.path("id").asText()
                + "' for 'load.hpl' in Hop GUI",
            "A person rejected proposal '"
                + other.path("id").asText()
                + "' for 'copy.hpl' in Hop GUI"),
        JSON.convertValue(list.path("decided"), List.class));
    assertTrue(
        call("get_proposal", Map.of("id", other.path("id").asText()))
            .asText()
            .contains("A person rejected proposal"));
  }

  @Test
  void whatCantBeAppliedStaysAndTellsWhy() throws Exception {
    hopGui = openHopGui(home.toString());
    propose("load.hpl");
    await(() -> shown().equals(List.of("load.hpl")));
    Files.writeString(home.resolve("load.hpl"), "<pipeline/>");
    McpReviewServer.Agent agent = hopGui.agents().get(0);
    agent.decide(agent.proposals().get(0), true);
    String answer = told.take();
    assertTrue(answer.startsWith("applied load.hpl: "), answer);
    assertTrue(answer.contains("already exists"), answer);
    assertFalse(agent.isDeciding());
    assertEquals(List.of("load.hpl"), shown());
    assertEquals("<pipeline/>", Files.readString(home.resolve("load.hpl")));
  }

  @Test
  void hopGuiCanComeAndGo() throws Exception {
    assertFalse(propose("load.hpl").has("review"), "nobody looks");
    hopGui = openHopGui(home.toString());
    await(() -> shown().equals(List.of("load.hpl")));
    hopGui.close();
    await(
        () -> {
          try {
            return !propose("again-" + System.nanoTime() + ".hpl").has("review");
          } catch (Exception e) {
            throw new IllegalStateException(e);
          }
        });
    hopGui = openHopGui(home.toString());
    await(() -> shown().contains("load.hpl"));
    client.close();
    await(() -> hopGui.agents().isEmpty());
  }

  @Test
  void onlyTheSameProjectIsShown() throws Exception {
    hopGui = openHopGui(tempDir.resolve("another").toString());
    propose("load.hpl");
    TimeUnit.MILLISECONDS.sleep(300);
    assertEquals(List.of(), hopGui.agents());
  }

  @Test
  void whoHasntReadTheFileIsntHeard() throws Exception {
    hopGui = openHopGui(tempDir.resolve("another").toString());
    try (Stream<Path> files = Files.list(folder)) {
      Path file = files.findFirst().orElseThrow();
      if (Files.getFileStore(file).supportsFileAttributeView("posix")) {
        assertEquals(
            "rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(file)));
        assertEquals(
            "rwx------", PosixFilePermissions.toString(Files.getPosixFilePermissions(folder)));
      }
      int port = JSON.readTree(Files.readString(file)).path("port").asInt();
      for (String hello :
          List.of("{\"token\":\"wrong\"}\n", "{}\n", "GET / HTTP/1.1\n", "x".repeat(20_000))) {
        try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), port)) {
          socket.getOutputStream().write(hello.getBytes(StandardCharsets.UTF_8));
          assertEquals(-1, read(socket), StringUtils.abbreviate(hello, 50));
        }
      }
    }
    assertEquals(List.of(), hopGui.agents());
  }

  /** The person closes the window while an agent connects: it has to look for the next one. */
  @Test
  void whoConnectsWhileHopGuiClosesIsLetGo() throws Exception {
    String another = tempDir.resolve("another").toString();
    hopGui = openHopGui(another);
    McpReviewAddress address = McpReviewAddress.find(folder, another).get(0).address();
    try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), address.port())) {
      await(McpReviewTest::isConnected);
      hopGui.close();
      String hello = "{\"token\":\"" + address.serveToken() + "\"}\n";
      socket.getOutputStream().write(hello.getBytes(StandardCharsets.UTF_8));
      assertEquals(-1, read(socket));
    }
    await(() -> hopGui.agents().isEmpty());
  }

  private static boolean isConnected() {
    return Thread.getAllStackTraces().keySet().stream()
        .anyMatch(thread -> "mcp-review-agent".equals(thread.getName()));
  }

  private static int read(Socket socket) {
    try {
      return socket.getInputStream().read();
    } catch (IOException e) {
      // Closed with what was sent still unread
      return -1;
    }
  }

  /** Hop GUI ended without deleting its file, and something else listens on its port now. */
  @Test
  void aProgramThatTookThePortIsntToldAnything() throws Exception {
    propose("load.hpl");
    try (ServerSocket other = new ServerSocket(0, 0, InetAddress.getLoopbackAddress())) {
      McpReviewAddress address = McpReviewAddress.of(other.getLocalPort(), home.toString());
      Path file = address.publish(folder);
      try (Socket socket = other.accept();
          BufferedReader reader =
              new BufferedReader(
                  new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
        String hello = reader.readLine();
        assertTrue(hello.contains(address.serveToken()), hello);
        // It knows that token now, but not the one it has to answer
        socket.getOutputStream().write((hello + "\n").getBytes(StandardCharsets.UTF_8));
        assertNull(reader.readLine());
      }
      await(() -> !Files.exists(file));
    }
  }

  /** As after a crash. */
  @Test
  void theFileOfAHopGuiThatIsGoneIsDeleted() throws Exception {
    McpReviewServer crashed = openHopGui(home.toString());
    Path file;
    try (Stream<Path> files = Files.list(folder)) {
      file = files.findFirst().orElseThrow();
    }
    byte[] content = Files.readAllBytes(file);
    crashed.close();
    assertFalse(Files.exists(file));
    Files.write(file, content);
    await(() -> !Files.exists(file));
    hopGui = openHopGui(home.toString());
    await(() -> hopGui.agents().size() == 1);
    assertNull(told.poll());
  }
}
