# Tasks: confirm every import of a Google Authenticator export

Related: [requirements](requirements.md) · [design](design.md) · [device test](device-test.md)

Every Gradle command runs with the environment of [`keltkey-build-env.md`](../../steering/keltkey-build-env.md), from the repository root, with `--no-daemon`. Every new or rewritten code comment cites ids and sections that exist in this spec; a comment that cites totp-codes T9 or strongbox-self-test T11 for the export flow is rewritten to cite this spec (design §12). Logs never contain names, secrets, URIs or link texts (R6.2). Stage files by name, one commit per task; never commit `local.properties` or anything under `.agents/`.

- [x] 1. **Spec documents** — `requirements.md`, `design.md`, `device-test.md` and this file. (R7.2)
- [x] 2. **Reasons in `MigrationEntry.Kind`** — `INVALID` replaced by `UNKNOWN_TYPE`, `UNSUPPORTED_ALGORITHM`, `UNSUPPORTED_DIGITS` and `BAD_SECRET` in the parser's check order; `MigrationPayloadTest` names the reasons. (R2.1, R2.2; M2; T9)
- [x] 3. **`ExportCollection`** — the pure collection of an export's parts with the batch rules of §2, which zeroes duplicate parts and replaced collections; `ExportCollectionTest`. (R1.5, R3.1, R3.3, R3.4; M3; T3)
- [x] 4. **`ImportFlow` and `ImportState`** — the pure states and rules of the import screen (§4.1): names, reasons, reminder, prompt request and the id check; `ImportFlowTest`. (R1.2, R1.6, R2.2, R5.2, R6.1, R6.3; M1; T1, T11)
- [x] 5. **Texts added and changed** — the 16 new keys and the two changed texts of §6 in every catalog folder, with their contexts in `i18n/TRANSLATION_KEYS.md`. (R1.3, R1.4, R1.7, R2.2, R3.2, R4.3, R5.1, R7.1)
- [x] 6. **`ImportScreen`** — the import screen of §5.1 for `Confirm`, `Importing` and `Done`. (R1.2, R1.3, R1.6, R5.1, R5.2, R6.1; M1; T1)
- [x] 7. **The export flow** — `TotpImporter.importConfirmed`, the collection in `AddCodeViewModel` (§4.2–§4.5), `severalEnd`, the `Collected` and `Skipped` scan states on the camera and result screens; `ReceivedRulesTest`, `ScannedTextTest` and `TotpImporterApiTest`. (R1.1, R1.4, R1.5, R1.7, R2.1, R3, R4, R5.3, R6.2, R6.3; M1–M5; T3–T8, T10–T12)
- [x] 8. **The import screen wired, and its prompt** — `CodesScreen.IMPORT` in `CodesRoute`, `MainActivity.promptImport` and the KDoc of `UserConfirmed` (§5.2, §5.4, §5.5). (R1.1, R1.4, R1.7–R1.9, R6.3; M1, M4; T1, T2, T10, T11)
- [x] 9. **Texts removed** — `import_skipped_hotp` and `import_skipped_invalid` deleted from every catalog folder and `i18n/TRANSLATION_KEYS.md`. (R7.1)
- [x] 10. **README and ROADMAP** — the *Codes*, flowchart, *Pictures and links* and *TOTP secrets* texts of §12; ROADMAP sub-item 7a. (R7.2)
- [x] 11. **Gate** — `assembleDebug testDebugUnitTest lintDebug` passes with no new lint warning, and the searches of the plan find no leftover of the old export flow. (R8.1, R8.2)
- [x] 12. **Device checks (maintainer)** — checks 245–252 of `device-test.md` with their results, then README *Maintainer-verified checks* and ROADMAP 7a updated. (R8.3, R7.2)
