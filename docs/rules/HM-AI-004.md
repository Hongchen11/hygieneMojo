# HM-AI-004: Path of one developer's machine

**Severity:** INFO · **Default:** on · **Validator:** `AgentConfigValidator`

An instruction or configuration file for AI agents, such as `AGENTS.md`, `CLAUDE.md` or `.mcp.json`, contains a path in the home directory of one person. Common sample names such as `/home/user` are fine.

## Why it matters

The path doesn't exist on other machines, so the agent fails there or starts to guess. It also shows the user name of the person who wrote it.

## Reported

`AGENTS.md`:

```markdown
Build the project with `/Users/maria/projects/shop/build.sh`.
```

## Not reported

`AGENTS.md`:

```markdown
Build the project with `./build.sh`.
```

## How to fix it

Use a path relative to the repository. If something really is outside of it, use a variable such as `$HOME`.

## Accept a finding or turn the rule off

To accept one finding until a date, add a [waiver](../existing-projects.md#waivers) with `"ruleId": "HM-AI-004"`. To turn the rule off, use `-Dhygiene.disabledRules=HM-AI-004` or `<disabledRules>` in the [pom](../configuration.md).
