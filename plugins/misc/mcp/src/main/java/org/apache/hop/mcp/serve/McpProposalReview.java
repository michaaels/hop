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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.hop.core.exception.HopException;
import org.apache.hop.core.gui.CanvasChanges;
import org.apache.hop.core.logging.ILogChannel;
import org.apache.hop.core.xml.XmlHandler;
import org.apache.hop.pipeline.PipelineMeta;
import org.apache.hop.workflow.WorkflowMeta;

/**
 * The proposals of the one client over STDIO, for the person who decides on them in Hop GUI. The
 * person can apply one whatever scopes the client has, and the client is told what was decided.
 */
public final class McpProposalReview {
  private static final String ID = "id";

  private final McpProposeTools proposeTools;
  private final McpApplyTools applyTools;

  McpProposalReview(McpProposeTools proposeTools, ILogChannel log) {
    this.proposeTools = proposeTools;
    this.applyTools = new McpApplyTools(proposeTools, log);
  }

  /**
   * Hop GUI shows the proposals from now on.
   *
   * @param listener runs when there are others, and has to return at once
   */
  public void start(Runnable listener) {
    proposeTools.proposals().setListener(listener);
    proposeTools.proposals().setReviewed(true);
  }

  /** Hop GUI doesn't show them anymore. */
  public void stop() {
    proposeTools.proposals().setReviewed(false);
    proposeTools.proposals().setListener(() -> {});
  }

  /**
   * The proposals that wait for a decision, as {@code get_proposal} gives them, so without secrets,
   * and with the {@code parts} of a pipeline or workflow that they change.
   */
  public List<Map<String, Object>> proposals() {
    List<Map<String, Object>> served = new ArrayList<>();
    for (McpProposal proposal : proposeTools.proposals().list(proposeTools.owner())) {
      Map<String, Object> one = proposeTools.served(proposal, false);
      List<Map<String, Object>> parts = new ArrayList<>();
      changes(proposal)
          .all()
          .forEach((name, change) -> parts.add(Map.of("name", name, "change", change.name())));
      one.put("parts", parts);
      served.add(one);
    }
    return served;
  }

  /** What a proposal changes compared with its file as it is now. */
  private CanvasChanges changes(McpProposal proposal) {
    try {
      return switch (proposal.type()) {
        case McpProposeTools.TYPE_PIPELINE ->
            CanvasChanges.between(
                CanvasChanges.partsOf(pipeline(current(proposal))),
                CanvasChanges.partsOf(pipeline(proposal.content())));
        case McpProposeTools.TYPE_WORKFLOW ->
            CanvasChanges.between(
                CanvasChanges.partsOf(workflow(current(proposal))),
                CanvasChanges.partsOf(workflow(proposal.content())));
        default -> CanvasChanges.NONE;
      };
    } catch (HopException | RuntimeException e) {
      // The file is gone, or the tool of another plugin wrote something else: applying it tells
      return CanvasChanges.NONE;
    }
  }

  /** The file as it is now, or null for a new one. */
  private String current(McpProposal proposal) throws HopException {
    if (proposal.create()) {
      return null;
    }
    return McpProposeTools.read(
        McpProposeTools.projectFile(
            proposeTools.projectHome(),
            proposeTools.excludedFiles(),
            proposeTools.variables(),
            proposal.path(),
            null));
  }

  private PipelineMeta pipeline(String xml) throws HopException {
    return xml == null
        ? new PipelineMeta()
        : new PipelineMeta(
            XmlHandler.getSubNode(XmlHandler.loadXmlString(xml), PipelineMeta.XML_TAG),
            proposeTools.metadataProvider());
  }

  private WorkflowMeta workflow(String xml) throws HopException {
    return xml == null
        ? new WorkflowMeta()
        : new WorkflowMeta(
            XmlHandler.getSubNode(XmlHandler.loadXmlString(xml), WorkflowMeta.XML_TAG),
            proposeTools.metadataProvider(),
            proposeTools.variables());
  }

  /**
   * Carry out what the person decided.
   *
   * @param apply false to reject it
   * @throws HopException when it can't be applied, such as when its file changed since
   */
  public void decide(String id, boolean apply) throws HopException {
    McpProposal proposal = proposeTools.proposals().get(proposeTools.owner(), id);
    Map<String, Object> arguments = Map.of(ID, id);
    if (apply) {
      applyTools.applyProposal(arguments);
    } else {
      applyTools.rejectProposal(arguments);
    }
    if (proposal != null) {
      proposeTools.proposals().decided(proposeTools.owner(), proposal, apply);
    }
  }
}
