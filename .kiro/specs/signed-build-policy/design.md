# KeltKey — Design: the privacy policy belongs to the signed build

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [app privacy policy design](../app-privacy-policy/design.md) ("app-privacy-policy M*n*")

**Citation style.** This spec's maintainer decisions are **M1–M20**, its technical decisions **T1–T19**. Decisions of
earlier specs are always qualified with their spec folder name.

## 0. Decision log (authority)

### Maintainer decisions

| # | Decision | Overrules |
|---|---|---|
| M1 | **Name and contact come from the build variables `DEVELOPER_NAME` and `DEVELOPER_EMAIL`**, not from the source. In GitHub Actions they are configuration variables (`vars.*`), not secrets. The maintainer may change them freely; his pipeline still signs, so he still vouches for the build. | — |
| M2 | **`copyright_holder` ("© 2026 Joachim Keltsch") and `LICENSE` stay verbatim.** They are the authorship notice MIT requires, not a statement of responsibility. | — |
| M3 | **The policy is shown only in a build signed with a listed certificate.** At run time the app checks its own signing certificate against its build type's list of SHA-256 fingerprints in the source with `PackageManager.hasSigningCertificate(ownPackage, sha256, CERT_INPUT_SHA256)`, which also accepts earlier certificates after a key rotation. Own signature on the list: the full policy with the name and contact from the build. Signature not on the list: the stub. The stub depends only on the signature, never on the variables. The policy body keeps saying "the developer". | **app-privacy-policy M6**, as far as the section *Privacy policy* shows the notices and the policy in every build; **app-privacy-policy M8**, as far as every locale other than `de-DE` shows the binding notice, the button and the AI notice (the stub shows none); **app-privacy-policy M9**, as far as *Show German version* is offered in every build; **app-privacy-policy T6**, as far as the notices are hidden only for the German texts |
| M4 | **The stub** is fixed text from the source. It names nobody, because the variables may hold the maintainer's name even in a foreign build, and it contains no link and no URL, because a link to the maintainer's website would attribute the foreign build to him. It assigns no legal role to whoever passed the build on (no "responsible", the GDPR term for the controller); it only tells the reader to ask the giver for their privacy policy. Its text: §5.2. | — |
| M5 | **Every place that shows the policy goes through the same check:** the *Privacy policy* section of the Info page's Legal block (`PrivacyPolicyBody`) and the German screen (`GermanPrivacyScreen`). No other place in the app shows the policy or the developer's name (§3). | — |
| M6 | **Separate certificate lists per build type.** Debug (`app.keltkey.dev`, the beta): only the dev keystore's certificate. Release (`app.keltkey`, Play): only the Play app signing certificates, which for a new app with hybrid signing are up to three (classical for Android ≤ 16, classical and ML-DSA for Android ≥ 17); all of them go on the list. The maintainer's own release keystore only if APKs are ever distributed outside Play (not now). The upload key never goes on a list. A dev key therefore never makes a release build show the policy, and the reverse. | — |
| M7 | **The release list starts empty.** The app is not yet in Play Console, so its fingerprints are known only after the first draft upload (M16). Until then a release build shows the stub. | — |
| M8 | **Fingerprints are stored in Play Console format** (uppercase hex, colon-separated), so they are copied from Play Console and from the CI summary unchanged; the build normalises them before the app compares. | — |
| M9 | **Missing variables fail no build except a release build (M10).** Pull requests (fork pull requests get no `vars` or secrets), local builds, debug builds and every other build without the variables build; missing values are injected as empty. There is no fork, pull-request or repository detection of any kind for the policy: the signature decides. The variables never decide between policy and stub. | — |
| M10 | **A release build (`assembleRelease`, `bundleRelease`) fails if `DEVELOPER_NAME` or `DEVELOPER_EMAIL` is missing**, because a release build exists only for the Play upload and cannot be fixed afterwards. | — |
| M11 | **The variables are not validated.** The build cannot know whether a name or an address is right, and whoever signs a build vouches for what it contains. The build injects both values as given, with one normalisation: outer whitespace is trimmed, and a value that is blank after trimming is unset. No length limit, no character rule, no e-mail check. The `BuildConfig` escaping represents every character instead of rejecting any (T4). | — |
| M12 | **CI prints the debug APK's signing certificate** SHA-256 in Play Console format to the job log and the job summary, read from the APK with `apksigner verify --print-certs` (with `minSdk = 34` there is no v1/JAR signature, so `keytool -printcert -jarfile` does not apply), and states which key signed it: the dev keystore, or the fallback default debug key (new on every runner, never to be added to a list). Shell over five lines lives in a script next to the workflow; no `${{ }}` inside `run:`; never `pull_request_target`. | — |
| M13 | **CI checks, not only prints.** The dev keystore signed the APK and its certificate is not on the debug list: the run fails. Fallback key: a notice only. The release list must not contain the dev fingerprint (a failure otherwise); CI cannot check the Play fingerprints themselves, and an empty release list is a notice, not a failure. | — |
| M14 | **The developer sentence is a template**: `app_privacy_responsible` with `%1$s` for the name and `%2$s` for the contact, the contact as plain text without `mailto:` or `<a href>`, no final period after the contact, and no translation that assumes a person or a gender (the name may be a person, an organisation or a login). The catalog context explains both placeholders. | **app-privacy-policy M4**, as far as `app_privacy_responsible` keeps `<a href="mailto:…">`; **app-privacy-policy M2**, as far as `app_privacy_responsible` is keltweb `cb450d9`'s text; **app-privacy-policy M11**, as far as the contexts of `app_privacy_responsible` and `app_privacy_responsible_heading` are copied from keltweb |
| M15 | **The app is the source of the developer sentence from now on;** keltweb fills the placeholders itself (a later task). | — |
| M16 | **Play upload order**, documented in `TECHNICAL.md` as the release procedure: (1) the app is not yet in Play Console, so no app signing key exists; (2) upload a bundle to a **draft** release on the internal testing track, neither sent for review nor rolled out; (3) copy every app signing SHA-256 fingerprint Play Console shows (*Protected with Play › Play Store protection › Manage Play app signing*), not the upload key; (4) add them to the release list, build again with a higher `versionCode` (an uploaded `versionCode` cannot be reused) and replace the bundle in the draft; (5) install from the internal testing track (not internal app sharing, which uses a different key and shows the stub) and check that the policy, not the stub, appears; (6) then send for review or roll out. Google Play accepts the privacy policy as text within the app, plus the link in the Play Console field (the website). | — |
| M17 | **Device checks** run on the maintainer's Android 17 device and on an emulator with a Google Play system image for an older Android version (policy and stub only; no passkey creation there, as it has no hardware-backed keystore). Which certificate `hasSigningCertificate` matches under APK signature scheme v3.2 is unverified and is a device check. Update-dependent checks are not needed. | — |
| M18 | **The build line** "Build: %1$s" stands on the Info page's *KeltKey* tab directly above the heading *Legal*, in `bodyMedium` and `onSurfaceVariant`. It does not name the app. "Build:" and "local" are translated. It is informational and independent of the signature check. | **setup-settings-info-tabs M10**, as far as the *KeltKey* tab's rest is the *Passkeys* and *Codes* blocks followed directly by the block at the bottom (since app-privacy-policy M5, the Legal block) |
| M19 | **Build line formats:** `<owner>/<repo>@<7-character commit>` for a push or a manual run, `<owner>/<repo>#<number> (<7-character head commit>)` for a pull request, `local` for a build outside GitHub Actions. The repository is the one the workflow runs in. The format describes what was built and chooses no policy text. | — |
| M20 | **The release process is out of scope.** The release build pipeline will run in CI and is a later change. This spec states only the requirements that change must meet: (a) the release build gets `DEVELOPER_NAME` and `DEVELOPER_EMAIL` from `vars.*` and fails without them (M10); (b) it is signed with the upload key, which is never on the release list (M6); (c) `versionCode` increases for every upload, including the re-upload of M16 step 4; (d) the Play upload order of M16 applies. This spec does not specify local or Android Studio release builds, a release signing configuration, where `versionCode` lives, or a release workflow; they belong to that later change. | — |

app-privacy-policy M5 places the Legal block at the end of the *KeltKey* tab and fixes its content from the heading
*Legal* down; the build line stands above that heading, so it overrules nothing of M5.
network-on-request has no decision on the developer sentence: its M8 fixes the texts of its §8.2 and §8.3, which do
not include `app_privacy_responsible` or `app_privacy_responsible_heading`, so this spec overrules none of it.

### Technical decisions

| # | Decision | Where |
|---|---|---|
| T1 | **The certificate lists are two text files**, `app/signing-certificates/debug.txt` and `app/signing-certificates/release.txt`, one fingerprint per line, `#` comments. Gradle and the CI script read the same files; neither parses Kotlin. | §4.3 |
| T2 | **Gradle owns the list format and the separation of the lists**: a missing file, a line not in Play Console format, a duplicate, or a fingerprint on both lists fails every build. The CI script owns only the checks that need the APK or the dev keystore. | §4.3, §7.2 |
| T3 | **`BuildConfig` carries the values**: `DEVELOPER_NAME`, `DEVELOPER_EMAIL` and `BUILD_ID` in `defaultConfig` (empty when unset or local), `POLICY_CERTIFICATES` per build type (the build type's list as lowercase hex without colons, comma-joined, empty for an empty list). | §4.5 |
| T4 | **`javaString` escapes for a Java string literal**: `\` → `\\`, `"` → `\"`, line feed → `\n`, carriage return → `\r`, every other character outside printable ASCII (U+0020–U+007E) → `\uXXXX` per UTF-16 unit. `\n` and `\r` never become `\u000a` / `\u000d`, because javac translates Unicode escapes before it reads the literal (JLS §3.3) and would see a line break inside it. | §4.5 |
| T5 | **The release check is a task, `checkReleaseDeveloper`**, which `assembleRelease` and `bundleRelease` depend on and `preReleaseBuild` must run after, so the build fails before `preReleaseBuild` and every task that depends on it, and every other task is unaffected. | §4.2 |
| T6 | **The decision is one pure function**, `decidePolicyAccess` in `verification/PolicyAccess.kt`, which takes the developer values, `POLICY_CERTIFICATES` and a certificate query. It queries every listed entry, not just until the first match, so the log shows which entries match (the evidence for M17's v3.2 question). An `Exception` (not a `Throwable`: an `Error` propagates) from parsing or from the query gives the stub (fail closed). | §6.1 |
| T7 | **The decision is made once per process**, as a lazy property of `AppContainer`, and passed to `InfoScreen` as a value. The signature cannot change while the app runs. | §6.2 |
| T8 | **The stub replaces the whole `PrivacyPolicyBody`**, so the German screen, which renders the same body with German resources, shows the German stub through the same branch. | §6.3 |
| T9 | **`PolicyText` gets `developerArgs: Boolean`**; only the developer sentence sets it, and the body formats it with the name and e-mail of `PolicyAccess.Policy`. `POLICY_TEXT_IDS` and the comparison of app-privacy-policy T6 stay unchanged: both sides compare the unformatted templates, which are equal exactly when the folders are. | §6.3 |
| T10 | **`app_privacy_updated` keeps its date.** In the maintainer's build the visible text loses only the final period; the mailto link was never rendered (app-privacy-policy M4), so the content does not change. | §5.1 |
| T11 | **The CI check is `.github/workflows/check-signing.sh`**, run as its own step after *Build, test and lint*. It identifies the dev keystore by comparing the APK's certificate with the keystore's, read with `keytool -list -v … -storepass:env`, so no password is on a command line. | §7.2 |
| T12 | **The build-tools version is a job-level `env` `BUILD_TOOLS_VERSION`**, used by the `sdkmanager` step and by the script to find `apksigner`. | §7.1 |
| T13 | **A failed signing check stops the run before the APK artifact is uploaded.** The log line and the summary are written before the script exits, so the fingerprint is visible in a failed run. | §7.1, §7.2 |
| T14 | **`app_privacy_stub` stands directly after `info_privacy_heading`** in the privacy group of every `strings.xml` and in the catalog, because it is what that section shows instead of the policy. | §5.2 |
| T15 | **No bidi wrapping of the arguments.** A Latin name and an e-mail address are left-to-right runs that the Unicode bidi algorithm keeps in one piece inside right-to-left text; device check 283 confirms it. | §6.3 |
| T16 | **The build logs its developer state once at configuration**: nothing when both variables are set; otherwise one line naming the unset ones, at `warn` when exactly one is set or the dev keystore is configured, else at `lifecycle`. Messages name variables, never values. | §4.6 |
| T17 | **A listed build without the variables shows the policy with empty placeholders.** Only a debug build can be one (M10 rejects a release build); the build (T16) and CI (§7.2) warn about it, and the app logs it (§6.2). The app does not hide or replace the sentence, because the variables never decide what is shown (M9). | §4.6, §6.2, §7.2 |
| T18 | **A build is a GitHub Actions build exactly when `GITHUB_ACTIONS` is `true`.** | §4.4 |
| T19 | **The build line's parts are validated by pattern**, so they need no escaping: repository `^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$`, commit `^[0-9a-f]{40}$`, pull request number `^[1-9][0-9]*$`. On GitHub Actions a missing or mismatching part fails the build; these values are set by GitHub, not by a publisher, so M9 does not apply to them. | §4.4 |

## 1. Overview

The change adds the developer variables, the release check, the certificate lists and the build id to
`app/build.gradle.kts`, a pure decision function and its wiring in the app, a stub string, the build line, a template
for the developer sentence in all 35 catalog folders, a signing check script for CI, and
documentation of the Play upload order and of what the later release change must meet (M16, M20). There is no new
dependency, no network code, no stored data and no schema change.

**Technology stack (locked):** Kotlin and Jetpack Compose with Material 3 as in the app; Gradle Kotlin DSL with AGP
9.4.1 and `providers.environmentVariable` / `providers.fileContents`; Android's `PackageManager.hasSigningCertificate`
(API 28, `minSdk` is 34); JVM unit tests with JUnit 4; GitHub Actions with a Bash script using `apksigner` from
build-tools 37.0.0 and `keytool` from the workflow's Temurin JDK 17.

## 2. Who sees what

| Build | Developer variables | Signature | Shown |
|---|---|---|---|
| maintainer's beta (CI push or same-repository branch) | maintainer | dev keystore, on the debug list | policy, maintainer's name |
| maintainer's Play release (after M16) | maintainer | Play app signing, on the release list | policy, maintainer's name |
| fork pull request in CI | none (GitHub passes no `vars`) | fallback key | stub |
| foreign build, code unchanged | anyone | not on the list | stub |
| foreign build, own certificate added, own name | theirs | theirs | policy, their name (they vouch) |
| foreign build, own certificate added, maintainer's name | maintainer | theirs | policy, maintainer's name: a deliberate act, documented by the changed list and their signature |
| debug build without the variables, not on the list | none | e.g. fallback key | stub |
| debug build without the variables, on the list (the maintainer's local build with the dev keystore) | none | dev keystore | policy with empty placeholders; the build warns (T17) |
| release build without both variables | missing | — | no build (M10) |

The build line (M18, M19) shows in every build, whatever the signature.

## 3. Files

| File | Change |
|---|---|
| `app/build.gradle.kts` | developer variables, release check, list files, build id, `BuildConfig` fields (§4) |
| `app/signing-certificates/debug.txt`, `release.txt` | new (§4.3) |
| `app/src/main/res/values*/strings.xml` (35) | `app_privacy_responsible` template, new `app_privacy_stub`, `info_build`, `info_build_local` (§5) |
| `i18n/TRANSLATION_KEYS.md` | one changed row, three new rows, the contexts of eight existing keys, the count line (§5.4) |
| `app/src/main/java/app/keltkey/verification/PolicyAccess.kt` | new, pure (§6.1) |
| `app/src/main/java/app/keltkey/AppContainer.kt` | `policyAccess`, `logPolicyDecision` (§6.2) |
| `app/src/main/java/app/keltkey/ui/MainActivity.kt` | passes `appContainer.policyAccess` to `InfoScreen` (§6.2) |
| `app/src/main/java/app/keltkey/ui/onboarding/InfoScreen.kt`, `PrivacyPolicy.kt` | stub branch, developer arguments, build line (§6.3, §6.4) |
| `app/src/test/java/app/keltkey/verification/PolicyAccessTest.kt`, `app/src/test/java/app/keltkey/BuildConfigTest.kt` | new (§9) |
| `app/src/test/java/app/keltkey/ui/onboarding/PrivacyPolicyTest.kt` | new string tests (§9) |
| `.github/workflows/build-apk.yml`, `.github/workflows/check-signing.sh` (new) | §7 |
| `TECHNICAL.md`, `README.md`, `TESTS.md` | §11 |

The search for every place that shows the policy or the name found: `PrivacyPolicyBody` (Info page) and
`GermanPrivacyScreen` (which renders `PrivacyPolicyBody`); `copyright_holder` in the Legal block's copyright line and
`raw/keltkey_license.txt` (the copied `LICENSE`) in *Open-source licenses*, both unchanged (M2). No other string
resource holds the name or `keltkey.app`, and no Kotlin code holds either.

## 4. Build (`app/build.gradle.kts`)

All of §4 sits next to the dev keystore block, before `android { }`, and runs at configuration time like it, except
the task body of §4.2.

### 4.1 Reading the variables

```kotlin
// Developer variables (signed-build-policy M1, M9, M11): trimmed, blank = unset, otherwise as given. No validation.
fun buildVariable(name: String): String? =
    providers.environmentVariable(name).orNull?.trim()?.takeIf(String::isNotEmpty)

val developerName: String? = buildVariable("DEVELOPER_NAME")
val developerEmail: String? = buildVariable("DEVELOPER_EMAIL")
val developerMissing: List<String> =
    listOf("DEVELOPER_NAME" to developerName, "DEVELOPER_EMAIL" to developerEmail).filter { it.second == null }.map { it.first }
```

| Input | Required | Type | Handling |
|---|---|---|---|
| `DEVELOPER_NAME` | optional; required for a release build (§4.2) | string | trimmed; blank → unset → `""` in `BuildConfig`; any other value injected unchanged, every character allowed (M11) |
| `DEVELOPER_EMAIL` | optional; required for a release build (§4.2) | string | the same; no e-mail check (M11) |

Each variable stands on its own: when only one is set, it is injected and the other is `""`.

### 4.2 The release check (M10, T5)

```kotlin
// signed-build-policy M10, T5: a release build exists only for the Play upload, so it needs both developer variables.
val checkReleaseDeveloper = tasks.register("checkReleaseDeveloper") {
    group = "verification"
    description = "Fails a release build without DEVELOPER_NAME and DEVELOPER_EMAIL (signed-build-policy M10)."
    val missing = developerMissing
    doLast {
        if (missing.isNotEmpty()) {
            throw GradleException(
                "A release build needs DEVELOPER_NAME and DEVELOPER_EMAIL. Not set: " + missing.joinToString(", ") +
                    ". See TECHNICAL.md, Developer and signed builds.",
            )
        }
    }
}
tasks.named { it == "assembleRelease" || it == "bundleRelease" }.configureEach { dependsOn(checkReleaseDeveloper) }
tasks.named { it == "preReleaseBuild" }.configureEach { mustRunAfter(checkReleaseDeveloper) }
```

`tasks.named { … }` filters by name without realizing the other lazily registered tasks.

- Failure: `GradleException`, fatal, before `preReleaseBuild` and every task that depends on it; the message names the missing variables, never a
  value.
- Covered: `assembleRelease`, `bundleRelease`, every task that depends on them (`assemble`, `build`), abbreviations
  such as `aR`. How the release build gets the variables is the later release change's concern (M20 (a)).
- Not covered on purpose: `assembleDebug`, `testDebugUnitTest`, `lintDebug` (the CI gate), `testReleaseUnitTest`,
  `lintRelease`. A contributor's local `./gradlew build` without the variables fails at this task; CI runs only the
  debug tasks, so pull requests are unaffected (M9).

### 4.3 The certificate lists

Each file starts with this header, `<type>` being `debug` or `release` (the release file adds the line "# Empty until
the first Play upload; see TECHNICAL.md, Release procedure (Google Play)."):

```text
# SHA-256 fingerprints of the signing certificates whose <type> builds show the privacy policy (signed-build-policy M6).
# One per line in Play Console format: 32 uppercase hex bytes separated by colons. Lines starting with # are comments.
```

The debug file then holds the dev keystore's fingerprint; the release file holds none (M7).

Gradle reads each with `providers.fileContents(layout.projectDirectory.file("signing-certificates/<type>.txt")).asText.orNull`.
Each line is trimmed; a blank line or one starting with `#` is skipped. Every other line must match
`^[0-9A-F]{2}(:[0-9A-F]{2}){31}$`. The results are `debugCertificates` and `releaseCertificates` (`List<String>`),
the normalised fingerprints of each file (colons removed, lowercase).
Every failure is a `GradleException` (fatal, in every build; a list is source, so a broken list is a source error,
not a missing variable):

| Condition | Message |
|---|---|
| file missing | "app/signing-certificates/<type>.txt is missing." |
| a line not in Play Console format | "app/signing-certificates/<type>.txt line <n> is not a SHA-256 fingerprint in Play Console format (AA:BB:…, 32 bytes)." |
| a fingerprint twice in one file | "app/signing-certificates/<type>.txt line <n> repeats line <m>." |
| a fingerprint in both files | "<fingerprint> is on both the debug and the release list; a certificate belongs to one build type (signed-build-policy M6)." |

Fingerprints are public, so the last message may print one.

### 4.4 The build id (M19, T18, T19)

`PR_NUMBER` and `PR_HEAD_SHA` come from the workflow (§7.1) and are empty except for a pull request; empty counts as
unset. They are read with `buildVariable` as well.

| Condition | `BUILD_ID` |
|---|---|
| `GITHUB_ACTIONS` ≠ `true` | `""` (the app shows `info_build_local`); `PR_NUMBER`, `PR_HEAD_SHA`, `GITHUB_*` are ignored |
| `GITHUB_ACTIONS` = `true`, `PR_NUMBER` set | `"$GITHUB_REPOSITORY#$PR_NUMBER (${PR_HEAD_SHA.take(7)})"` |
| `GITHUB_ACTIONS` = `true`, `PR_NUMBER` unset | `"$GITHUB_REPOSITORY@${GITHUB_SHA.take(7)}"` |

On GitHub Actions each of these fails the build with a `GradleException` naming the variable, never its value:
`GITHUB_REPOSITORY` unset or not matching its pattern ("GITHUB_REPOSITORY is not <owner>/<repo>."); exactly one of
`PR_NUMBER` and `PR_HEAD_SHA` set ("PR_NUMBER and PR_HEAD_SHA must be set together."); `PR_NUMBER` not matching
("PR_NUMBER is not a pull request number."); the used commit (`PR_HEAD_SHA` or `GITHUB_SHA`) unset or not matching
("<NAME> is not a 40-character commit id."). GitHub always provides these values in the shapes of T19, so a failure
means a broken workflow, not a missing publisher setting.

### 4.5 `BuildConfig`

```kotlin
// signed-build-policy T4: every character safe in a Java string literal. \n and \r must not become \u000a / \u000d,
// which javac turns into line terminators before it parses the literal (JLS §3.3).
fun javaString(value: String): String = buildString {
    append('"')
    for (c in value) when (c) {
        '\\' -> append("\\\\")
        '"' -> append("\\\"")
        '\n' -> append("\\n")
        '\r' -> append("\\r")
        in ' '..'~' -> append(c)
        else -> append("\\u%04x".format(c.code))
    }
    append('"')
}
```

In `defaultConfig`:

```kotlin
buildConfigField("String", "DEVELOPER_NAME", javaString(developerName ?: ""))
buildConfigField("String", "DEVELOPER_EMAIL", javaString(developerEmail ?: ""))
buildConfigField("String", "BUILD_ID", javaString(buildId))
```

In `buildTypes`, each build type with its own list (inside the existing `debug { }` and `release { }` blocks):

```kotlin
debug   { buildConfigField("String", "POLICY_CERTIFICATES", javaString(debugCertificates.joinToString(","))) }
release { buildConfigField("String", "POLICY_CERTIFICATES", javaString(releaseCertificates.joinToString(","))) }
```

`buildConfig = true` is already on; its comment gains "and carries the developer, the build id and the certificate
lists (signed-build-policy T3)".

### 4.6 Build messages (T16)

| State | Level | Message |
|---|---|---|
| both set | — | nothing |
| exactly one set, or none set with the dev keystore configured (`useDevKeystore`) | `logger.warn` | "Not set: <names>. Where this build shows the privacy policy, its developer sentence has no <name / contact / name and contact>. A release build fails without both (see TECHNICAL.md, *Developer and signed builds*)." |
| none set, no dev keystore | `logger.lifecycle` | the same message |
| release build with one or both unset | fatal | §4.2 |

The message does not claim a stub or a policy: only the signature decides that, at run time.

## 5. Strings

### 5.1 The developer sentence (`app_privacy_responsible`)

English (`values/`, `values-en-rGB/`, `values-en-rCA/`): `KeltKey is developed by %1$s. Contact: %2$s`.

In every folder: the name becomes `%1$s`, the whole `<a href="mailto:…">…</a>` becomes `%2$s`, and the final period
after it (`.`, `。`) goes, because a period after an address reads as part of it. Folders whose sentence uses a word
that agrees with a person, a gender or the sound of the name are rephrased:

| Folder | Today (name shortened) | Template |
|---|---|---|
| `values-ar` | يطوّر J. K. تطبيق KeltKey (masculine verb) | `تطوير تطبيق KeltKey: %1$s. للتواصل: %2$s` |
| `values-cs-rCZ` | Vývojářem aplikace KeltKey je J. K. (masculine noun) | `Aplikaci KeltKey vyvíjí %1$s. Kontakt: %2$s` |
| `values-el-rGR` | … από τον J. K. (masculine article) | `Ανάπτυξη του KeltKey: %1$s. Επικοινωνία: %2$s` |
| `values-ko-rKR` | J. K.가 (particle depends on the name's last sound) | `KeltKey 개발: %1$s. 연락처: %2$s` |
| `values-pl-rPL` | Twórcą KeltKey jest J. K. (masculine noun) | `Aplikację KeltKey rozwija %1$s. Kontakt: %2$s` |
| `values-ro-rRO` | Dezvoltatorul KeltKey este J. K. (masculine noun) | `KeltKey este dezvoltat de %1$s. Contact: %2$s` |
| `values-sk-rSK` | Vývojárom aplikácie KeltKey je J. K. (masculine noun) | `Aplikáciu KeltKey vyvíja %1$s. Kontakt: %2$s` |

Every other folder keeps its sentence around the placeholders, for example German (`values-de-rDE`, binding, and
`values-de-rCH`) `KeltKey wird von %1$s entwickelt. Kontakt: %2$s`, Japanese `KeltKey は %1$s が開発しています。連絡先：%2$s`,
Chinese (Simplified) `KeltKey 由 %1$s 开发。联系方式：%2$s`. `app_privacy_updated` keeps its date (T10).

### 5.2 The stub (`app_privacy_stub`)

| Folder | Text |
|---|---|
| `values/`, `values-en-rCA/` | This build of KeltKey is not signed by a publisher that KeltKey recognizes. Please ask whoever gave you this build for their privacy policy. |
| `values-en-rGB/` | This build of KeltKey is not signed by a publisher that KeltKey recognises. Please ask whoever gave you this build for their privacy policy. |
| `values-de-rDE/` (binding), `values-de-rCH/` | Dieser Build von KeltKey ist nicht von einem Herausgeber signiert, den KeltKey kennt. Bitte frag, wer dir diesen Build gegeben hat, nach der Datenschutzerklärung. |

"KeltKey" is named twice instead of "it", so the sentence cannot be read as "the build recognises". The stub does
not say who is "responsible" (German „verantwortlich“): that is the GDPR term for the controller, and the stub must
not assign a legal role to whoever passed the build on; it only tells the reader whom to ask. The other 30
folders translate it per `keltkey-i18n.md` (form of address from the registry). No folder may add a name, an address,
a link, a URL or a placeholder (R3.4, checked by `PrivacyPolicyTest`, §9). The key is translatable, has no
`tools:ignore`, and stands after `info_privacy_heading` (T14).

### 5.3 The build line (`info_build`, `info_build_local`)

| Key | English | German (`de-DE`, `de-CH`) | Position |
|---|---|---|---|
| `info_build` | `Build: %1$s` | `Build: %1$s` | new, at the start of the group `<!-- Legal block and app privacy policy (app-privacy-policy §2) -->`, before `info_legal_heading`, under the comment `<!-- Build line (signed-build-policy M18) -->` |
| `info_build_local` | `local` | `lokal` | new, after `info_build` |

The English folders (`values/`, `values-en-rGB/`, `values-en-rCA/`) take the English texts; the other 30 folders
translate both per `keltkey-i18n.md`. Both are referenced in code, so they need no
`tools:ignore`; `TranslationCatalogTest` checks that every translation of `info_build` keeps `%1$s`.

### 5.4 Catalog (`i18n/TRANSLATION_KEYS.md`, section *Legal block and app privacy policy*)

- `info_build` (new, first row of the section): English `Build: %1$s`. Context: "The line directly above the heading
  *Legal* on the Info page's *KeltKey* tab, naming which build of the app this is. A label with a colon; 'Build' =
  this build of the app. `%1$s` is `keltauth/keltkey-android@c06d0b2`, `keltauth/keltkey-android#435 (c06d0b2)` or `info_build_local`,
  never translated except `info_build_local`."
- `info_build_local` (new, after `info_build`): English `local`. Context: "Fills `%1$s` of `info_build` for a build
  made outside GitHub Actions. An adjective or short noun phrase; lowercase where the language allows."
- `app_privacy_responsible`: English `KeltKey is developed by %1$s. Contact: %2$s`. Context: "Paragraph naming who
  develops this build of the app and how to contact them. Only paragraph of *Developer*. `%1$s` is a person's name,
  an organisation or a login (for example `Jane Doe`, `Example Ltd`, `@octocat`), never translated; `%2$s` is an
  e-mail address (`jane@example.org`), kept as written, plain text, not a link. Neither placeholder may be assumed to
  be a person or to have a gender: no gendered article, noun, verb form or particle that depends on the name. No
  final period after `%2$s`. Both values come from the build, not from the translation."
- `app_privacy_stub` (new, after `info_privacy_heading`), English text of §5.2. Context: "Text shown instead of the
  whole privacy policy in a build whose signing certificate KeltKey does not recognise. The only content of the
  expanded section `info_privacy_heading`; no notices and no button around it. Two sentences: (1) this build (the copy
  of the app the user has, not a version number) is not signed by a publisher (whoever signs and distributes the app)
  that KeltKey recognises; (2) a request to ask whoever gave the user this build for their privacy policy. The
  sentence assigns no legal role: no word for 'responsible' or 'controller'. The giver may be a person or an
  organisation: no gendered pronoun or form ('their' = of the giver). Must name no person or organisation and
  contain no link, URL or address. Form of address as in the folder's registry row."
- `app_privacy_responsible_heading`: in the context, "the person who develops the app" becomes "whoever develops this
  build of the app (a person, an organisation or an account)", and "how to contact him" becomes "how to contact the
  developer". The translations stay unchanged; German „Entwickler“ remains the binding heading.
- `info_privacy_heading`: the context gains "In a build that KeltKey does not recognise, the section holds only
  `app_privacy_stub`."
- `app_privacy_notice_binding_show`: "Shown whenever the section shows a version other than `values-de-rDE`" becomes
  "Shown whenever the section shows a version other than `values-de-rDE`, and only where the section shows the
  policy, not the stub (`app_privacy_stub`)".
- `app_privacy_notice_binding_start`, `app_privacy_notice_binding_link`, `app_privacy_notice_binding_end` (one shared
  context) and `app_privacy_notice_ai`: the context gains "Not shown in a build that KeltKey does not recognise, where
  the section shows only `app_privacy_stub`."
- `info_legal_heading`: the context gains "Directly below the build line (`info_build`)."
- The count line becomes "418 translatable keys (402 `<string>`, 16 `<plurals>`) and 12 non-translatable keys".

## 6. App

### 6.1 The decision (`verification/PolicyAccess.kt`, pure)

```kotlin
/** The developer values from `BuildConfig`, as the build injected them; either may be empty (signed-build-policy T17). */
data class Developer(val name: String, val email: String)

/** What the section *Privacy policy* shows (signed-build-policy M3, M4). */
sealed interface PolicyAccess {
    data class Policy(val developer: Developer) : PolicyAccess
    data class Stub(val reason: StubReason) : PolicyAccess
}

enum class StubReason { NO_LIST, NOT_LISTED, CHECK_FAILED }

/** [access] and, for the log, the 1-based list entries that matched, the list size and a failure (T6). */
class PolicyDecision(val access: PolicyAccess, val matched: List<Int>, val listed: Int, val error: Exception?)

/** `POLICY_CERTIFICATES` (T3) as 32-byte digests; "" is the empty list. Throws IllegalArgumentException otherwise. */
fun parseCertificates(joined: String): List<ByteArray>

fun decidePolicyAccess(developer: Developer, certificates: String, isSignedBy: (ByteArray) -> Boolean): PolicyDecision
```

`decidePolicyAccess`, in this order:

1. `parseCertificates` throws an `Exception` → `Stub(CHECK_FAILED)` with the exception.
2. The list is empty → `Stub(NO_LIST)`.
3. `isSignedBy` for every entry; one call throws an `Exception` → `Stub(CHECK_FAILED)` with the exception,
   regardless of the others.
4. At least one match → `Policy(developer)`, whatever the developer values are (M9); none → `Stub(NOT_LISTED)`.

Steps 1 and 3 catch `Exception`, not `Throwable`: an `Error` (for example `OutOfMemoryError`) propagates.

`parseCertificates` requires each comma-separated item to be 64 characters of `[0-9a-f]`. Gradle guarantees that
(§4.3), so a failure means a broken build and is handled by failing closed.

### 6.2 Wiring (`AppContainer.kt`, `MainActivity.kt`)

In `AppContainer`:

```kotlin
/** The privacy policy or the stub, decided once per process (signed-build-policy M3, T6, T7). */
val policyAccess: PolicyAccess by lazy {
    val pm = appContext.packageManager
    val decision = decidePolicyAccess(
        Developer(BuildConfig.DEVELOPER_NAME, BuildConfig.DEVELOPER_EMAIL),
        BuildConfig.POLICY_CERTIFICATES,
    ) { pm.hasSigningCertificate(appContext.packageName, it, PackageManager.CERT_INPUT_SHA256) }
    logPolicyDecision(decision)
    decision.access
}
```

In the same file, below the class, `private const val TAG = "KeltKey"` (the tag every other component uses) and
`private fun logPolicyDecision(decision: PolicyDecision)`, which writes one line (no name, no e-mail):

| Result | Level | Line |
|---|---|---|
| policy, both developer values set | INFO | `PolicyAccess: policy (matched <i, j> of <n>)` |
| policy, a developer value empty (T17) | WARN | `PolicyAccess: policy (matched <i, j> of <n>, developer not set)` |
| `NOT_LISTED` | INFO | `PolicyAccess: stub (NOT_LISTED, 0 of <n> matched)` |
| `NO_LIST` | INFO | `PolicyAccess: stub (NO_LIST)` |
| `CHECK_FAILED` | WARN | `PolicyAccess: stub (CHECK_FAILED)` with the exception |

The first access is from composition on the main thread when the Info page opens: at most three binder calls for the
release list, one for the debug list. `hasSigningCertificate` returns `false` for an unknown package and throws for
nothing documented; an `Exception` it throws anyway is caught by step 3.

`MainActivity` passes `policyAccess = appContainer.policyAccess` to `InfoScreen` (the `AppScreen.INFO` branch), which
gets the new parameter `policyAccess: PolicyAccess` and passes it to `PrivacyPolicyBody` and to
`GermanPrivacyScreen`.

### 6.3 Rendering the policy (`PrivacyPolicy.kt`, `InfoScreen.kt`)

- `PolicyText(@StringRes val id: Int, val style: PolicyStyle = PolicyStyle.PARAGRAPH, val developerArgs: Boolean = false)`.
  The *Developer* section's entry becomes `PolicyText(R.string.app_privacy_responsible, developerArgs = true)`.
- `PrivacyPolicyBody(access: PolicyAccess, onShowGerman: () -> Unit, textLocale: LocaleList? = null)`:
  - `access is PolicyAccess.Stub` → only `PolicyTextLine(stringResource(R.string.app_privacy_stub), textLocale,
    style = MaterialTheme.typography.bodyMedium)`, then return. No notices, no divider, no button (T8).
  - `access is PolicyAccess.Policy` → as today, except that a text with `developerArgs` reads
    `stringResource(text.id, access.developer.name, access.developer.email)`.
- `GermanPrivacyScreen(access: PolicyAccess, onBack: () -> Unit)` passes `access` on. With the stub, the button that
  opens it is not shown, so the screen is unreachable; if it were reached, it shows the German stub.
- The KDoc of `PrivacyPolicyBody` and `InfoScreen` gains the stub (cite signed-build-policy M3, T8).

The values need no escaping: they are format arguments, so neither `%` nor `<` in them is interpreted, and
`PolicyTextLine` draws plain text (`stringResource` drops markup, app-privacy-policy M4). A line feed in a value is
drawn as a line break; that is the signer's content (M11). No bidi wrapping (T15).

### 6.4 The build line (`InfoScreen.kt`, M18)

In the *KeltKey* tab, after the *Codes* `Column` and directly before the Legal block's `Column`:

```kotlin
// The build line (signed-build-policy M18, M19); informational, independent of the signature check.
val local = stringResource(R.string.info_build_local)
Text(
    stringResource(R.string.info_build, BuildConfig.BUILD_ID.ifEmpty { local }),
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)
```

The line follows the layout direction like the rest of the tab. The comment "The Legal block, the end of the tab
(app-privacy-policy M5)" stays on the Legal `Column`.

## 7. Workflow

### 7.1 `.github/workflows/build-apk.yml`

```yaml
on:
  push:
    branches: [main]
  # Never pull_request_target: it would give fork pull requests this repository's variables and secrets
  # (signed-build-policy M12).
  pull_request:
  workflow_dispatch:

jobs:
  build:
    env:
      BUILD_TOOLS_VERSION: "37.0.0"          # sdkmanager and check-signing.sh (signed-build-policy T12)
    steps:
      # … unchanged up to the SDK step, which becomes:
      - name: Install Android platform and build tools
        run: sdkmanager "platforms;android-37.0" "build-tools;$BUILD_TOOLS_VERSION"
      # … unchanged: setup-gradle, Decode dev keystore …
      - name: Build, test and lint
        env:
          KELTKEY_DEV_KEYSTORE_PASSWORD: ${{ secrets.KELTKEY_DEV_KEYSTORE_PASSWORD }}
          KELTKEY_DEV_KEY_ALIAS: ${{ secrets.KELTKEY_DEV_KEY_ALIAS }}
          KELTKEY_DEV_KEY_PASSWORD: ${{ secrets.KELTKEY_DEV_KEY_PASSWORD }}
          # Configuration variables; empty on fork pull requests, which build all the same (signed-build-policy M9).
          DEVELOPER_NAME: ${{ vars.DEVELOPER_NAME }}
          DEVELOPER_EMAIL: ${{ vars.DEVELOPER_EMAIL }}
          # The build line of a pull request; empty on push and manual runs (signed-build-policy M19).
          PR_NUMBER: ${{ github.event.pull_request.number }}
          PR_HEAD_SHA: ${{ github.event.pull_request.head.sha }}
        run: ./gradlew assembleDebug testDebugUnitTest lintDebug

      - name: Check the signing certificate
        env:
          KELTKEY_DEV_KEYSTORE_PASSWORD: ${{ secrets.KELTKEY_DEV_KEYSTORE_PASSWORD }}
          KELTKEY_DEV_KEY_ALIAS: ${{ secrets.KELTKEY_DEV_KEY_ALIAS }}
          DEVELOPER_NAME: ${{ vars.DEVELOPER_NAME }}
          DEVELOPER_EMAIL: ${{ vars.DEVELOPER_EMAIL }}
        run: .github/workflows/check-signing.sh
      # … unchanged: upload keltkey-dev-apk (skipped when the check failed, T13), upload reports (always),
      # remove dev keystore (always)
```

No `${{ }}` is inside a `run:`. `KELTKEY_DEV_KEYSTORE_FILE` reaches the check from `$GITHUB_ENV`, where the decode step
writes it. `PR_NUMBER` and `PR_HEAD_SHA` are display data for the build line and choose no policy text (M19).

### 7.2 `.github/workflows/check-signing.sh`

`#!/usr/bin/env bash`, `set -euo pipefail`, executable, a header comment naming signed-build-policy M12, M13. Inputs:
`ANDROID_HOME` (set by `setup-android`), `BUILD_TOOLS_VERSION`, optionally `KELTKEY_DEV_KEYSTORE_FILE`,
`KELTKEY_DEV_KEYSTORE_PASSWORD`, `KELTKEY_DEV_KEY_ALIAS`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL`, and
`GITHUB_STEP_SUMMARY` (default `/dev/stdout`, so it also runs locally). Steps:

1. **APK:** exactly one file matches `app/build/outputs/apk/debug/*.apk`; otherwise `::error::` and exit 1.
2. **Certificate:** `"$ANDROID_HOME/build-tools/$BUILD_TOOLS_VERSION/apksigner" verify --print-certs "$apk"`. A non-zero
   exit → `::error::` with its output, exit 1. Collect the digest of every line matching
   `^(Signer #[0-9]+|V[0-9.]+ Signer:) certificate SHA-256 digest: ([0-9a-f]{64})$` and ignore every other line
   (including `WARNING:` lines). build-tools 37.0.0 prints `V2 Signer: certificate SHA-256 digest: <hex>` for a v2
   signature, one such line per scheme; older build-tools print `Signer #1 certificate SHA-256 digest: <hex>`. At
   least one match and exactly one distinct digest are required; otherwise
   `::error::Expected one signing certificate` and exit 1. The digest becomes Play Console format (uppercase, a colon
   after every byte but the last).
3. **Which key:** when `KELTKEY_DEV_KEYSTORE_FILE` is set and the file exists,
   `keytool -list -v -keystore "$KELTKEY_DEV_KEYSTORE_FILE" -alias "$KELTKEY_DEV_KEY_ALIAS" -storepass:env KELTKEY_DEV_KEYSTORE_PASSWORD`
   gives the dev fingerprint from the line matching `^\s*SHA256: ([0-9A-F]{2}(:[0-9A-F]{2}){31})$` (keytool indents
   it with a tab). keytool fails or prints no such line → `::error::` and exit 1 (the keystore is configured but
   unreadable). APK fingerprint = dev fingerprint → "dev keystore"; different →
   `::error::The APK is not signed with the configured dev keystore` and exit 1. Without the file → "fallback key".
4. **Lists:** read both list files with the line rule of §4.3 (skip blank and `#` lines); Gradle has validated their
   format (T2).
5. **Developer variables:** a variable that is unset or holds only whitespace counts as unset. The script never
   prints their values.
6. **Summary:** append to `$GITHUB_STEP_SUMMARY`:

   ```markdown
   ### Signing certificate of the debug APK
   | | |
   |---|---|
   | SHA-256 (Play Console format) | `AB:CD:…` |
   | Signed with | dev keystore · *or* · fallback default debug key: new on every runner, never add it to a list |
   | On the debug list | yes · *or* · no |
   | Release list | <n> fingerprints · *or* · empty: release builds show the stub until the Play app signing fingerprints are added (TECHNICAL.md, *Release procedure*) |
   | Developer variables | both set · *or* · not set: <names> |
   ```

   and print the same fingerprint and key to the job log, so `gh run view --log` shows them:
   `Signing certificate SHA-256 (Play Console format): <fingerprint>; signed with: <the "Signed with" text>`.

7. **Checks**, after the summary, all evaluated before the exit:
   - dev keystore and not on the debug list → `::error::The dev keystore's certificate is not on app/signing-certificates/debug.txt; add the fingerprint from the job log or summary.`
   - dev keystore and on the release list → `::error::The dev keystore's certificate is on app/signing-certificates/release.txt; remove it.`
   - dev keystore and a developer variable unset → `::warning::The APK is signed with the dev keystore, but <names> is not set; its privacy policy names no developer.` (T17)
   - fallback key → `::notice::Signed with the fallback debug key; the APK shows the privacy policy stub.`
   - release list empty → `::notice::The release list is empty; release builds show the stub.`
   - exit 1 if an error was raised, else 0.

## 8. Release procedure

`TECHNICAL.md` gets a section *Release procedure (Google Play)* with M16's six steps as a numbered list. Because
testers can install an internal testing release only after it is rolled out to the internal track, step 5 reads
"roll out the replaced bundle to internal testers only, then install it from the internal testing track (not
internal app sharing, which uses a different key and shows the stub) and check that the policy, not the stub,
appears", and step 6 reads "then send for review and roll out to the next track". The section also says: the
fingerprints are under *Protected with Play › Play Store protection › Manage Play app signing*, *App signing key
certificate*, one per signing scheme Play shows; never the *Upload key certificate*; the Play Console field for the
privacy policy link takes the website's URL. The section links to device checks 286 and 287, which step 5 runs.

The section does not say how the release bundle is built or signed. It states that this is defined by a later release
change, which runs in CI, and lists what that change must meet, as M20 (a)–(d) word it: the release build gets
`DEVELOPER_NAME` and `DEVELOPER_EMAIL` from `vars.*` and fails without them (M10); it is signed with the upload key,
which never goes on the release list; `versionCode` increases for every upload, including the re-upload of step 4;
the upload order above applies. The existing sentence of *Dev and release builds* that release builds have no signing
configuration stays. Until that change exists, steps 2–6 cannot be carried out, and the release list stays empty
(M7).

## 9. Tests

| What | Kind | How |
|---|---|---|
| `decidePolicyAccess`, `parseCertificates` | unit, `PolicyAccessTest` (new) | `""` → `NO_LIST` and the query is never called; no match → `NOT_LISTED` with `listed` = list size; the second of two entries matches → `Policy` with `matched == [2]`; every entry queried even after a match (`matched == [1, 2]` when both match); a match with `Developer("", "")` → `Policy(Developer("", ""))` (the variables do not decide, M9); a query that throws a `RuntimeException` → `CHECK_FAILED` with that exception; `parseCertificates` accepts `""`, one and three items, rejects an uppercase item, 63 characters and a trailing comma |
| `BuildConfig` from the environment | unit, `BuildConfigTest` (new) | reads `System.getenv`: `BuildConfig.DEVELOPER_NAME` / `_EMAIL` equal the trimmed variable, or `""` when it is unset or blank, each on its own; `BuildConfig.POLICY_CERTIFICATES` equals the normalised content of `signing-certificates/debug.txt` (read relative to `app/`, as `PrivacyPolicyTest` reads `src/main/res`); `BuildConfig.BUILD_ID` is `""` when `GITHUB_ACTIONS` is not `true`, else matches `^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+#[1-9][0-9]* \([0-9a-f]{7}\)$` when `PR_NUMBER` is set and `^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+@[0-9a-f]{7}$` otherwise |
| strings | unit, `PrivacyPolicyTest` (extended) | in `values/` and every registered folder: `app_privacy_responsible` holds `%1$s` and `%2$s` once each, ends with `%2$s`, and holds no `<a`, `mailto:`, `Joachim`, `keltkey.app`; `app_privacy_stub` is present, not blank and holds none of `%`, `<`, `@`, `://`, `www.`, `.app`, `Joachim`; `info_build` holds `%1$s` once; `shownKeys` stays 54 (neither the stub nor the build line is a policy text) |
| catalog | unit, `TranslationCatalogTest` | unchanged; covers the new keys and the placeholders |
| build logic of §4 | Gradle runs | `./gradlew --no-daemon help` with prepared environments and list files, script and output under `.agents/tasks/signed-build-policy/` (never in the spec folder): both unset (lifecycle line); one set (warn line naming the other); none set with the four `KELTKEY_DEV_*` variables (warn line); `assembleRelease` with none and with one set fails at `checkReleaseDeveloper` before `preReleaseBuild`, naming the missing variables; `checkReleaseDeveloper` with both set succeeds; each list failure of §4.3; with `GITHUB_ACTIONS=true`: a bad `GITHUB_REPOSITORY`, a bad `GITHUB_SHA`, `PR_NUMBER` without `PR_HEAD_SHA` each fail; then `testDebugUnitTest --tests app.keltkey.BuildConfigTest` with `DEVELOPER_NAME=$'  Jörg "x" \\ a\nb\rc\td\u202e  '` and `DEVELOPER_EMAIL=$'not an address'` compiles and passes, and once more with `GITHUB_ACTIONS=true` and push-shaped and pull-request-shaped `GITHUB_*`/`PR_*` values. No message prints a variable's value |
| `check-signing.sh` | local runs and CI | `shellcheck`; local runs against APKs built with and without the dev keystore and against prepared list files; then the CI runs of acceptance criteria 11–14 |
| UI, signature query | device | §10 |

## 10. Device checks

`TESTS.md` checks **279–287**, written out in [device-test.md](device-test.md): the policy with the variables' name
(279), German and the German screen (280), a build without the variables (281), the fallback key with the variables
(282), right to left (283), the build line (284), the older Android emulator (285), and the Play build on Android 17
and on the emulator, which records which listed certificates match under v3.2 (286, 287).

## 11. Documentation

- `TECHNICAL.md`:
  - new section *Developer and signed builds* after *Dev and release builds*: the two variables and what they fill;
    that they are not validated and are injected as given after trimming; that missing ones fail only a release
    build, and that a debug build signed with a listed key shows the policy with an empty developer sentence; a local
    example (`DEVELOPER_NAME='Jane Doe' DEVELOPER_EMAIL=jane@example.org ./gradlew assembleDebug`); the repository
    variables to create in GitHub (*Settings › Secrets and variables › Actions › Variables*); the two list files and
    their format; the CI summary and check; reading a fingerprint locally with
    `apksigner verify --print-certs app/build/outputs/apk/debug/app-debug.apk` or
    `keytool -list -v -keystore keltkey-dev.jks -alias keltkey-dev`; that the fallback key and the upload key never go
    on a list; the build line formats of M19; the table of §2.
  - *Dev and release builds*, CI bullet: "Without them (for example on fork pull requests) CI uses the default debug
    key" gains "and the APK shows the privacy policy stub".
  - new section *Release procedure (Google Play)* (§8): the upload order and the requirements for the later release
    change, no build or signing instructions (M20).
  - *Behaviour reference › Main screens*: the build line above *Legal*; the *Privacy policy* section shows the stub in
    a build not signed with a listed certificate.
  - *Specs* table: `` | — | The privacy policy only in a signed build | `signed-build-policy` | ``.
- `README.md`, *Privacy*, after the *Privacy policy* bullet: "If your copy of KeltKey is not signed by a publisher
  KeltKey recognises, the app shows a short notice instead of the policy: please ask whoever gave you that copy for
  their privacy policy."
- `TESTS.md`: the summary lists 279–287 as not run; the short forms of checks 279–287.
