# Changelog

All notable changes to this project are documented here.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses [Semantic Versioning](https://semver.org/).

## [0.8.0] - 2026-12-24

### Changed

- **The groupId is now `io.github.hygienelabs`**, it was `io.github.abhinandanjoshii`. Change it in your pom. Maven forwards the old one for 0.8.0 and shows a warning, later versions are published only under the new one. The settings and the rule IDs stay the same. The Java package changed too, so [custom rules](docs/custom-rules.md#rules-built-before-080) have to be built again. The log names every rule that still uses the old one.
- A module without findings prints one line, `HygieneMojo: all checks passed`, instead of the report banner. The report-file paths are logged at debug level in that case.
- Vulnerabilities that only have a CVSS 3.x vector of 7.0 or more can now fail a build that passed before.
- The repository moved to [HygieneLabs/hygieneMojo](https://github.com/HygieneLabs/hygieneMojo). The links in the SARIF report and in the published pom point there.

### Fixed

- `HardcodedSecretValidator` (`HM-SEC-001`) finds an AWS secret access key assigned to `aws_secret_access_key`, `AWS_SECRET_ACCESS_KEY`, `aws-secret-access-key` or `secretAccessKey` (#123). Before, it was only a high-entropy warning (`HM-SEC-002`), and nothing with `entropyDetection` off.
- `HardcodedSecretValidator` (`HM-SEC-001`) finds passwords and keys with a `$` inside, such as `Pa$$w0rd123` (#124). Before, the value ended at the `$` and was too short to count. A value that starts with `$`, `${...}` and `$(...)` are still not reported. Where `$NAME` reads a variable (shell and PowerShell scripts, Dockerfiles, compose files, `.env`, GitHub workflows, `.gitlab-ci.yml`, Jenkinsfiles, Kotlin and Groovy), and for a name in capitals in any other file, `ci$GITHUB_RUN_ID` is not reported either, but `hunter2hunter2$X` still is, because the part before the `$` is long enough on its own.
- `HardcodedSecretValidator` (`HM-SEC-001`) also scans `.tsx`, `.jsx`, `.mjs`, `.cjs`, `.vue`, `.groovy` and `.ps1` files and Jenkinsfiles. In all of them only string literals count, as in other code. Scripts for the browser are not searched for random strings (`HM-SEC-002`), like `.js` and `.ts` before.
- A package named `target`, such as `com/acme/target` below `src/main/java`, is checked like any other folder (#126). Before, every folder named `target` was skipped. Build folders are still skipped, also inside `src`.
- A build in which no project runs the repository-wide checks logs a warning instead of only "All hygiene checks passed" (#127). That happens with `-pl` or `-rf` when the project Maven was started from is left out, and when that project doesn't use the plugin. A normal build with modules gets no warning.
- `VulnerabilityCheckValidator` (`HM-VLN-001`) asks OSV for the details of a vulnerability up to three times when it answers 429 or 5xx, and waits as long as `Retry-After` says, at most 30 seconds at a time and one minute for the whole check. Before, a busy OSV made a critical vulnerability a warning without any rating. If the details still can't be loaded, the message says so instead of `UNKNOWN`.
- On Windows, a path to a file on another drive no longer makes the version checks crash (`ValidatorFileUtils.relativePath`).
- A finding about something declared in a parent pom from the local Maven repository points at the `<parent>` that names it. Before, the JSON report had a path with `../` and the SARIF report an absolute path of the machine, which GitHub can't show. A parent pom that is part of the repository is still the position, as before.
- `VulnerabilityCheckValidator` (`HM-VLN-001`) rates a vulnerability that only has a CVSS 3.x vector by its score, so a critical one is an ERROR instead of an UNKNOWN warning. When the database gives its own word, that word still wins, and a malware report (`MAL-`) is always MALICIOUS. CVSS 4 vectors are not scored and stay UNKNOWN (#131).
- `PluginVersionPinningValidator` (`HM-DEP-005`) no longer reports a plugin whose version a parent pom sets in its own `<plugins>` (#133). A version that only Maven picked, because no pom has one, is still reported.
- `HardcodedSecretValidator` (`HM-SEC-001`) finds a password passed straight to a setter or builder, such as `setPassword("...")`, `.password("...")`, `withPassword("...")` and `set_password("...")` (#134). Only the password keys count here. A variable, a setting name such as `setPassword("db.password")`, a field name or label such as `setPassword("Kennwort")`, a constructor and calls with more than one argument are still skipped.
- `HardcodedSecretValidator` (`HM-SEC-001`) finds a password under a key that ends in `pass` after a word that names what it is for, such as `db.pass`, `DB_PASS`, `dbPass`, `MYSQL_PASS` or `smtp_pass` (#135). `pass` alone usually means "passed", as in `result.pass=passed` or `{"pass": "success"}`, and stays quiet, as do `bypass`, `compass` and `pass-through`.
- `VulnerabilityCheckValidator` (`HM-VLN-001`) asks OSV once per build for the same dependencies (#137). Before, every module of a multi-module build asked again for what the others had just asked for. With `mvn -T`, a module waits for an answer that another module is already getting. A failed request is not kept, and neither is an answer where the details of a vulnerability could not be loaded, so the next module asks again.
- `AgentConfigValidator` (`HM-AI-001`) no longer prints the password of a mistyped MCP server address such as `user:password@https://example.com`.
- When git isn't available, a `.gitignore` pattern with many `*` no longer makes the build hang. Patterns such as `a**b`, or with an emoji, now match the same files as in git.

## [0.7.3] - 2026-12-24

### Added

- The jars of a release can be [checked](RELEASING.md#check-a-release). The build is reproducible, and the release workflow signs which commit they come from.

### Security

- `AgentConfigValidator` (`HM-AI-001`) still printed the password of an address without `://`, such as `https:user:password@host/tool.tgz` or `github:user:password@owner/repo`. npm and uv accept some of these forms. If your MCP configuration has such an address, replace the password.

## [0.7.2] - 2026-12-24

### Fixed

- `DependencyVersionPinningValidator` (`HM-DEP-003`) also finds `spring-boot-starter-test`, Testcontainers, REST Assured and Awaitility outside the `test` scope. H2 with the scope `runtime` is no longer reported.
- `FileExistenceValidator` (`HM-GOV-001`) accepts `README.adoc`.
- `SarifReportWriter` links every rule to the README section [What it checks](README.md#what-it-checks). The old link led to a section that doesn't exist.

### Security

- `AgentConfigValidator` (`HM-AI-001`) printed the whole address of an MCP server's package into the log and the reports, with a password if the address had one. It only prints the host now. If your MCP configuration has such an address, replace the password, because old build logs and reports can still show it.

## [0.7.1] - 2026-12-24

### Changed

- Passwords in JSON files can fail a build that passed with 0.7.0. Use [baseline mode](README.md#adopting-it-on-an-existing-project) or a waiver if you can't fix them right away.

### Fixed

- Symbolic links are no longer followed. A link to a parent directory could keep the build running forever, a link to a device such as `/dev/zero` used up its memory, and files outside the project were scanned.
- `HardcodedSecretValidator` (`HM-SEC-001`) finds passwords and other credentials in JSON files, such as `"password": "x"`, where the key's closing quote sits between the key and the colon.
- `HardcodedSecretValidator` took labels in other languages for passwords, such as `password: 'Contraseña'` in a JavaScript file.

## [0.7.0] - 2026-12-23

### Added

- **HiddenCharacterValidator** (`HM-SRC-004`): characters that a reviewer can't see but a compiler or an AI agent reads, such as changed text direction (Trojan Source), text disguised as emoji parts and zero-width spaces.
- **AgentConfigValidator** (`HM-AI-001` to `HM-AI-004`): MCP servers without a fixed version, credentials in the MCP configuration, AI agents that may run any shell command, and paths of one developer's machine.
- **CommitHistoryValidator** (`HM-SEC-004`): opt-in search for secrets that one commit of the branch added and a later one removed (`scanCommitHistory`).
- **MigrationValidator** (`HM-DB-001`, `HM-DB-002`, `HM-DB-003`): opt-in check for Flyway migrations that were edited after they were merged, have the same version or are out of order (`checkMigrations`, `migrationPath`).
- **Waivers**: accept a finding with a reason and an end date in `hygiene-waivers.json` (`waiverFile`).
- `HardcodedSecretValidator` recognizes tokens of GitHub, GitLab, Slack, Stripe, npm and AI providers, temporary AWS keys, and DSA, encrypted and PGP private keys. It also scans Kotlin, Python, JavaScript, TypeScript, Go, Terraform and TOML files, `.env.*` and `.npmrc`.
- `SensitiveFileValidator` recognizes SSH keys, `.netrc`, `.git-credentials`, `.pypirc`, `.pgpass`, `.htpasswd`, `kubeconfig` and Terraform state.
- `SnapshotDependencyValidator` and `DependencyVersionPinningValidator` also check parents, plugins, build extensions and dependency management, and report `LATEST` and `RELEASE`.

### Changed

- These checks can find problems in a build that passed with 0.6.0. Use [baseline mode](README.md#adopting-it-on-an-existing-project) or a waiver if you can't fix them right away.
- Baseline mode compares secrets, conflict markers, console output and hidden characters by line. Editing a file no longer brings up everything in it.
- In a multi-module build, `target/hygiene-report.sarif` of the root module has the findings of all modules. If you upload the files of the modules too, stop doing that, or the findings appear twice.
- Malicious packages found by `VulnerabilityCheckValidator` are ERROR instead of WARNING.

### Fixed

- `HardcodedSecretValidator` skipped a line with a real secret when a word such as `example` was anywhere on it.
- `HardcodedSecretValidator` failed the build because of a `.env` that git ignores.
- `SensitiveFileValidator` missed files with upper-case names such as `PROD.PEM`.
- `GitignoreValidator` reported patterns as missing that were there in another form, such as `.env*` for `.env`.
- `SbomExistenceValidator` looked at only one SBOM, so an old valid one hid a new broken one.

## [0.6.0] - 2026-12-23

### Added

- **Custom rules**: implement `spi.HygieneRule`, register it with `ServiceLoader` and add the jar to the plugin's `<dependencies>` (`enableSpiRules`, on by default).
- **LicenseComplianceValidator** (`HM-LIC-001`, `HM-LIC-002`, `HM-LIC-003`): opt-in license checks for direct dependencies with allowed and denied lists (`validateLicenses`, `allowedLicenses`, `deniedLicenses`).
- **VulnerabilityCheckValidator** (`HM-VLN-001`, `HM-VLN-002`): opt-in lookup of direct dependencies on OSV.dev (`checkVulnerabilities`, `osvApiUrl`, `osvTimeoutSeconds`). An unreachable API never fails the build.
- **SbomExistenceValidator** (`HM-GOV-004`, `HM-GOV-005`): opt-in check that the build produced an SBOM that lists components (`validateSbom`).
- **Baseline mode**: report only findings in files changed since a branch (`baseline`, `baselineBranch`).
- **Policy profiles**: `STRICT`, `RELAXED` and `SECURITY_ONLY` adjust all severities with one property (`profile`).
- **Rules can be turned off** one by one by ID, custom rules included (`disabledRules`).
- `HardcodedSecretValidator` also scans Dockerfiles, `.sh` files and `.mvn`.

### Changed

- `SystemOutValidator` and `TodoCommentValidator` are now opt-in (`checkSystemOut`, `checkTodos`). Set `checkTodos` if you use `todoThreshold`.

### Fixed

- `SnapshotDependencyValidator` reported modules of the same build, which failed every multi-module project with a SNAPSHOT version.
- `HardcodedSecretValidator` reported ordinary code such as `String token = parseToken(input)`, constants that hold the name of a setting, code that mentions a PEM header, and Ant `<replace token="...">`.
- `HardcodedSecretValidator` reported pinned GitHub Actions, image digests and checksums as high-entropy strings.
- `SensitiveFileValidator` missed files that were committed before they were added to `.gitignore`, reported files in ignored directories, and reported test certificates in `src/test`.
- Commit validation could hang the build if `git` never finished. It now gives up after 30 seconds.
- Invalid configuration values are reported as a configuration error instead of an internal plugin failure.

## [0.5.0] - 2026-12-17

### Added

- **SARIF 2.1.0 report** at `target/hygiene-report.sarif`, ready for GitHub Code Scanning (`generateSarif`, on by default).
- **Rule IDs** (`HM-GOV-001` ... `HM-SCM-001`) on every finding, in the console output and in both reports.
- **File and line locations** on findings, including pom line numbers for dependency and plugin findings.
- **DuplicateDependencyValidator** (`HM-DEP-004`): the same dependency declared twice in `<dependencies>` or `<dependencyManagement>`.
- **PluginVersionPinningValidator** (`HM-DEP-005`): build plugins without a version. INFO when Maven supplies the version, WARNING otherwise.
- **ConventionalCommitValidator** (`HM-SCM-001`): opt-in check of recent commit subjects (`validateCommits`, `commitCheckCount`, `allowedCommitTypes`).
- **Entropy-based secret detection** (`HM-SEC-002`): high-entropy assigned values are reported as WARNING (`entropyDetection`, `entropyThreshold`).
- **Multi-module support**: repository-wide checks run once at the reactor root, and model checks run per module.
- `hygiene:check` now binds to the `validate` phase by default.
- Unit test suite (JUnit Jupiter, AssertJ), integration tests with `maven-invoker-plugin`, JaCoCo coverage.
- GitHub Actions CI on JDK 17 and 21, including a self-check of this repository with the freshly built plugin.

### Changed

- Minimum Java version is now **17** (was 21).
- The JSON report includes `ruleId` and `location` for each finding.
- Duplicate and plugin-version checks read the raw `pom.xml`, because Maven's effective model already hides both problems.
- TODO markers are matched as whole uppercase words.
- GPG signing, javadoc/source jars and Central publishing moved into a `release` profile, so `mvn verify` works without a signing key.

### Fixed

- `TodoCommentValidator` grouped every file under the project root path instead of its package.
- `TodoCommentValidator` counted `BUG` inside `DEBUG` and `XXX` inside words like `xxxl`.
- `SystemOutValidator` reported `println`/`printf` calls twice and matched call names inside string literals.
- `MergeConflictValidator` treated Markdown heading underlines and long `====` separator lines as conflict markers.
- `DependencyVersionPinningValidator` never matched `spring-boot-test`, because the entry was compared against the groupId alone.
- Double-encoded em dashes and box-drawing characters in console output.
- Test-source directories inside modules (`module/src/test`) are now skipped when scanning from the reactor root.

## [0.4.0] - not published to Maven Central

- `SystemOutValidator` and `TodoCommentValidator`.
- `JavaVersionConsistencyValidator` and `DependencyVersionPinningValidator`.
- JSON report at `target/hygiene-report.json`.
