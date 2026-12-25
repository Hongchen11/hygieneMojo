# HM-BLD-002: Large file

**Severity:** WARNING · **Default:** on · **Validator:** `LargeFileValidator`

A file is larger than `maxFileSizeMb` (10).

## Why it matters

Git keeps every version of every file for good. One large file makes each clone slower, also after it is deleted.

## Reported

`src/main/resources/demo.mp4` with 40 MB.

## Not reported

The same video on a server, with a link to it in the documentation.

## How to fix it

Large files belong in a repository for artifacts, on a file server or in [Git LFS](https://git-lfs.com). If the file isn't pushed yet, take it out of the commit. If it has to be there, raise `maxFileSizeMb` or add a [waiver](../existing-projects.md#waivers).

## Accept a finding or turn the rule off

To accept one finding until a date, add a [waiver](../existing-projects.md#waivers) with `"ruleId": "HM-BLD-002"`. To turn the rule off, use `-Dhygiene.disabledRules=HM-BLD-002` or `<disabledRules>` in the [pom](../configuration.md).
