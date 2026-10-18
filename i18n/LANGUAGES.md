# KeltKey language registry

The **catalog folders** KeltKey maintains, one row per folder, with the conventions every translation into that
folder follows. The message context for every key is in [`TRANSLATION_KEYS.md`](TRANSLATION_KEYS.md); the procedure
for adding a language or changing strings is in [`.kiro/steering/keltkey-i18n.md`](../.kiro/steering/keltkey-i18n.md).

**Registry vs. `locales_config.xml`.** `app/src/main/res/xml/locales_config.xml` lists the **tags offered in the
per-app language picker** (Settings → Apps → KeltKey → Language); this registry lists the **resource folders**. They
are related but not the same: every folder's tag must be in `locales_config.xml`. The picker offers every
region of a listed language (for `de-DE`: Germany, Austria, Switzerland, Luxembourg, Liechtenstein, Belgium, Italy),
and those regions resolve to an existing folder through Android's locale fallback (parent `de` fails, child `de-DE`
matches). Both were confirmed on a Pixel 7 with German (Austria) and German without a region (device checks 84 and 85
of [`.kiro/specs/i18n/device-test.md`](../.kiro/specs/i18n/device-test.md)).
`locales_config.xml` also lists the `ar-XB` pseudolocale, which has no folder.

**One complete folder per variant.** Every folder holds a full `strings.xml` with exactly the translatable keys of
`values/strings.xml`, never a partial regional delta. A future variant — for example `values-de-rCH/` (Swiss German,
`ss` instead of `ß`), `values-pt-rPT/` or `values-pt-rBR/` (European and Brazilian Portuguese differ in vocabulary
and address) — gets its own complete folder and its own row here. *Resolves from* lists the locales that
resolve to the folder and names those confirmed on a device; an entry not checked on a device is marked *expected*. When a sibling folder is
added, which folder the remaining regions resolve to is checked on a device and recorded in *Resolves from* of both
rows.

## Catalog folders

| Folder | BCP-47 tag | Resolves from | Register | Button verb form | Quotation marks | Regional rules |
|---|---|---|---|---|---|---|
| `values/` | `en-US` | `en` and every English region (`en-GB`, `en-AU`, …); every language without its own folder (default) | — (English has no formal/informal distinction; neutral, polite "you") | Base verb, sentence case: "Cancel", "Delete now", "Show passkeys", "Restore" | "…" (ASCII `\"…\"` in XML), nested '…' | US spelling; sentence case for labels and headings |
| `values-de-rDE/` | `de-DE` | `de`, `de-DE` and every other German region (`de-AT`, `de-CH`, `de-LU`, `de-LI`, `de-BE`, `de-IT`) while no other German folder exists (`de-AT` and `de` confirmed on a Pixel 7, device check 84) | Informal "du", as in Android's German system UI (lowercase "du/dich/dir/dein"; example: Settings `credman_limit_error_msg` „Bevor du einen weiteren Dienst hinzufügen kannst, …“); imperatives "Öffne", "Tippe", "Wähle" | Infinitive: "Abbrechen", "Löschen", "Speichern", "Wiederherstellen"; Android standard labels that are not verbs stay "OK", "Weiter", "Zurück" | „…“, nested ‚…‘ | `ß` (not `ss`); spaced en dash " – " for parenthetical dashes; Android/Google German terminology ("Passkey", "Sicherheitsschlüssel", "Displaysperre") |

**Never translated, in every folder:** KeltKey, StrongBox, TEE, ES256.

**Conventions for future rows.** Each language uses the form of address that Android's own system UI uses in that
language. A new row records that form in *Register*, verified against the localized Android UI when the row is added and
backed by a cited example string of that UI.
Each language uses one button verb form throughout. Quotation marks follow the language (French « … » with non-breaking spaces inside). Terminology follows
the localized Android/Google UI.

## Pseudolocales

| Tag | Where | Folder |
|---|---|---|
| `ar-XB` | Listed in `locales_config.xml`; resources generated only for debug builds (`isPseudoLocalesEnabled`); offered in the per-app picker only while Developer options are on. Mirrored (right-to-left) pseudo-text for layout checks. | none — never add `values-ar-rXB/` |
| `en-XA` | Generated only for debug builds; selectable only as system language under Developer options. Accented, expanded pseudo-text. | none |
