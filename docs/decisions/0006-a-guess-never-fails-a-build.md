# 6. A guess never fails a build

**Date:** 2026-12-17

## The question

Some secrets have no known form. We can find them by how random they look, but hashes, IDs and long paths look random too.

## The decision

Checks that are sure can be an ERROR. Checks that guess are at most a WARNING, so they only fail a build for people who asked for it with `failOnWarning`. How good the guesses are is measured and [published](../accuracy.md).

## What it costs

A real secret without a known form can get through, when nobody reads the warnings.
