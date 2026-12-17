# HygieneMojo

[![CI](https://github.com/abhinandanjoshii/hygieneMojo/actions/workflows/ci.yml/badge.svg)](https://github.com/abhinandanjoshii/hygieneMojo/actions/workflows/ci.yml)
[![Maven Central](https://img.shields.io/maven-central/v/io.github.abhinandanjoshii/hygiene-maven-plugin)](https://central.sonatype.com/artifact/io.github.abhinandanjoshii/hygiene-maven-plugin)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![PRs welcome](https://img.shields.io/badge/PRs-welcome-brightgreen.svg)](#contributing)

**A Maven plugin that checks the repository itself, not just the code.**

HygieneMojo runs in your normal Maven build and catches the problems that slip through code review and static analysis:
- committed credentials;
- leftover merge-conflict markers;
- SNAPSHOT dependencies and version ranges;
- unpinned plugins;
- duplicate dependencies;
- missing licenses;
- oversized files.

It needs no services, no accounts and no network access, and it has no runtime dependencies. It runs locally on every `mvn verify`.

> Shift repository-level failures left, before they become release failures.

---

## Table of contents

- [Quick start](#quick-start)
- [What it checks](#what-it-checks)
- [Configuration](#configuration)
- [Reports and GitHub Code Scanning](#reports-and-github-code-scanning)
- [Multi-module builds](#multi-module-builds)
- [Why HygieneMojo](#why-hygienemojo)
- [Contributing](#contributing)
- [Security](#security)
- [Roadmap](#roadmap)
- [License](#license)

---

## Quick start

Requires **Java 17+** and **Maven 3.6.3+**.

Add the plugin to your `pom.xml`:

```xml
<build>
    <plugins>
        <plugin>
            <groupId>io.github.abhinandanjoshii</groupId>
            <artifactId>hygiene-maven-plugin</artifactId>
            <version>0.5.0</version>
            <executions>
                <execution>
                    <goals>
                        <goal>check</goal>
                    </goals>
                </execution>
            </executions>
        </plugin>
    </plugins>
</build>
```

`check` binds to the `validate` phase, so it runs first in every `mvn verify`, `mvn package` or `mvn install`. You can also run it on its own:

```bash
mvn hygiene:check
```

Or try it on any project without touching the pom:

```bash
mvn io.github.abhinandanjoshii:hygiene-maven-plugin:0.5.0:check
```

Example output:

```text
[INFO]   HygieneMojo Report
[INFO] ──────────────────────────────────────────
[WARNING]   [HM-GOV-002 FileExistenceValidator] LICENSE not found. Expected one of: [LICENSE, LICENSE.txt, LICENSE.md, COPYING]
[WARNING]   [HM-DEP-004 DuplicateDependencyValidator] Duplicate dependency in <dependencies>: org.slf4j:slf4j-api:jar declared 2 times with versions [2.0.1, 2.0.9] — Maven keeps only the last declaration.
[WARNING]   [HM-DEP-005 PluginVersionPinningValidator] Plugin without explicit version: org.codehaus.mojo:exec-maven-plugin — Maven resolves whatever is newest, pin the version for reproducible builds.
[INFO] ──────────────────────────────────────────
[INFO]   Summary: 0 error(s)  3 warning(s)  0 info(s)
[INFO] ──────────────────────────────────────────
```

ERROR findings fail the build by default. WARNING findings are reported but don't fail the build unless you set `failOnWarning`.

---

## What it checks

| Rule ID | Validator | Default severity | What it checks |
|---------|-----------|------------------|----------------|
| `HM-GOV-001` | FileExistenceValidator | WARNING | a README exists in the project root |
| `HM-GOV-002` | FileExistenceValidator | WARNING | a LICENSE exists in the project root |
| `HM-GOV-003` | GitignoreValidator | WARNING / INFO | `.gitignore` exists and covers build output, IDE files, `.env`, keys |
| `HM-DEP-001` | SnapshotDependencyValidator | ERROR | no `-SNAPSHOT` dependencies |
| `HM-DEP-002` | DependencyVersionPinningValidator | ERROR | no version ranges like `[1.0,2.0)` |
| `HM-DEP-003` | DependencyVersionPinningValidator | WARNING | test libraries (JUnit, Mockito, AssertJ...) are not in compile scope |
| `HM-DEP-004` | DuplicateDependencyValidator | WARNING | no dependency is declared twice in `<dependencies>` or `<dependencyManagement>` |
| `HM-DEP-005` | PluginVersionPinningValidator | WARNING / INFO | build plugins declare a version (INFO when Maven itself supplies it) |
| `HM-SEC-001` | HardcodedSecretValidator | ERROR | passwords, API keys, tokens, AWS key IDs, PEM private key headers |
| `HM-SEC-002` | HardcodedSecretValidator | WARNING | high-entropy assigned values that look like secrets |
| `HM-SEC-003` | SensitiveFileValidator | ERROR | `.env`, keystores, `*.pem` and similar files are excluded by `.gitignore` |
| `HM-SRC-001` | MergeConflictValidator | ERROR | no unresolved `<<<<<<<` / `>>>>>>>` conflict blocks |
| `HM-SRC-002` | SystemOutValidator | WARNING | no `System.out` / `System.err` / `printStackTrace()` in main sources |
| `HM-SRC-003` | TodoCommentValidator | INFO / WARNING | TODO/FIXME/HACK count, WARNING above `todoThreshold` |
| `HM-BLD-001` | JavaVersionConsistencyValidator | WARNING | `maven.compiler.source/target/release` and `java.version` agree |
| `HM-BLD-002` | LargeFileValidator | WARNING | no files above `maxFileSizeMb` |
| `HM-SCM-001` | ConventionalCommitValidator | WARNING | recent commits follow [Conventional Commits](https://www.conventionalcommits.org) (opt-in) |

A few things worth knowing:

- **Secrets are never printed.** Findings report the file and line only.
- **Test code is treated differently.** `src/test` is skipped by the secret, console-output and TODO checks, because fixtures legitimately contain fake credentials and debug output.
- **Secret detection has two passes.** Regex patterns catch known credential shapes and fail the build. Values that slip past the regexes are checked for Shannon entropy and reported as WARNING, because entropy is probabilistic. Placeholders (`${DB_PASS}`, `changeme`, `System.getenv(...)`), comments, character-set constants and npm lockfiles are ignored.
- **Duplicate and plugin-version checks read your actual `pom.xml`.** Maven's effective model already hides both problems, so these checks look at what you wrote.

---

## Configuration

Every setting can go in the pom or on the command line as `-Dhygiene.<name>`:

```bash
mvn verify -Dhygiene.failOnWarning=true
mvn verify -Dhygiene.validateCommits=true -Dhygiene.commitCheckCount=50
mvn verify -Dhygiene.skip=true
```

```xml
<configuration>
    <failOnError>true</failOnError>
    <failOnWarning>false</failOnWarning>
    <maxFileSizeMb>10</maxFileSizeMb>
    <todoThreshold>20</todoThreshold>
    <entropyThreshold>4.5</entropyThreshold>
    <validateCommits>true</validateCommits>
    <allowedCommitTypes>
        <type>feat</type>
        <type>fix</type>
        <type>chore</type>
    </allowedCommitTypes>
    <additionalScannedExtensions>
        <extension>.tf</extension>
    </additionalScannedExtensions>
    <additionalSkipDirectories>
        <directory>vendor</directory>
    </additionalSkipDirectories>
</configuration>
```

| Parameter | Property | Default | Description |
|-----------|----------|---------|-------------|
| `skip` | `hygiene.skip` | `false` | skip all checks |
| `failOnError` | `hygiene.failOnError` | `true` | fail the build on any ERROR finding |
| `failOnWarning` | `hygiene.failOnWarning` | `false` | also fail on WARNING findings |
| `generateReport` | `hygiene.generateReport` | `true` | write `target/hygiene-report.json` |
| `generateSarif` | `hygiene.generateSarif` | `true` | write `target/hygiene-report.sarif` |
| `maxFileSizeMb` | `hygiene.maxFileSizeMb` | `10` | large-file threshold |
| `todoThreshold` | `hygiene.todoThreshold` | `20` | TODO count before INFO becomes WARNING |
| `entropyDetection` | `hygiene.entropyDetection` | `true` | enable the entropy pass of secret detection |
| `entropyThreshold` | `hygiene.entropyThreshold` | `4.5` | bits/char for base64 values (hex uses this minus 1.5) |
| `validateCommits` | `hygiene.validateCommits` | `false` | enable Conventional Commits validation |
| `commitCheckCount` | `hygiene.commitCheckCount` | `20` | number of recent non-merge commits to check |
| `allowedCommitTypes` | | Conventional Commits defaults | commit types to accept, replaces the defaults |
| `readmeCandidates` | | `README.md`, `README`, `README.rst`... | accepted README names, replaces the defaults |
| `licenseCandidates` | | `LICENSE`, `LICENSE.md`, `COPYING`... | accepted LICENSE names, replaces the defaults |
| `additionalScannedExtensions` | | | extra extensions for the secret and merge-conflict scans |
| `additionalSensitiveFilenames` | | | extra filenames treated as sensitive |
| `additionalSensitiveExtensions` | | | extra extensions treated as sensitive |
| `additionalSkipDirectories` | | | extra directory names to skip (`target`, `.git`, `.idea`, `.mvn`, `node_modules` are always skipped) |
| `additionalRequiredGitignorePatterns` | | | extra patterns `.gitignore` must contain |

---

## Reports and GitHub Code Scanning

Every run writes two reports to `target/`:

| File | Format | Use |
|------|--------|-----|
| `hygiene-report.json` | plain JSON | scripts, dashboards, archiving |
| `hygiene-report.sarif` | [SARIF 2.1.0](https://docs.oasis-open.org/sarif/sarif/v2.1.0/sarif-v2.1.0.html) | GitHub Code Scanning, IDE SARIF viewers |

Upload the SARIF file and findings appear as pull-request annotations and under **Security → Code scanning**:

```yaml
permissions:
  contents: read
  security-events: write

steps:
  - uses: actions/checkout@v7
  - uses: actions/setup-java@v6
    with:
      java-version: 21
      distribution: temurin
  - run: mvn -B verify -Dhygiene.failOnError=false
  - uses: github/codeql-action/upload-sarif@v4
    if: always()
    with:
      sarif_file: target/hygiene-report.sarif
      category: hygiene-mojo
```

File paths in the SARIF report are relative to the directory Maven was started from, so run Maven from the repository root.

---

## Multi-module builds

Declare the plugin once in the parent POM. Repository-wide checks run once at the reactor root, and model checks run in every module:

| Runs once at the root | Runs per module |
|-----------------------|-----------------|
| file existence, `.gitignore`, secrets, sensitive files, large files, merge conflicts, `System.out`, TODOs, commits | SNAPSHOTs, version ranges, test scope, duplicate dependencies, plugin versions, Java version |

---

## Why HygieneMojo

Most engineering incidents are not caused by algorithmic defects. They come from operational drift:

* unresolved merge artifacts
* credential leakage
* non-deterministic dependency graphs
* repository misconfiguration
* undocumented release assets
* governance violations escaping review

Traditional static analysis validates code. HygieneMojo validates the repository itself.

It is built on a few principles:

- **Policy as code.** Repository standards should be executable, not just documented.
- **Deterministic.** The same repository gives the same result on every machine, without external infrastructure.
- **Pre-CI.** Problems are caught on the developer's machine, before review or release.
- **Isolated rules.** Each validator is one small, independently testable class. See [ARCHITECTURE.md](ARCHITECTURE.md).

---

## Contributing

Contributions of all sizes are welcome: bug reports, false-positive reports, new rules, docs fixes.

### Reporting bugs and false positives

[Open an issue](https://github.com/abhinandanjoshii/hygieneMojo/issues/new) with:

- the rule ID (for example `HM-SEC-002`) and the message you got;
- a minimal snippet or pom that reproduces it, **with any real secrets removed**;
- your Maven version (`mvn -v`) and Java version.

Ideas for new checks are welcome as issues too. Describe the failure pattern you want to catch and why it should break (or warn in) a build.

### Development setup

You need JDK 17 or newer and Maven 3.6.3 or newer.

```bash
git clone https://github.com/abhinandanjoshii/hygieneMojo.git
cd hygieneMojo
mvn verify
```

`mvn verify` runs the unit tests, the integration tests in `src/it` (real Maven builds of fixture projects), and writes a coverage report to `target/site/jacoco/index.html`.

To try your local build on another project:

```bash
mvn install -DskipTests
cd ../some-other-project
mvn io.github.abhinandanjoshii:hygiene-maven-plugin:0.5.0-SNAPSHOT:check
```

### Adding a validator

[ARCHITECTURE.md](ARCHITECTURE.md) explains the design, with a step-by-step checklist. In short:

1. Implement `HygieneValidator` in the `validator` package and give every finding a rule ID and, where possible, a file location.
2. Register it in `HygieneMojo.buildValidators()` and add its rule to the catalog in `SarifReportWriter`.
3. Add a unit test next to the existing `*ValidatorTest` classes.
4. Add the rule to the tables in this README and in ARCHITECTURE.md.

### Pull requests

- Branch from `main` and open a PR. Direct pushes to `main` are blocked.
- Keep PRs focused on one change, and include tests for any behaviour change.
- `mvn verify` must pass. CI runs it on JDK 17 and 21, and also runs the plugin against this repository.
- Commit messages follow [Conventional Commits](https://www.conventionalcommits.org) (`feat:`, `fix:`, `docs:`, `test:`...).
- Add a line to the `Unreleased` section of [CHANGELOG.md](CHANGELOG.md) for user-facing changes.
- Only comment where the reason isn't obvious from the code.

---

## Security

If you find a security problem in HygieneMojo itself, please **do not open a public issue**. Report it privately through [GitHub's vulnerability reporting](https://github.com/abhinandanjoshii/hygieneMojo/security/advisories/new) (**Security → Report a vulnerability**).

If HygieneMojo flags a real credential in your repository, rotate that credential. Deleting the line is not enough, because the secret stays in git history.

---

## Roadmap

* repository compliance profiles and organization-wide policy packs
* SBOM and license compliance validation
* release artifact governance
* custom rule definitions through a validator SPI
* per-rule severity overrides and suppressions
* a Gradle port

[CHANGELOG.md](CHANGELOG.md) lists what shipped in each release. Discussion and help on any roadmap item is welcome in the issues.

---

## License

[MIT](LICENSE) © Abhinandan Joshi

Published on Maven Central as [`io.github.abhinandanjoshii:hygiene-maven-plugin`](https://central.sonatype.com/artifact/io.github.abhinandanjoshii/hygiene-maven-plugin).
