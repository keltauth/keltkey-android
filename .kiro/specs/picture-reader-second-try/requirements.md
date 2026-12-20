# Requirements: the picture reader's second try

Related: [design](design.md) · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [totp-codes design](../totp-codes/design.md)

## Introduction

KeltKey's still-picture reader answers "KeltKey found no QR code in this picture." for some valid QR codes. Emulator
checks 154 and 156 (part G5b, API 34 and 37) each pick such a picture with *Use a picture instead*:
`qr-zxing-miss-154.png`, a valid TOTP code, and `qr-zxing-miss-156.png`, a TOTP code KeltKey cannot use. ZXing's
`QRCodeReader` stops its search for finder patterns at a run of data modules that looks like one, before it reaches
the real third pattern, and then fails. After this change, a picture that `QRCodeReader` cannot read is decoded a
second time with ZXing's `QRCodeMultiReader`, which searches the whole picture. A picture the first try reads gives
the same text as before. No text changes and no dependency changes.

The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log-authority), which is
the authority.

## Glossary

- **Picture reader:** `QrImageReader` and its decoding step `decodeLuminance` in `app/src/main/java/app/keltkey/totp/QrImageReader.kt`
  (totp-codes §6.6).
- **First try:** ZXing core's `QRCodeReader` with `HybridBinarizer`, `POSSIBLE_FORMATS = QR_CODE` and `TRY_HARDER`, as
  before this change.
- **Second try:** ZXing core's `QRCodeMultiReader` on the same binarized picture with the same hints (M1, T1).
- **The two pictures:** `.github/workflows/emulator-checks/qr-zxing-miss-154.png` (SHA-256
  `5d4d0d8756f761e86f40cd7c03e4de1b25ffbb687f5ef27bd40979cb5ac744b3`) and
  `.github/workflows/emulator-checks/qr-zxing-miss-156.png` (SHA-256
  `7dac50cf2dc95f293d632ab6e9b4dfd5db03ccd3f4036290e0a9e9f4676dfc1c`).

## Requirements

### Requirement 1: Decoding

1. WHEN the picture reader decodes `qr-zxing-miss-154.png`, IT SHALL return the text
   `otpauth://totp/G5Miss:g5-miss-0036?secret=4QPQ7O7QCMD4LUJB734QBEHLPJDT3CUQ&issuer=G5Miss`, so the app shows the
   check screen with that code.
2. WHEN the picture reader decodes `qr-zxing-miss-156.png`, IT SHALL return the text
   `otpauth://totp/G5Bad:g5-b-2957a0?secret=1`, so the app shows "This QR code contains a TOTP code that KeltKey
   cannot use." (`qr_invalid_code`) with *Done*.
3. WHEN neither try decodes a QR code and neither throws an exception other than `NotFoundException`,
   `ChecksumException` or `FormatException`, THE picture reader SHALL return `NoQr`, so the app shows "KeltKey found
   no QR code in this picture." (`picture_no_qr`).
4. WHEN the first try reads a picture, THE picture reader SHALL return the same text as before this change.
5. THE picture SHALL be decoded on the phone, inside KeltKey's process, and THE picture reader SHALL zero the raw
   bytes and every `BYTE_SEGMENTS` array of every result it receives from either try, as totp-codes R3.10 requires.
6. A picture the app cannot load, or whose decoding fails with any other exception, SHALL still give `Unreadable`,
   as before.

### Requirement 2: Verification and documentation

1. `QrImageReaderTest` SHALL decode both pictures through `decodeLuminance` and SHALL expect the texts of R1.1 and
   R1.2. These tests fail before this change and pass after it.
2. THE change SHALL add, replace or upgrade no dependency; `gradle/libs.versions.toml` and
   `gradle/verification-metadata.xml` SHALL stay unchanged (T4).
3. No user-visible string in any language and no line of `i18n/TRANSLATION_KEYS.md` SHALL change.
4. `TECHNICAL.md` SHALL list this spec in its *Specs* table, and every comment and `job.info` text of `g5.py` that
   describes KeltKey or ZXing 3.5.4 as missing the two pictures, or the two sub-checks as failing until the picture
   reader is fixed, SHALL describe the fixed state (design §6).
5. The gate of design §7 SHALL pass, with no new lint baseline or suppression.

## Acceptance criteria

1. `./gradlew --no-daemon testDevUnitTest --tests 'app.keltkey.totp.QrImageReaderTest' --tests 'app.keltkey.totp.QrResultsTest'`
   passes, including `decodesTheValidTotpCodeOfCheck154` and `decodesTheUnusableTotpCodeOfCheck156`.
2. `QrImageReaderTest` has a test in which a QR code that the first try reads gives its text, and a test in which a
   picture without a QR code gives `NoQr`.
3. `QrResultsTest` has a test in which two results give the first result's text with all four of their arrays zeroed,
   and a test in which an empty array gives `null`.
4. The three gate commands of design §7 end with BUILD SUCCESSFUL.
5. `git diff origin/main -- gradle/ app/src/main/res/ i18n/` is empty.
6. An `emulator-checks` run of part G5 on API 34 and API 37 on the change's branch passes sub-checks 154 and 156 of
   job G5b on both, and the pull request links that run, or the pull request says why the run could not be made.

## Out of scope

- The camera decoder `QrAnalyzer`, which keeps one `QRCodeReader` try per frame (totp-codes §6.5).
- The mask choice of `.github/workflows/emulator-checks/qr.py`, which makes such codes more frequent than usual
  encoders do; its codes are valid.
- `TESTS.md`, whose checks 154 and 156 keep their entries and results.
