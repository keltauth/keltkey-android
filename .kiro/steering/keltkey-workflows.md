---
inclusion: auto
name: keltkey-workflows
description: Where the scripts and tests of KeltKey's GitHub Actions workflows live and where the tests run. Use when adding, moving or changing a script or a test that a workflow in .github/workflows/ runs.
---

# Workflow scripts

- A script that exactly one workflow uses lives in `.github/workflows/‹workflow name›/`, the workflow's file name
  without `.yml`, for example `.github/workflows/build-apk/check-config.sh`. GitHub starts workflows only from the
  files directly in `.github/workflows/`, so these folders never start one.
- A local script that CI also runs stays in `docs/scripts/`.
- A test of a workflow script sits next to the script and runs in its own job of `.github/workflows/tests.yml`: a block
  in `.github/workflows/tests/changes.sh`, its output in the job `changes`, and the job's id in the `needs` of the job
  `tests`.
