# KeltKey — Design: internationalization (English and German)

Related: [requirements](requirements.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [build environment](../../steering/keltkey-build-env.md) · [i18n steering](../../steering/keltkey-i18n.md) · [welcome gate design](../welcome-gate-info-page/design.md) ("G1g §*n*") · [goal 3a design](../ctap2-attestation-state/design.md) ("G3a decision *n*")

**Citation style.** This spec's maintainer decisions are **M1–M10**, its technical decisions **T1–T14**, its requirements **R*n*.*m***.

## 0. Decision log (authority)

### 0.1 Maintainer decisions (settled)

| # | Decision | Overrules |
|---|---|---|
| M1 | **One complete resource folder per maintained language variant; no partial regional-delta folders.** English (United States) stays in the default `values/`; German lives in `values-de-rDE/strings.xml`, a full copy of every translatable key. Android's locale resolution (Android 7.0+, parent and child fallback) makes `de`, `de-DE`, `de-AT` and every other German region resolve to `values-de-rDE/`. A later variant (for example `values-de-rCH`, `values-pt-rPT`, `values-pt-rBR`) is again a complete folder. | — |
| M2 | **Existing resource key names are kept.** New keys use lowercase, underscore-separated prefixes (for example `infopage_back_tooltip`); Android resource names cannot contain dots. | — |
| M3 | **Three documentation files.** `i18n/TRANSLATION_KEYS.md`, the message catalog: a table *key \| English text \| Context*, plurals included, the context opening with one sentence that states what the message is (its main purpose), then saying where and how it appears, its grammatical role, every placeholder with an example, plural behaviour — much more detailed for short labels than for long sentences, and clear enough to derive the right term in any language (no per-language glossary; terms the context needs are added to the catalog). `i18n/LANGUAGES.md`, the registry of maintained catalog folders, initialized with `en-US` (`values/`) and `de-DE` (`values-de-rDE/`): one row per folder with folder, BCP-47 tag, locales expected to resolve to it, register, button verb form, quotation marks, regional rules; it does not duplicate `locales_config.xml`. Conventions: each language uses the form of address that Android's own system UI uses in that language, recorded in its registry row, with a cited example string of that UI, when the row is added (German: informal "du"); German buttons in the infinitive ("Abbrechen", "Löschen"); Android/Google German terminology ("Passkey", "Sicherheitsschlüssel", "Displaysperre"); locale-appropriate quotation marks (German „…“, French « … » with non-breaking spaces); English keeps its sentence case; `KeltKey`, `StrongBox`, `TEE`, `ES256` are never translated. `.kiro/steering/keltkey-i18n.md` (`inclusion: auto`): adding a language, modifying keys (catalog updated in the same change, every maintained folder too, for features, bugfixes and refactors), translation guidelines, a *Button Verb Forms* table. `README.md` gets a short pointer. | — |
| M4 | **Spec folder `.kiro/specs/i18n/`** with `requirements.md`, `design.md`, `tasks.md`, `device-test.md`. The spec describes this feature as shipped; the steering describes the ongoing how-to. | — |
| M5 | **Non-translatable strings are marked `translatable="false"`** in `values/strings.xml`: `app_name`, `security_level_strongbox`, `security_level_tee` and the other pure brand or technical identifiers (§4). The debug `app_name` override is marked too. | — |
| M6 | **`locales_config.xml` lists exactly `en-US`, `de-DE` and `ar-XB`.** No `de-AT`, `de-CH`, `en-GB` now; the behaviour for `de-AT` is checked on a device. | — |
| M7 | **`ar-XB` lives in the single main `app/src/main/res/xml/locales_config.xml`; `app/src/debug/res/xml/locales_config.xml` is deleted.** Verified (§3.3): AGP generates pseudolocale resources only for build types with `isPseudoLocalesEnabled` (KeltKey: debug only; the release APK contains no `ar-rXB`/`en-rXA` configuration), and the per-app language picker drops pseudolocales unless Developer options are on (AOSP `frameworks/base/core/java/com/android/internal/app/LocaleStore.java`, `fillCache`: "Do not display pseudolocales unless in development mode", identical in `android14-release`). | — |
| M8 | **Scope is user-visible messages only.** Not translated: README, store listing, log and exception messages that are never shown to the user. | — |
| M9 | **Any user-visible text found outside `strings.xml` is moved into resources and into the catalog.** The sweep (§5) found none. | — |
| M10 | **Catalog key-set rule.** The catalog's messages table lists exactly the translatable keys (`<string>` and `<plurals>` without `translatable="false"`) of `values/strings.xml`; the non-translatable keys are listed in a separate *Non-translatable keys* section with the reason. `values-de-rDE/strings.xml` contains exactly the translatable key set. The three key sets are identical. | — |
| M11 | **Safety-relevant wording** (§15): `create_entry_description` reminds the user, at every registration, that the passkey cannot be copied, synced or backed up and that a passkey on another device is needed; the list field (`search_hint`, `search_clear`) says *filter*, not *search*; `attestation_explanation_turn_off` names the only consequence of turning attestation off; `welcome_lose_access` and `welcome_reset` make the app the subject and stress that it is reset *by accident*; `welcome_confirm` is a commitment to register another security key everywhere KeltKey is used, and `error_welcome_not_accepted` repeats it; `explain_strongbox`, `explain_tee` and `explain_unknown_secure` state that the key cannot be copied out; `attestation_tag_none` is translatable (German „keine“), because the user reads it as "no attestation". | — |

### 0.2 Technical decisions

| # | Decision |
|---|---|
| T1 | **The catalog follows `values/strings.xml`:** same key order, with one `###` subsection per comment group of `strings.xml` (*General* for the three keys before the first comment, *Security levels*, *Provider*, *Provider errors*, *Welcome and Info pages*, *Credential list*, *Passkey trash*, *Manual favicon refresh*). |
| T2 | **English-text notation** (§6.2): the resource text after XML decoding, with Android's escaping backslashes removed, `\n` kept as the two characters `\n`, and `\|` for a literal `|`. Plurals: `one: … <br>other: …` in resource order. The unit test compares exactly this. |
| T3 | **Six non-translatable keys** (§4): `app_name`, `security_level_strongbox`, `security_level_tee`, `attestation_marker`, `attestation_tag_marked`, `attestation_tag_android_key`. Rule: a string is non-translatable when it contains no natural-language word or language-specific punctuation. A protocol identifier that reads as a word to the user counts as a natural-language word: `attestation_tag_none` ("none" = no attestation) is translated. |
| T4 | **A JVM unit test `TranslationCatalogTest` enforces the key sets, English texts, placeholders, registry and `locales_config.xml`** (§7.2). Lint enforces folder completeness (§7.1). No new dependency: JDK `javax.xml` DOM and JUnit 4, already a test dependency. |
| T5 | **The Gradle `Test` tasks declare the i18n files as inputs** (§7.3), so a change to the catalog or registry alone re-runs the test instead of being skipped as up to date. |
| T6 | **`locales_config.xml` stays hand-written;** AGP's `generateLocaleConfig` is not used. It would derive the list from the resource folders and could not express M6/M7's exact list including `ar-XB`. |
| T7 | **Locale tags are BCP-47; folders use Android qualifiers.** `values-<lang>-r<REGION>` for language + region; `values-b+<lang>+<Script>+<REGION>` when a script is needed. The registry and the unit test map the folder to its tag (`values-de-rDE` ↔ `de-DE`; `values/` ↔ `en-US`). |
| T8 | **German standard labels that are not verbs keep the Android German wording:** "OK", "Weiter" (Continue), "Zurück" (Back). The infinitive rule (M3) governs verb labels; these three are not verb forms, and Android's German UI uses them. |
| T9 | **A text that quotes another UI's label uses the label that UI shows in the target language** (Android settings, the passkey sheet, Chrome). webauthn.io's "Register" button stays "Register", because the site is English. The catalog's context names every quoted label and whose UI it is. |
| T10 | **"Credential Manager" stays untranslated in German,** as the proper name of the Android service (`no_credential_manager*`). Recorded as a term in the catalog (§6.4), not as a never-translate name: another language may have an established localized name. |
| T11 | **Three Kotlin changes, no moved text.** The sweep (§5) found no user-visible literal; the two Credential Manager error messages handed to the caller stay English (M8). `name_error_too_long` is a `<plurals>` whose quantity follows `%1$d`, the entered length (`pluralStringResource(R.plurals.name_error_too_long, length, length, MAX_DISPLAY_NAME)` in `DisplayNameDialog`), because languages such as the Slavic ones inflect "characters" differently for 65 and 71. The detail screen's sign counter is formatted with `NumberFormat.getIntegerInstance` of the configuration's locale ("1,234" in English, "1.234" in German) instead of `toString()`; no resource is added. `welcome_lose_access` gains the app-name placeholder `%1$s` (M11), passed in `InfoParts.kt`. |
| T12 | **`values/strings.xml` and `values-de-rDE/strings.xml` start with a comment** pointing to the catalog and the steering, and the German file repeats the English file's section comments, so both files read side by side. |
| T13 | **Device checks 84–86** continue the README's global numbering (§11); the README's *Maintainer-verified checks* list records their results. |
| T14 | **Docs:** `README.md` gets a section *Translations* after *Dev and release builds*; `ROADMAP.md` gets item **6. Translations** (✅: checks 84–86 pass). |

### 0.3 Consequences recorded explicitly

- **Every German region shows German Germany texts**, including `ß`, until a folder for that region exists. Swiss users therefore see `ß` (Swiss German writes `ss`) until `values-de-rCH/` is added.
- **The per-app picker lists German and English with all their regions** (`AppLocaleCollector.filterSupportedLocales` matches LocaleConfig entries by language and script), and choosing *Deutsch (Österreich)* there shows the `values-de-rDE/` texts (checks 84 and 85). Its suggestion area also lists the system languages filtered by the LocaleConfig, for example *English (Germany)* on a phone set to German.
- **Mixed languages in system UI are expected.** In the passkey sheets and the biometric prompt, KeltKey's own texts (entry description, account fallback name, prompt title and subtitle) follow KeltKey's app language; the sheet's and prompt's chrome follows the system language.
- **A release build offers `ar-XB` when Developer options are on;** choosing it shows the English texts in a mirrored layout (no pseudolocale resources in release). With Developer options off it is never offered.
- **A pseudolocale chosen earlier can linger as a suggestion.** If `ar-XB` was set as system language, for KeltKey or for another app while Developer options were on, the picker's suggestion area can still show it after Developer options are turned off (`AppLocaleCollector` adds current and other apps' locales). Reaching that state requires Developer options.
- **Android may choose a language other than the user's second choice.** With several system languages, Android picks the first one that any resource in the APK supports, AndroidX libraries included (`ResourcesImpl` matches against `AssetManager.getNonSystemLocales()`). A user with *French, German* may therefore get KeltKey in English (French matched by library resources, KeltKey's own strings falling back to `values/`). Not checked on a device; restricting library locales is out of scope.
- **Debug builds name themselves "KeltKey Dev"** in every German string that uses the app-name placeholder; strings with a literal "KeltKey" keep it (as in English, G1g §0.2).
- **A string change without a catalog update fails the gate** (`testDebugUnitTest`), and a change without German translation fails `lintDebug`.

## 1. Overview

KeltKey already keeps every user-visible text in `app/src/main/res/values/strings.xml` (114 `<string>`, 3 `<plurals>`). This feature adds a complete German folder `values-de-rDE/`, marks six pure identifiers `translatable="false"`, declares `en-US`, `de-DE` and `ar-XB` in a single `locales_config.xml`, and adds the catalog, the registry and the steering that keep future changes translated correctly. A JVM unit test makes the catalog and registry part of the build gate. The only Kotlin changes are the plural error text and the locale-formatted sign counter (T11).

**Technology stack (locked):** Android resource system (`values-*/strings.xml`, `<plurals>`, `android:localeConfig`), AGP 9.4.1 with `isPseudoLocalesEnabled` in debug, Android Lint (bundled with AGP), JUnit 4 with JDK `javax.xml.parsers` for the unit test, Markdown for the catalog, registry and steering.

Most of the work is natural-language work: writing the catalog's context for 111 translatable keys and translating them into German. The design fixes the formats and rules that work follows.

## 2. Resource layout

```
app/src/main/res/
  values/strings.xml          English (United States), default; all 117 keys
  values-de-rDE/strings.xml   German (Germany); exactly the 111 translatable keys
  xml/locales_config.xml      en-US, de-DE, ar-XB
app/src/debug/res/
  values/strings.xml          app_name "KeltKey Dev", translatable="false"
  xml/locales_config.xml      deleted
i18n/
  TRANSLATION_KEYS.md         catalog
  LANGUAGES.md                registry
.kiro/steering/keltkey-i18n.md
```

`values-de-rDE/strings.xml` has the same key order and section comments as `values/strings.xml` (T12). Plurals keep their names; German declares `one` and `other`.

New `locales_config.xml` (the comment replaces the old one, which pointed to the debug override):

```xml
<?xml version="1.0" encoding="utf-8"?>
<!-- Languages offered under Settings → Apps → KeltKey → Language. One tag per catalog folder in
     i18n/LANGUAGES.md (the picker offers every region of a listed language), plus the ar-XB
     pseudolocale: its resources exist only in debug builds (isPseudoLocalesEnabled) and Android
     offers it only while Developer options are on. See .kiro/steering/keltkey-i18n.md. -->
<locale-config xmlns:android="http://schemas.android.com/apk/res/android">
    <locale android:name="en-US" />
    <locale android:name="de-DE" />
    <locale android:name="ar-XB" />
</locale-config>
```

The comment in `app/build.gradle.kts` above `isPseudoLocalesEnabled` is updated: en-XA and ar-XB are selectable as system language under Developer options, and ar-XB also per app in the per-app language picker.

## 3. Locale resolution and the per-app picker

### 3.1 Resource resolution (documented for minSdk 34; confirmed on a device for `de-AT` and `de`, check 84)

Android 7.0 (API 24) introduced the improved resolution strategy; KeltKey's minSdk 34 always uses it. The official example (<https://developer.android.com/guide/topics/resources/multilingual-support>, Table 2): user `fr_CH`, app resources default (en), `de_DE`, `es_ES`, `fr_FR`, `it_IT` → "Try fr_CH ⇒ Fail; Try fr ⇒ Fail; Try children of fr ⇒ fr_FR; Use fr_FR". Applied here:

| Effective locale | Resolves to |
|---|---|
| `de-DE` | `values-de-rDE/` (exact) |
| `de` | `values-de-rDE/` (child of `de`) |
| `de-AT`, `de-CH`, `de-LU`, … | `values-de-rDE/` (parent `de` fails, child `de-DE`) |
| `en-US`, `en-GB`, … | `values/` |
| any other language | `values/` (default), unless a later language in the user's list matches |

The guide recommends storing resources in the parent dialect for speed; M1 chooses complete regional folders for symmetry, and the cost is one extra lookup step.

**Sibling folders are not covered by the documentation.** Once a second German folder exists (for example `values-de-rCH/`), which of the two a third region such as `de-AT` gets is not stated by the guide. The steering therefore requires a device check of the remaining regions whenever a sibling folder is added, and records the result in the registry's *Resolves from* column.

### 3.2 Per-app language picker

Settings → Apps → KeltKey → Language is `packages/apps/Settings/src/com/android/settings/localepicker/AppLocalePickerActivity.java`, which builds `LocalePickerWithRegion` with an `AppLocaleCollector`. `AppLocaleCollector.getSupportedLocaleList` lists the system-supported locales (`LocaleStore`) that match an entry of the app's LocaleConfig by language and script (`LocaleList.matchesLanguageAndScript`), plus suggestions (current app locale, system locales, other apps' and IME locales, each filtered by the LocaleConfig). So `en-US` and `de-DE` bring English and German with all their regions. The per-app locale applies to the whole app process, so the provider service's `getString` calls (entry description, account fallback name) and the biometric prompt texts follow it. Check 85 confirmed both on a Pixel 7.

### 3.3 `ar-XB` (M7 evidence)

The facts the decision rests on:

1. **Generation.** `BuildType.isPseudoLocalesEnabled` — "Specifies whether the plugin should generate resources for pseudolocales" (<https://developer.android.com/reference/tools/gradle-api/9.0/com/android/build/api/dsl/BuildType>); KeltKey sets it in `debug` only. Measured in this worktree with `aapt2 dump configurations`: the debug APK contains `en-rXA` and `ar-rXB`, the release APK neither.
2. **Picker filtering.** `LocaleStore.fillCache` reads `Settings.Global.DEVELOPMENT_SETTINGS_ENABLED` and skips every `LocaleList.isPseudoLocale` locale unless it is set ("Do not display pseudolocales unless in development mode."); `matchesLanguageAndScript` never matches a pseudolocale with a real locale. The same code is in `android14-release`. `AppLocaleStore` filters the LocaleConfig against the APK's locales only for system apps without installer info, which KeltKey is not. The official guide (<https://developer.android.com/guide/topics/resources/pseudolocales>) also requires Developer options and a reboot after enabling them; `LocaleStore` caches its list statically, which is why.
3. **Release behaviour** (from 1 and 2; not checked on a device, see §11). With Developer options off, nothing is offered. With them on, `ar-XB` is offered; choosing it gives English strings (no `ar-rXB` resources) in a mirrored layout (`TextUtils.getLayoutDirectionFromLocale` is RTL for `ar-XB`).

## 4. Non-translatable strings

Rule (T3): `translatable="false"` exactly when the text contains no natural-language word and no language-specific punctuation — brand names, technical identifiers, a lone emoji, or an emoji + placeholder layout. Everything else is translatable, even when the German text happens to equal the English one (for example `ok` "OK", `label_url` "URL:"), because another language may differ.

| Key | Value | Reason |
|---|---|---|
| `app_name` | KeltKey | Brand name; never translated. The debug override "KeltKey Dev" is marked as well. |
| `security_level_strongbox` | StrongBox | Android's name of the separate security chip; technical identifier, never translated. |
| `security_level_tee` | TEE | Abbreviation of the trusted execution environment as used by Android; never translated. |
| `attestation_marker` | 🪪 | Emoji only. |
| `attestation_tag_marked` | 🪪 %1$s | Emoji followed by a placeholder (an attestation tag); no words. |
| `attestation_tag_android_key` | android-key | WebAuthn attestation statement format identifier, shown verbatim (G3a decision 6). |

`attestation_tag_android_key_via_client` ("android-key (handed to the browser)") stays translatable: the identifier is kept, the parenthesis is translated. `attestation_tag_none` ("none") is translatable: although it is the WebAuthn format name, the user reads it as "no attestation". `explain_a11y` ("%1$s. %2$s") stays translatable: the sentence separator differs between languages.

## 5. Sweep for user-visible text outside resources

Searched in `app/src/main/java` (6,231 lines of Kotlin) and the manifest and `res/xml`:

| Kind | Where to look | Result |
|---|---|---|
| Compose texts | `Text(`, `text =`, `label =`, `placeholder =`, `title =` with a literal | none; all `stringResource` |
| Accessibility | `contentDescription`, `stateDescription`, `onClickLabel`, `CustomAccessibilityAction` labels, `semantics { }` | none; all from resources or `null` |
| Dialogs, toasts, snackbars, notifications | `AlertDialog`, `Toast`, `Snackbar`, `Notification*` | dialogs use resources; no toasts, snackbars or notifications |
| Biometric prompt | `PromptInfo.Builder().setTitle/setSubtitle/setDescription/setNegativeButtonText` | title and subtitle from `prompt_*_title` and the account name (`unnamed_account` fallback) |
| Credential Manager entries | `CreateEntry.Builder`, `PublicKeyCredentialEntry.Builder` (account name, description, display name) | `app_name`, `create_entry_description`, `unnamed_account`, user data |
| Manifest and `res/xml` labels | `android:label`, `provider.xml` | `@string/app_name` only |
| Formatting | `DateFormat`, `DateTimeFormatter`, `NumberFormat`, `String.format`, `toString()` of displayed numbers | dates use the current locale; the sign counter uses `NumberFormat` of the configuration's locale (T11); `Locale.ROOT` only for identifiers and hex |
| Error messages to the caller | `callback.onError(...Exception("…"))` | two English messages in `KeltKeyCredentialProviderService` ("KeltKey could not answer the create request", "KeltKey could not read its credentials"): developer-facing `errorMessage` of the Credential Manager API, never shown by KeltKey → out of scope (M8) |
| Logs, `require`/`check` messages | `Log.*`, `checkNotNull`, `AuthenticatorException` messages | developer-facing → out of scope |

The implementer repeats this sweep with the same patterns before committing (the code may have moved since), and moves anything new into resources and the catalog (M9).

## 6. Catalog format (`i18n/TRANSLATION_KEYS.md`)

### 6.1 Structure

1. Title and a short introduction: what the catalog is for (context for translators, human or LLM); that `values/strings.xml` is the source of the English text; that the steering's rules apply; how to read the notation (§6.2).
2. `## Terms` — language-neutral explanations of the domain terms the contexts rely on (§6.4).
3. `## Messages` — one `###` subsection per `strings.xml` group (T1), each with the table

   ```
   | key | English text | Context |
   |---|---|---|
   | `back` | Back | … |
   ```

   Key in backticks; one row per translatable `<string>` and per `<plurals>`.
4. `## Non-translatable keys` — table `| key | Value | Reason |` with exactly the keys of §4; value in backticks.

The unit test reads only the rows of the two key sections whose first cell is a backticked key; headings, prose and the *Terms* table are free-form.

### 6.2 English-text notation (T2)

- XML entities decoded (`&amp;` → `&`), Android escapes removed (`\'` → `'`, `\"` → `"`, `\\` → `\`, `\@` → `@`, `\?` → `?`).
- `\n` written as the two characters `\n` (a table cell cannot hold a line break); the context says that it is a line break.
- `|` written `\|`; nothing else is escaped. Leading and trailing whitespace is trimmed.
- Plurals: `one: in %d day<br>other: in %d days` — `quantity: text`, items in resource order, joined by `<br>`.

### 6.3 Context-writing rules

Every context answers, in this order, as far as it applies:

0. **What it is:** one sentence stating the message's main purpose, before anything else — for example `info_title`: "Title (heading) of the app's Info page, the app's about/information screen with introduction, setup, attestation and warning." Places, usage counts ("Two uses: …") and hints come after it.
1. **Where:** screen and component (Welcome page, Info page section *Setup*, passkey list, passkey detail card, explanation dialog, edit-name dialog, Recently deleted section, biometric prompt, KeltKey's entry in the system passkey sheet) and whether it is visible or announced by TalkBack only.
2. **What kind:** button label, top-bar tooltip, heading, section-header state, field label followed by a value, pill, TalkBack state word or click-action label, full sentence, numbered steps.
3. **Meaning and grammatical role**, disambiguating every homonym: "Back" = navigate back to the passkey list (not the body part, not the reverse side); "Save" = store the edited name (not rescue); "Delete now" = destroy for good immediately, as opposed to moving to the trash; "show"/"hide" = expand/collapse a section.
4. **Form constraints:** why a text is lowercase (it is spliced into a sentence or into TalkBack's "Double-tap to …"), why it ends with a colon (a label followed by a value), length limits for pills, top bars and buttons.
5. **Placeholders:** for each `%n$s`/`%n$d`/`%d`, what it holds, an example, and the key that fills it if any — with the grammatical consequence. Example: `explain_deleted` "Will be deleted for good %1$s." — `%1$s` is a future time phrase from `countdown_days`, `countdown_hours` or `countdown_under_an_hour` ("in 29 days", "in less than an hour"), so the sentence must take a prepositional time phrase and the countdown keys must be phrases that fit it.
6. **Plurals:** which number selects the quantity and which numbers occur (`countdown_days`: normally 1–30; `countdown_hours`: 1–23; `name_error_too_long`: the quantity follows `%1$d`, the entered length, 65 or more), that the translation provides the quantities its language needs (CLDR), and that the phrase is used inside other keys (point 5).
7. **Quoted labels and names:** each quoted UI label and whose UI it belongs to (T9: Android settings — *Preferred service*, *Additional services*, *Clear storage*, *Passwords, passkeys & accounts*; the passkey sheet — *Save another way*; webauthn.io — *Register*, stays English); each proper noun that is kept (KeltKey, StrongBox, TEE, ES256, Android, Samsung, Bluetooth, webauthn.io, Credential Manager per T10); whether the text uses a literal "KeltKey" or the app-name placeholder.

The context of a one-word label is typically three to five sentences; a full sentence typically needs one sentence plus its placeholders. Reference rows:

| key | English text | Context |
|---|---|---|
| `back` | Back | Spoken label of the navigation button that goes back to the previous screen (the passkey list). TalkBack label of the arrow icon at the start of the top app bar, on the passkey detail screen and on the Info page. Means "go back" (navigation): it returns to the passkey list. Not the body part and not the reverse side of something. Use the language's standard label of Android's back/up navigation button. |
| `section_show` | show | Spoken name of the action that opens (expands) a collapsible section. TalkBack click-action label of a collapsed section header (Info page sections, the list's *Recently deleted* header). Means "expand the section to show its content". Lowercase because TalkBack inserts it into its own phrase "Double-tap to …"; use the verb form that fits that phrase in the language. Never shown on screen. |
| `countdown_days` | one: in %d day<br>other: in %d days | Time phrase meaning "so many days from now". Says when a passkey in the trash will be deleted for good. `%d` is the number of whole days left, 1–30. Inserted as `%1$s` into `explain_deleted`, `explain_deleted_broken` and `ghost_row_a11y`, and shown after `label_scheduled_deletion`; it must read correctly in all four places. Provide the plural quantities your language needs. |

### 6.4 Terms

A table *term | meaning | guidance*, language-neutral, for: passkey; security key (physical FIDO key); secure hardware, security chip (StrongBox), trusted execution environment (TEE); screen lock; attestation / attested; password manager; Preferred service and Additional services (Android settings labels — use the localized Android wording); site / website; sign counter; Credential Manager (T10); app name vs. literal KeltKey. The guidance says which source decides the term (the localized Android/Google UI where it has the term; otherwise a consistent plain term). TEE: always keep the abbreviation; the long form uses the term of the localized Android/AOSP documentation, always followed by "(TEE)" (German "vertrauenswürdige Ausführungsumgebung (TEE)", French "environnement d'exécution sécurisé (TEE)"). StrongBox: always kept; the descriptive "security chip" likewise follows the localized Android/AOSP documentation. Terms are added here when a new context needs one (M3).

## 7. Validation

### 7.1 Lint

`lintDebug` (part of the gate and of CI) already reports, with these default severities:

| Issue | Severity | Catches |
|---|---|---|
| `MissingTranslation` | error | a translatable key missing in `values-de-rDE/` |
| `ExtraTranslation` | fatal | a key in `values-de-rDE/` that is not in `values/` |
| `Untranslatable` | warning | a key that is `translatable="false"` in `values/` but present in a catalog folder; lint only warns, so the gate fails through `TranslationCatalogTest` (`everyRegisteredFolderHasExactlyTheTranslatableKeys`) |
| `MissingQuantity` | error | a German plural without a quantity German needs |
| `StringFormatInvalid`, `StringFormatMatches` | error | malformed placeholders, or a type mismatch between English and German |
| `Typos`, `UnusedQuantity`, `StringFormatCount` | warning | spelling, superfluous plural quantities, differing argument counts |

Errors fail the gate. New warnings on `values-de-rDE/` are fixed, or, if a warning is wrong (for example a correct German word flagged by `Typos`), left as is and named in the PR description. No lint baseline or suppression is added. The implementer additionally runs `lintRelease` once to confirm that the shared `locales_config.xml` with `ar-XB` raises nothing in release.

### 7.2 `TranslationCatalogTest` (T4)

`app/src/test/java/net/keltsch/keltkey/i18n/TranslationCatalogTest.kt`, JUnit 4. Paths are relative to the Gradle test working directory, the `app/` module directory (Gradle's default): `src/main/res/...`, `../i18n/TRANSLATION_KEYS.md`, `../i18n/LANGUAGES.md`. A missing file fails the test with its path.

Parsing (private helpers in the test file):

- **Resources:** `DocumentBuilderFactory` (namespace-unaware, external entities disabled) over each `strings.xml`; for each `<string>`/`<plurals>` child of `<resources>`: name, kind, `translatable` attribute, text (`getTextContent`, normalized per §6.2) or the `<item quantity>` texts.
- **Catalog:** lines of the sections `## Messages` (including its `###` subsections) and `## Non-translatable keys`, up to the next `## ` heading; a row is a line starting with `|` whose first cell is a backticked key; cells are split on unescaped `|`.
- **Registry:** rows of the table under `## Catalog folders` whose first cell is a backticked folder; columns 1 (folder) and 2 (tag).
- **Cell normalization:** after splitting, cells are trimmed; one enclosing pair of backticks is removed from key, *Value*, *Folder* and *BCP-47 tag* cells; a trailing `/` is removed from *Folder* cells (`values/` → `values`, `values-de-rDE/` → `values-de-rDE`); `\|` is unescaped to `|`. The messages table's *English text* cells are **not** in backticks and are compared as written (§6.2) after trimming and unescaping.
- **Placeholders:** regex `%(\d+\$)?[-#+ 0,(]*\d*(\.\d+)?[a-zA-Z]`, `%%` excluded; compared as **sets** of matched specifiers (a translation may use `%1$s` a different number of times than English, never drop or add one).

Tests:

| Test | Asserts |
|---|---|
| `catalogListsExactlyTheTranslatableKeys` | messages-table keys = translatable keys of `values/` (both directions reported) |
| `catalogListsExactlyTheNonTranslatableKeys` | non-translatable-section keys = `translatable="false"` keys of `values/`; every reason cell non-empty |
| `catalogTextsMatchTheResources` | each row's English text (and each non-translatable value) equals the normalized resource text |
| `everyRegisteredFolderHasExactlyTheTranslatableKeys` | for every registry folder except `values/`: its key set and kinds (`string`/`plurals`) = translatable keys of `values/` |
| `everyStringsFolderIsRegistered` | every `src/main/res/values*/strings.xml` folder is a registry row, and every registry row's folder exists |
| `folderAndTagAgree` | `values` ↔ `en-US`; `values-<l>-r<R>` ↔ `<l>-<R>`; `values-b+a+b+c` ↔ `a-b-c` |
| `translationsKeepThePlaceholders` | per translated `<string>`: placeholder set = English set; per plural: `other` set = English `other` set, every other quantity ⊆ it |
| `createEntryDescriptionFitsAndroidLimitInEveryFolder` | in every registry folder, `create_entry_description` (normalized, UTF-16 length) has at most 300 characters: `CreateEntry.Builder.setDescription` throws `IllegalArgumentException` above that, so every passkey creation would fail in that language |
| `localesConfigIsWellFormedAndCoversTheRegistry` | every tag in `xml/locales_config.xml` satisfies `Locale.forLanguageTag(t).toLanguageTag() == t` with a non-empty language; every registry tag is listed |

A failure message names the file, the test's rule and the offending keys, sorted, for example `values-de-rDE/strings.xml lacks [refresh_icon]; has extra [refresh]`. Nothing is logged at runtime; the test does not touch app code.

### 7.3 Gradle inputs (T5)

In `app/build.gradle.kts`, after the `room { }` block:

```kotlin
// TranslationCatalogTest reads the i18n catalog, the registry and the string resources; declare them
// so that a change to any of them re-runs the unit tests (.kiro/steering/keltkey-i18n.md).
val i18nFiles = files(
    rootProject.file("i18n/TRANSLATION_KEYS.md"),
    rootProject.file("i18n/LANGUAGES.md"),
    fileTree("src/main/res") { include("values*/strings.xml", "xml/locales_config.xml") },
)
tasks.withType<Test>().configureEach {
    inputs.files(i18nFiles).withPropertyName("i18nFiles").withPathSensitivity(PathSensitivity.RELATIVE)
}
```

### 7.4 What is checked by people

Register, button verb forms, quotation marks, terminology, the fit of composed strings and the German names of quoted Android labels cannot be checked mechanically. The translation is reviewed against the registry row and the catalog contexts; device check 84 confirms the quoted labels and the absence of truncation.

## 8. Registry format (`i18n/LANGUAGES.md`)

1. Short introduction: the registry lists the **catalog folders** that are maintained; `locales_config.xml` lists the **tags offered in the picker**, which may be more (further regions resolving to a folder) and includes the `ar-XB` pseudolocale, which has no folder.
2. `## Catalog folders` — table:

| Folder | BCP-47 tag | Resolves from | Register | Button verb form | Quotation marks | Regional rules |
|---|---|---|---|---|---|---|
| `values/` | `en-US` | `en` and every English region; every language without its own folder (default) | — (English has no formal/informal distinction) | Base verb, sentence case: "Cancel", "Delete now", "Show passkeys" | "…" (ASCII `\"…\"` in XML), nested '…' | US spelling; sentence case for labels and headings |
| `values-de-rDE/` | `de-DE` | `de`, `de-DE` and every other German region (`de-AT`, `de-CH`, `de-LU`, `de-LI`, `de-BE`, `de-IT`) while no other German folder exists (`de-AT` and `de` confirmed on a Pixel 7, device check 84) | Informal "du", as Android's German system UI (Settings `credman_limit_error_msg`: „Bevor du …“) | Infinitive: "Abbrechen", "Löschen", "Speichern", "Wiederherstellen"; Android standard labels "OK", "Weiter", "Zurück" (T8) | „…“, nested ‚…‘ | `ß` (not `ss`); spaced en dash " – " for parenthetical dashes; Android/Google German terminology ("Passkey", "Sicherheitsschlüssel", "Displaysperre") |

3. `## Pseudolocales` — `ar-XB` (listed in `locales_config.xml`, generated for debug builds, no folder, offered only with Developer options on) and `en-XA` (generated for debug builds, selectable only as system language).

## 9. Steering (`.kiro/steering/keltkey-i18n.md`)

Front matter as the other steering files:

```yaml
---
inclusion: auto
name: keltkey-i18n
description: Internationalization rules for KeltKey. Use when adding, changing, renaming or removing a user-visible string, when translating, or when adding a language or regional variant.
---
```

Outline:

1. **Files** — `values/strings.xml` (English source), one complete `values-<lang>-r<REGION>/strings.xml` per maintained variant, `i18n/TRANSLATION_KEYS.md`, `i18n/LANGUAGES.md`, `xml/locales_config.xml` (single file; `ar-XB` stays in it; no debug override), `TranslationCatalogTest`.
2. **Adding a New Language** — numbered steps: (1) choose the folder (T7) — always a complete folder, never a partial regional delta; (2) copy every translatable key of `values/strings.xml` with its section comments, none of the `translatable="false"` keys; (3) translate each key after reading its catalog context, following the registry's conventions and the guidelines below; (4) provide the plural quantities the language needs (CLDR); (5) add a registry row with every column; if the language already has a folder, check on a device which folder each remaining region resolves to and update the *Resolves from* column of both rows (§3.1); (6) add the folder's tag to `locales_config.xml`; add no other regional tag, because the picker offers every region of a listed language (§3.2, check 85); (7) add the language to the *Button Verb Forms* table; (8) add a term to the catalog's *Terms* section where a context was not enough; (9) run the gate; (10) record device checks in the feature's `device-test.md`: the variant as system language, its bare language, and the per-app picker.
3. **Modifying Existing Translation Keys** — "Whenever you add, rename, change or remove a string in `values/strings.xml`, you MUST update `i18n/TRANSLATION_KEYS.md` and every catalog folder of `i18n/LANGUAGES.md` in the same change. This applies to features, bugfixes and refactors." Table:

   | Change | `TRANSLATION_KEYS.md` | Every catalog folder |
   |---|---|---|
   | Add a key | Add a row (key, English text, context) in the matching section | Add the translation |
   | Rename a key | Update the key column | Rename the key, keep the translation |
   | Change the English text | Update the English text column; update the context if the meaning, placeholders or usage changed | Re-translate |
   | Change only where or how a text is used | Update the context | Check that the translation still fits |
   | Remove a key | Delete the row | Delete the entry |
   | Make a key non-translatable | Move the row to *Non-translatable keys* with its reason | Delete the entry |

   Plus: new key names are lowercase with underscore-separated prefixes (M2); a key may not be left untranslated (lint fails); `TranslationCatalogTest` and lint enforce the key sets.
4. **Translation Guidelines** (`##`, with the `###` subsections *Form of Address* and *Button Verb Forms* below, as in the template) — read the context first; keep every placeholder (`%1$s`, `%d`), reorder if the grammar needs, never drop or add one; keep emoji; never translate KeltKey, StrongBox, TEE, ES256, and keep the other proper nouns the context names; quoted UI labels use the wording of that UI in the target language (T9); CLDR plural quantities per language, keeping `%d` in every quantity unless the quantity stands for exactly one number; Android escaping (`\'`, `\"`, `&amp;`, `&lt;`, a leading `@` or `?` escaped, typographic quotes such as „“ « » need no escape); `translatable="false"` per §4's rule; locale quotation marks from the registry, French with non-breaking spaces inside « »; keep texts short where the context names a length limit.
   - **Form of Address** (`###`) — each language uses the form of address that Android's own system UI uses in that language; the registry row records it, verified against the localized Android UI, with a cited example string, when the row is added. German: informal "du". Regional variants that differ in address, such as European and Brazilian Portuguese, are separate folders, and each row records the form its own Android UI uses.
   - **Button Verb Forms** (`###`) — one form per language, never mixed; the table mirrors the registry's column:

     | Language | Convention | Examples |
     |---|---|---|
     | English | Base verb, sentence case | Cancel, Delete now, Show passkeys, Restore |
     | German | Infinitive (Android labels OK, Weiter, Zurück stay) | Abbrechen, Jetzt löschen, Passkeys anzeigen, Wiederherstellen |

5. **Pseudolocales** — `ar-XB` stays in the main `locales_config.xml`; never add `values-ar-rXB`; pseudolocale resources exist only in debug builds.
6. **Validation** — the gate (`keltkey-build-env.md`); what lint and `TranslationCatalogTest` catch; what needs human review (§7.4).

## 10. German conventions

The translation (111 keys) follows the registry row and these rules:

- **Address:** "du", the form Android's German system UI uses (Settings `credman_limit_error_msg` „Bevor du einen weiteren Dienst hinzufügen kannst, …“; CredentialManager „Mit Passkeys musst du …“), with lowercase "du/dich/dir/dein"; instructions in the du-imperative ("Tippe auf …", "Öffne …", "Wähle …"); headings and labels as nouns or infinitives.
- **Buttons:** infinitive (`delete` → "Löschen", `delete_now` → "Jetzt löschen", `restore` → "Wiederherstellen", `save` → "Speichern", `cancel` → "Abbrechen", `show_passkeys` → "Passkeys anzeigen", `open_passkey_settings` → "Passkey-Einstellungen öffnen", `edit_name` → "Namen bearbeiten", `refresh_icon` → "Websitesymbol aktualisieren"); `ok` "OK", `continue_button` "Weiter", `back` "Zurück" (T8).
- **Terminology:** "Passkey" (der, plural "Passkeys"), "Sicherheitsschlüssel", "Displaysperre" (PIN, Muster oder Passwort), "Passwortmanager", "Website", "sichere Hardware", "Sicherheitschip", "vertrauenswürdige Ausführungsumgebung (TEE)", "Attestierung"/"attestiert", one term per concept throughout.
- **Quoted Android labels** use the German Android wording (T9), taken from the German resources of AOSP `main`: „Bevorzugter Dienst“ and „Weitere Dienste“ (Settings `credman_chosen_app_title`, `credman_credentials`), „Speicherinhalt löschen“ (`clear_user_data_text`), „Einstellungen › Passwörter, Passkeys & Konten“ (`settings_label`, `account_dashboard_title_with_passkeys`), „Anders speichern“ (CredentialManager `string_more_options`). Check 84 compares them with the phone's German UI and the translation is corrected to what the phone shows. The Samsung path cannot be checked on the Pixel; it uses Samsung's German wording as far as known and is named in the PR as unverified.
- **Typography:** „…“ instead of `\"…\"`; " – " for the English em dash; "›" and "→" kept; `ß`.
- **Composed strings** are translated together: the countdown phrases ("in %d Tag" / "in %d Tagen", "in weniger als einer Stunde") must fit `explain_deleted`, `explain_deleted_broken`, `ghost_row_a11y` and after `label_scheduled_deletion`; `pill_a11y`, `name_*_a11y` and `explain_a11y` must read well around their inserted labels.
- **Never translated:** KeltKey, StrongBox, TEE, ES256; also kept: Android, Samsung, Bluetooth, webauthn.io, "Register" (webauthn.io's button), Credential Manager (T10).

## 11. Device test (written by the implementation step)

`device-test.md` holds three checks, numbered 84–86 (T13), on the Pixel with the debug build unless stated:

- **84 — German texts by locale resolution.** System language *Deutsch (Österreich)*: KeltKey shows the German texts on every screen (Welcome page after *Clear storage* of the dev app, Info page with all sections expanded, list, detail card, explanation and edit dialogs, Recently deleted, biometric prompt, KeltKey's entry in the passkey sheet). Separately, app language `de` without a region, set with `adb shell cmd locale set-app-locales net.keltsch.keltkey.dev --locales de` (the system picker offers only regional German): German texts again. Also: the quoted Android labels match the German system UI, the address is "du", and no German text is truncated or overflows.
- **85 — Per-app language picker.** Settings → Apps → KeltKey Dev → Language offers English and Deutsch (with their regions) and no other language (apart from `ar-XB`, check 86); switching between them while KeltKey is open changes its texts, including KeltKey's texts in the passkey sheets and the biometric prompt on a registration and a sign-in at webauthn.io.
- **86 — `ar-XB` only for developers.** Debug build. Developer options on (then reboot): the picker offers `ar-XB`, and choosing it shows mirrored pseudo-text. Developer options off, system and app languages not a pseudolocale, reboot: `ar-XB` is not offered. The release build is not checked on a device: its behaviour follows from the build-side evidence — `aapt2 dump configurations` shows `ar-rXB`/`en-rXA` in the debug APK and in no release APK, part of the implementation's verification — and from the picker filtering of §3.3.

## 12. Error handling and invariants

This feature adds no runtime code path. The failure modes are build-time or resource-resolution behaviour:

| Failure | Detected by | Recoverable? | Outcome |
|---|---|---|---|
| A translatable key missing in a catalog folder | lint `MissingTranslation` | fixed before merge | gate fails; if it ever shipped, Android falls back to the English text of that key, no log |
| Extra key in a catalog folder | lint `ExtraTranslation` (fatal) | fixed before merge | gate fails |
| Non-translatable key in a catalog folder | `TranslationCatalogTest` (lint only warns `Untranslatable`) | fixed before merge | `testDebugUnitTest` fails with the offending keys |
| Placeholder dropped, added or malformed | `TranslationCatalogTest`, lint `StringFormat*` | fixed before merge | gate fails; if shipped, `getString` could throw `MissingFormatArgumentException` — fatal at runtime, which is why it is enforced at build time |
| Unescaped apostrophe or quote, malformed XML | aapt2 resource compilation | fixed before merge | `assembleDebug` fails with the file and line |
| Catalog or registry out of sync with the resources | `TranslationCatalogTest` | fixed before merge | `testDebugUnitTest` fails with the differing keys |
| Malformed tag in `locales_config.xml` | `TranslationCatalogTest` | fixed before merge | gate fails (Android would otherwise reject the LocaleConfig and show no picker) |
| Wrong register, verb form, term or quoted label | review per §7.4, check 84 | fixed in the PR | no automatic detection |

| Invariant | Owner | Why there |
|---|---|---|
| Catalog folder key set = translatable keys of `values/` | `TranslationCatalogTest` (lint `MissingTranslation`/`ExtraTranslation` cover missing and extra keys) | only the test fails on a non-translatable key in a catalog folder; lint adds Android's resource rules and already runs in CI |
| Catalog key sets and English texts = `values/strings.xml` | `TranslationCatalogTest` | only a project-specific test can read the Markdown catalog |
| Placeholders kept | `TranslationCatalogTest` + lint | lint checks types; the test checks that no placeholder is dropped |
| Registry ↔ folders ↔ `locales_config.xml` | `TranslationCatalogTest` | project-specific files |
| Pseudolocales hidden from users | the Android Settings app (`LocaleStore`) | platform behaviour, verified in §3.3 and check 86 |
| Same change updates catalog and translations | steering, enforced by the gate | the gate fails otherwise |

## 13. Testability

- **Unit (JVM):** `TranslationCatalogTest` (§7.2) — runs in `testDebugUnitTest` and CI without a device.
- **Static:** lint (§7.1); aapt2 resource compilation; `aapt2 dump configurations` on both APKs.
- **Device:** checks 84–86 (§11). There is no Compose UI test infrastructure; locale resolution and the picker are platform behaviour and are verified on the phone.

## 14. Files

| File | Change |
|---|---|
| `app/src/main/res/values/strings.xml` | header comment (T12); `translatable="false"` on the six keys of §4; `name_error_too_long` becomes a `<plurals>` (T11); the English wording of the keys of M11 (§15) |
| `app/src/main/java/net/keltsch/keltkey/ui/onboarding/InfoParts.kt` | `welcome_lose_access` with the app name (T11) |
| `app/src/main/java/net/keltsch/keltkey/ui/credentials/DisplayNameDialog.kt` | `pluralStringResource` for `name_error_too_long` (T11) |
| `app/src/main/java/net/keltsch/keltkey/ui/credentials/CredentialDetailScreen.kt` | sign counter via `NumberFormat` of the configuration's locale (T11) |
| `app/src/main/res/values-de-rDE/strings.xml` | new: 111 German keys |
| `app/src/debug/res/values/strings.xml` | `translatable="false"` on `app_name` |
| `app/src/main/res/xml/locales_config.xml` | `en-US`, `de-DE`, `ar-XB`; new comment (§2) |
| `app/src/debug/res/xml/locales_config.xml` | deleted |
| `app/build.gradle.kts` | test inputs (§7.3); pseudolocale comment (§2) |
| `app/src/test/java/net/keltsch/keltkey/i18n/TranslationCatalogTest.kt` | new (§7.2) |
| `i18n/TRANSLATION_KEYS.md`, `i18n/LANGUAGES.md` | new (§6, §8) |
| `.kiro/steering/keltkey-i18n.md` | new (§9) |
| `README.md` | section *Translations* with links to `i18n/` and the steering (T14); checks 84–86 in *Maintainer-verified checks* (T13) |
| `ROADMAP.md` | item 6 *Translations* (T14) |
| `.kiro/specs/i18n/tasks.md`, `device-test.md` | written by the implementation step |

## 15. Safety-relevant wording (M11)

| Key | English | German |
|---|---|---|
| `create_entry_description` | KeltKey creates and stores the passkey in this phone's secure hardware. It cannot be copied, synced or backed up. Be sure to also register a passkey on another device. | KeltKey erzeugt und speichert den Passkey in der sicheren Hardware dieses Smartphones. Er lässt sich nicht kopieren, synchronisieren oder sichern. Registriere unbedingt auch einen Passkey auf einem weiteren Gerät. |
| `search_hint` | Filter passkeys | Passkeys filtern |
| `search_clear` | Clear filter | Filter löschen |
| `attestation_explanation_turn_off` | … %1$s then no longer behaves exactly like a physical security key, because it no longer offers attestation. If a site rejects the registration because of this, … | … %1$s verhält sich dann nicht mehr genau wie ein physischer Sicherheitsschlüssel, weil es keine Attestierung mehr anbietet. Lehnt eine Website deshalb die Registrierung ab, … |
| `welcome_lose_access` | %1$s behaves like a physical security key: if it is reset or the phone is lost, you lose access to every passkey in it. | %1$s verhält sich wie ein physischer Sicherheitsschlüssel: Wird es zurückgesetzt oder geht das Smartphone verloren, verlierst du den Zugriff auf alle Passkeys darin. |
| `welcome_reset` (first sentence) | However, %1$s is easier to reset by accident than a physical key. | Dabei lässt sich %1$s leichter versehentlich zurücksetzen als ein physischer Schlüssel. |
| `welcome_confirm` | I register another security key with every app and website for which I use %1$s, and I do not rely on %1$s alone | Ich registriere bei allen Apps und Websites, für die ich %1$s verwende, auch einen weiteren Sicherheitsschlüssel und verlasse mich nicht allein auf %1$s |
| `error_welcome_not_accepted` | Before you create a passkey, open KeltKey and confirm that you also register another security key. | Bevor du einen Passkey erstellst, öffne KeltKey und bestätige, dass du auch einen weiteren Sicherheitsschlüssel registrierst. |
| `explain_strongbox`, `explain_tee`, `explain_unknown_secure` | … and cannot be copied out, not even by KeltKey. | … und lässt sich nicht herauskopieren, auch nicht von KeltKey. |
| `attestation_tag_none` | none (translatable) | keine |

**`create_entry_description` limit.** Android's `CreateEntry.Builder.setDescription` rejects descriptions longer than 300 characters with an `IllegalArgumentException`, so creating any passkey would fail in that language. Every translation stays within 300 characters (English 167, German 213); `TranslationCatalogTest` enforces it (§7.2) and the catalog context states it.

