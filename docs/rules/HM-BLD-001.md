# HM-BLD-001: Different Java versions

**Severity:** WARNING / INFO · **Default:** on · **Validator:** `JavaVersionConsistencyValidator`

`maven.compiler.source`, `maven.compiler.target`, `maven.compiler.release` and `java.version` in the pom don't agree. When none of them is set, you get an INFO.

## Why it matters

Which one wins depends on the plugin that reads it. The code may be compiled for another Java version than you think, and then fails with `UnsupportedClassVersionError` where it runs.

## Reported

`pom.xml`:

```xml
<properties>
    <maven.compiler.source>17</maven.compiler.source>
    <maven.compiler.target>21</maven.compiler.target>
</properties>
```

## Not reported

`pom.xml`:

```xml
<properties>
    <maven.compiler.release>21</maven.compiler.release>
</properties>
```

## How to fix it

Set only `maven.compiler.release`. With Spring Boot's parent, set only `java.version`.

## Good to know

The rule doesn't see a version that is only in the configuration of the compiler plugin, see [issue 65](https://github.com/HygieneLabs/hygieneMojo/issues/65).

## Accept a finding or turn the rule off

To accept one finding until a date, add a [waiver](../existing-projects.md#waivers) with `"ruleId": "HM-BLD-001"`. To turn the rule off, use `-Dhygiene.disabledRules=HM-BLD-001` or `<disabledRules>` in the [pom](../configuration.md).
