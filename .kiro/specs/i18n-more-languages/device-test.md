# Twenty more language variants: real-device checklist

Manual checks for the catalog folders added for English (Canada), Dutch, Finnish, Polish, Czech, Slovak, Ukrainian, Romanian, Hungarian, Turkish, Greek, Japanese, Korean, Chinese (Simplified; Traditional, Taiwan; Traditional, Hong Kong), Indonesian, Vietnamese, Arabic and Hebrew (steering `keltkey-i18n.md`, *Adding a New Language*, step 10). They are README maintainer checks **100–119**, with the same numbers and titles. Run them on a Pixel 7 (Android 14 or later) with the debug build `net.keltsch.keltkey.dev` (app name "KeltKey Dev").

**Result:** checks 100–119 pass (run 2026-10-18).

**Why a device is needed.** `TranslationCatalogTest` and lint prove that every folder has exactly the translatable keys with their placeholders and plural quantities. Which folder Android picks for a tag is platform behaviour, verified only here; the *Resolves from* entries of `i18n/LANGUAGES.md` that these checks exercise are recorded there as confirmed, with the check number. Android's locale fallback, the per-app picker and the wording of quoted Android labels are trusted and not checked.

**Prerequisites.** The debug build installed and accepted (the Welcome page's checkbox ticked and *Continue* tapped), so that the passkey list and the Info page open; `adb`.

**Procedure of every check.** Set the app language with `adb shell cmd locale set-app-locales net.keltsch.keltkey.dev --locales <tag>` (or make the variant the system language), open KeltKey, and open the **Info page** with the round (i) button at the end of the passkey list's top bar. Below the logo, the app name and the introduction come the heading *Creating a passkey* (`onboarding_create_heading`) and its three numbered steps (`onboarding_create`); step 3 names the passkey sheet's "Save another way" option. Compare them with the check's *Expected* line. Reset afterwards with `--locales ""`.

**General rule:** any deviation from an *Expected* line is a defect of this change; leave the check ⬜ and record it under *Findings*. The app-name placeholder reads "KeltKey Dev".

## Checks

- [x] **100. English (Canada)** (`en-CA`, `values-en-rCA/`). Setting: `--locales en-CA`, then `--locales en`, `--locales en-US`, `--locales en-GB`, `--locales en-IN` and `--locales en-AU`.
  *Expected:* Info page, step 3: Tap “Save another way” → KeltKey Dev (curly double quotes), and step 2 "account’s" with a curly apostrophe; introduction: "copied out — not even by KeltKey" (em dash). `values/` (en-US) shows straight "Save another way" and "account's"; `values-en-rGB/` shows ‘Save another way’ and " – ". With `en` the same Canadian texts; with `en-US` the US texts of `values/`; with `en-GB`, `en-IN` and `en-AU` the UK texts of `values-en-rGB/`. Zoom in on a screenshot to tell the glyphs apart.
  **Result:** ✅ 2026-10-18 — as expected: `en-CA` and `en` show the Canadian texts, `en-US` the US texts, `en-GB`, `en-IN` and `en-AU` the UK texts; recorded in `i18n/LANGUAGES.md`.

- [x] **101. Dutch** (`nl-NL`, `values-nl-rNL/`). Setting: `--locales nl-NL`.
  *Expected:* Info page, heading below the introduction: "Een toegangssleutel maken"; step 3: Tik op ‘Op een andere manier opslaan’ → KeltKey Dev. `values/` would show "Creating a passkey".
  **Result:** ✅ 2026-10-18 — as expected; recorded in `i18n/LANGUAGES.md`.

- [x] **102. Finnish** (`fi-FI`, `values-fi-rFI/`). Setting: `--locales fi-FI`.
  *Expected:* Info page, heading: "Avainkoodin luominen"; step 3: Napauta ”Tallenna eri tavalla” → KeltKey Dev (”…” on both sides). `values/` would show "Creating a passkey".
  **Result:** ✅ 2026-10-18 — as expected; recorded in `i18n/LANGUAGES.md`.

- [x] **103. Polish** (`pl-PL`, `values-pl-rPL/`). Setting: `--locales pl-PL`.
  *Expected:* Info page, heading: "Tworzenie klucza dostępu"; step 3: Kliknij „Zapisz w inny sposób” → KeltKey Dev. `values/` would show "Creating a passkey".
  **Result:** ✅ 2026-10-18 — as expected; recorded in `i18n/LANGUAGES.md`.

- [x] **104. Czech** (`cs-CZ`, `values-cs-rCZ/`). Setting: `--locales cs-CZ`.
  *Expected:* Info page, heading: "Vytvoření přístupového klíče"; step 3: Klepněte na „Uložit jinak“ → KeltKey Dev. `values/` would show "Creating a passkey"; Slovak would show "Vytvorenie prístupového kľúča".
  **Result:** ✅ 2026-10-18 — as expected; recorded in `i18n/LANGUAGES.md`.

- [x] **105. Slovak** (`sk-SK`, `values-sk-rSK/`). Setting: `--locales sk-SK`.
  *Expected:* Info page, heading: "Vytvorenie prístupového kľúča"; step 3: Klepnite na „Uložiť inak“ → KeltKey Dev. `values/` would show "Creating a passkey"; Czech would show "Vytvoření přístupového klíče".
  **Result:** ✅ 2026-10-18 — as expected; recorded in `i18n/LANGUAGES.md`.

- [x] **106. Ukrainian** (`uk-UA`, `values-uk-rUA/`). Setting: `--locales uk-UA`.
  *Expected:* Info page, heading: "Створення ключа доступу"; step 3: Натисніть «Зберегти інший спосіб» → KeltKey Dev. `values/` would show "Creating a passkey".
  **Result:** ✅ 2026-10-18 — as expected; recorded in `i18n/LANGUAGES.md`.

- [x] **107. Romanian** (`ro-RO`, `values-ro-rRO/`). Setting: `--locales ro-RO`.
  *Expected:* Info page, heading: "Crearea unei chei de acces"; step 3: Atinge „Salvează altfel” → KeltKey Dev. `values/` would show "Creating a passkey".
  **Result:** ✅ 2026-10-18 — as expected; recorded in `i18n/LANGUAGES.md`.

- [x] **108. Hungarian** (`hu-HU`, `values-hu-rHU/`). Setting: `--locales hu-HU`.
  *Expected:* Info page, heading: "Azonosítókulcs létrehozása"; step 3: Koppintson a következőre: „Mentés más módon” → KeltKey Dev. `values/` would show "Creating a passkey".
  **Result:** ✅ 2026-10-18 — as expected; recorded in `i18n/LANGUAGES.md`.

- [x] **109. Turkish** (`tr-TR`, `values-tr-rTR/`). Setting: `--locales tr-TR`.
  *Expected:* Info page, heading: "Geçiş anahtarı oluşturma"; step 3: Şuna dokunun: “Başka şekilde kaydet” → KeltKey Dev. `values/` would show "Creating a passkey".
  **Result:** ✅ 2026-10-18 — as expected; recorded in `i18n/LANGUAGES.md`.

- [x] **110. Greek** (`el-GR`, `values-el-rGR/`). Setting: `--locales el-GR`.
  *Expected:* Info page, heading: "Δημιουργία κλειδιού πρόσβασης"; step 3: Πατήστε «Αποθ. με άλλο τρόπο» → KeltKey Dev. `values/` would show "Creating a passkey".
  **Result:** ✅ 2026-10-18 — as expected; recorded in `i18n/LANGUAGES.md`.

- [x] **111. Japanese** (`ja-JP`, `values-ja-rJP/`). Setting: `--locales ja-JP`.
  *Expected:* Info page, heading: "パスキーの作成"; step 3: 「別の方法を保存」→ KeltKey Dev の順にタップしてください (quotes 「…」). `values/` would show "Creating a passkey".
  **Result:** ✅ 2026-10-18 — as expected; recorded in `i18n/LANGUAGES.md`.

- [x] **112. Korean** (`ko-KR`, `values-ko-rKR/`). Setting: `--locales ko-KR`.
  *Expected:* Info page, heading: "패스키 만들기"; step 3: ‘다른 방법으로 저장하기’ → KeltKey Dev 순서로 탭하세요 (quotes ‘…’). `values/` would show "Creating a passkey".
  **Result:** ✅ 2026-10-18 — as expected; recorded in `i18n/LANGUAGES.md`.

- [x] **113. Chinese (Simplified)** (`zh-CN`, `values-zh-rCN/`). Setting: `--locales zh-CN`.
  *Expected:* Info page, heading: "创建通行密钥" (Simplified characters); step 3: 请点按“换一种方式保存”→ KeltKey Dev (quotes “…”). `values-zh-rTW/` would show "建立密碼金鑰" and 「儲存其他方式」, `values-zh-rHK/` "建立密鑰".
  **Result:** ✅ 2026-10-18 — as expected; recorded in `i18n/LANGUAGES.md`.

- [x] **114. Chinese (Traditional, Taiwan)** (`zh-TW`, `values-zh-rTW/`). Setting: `--locales zh-TW`.
  *Expected:* Info page, heading: "建立密碼金鑰"; step 3: 請輕觸「儲存其他方式」→ KeltKey Dev; introduction: "安全硬體". `values-zh-rHK/` would show "建立密鑰", "輕按" and "安全硬件"; `values-zh-rCN/` "创建通行密钥".
  **Result:** ✅ 2026-10-18 — as expected; recorded in `i18n/LANGUAGES.md`.

- [x] **115. Chinese (Traditional, Hong Kong)** (`zh-HK`, `values-zh-rHK/`). Setting: `--locales zh-HK`.
  *Expected:* Info page, heading: "建立密鑰"; step 3: 請輕按「儲存其他方式」→ KeltKey Dev; introduction: "安全硬件". `values-zh-rTW/` would show "建立密碼金鑰", "輕觸" and "安全硬體".
  **Result:** ✅ 2026-10-18 — as expected; recorded in `i18n/LANGUAGES.md`.

- [x] **116. Indonesian** (`id-ID`, `values-in-rID/`). Setting: `--locales id-ID`.
  *Expected:* Info page, heading: "Membuat kunci sandi"; step 3: Ketuk “Simpan dengan cara lain” → KeltKey Dev. `values/` would show "Creating a passkey" (as it would if the folder were named `values-id-rID`, which Android never uses).
  **Result:** ✅ 2026-10-18 — as expected; recorded in `i18n/LANGUAGES.md`.

- [x] **117. Vietnamese** (`vi-VN`, `values-vi-rVN/`). Setting: `--locales vi-VN`.
  *Expected:* Info page, heading: "Tạo khoá truy cập"; step 3: Nhấn vào “Lưu theo cách khác” → KeltKey Dev. `values/` would show "Creating a passkey".
  **Result:** ✅ 2026-10-18 — as expected; recorded in `i18n/LANGUAGES.md`.

- [x] **118. Arabic** (`ar`, `values-ar/`). Setting: `--locales ar`.
  *Expected:* Info page, heading: "إنشاء مفتاح مرور"; step 3: انقر على «الحفظ بطريقة أخرى» ← KeltKey Dev. Second criterion: the layout is mirrored (back arrow on the right of the Info page's top bar, text right-aligned). `values/` would show "Creating a passkey" (the layout is mirrored in either case, since the direction follows the locale).
  **Result:** ✅ 2026-10-18 — as expected; recorded in `i18n/LANGUAGES.md`.

- [x] **119. Hebrew** (`he-IL`, `values-iw-rIL/`). Setting: `--locales he-IL`.
  *Expected:* Info page, heading: "יצירת מפתח גישה"; step 3: לוחצים על "שמירה בדרך אחרת" ← KeltKey Dev. Second criterion: the layout is mirrored (back arrow on the right of the Info page's top bar, text right-aligned). `values/` would show "Creating a passkey" (as it would if the folder were named `values-he-rIL`, which Android never uses; the layout is mirrored in either case, since the direction follows the locale).
  **Result:** ✅ 2026-10-18 — as expected; recorded in `i18n/LANGUAGES.md`.

## Findings

None: nothing deviated from an expected result.
