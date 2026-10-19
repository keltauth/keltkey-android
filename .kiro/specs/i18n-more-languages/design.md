# KeltKey — Design: twenty more language variants

Related: [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n design](../i18n/design.md) ("i18n T*n*") · steering [`keltkey-i18n.md`](../../steering/keltkey-i18n.md) · registry [`i18n/LANGUAGES.md`](../../../i18n/LANGUAGES.md)

## 0. Decision log (authority)

| # | Decision | Overrules |
|---|---|---|
| D1 | Indonesian and Hebrew folders use Android's legacy language codes: `values-in-rID` ↔ `id-ID`, `values-iw-rIL` ↔ `he-IL`. `TranslationCatalogTest` maps `in`/`iw`/`ji` to `id`/`he`/`yi` and rejects a folder named with `id`, `he` or `yi`, which Android would never use. | i18n T7 |
| D2 | Arabic is the region-less folder `values-ar` ↔ `ar`. `TranslationCatalogTest` accepts a region-less folder only for the languages it lists (`ar`). | i18n T7 |
| D3 | A language-variant device check is one short check per folder: the language set, then one or two distinguishing criteria (a text or the quotation marks) at a named place in the UI; for a right-to-left language also the mirrored layout. Locale fallback, the per-app picker and the wording of quoted Android labels are not device-checked. | — |
| D4 | `values-en-rCA/` is the text of `values/` (US spelling, as AOSP's own en-CA translation) with the typographic apostrophes and quotation marks of the registry's *Apostrophes* rule. | — |

## 1. Folders and tags

| Variant | Folder | Tag |
|---|---|---|
| English (Canada) | `values-en-rCA` | `en-CA` |
| Dutch | `values-nl-rNL` | `nl-NL` |
| Finnish | `values-fi-rFI` | `fi-FI` |
| Polish | `values-pl-rPL` | `pl-PL` |
| Czech | `values-cs-rCZ` | `cs-CZ` |
| Slovak | `values-sk-rSK` | `sk-SK` |
| Ukrainian | `values-uk-rUA` | `uk-UA` |
| Romanian | `values-ro-rRO` | `ro-RO` |
| Hungarian | `values-hu-rHU` | `hu-HU` |
| Turkish | `values-tr-rTR` | `tr-TR` |
| Greek | `values-el-rGR` | `el-GR` |
| Japanese | `values-ja-rJP` | `ja-JP` |
| Korean | `values-ko-rKR` | `ko-KR` |
| Chinese (Simplified) | `values-zh-rCN` | `zh-CN` |
| Chinese (Traditional, Taiwan) | `values-zh-rTW` | `zh-TW` |
| Chinese (Traditional, Hong Kong) | `values-zh-rHK` | `zh-HK` |
| Indonesian | `values-in-rID` | `id-ID` |
| Vietnamese | `values-vi-rVN` | `vi-VN` |
| Arabic | `values-ar` | `ar` |
| Hebrew | `values-iw-rIL` | `he-IL` |

Evidence for the folder names (AOSP main):
- `core/java/android/content/res/ResourcesImpl.java` `adjustLanguageTag` rewrites a requested `id`, `he`, `yi` to `in`, `iw`, `ji` before resource matching; aapt2 (`ConfigDescription.cpp`, `Locale.cpp`) has no reverse mapping, so a `values-he-…` or `values-b+id+…` folder never matches. AOSP's own folders are `values-in` and `values-iw`.
- `libs/androidfw/ResourceTypes.cpp` `ResTable_config::match` compares the script when both scripts are computable; every Arabic region computes `Arab` (`LocaleDataLookup.cpp`), so all of them match `values-ar`, while `ar-XB` computes `~~~B` and never does. Chinese folders match by script: `values-zh-rCN` is the only `Hans` folder; among the `Hant` folders, `zh-HK` and `zh-MO` (CLDR parent `zh-Hant-HK`) get `values-zh-rHK`, every other `Hant` request gets the representative `values-zh-rTW` (`LocaleData.cpp` `isLocaleRepresentative`).
- `en-CA` is not an `en-001` region (CLDR `parentLocales`). With `values-en-rCA` present, a bare `en` and the regions close to US English except `en-US` prefer it over the region-less `values/` (`ResTable_config::isLocaleBetterThan`, `localeDataIsCloseToUsEnglish`); device check 100 confirmed that `en-CA` and a bare `en` resolve to `values-en-rCA`, `en-US` to `values/`, and `en-GB`, `en-AU` and `en-IN` to `values-en-rGB`.
