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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.apache.hop.core.Const;

/**
 * Redacts the values in the XML of a pipeline or workflow that have their name next to them, not
 * around them, such as the default value of a parameter:
 *
 * <pre>{@code
 * <parameter>
 *   <name>DB_PASSWORD</name>
 *   <default_value>...</default_value>
 * </parameter>
 * }</pre>
 *
 * <p>The value next to the name of a secret is redacted as a whole, unless it only refers to
 * variables, and so is an argument that a Shell action hides in its log. Of any other value, the
 * credentials in it are, such as {@code password=...} in an option of a driver. Every line stays
 * where it is.
 */
final class McpNamedValues {

  /** An element with only a text: its tag and that text; or the start or the end of another one. */
  private static final Pattern TOKEN =
      Pattern.compile("<([\\w.:-]+)(?:\\s[^>]*)?>([^<]*)</\\1>|<(/?)([\\w.:-]+)[^>]*>");

  /** The tag of a name, with what comes before "name" in it. */
  private static final Pattern NAME =
      Pattern.compile("(.*?)_?name|key|parameter|property|variable", Pattern.CASE_INSENSITIVE);

  /**
   * The tag of a value, with what comes before "value" in it. The value of a constant is in nullif,
   * and key_value is what a denormaliser looks for: a key.
   */
  private static final Pattern VALUE =
      Pattern.compile("(?!key_)(.*?)_?value|default|input|nullif|ifnull", Pattern.CASE_INSENSITIVE);

  /** Says of an argument of a Shell action that its log doesn't show it: Y or N. */
  private static final String HIDDEN = "hidden";

  /** The header of a hunk in a diff, with where it starts in the changed file. */
  private static final Pattern HUNK = Pattern.compile("@@ -\\d+(?:,\\d+)? \\+(\\d+)(?:,\\d+)? @@");

  /** A line of the file that the diff doesn't have. */
  private static final int NOT_IN_DIFF = -1;

  private final Predicate<String> secretName;
  private final UnaryOperator<String> redactCredentials;

  /**
   * @param secretName whether a name says that its value is a secret
   * @param redactCredentials a value without the credentials in it
   */
  McpNamedValues(Predicate<String> secretName, UnaryOperator<String> redactCredentials) {
    this.secretName = secretName;
    this.redactCredentials = redactCredentials;
  }

  /** The XML of a pipeline or workflow, or of a part of one, with its values redacted. */
  String redact(String xml) {
    List<Change> changes = new ArrayList<>();
    Deque<Siblings> open = new ArrayDeque<>();
    open.push(new Siblings(""));
    Matcher token = TOKEN.matcher(xml);
    while (token.find()) {
      if (token.group(1) != null) {
        open.element().add(token);
      } else if (!token.group(3).isEmpty()) {
        open.pop().redact(changes);
        if (open.isEmpty()) {
          // The end of an element that started before this part of a file
          open.push(new Siblings(""));
        }
      } else if (!token.group().endsWith("/>")) {
        open.push(new Siblings(token.group(4)));
      }
    }
    open.forEach(siblings -> siblings.redact(changes));

    changes.sort(Comparator.comparingInt(Change::start).reversed());
    StringBuilder redacted = new StringBuilder(xml);
    changes.forEach(change -> redacted.replace(change.start(), change.end(), change.text()));
    return redacted.toString();
  }

  /**
   * The lines of a diff with a value that is redacted: by their number, without their + or -. A
   * name can be further from its value than the lines around a change, so the rest of the file is
   * read too.
   *
   * @param file the file after the change
   */
  Map<Integer, String> redact(List<String> diff, String file) {
    List<String> lines = file.lines().toList();
    Side before = new Side();
    Side after = new Side();
    int next = 0;
    boolean inHunk = false;
    for (int i = 0; i < diff.size(); i++) {
      String line = diff.get(i);
      Matcher hunk = HUNK.matcher(line);
      if (hunk.lookingAt()) {
        int start = Math.min(Integer.parseInt(hunk.group(1)) - 1, lines.size());
        for (; next < start; next++) {
          before.add(NOT_IN_DIFF, lines.get(next));
          after.add(NOT_IN_DIFF, lines.get(next));
        }
        inHunk = true;
      } else if (inHunk && line.startsWith("-")) {
        before.add(i, line.substring(1));
      } else if (inHunk && line.startsWith("+")) {
        after.add(i, line.substring(1));
        next++;
      } else if (inHunk) {
        before.add(i, line);
        after.add(i, line);
        next++;
      }
    }
    for (; next < lines.size(); next++) {
      before.add(NOT_IN_DIFF, lines.get(next));
      after.add(NOT_IN_DIFF, lines.get(next));
    }

    Map<Integer, String> redacted = new HashMap<>();
    before.redact(redacted);
    after.redact(redacted);
    return redacted;
  }

  /** A text in place of another one. */
  private record Change(int start, int end, String text) {}

  /** The file before or after a change, with the numbers of its lines in the diff. */
  private final class Side {
    private final List<Integer> numbers = new ArrayList<>();
    private final List<String> lines = new ArrayList<>();

    void add(int number, String line) {
      numbers.add(number);
      lines.add(line);
    }

    void redact(Map<Integer, String> redacted) {
      String[] served = McpNamedValues.this.redact(String.join("\n", lines)).split("\n", -1);
      for (int i = 0; i < lines.size(); i++) {
        if (numbers.get(i) != NOT_IN_DIFF && !served[i].equals(lines.get(i))) {
          redacted.put(numbers.get(i), served[i]);
        }
      }
    }
  }

  /** The names and values in one element, which belong together. */
  private final class Siblings {

    /**
     * Whether this is a transform or action, which has many settings and a name of its own. Only
     * those called alike belong together, such as variable_name and variable_value.
     */
    private final boolean isPart;

    private final Set<String> secrets = new HashSet<>();
    private final List<Value> values = new ArrayList<>();

    Siblings(String element) {
      isPart = "transform".equals(element) || "action".equals(element);
    }

    /** An element with only a text. */
    void add(Matcher element) {
      String text = element.group(2);
      Matcher value = VALUE.matcher(element.group(1));
      if (value.matches()) {
        if (!text.isBlank()) {
          values.add(new Value(called(value), element.start(2), text));
        }
        return;
      }
      Matcher name = NAME.matcher(element.group(1));
      // A field called key is hardly ever a secret
      if (name.matches() && !"key".equalsIgnoreCase(text) && secretName.test(text)) {
        secrets.add(called(name));
      } else if (HIDDEN.equals(element.group(1)) && "Y".equals(text)) {
        secrets.add("");
      }
    }

    /** What comes before "name" or "value" in a tag. */
    private static String called(Matcher tag) {
      return StringUtils.defaultString(tag.group(1));
    }

    void redact(List<Change> changes) {
      for (Value value : values) {
        String redacted = isSecret(value) ? redactAll(value.xml()) : redactPart(value.xml());
        if (!redacted.equals(value.xml())) {
          changes.add(new Change(value.start(), value.start() + value.xml().length(), redacted));
        }
      }
    }

    private boolean isSecret(Value value) {
      return isPart
          ? !value.called().isEmpty() && secrets.contains(value.called())
          : !secrets.isEmpty();
    }
  }

  /** A value: what comes before "value" in its tag, where it starts and how it is written. */
  private record Value(String called, int start, String xml) {}

  /** What is shown for a secret: the same number of lines. */
  private static String redactAll(String xml) {
    return McpRedactor.isOnlyVariables(xml)
        ? xml
        : xml.replaceAll("[^\\r\\n]+", Matcher.quoteReplacement(McpRedactor.REDACTED));
  }

  private String redactPart(String xml) {
    String text = Const.unEscapeXml(xml);
    String redacted = redactCredentials.apply(text);
    return redacted.equals(text) ? xml : Const.escapeXml(redacted);
  }
}
