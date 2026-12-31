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
import java.util.List;
import org.apache.commons.io.FilenameUtils;
import org.apache.hop.core.gui.CanvasChanges;
import org.apache.hop.mcp.serve.McpProposal;

/**
 * A proposal as Hop GUI shows it to the person who decides on it: what {@code get_proposal} gives,
 * so without secrets.
 *
 * @param id what it is named by
 * @param type {@code pipeline}, {@code workflow} or {@code metadata}
 * @param metadataType the key of the type of a metadata object, such as {@code rdbms}, or null
 * @param path the file, relative to the project home
 * @param create true for a new file
 * @param parts the transforms or actions and the hops that it changes
 * @param warnings what checking the edits had to say
 * @param findings what the static checks find in the file as it will be
 * @param diff what changes in the file
 */
@JsonIgnoreProperties(ignoreUnknown = true)
record McpReviewedProposal(
    String id,
    String type,
    String metadataType,
    String path,
    boolean create,
    List<Part> parts,
    List<String> warnings,
    List<McpProposal.Finding> findings,
    String diff) {
  McpReviewedProposal {
    parts = parts == null ? List.of() : List.copyOf(parts);
    warnings = warnings == null ? List.of() : List.copyOf(warnings);
    findings = findings == null ? List.of() : List.copyOf(findings);
    diff = diff == null ? "" : diff;
  }

  /** A transform, an action or a hop, and what happens to it. */
  record Part(String name, CanvasChanges.Change change) {}

  /** The name of a metadata object, which its file has as well. */
  String metadataName() {
    return FilenameUtils.getBaseName(path);
  }

  /** How many problems of a severity the file has only with this change. */
  long newFindings(String severity) {
    return findings.stream().filter(f -> f.isNew() && severity.equals(f.severity())).count();
  }
}
