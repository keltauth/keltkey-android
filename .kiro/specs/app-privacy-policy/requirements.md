# Requirements: the app privacy policy inside the app

Related: [design](design.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [Info tabs design](../setup-settings-info-tabs/design.md) ("setup-settings-info-tabs M*n*")

## Introduction

Google Play requires a privacy policy at a URL in Play Console and inside the app
([User Data policy, Privacy Policy section](https://support.google.com/googleplay/android-developer/answer/10144311)).
KeltKey ships the full policy text in the app, in all 35 catalog folders, and shows it on the Info page's *KeltKey*
tab under a new heading *Legal*. A link to the website is not an option: the app makes only two kinds of network
requests (`assetlinks.json` and site icons) and that list must not grow, and a bundled text stays the policy of the
app version that ships it.

The text is the reviewed policy of keltweb `main` at commit `cb450d9` (`texts/values*.json`). It is copied, not
rewritten or retranslated, except the five texts the maintainer reworded (design M13), which are translated anew
in every folder. A later change in keltweb (Part 2, a separate spec in keltweb) generates the website's
page `/<url>/app-privacy/` from these app strings, so the strings keep the website's markup in Android form.

The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log-authority), which is
the authority.

## Glossary

- **Policy texts:** the 33 texts with the website ids `app_privacy_*`, in the order of the `app-privacy` page in
  keltweb's `gen/pages.mjs`.
- **Binding notice:** keltweb's `notice_binding`, "Only the German version of this privacy policy is legally binding."
  In the app it is three strings: the text before the words "German version", those words, and the text after them.
- **AI notice:** keltweb's `notice_ai`, "This page was created automatically using AI."
- **German version:** the policy of the catalog folder `values-de-rDE` (German, Germany), the legally binding one.
- **Binding folder:** the catalog folder the German version comes from, `values-de-rDE`. A device that resolves the
  policy texts to it (for example `de-DE`, `de-AT`) shows the German version.
- **Legal block:** the new end of the Info page's *KeltKey* tab: the heading *Legal*, the copyright line, the
  section *Privacy policy* and the section *Open-source licenses*.
- **German screen:** the full screen that shows the German version.

## Requirements

### Requirement 1: The Legal block

**User Story:** As a user, I want the legal information of the app in one place, so I can find the privacy policy.

1. THE Info page's *KeltKey* tab SHALL end with a plain heading *Legal* (`info_legal_heading`; German "Rechtliches"),
   styled like the plain headings *Passkeys* and *Codes* and read by TalkBack as a heading (M5).
2. Below *Legal*, in this order, the tab SHALL show the existing copyright line, a new collapsed section titled
   `info_privacy_heading` ("Privacy policy"; the app has one privacy policy only), and the existing collapsed section *Open-source licenses* (M5).
3. THE privacy policy section SHALL look and behave like the other collapsible Info sections: collapsed on each visit
   of the Info page, its expansion kept across tab switches and rotation, its header read by TalkBack as a heading with
   its state and the click action "show" / "hide" (M5).
4. Nothing else on the Info page SHALL change.

### Requirement 2: The policy in the device language

**User Story:** As a user, I want to read the privacy policy in my language inside the app.

1. Expanded, the section SHALL show, in this order: the notices (Requirement 3), `app_privacy_intro`, then the policy's
   sections, each a heading followed by its paragraphs, in the order of design M12 (with subheadings inside *Data on your phone*, *Network connections*, *Passkeys* and
   *TOTP codes*), ending with the line
   "Last updated: …" (`app_privacy_updated`) (M6).
2. THE texts SHALL come from the catalog folder Android resolves for the app's locale, like every other app text.
3. THE two items of the website's numbered list SHALL each be shown as a subheading (its bold lead, without the final
   period: `app_privacy_network_assetlinks_heading`, `app_privacy_network_icons_heading`), smaller than the policy's
   headings, followed by its paragraph; not numbered and not indented (T8).
5. WHERE notices are shown, a thin line SHALL separate them from `app_privacy_intro`; it is not shown without them
   (T14).
4. THE section SHALL show plain text only: no bold, italic or tappable links; labels SHALL be in the language's
   quotation marks, as in the app's other texts (design T15). The `mailto:` address and the Google
   privacy link in the texts SHALL NOT be tappable (M4).

### Requirement 3: The notices

**User Story:** As a user, I want to know that a translation is not the binding text and how to read the binding one.

1. WHERE the shown policy is the German version, the section SHALL show no notice: no binding notice, no button and
   no AI notice; it starts with `app_privacy_intro` (M8).
2. WHERE the shown policy is not the German version (every folder except `values-de-rDE`, `values-de-rCH` included),
   the section SHALL show the binding notice, a button *Show German version*
   (`app_privacy_notice_binding_show`), and the AI notice, in this order (M8).
3. THE binding notice SHALL be shown as one sentence: its three parts joined in order (M7).

### Requirement 4: The German screen

**User Story:** As a user of any language, I want to read the legally binding German text.

1. Tapping *Show German version* SHALL open the German screen: a full screen with a top bar showing a back arrow
   (TalkBack label `back` in the app's language) and the German section title "Datenschutzerklärung"
   as title (M9).
2. THE German screen SHALL show the German version in German whatever the device and app locale: no notice, then the body as in Requirement 2 (M9, T5).
3. System back and the back arrow SHALL return to the Info page's *KeltKey* tab with its scroll position and the
   expansion of its sections unchanged (M9).
4. A rotation on the German screen SHALL keep the German screen open.

### Requirement 5: Right-to-left and TalkBack

1. THE privacy policy section SHALL follow the app's layout direction like the rest of the Info page.
2. THE German screen SHALL be laid out left to right on every locale, right-to-left ones included: back arrow on the
   left, text aligned left (M10).
3. THE German screen's texts, its title included, SHALL be marked as German (`de-DE`) (M10, T7). Known limitation
   (device check 264, 2026-11-20): TalkBack nevertheless reads them with the voice of the app's language; the marking
   stays, for screen readers that honour it.

### Requirement 6: Strings and catalog

1. `values/strings.xml` and all 34 other catalog folders SHALL contain the 50 new translatable keys of design §2.1:
   the 33 policy texts under their website ids, `info_legal_heading`, `app_privacy_notice_ai`, and
   `app_privacy_notice_binding_start`, `_link`, `_end` and `_show` (M2, M3).
2. THE texts SHALL be keltweb's texts at `cb450d9` (the `text` field of each entry), in the Android markup of design
   §2.3: `<strong>` → `<b>`, `<em>` → `<i>`, `<a href="…">` kept, `<br>` → `\n`, `<code>` dropped with its content
   kept (M4).
3. `app_privacy_notice_binding_show` SHALL be translated into all 35 folders following `keltkey-i18n.md` (M7).
4. `i18n/TRANSLATION_KEYS.md` SHALL list every new key with its English text and a context, copied from keltweb's
   `i18n/WEBSITE_TEXTS.md` and reworded only where it describes the website position, and SHALL state the new key
   count (M11).
5. THE design SHALL document the website id → app key mapping (design §2.2).

### Requirement 7: The copy is proven

1. AN automated check SHALL prove, for every one of the 35 folders and every copied key (the texts of design M13 excepted, which it checks for
   presence), that the text the debug APK
   contains equals the keltweb text after the markup mapping, its `<b>`, `<i>` and `<a href>` markup included (T10).
2. THE check SHALL prove for every folder that the three binding parts joined equal `notice_binding` without its link
   tags.

### Requirement 8: No network, no content change

1. THE change SHALL add no network access of any kind (M1).
2. THE change SHALL NOT change the policy's content or its translations; the only new translation is
   `app_privacy_notice_binding_show` (M2, M7).

### Requirement 9: Gate and documentation

1. `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` SHALL pass, `app.keltkey.i18n.TranslationCatalogTest`
   included, with no new lint error, baseline or suppression.
2. `device-test.md` SHALL cover the Legal block and its order, expanding the section, the binding notice on `de-DE`
   (no button) and on another locale (button), the German screen and back with state kept, a right-to-left locale, and
   TalkBack on the German screen.
3. `TECHNICAL.md` (behaviour reference, screen graph, *Specs* table), `README.md` (*Privacy*) and `TESTS.md` SHALL
   describe the change as `keltkey-docs.md` requires.

## Out of scope

- Any change to keltweb; generating the website page from the app strings is Part 2.
- Any change to the policy's content or its translations.
- Any change to the app's network behaviour.
- Rendering the markup (bold, italic, links) in the app.
- The physical device test; the maintainer runs it later.

## Assumptions

- No catalog folder has an empty text before or after the link words of `notice_binding` at `cb450d9`
  (verified for all 35); the design still defines the case (T4).
- "Shown as on the website" means the notice rule of keltweb's `render` (binding notice everywhere, AI notice
  everywhere except `de-de`), applied to the folder whose text the app shows (T6).
