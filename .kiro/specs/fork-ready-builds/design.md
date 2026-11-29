# KeltKey — Design: fork-ready builds

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [signed-build-policy design](../signed-build-policy/design.md) · [app-id design](../app-id/design.md) · [setup-settings-info-tabs design](../setup-settings-info-tabs/design.md) ("G1i M*n*") · [app-privacy-policy design](../app-privacy-policy/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M21**, its technical decisions **T1–T17**. Decisions of
earlier specs are always qualified with their spec folder name (G1i for setup-settings-info-tabs).

## 0. Decision log (authority)

### Maintainer decisions

| # | Decision | Overrules |
|---|---|---|
| M1 | **A shared opening sentence** `app_privacy_open_source`: "KeltKey is open source, so anyone can change it and build their own version." / German „KeltKey ist Open Source: Jeder kann den Code ändern und eigene Versionen der App bauen.“ It is one string, the first paragraph of the *Developer* section and of the stub, so the two cannot drift. | **app-privacy-policy M2**, as far as the *Developer* section holds only keltweb's text |
| M2 | **The developer sentence** reads "This version is developed by %1$s. Contact: %2$s" / „Diese Version wird von %1$s entwickelt. Kontakt: %2$s“. The template rules of signed-build-policy M14 (placeholders, plain text, no final period, no gender) still hold. | **signed-build-policy M14**, as far as its English and German texts (signed-build-policy §5.1) |
| M3 | **The stub explains itself and says "developer"**, never "publisher": the opening sentence (M1), then "KeltKey shows its privacy policy only in versions signed by a developer it recognizes. This version is not, so please ask whoever gave it to you for their privacy policy." / „KeltKey zeigt die Datenschutzerklärung nur in Versionen, die von einem Entwickler signiert sind, den KeltKey kennt. Bei dieser Version ist das nicht der Fall. Bitte frag die Person oder Stelle, von der du sie hast, nach ihrer Datenschutzerklärung.“ It still names nobody and holds no link and no URL. | **signed-build-policy M4**, as far as its text (signed-build-policy §5.2) |
| M4 | **The stub ends with a developer paragraph**, in this order: check the policy, set the developer details, then add the certificate: "If you built it yourself: check that the privacy policy matches your code and adjust it if needed, set your developer details, then add your signing certificate to app/signing-certificates. See FORKING.md." / „Wenn du diese Version selbst gebaut hast: Prüfe, ob die Datenschutzerklärung zu deinem Code passt, und passe sie bei Bedarf an, trage deine Entwicklerangaben ein und füge dann dein Signaturzertifikat in app/signing-certificates hinzu. Siehe FORKING.md.“ No link: the reader has the source tree the build came from. | **signed-build-policy M4**, as far as the stub only tells the reader to ask the giver |
| M5 | **Every text of this change is translated into every catalog folder** (35), per `keltkey-i18n.md`. | — |
| M6 | **The binding German policy changes** (the *Developer* section), so `app_privacy_updated` gets the date of the implementation in every folder. | **signed-build-policy T10** |
| M7 | **`APPLICATION_ID` is a build variable without a default.** It is required, and validated, for every build signed with an own key (the four `KELTKEY_DEV_*` variables set) and for every release build. A key-less build (M8) ignores it and logs one line if it is set. Upstream sets `app.keltkey`. | **app-id M1**, as far as the app id is fixed in the source |
| M8 | **A key-less build** is a debug build signed with the default debug key: without the `KELTKEY_DEV_*` variables, or with a keystore whose key alias is `androiddebugkey`. Its app id is `localhost.keltkey.k‹khash7›`, on a GitHub Actions pull request `invalid.keltkey.pr‹n›.k‹khash7›`, where ‹khash7› is the key hash, the first 7 hex characters of its signing certificate's SHA-256, and ‹n› the pull request number. Its name is "KeltKey ‹khash7›", on a pull request "KeltKey PR #‹n›". It has no certificate list, so it always shows the stub. Builds from different keys install side by side. A pull request build's key is new on every CI run, so ‹khash7› makes each run's app id unique, also for a re-run of the same commit; the app id holds no commit hash, because the build line shows the commit (‹chash7›, M13). | **app-id M1**, as far as every debug build is `app.keltkey.dev`; **G1i M20**, as far as every debug build is named "‹product› Beta"; **signed-build-policy M6**, as far as every debug build checks the debug list; **signed-build-policy M9**, as far as no pull request is detected (the number chooses the id and the name, never a policy text) |
| M9 | **A build with an own key whose certificate is on its list** is `‹APPLICATION_ID›.dev`, "KeltKey Beta", and shows the policy. **An own key not on the list fails the build**, locally and in CI; the message prints the certificate's fingerprint in Play Console format and the list's path. | **signed-build-policy M3**, as far as such a build shows the stub; **signed-build-policy M13**, as far as only CI detects an unlisted dev keystore |
| M10 | **The certificate lists are keyed by app id:** `app/signing-certificates/‹APPLICATION_ID›/debug.txt` and `release.txt`. Upstream's files move to `app/signing-certificates/app.keltkey/`. A build reads only its own app id's folder, so a fork's folder has no effect in upstream's builds. | **signed-build-policy T1**, as far as the paths |
| M11 | **The first build without a debug keystore needs two runs.** Only AGP's own signing validation runs and creates the keystore, then the build stops with "run the build again", in seconds and without a package. The task `prepareDebugKeystore` does the same and succeeds. Gradle never creates or writes a keystore itself. | — |
| M12 | **A big warning at the end of every key-less build that packaged an APK**, with exactly the text of §4.7. | — |
| M13 | **The build line of a key-less build names its key:** "Build: local, key 2a56d07", on a pull request "Build: ‹owner›/‹repo›#‹n› (‹chash7›), key ‹khash7›", where ‹chash7› is the commit hash, the first 7 characters of the pull request's head commit as in signed-build-policy M19, and ‹khash7› the key hash of M8. | **signed-build-policy M19**, as far as the formats |
| M14 | **CI requires its configuration**: a push, a manual run and a pull request from a branch of the repository fail when one of the four keystore secrets or one of `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL` is missing. A fork's own CI therefore fails until it has its own key, listed under its own app id. | **signed-build-policy M9**, as far as missing variables never fail a debug build in CI |
| M15 | **Fork and Dependabot pull requests build key-less:** they prepare the debug keystore, build, test and lint, upload the reports and never upload an APK. Dependabot gets no keystore secrets. | **signed-build-policy M9**, as far as no fork or pull request is detected; **signed-build-policy M12**, as far as such runs upload their APK |
| M16 | **Local key-less builds are allowed**, for the emulator. | — |
| M17 | **No build flag accepts software keys.** The emulator serves UI work and the check that software keys are refused; everything with real keys needs a real phone. | — |
| M18 | **The product name stays a source value**, `product_name` in `values/strings.xml`; there is no variable for it. | — |
| M19 | **`check-signing.sh` gets no check for the default key's fingerprint.** A key-less build has no list, so a listed default key cannot take effect. | — |
| M20 | **A new `FORKING.md`** explains how to start a fork, in the order of M4; `TECHNICAL.md` gets an emulator section. | — |
| M21 | **Emulator facts (verified 2026-11-24):** on Google Play x86_64 images of API 34, 35, 36 and 37, Android Keystore reports passkey and TOTP keys as `SOFTWARE` with authentication not enforced by secure hardware, so KeltKey refuses both; there is no StrongBox (`FEATURE_STRONGBOX_KEYSTORE` false, key creation fails); the attestation chain has security level *Software* and a root that real sites do not trust ("Android Keystore Software Attestation Root" on API 34, "Droid Unregistered Device CA" of Google Test LLC from API 35). | — |

Out of scope, later: a guard check that stops a pull request from changing upstream's list folder, its defaults or
the policy texts, as a required workflow from another repository once the project is in an organisation.

### Technical decisions

| # | Decision | Where |
|---|---|---|
| T1 | **The signing certificate is read at configuration time**, with `providers.fileContents(…).asBytes` (a declared configuration input) and `java.security.KeyStore` (PKCS12, then JKS), for the configured alias. The default debug keystore's file, password and alias come from AGP's own `debug` signing configuration, never from literals. | §4.1 |
| T2 | **The build kind is one decision at configuration**, `buildKind`: `Pending` (key-less, no keystore yet), `KeyLess`, `Listed`, `Unlisted` (fails). | §4.2 |
| T3 | **‹khash7›, the key hash,** is the lowercase SHA-256 of the DER certificate, first 7 hex characters; in the app id it is prefixed with `k`, because an app id segment must start with a letter. | §4.2 |
| T4 | **`APPLICATION_ID` is validated** by `^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$`, and it must not start with `localhost.` or `invalid.`, which belong to key-less builds. | §4.3 |
| T5 | **The release check becomes `checkReleaseVariables`** and also requires `APPLICATION_ID`. Without it the release variant is configured with the placeholder `invalid.keltkey.unset`, which no release task can package. | §4.3 |
| T6 | **The app id, the name, `POLICY_CERTIFICATES` and `SIGNING_KEY_ID` are set per variant** with the variant API (`androidComponents.onVariants`), because the debug values depend on the signing certificate. The namespace stays `app.keltkey`. | §4.4 |
| T7 | **The first run (`Pending`)** configures the placeholder `localhost.keltkey.pending`, disables every task except AGP's `validateSigningDebug`, `prepareDebugKeystore` and `stopAfterKeystore`, and `stopAfterKeystore` fails unless `prepareDebugKeystore` is the only requested task. | §4.5 |
| T8 | **Every folder under `app/signing-certificates/` whose name does not start with `.` is validated in every build**, with the rules of signed-build-policy §4.3 per folder; the folder name must pass T4. Only the build's own folder is used. | §4.6 |
| T9 | **The warning is a dataflow action** (`FlowAction`, via a small plugin class in `app/build.gradle.kts` with injected `FlowScope` and `FlowProviders`). A build service records that `packageDebug` ran; the action prints the warning at `warn` level when the build is key-less, that task ran and the build succeeded. | §4.7 |
| T10 | **`BuildConfig.SIGNING_KEY_ID`** holds ‹khash7› in a key-less build and `""` otherwise; `POLICY_CERTIFICATES` is `""` in a key-less build. | §4.4 |
| T11 | **New and changed strings:** new `app_privacy_open_source`, `app_privacy_stub_developer`, `info_build_key`; changed `app_privacy_responsible`, `app_privacy_stub`, `app_privacy_updated`. | §5 |
| T12 | **The stub branch shows three paragraphs:** `app_privacy_open_source`, `app_privacy_stub`, `app_privacy_stub_developer`, spaced like the policy's paragraphs. The *Developer* section's texts become `app_privacy_open_source`, `app_privacy_responsible`. | §6 |
| T13 | **The workflow computes `EXTERNAL_PR`** once, as job-level `env`: `true` for a pull request whose head repository is not this repository or whose author is `dependabot[bot]`. Both conditions only relax requirements, so a spoofed value gains nothing. | §7.1 |
| T14 | **`.github/workflows/check-config.sh`** fails a run that is not `EXTERNAL_PR` when a required secret or variable is missing, naming them, never a value. | §7.2 |
| T15 | **`check-signing.sh` reads the lists of `APPLICATION_ID`'s folder**, and reports a key-less APK as such without a list check. | §7.3 |
| T16 | **No literal depends on the app id.** The namespace-based class names (`provider.xml`), the constant extras and actions and the runtime `packageName` work for every app id. | §4.4 |
| T17 | **Facts to verify first** (task 1): §4.8 lists what the design relies on in AGP 9.4.1 and Gradle 9.8.1 and what to do if a fact does not hold. | §4.8 |

## 1. Overview

The build decides from the signing key what a debug build is: a key-less build with a reserved app id and the stub,
a listed build with the configured app id and the policy, or a failure. CI enforces its configuration except on fork
and Dependabot pull requests. The policy texts explain why the stub exists and what a developer must do. New
documentation explains forks and the emulator. No dependency, no stored data and no app behaviour other than the
texts and the build line changes.

**Technology stack (locked):** as signed-build-policy §1: Kotlin, Jetpack Compose, Gradle Kotlin DSL with AGP 9.4.1 and
Gradle 9.8.1, the variant API (`androidComponents`), `java.security.KeyStore` from the build's JDK, Gradle's dataflow
actions, GitHub Actions with Bash scripts.

## 2. Who gets what

| Build | Signing | App id | Name | Privacy policy section | Warning |
|---|---|---|---|---|---|
| local, no `KELTKEY_DEV_*` | default debug key | `localhost.keltkey.k‹khash7›` | KeltKey ‹khash7› | stub | yes |
| fork or Dependabot pull request in CI | the runner's default debug key | `invalid.keltkey.pr‹n›.k‹khash7›` | KeltKey PR #‹n› | stub (APK not uploaded) | yes |
| `KELTKEY_DEV_*` with alias `androiddebugkey` | that keystore | as the two rows above | as above | stub | yes |
| own key, on `‹APPLICATION_ID›/debug.txt` (upstream's CI, a fork's CI, local) | own key | `‹APPLICATION_ID›.dev` | KeltKey Beta | policy | no |
| own key, not on the list | — | — | — | no build | — |
| own key, `APPLICATION_ID` unset or invalid | — | — | — | no build | — |
| release | upload key (later release change) | `‹APPLICATION_ID›` | KeltKey | per `‹APPLICATION_ID›/release.txt` | no |
| release without `APPLICATION_ID`, `DEVELOPER_NAME` or `DEVELOPER_EMAIL` | — | — | — | no build | — |
| first key-less run without `debug.keystore` | — | — | — | no build; the keystore now exists | — |

## 3. Files

| File | Change |
|---|---|
| `app/build.gradle.kts` | §4 |
| `app/signing-certificates/debug.txt`, `release.txt` | `git mv` to `app/signing-certificates/app.keltkey/`; the header comments name this spec (§4.6) |
| `app/src/main/res/values*/strings.xml` (35) | §5 |
| `i18n/TRANSLATION_KEYS.md` | §5.4 |
| `app/src/main/java/app/keltkey/ui/onboarding/PrivacyPolicy.kt` | §6.1 |
| `app/src/main/java/app/keltkey/ui/onboarding/InfoScreen.kt` | §6.2 |
| `app/src/test/java/app/keltkey/ui/onboarding/PrivacyPolicyTest.kt`, `app/src/test/java/app/keltkey/BuildConfigTest.kt` | §9 |
| `.github/workflows/build-apk.yml`, `check-signing.sh`, `decode-keystore.sh`; new `check-config.sh` | §7 |
| `FORKING.md` (new), `TECHNICAL.md`, `README.md`, `TESTS.md` | §8 |

## 4. Build (`app/build.gradle.kts`)

### 4.1 Reading the signing certificate (T1)

| Build | Keystore | Password | Alias |
|---|---|---|---|
| own key | `KELTKEY_DEV_KEYSTORE_FILE` | `KELTKEY_DEV_KEYSTORE_PASSWORD` | `KELTKEY_DEV_KEY_ALIAS` |
| key-less | AGP's `debug` signing configuration: `storeFile` | its `storePassword` | its `keyAlias` |

The bytes are read with `providers.fileContents(…).asBytes.orNull`; `null` for the default keystore means `Pending`
(§4.5), `null` for an own keystore keeps today's error ("The file named by KELTKEY_DEV_KEYSTORE_FILE does not
exist."). The keystore is loaded as PKCS12, and as JKS if that fails; the certificate is `getCertificate(alias)`. A
keystore that cannot be loaded, or an alias without a certificate, fails with a `GradleException` naming the
variable or "the default debug keystore", never a password. The fingerprint is the SHA-256 of
`certificate.encoded`.

### 4.2 The build kind (T2, T3)

```kotlin
sealed interface BuildKind {
    object Pending : BuildKind                                    // key-less, debug.keystore missing (§4.5)
    data class KeyLess(val khash7: String) : BuildKind              // M8
    data class Listed(val applicationId: String) : BuildKind       // M9
}
```

In this order:

1. Exactly some but not all `KELTKEY_DEV_*` set: today's error.
2. None set: the default keystore; missing → `Pending`; otherwise `KeyLess(khash7)`.
3. All four set, alias equal to `androiddebugkey` ignoring case: `KeyLess(khash7)` of that keystore.
4. All four set: `APPLICATION_ID` must be set and valid (§4.3). The fingerprint in Play Console format must be on
   `app/signing-certificates/‹APPLICATION_ID›/debug.txt`, else the build fails with:
   "The signing certificate ‹AA:BB:…› is not on app/signing-certificates/‹APPLICATION_ID›/debug.txt. Add this line
   there if this is your key (see FORKING.md)." Then `Listed(APPLICATION_ID)`.

A key-less build with `APPLICATION_ID` set logs at `lifecycle`: "APPLICATION_ID is ignored by the debug build: it is
signed with the default debug key (see FORKING.md)." The line names the debug build because a release build uses
`APPLICATION_ID` (§4.3).

### 4.3 `APPLICATION_ID` and the release check (M7, T4, T5)

`APPLICATION_ID` is read with `buildVariable` (trimmed, blank = unset). Failures name the variable; the value is
public and may be printed:

| Condition | Message |
|---|---|
| own key, unset | "APPLICATION_ID is not set. A build signed with your own key needs it (see FORKING.md)." |
| own key or release, invalid | "APPLICATION_ID ‹value› is not an app id: two or more segments, each starting with a letter, only letters, digits and _." |
| own key or release, reserved | "APPLICATION_ID may not start with localhost. or invalid.; those are the app ids of builds signed with the default debug key." |

`checkReleaseDeveloper` becomes `checkReleaseVariables` with the same wiring (signed-build-policy §4.2), requiring
`APPLICATION_ID` (valid, T4) and both developer variables; its message names every missing or invalid one. When
`APPLICATION_ID` is unset, `defaultConfig.applicationId` is `invalid.keltkey.unset`.

### 4.4 Per-variant values (T6, T10, T16)

`defaultConfig.applicationId = APPLICATION_ID ?: "invalid.keltkey.unset"`; `applicationIdSuffix` leaves the `debug`
block. In `androidComponents.onVariants`:

| Variant | `applicationId` | `app_name` (resValue) | `POLICY_CERTIFICATES` | `SIGNING_KEY_ID` |
|---|---|---|---|---|
| debug, `KeyLess`, `GITHUB_ACTIONS=true` and `PR_NUMBER` set | `invalid.keltkey.pr‹n›.k‹khash7›` | "‹product› PR #‹n›" | `""` | ‹khash7› |
| debug, `KeyLess`, otherwise | `localhost.keltkey.k‹khash7›` | "‹product› ‹khash7›" | `""` | ‹khash7› |
| debug, `Pending` | `localhost.keltkey.pending` | "‹product›" | `""` | `""` |
| debug, `Listed` | `‹APPLICATION_ID›.dev` | "‹product› Beta" | `‹APPLICATION_ID›/debug.txt` | `""` |
| release | `‹APPLICATION_ID›` | "‹product›" | `‹APPLICATION_ID›/release.txt`, or `""` without `APPLICATION_ID` | `""` |

‹product› is `productName` as today (G1i M20, T14). ‹khash7› is the key hash (T3); the pull request's commit hash
‹chash7› goes only into `BUILD_ID` (signed-build-policy §4.4), never into the app id. `PR_NUMBER` is validated as in
signed-build-policy §4.4. The
signing configuration stays as today: `dev` when the four variables are set, AGP's default otherwise.
`namespace = "app.keltkey"` stays; nothing in the app compares its own package with a literal (T16; task 3 confirms it
with a grep).

### 4.5 The first run (M11, T7)

When the build kind is `Pending`:

- `prepareDebugKeystore` (group "build setup", "Creates the default debug keystore through AGP's signing validation
  (fork-ready-builds M11).") depends on `validateSigningDebug`.
- `stopAfterKeystore` depends on `validateSigningDebug`, so the keystore is also created when the requested task
  does not package (for example `testDebugUnitTest`), and fails with: "Created the default debug keystore. Run the
  build again; it now gets its app id from this key. (Or run ./gradlew prepareDebugKeystore first.)" It is skipped
  when `gradle.startParameter.taskNames` is exactly `prepareDebugKeystore`.
- `tasks.configureEach`: every task other than these three is `enabled = false` and finalizes into
  `stopAfterKeystore`, so any build stops after the keystore exists, also one with an abbreviated task name
  (`./gradlew aD`). Gradle schedules the finalizer only for tasks in the task graph.

When the build kind is not `Pending`, `prepareDebugKeystore` exists and does nothing beyond `validateSigningDebug`.

### 4.6 The certificate folders (M10, T8)

Entries of `app/signing-certificates/` whose name starts with `.`, such as macOS's `.DS_Store`, are skipped. Every
other subfolder is a list folder; any other file directly in `app/signing-certificates/` fails the build
("app/signing-certificates/‹name› must be in a folder named after an app id."). Each folder name must pass
T4, each folder must hold `debug.txt` and `release.txt`, and each folder is checked with the rules and messages of
signed-build-policy §4.3, with the folder in the path. A fingerprint may be in several folders. The header comment of
the moved files names this spec: "(fork-ready-builds M10; signed-build-policy M6)".

### 4.7 The warning (M12, T9)

Printed once the build has succeeded, after the output of the last task and directly before Gradle's
`BUILD SUCCESSFUL` line, at `warn`, exactly:

```
==============================================================================
==  WARNING: This APK is signed with a debug key of this build environment. ==
==  Use it in an emulator only, never on a real phone. The key can change,  ==
==  for example on another computer. Later builds then install as a new     ==
==  app, and this one can never be updated again; uninstalling it           ==
==  deletes all its passkeys and codes for good.                            ==
==============================================================================
```

Not printed when `packageDebug` did not run (for example `testDebugUnitTest` or `lintDebug` alone), when the build
failed, or for a `Listed` or release build.

### 4.8 Facts to verify first (T17)

| Fact | If it does not hold |
|---|---|
| AGP's `debug` signing configuration has `storeFile`, `storePassword` and `keyAlias` set at configuration time, also when the file does not exist yet | read them from AGP's documented defaults through the AGP API that exposes them; never literals. If none exists, stop and ask the maintainer |
| `validateSigningDebug` creates the missing default keystore and needs no compile task | find the AGP task that creates it; if creation needs a full build, stop and ask the maintainer |
| `onVariants` can set `applicationId`, a resValue and `buildConfigFields` of the debug variant | stop and ask the maintainer |
| disabling tasks and the finalizer of §4.5 work with the configuration cache, and the second run reconfigures because the keystore is a declared input | stop and ask the maintainer |
| a dataflow action can be registered from `app/build.gradle.kts` and read a build service's flag | print the warning from `packageDebug`'s `doLast` instead, and record that it is printed before the build result |

## 5. Strings

### 5.1 Texts

| Key | English (`values/`, `values-en-rCA/`) | German (`values-de-rDE/`, binding, `values-de-rCH/`) |
|---|---|---|
| `app_privacy_open_source` (new) | KeltKey is open source, so anyone can change it and build their own version. | KeltKey ist Open Source: Jeder kann den Code ändern und eigene Versionen der App bauen. |
| `app_privacy_responsible` | This version is developed by %1$s. Contact: %2$s | Diese Version wird von %1$s entwickelt. Kontakt: %2$s |
| `app_privacy_stub` | KeltKey shows its privacy policy only in versions signed by a developer it recognizes. This version is not, so please ask whoever gave it to you for their privacy policy. | KeltKey zeigt die Datenschutzerklärung nur in Versionen, die von einem Entwickler signiert sind, den KeltKey kennt. Bei dieser Version ist das nicht der Fall. Bitte frag die Person oder Stelle, von der du sie hast, nach ihrer Datenschutzerklärung. |
| `app_privacy_stub_developer` (new) | If you built it yourself: check that the privacy policy matches your code and adjust it if needed, set your developer details, then add your signing certificate to app/\u2060signing-certificates. See FORKING.md. | Wenn du diese Version selbst gebaut hast: Prüfe, ob die Datenschutzerklärung zu deinem Code passt, und passe sie bei Bedarf an, trage deine Entwicklerangaben ein und füge dann dein Signaturzertifikat in app/\u2060signing-certificates hinzu. Siehe FORKING.md. |
| `info_build_key` (new) | %1$s, key %2$s | %1$s, Schlüssel %2$s |
| `app_privacy_updated` | Last updated: ‹implementation date› | Zuletzt aktualisiert: ‹implementation date› |

`values-en-rGB/` takes the English texts with "recognises". `values-de-rCH` writes „ss“ for „ß“ as everywhere in that
folder (none of the German texts above contains „ß“). The other 30 folders translate per `keltkey-i18n.md` (M5): the
form of address of the registry row; "version" is the copy of the app the user has, not a version number; "developer"
is whoever develops and signs that version, a person or an organisation, with no gendered form that depends on the
name; `app/signing-certificates` and `FORKING.md` stay as written. In every folder the path is written
`app/\u2060signing-certificates`: a WORD JOINER (U+2060, the escape `\u2060`) directly after the `/` and nowhere else.
Android may break a line after `/`; the joiner removes that break, so the path wraps only as a whole, and a path wider
than the line is still broken. `app_privacy_responsible` keeps signed-build-policy
M14's rules, including the seven rephrased folders' way of avoiding agreement with the name. `app_privacy_updated`
keeps each folder's date format.

### 5.2 Positions

`app_privacy_open_source` stands directly before `app_privacy_responsible`; `app_privacy_stub_developer` directly
after `app_privacy_stub`; `info_build_key` directly after `info_build_local`. All are translatable, referenced in code
and need no `tools:ignore`.

### 5.3 Constraints

`app_privacy_open_source`, `app_privacy_stub` and `app_privacy_stub_developer` hold no `%`, `<`, `@`, `://`, `www.`,
`.app` and no name (signed-build-policy M4). `app_privacy_stub_developer` holds `app/\u2060signing-certificates` and
no other `\u2060` (§5.1). `info_build_key` holds `%1$s` and `%2$s` once each.

### 5.4 Catalog (`i18n/TRANSLATION_KEYS.md`)

- `app_privacy_open_source` (new, before `app_privacy_responsible`): "First paragraph of the policy's *Developer*
  section and of the stub that replaces the policy (`app_privacy_stub`). States that KeltKey's source is open, so
  anyone may change it and build their own copy of the app. 'Version' = such a copy, not a version number. A
  statement, no address of the reader needed; 'anyone' without a gendered form."
- `app_privacy_responsible`: the English text of §5.1; the context of signed-build-policy §5.4 gains "Follows
  `app_privacy_open_source`; 'This version' = the copy of the app the user has."
- `app_privacy_stub`: the English text of §5.1; context: "Shown instead of the whole privacy policy in a version whose
  signing certificate KeltKey does not recognise, after `app_privacy_open_source` and before
  `app_privacy_stub_developer`. (1) KeltKey shows its policy only in versions signed by a developer it recognises;
  (2) this version is not; (3) a request to ask whoever gave the user this version for their privacy policy.
  'Developer' = whoever develops and signs a version, a person or an organisation. No legal role: no word for
  'responsible' or 'controller'. The giver may be a person or an organisation: no gendered pronoun ('their' = of the
  giver). Names nobody; no link, URL or address. Form of address as in the registry row."
- `app_privacy_stub_developer` (new, after `app_privacy_stub`): "Last paragraph of the stub, for a developer who
  built this version: three steps in this order (check and adjust the privacy policy, set the developer details,
  add the signing certificate), then a pointer to the file `FORKING.md`. `app/signing-certificates` and `FORKING.md`
  are a folder and a file name: never translated. The folder name is written `app/\u2060signing-certificates`: keep
  the `\u2060` (an invisible word joiner) directly after the `/` and add it nowhere else, so that the line does not
  break after `app/`. Instructions in the folder's imperative form."
- The *Columns* paragraph names `\u2060` next to `\u0020`: "`\u2060` for an invisible word joiner".
- `info_build_key` (new, after `info_build_local`): "Fills `%1$s` of `info_build` in a version signed with the
  default debug key. `%1$s` is the build's origin (`info_build_local`, or a pull request with its commit hash such as
  `keltauth/keltkey-android#5 (c06d0b2)`), `%2$s` the key hash, the first 7 characters of the signing key's fingerprint
  (`2a56d07`), never translated. 'key' = the signing key, not the commit."
- `app_privacy_updated`: the context names the new date and "Changed for fork-ready builds on the same date."
- The contexts that describe the stub, the *Developer* section or the build line name the new keys:
  `info_build` (`info_build_key` fills `%1$s`), `info_privacy_heading` and the four `app_privacy_notice_*` (the stub is
  `app_privacy_open_source`, `app_privacy_stub`, `app_privacy_stub_developer`), `app_privacy_responsible_heading`
  (followed by `app_privacy_open_source` and `app_privacy_responsible`).
- The count line grows by three translatable keys.

## 6. App

### 6.1 `PrivacyPolicy.kt` (T12)

- The *Developer* section's texts become `PolicyText(R.string.app_privacy_open_source)`,
  `PolicyText(R.string.app_privacy_responsible, developerArgs = true)`. `POLICY_TEXT_IDS` follows from
  `POLICY_SECTIONS`, so the comparison of app-privacy-policy T6 includes the new paragraph.
- The stub branch of `PrivacyPolicyBody` renders `app_privacy_open_source`, `app_privacy_stub` and
  `app_privacy_stub_developer` as three `PolicyTextLine`s in `bodyMedium`, in a `Column` with the policy's paragraph
  spacing. Nothing else changes in the branch (signed-build-policy T8).
- The KDoc names fork-ready-builds T12.

### 6.2 `InfoScreen.kt` (M13)

```kotlin
// The build line (signed-build-policy M18, M19; fork-ready-builds M13): the origin with the commit hash (‹chash7›),
// then, in a key-less build, the key hash (‹khash7›).
val origin = BuildConfig.BUILD_ID.ifEmpty { stringResource(R.string.info_build_local) }
val build = if (BuildConfig.SIGNING_KEY_ID.isEmpty()) origin
    else stringResource(R.string.info_build_key, origin, BuildConfig.SIGNING_KEY_ID)
Text(stringResource(R.string.info_build, build), …)   // style and colour unchanged
```

## 7. Workflow

### 7.1 `build-apk.yml` (M14, M15, T13)

- Job-level `env`: `EXTERNAL_PR: ${{ github.event_name == 'pull_request' && (github.event.pull_request.head.repo.full_name != github.repository || github.event.pull_request.user.login == 'dependabot[bot]') }}`,
  with a comment naming fork-ready-builds M15, T13, and `APPLICATION_ID: ${{ vars.APPLICATION_ID }}`.
- New step *Check the configuration*, before *Decode dev keystore*, `if: env.EXTERNAL_PR != 'true'`, runs
  `check-config.sh` with the four secrets and `DEVELOPER_NAME`, `DEVELOPER_EMAIL` in its `env:`.
- New step *Prepare the debug keystore*, `if: env.EXTERNAL_PR == 'true'`: `./gradlew prepareDebugKeystore`.
- *Build, test and lint* and *Check the signing certificate* are unchanged apart from `APPLICATION_ID` from the job.
- The `keltkey-dev-apk` upload gets `if: env.EXTERNAL_PR != 'true'`. The reports upload and *Remove dev keystore*
  stay `always()`.
- The comment "Configuration variables; empty on fork pull requests, which build all the same" becomes "…, which
  build key-less and upload no APK (fork-ready-builds M15)". Still no `pull_request_target`, no `${{ }}` in `run:`.

### 7.2 `check-config.sh` (T14)

`#!/usr/bin/env bash`, `set -euo pipefail`, executable, a header comment naming fork-ready-builds M14, T14. It checks
that `KELTKEY_DEV_KEYSTORE_BASE64`, `KELTKEY_DEV_KEYSTORE_PASSWORD`, `KELTKEY_DEV_KEY_ALIAS`,
`KELTKEY_DEV_KEY_PASSWORD`, `APPLICATION_ID`, `DEVELOPER_NAME` and `DEVELOPER_EMAIL` are set and not only whitespace.
Missing ones: one `::error::` naming all of them ("Missing repository configuration: ‹names›. See FORKING.md.") and
exit 1. It never prints a value. `decode-keystore.sh`'s notice for a missing secret becomes "…; this run builds
key-less (fork-ready-builds M15)."

### 7.3 `check-signing.sh` (M19, T15)

- New input `APPLICATION_ID`; the lists are `app/signing-certificates/$APPLICATION_ID/debug.txt` and `release.txt`.
- Without the dev keystore: "Signed with" reads "default debug key: a key-less build (fork-ready-builds M8), it has no
  certificate list"; the rows *On the debug list* and *Release list* read "—"; no list check; the notice reads
  "Key-less build; the APK shows the privacy policy stub."
- With the dev keystore every check of signed-build-policy §7.2 stays, with the new paths. Gradle has already failed
  an unlisted key (M9), so the debug-list check is a second safety net.

## 8. Documentation

- **`FORKING.md` (new)**, for developers starting a fork, in this order: (1) choose your app id and set
  `APPLICATION_ID`, locally and as a repository variable; (2) check the privacy policy against your code and your
  jurisdiction and adjust it in every language; (3) set `DEVELOPER_NAME` and `DEVELOPER_EMAIL`; (4) create your own
  keystore and back it up, never the default debug key; (5) add its fingerprint to
  `app/signing-certificates/‹your app id›/debug.txt` (the build prints it), with an empty `release.txt` until your
  first Play upload; (6) add the four keystore secrets and the three variables to your fork's GitHub Actions;
  (7) what to expect: the table of §2, the failure for an unlisted key, pull requests to upstream build key-less and
  upload no APK. It links to `TECHNICAL.md` for details.
- **`TECHNICAL.md`:**
  - *Dev and release builds*: the app ids and names of §2 instead of the fixed `app.keltkey.dev`; the CI bullet
    without "CI uses the default debug key"; the local bullet with `APPLICATION_ID`.
  - *Developer and signed builds*: the new stub texts, the folders of M10, `checkReleaseVariables`, the failure for
    an unlisted key, the table of §2, and that a listed certificate always comes from a keystore you create and back
    up, never the default debug key; a link to `FORKING.md`.
  - New section *Emulator*, after *Building*: create an AVD with a *Google Play* x86_64 image of API 34 or newer
    (Android Studio's Device Manager, or `sdkmanager`, `avdmanager create avd`, `emulator -avd …`); set a screen lock
    and enrol a fingerprint (`adb -e emu finger touch 1`); `./gradlew installDebug` (the first run on a new machine
    creates the debug keystore and stops, M11); turn KeltKey on under *Passwords, passkeys & accounts*. Limitations:
    the facts of M21; the emulator is for UI work and for checking that software keys are refused (the errors
    `error_software_key_refused` and `code_error_software`); everything with real keys needs a real phone (M17).
  - *Specs* table: `` | — | Fork-ready builds | `fork-ready-builds` | ``.
- **`README.md`**, *Privacy*: the stub sentence says "developer" instead of "publisher". The emulator sentence in
  *What you need* stays.
- **`TESTS.md`**: the summary and the short forms of checks 288–292.

## 9. Tests

| What | Kind | How |
|---|---|---|
| strings | unit, `PrivacyPolicyTest` | in `values/` and every registered folder: §5.3 for the three stub paragraphs and `info_build_key`; `app_privacy_responsible` as before; `shownKeys` gains `app_privacy_open_source` (55) |
| `BuildConfig` | unit, `BuildConfigTest` | `POLICY_CERTIFICATES` equals the normalised content of `signing-certificates/$APPLICATION_ID/debug.txt` when the `KELTKEY_DEV_*` variables are set, else `""`; `SIGNING_KEY_ID` is 7 lowercase hex characters exactly when they are not set, else `""`; `BUILD_ID` as before |
| catalog | unit, `TranslationCatalogTest` | unchanged; covers the new keys |
| build logic of §4 | Gradle runs | script and output under `.agents/tasks/fork-ready-builds/`: each row of §2 with `./gradlew --no-daemon help` or `assembleDebug` and `aapt2 dump badging` (app id, label); the first run without `debug.keystore` (a fresh `ANDROID_USER_HOME`) stops after the keystore exists, within seconds, without an APK; `prepareDebugKeystore` on a fresh `ANDROID_USER_HOME` succeeds; each failure message of §4.2, §4.3 and §4.6; the warning after `assembleDebug` key-less and its absence after `testDebugUnitTest` alone and for a listed build; `GITHUB_ACTIONS=true` with `PR_NUMBER` gives the pull request id and name |
| workflow scripts | local runs, `shellcheck` | `check-config.sh` with each required value missing; `check-signing.sh` against a key-less and a listed APK |
| CI | runs | acceptance criteria 12–14 |
| UI | device | §10 |

## 10. Device checks

`TESTS.md` checks **288–292**, written out in [device-test.md](device-test.md): a key-less build on the emulator
(288), software keys are refused on the emulator (289), the listed beta's *Developer* section (290), right to left
(291), two key-less builds side by side (292).
