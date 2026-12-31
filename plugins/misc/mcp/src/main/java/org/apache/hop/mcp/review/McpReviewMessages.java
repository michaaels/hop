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

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.util.List;
import org.apache.hop.core.json.HopJson;

/**
 * What {@code hop mcp serve} and Hop GUI tell each other, one JSON object on each line.
 *
 * <p>Both start with a {@link Hello}. After that {@code hop mcp serve} tells all its proposals each
 * time they change and answers each decision, and Hop GUI sends decisions.
 */
final class McpReviewMessages {
  /** How long the other side has to say hello. */
  static final int HELLO_MILLIS = 5000;

  /** The most characters of a hello, as anybody on this computer can say something. */
  private static final int MAX_HELLO = 10_000;

  private static final ObjectMapper JSON = HopJson.newMapper();

  private McpReviewMessages() {}

  /**
   * The first message of both.
   *
   * @param token what tells that it has read the {@link McpReviewAddress}
   * @param configuration the MCP configuration that {@code hop mcp serve} serves
   */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  @JsonIgnoreProperties(ignoreUnknown = true)
  record Hello(String token, String configuration) {}

  /**
   * What {@code hop mcp serve} says.
   *
   * @param client what the MCP client calls itself, once that is known
   * @param proposals all proposals that wait for a decision, or null when they didn't change
   * @param answer how a decision went, or null
   */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  @JsonIgnoreProperties(ignoreUnknown = true)
  record FromServe(String client, List<McpReviewedProposal> proposals, Answer answer) {}

  /** What a person decides: to apply a proposal, or to reject it. */
  @JsonIgnoreProperties(ignoreUnknown = true)
  record Decision(String id, boolean apply) {}

  /**
   * How a decision went.
   *
   * @param error why it couldn't be carried out, or null when it was
   */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  @JsonIgnoreProperties(ignoreUnknown = true)
  record Answer(String id, String error) {}

  static void write(Writer writer, Object message) throws IOException {
    writer.write(JSON.writeValueAsString(message));
    writer.write('\n');
    writer.flush();
  }

  static <T> T parse(String line, Class<T> type) throws IOException {
    return JSON.readValue(line, type);
  }

  /** What the other side starts with, or null when that isn't a hello. */
  static Hello readHello(Reader reader) throws IOException {
    StringBuilder line = new StringBuilder();
    for (int next = reader.read(); next >= 0 && next != '\n'; next = reader.read()) {
      if (line.length() == MAX_HELLO) {
        return null;
      }
      line.append((char) next);
    }
    try {
      return JSON.readValue(line.toString(), Hello.class);
    } catch (IOException e) {
      return null;
    }
  }

  /** A proposal as {@code get_proposal} gives it. */
  static McpReviewedProposal toProposal(Object served) {
    return JSON.convertValue(served, McpReviewedProposal.class);
  }
}
