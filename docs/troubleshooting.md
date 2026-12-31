# Troubleshooting

Common problems when adding hygieneMojo to a project, and how to fix each one. If your problem is not listed here, check [CI integration](ci.md) and [Configuration](configuration.md) first, then open an issue with the exact command you ran and the full error output.

## The build fails with findings I did not expect

**Symptom:** the first run reports many violations and the build stops.

**Cause:** `hygiene:check` fails on error-severity findings by default (`failOnError` is `true`), and a project that has never been scanned usually has some.

**Fix:** look at the report under `target/` to see which rules fired, then either fix the findings or adopt hygieneMojo gradually: set `failOnError` to `false` while you work through the backlog, or use a [baseline](existing-projects.md) so only new findings fail the build. See the failure behaviour options in [Configuration](configuration.md).

## Warnings fail my build

**Symptom:** the build fails even though every finding is only a warning.

**Cause:** `failOnWarning` has been set to `true` in the plugin configuration.

**Fix:** remove that setting or set it back to `false` (the default) if warnings should be advisory only. Keep it `true` only when the project is ready to treat warnings as errors.

## hygieneMojo does not run at all

**Symptom:** the build succeeds but no hygieneMojo output or report appears.

**Possible causes and fixes:**

- The plugin is declared but no execution is bound to a lifecycle phase. Bind `hygiene:check` to the `verify` phase as shown in [CI integration](ci.md), or run the goal directly with `mvn hygiene:check`.
- `skip` is set to `true` in the configuration, or `-Dhygiene.skip=true` is passed on the command line. Remove it to re-enable the check.
- The build only ran up to an earlier phase (for example `mvn test`), so a `verify`-bound execution never fired. Run `mvn verify` instead.

## "baselineBranch" cannot find the base branch in CI

**Symptom:** the changed-files or baseline comparison fails in CI with an error about a missing ref, while it works locally.

**Cause:** most CI checkouts are shallow and do not fetch other branches, so the baseline branch is not present in the clone.

**Fix:** fetch the full history. On GitHub Actions, set `fetch-depth: 0` on `actions/checkout`, as in the example in [CI integration](ci.md).

## Findings point at generated or vendored files

**Symptom:** violations are reported for files you do not maintain, such as generated sources or vendored code.

**Fix:** first check whether the finding is in a file that should be committed at all: generated output usually belongs in `.gitignore`, not in the repository. For vendored code you must keep, record the existing findings in a [baseline](existing-projects.md) so they do not fail the build, while new findings in your own sources still do.

## The SARIF upload is rejected in GitHub Actions

**Symptom:** the code-scanning upload step fails with a permission error.

**Cause:** uploading SARIF needs the `security-events: write` permission, which the default `GITHUB_TOKEN` may not have.

**Fix:** add the permission to the job, as shown in [CI integration](ci.md). On a fork pull request the token is read-only, so guard the upload step with a condition if you accept contributions from forks.

## Multi-module build reports the same finding several times

**Symptom:** one violation appears once per module.

**Cause:** the plugin execution is inherited by every module, so each module scans the whole tree.

**Fix:** declare the plugin once in the root `pom.xml` with the execution bound there, and avoid re-declaring it in child modules. If a child module needs different settings, override only the options that differ. See the multi-module note in [CI integration](ci.md).

## Java version errors when the plugin starts

**Symptom:** the build fails before scanning with a class-file or unsupported-version error.

**Cause:** hygieneMojo needs Java 17 or newer, but Maven is running on an older JDK.

**Fix:** run `mvn -v` to see which JDK Maven uses, then point `JAVA_HOME` at a JDK 17+ installation. In CI, set the Java version explicitly, for example with `actions/setup-java` as in [CI integration](ci.md).

## Still stuck?

Open an issue and include:

- the hygieneMojo and Maven versions (`mvn -v` output),
- the exact command or CI step that failed,
- the relevant part of your `pom.xml` plugin configuration, and
- the full error message, with any secrets removed.
