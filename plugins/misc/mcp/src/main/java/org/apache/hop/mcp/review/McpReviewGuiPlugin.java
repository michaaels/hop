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

import org.apache.hop.core.gui.plugin.GuiPlugin;
import org.apache.hop.core.gui.plugin.menu.GuiMenuElement;
import org.apache.hop.ui.hopgui.HopGui;

/** Adds the proposals of AI agents to the tools menu of Hop GUI. */
@GuiPlugin(description = "i18n::McpReviewGuiPlugin.Description")
public class McpReviewGuiPlugin {
  private static final String ID_MAIN_MENU_TOOLS_REVIEW = "40080-menu-tools-mcp-review";

  @GuiMenuElement(
      root = HopGui.ID_MAIN_MENU,
      id = ID_MAIN_MENU_TOOLS_REVIEW,
      label = "i18n::McpReviewGuiPlugin.Menu.Label",
      parentId = HopGui.ID_MAIN_MENU_TOOLS_PARENT_ID,
      image = "mcp-configuration.svg")
  public void reviewProposals() {
    McpReviewDialog.open(HopGui.getInstance());
  }
}
