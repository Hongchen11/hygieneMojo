# HM-LIC-001: Dependency without a license

**Severity:** WARNING · **Default:** off, turn it on with `-Dhygiene.validateLicenses=true` · **Validator:** `LicenseComplianceValidator`

Neither the pom of a direct dependency nor one of its parents has a `<licenses>` entry. Test dependencies are not checked.

## Why it matters

Without a license, nobody has given you the right to use or distribute the code.

## Reported

The pom of the dependency:

```xml
<project>
    <groupId>com.example</groupId>
    <artifactId>parser</artifactId>
    <version>1.0.0</version>
</project>
```

## Not reported

The pom of the dependency:

```xml
<project>
    <groupId>com.example</groupId>
    <artifactId>parser</artifactId>
    <version>1.0.0</version>
    <licenses>
        <license>
            <name>Apache-2.0</name>
        </license>
    </licenses>
</project>
```

## How to fix it

Look for a license in the source repository of the library. If it has one, ask the author to add it to the pom, and add a [waiver](../existing-projects.md#waivers) until then. If it has none, use another library.

## Accept a finding or turn the rule off

To accept one finding until a date, add a [waiver](../existing-projects.md#waivers) with `"ruleId": "HM-LIC-001"`. To turn the rule off, use `-Dhygiene.disabledRules=HM-LIC-001` or `<disabledRules>` in the [pom](../configuration.md).
