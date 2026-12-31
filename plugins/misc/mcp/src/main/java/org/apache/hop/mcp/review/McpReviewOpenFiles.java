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

import java.util.List;
import org.apache.commons.vfs2.FileSystemException;
import org.apache.hop.core.exception.HopException;
import org.apache.hop.core.vfs.HopVfs;
import org.apache.hop.metadata.refactor.MetadataObjectReference;
import org.apache.hop.ui.core.bus.HopGuiEvents;
import org.apache.hop.ui.core.metadata.MetadataEditor;
import org.apache.hop.ui.hopgui.HopGui;
import org.apache.hop.ui.hopgui.perspective.explorer.ExplorerPerspective;
import org.apache.hop.ui.hopgui.perspective.metadata.MetadataPerspective;

/**
 * What Hop GUI has open of what proposals change: the tabs of files and the editors of metadata
 * objects. An installation can go without either perspective.
 *
 * @param hopGui the Hop GUI
 * @param projectHome the home of the project the proposals are for
 */
record McpReviewOpenFiles(HopGui hopGui, String projectHome) {

  /** Whether it has changes there that aren't saved, which a proposal doesn't know about. */
  boolean hasChanged(McpReviewedProposal proposal) throws HopException {
    if (proposal.metadataType() != null) {
      MetadataPerspective perspective =
          hopGui.getPerspectiveManager().findPerspective(MetadataPerspective.class);
      MetadataEditor<?> editor =
          perspective == null
              ? null
              : perspective.findEditor(proposal.metadataType(), proposal.metadataName());
      return editor != null && editor.hasChanged();
    }
    ExplorerPerspective perspective =
        hopGui.getPerspectiveManager().findPerspective(ExplorerPerspective.class);
    return perspective != null
        && !perspective.getChangedHandlersForFilenames(List.of(filename(proposal))).isEmpty();
  }

  /** Show it as it is once the proposal is applied. */
  void show(McpReviewedProposal proposal) throws HopException {
    if (proposal.metadataType() != null) {
      showMetadata(proposal);
    } else {
      showFile(filename(proposal));
    }
  }

  private void showMetadata(McpReviewedProposal proposal) throws HopException {
    MetadataPerspective perspective =
        hopGui.getPerspectiveManager().findPerspective(MetadataPerspective.class);
    if (perspective != null) {
      perspective.reloadEditorsForMetadata(
          List.of(new MetadataObjectReference(proposal.metadataType(), proposal.metadataName())));
    }
    HopGuiEvents event =
        proposal.create() ? HopGuiEvents.MetadataCreated : HopGuiEvents.MetadataChanged;
    hopGui.getEventsHandler().fire(event.name());
  }

  private void showFile(String filename) throws HopException {
    ExplorerPerspective perspective =
        hopGui.getPerspectiveManager().findPerspective(ExplorerPerspective.class);
    if (perspective == null) {
      return;
    }
    if (perspective.findFileTypeHandlerByFilename(filename) != null) {
      perspective.reloadTabsForFilenames(List.of(filename));
      return;
    }
    try {
      hopGui.fileDelegate.fileOpen(filename, true);
    } catch (Exception e) {
      throw new HopException("Unable to open '" + filename + "'", e);
    }
  }

  /** The file the way the tabs of Hop GUI name it. */
  private String filename(McpReviewedProposal proposal) throws HopException {
    try {
      return HopVfs.getFilename(
          HopVfs.getFileObject(projectHome, hopGui.getVariables()).resolveFile(proposal.path()));
    } catch (FileSystemException e) {
      throw new HopException("Unable to find '" + proposal.path() + "' in the project", e);
    }
  }
}
