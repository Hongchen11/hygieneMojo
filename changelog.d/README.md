# Changelog entries

Each change that users notice gets a small file here. A release collects them in [CHANGELOG.md](../CHANGELOG.md). This way two pull requests never change the same lines.

Name the file after the issue or the pull request, and add the kind of change: `123.fixed.md`.

| Ending | For |
|--------|-----|
| `.added.md` | new features and rules |
| `.changed.md` | a different behaviour, for example a finding that can now fail a build |
| `.deprecated.md` | something that will be removed later |
| `.removed.md` | something that is gone |
| `.fixed.md` | bug fixes |
| `.security.md` | fixed vulnerabilities |

The file has only the text, without a heading:

```markdown
`FileExistenceValidator` (`HM-GOV-001`) accepts `README.adoc`.
```

If one issue needs several entries of the same kind, add a word to the name, such as `123-json.fixed.md`. Write links as if the text was already in CHANGELOG.md.

`python3 .github/scripts/changelog.py check` shows how the entries will look.
