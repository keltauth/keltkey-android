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

## Specs are bound to their feature

Only steering describes the product's entire state. A spec describes one feature at the
time it was written.

- **Never modify an earlier spec.** An earlier spec is one whose feature has been merged.
  A later feature overrides an earlier spec's decision in its **own** spec, by stating the
  override in its decision log.
- This holds even when an earlier spec breaks a rule introduced later (for example a
  review-response section written before the rule below existed): leave it as it is.
- The spec of the feature currently being worked on (not merged yet) is **not** an earlier
  spec. Amend it in place; see *Within a spec, keep only final-state decisions*.

### Device tests of earlier specs are historical records

A merged spec's `device-test.md` records what its checks expected **when that feature
shipped**. A later change can make a check's *Expected* text outdated (for example #23
removed the chevron, so "Open details" in checks 35 and 51 no longer exists). That is not
a defect in the old check, and it is not something to fix.

- **Never rewrite an earlier check's procedure, *Expected* text or failure outcomes** to
  match newer behaviour, not even a single outdated phrase.
- Running an outstanding check later is still allowed: tick its box, fill in its
  **Result** line with the run's date, and update that file's tally of results. Change nothing
  else in it.
- Record what an outdated phrase means now only in **general** files, such as the check list
  in `TESTS.md`. Use the current wording there, plus a short note that
  names the change that made the old wording outdated (for example "*(The chevron was removed
  afterwards, in #23.)*").
- Judge a later run of an old check against the product's **current** behaviour. If the only
  difference is a part a later change removed on purpose, the check still passes.

## Within a spec, keep only final-state decisions

While a feature is in progress, its spec describes only the state that will ship.

- When a decision of the current spec is revised, **replace or delete the old entry**.
  Do not keep it, mark it as superseded, or add a new entry that "overrules" it.
- No decision-log entry cites another entry of the same spec as overruled. The
  *Overrules* column names decisions of **earlier** specs only, or "—".
- Requirements, design sections, `tasks.md` and `device-test.md` follow the same rule:
  remove text, tasks and checks for behaviour that was dropped, and keep every reference
  (also in code comments and docs) pointing at decisions that still exist.

## References to other states of the code or a spec

- A reference to a state on `main` (merged code or a merged spec) is allowed, but avoid
  it where the target state can be described on its own.
- A reference to a code or spec state that exists only within the same pull request (an
  earlier commit or an earlier review round of that pull request) **must not** appear in
  a spec, a code comment, a test or a document. This includes the names of functions,
  files, variables and mechanisms that an earlier commit of the pull request added and a
  later one removed. Describe the target state instead.

## Which changes a spec records

A spec records a change of behaviour only where a merged spec specifies that behaviour;
the new spec's decision log names the merged spec's decision it overrules. Details of
earlier code that no spec fixed are not recorded; the spec describes the new state.

## `design.md` records the outcome, not the history

- **No review-response section.** Do not add "Responses to the design review" or any
  similar record of review rounds. That history lives in `.agents/` and in the PR.
- **Fix a review finding by replacing the wrong text**, not by adding a paragraph that
  explains the change, says the finding was addressed, or argues why something "is not a
  defect". The corrected text should read as if it had always been right.
- Keep only what an implementer needs: the decisions, the design, and the evidence for a
  technical claim where the claim would otherwise be unverifiable.

## Maintainer decisions override the task brief

A task brief is a starting point, not a contract that outlives the maintainer's own
decisions. When the two conflict, the maintainer's decision wins.

- Record decisions in a decision log at the top of `design.md`: for each one, **the
  outcome**, **its strength** (MUST, SHOULD, MAY or MUST NOT, in RFC 2119's sense) and,
  if it changes a decision of an earlier spec, **exactly which one it overrules**, cited by
  id. Nothing more: no verbatim quotes of the maintainer, no provenance notes, no account
  of how the decision was reached.
- The strength follows the maintainer's answer. A proposal the maintainer only confirmed
  ("yes", "OK", "agreed") is a MAY; it becomes a MUST only when the maintainer was asked
  whether it must be so, and a confirmed "should not" is a MUST NOT. What the maintainer
  states with a strength of their own keeps that strength.
- A MAY is never enforced: the implementer may follow it or not, and a reviewer raises no
  finding either way. A MUST or MUST NOT is checked strictly.
- Questions about the spec's scope (what this change includes, what it leaves for later)
  and their answers do not go into the spec, neither as a decision nor as a requirement.
- The log overrules **decisions of earlier specs only**. A maintainer decision that revises
  an earlier decision of the current spec replaces that entry (see *Within a spec, keep
  only final-state decisions*). Suggestions made by an agent or an orchestrator during the
  conversation are not specs: never record them as overruled, and never attribute an
  agent's wording to a maintainer decision.
- A design that deviates from the brief because the maintainer changed the decision is
  **not** a defect.
- Reviewers must not re-litigate a settled decision and must not cite a superseded brief
  against it. A reviewer who disagrees with a settled decision may record one explicitly
  non-blocking observation, and nothing more.
- Reviewers do not ask for provenance or quotes of a decision; the log deliberately
  carries neither.

This rule exists because a reviewer repeatedly raised a superseded brief requirement as a
blocking finding, and a design step then reverted two confirmed maintainer decisions to
satisfy it.
