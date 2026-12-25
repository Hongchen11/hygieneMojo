# Decisions

Why some things are the way they are. If you wonder whether something is a mistake or on purpose, look here first.

| Decision | Date |
|----------|------|
| [1. No runtime dependencies](0001-no-runtime-dependencies.md) | 2026-12-21 |
| [2. Read the pom that was written, not only the one Maven uses](0002-read-the-raw-pom.md) | 2026-12-17 |
| [3. Checks of the repository run once, checks of the pom in each module](0003-repository-checks-run-once.md) | 2026-12-17 |
| [4. Look at what Git would commit](0004-look-at-what-git-would-commit.md) | 2026-12-23 |
| [5. Every waiver has an end](0005-waivers-have-an-end.md) | 2026-12-23 |
| [6. A guess never fails a build](0006-a-guess-never-fails-a-build.md) | 2026-12-17 |
| [7. One file for each changelog entry](0007-one-file-for-each-changelog-entry.md) | 2026-12-24 |

## Write a new one

Write one when a choice is hard to change later, or when somebody will ask about it again. A page is enough: the question, the decision, and what it costs. Take the next number, copy the form of another one, and add it to the table above and to `mkdocs.yml`.

A decision can be changed. Then write a new record, and add a link to it at the top of the old one.
