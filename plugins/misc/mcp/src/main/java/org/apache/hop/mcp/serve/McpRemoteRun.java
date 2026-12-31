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

import java.time.Duration;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.hop.core.exception.HopException;
import org.apache.hop.core.failure.FailureClassifier;
import org.apache.hop.core.logging.ILogChannel;
import org.apache.hop.core.variables.IVariables;
import org.apache.hop.core.variables.Variables;
import org.apache.hop.pipeline.PipelineMeta;
import org.apache.hop.pipeline.engine.IPipelineEngine;
import org.apache.hop.workflow.WorkflowMeta;
import org.apache.hop.workflow.engine.IWorkflowEngine;
import org.apache.hop.www.HopServerPipelineStatus;
import org.apache.hop.www.HopServerWorkflowStatus;
import org.apache.hop.www.RemoteHopServer;

/**
 * A pipeline or workflow on a Hop server: a remote engine of Hop sends it there and starts it. The
 * server records it under an id of its own, which it tells with the status. An older server
 * doesn't: then it is found in the execution information location by the id the server gave its
 * container.
 *
 * <p>The remote engines stop following a run once the server doesn't answer, as in a short cut of
 * the network, while it goes on there. This keeps asking, so that it is still known and can be
 * stopped, and doesn't wait long for a request that gets no answer.
 */
final class McpRemoteRun implements McpRuns.Engine {
  /** How long a server can be silent before what runs there isn't followed anymore. */
  static final Duration MAX_SILENCE = Duration.ofMinutes(10);

  private static final long ASK_MILLIS = 2000;
  private static final long ASK_WHILE_STOPPING_MILLIS = 200;
  private static final long LOOK_MILLIS = 300;
  private static final long STOP_MILLIS = 500;

  /** Where a log would start that has nothing yet: the status is asked for without it. */
  private static final int NO_LOG = Integer.MAX_VALUE;

  private static final Pattern HTTP_STATUS = Pattern.compile("HTTP Status (\\d{3})");

  /** What a pipeline and a workflow do each in their own way. */
  interface Flow {
    /** Send it to the server and get it ready there, as far as that can be done apart. */
    void send() throws HopException;

    /** Start it on the server, without waiting for its end. */
    void start() throws HopException;

    /** What the server calls it, or null as long as the server doesn't have it. */
    String containerId();

    /** The id of its execution, or null when the server doesn't tell. */
    String executionId(RemoteHopServer server, IVariables variables) throws Exception;

    /** Whether it has ended there, or the server doesn't know it anymore. */
    boolean hasEnded(RemoteHopServer server, IVariables variables) throws Exception;

    void stop(RemoteHopServer server, IVariables variables) throws Exception;
  }

  private final Flow flow;
  private final RemoteHopServer server;
  private final IVariables variables;
  private final McpExecutionTools executions;
  private final String location;
  private final String filename;
  private final ILogChannel log;

  /** The executions in the location that are of something else, also as told by a late answer. */
  private final Set<String> others = ConcurrentHashMap.newKeySet();

  private volatile String id;
  private volatile boolean started;
  private volatile boolean stopRequested;
  private volatile boolean ended;

  /**
   * @param flow what to run
   * @param server where it runs
   * @param variables what resolves the variables in the settings of the server, such as the engine
   * @param executions what reads the execution information locations
   * @param location the location that shows what the server records
   * @param filename the file of the project it is, which the server doesn't record
   * @param log where is logged what goes wrong
   */
  McpRemoteRun(
      Flow flow,
      RemoteHopServer server,
      IVariables variables,
      McpExecutionTools executions,
      String location,
      String filename,
      ILogChannel log) {
    this.flow = flow;
    this.server = server;
    // A copy, as the engine keeps the lock on its own for as long as it asks the server itself
    this.variables = new Variables();
    this.variables.copyFrom(variables);
    this.executions = executions;
    this.location = location;
    this.filename = filename;
    this.log = log;
  }

  @Override
  public String id() {
    return id;
  }

  @Override
  public boolean isRecorded() {
    return id != null;
  }

  @Override
  public String whyGivenUp(Duration waited) {
    if (!started) {
      return "Hop server '"
          + server.getName()
          + "' didn't start it within "
          + waited.toSeconds()
          + " seconds. A slow server can need another attempt";
    }
    return "execution information location '"
        + location
        + "' didn't show it within "
        + waited.toSeconds()
        + " seconds. That has to be one that shows what the Hop server records, such as a Remote"
        + " location on that server. It ran there until now, or has ended";
  }

  @Override
  public void run() throws HopException {
    try {
      requireServer();
      requireLocation();
      try {
        flow.send();
        if (stopRequested) {
          throw new HopException("It was stopped before it started");
        }
        flow.start();
        started = true;
      } catch (HopException | RuntimeException e) {
        if (flow.containerId() != null) {
          // It can run there, when only the answer got lost
          askToStop(true);
          // A server records what it couldn't get ready as well, with the reason
          find();
        }
        throw e;
      }
      find();
      follow();
    } finally {
      ended = true;
    }
  }

  /** Nothing is sent to a server that doesn't answer, or refuses the user name and password. */
  private void requireServer() throws HopException {
    try {
      executions.serverWait().ask(server, () -> server.requestServerStatus(variables));
    } catch (McpServerWait.SilentServerException e) {
      throw new McpRuns.NotStartedException(e.getMessage(), e);
    } catch (Exception e) {
      Matcher status = HTTP_STATUS.matcher(ExceptionUtils.getStackTrace(e));
      throw new McpRuns.NotStartedException(
          "Hop server '"
              + server.getName()
              + "' "
              + (status.find()
                  ? "answers with HTTP status " + status.group(1)
                  : "can't be reached [" + FailureClassifier.classify(e) + "]")
              + ": the log of this server says more",
          e);
    }
  }

  /** Nothing is run that nobody can tell the outcome of. */
  private void requireLocation() throws HopException {
    try {
      executions.requireLocation(location);
    } catch (HopException e) {
      throw new McpRuns.NotStartedException(e.getMessage().trim(), e);
    }
  }

  /** Look for what the server recorded, until it is there or whoever waits for it gives up. */
  private void find() {
    Exception failure = null;
    while (id == null && !stopRequested) {
      long start = System.nanoTime();
      try {
        String found = recorded();
        if (found != null) {
          executions.sent(found, filename);
          id = found;
          return;
        }
      } catch (Exception e) {
        failure = e;
      }
      // A slow location is given as much rest as it takes to look
      long took = Duration.ofNanos(System.nanoTime() - start).toMillis();
      pause(Math.max(LOOK_MILLIS, took));
    }
    if (id == null && failure != null) {
      log.logError(
          "Unable to look for container '" + flow.containerId() + "' in '" + location + "'",
          failure);
    }
  }

  /** The id of its execution once the location shows it, or null. */
  private String recorded() throws HopException {
    String told = executions.serverWait().ask(server, () -> flow.executionId(server, variables));
    if (told == null) {
      return executions.findContainer(location, flow.containerId(), others);
    }
    return executions.shows(location, told, Duration.ZERO) ? told : null;
  }

  /** Ask the server until it has ended there. */
  private void follow() throws HopException {
    long silentSince = 0;
    boolean silent = false;
    while (true) {
      try {
        if (executions.serverWait().ask(server, () -> flow.hasEnded(server, variables))) {
          return;
        }
        if (silent) {
          log.logBasic("Hop server '" + server.getName() + "' answers again");
        }
        silent = false;
      } catch (Exception e) {
        long now = System.nanoTime();
        if (!silent) {
          silent = true;
          silentSince = now;
          log.logError(
              "Hop server '"
                  + server.getName()
                  + "' doesn't tell how execution "
                  + id
                  + " goes: it is asked until it does",
              e);
        } else if (now - silentSince > MAX_SILENCE.toNanos()) {
          throw new HopException(
              "Hop server '"
                  + server.getName()
                  + "' didn't answer for "
                  + MAX_SILENCE.toMinutes()
                  + " minutes. It isn't asked anymore how the execution goes, which can still run"
                  + " there",
              e);
        }
      }
      pause(stopRequested ? ASK_WHILE_STOPPING_MILLIS : ASK_MILLIS);
    }
  }

  /**
   * Ask the server to stop it, again until it has ended there: a server that doesn't answer may
   * later, and one forgets a stop that comes while it starts a pipeline or workflow.
   */
  @Override
  public void stop() {
    synchronized (this) {
      if (stopRequested) {
        return;
      }
      stopRequested = true;
      notifyAll();
    }
    boolean answered = true;
    while (!ended) {
      if (flow.containerId() != null) {
        answered = askToStop(answered);
      }
      pause(STOP_MILLIS);
    }
  }

  /**
   * Ask the server once to stop it.
   *
   * @param logs whether to log that it couldn't be asked
   * @return whether the server answered
   */
  private boolean askToStop(boolean logs) {
    try {
      executions
          .serverWait()
          .ask(
              server,
              () -> {
                flow.stop(server, variables);
                return null;
              });
      return true;
    } catch (Exception e) {
      if (logs) {
        log.logError(
            "Unable to stop execution " + id + " on Hop server '" + server.getName() + "'", e);
      }
      return false;
    }
  }

  /** Wait, but not until the end when it has to be stopped meanwhile. */
  private void pause(long millis) {
    try {
      synchronized (this) {
        if (!stopRequested) {
          wait(millis);
          return;
        }
      }
      Thread.sleep(millis);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  /** A pipeline, with the remote engine of Hop. */
  record PipelineFlow(IPipelineEngine<PipelineMeta> pipeline) implements Flow {
    @Override
    public void send() throws HopException {
      pipeline.prepareExecution();
    }

    @Override
    public void start() throws HopException {
      pipeline.startThreads();
    }

    @Override
    public String containerId() {
      return pipeline.getContainerId();
    }

    @Override
    public String executionId(RemoteHopServer server, IVariables variables) throws Exception {
      return status(server, variables).getExecutionId();
    }

    @Override
    public boolean hasEnded(RemoteHopServer server, IVariables variables) throws Exception {
      HopServerPipelineStatus status = status(server, variables);
      return status.getStatusDescription() == null || status.isFinished() || status.isStopped();
    }

    private HopServerPipelineStatus status(RemoteHopServer server, IVariables variables)
        throws Exception {
      return server.requestPipelineStatus(variables, name(), containerId(), NO_LOG);
    }

    @Override
    public void stop(RemoteHopServer server, IVariables variables) throws Exception {
      server.requestStopPipeline(variables, name(), containerId());
    }

    private String name() {
      return pipeline.getPipelineMeta().getName();
    }
  }

  /** A workflow, with the remote engine of Hop. */
  record WorkflowFlow(IWorkflowEngine<WorkflowMeta> workflow) implements Flow {
    @Override
    public void send() {
      // The engine does it when it starts
    }

    /** The engine only returns when it doesn't follow the workflow anymore. */
    @Override
    public void start() throws HopException {
      CompletableFuture<Boolean> started = new CompletableFuture<>();
      workflow.addExecutionStartedListener(engine -> started.complete(true));
      Thread thread =
          new Thread(
              () -> {
                try {
                  workflow.startExecution();
                } finally {
                  started.complete(false);
                }
              },
              "mcp-remote-workflow");
      thread.setDaemon(true);
      thread.start();
      if (!started.join()) {
        throw new HopException(
            "The workflow wasn't started on the Hop server: what is logged before this says why");
      }
    }

    @Override
    public String containerId() {
      return workflow.getContainerId();
    }

    @Override
    public String executionId(RemoteHopServer server, IVariables variables) throws Exception {
      return status(server, variables).getExecutionId();
    }

    @Override
    public boolean hasEnded(RemoteHopServer server, IVariables variables) throws Exception {
      HopServerWorkflowStatus status = status(server, variables);
      return status.getStatusDescription() == null || status.isFinished() || status.isStopped();
    }

    private HopServerWorkflowStatus status(RemoteHopServer server, IVariables variables)
        throws Exception {
      return server.requestWorkflowStatus(variables, name(), containerId(), NO_LOG);
    }

    @Override
    public void stop(RemoteHopServer server, IVariables variables) throws Exception {
      server.requestStopWorkflow(variables, name(), containerId());
    }

    private String name() {
      return workflow.getWorkflowMeta().getName();
    }
  }
}
