---
inclusion: auto
name: keltkey-i18n
description: Internationalization rules for KeltKey. Use when adding, changing, renaming or removing a user-visible string, when translating, or when adding a language or regional variant.
---

# Internationalization

## Files

- `app/src/main/res/values/strings.xml` — English (United States), the default and the source of every
  translation.
- One **complete** `app/src/main/res/values-<lang>-r<REGION>/strings.xml` (or a folder of step 1's two
  Android-specific cases) per maintained language variant
  (currently `values-en-rGB/`, `values-en-rCA/`, `values-de-rDE/`, `values-de-rCH/`, `values-fr-rFR/`,
  `values-fr-rCA/`, `values-it-rIT/`, `values-es-rES/`, `values-es-rUS/`, `values-ca-rES/`, `values-pt-rPT/`,
  `values-pt-rBR/`, `values-nb-rNO/`, `values-da-rDK/`, `values-sv-rSE/`, `values-nl-rNL/`, `values-fi-rFI/`,
  `values-pl-rPL/`, `values-cs-rCZ/`, `values-sk-rSK/`, `values-uk-rUA/`, `values-ro-rRO/`, `values-hu-rHU/`,
  `values-tr-rTR/`, `values-el-rGR/`, `values-ja-rJP/`, `values-ko-rKR/`, `values-zh-rCN/`, `values-zh-rTW/`,
  `values-zh-rHK/`, `values-in-rID/`, `values-vi-rVN/`, `values-ar/`, `values-iw-rIL/`). Never a partial
  regional delta folder.
- `i18n/TRANSLATION_KEYS.md` — the message catalog: *key | English text | Context* for every translatable key,
  the *Terms* used by the contexts, and the *Non-translatable keys*.
- `i18n/LANGUAGES.md` — the registry of catalog folders and the conventions of each (form of address, button
  verb form, quotation marks, regional rules).
- `app/src/main/res/xml/locales_config.xml` — the tags offered in the per-app language picker. A single file:
  there is no debug override, and the `ar-XB` pseudolocale stays in it.
- `app/src/test/java/net/keltsch/keltkey/i18n/TranslationCatalogTest.kt` — keeps catalog, registry, folders and
  `locales_config.xml` in step.

User-visible text means every text shown or spoken (TalkBack) to the user, including the biometric prompt and
KeltKey's texts in the system passkey sheets. It always comes from string resources, never from a Kotlin
literal. Log and exception messages that are never shown are not translated.

## Adding a New Language

1. **Choose the folder.** Language + region: `values-<lang>-r<REGION>` (for example `values-fr-rFR`,
   `values-pt-rBR`); when a script is needed: `values-b+<lang>+<Script>+<REGION>`. The BCP-47 tag is
   `<lang>-<REGION>` (`fr-FR`). Always a complete folder, also for a regional variant of a language that
   already has one (`values-de-rCH` next to `values-de-rDE`). Two Android-specific cases: a language with a
   legacy code uses it in the folder, because Android requests `he`, `id` and `yi` as `iw`, `in` and `ji`
   (`ResourcesImpl.adjustLanguageTag`): `values-iw-rIL` ↔ `he-IL`, `values-in-rID` ↔ `id-ID`, never
   `values-he-…`, `values-id-…` or a `b+he`/`b+id` folder. A language written as one standard across its regions
   and translated region-less by AOSP has a region-less folder, if `TranslationCatalogTest` lists it
   (`values-ar` ↔ `ar`).
2. **Copy** `values/strings.xml` into the new folder with every translatable `<string>` and `<plurals>`, in the
   same order and with the same section comments, and replace the header comment by one naming the folder.
   Leave out every `translatable="false"` entry.
3. **Translate every key** after reading its *Context* in `i18n/TRANSLATION_KEYS.md`, following the
   [Translation Guidelines](#translation-guidelines) and the new registry row.
4. **Plurals:** give each `<plurals>` exactly the CLDR quantities the language needs (`one`/`other` for
   German and English; for example `one`/`few`/`many`/`other` for Polish).
5. **Add a row to `i18n/LANGUAGES.md`** (*Catalog folders*) with every column filled: folder, tag, *Resolves
   from*, *Register* (the form of address Android's own system UI uses in that language, checked against the
   localized Android UI now), button verb form, quotation marks, regional rules. If the language already has a
   folder, derive which folder every region resolves to from Android's resource matching and update *Resolves
   from* of both rows; an entry not confirmed on a device is marked *expected*.
6. **Add the folder's tag to `locales_config.xml`.** Only that tag: the picker offers every region of a listed
   language, and those regions resolve to the folder (confirmed for German on a Pixel 7, device checks 84–85, and
   for the twelve further variants by device checks 87–98). There is no debug `locales_config.xml` to keep in sync;
   never create one.
7. **Add the language to the [Button Verb Forms](#button-verb-forms) table** below.
8. **Add a term** to *Terms* in the catalog where a context was not enough to choose the right word.
9. **Run the gate** (see [Validation](#validation)).
10. **Record one device check per folder** in the feature's `device-test.md`. Set the language (as system
    language, or `adb shell cmd locale set-app-locales net.keltsch.keltkey.dev --locales <tag>`), then verify
    that KeltKey shows this folder's texts by one or two distinguishing criteria — a specific keyword or text,
    or the quotation-mark style — each with the exact place in the UI where it is visible (for example "Info
    page, heading below the introduction: reads '…'"). For a regional variant, the criterion differs from its
    sibling and fallback folders, and the check states what those show instead. For a right-to-left language, a
    further criterion is that the layout is mirrored (back arrow on the right). Android's locale fallback, the
    per-app picker and the wording of quoted Android labels are trusted and not device-checked.

## Modifying Existing Translation Keys

Whenever you **add, rename, change or remove** a string in `values/strings.xml`, you MUST update
`i18n/TRANSLATION_KEYS.md` **and every catalog folder listed in `i18n/LANGUAGES.md` in the same change**:

| Change | Action in `TRANSLATION_KEYS.md` | Action in every catalog folder |
|---|---|---|
| Add a key | Add a row with the key, the English text and a context, in the section matching its `strings.xml` comment group | Add the translation |
| Rename a key | Update the key column of the existing row | Rename the key, keep the translation |
| Change the English text | Update the English text column; update the context if meaning, placeholders or usage changed | Re-check and re-translate the text |
| Change only where or how a text is used | Update the context | Check that the translation still fits |
| Remove a key | Delete the row | Delete the entry |
| Make a key non-translatable | Move the row to *Non-translatable keys* with its value and reason | Delete the entry |

This applies to **all** changes — features, bugfixes and refactors. The catalog is what translators, human or
LLM, use to produce correct translations; if it drifts from the code, translations go wrong or miss context.

- **Keep existing key names.** New keys are lowercase with underscore-separated prefixes
  (`infopage_back_tooltip`); resource names cannot contain dots.
- **English text in the catalog** is the resource text after XML decoding, with Android's escaping backslashes
  removed, `\n` written as the two characters `\n`, `|` written `\|`, plurals as `one: … <br>other: …` in
  resource order.
- **A context** starts with one sentence stating what the message is, then says where and how it appears, what
  kind of text it is, its meaning and grammatical role (disambiguating homonyms such as "Back"), form constraints
  (lowercase, colon, length), every placeholder with an example and the key that fills it, plural behaviour, and
  quoted UI labels and kept names. Short labels need more context than long sentences.
- **No key may stay untranslated.** A missing translation fails lint; Android would otherwise silently show
  English.

## Translation Guidelines

- **Read the Context first**, then translate the meaning, not the English words: determine the part of speech
  and what the text does ("Back" is the back-navigation button — German "Zurück", never "Rücken").
- **Keep every placeholder** (`%1$s`, `%2$d`, `%d`). Reorder them when the grammar needs it, using the
  positional form; never drop or add one. In plurals, keep `%d` in every quantity.
- **Keep emoji** unchanged.
- **Never translate KeltKey, StrongBox, TEE, ES256.** Keep the other proper nouns the context names (Android,
  Bluetooth, webauthn.io, android-key; Credential Manager unless the language's Android UI has an
  established name). For TEE and StrongBox, translate the descriptive words around them with the term of the
  localized Android/AOSP documentation (German "vertrauenswürdige Ausführungsumgebung (TEE)").
- **Quoted UI labels** (Android settings, the passkey sheet) use exactly the wording that UI shows in the target
  language; webauthn.io's "Register" stays English. Menu paths and labels are the AOSP ones only, never an OEM
  variant (see `keltkey-aosp-references.md`).
- **Terminology** follows the localized Android/Google UI (German: "Passkey", "Sicherheitsschlüssel",
  "Displaysperre", "Passwortmanager", "Einstellungen"), one term per concept throughout.
- **Plurals:** use the CLDR plural categories of the target language (German and English: `one`, `other`).
- **Escaping** per Android rules: `\'` and `\"` for ASCII apostrophes and quotes, `&amp;` and `&lt;`, a leading
  `@` or `?` escaped with `\`. Typographic quotes („“ ‚‘ « » “ ”) need no escaping.
- **Quotation marks** as recorded in the registry row (German „…“, nested ‚…‘; French « … » with non-breaking
  spaces inside).
- **Non-translatable strings** — no natural-language word and no language-specific punctuation (brand names,
  technical identifiers, a lone emoji, emoji + placeholder) — are marked `translatable="false"` in
  `values/strings.xml`, listed under *Non-translatable keys* in the catalog, and never appear in a catalog folder.
  A protocol identifier that the user reads as a word is **not** a technical identifier and is translated: the
  WebAuthn attestation format "none" (`attestation_tag_none`) means "no attestation" to the user. When in doubt,
  make the string translatable. One exception: fixed legal names and notices — the copyright line
  (`copyright_holder`), the license name "MIT License" (`mit_license`) and the formats that join them
  (`license_entry`, `license_name_version`) — are non-translatable although they contain words
  (setup-settings-info-tabs M27). The component label "libyuv (in Camera Core)" is license data like the generated
  part names: a constant in `Licenses.kt`, no string resource, shown in English in every locale
  (setup-settings-info-tabs T21).
- **Length:** keep texts short where the context names a limit (pills, top bars, buttons, sheet lines).
- **Composed texts** are translated together: a phrase inserted through a placeholder must read correctly in
  every key that inserts it (the context lists them).

### Form of Address

Each language uses the form of address that **Android's own system UI** uses in that language. There is no project override.
The registry row records it in *Register*; verify it against the localized Android UI when the row is added and
cite an example string of that UI (an AOSP resource name and its text). Never mix forms within a language.

- **German:** informal "du", as Android's German UI (Settings `credman_limit_error_msg`: „Bevor du einen weiteren
  Dienst hinzufügen kannst, …“). Pronouns lowercase ("du", "dich", "dir", "dein"); never "Sie/Ihr/Ihnen" for the
  user. Instructions use the du-imperative ("Tippe auf …", "Öffne …", "Wähle …"); buttons stay infinitive.
- **English:** neutral "you".
- **Hebrew:** gender-neutral impersonal forms, as Android's Hebrew UI ("לוחצים על …", "צריך …"); never a
  gendered imperative. A first-person statement uses future forms, which are not gendered.
- **Arabic:** the generic masculine singular, as Android's Arabic UI.
- Regional variants that differ in address (for example European and Brazilian Portuguese) are separate
  folders, and each row records the form its own Android UI uses.

### Button Verb Forms

Each language uses one verb form for all button and action labels (visible buttons and TalkBack action labels);
never mix forms within a language. The one exception is a TalkBack click-action label (`explain_dismiss`,
`section_show`, `section_hide`, `info_open_tab`), which TalkBack speaks inside its own phrase "Double-tap to …": where the button form
does not complete the localized phrase grammatically, all click-action labels of that language use the form that
does (the lowercase infinitive in Italian, Catalan, Norwegian, Danish, Swedish, Dutch and Polish, the infinitive
in Hebrew, the verbal noun in Czech, the dictionary-form verb in Japanese, the meN- verb in Indonesian), and the registry row
records it.
The table mirrors the registry's *Button verb form* column.

| Language | Convention | Examples |
|---|---|---|
| English | Base verb, sentence case | Cancel, Delete now, Show passkeys, Restore |
| English (UK) | As English | Cancel, Delete now, Show passkeys, Restore |
| German | Infinitive; the Android standard labels OK, Weiter, Zurück stay as Android uses them | Abbrechen, Löschen, Jetzt löschen, Speichern, Wiederherstellen, Passkeys anzeigen |
| German (Switzerland) | As German | Abbrechen, Löschen, Jetzt löschen, Speichern, Wiederherstellen, Passkeys anzeigen |
| French (France), French (Canada) | Infinitive; OK | Annuler, Supprimer, Supprimer maintenant, Enregistrer, Restaurer, Continuer, Afficher les clés d’accès |
| Italian | Imperative 2nd person singular; Ok. TalkBack click actions (`explain_dismiss`, `section_show`, `section_hide`, `info_open_tab`) use the lowercase infinitive that completes "Tocca due volte per …" | Annulla, Elimina, Elimina ora, Salva, Ripristina, Continua; click actions: chiudere la spiegazione, espandere, comprimere, aprire la scheda |
| Spanish (Spain), Spanish (Latin America) | Infinitive; Aceptar | Cancelar, Eliminar, Eliminar ahora, Guardar, Restaurar, Continuar |
| Catalan | Imperative 2nd person singular; D’acord. TalkBack click actions use the lowercase infinitive that completes "Fes doble toc per …" | Cancel·la, Suprimeix, Suprimeix ara, Desa, Restaura, Continua; click actions: tancar l’explicació, desplegar, replegar, obrir la pestanya |
| Portuguese (Portugal) | Infinitive; OK | Cancelar, Eliminar, Eliminar agora, Guardar, Restaurar, Continuar |
| Portuguese (Brazil) | Infinitive; OK | Cancelar, Excluir, Excluir agora, Salvar, Restaurar, Continuar |
| Norwegian Bokmål | Imperative; OK. TalkBack click actions use the lowercase infinitive that completes "Dobbelttrykk for å …" | Avbryt, Slett, Slett nå, Lagre, Gjenopprett, Fortsett; click actions: lukke forklaringen, vise, skjule, åpne fanen |
| Danish | Imperative; OK. TalkBack click actions use the lowercase infinitive that completes "Tryk to gange for at …" | Annuller, Slet, Slet nu, Gem, Gendan, Fortsæt; click actions: lukke forklaringen, udvide, skjule, åbne fanen |
| Swedish | Imperative; OK. TalkBack click actions use the lowercase infinitive that completes "… för att …" | Avbryt, Ta bort, Ta bort nu, Spara, Återställ, Fortsätt; click actions: stänga förklaringen, utöka, komprimera, öppna fliken |
| English (Canada) | As English | Cancel, Delete now, Show passkeys, Restore |
| Dutch | Infinitive; OK. TalkBack click actions use a lowercase single infinitive that completes "Dubbeltik om te …" | Annuleren, Verwijderen, Nu verwijderen, Opslaan, Herstellen, Doorgaan; click actions: sluiten, tonen, verbergen, openen |
| Finnish | Imperative 2nd person singular; OK | Peru, Poista, Poista nyt, Tallenna, Palauta, Jatka |
| Polish | Imperative 2nd person singular; OK. TalkBack click actions use the lowercase infinitive that completes "Kliknij dwukrotnie, aby …" | Anuluj, Usuń, Usuń teraz, Zapisz, Przywróć, Dalej; click actions: zamknąć objaśnienie, rozwinąć, zwinąć, otworzyć kartę |
| Czech | Infinitive; OK. TalkBack click actions use the lowercase verbal noun that completes "… provedete …" | Zrušit, Smazat, Smazat hned, Uložit, Obnovit, Pokračovat; click actions: zavření vysvětlení, rozbalení, sbalení, otevření karty |
| Slovak | Infinitive; OK | Zrušiť, Odstrániť, Odstrániť teraz, Uložiť, Obnoviť, Pokračovať |
| Ukrainian | Infinitive; OK | Скасувати, Видалити, Видалити зараз, Зберегти, Відновити, Продовжити |
| Romanian | Imperative 2nd person singular; OK | Anulează, Șterge, Șterge acum, Salvează, Restabilește, Continuă |
| Hungarian | Verbal noun; OK | Mégse, Törlés, Törlés most, Mentés, Visszaállítás, Folytatás |
| Turkish | Bare-stem imperative or noun, as Android; Tamam | İptal, Sil, Şimdi sil, Kaydet, Geri yükle, Devam |
| Greek | Verbal noun; OK | Ακύρωση, Διαγραφή, Διαγραφή τώρα, Αποθήκευση, Επαναφορά, Συνέχεια |
| Japanese | Noun form; OK. TalkBack click actions use the dictionary-form verb phrase that completes "…には…します" | キャンセル, 削除, 今すぐ削除, 保存, 復元, 続行; click actions: 説明を閉じる, 展開する, 折りたたむ, タブを開く |
| Korean | Noun form; 확인 | 취소, 삭제, 지금 삭제, 저장, 복원, 계속 |
| Chinese (Simplified) | Verb; 确定 | 取消, 删除, 立即删除, 保存, 恢复, 继续 |
| Chinese (Traditional, Taiwan), Chinese (Traditional, Hong Kong) | Verb; 確定 | 取消, 刪除, 立即刪除, 儲存, 還原, 繼續 |
| Indonesian | Base imperative; Oke. TalkBack click actions use the lowercase meN- verb that completes "Ketuk dua kali untuk …" | Batal, Hapus, Hapus sekarang, Simpan, Pulihkan, Lanjutkan; click actions: menutup penjelasan, meluaskan, menciutkan, membuka tab |
| Vietnamese | Verb; OK | Huỷ, Xoá, Xoá ngay, Lưu, Khôi phục, Tiếp tục |
| Arabic | Masdar (verbal noun); حسنًا | إلغاء, حذف, الحذف الآن, حفظ, استعادة, متابعة |
| Hebrew | Action noun; אישור. TalkBack click actions use the infinitive that completes "לחיצה כפולה כדי …" | ביטול, מחיקה, מחיקה עכשיו, שמירה, שחזור, המשך; click actions: לסגור את ההסבר, להרחיב, לכווץ, לפתוח את הכרטיסייה |

## Pseudolocales

`ar-XB` stays in the main `locales_config.xml`. Its resources are generated only for debug builds
(`isPseudoLocalesEnabled`), and Android offers it in the picker only while Developer options are on. Never add a
`values-ar-rXB/` or `values-en-rXA/` folder, and never a registry row for a pseudolocale.

## Validation

Run the gate per `keltkey-build-env.md`:

```sh
./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug
```

- **Lint:** `MissingTranslation` (a translatable key missing in a catalog folder) and `ExtraTranslation` (a key
  not in `values/`) must be clean; also `MissingQuantity`, `StringFormatInvalid` and `StringFormatMatches`.
  `Untranslatable` only warns. Do not add a lint baseline or suppression.
- **`TranslationCatalogTest`** compares the key sets — catalog *Messages* keys == translatable keys of
  `values/strings.xml` == keys of every catalog folder — and the *Non-translatable keys*, the English texts, the
  placeholders of every translation, the registry against the `values*` folders and their tags, and the tags in
  `locales_config.xml`. It also enforces Android's 300-character limit on `create_entry_description` in every
  catalog folder (`CreateEntry.Builder.setDescription` throws above it, so creating a passkey would fail).
  A failure names the file and the offending keys.
- **Human review:** form of address, button verb forms, quotation marks, terminology, quoted Android labels and
  the fit of composed texts cannot be checked mechanically. Review the translation against the registry row and
  the catalog contexts; the device check (step 10) confirms only that Android picks the folder.
