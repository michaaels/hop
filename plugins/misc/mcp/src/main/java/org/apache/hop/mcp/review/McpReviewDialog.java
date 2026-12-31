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

import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.apache.hop.core.exception.HopException;
import org.apache.hop.i18n.BaseMessages;
import org.apache.hop.mcp.harvest.McpHarvester;
import org.apache.hop.ui.core.FormDataBuilder;
import org.apache.hop.ui.core.PropsUi;
import org.apache.hop.ui.core.dialog.ErrorDialog;
import org.apache.hop.ui.core.dialog.MessageBox;
import org.apache.hop.ui.core.gui.GuiResource;
import org.apache.hop.ui.core.gui.WindowProperty;
import org.apache.hop.ui.hopgui.HopGui;
import org.apache.hop.ui.pipeline.transform.BaseTransformDialog;
import org.apache.hop.ui.util.EnvironmentUtils;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.SashForm;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.TableColumn;
import org.eclipse.swt.widgets.TableItem;

/**
 * Shows what AI agents propose for the open project with {@code hop mcp serve}, for the person to
 * apply or reject. Agents find it as long as it is open, and it doesn't hold up the rest of Hop
 * GUI.
 */
public final class McpReviewDialog implements McpReviewServer.Listener {
  private static final Class<?> PKG = McpReviewDialog.class;

  /** The most lines of a diff that are shown. */
  private static final int MAX_LINES = 5000;

  /** The one that is open, if any. */
  private static McpReviewDialog current;

  private final HopGui hopGui;
  private final Path folder;
  private final Shell shell;
  private final Label wStatus;
  private final Table wProposals;
  private final Table wDiff;
  private final Button wApply;
  private final Button wReject;

  private McpReviewServer server;

  /** What is open here of the project the proposals are for. */
  private McpReviewOpenFiles openFiles;

  /** What was decided last, for the status line. */
  private String lastDecision = "";

  /** A proposal in the list, with the agent that made it. */
  private record Row(McpReviewServer.Agent agent, McpReviewedProposal proposal) {}

  /** Open the window, or bring the one that is open to the front. */
  public static void open(HopGui hopGui) {
    open(hopGui, McpReviewAddress.folder());
  }

  /**
   * @param folder where agents look for the window
   */
  static void open(HopGui hopGui, Path folder) {
    String problem = null;
    if (EnvironmentUtils.getInstance().isWeb()) {
      problem = "McpReviewDialog.NotInHopWeb";
    } else if (projectHome(hopGui) == null) {
      problem = "McpReviewDialog.NoProject";
    }
    if (problem != null) {
      tell(hopGui.getShell(), SWT.ICON_INFORMATION, BaseMessages.getString(PKG, problem));
      return;
    }
    if (current == null || current.shell.isDisposed()) {
      current = new McpReviewDialog(hopGui, folder);
      current.listen();
    }
    current.shell.setMinimized(false);
    current.shell.forceActive();
  }

  /** Another project was opened in Hop GUI. */
  static void projectChanged() {
    McpReviewDialog dialog = current;
    if (dialog != null && !dialog.shell.isDisposed()) {
      dialog.inWindow(dialog::listen);
    }
  }

  private McpReviewDialog(HopGui hopGui, Path folder) {
    this.hopGui = hopGui;
    this.folder = folder;
    shell = new Shell(hopGui.getShell(), SWT.DIALOG_TRIM | SWT.RESIZE | SWT.MAX | SWT.MIN);
    PropsUi.setLook(shell);
    shell.setText(BaseMessages.getString(PKG, "McpReviewDialog.Title"));
    shell.setImage(GuiResource.getInstance().getImageHop());
    shell.setLayout(PropsUi.getInstance().createFormLayout());
    int margin = PropsUi.getMargin();

    wApply = button("McpReviewDialog.Apply", () -> decide(true));
    wReject = button("McpReviewDialog.Reject", () -> decide(false));
    Button wClose = button("McpReviewDialog.Close", shell::close);
    BaseTransformDialog.positionBottomButtons(
        shell, new Button[] {wApply, wReject, wClose}, margin, null);

    wStatus = new Label(shell, SWT.LEFT | SWT.WRAP);
    PropsUi.setLook(wStatus);
    wStatus.setLayoutData(new FormDataBuilder().left().top().right(100, 0).result());

    SashForm sash = new SashForm(shell, SWT.VERTICAL);
    PropsUi.setLook(sash);
    sash.setLayoutData(
        new FormDataBuilder()
            .left()
            .top(wStatus, margin)
            .right(100, 0)
            .bottom(wApply, -2 * margin)
            .result());
    wProposals = table(sash, SWT.SINGLE);
    wProposals.setHeaderVisible(true);
    column(wProposals, "McpReviewDialog.Column.File", 320);
    column(wProposals, "McpReviewDialog.Column.Change", 120);
    column(wProposals, "McpReviewDialog.Column.Checks", 200);
    column(wProposals, "McpReviewDialog.Column.Agent", 200);
    wProposals.addListener(SWT.Selection, e -> showSelected());
    wDiff = table(sash, SWT.MULTI);
    wDiff.setFont(GuiResource.getInstance().getFontFixed());
    new TableColumn(wDiff, SWT.LEFT).setWidth(1200);
    sash.setWeights(30, 70);

    shell.addListener(SWT.Close, e -> PropsUi.getInstance().setScreen(new WindowProperty(shell)));
    shell.addDisposeListener(e -> stopListening());
    BaseTransformDialog.setSize(shell, 900, 600);
    shell.open();
  }

  private Button button(String key, Runnable action) {
    Button button = new Button(shell, SWT.PUSH);
    button.setText(BaseMessages.getString(PKG, key));
    button.addListener(SWT.Selection, e -> action.run());
    return button;
  }

  private static Table table(SashForm parent, int style) {
    Table table =
        new Table(parent, style | SWT.BORDER | SWT.FULL_SELECTION | SWT.V_SCROLL | SWT.H_SCROLL);
    PropsUi.setLook(table);
    return table;
  }

  private static void column(Table table, String key, int width) {
    TableColumn column = new TableColumn(table, SWT.LEFT);
    column.setText(BaseMessages.getString(PKG, key));
    column.setWidth(width);
  }

  private static String projectHome(HopGui hopGui) {
    return StringUtils.trimToNull(
        hopGui.getVariables().getVariable(McpHarvester.VARIABLE_PROJECT_HOME));
  }

  /** Let the agents that work on the open project find this window. */
  private void listen() {
    stopListening();
    lastDecision = "";
    String projectHome = projectHome(hopGui);
    if (projectHome != null) {
      try {
        openFiles = new McpReviewOpenFiles(hopGui, projectHome);
        server =
            new McpReviewServer(
                folder,
                McpReviewAddress.home(projectHome, hopGui.getVariables()),
                this,
                hopGui.getLog());
        server.start();
      } catch (HopException e) {
        server = null;
        showError(e);
      }
    }
    refresh();
  }

  private void stopListening() {
    if (server != null) {
      server.close();
      server = null;
    }
  }

  @Override
  public void changed() {
    inWindow(this::refresh);
  }

  @Override
  public void decided(McpReviewedProposal proposal, boolean applied, String error) {
    inWindow(
        () -> {
          lastDecision =
              error == null
                  ? BaseMessages.getString(
                      PKG,
                      applied ? "McpReviewDialog.Applied" : "McpReviewDialog.Rejected",
                      proposal.path())
                  : "";
          refresh();
          if (error != null) {
            tell(shell, SWT.ICON_WARNING, error);
          } else if (applied) {
            show(proposal);
          }
        });
  }

  private void inWindow(Runnable task) {
    if (!shell.isDisposed()) {
      shell
          .getDisplay()
          .asyncExec(
              () -> {
                if (!shell.isDisposed()) {
                  task.run();
                }
              });
    }
  }

  private void refresh() {
    Row selected = selected();
    wProposals.removeAll();
    List<McpReviewServer.Agent> agents = server == null ? List.of() : server.agents();
    for (McpReviewServer.Agent agent : agents) {
      for (McpReviewedProposal proposal : agent.proposals()) {
        TableItem item = new TableItem(wProposals, SWT.NONE);
        item.setData(new Row(agent, proposal));
        item.setText(
            new String[] {proposal.path(), change(proposal), checks(proposal), name(agent)});
        if (selected != null && selected.proposal().id().equals(proposal.id())) {
          wProposals.setSelection(item);
        }
      }
    }
    if (wProposals.getSelectionIndex() < 0 && wProposals.getItemCount() > 0) {
      wProposals.setSelection(0);
    }
    wStatus.setText(status(agents));
    shell.layout();
    showSelected();
  }

  private String status(List<McpReviewServer.Agent> agents) {
    String who =
        agents.isEmpty()
            ? BaseMessages.getString(PKG, "McpReviewDialog.NoAgent")
            : BaseMessages.getString(
                PKG,
                "McpReviewDialog.Agents",
                agents.stream().map(McpReviewDialog::name).collect(Collectors.joining(", ")));
    return lastDecision.isEmpty() ? who : lastDecision + " " + who;
  }

  /** What the agent calls itself, and the configuration it uses. */
  private static String name(McpReviewServer.Agent agent) {
    return agent.client() == null
        ? agent.configuration()
        : agent.client() + " (" + agent.configuration() + ")";
  }

  private static String change(McpReviewedProposal proposal) {
    return BaseMessages.getString(
        PKG, proposal.create() ? "McpReviewDialog.Change.New" : "McpReviewDialog.Change.Changed");
  }

  /** The problems the file only has with this change. */
  private static String checks(McpReviewedProposal proposal) {
    long errors = proposal.newFindings("error");
    long warnings = proposal.newFindings("warning");
    return errors + warnings == 0
        ? BaseMessages.getString(PKG, "McpReviewDialog.Checks.None")
        : BaseMessages.getString(PKG, "McpReviewDialog.Checks.Some", errors, warnings);
  }

  private Row selected() {
    int index = wProposals.getSelectionIndex();
    return index < 0 ? null : (Row) wProposals.getItem(index).getData();
  }

  private void showSelected() {
    Row row = selected();
    wDiff.setRedraw(false);
    wDiff.removeAll();
    if (row != null) {
      GuiResource colors = GuiResource.getInstance();
      McpReviewedProposal proposal = row.proposal();
      for (McpReviewedProposal.Part part : proposal.parts()) {
        switch (part.change()) {
          case ADDED -> line("+ " + part.name(), colors.getColorDarkGreen());
          case DELETED -> line("- " + part.name(), colors.getColorRed());
          default -> line("* " + part.name(), colors.getColorOrange());
        }
      }
      proposal.warnings().forEach(warning -> line(warning, colors.getColorOrange()));
      proposal.findings().stream()
          .filter(finding -> finding.isNew())
          .forEach(
              finding ->
                  line(
                      (finding.source() == null ? "" : finding.source() + ": ") + finding.message(),
                      "error".equals(finding.severity())
                          ? colors.getColorRed()
                          : colors.getColorOrange()));
      if (wDiff.getItemCount() > 0) {
        line("", null);
      }
      List<String> lines = proposal.diff().lines().toList();
      lines.stream().limit(MAX_LINES).forEach(line -> line(line, colorOf(line)));
      if (lines.size() > MAX_LINES) {
        line(
            BaseMessages.getString(PKG, "McpReviewDialog.MoreLines", lines.size() - MAX_LINES),
            null);
      }
    }
    wDiff.setRedraw(true);
    boolean canDecide = row != null && !row.agent().isDeciding();
    wApply.setEnabled(canDecide);
    wReject.setEnabled(canDecide);
  }

  private void line(String text, Color color) {
    TableItem item = new TableItem(wDiff, SWT.NONE);
    item.setText(text.replace("\t", "  "));
    if (color != null) {
      item.setForeground(color);
    }
  }

  private static Color colorOf(String line) {
    GuiResource colors = GuiResource.getInstance();
    if (line.startsWith("+")) {
      return colors.getColorDarkGreen();
    }
    if (line.startsWith("-")) {
      return colors.getColorRed();
    }
    return line.startsWith("@@") ? colors.getColorBlue() : null;
  }

  private void decide(boolean apply) {
    Row row = selected();
    if (row == null) {
      return;
    }
    try {
      if (apply && openFiles.hasChanged(row.proposal())) {
        tell(
            shell,
            SWT.ICON_WARNING,
            BaseMessages.getString(PKG, "McpReviewDialog.NotSaved", row.proposal().path()));
        return;
      }
      row.agent().decide(row.proposal(), apply);
      showSelected();
    } catch (HopException e) {
      showError(e);
    }
  }

  /** Unless something was changed there while the agent's server applied it. */
  private void show(McpReviewedProposal proposal) {
    try {
      if (!openFiles.hasChanged(proposal)) {
        openFiles.show(proposal);
      }
    } catch (HopException e) {
      showError(e);
    }
  }

  private void showError(Exception e) {
    new ErrorDialog(
        shell,
        BaseMessages.getString(PKG, "McpReviewDialog.Title"),
        BaseMessages.getString(PKG, "McpReviewDialog.Error"),
        e);
  }

  private static void tell(Shell parent, int icon, String message) {
    MessageBox box = new MessageBox(parent, icon | SWT.OK);
    box.setText(BaseMessages.getString(PKG, "McpReviewDialog.Title"));
    box.setMessage(message);
    box.open();
  }
}
