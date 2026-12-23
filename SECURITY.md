# Security policy

## Supported versions

Only the [latest release](https://github.com/abhinandanjoshii/hygieneMojo/releases/latest) gets security fixes.

## Reporting a vulnerability

Please **do not open a public issue**. Report the problem through [GitHub's private vulnerability reporting](https://github.com/abhinandanjoshii/hygieneMojo/security/advisories/new) (**Security → Report a vulnerability**) and include:

- the plugin version;
- what an attacker could do;
- the steps or a small project that shows the problem.

## What counts

Examples of security problems in HygieneMojo:

- a secret value that ends up in the log or in a report;
- a scanned repository that makes the plugin run code or write outside `target/`.

A credential the plugin misses, or reports by mistake, is a normal bug. [Open an issue](https://github.com/abhinandanjoshii/hygieneMojo/issues/new/choose) for it, without the real credential.
