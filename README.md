# Drafts

Texts for issues and pull requests for Apache Hop. This branch isn't meant to be merged: it has no code of Hop.

- `textos/` has the text of every issue and pull request. The ones that are published:
  - fixes: `stop-starting-workflow` (1a), `workflow-status-without-result` (1b), `server-login-utf8` (1c), `mcp-answer-on-missing-class` (1d), `replace-keeps-error-handling` (1e), `save-enum-with-body` (1f), `remote-run-always-ends` (1g), `stop-preparing-pipeline` (1h) and `stopped-does-not-empty-table` (1i);
  - building: `mcp-get-documentation` (6), `mcp-all-options` (7) and `mcp-manage-scope` (9).
- The ones that wait for something else to be merged:
  - running: `mcp-run-scope` (2), `mcp-run-remote` (3) and `mcp-run-checks` (4);
  - building: `mcp-pipeline-settings` (8);
  - the proposal for Live Sync (5): how a person in Hop GUI and an agent can work on the same project.
- `mcp-all` has all of them together, to try them out.
- `publicar-en-apache-hop.sh` publishes what is ready. It finds out by itself what that is, shows only that, and asks one question. `guion/genera.py` writes it from the texts, and `guion/prueba.py` tests it with a simulated GitHub.
- `resumen.md` lists the decisions behind them, in Spanish, and `pendiente.md` what is on hold.
