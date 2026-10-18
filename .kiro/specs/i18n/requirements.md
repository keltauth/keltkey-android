# Requirements: KeltKey internationalization (English and German)

Related: [design](design.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n steering](../../steering/keltkey-i18n.md)

## Introduction

KeltKey's user-visible texts are all in English, in `app/src/main/res/values/strings.xml`. This feature ships a complete **German** translation and the material that keeps translations correct as the app changes:

- a **message catalog** (`i18n/TRANSLATION_KEYS.md`) that explains, for every message, where and how it appears, so that a translator never turns "Back" into "Rücken";
- a **language registry** (`i18n/LANGUAGES.md`) of the maintained resource folders and their conventions;
- a **steering file** (`.kiro/steering/keltkey-i18n.md`) with the how-to for adding a language and for changing strings.

This spec describes the feature as shipped; the steering describes the ongoing procedure. The maintainer's decisions **M1–M10** are recorded in the [design's decision log](design.md#0-decision-log-authority), which is the authority. Where this document and the log differ, the log wins.

## Glossary

- **Catalog folder:** a resource folder holding a complete `strings.xml` for one maintained language variant: `values/` (English, United States) or `values-de-rDE/` (German, Germany).
- **Translatable key:** a `<string>` or `<plurals>` in `values/strings.xml` without `translatable="false"`.
- **Catalog:** `i18n/TRANSLATION_KEYS.md`. **Registry:** `i18n/LANGUAGES.md`.
- **Per-app language picker:** Settings → Apps → KeltKey → Language, filled from `android:localeConfig`.
- **Pseudolocale:** the generated test locales `ar-XB` (right-to-left, mirrored text) and `en-XA` (accented, expanded).
- **Developer instance:** the debug build (`net.keltsch.keltkey.dev`) on a phone with Developer options turned on.

## Requirements

### Requirement 1: German user interface (M1, M8)

1. THE app SHALL contain `app/src/main/res/values-de-rDE/strings.xml` with a German translation of every translatable key, and of no other key.
2. EVERY user-visible text of the app — screens, dialogs, TalkBack-only labels and state words, the biometric prompt's title and subtitle, and the texts KeltKey supplies to the system passkey sheets (entry description, account fallback name) — SHALL come from string resources, so that it appears in German when German is the app's language.
3. German texts SHALL use the form of address of Android's German system UI, the informal "du" (lowercase "du/dich/dir/dein", imperatives such as "Öffne", "Tippe"), the infinitive for button verbs, Android/Google German terminology (for example "Passkey", "Sicherheitsschlüssel", "Displaysperre"), German quotation marks „…“, and the German names of Android screens and controls that a text quotes (M3).
4. German texts SHALL keep `KeltKey`, `StrongBox`, `TEE` and `ES256` untranslated, and keep every placeholder of the English text (order may change, none may be dropped).
5. THE German plurals SHALL provide the quantities German needs (`one`, `other`).
6. English texts SHALL keep their sentence-case style; the keys of design §15 (M11) SHALL have the wording given there, every other key its existing wording.
7. `create_entry_description` SHALL have at most 300 characters in every catalog folder (Android rejects longer descriptions of a `CreateEntry`).

### Requirement 2: Locale resolution (M1)

1. WHEN the app's effective language is German without a region (`de`) or German of any region that has no own catalog folder (for example `de-AT`, `de-CH`), THE app SHALL show the German texts of `values-de-rDE/`.
2. WHEN the effective language is `de-DE`, THE app SHALL show the German texts.
3. WHEN the effective language is English of any region, or a language without a catalog folder, THE app SHALL show the English texts of `values/`. With several system languages, Android's own matching decides which one applies (design §0.3).
4. Dates SHALL keep following the effective locale, as they already do (`DateFormat`, `DateTimeFormatter` with the configuration's locale). THE sign counter on the detail screen SHALL be formatted in the effective locale's number format ("1,234" in English, "1.234" in German).

### Requirement 3: Per-app language picker (M6, M7)

1. THE app's single `app/src/main/res/xml/locales_config.xml` SHALL list exactly `en-US`, `de-DE` and `ar-XB`.
2. THE per-app language picker SHALL offer English and German, and choosing one SHALL switch KeltKey's texts, including those in the passkey sheets and the biometric prompt.
3. THE `ar-XB` pseudolocale SHALL remain selectable on a developer instance, with mirrored pseudo-text.
4. `ar-XB` SHALL NOT be offered while Developer options are off (effective after a reboot, because Settings caches its locale list), on any build, unless a pseudolocale was already set while they were on (design §0.3); a release build SHALL contain no pseudolocale resources.
5. `app/src/debug/res/xml/locales_config.xml` SHALL NOT exist.

### Requirement 4: Non-translatable strings (M5)

1. `values/strings.xml` SHALL mark exactly the keys of design §4 `translatable="false"` (`app_name`, `security_level_strongbox`, `security_level_tee`, `attestation_marker`, `attestation_tag_marked`, `attestation_tag_android_key`). These are the strings that contain no natural-language word and no language-specific punctuation (design T3). They SHALL NOT appear in `values-de-rDE/`.
2. THE debug override of `app_name` ("KeltKey Dev") SHALL also be marked `translatable="false"`.

### Requirement 5: Message catalog (M3, M10)

1. `i18n/TRANSLATION_KEYS.md` SHALL contain a messages table with the columns *key*, *English text* and *Context*, with one row per translatable key — `<plurals>` included — and no other rows.
2. EVERY row's English text SHALL equal the text of `values/strings.xml`, in the notation the design defines.
3. EVERY Context SHALL start with one sentence stating what the message is (its main purpose), and SHALL then state where and how the message appears, its grammatical role and meaning, what each placeholder holds with an example (naming the key that fills it, if any), how plurals behave, and which quoted UI labels or proper nouns it contains. Short labels SHALL get more context than long sentences.
4. THE catalog SHALL have a separate *Non-translatable keys* section listing exactly the `translatable="false"` keys of `values/strings.xml`, each with its value and the reason.
5. THE key sets of the catalog's messages table, of the translatable keys of `values/strings.xml` and of `values-de-rDE/strings.xml` SHALL be identical.

### Requirement 6: Language registry (M3)

1. `i18n/LANGUAGES.md` SHALL list one row per catalog folder — initially `values/` (`en-US`) and `values-de-rDE/` (`de-DE`) — with the folder, the BCP-47 tag, the locales expected to resolve to it, the register, the button verb form, the quotation-mark style and regional rules.
2. THE registry SHALL explain that `locales_config.xml` may list more locales than there are folders, and that `ar-XB` is a pseudolocale without a folder.
3. EVERY registered folder's tag SHALL be listed in `locales_config.xml`.

### Requirement 7: Steering and README (M3, M4)

1. `.kiro/steering/keltkey-i18n.md` SHALL exist with front matter `inclusion: auto`, `name` and `description`, and SHALL contain the sections *Adding a New Language*, *Modifying Existing Translation Keys* (with the change → action table) and *Translation Guidelines*, the latter with the subsections *Form of Address* (each language uses the form of address Android's own system UI uses in that language) and *Button Verb Forms* (German: infinitive; English: base verb).
2. THE steering SHALL require that every change that adds, renames, changes or removes a string — feature, bugfix or refactor — updates the catalog and every catalog folder in the same change.
3. `README.md` SHALL point to `i18n/` and to the steering.

### Requirement 8: Enforcement (M10)

1. THE gate (`./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug`) SHALL fail when a catalog folder lacks a translatable key or has an extra key (lint `MissingTranslation`, `ExtraTranslation`), or has a non-translatable key (`TranslationCatalogTest`).
2. THE gate SHALL fail when the catalog's key sets or English texts differ from `values/strings.xml`, when a translation drops or adds a placeholder, when a `values*` folder with a `strings.xml` is not registered or a registered folder does not exist, when a registered tag is missing from `locales_config.xml`, when a `locales_config.xml` tag is malformed, or when `create_entry_description` exceeds 300 characters in a catalog folder (unit test, design §7.2).

## Acceptance criteria

1. `values-de-rDE/strings.xml` exists; its `<string>` and `<plurals>` names equal the translatable keys of `values/strings.xml` and the keys of the catalog's messages table (the unit test of design §7 passes).
2. `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` succeeds with no `MissingTranslation`, `ExtraTranslation`, `MissingQuantity`, `StringFormatMatches` or `StringFormatInvalid` issue.
3. `values/strings.xml` marks exactly the six keys of design §4 (among them `app_name`, `security_level_strongbox`, `security_level_tee`) as `translatable="false"`; the catalog's *Non-translatable keys* section lists exactly these, each with a reason.
4. `app/src/main/res/xml/locales_config.xml` lists `en-US`, `de-DE`, `ar-XB` and nothing else; `app/src/debug/res/xml/locales_config.xml` does not exist.
5. `aapt2 dump configurations` shows `ar-rXB` and `en-rXA` in the debug APK and neither in the release APK.
6. No Kotlin source contains a user-visible text literal (the sweep of design §5 finds none outside resources).
7. Every German string uses "du" where it addresses the user, infinitives on verb buttons, „…“ quotation marks, and keeps every placeholder and the never-translated names.
8. `i18n/LANGUAGES.md` has exactly the rows `values/` and `values-de-rDE/` with all columns filled.
9. `.kiro/steering/keltkey-i18n.md` exists with `inclusion: auto` and the required sections and subsections of R7.1; `README.md` links `i18n/` and the steering.
10. Device check (with the system language German (Austria), and separately with the app language `de`): KeltKey shows the German texts.
11. Device check: the per-app language picker offers English and German; switching changes the texts of the app and of KeltKey's entries in the passkey sheets.
12. Device check: `ar-XB` is offered in the per-app picker of the debug build with Developer options on, not offered with Developer options off, on the debug build. (The release build's behaviour follows from AC 5 and design §3.3 and is not checked on a device.)

## Out of scope

- Translating the README, ROADMAP, store listing or any other documentation.
- Log messages, exception messages and Credential Manager error messages handed to the calling app (KeltKey never shows them).
- Further languages or regional variants (`de-AT`, `de-CH`, `en-GB`, …) and their entries in `locales_config.xml`.
- A per-language glossary; terms are explained in the catalog's context instead.
- Renaming existing resource keys.
- Restricting library resources to the maintained languages (`localeFilters`).
