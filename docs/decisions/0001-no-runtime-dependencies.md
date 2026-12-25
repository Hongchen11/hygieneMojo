# 1. No runtime dependencies

**Date:** 2026-12-21

## The question

The plugin writes JSON and SARIF, reads JSON from OSV.dev and from other tools, and asks Git questions. There are good libraries for all of that, such as Jackson and JGit. Do we use them?

## The decision

No. The plugin ships with nothing beyond the APIs of Maven, which are all in the scope `provided`. JSON is written and read by small classes of our own, and Git is called as a program.

A plugin that warns about risky dependencies should not bring any. Whoever adds it to a build doesn't have to check a list of libraries, and none of them can collide with something else.

## What it costs

We maintain a JSON reader. The fuzz tests are there because of it. Without an installed `git`, some checks can only do less, and they say so.

Libraries for tests are fine, because users never get them.
