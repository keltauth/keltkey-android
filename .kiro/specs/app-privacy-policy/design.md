# KeltKey — Design: the app privacy policy inside the app

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [build environment](../../steering/keltkey-build-env.md) · [Info tabs design](../setup-settings-info-tabs/design.md) ("setup-settings-info-tabs M*n*")

**Citation style.** This spec's maintainer decisions are **M1–M11**, its technical decisions **T1–T11**. Decisions of
earlier specs are always qualified.

## 0. Decision log (authority)

### Maintainer decisions

| # | Decision | Overrules |
|---|---|---|
| M1 | **The full policy is bundled in the app, in every catalog folder; no link to the website.** The app's network requests stay `assetlinks.json` and site icons. | — |
| M2 | **The text is keltweb `main` at `cb450d9`, copied, not rewritten or retranslated** (except the texts of M13). Only the `text` field of each entry is copied. The 33 `app_privacy_*` ids, `notice_binding`, `notice_ai` and `footer_legal_label`. | — |
| M3 | **Key names.** The 33 policy texts keep their website ids as app keys. New keys: `info_legal_heading` (from `footer_legal_label`), `app_privacy_notice_ai` (from `notice_ai`), `app_privacy_notice_binding_start`, `app_privacy_notice_binding_link`, `app_privacy_notice_binding_end` (from `notice_binding`) and `app_privacy_notice_binding_show`. | — |
| M4 | **Markup mapping.** `<strong>` → `<b>`, `<em>` → `<i>`, `<a href="…">` → `<a href="…">`, `<br>` → `\n`; `<code>` is dropped and its content stays as plain text. The list items stay separate keys, and each item's bold lead (`<strong>…</strong>`) becomes its own subheading key without its final period (`app_privacy_network_assetlinks_heading`, `app_privacy_network_icons_heading`); Part 2 shows them as `h3`. The app reads the strings with `stringResource`, which drops the tags: no HTML or span rendering, no tappable link. | — |
| M5 | **The Legal block.** At the end of the Info page's *KeltKey* tab: a plain heading *Legal* styled like *Passkeys* and *Codes* (`InfoHeading`), then the copyright line, a collapsed section titled `info_privacy_heading` ("Privacy policy"), and the collapsed *Open-source licenses* section. The new section is an `InfoSection` whose expansion is kept like the others (`rememberSaveable`). | setup-settings-info-tabs **M10** and **M27**, as far as they end the *KeltKey* tab directly below the *Codes* block with the copyright line and *Open-source licenses* |
| M6 | **The section's content:** the notices, then `app_privacy_intro`, the policy's headings and paragraphs, ending with `app_privacy_updated`. The collapsed section's title is `info_privacy_heading` ("Privacy policy"): the app has one privacy policy only, so the title does not name the app; `app_privacy_intro`, with which the body starts, does. `app_privacy_heading` stays in every folder for keltweb's page title (Part 2) and is not shown in the app. | — |
| M7 | **The binding notice is three strings plus a button.** `notice_binding` is split at its link token `<a href="binding:">…</a>` into the text before the link, the link words and the text after the link, in every folder. The app shows the three joined as one sentence, with a button labelled by the new string `app_privacy_notice_binding_show` ("Show German version"), translated into all 35 folders. The website (Part 2) joins the three and makes `_link` the link; it does not use `_show`. | — |
| M8 | **Notices.** On `de-DE` (and on the German screen) no notice at all: at the top of the text a notice about the German version is irritating. On every other locale (`de-CH` included) the binding notice, the button and the AI notice. The website keeps its notice on `de-de`, where it stands at the end of the page. | — |
| M9 | **The German screen.** *Show German version* opens the German (Germany) policy on its own full screen: top bar with a back arrow (`back`) and the German section title "Datenschutzerklärung" as title. System back returns to the Info tab with its scroll and expansion state unchanged. The German text comes from `values-de-rDE` through a German-locale context (`createConfigurationContext`), regardless of the device locale. | — |
| M10 | **The German screen is left to right on every locale, and its text is marked as German** so that TalkBack reads it with a German voice. | — |
| M11 | **Catalog contexts are copied from keltweb's `i18n/WEBSITE_TEXTS.md`.** Only the parts that describe the website position (anchors, `h2`, browser tab title, "a visitor from Google Play lands here", "never shown" / `aria-label`) are reworded; meaning, terms and **App wording:** hints carry over. `info_legal_heading`'s context describes a visible section heading. | — |

### Technical decisions

| # | Decision | Where |
|---|---|---|
| T1 | **Policy headings use `titleMedium` with heading semantics** (`PolicyHeading`), one step below the section header's `titleLarge`, the same on the German screen. | §3.2 |
| T2 | **A space at the start or end of a binding part is written `\u0020`.** aapt2 trims unescaped leading and trailing whitespace; `\u0020` survives. No quoted strings. | §2.4 |
| T3 | **The copied strings are generated by a script and checked against the compiled APK by a second, independent script**, both agent artifacts under `.agents/`. | §2.3, §5 |
| T4 | **An empty binding part is an empty element and needs no special handling.** None occurs at `cb450d9`. | §2.4 |
| T5 | **The German texts come from a `Resources` of a context with `Locale.GERMANY`, provided through `LocalResources`**, so the shared composables read them with `stringResource`. | §3.4 |
| T6 | **"German version shown" is decided by comparing texts:** the notices (binding notice, button, AI notice) are hidden exactly when every policy text the app shows equals the text of `values-de-rDE`. | §3.3 |
| T7 | **German marking for TalkBack through `SpanStyle(localeList = LocaleList("de-DE"))` on every German text**, which Compose passes to accessibility as a `LocaleSpan`. Known limitation: TalkBack reads the texts with the voice of the app's language anyway (device check 264 (a), (d)); `TextView`s with a `LocaleSpan` behaved the same (experiment, PR #3, closed), so the voice choice lies with TalkBack, not with the form of the marking. | §3.6 |
| T8 | **The two list items are a subheading (`titleSmall` with heading semantics, like "MIT License · KeltKey") and a paragraph each, not indented and not numbered.** | §3.2 |
| T9 | **The German screen is a state of `InfoScreen`**, not a new `AppScreen`: `InfoScreen` stays composed, so its scroll states and expansion flags survive. | §3.5 |
| T10 | **The copy check compares with `aapt2 dump resources` of the debug APK**, the strings as they ship. | §5 |
| T11 | **All new keys form one new group at the end of every `strings.xml`** and one new catalog section. | §2.1 |
| T12 | **The policy body uses `bodyMedium`, like the open-source licenses' lines**, so the two sections of the Legal block look alike; the notices and "Last updated" keep `bodyMedium` in `onSurfaceVariant`, and the heading *Changes* takes that colour too (`PolicySection.muted`). | §3.2 |
| M12 | **The policy's structure** (maintainer review): Developer; The essentials; Data on your phone (two paragraphs, then the subheadings Passkey data, Code data, Settings and other app data, Backup and deletion); Network connections (Checking an app, Site icons); Passkeys (two paragraphs, then Attestation, Android and Google services); TOTP codes (three paragraphs, then Camera and pictures); System log; Changes. Attestation and Android and Google services concern passkeys only, Camera and pictures TOTP codes only, so they are subheadings there. `app_privacy_phone_keys` is split at its four line breaks into `app_privacy_phone_only`, `app_privacy_phone_passkeys`, `app_privacy_phone_codes`, `app_privacy_phone_settings` and `app_privacy_phone_chip`; `_chip` moves up to follow `_only`. The four subheadings of *Data on your phone* are new texts (`app_privacy_phone_passkeys_heading`, `_codes_heading`, `_settings_heading`, `_deletion_heading`), written per folder from its existing terms; "Code data" is short on purpose, its paragraph names TOTP codes. No wording of the reviewed text changes; "Last updated" stays. Part 2 gives the website the same structure (`h3` for every subheading). | — |
| M13 | **Reworded texts** (maintainer review; the only wording changes to the text of keltweb `cb450d9`, in all 35 folders): `app_privacy_short` "KeltKey uses no server of its own, so there are no KeltKey accounts either. The app contains no analytics, no advertising and no third-party tracking or crash reporting. The developer receives no data from the app." ("has" fitted none of the items: the server is not run, KeltKey accounts do not exist, the rest is not built in); `app_privacy_phone_only` active, "KeltKey stores your passkeys and TOTP codes only on your phone."; `app_privacy_phone_passkeys` and `app_privacy_phone_codes` "For a passkey / For a TOTP code, KeltKey stores the following data on your phone, outside StrongBox or the TEE: …" (KeltKey named instead of "it", "on your phone" in every part; "outside StrongBox or the TEE" leaves the key out without claiming KeltKey stores it, and keeps the fixed term *StrongBox or TEE*; "or" after "outside" means in neither), and "the same three dates as for a passkey"; `app_privacy_updated` November 20, 2026, the date of this change; the headings `app_privacy_passkeys_heading` "How KeltKey handles passkeys" and `app_privacy_secrets_heading` "How KeltKey handles codes" (German „Umgang mit Passkeys“, „Umgang mit Codes“), so they no longer repeat *Passkey data* and *Code data* and name what the sections describe; "Code handling" was avoided, it reads as program code; `app_privacy_phone_backup` adds that uninstalling or *Clear storage* also deletes the keys in StrongBox or the TEE, that nobody can restore them, not even the developer, and that the user should keep another way to sign in to every account (German „… und mit ihnen die Schlüssel in StrongBox oder der TEE. Niemand kann sie wiederherstellen, auch nicht der Entwickler. Sorge deshalb dafür, dass du dich bei jedem Konto, das du mit KeltKey nutzt, auch anders anmelden kannst.“); `app_privacy_attestation_chain` makes the certificate chain depend on the switch "Send attestation when a site asks for it" (its full label, quoted as in T15) being on in KeltKey's Settings tab, and says "otherwise it does not send it" (German „sonst nicht“; languages that had "sends nothing" corrected, because the passkey itself is still sent) and on the creation of the passkey, without naming its default (the maintainer plans to change it), and says "the chain" instead of "it"; `app_privacy_attestation_linkable` says "sites that receive attestation" and "turning the setting off" without repeating the label (German „Ist im Tab „Einstellungen“ von KeltKey die Option „Attestierung senden, wenn eine Website danach fragt“ aktiviert, … sonst nicht.“, „Wenn du die Option deaktivierst, …“); `app_privacy_phone_trash` and `app_privacy_network_icons` quote their labels (T15); `app_privacy_secrets_clipboard` starts "Only the one-time code KeltKey shows can be copied. It is valid for a short time only and does not reveal the secret key." and says "one-time code" instead of "code", and `app_privacy_secrets_screenshots` "while a one-time code is shown", because "code" also names the TOTP code whose secret key the sentence before says is never put on the clipboard (German „Kopieren kannst du nur den Einmalcode, den KeltKey anzeigt. Er gilt nur kurze Zeit und verrät den geheimen Schlüssel nicht. …“, „Solange ein Einmalcode angezeigt wird, sind Screenshots blockiert.“). German: „KeltKey nutzt keinen eigenen Server, daher gibt es auch keine KeltKey-Konten. Die App enthält keine Nutzungsanalyse und keine Werbung und weder Tracking noch Absturzberichte von Drittanbietern. Der Entwickler erhält keine Daten aus der App.“, „KeltKey speichert deine Passkeys und TOTP-Codes nur auf deinem Smartphone.“, „Zu einem Passkey / Zu einem TOTP-Code speichert KeltKey folgende Daten auf deinem Smartphone, außerhalb von StrongBox oder der TEE: …“, „… und dieselben drei Zeitpunkte wie bei einem Passkey.“, „Zuletzt aktualisiert: 20. November 2026“. Part 2 takes the new wording from the app. | — |
| T15 | **Labels are quoted, not italic** (maintainer review; the app sets the standard, the website follows): every `<i>` of the policy (*Clear storage*, *Delete now*, *Download the icon*, the attestation switch) became the folder's quotation marks from `LANGUAGES.md`, as the app's other texts quote labels; tab names are marked as the app marks them per language (English "KeltKey's Settings tab", German „im Tab „Einstellungen““). The policy keeps M4's plain `stringResource`, with no span rendering. | §3.2 |
| T14 | **A `HorizontalDivider` closes the notice block**, inside the same condition, so it goes with the notices (the website draws a line under its notices too). | §3.3 |
| T13 | **`app_privacy_heading` carries `tools:ignore="UnusedResources"` in `values/strings.xml`**: the app no longer shows it, keltweb reads it. | §2.1 |

## 1. Overview

The change adds 50 translatable strings to all 35 catalog folders, a composable `PrivacyPolicyBody` that lays out the
policy from them, the Legal block at the end of the *KeltKey* tab, and a German screen inside `InfoScreen`. There is
no new dependency, no network code, no data and no schema change. The technology stack is the app's: Kotlin, Jetpack
Compose with Material 3 (Compose BOM `2026.09.00`, `compose-ui` 1.12.1), Android resources compiled by AGP 9.4.1
(aapt2 37.0.0), JVM unit tests with JUnit 4. The two agent scripts (§2.3, §5) are Python 3 with the standard library
only and are not committed.

## 2. Strings

### 2.1 Keys, order and grouping

All 50 keys are translatable and form one group at the end of `values/strings.xml`, after `license_name_version`, with
the comment `<!-- Legal block and app privacy policy (app-privacy-policy §2) -->`. Every catalog folder gets the same
group with the same comment at its end, as `keltkey-i18n.md` requires. The order is the display order:

1. `info_legal_heading`
2. `info_privacy_heading`, `app_privacy_heading`
3. `app_privacy_notice_binding_start`, `app_privacy_notice_binding_link`, `app_privacy_notice_binding_end`,
   `app_privacy_notice_binding_show`, `app_privacy_notice_ai`
4. the other 32 policy texts in the order of the `app-privacy` page in keltweb's `gen/pages.mjs`, from
   `app_privacy_intro` to `app_privacy_updated` (§2.2).

The catalog's *Messages* then hold 378 translatable keys (363 `<string>`, 15 `<plurals>`); the 12 non-translatable keys
are unchanged. The base is counted from `values/strings.xml` at `d9bd4c9` (325 `<string>`, 12 of them
`translatable="false"`, and 15 `<plurals>`: 328 translatable keys, which the *Messages* tables hold as 328 rows); the
catalog's count line, "324 (309 `<string>`)", is stale and is replaced, not added to.

### 2.2 Website id → app key

Part 2 relies on this table. "Text" is the role in the app. The order below is the display order of M12; it differs from the website at `cb450d9`, which Part 2 adapts.

| Website id (keltweb `cb450d9`) | App key | Text |
|---|---|---|
| `footer_legal_label` | `info_legal_heading` | Heading *Legal* of the Legal block (copied once; keltweb keeps its own `footer_legal_label`) |
| `notice_binding` | `app_privacy_notice_binding_start` + `app_privacy_notice_binding_link` + `app_privacy_notice_binding_end` | Binding notice: text before `<a href="binding:">`, the link words, the text after `</a>` |
| — | `app_privacy_notice_binding_show` | Button *Show German version* (app only) |
| `notice_ai` | `app_privacy_notice_ai` | AI notice |
| — | `info_privacy_heading` | Section title *Privacy policy*; German screen title (app only; translations from keltweb's *privacy policy* term) |
| `app_privacy_heading` | `app_privacy_heading` | Not shown in the app; keltweb's page title |
| `app_privacy_intro` | `app_privacy_intro` | Paragraph |
| `app_privacy_responsible_heading` | `app_privacy_responsible_heading` | Heading |
| `app_privacy_responsible` | `app_privacy_responsible` | Paragraph |
| `app_privacy_short_heading` | `app_privacy_short_heading` | Heading |
| `app_privacy_short` | `app_privacy_short` | Paragraph |
| `app_privacy_phone_heading` | `app_privacy_phone_heading` | Heading |
| `app_privacy_phone_keys` line 1 | `app_privacy_phone_only` | Paragraph |
| `app_privacy_phone_keys` line 5 | `app_privacy_phone_chip` | Paragraph |
| — | `app_privacy_phone_passkeys_heading` | Subheading *Passkey data* (new) |
| `app_privacy_phone_keys` line 2 | `app_privacy_phone_passkeys` | Paragraph |
| — | `app_privacy_phone_codes_heading` | Subheading *Code data* (new) |
| `app_privacy_phone_keys` line 3 | `app_privacy_phone_codes` | Paragraph |
| — | `app_privacy_phone_settings_heading` | Subheading *Settings and other app data* (new) |
| `app_privacy_phone_keys` line 4 | `app_privacy_phone_settings` | Paragraph |
| — | `app_privacy_phone_deletion_heading` | Subheading *Backup and deletion* (new) |
| `app_privacy_phone_backup` | `app_privacy_phone_backup` | Paragraph |
| `app_privacy_phone_trash` | `app_privacy_phone_trash` | Paragraph |
| `app_privacy_network_heading` | `app_privacy_network_heading` | Heading |
| `app_privacy_network_intro` | `app_privacy_network_intro` | Paragraph |
| `app_privacy_network_assetlinks` (bold lead) | `app_privacy_network_assetlinks_heading` | Subheading 1, without the final period |
| `app_privacy_network_assetlinks` (rest) | `app_privacy_network_assetlinks` | Paragraph |
| `app_privacy_network_icons` (bold lead) | `app_privacy_network_icons_heading` | Subheading 2, without the final period |
| `app_privacy_network_icons` (rest) | `app_privacy_network_icons` | Paragraph |
| `app_privacy_network_site` | `app_privacy_network_site` | Paragraph |
| `app_privacy_passkeys_heading` | `app_privacy_passkeys_heading` | Heading |
| `app_privacy_passkeys_key` | `app_privacy_passkeys_key` | Paragraph |
| `app_privacy_passkeys_counter` | `app_privacy_passkeys_counter` | Paragraph |
| `app_privacy_attestation_heading` | `app_privacy_attestation_heading` | Subheading under *How KeltKey handles passkeys* |
| `app_privacy_attestation_chain` | `app_privacy_attestation_chain` | Paragraph |
| `app_privacy_attestation_linkable` | `app_privacy_attestation_linkable` | Paragraph |
| `app_privacy_android_heading` | `app_privacy_android_heading` | Subheading under *How KeltKey handles passkeys* |
| `app_privacy_android` | `app_privacy_android` | Paragraph |
| `app_privacy_secrets_heading` | `app_privacy_secrets_heading` | Heading |
| `app_privacy_secrets_never` | `app_privacy_secrets_never` | Paragraph |
| `app_privacy_secrets_clipboard` | `app_privacy_secrets_clipboard` | Paragraph |
| `app_privacy_secrets_screenshots` | `app_privacy_secrets_screenshots` | Paragraph |
| `app_privacy_camera_heading` | `app_privacy_camera_heading` | Subheading under *How KeltKey handles codes* |
| `app_privacy_camera` | `app_privacy_camera` | Paragraph |
| `app_privacy_log_heading` | `app_privacy_log_heading` | Heading |
| `app_privacy_log` | `app_privacy_log` | Paragraph |
| `app_privacy_changes_heading` | `app_privacy_changes_heading` | Heading |
| `app_privacy_updated` | `app_privacy_updated` | Last line, muted |

The keltweb folder names (`texts/values-<folder>.json`) are the app's `res/values-*` names; `texts/values.json` is
`values/`. Its entries are plain strings, the others `{ "text": …, "source": … }`.

### 2.3 Markup and escaping (for Part 2's reader)

The copy script `.agents/tasks/app-privacy-policy/copy-texts.py` writes each entry on one line as
`<string name="…">…</string>`, from the keltweb text, in this order:

1. **Tags:** `<strong>` / `</strong>` → `<b>` / `</b>`; `<em>` / `</em>` → `<i>` / `</i>`; `<a href="X">` and
   `</a>` unchanged (the hrefs at `cb450d9` are `mailto:{contact}` and `https://policies.google.com/privacy`);
   `<br>` → the two characters `\n`; `<code>` and `</code>` removed, their content kept. No other tag occurs (keltweb's
   `checkFragment` allows no other), and no element nests in another one in the 36 copied ids.
2. **Entities:** `&amp;`, `&lt;` and `&gt;` stay as written; they are valid XML (`assetlinks` has `&lt;site&gt;`).
3. **Android escapes in character data** (outside tags): `\` → `\\`, ASCII `'` → `\'`, ASCII `"` → `\"` (the Hebrew
   `app_privacy_attestation_linkable` has one pair), a leading `@` or `?` → `\@` / `\?` (none occurs). Typographic quotes,
   no-break spaces (U+00A0, U+202F) and direction marks stay literal characters.
4. **Binding parts:** a space at the start or end of `_start` or `_end` is written `\u0020` (T2).

No text contains `%`, a tab, a line break or two spaces in a row, so aapt2's whitespace collapsing and format checks do
not change anything; the check of §5 would fail if they did. No string is written in double quotes.

For Part 2's reader the Android side therefore uses exactly: the elements `<b>`, `<i>`, `<a href="…">`; the escapes
`\n`, `\'`, `\"`, `\\`, `\u0020`; the entities `&amp;`, `&lt;`, `&gt;`; literal Unicode otherwise. Mapping back:
`<b>` → `<strong>`, `<i>` → `<em>`, `<a href>` → `<a href>`, `\n` → `<br>`. The binding notice is
`_start + '<a href="binding:">' + _link + '</a>' + _end`.

### 2.4 The binding notice parts (T2, T4)

aapt2 37.0.0 trims unescaped whitespace at both ends of a value: `<string name="s">Only the </string>` compiles to
"Only the", while `Only the\u0020` and `"Only the "` compile to "Only the " (checked with `aapt2 compile`, `link` and
`dump resources` on a test resource). `\u0020` is chosen over a quoted string because the catalog test's `normalize`
keeps the escape as written, so the catalog shows `Only the\u0020` and the boundary space stays visible to translators,
the way `\n` is shown; a quoted string would show its quote characters in the catalog cell.

English: `_start` = `Only the\u0020`, `_link` = `German version`, `_end` = `\u0020of this privacy policy is legally
binding.` Japanese and Chinese have no boundary space (`このプライバシー ポリシーは、` · `ドイツ語版` · `のみが法的拘束力を持ちます。`).

At `cb450d9` every one of the 35 folders has text before and after the link. An empty part would be written
`<string name="…"></string>`: aapt2 compiles it to "" (checked), `TranslationCatalogTest` compares "" with an empty
catalog cell and checks only key sets in the folders, and lint's `MissingTranslation` counts keys, not values. The join
in the app (§3.3) and the check (§5) handle "" without a special case, so the design needs no rule beyond writing the
empty element.

### 2.5 `app_privacy_notice_binding_show`

English "Show German version". Each folder translates it in its button verb form (`keltkey-i18n.md`, *Button Verb
Forms*). It names the version with the same term as its `app_privacy_notice_binding_link`, in the grammatical form the
button phrase needs (Polish „Pokaż niemiecką wersję“ for „niemiecka wersja“; Hungarian „Német változat megjelenítése“
for „német változata“), so the button names what the notice names (German folders: "Deutsche Fassung (Deutschland)
anzeigen"). `values-de-rDE` needs the key although
it never shows the button (lint `MissingTranslation`). Short: it is a button label.

### 2.6 Catalog (`i18n/TRANSLATION_KEYS.md`)

- **New section** `### Legal block and app privacy policy` at the end of *Messages*, before `## Non-translatable keys`,
  with the 50 rows in the order of §2.1. A short paragraph above the table says: the texts are the reviewed app privacy
  policy, copied from keltweb `cb450d9`; keltweb will generate its page `/<url>/app-privacy/` from them, so the
  `<b>`, `<i>` and `<a href>` markup stays in the resources; the app shows no links, and labels are quoted (T15); a change of a text is a new
  version of the policy.
- **English text column:** the resource text as `TranslationCatalogTest.catalogTextsMatchTheResources` reads it, i.e.
  the XML text content with the tags removed, Android's `\'`, `\"`, `\\` unescaped, `\n` and `\u0020` written as
  typed, `|` as `\|`. For example `app_privacy_network_assetlinks` reads "Checking an app. When an app … downloads the
  file https://<site>/.well-known/assetlinks.json from that site …".
- **Contexts:** copied from `WEBSITE_TEXTS.md` at `cb450d9` (M11). Rewording rules: "Section heading (anchor `x`)" →
  "Heading of a part of the policy, shown in the expanded section `app_privacy_heading` and on the German screen";
  "Page heading and browser tab title …", "A visitor from Google Play lands here first" → the section title and the
  German screen's title, which labels the section as a privacy policy as Google Play requires; "in the footer … above
  the footer links" → "at the start of the policy"; "the generator drops the link in `de-de`" → "on the German version
  the button is not shown"; "app Terms: X" → "Terms: X"; a reference to the inline markup states that the app does not
  show it and Part 2's page does. Each binding part's context says that the three parts form one sentence in the order
  `_start`, `_link`, `_end`, that `_link` holds the words naming the German version (the website's link), and that a
  boundary space is `\u0020`; it keeps the website's German rule („Rechtsverbindlich ist nur die deutsche Fassung
  (Deutschland) dieser Datenschutzerklärung.“, also in `values-de-rCH`). The contexts of the three binding parts and of
  `app_privacy_notice_ai` add: "After Part 2, keltweb also shows this notice on its website privacy page; a change here
  changes both pages." `app_privacy_notice_binding_show`'s context states the rule of §2.5: a button label in the
  folder's button verb form, naming the version with the same term as `app_privacy_notice_binding_link`, in the
  grammatical form the button phrase needs (Polish „Pokaż niemiecką wersję“ for „niemiecka wersja“), shown whenever the
  section shows a version other than `values-de-rDE`, and not used by the website. `info_legal_heading`: "Heading of the Legal
  block at the end of the Info page's *KeltKey* tab, above the copyright line, *Privacy policy* and
  *Open-source licenses*. Plain heading (TalkBack: heading), styled like `nav_passkeys` there. A short word naming
  legal information (German „Rechtliches“), not 'law'."
- **Terms:** three rows copied from keltweb's *Terms*, reworded for the app: *privacy policy* (the app's privacy policy;
  its key list becomes `info_privacy_heading`, `app_privacy_heading`, the binding parts, `app_privacy_android`), *AI* (`app_privacy_notice_ai`),
  *date* (`app_privacy_updated`), each with its *Per folder* list unchanged.
- **Introduction:** the count line becomes "Currently 378 translatable keys (363 `<string>`, 15 `<plurals>`) and 12
  non-translatable keys." (counted from `values/strings.xml`, §2.1); the *Columns* paragraph adds "`\u0020` for a space at the start or end of a text".
- **Changed usage of existing keys** (per the sync rule, context only): `back` (also the German screen, where it returns
  to the Info page); `section_collapsed`, `section_expanded`, `section_show`, `section_hide` (the Info page's sections
  include *Privacy policy*); `info_licenses_heading` (last section of the Legal block, below *Privacy
  policy*). Their translations stay. `copyright_holder` is non-translatable: in *Non-translatable keys*,
  append to its *Reason* cell "Shown under the heading `info_legal_heading` at the end of the Info page's *KeltKey* tab."

## 3. UI

### 3.1 The Legal block (`InfoScreen.kt`)

The *KeltKey* tab's last items become one block, replacing the copyright `Text` and the licenses `InfoSection`:

```kotlin
// The Legal block, the end of the tab (app-privacy-policy M5).
Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    InfoHeading(stringResource(R.string.info_legal_heading))
    Text(stringResource(R.string.license_entry, stringResource(R.string.copyright_holder), stringResource(R.string.mit_license)),
        style = MaterialTheme.typography.bodyMedium)
    InfoSection(stringResource(R.string.info_privacy_heading), privacyExpanded, { privacyExpanded = !privacyExpanded }) {
        PrivacyPolicyBody(onShowGerman = { germanShown = true })
    }
    InfoSection(stringResource(R.string.info_licenses_heading), licensesExpanded, { licensesExpanded = !licensesExpanded }) {
        LicensesContent(licenses)
    }
}
```

`privacyExpanded` and `germanShown` are `rememberSaveable { mutableStateOf(false) }` next to `licensesExpanded`, above
the tab switch. The `InfoScreen` and `InfoSection` KDoc name the new section; `InfoSection` is unchanged.

### 3.2 The policy body (`PrivacyPolicy.kt`, new, package `app.keltkey.ui.onboarding`)

The layout is data, so a unit test can pin it (§7):

```kotlin
internal enum class PolicyStyle { PARAGRAPH, SUBHEADING, UPDATED }
internal class PolicyText(@StringRes val id: Int, val style: PolicyStyle = PolicyStyle.PARAGRAPH)
internal class PolicySection(@StringRes val heading: Int, val texts: List<PolicyText>)

/** The policy's parts after `app_privacy_intro`, in the order of M12 (§2.2). */
internal val POLICY_SECTIONS: List<PolicySection>

/** Every text of the policy as shown, for the comparison of T6: §2.1 items 2–4 without `_show`. */
internal val POLICY_TEXT_IDS: List<Int>   // 47 ids
```

`PrivacyPolicyBody(onShowGerman: () -> Unit, textLocale: LocaleList? = null)` emits into the section's column
(spacing 12 dp):

1. The notices (§3.3), in a `Column` with 8 dp spacing.
2. `app_privacy_intro` as a paragraph.
3. Per `PolicySection` a `Column` with 8 dp spacing: `PolicyHeading(heading)` (T1: `titleMedium`,
   `Modifier.semantics { heading() }`), then its texts. `PARAGRAPH`: `Text` in `bodyMedium`, as the open-source
   licenses' lines (T12). `SUBHEADING`: `titleSmall` with heading semantics (T8), for the two purposes of *Network connections*; on right-to-left
   locales. `UPDATED`: `bodyMedium` in `colorScheme.onSurfaceVariant` (the website shows it muted); the heading of a `muted` section (*Changes*) in the same colour.

Every text is read with `stringResource` and drawn through one private helper, the only signature used in §3.2–§3.5:

```kotlin
@Composable
private fun PolicyTextLine(
    text: String,
    textLocale: LocaleList?,                       // androidx.compose.ui.text.intl.LocaleList
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
)
```

It calls `Text` with an `AnnotatedString` carrying `SpanStyle(localeList = textLocale)` over the whole text when
`textLocale` is not null (T7), else `Text` with the plain string; `modifier`, `style`, `color`, `maxLines` and
`overflow` are passed on unchanged. `PrivacyPolicyBody` passes its own `textLocale` to every call. `PolicyHeading`
draws its text through `PolicyTextLine` with `style = titleMedium` and the heading semantics on `modifier`.

T8: the website's `<ol>` numbers the two items; a number in Kotlin would be a text literal outside the string
resources and would need a locale-specific numeral form, and no other heading of the policy is numbered. The intro
says "for two purposes" and ends with a colon; the two subheadings follow it, which makes the structure clear without
numbers or an indent.

### 3.3 Notices (T6)

```kotlin
val shown = POLICY_TEXT_IDS.map { stringResource(it) }
val german = rememberGermanResources()
val germanVersion = shown == POLICY_TEXT_IDS.map { german.getString(it) }
```

- Binding notice: `PolicyTextLine(start + link + end, textLocale, style = MaterialTheme.typography.bodyMedium,
  color = MaterialTheme.colorScheme.onSurfaceVariant)`; one `Text`, so TalkBack reads one sentence.
- All three only if `!germanVersion`. Binding notice, then an `OutlinedButton(onClick = onShowGerman) { Text(stringResource(R.string.app_privacy_notice_binding_show)) }`,
  then `app_privacy_notice_ai` in the notice style.

T6 decides by what is shown, because Android resolves strings over the whole locale list: `de-AT` and `de-LI` resolve to
`values-de-rDE` (`i18n/LANGUAGES.md`), and a list such as [`fr-FR`, `de-DE`] resolves to `values-fr-rFR`. A resource
flag (for example a `bool` only in `values-de-rDE`) would resolve differently from the strings in both cases: for
[`fr-FR`, `de-DE`] the flag would come from `values-de-rDE` while the text is French, and for `de-CH` a flag missing in
`values-de-rCH` would fall back to `values-de-rDE`. The comparison has neither problem. `values-de-rCH` differs from
`values-de-rDE` in three policy texts at `cb450d9` (`app_privacy_phone_settings` "Ausserdem", `app_privacy_attestation_linkable`
«Einstellungen», `app_privacy_secrets_never` "Ausser"), so `de-CH` shows the button and the AI notice; a unit test pins
that every folder except `values-de-rDE` differs (§7).

On the German screen `LocalResources` is the German one (§3.4), so `germanVersion` is true there: the same code shows
no notice.

### 3.4 German resources (T5)

```kotlin
/** The app's resources for German (Germany), whatever the device and app locale: `values-de-rDE` (M9). */
@Composable
internal fun rememberGermanResources(): Resources {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(context, configuration) {
        val german = Configuration(configuration).apply { setLocale(Locale.GERMANY) }
        context.createConfigurationContext(german).resources
    }
}
```

`setLocale` replaces the locale list with `de-DE` alone, so resolution cannot fall back to another device locale, and
the copied configuration keeps font scale and night mode. Keyed on `LocalConfiguration`, it follows configuration
changes. `stringResource` reads `LocalResources.current` (`compose-ui` 1.12.1 `StringResources.android.kt`), and
`LocalResources` is a providable composition local (`compositionLocalWithComputedDefaultOf`), so
`CompositionLocalProvider(LocalResources provides german)` makes `PrivacyPolicyBody` and the title read German without a
second code path. `AppSettings.referenceConditionText` already uses `createConfigurationContext` the same way for
`Locale.US`.

### 3.5 The German screen and back (T9)

`GermanPrivacyScreen(onBack: () -> Unit)` in `PrivacyPolicy.kt`:

```kotlin
val backLabel = stringResource(R.string.back)            // the app's language, read outside the German provider
val german = rememberGermanResources()
CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {                  // M10
    Scaffold(topBar = {
        TopAppBar(
            title = { CompositionLocalProvider(LocalResources provides german) {
                // No explicit style: the TopAppBar title style applies through LocalTextStyle.
                PolicyTextLine(stringResource(R.string.info_privacy_heading), textLocale = GERMAN,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            } },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, backLabel) } },
        )
    }) { padding ->
        CompositionLocalProvider(LocalResources provides german) {
            Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PrivacyPolicyBody(onShowGerman = {}, textLocale = GERMAN)
            }
        }
    }
}
private val GERMAN = LocaleList("de-DE")   // androidx.compose.ui.text.intl.LocaleList
```

In `InfoScreen`, after all `remember` and `rememberSaveable` calls and the `licenses` `produceState`:

```kotlin
BackHandler(enabled = germanShown) { germanShown = false }
if (germanShown) {
    GermanPrivacyScreen(onBack = { germanShown = false })
    return
}
```

`InfoScreen` stays composed while the German screen shows, so `keltKeyScroll`, the three other scroll states and every
expansion flag keep their values; when the tab column is composed again it reattaches the same `ScrollState`, and the
content above the old position has the same height (the section is still expanded), so the position is unchanged. The
`BackHandler` is composed after `MainActivity`'s `BackHandler` (INFO → MAIN), so it takes precedence while enabled, as
`CodesRoute`'s handlers do. `germanShown` is saveable, so a rotation keeps the German screen; the German screen's own
`rememberScrollState` keeps its position across a rotation. Leaving the Info page disposes `InfoScreen`, so the next
visit starts on the tab with every section collapsed and no German screen, as today. A gate that interrupts (screen
lock removed) disposes `InfoScreen` the same way.

### 3.6 Right-to-left and TalkBack (M10, T7)

- The Info tab and the section follow the app's direction; nothing is added.
- The German screen provides `LayoutDirection.Ltr` around the whole `Scaffold`: the back arrow is at the left and points
  left (`AutoMirrored`), `TextAlign.Start` is left. Only the back arrow's label is in the app's language.
- Every German text, the title included, carries `SpanStyle(localeList = LocaleList("de-DE"))`. In `compose-ui` 1.12.1
  `AnnotatedString.toAccessibilitySpannableString` applies each span style through `setLocaleList`, which sets an
  `android.text.style.LocaleSpan` (`AndroidAccessibilitySpannableString.android.kt`, `SpannableExtensions.android.kt`);
  TalkBack switches its voice on a `LocaleSpan`. A locale on the `TextStyle` alone would reach layout only, not the
  semantics text. The span also gives German line breaking. Whether TalkBack uses a German voice depends on the
  installed TTS voices and is verified on the device (check 264).

## 4. Files

| File | Change |
|---|---|
| `app/src/main/res/values/strings.xml` and the 34 `values-*/strings.xml` of `i18n/LANGUAGES.md` | The group of §2.1 at the end |
| `i18n/TRANSLATION_KEYS.md` | §2.6 |
| `app/src/main/java/app/keltkey/ui/onboarding/PrivacyPolicy.kt` | New: §3.2–§3.6 |
| `app/src/main/java/app/keltkey/ui/onboarding/InfoScreen.kt` | §3.1, §3.5; KDoc |
| `app/src/main/java/app/keltkey/ui/onboarding/InfoParts.kt` | `InfoSection` KDoc names its three uses |
| `app/src/test/java/app/keltkey/ui/onboarding/PrivacyPolicyTest.kt` | New: §7 |
| `TECHNICAL.md`, `README.md`, `TESTS.md` | §8 |
| `.kiro/specs/app-privacy-policy/` | This spec |

Not committed: `.agents/tasks/app-privacy-policy/copy-texts.py`, `check-copy.py` and their output.

## 5. The copy check (T3, T10)

`.agents/tasks/app-privacy-policy/check-copy.py` (Python 3, standard library) runs after `assembleDebug`:

```sh
python3 /projects/sandbox/keltkey/.agents/tasks/app-privacy-policy/check-copy.py \
  --keltweb /projects/sandbox/keltweb --commit cb450d9 \
  --apk app/build/outputs/apk/debug/app-debug.apk \
  --aapt2 /projects/sandbox/.android-sdk/build-tools/37.0.0/aapt2
```

1. **Input:** `git -C <keltweb> show <commit>:texts/<file>` for the 35 files of `texts/`. Each must parse as JSON and
   hold the 36 ids of §2.2 with a string (English) or a `text` string; otherwise the script stops with exit code 2 and
   names the file and id.
2. **Expected value** per folder and key, from the keltweb text: the tags of §2.3 removed (`<br>` → line break),
   `&lt;`, `&gt;`, `&amp;` decoded; the spans `b` (from `<strong>`), `i` (from `<em>`) and `a;href=<href>` with their
   start and inclusive end in UTF-16 units, in the order of their start tags. The binding notice is split at
   `<a href="binding:">` and `</a>` into the three expected parts (no spans); the script asserts that their join is the
   plain text of `notice_binding` and that `_link` is not empty.
3. **Actual value:** the output of `aapt2 dump resources <apk>`, cut into one block per `string/<key>`. The expected
   value is rendered in the dump's format and must occur in the key's block as one complete value line: `      (<config>)
   "<text>"` without spans, `      (<config>) (styled string) "<text>" <span> …` with spans (`b:7,12`,
   `a;href=mailto:{contact}:62,80`), each line break of the text followed by six spaces, followed by the end
   of the block or the next `      (` line. `<config>` is the folder name without `values-` (`de-rDE`, `ar`, `iw-rIL`;
   empty for `values`). This format was read from aapt2 37.0.0 on test resources with spans, line breaks, non-ASCII
   text, a no-break space and direction marks, which it prints as raw UTF-8. The pseudolocale values of the debug build
   (`en-rXA`, `ar-rXB`) are ignored.
4. **Also asserted:** `app_privacy_notice_binding_show` has a value for each of the 35 configs.
5. **Output:** one line per folder (`ok values-de-rDE: 30 values, app_privacy_notice_binding_show present`), then a total; on any difference exit code 1 with
   folder, key, expected and found value. Exit code 0 only if all 35 × 30 copied values match (the two bold leads split off as in M4, `app_privacy_phone_keys` split at its `<br>` as in M12), and the twenty app-only strings (`_show`, `info_privacy_heading`, the four new subheadings, the fourteen texts reworded in M13 and T15) have a value in every folder.

The check proves what ships: aapt2's unescaping, its whitespace handling and its span conversion are applied by aapt2
itself, not re-implemented. `copy-texts.py` and `check-copy.py` share no code, so an escaping mistake in the first is
caught by the second.

## 6. Failure handling and edge cases

The feature reads only bundled resources; there is no runtime input, no I/O and no new log line.

| Operation | Failure | Handling |
|---|---|---|
| `stringResource` / `getString` of a new key | Key missing in a folder | Cannot ship: lint `MissingTranslation` and `TranslationCatalogTest` fail the gate. At runtime Android would fall back to `values/`; nothing is caught. |
| `createConfigurationContext` | Does not fail for a valid configuration | — |
| Opening the German screen while the app's texts resolve to `values-de-rDE` | — | Not reachable: the section shows no button there (§3.3). |
| A copied text with an aapt2-relevant character | Collapsed space, trimmed end, `%` | §5 fails with the folder and key; fixed in `copy-texts.py`, never by editing the text's content. |
| keltweb input malformed or an id missing | — | `check-copy.py` exit code 2 (§5.1). |

Edge cases: a font scale of 200 % lengthens the section; it scrolls with the tab. The German title is
"Datenschutzerklärung" (20 characters) and is ellipsized if the bar is narrower; TalkBack reads the full
title. The Codes tab off (TOTP codes off) does not affect the Legal block. Dark mode: only theme colours are used.

**Invariants and their owner:**

| Invariant | Owner | Why there |
|---|---|---|
| The texts equal keltweb `cb450d9` after the mapping | `check-copy.py` before the PR (§5) | keltweb is not part of this repository; after Part 2 keltweb's own test compares its page with the app |
| Every folder has every key, no extra key | lint and `TranslationCatalogTest` | The existing gate |
| Display order is the order of M12 | `PrivacyPolicyTest` | Pure data, testable on the JVM |
| Only `values-de-rDE` hides the button and the AI notice | `PrivacyPolicyTest` (folders) and §3.3 (runtime) | The runtime rule compares texts; the test proves the folders make it come out as M8 |
| No network access | Code review (no network API in the change) and check 259 (airplane mode) | No network code is added |

## 7. Testing

**Unit tests** (`PrivacyPolicyTest`, JVM):

- `app_privacy_intro` followed by `POLICY_SECTIONS` flattened (heading, then texts) equals the R ids of the 32 keys of
  §2.2 from `app_privacy_intro` to `app_privacy_updated`, in that order; the `SUBHEADING` texts are exactly
  `app_privacy_network_assetlinks_heading` and `app_privacy_network_icons_heading`, `UPDATED` exactly `app_privacy_updated`.
- `POLICY_TEXT_IDS` equals the R ids (by reflection on `R.string`) of the 47 key names of §2.1 items 2–4 without `_show`.
- For every folder of `i18n/LANGUAGES.md`, read from `src/main/res/<folder>/strings.xml` (XML text content, as
  `TranslationCatalogTest` reads it), the 47 texts equal those of `values-de-rDE` only for `values-de-rDE` itself.

**Copy check:** §5, run after the gate's `assembleDebug`; its output goes into the PR description.

**Gate:** `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` with the environment of
`keltkey-build-env.md`. `TranslationCatalogTest` covers the key sets, the catalog's English texts and the
placeholders (none). Lint may report new `Typography*` warnings on copied texts; they are not suppressed and the texts
are not changed. No lint error, no baseline.

**Device:** `device-test.md`, checks 258–264, run by the maintainer. There is no Compose UI test infrastructure.

## 8. Documentation

- `TECHNICAL.md`: in *Main screens*, replace the sentence "*KeltKey* ends with the copyright line "© 2026 Joachim
  Keltsch · MIT License" and the collapsed *Open-source licenses* section." of the Info bullet (it stands in the middle
  of the bullet; the rest of the bullet stays as it is) with "*KeltKey* ends with the heading *Legal*: the copyright
  line "© 2026 Joachim Keltsch · MIT License", the collapsed *Privacy policy* (the full policy in the app's
  language, with the binding-version notice; *Show German version* opens the German text on its own screen) and the
  collapsed *Open-source licenses* section."; in the screen graph, a node `GP["German privacy policy"]` with `IK -->|"Show German version"| GP` and
  `GP -->|"back"| IK`; a *Specs* row `| — | App privacy policy in the app | `app-privacy-policy` |`.
- `README.md`, *Privacy*: a first bullet "**Privacy policy.** The full privacy policy is in the app: Info › *KeltKey* ›
  *Legal* › *Privacy policy*. Only the German version is legally binding; *Show German version* shows it."
- `TESTS.md`: checks 258–264 with ⬜ and their short text, and the *Summary*'s not-run list; the maintainer ticks them.
  Check 198's wording "the *KeltKey* tab ends with … the collapsed *Open-source licenses* section" is outdated by this
  change; per `keltkey-specs.md` (*Device tests of earlier specs*) append to check 198 the note "*(Since
  app-privacy-policy, the copyright line and Open-source licenses stand under the heading Legal, with KeltKey app
  privacy policy between them; see check 258.)*" and change nothing else in it. The `device-test.md` of
  setup-settings-info-tabs stays unchanged.
