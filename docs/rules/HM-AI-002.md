# HM-AI-002: Credential in an MCP configuration

**Severity:** ERROR · **Default:** on · **Validator:** `AgentConfigValidator`

A server in an MCP configuration gets a password, a token or a key as plain text, in `env`, `headers` or `args`. When the line also matches a known pattern of a secret, you see [HM-SEC-001](HM-SEC-001.md) instead, so that it isn't reported twice.

## Why it matters

These files are meant to be shared, so they are committed. Everybody who can read the repository can use the credential, also after the line is deleted, because it stays in the Git history.

## Reported

`.mcp.json`:

```json
{
  "mcpServers": {
    "docs": {
      "command": "docs-mcp",
      "args": ["--api-key", "hunter2hunter2"]
    }
  }
}
```

### In headers

`.mcp.json`:

```json
{
  "mcpServers": {
    "docs": {
      "type": "http",
      "url": "https://docs.example.com/mcp",
      "headers": {
        "Authorization": "Bearer hunter2hunter2"
      }
    }
  }
}
```

## Not reported

`.mcp.json`:

```json
{
  "mcpServers": {
    "docs": {
      "command": "docs-mcp",
      "args": ["--api-key", "${DOCS_API_KEY}"]
    }
  }
}
```

### In headers

`.mcp.json`:

```json
{
  "mcpServers": {
    "docs": {
      "type": "http",
      "url": "https://docs.example.com/mcp",
      "headers": {
        "Authorization": "Bearer ${DOCS_TOKEN}"
      }
    }
  }
}
```

## How to fix it

1. Replace the credential at the service it belongs to. Deleting the line is not enough.
2. Write a variable such as `${DOCS_API_KEY}` into the file. Most tools that read MCP configurations fill it in from the environment.

## Accept a finding or turn the rule off

To accept one finding until a date, add a [waiver](../existing-projects.md#waivers) with `"ruleId": "HM-AI-002"`. To turn the rule off, use `-Dhygiene.disabledRules=HM-AI-002` or `<disabledRules>` in the [pom](../configuration.md).
