# HM-VLN-002: Vulnerability database not available

**Severity:** INFO · **Default:** off, turn it on with `-Dhygiene.checkVulnerabilities=true` · **Validator:** `VulnerabilityCheckValidator`

The check for vulnerabilities is on, but OSV.dev could not be asked: Maven is offline, a proxy blocks the request, or it took longer than `osvTimeoutSeconds` (30).

## Why it matters

Without this message, a build without an answer would look like a build without vulnerabilities.

## Reported

```text
Dependencies were not checked for known vulnerabilities: OSV could not be queried (Maven is running offline).
```

## Not reported

The database answered, so there is nothing to report.

## How to fix it

Allow the build to reach `https://api.osv.dev`, or set `osvApiUrl` to a mirror in your network. The build doesn't fail, because a problem of the network is not a problem of your code.

## Accept a finding or turn the rule off

To accept one finding until a date, add a [waiver](../existing-projects.md#waivers) with `"ruleId": "HM-VLN-002"`. To turn the rule off, use `-Dhygiene.disabledRules=HM-VLN-002` or `<disabledRules>` in the [pom](../configuration.md).
