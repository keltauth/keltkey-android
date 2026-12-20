# Requirements: Kotlin stays below 2.5 until CodeQL supports it

Related: [design](design.md) ("M*n*", "T*n*") · [spec conventions](../../steering/keltkey-specs.md)

## Introduction

The CodeQL bundle of the codeql-action commit pinned in `codeql.yml` (CLI 2.27.6) refuses Kotlin 2.5.0 ("CodeQL
currently supports versions below 2.4.30"), so *Analyze (java-kotlin)* fails on Dependabot's Kotlin 2.5.0 update (#65,
#69). Kotlin is held below 2.5.0 until CodeQL supports it, and the maintainer is told when that is the case.

## Requirements

1. Dependabot SHALL NOT propose Kotlin 2.5.0 or later while the hold is in `.github/dependabot.yml` (M1).
2. Once a week, and on a manual run, THE workflow `codeql-kotlin-hold.yml` SHALL check whether the CodeQL bundle of
   the codeql-action commit pinned in `codeql.yml` supports the held version, and WHEN it does, SHALL open one issue
   that says how to lift the hold (M2). The issue SHOULD say to remove the Dependabot rule and the workflow (M2).
   Pinned means pinned in the run's checked-out `codeql.yml`; THE workflow SHALL NOT open the issue for a
   codeql-action that is not pinned there (M3).
3. THE workflow SHALL open no second issue while one with the same title is open, and SHALL do nothing without a
   hold.
4. WHEN an input is missing or malformed or a GitHub call fails, THE run SHALL fail with an error that names it.
