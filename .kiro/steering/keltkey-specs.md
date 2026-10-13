---
inclusion: auto
name: keltkey-specs
description: Spec folder conventions for KeltKey, and how maintainer decisions relate to a task brief. Use when creating or updating anything under .kiro/specs/, or when reviewing a design or implementation against a brief.
---

# Spec and decision conventions

## What a spec folder contains

Only these files are committed per spec under `.kiro/specs/<name>/`:

- `requirements.md`
- `design.md`
- `tasks.md`
- `device-test.md` — when the goal needs verification on a physical device

Agent working artifacts are **not** persisted in the repo. That includes design reviews,
code reviews, review verdict JSON, plans, verification notes and validation reports.
They belong in `.agents/`, which is gitignored.

Review files committed under some earlier specs were a misunderstanding and have been
removed. Do not reintroduce them, and do not copy a review into a spec folder to "match
convention" — the convention is the four files above.

## Maintainer decisions override the task brief

A task brief is a starting point, not a contract that outlives the maintainer's own
decisions. When the two conflict, the maintainer's decision wins.

- Record decisions in a decision log at the top of `design.md`: the decision, its
  provenance, the maintainer's verbatim words where available, and exactly which earlier
  instruction it supersedes.
- A design that deviates from the brief because the maintainer changed the decision is
  **not** a defect.
- Reviewers must not re-litigate a settled decision and must not cite a superseded brief
  against it. A reviewer who disagrees with a settled decision may record one explicitly
  non-blocking observation, and nothing more.

This rule exists because a reviewer repeatedly raised a superseded brief requirement as a
blocking finding, and a design step then reverted two confirmed maintainer decisions to
satisfy it.
