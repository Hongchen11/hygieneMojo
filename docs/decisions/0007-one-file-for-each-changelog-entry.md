# 7. One file for each changelog entry

**Date:** 2026-12-24

## The question

Every pull request added a line to the same place in `CHANGELOG.md`. So each merge gave all the other pull requests a conflict.

## The decision

Each change has a small file in [changelog.d](https://github.com/HygieneLabs/hygieneMojo/tree/main/changelog.d). The release moves them into `CHANGELOG.md`.

## What it costs

Contributors have to learn one more thing. A check in CI explains it when the name of the file is wrong, or when somebody adds a line to `CHANGELOG.md`.
