# HM-LIC-003: Unknown or not allowed license

**Severity:** WARNING · **Default:** off, turn it on with `-Dhygiene.validateLicenses=true` · **Validator:** `LicenseComplianceValidator`

One of these is true for a direct dependency:

- you have set `allowedLicenses`, and its license is not in the list
- its pom has a license name that the plugin doesn't recognize
- its pom is not in the local repository yet, so the license is not known

## Why it matters

A list of allowed licenses is only useful when you notice what is not in it.

## Reported

A project that allows only two licenses, with a dependency under `EPL-2.0`:

```xml
<configuration>
    <validateLicenses>true</validateLicenses>
    <allowedLicenses>
        <license>Apache-2.0</license>
        <license>MIT</license>
    </allowedLicenses>
</configuration>
```

## Not reported

The same configuration, with a dependency under `Apache-2.0` or `MIT`.

## How to fix it

Check the license and add it to `allowedLicenses` or `deniedLicenses`, with the name from the finding. If the message says that the pom is missing, run the check in a later phase, for example `verify`.

## Accept a finding or turn the rule off

To accept one finding until a date, add a [waiver](../existing-projects.md#waivers) with `"ruleId": "HM-LIC-003"`. To turn the rule off, use `-Dhygiene.disabledRules=HM-LIC-003` or `<disabledRules>` in the [pom](../configuration.md).
