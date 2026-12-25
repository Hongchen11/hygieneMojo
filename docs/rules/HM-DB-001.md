# HM-DB-001: Merged migration was changed

**Severity:** ERROR · **Default:** off, turn it on with `-Dhygiene.checkMigrations=true` · **Validator:** `MigrationValidator`

A [Flyway](https://documentation.red-gate.com/flyway) migration that is already on `baselineBranch` (`main`) was edited, renamed or deleted.

## Why it matters

Flyway stores a checksum of each migration it ran. Every database that has the old version refuses to start with the new file.

## Reported

`src/main/resources/db/migration/V1__create_users.sql`, on `main`:

```sql
CREATE TABLE users (id BIGINT PRIMARY KEY);
```

`src/main/resources/db/migration/V1__create_users.sql`, on your branch:

```sql
CREATE TABLE users (id BIGINT PRIMARY KEY, email VARCHAR(255));
```

## Not reported

`src/main/resources/db/migration/V1__create_users.sql`, on `main`:

```sql
CREATE TABLE users (id BIGINT PRIMARY KEY);
```

`src/main/resources/db/migration/V2__add_email.sql`, on your branch:

```sql
ALTER TABLE users ADD COLUMN email VARCHAR(255);
```

## How to fix it

Undo the edit and write a new migration. If the old one has never run anywhere, add a [waiver](../existing-projects.md#waivers).

## Good to know

It needs the history. GitHub's checkout action fetches one commit by default, so set `fetch-depth: 0`. Without the branch to compare with, you get an INFO.

## Accept a finding or turn the rule off

To accept one finding until a date, add a [waiver](../existing-projects.md#waivers) with `"ruleId": "HM-DB-001"`. To turn the rule off, use `-Dhygiene.disabledRules=HM-DB-001` or `<disabledRules>` in the [pom](../configuration.md).
