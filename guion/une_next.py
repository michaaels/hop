#!/usr/bin/env python3
"""Joins the main of Apache Hop with the branches that are ready for it.

next/main is main as it will be once #10274 is merged, and next/<branch> is that branch joined with it. This takes what
the real main has on top of next/main along, and leaves the result in ready/<branch>. It pushes nothing.

    git fetch https://github.com/apache/hop main:refs/remotes/apache/main
    une_next.py apache/main
"""
import subprocess
import sys

BRANCHES = ["mcp-get-documentation", "mcp-manage-scope", "mcp-undo-proposal", "mcp-compare-files"]


def git(*args):
    return subprocess.run(["git", *args], capture_output=True, text=True)


def changed(old, new):
    """The lines that change, without where they are."""
    return [line for line in git("diff", old, new).stdout.split("\n")
            if line[:1] in ("+", "-") and line[:3] not in ("+++", "---")]


main = git("rev-parse", "--verify", sys.argv[1]).stdout.strip()
if not main:
    sys.exit("No such commit: " + sys.argv[1])
for branch in sys.argv[2:] or BRANCHES:
    ready = "next/" + branch
    merge = git("merge-tree", "--write-tree", "--name-only", "--merge-base=next/main", main, ready)
    if merge.returncode:
        print(branch, "CONFLICTS in", merge.stdout.split("\n\n")[0].split("\n")[1:])
        continue
    message = git("log", "-1", "--format=%B", ready).stdout
    commit = git("commit-tree", merge.stdout.split()[0], "-p", branch, "-p", main, "-m", message).stdout.strip()
    git("branch", "-f", "ready/" + branch, commit)
    same = changed("next/main", ready) == changed(main, commit)
    print("ready/" + branch, commit[:8], "adds the same as was tested" if same else "LOOK AT IT: it adds something else")
