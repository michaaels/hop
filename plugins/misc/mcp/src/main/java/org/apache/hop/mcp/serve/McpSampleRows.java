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

import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.apache.commons.lang3.StringUtils;
import org.apache.hop.core.exception.HopException;
import org.apache.hop.core.row.IRowMeta;
import org.apache.hop.core.row.IValueMeta;
import org.apache.hop.core.row.RowBuffer;
import org.apache.hop.core.util.CredentialRedactor;
import org.apache.hop.execution.ExecutionData;
import org.apache.hop.execution.ExecutionDataBuilder;
import org.apache.hop.execution.ExecutionDataSetMeta;
import org.apache.hop.execution.ExecutionType;
import org.apache.hop.execution.IExecutionInfoLocation;

/**
 * The rows that the execution data profile of a run configuration kept of what each transform of a
 * pipeline wrote, such as the first ones, or those with the lowest value of a field.
 */
final class McpSampleRows {
  /** The most characters that are given of one transform. */
  static final int MAX_CHARACTERS = 100_000;

  /** The most characters of one value: the rest of a longer one is cut off. */
  static final int MAX_VALUE_CHARACTERS = 1_000;

  /**
   * A set of rows.
   *
   * @param about which transform wrote them, and which of its rows they are
   * @param rows the rows, with their fields
   */
  private record Sample(ExecutionDataSetMeta about, RowBuffer rows) {
    List<IValueMeta> fields() {
      IRowMeta fields = rows.getRowMeta();
      return fields == null ? List.of() : fields.getValueMetaList();
    }
  }

  /** The samples of each transform, by its name. */
  private final Map<String, List<Sample>> samples;

  private McpSampleRows(Map<String, List<Sample>> samples) {
    this.samples = samples;
  }

  /**
   * Read the samples of an execution.
   *
   * @param location where it is recorded
   * @param id the id of the execution, which is one of a pipeline
   */
  static McpSampleRows read(IExecutionInfoLocation location, String id) throws HopException {
    // The local engine keeps the samples of all transforms together, others those of each one
    List<ExecutionData> parts = new ArrayList<>();
    add(parts, location.getExecutionData(id, ExecutionDataBuilder.ALL_TRANSFORMS));
    if (parts.isEmpty()) {
      add(parts, location.getExecutionData(id, null));
    }
    List<String> transforms =
        parts.isEmpty() ? location.findChildIds(ExecutionType.Pipeline, id) : null;
    if (transforms != null) {
      for (String transform : transforms.stream().limit(McpExecutionTools.MAX_PARTS).toList()) {
        add(parts, location.getExecutionData(id, transform));
      }
    }
    Map<String, Sample> byKey = new TreeMap<>();
    for (ExecutionData part : parts) {
      part.getDataSets()
          .forEach(
              (key, rows) -> {
                ExecutionDataSetMeta about = part.getSetMetaData().get(key);
                if (about != null && about.getName() != null) {
                  byKey.put(key, new Sample(about, rows));
                }
              });
    }
    return new McpSampleRows(
        byKey.values().stream()
            .collect(
                Collectors.groupingBy(
                    sample -> sample.about().getName(), TreeMap::new, Collectors.toList())));
  }

  private static void add(List<ExecutionData> parts, ExecutionData part) {
    if (part != null && !part.getDataSets().isEmpty()) {
      parts.add(part);
    }
  }

  /** The transforms there are samples of, by name. */
  List<String> transforms() {
    return List.copyOf(samples.keySet());
  }

  /** The fields there are in the samples of a transform, one of {@link #transforms()}. */
  List<String> fields(String transform) {
    return samples.get(transform).stream()
        .flatMap(sample -> sample.fields().stream())
        .map(IValueMeta::getName)
        .distinct()
        .toList();
  }

  /** What there is of each transform, without the rows. */
  List<Map<String, Object>> overview() {
    List<Map<String, Object>> transforms = new ArrayList<>();
    samples.forEach(
        (name, ofTransform) -> {
          // A data profile has up to twelve samples of each field: only the field is named here
          List<Map<String, Object>> ofRows = new ArrayList<>();
          Set<String> profiled = new LinkedHashSet<>();
          for (Sample sample : ofTransform) {
            if (sample.about().getFieldName() == null) {
              ofRows.add(about(sample));
            } else {
              profiled.add(sample.about().getFieldName());
            }
          }
          Map<String, Object> transform = new LinkedHashMap<>();
          transform.put("name", name);
          transform.put("samples", ofRows);
          if (!profiled.isEmpty()) {
            transform.put("profiled", profiled);
          }
          transforms.add(transform);
        });
    return transforms;
  }

  private static Map<String, Object> about(Sample sample) {
    Map<String, Object> about = new LinkedHashMap<>();
    about.put("description", sample.about().getDescription());
    about.put("copy", sample.about().getCopyNr());
    about.put("total", sample.rows().size());
    return about;
  }

  /**
   * The samples of a transform with their rows, as far as they fit.
   *
   * @param transform its name, one of {@link #transforms()}
   * @param fields the fields to give, some of {@link #fields}; all when empty
   * @param limit the most rows of each sample
   * @param redactor what tells the fields that hold a secret
   * @param redactText takes the secrets out of a text
   */
  Map<String, Object> rows(
      String transform,
      Set<String> fields,
      int limit,
      McpRedactor redactor,
      UnaryOperator<String> redactText) {
    List<Map<String, Object>> served = new ArrayList<>();
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("samples", served);
    int left = MAX_CHARACTERS;
    for (Sample sample : samples.get(transform)) {
      String profiled = sample.about().getFieldName();
      if (profiled != null && !fields.isEmpty() && !fields.contains(profiled)) {
        continue;
      }
      List<IValueMeta> of = sample.fields();
      int[] columns = columns(of, fields);
      Map<String, Object> given = about(sample);
      List<Map<String, Object>> names = new ArrayList<>();
      for (int column : columns) {
        Map<String, Object> field = new LinkedHashMap<>();
        field.put("name", of.get(column).getName());
        field.put("type", of.get(column).getTypeDesc());
        names.add(field);
      }
      given.put("fields", names);
      left -= given.toString().length();
      List<List<Object>> rows = new ArrayList<>();
      List<Object[]> buffer = List.copyOf(sample.rows().getBuffer());
      for (Object[] row : buffer.subList(0, Math.min(limit, buffer.size()))) {
        List<Object> values = new ArrayList<>();
        for (int column : columns) {
          Object value = value(of.get(column), row[column], redactor, redactText);
          left -= String.valueOf(value).length();
          values.add(value);
        }
        if (left < 0) {
          break;
        }
        rows.add(values);
      }
      if (left >= 0 || !rows.isEmpty()) {
        given.put("rows", rows);
        served.add(given);
      }
      if (left < 0) {
        result.put(
            "note",
            "Cut off after "
                + MAX_CHARACTERS
                + " characters: give 'fields' to get only those you need, or a lower 'limit'");
        break;
      }
    }
    return result;
  }

  private static int[] columns(List<IValueMeta> of, Set<String> fields) {
    return IntStream.range(0, of.size())
        .filter(i -> fields.isEmpty() || fields.contains(of.get(i).getName()))
        .toArray();
  }

  /** A value as JSON has it: a number, true or false, null, or a text. */
  private static Object value(
      IValueMeta field, Object value, McpRedactor redactor, UnaryOperator<String> redactText) {
    boolean secret = holdsSecret(field.getName(), redactor);
    try {
      if (field.isNull(value)) {
        return null;
      }
      if (secret) {
        return McpRedactor.REDACTED;
      }
      return switch (field.getType()) {
        case IValueMeta.TYPE_INTEGER -> field.getInteger(value);
        case IValueMeta.TYPE_NUMBER -> field.getNumber(value);
        case IValueMeta.TYPE_BIGNUMBER -> field.getBigNumber(value);
        case IValueMeta.TYPE_BOOLEAN -> field.getBoolean(value);
        case IValueMeta.TYPE_BINARY -> "[" + field.getBinary(value).length + " bytes]";
        default -> text(field.getString(value), redactText);
      };
    } catch (Exception e) {
      if (secret) {
        return McpRedactor.REDACTED;
      }
      // Lazy conversion keeps the text that was in a file, which can be no number or date at all
      if (field.isStorageBinaryString() && value instanceof byte[] bytes) {
        String encoding = field.getStringEncoding();
        Charset charset =
            StringUtils.isEmpty(encoding) ? Charset.defaultCharset() : Charset.forName(encoding);
        return text(new String(bytes, charset), redactText);
      }
      return "[can't be read]";
    }
  }

  private static String text(String value, UnaryOperator<String> redactText) {
    String text = redactText.apply(value);
    return text.length() > MAX_VALUE_CHARACTERS
        ? text.substring(0, MAX_VALUE_CHARACTERS) + " [cut off]"
        : text;
  }

  /** Whether the name of a field says that it holds a secret. A key in data is hardly ever one. */
  private static boolean holdsSecret(String name, McpRedactor redactor) {
    return redactor.matches(name)
        || (CredentialRedactor.isSensitiveName(name) && !"key".equalsIgnoreCase(name));
  }
}
