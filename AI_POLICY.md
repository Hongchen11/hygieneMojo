# AI usage policy

HygieneMojo welcomes contributions made with AI tools, for code, tests, documentation and issues. **You don't have to disclose that you used one.** Every contribution is judged by its quality, not by how it was written.

## What we expect

These points apply to every contribution, with or without AI:

| Principle | What it means |
|-----------|---------------|
| **Ownership** | You are the author. You have read the change and can answer questions about it. |
| **Verification** | You have seen it work. A change in behaviour comes with a test. |
| **Focus** | One change per pull request, without unrelated edits that a tool added. |
| **Accuracy** | A bug report describes something you have seen happen with the plugin. |
| **Confidentiality** | No real passwords, tokens or private code. Use made-up values such as `hunter2hunter2`. |

## Before you open a pull request

```mermaid
flowchart TD
    A["Pick an issue or bring an idea"] --> B["Make the change, with or without AI"]
    B --> C{"Can you explain what it does?"}
    C -->|"not yet"| D["Read it again, or ask in the issue"]
    D --> C
    C -->|"yes"| E{"Have you seen it work?"}
    E -->|"not yet"| F["Try it or add a test"]
    F --> E
    E -->|"yes"| G["Open the pull request"]
```

## After you open it

```mermaid
flowchart TD
    A["Pull request opened"] --> B["CI runs the checks"]
    B --> C{"All checks green?"}
    C -->|"no"| D["Push a fix, or ask for help"]
    D --> B
    C -->|"yes"| E["A maintainer reviews it"]
    E --> F{"Changes needed?"}
    F -->|"yes"| D
    F -->|"no"| G["Merged"]
```

The review is the same for every pull request. [CONTRIBUTING.md](CONTRIBUTING.md) lists the checks and how to run them on your machine.

## What we may close

- Pull requests and issues from automated accounts that nobody looks after
- Reports of problems that can't be reproduced

You are welcome to update a closed contribution and ask us to reopen it.

## Security

Please report security problems privately, as described in [SECURITY.md](SECURITY.md).

## Questions

If you are new to open source or not sure about something, open the pull request anyway and ask there. We are happy to help.
