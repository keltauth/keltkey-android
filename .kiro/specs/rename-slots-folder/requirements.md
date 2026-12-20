# Requirements: the slot occupier's folder is `tools/test-apps/slots`

Related: [design](design.md) ("M*n*") · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md)

## Introduction

The slot occupier test app has the application id `app.keltkey.testapp.slots` and the label *Slots*, but lives in
`tools/test-apps/slot-occupier`. After this change its folder is `tools/test-apps/slots`, so folder, id and label
match, as they already do for the probe. Nothing else changes.

The decisions are in the [design's decision log](design.md#0-decision-log-authority), which is the authority.

## Requirements

1. The slot occupier's files SHALL be in `tools/test-apps/slots`, with unchanged content.
2. Every file that names the folder SHALL name `tools/test-apps/slots`, except merged specs and recorded results of
   past runs in `TESTS.md`.
3. The scripts, their tests and the builds that use the folder SHALL work as before.
