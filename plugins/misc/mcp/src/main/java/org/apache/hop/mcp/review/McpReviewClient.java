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

import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema.Implementation;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.net.ConnectException;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.commons.lang3.StringUtils;
import org.apache.hop.core.exception.HopException;
import org.apache.hop.core.logging.ILogChannel;
import org.apache.hop.core.variables.IVariables;
import org.apache.hop.mcp.serve.McpProposalReview;

/**
 * The side of {@code hop mcp serve}: when a person has the same project open in Hop GUI and looks
 * at proposals there, it tells Hop GUI the proposals of its client and carries out what the person
 * decides. It keeps looking, so Hop GUI can be opened and closed at any moment.
 */
public final class McpReviewClient implements AutoCloseable {
  private static final long LOOK_MILLIS = 2000;

  private final Path folder;
  private final long lookMillis;
  private final String projectHome;
  private final String configuration;
  private final McpProposalReview review;
  private final ILogChannel log;

  /** Tells Hop GUI, so that nobody who proposes something waits for it. Not once it is closed. */
  private final ExecutorService teller =
      new ThreadPoolExecutor(
          1,
          1,
          0,
          TimeUnit.SECONDS,
          new LinkedBlockingQueue<>(),
          task -> daemon(task, "mcp-review-tell"),
          new ThreadPoolExecutor.DiscardPolicy());

  private final AtomicBoolean toTell = new AtomicBoolean();

  private volatile String client;
  private volatile boolean closed;
  private Socket socket;
  private Writer writer;

  /**
   * @param projectHome the home of the project whose files are proposed
   * @param variables to find the home with
   * @param configuration the name of the MCP configuration that is served
   * @param review the proposals of the client
   * @param log where is logged when Hop GUI is found and what is decided there
   */
  public McpReviewClient(
      String projectHome,
      IVariables variables,
      String configuration,
      McpProposalReview review,
      ILogChannel log)
      throws HopException {
    this(
        McpReviewAddress.folder(),
        LOOK_MILLIS,
        McpReviewAddress.home(projectHome, variables),
        configuration,
        review,
        log);
  }

  McpReviewClient(
      Path folder,
      long lookMillis,
      String projectHome,
      String configuration,
      McpProposalReview review,
      ILogChannel log) {
    this.folder = folder;
    this.lookMillis = lookMillis;
    this.projectHome = projectHome;
    this.configuration = configuration;
    this.review = review;
    this.log = log;
  }

  /** Look for Hop GUI from now on, in a thread of its own. */
  public void start() {
    daemon(this::run, "mcp-review").start();
  }

  private static Thread daemon(Runnable task, String name) {
    Thread thread = new Thread(task, name);
    thread.setDaemon(true);
    return thread;
  }

  /**
   * The same tools, which tell what the MCP client calls itself, to show whose proposals they are.
   */
  public List<SyncToolSpecification> naming(List<SyncToolSpecification> tools) {
    return tools.stream()
        .map(
            tool ->
                new SyncToolSpecification(
                    tool.tool(),
                    (exchange, request) -> {
                      Implementation info = exchange.getClientInfo();
                      setClient(info == null ? null : info.name() + " " + info.version());
                      return tool.callHandler().apply(exchange, request);
                    }))
        .toList();
  }

  void setClient(String client) {
    if (!StringUtils.equals(this.client, client)) {
      this.client = client;
      tellProposals();
    }
  }

  private void run() {
    while (!closed) {
      List<McpReviewAddress.Published> found = McpReviewAddress.find(folder, projectHome);
      if (!found.isEmpty()) {
        talkTo(found.get(0));
      }
      pause();
    }
  }

  /** Until either side ends it. */
  private void talkTo(McpReviewAddress.Published published) {
    McpReviewAddress address = published.address();
    try (Socket connected = new Socket(InetAddress.getLoopbackAddress(), address.port());
        BufferedReader reader =
            new BufferedReader(
                new InputStreamReader(connected.getInputStream(), StandardCharsets.UTF_8));
        Writer out = new OutputStreamWriter(connected.getOutputStream(), StandardCharsets.UTF_8)) {
      McpReviewMessages.write(
          out, new McpReviewMessages.Hello(address.serveToken(), configuration));
      if (!isHopGui(address, connected, reader)) {
        deleteQuietly(published.file());
        return;
      }
      synchronized (this) {
        if (closed) {
          return;
        }
        socket = connected;
        writer = out;
      }
      review.start(this::tellProposals);
      tellProposals();
      log.logBasic("Hop GUI shows the proposals");
      for (String line = reader.readLine(); line != null; line = reader.readLine()) {
        decide(McpReviewMessages.parse(line, McpReviewMessages.Decision.class));
      }
    } catch (ConnectException e) {
      // That Hop GUI didn't end well
      deleteQuietly(published.file());
    } catch (IOException e) {
      log.logDebug("The connection with Hop GUI ended: " + e.getMessage());
    } finally {
      stopTelling();
    }
  }

  /** Whether it is Hop GUI that listens there, and not a program that took the port after it. */
  private static boolean isHopGui(McpReviewAddress address, Socket connected, Reader reader)
      throws IOException {
    connected.setSoTimeout(McpReviewMessages.HELLO_MILLIS);
    McpReviewMessages.Hello hello = McpReviewMessages.readHello(reader);
    connected.setSoTimeout(0);
    return hello != null && McpReviewAddress.isRight(address.guiToken(), hello.token());
  }

  private void stopTelling() {
    boolean told;
    synchronized (this) {
      told = writer != null;
      socket = null;
      writer = null;
    }
    review.stop();
    if (told && !closed) {
      log.logBasic("Hop GUI doesn't show the proposals anymore");
    }
  }

  private void decide(McpReviewMessages.Decision decision) {
    String error = null;
    try {
      review.decide(decision.id(), decision.apply());
      log.logBasic(
          "A person "
              + (decision.apply() ? "applied" : "rejected")
              + " proposal "
              + decision.id()
              + " in Hop GUI");
    } catch (HopException | RuntimeException e) {
      // HopException wraps its message in line breaks
      error = StringUtils.defaultIfBlank(StringUtils.strip(e.getMessage()), e.toString());
    }
    McpReviewMessages.Answer answer = new McpReviewMessages.Answer(decision.id(), error);
    teller.execute(() -> say(new McpReviewMessages.FromServe(null, null, answer)));
  }

  /** Once for all that changed until it is told. */
  private void tellProposals() {
    if (toTell.compareAndSet(false, true)) {
      teller.execute(
          () -> {
            toTell.set(false);
            List<McpReviewedProposal> proposals =
                review.proposals().stream().map(McpReviewMessages::toProposal).toList();
            say(new McpReviewMessages.FromServe(client, proposals, null));
          });
    }
  }

  private void say(McpReviewMessages.FromServe message) {
    Writer current;
    synchronized (this) {
      current = writer;
    }
    if (current == null) {
      return;
    }
    try {
      McpReviewMessages.write(current, message);
    } catch (IOException e) {
      // The thread that reads finds out as well
      log.logDebug("Unable to tell Hop GUI about the proposals: " + e.getMessage());
    }
  }

  private synchronized void pause() {
    try {
      if (!closed) {
        wait(lookMillis);
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      closed = true;
    }
  }

  private static void deleteQuietly(Path file) {
    try {
      Files.deleteIfExists(file);
    } catch (IOException e) {
      // It is tried again
    }
  }

  @Override
  public synchronized void close() {
    closed = true;
    notifyAll();
    teller.shutdownNow();
    if (socket != null) {
      try {
        socket.close();
      } catch (IOException e) {
        // It is gone either way
      }
    }
  }
}
