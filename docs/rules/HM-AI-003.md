# HM-AI-003: AI agent may run any command

**Severity:** WARNING · **Default:** on · **Validator:** `AgentConfigValidator`

The Claude Code settings in the repository (`.claude/settings.json`) allow the agent to run every shell command without asking, or turn on every MCP server defined in the repository (`"enableAllProjectMcpServers": true`) without asking for each one.

## Why it matters

The file applies to everybody who works on the project. If an agent reads a harmful instruction, for example on a website or in an issue, nobody is asked before it runs the command.

## Reported

`.claude/settings.json`:

```json
{
  "permissions": {
    "allow": ["Bash"]
  },
  "enableAllProjectMcpServers": true
}
```

## Not reported

`.claude/settings.json`:

```json
{
  "permissions": {
    "allow": ["Bash(mvn test)", "Bash(git status)"]
  },
  "enableAllProjectMcpServers": false,
  "enabledMcpjsonServers": ["acme"]
}
```

## How to fix it

List the commands that the agent needs often. For everything else it asks. Approve each MCP server by name in `enabledMcpjsonServers`, not with `enableAllProjectMcpServers`. Personal settings belong in `.claude/settings.local.json`, which should be in `.gitignore`.

## Accept a finding or turn the rule off

To accept one finding until a date, add a [waiver](../existing-projects.md#waivers) with `"ruleId": "HM-AI-003"`. To turn the rule off, use `-Dhygiene.disabledRules=HM-AI-003` or `<disabledRules>` in the [pom](../configuration.md).
