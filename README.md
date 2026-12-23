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
- oversized files;
- dependencies with denied licenses or known vulnerabilities (opt-in).

It needs no accounts and has no runtime dependencies. It makes no network calls unless you turn on the vulnerability check. It runs locally on every `mvn verify`.

> Shift repository-level failures left, before they become release failures.

---

## Table of contents

- [Quick start](#quick-start)
- [What it checks](#what-it-checks)
- [Configuration](#configuration)
- [Supply chain checks](#supply-chain-checks)
- [Adopting it on an existing project](#adopting-it-on-an-existing-project)
- [Policy profiles](#policy-profiles)
- [Custom rules](#custom-rules)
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
            <version>0.6.0</version>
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
mvn io.github.abhinandanjoshii:hygiene-maven-plugin:0.6.0:check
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
| `HM-GOV-004` | SbomExistenceValidator | WARNING | the build output contains an SBOM (opt-in) |
| `HM-GOV-005` | SbomExistenceValidator | WARNING | the SBOM is readable and lists components (opt-in) |
| `HM-DEP-001` | SnapshotDependencyValidator | ERROR | no `-SNAPSHOT` dependencies, except modules of the same build |
| `HM-DEP-002` | DependencyVersionPinningValidator | ERROR | no version ranges like `[1.0,2.0)` |
| `HM-DEP-003` | DependencyVersionPinningValidator | WARNING | test libraries (JUnit, Mockito, AssertJ...) are not in compile scope |
| `HM-DEP-004` | DuplicateDependencyValidator | WARNING | no dependency is declared twice in `<dependencies>` or `<dependencyManagement>` |
| `HM-DEP-005` | PluginVersionPinningValidator | WARNING / INFO | build plugins declare a version (INFO when Maven itself supplies it) |
| `HM-SEC-001` | HardcodedSecretValidator | ERROR | passwords, API keys, tokens, AWS key IDs, PEM private keys |
| `HM-SEC-002` | HardcodedSecretValidator | WARNING | high-entropy assigned values that look like secrets |
| `HM-SEC-003` | SensitiveFileValidator | ERROR | `.env`, keystores, `*.pem` and similar files are not committed and are excluded by `.gitignore` |
| `HM-SRC-001` | MergeConflictValidator | ERROR | no unresolved `<<<<<<<` / `>>>>>>>` conflict blocks |
| `HM-SRC-002` | SystemOutValidator | WARNING | no `System.out` / `System.err` / `printStackTrace()` in main sources (opt-in) |
| `HM-SRC-003` | TodoCommentValidator | INFO / WARNING | TODO/FIXME/HACK count, WARNING above `todoThreshold` (opt-in) |
| `HM-BLD-001` | JavaVersionConsistencyValidator | WARNING | `maven.compiler.source/target/release` and `java.version` agree |
| `HM-BLD-002` | LargeFileValidator | WARNING | no files above `maxFileSizeMb` |
| `HM-SCM-001` | ConventionalCommitValidator | WARNING | recent commits follow [Conventional Commits](https://www.conventionalcommits.org) (opt-in) |
| `HM-LIC-001` | LicenseComplianceValidator | WARNING | dependencies declare a license (opt-in) |
| `HM-LIC-002` | LicenseComplianceValidator | ERROR | no dependency is available only under a denied license (opt-in) |
| `HM-LIC-003` | LicenseComplianceValidator | WARNING | licenses are recognized and in the allowed list (opt-in) |
| `HM-VLN-001` | VulnerabilityCheckValidator | ERROR / WARNING | no known vulnerabilities, ERROR for critical and high (opt-in) |
| `HM-VLN-002` | VulnerabilityCheckValidator | INFO | the vulnerability database could not be queried (opt-in) |

A few things worth knowing:

- **Secrets are never printed.** Findings report the file and line only.
- **Test code is treated differently.** `src/test` is skipped by the secret, sensitive-file, console-output and TODO checks, because fixtures legitimately contain fake credentials, test certificates and debug output.
- **Secret detection has two passes.** Regex patterns catch known credential shapes and fail the build. Values that slip past the regexes are checked for Shannon entropy and reported as WARNING, because entropy is probabilistic. Placeholders (`${DB_PASS}`, `changeme`, `System.getenv(...)`), comments, character-set constants, npm lockfiles, checksums and pinned commits or image digests are ignored.
- **In code, only string literals count as secrets.** `password = request.getParameter("p")` is fine, `password = "hunter2"` is not. A literal that only names a setting, such as `PASSWORD = "db.password"`, is ignored too. Config files, shell scripts, Dockerfiles and `.mvn` are checked for any value.
- **Git decides what is ignored.** A `.env` that is already committed is reported even when `.gitignore` lists it, because `.gitignore` has no effect on tracked files. Without git, the root `.gitignore` is read directly.
- **Duplicate and plugin-version checks read your actual `pom.xml`.** Maven's effective model already hides both problems, so these checks look at what you wrote.

---

## Configuration

Every setting can go in the pom or on the command line as `-Dhygiene.<name>`:

```bash
mvn verify -Dhygiene.failOnWarning=true
mvn verify -Dhygiene.validateCommits=true -Dhygiene.commitCheckCount=50
mvn verify -Dhygiene.disabledRules=HM-GOV-003,HM-SEC-002
mvn verify -Dhygiene.skip=true
```

```xml
<configuration>
    <failOnError>true</failOnError>
    <failOnWarning>false</failOnWarning>
    <maxFileSizeMb>10</maxFileSizeMb>
    <checkTodos>true</checkTodos>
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
| `disabledRules` | `hygiene.disabledRules` | | rule IDs to turn off, custom rules included |
| `failOnError` | `hygiene.failOnError` | `true` | fail the build on any ERROR finding |
| `failOnWarning` | `hygiene.failOnWarning` | `false` | also fail on WARNING findings |
| `generateReport` | `hygiene.generateReport` | `true` | write `target/hygiene-report.json` |
| `generateSarif` | `hygiene.generateSarif` | `true` | write `target/hygiene-report.sarif` |
| `maxFileSizeMb` | `hygiene.maxFileSizeMb` | `10` | large-file threshold |
| `checkSystemOut` | `hygiene.checkSystemOut` | `false` | report console output in main sources |
| `checkTodos` | `hygiene.checkTodos` | `false` | count TODO comments |
| `todoThreshold` | `hygiene.todoThreshold` | `20` | TODO count before INFO becomes WARNING |
| `entropyDetection` | `hygiene.entropyDetection` | `true` | enable the entropy pass of secret detection |
| `entropyThreshold` | `hygiene.entropyThreshold` | `4.5` | bits/char for base64 values (hex uses this minus 1.5) |
| `validateCommits` | `hygiene.validateCommits` | `false` | enable Conventional Commits validation |
| `commitCheckCount` | `hygiene.commitCheckCount` | `20` | number of recent non-merge commits to check |
| `allowedCommitTypes` | | Conventional Commits defaults | commit types to accept, replaces the defaults |
| `profile` | `hygiene.profile` | `DEFAULT` | `DEFAULT`, `STRICT`, `RELAXED` or `SECURITY_ONLY`, see [Policy profiles](#policy-profiles) |
| `baseline` | `hygiene.baseline` | `false` | report only findings in files changed since `baselineBranch` |
| `baselineBranch` | `hygiene.baselineBranch` | `main` | branch to compare with |
| `validateLicenses` | `hygiene.validateLicenses` | `false` | enable license checks |
| `allowedLicenses` | | | if set, any other license is a WARNING |
| `deniedLicenses` | | | licenses that fail the build |
| `checkVulnerabilities` | `hygiene.checkVulnerabilities` | `false` | look up dependencies on [OSV.dev](https://osv.dev) |
| `osvApiUrl` | `hygiene.osvApiUrl` | `https://api.osv.dev` | OSV endpoint, for a mirror or proxy |
| `osvTimeoutSeconds` | `hygiene.osvTimeoutSeconds` | `30` | timeout per OSV request |
| `validateSbom` | `hygiene.validateSbom` | `false` | check that the build produced an SBOM |
| `enableSpiRules` | `hygiene.enableSpiRules` | `true` | run [custom rules](#custom-rules) found on the plugin classpath |
| `readmeCandidates` | | `README.md`, `README`, `README.rst`... | accepted README names, replaces the defaults |
| `licenseCandidates` | | `LICENSE`, `LICENSE.md`, `COPYING`... | accepted LICENSE names, replaces the defaults |
| `additionalScannedExtensions` | | | extra extensions for the secret and merge-conflict scans |
| `additionalSensitiveFilenames` | | | extra filenames treated as sensitive |
| `additionalSensitiveExtensions` | | | extra extensions treated as sensitive |
| `additionalSkipDirectories` | | | extra directory names to skip (`target`, `.git`, `.idea`, `.mvn`, `node_modules` are always skipped, except that `.mvn` is scanned for secrets unless you list it here) |
| `additionalRequiredGitignorePatterns` | | | extra patterns `.gitignore` must contain |

---

## Supply chain checks

All three checks are off by default.

### Licenses

```xml
<configuration>
    <validateLicenses>true</validateLicenses>
    <allowedLicenses>
        <license>Apache-2.0</license>
        <license>MIT</license>
    </allowedLicenses>
    <deniedLicenses>
        <license>GPL-3.0-only</license>
        <license>AGPL-3.0-only</license>
    </deniedLicenses>
</configuration>
```

- Use [SPDX IDs](https://spdx.org/licenses/). Common POM spellings such as "The Apache Software License, Version 2.0" are recognized. For anything else, list the name exactly as the POM declares it.
- A dependency with several licenses lets you choose one, so it is denied only when every choice is denied.
- Licenses are read from the POMs in your local repository, including parent POMs. The check never downloads anything. On a fresh machine the POMs are not there yet during `validate`, and you get "License could not be determined". Run the check in a later phase to avoid that (see below).

### Known vulnerabilities

```bash
mvn hygiene:check -Dhygiene.checkVulnerabilities=true
```

- This sends the coordinates and versions of your dependencies to [OSV.dev](https://osv.dev). Modules of the current build are left out. If you have other internal artifacts whose names are confidential, leave the check off or point `osvApiUrl` at a mirror.
- Critical and high vulnerabilities are ERROR, everything else is WARNING.
- If OSV can't be reached, or Maven runs with `-o`, you get one INFO finding and the build continues.

### SBOM

`validateSbom` checks that something else, such as [cyclonedx-maven-plugin](https://github.com/CycloneDX/cyclonedx-maven-plugin), generated a CycloneDX or SPDX file in `target/`. HygieneMojo does not generate one.

### Limits and the right phase

**Only direct dependencies are checked** for licenses and vulnerabilities, not transitive ones. For full coverage, use a dedicated scanner as well.

License and SBOM checks look at files that exist only later in the build. Add a second execution for them:

```xml
<executions>
    <execution>
        <goals>
            <goal>check</goal>
        </goals>
    </execution>
    <execution>
        <id>supply-chain</id>
        <phase>verify</phase>
        <goals>
            <goal>check</goal>
        </goals>
        <configuration>
            <profile>SECURITY_ONLY</profile>
            <validateLicenses>true</validateLicenses>
        </configuration>
    </execution>
</executions>
```

Both executions write the same report files, so the later one wins. `SECURITY_ONLY` hides the SBOM rules, so use another profile if you set `validateSbom`.

---

## Adopting it on an existing project

Baseline mode reports only findings in files you changed, so an old project doesn't have to be cleaned up first:

```bash
mvn verify -Dhygiene.baseline=true -Dhygiene.baselineBranch=main
```

- Changed means different from the merge base with `baselineBranch`, including uncommitted and untracked files. `origin/<branch>` is used when there is no local branch.
- Findings that don't belong to a file (a missing README, the TODO count) are always reported. So are known vulnerabilities, because they can be published against a `pom.xml` nobody touched.
- It works per file: editing a file brings up everything in that file.
- If the branch can't be found, all findings are reported, with a warning. GitHub's checkout action fetches one commit by default, so set `fetch-depth: 0`.

---

## Policy profiles

`-Dhygiene.profile=STRICT` changes the severity of every finding at once:

| Profile | Effect |
|---------|--------|
| `DEFAULT` | severities as listed in [What it checks](#what-it-checks) |
| `STRICT` | WARNING becomes ERROR, INFO becomes WARNING |
| `RELAXED` | ERROR becomes WARNING, WARNING becomes INFO. This includes hardcoded secrets, so the build no longer fails on them |
| `SECURITY_ONLY` | keeps only `HM-SEC-*`, `HM-VLN-*`, `HM-LIC-*` and `HM-DEP-001`. Custom rules are dropped |

---

## Custom rules

Write your own rule, put it in a jar, and add the jar to the plugin's `<dependencies>`.

```java
public class ArtifactIdRule extends AbstractHygieneRule {

    @Override
    public String ruleId() {
        return "ACME-001";
    }

    @Override
    public String displayName() {
        return "Artifact id prefix";
    }

    @Override
    public List<Finding> evaluate(ValidationContext context) {
        String artifactId = context.getProject().getArtifactId();
        if (artifactId.startsWith("acme-")) return List.of();
        return List.of(Finding.of(Severity.ERROR, displayName(),
                "artifactId must start with acme-: " + artifactId, ruleId(), FindingLocation.file("pom.xml")));
    }
}
```

1. In the rule's project, add `hygiene-maven-plugin` and `maven-core` as `provided` dependencies.
2. List the class name in `src/main/resources/META-INF/services/io.github.abhinandanjoshii.hygiene.spi.HygieneRule`.
3. Add the jar to the plugin:

```xml
<plugin>
    <groupId>io.github.abhinandanjoshii</groupId>
    <artifactId>hygiene-maven-plugin</artifactId>
    <version>0.6.0</version>
    <dependencies>
        <dependency>
            <groupId>com.acme</groupId>
            <artifactId>acme-hygiene-rules</artifactId>
            <version>1.0.0</version>
        </dependency>
    </dependencies>
</plugin>
```

Findings appear under the rule's `displayName()` in the log and in both reports. Rules run in every module. Override `scope()` to return `ROOT_ONLY` for repository-wide rules. `spi.FileUtils` has helpers for scanning files. If a rule throws, the error is logged and the build continues. [src/it/custom-rule](src/it/custom-rule) is a complete example.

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
| file existence, `.gitignore`, secrets, sensitive files, large files, merge conflicts, `System.out`, TODOs, commits, SBOM | SNAPSHOTs, version ranges, test scope, duplicate dependencies, plugin versions, Java version, licenses, vulnerabilities |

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
- **Deterministic.** The same repository gives the same result on every machine, without external infrastructure. The opt-in vulnerability check is the exception.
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
mvn io.github.abhinandanjoshii:hygiene-maven-plugin:0.7.0-SNAPSHOT:check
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

* organization-wide policy packs
* license and vulnerability checks for transitive dependencies
* release artifact governance
* per-rule severity overrides and suppressions for single findings
* a Gradle port

[CHANGELOG.md](CHANGELOG.md) lists what shipped in each release. Discussion and help on any roadmap item is welcome in the issues.

---

## License

[MIT](LICENSE) © Abhinandan Joshi

Published on Maven Central as [`io.github.abhinandanjoshii:hygiene-maven-plugin`](https://central.sonatype.com/artifact/io.github.abhinandanjoshii/hygiene-maven-plugin).
