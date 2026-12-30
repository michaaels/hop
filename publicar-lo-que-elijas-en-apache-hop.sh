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
cat > "$carpeta/issue1g.md" <<'FIN_DEL_TEXTO'
### Apache Hop version?

SNAPSHOT-20261229

### Java version?

OpenJDK 21

### Operating system

Linux

### What happened?

`hop run` waits forever when a pipeline runs with a remote run configuration and the Hop server doesn't answer one request for its status. When the server was restarted, `hop run` can even report a success.

**Steps to reproduce**

1. Run a pipeline that takes a minute with `hop run` and a remote pipeline run configuration.
2. Kill the Hop server while it runs, or cut the connection for 3 seconds.

`hop run` prints a stack trace of a `Timer` thread and never ends. A workflow with a *Pipeline* action waits in the same way.

What I measured with a build of `main`, a pipeline and a workflow that take 12 seconds, and a poll every second:

| What happens to the server | Pipeline | Workflow |
|---|---|---|
| Doesn't answer for 3 seconds | Waits forever | Fails with a `NullPointerException` |
| Goes down | Waits forever | Fails with a `NullPointerException` |
| Is restarted, and a poll fails | Waits forever | Fails with a `NullPointerException` |
| Is restarted between two polls | Ends with exit code 0, though it never finished | Waits forever |

**Cause**

- `RemotePipelineEngine` polls the status with a `Timer`. An exception ends a timer, and nothing else tells a parent in `waitUntilFinished()` that the run is over.
- A server that doesn't know the run answers with an error, which is read as a status with empty fields. For a pipeline that means not running and no errors, so a success. For a workflow it means not finished yet.
- `RemoteWorkflowEngine` does notice a failed poll. But the server sends no result while a workflow runs, so counting the error fails, and that hides the cause.

I have a fix with tests, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: Hop Run, Component: Hop Server
FIN_DEL_TEXTO
cat > "$carpeta/issue1h.md" <<'FIN_DEL_TEXTO'
### Apache Hop version?

SNAPSHOT-20261229

### Java version?

OpenJDK 21

### Operating system

Linux

### What happened?

A stop of a pipeline that is still getting ready is forgotten when the pipeline starts. With *Truncate table*, that can empty a table without writing anything to it.

**Steps to reproduce**

1. Register a pipeline on a Hop server that writes to a *Table output* with *Truncate table*, and has a transform that takes a second to initialize.
2. Call `prepareExec`, and `stopPipeline` while it is busy. The server answers `OK`, and the status is *Stopped*.
3. Call `startExec`, as a client does.

On a server built from `main`, with SQLite, the table was empty in 12 of 12 runs, and no row was written.

A second way to see it:

1. Run a pipeline on a Hop server, stop it, and start it again from the status page.
2. Stop it again. The server answers `OK`, but it runs on. No later stop does anything.

**Cause**

- `Pipeline.startThreads()` clears the stopped state, also when the stop is one of this run. Transforms that were created after the stop never hear of it.
- `RunThread` calls `processRow()` at least once, also for a transform that is already stopped. *Table output* truncates its table there.
- `stopAll()` works only once in the life of a pipeline object, so every later stop is taken for a repeated one.
- A transform that is stopped before its `init()` counts as one that failed to initialize. The run then ends with "We failed to initialize at least one transform".

I have a fix with tests, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: Pipelines, Component: Hop Server
FIN_DEL_TEXTO
cat > "$carpeta/issue1i.md" <<'FIN_DEL_TEXTO'
### Apache Hop version?

SNAPSHOT-20261229

### Java version?

OpenJDK 21

### Operating system

Linux

### What happened?

When a pipeline is stopped, or another transform fails, before the first row reaches *Table output*, the table is emptied and nothing is written to it. This needs *Truncate table* without *Truncate on first row*, and a single copy of the transform.

**Steps to reproduce**

1. Make a pipeline with a *Table input* and a *Table output* with *Truncate table*, on a table that has rows.
2. Give the *Table input* a query that takes a while to give its first row, and stop the pipeline before that. Or give it a query that fails.

In both cases the table has no rows left. I measured this with `hop run` and SQLite, on a build of `main`.

**Cause**

`getRow()` returns `null` at the end of the rows, and also when the transform is stopped. *Table output* truncates its table when it gets `null` before any row, as a pipeline without rows should do. The bulk loaders for SQL Server, Snowflake, Vertica, Redshift and CrateDB do the same.

*DuckDB bulk loader* already tells the two apart: "The pipeline was stopped, or another transform failed and stopped it: that is not the end of the input."

I have a fix with tests, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: Transforms
FIN_DEL_TEXTO
cat > "$carpeta/issue1d.md" <<'FIN_DEL_TEXTO'
### Apache Hop version?

SNAPSHOT-20261229

### Java version?

OpenJDK 21

### Operating system

Linux

### What happened?

When a plugin misses a class, `hop mcp serve` never answers a call that needs it. The client waits until it gives up. Other calls are still answered, and the log on stderr has the error.

A class is missing when a plugin lacks a library, or was built for another version of Hop.

**Steps to reproduce**

1. Take `angus-mail-*.jar` out of `lib/core` of a client that has the Mail plugin.
2. Start `hop mcp serve` and call `get_metadata_schema` with `{"type": "mail-server-connection"}`.

There is no answer. stderr has `java.lang.NoClassDefFoundError: org/eclipse/angus/mail/pop3/POP3SSLStore`.

**Cause**

`McpTools.call()` and `McpAgentTools.call()` turn any `Exception` into a tool error. A `NoClassDefFoundError` is a `LinkageError`. Reactor, which the MCP SDK runs the tools with, takes that as fatal and throws it on, so nothing is sent.

I have a fix with tests, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: AI
FIN_DEL_TEXTO
cat > "$carpeta/issue1e.md" <<'FIN_DEL_TEXTO'
### Apache Hop version?

SNAPSHOT-20261229

### Java version?

OpenJDK 21

### Operating system

Linux

### What happened?

Replacing a transform by its XML loses its error handling. The hop to where the failed rows went stays, and gets rows that didn't fail.

`PipelineEditor` does that for the edit `ReplaceTransform`. The AI Assistant of Hop GUI and `propose_pipeline_change` of `hop mcp serve` both use it.

**Steps to reproduce**

1. Make a pipeline where *Select values* turns a text into an integer, with a hop to a transform *Good* and an error hop to a transform *Bad*.
2. Replace *Select values* by its own XML, as `get_transform` returns it.
3. Run it with 10 rows that are all fine.

*Good* gets 5 rows and *Bad* gets the other 5, without any error. Before step 2, *Good* gets all 10. With a row that does fail, the pipeline stops, where it went on before.

**Cause**

The error handling isn't in the `<transform>` element, but in `<transform_error_handling>` of the pipeline. `ReplaceTransform` takes everything from the element, so it sets the error handling to nothing.

I have a fix with a test, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: Pipelines, Component: AI
FIN_DEL_TEXTO
cat > "$carpeta/issue1f.md" <<'FIN_DEL_TEXTO'
### Apache Hop version?

SNAPSHOT-20261229

### Java version?

OpenJDK 21

### Operating system

Linux

### What happened?

The TTL unit of *Cassandra output* isn't saved. Whatever you choose, it is *None* again when the pipeline is opened or run, so the rows never expire.

**Steps to reproduce**

1. Set a TTL of 1 with the unit *Days* in a Cassandra output transform, and save the pipeline.
2. Look at the file: it has an empty `<ttl_unit/>`.

**Cause**

`XmlMetadataUtil.serializeObjectToXml()` looks for an enum with `parentObject.getClass().isEnum()`. The constants of `TtlUnits` each have a body, with their own `convertToSeconds()`. Such a constant has a class of its own, and `isEnum()` is false for that.

I tried the enum options of all transforms and actions. This is the only one it goes wrong for now, and a plugin of someone else can have more.

I have a fix with tests, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: Transforms, Component: Metadata
FIN_DEL_TEXTO
cat > "$carpeta/issue6.md" <<'FIN_DEL_TEXTO'
### What would you like to happen?

Part of #9052 (MCP harvesting and server support).

`get_component_schema` and `get_metadata_schema` tell an agent which settings there are, but hardly what they are for. The schemas of the metadata types have no descriptions at all. For a REST connection, an agent sees that `auth_type` is a text. That it takes `Bearer` or `API Key`, and which other fields each of them needs, is in the user manual.

So I would like a read tool, `get_documentation`, that returns the page of the user manual about a transform, action, metadata type or database, for the version of Hop that is installed.

- By `kind` and `id`, such as `metadata` and `rest-connection`. Or by the address of a page, or a text to search for.
- As AsciiDoc, which a model reads well. A long page is cut into its sections.
- From the plugin itself, without a network. The manual makes `hop-misc-mcp` 2.1 MB larger.

I have this with tests, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: AI, Component: Documentation
FIN_DEL_TEXTO
cat > "$carpeta/issue7.md" <<'FIN_DEL_TEXTO'
### What would you like to happen?

Follow-up of #10180, which added `get_component_schema`.

I set every key it lists, for the 364 transforms and actions of a client with the optional plugins, and looked at what the file has after that. Most are fine. These aren't:

- Some keys are listed and set without a warning, but are gone once the file is saved. *JSON input*, *JSON normalize input* and *Load file content in memory* have settings for files in a nested object of which the file leaves a part out.
- An integer that the file holds as a code, such as the search scope of *LDAP input*, is listed as an integer. An agent can't know the codes.
- A setter that doesn't know a value can keep what there was. The edit is reported as done.
- An object in an item of a list isn't listed, such as the value of a condition of *Filter rows*.

An agent also has to guess what a key is for, though most plugins say so: in the text of its injection key, or in the tooltip of its widget.

I have this with tests, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: AI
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
cat > "$carpeta/issue9.md" <<'FIN_DEL_TEXTO'
### What would you like to happen?

Part of #9052 (MCP harvesting and server support). This proposes a fourth thing a person can allow an agent: to set up the Hop installation itself.

### Context

An agent can work in a project with `hop mcp serve`, once there is one. A new project, an environment for a test database, or a plugin for a transform that isn't there still means that the person stops and does it in Hop GUI. That is what I missed most when I let an agent build something from nothing.

### What I propose

A scope `hop.manage`, or *Manage tools* in the MCP configuration, off by default. It needs no project.

- `list_projects`: the projects with their environments, and the names of their variables. Never the values.
- `create_project` and `create_environment`, with their variables, and `set_variables`.
- `list_plugins` and `install_plugin`: what the marketplace offers, and nothing else.

### How it stays safe

- **An agent gives names only.** A project goes in the *Standard projects folder*, the variables of an environment in the file that Hop GUI proposes. Without a standard folder, nothing is created. There is no way to give a path, a repository or a version.
- **No secret passes through the agent.** A value is refused when it, or the name of its variable, matches a redact pattern. The variable is made without a value, and the answer names the file for the person to fill it in.
- **Nothing is overwritten or removed.** A name that is taken, a folder with files and a file that exists are refused. There are no tools to remove something.
- A plugin is code. So an agent can only choose among the optional plugins of Hop, in the version of this Hop, and those of repositories a person has added and set to be browsed.

#10042 asks for an admin setting in Hop Web for the same two things. This would be the one for agents.

### Open questions

- One scope for both, or one for projects and one for plugins?
- Hop GUI keeps the projects it started with, and saves them all. One that is made meanwhile is lost from its list. The tools tell the person to restart Hop GUI. Should Hop GUI read them again instead?

I have this with tests, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: AI, Component: Marketplace
FIN_DEL_TEXTO
cat > "$carpeta/pr1d.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE.

A tool that needs a class that can't be loaded got no answer at all, as Reactor throws a `LinkageError` on instead of handing it to the MCP SDK.

- `McpTools` and `McpAgentTools` turn a `LinkageError` into a tool error, as they do with an `Exception`. It is redacted, wrapped and logged in the same way.
- The message says what may be wrong: `A class can't be loaded: java.lang.NoClassDefFoundError: org/eclipse/angus/mail/pop3/POP3SSLStore. A plugin may miss a library, or be for another version of Hop`.
- An `OutOfMemoryError` and other errors of the JVM itself are still thrown on.

**Tested**

- New tests in `McpSecurityTest` and `McpAgentToolsTest`, which failed before.
- The steps of the issue on a client assembled from `main`: no answer before, the error above now.
- All unit tests of `hop-engine` and `hop-misc-mcp`, Spotless, Checkstyle and RAT. Not the full build.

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
cat > "$carpeta/pr1e.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE.

`PipelineEditor` keeps the error handling of a transform that is replaced by its XML, as it keeps the name and the place on the canvas. The `<transform>` element doesn't have it, so it can't have been left out on purpose.

**Tested**

- A new test in `PipelineEditorTest`, which failed before.
- The pipeline of the issue, run with the local engine. With 10 rows of which 2 fail, 8 go to *Good* and 2 to *Bad*, before and after the transform is replaced. On `main`, the pipeline stops with an error after it is.
- All unit tests of `hop-engine`, Spotless, Checkstyle and RAT. Not the full build.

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
cat > "$carpeta/pr1f.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE.

`XmlMetadataUtil` tells an enum constant by `instanceof Enum`, which is true for a constant with a body as well. It wrote such a constant as an empty element.

**Tested**

- New tests in `XmlMetadataUtilTest`, and one in `CassandraOutputMetaTest` that saves and reads every TTL unit. Both failed before.
- All unit tests of `hop-core` and `hop-engine`, Spotless, Checkstyle and RAT. Not the full build. One test fails here, on `main` as well, as it needs a font this machine doesn't have: `HopSvgGraphics2DTest.testDrawStringDoesNotPinUndisplayableText`.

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
cat > "$carpeta/pr1g.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE.

A remote pipeline or workflow now always ends, with an error when its status can't be read any more.

- One lost answer doesn't end the run. Hop logs it and tries again at the next poll. After 5 failed polls in a row the run ends with an error, and the log says that it may still be running on the server. The Airflow engine already does it this way, with the same number.
- An answer that isn't a status, as from a server that was restarted, counts as a failed poll.
- The finished listeners are called in all of these cases. Among other things, a load balancing run configuration records the end of the run there.
- A finished listener that fails is no longer called again by the next poll, as the timer is now cancelled first.

When nothing comes back at all, as when a firewall drops the packets, a poll only fails after 2 to 3 minutes, as Hop sets no time limit for its requests to a server. The run then ends after up to 15 minutes. I left that as it is.

`HOP_SERVER_RETRIES` works as before, within each poll. The manual pages of both engines explain what happens when the server doesn't answer.

**Tested**

- New tests in `RemotePipelineEngineTest` and `RemoteWorkflowEngineTest`, for a lost answer, a server that stays away and one that doesn't know the run. They failed before.
- `hop run` against a real Hop server, for the 8 cases of the issue. With 3 seconds without an answer, both runs end well. In the other cases both end with exit code 1 and the cause in the log. With `HOP_SERVER_RETRIES=3` they also get through 12 seconds. The same with a firewall that drops the packets, with fewer TCP retries to make it shorter.
- All unit tests of `hop-engine` and the Airflow plugin, Spotless, Checkstyle and RAT. Not the full build.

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
cat > "$carpeta/pr1h.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE.

- `Pipeline` only clears the stop of an earlier run of the same object. On its first run, a stop is one of this run, that came while the engine was getting ready.
- A pipeline that is stopped while it gets ready still starts and finishes, so every listener and extension point sees a normal end. But no transform processes a row, and the work that is done once per run, like truncating a table, is skipped.
- A stop is no longer taken for a transform that failed to initialize.
- Clearing the stopped state makes the next stop work again. That also goes for `clearError()`, which is meant for single-threaded pipelines.
- `PrepareExecutionPipelineServlet` and `StartPipelineServlet` clear the stop of a pipeline that was stopped while it waited, so that it can still be started.

A pipeline that is stopped after it started, but before its first row, still empties the table of *Table output*. That has another cause, in the transform itself.

**Tested**

- A new `PipelineStopWhilePreparingTest`, and a test for both servlets. They failed before.
- In `PipelineExecutionContextTest`, a helper waited for the threads that processed a row. A transform that was stopped before has no such thread, so it now also waits for the ones that disposed.
- A Hop server with SQLite, and a stop while the transforms initialize: 12 of 12 tables were emptied before, none are now. A pipeline that was started again can be stopped again.
- All unit tests of `hop-engine`, and of the plugins that run pipelines: Pipeline Executor, Workflow Executor, Mapping, Metadata Injection, the Pipeline and Repeat actions, and the single-threaded engine. Spotless, Checkstyle and RAT. Not the full build.
- `HopRunShutdownHookEngineTest.workflowSignalledBeforeItStartsIsStopped` hangs now and then. It does on `main` as well, and it runs a workflow without a pipeline.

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
cat > "$carpeta/pr1i.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE.

*Table output* and the bulk loaders for SQL Server, Snowflake, Vertica, Redshift and CrateDB leave their table alone when the pipeline is stopped, or fails, before its first row. *DuckDB bulk loader* already did.

- An input without rows still truncates the table, as the manual says.
- *Redshift bulk loader* can load a file that is already on S3. After a stop without rows it now skips that too, or it would add the file to the rows that it kept.
- With several copies of *Table output*, the engine truncates the table before the run. That doesn't change.
- The manual pages that explain what an empty input does now also explain this.

**Tested**

- A new test for each of the six transforms, which failed before.
- `hop run` with SQLite, for a *Table input* that is stopped before its first row, and for one with a query that fails. The 5 rows of the table were gone before, and are still there now.
- All unit tests of the six modules, Spotless, Checkstyle and RAT. Not the full build. The bulk loaders weren't run against a real database.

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
cat > "$carpeta/pr6.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE, part of #9052.

`get_documentation` is a read tool, and needs no project. It returns a page of the user manual that comes with the MCP plugin:

- `kind` and `id` give the page of a plugin: a transform, an action, a metadata type or a database. The page is the one its *Help* button opens.
- `page` gives a page by its address, as links in other pages have it, and `section` one section of it.
- `search` lists the pages that have all the words. Those that have them in the title go first, then in the description.
- A page of more than 30,000 characters is cut there, with the list of its sections.

The build copies the pages of `docs/hop-user-manual` into the jar. That adds 2.1 MB.

**Worth a look in review**

- Of the 463 transforms, actions, metadata types and databases I tried, all but `BeamHiveCatalogInput` and `SurefireReportOutput` have a page.
- A search reads the pages each time: 0.2 seconds for the 689 there are.

**Tested**

- New tests in `McpGetDocumentationToolTest`. The tests that cover every tool, such as `McpSecurityTest`, cover it too.
- The scripts of the three mcp integration tests, over STDIO and HTTP, against a small client assembled from this branch.
- All unit tests of `hop-misc-mcp`, Spotless, Checkstyle and RAT. Not the full build.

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
cat > "$carpeta/pr7.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE, part of #9052.

What `get_component_schema` lists is now what the edits set and the file keeps:

- Properties that the file leaves out are no longer listed, and an edit that names one says so.
- A coded integer is listed with its codes. An edit takes the code or the number.
- A value that the plugin doesn't take is reported as not set.
- Objects in the items of a list are listed with their own keys.

And it says more about a key, where the plugin does: `description`, `default` for what a new transform or action has, and `metadataType` for one that names a metadata object, such as `rdbms`.

**In numbers**, for the 364 transforms and actions of a client with the optional plugins: of 4,856 keys, 1,917 now have a description, 1,115 a default and 188 a list of values. A schema has 1.1 kB on average, and 8.4 kB at most.

**Worth a look in review**

- `MetadataPropertySetter` reads a property again after it sets it, to see whether the plugin took the value. When there is no getter, or it gives null, the value counts as taken.
- The AI Assistant of Hop GUI uses the same setter, so it reports those values as well.

**Tested**

- New tests for the keys and the setter in `hop-engine`, and for the tool.
- Every listed key of those 364 plugins, set with a value of its type, saved and read back. Seven aren't kept: six only take certain texts, and the TTL unit of *Cassandra output* is a bug of its own.
- The scripts of the three mcp integration tests, over STDIO and HTTP, against a small client assembled from this branch.
- All unit tests of `hop-engine` and `hop-misc-mcp`, Spotless, Checkstyle and RAT. Not the full build.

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
cat > "$carpeta/pr9.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE, part of #9052. The issue says what the scope allows and why.

With *Manage tools* on, which is off by default, an agent can create projects and environments, set their variables, and install plugins of the marketplace. Over HTTP, access tokens need `hop.manage`.

- `McpManageTools` has the six tools. It uses `IProjectsService` and `IPluginInstallService`, so the MCP plugin needs neither the projects plugin nor the marketplace.
- `IProjectsService` gets `reload()` and `getParentProject()`, and `IPluginInstallService` gets `findAvailable()`. They are default methods.
- The projects are read again before each call. `hop mcp serve` runs for long, and would undo what Hop GUI saved meanwhile.
- A new project can be served right away. It inherits the MCP configuration from its parent project, or gets a copy of the one that is served. The answer has the command.
- What fails halfway is removed again.

**Worth a look in review**

- With `--in-memory` and the options that imply it, nothing would be saved. The tools refuse then.
- `install_plugin` uses `EnvironmentApplier`, as `hop template` does. The plugin is there after a restart, and the answer says so.

**Tested**

- New tests in `McpManageToolsTest`, `ProjectsServiceTest` and `PluginInstallServiceExtensionPointTest`. The tests that cover every tool, such as `McpSecurityTest`, cover these too.
- The mcp integration test makes a project and an environment, and serves that with the command it got. Another process adds a project meanwhile, and it is kept.
- `install_plugin` with the Parquet plugin from Maven Central: after a restart, `get_component_schema` knows its transforms.
- All unit tests of `hop-misc-projects`, `hop-misc-marketplace` and `hop-misc-mcp`, Spotless, Checkstyle and RAT. Not the full build.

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

# Algo nuevo que no se apoya en nada: aviso y pull request
novedad() {
  echo
  echo "$1. $2 (aviso y pull request)"
  echo "    $6"
  if pregunta "    ¿Publicar?"; then
    aviso "$1" "$4"
    cambio "$1" "$3" "$5" false
  fi
}

# Una entrega que se apoya en otro pull request: hasta que lo fusionen solo cabe como borrador.
# El octavo dato es el titulo de su aviso, si no lo tiene ya
apoyada() {
  local n=$1 que=$2 rama=$3 titulo=$4 base=$5 base_en=$6 fusionado=$7 del_aviso=${8:-} detras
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
    if pregunta "    ¿Publicar?"; then
      if [ -n "$del_aviso" ]; then aviso "$n" "$del_aviso"; fi
      cambio "$n" "$rama" "$titulo" false
    fi
    return
  fi
  echo "    Se apoya en $base, y eso aún no está fusionado."
  echo "    Te recomiendo: NO todavia. Como borrador enseñaría también esos otros cambios."
  if pregunta "    ¿Publicarlo ya como borrador?"; then
    { echo "_Draft until $base_en is merged: until then it also shows the changes of that pull request, which it builds on._"
      echo
      cat "$carpeta/pr$n.md"; } > "$carpeta/con-nota.md"
    mv "$carpeta/con-nota.md" "$carpeta/pr$n.md"
    if [ -n "$del_aviso" ]; then aviso "$n" "$del_aviso"; fi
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
fallo 1d 'El MCP de Hop no contesta nunca si a un plugin le falta una clase' mcp-answer-on-missing-class \
  '[Bug]: hop mcp serve never answers a call that needs a class a plugin misses' \
  'hop mcp serve answers a call that needs a class it can not load, fixes #ISSUE'
fallo 1e 'Al reemplazar un transform, filas buenas acaban en la rama de errores' replace-keeps-error-handling \
  '[Bug]: Replacing a transform loses its error handling, and good rows go where the failed ones went' \
  'Replacing a transform keeps its error handling, fixes #ISSUE'
fallo 1f 'No se guarda la unidad de caducidad de Cassandra' save-enum-with-body \
  '[Bug]: The TTL unit of Cassandra output is not saved' \
  'Keep an enum constant with a body when a transform is saved, fixes #ISSUE'
fallo 1g 'hop run espera para siempre si el Hop Server deja de contestar' remote-run-always-ends \
  '[Bug]: hop run waits forever when a Hop server does not answer one status request' \
  'A remote run ends when its Hop server stops answering, fixes #ISSUE'
fallo 1h 'La orden de parar un pipeline que se está preparando se pierde' stop-preparing-pipeline \
  '[Bug]: A stop of a pipeline that is getting ready is lost, and can empty its table' \
  'A stop of a pipeline that is getting ready is no longer lost, fixes #ISSUE'
fallo 1i 'Parar o fallar antes de la primera fila vacía la tabla de destino' stopped-does-not-empty-table \
  '[Bug]: Table output empties its table when the pipeline is stopped or fails before the first row' \
  'A pipeline that is stopped before its first row no longer empties the table, fixes #ISSUE'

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

novedad 6 'El agente puede leer el manual de Hop' mcp-get-documentation \
  '[Feature Request]: hop mcp serve: get_documentation, to read the user manual page of a plugin' \
  'hop mcp serve: get_documentation returns the user manual page of a plugin, fixes #ISSUE' \
  'Te recomiendo: SÍ. No depende de nada.'
novedad 7 'El agente ve para que sirve cada opcion, su valor inicial y sus valores posibles' mcp-all-options \
  '[Feature Request]: get_component_schema: only keys the file keeps, and what each is for' \
  'get_component_schema says what a property is for, its default and its values, fixes #ISSUE' \
  'Te recomiendo: SÍ. No depende de nada.'
opciones=$(gh api "repos/$REPO/pulls?state=all&head=$CUENTA:mcp-all-options" \
  --jq '.[0] | select(.merged_at) | "si"')
apoyada 8 'Parametros, manejo de errores, copias y particiones' mcp-pipeline-settings \
  'hop mcp serve: propose parameters, error handling, copies and partitioning, fixes #ISSUE' \
  'la entrega 7' 'the pull request for get_component_schema' "$opciones" \
  '[Feature Request]: hop mcp serve: propose parameters, error handling, copies and partitioning'
novedad 9 'Crear proyectos y entornos, e instalar plugins' mcp-manage-scope \
  '[Feature Request]: hop mcp serve: a manage scope, to create projects and environments and install plugins' \
  'hop mcp serve: a manage scope, to create projects and environments and install plugins, fixes #ISSUE' \
  'Te recomiendo: SÍ, si lo quieres en la 2.21. Es un permiso nuevo: pueden pedir cambios.'

echo
if [ -n "$direcciones" ]; then
  echo "Listo. Copia estas direcciones en la conversación con Claude:"
  printf '%s' "$direcciones"
else
  echo "No se ha publicado nada."
fi
