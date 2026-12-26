# HM-AI-001: MCP server without a fixed version

**Severity:** WARNING · **Default:** on · **Validator:** `AgentConfigValidator`

An MCP configuration such as `.mcp.json` starts a server from a package registry or as a container, and doesn't say which version. The rule knows `npx`, `uvx`, `pipx`, `bunx`, `pnpm dlx`, `yarn dlx`, `docker run` and `podman run`.

## Why it matters

`npx -y some-mcp` downloads the newest version at every start. Whoever publishes that package can run new code on every developer's machine, with the rights of the developer, and no commit in your repository shows it.

## Reported

`.mcp.json`:

```json
{
  "mcpServers": {
    "docs": {
      "command": "npx",
      "args": ["-y", "@example/docs-mcp"]
    }
  }
}
```

### With a Docker image

`.mcp.json`:

```json
{
  "mcpServers": {
    "docs": {
      "command": "docker",
      "args": ["run", "-i", "--rm", "example/docs-mcp"]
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
      "command": "npx",
      "args": ["-y", "@example/docs-mcp@1.2.3"]
    }
  }
}
```

### With a Docker image

`.mcp.json`:

```json
{
  "mcpServers": {
    "docs": {
      "command": "docker",
      "args": ["run", "-i", "--rm", "example/docs-mcp:1.2.3"]
    }
  }
}
```

## How to fix it

Add an exact version after the package name. For a container, use a tag that doesn't change, or better a digest (`image@sha256:...`). Update the version in a commit, like any other dependency.

## Accept a finding or turn the rule off

To accept one finding until a date, add a [waiver](../existing-projects.md#waivers) with `"ruleId": "HM-AI-001"`. To turn the rule off, use `-Dhygiene.disabledRules=HM-AI-001` or `<disabledRules>` in the [pom](../configuration.md).
