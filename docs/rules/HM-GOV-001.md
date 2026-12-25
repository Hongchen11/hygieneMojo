# HM-GOV-001: Missing README

**Severity:** WARNING · **Default:** on · **Validator:** `FileExistenceValidator`

There is no README in the root of the project.

## Why it matters

It is the first thing that people look for: what is this, how do I build it, whom do I ask?

## Reported

A project without a README.

## Not reported

`README.md`:

```markdown
# Shop

Build it with `./mvnw verify`.
```

## How to fix it

Add a `README.md`. Three sentences are better than nothing. If yours has another name, set `readmeCandidates`.

## Accept a finding or turn the rule off

To accept one finding until a date, add a [waiver](../existing-projects.md#waivers) with `"ruleId": "HM-GOV-001"`. To turn the rule off, use `-Dhygiene.disabledRules=HM-GOV-001` or `<disabledRules>` in the [pom](../configuration.md).
