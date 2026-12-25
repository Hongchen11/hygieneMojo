# HM-GOV-002: Missing LICENSE

**Severity:** WARNING · **Default:** on · **Validator:** `FileExistenceValidator`

There is no LICENSE file in the root of the project.

## Why it matters

Code without a license may not be used by others, also when it is public.

## Reported

A project without a LICENSE file.

## Not reported

`LICENSE`:

```text
MIT License

Copyright (c) 2026 Example
```

## How to fix it

Add the text of the license. [choosealicense.com](https://choosealicense.com) helps to pick one. In a company, turn the rule off, or write into the file that the code is not public.

## Accept a finding or turn the rule off

To accept one finding until a date, add a [waiver](../existing-projects.md#waivers) with `"ruleId": "HM-GOV-002"`. To turn the rule off, use `-Dhygiene.disabledRules=HM-GOV-002` or `<disabledRules>` in the [pom](../configuration.md).
