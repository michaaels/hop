#!/usr/bin/env bash
# Responde a las revisiones de apache/hop y publica allí lo que ya está listo de lo preparado en
# michaaels/hop. Mira qué toca, lo enseña y hace una sola pregunta. Usa tu propia sesión de GitHub (el
# programa gh): ni guarda ni muestra tu contraseña. Se puede repetir sin duplicar nada.
set -euo pipefail

REPO=apache/hop
export CUENTA=michaaels

if ! command -v gh >/dev/null; then
  if [ -n "${TERMUX_VERSION:-}" ]; then
    echo "Falta GitHub CLI. Instálalo con:  pkg install gh git"
  else
    echo "Falta GitHub CLI. Instálalo con:  sudo dnf install gh"
  fi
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
al_salir() {
  local estado=$?
  rm -rf "$carpeta"
  if [ "$estado" != 0 ]; then
    echo >&2
    echo "Se ha cortado a medias. Repite la misma orden: sigue por donde iba y no duplica nada." >&2
  fi
}
trap al_salir EXIT
cat > "$carpeta/respuesta10349.md" <<'FIN_DEL_TEXTO'
Thanks, good catch! Fixed in 205d911a as you suggest: the files give their own path, and a name that is no path falls back to the move.

`HopVfsMoveFileTest` has a folder with a `%` now, which `getFilename()` got wrong as well, and one with a `[`, which is no path for VFS. I can't run it on Windows either.
FIN_DEL_TEXTO
cat > "$carpeta/respuesta10350.md" <<'FIN_DEL_TEXTO'
Thanks! Both are fixed, in c6be9fad and 4759b85a:

- The location is read first, and nothing is started when that fails, also with one on a server that is gone. One that can be read but doesn't show the run, as on a full disk, left a workflow running without a word too: `start_execution` says so in a `note` now, and `stop_execution` can stop it. All with tests.
- THREAT_MODEL.md and SECURITY.md tell of the run scope.

I also tried it with a Caching File, a remote and a PostgreSQL location, and with a stand-in for Elasticsearch that shows a run a second late.

b9d3e85c fixes two more things that I found while looking for the same kind of problem. `get_execution` sometimes said that there was no execution while Hop was saving it: 42 of 1,072 times, with a Caching File location. And a run configuration of an engine that isn't installed was said not to exist.

It's joined with `main` in d59c7cee. Could you take another look?
FIN_DEL_TEXTO
cat > "$carpeta/respuesta10352.md" <<'FIN_DEL_TEXTO'
Thanks! Both are fixed:

- A hop that had all rows gives a warning when it becomes the error hop, in 6c7f7d40.
- An empty default value or description empties it, in 6169082b. An empty value for any other property was skipped without a word as well: the edit is refused now, and says that it can't empty one.

`max_errors`, `max_pct_errors` and `min_pct_rows` have to be a whole number or a variable now. Hop doesn't start a pipeline with anything else in them.

It's joined with `main` in 11dbf459. Could you take another look?
FIN_DEL_TEXTO
cat > "$carpeta/respuesta10354.md" <<'FIN_DEL_TEXTO'
Thanks, good that you tried that! It's fixed in 0b09c12b and 6d95c6da, for both tools:

- A text in quotes after the name of a secret is masked, also with a type, a comma or `||` in between. So is the word after an option such as `--token`, and a private key.
- Names that only match a redact pattern count too, also without quotes, and so do names such as `KEY_PASSPHRASE` and `AccountKey`.
- `get_execution_log` goes through the same code, so it masks them as well.
- `McpNamedSecretsTest` has your examples, and the manual says what is still served: a secret without its name, as after `IDENTIFIED BY`.

05a5baa1 fixes more that I found while looking for the same kind of problem: a link was followed out of the project, a file in UTF-16 was served without being redacted, and so was a secret on more than one line. And 2bec740d refuses an edit with the asterisks of a masked secret, so that an agent can't write them over the secret.

The default value of a parameter such as `DB_PASSWORD` is still served, as `get_transform` does. I have a change for that, on top of #10276.

It's joined with `main` in 4871813b. Could you take another look?
FIN_DEL_TEXTO
cat > "$carpeta/respuesta10276.md" <<'FIN_DEL_TEXTO'
It's joined with `main` now, in ecb75329, as #10274, #10318 and #10320 are in. The code that hides secrets is the same as when you approved it. The unit tests of `hop-misc-mcp` and the three mcp integration tests pass.

`compare_files` and `get_metadata_object` are both in the lists of tools and in the manual. #10322 and #10327 touch the same lists: whichever goes in later, I'll join it again.
FIN_DEL_TEXTO
cat > "$carpeta/respuesta10322.md" <<'FIN_DEL_TEXTO'
I went through this once more for the kind of thing you found, in 10be1454 and 34e48224:

- When a variable to remove is in another file of the environment, the refusal says which one.
- A variable can have a name such as `AÑO`.
- THREAT_MODEL.md and SECURITY.md cover this scope. The row in THREAT_MODEL.md is the same as in #10327, so they don't conflict.
FIN_DEL_TEXTO
cat > "$carpeta/respuesta10327.md" <<'FIN_DEL_TEXTO'
The row in THREAT_MODEL.md no longer names the tools that write one by one, in c38dabe9. It stays true with the scope of #10322 that way, which has the same row, so they don't conflict.
FIN_DEL_TEXTO
cat > "$carpeta/respuesta10334.md" <<'FIN_DEL_TEXTO'
One more of the same kind, in 0c7e8061. Renaming a file in the Explorer updates the files that use it and loads their tabs again, so changes that weren't saved there were gone. It asks to save them first now, as the rename of a metadata object does, and has a UI test.
FIN_DEL_TEXTO
cat > "$carpeta/issue1j.md" <<'FIN_DEL_TEXTO'
### Apache Hop version?

SNAPSHOT-20261230

### Java version?

OpenJDK 21

### Operating system

Linux

### What happened?

A pipeline or workflow is open in Hop GUI, and something else changes its file: a `git pull`, another editor, another Hop GUI, an AI agent that works through `hop mcp serve`. One of the two changes is then lost, and nobody is told.

**Steps to reproduce**

1. Open a pipeline in Hop GUI and change something, without saving it.
2. Change the file outside Hop GUI, such as the description of a transform.
3. Save in Hop GUI. The change from outside is gone, without a question.

With *Reload file if changed on filesystem* on, which is off by default, it is the other one that is lost: a second after step 2 the tab is reloaded, without a question. The same happens to what you change within a second after your own save.

**What I expected**

- Saving asks before it replaces what something else wrote.
- A tab with changes that aren't saved keeps them. The SQL editor of the database perspective does that already.

Next to it: when you close a tab, answer *Yes* to saving it, and then call off the save, such as with *No* to *Overwrite?*, the tab closes without saving.

I have a fix with tests, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: Hop Gui
FIN_DEL_TEXTO
cat > "$carpeta/pr1j.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE.

Hop GUI asks before a save undoes what something else wrote to the file, such as a `git pull` or an AI agent. That goes for pipelines, workflows, text files and the SQL editor.

- `FileChangeGuard` keeps the hash of the file as the tab last read or wrote it, and compares that before a save. Only what is in the file counts, so a `git checkout` and back asks nothing.
- *No* leaves both the file and the tab as they are, and is what Enter answers. *Save as* to a file that exists asks once, as before.
- With *Reload file if changed on filesystem* on, a tab with changes that aren't saved isn't reloaded. The SQL editor did that already.
- A tab stays open when you close it, answer *Yes* to saving, and then call off the save. It closed without saving before.

**Worth a look in review**

- A save reads the file once more, to compare it. On a remote file system that is another request.
- Metadata objects can still be overwritten this way. I left them out to keep this small.

**Tested**

- A new `SaveChangedFileUiTest`, with the real tabs and dialogs of a pipeline and a workflow, and `FileChangeGuardTest` and `HopGuiFileRefreshDelegateTest`.
- Hop GUI itself on Linux, with the reload option off and on.
- The unit tests of Hop GUI in `hop-ui`, and the UI tests of the pipeline and workflow canvas in `hop-ui-rcp`. Spotless, Checkstyle and RAT. Not Hop Web, and not the full build.

------------------------

- [ ] Run `mvn clean install apache-rat:check` to make sure basic checks pass. A more thorough check will be performed on your pull request automatically.
- [x] If you have a group of commits related to the same change, please squash your commits into one and force push your branch using `git rebase -i`.
- [x] Mention the appropriate issue in your description (for example: `addresses #123`), if applicable.

To make clear that you license your contribution under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
you have to acknowledge this by using the following check-box.

- [ ] I hereby declare this contribution to be licensed under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
- [ ] In any other case, please file an [Apache Individual Contributor License Agreement](https://www.apache.org/licenses/icla.pdf).
FIN_DEL_TEXTO
cat > "$carpeta/issue1k.md" <<'FIN_DEL_TEXTO'
### Apache Hop version?

SNAPSHOT-20261230

### Java version?

OpenJDK 21

### Operating system

Linux

### What happened?

To list the newest executions, a *Caching File* location reads every file in its folder, and each one twice. So a list takes longer with every execution that is kept, whatever the limit is. That goes for the execution information perspective, for `getExecInfo` on a Hop server and for the MCP server.

I noticed it with an old laptop as the Hop server. With 66 executions kept there, a list took 7 to 10 seconds.

**Steps to reproduce**

1. Keep 2,000 executions in a Caching File location.
2. List the newest 100, for example in the execution information perspective.

All 2,000 files are read.

**Cause**

`CachingFileExecutionInfoLocation.retrieveIds` gets the limit and doesn't use it. It loads each file to filter it, and loads it again to find its children.

Loading a file is slow as well. Each time a new `ObjectMapper` is made, which has to find out again how to read the classes, and `ExecutionDataSetMetaDeserializer` makes one more for each set of sample rows.

I have a fix with tests, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: Hop Server
FIN_DEL_TEXTO
cat > "$carpeta/pr1k.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE.

A *Caching File* location reads its files from the newest to the oldest, and stops when it has as many executions as asked for. The list is the same as before: an execution is dated by its file, so an older file has none that is newer.

- To find an execution its file is read once, not twice.
- A file without a date is read whatever the limit is, as only its content tells how new it is. Not every file system gives one.
- One `ObjectMapper` reads all the files.

**Worth a look in review**

- The dates of all files are asked for first. On a remote file system that doesn't give them with the list of files, that can be a request for each of them. Before, each of them was read.

**Tested**

- New tests tell which files are read: with and without children, with a filter, without a limit, and with a file that has no date.
- The newest 100 of 2,000 executions took 1.1 to 1.4 seconds and now take 0.1. The first time after a start it was 3.7 seconds and is now 0.4 to 0.6.
- All unit tests of `org.apache.hop.execution`, Spotless, Checkstyle and RAT. Not the full build, and no remote file system.

------------------------

- [ ] Run `mvn clean install apache-rat:check` to make sure basic checks pass. A more thorough check will be performed on your pull request automatically.
- [x] If you have a group of commits related to the same change, please squash your commits into one and force push your branch using `git rebase -i`.
- [x] Mention the appropriate issue in your description (for example: `addresses #123`), if applicable.

To make clear that you license your contribution under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
you have to acknowledge this by using the following check-box.

- [ ] I hereby declare this contribution to be licensed under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
- [ ] In any other case, please file an [Apache Individual Contributor License Agreement](https://www.apache.org/licenses/icla.pdf).
FIN_DEL_TEXTO
cat > "$carpeta/issue1l.md" <<'FIN_DEL_TEXTO'
### What would you like to happen?

A *Remote location* asks its Hop server for the ids of the newest executions, and then twice for each of them: once for the execution, with the whole pipeline or workflow in it, and once for its state with the logging text. A list of 100 takes 201 requests.

It also filters after reading. For a list of 100 it looks at the newest 1,000 executions and no further, while a database location searches all it has.

I would like `getExecInfo` to have a type that gives a list in one answer, with the filters of the execution information perspective, and a Remote location that uses it. A Remote location on a server that doesn't have it yet should keep working.

I have this with tests, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: Hop Server
FIN_DEL_TEXTO
cat > "$carpeta/pr1l.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE.

`getExecInfo` has a new type `LIST`: the newest executions with their state in one answer, without the pipeline or workflow itself and its logging text. The server applies the filters of the execution information perspective. A *Remote location* uses it, so a list takes one request.

- A server from before 2.21 answers with an error. The location then asks for the executions one by one, as before. That server logs the error each time.
- A text that can be part of a date is compared on this side, as the server can be in another time zone. When that leaves too few, or a selector filters on something else, the location asks once more, for ten times as many. That is how far it looked before.
- It lists the executions that another one started too, when it is asked for them and the location on the server can.
- The manual describes the new type.

**Worth a look in review**

- The newer JSON API of the server doesn't have this. I can add it there as well.

**Tested**

- A new `RemoteExecutionInfoLocationTest` lists from a Hop server inside the test and tells what was requested: with filters, with a date, from a server without the type, and when there is no answer.
- A list of 50 from a server on the same computer took 0.6 to 1.9 seconds, and now takes 0.1 to 0.5.
- All unit tests of `org.apache.hop.execution` and `org.apache.hop.www`, Spotless, Checkstyle and RAT. Not the full build.

------------------------

- [ ] Run `mvn clean install apache-rat:check` to make sure basic checks pass. A more thorough check will be performed on your pull request automatically.
- [x] If you have a group of commits related to the same change, please squash your commits into one and force push your branch using `git rebase -i`.
- [x] Mention the appropriate issue in your description (for example: `addresses #123`), if applicable.

To make clear that you license your contribution under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
you have to acknowledge this by using the following check-box.

- [ ] I hereby declare this contribution to be licensed under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
- [ ] In any other case, please file an [Apache Individual Contributor License Agreement](https://www.apache.org/licenses/icla.pdf).
FIN_DEL_TEXTO
cat > "$carpeta/issue1m.md" <<'FIN_DEL_TEXTO'
### Apache Hop version?

SNAPSHOT-20261230

### Java version?

OpenJDK 21

### Operating system

Linux

### What happened?

Each time a *Caching File* location saves an execution, that execution is gone for a moment. Whoever looks for it then finds nothing: the execution information perspective, `getExecInfo` on a Hop server, or the MCP server. A running pipeline or workflow is saved every few seconds.

I noticed it with a Hop server that I had slowed down for a test. The test started a workflow there with the MCP server, asked how it went, and got the answer that there is no such execution.

**Steps to reproduce**

1. Save an execution over and over in one thread.
2. Read it with `getExecution` in another thread.

Now and then the second one gets `null`.

**Cause**

`CacheEntry.writeToDisk` writes the new file next to the old one, deletes the old one, and then renames the new one. Between the last two there is no file.

`ConfigFileSerializer` had the same problem with the configuration files of Hop, and replaces them in one step now.

I have a fix with a test, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: Hop Server
FIN_DEL_TEXTO
cat > "$carpeta/pr1m.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE.

A *Caching File* location puts the new file of an execution in the place of the old one in one step, so whoever reads it meanwhile gets the old one or the new one.

- `HopVfs.replaceFile` does that for files on a local disk. On other file systems it still is a delete and a move.
- When the step is refused, it also falls back to that. Windows can do so while somebody has the file open.

**Tested**

- A new test reads an execution while another thread saves it 300 times. It failed before, and passes now.
- `HopVfsMoveFileTest` replaces a file on a local disk, and on a file system that can't rename.
- With the slow Hop server where I found this: three rounds of runs, stops and reads, without a failure.
- All unit tests of `org.apache.hop.execution` and `org.apache.hop.core.vfs`, Spotless, Checkstyle and RAT. Not the full build, and not Windows.

------------------------

- [ ] Run `mvn clean install apache-rat:check` to make sure basic checks pass. A more thorough check will be performed on your pull request automatically.
- [x] If you have a group of commits related to the same change, please squash your commits into one and force push your branch using `git rebase -i`.
- [x] Mention the appropriate issue in your description (for example: `addresses #123`), if applicable.

To make clear that you license your contribution under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
you have to acknowledge this by using the following check-box.

- [ ] I hereby declare this contribution to be licensed under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
- [ ] In any other case, please file an [Apache Individual Contributor License Agreement](https://www.apache.org/licenses/icla.pdf).
FIN_DEL_TEXTO
cat > "$carpeta/issue19.md" <<'FIN_DEL_TEXTO'
### What would you like to happen?

Part of #10335 (a person and an agent in the same project) and #9052 (MCP harvesting and server support).

With *Reload file if changed on filesystem* on, Hop GUI reads the file of a tab again when something else writes it, such as an agent that applies a proposal with `hop mcp serve`, or a `git pull`. The canvas then shows the new version, but not what is new about it. In a large pipeline you don't notice one changed transform, and you may not even see that anything happened.

**What I'd like**

After such a reload, the canvas marks the transforms, actions and hops that are new, and those that have other settings. The marks stay until you click on the empty canvas, so you see them when you come back to Hop GUI later.

With that, a person can follow in Hop GUI what an agent does through `hop mcp serve`, on the desktop and in Hop Web, without anything new between the two.

I have this working with tests, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: Hop Gui
FIN_DEL_TEXTO
cat > "$carpeta/pr19.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE, part of #10335 and #9052.

When a tab reads its file again because something else changed it, the canvas marks what is new or has other settings. An agent that applies a proposal with `hop mcp serve` can be followed that way in Hop GUI, and so can a `git pull`.

![A pipeline after an agent changed it: three hops and two transforms are new, one transform has other settings](https://raw.githubusercontent.com/michaaels/hop/mcp-drafts/textos/19.png)

- `CanvasChanges` compares the pipeline or workflow before and after the reload: transforms or actions by name, with their settings and error handling, and hops. Where something is on the canvas doesn't count, and what was only renamed is changed, not new.
- The painters draw the marks, so Hop Web has them as well. They look like the ones of the visual diff in the git perspective.
- The marks of several reloads add up. A click on the empty canvas removes them, and so does putting something back as it was, such as when the agent undoes its change.
- The tooltip of a marked transform or action says that it was added or changed outside of the tab.
- The undo button takes the reload back as one step.

**Worth a look in review**

- What was deleted isn't shown: there is nothing left on the canvas to mark.
- A changed password doesn't count, as AES2 never writes one twice the same.
- It needs *Reload file if changed on filesystem*, which is still off by default. The guide for `hop mcp serve` says so now.
- In Hop Web, 98 of 99 changes showed up by themselves within about a second. One didn't within five seconds, and I couldn't reproduce it. The reload itself isn't new, so I left that alone.

**Tested**

- `CanvasChangesTest`, a new test in `PipelineCanvasSvgRendererTest`, and one in `SaveChangedFileUiTest` with the real tabs of a pipeline and a workflow.
- Hop GUI on Linux and Hop Web on Tomcat, with every plugin, while an MCP client changed an open pipeline through `hop mcp serve`. The picture is from Hop Web.
- The unit tests of `hop-ui`, and the UI tests of the pipeline and workflow canvas in `hop-ui-rcp`. Spotless, Checkstyle and RAT. Not the full build.

------------------------

- [ ] Run `mvn clean install apache-rat:check` to make sure basic checks pass. A more thorough check will be performed on your pull request automatically.
- [x] If you have a group of commits related to the same change, please squash your commits into one and force push your branch using `git rebase -i`.
- [x] Mention the appropriate issue in your description (for example: `addresses #123`), if applicable.

To make clear that you license your contribution under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
you have to acknowledge this by using the following check-box.

- [ ] I hereby declare this contribution to be licensed under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
- [ ] In any other case, please file an [Apache Individual Contributor License Agreement](https://www.apache.org/licenses/icla.pdf).
FIN_DEL_TEXTO
cat > "$carpeta/issue5.md" <<'FIN_DEL_TEXTO'
### What would you like to happen?

Part of #9052 (MCP harvesting and server support). This proposes how a person in Hop GUI and an agent can work on the same project at the same time. I would like to agree on it before I write it.

### Context

With `hop mcp serve`, an agent makes proposals for files of a project that a person may have open in Hop GUI. The person can't see them there: they show up in the chat of the agent, and in the file once they are applied.

My connector for Hop 2.20 shows in Hop GUI and Hop Web what an agent changes, under the name *Live Sync*. The two steps below keep what worked there. The first is worth having without the second.

That a person and an agent don't undo each other's changes is a bug of its own. I sent a fix for it: Hop GUI asks before a save replaces what something else wrote.

### Step 1: proposals in Hop GUI

- When a person turns it on, Hop GUI itself offers an agent the tools of `McpToolSet` for the open project. A proposal then builds on what the tab shows, and not on what was saved last. I tried `McpToolSet` in the process of Hop GUI, with the variables and metadata of the window, and it works there as it is.
- A panel lists the proposals with their diff and findings. The person applies or rejects them there, as with the proposals of the AI Assistant. In an open tab that is one undo step.
- The person sees which agent is connected and what it is doing, and can disconnect it.
- In Hop Web the agent connects with a link that the person copies from their window. The link works once, for two minutes, and for that window alone. A caller without one gets the same answer whether or not anyone is working.

### Step 2: see it on the canvas

- What a proposal adds, changes or deletes is marked on the canvas before it is applied.
- After it is applied, the person can step through the changes.

### What I would leave out

- An agent that clicks around in Hop GUI. It only makes proposals.
- Files as the channel between an agent and Hop GUI. My connector uses a folder in the project for that on the desktop. With the tools in Hop GUI itself it isn't needed.

### To agree on

1. **Where the tools run.** I would let Hop GUI serve them. The alternative is that `hop mcp serve` stays the only server, and Hop GUI connects to it.
2. **How an agent connects on the desktop.** I would use a port on 127.0.0.1 and the same kind of link as in Hop Web.
3. **Who applies.** When a person can apply in Hop GUI, I would leave the apply tools off there by default.

### Issue Priority

Priority: 3

### Issue Component

Component: AI, Component: Hop Gui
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
- `list_executions` and `get_execution` read a location again when a file in it is empty or gone for a moment, as Hop is writing it. With a File location, 3 of 568 reads failed that way while pipelines ran.

**Tested**

- New tests in `McpRunToolsTest` run pipelines and workflows with the engines of Hop: parameters, failures, a stop while the pipeline gets ready, the limits, two callers, and the end of the server. The tests that cover every tool, such as `McpSecurityTest`, cover these too.
- The scripts of the three mcp integration tests, over STDIO and HTTP, against the default client built from `main` with this branch.
- A pipeline with a wrong column name on SQLite: run, read the failure, propose and apply the fix, and run again, all through `hop mcp serve`.
- 80 pipelines, 4 at a time, with 1,900 reads of their location meanwhile: no errors.
- 60 executions that are stopped right after their start: all of them stop.
- All unit tests of `hop-misc-mcp`, Spotless, Checkstyle and RAT. Not the full build.

#10322 adds a scope too, in the same places: I'll update this one when that is in.

------------------------

- [ ] Run `mvn clean install apache-rat:check` to make sure basic checks pass. A more thorough check will be performed on your pull request automatically.
- [x] If you have a group of commits related to the same change, please squash your commits into one and force push your branch using `git rebase -i`.
- [x] Mention the appropriate issue in your description (for example: `addresses #123`), if applicable.

To make clear that you license your contribution under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
you have to acknowledge this by using the following check-box.

- [ ] I hereby declare this contribution to be licensed under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
- [ ] In any other case, please file an [Apache Individual Contributor License Agreement](https://www.apache.org/licenses/icla.pdf).
FIN_DEL_TEXTO
cat > "$carpeta/pr3.md" <<'FIN_DEL_TEXTO'
Part of #10277 and #9052, the second step named there: the run scope with the remote engines.

`start_execution` now also takes a run configuration with the remote engine, so an agent can run a pipeline or workflow on a Hop server, read how it went and stop it.

- The run configuration names the execution information location that shows what the server records: a *Remote location* on that server, or one that both reach, such as a database. The server records a run under an id of its own, and that is the id the tools use. The server now tells it with the status. A server that is older is searched for it.
- Before anything is sent, the server has to answer and the location has to be readable. The message tells what is wrong, for example `answers with HTTP status 401`.
- The remote engines stop following a run after one request that fails, while it goes on at the server. `McpRemoteRun` keeps asking, for up to 10 minutes of silence, and repeats a stop until the run has ended.
- Hop's client for a server waits for up to 3 minutes when nothing comes back, as behind a connection that is down. `McpServerWait` gives a server 15 seconds to answer. What is read from it can take longer, as long as it answers when it is asked for its status. The tools say then that the server doesn't answer or can't be reached, and that what runs there can go on.
- What still runs on the server is stopped when `hop mcp serve` ends, also by a signal.

**Two changes in the engine**

The status of a pipeline or workflow on a Hop server has `execution_id`, the id of its execution in an execution information location. Without it, a run could only be found by reading the newest executions of that location. On an old laptop as the Hop server, with 66 executions kept, that took longer than `start_execution` waits.

`ExecutionBuilder.executionParentId` took the servlet that starts a run for its parent execution. So everything a Hop server ran was left out of lists without children, in `list_executions` and wherever else only parents are listed. Each is a commit of its own, and I can open a separate pull request for them if you prefer.

**Worth a look in review**

- Hop sends the server the metadata of the project and its variables, passwords included, as it does for `hop run`. The page says so.
- A server doesn't record which file it was sent. When files are excluded, `get_execution` and `list_executions` only serve what this `hop mcp serve` started there.
- When `hop mcp serve` is killed, a run on a server goes on. Nothing can stop it from here then.

**Tested**

- `McpRemoteRunTest` runs pipelines and workflows on a Hop server inside the tests: a login that is refused, a server that is silent for 3 seconds, one that takes connections and never answers, one that forgot the run, a pipeline it can't get ready, one that keeps 150 other executions, one that doesn't tell the id, and the end of `hop mcp serve`.
- The second mcp integration test starts a Hop server and uses it.
- Against Hop servers in processes of their own, 2.21 from this branch and the 2.20 release, with a Caching File, a File and a database location.
- With that old laptop as the Hop server: runs that go well and that fail, stops, sessions that end halfway, and the network cut for 95 seconds. Every run is still followed and stopped after that.
- With a server slowed down as much as that laptop, together with the fixes for the lists of a Caching File and a Remote location: `start_execution` gave up after 30 seconds when the server had just started, and now takes 12 to 18. Once the server had warmed up it took 7 seconds, and now takes 2.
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
FIN_DEL_TEXTO
cat > "$carpeta/pr4.md" <<'FIN_DEL_TEXTO'
Part of #10277 and #9052, the third point of the issue: connection tests and the deep checks, in the run scope.

An agent can find out what is wrong before it runs anything: a table that isn't there, SQL the database refuses, a password that no longer works.

- `verify_file` does what the *Verify* button of Hop GUI does: each transform or action checks its settings. It returns errors and warnings, with the transform or action each is about. `validate_file` and `lint_file` connect to nothing, so they can't find these.
- `test_connection` connects to a database of the project, asks a Hop server for its status, or reads an execution information location. When that fails it gives the category, such as `AUTHENTICATION`, and what the driver or the server answered.
- What they call can hang. It gets a thread of its own, and the call answers after 45 seconds: `verify_file` with what was found until then, and the name of the transform that was busy. The server does 4 at the same time.

**Worth a look in review**

- With the Lint plugin, the second pipeline that was verified without Hop GUI waited forever for a display. `PipelineVerifyLintExtension` only asks for one in Hop GUI now. That is a commit of its own, with a test that hangs without it.
- A check can run code that the file holds, such as a script. That is why both are run tools, and why they don't take a proposal: it has to be applied first.
- Their messages quote settings, such as SQL and host names. Passwords are masked, also one that is saved with the connection.
- Other connection types, such as REST or mail, have a test in Hop GUI, each with code of its own in the editor. `test_connection` could offer them too if metadata types had one method for it. I left that out.

**Tested**

- `McpCheckToolsTest`: findings, parameters, checks that hang or break, the limit, and secrets in messages, also one in the default value of a parameter.
- In a Hop with nearly every plugin: a plugin that is missing, a pipeline of 400 transforms, names with spaces and accents, and a database type that isn't installed.
- The mcp integration tests, over STDIO and HTTP.
- PostgreSQL 16: a good connection, a wrong password, port, host and database, and a server that never answers. While that one was waited for, other calls were answered.
- A Hop server that runs, one that is down, and a wrong password.
- All unit tests of `hop-misc-mcp` and `hop-misc-lint`, Spotless and Checkstyle. Not the full build.

It builds on the pull request for the local engines, and touches the same pages and lists as the one for Hop servers. I will merge `main` into the one that comes last.

------------------------

- [ ] Run `mvn clean install apache-rat:check` to make sure basic checks pass. A more thorough check will be performed on your pull request automatically.
- [x] If you have a group of commits related to the same change, please squash your commits into one and force push your branch using `git rebase -i`.
- [x] Mention the appropriate issue in your description (for example: `addresses #123`), if applicable.

To make clear that you license your contribution under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
you have to acknowledge this by using the following check-box.

- [ ] I hereby declare this contribution to be licensed under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
- [ ] In any other case, please file an [Apache Individual Contributor License Agreement](https://www.apache.org/licenses/icla.pdf).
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
- The scripts of the three mcp integration tests, over STDIO and HTTP, against the default client built from `main` with this branch.
- All unit tests of `hop-engine` and `hop-misc-mcp`, Spotless, Checkstyle and RAT. Not the full build.

#10337 adds an edit too, on the same lines: I'll update this one when that is in.

------------------------

- [ ] Run `mvn clean install apache-rat:check` to make sure basic checks pass. A more thorough check will be performed on your pull request automatically.
- [x] If you have a group of commits related to the same change, please squash your commits into one and force push your branch using `git rebase -i`.
- [x] Mention the appropriate issue in your description (for example: `addresses #123`), if applicable.

To make clear that you license your contribution under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
you have to acknowledge this by using the following check-box.

- [ ] I hereby declare this contribution to be licensed under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
- [ ] In any other case, please file an [Apache Individual Contributor License Agreement](https://www.apache.org/licenses/icla.pdf).
FIN_DEL_TEXTO
cat > "$carpeta/issue10.md" <<'FIN_DEL_TEXTO'
### What would you like to happen?

Part of #9052 (MCP harvesting and server support).

"What uses the table `orders`?" is one of the first things an agent is asked, before a table changes or when a load goes wrong. The harvest knows the connection a transform uses, but not the table. So the agent reads one file after the other, or misses some.

So I would like the harvest to keep the tables that transforms and actions use, as nodes with the label `table`:

- `READS` and `WRITES` edges, from what a transform declares for lineage, its settings and its SQL, also when that is in a file of the project.
- The names as the project has them. A variable stays an expression, and no SQL is stored.
- When a table can't be told, such as one that a field names, that is kept as well. An agent then doesn't take what it finds for all there is.

I have this with tests, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: AI
FIN_DEL_TEXTO
cat > "$carpeta/pr10.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE, part of #9052.

`hop mcp harvest` keeps the database tables that transforms and actions use. `search_nodes` finds a table by its name, and `get_node` gives what reads, writes or uses it.

- A table comes from what a transform declares for lineage (`@RelationalLineage`, `IDeclaresLineage`), from its settings of the type `RDBMS_TABLE` and from its SQL. Nothing runs, and no database is asked for anything.
- `orders` and `public.orders` are two tables, and so is `orders` on two connections. `${SCHEMA}.orders` stays as it is written.
- When a table can't be told, the transform points to a table named `?` on its connection. `get_node` of another table on that connection names it as `unknownTables`, and so does a search that finds no table.

**Worth a look in review**

- The parser of the OpenLineage plugin reads the SQL, but a default Hop doesn't have that plugin. `SqlTableScanner` is for those: it looks for the names after words such as `FROM`, `JOIN` and `INTO`. I compared both on the 3,723 SQL statements of the integration tests and samples, and 97% give the same tables.
- The first harvest with this version updates every pipeline and workflow that uses a table.

**Tested**

- New tests in `TableFinderTest` and `SqlTableScannerTest`, and for `get_node` and `search_nodes` in `McpReadToolsTest`.
- The scripts of the three mcp integration tests, over STDIO and HTTP, against a small client assembled from this branch. They look for the table of the sample project now.
- In that client, with and without the OpenLineage plugin: a `WITH` clause, variables, SQL in a file, a table that a field names, and transforms and actions that load, look up, truncate and check a table.
- All unit tests of `hop-misc-mcp`, Spotless, Checkstyle and RAT. Not the full build.

------------------------

- [ ] Run `mvn clean install apache-rat:check` to make sure basic checks pass. A more thorough check will be performed on your pull request automatically.
- [x] If you have a group of commits related to the same change, please squash your commits into one and force push your branch using `git rebase -i`.
- [x] Mention the appropriate issue in your description (for example: `addresses #123`), if applicable.

To make clear that you license your contribution under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
you have to acknowledge this by using the following check-box.

- [ ] I hereby declare this contribution to be licensed under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
- [ ] In any other case, please file an [Apache Individual Contributor License Agreement](https://www.apache.org/licenses/icla.pdf).
FIN_DEL_TEXTO
cat > "$carpeta/issue11.md" <<'FIN_DEL_TEXTO'
### What would you like to happen?

Part of #9052 (MCP harvesting and server support).

Once `apply_proposal` wrote a change, there is no way back through the server. A person who changes their mind looks for the old file in Git, if it was committed. Or the agent proposes the opposite change, and that gives another file than there was.

So I would like a tool in the apply scope, `undo_proposal`. It puts the file back as it was before a proposal was applied, byte for byte, or removes the file that the proposal created.

- Only by the caller who applied the proposal, and only when the file didn't change since.
- For an hour by default, the time that a proposal is kept. The server keeps the old file in memory, as it does the proposals.

I have this with tests, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: AI
FIN_DEL_TEXTO
cat > "$carpeta/pr11.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE, part of #9052.

`undo_proposal` puts the file back as it was before a proposal was applied, byte for byte, or removes the file that the proposal created. It is a tool of the apply scope and takes the id of the proposal.

- `apply_proposal` returns `undoUntil`: the proposal expiry of the MCP configuration, counted from when it was applied.
- It is refused when the file changed since. Of several proposals for one file, the last one is undone first.
- It works for the proposals of agent tools too, such as `propose_metadata_object`, when the tool wrote the file it proposed. Otherwise there is no `undoUntil`.
- Each caller undoes only what it applied, and the log says who undid what.

**Worth a look in review**

- `McpProposals` keeps the old files in memory, with the same limits as the proposals: 100 per caller and 1000 in all.

**Tested**

- New tests in `McpApplyToolsTest`, `McpProposalsTest`, `McpAgentToolsTest` and `McpMetadataToolsTest`. The tests that cover every tool, such as `McpSecurityTest`, cover it too.
- The scripts of the three mcp integration tests, over STDIO and HTTP, against a small client assembled from this branch. They undo a change and a new connection now.
- All unit tests of `hop-misc-mcp`, Spotless, Checkstyle and RAT. Not the full build.

------------------------

- [ ] Run `mvn clean install apache-rat:check` to make sure basic checks pass. A more thorough check will be performed on your pull request automatically.
- [x] If you have a group of commits related to the same change, please squash your commits into one and force push your branch using `git rebase -i`.
- [x] Mention the appropriate issue in your description (for example: `addresses #123`), if applicable.

To make clear that you license your contribution under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
you have to acknowledge this by using the following check-box.

- [ ] I hereby declare this contribution to be licensed under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
- [ ] In any other case, please file an [Apache Individual Contributor License Agreement](https://www.apache.org/licenses/icla.pdf).
FIN_DEL_TEXTO
cat > "$carpeta/issue12.md" <<'FIN_DEL_TEXTO'
### What would you like to happen?

Part of #9052 (MCP harvesting and server support).

"What is different in the copy of this pipeline that works?" An agent can only answer that by reading every transform of both files. A plain diff of the XML doesn't help much: it is full of positions, dates and users.

So I would like a tool in the propose scope, `compare_files`, for two pipelines or two workflows of the project. It gives:

- the transforms or actions and the hops that only one of them has, and those that only got another name;
- a diff of each one that differs, and of the other settings, such as the parameters.

Where something is on the canvas doesn't count, nor who saved the files and when. Secrets are redacted, as in a proposal.

I have this with tests, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: AI
FIN_DEL_TEXTO
cat > "$carpeta/pr12.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE, part of #9052.

`compare_files` compares two pipelines, or two workflows, of the project as they are now. It is a propose tool, as it shows settings, and it changes nothing.

- `onlyInPath` and `onlyInOtherPath` hold the transforms or actions and the hops that only one of the files has, `renamed` those with the same settings and another name. The Git plugin finds a rename the same way.
- `changed` holds a diff of each transform or action that differs, with its error handling. `settings` is a diff of the rest.
- Positions, dates, users and Hop versions don't count, nor does an empty setting that the other file leaves out.
- The diffs are redacted as those of a proposal are. A password that differs shows as `[redacted, changed]`, one that is only encoded in another way doesn't show.

**Worth a look in review**

- All diffs together are limited to 50,000 characters. Beyond that, a transform is listed without its diff, and `name` compares it by itself.

**Tested**

- New tests in `McpFileComparisonTest`. The tests that cover every tool, such as `McpSecurityTest`, cover it too.
- In a small client assembled from this branch: 500 pipelines and workflows of the integration tests, each compared with a copy that was moved and saved on another date (all the same), and with one with a change in one transform or action (only that one is given).
- The scripts of the three mcp integration tests, over STDIO and HTTP.
- All unit tests of `hop-misc-mcp`, Spotless, Checkstyle and RAT. Not the full build.

------------------------

- [ ] Run `mvn clean install apache-rat:check` to make sure basic checks pass. A more thorough check will be performed on your pull request automatically.
- [x] If you have a group of commits related to the same change, please squash your commits into one and force push your branch using `git rebase -i`.
- [x] Mention the appropriate issue in your description (for example: `addresses #123`), if applicable.

To make clear that you license your contribution under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
you have to acknowledge this by using the following check-box.

- [ ] I hereby declare this contribution to be licensed under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
- [ ] In any other case, please file an [Apache Individual Contributor License Agreement](https://www.apache.org/licenses/icla.pdf).
FIN_DEL_TEXTO
cat > "$carpeta/issue13.md" <<'FIN_DEL_TEXTO'
### What would you like to happen?

Part of #9052 (MCP harvesting and server support).

A pipeline that works in development and fails in production often misses a variable there. The manage tools create environments and set their variables, but nothing tells what one environment has and the other lacks. Someone has to put two files next to each other.

So I would like a tool in the manage scope, `compare_environments`. It tells which variables only one of two environments has, which have another value and which have none. An environment also has the variables of its project.

It returns names, never a value. For a secret, it only tells whether both environments have one.

I have this with tests, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: AI
FIN_DEL_TEXTO
cat > "$carpeta/pr13.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE, part of #9052.

`compare_environments` compares the variables of two environments. It is a tool of the manage scope and changes nothing.

- `onlyInEnvironment` and `onlyInOtherEnvironment`, `differs`, and `emptyInEnvironment` and `emptyInOtherEnvironment` give names of variables. No value is returned.
- The variables of an environment are those of the parent projects, of its own files and of its project, where a later one wins, as when Hop enables it.
- `notCompared` names the secrets that both have a value for: by the redact patterns, by a name such as `API_KEY`, or as they are encoded.
- `filesNotFound` names the files of an environment that aren't there.

**Tested**

- New tests in `McpManageToolsTest`. The tests that cover every tool, such as `McpSecurityTest`, cover it too.
- The scripts of the three mcp integration tests, over STDIO and HTTP, against a small client assembled from this branch. They compare two environments now.
- All unit tests of `hop-misc-mcp`, Spotless, Checkstyle and RAT. Not the full build.

------------------------

- [ ] Run `mvn clean install apache-rat:check` to make sure basic checks pass. A more thorough check will be performed on your pull request automatically.
- [x] If you have a group of commits related to the same change, please squash your commits into one and force push your branch using `git rebase -i`.
- [x] Mention the appropriate issue in your description (for example: `addresses #123`), if applicable.

To make clear that you license your contribution under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
you have to acknowledge this by using the following check-box.

- [ ] I hereby declare this contribution to be licensed under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
- [ ] In any other case, please file an [Apache Individual Contributor License Agreement](https://www.apache.org/licenses/icla.pdf).
FIN_DEL_TEXTO
cat > "$carpeta/issue14.md" <<'FIN_DEL_TEXTO'
### What would you like to happen?

Part of #9052 (MCP harvesting and server support).

A pipeline can end well and still write the wrong data. `get_execution` only gives row counts, so an agent can't see at which transform the values go wrong. Hop often has the answer: an execution data profile keeps sample rows of each transform.

So I would like a tool in the run scope, `get_execution_rows`, that returns those rows for an execution of a pipeline, also one that ran on a Hop server.

They are real data. That is why it is in the run scope, and off by default: who may run a pipeline gets at its data anyway. Values in fields with the name of a secret are redacted.

I have this with tests, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: AI
FIN_DEL_TEXTO
cat > "$carpeta/pr14.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE, part of #9052.

`get_execution_rows` returns the sample rows that Hop kept of an execution of a pipeline, when its run configuration names an execution data profile. It is a tool of the run scope and changes nothing.

- With only the `id`, it lists the transforms that have samples and how many rows these hold, and the fields that a data profile covers. With a `transform`, it gives their fields and rows, 20 of each sample unless `limit` says otherwise. `fields` picks the fields.
- It reads them where `get_execution` reads the execution, so also through a Remote location.
- A value in a field whose name matches a redact pattern, or is that of a secret, shows as `[redacted]`. Credentials in a text are replaced, as in a log.
- A text is cut after 1,000 characters, and a call after 100,000.
- A value that lazy conversion left as the text of a file, and that is no number or date, comes as that text instead of failing the call. That is often the value someone looks for.

**Worth a look in review**

- Hop only kept the samples of the last copy of a transform, as the copies share its name in `LocalPipelineEngine`. That is a commit of its own, with a test.
- The run scope is my choice for it: these are data, which the read and propose tools don't serve on purpose.
- An agent can create such a profile with `propose_metadata_object`. Its description now says that a boolean that is left out is `false`: a data profile without its options does nothing.
- Only pipelines have rows. What Hop keeps of an action also has the values of variables, so that is left out.

**Tested**

- New tests in `McpExecutionToolsTest`, with a File and a Caching File location, with samples that are kept per transform, and with a data profile. The tests that cover every tool, such as `McpSecurityTest`, cover it too.
- The scripts of the three mcp integration tests, over STDIO and HTTP, against a small client assembled from this branch. They read the rows of a pipeline that they ran.
- In a Hop with my other MCP branches too: a load on this machine and on a Hop server, recorded in files and in PostgreSQL, with a data profile, and a CSV file with a text in a number field.
- With PostgreSQL: values that are no number or infinite, 5,000 characters long, binary or JSON, secrets in each of those, and a transform with two copies.
- All unit tests of `hop-misc-mcp`, Spotless and Checkstyle. Not the full build.

------------------------

- [ ] Run `mvn clean install apache-rat:check` to make sure basic checks pass. A more thorough check will be performed on your pull request automatically.
- [x] If you have a group of commits related to the same change, please squash your commits into one and force push your branch using `git rebase -i`.
- [x] Mention the appropriate issue in your description (for example: `addresses #123`), if applicable.

To make clear that you license your contribution under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
you have to acknowledge this by using the following check-box.

- [ ] I hereby declare this contribution to be licensed under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
- [ ] In any other case, please file an [Apache Individual Contributor License Agreement](https://www.apache.org/licenses/icla.pdf).
FIN_DEL_TEXTO
cat > "$carpeta/issue15.md" <<'FIN_DEL_TEXTO'
### Apache Hop version?

SNAPSHOT-20261230

### Java version?

OpenJDK 21

### Operating system

Linux

### What happened?

`hop mcp serve` hides `<password>...</password>` in a pipeline or workflow, because of the name of the element. A secret that has its name next to it is served as it is:

```xml
<parameter>
  <name>DB_PASSWORD</name>
  <default_value>hunter2</default_value>
</parameter>
```

**Steps to reproduce**

1. Give a pipeline a parameter `DB_PASSWORD` with a default value.
2. Start `hop mcp serve` with *Propose tools* on, and propose any change to that pipeline.
3. `get_proposal` returns the file with the default value in it.

`get_transform` and `get_action` do the same. On a client built from `main` they showed all of these:

- the default value of a parameter, and the value that a *Pipeline* action gives to one
- the value in *Set variables*, in *Add constants* and in an `Authorization` header of the *HTTP* action
- an argument that a *Shell* action hides in its log, and `--password=...` in another one

I have a fix with tests, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: AI
FIN_DEL_TEXTO
cat > "$carpeta/pr15.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE, part of #9052.

`hop mcp serve` now hides a value in a pipeline or workflow when the name next to it is that of a secret, as it does in metadata objects.

- It covers the values of parameters, variables, constants, headers and options. One that only refers to variables stays, so that a reviewer sees which one holds the secret.
- An argument that a *Shell* action hides in its log is hidden here too, and so are the credentials in other values, such as `--password=...`.
- In a diff, a name can be further away than the lines around a change. It is looked for in the whole file, before and after the change.
- `CredentialRedactor` now knows `passphrase` and the `AccountKey` of Azure. That goes for the logs that use it, too.

**Worth a look in review**

- A field that is just called `key` is not taken for a secret: it is nearly always the key of a table.
- A secret in a description, a script or an SQL query is still served, as the manual says.

**Tested**

- New tests in `McpNamedValuesTest`, `McpProposeToolsTest` and `CredentialRedactorTest`.
- A pipeline and a workflow with eight secrets: a client built from `main` showed all of them, this branch none.
- The 4,005 pipelines and workflows in this repository: 17 more values are hidden, three of them only because their field is called `Time_Signature`.
- 17,224 random changes to those files: each line of the diff is hidden as it is in the whole file.
- The three mcp integration tests, all unit tests of `hop-misc-mcp`, and those of the HTTP and REST plugins, Spotless, Checkstyle and RAT. Not the full build.

------------------------

- [ ] Run `mvn clean install apache-rat:check` to make sure basic checks pass. A more thorough check will be performed on your pull request automatically.
- [x] If you have a group of commits related to the same change, please squash your commits into one and force push your branch using `git rebase -i`.
- [x] Mention the appropriate issue in your description (for example: `addresses #123`), if applicable.

To make clear that you license your contribution under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
you have to acknowledge this by using the following check-box.

- [ ] I hereby declare this contribution to be licensed under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
- [ ] In any other case, please file an [Apache Individual Contributor License Agreement](https://www.apache.org/licenses/icla.pdf).
FIN_DEL_TEXTO
cat > "$carpeta/issue16.md" <<'FIN_DEL_TEXTO'
### What would you like to happen?

Part of #9052 (MCP harvesting and server support).

`propose_pipeline_change` and `propose_workflow_change` want an `x` and `y` for everything they add. An assistant can't see the canvas, so it works them out in its head. The more it adds, the more often transforms end up on top of each other or in an order that nobody can follow.

Hop GUI has a button for that, *Arrange transforms* (auto-layout), and the code behind it is in the engine. So I would like two edits, `arrange_transforms` and `arrange_actions`:

- As the last edit of a list they arrange everything along the hops. Any `x` and `y` will do for what is added before it.
- With `names` they only arrange those, and what a person placed stays where it is.

My connector for Hop 2.20 has this, and it is what makes a generated pipeline readable. I have it for `hop mcp serve` with tests, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: AI
FIN_DEL_TEXTO
cat > "$carpeta/pr16.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE, part of #9052.

`propose_pipeline_change` takes an edit `arrange_transforms` and `propose_workflow_change` an edit `arrange_actions`. They arrange along the hops, from left to right and without overlaps, with the layout and the default settings of *Arrange transforms* in Hop GUI.

- Without `names` they arrange everything that is there by then. With `names` only those, as a block where they are now, as a Shift-click on the button does with a selection.
- Notes move along with what they are next to, as in Hop GUI.
- `PipelineEditor` and `WorkflowEditor` have them as edits, so another caller can use them too. The undo of a batch records the transforms, actions and notes that the layout moved.

**Tested**

- New tests in `PipelineEditorTest`, `WorkflowEditorTest`, `McpEditsTest` and `McpProposeToolsTest`.
- All 3544 pipelines and workflows of the integration tests that open: only positions change, no two end up in the same place (they did in 12 files before), and arranging again changes nothing.
- The scripts of the three mcp integration tests, over STDIO and HTTP, against the default client built from `main` with this branch. They arrange a new pipeline and a new workflow now.
- Spotless, Checkstyle and RAT on `engine` and `hop-misc-mcp`. Not the full build.

------------------------

- [ ] Run `mvn clean install apache-rat:check` to make sure basic checks pass. A more thorough check will be performed on your pull request automatically.
- [x] If you have a group of commits related to the same change, please squash your commits into one and force push your branch using `git rebase -i`.
- [x] Mention the appropriate issue in your description (for example: `addresses #123`), if applicable.

To make clear that you license your contribution under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
you have to acknowledge this by using the following check-box.

- [ ] I hereby declare this contribution to be licensed under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
- [ ] In any other case, please file an [Apache Individual Contributor License Agreement](https://www.apache.org/licenses/icla.pdf).
FIN_DEL_TEXTO
cat > "$carpeta/issue17.md" <<'FIN_DEL_TEXTO'
### What would you like to happen?

Part of #9052 (MCP harvesting and server support), and a follow-up to the run tools of #10277.

An assistant that writes a pipeline has to know the tables it reads and writes: what they are called, which columns they have, and which of those need a value. `hop mcp serve` can't tell it. So it guesses, or it asks its user to paste the DDL.

I would like two tools in the run scope, next to `test_connection`:

- `list_tables` lists the tables and views of a database connection of the project. A schema or a text in the name narrows it down.
- `get_table` tells the columns of one: the type in the database, the Hop type, whether it takes null, a default, and the primary key.

Both read the catalog of the database, never its rows, and run no SQL.

My connector for Hop 2.20 compares a table with the columns that an assistant expects. These two do more with less. I have them with tests, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: AI
FIN_DEL_TEXTO
cat > "$carpeta/pr17.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE, part of #9052.

Two tools in the run scope, for an assistant that has to know the tables a pipeline reads and writes:

- `list_tables` lists the tables and views of a database connection of the project, with their schema and comment. It takes a `schema`, a `search` and a `limit`, and leaves out what a database keeps for itself.
- `get_table` tells the primary key of one and its columns: type, Hop type, whether it takes null, has a default or counts by itself, and the comment. When several schemas have a table of that name, it asks for the schema.

**Worth a look in review**

- They read the catalog through JDBC. What a client asks for is only compared with the names the database has, and never becomes part of SQL.
- `hopType` comes from `DatabaseTypeMapper`, as a table without rows has none. It is left out for a type that only a value type plugin knows, such as `jsonb`.
- What the tools that reach other systems share, such as the 45 seconds, is in a class of its own now, `McpConnections`. That part of `McpCheckTools` only moved.

**Tested**

- New tests in `McpDatabaseToolsTest`, on H2 and SQLite. The tests that cover every tool, such as `McpSecurityTest`, cover these too.
- On PostgreSQL 16, MariaDB 10.11 (with the drivers of MySQL and MariaDB), Derby, HSQLDB, H2, SQLite and DuckDB, over STDIO: schemas and names in another case, partitioned tables, materialized views, a wrong password and a server that isn't there. No password in an answer or in the log.
- The scripts of the three mcp integration tests, over STDIO and HTTP, against the default client built from `main` with this branch. They look at the tables of the knowledge store now.
- All unit tests of `hop-misc-mcp`, Spotless, Checkstyle and RAT. Not the full build.

------------------------

- [ ] Run `mvn clean install apache-rat:check` to make sure basic checks pass. A more thorough check will be performed on your pull request automatically.
- [x] If you have a group of commits related to the same change, please squash your commits into one and force push your branch using `git rebase -i`.
- [x] Mention the appropriate issue in your description (for example: `addresses #123`), if applicable.

To make clear that you license your contribution under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
you have to acknowledge this by using the following check-box.

- [ ] I hereby declare this contribution to be licensed under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
- [ ] In any other case, please file an [Apache Individual Contributor License Agreement](https://www.apache.org/licenses/icla.pdf).
FIN_DEL_TEXTO
cat > "$carpeta/issue18.md" <<'FIN_DEL_TEXTO'
### What would you like to happen?

Part of #9052 (MCP harvesting and server support).

"Which pipelines use the column `customer_id`?" "Where do we still call the old host?" The harvest keeps no settings, for good reasons, so `search_nodes` can't answer these. An assistant now reads one transform after the other with `get_transform`, and misses some. Over HTTP it has no files of its own to search.

I would like two tools in the propose scope, which serves settings already:

- `search_files` finds a text in the settings of the pipelines and workflows of the project, and in its scripts and documentation. Each match tells the transform or action and the property, or the line of a script.
- `get_file` returns one of those files, so that a whole pipeline takes one call.

Metadata, configuration and data files stay out: any field of those can hold a secret, or data. Secrets are left out before the search, so a search can't tell what one is.

My connector for Hop 2.20 has both, and they are what an agent starts with. I have them for `hop mcp serve` with tests, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: AI
FIN_DEL_TEXTO
cat > "$carpeta/pr18.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE, part of #9052.

Two tools in the propose scope:

- `search_files` finds where the project uses a text, ignoring case. In a pipeline or workflow a match has the transform or action and the property, such as `sql`; in a script the number of the line. It takes a `path` to narrow it down, and a `limit`.
- `get_file` returns a pipeline or workflow as a whole, or a script, by its lines.

They serve pipelines, workflows and files that end in `.sql`, `.sh`, `.bat`, `.ps1`, `.py`, `.js`, `.md` or `.adoc`. Not metadata, configuration or data files, hidden files or *Excluded files*.

**Worth a look in review**

- Every file is redacted first and searched after that, so finding nothing is all a search for a password tells.
- In a pipeline or workflow a secret shows as `[redacted]`, as with `get_transform`: an edit that would write that back is refused. In a script it shows as asterisks, as in a log.
- The files are read again for each search. The 4,000 pipelines and workflows in the repository of Hop take 5 seconds here.
- The redaction of logs moved from `McpExecutionTools` to `McpRedactor`, as both use it now.

**Tested**

- New tests in `McpTextToolsTest`. The tests that cover every tool, such as `McpSecurityTest`, cover these too.
- The scripts of the three mcp integration tests, over STDIO and HTTP, against the default client built from `main` with this branch. They search the project now.
- All unit tests of `hop-misc-mcp`, Spotless, Checkstyle and RAT. Not the full build.

The open pull requests for `hop mcp serve` add to the same lists: I'll update this one when those are in.

------------------------

- [ ] Run `mvn clean install apache-rat:check` to make sure basic checks pass. A more thorough check will be performed on your pull request automatically.
- [x] If you have a group of commits related to the same change, please squash your commits into one and force push your branch using `git rebase -i`.
- [x] Mention the appropriate issue in your description (for example: `addresses #123`), if applicable.

To make clear that you license your contribution under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
you have to acknowledge this by using the following check-box.

- [ ] I hereby declare this contribution to be licensed under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
- [ ] In any other case, please file an [Apache Individual Contributor License Agreement](https://www.apache.org/licenses/icla.pdf).
FIN_DEL_TEXTO
cat > "$carpeta/issue20.md" <<'FIN_DEL_TEXTO'
### What would you like to happen?

Part of #10335 (a person and an agent in the same project) and #9052 (MCP harvesting and server support).

An agent proposes a change with `hop mcp serve`, and the person reads it in the chat of the agent: a diff in XML, without the pipeline next to it. To agree, they have to let the agent apply it.

**What I'd like**

A window in Hop GUI with the proposals for the open project. It shows what each of them changes, and has buttons to apply or reject it. The decision is then with the person, also for an agent that may not apply anything by itself.

This is step 1 of #10335, in the simpler of the two ways that are there: `hop mcp serve` stays the only server, and Hop GUI connects to it. Nobody has to configure anything for it.

I have this working with tests, and a pull request follows.

### Issue Priority

Priority: 3

### Issue Component

Component: AI, Component: Hop Gui
FIN_DEL_TEXTO
cat > "$carpeta/pr20.md" <<'FIN_DEL_TEXTO'
Fixes #ISSUE, part of #10335 and #9052.

*Tools* -> *Proposals of AI agents* in Hop GUI shows the proposals of each `hop mcp serve` over STDIO that serves the open project on the same computer. A person applies or rejects them there.

![A pipeline in Hop GUI, and the window with a proposal for it: a new transform and hop, and a transform with another setting](https://raw.githubusercontent.com/michaaels/hop/mcp-drafts/textos/20.png)

- This is the alternative of point 1 in #10335: `hop mcp serve` stays the only server. There is nothing to configure, in the agent or in Hop GUI.
- Hop GUI listens on a port of 127.0.0.1, as long as the window is open. The port is in a file in the Hop configuration folder that only the user can read, with two secrets. `hop mcp serve` looks for it every two seconds, and each side shows its secret before the other says anything.
- The server of the agent carries out the decision with the code of `apply_proposal`, whatever scopes the agent has. `list_proposals` and `get_proposal` tell the agent what was decided.
- A file that is open shows the change as one undo step, with the marks on the canvas. A new file is opened.

**Worth a look in review**

- A proposal builds on the file as it was saved last. When it is open with changes that aren't saved, the window says so and applies nothing.
- The canvas shows what changed once it is applied. Before that, the window lists it. Marks before it is applied, and Hop Web, are for later.
- Another program of the same user can read the file with the secrets. It can write the project as well.

**Tested**

- `McpReviewTest`: Hop GUI and agents that come and go in any order, a wrong secret, another program on the port, and what a crash leaves behind. I also ran it 50 times in a row on a busy computer.
- `McpReviewDialogUiTest` applies and rejects in the real window.
- Hop GUI itself on Linux, with an MCP client that proposes: 26 checks, such as changing the project while the window is open, a tab that isn't saved, and undo.
- The scripts of the three mcp integration tests, over STDIO and HTTP, against the default client built from `main` with this branch.
- All unit tests of `hop-misc-mcp`, Spotless, Checkstyle and RAT. Not Windows or macOS, and not the full build.

------------------------

- [ ] Run `mvn clean install apache-rat:check` to make sure basic checks pass. A more thorough check will be performed on your pull request automatically.
- [x] If you have a group of commits related to the same change, please squash your commits into one and force push your branch using `git rebase -i`.
- [x] Mention the appropriate issue in your description (for example: `addresses #123`), if applicable.

To make clear that you license your contribution under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
you have to acknowledge this by using the following check-box.

- [ ] I hereby declare this contribution to be licensed under the [Apache License Version 2.0, January 2004](http://www.apache.org/licenses/LICENSE-2.0)
- [ ] In any other case, please file an [Apache Individual Contributor License Agreement](https://www.apache.org/licenses/icla.pdf).
FIN_DEL_TEXTO

# entrega|rama|en qué se apoya|título del aviso|título del pull request|qué es
cat > "$carpeta/entregas" <<'FIN_DE_LA_LISTA'
1j|gui-save-asks-first||[Bug]: Hop GUI: saving a tab silently undoes what something else wrote to its file|Hop GUI asks before a save undoes what something else wrote, fixes #ISSUE|Que Hop pregunte antes de pisar un archivo que cambió otro
1k|list-newest-executions||[Bug]: Listing the newest executions of a Caching File location reads all of them, twice|A Caching File location only reads the newest executions it lists, fixes #ISSUE|Que listar la auditoría no se vuelva lento al crecer
1l|remote-list-one-request||[Feature Request]: List the executions of a Remote location with one request|A Remote location lists its executions with one request, fixes #ISSUE|Listar la auditoría de un servidor con una sola petición
1m|execution-never-gone||[Bug]: An execution is gone for a moment each time a Caching File location saves it|An execution is there while a Caching File location saves it, fixes #ISSUE|Que una ejecución no desaparezca mientras se guarda
19|gui-mark-changes|gui-save-asks-first|[Feature Request]: Hop GUI: mark what something else changed in the file of a tab|Hop GUI marks what something else changed in the file of a tab, fixes #ISSUE|Live Sync: ver en el lienzo lo que cambia el agente
5|||[Feature Request]: Hop GUI: a person and an agent in the same project||Propuesta de Live Sync, sin código
2|mcp-start-execution|||hop mcp serve: a run scope, to start and stop pipelines and workflows, part of #10277|Ejecutar y parar flujos en local
3|mcp-run-remote|mcp-start-execution||hop mcp serve: the run scope on a Hop server, part of #10277|Ejecutar y parar flujos en un Hop Server
4|mcp-run-checks|mcp-start-execution||hop mcp serve: verify_file and test_connection in the run scope, part of #10277|Probar conexiones y verificar archivos
8|mcp-configure-pipeline||[Feature Request]: hop mcp serve: propose parameters, error handling, copies and partitioning|hop mcp serve: propose parameters, error handling, copies and partitioning, fixes #ISSUE|Parámetros, manejo de errores, copias y particiones
10|mcp-table-uses||[Feature Request]: hop mcp harvest: the database tables that transforms and actions use|hop mcp harvest: the database tables that transforms and actions use, fixes #ISSUE|Buscar qué flujos usan una tabla
11|mcp-undo-proposal||[Feature Request]: hop mcp serve: undo an applied proposal|hop mcp serve: undo_proposal puts the file of an applied proposal back, fixes #ISSUE|Deshacer un cambio aplicado
12|mcp-compare-files||[Feature Request]: hop mcp serve: compare two pipelines or workflows|hop mcp serve: compare_files tells how two pipelines or workflows differ, fixes #ISSUE|Comparar dos flujos
13|mcp-compare-environments|mcp-manage-scope|[Feature Request]: hop mcp serve: compare the variables of two environments|hop mcp serve: compare_environments tells how two environments differ, fixes #ISSUE|Comparar dos entornos
14|mcp-execution-rows|mcp-start-execution|[Feature Request]: hop mcp serve: sample rows of an execution|hop mcp serve: get_execution_rows gives sample rows of an execution, fixes #ISSUE|Ver filas de muestra de una ejecución
15|mcp-xml-named-secrets|10276|[Bug]: hop mcp serve shows a secret of a pipeline when its name is next to it|hop mcp serve: hide a secret that has its name next to it in a pipeline or workflow, fixes #ISSUE|Tapar la clave de un parámetro o una variable
16|mcp-arrange||[Feature Request]: hop mcp serve: arrange a pipeline or workflow|hop mcp serve: arrange_transforms and arrange_actions lay out a proposal, fixes #ISSUE|Ordenar el dibujo de un flujo
17|mcp-database-tables|mcp-run-checks|[Feature Request]: hop mcp serve: look up the tables and columns of a database|hop mcp serve: list_tables and get_table look up what a database has, fixes #ISSUE|Ver las tablas y columnas de una base de datos
18|mcp-find-in-files||[Feature Request]: hop mcp serve: find where a project uses a text|hop mcp serve: search_files and get_file serve the text of a project, fixes #ISSUE|Buscar un texto en los flujos y scripts
20|mcp-review-in-gui|gui-mark-changes|[Feature Request]: Hop GUI: apply or reject the proposals of an agent|Hop GUI shows the proposals of an agent, to apply or reject them, fixes #ISSUE|Live Sync: aplicar o rechazar en Hop lo que propone el agente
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

# El número de un aviso por su título, o nada si no existe
numero_del_aviso() {
  export TITULO_ISSUE=$1
  pide "repos/$REPO/issues?creator=$CUENTA&state=all&per_page=100" \
    '[.[] | select(.title == env.TITULO_ISSUE and (has("pull_request") | not)) | .number][0] // empty'
}

# El aviso de una entrega: lo crea si no existe y deja su número en 'numero'
aviso() {
  numero=$(numero_del_aviso "$2")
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

# Una respuesta falta si el pull request sigue abierto y no la tiene, aunque la pegaras a mano
: > "$carpeta/respuestas"
for n in 10349 10350 10352 10354 10276 10322 10327 10334; do
  abierto=$(pide "repos/$REPO/pulls/$n" 'select(.state == "open") | .number')
  [ -n "$abierto" ] || continue
  EMPIEZA=$(head -c 60 "$carpeta/respuesta$n.md")
  export EMPIEZA
  puesta=$(pide "repos/$REPO/issues/$n/comments?per_page=100" \
    '[.[] | select(.user.login == env.CUENTA and (.body | startswith(env.EMPIEZA)))] | length')
  [ "$puesta" != 0 ] || echo "$n" >> "$carpeta/respuestas"
done

# Tus comentarios que acaban con la nota "Generated by Claude Code": su número y el texto sin ella
export NOTA='\s*---\s*_Generated by \[Claude Code\]\(https://claude\.ai/code\)_\s*$'
: > "$carpeta/con_nota"
for n in ; do
  suyos=$(pide "repos/$REPO/issues/$n/comments?per_page=100" \
    '.[] | select(.user.login == env.CUENTA and (.body | test(env.NOTA))) | .id')
  for id in $suyos; do
    sin_nota=$(pide "repos/$REPO/issues/comments/$id" '.body | sub(env.NOTA; "")')
    printf '%s' "$sin_nota" > "$carpeta/nota$id.md"
    echo "$n|$id" >> "$carpeta/con_nota"
  done
done

# Las descripciones de tus pull requests que llevan la misma nota: su número y el texto sin ella
export NOTA_PR='\s*🤖 Generated with \[Claude Code\]\(https://claude\.com/claude-code\)\s*(https://claude\.ai/code/\S+)?\s*$'
: > "$carpeta/descripciones"
for n in ; do
  sin_nota=$(pide "repos/$REPO/pulls/$n" \
    'select(.user.login == env.CUENTA and (.body | test(env.NOTA_PR))) | .body | sub(env.NOTA_PR; "")')
  if [ -n "$sin_nota" ]; then
    printf '%s' "$sin_nota" > "$carpeta/descripcion$n.md"
    echo "$n" >> "$carpeta/descripciones"
  fi
done

# Está lista si no se apoya en nada, o si se fusionó aquello en lo que se apoya y la rama ya lo lleva
: > "$carpeta/listas"
while IFS='|' read -r -u 3 n rama base titulo_aviso titulo que; do
  if [ -n "$rama" ]; then
    publicado=$(pull_request "$rama")
  else
    publicado=$(numero_del_aviso "$titulo_aviso")
  fi
  [ -z "$publicado" ] || continue
  if [ -z "$base" ]; then
    echo "$n|$rama|$titulo_aviso|$titulo|$que" >> "$carpeta/listas"
    continue
  fi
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

hay=""
for lista in listas respuestas con_nota; do
  [ ! -s "$carpeta/$lista" ] || hay=s
done
if [ -z "$hay" ] && [ ! -s "$carpeta/descripciones" ]; then
  echo "Ahora mismo no hay nada que publicar."
  exit 0
fi

if [ -n "$hay" ]; then
  echo "Esto se publica en https://github.com/$REPO con tu cuenta ($quien), a la vista de todos:"
  echo
  while IFS='|' read -r -u 3 n _; do
    echo "  Quitar «Generated by Claude Code» de tu comentario en el pull request $n"
  done 3< "$carpeta/con_nota"
  while read -r -u 3 n; do
    echo "  Respuesta a la revisión del pull request $n"
  done 3< "$carpeta/respuestas"
  while IFS='|' read -r -u 3 n _ _ _ que; do
    echo "  $n. $que"
  done 3< "$carpeta/listas"
  echo
  pregunta="¿Lo publico todo? (s/n) "
  if [ -s "$carpeta/listas" ]; then
    echo "Hop pide esta declaración para aceptar tu código:"
    echo "  \"I hereby declare this contribution to be licensed under the Apache License 2.0\""
    echo "  (Declaro que esta contribución se cede con la licencia Apache 2.0)"
    echo
    pregunta="¿Haces esa declaración y lo publico todo? (s/n) "
  fi
  read -r -p "$pregunta" respuesta || respuesta=n
  case "$respuesta" in
    [sS]*) ;;
    *)
      echo "No se ha publicado nada."
      exit 0
      ;;
  esac
  sed -i 's/^- \[ \] I hereby declare/- [x] I hereby declare/' "$carpeta"/pr*.md
fi

quitar=n
if [ -s "$carpeta/descripciones" ]; then
  echo
  echo "Las descripciones de estos pull requests también dicen «Generated with Claude Code»:"
  echo "  $(tr '\n' ' ' < "$carpeta/descripciones")"
  read -r -p "¿Lo quito también de ahí? (s/n) " quitar || quitar=n
fi

echo
while IFS='|' read -r -u 3 n id; do
  echo "Sin la nota en el pull request $n"
  puesta=$(gh api -X PATCH "repos/$REPO/issues/comments/$id" -F body=@"$carpeta/nota$id.md" --jq .html_url)
  apunta "$puesta"
done 3< "$carpeta/con_nota"
while read -r -u 3 n; do
  echo "Respuesta en el pull request $n"
  puesta=$(gh api -X POST "repos/$REPO/issues/$n/comments" -F body=@"$carpeta/respuesta$n.md" --jq .html_url)
  apunta "$puesta"
done 3< "$carpeta/respuestas"
while IFS='|' read -r -u 3 n rama titulo_aviso titulo que; do
  echo "$n. $que"
  numero=""
  if [ -n "$titulo_aviso" ]; then
    aviso "$n" "$titulo_aviso"
  fi
  [ -z "$rama" ] || cambio "$n" "$rama" "$titulo"
done 3< "$carpeta/listas"

if [[ $quitar == [sS]* ]]; then
  while read -r -u 3 n; do
    gh api -X PATCH "repos/$REPO/pulls/$n" -F body=@"$carpeta/descripcion$n.md" --jq .number > /dev/null
    echo "Sin la nota en la descripción del pull request $n"
  done 3< "$carpeta/descripciones"
fi

if [ -z "$direcciones" ]; then
  echo "Listo."
  exit 0
fi
echo
echo "Listo. Copia estas direcciones en la conversación con Claude:"
printf '%s' "$direcciones"
