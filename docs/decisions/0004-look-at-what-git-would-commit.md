# 4. Look at what Git would commit

**Date:** 2026-12-23

## The question

Which files do we search for secrets? All files in the folder are too many: build output, local settings, downloaded packages.

## The decision

The files that are committed, or that the next `git add` would add. What Git ignores can't leak through the repository, so a password in an ignored `.env` is fine. Submodules and other clones inside the project have a repository of their own and are skipped.

## What it costs

A file that is ignored but still leaves the machine another way, for example in a Docker image, is not found. Some older checks still read the folder directly, see [issue 32](https://github.com/HygieneLabs/hygieneMojo/issues/32).
