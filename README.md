# HygieneMojo

[![CI](https://github.com/abhinandanjoshii/hygieneMojo/actions/workflows/ci.yml/badge.svg)](https://github.com/abhinandanjoshii/hygieneMojo/actions/workflows/ci.yml)
[![Maven Central](https://img.shields.io/maven-central/v/io.github.abhinandanjoshii/hygiene-maven-plugin)](https://central.sonatype.com/artifact/io.github.abhinandanjoshii/hygiene-maven-plugin)
[![OpenSSF Scorecard](https://api.scorecard.dev/projects/github.com/abhinandanjoshii/hygieneMojo/badge)](https://scorecard.dev/viewer/?uri=github.com/abhinandanjoshii/hygieneMojo)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![PRs welcome](https://img.shields.io/badge/PRs-welcome-brightgreen.svg)](#contributing)

**Policy-as-code for AI agent configuration, software supply chain and Git history, enforced at build time in Maven.**

HygieneMojo is an open-source Maven plugin that statically analyzes the repository itself: the MCP servers, agent instructions, dependency metadata, commits and migrations that compilers, linters and SAST tools don't look at. It runs in the `validate` phase, fails the build on ERROR findings and exports the results as SARIF 2.1.0.

**AI agent and MCP security**

- **MCP supply chain:** [Model Context Protocol](https://modelcontextprotocol.io) servers started through `npx`, `uvx`, `pipx`, `bunx`, `pnpm dlx`, `yarn dlx` or `docker run` without a pinned version, so that each start can execute different third-party code
- **Hidden prompt injection:** Unicode tag characters (ASCII smuggling), variation selector payloads and bidirectional overrides in `AGENTS.md`, `CLAUDE.md`, Cursor rules and Copilot instructions, which a model reads and a reviewer can't see
- **Excessive agent permissions:** committed Claude Code settings that grant unrestricted shell execution
- **Credential exposure:** API keys and bearer tokens in the `env`, `headers` and `args` of an MCP configuration

**Software supply chain**

- **Vulnerability and malware intelligence:** dependency coordinates matched against [OSV.dev](https://osv.dev), known malicious packages included (opt-in)
- **License compliance:** allow and deny policies on SPDX identifiers, with support for dual licensing (opt-in)
- **SBOM validation:** presence, readability and component list of CycloneDX and SPDX documents (opt-in)
- **Build determinism:** mutable SNAPSHOT versions, version ranges, `LATEST` and `RELEASE`, unpinned build plugins, duplicate declarations

**Source and history integrity**

- **Trojan Source:** bidirectional control and zero-width characters that make code read differently than it compiles ([CVE-2021-42574](https://nvd.nist.gov/vuln/detail/CVE-2021-42574))
- **Secret detection:** provider token signatures, context-aware assignment patterns and Shannon entropy analysis
- **Secrets in the commit range:** credentials that one commit added and a later one removed, still readable in the Git history (opt-in)
- **Migration immutability:** edited Flyway migrations that cause checksum mismatches, and version collisions between branches (opt-in)

**Repository baseline**

- committed key material and `.env` files, unresolved merge conflicts, `.gitignore` coverage, license and README, oversized files, Conventional Commits

Differential baselines, expiring waivers, policy profiles and a rule SPI fit these policies to an existing codebase. The plugin has no runtime dependencies, needs no account, and makes no network calls unless you turn on the vulnerability check.

HygieneMojo is free to use, change and share under the [MIT license](LICENSE). Bug reports, ideas and pull requests are welcome, see [Contributing](#contributing).

> Shift repository-level failures left, before they become release failures.

---

## Table of contents

- [Quick start](#quick-start)
- [How it works](#how-it-works)
- [AI agent and MCP security](#ai-agent-and-mcp-security)
- [What it checks](#what-it-checks)
- [Configuration](#configuration)
- [Supply chain checks](#supply-chain-checks)
- [Pull request checks](#pull-request-checks)
- [Adopting it on an existing project](#adopting-it-on-an-existing-project)
- [Waivers](#waivers)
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
            <version>0.7.3</version>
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
mvn io.github.abhinandanjoshii:hygiene-maven-plugin:0.7.3:check
```

Example output for a repository with an MCP configuration and an `AGENTS.md`:

```text
[INFO]   HygieneMojo Report
[INFO] ──────────────────────────────────────────
[ERROR]   [HM-SRC-004 HiddenCharacterValidator] Hidden characters at AGENTS.md:3 — U+202E RIGHT-TO-LEFT OVERRIDE. They don't show up in a review, so the line may not say what it seems to say.
[WARNING]   [HM-AI-003 AgentConfigValidator] .claude/settings.json allows Bash — the agent may run any shell command without asking, for everyone who trusts this repository. Allow single commands instead, such as Bash(mvn test).
[WARNING]   [HM-AI-001 AgentConfigValidator] MCP server 'postgres' in .mcp.json runs @example/postgres-mcp without a fixed version — every start can download different code. Name an exact version.
[ERROR]   [HM-AI-002 AgentConfigValidator] Credential for MCP server 'search' in .mcp.json: SEARCH_CREDENTIAL — replace it, and read the new one from an environment variable such as ${SEARCH_CREDENTIAL}.
[INFO] ──────────────────────────────────────────
[INFO]   Summary: 2 error(s)  2 warning(s)  0 info(s)
[INFO] ──────────────────────────────────────────
```

ERROR findings fail the build by default. WARNING findings are reported but don't fail the build unless you set `failOnWarning`.

---

## How it works

```mermaid
flowchart LR
    A["mvn verify"] --> B["Run all checks"]
    B --> C["Filter findings"]
    C --> D["Write reports"]
    D --> E{"Errors?"}
    E -->|no| F["Build continues"]
    E -->|yes| G["Build fails"]
```

1. **Run all checks.** Built-in checks and [custom rules](#custom-rules) all run before the build is stopped, so one run shows every problem.
2. **Filter findings.** Disabled rules are dropped, [baseline mode](#adopting-it-on-an-existing-project) hides findings in unchanged code, [waivers](#waivers) hide findings you accepted for a while, and the [policy profile](#policy-profiles) adjusts severities.
3. **Write reports.** Findings go to the Maven log and to a JSON and a SARIF file, also when the build fails.

[ARCHITECTURE.md](ARCHITECTURE.md) has the full flow and the design behind it.

---

## AI agent and MCP security

Files such as `AGENTS.md`, `CLAUDE.md`, `.cursor/rules` and `.mcp.json` are part of the attack surface: they tell AI coding agents what to do, and which programs to start on every developer's machine. They are checked by default:

| Rule ID | Threat | What is reported |
|---------|--------|------------------|
| `HM-SRC-004` | hidden prompt injection | Characters that a model reads and a reviewer can't see. In agent files, characters that change the text direction are an ERROR, as in code |
| `HM-AI-001` | remote code drift | MCP servers without a fixed version. `npx -y some-mcp` downloads the newest version at every start, `some-mcp@1.2.3` doesn't. `uvx`, `pipx`, `bunx`, `pnpm dlx`, `yarn dlx`, `docker run` and `podman run` are checked too |
| `HM-AI-002` | credential exposure | Credentials in `env`, `headers` or `args` of a server. Use a variable such as `${API_KEY}` |
| `HM-AI-003` | excessive permissions | `"allow": ["Bash"]` in the Claude Code settings of the repository. It lets the agent run any command without asking, for everyone who works on the project |
| `HM-AI-004` | machine-specific configuration | Paths into the home directory of one developer |

---

## What it checks

| Rule ID | Validator | Default severity | What it checks |
|---------|-----------|------------------|----------------|
| `HM-AI-001` | AgentConfigValidator | WARNING | MCP servers have a fixed version |
| `HM-AI-002` | AgentConfigValidator | ERROR | no credentials in the MCP configuration |
| `HM-AI-003` | AgentConfigValidator | WARNING | an AI agent may not run every shell command without asking |
| `HM-AI-004` | AgentConfigValidator | INFO | AI agent files don't point to one developer's home directory |
| `HM-SRC-004` | HiddenCharacterValidator | ERROR / WARNING | no invisible characters: changed text direction ([Trojan Source](https://trojansource.codes)), text disguised as emoji parts, zero-width spaces |
| `HM-SEC-001` | HardcodedSecretValidator | ERROR | passwords, API keys, private keys, and tokens of AWS, GitHub, GitLab, Slack, Stripe, npm and AI providers |
| `HM-SEC-002` | HardcodedSecretValidator | WARNING | high-entropy assigned values that look like secrets |
| `HM-SEC-003` | SensitiveFileValidator | ERROR | `.env`, SSH keys, keystores, `*.pem` and similar files are not committed and are excluded by `.gitignore` |
| `HM-SEC-004` | CommitHistoryValidator | ERROR | no commit of this branch added a secret that was removed later (opt-in) |
| `HM-VLN-001` | VulnerabilityCheckValidator | ERROR / WARNING | no known vulnerabilities, ERROR for critical, high and malicious packages (opt-in) |
| `HM-VLN-002` | VulnerabilityCheckValidator | INFO | the vulnerability database could not be queried (opt-in) |
| `HM-LIC-001` | LicenseComplianceValidator | WARNING | dependencies declare a license (opt-in) |
| `HM-LIC-002` | LicenseComplianceValidator | ERROR | no dependency is available only under a denied license (opt-in) |
| `HM-LIC-003` | LicenseComplianceValidator | WARNING | licenses are recognized and in the allowed list (opt-in) |
| `HM-GOV-004` | SbomExistenceValidator | WARNING | the build output contains an SBOM (opt-in) |
| `HM-GOV-005` | SbomExistenceValidator | WARNING | the SBOM is readable and lists components (opt-in) |
| `HM-DEP-001` | SnapshotDependencyValidator | ERROR / WARNING | no `-SNAPSHOT` dependencies, plugins or parents, except modules of the same build. WARNING when a managed dependency is not used |
| `HM-DEP-002` | DependencyVersionPinningValidator | ERROR / WARNING | no version ranges like `[1.0,2.0)`, no `LATEST` or `RELEASE`. WARNING when a managed dependency is not used |
| `HM-DEP-003` | DependencyVersionPinningValidator | WARNING | test libraries (JUnit, Mockito, AssertJ...) are not in compile scope |
| `HM-DEP-004` | DuplicateDependencyValidator | WARNING | no dependency is declared twice in `<dependencies>` or `<dependencyManagement>` |
| `HM-DEP-005` | PluginVersionPinningValidator | WARNING / INFO | build plugins declare a version (INFO when Maven itself supplies it) |
| `HM-DB-001` | MigrationValidator | ERROR | Flyway migrations are not edited or deleted after they were merged (opt-in) |
| `HM-DB-002` | MigrationValidator | ERROR | no two migrations have the same version (opt-in) |
| `HM-DB-003` | MigrationValidator | WARNING | a new migration has a higher version than the merged ones (opt-in) |
| `HM-SRC-001` | MergeConflictValidator | ERROR | no unresolved `<<<<<<<` / `>>>>>>>` conflict blocks |
| `HM-SRC-002` | SystemOutValidator | WARNING | no `System.out` / `System.err` / `printStackTrace()` in main sources (opt-in) |
| `HM-SRC-003` | TodoCommentValidator | INFO / WARNING | TODO/FIXME/HACK count, WARNING above `todoThreshold` (opt-in) |
| `HM-BLD-001` | JavaVersionConsistencyValidator | WARNING | `maven.compiler.source/target/release` and `java.version` agree |
| `HM-BLD-002` | LargeFileValidator | WARNING | no files above `maxFileSizeMb` |
| `HM-SCM-001` | ConventionalCommitValidator | WARNING | recent commits follow [Conventional Commits](https://www.conventionalcommits.org) (opt-in) |
| `HM-GOV-001` | FileExistenceValidator | WARNING | a README exists in the project root |
| `HM-GOV-002` | FileExistenceValidator | WARNING | a LICENSE exists in the project root |
| `HM-GOV-003` | GitignoreValidator | WARNING / INFO | `.gitignore` exists and covers build output, IDE files, `.env`, keys |

A few things worth knowing:

- **Secrets are never printed.** Findings report the file and line only.
- **Files that git ignores are not scanned for secrets.** They can't leak through the repository. A `.env` that is ignored correctly is fine.
- **Symbolic links are not followed.** Git stores only the link. A file behind it is checked where it really is, if that is part of the project.
- **Test code is treated differently.** `src/test` is skipped by the secret, sensitive-file, console-output and TODO checks, because fixtures legitimately contain fake credentials, test certificates and debug output. The secret check also skips the test files of JavaScript, Go and Python (`*.test.ts`, `__tests__`, `*_test.go`, `test_*.py`).
- **Secret detection has two passes.** Regex patterns catch known credential shapes and fail the build. Values that slip past the regexes are checked for Shannon entropy and reported as WARNING, because entropy is probabilistic. Values that are placeholders (`${DB_PASS}`, `changeme`, `System.getenv(...)`), comments, character-set constants, npm lockfiles, checksums and pinned commits or image digests are ignored.
- **In code, only string literals count as secrets.** `password = request.getParameter("p")` is fine, `password = "hunter2"` is not. A literal that only names a setting, such as `PASSWORD = "db.password"`, is ignored too. PowerShell scripts and Jenkinsfiles count as code. Config files, shell scripts, Dockerfiles and `.mvn` are checked for any value. In minified and bundled scripts only provider tokens are recognized. In JSON files and scripts, a word with a capital at the start is taken for a label, such as `"password": "Passwort"` in a translation file.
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
        <extension>.ini</extension>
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
| `baseline` | `hygiene.baseline` | `false` | report only findings in code changed since `baselineBranch` |
| `baselineBranch` | `hygiene.baselineBranch` | `main` | branch to compare with, also for `scanCommitHistory` and `checkMigrations` |
| `waiverFile` | `hygiene.waiverFile` | `hygiene-waivers.json` | file with accepted findings, see [Waivers](#waivers) |
| `scanCommitHistory` | `hygiene.scanCommitHistory` | `false` | look for secrets in the commits since `baselineBranch` |
| `checkMigrations` | `hygiene.checkMigrations` | `false` | check Flyway migrations |
| `migrationPath` | `hygiene.migrationPath` | `db/migration` | directory of the migrations, found at any depth |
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
| `additionalScannedExtensions` | | | extra extensions for the secret, merge-conflict and hidden character scans |
| `additionalSensitiveFilenames` | | | extra filenames treated as sensitive |
| `additionalSensitiveExtensions` | | | extra extensions treated as sensitive |
| `additionalSkipDirectories` | | | extra directory names to skip (`target`, `.git`, `.idea`, `.mvn`, `node_modules` are always skipped, except that `.mvn` is scanned for secrets unless you list it here, and a package named `target`, for example below `src/main/java`, is scanned) |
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
- Critical and high vulnerabilities and malicious packages are ERROR, everything else is WARNING.
- The rating is the database's own word when it gives one. Otherwise it comes from the score of the CVSS 3.x vector. A vulnerability with neither, or with only a CVSS 4 vector, is UNKNOWN and a WARNING.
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

## Pull request checks

Two checks compare your branch with `baselineBranch`. Both are off by default.

```bash
mvn verify -Dhygiene.scanCommitHistory=true -Dhygiene.checkMigrations=true
```

- **`scanCommitHistory`** finds secrets that one commit added and a later one removed. They are gone from the files, but anyone can still read them in the history. Replace the credential and squash the commits before you merge.
- **`checkMigrations`** protects [Flyway](https://documentation.red-gate.com/flyway) migrations. Flyway stores a checksum of each `V1__name.sql` it ran, so editing a merged one breaks every database that has it. The check also finds two migrations with the same version, even when the other one was merged after you created your branch. Git doesn't report that as a conflict.

Both need the history. GitHub's checkout action fetches one commit by default, so set `fetch-depth: 0`. If the branch can't be found, you get one INFO finding and the build continues.

---

## Adopting it on an existing project

Baseline mode reports only findings in code you changed, so an old project doesn't have to be cleaned up first:

```bash
mvn verify -Dhygiene.baseline=true -Dhygiene.baselineBranch=main
```

- Changed means different from the merge base with `baselineBranch`, including uncommitted and untracked files. `origin/<branch>` is used when there is no local branch.
- Secrets, conflict markers, console output and hidden characters are compared by line. An old password in a file you edited is not reported.
- All other findings are compared by file. A finding in a `pom.xml` can come from a line somewhere else, such as a property.
- Findings that don't belong to a file (a missing README, the TODO count) are always reported. So are known vulnerabilities, because they can be published against a `pom.xml` nobody touched.
- If the branch can't be found, all findings are reported, with a warning. GitHub's checkout action fetches one commit by default, so set `fetch-depth: 0`.

---

## Waivers

A waiver accepts a finding until a date. Put a `hygiene-waivers.json` in the directory you start Maven from:

```json
{
  "waivers": [
    {
      "ruleId": "HM-VLN-001",
      "match": "CVE-2025-12345",
      "reason": "we don't parse untrusted input, the update is planned for March",
      "expires": "2027-03-31",
      "owner": "platform team",
      "ticket": "SEC-12"
    }
  ]
}
```

| Key | Required | Meaning |
|-----|----------|---------|
| `ruleId` | yes | rule of the finding |
| `reason` | yes | why it is accepted, printed in the log |
| `expires` | yes | last day it is valid, in UTC |
| `file` | no | only findings in this file, path from the directory you start Maven from |
| `match` | no | only findings whose message contains this text |
| `owner`, `ticket` | no | for your team, the plugin doesn't use them |

After that day the finding is back and says which waiver ended. Waived findings are listed in the log but not in the reports. A mistake in the file stops the build, so a typo can't hide anything.

To turn a rule off for good, use `disabledRules`.

---

## Policy profiles

`-Dhygiene.profile=STRICT` changes the severity of every finding at once:

| Profile | Effect |
|---------|--------|
| `DEFAULT` | severities as listed in [What it checks](#what-it-checks) |
| `STRICT` | WARNING becomes ERROR, INFO becomes WARNING |
| `RELAXED` | ERROR becomes WARNING, WARNING becomes INFO. This includes hardcoded secrets, so the build no longer fails on them |
| `SECURITY_ONLY` | keeps only `HM-SEC-*`, `HM-VLN-*`, `HM-LIC-*`, `HM-DEP-001`, `HM-SRC-004` and `HM-AI-001` to `HM-AI-003`. Custom rules are dropped |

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
    <version>0.7.3</version>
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

File paths in the SARIF report are relative to the directory Maven was started from, so run Maven from the repository root. In a multi-module build, the SARIF file there has the findings of all modules, so it is the only one you need to upload.

---

## Multi-module builds

Declare the plugin once in the parent POM. Repository-wide checks run once at the reactor root, and model checks run in every module:

| Runs once at the root | Runs per module |
|-----------------------|-----------------|
| file existence, `.gitignore`, secrets, sensitive files, large files, merge conflicts, `System.out`, TODOs, hidden characters, AI agent files, commits, migrations, SBOM | SNAPSHOTs, version ranges, test scope, duplicate dependencies, plugin versions, Java version, licenses, vulnerabilities |

The root is the project Maven was started from. With `-pl` or `-rf` it is usually not part of the build, and a root pom that only lists the modules doesn't run the plugin either. The repository-wide checks don't run then, and the build logs a warning that says why.

---

## Why HygieneMojo

Most engineering incidents are not caused by algorithmic defects. They come from operational drift:

* agent tooling that executes unpinned third-party code
* non-deterministic dependency graphs
* credential leakage
* undocumented release assets
* repository misconfiguration
* governance violations and merge artifacts that escape review

Traditional static analysis validates code. HygieneMojo validates the repository itself.

It is built on a few principles:

- **Policy as code.** Repository standards should be executable, not just documented.
- **Deterministic.** The same repository gives the same result on every machine, without external infrastructure. The opt-in vulnerability check is the exception.
- **Pre-CI.** Problems are caught on the developer's machine, before review or release.
- **Isolated rules.** Each validator is one small, independently testable class. See [ARCHITECTURE.md](ARCHITECTURE.md).

---

## Contributing

Contributions of all sizes are welcome: bug reports, false-positive reports, new rules, docs fixes. [CONTRIBUTING.md](CONTRIBUTING.md) covers the development setup, how to add a rule and the checks a pull request has to pass.

To start, pick a [free issue](https://github.com/abhinandanjoshii/hygieneMojo/issues?q=is%3Aissue+is%3Aopen+no%3Aassignee+label%3A%22good+first+issue%22%2C%22help+wanted%22) and comment `take`. It is assigned to you right away.

---

## Security

If you find a security problem in HygieneMojo itself, please **do not open a public issue**. Report it privately, as described in [SECURITY.md](SECURITY.md), through [GitHub's vulnerability reporting](https://github.com/abhinandanjoshii/hygieneMojo/security/advisories/new) (**Security → Report a vulnerability**).

Releases after 0.7.2 can be [checked](RELEASING.md#check-a-release): the build is reproducible, and the release workflow signs which commit the jars come from.

If HygieneMojo flags a real credential in your repository, rotate that credential. Deleting the line is not enough, because the secret stays in git history.

---

## Roadmap

* organization-wide policy packs
* license and vulnerability checks for transitive dependencies
* release artifact governance
* per-rule severity overrides
* a Gradle port

[CHANGELOG.md](CHANGELOG.md) lists what shipped in each release. Discussion and help on any roadmap item is welcome in the issues.

---

## License

[MIT](LICENSE) © Abhinandan Joshi

Published on Maven Central as [`io.github.abhinandanjoshii:hygiene-maven-plugin`](https://central.sonatype.com/artifact/io.github.abhinandanjoshii/hygiene-maven-plugin).
