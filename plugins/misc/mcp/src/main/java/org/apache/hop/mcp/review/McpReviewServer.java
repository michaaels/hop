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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.apache.hop.core.exception.HopException;
import org.apache.hop.core.logging.ILogChannel;

/**
 * The side of Hop GUI: every {@code hop mcp serve} that runs for the open project on this computer
 * connects to it, tells the proposals of its agent and carries out what the person decides.
 *
 * <p>It listens on the loopback address, and only hears who has read the file of its {@link
 * McpReviewAddress}.
 */
final class McpReviewServer implements AutoCloseable {

  /** What has to know what the agents say. It is called in a thread of the connection. */
  interface Listener {
    /** An agent came or went, or has other proposals. */
    void changed();

    /**
     * A decision was carried out, or couldn't be.
     *
     * @param error why it couldn't be, or null
     */
    void decided(McpReviewedProposal proposal, boolean applied, String error);
  }

  private final Path folder;
  private final String projectHome;
  private final Listener listener;
  private final ILogChannel log;
  private final List<Agent> agents = new CopyOnWriteArrayList<>();

  private McpReviewAddress address;
  private Path file;
  private ServerSocket serverSocket;

  McpReviewServer(Path folder, String projectHome, Listener listener, ILogChannel log) {
    this.folder = folder;
    this.projectHome = projectHome;
    this.listener = listener;
    this.log = log;
  }

  void start() throws HopException {
    try {
      serverSocket = new ServerSocket(0, 0, InetAddress.getLoopbackAddress());
      address = McpReviewAddress.of(serverSocket.getLocalPort(), projectHome);
      file = address.publish(folder);
    } catch (IOException e) {
      close();
      throw new HopException("Unable to listen for AI agents", e);
    }
    inThread("mcp-review-accept", this::accept);
  }

  /** The agents that are connected, each with its proposals. */
  List<Agent> agents() {
    return List.copyOf(agents);
  }

  private void accept() {
    while (!serverSocket.isClosed()) {
      try {
        Socket socket = serverSocket.accept();
        inThread("mcp-review-agent", () -> listenTo(socket));
      } catch (SocketException e) {
        // Closed
      } catch (IOException e) {
        log.logError("Unable to hear an AI agent", e);
      }
    }
  }

  private static void inThread(String name, Runnable task) {
    Thread thread = new Thread(task, name);
    thread.setDaemon(true);
    thread.start();
  }

  private void listenTo(Socket socket) {
    Agent agent = null;
    try (socket;
        BufferedReader reader =
            new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        Writer writer = new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8)) {
      socket.setSoTimeout(McpReviewMessages.HELLO_MILLIS);
      McpReviewMessages.Hello hello = McpReviewMessages.readHello(reader);
      if (hello == null || !McpReviewAddress.isRight(address.serveToken(), hello.token())) {
        log.logBasic("Refused a connection without the token of this Hop GUI");
        return;
      }
      socket.setSoTimeout(0);
      agent = new Agent(hello.configuration(), socket, writer);
      agents.add(agent);
      if (serverSocket.isClosed()) {
        // That was too late for close() to end this connection
        return;
      }
      McpReviewMessages.write(writer, new McpReviewMessages.Hello(address.guiToken(), null));
      for (String line = reader.readLine(); line != null; line = reader.readLine()) {
        agent.hear(McpReviewMessages.parse(line, McpReviewMessages.FromServe.class));
      }
    } catch (IOException e) {
      log.logDebug("The connection with an AI agent ended: " + e.getMessage());
    } finally {
      if (agent != null) {
        agents.remove(agent);
        listener.changed();
      }
    }
  }

  @Override
  public void close() {
    try {
      if (serverSocket != null) {
        serverSocket.close();
      }
      for (Agent agent : agents) {
        agent.socket.close();
      }
      if (file != null) {
        Files.deleteIfExists(file);
      }
    } catch (IOException e) {
      log.logError("Unable to stop listening for AI agents", e);
    }
  }

  /** An agent that is connected, by the {@code hop mcp serve} it started. */
  final class Agent {
    private final String configuration;
    private final Socket socket;
    private final Writer writer;
    private volatile String client;
    private volatile List<McpReviewedProposal> proposals = List.of();

    private volatile McpReviewedProposal decided;
    private volatile boolean applied;

    private Agent(String configuration, Socket socket, Writer writer) {
      this.configuration = configuration;
      this.socket = socket;
      this.writer = writer;
    }

    /** What the agent calls itself, or null as long as it hasn't used a tool. */
    String client() {
      return client;
    }

    /** The MCP configuration it uses. */
    String configuration() {
      return configuration;
    }

    /** The proposals that wait for a decision, oldest first. */
    List<McpReviewedProposal> proposals() {
      return proposals;
    }

    /** Whether it still has to answer the last decision. */
    boolean isDeciding() {
      return decided != null;
    }

    private void hear(McpReviewMessages.FromServe message) {
      if (message.proposals() != null) {
        client = message.client();
        proposals = List.copyOf(message.proposals());
        listener.changed();
      }
      McpReviewedProposal answered = decided;
      if (message.answer() != null && answered != null) {
        decided = null;
        listener.decided(answered, applied, message.answer().error());
      }
    }

    /** Have the agent's server carry out what the person decided. The listener gets the answer. */
    void decide(McpReviewedProposal proposal, boolean apply) throws HopException {
      decided = proposal;
      applied = apply;
      try {
        McpReviewMessages.write(writer, new McpReviewMessages.Decision(proposal.id(), apply));
      } catch (IOException e) {
        decided = null;
        throw new HopException("Unable to reach the AI agent", e);
      }
    }
  }
}
