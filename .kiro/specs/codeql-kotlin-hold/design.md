# KeltKey — Design: Kotlin stays below 2.5 until CodeQL supports it

Related: [requirements](requirements.md) ("R*n*") · [spec conventions](../../steering/keltkey-specs.md) · [codeql-advanced design](../codeql-advanced/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M3**, its technical decisions **T1–T4**.

## 0. Decision log (authority)

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MAY | **The Kotlin hold:** the gradle entry of `.github/dependabot.yml` ignores `org.jetbrains.kotlin.plugin.compose` `>= 2.5.0`. The plugin's version is the catalog's `kotlin`, so Kotlin stays at 2.4.x. | — |
| M2 | MAY | **A scheduled workflow opens an issue** when the hold can be lifted. The issue SHOULD also say to remove the workflow. | — |
| M3 | MUST NOT | **The issue is not opened for a codeql-action that is not pinned** in `codeql.yml` of the checked-out commit. | — |

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **"Supported" means: by the codeql-action commit pinned at run time.** The check takes the one codeql-action commit pinned in `codeql.yml` of the checked-out commit, the default branch's tip on a scheduled run (more than one fails), its `src/defaults.json` `cliVersion`, and `java/kotlin-extractor/versions.bzl` of `github/codeql` at `codeql-cli/v‹cliVersion›`. The hold can be lifted WHEN a listed version, without its `-…` tag, is the hold's version or later. A Dependabot update of the pin counts from the next run on; a newer, not yet pinned codeql-action does not (M3). | — | `check-hold.py` |
| T2 | **The hold is read from `dependabot.yml`**, from the two lines `- dependency-name: org.jetbrains.kotlin.plugin.compose` and `versions: [">= X.Y.Z"]`; there is no second copy of the version. Without them the check logs a notice and passes. | — | `check-hold.py` |
| T3 | **The workflow:** `.github/workflows/codeql-kotlin-hold.yml`, Mondays 05:41 UTC and `workflow_dispatch`, one job with `contents: read` and `issues: write`, a sparse checkout of the three files it reads, then `python3 .github/workflows/codeql-kotlin-hold/check-hold.py` with `GH_TOKEN`. The issue's title is `CodeQL supports Kotlin ‹X.Y.Z›: lift the Dependabot hold`; an open issue (not a pull request) with that title means no new one. The run logs a notice while the hold stays and a warning when it can be lifted. | — | workflow |
| T4 | **The test** `check-hold-test.py` (stub `gh api`, temporary files, plus the real `dependabot.yml` and `codeql.yml`) runs in the job `codeql-kotlin-hold` of `tests.yml` WHEN `.github/workflows/codeql-kotlin-hold/`, `.github/dependabot.yml` or `.github/workflows/codeql.yml` changed. | — | `tests.yml`, `tests/changes.sh` |

## 1. Lifting the hold

In one pull request, remove the rule (and the `ignore:` key) from `.github/dependabot.yml`, and remove
`codeql-kotlin-hold.yml`, its folder, its job in `tests.yml` and its block in `tests/changes.sh` (M2). Close the issue
after Dependabot's Kotlin pull request is merged through its deps-verify pull request.

## 2. Verification

- `check-hold-test.py` passes locally and in `tests.yml`.
- A manual run of `codeql-kotlin-hold.yml` on `main` logs "CodeQL CLI 2.27.6 (codeql-action 819595899d1c) supports
  Kotlin up to 2.4.20; the hold of Kotlin 2.5.0 and later stays." and opens no issue.
- Dependabot's next gradle group pull request has no Kotlin update.
