# How accurate the rules are

A tool that cries wolf gets turned off. So we ran HygieneMojo on seven well-known projects, compared every finding with the code around it, and publish the result, also where it doesn't look good.

## The result

The code of December 2026, shortly after 0.8.0, with `checkSystemOut` and `checkTodos` turned on:

<!-- table -->

| | Findings | Right | Harmless | Wrong |
|---|---:|---:|---:|---:|
| [`HM-BLD-001`](rules/HM-BLD-001.md) | 2 | 0 | 0 | 2 |
| [`HM-GOV-003`](rules/HM-GOV-003.md) | 34 | 22 | 12 | 0 |
| [`HM-SEC-001`](rules/HM-SEC-001.md) | 15 | 6 | 9 | 0 |
| [`HM-SEC-002`](rules/HM-SEC-002.md) | 40 | 0 | 0 | 40 |
| [`HM-SRC-002`](rules/HM-SRC-002.md) (opt-in) | 139 | 11 | 114 | 14 |
| [`HM-SRC-003`](rules/HM-SRC-003.md) (opt-in) | 6 | 5 | 0 | 1 |
| [`HM-SRC-004`](rules/HM-SRC-004.md) | 7 | 5 | 2 | 0 |
| **All** | 243 | 49 | 137 | 57 |
| **On by default** | 98 | 33 | 23 | 42 |
| **Errors, which fail a build** | 17 | 6 | 11 | 0 |

<!-- end -->

- **Right:** the problem is there, and it makes sense to fix it.
- **Harmless:** what the finding says is true, but there is no need to act. Most of these are `System.out` in example programs, and passwords of demo databases.
- **Wrong:** the rule reported something that it isn't meant for.

What we take from it:

- **No finding that fails a build was wrong.** But 11 of the 17 errors were harmless, which is a lot. A [waiver](existing-projects.md#waivers) accepts them.
- **[HM-SEC-002](rules/HM-SEC-002.md) was always wrong here.** It looks for random values, and in these projects it only found long paths, web addresses, test data and a number. That is why it only warns. It is the first rule that has to get better.
- **Test code in a folder with another name than `src/test`** is treated like main code. That is the reason for 24 of the 57 wrong findings, all of them in Guava.

## What it doesn't say

- These projects are well maintained. In yours, the numbers can be different.
- It only counts what was reported, not what was missed.
- Rules that found nothing in these projects are not in the table.
- The verdicts are judgements. If you see one of them differently, please [open an issue](https://github.com/HygieneLabs/hygieneMojo/issues/new/choose).

## Check it yourself

[accuracy.csv](accuracy.csv) has every finding with its file, line, verdict and reason. The projects and their exact commits are in [real-projects.txt](https://github.com/HygieneLabs/hygieneMojo/blob/main/.github/real-projects.txt). To run the plugin on them again:

```bash
.github/scripts/collect-findings.sh download /tmp/projects
.github/scripts/collect-findings.sh run /tmp/projects . /tmp/findings
```

After a change in the list, `python3 .github/scripts/accuracy.py` updates the table.
