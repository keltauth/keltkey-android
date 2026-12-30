# Requirements: the warnings in the build

Related: [design](design.md) ("M*n*", "T*n*") · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [totp-codes design](../totp-codes/design.md) · [release-without-logging design](../release-without-logging/design.md) · [codeql-kotlin-hold design](../codeql-kotlin-hold/design.md)

## Introduction

The gate `./gradlew --no-daemon --warning-mode all assembleDev testDevDebugUnitTest lintDevDebug` passes on `main`
(`746e928`) with three Kotlin deprecation warnings and 46 lint warnings. The job `build` of `build-apk.yml` also
logs three `sdkmanager` deprecation notices. This change fixes or suppresses each Kotlin and lint warning as the
maintainer decided (design §0). It then lets the build fail on new warnings, and lists the newer dependency versions
lint reports in the job summary of `build`.

While the secret field of the text screen is masked, accessibility services receive no character of the secret.
The non-deprecated secure field of the current library would give them the whole secret, so the secret field keeps
its deprecated API, with the deprecation suppressed. Its masking, its copy rules and what accessibility services
receive are observable results, so the requirements below state them, and the checks of design §8 verify them. The
text screen is protected from screenshots for as long as it is open, and the privacy policy says so.

The strength of each requirement is the strength of its decision in the design's decision log, which is the
authority. A requirement marked *(MAY)* is not enforced.

## Glossary

- **Text screen:** the screen for typing a code's secret key, issuer, username and settings (*Add code* › *Use text
  instead*).
- **Secret field:** the *Secret key* field of the text screen.
- **Masked / shown:** the secret field's two states. *Show* switches to shown, *Hide* back to masked.
- **Show passwords:** Android's system setting that briefly shows each character typed into a password field.
- **Version findings:** the lint findings `GradleDependency` and `NewerVersionAvailable` (a newer version of a
  dependency or plugin exists).

## Requirement 1: The import screen's list

1. THE import screen's entries SHALL show the same texts as before: the name (or *Unnamed*), the username when it is
   not blank and differs from the name, and the reason an entry is not imported. TalkBack SHALL read them the same
   way. *(MAY, M1)*
2. THE build SHALL report no deprecation for the import screen.

## Requirement 2: The secret field

1. THE secret field SHALL be masked when the text screen opens and again after a rotation. *Show* SHALL show the
   secret as typed, and *Hide* SHALL mask it again (totp-codes §7.4).
2. THE secret's text SHALL survive a rotation and SHALL NOT be written to saved state (a `Bundle`). Process death
   empties it, and *Continue*, a picked picture and leaving the add screens clear it, as before (totp-codes §7.4).
3. THE field SHALL keep its current input behaviour: monospace text, the password keyboard, capital letters, no
   autocorrection and one line. Its three errors SHALL appear under it on *Continue* and SHALL disappear when the user
   edits the field.
4. WHILE the secret field is masked, copy and cut SHALL NOT be offered. Paste SHALL work in both states.
   *(MAY, M2)* Copy and cut MAY also be blocked while the field is shown. *(MAY, M3)*
5. WHILE Android's *Show passwords* setting is off, the masked field SHALL NOT reveal any typed character, not even
   briefly. *(MUST NOT, M4)*
6. WHILE *Show passwords* is on, the masked field MAY briefly reveal the last typed character, as Android's
   password fields do. *(MAY, M5)*
7. WHILE the field is shown, TalkBack MAY treat it as a password field and not read its characters. *(MAY, M6)*
8. WHILE the text screen is open, whether the secret field is masked or shown, and also across a rotation, a
   screenshot or screen recording SHALL NOT show KeltKey's window, and its Recents thumbnail SHALL be blank. WHEN the
   user leaves the text screen for a screen that shows no code, screenshots of KeltKey SHALL work again. *(MUST, M17)*
9. THE build SHALL report no deprecation for the text screen; the deprecation that stays is suppressed with its
   reason next to it.
10. WHILE the secret field is masked, the text that accessibility services receive for it SHALL contain no
    character of the secret, only mask characters or nothing, with *Show passwords* on or off. *(MUST, M19)*

## Requirement 3: Lint findings that are not defects

1. Lint SHALL NOT report `Typos` for `values-de-rCH/strings.xml` and `values-nb-rNO/strings.xml`, and no
   translation SHALL change for this. *(MAY, M8)*
2. Lint SHALL NOT report `UnusedTranslation`. *(MAY, M9)*
3. Lint SHALL NOT report `VectorPath` for the launcher icon's foreground and monochrome layers and for the logo.
   *(MAY, M12)*
4. Every suppression SHALL state its reason next to it.

## Requirement 4: The settings writes

1. THE two settings written asynchronously SHALL stay asynchronous, and lint SHALL NOT report `UseKtx` for them.
   *(MAY, M10)*
2. THE eight settings writes whose result KeltKey uses SHALL keep using it: seven log a failed write, and the
   Welcome acceptance returns the result to its caller. Lint SHALL NOT report `UseKtx` for them. *(MAY, M10)*

## Requirement 5: The Play bundle's languages

1. EVERY install from the Play bundle SHALL contain every language of the app, so *Show German version* of the
   privacy policy shows German also on a device without German (app-privacy-policy M9). *(MAY, M11)*
2. THE size increase of an install from the bundle SHALL be measured and stated in `TECHNICAL.md`. *(MAY, M11)*
3. Lint SHALL NOT report `AppBundleLocaleChanges`.

## Requirement 6: Resource shrinking

1. THE release builds and the dev build without logging SHALL leave out resources that the app does not use.
   *(MAY, M13)*
2. THOSE builds SHALL behave as before: the release-build checks of design §8 pass again.
3. Lint SHALL NOT report `NotShrinkingResources`.

## Requirement 7: Newer dependency versions

1. Lint SHALL keep reporting the version findings, as informational findings that do not fail the build.
   *(MAY, M14, M15)*
2. Lint SHALL NOT report the newer version of `org.jetbrains.kotlin.plugin.compose`, which the Kotlin hold
   (codeql-kotlin-hold M1) holds back. *(MAY, M14)*
3. THE job summary of `build` SHALL list the version findings of its lint run as a table of package, version in use
   and version available, or say in one line that there are none. *(MAY, M16)*
4. THE job SHALL show one notice annotation per version finding, at its line in `gradle/libs.versions.toml`.
   *(MAY, M16)*
5. THE summary step SHALL NOT fail `build` because of a version finding or a missing or unreadable lint report.

## Requirement 8: New warnings fail the build

1. A Kotlin compiler warning in the app module SHALL fail the build. *(MAY, M15)*
2. A lint warning SHALL fail the build, except the informational version findings. *(MAY, M15)*

## Requirement 9: The privacy policy on screenshots

1. THE privacy policy's sentence on screenshots SHALL say that screenshots are blocked while a one-time code is shown
   and while a secret key is entered, in English and in every language of the app. *(MAY, M18)*
2. IF the sentence changes, THEN the policy's date line SHALL name the day of the change, in every language, as for
   every earlier change of the policy (app-privacy-policy §2.6).

## Acceptance criteria

1. The gate on this branch passes with no Kotlin warning. Its lint report holds no finding other than
   `GradleDependency` and `NewerVersionAvailable`, all at severity informational, and none for
   `org.jetbrains.kotlin.plugin.compose`. A Kotlin warning or a lint warning in that report is a failure.
2. `./gradlew --no-daemon assembleInsecure testInsecureUnitTest lintInsecure` passes with the same lint result.
3. A scratch change that adds a deprecated call, or a lint warning such as an unused resource, fails the gate. The
   change is removed afterwards and never committed (check 499).
4. The emulator checks 137, 274, 408, 134, 154, 306–308, 400, 245, 246 and 138 (group G5) and the new checks 493,
   494 and 500 (G5e; 494 on API 34, with its control) pass. The device checks 137, 154, 494 (on API 37), 495
   and 500 pass on a phone. If 494's control finds that dumps do not show the field's text on API 34, 494 is
   recorded as partly verified,
   the pull request is not marked ready, and the maintainer decides whether that remainder blocks the change
   (design §8).
5. With *Show passwords* off, no typed character of the masked secret field is visible at any moment, and with it
   on or off the masked field's accessibility text holds no character of the secret (checks 494, 137 in G5 step 2, 495).
6. Copy and cut are not offered while the secret field is masked; paste works in both states; after leaving the
   add screens the field is empty and undo restores nothing (check 493).
7. Check 293 passes on the emulator (G1 step 2). The dev build without logging and the release build with a
   throwaway key pass checks 294–297 and 497 on a phone.
8. In a bundle built from this branch, the base module holds every language folder, and no language split exists
   (check 496). `TECHNICAL.md` states the measured size increase.
9. A `build-apk` run in the normal mode shows the version table in the summary of `build` and one notice per row,
   and no row for `org.jetbrains.kotlin.plugin.compose` (check 498). The script's test passes in the workflow
   `tests`, and `actionlint` reports nothing for the changed workflows.
10. No user-visible string is added, and none changes except the privacy policy's screenshot sentence and its date
    line (R9). If they change, they change in `values/strings.xml` and in every catalog folder of `i18n/LANGUAGES.md`,
    their rows in `i18n/TRANSLATION_KEYS.md` match, the texts are written by `claude-opus-5.5`, and the gate's
    `TranslationCatalogTest` passes.
11. With the text screen open, KeltKey's window is secure and a screenshot is black: on opening, with a typed secret
    masked and shown, and after a rotation. On the camera screen and on the Codes list without a shown code it is
    not secure, and a screenshot shows the screen (check 500 on both emulators). On a phone, a screenshot of the text
    screen is refused or black, and its Recents thumbnail is blank (device check 500).
