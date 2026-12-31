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
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.hop.core.exception.HopException;
import org.apache.hop.core.failure.FailureCategory;
import org.apache.hop.core.failure.FailureClassifier;
import org.apache.hop.core.variables.IVariables;
import org.apache.hop.www.RemoteHopServer;

/**
 * Waits for the answers of a Hop server, but not for long when it is gone.
 *
 * <p>The client Hop has for its servers waits for up to three minutes when nothing comes back at
 * all, as behind a connection that is down. What is given up on here goes on in a thread of its own
 * until that client gives up as well.
 */
final class McpServerWait {
  /** How long a server gets to answer. */
  static final Duration ANSWER_WAIT = Duration.ofSeconds(15);

  private final IVariables variables;
  private final Duration wait;

  /**
   * @param variables what resolves the variables in the settings of a server
   * @param wait how long a server gets to answer
   */
  McpServerWait(IVariables variables, Duration wait) {
    this.variables = variables;
    this.wait = wait;
  }

  /** Gives a Hop server. */
  @FunctionalInterface
  interface ServerSupplier {
    RemoteHopServer get() throws HopException;
  }

  /** A server doesn't answer, which says nothing about what runs there. */
  static final class SilentServerException extends HopException {
    private SilentServerException(RemoteHopServer server) {
      super("Hop server '" + server.getName() + "' doesn't answer");
    }

    private SilentServerException(RemoteHopServer server, HopException unreachable) {
      super("Hop server '" + server.getName() + "' can't be reached", unreachable);
    }

    /** Without the cause, and the line breaks Hop puts around a message. */
    @Override
    public String getMessage() {
      return getSuperMessage().trim();
    }
  }

  /** Ask a server something it answers at once, such as for a status. */
  <T> T ask(RemoteHopServer server, Callable<T> request) throws HopException {
    try {
      return answer(started(request));
    } catch (TimeoutException e) {
      throw new SilentServerException(server);
    }
  }

  /**
   * Read something from a server that can take long, such as a list of many executions. It is
   * waited for as long as the server answers when it is asked for its status.
   *
   * @param server gives the server, which is only needed when it takes long
   */
  <T> T read(ServerSupplier server, Callable<T> request) throws HopException {
    FutureTask<T> task = started(request);
    while (true) {
      try {
        return answer(task);
      } catch (TimeoutException e) {
        RemoteHopServer slow = server.get();
        ask(slow, () -> slow.requestServerStatus(variables));
      } catch (HopException e) {
        // Refused at once, such as when this computer knows that its network is down
        if (FailureClassifier.classify(e) == FailureCategory.CONNECTIVITY) {
          throw new SilentServerException(server.get(), e);
        }
        throw e;
      }
    }
  }

  private static <T> FutureTask<T> started(Callable<T> request) {
    FutureTask<T> task = new FutureTask<>(request);
    Thread thread = new Thread(task, "mcp-server-wait");
    thread.setDaemon(true);
    thread.start();
    return task;
  }

  private <T> T answer(FutureTask<T> task) throws HopException, TimeoutException {
    try {
      return task.get(wait.toNanos(), TimeUnit.NANOSECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new HopException("Interrupted while a Hop server was asked", e);
    } catch (ExecutionException e) {
      if (e.getCause() instanceof HopException failure) {
        throw failure;
      }
      throw new HopException("Unable to ask a Hop server", e.getCause());
    }
  }
}
