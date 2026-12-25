# 3. Checks of the repository run once, checks of the pom in each module

**Date:** 2026-12-17

## The question

In a build with many modules, Maven runs the plugin in each of them. A scan of all files would then report every password many times.

## The decision

Each check has a scope. Those that look at the repository run only in the project where Maven was started, and look at the files of all modules. Those that look at the pom run in each module.

## What it costs

With `mvn -pl module` the root is not part of the build, so the repository checks don't run. The build logs a warning about it, because it would otherwise look clean.
