# HM-LIC-002: Denied license

**Severity:** ERROR · **Default:** off, turn it on with `-Dhygiene.validateLicenses=true` · **Validator:** `LicenseComplianceValidator`

A direct dependency is only available under a license from your `deniedLicenses`. When it offers several licenses, one that you don't deny is enough.

## Why it matters

Some licenses have conditions that a company can't or doesn't want to meet. It is much cheaper to find out before the library is used everywhere.

## Reported

`pom.xml` of a project that denies `GPL-3.0-only`, with a dependency under that license:

```xml
<configuration>
    <validateLicenses>true</validateLicenses>
    <deniedLicenses>
        <license>GPL-3.0-only</license>
    </deniedLicenses>
</configuration>
```

## Not reported

The same configuration, with a dependency under `Apache-2.0`, or under `GPL-3.0-only` *or* `MIT`.

## How to fix it

Replace the library, buy another license if the author sells one, or take the license off the list, if whoever is responsible for it agrees.

## Good to know

The plugin compares names. It is not legal advice.

## Accept a finding or turn the rule off

To accept one finding until a date, add a [waiver](../existing-projects.md#waivers) with `"ruleId": "HM-LIC-002"`. To turn the rule off, use `-Dhygiene.disabledRules=HM-LIC-002` or `<disabledRules>` in the [pom](../configuration.md).
