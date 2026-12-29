#!/usr/bin/env bash
# Publica en apache/hop lo que elijas de lo preparado en michaaels/hop. Pregunta por cada entrega
# y no publica nada sin tu respuesta. Usa tu propia sesión de GitHub (el programa gh): ni guarda ni
# muestra tu contraseña. Se puede repetir sin duplicar nada.
set -euo pipefail

REPO=apache/hop
CUENTA=michaaels

if ! command -v gh >/dev/null; then
  echo "Falta GitHub CLI. Instalalo con:  sudo dnf install gh"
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
cat > "$carpeta/issue1a.md" <<'FIN_DEL_TEXTO'
### Apache Hop version?

SNAPSHOT-20261229

### Java version?

OpenJDK 21

### Operating system

Linux

### What happened?

Asked to stop a workflow that has just been started, a Hop server answers `OK` and the workflow runs on. So does Hop GUI when you press *Stop* right after *Run*.

**Steps to reproduce**

1. Register a workflow that repeats on a Hop server, with a run configuration that names an execution information location.
2. Call `startWorkflow`, and `stopWorkflow` right after it.

On a server built from `main`, with a Caching File location on the local disk, 40 of 40 workflows were still *Running* 4 seconds after `stopWorkflow` had answered `OK`.

**Cause**

`Workflow.startExecution()` clears the stopped state twice. In between, the started listeners register the execution in its execution information location, which can take seconds in a database or on another server. `LocalWorkflowEngine` looks that location up even before the first time. A stop in that time is forgotten.

I have a fix with tests, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: Hop Server, Component: Workflows
FIN_DEL_TEXTO
cat > "$carpeta/pr1a.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE.

A workflow cleared its stopped state twice while it started, so a stop in the meantime was answered with `OK` and forgotten. `HopRunShutdownHook` already works around that for `hop run`, by stopping again. A Hop server and Hop GUI had nothing like it.

- `Workflow` only clears the stop of an earlier run of the same object. On its first run, a stop is one of this run, that came while the engine was getting ready.
- A workflow that is stopped before its first action has a result that says so. It had none.
- `StartWorkflowServlet` clears the stop of a workflow that was stopped while it waited, so that it can still be started.

**Tested**

- New tests in `WorkflowTest`: a stop from a started listener, a stop before the start, and a second run after a stop. The first two failed before. One in `StartWorkflowServletTest`.
- A Hop server, with `stopWorkflow` right after `startWorkflow`: 40 of 40 workflows ran on before, none do now.
- `HopRunShutdownHookEngineTest.workflowSignalledBeforeItStartsIsStopped` can hang on `main`, as the hook only repeats a stop it saw take effect: 2 of 1,600 runs here. With this change it was none of 1,600.
- All unit tests of `hop-engine`, Spotless, Checkstyle and RAT. `PipelineExecutionContextTest.finishedListenerFailureStillCompletesAndRestoresContext` fails now and then. It does on `main` as well: 64 of 600 runs here.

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
cat > "$carpeta/issue1b.md" <<'FIN_DEL_TEXTO'
### Apache Hop version?

SNAPSHOT-20261229

### Java version?

OpenJDK 21

### Operating system

Linux

### What happened?

Stop a workflow on a Hop server before it was started, and its status is an error from then on:

`java.lang.NullPointerException: Cannot invoke "org.apache.hop.core.Result.getNrErrors()" because the return value of "org.apache.hop.workflow.Workflow.getResult()" is null`

`status/?xml=Y` lists all pipelines and workflows of the server, so it fails as well, for as long as the server has that workflow.

**Steps to reproduce**

1. Register a workflow with `addWorkflow`. Don't start it.
2. Call `stopWorkflow` for it.
3. Call `workflowStatus` for it, or `status/?xml=Y`: both answer with HTTP 500.

It also happens now and then to a workflow that has just finished. `Workflow` says that it is finished a moment before it has its result.

I have a fix with tests, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: Hop Server, Component: Workflows
FIN_DEL_TEXTO
cat > "$carpeta/pr1b.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE.

`Workflow.getStatusDescription()` took for granted that a workflow that is stopped or finished has a result.

- A workflow that was stopped before it ran is *Stopped*.
- A workflow has its result before it says that it is finished. Without that, a client that asks in between would see *Finished* for a workflow that failed.

**Tested**

- New tests in `WorkflowTest` for both, which failed before, and for the status of a workflow with errors.
- A Hop server: `workflowStatus` and `status/?xml=Y` answered with HTTP 500 after `stopWorkflow` on a workflow that waited. They answer with 200 and *Stopped* now, and the workflow can still be started.
- All unit tests of `hop-engine`, Spotless, Checkstyle and RAT.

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
cat > "$carpeta/issue1c.md" <<'FIN_DEL_TEXTO'
### Apache Hop version?

SNAPSHOT-20261229

### Java version?

OpenJDK 21

### Operating system

Linux

### What happened?

A Hop server whose password has a letter outside of ASCII, such as `contraseña`, refuses it with HTTP 401. That goes for Hop's own client, for browsers and for `curl`.

**Steps to reproduce**

1. Run `./hop-encrypt.sh -server contraseña` and put the result in `pwd/hop.pwd`. Or set that password in the configuration file of the server.
2. Start the server, and run a workflow on it with a remote run configuration: `401 - /hop/registerWorkflow/?xml=Y - Unauthorized`.

**Cause**

Jetty reads the `Authorization` header as Latin-1 unless it is told otherwise, and Hop, browsers and `curl` send UTF-8. A password that isn't obfuscated in `hop.pwd` does work, as Jetty reads that file as Latin-1 too.

I have a fix with tests, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: Hop Server
FIN_DEL_TEXTO
cat > "$carpeta/pr1c.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE.

Jetty takes the `Authorization` header and the password file for Latin-1. The new `LoginEncoding` reads both as UTF-8 when their bytes are UTF-8, and as before otherwise. The same goes for a password in the configuration of the server.

Who can log in today still can:

- A client that sends Latin-1, such as Python's `requests`.
- A password in `hop.pwd` that isn't obfuscated, or that has an `MD5:` entry.
- A login service of your own with JAAS. When it refuses the login in UTF-8, it gets what it got before. So it can see two attempts for one wrong password outside of ASCII.

**Tested**

- `WebServerLoginTest` logs in to a running `WebServer`: with a password in the configuration, with a password file, with Hop's own client, in UTF-8 and in Latin-1. Four of its five tests failed before.
- A Hop server with `contraseña`, obfuscated by `hop-encrypt.sh`: `hop run` with a remote run configuration got a 401 before, and runs the workflow now.
- All unit tests of `hop-engine`, Spotless, Checkstyle and RAT.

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
- What still runs on the server is stopped when `hop mcp serve` ends, also by a signal.

**One change in the engine**

`ExecutionBuilder.executionParentId` took the servlet that starts a run for its parent execution. So everything a Hop server ran was left out of lists without children, in `list_executions` and wherever else only parents are listed. It is a commit of its own, and I can open a separate pull request for it if you prefer.

**Worth a look in review**

- Hop sends the server the metadata of the project and its variables, passwords included, as it does for `hop run`. The page says so.
- A server doesn't record which file it was sent. When files are excluded, `get_execution` and `list_executions` only serve what this `hop mcp serve` started there.
- When `hop mcp serve` is killed, a run on a server goes on. Nothing can stop it from here then.

**Tested**

- `McpRemoteRunTest` runs pipelines and workflows on a Hop server inside the tests: a login that is refused, a server that is silent for 3 seconds, one that forgot the run, a pipeline it can't get ready, and the end of `hop mcp serve`.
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
cat > "$carpeta/issue5.md" <<'FIN_DEL_TEXTO'
### What would you like to happen?

Part of #9052 (MCP harvesting and server support). This proposes how a person in Hop GUI and an agent can work on the same project at the same time. I would like to agree on it before anyone writes code.

### Context

With `hop mcp serve`, an agent changes files of a project that a person may have open in Hop GUI. Neither knows of the other. I tried it with Hop GUI from `main`, with unsaved edits in the tab of a pipeline or a workflow while another program changed its file.

- *Reload file if changed on filesystem* is off by default. The tab shows nothing. When the person saves, the agent's change is gone, without a question.
- With the option on, the tab is reloaded, and the person's unsaved edits are gone, without a question.

A `git pull` does the same. The other way around it is safe: `apply_proposal` refuses when the file changed since the proposal was made.

My connector for Hop 2.20 shows in Hop GUI and Hop Web what an agent changes, under the name *Live Sync*. The three steps below keep what worked there. Each is worth having without the next.

### Step 1: nobody loses work

- A tab without unsaved edits follows its file.
- A tab with unsaved edits asks: keep mine, or load the file.
- Saving asks too when the file changed since it was opened.

This needs no MCP, and helps anyone who uses git next to Hop GUI.

### Step 2: proposals in Hop GUI

- When a person turns it on, Hop GUI itself offers an agent the tools of `McpToolSet` for the open project. A proposal then builds on what the tab shows, and not on what was saved last. I tried `McpToolSet` in the process of Hop GUI, with the variables and metadata of the window, and it works there as it is.
- A panel lists the proposals with their diff and findings. The person applies or rejects them there, as with the proposals of the AI Assistant. In an open tab that is one undo step.
- The person sees which agent is connected and what it is doing, and can disconnect it.
- In Hop Web the agent connects with a link that the person copies from their window. The link works once, for two minutes, and for that window alone. A caller without one gets the same answer whether or not anyone is working.

### Step 3: see it on the canvas

- What a proposal adds, changes or deletes is marked on the canvas before it is applied.
- After it is applied, the person can step through the changes.

### What I would leave out

- An agent that clicks around in Hop GUI. It only makes proposals.
- Files as the channel between an agent and Hop GUI. My connector uses a folder in the project for that on the desktop. With the tools in Hop GUI itself it isn't needed.

### To agree on

1. **Step 1 first?** It could be a bug report of its own, and I can start with it.
2. **Where the tools run.** I would let Hop GUI serve them for step 2. The alternative is that `hop mcp serve` stays the only server, and Hop GUI connects to it.
3. **How an agent connects on the desktop.** I would use a port on 127.0.0.1 and the same kind of link as in Hop Web.
4. **Who applies.** When a person can apply in Hop GUI, I would leave the apply tools off there by default.

### Issue Priority

Priority: 3

### Issue Component

Component: AI, Component: Hop Gui, Component: Hop Web
FIN_DEL_TEXTO

pregunta() {
  local respuesta
  read -r -p "$1 (s/n) " respuesta
  case "$respuesta" in [sS]*) return 0 ;; *) return 1 ;; esac
}

direcciones=""
apunta() {
  echo "  $1"
  direcciones="$direcciones$1"$'\n'
}

# El aviso de una entrega: lo crea si no existe y deja su numero en 'numero'
aviso() {
  export TITULO_ISSUE=$2
  numero=$(gh api "repos/$REPO/issues?creator=$CUENTA&state=all&per_page=100" \
    --jq '[.[] | select(.title == env.TITULO_ISSUE and (has("pull_request") | not)) | .number][0] // empty')
  if [ -z "$numero" ]; then
    numero=$(gh api -X POST "repos/$REPO/issues" -f title="$2" \
      -F body=@"$carpeta/issue$1.md" --jq .number)
  fi
  apunta "https://github.com/$REPO/issues/$numero"
}

# El pull request de una rama: entrega, rama, titulo y si es un borrador
cambio() {
  local n=$1 rama=$2 titulo=$3 borrador=$4 pr
  pr=$(gh api "repos/$REPO/pulls?state=all&head=$CUENTA:$rama" --jq '.[0].html_url // empty')
  if [ -z "$pr" ]; then
    sed -i "s/#ISSUE/#${numero:-}/" "$carpeta/pr$n.md"
    pr=$(gh api -X POST "repos/$REPO/pulls" -f title="${titulo/\#ISSUE/#${numero:-}}" \
      -f head="$CUENTA:$rama" -f base=main -F draft="$borrador" \
      -F body=@"$carpeta/pr$n.md" --jq .html_url)
  fi
  apunta "$pr"
}

fallo() {
  echo
  echo "$1. $2 (aviso y pull request)"
  echo "    Te recomiendo: SÍ. Es un arreglo pequeño y no depende de nada."
  if pregunta "    ¿Publicar?"; then
    aviso "$1" "$4"
    cambio "$1" "$3" "$5" false
  fi
}

# Una entrega que se apoya en otro pull request: hasta que lo fusionen solo cabe como borrador
apoyada() {
  local n=$1 que=$2 rama=$3 titulo=$4 base=$5 base_en=$6 fusionado=$7 detras
  echo
  echo "$n. $que (pull request)"
  if [ -n "$fusionado" ]; then
    detras=$(gh api "repos/$REPO/compare/main...$CUENTA:$rama" --jq .behind_by || echo 0)
    if [ "$detras" != "0" ]; then
      echo "    Ya se puede publicar, pero a la rama le faltan $detras cambios de main."
      echo "    Te recomiendo: NO todavia. Pide antes a Claude que la ponga al día."
    else
      echo "    Te recomiendo: SÍ. Ya se fusiono $base."
    fi
    if pregunta "    ¿Publicar?"; then cambio "$n" "$rama" "$titulo" false; fi
    return
  fi
  echo "    Se apoya en $base, y eso aún no está fusionado."
  echo "    Te recomiendo: NO todavia. Como borrador enseñaría también esos otros cambios."
  if pregunta "    ¿Publicarlo ya como borrador?"; then
    { echo "_Draft until $base_en is merged: until then it also shows the changes of that pull request, which it builds on._"
      echo
      cat "$carpeta/pr$n.md"; } > "$carpeta/con-nota.md"
    mv "$carpeta/con-nota.md" "$carpeta/pr$n.md"
    cambio "$n" "$rama" "$titulo" true
  fi
}

echo "Se publica en https://github.com/$REPO con tu cuenta ($quien), a la vista de todos."
echo "Responde s o n a cada pregunta. Puedes ejecutarlo otra vez cuando quieras."
echo
echo "Hop pide esta declaración para aceptar tu código:"
echo "  \"I hereby declare this contribution to be licensed under the Apache License 2.0\""
echo "  (Declaro que esta contribución se cede con la licencia Apache 2.0)"
if pregunta "¿La declaras?"; then
  sed -i 's/^- \[ \] I hereby declare/- [x] I hereby declare/' "$carpeta"/pr*.md
else
  echo "La casilla queda sin marcar: podrás marcarla después en la página de cada pull request."
fi

numero=""
fallo 1a 'La orden de parar un workflow que está arrancando se pierde' stop-starting-workflow \
  '[Bug]: Stopping a workflow that is starting is answered with OK, and it runs on' \
  'A stop of a workflow that is starting is no longer lost, fixes #ISSUE'
fallo 1b 'Pedir el estado de un workflow sin resultado da error' workflow-status-without-result \
  '[Bug]: The status of a Hop server is an error when a workflow has no result' \
  'The status of a workflow without a result is no longer an error, fixes #ISSUE'
fallo 1c 'Hop Server rechaza contraseñas con eñes o tildes' server-login-utf8 \
  '[Bug]: Hop server refuses a password with a letter outside of ASCII' \
  'Hop server takes names and passwords outside of ASCII, fixes #ISSUE'

leer=$(gh api "repos/$REPO/pulls/10274" --jq 'select(.merged) | "si"')
apoyada 2 'Ejecutar y parar flujos en local' mcp-run-scope \
  'hop mcp serve: a run scope, to start and stop pipelines and workflows, part of #10277' \
  'el #10274 (leer ejecuciones y logs)' '#10274' "$leer"
en_local=$(gh api "repos/$REPO/pulls?state=all&head=$CUENTA:mcp-run-scope" \
  --jq '.[0] | select(.merged_at) | "si"')
apoyada 3 'Ejecutar y parar flujos en un Hop Server' mcp-run-remote \
  'hop mcp serve: the run scope on a Hop server, part of #10277' \
  'la entrega 2' 'the pull request for the local engines' "$en_local"
apoyada 4 'Probar conexiones y verificar archivos' mcp-run-checks \
  'hop mcp serve: verify_file and test_connection in the run scope, part of #10277' \
  'la entrega 2' 'the pull request for the local engines' "$en_local"

echo
echo "5. Propuesta de Live Sync (solo un aviso, sin código)"
echo "    Te recomiendo: ESPERAR a que contesten a la #10277, para no abrir dos debates a la vez."
if pregunta "    ¿Publicar?"; then
  aviso 5 '[Feature Request]: See in Hop GUI what an agent changes in the project'
fi

echo
if [ -n "$direcciones" ]; then
  echo "Listo. Copia estas direcciones en la conversación con Claude:"
  printf '%s' "$direcciones"
else
  echo "No se ha publicado nada."
fi
