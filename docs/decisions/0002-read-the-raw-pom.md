# 2. Read the pom that was written, not only the one Maven uses

**Date:** 2026-12-17

## The question

Maven merges the pom with its parents and with defaults before a plugin sees it. That model is easy to use. Is it enough?

## The decision

No. A dependency that is declared twice, or a plugin without a version, is already repaired there, so nothing would be found. Checks about what somebody wrote read the raw model. Checks about what the build uses read the effective one.

## What it costs

Each new check has to choose, and some need both. The raw model still has properties such as `${slf4j.version}` in it, which we have to fill in. [ARCHITECTURE.md](https://github.com/HygieneLabs/hygieneMojo/blob/main/ARCHITECTURE.md#effective-model-vs-raw-model) explains the details.
