# Drafts

Texts for issues and pull requests for Apache Hop. This branch isn't meant to be merged: it has no code of Hop.

- `textos/` has the text of every issue and pull request. The ones that are published:
  - fixes: `stop-starting-workflow` (1a), `workflow-status-without-result` (1b), `server-login-utf8` (1c), `mcp-answer-on-missing-class` (1d), `replace-keeps-error-handling` (1e), `save-enum-with-body` (1f), `remote-run-always-ends` (1g), `stop-preparing-pipeline` (1h), `stopped-does-not-empty-table` (1i) and `gui-save-asks-first` (1j);
  - building: `mcp-get-documentation` (6), `mcp-all-options` (7) and `mcp-manage-scope` (9);
  - `mcp-table-uses` (10), `mcp-undo-proposal` (11), `mcp-compare-files` (12) and `mcp-arrange` (16);
  - the proposal for Live Sync (5): how a person in Hop GUI and an agent can work on the same project.
- The ones that are ready:
  - `list-newest-executions` (1k), `remote-list-one-request` (1l) and `execution-never-gone` (1m), fixes for the execution information locations;
  - `mcp-start-execution` (2), `mcp-configure-pipeline` (8) and `mcp-find-in-files` (18). They hold what `mcp-run-scope`, `mcp-pipeline-settings` and `mcp-search-files` have, as one change on `main`.
- The ones that wait for something else to be merged:
  - running: `mcp-run-remote` (3), `mcp-run-checks` (4), `mcp-execution-rows` (14) and `mcp-database-tables` (17);
  - building: `mcp-compare-environments` (13);
  - Live Sync: `gui-mark-changes` (19), which marks on the canvas what an agent changed, and `mcp-review-in-gui` (20), a window in Hop GUI to apply or reject what an agent proposes;
  - `mcp-xml-named-secrets` (15), a fix: a secret that has its name next to it.
- `mcp-all` has all of them together, to try them out.
- `publicar-en-apache-hop.sh` posts the replies to reviews and publishes what is ready. It finds out by itself what that is, shows only that, and asks one question. `guion/genera.py` writes it from the texts, and `guion/prueba.py` tests it with a simulated GitHub.
- `textos/<number>.comment.md` is a reply to the review of the pull request with that number.
- `hp-mini/` tests `mcp-all` on two real computers, one of them an old laptop as the Hop server. `hp-mini/CONTINUAR.md` has the steps and results, in Spanish.
- `resumen.md` lists the decisions behind them, and `tabla-de-paso.md` where each tool of the connector for Hop 2.20 ends up, both in Spanish.
