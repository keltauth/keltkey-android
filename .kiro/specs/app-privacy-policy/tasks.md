# Tasks: the app privacy policy inside the app

Related: [requirements](requirements.md) · [design](design.md) · [device test](device-test.md)

Every Gradle command runs with the environment of [`keltkey-build-env.md`](../../steering/keltkey-build-env.md):
`ANDROID_HOME=/projects/sandbox/.android-sdk ANDROID_USER_HOME=/projects/sandbox/.android GRADLE_USER_HOME=/projects/sandbox/.gradle`.
keltweb (`/projects/sandbox/keltweb`) is read only, at commit `cb450d9` (`git -C /projects/sandbox/keltweb show cb450d9:<path>`).
Only the files of design §4 change; the scripts stay under `.agents/` and are never committed.

- [x] 1. **Copy the texts** — write `.agents/tasks/app-privacy-policy/copy-texts.py` (design §2.3, T2, T3) and run it:
  it appends the group of design §2.1, with its comment, at the end of `values/strings.xml` and of the 34 catalog
  folders' `strings.xml`, the 38 copied keys from keltweb `cb450d9`, and `app_privacy_notice_binding_show` ("Show German version").
  Then translate `app_privacy_notice_binding_show` in each of the 34 folders by hand (design §2.5). No other line of a
  `strings.xml` changes. (R6.1–R6.3, R8.2)
- [x] 2. **Catalog** — `i18n/TRANSLATION_KEYS.md` per design §2.6: the new section with 40 rows and its paragraph, the
  contexts copied from keltweb's `i18n/WEBSITE_TEXTS.md` at `cb450d9` and reworded only by the rules there, the three
  Terms rows, the count line (368 translatable keys, 353 `<string>`, 15 `<plurals>`; count the keys from
  `values/strings.xml`, do not add to the old, stale line) and the *Columns* note, and the context updates of `back`, `section_collapsed`,
  `section_expanded`, `section_show`, `section_hide` and `info_licenses_heading`, and the *Reason* cell of
  `copyright_holder`. (R6.4, R6.5)
- [x] 3. **Policy UI** — new `ui/onboarding/PrivacyPolicy.kt` with `PolicyStyle`, `PolicyText`, `PolicySection`,
  `POLICY_SECTIONS`, `POLICY_TEXT_IDS`, `PrivacyPolicyBody`, `PolicyHeading`, `PolicyTextLine`,
  `rememberGermanResources` and `GermanPrivacyScreen` (design §3.2–§3.6, T1, T5–T9). (R2, R3, R4, R5)
- [x] 4. **Legal block and German screen in `InfoScreen`** — the block of design §3.1, the saveable `privacyExpanded` and
  `germanShown`, the `BackHandler` and the early return of §3.5; the KDoc of `InfoScreen` and `InfoSection`. (R1, R4.3, R4.4)
- [x] 5. **Unit tests** — `app/src/test/java/app/keltkey/ui/onboarding/PrivacyPolicyTest.kt` with the three tests of
  design §7. (R2.1, R3.1, R3.2)
- [x] 6. **Gate** — `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` passes, `TranslationCatalogTest`
  included; record the test count and the lint error and warning counts against the base commit `d9bd4c9`. (R9.1)
- [x] 7. **Copy check** — write `.agents/tasks/app-privacy-policy/check-copy.py` (design §5) without reusing code of
  task 1, run it on the APK of task 6 and save its output as `.agents/tasks/app-privacy-policy/check-copy.log`. It must
  end with exit code 0 for 35 folders × 38 values. A failure is fixed in `copy-texts.py` and its output, never by
  changing a text's content. Put the output's summary into the PR description. (R7)
- [x] 8. **Documentation** — `TECHNICAL.md`, `README.md` and `TESTS.md` per design §8: replace the Info
  bullet's sentence about the end of the *KeltKey* tab (do not append), add checks 258–264 as ⬜, and append the note of
  design §8 to check 198. (R9.3)
- [x] 9. **Maintainer review changes** — design M5, M6, M8, M9, T12, T13: section and German screen titled
  `info_privacy_heading` (new in all 35 folders, from keltweb's *privacy policy* term), no notices on the German version,
  *Changes* heading muted, policy body in `bodyMedium`; catalog, spec, device test and docs updated; gate and copy check
  pass.
- [x] 10. **Second maintainer review** — design M4, T8, T14: a divider closes the notice block; the two network items'
  bold leads are split into `app_privacy_network_assetlinks_heading` and `app_privacy_network_icons_heading` (final
  period dropped) in all 35 folders and shown as `titleSmall` subheadings, without numbers or indent; catalog, copy
  check (35 × 40), spec, device test and docs updated; gate passes.
- [x] 11. **Third maintainer review** — design M12: the policy re-sorted (Attestation and Android and Google
  services under *Passkeys*, Camera and pictures under *TOTP codes*, as subheadings); `app_privacy_phone_keys` split
  into five strings, `_chip` moved up; four new subheadings of *Data on your phone* in all 35 folders; strings, catalog
  rows and copy check (35 × 44 plus six app-only strings) updated; gate passes.
- [x] 12. **Fourth maintainer review** — design M13: *The essentials*, the first sentence of *Data on your phone*, the
  passkey and code paragraphs ("KeltKey stores the following data on your phone:", "as for a passkey") reworded and
  translated in all 35 folders; "Last updated" November 20, 2026; catalog (English cells, contexts; the code-origin
  wording moved to `app_privacy_phone_codes`), copy check (35 × 39 copied plus eleven app-only strings); gate passes.
- [x] 13. **Fifth maintainer review** — design M13: the headings *How KeltKey handles passkeys* and *How KeltKey
  handles codes* (German „Umgang mit Passkeys“, „Umgang mit Codes“) in all 35 folders; catalog, copy check (35 × 37
  copied plus thirteen app-only strings), device test updated; gate passes.
- [x] 14. **Sixth maintainer review** — design M13: "outside StrongBox or the TEE" (German „außerhalb von StrongBox
  oder der TEE“) in the passkey and code paragraphs of all 35 folders, each with its language's form of the term;
  catalog contexts; gate passes.
- [x] 15. **Seventh maintainer review** — design M13: the backup paragraph (keys deleted too, nobody can restore them,
  keep another way to sign in) and the two attestation paragraphs (chain only with the setting on, when a passkey is
  created, no default named; "receive"; label not repeated) reworded and translated in all 35 folders; catalog, copy
  check (35 × 34 copied plus sixteen app-only strings); gate passes.
- [x] 16. **Eighth maintainer review** — design T15: the paragraphs show their `<i>` labels in italics
  (`italicOnly`); design M13: the attestation paragraphs say "if attestation is turned on in KeltKey's Settings tab"
  and "turning attestation off" in all 35 folders; catalog, requirements, device test; gate passes.
- [x] 17. **Ninth maintainer review** — design M13: the attestation paragraphs quote the Settings heading
  `attestation_heading` in italics; German „sonst nicht“; "sends nothing" corrected to "does not send it" in Finnish,
  Hungarian, Indonesian, Japanese, Korean, Turkish and Vietnamese, and "none of them" in Arabic; catalog, device test;
  gate passes.
- [x] 18. **Tenth maintainer review** — design T15: the policy quotes labels in each folder's quotation marks instead of
  italics, as the app's other texts do (italics rendering removed); the attestation paragraphs quote the switch's full
  label again and say "the setting"; catalog, copy check (35 × 32 copied plus eighteen app-only strings), requirements,
  device test; gate passes.
- [x] 19. **Eleventh maintainer review** — design M13: the clipboard paragraph says only the one-time code can be
  copied and it does not reveal the secret key; "one-time code" there and in the screenshot sentence, in all 35 folders
  with each folder's word from `settings_totp_explanation`; catalog, copy check (35 × 30 copied plus twenty app-only
  strings), device test; gate passes.
- [x] 20. **Device test** — checks 258–263 pass, 264 (b) and (c) pass (2026-11-20).
- [x] 21. **TalkBack voice on the German screen** — 264 (a) and (d) fail: the German texts are read with the voice of the
  app's language. Experiment (PR #3): the German screen's texts as `TextView`s with a `LocaleSpan`; no change on the
  device, 262 unchanged; closed. Accepted as a known limitation (requirement 5.3, design T7); the Compose marking stays.
