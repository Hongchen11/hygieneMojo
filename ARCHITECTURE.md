# HygieneMojo Plugin - Architecture

## Overview

HygieneMojo is an open-source Maven plugin designed to identify project hygiene, build-quality, and release-readiness issues in Maven projects.

The plugin acts as a quality gate by analyzing project structure, metadata, dependencies, source files, and build configuration before artifacts are released.

### Goal

Provide developers and teams with a simple command to validate project health:

```bash
mvn hygiene:check
```

Example output:

```text
[INFO]   HygieneMojo Report
[INFO] ──────────────────────────────────────────
[WARNING]   [HM-GOV-002 FileExistenceValidator] LICENSE not found. Expected one of: [LICENSE, LICENSE.txt, LICENSE.md, COPYING]
[WARNING]   [HM-DEP-004 DuplicateDependencyValidator] Duplicate dependency in <dependencies>: org.slf4j:slf4j-api:jar declared 2 times with versions [2.0.1, 2.0.9] — Maven keeps only the last declaration.
[INFO]   [HM-DEP-005 PluginVersionPinningValidator] Plugin without explicit version: org.apache.maven.plugins:maven-jar-plugin — version is inherited from the Maven distribution and changes when Maven is upgraded.
[WARNING]   [HM-DEP-005 PluginVersionPinningValidator] Plugin without explicit version: org.codehaus.mojo:exec-maven-plugin — Maven resolves whatever is newest, pin the version for reproducible builds.
[INFO] ──────────────────────────────────────────
[INFO]   Summary: 0 error(s)  3 warning(s)  1 info(s)
[INFO] ──────────────────────────────────────────
[INFO] HygieneMojo: report written to /work/demo/target/hygiene-report.json
[INFO] HygieneMojo: SARIF report written to /work/demo/target/hygiene-report.sarif
```

---

# Problem Statement

Many Maven projects accumulate issues that are not caught by the standard build lifecycle:

* Missing documentation
* Missing licensing information
* SNAPSHOT dependencies and version ranges in release builds
* Missing plugin versions
* Duplicate dependency declarations
* Large accidentally committed files
* Committed credentials and sensitive files
* Unresolved merge conflict markers

These issues often surface late in the release process and may impact maintainability, reproducibility, legal compliance, and build quality.

HygieneMojo aims to detect these issues early and provide clear, actionable feedback.

---

# Project Objectives

* Provide automated project hygiene validation for Maven projects.
* Support configurable severity levels and validation policies.
* Integrate naturally into existing Maven workflows.
* Produce clear reports suitable for both local development and CI/CD environments.
* Remain lightweight, extensible, and easy to adopt.

---

# Design Principles

* **Validators are pure.** A validator reads the project and returns findings. It never logs, never mutates shared state, and never decides the build outcome.
* **Run everything, then decide.** Every validator runs before the build result is determined, so one execution shows every problem.
* **No runtime dependencies.** The plugin ships with nothing beyond the Maven APIs (all `provided`). JSON and SARIF are written by hand.
* **Local and deterministic.** No network calls, no telemetry. The only external process is `git`, and only when commit validation is enabled.
* **Never echo secrets.** Secret findings report the file and line, never the value.

---

# High-Level Architecture

## Execution Flow

```text
mvn hygiene:check   (or any build reaching the validate phase)
    |
    v
HygieneMojo.execute()
    |
    +-- skip=true? --> stop
    |
    v
Build HygieneConfiguration from @Parameter fields
    |
    v
Build ValidationContext (project, config, maxFileSizeMb, executionRoot)
    |
    v
For each registered HygieneValidator
    |-- ROOT_ONLY validator in a non-root module? --> skip
    |-- validate(context) --> List<Finding>
    |-- exception? --> log it, continue with the next validator
    |
    v
Print report to the Maven log
    |
    v
Write target/hygiene-report.json     (generateReport)
Write target/hygiene-report.sarif    (generateSarif)
    |
    v
Enforce policy: failOnError / failOnWarning --> MojoFailureException
```

Reports are written before the policy is enforced, so a failed build still leaves both reports behind for CI to upload.

## Package Layout

```text
io.github.abhinandanjoshii.hygiene
├── HygieneMojo                     the `check` goal, orchestration and build policy
├── model
│   ├── Finding                     severity, validator, message, ruleId, location
│   ├── FindingLocation             file path (module-relative) + optional line range
│   ├── Severity                    INFO, WARNING, ERROR
│   ├── HygieneConfiguration        user configuration handed to validators
│   └── ValidationContext           project + configuration + executionRoot
├── report
│   ├── HygieneReport               findings + summary counts
│   ├── HygieneReportWriter         target/hygiene-report.json
│   ├── SarifReportWriter           target/hygiene-report.sarif
│   └── Json                        string escaping shared by both writers
└── validator
    ├── HygieneValidator            the validator contract
    ├── ValidationScope             ROOT_ONLY or PER_MODULE
    ├── *Validator                  one class per policy concern (14)
    ├── ValidatorFileUtils          directory skipping, file reading, relative paths
    ├── PomModels                   access to the raw (pre-inheritance) pom
    ├── PomLocations                pom line numbers for model elements
    └── EntropyUtils                Shannon entropy for secret detection
```

---

# Core Components

## HygieneMojo

The plugin entry point, registered as the `check` goal and bound to the `validate` phase by default.

Responsibilities:

* Receive Maven-injected parameters and turn them into a `HygieneConfiguration`.
* Build the `ValidationContext`.
* Run every registered validator, honouring its scope.
* Print findings. The Maven log level (INFO/WARN/ERROR) carries the severity, so the message itself doesn't repeat it.
* Write the JSON and SARIF reports.
* Fail the build according to `failOnError` and `failOnWarning`.

Validators are registered explicitly in `buildValidators()`. There is no classpath scanning or SPI yet.

---

## ValidationContext

The single read-only object passed to every validator.

* `getProject()`: the `MavenProject`, giving access to the effective model and the raw model.
* `getProjectRoot()`: the module base directory.
* `getConfiguration()`: the `HygieneConfiguration`.
* `getMaxFileSizeMb()`: the large-file threshold.
* `isExecutionRoot()`: whether this module is where Maven was started (see Multi-Module Builds).

It is created once per module execution with a builder that validates its inputs.

---

## HygieneConfiguration

Plain configuration holder populated by the mojo. Two conventions apply to list settings:

* `additional*` lists **extend** a validator's built-in defaults, via `HygieneConfiguration.merge`.
* `readmeCandidates` and `licenseCandidates` **replace** the defaults when non-empty, via `overrideOrDefault`.

Numeric setters reject invalid values (`commitCheckCount < 1`, `entropyThreshold <= 0`).

---

## HygieneValidator

```java
public interface HygieneValidator {

    List<Finding> validate(ValidationContext context);

    default ValidationScope scope() {
        return ValidationScope.PER_MODULE;
    }
}
```

Each validator handles exactly one policy concern and returns an immutable list of findings. It is easy to test in isolation: build a context around a temporary directory, call `validate`, and assert on the findings.

---

# Validators

| Rule ID | Validator | Scope | Reads | Default severity |
|---------|-----------|-------|-------|------------------|
| `HM-GOV-001` | FileExistenceValidator (README) | root | filesystem | WARNING |
| `HM-GOV-002` | FileExistenceValidator (LICENSE) | root | filesystem | WARNING |
| `HM-GOV-003` | GitignoreValidator | root | `.gitignore` | WARNING / INFO |
| `HM-DEP-001` | SnapshotDependencyValidator | module | effective model | ERROR |
| `HM-DEP-002` | DependencyVersionPinningValidator (ranges) | module | effective model | ERROR |
| `HM-DEP-003` | DependencyVersionPinningValidator (test scope) | module | effective model | WARNING |
| `HM-DEP-004` | DuplicateDependencyValidator | module | raw model | WARNING |
| `HM-DEP-005` | PluginVersionPinningValidator | module | raw + effective model | WARNING / INFO |
| `HM-SEC-001` | HardcodedSecretValidator (regex) | root | source files | ERROR |
| `HM-SEC-002` | HardcodedSecretValidator (entropy) | root | source files | WARNING |
| `HM-SEC-003` | SensitiveFileValidator | root | filesystem + `.gitignore` | ERROR |
| `HM-SRC-001` | MergeConflictValidator | root | source files | ERROR |
| `HM-SRC-002` | SystemOutValidator | root | `*.java` | WARNING |
| `HM-SRC-003` | TodoCommentValidator | root | source files | INFO / WARNING |
| `HM-BLD-001` | JavaVersionConsistencyValidator | module | effective model properties | WARNING / INFO |
| `HM-BLD-002` | LargeFileValidator | root | filesystem | WARNING |
| `HM-SCM-001` | ConventionalCommitValidator (opt-in) | root | `git log` | WARNING / INFO |

Rule IDs are stable identifiers. The prefix groups them by category: `GOV` governance, `DEP` dependencies, `SEC` security, `SRC` source, `BLD` build, `SCM` source control. New rules take the next free number in their category, and existing IDs are never reused.

## Effective Model vs Raw Model

Maven exposes two views of a pom:

* The **effective model** (`project.getModel()`, `project.getDependencies()`) is the result after inheritance, interpolation and default injection. It is the right view for "what will the build actually use", such as SNAPSHOT versions or version ranges.
* The **raw model** (`project.getOriginalModel()`, via `PomModels.raw`) is what the user actually wrote in this `pom.xml`.

Two checks need the raw model, because the effective model hides the problem:

* **Duplicate dependencies.** Maven merges duplicates and keeps only the last declaration, so the effective model never contains one.
* **Missing plugin versions.** Maven fills in versions for lifecycle plugins and resolves the rest, so every effective plugin has a version.

`PluginVersionPinningValidator` uses both views. It finds unversioned plugins in the raw model, then checks the effective `<pluginManagement>`:

* A version managed by the user or a parent POM is fine.
* A version supplied only by Maven's super POM or lifecycle bindings is reported as INFO, because it changes when Maven is upgraded.
* Anything else is reported as WARNING.

## File-Scanning Validators

Validators that walk the tree share `ValidatorFileUtils`:

* `target`, `.git`, `.idea`, `.mvn` and `node_modules` are always skipped, plus anything in `additionalSkipDirectories`.
* `src/test` at any depth is skipped by the secret, console-output and TODO scans, because test fixtures legitimately contain fake credentials and debug output.
* Files that can't be decoded as text (binaries) are skipped without an error.
* Paths in findings are relative to the module root and always use `/`.

## Secret Detection Pipeline

`HardcodedSecretValidator` processes each line of each scanned file:

```text
line
  |-- comment (//, #, *, <!--)?          --> skip
  |-- placeholder (${, changeme, ...)?   --> skip
  |-- regex pattern match?               --> ERROR HM-SEC-001, next line
  |-- entropy enabled and not a lockfile?
        take the value after the first '=' or ':'
        find base64 runs >= 20 chars with entropy >= threshold
        find hex runs    >= 20 chars with entropy >= threshold - 1.5
        drop runs that look like character-set constants (6+ consecutive code points)
        any left?                        --> WARNING HM-SEC-002 (one per line)
```

Regex matches are high-confidence and fail the build. Entropy is probabilistic (it can flag hashes or other random-looking values), so it stays at WARNING. Note that a 20-character string can never exceed log2(20) ≈ 4.32 bits/char, so short IDs such as AWS key IDs rely on the regex.

## Commit Validation

`ConventionalCommitValidator` is disabled unless `validateCommits=true`. It runs `git log --no-merges --format=%s -n <count>` with `LC_ALL=C`, so git's messages are in English and can be parsed reliably. It returns a single INFO finding when the directory is not a git work tree or git is unavailable, and nothing for a repository with no commits yet. Git-generated `Merge ...` and `Revert "..."` subjects are ignored. The parsing is in a package-private method so it can be tested without a repository.

---

# Multi-Module Builds

In a reactor build the mojo runs once per module. Repository-wide checks scan the whole tree from wherever they start, so running them in every module would repeat the same findings, and a module without its own README would report it as missing.

Each validator therefore declares a `ValidationScope`:

* `ROOT_ONLY`: runs only where `MavenProject.isExecutionRoot()` is true. These are the file existence, `.gitignore`, secret, sensitive-file, large-file, merge-conflict, `System.out`, TODO and commit validators.
* `PER_MODULE`: runs in every module. These are the model checks: SNAPSHOTs, version ranges, test scope, duplicates, plugin versions and Java version.

```text
parent (execution root)      ROOT_ONLY + PER_MODULE   scans the whole tree, including modules
├── module-a                 PER_MODULE only
└── module-b                 PER_MODULE only
```

Running `mvn -pl module-b` from the root leaves the root project out of the reactor, so repository-wide checks don't run in that invocation.

---

# Findings Model

```java
public record Finding(
        Severity severity,
        String validatorName,
        String message,
        String ruleId,             // nullable
        FindingLocation location   // nullable
) {}
```

`Finding.of(...)` factories exist for 3, 4 and 5 arguments. Severity, validator name and message are required and must not be blank.

```java
public record FindingLocation(String filePath, int startLine, int endLine) {}
```

* `FindingLocation.at(path, line)`: a single line.
* `FindingLocation.range(path, start, end)`: a line range.
* `FindingLocation.file(path)`: the whole file (`startLine == 0`), used for sensitive files, large files and pom-level findings without a line.

Backslashes are normalized to `/` on construction. Dependency and plugin findings get real pom line numbers from Maven's input-location tracking (`PomLocations`). When an element was inherited, the location points at the parent pom that declared it.

---

# Severity Classification

## INFO

Informational observations. Never fail the build.

Examples: TODO count below the threshold, a lifecycle plugin version supplied by Maven, missing recommended `.gitignore` patterns.

## WARNING

Issues that should be addressed but do not block the build unless `failOnWarning=true`.

Examples: missing README or LICENSE, duplicate dependencies, large files, high-entropy strings, non-conventional commits.

## ERROR

Issues that affect release quality, security or reproducibility. They fail the build while `failOnError=true` (the default).

Examples: SNAPSHOT dependencies, version ranges, hardcoded secrets, unignored sensitive files, merge conflict markers.

---

# Reporting

## Console

One line per finding in the format `[RULE-ID ValidatorName] message`, followed by a summary of counts.

## JSON — `target/hygiene-report.json`

```json
{
  "project": "com.example:demo:1.0.0",
  "timestamp": "2026-12-17T10:00:00Z",
  "passed": false,
  "summary": { "errors": 1, "warnings": 0, "infos": 0 },
  "findings": [
    {
      "severity": "ERROR",
      "validator": "SnapshotDependencyValidator",
      "ruleId": "HM-DEP-001",
      "message": "SNAPSHOT dependency detected: ...",
      "location": {"file": "pom.xml", "startLine": 27, "endLine": 27}
    }
  ]
}
```

`passed` is true when there are no ERROR findings. `location` is omitted when a finding has none.

## SARIF 2.1.0 — `target/hygiene-report.sarif`

Built for GitHub Code Scanning:

* `tool.driver.version` is the plugin's own version, taken from the plugin descriptor.
* `tool.driver.rules` lists each rule ID that occurs, once, with a name, short description and default level. Results refer to rules by `ruleIndex`.
* Severities map to SARIF levels: ERROR → `error`, WARNING → `warning`, INFO → `note`.
* Every result has a location, because Code Scanning rejects results without one. Findings without a file fall back to the module's `pom.xml`.
* URIs are relative to the directory Maven was started from (`%SRCROOT%`), not to the module, so module findings resolve to the right file in the repository.

---

# Configuration

Every parameter has a `hygiene.*` property, so it can be set in the pom or on the command line. The full table is in the [README](README.md#configuration).

```xml
<configuration>
    <failOnError>true</failOnError>
    <failOnWarning>false</failOnWarning>
    <maxFileSizeMb>10</maxFileSizeMb>
    <entropyThreshold>4.5</entropyThreshold>
    <validateCommits>false</validateCommits>
</configuration>
```

---

# Adding a Validator

1. Implement `HygieneValidator` in the `validator` package and return `List.copyOf(findings)`.
2. Pick a rule ID in the right category and pass it to `Finding.of(...)`, with a `FindingLocation` whenever there is a file to point at.
3. Override `scope()` to return `ROOT_ONLY` if the check scans the repository rather than the module's model.
4. Read the raw model through `PomModels.raw` if the check is about what the user wrote rather than what Maven resolved.
5. Register it in `HygieneMojo.buildValidators()` and add its rule to the catalog in `SarifReportWriter`.
6. Add a `*ValidatorTest` and, if it changes build behaviour, assertions in an integration test under `src/it`.
7. Add it to the validator tables in the README and this document.

---

# Testing Strategy

* **Unit tests** (`src/test`, JUnit Jupiter + AssertJ): one test class per validator, model class and report writer. Validators are tested against `@TempDir` projects built with the `TestProjects` helper. Report tests parse the output with Jackson (test scope only) to prove the JSON is valid.
* **Integration tests** (`src/it`, `maven-invoker-plugin`): real Maven builds of fixture projects, checked by `verify.groovy`.
  * `clean-project` passes with no findings.
  * `dirty-project` fails, with every expected rule ID and correct SARIF locations.
  * `multi-module` checks scoping and that SARIF paths are relative to the reactor root.

  Violations such as conflict markers, secrets and `.env` are generated by `setup.groovy` at test time, so this repository never contains them.
* **Coverage**: JaCoCo report at `target/site/jacoco`.
* **Self-check**: CI installs the freshly built plugin and runs `hygiene:check` against this repository.

```bash
mvn verify    # unit tests + integration tests + coverage
```

---

# Build and Release

* Java 17 baseline (`maven.compiler.release=17`), Maven 3.6.3+.
* CI (`.github/workflows/ci.yml`) runs `mvn clean install` on JDK 17 and 21. It then runs the self-check, uploads coverage to Codecov, and uploads the SARIF report to Code Scanning.
* Source and javadoc jars, GPG signing and Central publishing are in the `release` profile, so normal builds need no signing key:

```bash
mvn clean deploy -P release
```

---

# Repository Structure

```text
hygieneMojo
│
├── .github/workflows/ci.yml
├── src
│   ├── main/java/io/github/abhinandanjoshii/hygiene
│   │   ├── model
│   │   ├── report
│   │   └── validator
│   ├── test/java/io/github/abhinandanjoshii/hygiene
│   └── it
│       ├── clean-project
│       ├── dirty-project
│       ├── multi-module
│       └── settings.xml
│
├── README.md
├── CHANGELOG.md
├── ARCHITECTURE.md
├── LICENSE
└── pom.xml
```

---

# Release History

| Version | Highlights |
|---------|------------|
| 0.1 | Plugin skeleton, README/LICENSE, SNAPSHOT dependency and large file checks |
| 0.2 | Merge conflict, hardcoded secret, sensitive file and `.gitignore` checks |
| 0.3 | Interface-based validator pipeline, `Finding` and `Severity` model, configuration |
| 0.4 | `System.out`, TODO, Java version and dependency pinning validators, JSON report |
| 0.5 | Rule IDs and locations, SARIF, duplicate dependency, plugin version and commit validators, entropy detection, multi-module support, tests and CI |

See [CHANGELOG.md](CHANGELOG.md) for details.

---

# Roadmap

* Repository compliance profiles and organization-wide policy packs
* SBOM and license compliance validation
* Release artifact governance
* Custom rule definitions through a validator SPI
* Per-rule severity overrides and suppressions
* A Gradle port

---

# Long-Term Vision

HygieneMojo aims to become a lightweight, extensible project-quality validation tool for Maven ecosystems.

The focus is on helping teams maintain consistent project standards, improve release readiness, and automate repository hygiene checks as part of the build process.
