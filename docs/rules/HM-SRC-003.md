# HM-SRC-003: TODO comments

**Severity:** INFO / WARNING · **Default:** off, turn it on with `-Dhygiene.checkTodos=true` · **Validator:** `TodoCommentValidator`

How many comments contain `TODO`, `FIXME`, `HACK`, `XXX`, `NOSONAR` or `BUG`. Only comments are searched, not code or strings; in Markdown files only HTML comments (`<!-- ... -->`) count, not plain text. It is one finding for the whole project, naming the files and lines that have the most. Above `todoThreshold` (20) it is a WARNING.

## Why it matters

A few of them are normal. When the number only grows, they are problems that nobody has planned to solve.

## Reported

`src/main/java/shop/Order.java`:

```java
package shop;

class Order {
    // TODO: check the amount
    void pay() {
    }
}
```

## Not reported

`src/main/java/shop/Order.java`:

```java
package shop;

class Order {
    // the amount is checked in Cart
    void pay() {
    }
}
```

## How to fix it

Do it, delete the comment, or open an issue for it. Set `todoThreshold` to the number you have today, then it can only become better.

## Accept a finding or turn the rule off

To accept one finding until a date, add a [waiver](../existing-projects.md#waivers) with `"ruleId": "HM-SRC-003"`. To turn the rule off, use `-Dhygiene.disabledRules=HM-SRC-003` or `<disabledRules>` in the [pom](../configuration.md).
