/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.apache.hop.mcp.serve;

import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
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
import org.apache.hop.core.encryption.Encr;
import org.apache.hop.core.exception.HopException;
import org.apache.hop.core.failure.FailureCategory;
import org.apache.hop.core.failure.FailureClassifier;
import org.apache.hop.core.variables.IVariables;
import org.apache.hop.metadata.api.IHopMetadata;
import org.apache.hop.metadata.api.IHopMetadataProvider;

/**
 * The connections of the project, for the tools that reach other systems.
 *
 * <p>What such a tool calls can hang, as on a server that doesn't answer. It gets a thread of its
 * own, and the call doesn't wait for it for long. What went wrong is told without the exceptions
 * around it and without the secrets in it.
 */
final class McpConnections {
  /** How long a call waits. Hop gives a database 30 seconds to connect. */
  static final Duration WAIT = Duration.ofSeconds(45);

  /** The most that are checked at the same time, together with what hangs. */
  static final int MAX_AT_ONCE = 4;

  static final String DATABASE = "rdbms";

  private static final int MAX_TEXT_CHARACTERS = 2_000;

  /** How the client for a Hop server says that the server refuses the user name or password. */
  private static final Pattern LOGIN_REFUSED = Pattern.compile("HTTP Status 40[13]\\b");

  private final IVariables variables;
  private final IHopMetadataProvider metadataProvider;
  private final McpRedactor redactor;
  private final Duration wait;
  private final Semaphore atOnce = new Semaphore(MAX_AT_ONCE);

  /**
   * @param variables the variables of the active project
   * @param metadataProvider the metadata of the active project, with its connections
   * @param redactor what keeps secrets out
   * @param wait how long a call waits
   */
  McpConnections(
      IVariables variables,
      IHopMetadataProvider metadataProvider,
      McpRedactor redactor,
      Duration wait) {
    this.variables = variables;
    this.metadataProvider = metadataProvider;
    this.redactor = redactor;
    this.wait = wait;
  }

  long waitSeconds() {
    return wait.toSeconds();
  }

  /**
   * A connection as it is saved in the project.
   *
   * @param type the key of its metadata type, for the message when there is no such connection
   */
  <T extends IHopMetadata> T load(Class<T> metadataClass, String type, String name)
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

  /**
   * The values to keep out of what is told about a connection.
   *
   * @param password its password, which isn't in a variable when it is saved with the connection;
   *     null when it has none
   */
  Set<String> secrets(String password) {
    Set<String> secrets = redactor.secretValues(variables);
    String value = Encr.decryptPasswordOptionallyEncrypted(variables.resolve(password));
    if (StringUtils.isNotBlank(value)) {
      secrets.add(value);
    }
    return secrets;
  }

  /** Call something in a thread of its own. When it takes too long, it is asked to give up. */
  <T> T call(Callable<T> call) throws HopException, TimeoutException, ExecutionException {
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

  /** What kind of problem a connection has. */
  static FailureCategory category(Throwable failure) {
    return LOGIN_REFUSED.matcher(ExceptionUtils.getStackTrace(failure)).find()
        ? FailureCategory.AUTHENTICATION
        : FailureClassifier.classify(failure);
  }

  /**
   * What went wrong, without the exceptions around it: what the database answered, and what is
   * below that, or else what everything started with.
   */
  static String reason(Throwable failure) {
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

  /** A text of another system as it is served: without secrets, and not too long. */
  String served(String text, Set<String> secrets) {
    return StringUtils.abbreviate(
        redactor.redactLog(StringUtils.defaultString(text).trim(), secrets), MAX_TEXT_CHARACTERS);
  }
}
