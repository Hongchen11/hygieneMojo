# AI usage policy

HygieneMojo welcomes contributions made with AI tools, for code, tests, documentation and issues. **You don't have to disclose that you used one.** Every contribution is judged by its quality, not by how it was written.

## What we expect

These points apply to every contribution, with or without AI:

| Principle | What it means |
|-----------|---------------|
| **Ownership** | You are the author. You have read the change and can answer questions about it. If nobody has read the change yet, open the pull request as a draft. |
| **Verification** | You have seen it work. A change in behaviour comes with a test. |
| **Focus** | One change per pull request, without unrelated edits that a tool added. |
| **Accuracy** | A bug report describes something you have seen happen with the plugin. |
| **Confidentiality** | No real passwords, tokens or private code. Use made-up values such as `hunter2hunter2`. |
| **No advertising** | Commit messages and pull requests say what changed and why. Leave out lines that promote a tool, such as "Made by X" or "Generated with X". We merge a pull request only when they are gone. |

[AGENTS.md](AGENTS.md) has the commands and conventions of this repository for AI tools. Most of them read it by themselves.

## Before you open a pull request

![Pick an issue, make the change with or without AI, and open the pull request once you can explain what it does and have seen it work](docs/images/before-a-pull-request.svg)

## After you open it

![After you open a pull request, CI runs the checks and a maintainer reviews it. If a check fails or the review asks for changes, push a fix or ask for help. Then it is merged](docs/images/after-you-open-it.svg)

The review is the same for every pull request. [CONTRIBUTING.md](CONTRIBUTING.md) lists the checks and how to run them on your machine.

## What we may close or hide

- Pull requests and issues from automated accounts that nobody looks after
- Comments that a tool posts on many issues in a row, see [Keep it fair](CONTRIBUTING.md#keep-it-fair)
- Reports of problems that can't be reproduced

You are welcome to update a closed contribution and ask us to reopen it.

## Security

Please report security problems privately, as described in [SECURITY.md](SECURITY.md).

## Questions

If you are new to open source or not sure about something, open the pull request anyway and ask there. We are happy to help.
