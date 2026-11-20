# The app privacy policy inside the app: real-device checklist

Manual checks of the Legal block, the privacy policy section and the German screen ([design](design.md)).

**Result:** checks 258–263 pass (run 2026-11-20 on the maintainer's phone, system language German). Check 264: (b) and (c)
pass; (a) and (d) are a known limitation, see there.

**Prerequisites.** The debug build `app.keltkey.dev` of this branch, past the Welcome page and setup. `adb`. Set the
app language with `adb shell cmd locale set-app-locales app.keltkey.dev --locales <tag>` (or *Settings › Apps ›
KeltKey Beta › Language*); `--locales en-US` restores English. TalkBack with Google's speech engine and its German
voice installed (*Settings › Accessibility › Text-to-speech output › Speech Services by Google › Install voice data ›
Deutsch*). Open the Info page with (i) on any main tab; it opens on the *KeltKey* tab.

## Checks

- [x] **258. The Legal block and its order** — app language `en-US`, TalkBack off.
  - (a) Scroll the *KeltKey* tab to its end. Below the *Codes* heading and its text stand, in this order: the heading
    "Legal" in the style of "Passkeys" and "Codes"; the line "© 2026 Joachim Keltsch · MIT License"; a collapsed
    section "Privacy policy" with a down chevron; the collapsed section "Open-source licenses". Nothing
    follows.
  - (b) TalkBack on: "Legal" is read as a heading; the section header is read as "Privacy policy, heading,
    collapsed" with "double-tap to show"; after a double-tap "expanded" and "double-tap to hide".
  - (c) Expand both sections, switch to the *Passkeys* tab and back: both are still expanded and the scroll position is
    unchanged. Rotate the phone: still expanded. Leave the Info page with back and open it again with (i): both
    collapsed.
  **Result:** ✅ 2026-11-20 — as expected.

- [x] **259. The expanded policy in English** — app language `en-US`, then airplane mode on.
  - (a) Expand "Privacy policy". It reads, in this order: "Only the German version of this privacy policy is
    legally binding." as one paragraph (one TalkBack element) with no underlined words; an outlined button "Show German version"; "This
    page was created automatically using AI."; a thin horizontal line; "This policy describes the Android app KeltKey."; then the headings
    "Developer", "The essentials", "Data on your phone", "Network connections", "How KeltKey handles passkeys", "How KeltKey handles
    codes", "System log",
    "Changes", each smaller than the section's title, each followed by its paragraphs and subheadings: under "Data on
    your phone" the subheadings "Passkey data", "Code data", "Settings and other app data", "Backup and deletion";
    under "How KeltKey handles passkeys" (after its two paragraphs) "Attestation" and "Android and Google services"; under "How KeltKey handles codes"
    (after its three paragraphs) "Camera and pictures". Every subheading is smaller than the headings; the heading "Changes" and the last line "Last updated: November 20, 2026"
    are in a muted colour. The paragraphs have the text size of the lines in "Open-source licenses".
  - (b) Under "Network connections", after its first paragraph, the subheadings "Checking an app" and "Site icons"
    (no period, no number, smaller than "Network connections", in the style of "MIT License · KeltKey" in the licenses),
    each on its own line and followed by its paragraph; no paragraph is indented; with TalkBack, swiping by headings
    stops at both; "https://<site>/.well-known/assetlinks.json" appears as plain text.
  - (c) No text is bold, italic or underlined; "Clear storage", "Delete now", "Download the icon" and "Send attestation
    when a site asks for it" are in quotation marks, as in the app's other texts. Tapping "{contact}" under "Developer" and "Google's privacy
    policy" under "Android and Google services" does nothing: no mail app, no browser.
  - (d) "Data on your phone": the paragraphs "KeltKey stores your passkeys and TOTP codes only on your phone." and "The keys
    themselves …", then "For a passkey, KeltKey stores the following data on your phone, outside StrongBox or the TEE: …" under
    "Passkey data", "For a TOTP code, KeltKey stores the following data on your phone, outside StrongBox or the TEE: … and the same three dates as for a passkey." under "Code data", "KeltKey also
    stores …" under "Settings and other app data", and the backup and trash paragraphs under "Backup and deletion"; the backup paragraph ends "… deletes all of it,
    and with it the keys in StrongBox or the TEE. Nobody can restore them, not even the developer. So make sure you can
    sign in to every account you use with KeltKey in another way.". Under "How KeltKey handles codes", the second paragraph starts "Only the
    one-time code KeltKey shows can be copied. It is valid for a short time only and does not reveal the secret key.",
    and the third reads "Screenshots are blocked while a one-time code is shown.". Under "Attestation", the first paragraph reads "If "Send attestation
    when a site asks for it" is on in KeltKey's Settings tab, KeltKey sends a certificate chain from Android when the
    passkey is created; otherwise it sends none." and the second ends "Turning the setting off stops this for new passkeys."
  - (e) Turn airplane mode on, leave the Info page and open it again: the section expands and shows the same text.
  **Result:** ✅ 2026-11-20 — as expected.

- [x] **260. German (Germany): no notices** — app language `de-DE`.
  - (a) The *KeltKey* tab ends with the heading "Rechtliches", the copyright line, the section "Datenschutzerklärung" and "Open-Source-Lizenzen".
  - (b) Expanded, the section starts with "Diese Datenschutzerklärung beschreibt die Android-App KeltKey.". There is
    no binding notice, no button, no line about AI and no thin line. Under "TOTP-Codes" the first paragraph starts "Außer in StrongBox …" (with ß).
  - (c) Repeat with `de-AT`: the same as (b) (the folder `values-de-rDE`).
  **Result:** ✅ 2026-11-20 — as expected.

- [x] **261. German (Switzerland) and another locale: button and both notices** — app languages `de-CH`, then `fr-FR`.
  - (a) `de-CH`: the expanded section shows "Rechtsverbindlich ist nur die deutsche Fassung (Deutschland) dieser
    Datenschutzerklärung.", then a button (the folder's translation of "Show German version"), then "Diese Seite wurde
    automatisch mit KI erstellt.". Under "TOTP-Codes" the first paragraph starts "Ausser in StrongBox …" (ss, not ß), which
    tells it apart from `de-DE` in check 260.
  - (b) `fr-FR`: the section is titled "Politique de confidentialité" (the folder's
    `info_privacy_heading`) and shows "Seule la version allemande de cette politique de confidentialité est juridiquement
    contraignante.", the button, then "Cette page a été créée automatiquement à l’aide de l’IA.".
  **Result:** ✅ 2026-11-20 — as expected.

- [x] **262. The German screen and back with state kept** — app language `en-US`.
  - (a) On the *KeltKey* tab, expand "Open-source licenses" and "Privacy policy", and scroll so that the
    button "Show German version" is near the bottom edge. Note the text at the top edge.
  - (b) Tap "Show German version": a full screen opens with a back arrow at the left and the title
    "Datenschutzerklärung". Its content starts with "Diese Datenschutzerklärung beschreibt die Android-App KeltKey.",
    has no binding notice, no button and no AI line, and ends with "Zuletzt aktualisiert: 20. November 2026".
    The screen has no tabs.
  - (c) Scroll the German screen, rotate the phone to landscape: the German screen stays open. Rotate back to portrait,
    then press system back: the Info page's *KeltKey* tab shows the same text at the top edge as in (a), with both
    sections still expanded.
  - (d) Open the German screen again and tap the back arrow: the same as (c).
  - (e) Press back once more: the main tab (i) was tapped on.
  **Result:** ✅ 2026-11-20 — as expected.

- [x] **263. Right-to-left locales** — app languages `ar`, then `he-IL`.
  - (a) `ar`: the *KeltKey* tab is mirrored: the heading "معلومات قانونية" and the section title "سياسة الخصوصية" are right-aligned, the section's chevron is at the left. Expanded, the policy is right-aligned, the thin
    line spans the width, and the two network subheadings are right-aligned. The button is shown.
  - (b) Tap the button: the German screen is laid out left to right: the back arrow is at the left and points left, the
    title and every paragraph are left-aligned.
  - (c) TalkBack on: the back arrow is read as "رجوع". Back returns to the mirrored *KeltKey* tab with its state as in
    check 262 (c).
  - (d) `he-IL`: the same as (a)–(c), with the heading "מידע משפטי" and the back arrow read as "חזרה".
  **Result:** ✅ 2026-11-20 — as expected.

- [x] **264. TalkBack on the German screen** — app language `en-US`, TalkBack on, German voice installed.
  - (a) Open the German screen. The title and every text are read with a German voice and German pronunciation (for
    example "Datenschutzerklärung", "Zuletzt aktualisiert"); the back arrow is read as "Back" in the English voice.
  - (b) Swiping by headings moves through "Entwickler", "Das Wichtigste", "Daten auf deinem Smartphone", "Passkey-Daten",
    "Code-Daten", "Einstellungen und weitere App-Daten", "Sicherung und Löschung", … "Änderungen", headings and subheadings in display order.
  - (c) Back on the Info tab, the English policy in the section is read with the English voice.
  - (d) Repeat (a) with app language `ar`: the German texts are read with the German voice, the back arrow in Arabic.
  **Result:** ✗ 2026-11-20 — (b) and (c) as expected. (a): the German texts are read in German words, but with the English
  voice (heavy English accent). (d): the same with the Arabic voice. The texts carry a `LocaleSpan` (Compose passes
  `SpanStyle.localeList` to accessibility); TalkBack does not switch the voice for it. Follow-up: an experiment with
  `TextView`s and `LocaleSpan` on the German screen (PR #3): no change, 262 unchanged. Accepted as a known limitation
  (requirement 5.3, design T7).
