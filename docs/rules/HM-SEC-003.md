# HM-SEC-003: Sensitive file

**Severity:** ERROR · **Default:** on · **Validator:** `SensitiveFileValidator`

A file that usually holds credentials is committed, or it is in the project and `.gitignore` doesn't cover it: `.env` and `.env.*` settings files (templates such as `.env.example` are fine), SSH keys, keystores, `*.pem`, `*.p8`, `*.ppk`, `*.kdbx`, `credentials.json`, `*.tfstate` and similar ones.

## Why it matters

One `git add .` is enough to publish it.

## Reported

`.env`:

```properties
DB_HOST=db.internal
DB_USER=shop
```

## Not reported

`.env`:

```properties
DB_HOST=db.internal
DB_USER=shop
```

`.gitignore`:

```gitignore
.env
```

## How to fix it

Add the file to `.gitignore`. If it is committed already, `.gitignore` has no effect: run `git rm --cached .env`, commit, and replace the credentials in it. Commit a `.env.example` without values, so that others know what they need.

## Good to know

Files below `src/test` are fine, because tests need certificates and keys. `additionalSensitiveFilenames` and `additionalSensitiveExtensions` add your own.

## Accept a finding or turn the rule off

To accept one finding until a date, add a [waiver](../existing-projects.md#waivers) with `"ruleId": "HM-SEC-003"`. To turn the rule off, use `-Dhygiene.disabledRules=HM-SEC-003` or `<disabledRules>` in the [pom](../configuration.md).
