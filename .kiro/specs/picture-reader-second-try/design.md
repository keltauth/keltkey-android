# KeltKey — Design: the picture reader's second try

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [totp-codes design](../totp-codes/design.md) · [emulator-checks design](../emulator-checks/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M3**, its technical decisions **T1–T4**. Decisions and
sections of earlier specs are always qualified with their spec folder name.

## 0. Decision log (authority)

### Maintainer decisions

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MAY | **When `QRCodeReader` finds no QR code in a still picture, KeltKey decodes the picture a second time with ZXing core's `QRCodeMultiReader`** (ZXing core 3.5.4, no new dependency). A picture the first try reads is decoded as before. | **totp-codes T30**, as far as a still picture is decoded with `QRCodeReader` only and `QRCodeMultiReader` is rejected; **totp-codes §6.6**, as far as `QRCodeReader`'s `NotFoundException`, `ChecksumException` and `FormatException` give `NoQr` without a second try |
| M2 | MAY | **When the second try finds several codes, KeltKey takes the first result**; the raw bytes of every result are zeroed. | **totp-codes T30**, as far as it rejects `QRCodeMultiReader` because a picture can hold several codes |
| M3 | MAY | **The extra decoding time of the second try is accepted** for a picture that the first try cannot read, including a picture without a QR code. | — |

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **The second try runs on the first try's `BinaryBitmap`.** `HybridBinarizer` is deterministic and `BinaryBitmap` caches its black matrix; the first try's detector only reads that matrix, because sampling writes into a new matrix. Reusing it saves a second binarization of up to 2560 × 2560 px. The second try uses the same hints, `POSSIBLE_FORMATS = QR_CODE` and `TRY_HARDER = true`. | — | §3.1 |
| T2 | **`QrResults.takeFirstText(results: Array<Result>): String?`** calls `takeText` on every result, so every result's raw bytes and `BYTE_SEGMENTS` arrays are zeroed, and returns the first text, or `null` for an empty array. | — | §3.2 |
| T3 | **The second try gives `NoQr` on an empty array and on `NotFoundException`, `ChecksumException` or `FormatException`.** In 3.5.4, `decodeMultiple` throws `NotFoundException` when the detector finds no candidate triangle, and returns an empty array when it finds triangles of which none decodes; it catches each candidate's `ReaderException` itself. `ChecksumException` and `FormatException` cannot come from 3.5.4's `decodeMultiple`. They are caught so that a later ZXing version cannot let a checked `ReaderException` escape `read`'s handlers, which catch only `RuntimeException`s. | — | §3.1, §4 |
| T4 | **No new or upgraded dependency.** `com.google.zxing.multi.qrcode.QRCodeMultiReader` is part of `com.google.zxing:core` 3.5.4, already pinned as `zxing = "3.5.4"` in `gradle/libs.versions.toml`; `gradle/verification-metadata.xml` does not change. Rejected: a second try with **`PURE_BARCODE`** (it reads a picture that holds nothing but the code; it missed all 9 codes placed inside a 1080 × 2400 screenshot), a second try **rotated by 90°** (a different scan order that only happens to reach the real pattern first; a code can have false patterns in both orientations), **rescaling, cropping, padding, `GlobalHistogramBinarizer` and inversion** (none reads both pictures, or only at single scale factors by chance), **zxing-cpp** and **ML Kit** (totp-codes T1), **BoofCV** (a large new dependency for one feature), **ZXing core 3.6.0** (its QR change relaxes the candidate filter for few candidates, a different failure from the early stop here). | — | §2 |

## 1. Overview

`decodeLuminance` decodes the picture with `QRCodeReader` and makes a second try with `QRCodeMultiReader` only when
the first one throws. ZXing core stays the only decoder, on the phone and inside KeltKey's process, as totp-codes
R3.10 and R15.3 require; the first try is the camera's reader with `TRY_HARDER` added, as before. Only the pictures
that the first try cannot read take longer. `QrImageReader.decode(bitmap)` copies the bitmap's luminance into one
app-owned array, passes it to `decodeLuminance`, and zeroes the row, the array and the bitmap in `finally`.
`QrImageReader.read`, the camera's `QrAnalyzer` and every caller of `PictureText` are unchanged.

**Technology stack (locked):** the app's own (Kotlin, JVM unit tests with JUnit 4) and ZXing core 3.5.4, already a
dependency. No new dependency, no new permission, no new string, no schema change.

## 2. The cause

The two pictures are clean, axis-aligned codes with whole-pixel modules (154: version 6, 41 modules of 9 px; 156:
version 3, 29 modules of 12 px), and `HybridBinarizer` gives a correct bit matrix. ZXing 3.5.4's
`FinderPatternFinder.find` scans the rows from the top and stops as soon as it holds three confirmed candidates of
similar module size. In both pictures, a run of data modules between the top patterns and the real bottom-left pattern
has the finder pattern's 1:1:3:1:1 shape and passes the cross-checks. It becomes the third candidate, and the scan ends
before it reaches the real bottom-left pattern:

| Picture | Real patterns (centres, px) | False third candidate | Result of the first try |
|---|---|---|---|
| 154 | (86.5, 86.5), (392.5, 86.5); bottom-left ≈ (86.5, 392.5) never found | (158.5, 280.0) | a skewed triangle, sampling fails: `NotFoundException` |
| 156 | (108, 108), (372, 108); bottom-left ≈ (108, 372) never found | (120, 198) | a version-1 grid instead of version 3: `FormatException` |

`QRCodeReader` makes no attempt with other candidates, and `TRY_HARDER` only lowers the row step, which is already at
its minimum of 3 rows at 480 px. `QRCodeMultiReader`'s `MultiFinderPatternFinder` scans the whole picture without the
early stop and tries the candidate triangles until one decodes.

The pictures come from `qr.py`, which always uses mask 0. Usual encoders choose the mask with the lowest penalty, and
the penalty rule against 1:1:3:1:1 runs makes such false patterns rare in their codes. Mask 0 is still valid.

Measured on the JVM with ZXing core 3.5.4 (right / wrong / missed):

| Set | First try only | First try, then `QRCodeMultiReader` |
|---|---|---|
| 1,000 `qr.py` pictures at 480 px | 993 / 0 / 7 | 1000 / 0 / 0 |
| 200 `qr.py` scenes at 1280 × 960 | 200 / 0 / 0 | 200 / 0 / 0 |
| the 1,000 pictures rotated by 9°, sheared, on grey, with noise | 999 / 0 / 1 | 1000 / 0 / 0 |
| the 2 pictures and the 7 misses, each inside a 1080 × 2400 screenshot | 0 / 0 / 9 | 9 / 0 / 0 |

On a 2400 × 2400 picture with 25 codes, the two tries took 111–264 ms against 18–104 ms for the first try alone on the
same JVM; a phone is slower (M3).

## 3. The change

### 3.1 `decodeLuminance` (M1, T1, T3)

In `app/src/main/java/app/keltkey/totp/QrImageReader.kt`, with the import
`com.google.zxing.multi.qrcode.QRCodeMultiReader`. Both tries use the file-level `pictureHints`,
`POSSIBLE_FORMATS = QR_CODE` and `TRY_HARDER = true`:

```kotlin
internal fun decodeLuminance(luminance: ByteArray, width: Int, height: Int): PictureText {
    val source = PlanarYUVLuminanceSource(luminance, width, height, 0, 0, width, height, false)
    val bitmap = BinaryBitmap(HybridBinarizer(source))
    val first = try {
        QRCodeReader().decode(bitmap, pictureHints)
    } catch (e: NotFoundException) {
        null
    } catch (e: ChecksumException) {
        null
    } catch (e: FormatException) {
        null
    }
    if (first != null) return PictureText.Text(QrResults.takeText(first))
    val results = try {
        QRCodeMultiReader().decodeMultiple(bitmap, pictureHints)
    } catch (e: NotFoundException) {
        return PictureText.NoQr
    } catch (e: ChecksumException) {
        return PictureText.NoQr
    } catch (e: FormatException) {
        return PictureText.NoQr
    }
    return QrResults.takeFirstText(results)?.let { PictureText.Text(it) } ?: PictureText.NoQr
}
```

The KDoc of `decodeLuminance` describes both tries and cites this spec's M1, M2 and totp-codes §6.6. The class KDoc of
`QrImageReader`, which says the luminance is "decoded with `QRCodeReader` and `TRY_HARDER`", says instead that it is
decoded with `QRCodeReader` and `TRY_HARDER` and, if that finds no code, with `QRCodeMultiReader`, and cites this spec
next to totp-codes §6.6, T30 and R15.

### 3.2 `QrResults.takeFirstText` (M2, T2)

In `app/src/main/java/app/keltkey/totp/QrResults.kt`, next to `takeText`:

```kotlin
/** Zeroes every result of [results] as [takeText] does, and returns the first one's text, or null if there is none. */
fun takeFirstText(results: Array<Result>): String? = results.map { takeText(it) }.firstOrNull()
```

The object's KDoc cites this spec next to totp-codes §6.5, §6.6, T22 and T30.

## 4. Errors and edge cases

| Case | Outcome | Logged |
|---|---|---|
| The first try reads the picture | its text, as before (R1.4); no second try (M1) | no, as before |
| The first try throws one of its three exceptions, the second try finds one code | that code's text (R1.1, R1.2) | no |
| The second try finds several codes | the first in ZXing's order (M2); all are zeroed | no |
| The second try throws `NotFoundException`, `ChecksumException` or `FormatException`, or returns an empty array | `NoQr` → `picture_no_qr` (R1.3, T3) | no, as before for `NoQr` |
| Any other exception in either try (`IllegalArgumentException`, another `RuntimeException`) | `Unreadable` through `read`'s existing handlers (R1.6) | WARN with the class name only, as before |
| `OutOfMemoryError` in either try | `Unreadable` through `read`'s existing handler | WARN with the class name only, as before |
| Structured-append parts in one picture | `decodeMultiple` merges them into one result, which is zeroed; ZXing drops the parts' own arrays, which are left to garbage collection like ZXing's other internal copies (totp-codes T1) | no |
| Several pictures at once (up to 20, totp-codes T31) | each picture is decoded on its own; each that the first try cannot read takes the second try (M3) | as before |

Every outcome is recoverable: the caller (`AddCodeViewModel`) shows the existing message or screen for the
`PictureText` it receives. The picture, its URI and its text are never logged, as before. The luminance array stays
owned and zeroed by `QrImageReader.decode(bitmap)`; `decodeLuminance` does not keep a reference to it after returning.
The invariant that every decoded result's bytes are zeroed (R1.5) is owned by `QrResults`, because both decoders use
it and it is the one place that touches a ZXing `Result` before its text leaves the decoder.

## 5. Files

| File | Change |
|---|---|
| `app/src/main/java/app/keltkey/totp/QrImageReader.kt` | §3.1 |
| `app/src/main/java/app/keltkey/totp/QrResults.kt` | §3.2 |
| `app/src/test/java/app/keltkey/totp/QrImageReaderTest.kt` | §7 |
| `app/src/test/java/app/keltkey/totp/QrResultsTest.kt` | §7 |
| `TECHNICAL.md` | §6 |
| `.github/workflows/emulator-checks/g5.py` | §6, comments and one `job.info` text only |

## 6. Documentation

- `TECHNICAL.md`: the row `| — | The picture reader's second try | \`picture-reader-second-try\` |` at the end of the
  *Specs* table, after the `emulator-checks-run-number` row. Its sentences that QR codes are decoded with ZXing inside
  KeltKey's own process stay true and stay unchanged.
- `.github/workflows/emulator-checks/g5.py`, without a change to any check, file name, SHA-256 or expected text:
  - The whole comment block above `HERE =` becomes:

    ```python
    # Two static sub-checks (maintainer decision 2026-12-15), each a committed picture with a valid QR code that ZXing
    # core 3.5.4's QRCodeReader with HybridBinarizer and TRY_HARDER, KeltKey's first try, misses, while ZXing's Decoder on
    # the same matrix and ZXing with PURE_BARCODE (and zxing-cpp for the first) read them. KeltKey's second try with
    # QRCodeMultiReader reads both (spec picture-reader-second-try).
    # 156: the refused code that failed in run 49421034010 (G5 API 34): QRCodeReader throws FormatException; KeltKey must
    #      answer qr_invalid_code ("cannot use"), not picture_no_qr.
    # 154: a valid TOTP code (the QR of ZXING_MISS_154's link, qr.png size 480): QRCodeReader throws NotFoundException;
    #      KeltKey must open the check screen with oathtool's code, not answer picture_no_qr.
    ```

  - `static_picture`'s `job.info` text "ZXing 3.5.4 misses this valid code, so this sub-check fails until KeltKey's
    picture reader is fixed" becomes "ZXing 3.5.4's QRCodeReader misses this valid code; KeltKey's second try must
    read it".
  - The comment in `step9` `# 154, static sub-check: a valid TOTP code that ZXing 3.5.4 misses (see ZXING_MISS_154).`
    becomes `# 154, static sub-check: a valid TOTP code that ZXing 3.5.4's QRCodeReader misses (see ZXING_MISS_154).`
- `README.md`, `ROADMAP.md`, `TESTS.md`, the strings and `i18n/TRANSLATION_KEYS.md` are unchanged. Merged
  `device-test.md` files that describe the two sub-checks as failing are historical records and stay unchanged.

## 7. Testing

Unit tests (JVM, no device; `ImageDecoder` and `Bitmap` cannot run there, so the tests start at `decodeLuminance`):

| Class | What it covers |
|---|---|
| `totp/QrImageReaderTest` | `decodesTheValidTotpCodeOfCheck154` and `decodesTheUnusableTotpCodeOfCheck156` (R1.1, R1.2), which read the committed pictures, check their SHA-256, convert them with `QrResults.luminance` and expect the texts of R1.1 and R1.2; `decodesACodeTheFirstTryReads`, the text `otpauth://totp/Test:alice?secret=JBSWY3DPEHPK3PXP&issuer=Test` encoded with `QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 480, 480)` and turned into a 480 × 480 luminance array with `if (matrix[x, y]) 0 else 0xFF.toByte()` for each pixel, gives that text (R1.4; ZXing 3.5.4's `QRCodeReader` reads it on the first try); `aPictureWithoutAQrCodeHasNoQr`, an all-white 480 × 480 array gives `NoQr` (R1.3). The class KDoc names this spec. |
| `totp/QrResultsTest` | new: two results, built like the existing tests from `Result` with `BarcodeFormat.QR_CODE` and `ResultMetadataType.BYTE_SEGMENTS`, give the first text, and both raw-bytes arrays and both byte segments are zeroed; new: an empty array gives `null` (T2, T3) |

Filtered run: `./gradlew --no-daemon testDevUnitTest --tests 'app.keltkey.totp.QrImageReaderTest' --tests 'app.keltkey.totp.QrResultsTest'`
(`testDevDebugUnitTest` does not take `--tests`).

The gate, in the environment of [`keltkey-build-env.md`](../../steering/keltkey-build-env.md):

- `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug`
- `LOGGING=off ./gradlew --no-daemon assembleDev`
- `./gradlew --no-daemon assembleInsecure testInsecureUnitTest lintInsecure`

If `g5.py` changes, `python3 .github/workflows/emulator-checks/plan-test.py` and
`python3 .github/workflows/emulator-checks/report-test.py` pass, as `tests.yml` runs them.

On the emulator: a `build-apk` run on the change's branch, after its last commit under `app/`, with all four
checkboxes ticked (`NOLOG`, `INSECURE`, `FAKERELEASE`, `TEST_APPS`), because `emulator-checks` uses only a run with
the artifacts of builds D, N, R and I and the test apps (emulator-checks T3, emulator-checks-split M1). Then an
`emulator-checks` run on that branch with group G5 only, `API_34` and `API_37`, and that run's number as `BUILD_RUN`;
sub-checks 154 and 156 of job G5b pass on both API levels. This needs no physical device, so the spec has no
`device-test.md`.
