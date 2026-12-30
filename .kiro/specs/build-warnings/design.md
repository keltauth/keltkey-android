# KeltKey — Design: the warnings in the build

Related: [requirements](requirements.md) ("R*n*") · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [build environment](../../steering/keltkey-build-env.md) · [workflow rules](../../steering/keltkey-workflows.md) · [totp-codes design](../totp-codes/design.md) · [release-without-logging design](../release-without-logging/design.md) · [codeql-kotlin-hold design](../codeql-kotlin-hold/design.md) · [emulator-checks design](../emulator-checks/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M18**, its technical decisions **T1–T8**. Decisions of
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
| M17 | MUST | **`FLAG_SECURE` covers the whole text screen for as long as it is open**, whether the secret is masked or shown; it is cleared when the text screen is left. Even masked, the field shows the secret's length, and with *Show passwords* on (M5) it briefly reveals each typed character, so a screen recording would capture it; `FLAG_SECURE` also blanks the screen in Recents. | totp-codes M18 (`FLAG_SECURE` only while a code is shown), for the text screen |
| M18 | MAY | **The privacy policy's sentence `app_privacy_secrets_screenshots` also names the secret key**, for example "Screenshots are blocked while a one-time code is shown or a secret key is entered." The English text and every translation (every catalog folder of `i18n/LANGUAGES.md`) are written by `claude-opus-5.5`, with the catalog's context and `i18n/TRANSLATION_KEYS.md` updated as steering `keltkey-i18n` requires and by the rules of the app-privacy-policy spec. | — |

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **Lint and Kotlin configuration.** `app/lint.xml` holds every ignore and every severity override, each with its reason as an XML comment; only `lint.xml` can ignore per file or per message. A `lint { }` block in `android { }` of `app/build.gradle.kts` sets `lintConfig = file("lint.xml")` and `warningsAsErrors = true`. `kotlin { compilerOptions { allWarningsAsErrors = true } }` sits in the same file. CI treats this as a build-system change and runs the strict mode for this pull request; no new artifact is expected (§1). | — | §1 |
| T2 | **The secret field:** the masked state uses `TextObfuscationMode.RevealLastTyped`, the shown state `TextObfuscationMode.Visible`. An `InputTransformation` clears the error on a user edit. The view model clears the text and its undo history together. | — | §2 |
| T3 | **The `UseKtx` suppressions** are `@SuppressLint("UseKtx")` on each of the eight setters or functions that hold one `commit()` call. | — | §3 |
| T4 | **No language splits:** `bundle { language { enableSplit = false } }` in `android { }`. | — | §4 |
| T5 | **Resource shrinking:** `isShrinkResources = !devLogging` in the `dev` build type, `isShrinkResources = true` in `release`; no `keep.xml`. | — | §5 |
| T6 | **The summary script** `.github/workflows/build-apk/dependency-updates.py` and its test `dependency-updates-test.py`, run by the step *List newer dependency versions* in the normal and strict modes. | — | §6 |
| T7 | **The checks** 493–500 (§8); 493, 494 and 500 as G5 steps 21, 22 and 23, which run as a new part G5e. | — | §8, §9 |
| T8 | **The text screen in the secure-window boolean:** `CodesRoute` reports whether it shows the text screen; `MainActivity` keeps that as the saveable Compose state `textScreenOpen` and ignores the report of a configuration change. The one derived boolean becomes the pure function `secureWindow` in `InfoRules.kt`: `(screen == MAIN && view == CODES && (codeShows \|\| textScreenOpen)) \|\| checkCodeShows`. | totp-codes T16 (the expression) | §2a |

## Overview

The change touches two Compose screens (`ImportScreen.kt`, `TextScreen.kt`), the view model and route of the add
screens (`AddCodeViewModel.kt`, `CodesRoute.kt`), the secure-window rule (`MainActivity.kt`, `InfoRules.kt`),
`AppSettings.kt`, the privacy policy's screenshot sentence and date line (`strings.xml` in `values/` and every catalog
folder, `i18n/TRANSLATION_KEYS.md`) and the build configuration (`app/build.gradle.kts`, a new `app/lint.xml`). In CI it adds one step to the job `build` of `build-apk.yml`, a
script with its test, and one job of `tests.yml`. The technology stack stays as it is: Kotlin 2.4.21, Compose BOM
2026.12.00 (material3 1.5.0, foundation 1.13.1), AGP 9.5.3, Gradle 9.9.4, and Python 3 with its standard library for
the workflow script. No dependency is added; `androidx.core:core-ktx` is already a dependency. The two policy strings of §2b
and their translations are written by `claude-opus-5.5` (the maintainer's rule for every user-visible string and
translation); every other step follows the brief's models.

What remains afterwards:

| Source | Remains | Why |
|---|---|---|
| Lint | The version findings that Maven Central yields on the day of the run (on 2026-12-30: `GradleDependency` ×3 for `activity-compose`, `lifecycle-runtime-compose`, `lifecycle-viewmodel-compose`), informational; none for `org.jetbrains.kotlin.plugin.compose` | M14, M15; Dependabot updates them |
| CI log | `sdkmanager` deprecation ×3 in `build` (two from `android-actions/setup-android`, one from *Install Android platform and build tools*), and the same step in the other build jobs, `codeql.yml` and `prepare-play-hsm.yml` | This change does not touch the SDK setup |
| Gradle | The hint "Consider enabling configuration cache" | A hint, not a warning |
| The dev build | "This APK is signed with a debug key of this build environment" | Intended |

**Follow-up outside this repository.** keltweb copies the app's texts (its `keltkey/` folder names the app commit it
was taken from) and builds its app-privacy page from them (keltweb spec `app-privacy-from-app`). After the merge,
keltweb takes the app's texts at the merge commit, so its page shows the changed sentence and date. That is a change
in keltweb, not part of this change.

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

**Strict mode and the verification metadata.** The lint configuration, resource shrinking (§5) and
`bundle { language { } }` (§4) are expected to resolve no artifact that `gradle/verification-metadata.xml` does not
list. If the strict run of this pull request reports a missing artifact, the metadata is regenerated with
`docs/scripts/update-verification-metadata.sh` and the diff is reviewed as for a dependency change; the review
names each new artifact and why the build resolves it.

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

**Unchanged results** (R2.1–R2.3): masked on opening and after a rotation; *Show* / *Hide* with the existing
strings; the errors and their order (totp-codes §7.4); *Continue*, *Use camera instead* and *Use a picture instead*.
The text screen's window is secure (§2a).

**Edge cases.** A paste of a secret with spaces and hyphens is accepted as before, because `Base32.decode` receives
the same text. Process death empties the field (the view model is gone). A typed character that is revealed under
M5 is hidden again when the field loses focus or *Continue* is tapped (the library's focus handling). Changing
*Show passwords* while the screen is open takes effect for the next character, because the library observes the
setting.

**Accessibility (M6).** The secure field sets the password semantics in both states. Masked, TalkBack reads it as
before. Shown, TalkBack announces a password field and does not read the characters, unless the user has TalkBack's
own setting to speak passwords on. The *Show* / *Hide* button reads as before.

**The emulator step 2 of G5.** The secure field sets password semantics in both states, so the node's `password`
attribute no longer tells masked from shown. Step 2 therefore asserts masking by the toggle and the text: the field
is masked when the screen shows *Show* (`EN["secret_show"]`) and no *Hide*, and the field's text differs from the
typed secret. Both assertions, "137: the secret is masked" and "137: after a rotation the secret is masked again",
use this rule; the `password or "•" in text` alternatives go. `password` is recorded with `job.info` in both
states (M6, a MAY); it is not an assertion. "137: Show reveals the secret as typed" reads the field's text from the accessibility tree; if the
secure field exposes masked text there while shown, that assertion becomes "the field is a password node and *Hide*
is shown", and the visible secret is verified by device check 137 (the step's screenshots of the text screen are
black, §2a).

## 2a. The text screen's secure window (T8, M17)

Today `MainActivity` sets `FLAG_SECURE` from one derived boolean in a `DisposableEffect` (totp-codes T16, lines
451–457): `(screen == AppScreen.MAIN && shown == MainView.CODES && codeShows) || checkCodeShows`. `MainActivity` does
not know which screen of the Codes area is shown: `CodesRoute` holds that as `screen`, a `rememberSaveable`. The text
screen joins the same boolean, so one place still adds and clears the flag. A second `DisposableEffect` on the text
screen was rejected: two owners of one window flag would clear each other's flag. Hoisting `CodesRoute`'s `screen`
into `MainActivity` was rejected as a refactor of the whole route for one boolean.

**`CodesRoute`** gains the parameter `onTextScreen: (open: Boolean) -> Unit` (KDoc: "Whether the text screen is
shown; `MainActivity` ignores the report of a configuration change"). At its top, after `shown` is known:

```kotlin
// build-warnings M17: the text screen's window is secure while it is shown.
val textShown = screen == CodesScreen.TEXT && shown == null
DisposableEffect(textShown) {
    onTextScreen(textShown)
    onDispose { onTextScreen(false) }
}
```

`shown == null` repeats the condition of the branch that composes `TextScreen`. A change of `textShown` disposes the
old effect (false) and starts the new one (the new value) in the same frame. When the route leaves the composition
(another tab, the Info page, a gate), it reports false. The effect alone would set the flag one frame after the text
screen's first frame, so the two ways onto the text screen also report before they switch: `onUseText` of the
camera screen (`addVm.changeAddScreen(); onTextScreen(true); screen = CodesScreen.TEXT`) and `onAdd` of the list
(`val to = plusTarget(checkCamera()); if (to == CodesScreen.TEXT) onTextScreen(true); screen = to`). Both writes
then land in the same recomposition (below). Leaving reports false through the effect, one frame after the next
screen's first frame, so the flag ends late rather than early.

**`MainActivity`** keeps the report next to its other saveable state (`requested`, `view`):

```kotlin
// build-warnings M17, T8: whether CodesRoute shows the text screen; saveable, so a recreated window is secure at once.
var textScreenOpen by rememberSaveable { mutableStateOf(false) }
```

and passes `onTextScreen = { open -> if (open || !isChangingConfigurations) textScreenOpen = open }`, the pattern of
the Codes list's `onLeave`: the old composition's report of false during a configuration change is ignored. It is a
Compose state that `MainActivity` reads during composition, so a write in a click handler and the write of `screen`
are seen by the same recomposition, and `DisposableEffect(secure)` adds the flag in that frame's apply phase, before
KeltKey draws the text screen. Being saveable, it is restored with `CodesRoute`'s `screen` (both are saved at the same
moment), so after a rotation, another configuration change or a new process the recreated window is secure from its
first frame. Two alternatives were rejected: a `StateFlow` in `AddCodeViewModel` would reach `MainActivity` through a
collector one frame later and would start false in a new process; a plain `remember` would start false after a
rotation. The expression moves to a pure function in `InfoRules.kt`, next to `shownScreen` and `shownView`:

```kotlin
/** Whether KeltKey's window is secure (totp-codes M18, T16; build-warnings M17, T8). */
fun secureWindow(screen: AppScreen, view: MainView, codeShows: Boolean, checkCodeShows: Boolean, textScreenOpen: Boolean) =
    (screen == AppScreen.MAIN && view == MainView.CODES && (codeShows || textScreenOpen)) || checkCodeShows
```

`val secure = secureWindow(screen, shown, codeShows, checkCodeShows, textScreenOpen)`; the `DisposableEffect`
stays as it is. Its comment becomes "FLAG_SECURE exactly while a code is shown or the text screen is open (totp-codes
M18, T16; build-warnings M17, T8): one derived boolean."

**Invariant and owner.** "The window is secure while the text screen is open" is owned by `MainActivity`'s one
boolean, because the window belongs to the activity and a single owner cannot clear another owner's flag.
`CodesRoute` owns only the fact which screen it shows. The rule itself is unit-tested through `secureWindow`.

**Edge cases.**

- *Opening the text screen.* The flag is requested in the frame that first composes the text screen, before it is
  drawn (above). When Android applies a window flag relative to the compositor is Android's matter; the field is
  empty on opening anyway, because every way onto the text screen clears the secret first (`changeAddScreen`,
  `leave`), and a new process has no secret. A rotation, any other configuration change and a new process restore
  the flag with the text screen (above).
- *A stale true* while `CodesRoute` is not composed (another tab, Info, a gate) has no effect, because
  `secureWindow` requires the main screen's Codes view; when the route is composed again, its effect reports the
  actual value.
- *A gate* (screen lock, TEE gate) replaces the main screen: `screen != MAIN` clears the flag, and the route reports
  false when it leaves the composition. The gate already clears the secret (`addVm.leave()`).
- *Leaving* by back, *Continue* (the check screen then sets the flag through `checkCodeShows` while its code shows),
  *Use camera instead* or the Info page clears the flag unless a code is shown.
- *The photo picker* opened from the text screen is another app's window; KeltKey's window stays secure behind it,
  and back on the text screen nothing changes.
- *The keyboard* is the input method's own window, which `FLAG_SECURE` does not cover (Android). The secret field
  asks for the password keyboard without suggestions (R2.3); the keyboard's key preview is the input method's
  behaviour. The emulator check hides the keyboard before each screenshot.
- *Accessibility services* still read the screen (TalkBack, and uiautomator dumps), so the emulator steps keep
  their text assertions; only their screenshots of the text screen are black.

**Errors.** `addFlags` and `clearFlags` have no failure result; nothing is logged, as today.

## 2b. The privacy policy's screenshot sentence (M18)

`app_privacy_secrets_screenshots` ("Screenshots are blocked while a one-time code is shown.") gains the secret key.
The maintainer's example is the starting point: "Screenshots are blocked while a one-time code is shown or a secret
key is entered." The English wording and the translations are written by `claude-opus-5.5` in one step, in
`values/strings.xml` and every catalog folder of `i18n/LANGUAGES.md`. "Secret key" uses the folder's word of
`secret_label` and `app_privacy_secrets_never`. The policy is a reviewed text, so only this sentence changes. The
policy's date line `app_privacy_updated` names the day the texts are written, in each folder's long date form (the
catalog's *Terms: date*), because a change of a policy text is a new version of the policy (app-privacy-policy §2.6).

`i18n/TRANSLATION_KEYS.md`: the row of `app_privacy_secrets_screenshots` gets the new English text, and its context
says that screenshots cannot be taken while a one-time code is shown and while the screen for entering a code's
secret key is open, and that "secret key" is the term of `secret_label`. The row of `app_privacy_updated` gets the
new date, and its context's list of changes gains "for the screenshot rule of the text screen on ‹date›".
`PrivacyPolicy.kt` and `PrivacyPolicyTest` keep their key lists (no key is added or removed). `TranslationCatalogTest`
in the gate checks that the catalog's English text matches the resources. Both keys already exist in every folder,
so neither lint nor the test can tell a folder left at its old text: the diff changes both keys in 35 files
(`values/` and the 34 catalog folders), and the code review counts them.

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
disk write. The failure logs therefore stay; diagnostic builds need them. No behaviour changes. `WelcomeAcceptanceTest` (with a fake storage) covers the handling of a failed acceptance
write; `AppSettings`' `commit()` calls themselves are unchanged and have no unit test.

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

**The step** in the job `build` of `build-apk.yml`, directly after *Build every task set strictly* (so it runs after
*Build, test and lint* in the normal mode and after the strict build in the strict mode):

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
spec's run, reduced to its three `GradleDependency` results and its `NewerVersionAvailable` result.

**`tests.yml`:** the job `changes` gains the output
`dependency-updates: ${{ steps.changes.outputs.dependency-updates }}`. A new job `dependency-updates` in the form of
`metadata-push` (`needs: changes`, `if: needs.changes.outputs.dependency-updates == 'true'`, `contents: read`,
checkout without credentials) runs `python3 .github/workflows/build-apk/dependency-updates-test.py`. Its id goes into
the `needs` of the job `tests`.
**`tests/changes.sh`:** a block `dependency_updates=$all` that becomes true when
`\.github/workflows/build-apk/dependency-updates(-test)?\.py$` matches; `dependency-updates` is added to the list of
outputs in the header comment (with `build-warnings T6` in its citation list), and `dependency-updates=%s\n` with
`"$dependency_updates"` to the final `printf` format and argument list (steering `keltkey-workflows`).

## 7. The import screen (M1)

`Entry` in `ImportScreen.kt` calls `ListItem(supportingContent = …) { Text(name.ifEmpty { … }) }`, the non-interactive
overload of material3 1.5.0 with the headline as trailing `content`. The implementer compares the
screenshots of G5 step 13 on this branch with those of `main` by eye and notes the result with check 245 in
`TESTS.md`. If the entries look different (padding, colours, elevation), the call passes the values of the
deprecation's own `ReplaceWith`: `colors = ListItemDefaults.colors()` and
`elevation = ListItemDefaults.elevation(ListItemDefaults.Elevation)` (the old overload's default shadow elevation),
and, if the padding differs, the old overload's content padding as `contentPadding`, so the look stays the same.

## 8. Checks (T7, M7)

**Unit tests** (in the gate): no unit test covers the secret field itself. `Base32Test`, `EntryTextTest` and
`OtpAuthUriTest` cover the decoding and validation behind *Continue*. `TranslationCatalogTest` keeps folders and
`locales_config.xml` in step (M9). `WelcomeAcceptanceTest` covers the handling of a failed acceptance write; `AppSettings`' `commit()` calls are
unchanged (§3). `InfoRulesTest` gains a test of `secureWindow` (§2a): true on the main screen's Codes view with a code
shown or the text screen open, and with a check code shown on any screen; false with the text screen open on
another view or screen (a gate, Info), and false with nothing shown. `TranslationCatalogTest` covers the catalog rows
of §2b. The new script's test is in §6. Compose UI is not unit-testable in this project (no `androidTest`), so the UI results are
checked on emulators and a phone.

**Existing checks run again:**

- Emulator group G5: step 2 (137, 274), step 1 (408, 134), step 9 (154), step 16 (306–308, 400) and step 13 (245,
  246, 138, the import screen). The helpers `kk.add_code` and G3's `code_with_domain` type into the secret field and
  run with their groups.
- Check 293 on the emulator (G1 step 2), and checks 294–297 on a phone with the dev build without logging N and the
  release build R of this branch, by the procedures of release-without-logging's device test (on an emulator N and
  R show only the TEE gate).
- Device checks 137 and 154 on a phone ([device test](device-test.md)).
- Emulator group G5 step 4 (143) runs again with G5a: the Codes list without a shown code stays without
  `FLAG_SECURE` (§2a changes the expression).

**New checks** (TESTS.md, numbered after 492; emulator ones in G5 as new steps 21, 22 and 23, in the new part G5e
of §9). The text screen's screenshots are black (§2a), so 493 and 494 read the screen from uiautomator dumps; the
screenshots are kept as evidence that the window was secure.

- **493** ⬜ *Copy and cut in the secret field* (G5 step 21, both API levels) — on the text screen, type
  `JBSWY3DPEHPK3PXP`, long-press the secret field, select all: the text toolbar offers no *Copy* and no *Cut*. Tap
  *Show* and do it again: no *Copy* and no *Cut*. Copy `JBSWY3DPEHPK3PXP` from another field (Issuer) and paste it
  into the cleared secret field: it is pasted, in both states. Before leaving, type `A` at the end of the secret
  and press Ctrl+Z (`adb shell input keycombination 113 54`): the `A` is gone, so Ctrl+Z works in the field (the
  positive control). Then leave the add screens (back to the Codes view), open "+" › *Use text instead* again: the
  secret field is empty, and Ctrl+Z in it restores nothing (R2.2, the cleared text and undo history of §2). If the
  control fails, the step fails with that reason and the undo part counts as not verified.
- **494** ⬜ *The last typed character* (G5 step 22, API 34 only; on API 37 on a phone, [device test](device-test.md),
  because API 37's `ShowSecretsSetting` has no documented `settings` key) — the reveal lasts about 1.5 s, and the
  text screen's screenshots are black (M17), so the step reads the field's text from a uiautomator dump taken
  immediately after each typed character. (b) runs **first**, as the positive control: with *Show passwords* on
  (`adb shell settings put system show_password 1`), type `J`, then `B`, into the masked field; at least one dump
  must show the typed letter in the field's text. If none does, the probe cannot see a reveal and 494 is ◩
  (inconclusive), not passed. (a) Then with *Show passwords* off (`show_password 0`), clear the field and repeat: no
  dump shows a typed letter in the field (M4). Step 22 records the control with
  `job.require(seen, "494: with Show passwords on, a dump shows the typed letter (positive control)", seen=…)`,
  so a control that sees nothing fails the step with that reason, and (a) does not run. TESTS.md then records 494 as
  ◩ with the remainder "the probe saw no reveal on API 34", not as passed. If the control sees nothing, the pull
  request is not marked ready; the orchestrator reports the ◩ with the captures to the maintainer, who decides
  whether the API 34 remainder blocks the change. Each probe of (a) and (b) is saved as evidence with
  `ui.capture("22-…")` (the screenshot, black, then the dump). The step restores the setting's earlier value, also
  when it fails.
- **495** ⬜ *TalkBack and the secret field* (phone, [device test](device-test.md)) — with TalkBack on, swipe to the
  secret field holding `JBSWY3DPEHPK3PXP`, masked and then shown: TalkBack announces the label and an edit box for a
  password; the shown state reads no characters, unless TalkBack's own setting to speak passwords is on (M6).
  *Show* and *Hide* read as before.
- **496** ⬜ *Every language in the bundle* (local) — the bundle of this branch: `bundletool build-apks` gives no
  language split, and `bundletool dump resources` of the base module lists `de-rDE` and `de-rCH`. The size increase of
  §4 is recorded.
- **497** ⬜ *The shrunk builds work* (phone, [device test](device-test.md); on an emulator N and R show only the
  TEE gate) — N and R: the walkthrough of 296. Also the Info
  page's licenses (the list and one license text), the German privacy policy (*Show German version*), the logo on the
  Info page and in the passkey list, and a link to a site whose favicon is downloaded: no crash, and the same texts
  and images as D.
- **498** ⬜ *The newer versions in the summary* (CI) — a manual run of *build-apk* on the branch (normal mode): the
  summary of `build` shows one row per version finding of the run's lint report and no row for
  `org.jetbrains.kotlin.plugin.compose`; the run shows one notice per version finding at the finding's line in
  `gradle/libs.versions.toml`; `build` passes.
- **499** ⬜ *New warnings fail the build* (local) — a scratch change in `ImportScreen.kt` that calls the deprecated
  `ListItem(headlineContent = …)` fails `compileDevKotlin`. A scratch `app/src/main/res/values/scratch.xml` with an unused
  `<color name="scratch_unused">#000000</color>` fails `lintDevDebug` with `UnusedResources`, a warning by default.
  Both scratch changes are reverted and never committed.
- **500** ⬜ *The text screen's secure window* (G5 step 23, both API levels; the Recents thumbnail and a system
  screenshot on a phone, [device test](device-test.md)) — on the Codes list without a shown code: no `FLAG_SECURE`,
  and the screenshot shows the list (`secure_window()`, `black_frame()` of G5). "+" › *Use text instead*, keyboard
  hidden (`kk.hide_ime()`): `FLAG_SECURE`, the screenshot is black. Type `JBSWY3DPEHPK3PXP` into the secret field,
  keyboard hidden: secure and black (masked). Tap *Show*: secure and black (shown). Rotate to 90° and back
  (`kk.rotate`), reading both right after each rotation: secure and black. *Use camera instead* (the camera is granted by the part's setup and shows no code): no
  `FLAG_SECURE`. *Use text instead*: secure again. Back to the Codes list: no `FLAG_SECURE`, and the screenshot shows
  the list. Each reading is a `job.ok` named "500: …"; each screen is saved with `ui.capture("23-…")`. The step
  restores the rotation to 0, also when it fails. The emulator reads the window flag and the screenshot only; the
  Recents thumbnail follows the flag and is checked on the phone, as for 143.

**Gate** (steering `keltkey-build-env`, in its environment): `./gradlew --no-daemon --warning-mode all assembleDev
testDevDebugUnitTest lintDevDebug`; `./gradlew --no-daemon assembleInsecure testInsecureUnitTest lintInsecure`;
`LOGGING=off ./gradlew --no-daemon assembleDev`. Also `python3 .github/workflows/build-apk/dependency-updates-test.py`,
`python3 .github/workflows/emulator-checks/plan-test.py` and `report-test.py` (§9, G5e),
`.github/workflows/tests/changes.sh` against the changed paths, and `actionlint` on `build-apk.yml` and `tests.yml`.

## 9. Documentation

- **`TECHNICAL.md`:** *R8* with resource shrinking (§5); the Play bundle with every language and its measured size
  increase (§4); a paragraph on lint and Kotlin warnings: `app/lint.xml` with its ignores and their reasons, warnings
  fail the build, the version findings are informational and listed in the summary of `build` (§1, §6); the
  description of `build`'s steps gains *List newer dependency versions*; the Kotlin hold's lifting removes the
  `lint.xml` entry; the *Specs* table gains a row for `build-warnings`.
- **`TESTS.md`:** checks 493–500, ⬜, in the existing form without run links, run ids or run numbers. The summary
  paragraph at the top gains "493–500 (the build warnings, not run yet; 493, 494 and 500 on the emulators in G5e,
  494 on API 34 only; 494 on API 37, 495, 497 and 500's Recents part on the maintainer's phone; 496 and 499 locally,
  498 on GitHub before the merge)". The emulator suite's count and list of covered checks gain only 493, 494 and 500
  (the checks of G5's new steps); 495 and 497 are phone checks, 496 and 499 local, 498 CI. Check 143's short form
  becomes "screenshots and the recents thumbnail are blocked exactly while a code is shown or the text screen is
  open (the text screen: check 500)".
- **`README.md`** (*Privacy and security*): "**Screenshots** are blocked while a code is shown." becomes
  "**Screenshots** are blocked while a code is shown and while you type a secret key." **`TECHNICAL.md`**
  (*Clipboard limits*): "Screenshots and the recents thumbnail are blocked while a code is shown." gains "and while
  the text screen for typing a secret key is open".
- **The `emulator-checks` and `emulator-checks-split` designs are not changed** (earlier specs); the parts table
  gains G5e as below. G5 gains three `Step` entries in `g5.py`, each described by its docstring:
  `Step(21, ["493"], "Copy and cut in the secret field", fn=settled(step21))`,
  `Step(22, ["494"], "The last typed character", api="34", fn=settled(step22))` and
  `Step(23, ["500"], "The text screen's secure window", fn=settled(step23))`. A `Step` has one `api`, so 493 and 494
  are separate steps; on API 37, step 22 reports "not on this API". G5 step 2 changes its masking assertions (§2).
- **The part G5e.** `run.py` runs only the steps of a job's part (`plan.steps_of`), and G5a–G5d cover steps 1–20,
  so steps 21–23 get a part of their own rather than joining G5d, which already took 37.7 minutes on API 34
  (TESTS.md 425). `plan.PARTS["G5"]` gains `("e", 21, 23, {34: ‹minutes›, 37: ‹minutes›})`, and `g5.py` gains
  `part_e(job)`, which runs `setup_device(job)` (steps 21–23 read no earlier code), and
  `PART_SETUP["e"] = part_e`. The minutes only set the job's place in the order (emulator-checks-split T3): the
  implementer enters 25 for both levels as an estimate, and after the first run replaces them with the measured job
  minutes, rounded up, before the pull request is ready for review. The module docstring of `g5.py` names G5e
  (steps 21–23 after `PART_SETUP` made step 1's device state). `plan-test.py` changes with the table: G5's parts are
  `a`–`e`, the unknown-part case uses `("G5", "f")` instead of `("G5", "e")`, and every box ticked gives 29 jobs
  (the three assertions of 27), and the G5 matrix case (line 147) iterates `"abcde"`. `TECHNICAL.md` (*Starting it*) changes "G5 as G5a–G5d" to "G5 as G5a–G5e" and
  "27 jobs" to "29 jobs". `plan-test.py` and `report-test.py` run in the gate and in the workflow `tests` (selected
  by `tests/changes.sh`'s `emulator-checks` block). TESTS.md 425 is a record of its run and stays as it is.
- No address of an organisation user and no alert address appears in any file or commit (play-signing-organisation
  M25).

## Responses to the spec review (round 1)

All fourteen findings are addressed; none is backlogged or ignored.

| Finding | Response |
|---|---|
| 1 (MEDIUM) G5 step 2's masking assertions | §2: masking is asserted by *Show* without *Hide* and text ≠ typed, in both assertions; `password` is recorded with `job.info` (changed in round 2, NIT 3). |
| 2 (MEDIUM) 494 has no positive control | §8 494 and device-test 494: *Show passwords* on runs first with an immediate `screencap`; no seen reveal makes 494 ◩. The dump text counts only if the control showed the letter in it. |
| 3 (MEDIUM) one `Step` with two API levels | §8, §9: `Step(21, ["493"], …)` on both levels and `Step(22, ["494"], …, api="34")`. |
| 4 (MEDIUM) 497 cannot run on the emulator | 497 is a phone check in device-test.md with prerequisites, procedure and *Expected*; §9's emulator list gains only the checks of G5's new steps (493, 494, 500). |
| 5 (NIT) versions | Overview: AGP 9.5.3, Gradle 9.9.4. |
| 6 (NIT) acceptance 3's example | "an unused resource". |
| 7 (NIT) today's Maven state pinned | Acceptance 1 and 498 state the rule; the overview's table gives today's findings as an example only. |
| 8 (NIT) "four lines" | §6: three `GradleDependency` results and one `NewerVersionAvailable` result. |
| 9 (NIT) CI wiring | §6: the `changes` output, the job's `needs` and `if`, `changes.sh`'s header and `printf`; the step directly after *Build every task set strictly*. |
| 10 (NIT) R4.1 a mechanism | R4.1 states the result; the mechanism stays in M10 and §3. |
| 11 (NIT) clearing has no check | 493 also checks the empty field and Ctrl+Z after leaving the add screens; acceptance 6 names it. |
| 12 (NIT) vague fallback | §7 names the `ReplaceWith` values and that the implementer compares the step-13 screenshots by eye, noted with check 245. |
| 13 (NIT) strict mode and verification metadata | §1: no new artifact is expected; otherwise regenerate with `update-verification-metadata.sh` and review the diff as for a dependency change. |
| 14 (NIT) `WelcomeAcceptanceTest` overstated | §3, §8: it covers the handling of a failed acceptance write; `AppSettings`' `commit()` calls are unchanged. |

## Responses to the spec review (round 2)

All five findings are addressed; none is backlogged or ignored.

| Finding | Response |
|---|---|
| 1 (HIGH) steps 21 and 22 in no part | §9 *The part G5e*: `("e", 21, 23, …)` in `plan.PARTS` (steps 21–23 with check 500), `part_e` running `setup_device`, `PART_SETUP["e"]`, the `g5.py` docstring, `plan-test.py` (parts `a`–`e`, unknown part `f`, 29 jobs), `TECHNICAL.md` (G5a–G5e, 29 jobs); the minutes start as an estimate and are replaced by the measured ones before review; T7 and §8 name G5e; the gate runs `plan-test.py` and `report-test.py`. |
| 2 (MEDIUM) no runner result for an inconclusive 494 | §8 494: the control is a `job.require`, so the step fails with that reason and (a) does not run; TESTS.md records ◩ with the named remainder; every capture is saved with `ui.capture`. |
| 3 (NIT) `password` asserted for a MAY | §2: recorded with `job.info` in both states, not asserted. |
| 4 (NIT) 493's undo has no positive control | §8 493: type `A` and Ctrl+Z before leaving; the `A` is gone; then the empty field and Ctrl+Z restoring nothing. |
| 5 (NIT) where 293–297 run | Acceptance 7, §8 and device-test.md: 293 on the emulator (G1 step 2), 294–297 and 497 on a phone; device-test.md points to release-without-logging's procedures for 294–297. |

## Responses to the spec review (round 3)

All four findings are addressed; none is backlogged or ignored.

| Finding | Response |
|---|---|
| 1 (NIT) `plan-test.py` line 147 | §9 *The part G5e*: the G5 matrix case iterates `"abcde"`. |
| 2 (NIT) the round-1 table on `password` | Row 1 of the round-1 table: `password` is recorded with `job.info`. |
| 3 (NIT) TESTS.md's opening summary | §9 **`TESTS.md`**: the summary paragraph gains the entry for 493–500 and where each runs. |
| 4 (NIT) no path when 494's control sees nothing | §8 494 and acceptance 4: the pull request is not marked ready; the orchestrator reports the ◩ with the captures to the maintainer, who decides. |
