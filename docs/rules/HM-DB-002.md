# HM-DB-002: Two migrations with the same version

**Severity:** ERROR · **Default:** off, turn it on with `-Dhygiene.checkMigrations=true` · **Validator:** `MigrationValidator`

Two migrations below the same `db/migration` have the same version, or yours has the version of one that was merged to `baselineBranch` (`main`) in the meantime.

## Why it matters

Flyway refuses to start. Git reports no conflict, because the files have different names, so both pull requests look fine until they are merged.

## Reported

`src/main/resources/db/migration/V2__add_email.sql`:

```sql
ALTER TABLE users ADD COLUMN email VARCHAR(255);
```

`src/main/resources/db/migration/V2__add_phone.sql`:

```sql
ALTER TABLE users ADD COLUMN phone VARCHAR(20);
```

## Not reported

`src/main/resources/db/migration/V2__add_email.sql`:

```sql
ALTER TABLE users ADD COLUMN email VARCHAR(255);
```

`src/main/resources/db/migration/V3__add_phone.sql`:

```sql
ALTER TABLE users ADD COLUMN phone VARCHAR(20);
```

## How to fix it

Give the one that isn't merged yet the next free version. Versions with a date and a time, such as `V20260131_1430__add_phone.sql`, rarely collide.

## Good to know

`V1.0` and `V1` are the same version for Flyway, and for this rule. Flyway reads the subfolders too, so `2024/V1__a.sql` and `2025/V1__b.sql` are reported.

These folders may have the same versions:

- folders with the name of a database, such as `db/migration/h2` and `db/migration/postgresql`
- folders that already share a version on `baselineBranch`, such as `master` and `tenant`. Flyway wouldn't start if it read them together
- the `db/migration` of another module

If `baselineBranch` can't be read, each folder is compared on its own.

## Accept a finding or turn the rule off

To accept one finding until a date, add a [waiver](../existing-projects.md#waivers) with `"ruleId": "HM-DB-002"`. To turn the rule off, use `-Dhygiene.disabledRules=HM-DB-002` or `<disabledRules>` in the [pom](../configuration.md).
