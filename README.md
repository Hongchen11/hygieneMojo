# HygieneMojo

[![CI](https://github.com/abhinandanjoshii/hygieneMojo/actions/workflows/ci.yml/badge.svg)](https://github.com/abhinandanjoshii/hygieneMojo/actions/workflows/ci.yml)
[![Maven Central](https://img.shields.io/maven-central/v/io.github.abhinandanjoshii/hygiene-maven-plugin)](https://central.sonatype.com/artifact/io.github.abhinandanjoshii/hygiene-maven-plugin)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

Repository governance and build-time policy enforcement for Maven ecosystems.

HygieneMojo is a Maven plugin that codifies repository hygiene, release integrity, and security-adjacent validation rules directly into the build lifecycle. Rather than relying on code review, tribal knowledge, or post-facto CI failures, HygieneMojo surfaces structural and operational risks at the point of build execution.

The objective is simple:

> Shift repository-level failures left, before they become release failures.

---

## Philosophy

Most engineering incidents are not caused by algorithmic defects.

They originate from operational drift:

* unresolved merge artifacts
* credential leakage
* non-deterministic dependency graphs
* repository misconfiguration
* undocumented release assets
* governance violations escaping review

Traditional static analysis validates code.

HygieneMojo validates the repository itself.

---

## Core Capabilities

The current rule set focuses on repository integrity, supply-chain hygiene, and release-readiness validation.

Validation categories include:

* Repository Governance
* Dependency Hygiene
* Source-Control Integrity
* Credential Exposure Detection
* Sensitive Asset Discovery
* Repository Configuration Enforcement

All checks execute locally during Maven execution with no external services, remote APIs, telemetry, or runtime dependencies.

---

## Installation

Requires Java 17+ and Maven 3.6.3+.

```xml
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
```

`check` binds to the `validate` phase, so it runs before compilation on every `mvn verify`, `mvn package` or `mvn install`.

---

## Execution

```bash
mvn hygiene:check
```

Override any setting from the command line:

```bash
mvn hygiene:check -Dhygiene.failOnWarning=true -Dhygiene.maxFileSizeMb=25
mvn hygiene:check -Dhygiene.validateCommits=true -Dhygiene.commitCheckCount=50
mvn verify -Dhygiene.skip=true
```

Every run writes two reports to `target/`:

| File | Format | Use |
|------|--------|-----|
| `hygiene-report.json` | plain JSON | scripts, dashboards, archiving |
| `hygiene-report.sarif` | [SARIF 2.1.0](https://docs.oasis-open.org/sarif/sarif/v2.1.0/sarif-v2.1.0.html) | GitHub Code Scanning, IDE SARIF viewers |

---

## Validators

| Rule ID | Validator | Default severity | What it checks |
|---------|-----------|------------------|----------------|
| `HM-GOV-001` | FileExistenceValidator | WARNING | a README exists in the project root |
| `HM-GOV-002` | FileExistenceValidator | WARNING | a LICENSE exists in the project root |
| `HM-GOV-003` | GitignoreValidator | WARNING / INFO | `.gitignore` exists and covers build output, IDE files, `.env`, keys |
| `HM-DEP-001` | SnapshotDependencyValidator | ERROR | no `-SNAPSHOT` dependencies |
| `HM-DEP-002` | DependencyVersionPinningValidator | ERROR | no version ranges like `[1.0,2.0)` |
| `HM-DEP-003` | DependencyVersionPinningValidator | WARNING | test libraries (JUnit, Mockito, AssertJ...) are not in compile scope |
| `HM-DEP-004` | DuplicateDependencyValidator | WARNING | the same dependency is not declared twice in `<dependencies>` or `<dependencyManagement>` |
| `HM-DEP-005` | PluginVersionPinningValidator | WARNING / INFO | build plugins declare a version (INFO when Maven itself supplies it) |
| `HM-SEC-001` | HardcodedSecretValidator | ERROR | passwords, API keys, tokens, AWS key IDs, PEM headers |
| `HM-SEC-002` | HardcodedSecretValidator | WARNING | high-entropy assigned values that look like secrets |
| `HM-SEC-003` | SensitiveFileValidator | ERROR | `.env`, keystores, `*.pem` etc. are excluded by `.gitignore` |
| `HM-SRC-001` | MergeConflictValidator | ERROR | no unresolved `<<<<<<<` / `>>>>>>>` conflict blocks |
| `HM-SRC-002` | SystemOutValidator | WARNING | no `System.out` / `System.err` / `printStackTrace()` in main sources |
| `HM-SRC-003` | TodoCommentValidator | INFO / WARNING | TODO/FIXME/HACK count, WARNING above `todoThreshold` |
| `HM-BLD-001` | JavaVersionConsistencyValidator | WARNING | `maven.compiler.source/target/release` and `java.version` agree |
| `HM-BLD-002` | LargeFileValidator | WARNING | no files above `maxFileSizeMb` |
| `HM-SCM-001` | ConventionalCommitValidator | WARNING | recent commits follow [Conventional Commits](https://www.conventionalcommits.org) (opt-in) |

Secrets are never printed. Findings report the file and line only.

`src/test` is skipped by the secret, console-output and TODO scans, because test fixtures legitimately contain fake credentials and debug output.

### Secret detection

Regex patterns catch known credential shapes and fail the build (`ERROR`). Values that slip past the regexes are then checked for Shannon entropy: only the right-hand side of `key=value` / `key: value` lines, with base64 and hex scored separately. A random-looking value is reported as a `WARNING`, because entropy is probabilistic.

Placeholders (`${DB_PASS}`, `changeme`, `System.getenv(...)`), comments, character-set constants and npm lockfiles are ignored. Raise `entropyThreshold` or set `entropyDetection` to `false` if a codebase produces noise.

### Multi-module builds

Repository-wide checks run once at the reactor root, and model checks run in every module:

| Runs once at the root | Runs per module |
|-----------------------|-----------------|
| file existence, `.gitignore`, secrets, sensitive files, large files, merge conflicts, `System.out`, TODOs, commits | SNAPSHOTs, version ranges, test scope, duplicate dependencies, plugin versions, Java version |

Declare the plugin once in the parent POM.

---

## Configuration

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

## GitHub Code Scanning

Upload the SARIF report, and findings show up as annotations on pull requests and under **Security → Code scanning**:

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

## Architectural Principles

### Policy-As-Code

Repository standards should be executable, not documented.

### Deterministic Execution

Validation must produce consistent outcomes independent of external infrastructure.

### Pre-CI Enforcement

Issues should be detected before pull-request review, CI execution, or release publication.

### Extensible Rule Engine

Every validator is independently composable and intentionally isolated to allow incremental governance expansion without introducing coupling between rule domains.

---

## Roadmap

Future releases will expand HygieneMojo beyond repository hygiene into broader build-governance and release-engineering concerns, including:

* repository compliance profiles
* SBOM and license compliance validation
* release artifact governance
* organization-wide policy packs
* custom rule definitions
* a Gradle port

See [CHANGELOG.md](CHANGELOG.md) for what shipped in each release.

---

## Contributing

The project is intentionally designed around isolated validation units.

```bash
mvn verify        # unit tests, integration tests (src/it) and coverage report
```

If you identify a governance gap, recurring repository failure pattern, or operational anti-pattern that should be enforceable at build time, open an Issue describing the use case.

Pull Requests are welcome.

---

## Maven Central

Artifact:

`io.github.abhinandanjoshii:hygiene-maven-plugin`

https://mvnrepository.com/artifact/io.github.abhinandanjoshii/hygiene-maven-plugin

---

## License

MIT License.
