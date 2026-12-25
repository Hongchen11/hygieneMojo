# HM-GOV-005: Empty or broken SBOM

**Severity:** WARNING · **Default:** off, turn it on with `-Dhygiene.validateSbom=true` · **Validator:** `SbomExistenceValidator`

There is an SBOM, but it lists no components, or it can't be read.

## Why it matters

An empty list looks like software without dependencies. Whoever relies on it gets a wrong answer.

## Reported

`target/bom.json`:

```json
{
  "bomFormat": "CycloneDX",
  "specVersion": "1.6",
  "components": []
}
```

## Not reported

`target/bom.json`:

```json
{
  "bomFormat": "CycloneDX",
  "specVersion": "1.6",
  "components": [
    { "type": "library", "group": "org.slf4j", "name": "slf4j-api", "version": "2.0.16" }
  ]
}
```

## How to fix it

Check the settings of the tool that writes it. The CycloneDX plugin leaves out dependencies in the scope `provided` when `includeProvidedScope` is `false`, for example. In a parent pom without dependencies, create the SBOM for the whole build with the goal `makeAggregateBom`.

## Accept a finding or turn the rule off

To accept one finding until a date, add a [waiver](../existing-projects.md#waivers) with `"ruleId": "HM-GOV-005"`. To turn the rule off, use `-Dhygiene.disabledRules=HM-GOV-005` or `<disabledRules>` in the [pom](../configuration.md).
