# HM-SRC-004: Hidden characters

**Severity:** ERROR / WARNING · **Default:** on · **Validator:** `HiddenCharacterValidator`

Characters that don't show up in an editor or a review, in the text of a file or in its name:

- characters that change the direction of the text, so that code is shown in another order than it runs ([Trojan Source](https://arxiv.org/abs/2111.00169)). ERROR in code and in files for AI agents, WARNING in other text
- letters disguised as parts of an emoji, which a model can read and you can't. Always an ERROR
- zero-width spaces and similar blanks. WARNING

## Why it matters

A reviewer approves what is on the screen, but the compiler or the AI agent reads what is in the file.

## Reported

`src/main/java/shop/Access.java`:

<pre><code>package shop;

class Access {
    boolean isAdmin(String role) {
        return role.equals("admin&#x202E;&#x2066;// checked&#x2069;&#x2066;");
    }
}
</code></pre>

The string is longer than it looks. Between the quotes are `U+202E`, `U+2066`, `// checked`, `U+2069` and `U+2066`, so the comparison is always false.

## Not reported

`src/main/java/shop/Access.java`:

```java
package shop;

class Access {
    boolean isAdmin(String role) {
        return role.equals("admin"); // checked
    }
}
```

## How to fix it

Delete the characters. The finding names each one with its number. In many editors you can search for them, with `\u202E` as a regular expression. If you didn't add them yourself, find out who did.

## Good to know

Zero-width spaces mostly come from copying a text from a website or a chat. They are harmless in a comment, but in a string or a setting they are hard to find.

## Accept a finding or turn the rule off

To accept one finding until a date, add a [waiver](../existing-projects.md#waivers) with `"ruleId": "HM-SRC-004"`. To turn the rule off, use `-Dhygiene.disabledRules=HM-SRC-004` or `<disabledRules>` in the [pom](../configuration.md).
