# HM-DB-003: Migration with a lower version

**Severity:** WARNING · **Default:** off, turn it on with `-Dhygiene.checkMigrations=true` · **Validator:** `MigrationValidator`

A new migration has a lower version than one that is already on `baselineBranch` (`main`).

## Why it matters

A database that has run the higher version ignores the new one, unless `outOfOrder` is set in Flyway. A new database runs both. So the two are different afterwards.

## Reported

`src/main/resources/db/migration/V1__create_users.sql`, on `main`:

```sql
CREATE TABLE users (id BIGINT PRIMARY KEY);
```

`src/main/resources/db/migration/V3__add_email.sql`, on `main`:

```sql
ALTER TABLE users ADD COLUMN email VARCHAR(255);
```

`src/main/resources/db/migration/V2__add_phone.sql`, on your branch:

```sql
ALTER TABLE users ADD COLUMN phone VARCHAR(20);
```

## Not reported

`src/main/resources/db/migration/V1__create_users.sql`, on `main`:

```sql
CREATE TABLE users (id BIGINT PRIMARY KEY);
```

`src/main/resources/db/migration/V3__add_email.sql`, on `main`:

```sql
ALTER TABLE users ADD COLUMN email VARCHAR(255);
```

`src/main/resources/db/migration/V4__add_phone.sql`, on your branch:

```sql
ALTER TABLE users ADD COLUMN phone VARCHAR(20);
```

## How to fix it

Give your migration the next free version. If you use `outOfOrder`, turn the rule off.

## Accept a finding or turn the rule off

To accept one finding until a date, add a [waiver](../existing-projects.md#waivers) with `"ruleId": "HM-DB-003"`. To turn the rule off, use `-Dhygiene.disabledRules=HM-DB-003` or `<disabledRules>` in the [pom](../configuration.md).
