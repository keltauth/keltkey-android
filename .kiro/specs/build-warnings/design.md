# KeltKey — Design: the warnings in the build

Related: [requirements](requirements.md) ("R*n*") · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [build environment](../../steering/keltkey-build-env.md) · [workflow rules](../../steering/keltkey-workflows.md) · [totp-codes design](../totp-codes/design.md) · [release-without-logging design](../release-without-logging/design.md) · [codeql-kotlin-hold design](../codeql-kotlin-hold/design.md) · [emulator-checks design](../emulator-checks/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M16**, its technical decisions **T1–T7**. Decisions of
earlier specs are qualified with their spec folder name; so is the first citation in a comment
(`build-warnings M4`).

## 0. Decision log

### Maintainer decisions

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MAY | **The import screen's `ListItem`** uses the overload whose headline is the trailing `content` lambda; the entries look the same. | — |
| M2 | MAY | **The secret field is a Material 3 `OutlinedSecureTextField`.** Its text is a `TextFieldState` in `AddCodeViewModel`, never in saved state. | totp-codes §7.4 (`PasswordVisualTransformation()` / `VisualTransformation.None`) |
| M3 | MAY | **Copy and cut are blocked for the secret field in both states**, masked and shown. | — |
| M4 | MUST NOT | **With Android's *Show passwords* setting off, the masked secret field reveals no typed character.** If the field's reveal of the last typed character does not follow that setting, the field never reveals it. | — |
| M5 | MAY | **With *Show passwords* on, the masked secret field briefly reveals the last typed character**, as Android's password fields do. | — |
| M6 | MAY | **While the secret field is shown, TalkBack announces a password field** and does not read the characters. | — |
| M7 | MAY | **New checks for M3–M6 from 493, in emulator group G5;** the existing checks of the secret field run again. | — |
| M8 | MAY | **`app/lint.xml` ignores `Typos` for exactly `values-de-rCH/strings.xml` and `values-nb-rNO/strings.xml`**, with the reason as a comment. No translation changes. | — |
| M9 | MAY | **`app/lint.xml` disables `UnusedTranslation`.** | — |
| M10 | MAY | **The two `apply()` writes of `AppSettings` use the KTX `edit { }`; the eight `commit()` writes are suppressed one by one**, each with a comment that `commit()` is called directly because its result is used. | — |
| M11 | MAY | **The Play bundle has no language splits.** The size increase is measured and stated. | — |
| M12 | MAY | **`app/lint.xml` ignores `VectorPath` for `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml` and `ic_logo.xml`**, with the reason. | — |
| M13 | MAY | **Resource shrinking is on for the release builds and the dev build without logging.** The release-build checks run again. | release-without-logging T3 ("No resource shrinking") |
| M14 | MAY | **`GradleDependency` and `NewerVersionAvailable` stay enabled; `app/lint.xml` ignores only the `NewerVersionAvailable` finding for `org.jetbrains.kotlin.plugin.compose`**, with a comment naming the Kotlin hold (codeql-kotlin-hold M1). | — |
| M15 | MAY | **Warnings fail the build:** Kotlin `allWarningsAsErrors` and lint `warningsAsErrors`. `GradleDependency` and `NewerVersionAvailable` have severity `informational` in `app/lint.xml`, so they stay in the report and do not fail the build. | — |
| M16 | MAY | **The job summary of `build` lists the version findings as a table** (package, version in use, version available), read from `app/build/reports/lint-results-dev.sarif`, or one line when there are none. The same step prints one `::notice` per finding at its line in `gradle/libs.versions.toml`. A standard-library Python script in `.github/workflows/build-apk/`, with a test in the workflow `tests` that `tests/changes.sh` selects. | — |

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **Lint and Kotlin configuration.** `app/lint.xml` holds every ignore and every severity override, each with its reason as an XML comment; only `lint.xml` can ignore per file or per message. A `lint { }` block in `android { }` of `app/build.gradle.kts` sets `lintConfig = file("lint.xml")` and `warningsAsErrors = true`. `kotlin { compilerOptions { allWarningsAsErrors = true } }` sits in the same file. CI treats this as a build-system change and runs the strict mode for this pull request. | — | §1 |
| T2 | **The secret field:** the masked state uses `TextObfuscationMode.RevealLastTyped`, the shown state `TextObfuscationMode.Visible`. An `InputTransformation` clears the error on a user edit. The view model clears the text and its undo history together. | — | §2 |
| T3 | **The `UseKtx` suppressions** are `@SuppressLint("UseKtx")` on each of the eight setters or functions that hold one `commit()` call. | — | §3 |
| T4 | **No language splits:** `bundle { language { enableSplit = false } }` in `android { }`. | — | §4 |
| T5 | **Resource shrinking:** `isShrinkResources = !devLogging` in the `dev` build type, `isShrinkResources = true` in `release`; no `keep.xml`. | — | §5 |
| T6 | **The summary script** `.github/workflows/build-apk/dependency-updates.py` and its test `dependency-updates-test.py`, run by the step *List newer dependency versions* in the normal and strict modes. | — | §6 |
| T7 | **The checks** 493–499 (§8). | — | §8 |

## Overview

The change touches two Compose screens (`ImportScreen.kt`, `TextScreen.kt`), the view model and route of the add
screens (`AddCodeViewModel.kt`, `CodesRoute.kt`), `AppSettings.kt` and the build configuration
(`app/build.gradle.kts`, a new `app/lint.xml`). In CI it adds one step to the job `build` of `build-apk.yml`, a
script with its test, and one job of `tests.yml`. The technology stack stays as it is: Kotlin 2.4.21, Compose BOM
2026.12.00 (material3 1.5.0, foundation 1.13.1), AGP 9.4.1, Gradle 9.8.1, and Python 3 with its standard library for
the workflow script. No dependency is added; `androidx.core:core-ktx` is already a dependency. No string resource and
no translation changes, so no step needs the translation model.

What remains afterwards:

| Source | Remains | Why |
|---|---|---|
| Lint | `GradleDependency` ×3 (`activity-compose`, `lifecycle-runtime-compose`, `lifecycle-viewmodel-compose`), informational | M14, M15; Dependabot updates them |
| CI log | `sdkmanager` deprecation ×3 in `build` (two from `android-actions/setup-android`, one from *Install Android platform and build tools*), and the same step in the other build jobs, `codeql.yml` and `prepare-play-hsm.yml` | This change does not touch the SDK setup |
| Gradle | The hint "Consider enabling configuration cache" | A hint, not a warning |
| The dev build | "This APK is signed with a debug key of this build environment" | Intended |

## 1. Lint and Kotlin configuration (T1, M8, M9, M12, M14, M15)

`app/lint.xml` (new):

```xml
<?xml version="1.0" encoding="UTF-8"?>
<!-- Lint configuration of the app (build-warnings T1). Every entry states its reason. -->
<lint>
    <!-- Swiss German writes "ss", never "ß" (ausserhalb, schliessen); Norwegian Bokmål writes "internett" in
         lower case. Lint's Typos list knows neither (build-warnings M8). -->
    <issue id="Typos">
        <ignore path="src/main/res/values-de-rCH/strings.xml" />
        <ignore path="src/main/res/values-nb-rNO/strings.xml" />
    </issue>
    <!-- Android names Indonesian and Hebrew folders with the legacy codes in and iw, while locales_config.xml lists
         id-ID and he-IL; lint does not map them. TranslationCatalogTest keeps folders and locales_config.xml in
         step (build-warnings M9). -->
    <issue id="UnusedTranslation" severity="ignore" />
    <!-- Generated artwork (design/gen_logo.py); minSdk 34 draws vectors natively, and no simpler variant of the
         logo exists (build-warnings M12). -->
    <issue id="VectorPath">
        <ignore path="src/main/res/drawable/ic_launcher_foreground.xml" />
        <ignore path="src/main/res/drawable/ic_launcher_monochrome.xml" />
        <ignore path="src/main/res/drawable/ic_logo.xml" />
    </issue>
    <!-- Newer versions are reported, but do not fail the build: Dependabot proposes the updates, and the summary of
         build-apk's job build lists them (build-warnings M14-M16). -->
    <issue id="GradleDependency" severity="informational" />
    <issue id="NewerVersionAvailable" severity="informational">
        <!-- The Kotlin hold: .github/dependabot.yml keeps the Compose compiler plugin, whose version is Kotlin's,
             below the version CodeQL supports (codeql-kotlin-hold M1). Remove this entry with the hold. -->
        <ignore regexp="org\.jetbrains\.kotlin\.plugin\.compose" />
    </issue>
</lint>
```

The ignore names the coordinate, not a version, so the hold's version stays only in `dependabot.yml`
(codeql-kotlin-hold T2). `TECHNICAL.md`'s description of the hold gains that lifting it also removes this entry.

`app/build.gradle.kts`, in `android { }`:

```kotlin
// build-warnings T1: the configuration in lint.xml; a warning fails lint, informational findings do not.
lint {
    lintConfig = file("lint.xml")
    warningsAsErrors = true
}
```

In the existing `kotlin { compilerOptions { } }`: `allWarningsAsErrors = true`, with a comment citing
`build-warnings M15`. It applies to every Kotlin compilation of `:app`: main and unit-test sources, for every build
type. `buildSrc` and the test apps under `tools/test-apps/` are not affected. `lint.xml` applies to every variant, so
`lintInsecure` gives the same result as `lintDevDebug`.

`abortOnError` stays at its default (true). A warning then fails `lintDevDebug` with lint's own message, which
names the issue and the file. A Kotlin warning fails the compile task with "warnings found and -Werror specified".
Both failures are fatal for the build and are logged by Gradle. A Dependabot update that brings a new deprecation or
lint warning fails its deps-verify pull request until that pull request handles the warning.

## 2. The secret field (T2, M2–M6)

**`AddCodeViewModel`.** `var secretText by mutableStateOf("")` becomes `val secretState = TextFieldState()`. The
view model owns the invariant that the secret is never in saved state: the field's state lives only here, so
`rememberTextFieldState` (which saves to the `Bundle`) is never used for it. The two places that set
`secretText = ""` (after the import, line 199, and in `leave()`, line 716) call a private `clearSecret()`. It runs
`secretState.clearText()` and then `secretState.undoState.clearHistory()`, so the undo history keeps no earlier
text of the secret. The KDoc of the property keeps its text, with `TextFieldState` in place of the string.

**`CodesRoute`.** `TextScreen(secret = addVm.secretText, onSecretChange = …)` becomes
`TextScreen(secretState = addVm.secretState, …)`.

**`TextScreen`.** The parameters `secret` and `onSecretChange` become `secretState: TextFieldState`. The field:

```kotlin
OutlinedSecureTextField(
    state = secretState,
    label = { Text(stringResource(R.string.secret_label)) },
    textStyle = TextStyle(fontFamily = FontFamily.Monospace),
    // build-warnings M4, M5: masked, the last typed character follows Android's Show passwords setting.
    textObfuscationMode = if (shown) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
    inputTransformation = { if (!asCharSequence().contentEquals(originalText)) secretError = null },
    trailingIcon = { TextButton(onClick = { shown = !shown }) { Text(stringResource(if (shown) R.string.secret_hide else R.string.secret_show)) } },
    isError = secretError != null,
    supportingText = errorText(secretError),
    keyboardOptions = KeyboardOptions(
        capitalization = KeyboardCapitalization.Characters,
        autoCorrectEnabled = false,
        keyboardType = KeyboardType.Password,
    ),
    modifier = Modifier.fillMaxWidth(),
)
```

`submit` reads `val secret = secretState.text.toString()` once and uses it as before. The secret field is always
one line. `shown` stays `remember`, so a rotation masks the field again. The imports of `VisualTransformation` and
`PasswordVisualTransformation` go. The class KDoc keeps its wording; "the secret's text lives in `AddCodeViewModel`"
stays true.

**Why these choices.** In foundation 1.13.1, `BasicSecureTextField` blocks cut and copy in every obfuscation mode
and leaves paste in place (M3). Its `RevealLastTyped` mode reads Android's setting, which the bytecode shows
(`PlatformPasswordVisibilitySettingImpl`, `PlatformPasswordVisibilitySettingApi37`): below API 37 it reads
`Settings.System` `show_password` and observes changes; on API 37 it calls
`android.text.ShowSecretsSetting.shouldShowTouchInput` and `shouldShowPhysicalInput`. So the reveal follows the
setting, and M5 applies. One case does not follow it: when reading `show_password` fails, the library logs
"Failed to fetch show password setting, using value: true" and reveals. Check 494 verifies M4 on both API levels.
If check 494 shows a revealed character with the setting off, the masked state uses `TextObfuscationMode.Hidden`
instead (M4's second sentence), and the comment says why. The error is cleared through an `InputTransformation`
because it runs only on user edits. A clear by the view model or a restore after a rotation then keeps the error, as
`if (it != secret)` did, and no extra string copy of the secret is made.

**Unchanged results** (R2.1–R2.3, R2.8): masked on opening and after a rotation; *Show* / *Hide* with the existing
strings; the errors and their order (totp-codes §7.4); *Continue*, *Use camera instead* and *Use a picture instead*;
no `FLAG_SECURE` on the text screen.

**Edge cases.** A paste of a secret with spaces and hyphens is accepted as before, because `Base32.decode` receives
the same text. Process death empties the field (the view model is gone). A typed character that is revealed under
M5 is hidden again when the field loses focus or *Continue* is tapped (the library's focus handling). Changing
*Show passwords* while the screen is open takes effect for the next character, because the library observes the
setting.

**Accessibility (M6).** The secure field sets the password semantics in both states. Masked, TalkBack reads it as
before. Shown, TalkBack announces a password field and does not read the characters, unless the user has TalkBack's
own setting to speak passwords on. The *Show* / *Hide* button reads as before.

**The emulator step 2 of G5** reads the field's text from the accessibility tree ("137: Show reveals the secret as
typed"). If the secure field exposes masked text there while shown, the assertion becomes "the field is a password
node and *Hide* is shown". The visible secret is then verified by the screenshot of the step and by device check 137.

## 3. `AppSettings` (T3, M10)

The `apply()` writes at lines 49 (`providerSetupDone`) and 149 (`passkeysAdded`) become
`prefs.edit { putBoolean(…) }` and `prefs.edit { putLong(…) }` (`androidx.core.content.edit`, which applies by
default). The `passkeysAdded` increment stays inside its lock.

The eight `commit()` writes are the setters of `sendAttestation`, `totpEnabled`, `notificationsPrompted`,
`notificationsRequested`, `startView`, `confirmIconTapDownloads` and `iconSnackbarShown`, and `write` of the Welcome
acceptance storage. Each setter or function gets `@SuppressLint("UseKtx")` with one comment line:
"`commit()` directly: its result is logged / returned (build-warnings M10)". The existing comment at line 35 is
replaced by that comment, so only one comment states the reason. KTX's `edit(commit = true)` would discard the
result, and a reread cannot detect a failed write, because `SharedPreferences` updates its in-memory copy before the
disk write. The failure logs therefore stay; diagnostic builds need them. No behaviour changes; the existing tests
(`WelcomeAcceptanceTest`) cover the acceptance write's result.

## 4. The Play bundle's languages (T4, M11)

In `android { }` of `app/build.gradle.kts`:

```kotlin
// build-warnings M11: every install from the Play bundle has every language, so PrivacyPolicy's German resources
// (app-privacy-policy T5) and AppSettings' en_US reference text exist on every device.
bundle { language { enableSplit = false } }
```

This removes `AppBundleLocaleChanges`, which lint reports only when language splits are on. **Measuring:** build a
bundle on this branch and on its base with the release variables set to throwaway values. The developer address
is a placeholder of `example.org` (play-signing-organisation M25). Then run bundletool 1.18.3 from the Gradle cache:
`build-apks --mode=default` and `get-size total --dimensions=LANGUAGE`, for both bundles. `TECHNICAL.md` states the
difference of the download size for one language in KB. The estimate is at most the size of `resources.arsc`
(3.2 MB uncompressed in the dev APK, which also holds the pseudolocales). Check 496 records the result.

## 5. Resource shrinking (T5, M13)

In `app/build.gradle.kts`: the `dev` build type gets `isShrinkResources = !devLogging` next to
`isMinifyEnabled = !devLogging`, and `release` gets `isShrinkResources = true`. The comment of `release` drops
"and resource shrinking" and cites `build-warnings M13`. The `insecure` build type stays unminified and unshrunk.

The shrinker keeps resources referenced through `R`. A grep of `app/src/main` finds no `getIdentifier` and no lookup
by name. The raw resources (`public_suffix_list` in `AppContainer`, `privileged_apps` in `PrivilegedAllowlist`, the
license files and `aboutlibraries.json` in `Licenses`) are read through `R.raw`, so no `keep.xml` is needed. The
build-time checks `checkReleaseNoLogging` and `checkDevNoLogging` read dex code only and are not
affected. A resource removed wrongly shows as a crash or a missing text in checks 293–297 and 497. That is fatal for
the change, and the reference is then kept with `tools:keep`.

`TECHNICAL.md` (*R8*, line 148) changes "no resource shrinking" to "with resource shrinking".

## 6. The summary of newer versions (T6, M16)

**Files:** `.github/workflows/build-apk/dependency-updates.py` and `dependency-updates-test.py`, both standard
library only. The script is run as `python3 .github/workflows/build-apk/dependency-updates.py ‹sarif›`. It appends
to the file named by `GITHUB_STEP_SUMMARY` and prints the annotations to standard output.

**Input and validation.**

| Input | Rule | On failure |
|---|---|---|
| `‹sarif›` (argument) | Required; a path | Missing argument: usage message, exit 2 (a bug in the workflow; fails `build`) |
| The file | Optional: may not exist (a failed build before lint, or a strict run that wrote it elsewhere) | Summary line "Newer dependency versions: no lint report was written."; exit 0 |
| Its content | JSON object with `runs[].results[]`, at most 16 MiB | Unreadable or not that shape: `::warning::The lint report … cannot be read: ‹reason›`, summary line "Newer dependency versions: the lint report cannot be read."; exit 0 |
| A result | Counted when `ruleId` is `GradleDependency` or `NewerVersionAvailable` | Other results are skipped |
| Its message | Matches `^A newer version of (\S+) than (\S+) is available: (\S+)$` | Not matching: a row with the message as the package and "?" for both versions |
| Its location | `physicalLocation.artifactLocation.uri`: a relative path without `..` and without a scheme; `region.startLine`: a positive integer | Otherwise the notice has no `file` and `line` |
| `GITHUB_STEP_SUMMARY` | Required | Unset: error message, exit 2 |

**Output.** With findings, the summary gets a heading `### Newer dependency versions`. Below it is a table
`| Package | In use | Available |` with one row per finding in report order. Each cell is text with `|` written as
`\|` and backticks removed; the package is in backticks. Below the table comes the line "Dependabot proposes these
updates." Without findings, one line: "Newer dependency versions: none reported by lint." Per finding, standard
output gets
`::notice file=gradle/libs.versions.toml,line=9,title=Newer version::androidx.activity:activity-compose 1.13.0 → 1.13.1`.
Data in the message is escaped as GitHub's workflow commands require (`%`, `\r`, `\n`), and so are the properties
(also `:` and `,`). GitHub shows at most ten notices per step; the table always lists every finding.

**The step** in the job `build` of `build-apk.yml`, after *Build every task set strictly* and before the uploads:

```yaml
      # The newer dependency versions of lint's report, as a table and as annotations (build-warnings M16, T6).
      - name: List newer dependency versions
        if: always() && (steps.mode.outputs.mode == 'normal' || steps.mode.outputs.mode == 'strict')
        run: python3 .github/workflows/build-apk/dependency-updates.py app/build/reports/lint-results-dev.sarif
```

It needs no secret, no variable and no extra permission. The summary is public like every run's, and it holds only
public package versions.

**The test** (`dependency-updates-test.py`, `unittest`, temporary files) covers: findings of both rules give a table
and notices with the right file and line; no finding gives the one line; other rules are skipped; a missing file, an
invalid JSON and a wrong shape each exit 0 with their line; a message that does not match; a `|`, a backtick, a `%`,
a newline and a `,` in a message are escaped; an absolute path, a `..` path and a `file:` URI give a notice without
`file`; a missing `GITHUB_STEP_SUMMARY` exits 2. One case runs the script on a real report shape: the result of this
spec's run, reduced to the four lines of `GradleDependency`.

**`tests.yml`:** a job `dependency-updates` in the form of `metadata-push`, which runs
`python3 .github/workflows/build-apk/dependency-updates-test.py`. Its id goes into the `needs` of the job `tests`.
**`tests/changes.sh`:** a block `dependency_updates` that is true when
`\.github/workflows/build-apk/dependency-updates(-test)?\.py$` matches, and its output line (steering
`keltkey-workflows`).

## 7. The import screen (M1)

`Entry` in `ImportScreen.kt` calls `ListItem(supportingContent = …) { Text(name.ifEmpty { … }) }`, the non-interactive
overload of material3 1.5.0 with the headline as trailing `content`. If that overload's defaults (padding, colours)
make the entries look different from the old ones in the screenshots of G5 step 13, the call passes the old
`ListItemDefaults` values explicitly, so the look stays the same.

## 8. Checks (T7, M7)

**Unit tests** (in the gate): no unit test covers the secret field itself. `Base32Test`, `EntryTextTest` and
`OtpAuthUriTest` cover the decoding and validation behind *Continue*. `TranslationCatalogTest` keeps folders and
`locales_config.xml` in step (M9). `WelcomeAcceptanceTest` covers the acceptance write's result (§3). The new
script's test is in §6. Compose UI is not unit-testable in this project (no `androidTest`), so the UI results are
checked on emulators and a phone.

**Existing checks run again:**

- Emulator group G5: step 2 (137, 274), step 1 (408, 134), step 9 (154), step 16 (306–308, 400) and step 13 (245,
  246, 138, the import screen). The helpers `kk.add_code` and G3's `code_with_domain` type into the secret field and
  run with their groups.
- Emulator group G1 step 2 (293), and checks 294–297 with the dev build without logging N and the release build R,
  on a phone where the emulator shows only the TEE gate (TESTS.md notes).
- Device checks 137 and 154 on a phone ([device test](device-test.md)).

**New checks** (TESTS.md, numbered after 492; emulator ones in G5 as new step 21):

- **493** ⬜ *Copy and cut in the secret field* (G5 step 21, both API levels) — on the text screen, type
  `JBSWY3DPEHPK3PXP`, long-press the secret field, select all: the text toolbar offers no *Copy* and no *Cut*. Tap
  *Show* and do it again: no *Copy* and no *Cut*. Copy `JBSWY3DPEHPK3PXP` from another field (Issuer) and paste it
  into the cleared secret field: it is pasted, in both states.
- **494** ⬜ *The last typed character* (G5 step 21 on API 34; on API 37 on a phone, [device test](device-test.md),
  because API 37's `ShowSecretsSetting` has no documented `settings` key) — (a) set *Show passwords* off (API 34:
  `adb shell settings put system show_password 0`; on the phone in Android's Settings). Type one character into the masked field and dump the screen right away
  and again after 1 s: no typed character is visible in the field's text or in the screenshot (M4). (b) With
  *Show passwords* on, repeat. A briefly visible last character is allowed (M5); the step records what it saw. The
  step restores the setting.
- **495** ⬜ *TalkBack and the secret field* (phone, [device test](device-test.md)) — with TalkBack on, swipe to the
  secret field holding `JBSWY3DPEHPK3PXP`, masked and then shown: TalkBack announces the label and an edit box for a
  password; the shown state reads no characters, unless TalkBack's own setting to speak passwords is on (M6).
  *Show* and *Hide* read as before.
- **496** ⬜ *Every language in the bundle* (local) — the bundle of this branch: `bundletool build-apks` gives no
  language split, and `bundletool dump resources` of the base module lists `de-rDE` and `de-rCH`. The size increase of
  §4 is recorded.
- **497** ⬜ *The shrunk builds work* (emulator G1 and a phone) — N and R: the walkthrough of 296. Also the Info
  page's licenses (the list and one license text), the German privacy policy (*Show German version*), the logo on the
  Info page and in the passkey list, and a link to a site whose favicon is downloaded: no crash, and the same texts
  and images as D.
- **498** ⬜ *The newer versions in the summary* (CI) — a manual run of *build-apk* on the branch (normal mode): the
  summary of `build` shows the table with the three `GradleDependency` rows and no row for
  `org.jetbrains.kotlin.plugin.compose`; the run shows three notices at lines 9, 11 and 11 of
  `gradle/libs.versions.toml`; `build` passes.
- **499** ⬜ *New warnings fail the build* (local) — a scratch change in `ImportScreen.kt` that calls the deprecated
  `ListItem(headlineContent = …)` fails `compileDevKotlin`. A scratch `app/src/main/res/values/scratch.xml` with an unused
  `<color name="scratch_unused">#000000</color>` fails `lintDevDebug` with `UnusedResources`, a warning by default.
  Both scratch changes are reverted and never committed.

**Gate** (steering `keltkey-build-env`, in its environment): `./gradlew --no-daemon --warning-mode all assembleDev
testDevDebugUnitTest lintDevDebug`; `./gradlew --no-daemon assembleInsecure testInsecureUnitTest lintInsecure`;
`LOGGING=off ./gradlew --no-daemon assembleDev`. Also `python3 .github/workflows/build-apk/dependency-updates-test.py`,
`.github/workflows/tests/changes.sh` against the changed paths, and `actionlint` on `build-apk.yml` and `tests.yml`.

## 9. Documentation

- **`TECHNICAL.md`:** *R8* with resource shrinking (§5); the Play bundle with every language and its measured size
  increase (§4); a paragraph on lint and Kotlin warnings: `app/lint.xml` with its ignores and their reasons, warnings
  fail the build, the version findings are informational and listed in the summary of `build` (§1, §6); the
  description of `build`'s steps gains *List newer dependency versions*; the Kotlin hold's lifting removes the
  `lint.xml` entry; the *Specs* table gains a row for `build-warnings`.
- **`TESTS.md`:** checks 493–499, ⬜, in the existing form without run links, run ids or run numbers. The emulator
  suite's list of covered checks gains 493, 494 and 497.
- **The `emulator-checks` design is not changed** (an earlier spec). G5's new step 21 is a `Step(21, ["493", "494"], …)`
  entry in `g5.py`, whose docstring describes it.
- No address of an organisation user and no alert address appears in any file or commit (play-signing-organisation
  M25).
