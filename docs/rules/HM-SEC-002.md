# HM-SEC-002: Random looking value

**Severity:** WARNING · **Default:** on · **Validator:** `HardcodedSecretValidator`

A value that looks random, because its characters are mixed more than in a normal word, but that no pattern of [HM-SEC-001](HM-SEC-001.md) knows.

## Why it matters

Many credentials have no known form: keys of internal services, tokens of small providers, signatures of webhooks.

## Reported

`src/main/resources/application.yml`:

```yaml
webhook:
  signature: "Zk3vQ9xLr7TbWm2sHd8YpNc5Jf6GaUe4"
```

## Not reported

`src/main/resources/application.yml`:

```yaml
webhook:
  signature: ${WEBHOOK_SIGNATURE}
```

## How to fix it

If it is a credential, replace it and read the new one from the environment. If it isn't, add a waiver or raise `entropyThreshold` (4.5).

## Good to know

This rule guesses, so it only warns. In [our measurement](../accuracy.md) it reported many values that were no secrets, mostly long paths and test data. If it is too noisy for your project, turn it off with `-Dhygiene.entropyDetection=false`.

## Accept a finding or turn the rule off

To accept one finding until a date, add a [waiver](../existing-projects.md#waivers) with `"ruleId": "HM-SEC-002"`. To turn the rule off, use `-Dhygiene.disabledRules=HM-SEC-002` or `<disabledRules>` in the [pom](../configuration.md).
