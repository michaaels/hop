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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.apache.hop.core.encryption.Encr;
import org.apache.hop.core.logging.LogChannel;
import org.apache.hop.core.variables.IVariables;
import org.apache.hop.core.variables.Variables;
import org.apache.hop.i18n.BaseMessages;
import org.apache.hop.mcp.harvest.McpHarvester;
import org.apache.hop.mcp.serve.McpScope;
import org.apache.hop.mcp.serve.McpStdioServer;
import org.apache.hop.mcp.serve.McpToolSet;
import org.apache.hop.metadata.serializer.json.JsonMetadataProvider;
import org.apache.hop.ui.hopgui.HopGui;
import org.apache.hop.ui.hopgui.HopGuiEnvironment;
import org.apache.hop.ui.hopgui.perspective.HopPerspectiveManager;
import org.apache.hop.ui.testing.SwtBotTestBase;
import org.eclipse.swtbot.swt.finder.SWTBot;
import org.eclipse.swtbot.swt.finder.matchers.WidgetMatcherFactory;
import org.eclipse.swtbot.swt.finder.waits.Conditions;
import org.eclipse.swtbot.swt.finder.widgets.SWTBotTable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A person decides in the window on what an agent proposes. */
@Tag("uitest")
class McpReviewDialogUiTest extends SwtBotTestBase {
  private static final Class<?> PKG = McpReviewDialog.class;

  @TempDir Path tempDir;

  private Path home;
  private Path folder;
  private IVariables variables;
  private McpToolSet toolSet;
  private McpReviewClient client;

  @BeforeAll
  static void init() throws Exception {
    HopGuiEnvironment.init();
  }

  @BeforeEach
  void serve() throws Exception {
    home = Files.createDirectories(tempDir.resolve("project"));
    folder = tempDir.resolve("mcp-review");
    variables = new Variables();
    variables.setVariable(McpHarvester.VARIABLE_PROJECT_HOME, home.toString());
    toolSet =
        McpToolSet.builder()
            .scopes(List.of(McpScope.PROPOSE))
            .projectName("sales")
            .projectHome(home.toString())
            .variables(variables)
            .metadataProvider(
                new JsonMetadataProvider(
                    Encr.getEncoder(), home.resolve("metadata").toString(), variables))
            .build();
    client =
        new McpReviewClient(
            folder,
            50,
            McpReviewAddress.home(home.toString(), variables),
            "for-ai",
            toolSet.getReview(),
            LogChannel.GENERAL);
    client.setClient("agent 1.0");
    client.start();
  }

  @AfterEach
  void stopServing() {
    client.close();
  }

  @Test
  void aPersonSeesWhatChangesAndDecides() {
    withScene(
        shell -> {
          HopGui hopGui = mock(HopGui.class);
          when(hopGui.getShell()).thenReturn(shell);
          when(hopGui.getVariables()).thenReturn(variables);
          when(hopGui.getLog()).thenReturn(LogChannel.GENERAL);
          HopPerspectiveManager nothingOpen = mock(HopPerspectiveManager.class);
          when(hopGui.getPerspectiveManager()).thenReturn(nothingOpen);
          McpReviewDialog.open(hopGui, folder);
        },
        swtBot -> {
          SWTBot bot = swtBot.shell(text("McpReviewDialog.Title")).bot();
          SWTBotTable proposals = bot.table(0);
          assertFalse(bot.button(label("McpReviewDialog.Apply")).isEnabled(), "nothing to apply");

          propose("load.hpl");
          waitForRows(bot, proposals, 1);
          assertEquals("load.hpl", proposals.cell(0, 0));
          assertEquals(text("McpReviewDialog.Change.New"), proposals.cell(0, 1));
          assertEquals("agent 1.0 (for-ai)", proposals.cell(0, 3));
          SWTBotTable changes = bot.table(1);
          assertEquals("+ Read", changes.cell(0, 0));
          assertTrue(changes.containsItem("+    <name>Read</name>"));
          bot.button(label("McpReviewDialog.Reject")).click();
          waitForRows(bot, proposals, 0);
          bot.label(
              text("McpReviewDialog.Rejected", "load.hpl")
                  + " "
                  + text("McpReviewDialog.Agents", "agent 1.0 (for-ai)"));
          assertFalse(Files.exists(home.resolve("load.hpl")));

          propose("copy.hpl");
          waitForRows(bot, proposals, 1);
          bot.button(label("McpReviewDialog.Apply")).click();
          waitForRows(bot, proposals, 0);
          assertTrue(Files.exists(home.resolve("copy.hpl")));

          client.close();
          bot.waitUntilWidgetAppears(
              Conditions.waitForWidget(
                  WidgetMatcherFactory.withText(
                      text("McpReviewDialog.Applied", "copy.hpl")
                          + " "
                          + text("McpReviewDialog.NoAgent"))));
          bot.button(label("McpReviewDialog.Close")).click();
        });
  }

  private void propose(String path) {
    toolSet.tools(new McpStdioServer().getJsonMapper()).stream()
        .filter(tool -> "propose_pipeline_change".equals(tool.tool().name()))
        .findFirst()
        .orElseThrow()
        .callHandler()
        .apply(
            null,
            new CallToolRequest(
                "propose_pipeline_change",
                Map.of(
                    "path",
                    path,
                    "create",
                    true,
                    "edits",
                    List.of(
                        Map.of(
                            "op",
                            "add_transform",
                            "pluginId",
                            "Dummy",
                            "name",
                            "Read",
                            "x",
                            100,
                            "y",
                            100)))));
  }

  private static void waitForRows(SWTBot bot, SWTBotTable table, int rows) {
    bot.waitUntil(Conditions.tableHasRows(table, rows));
  }

  private static String text(String key, Object... arguments) {
    return BaseMessages.getString(PKG, key, arguments);
  }

  /** The text of a button without its mnemonic, as SWTBot looks for it. */
  private static String label(String key) {
    return text(key).replace("&", "");
  }
}
