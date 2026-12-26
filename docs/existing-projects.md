# Adopting it on an existing project

## Baseline mode

Baseline mode reports only findings in code you changed, so an old project doesn't have to be cleaned up first:

```bash
mvn verify -Dhygiene.baseline=true -Dhygiene.baselineBranch=main
```

- Changed means different from the merge base with `baselineBranch`, including uncommitted and untracked files. `origin/<branch>` is used when there is no local branch.
- Secrets, conflict markers, console output and hidden characters are compared by line. An old password in a file you edited is not reported.
- All other findings are compared by file. A finding in a `pom.xml` can come from a line somewhere else, such as a property.
- Findings that don't belong to a file (a missing README, the TODO count) are always reported. So are known vulnerabilities, because they can be published against a `pom.xml` nobody touched.
- If the branch can't be found, all findings are reported, with a warning. GitHub's checkout action fetches one commit by default, so set `fetch-depth: 0`.

## Waivers

A waiver accepts a finding until a date. Put a `hygiene-waivers.json` in the directory you start Maven from:

```json
{
  "$schema": "https://raw.githubusercontent.com/HygieneLabs/hygieneMojo/main/docs/schema/hygiene-waivers.json",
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
| `file` | no | only findings in this file or in the files a pattern matches, path from the directory you start Maven from |
| `match` | no | only findings whose message contains this text |
| `owner`, `ticket` | no | for your team, the plugin doesn't use them |

A `file` without `*` or `?` is the exact path. A pattern matches the whole path: `*` stays in one folder, `**` crosses folders and, as in git, `**/` also matches when there is no folder in between, and `?` matches a single character that is not a slash. So `src/legacy/**` covers `src/legacy/Printer.java` and `src/legacy/old/Printer.java`, while `src/legacy/*` covers only the first. A pattern that covers every file, such as `**`, is refused; use [`disabledRules`](configuration.md) to turn a rule off for the whole project.

After that day the finding is back and says which waiver ended. Waived findings are listed in the log but not in the reports. A mistake in the file stops the build, so a typo can't hide anything.

The line with `$schema` is optional. With it, editors such as VS Code and IntelliJ IDEA suggest the keys and mark mistakes while you type.

To turn a rule off for good, use [`disabledRules`](configuration.md).
