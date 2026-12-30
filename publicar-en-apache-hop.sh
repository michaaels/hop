#!/usr/bin/env bash
# Publica en apache/hop lo que ya está listo de lo preparado en michaaels/hop. Mira qué toca, lo
# enseña y hace una sola pregunta. Usa tu propia sesión de GitHub (el programa gh): ni guarda ni
# muestra tu contraseña. Se puede repetir sin duplicar nada.
set -euo pipefail

REPO=apache/hop
CUENTA=michaaels

if ! command -v gh >/dev/null; then
  echo "Falta GitHub CLI. Instálalo con:  sudo dnf install gh"
  exit 1
fi
if ! gh auth status --hostname github.com >/dev/null 2>&1; then
  echo "Primero entra en GitHub con tu cuenta. Se abrirá el navegador."
  gh auth login --hostname github.com --git-protocol https --web
fi
quien=$(gh api user --jq .login)
if [ "$quien" != "$CUENTA" ]; then
  echo "Has entrado como '$quien' y hace falta '$CUENTA'. Cambia de cuenta con:  gh auth login"
  exit 1
fi

carpeta=$(mktemp -d)
trap 'rm -rf "$carpeta"' EXIT
cat > "$carpeta/pr2.md" <<'FIN_DEL_TEXTO'
Part of #10277 and #9052: the first step named there, the run scope with the local engines.

An agent can now see whether a fix works: it starts the pipeline or workflow, reads how it went, and stops it when it has to. The issue says what the scope allows.

- *Run tools* in the MCP configuration, off by default. Over HTTP, access tokens need `hop.run`.
- `start_execution` takes the path of a pipeline or workflow of the project, a run configuration and values for parameters the file declares. It returns the id as soon as the execution is recorded, and `get_execution` tells how it goes.
- `stop_execution` stops an execution that the same caller started.
- The run configuration has to use the local engine and name an execution information location. Without one, nothing would tell how it went, so nothing is started, and the message names the run configurations that can be used.
- A caller has 4 executions at the same time at most, and the server 16. They are stopped when the server ends, also by a signal. Hop logs who started and stopped what.

**Worth a look in review**

- A flow can do anything Hop can, with all the variables of the project. With *Propose tools* and *Apply tools* on as well, an agent can write what it runs. The page says so under *Threat model*.
- An excluded file can't be started, but a workflow that is started can start it.
- `McpToolSet` has a `close()` now. A program that embeds the run scope has to call it to stop what still runs.
- A pipeline or workflow forgets a stop that comes while it starts. `McpRunTools` keeps such a stop and gives it again.
- `list_executions` and `get_execution` read a location again when a file in it is empty or gone for a moment, as Hop is writing it. With a File location, 3 of 568 reads failed that way while pipelines ran.

**Tested**

- New tests in `McpRunToolsTest` run pipelines and workflows with the engines of Hop: parameters, failures, a stop while the pipeline gets ready, the limits, two callers, and the end of the server. The tests that cover every tool, such as `McpSecurityTest`, cover these too.
- The scripts of the three mcp integration tests, over STDIO and HTTP, against a small client assembled from this branch.
- A pipeline with a wrong column name on SQLite: run, read the failure, propose and apply the fix, and run again, all through `hop mcp serve`.
- 40 pipelines, 4 at a time, with 2,000 reads of the location meanwhile: no errors.
- All unit tests of `hop-misc-mcp`, Spotless, Checkstyle and RAT. Not the full build.

It builds on #10274, which gives the tools to read the executions with.

------------------------

- [ ] Run `mvn clean install apache-rat:check` to make sure basic checks pass. A more thorough check will be performed on your pull request automatically.
- [x] If you have a group of commits related to the same change, please squash your commits into one and force push your branch using `git rebase -i`.
- [x] Mention the appropriate issue in your description (for example: `addresses #123`), if applicable.

To make clear that you license your contribution under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
you have to acknowledge this by using the following check-box.

- [ ] I hereby declare this contribution to be licensed under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
- [ ] In any other case, please file an [Apache Individual Contributor License Agreement](https://www.apache.org/licenses/icla.pdf).

🤖 Generated with [Claude Code](https://claude.com/claude-code)

https://claude.ai/code/session_012Zz7vZrNFuNxyr9YmpEJiZ
FIN_DEL_TEXTO
cat > "$carpeta/pr3.md" <<'FIN_DEL_TEXTO'
Part of #10277 and #9052, the second step named there: the run scope with the remote engines.

`start_execution` now also takes a run configuration with the remote engine, so an agent can run a pipeline or workflow on a Hop server, read how it went and stop it.

- The run configuration names the execution information location that shows what the server records: a *Remote location* on that server, or one that both reach, such as a database. The server records a run under an id of its own. It is found there by the id of its container, and that is the id the tools use.
- Before anything is sent, the server has to answer and the location has to be readable. The message tells what is wrong, for example `answers with HTTP status 401`.
- The remote engines stop following a run after one request that fails, while it goes on at the server. `McpRemoteRun` keeps asking, for up to 10 minutes of silence, and repeats a stop until the run has ended.
- Hop's client for a server waits for up to 3 minutes when nothing comes back, as behind a connection that is down. `McpServerWait` gives a server 15 seconds to answer. What is read from it can take longer, as long as it answers when it is asked for its status. The tools say then that the server doesn't answer, and not how the execution goes.
- What still runs on the server is stopped when `hop mcp serve` ends, also by a signal.

**One change in the engine**

`ExecutionBuilder.executionParentId` took the servlet that starts a run for its parent execution. So everything a Hop server ran was left out of lists without children, in `list_executions` and wherever else only parents are listed. It is a commit of its own, and I can open a separate pull request for it if you prefer.

**Worth a look in review**

- Hop sends the server the metadata of the project and its variables, passwords included, as it does for `hop run`. The page says so.
- A server doesn't record which file it was sent. When files are excluded, `get_execution` and `list_executions` only serve what this `hop mcp serve` started there.
- When `hop mcp serve` is killed, a run on a server goes on. Nothing can stop it from here then.

**Tested**

- `McpRemoteRunTest` runs pipelines and workflows on a Hop server inside the tests: a login that is refused, a server that is silent for 3 seconds, one that takes connections and never answers, one that forgot the run, a pipeline it can't get ready, and the end of `hop mcp serve`.
- The second mcp integration test starts a Hop server and uses it.
- Against Hop servers in processes of their own, 2.21 from this branch and the 2.20 release, with a Caching File, a File and a database location.
- The network cut for 20 seconds during a run: it is still followed and stopped after that.
- 16 abrupt ends of `hop mcp serve`, of 4 kinds: nothing was left running on the server. 40 stops right after the start: all of them stopped.
- All unit tests of `hop-engine` and `hop-misc-mcp`, Spotless, Checkstyle and RAT. Not the full build.

It builds on the pull request for the local engines.

------------------------

- [ ] Run `mvn clean install apache-rat:check` to make sure basic checks pass. A more thorough check will be performed on your pull request automatically.
- [x] If you have a group of commits related to the same change, please squash your commits into one and force push your branch using `git rebase -i`.
- [x] Mention the appropriate issue in your description (for example: `addresses #123`), if applicable.

To make clear that you license your contribution under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
you have to acknowledge this by using the following check-box.

- [ ] I hereby declare this contribution to be licensed under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
- [ ] In any other case, please file an [Apache Individual Contributor License Agreement](https://www.apache.org/licenses/icla.pdf).

🤖 Generated with [Claude Code](https://claude.com/claude-code)

https://claude.ai/code/session_012Zz7vZrNFuNxyr9YmpEJiZ
FIN_DEL_TEXTO
cat > "$carpeta/pr4.md" <<'FIN_DEL_TEXTO'
Part of #10277 and #9052, the third point of the issue: connection tests and the deep checks, in the run scope.

An agent can find out what is wrong before it runs anything: a table that isn't there, SQL the database refuses, a password that no longer works.

- `verify_file` does what the *Verify* button of Hop GUI does: each transform or action checks its settings. It returns errors and warnings, with the transform or action each is about. `validate_file` and `lint_file` connect to nothing, so they can't find these.
- `test_connection` connects to a database of the project, asks a Hop server for its status, or reads an execution information location. When that fails it gives the category, such as `AUTHENTICATION`, and what the driver or the server answered.
- What they call can hang. It gets a thread of its own, and the call answers after 45 seconds: `verify_file` with what was found until then, and the name of the transform that was busy. The server does 4 at the same time.

**Worth a look in review**

- A check can run code that the file holds, such as a script. That is why both are run tools, and why they don't take a proposal: it has to be applied first.
- Their messages quote settings, such as SQL and host names. Passwords are masked, also one that is saved with the connection.
- Other connection types, such as REST or mail, have a test in Hop GUI, each with code of its own in the editor. `test_connection` could offer them too if metadata types had one method for it. I left that out.

**Tested**

- `McpCheckToolsTest`: findings, parameters, checks that hang or break, the limit, and secrets in messages.
- The mcp integration tests, over STDIO and HTTP.
- PostgreSQL 16: a good connection, a wrong password, port, host and database, and a server that never answers. While that one was waited for, other calls were answered.
- A Hop server that runs, one that is down, and a wrong password.
- All unit tests of `hop-misc-mcp`, Spotless, Checkstyle and RAT. Not the full build.

It builds on the pull request for the local engines, and touches the same pages and lists as the one for Hop servers. I will merge `main` into the one that comes last.

------------------------

- [ ] Run `mvn clean install apache-rat:check` to make sure basic checks pass. A more thorough check will be performed on your pull request automatically.
- [x] If you have a group of commits related to the same change, please squash your commits into one and force push your branch using `git rebase -i`.
- [x] Mention the appropriate issue in your description (for example: `addresses #123`), if applicable.

To make clear that you license your contribution under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
you have to acknowledge this by using the following check-box.

- [ ] I hereby declare this contribution to be licensed under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
- [ ] In any other case, please file an [Apache Individual Contributor License Agreement](https://www.apache.org/licenses/icla.pdf).

🤖 Generated with [Claude Code](https://claude.com/claude-code)

https://claude.ai/code/session_012Zz7vZrNFuNxyr9YmpEJiZ
FIN_DEL_TEXTO
cat > "$carpeta/issue8.md" <<'FIN_DEL_TEXTO'
### What would you like to happen?

Part of #9052 (MCP harvesting and server support).

The edits of `propose_pipeline_change` and `propose_workflow_change` reach the settings of a plugin, but not these, which an agent needs as well:

- the parameters of a pipeline or workflow, and its description;
- error handling: where the rows go that a transform fails on;
- the settings every transform has: its description, how many copies run, whether rows are handed out or copied, and its partitioning;
- whether the actions after an action run side by side.

Error handling and parameters can't be proposed at all now. `replace_transform` can set the copies and the partitioning, for a client that knows how the file has them.

What I propose:

- `configure_transform` and `configure_action` take the settings every transform or action has, next to those of the plugin, by the key they have in the file, such as `copies`. `get_component_schema` without a `pluginId` lists them.
- New edits: `set_error_handling`, `set_parameter`, `delete_parameter`, `configure_pipeline` and `configure_workflow`.

I have this with tests, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: AI
FIN_DEL_TEXTO
cat > "$carpeta/pr8.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE, part of #9052.

The edits reach what isn't a setting of a plugin:

- `configure_transform` and `add_transform` set the description, `copies`, `distribute` and `partitioning.*` of a transform. `configure_action` and `add_action` set `parallel`. The keys are those of the file. `get_component_schema` without a `pluginId` lists them, with the partitioning plugins there are.
- `set_error_handling` sends the rows a transform fails on to another transform. It adds or enables the hop and names the error fields, as Hop GUI does.
- `set_parameter`, `delete_parameter`, `configure_pipeline` and `configure_workflow` are for the pipeline or workflow itself.
- `delete_hop` of an error hop deletes the error handling as well. It stayed in the file, without a hop.

**Worth a look in review**

- Hop runs a partitioning method it doesn't know as none, and makes up four partitions when there is no schema. The edit refuses both.
- A transform has one hop for failed rows. Given another target, the edit deletes the hop to the first, with a warning: that hop would get the rows that didn't fail.
- `PipelineEdit` and `WorkflowEdit` have new records. The AI Assistant doesn't use them yet.

**Tested**

- New tests in `PipelineEditorSettingsTest` and `WorkflowEditorSettingsTest`, that save and load the result, and for the tools.
- Pipelines built with only these edits, run with the local engine. 10 rows of which 2 fail: 8 and 2. Two copies: 4 and 4. `distribute` off: 10 to both hops. Three partitions with *Mirror*: 10 in each.
- The scripts of the three mcp integration tests, over STDIO and HTTP, against a small client assembled from this branch.
- All unit tests of `hop-engine` and `hop-misc-mcp`, Spotless, Checkstyle and RAT. Not the full build.

It builds on the pull request for `get_component_schema`, as both change what that tool lists.

------------------------

- [ ] Run `mvn clean install apache-rat:check` to make sure basic checks pass. A more thorough check will be performed on your pull request automatically.
- [x] If you have a group of commits related to the same change, please squash your commits into one and force push your branch using `git rebase -i`.
- [x] Mention the appropriate issue in your description (for example: `addresses #123`), if applicable.

To make clear that you license your contribution under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
you have to acknowledge this by using the following check-box.

- [ ] I hereby declare this contribution to be licensed under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
- [ ] In any other case, please file an [Apache Individual Contributor License Agreement](https://www.apache.org/licenses/icla.pdf).

🤖 Generated with [Claude Code](https://claude.com/claude-code)

https://claude.ai/code/session_012Zz7vZrNFuNxyr9YmpEJiZ
FIN_DEL_TEXTO

# entrega|rama|en qué se apoya|título del aviso|título del pull request|qué es
cat > "$carpeta/entregas" <<'FIN_DE_LA_LISTA'
2|mcp-run-scope|10274||hop mcp serve: a run scope, to start and stop pipelines and workflows, part of #10277|Ejecutar y parar flujos en local
3|mcp-run-remote|mcp-run-scope||hop mcp serve: the run scope on a Hop server, part of #10277|Ejecutar y parar flujos en un Hop Server
4|mcp-run-checks|mcp-run-scope||hop mcp serve: verify_file and test_connection in the run scope, part of #10277|Probar conexiones y verificar archivos
8|mcp-pipeline-settings|mcp-all-options|[Feature Request]: hop mcp serve: propose parameters, error handling, copies and partitioning|hop mcp serve: propose parameters, error handling, copies and partitioning, fixes #ISSUE|Parámetros, manejo de errores, copias y particiones
FIN_DE_LA_LISTA

pide() {
  gh api "$1" --jq "$2" || {
    echo "GitHub no ha contestado bien. No sigas: prueba otra vez en un rato." >&2
    return 1
  }
}

# El número del pull request de una rama, o nada si no lo tiene
pull_request() {
  pide "repos/$REPO/pulls?state=all&head=$CUENTA:$1" '.[0].number // empty'
}

direcciones=""
apunta() {
  echo "  $1"
  direcciones="$direcciones$1"$'\n'
}

# El aviso de una entrega: lo crea si no existe y deja su número en 'numero'
aviso() {
  export TITULO_ISSUE=$2
  numero=$(pide "repos/$REPO/issues?creator=$CUENTA&state=all&per_page=100" \
    '[.[] | select(.title == env.TITULO_ISSUE and (has("pull_request") | not)) | .number][0] // empty')
  if [ -z "$numero" ]; then
    numero=$(gh api -X POST "repos/$REPO/issues" -f title="$2" \
      -F body=@"$carpeta/issue$1.md" --jq .number)
  fi
  apunta "https://github.com/$REPO/issues/$numero"
}

cambio() {
  local n=$1 rama=$2 titulo=$3 pr
  sed -i "s/#ISSUE/#$numero/" "$carpeta/pr$n.md"
  pr=$(gh api -X POST "repos/$REPO/pulls" -f title="${titulo/\#ISSUE/#$numero}" \
    -f head="$CUENTA:$rama" -f base=main -F body=@"$carpeta/pr$n.md" --jq .html_url)
  apunta "$pr"
}

# Está lista si se fusionó aquello en lo que se apoya, y la rama ya lo lleva
: > "$carpeta/listas"
while IFS='|' read -r -u 3 n rama base titulo_aviso titulo que; do
  publicado=$(pull_request "$rama")
  [ -z "$publicado" ] || continue
  if [[ $base != [0-9]* ]]; then
    base=$(pull_request "$base")
    [ -n "$base" ] || continue
  fi
  fusion=$(pide "repos/$REPO/pulls/$base" 'select(.merged) | .merge_commit_sha')
  [ -n "$fusion" ] || continue
  faltan=$(pide "repos/$REPO/compare/$fusion...$CUENTA:$rama" .behind_by)
  if [ "$faltan" = 0 ]; then
    echo "$n|$rama|$titulo_aviso|$titulo|$que" >> "$carpeta/listas"
  else
    echo "Pídele a Claude que ponga al día la entrega $n: ya se fusionó lo que esperaba (#$base)."
  fi
done 3< "$carpeta/entregas"

if [ ! -s "$carpeta/listas" ]; then
  echo "Ahora mismo no hay nada que publicar."
  exit 0
fi

echo "Esto se publica en https://github.com/$REPO con tu cuenta ($quien), a la vista de todos:"
echo
while IFS='|' read -r -u 3 n _ _ _ que; do
  echo "  $n. $que"
done 3< "$carpeta/listas"
echo
echo "Hop pide esta declaración para aceptar tu código:"
echo "  \"I hereby declare this contribution to be licensed under the Apache License 2.0\""
echo "  (Declaro que esta contribución se cede con la licencia Apache 2.0)"
echo
read -r -p "¿Haces esa declaración y lo publico todo? (s/n) " respuesta || respuesta=n
case "$respuesta" in
  [sS]*) ;;
  *)
    echo "No se ha publicado nada."
    exit 0
    ;;
esac
sed -i 's/^- \[ \] I hereby declare/- [x] I hereby declare/' "$carpeta"/pr*.md

echo
while IFS='|' read -r -u 3 n rama titulo_aviso titulo que; do
  echo "$n. $que"
  numero=""
  if [ -n "$titulo_aviso" ]; then
    aviso "$n" "$titulo_aviso"
  fi
  cambio "$n" "$rama" "$titulo"
done 3< "$carpeta/listas"

echo
echo "Listo. Copia estas direcciones en la conversación con Claude:"
printf '%s' "$direcciones"
