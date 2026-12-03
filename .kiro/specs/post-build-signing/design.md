# KeltKey — Design: post-build signing

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [fork-ready-builds design](../fork-ready-builds/design.md) · [signed-build-policy design](../signed-build-policy/design.md) · [release-without-logging design](../release-without-logging/design.md) · [dependency-verification design](../dependency-verification/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M24**, its technical decisions **T1–T23**. Decisions of
earlier specs are always qualified with their spec folder name.

## 0. Decision log (authority)

### Maintainer decisions

| # | Decision | Overrules |
|---|---|---|
| M1 | **The dev key never reaches Gradle**, in CI and locally alike. Gradle's dev-key path is removed entirely: the `devKeystore` block, `signingConfigs.dev`, the own-key branch of the build kind, the `androiddebugkey` alias rule and every read of a `KELTKEY_DEV_*` variable. Gradle reads only AGP's public default debug keystore, and only for key-less builds. | **fork-ready-builds M8**, as far as a keystore with the alias `androiddebugkey` gives a key-less build; **fork-ready-builds M9**, as far as Gradle signs with an own key and fails for an unlisted one; **fork-ready-builds T1** and **T2**, as far as Gradle reads an own keystore and has an own-key and an unlisted build kind |
| M2 | **With `APPLICATION_ID` set, the `dev` build type has no signing configuration.** Gradle writes the unsigned developer build `‹APPLICATION_ID›.dev`, named *KeltKey Dev*, as `‹APPLICATION_ID›.dev-logging-unsigned.apk` or `‹APPLICATION_ID›.dev-nolog-unsigned.apk`; Android refuses to install it until it is signed. | **fork-ready-builds M7**, as far as a dev build without an own key ignores `APPLICATION_ID`; **release-without-logging M17**, as far as *KeltKey Dev* is a build signed with a listed key; **release-without-logging M27**, as far as every dev APK is named `‹application id›-logging.apk` or `-nolog.apk` |
| M3 | **Without `APPLICATION_ID`, dev builds stay key-less** as today: AGP's default debug key, `localhost.keltkey.k‹khash7›`, the stub, the warning, the first-run keystore creation. Release builds stay unsigned in Gradle. | **fork-ready-builds M11** and **T7**, as far as a dev build with `APPLICATION_ID` can be the first run |
| M4 | **One list per effective app id:** `app/signing-certificates/‹effective app id›/certificates.txt`, SHA-256 fingerprints in Play Console format, `#` comments allowed. The effective app id is `APPLICATION_ID` for the release build type and `‹APPLICATION_ID›.dev` for the dev build type, taken from the build type; there is no new variable. With `APPLICATION_ID` set and the folder missing, the build fails with a clear message. The compiled-in policy set is that list. | **fork-ready-builds M10** and **T8**, as far as each folder holds `debug.txt` and `release.txt`; **signed-build-policy M6** and **T1**, as far as the two lists are two files of one folder |
| M5 | **An empty list is allowed for both build types.** The build compiles in an empty set and the app shows the stub. For a dev build the signing steps then reject every key, and their message names the key's fingerprint, so a fork sees the line to add. The proof of an empty list is `‹full app id›=-`. | — |
| M6 | **A fingerprint on both `X/` and `X.dev/` fails every build**, offline. | **signed-build-policy T2**, as far as Gradle checks the separation of the two lists within one folder |
| M7 | **Upstream's lists move:** `app.keltkey/debug.txt` becomes `app.keltkey.dev/certificates.txt` with the dev key `19:DB:C6:2D:88:8A:C7:A2:FE:DD:DF:D7:9B:5E:78:BC:89:79:03:E2:E6:C5:A8:4D:AB:2D:5D:44:7E:07:78:6A`; `app.keltkey/release.txt` becomes `app.keltkey/certificates.txt`, empty until the first Play upload. | — |
| M8 | **No run-time refusal.** Release and dev builds keep the policy-or-stub decision of signed-build-policy M3. The signer is enforced only in the signing steps. | — |
| M9 | **The build line names the actual signer when the app shows the stub:** the Info page's build line adds the 7-character key hash of the certificate that signed the installed APK, with the existing string `info_build_key`. No string is added or changed. Key-less builds keep "local, key …". | **fork-ready-builds M13**, as far as only a key-less build's line names a key; **signed-build-policy M18**, as far as the build line is independent of the signature check |
| M10 | **A local signing helper, `docs/scripts/sign-dev-apk.sh`,** finds the unsigned dev APKs, derives the app id, signs with `apksigner sign` (passphrase from apksigner's own prompt or `--ks-pass stdin`, never on the command line; keystore file and alias from the non-secret `KELTKEY_DEV_KEYSTORE_FILE` and `KELTKEY_DEV_KEY_ALIAS`), checks exactly one signer whose fingerprint is on the build's list, deletes the signed output when the check fails, keeps the names `‹app id›-logging.apk` and `-nolog.apk`, signs with `--v4-signing-enabled false` and removes stale `.idsig` files. | — |
| M11 | **The shared run configurations sign:** the two *Phone, …* configurations become Shell Script configurations (before launch `assembleDev` with `LOGGING`, then sign and `adb -d install -r`); the four *Emulator, …* configurations sign before `docs/scripts/emulator-tee-bypass.sh --install`. The passphrase prompt runs in the Terminal tool window (`EXECUTE_IN_TERMINAL` true). Studio's plain *Run ▶* is for key-less builds only, as documented. This replaces the run configurations of #9 and #17 (no spec): the *Phone, …* configurations no longer run `installDev` on every connected device but install on the one USB phone, and the *Emulator, …* configurations run in the Terminal tool window instead of the Run tool window. | — |
| M12 | **A key-less CI pull request build is `localhost.keltkey.pr‹n›.k‹khash7›`**, still named *KeltKey PR #‹n›*. | **fork-ready-builds M8**, as far as its app id starts with `invalid.`; **release-without-logging M26**, as far as it lists `invalid.keltkey.pr‹N›.k‹khash7›` |
| M13 | **The `invalid.` namespace is dropped:** the release placeholder becomes `localhost.keltkey.unset`; only `localhost.` stays reserved for `APPLICATION_ID` and folder names. | **fork-ready-builds T4**, as far as `invalid.` is reserved; **fork-ready-builds T5**, as far as the placeholder is `invalid.keltkey.unset` |
| M14 | **The CI build jobs `build` and `build-nolog` reference no secret at all**, decode no keystore, build unsigned and upload the unsigned APK as an internal artifact with a short retention. `vars.APPLICATION_ID != ''` replaces the secret-derived flag `HAS_DEV_KEY`. | **dependency-verification M15**, as far as the build jobs get the secrets GitHub passes to the run; **dependency-verification M17**, **T10** and **T11**, as far as the flag `HAS_DEV_KEY` derives from the keystore secret and decides the build job's steps; **fork-ready-builds M15**, as far as a Dependabot pull request run that gets `vars` uploads an unsigned APK; **signed-build-policy T13**, as far as the build job uploads its APK without a signing check |
| M15 | **New signing jobs `sign` and `sign-nolog`** need their build job; no checkout, no Gradle, no cache; the only jobs with the four `KELTKEY_DEV_*` secrets; the runner's preinstalled build-tools 37.0.0 at a pinned path, failing if missing. Steps: download, decode the keystore to `$RUNNER_TEMP` with `umask 077`, `aapt2` app id check, the keystore's certificate on the build's list **before** signing, `zipalign -c`, `apksigner sign`, `apksigner verify --print-certs` (exactly one signer, the keystore's), `zipalign -c`, the job summary with today's content including the CN, upload under today's artifact names, remove the keystore always. Their logic is inline in the workflow, with a comment saying why. | **signed-build-policy M12** and **T11**, as far as the check is a script next to the workflow run in the build job; **signed-build-policy M13**, as far as the build job checks the signature; **signed-build-policy T12**, as far as the build-tools come from `BUILD_TOOLS_VERSION` and `sdkmanager`; **fork-ready-builds T15**, as far as `check-signing.sh` reads the lists; **release-without-logging T20**, as far as `check-signing.sh` reads `app/build/outputs/apk/dev/*.apk` |
| M16 | **A signing job skips cleanly only on `pull_request` runs** that lack the secrets. A push or `workflow_dispatch` run without all four `KELTKEY_DEV_*` secrets fails in the signing job and names the missing ones. | **fork-ready-builds M14** and **T14**, as far as the build job checks the keystore secrets |
| M17 | **`combine` needs the signing jobs.** Fork pull requests build key-less as today; Dependabot pull requests only need to build, and an unsigned artifact upload is fine. The verification canary stays. `check-config.sh`, `check-signing.sh` and `decode-keystore.sh` are reduced or removed, and `update-verification-metadata.sh` is updated as M24 says. | **release-without-logging M28**, as far as `combine` needs the build jobs; **dependency-verification M16**, as far as a maintainer-triggered run on a Dependabot pull request builds with the dev key (now only its signing job gets it); **dependency-verification T12**, as far as `check-config.sh` checks the secrets |
| M18 | **Proof of possession:** a read-only CI check without secrets on every pull request that changes `app/signing-certificates/**`. For each added, changed or deleted folder it derives the registrable domain of the reversed base app id (`.dev` stripped) with the bundled Public Suffix List, consistent with `PublicSuffixList.kt`, reads the DNS TXT record `_keltkey-signing.‹domain›` and, if none exists, `https://‹domain›/.well-known/keltkey-signing.txt`. The content is entries `‹full app id›=‹fingerprint›`, several allowed; `‹full app id›=-` means no certificates and is needed to delete a folder or for an empty list. The folder's resulting `certificates.txt` must equal the published set exactly. | — |
| M19 | **The proof is checked only at pull request time;** owners may remove the records after the merge; there is no periodic re-check. The check is not a security boundary, because a pull request runs its own version of the workflow; the maintainer's review is. | — |
| M20 | **This change's own proof:** the maintainer publishes the TXT record for `keltkey.app`. When the check is ready, the implementation pauses, sends the maintainer the exact TXT content, and lets the check run for real after the confirmation. | — |
| M21 | **Documentation:** `FORKING.md` (a real build needs a domain and the TXT proof; key-less local builds need nothing; the helper), `TECHNICAL.md` (signing, CI jobs, lists, proof, run configurations, with no contradiction left), `README.md` only where it describes signing or installation, `.env.example` (the `KELTKEY_DEV_*` variables feed only the helper and CI; no password for Gradle), `.kiro/steering/keltkey-build-env.md`. | — |
| M22 | **This spec folder** with its four files and this decision log, written and reviewed before the implementation; one row in `TECHNICAL.md`'s *Specs* table; the manual checks continue the global numbering at **353**. | — |
| M23 | **The proof domain is the domain the app id names.** The proof answers whether the owner of an app id controls the DNS domain that app id names. Every `_` of the reversed base app id becomes `-` before the Public Suffix List lookup, so `com.my_site.keltkey` names `my-site.com` and `xn__…` labels name `xn--…` labels; the mapping is unambiguous because a host name cannot contain `_`. | — |
| M24 | **No protection by variable name, and no password variable outside CI.** A check by name gives false security, because a secret in any other variable would get through. So: Gradle code (`app/`, `buildSrc/`, `settings.gradle.kts`, `build.gradle.kts`, the init scripts) names no `KELTKEY_DEV_*` variable at all, neither reads nor checks one, and no Gradle check fails because one is set. `update-verification-metadata.sh` drops the four `KELTKEY_DEV_*` names from its `unset` line and keeps unsetting the build inputs it controls (`APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL`, `LOGGING`, `PR_NUMBER`, `PR_HEAD_SHA`). The helper reads no password variable and warns about none; it takes only the non-secret keystore path and alias. `KELTKEY_DEV_KEYSTORE_PASSWORD`, `KELTKEY_DEV_KEY_PASSWORD` and `KELTKEY_DEV_KEYSTORE_BASE64` appear only as the secret names of the CI signing jobs: in the jobs `sign` and `sign-nolog`, and where `FORKING.md` and `TECHNICAL.md` tell how to create those repository secrets (their lists of secrets and the `base64` comment of `TECHNICAL.md`'s keytool block). `.env.example` has no password line. `TECHNICAL.md` and `FORKING.md` say that the passphrase is typed at the helper's prompt or piped through standard input and is never stored in `.env` or the shell environment. There is no migration note: the repository is still private, and nobody else has the old setup. | **dependency-verification T2**, as far as the build variables its generation unsets include the four `KELTKEY_DEV_*` names (its §5.1 step 3) |

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **The app id and list rules are pure Kotlin in `buildSrc`**, `AppIds.kt` and `SigningCertificates.kt` in `app.keltkey.buildlogic`, JDK and stdlib only, compiled into the app's unit tests like `LicenseFiles.kt` and tested by `AppIdsTest` and `SigningCertificatesTest`. `app/build.gradle.kts` reads the files and the keystore and turns `CertificateListException` into `GradleException`. | — | §3.1 |
| T2 | **The build kind is `Pending`, `KeyLess(khash7)` or `Developer(applicationId)`**, decided once at configuration: `Developer` exactly when `APPLICATION_ID` is set (its `applicationId` is null when the value is invalid); otherwise the default debug keystore decides between `Pending` and `KeyLess` as today. | **fork-ready-builds T2** (with M1) | §3.2 |
| T3 | **Two variable checks are tasks.** The new `checkDevVariables`, a dependency of `preDevBuild`, fails a dev build when `APPLICATION_ID` is invalid or `‹APPLICATION_ID›.dev/` is missing. `checkReleaseVariables` also fails when `‹APPLICATION_ID›/` is missing. Configuration and `help` never fail for them. | **fork-ready-builds M7**, as far as an invalid `APPLICATION_ID` fails an own-key dev build at configuration | §3.3 |
| T4 | **Every list folder is checked at configuration in every build:** a folder named after a valid app id holding `certificates.txt` and nothing else but entries starting with `.`; the line rules of today; the `X/`–`X.dev/` overlap of M6. | — | §3.4 |
| T5 | **`prepareDebugKeystore` succeeds without doing anything for a `Developer` build;** it and `stopAfterKeystore` depend on `validateSigningDev` only for key-less builds, because AGP creates no `validateSigningDev` for an unsigned variant. | **fork-ready-builds M11**, as far as `prepareDebugKeystore` always runs AGP's signing validation | §3.5 |
| T6 | **The developer variables' log line is at `warn`** when exactly one is set or `APPLICATION_ID` is set. | **signed-build-policy T16**, as far as the dev keystore decides the level | §3.2 |
| T7 | **`BuildConfig` keeps its fields.** A `Developer` build has `POLICY_CERTIFICATES` = its `.dev` list and `SIGNING_KEY_ID` = `""`; a key-less build has `""` and ‹khash7›; a release build has its list. | **fork-ready-builds T10**, as far as `SIGNING_KEY_ID` is empty only for an own key | §3.6 |
| T8 | **The build line's key is one pure function**, `buildLineKey` in `verification/BuildKey.kt`, fed by a lazy `AppContainer.buildLineKey` that reads the own signer with `PackageManager.getPackageInfo(…, GET_SIGNING_CERTIFICATES)` only when the app shows the stub, with the single-signer rule of `singleSignerSha256`; `InfoScreen` gets the result as a parameter. | — | §4 |
| T9 | **The helper** is POSIX `sh`, finds the SDK through a new shared `docs/scripts/sdk-tools.sh` (also used by `emulator-tee-bypass.sh`), takes `KELTKEY_DEV_KEYSTORE_FILE` and `KELTKEY_DEV_KEY_ALIAS` from the environment or else from `.env`, and reads no password variable (M24). Without APK arguments it takes the one APK that `app/build/outputs/apk/dev/output-metadata.json` names, the output of the last `assembleDev`, and deletes every other APK and `.idsig` in that folder. It signs once per APK and verifies afterwards, so the passphrase is asked once per APK, and a trap deletes a partial output. | — | §5 |
| T10 | **The helper's test** `docs/scripts/sign-dev-apk-test.sh` runs with stub `apksigner`, `zipalign`, `aapt2` and `adb` in a temporary SDK; the job `build` runs it before Gradle. | — | §10.3 |
| T11 | **The six run configurations** are `ShConfigurationType` with `SCRIPT_PATH` `$PROJECT_DIR$/docs/scripts/sign-dev-apk.sh`, `EXECUTE_IN_TERMINAL` true, interpreter `/bin/sh` and the before-launch Gradle task `assembleDev` with `LOGGING`; options `--phone`, `--emulator set` or `--emulator remove`. | — | §6.1 |
| T12 | **`emulator-tee-bypass.sh`** matches `localhost.keltkey.pr‹n›.k‹khash7›`, takes every folder ending in `.dev` as a developer build id, finds `adb` through `sdk-tools.sh`, and points to the helper when the dev folder holds only an unsigned APK. | — | §6.2 |
| T13 | **The build jobs** upload `app/build/outputs/apk/dev/*-unsigned.apk` as `keltkey-dev-logging-unsigned` or `keltkey-dev-nolog-unsigned`, `retention-days: 1`, when `APPLICATION_ID` is set; *Check the configuration* runs when the run is not a pull request or `APPLICATION_ID` is set. | **dependency-verification T10** (with M14) | §7.1 |
| T14 | **One step list for both signing jobs**, a YAML anchor on `sign`'s `steps` aliased by `sign-nolog`; the jobs differ only in `needs` and the job-level `VARIANT`. Each secret is in the `env` of only the steps that use it. The lists come from the run's commit through the contents API (`gh api` with `contents: read`), never from the build job's artifact. | — | §7.2 |
| T15 | **Signing flags** in both signing steps: `--v1-signing-enabled false --v2-signing-enabled true --v3-signing-enabled true --v4-signing-enabled false --alignment-preserved`; alignment is checked with `zipalign -c -P 16 -v 4` before and after. | — | §5.2, §7.2 |
| T16 | **`check-config.sh`** checks only `APPLICATION_ID`, `DEVELOPER_NAME` and `DEVELOPER_EMAIL`; `check-signing.sh` and `decode-keystore.sh` are deleted. | — | §7.4 |
| T17 | **The proof check is a new workflow `.github/workflows/signing-certificates.yml`** with one job *proof of possession* on `pull_request` filtered to `app/signing-certificates/**` and the check's own files; `permissions: {}` at the top, `contents: read` on the job; it checks out the merge commit with `fetch-depth: 2` and compares it with its first parent. | — | §8.1 |
| T18 | **The proof script `.github/workflows/check-signing-proof.py`** is Python 3.8+ with the standard library; it reads DNS with `dig` and the file with `urllib`, both behind injectable functions. | — | §8.2–§8.6 |
| T19 | **The script's Public Suffix List matcher** implements the same formal algorithm as `PublicSuffixList.kt` on the bundled `public_suffix_list.dat`, including its conversion of every rule label to the ASCII form (Python's stdlib `idna` codec, IDNA 2003 like `java.net.IDN`; a rule that does not convert is skipped, as in `PublicSuffixList.kt`). The registrable domain is the longest public-suffix suffix plus one label. | — | §8.3 |
| T20 | **The proof test `.github/workflows/check-signing-proof-test.py`** (`unittest`) runs in the job before the check and by hand. | — | §10.4 |
| T21 | **Documentation** as §11. | — | §11 |
| T22 | **Facts to verify first** (task 1): §13. | — | §13 |
| T23 | **Gradle's APK checks read only the APKs of the build's `output-metadata.json`**: `CheckReleaseNoLogging` and `CheckNoPublicSuffixAsset` load the APK directory with `variant.artifacts.getBuiltArtifactsLoader()`, so a signed copy or a partial file next to Gradle's output is never opened. | **okhttp T8**, as far as `CheckNoPublicSuffixAsset` opens every APK of its directory; **release-without-logging T5**, as far as `checkDevNoLogging` takes `app/build/outputs/apk/dev/*.apk` | §3.7 |

## 1. Overview

Gradle builds; a separate step signs. With `APPLICATION_ID` set, `assembleDev` produces an unsigned
`‹APPLICATION_ID›.dev-…-unsigned.apk` whose `BuildConfig.POLICY_CERTIFICATES` holds the list of
`app/signing-certificates/‹APPLICATION_ID›.dev/`. The signing step, a CI job or the local helper, signs it with
`apksigner` and refuses to leave behind an APK whose signer is not on that list. Without `APPLICATION_ID` nothing
changes: Gradle signs with the default debug key, and the result is key-less.

```
APPLICATION_ID set                          APPLICATION_ID unset
Gradle ──► ‹id›.dev-logging-unsigned.apk    Gradle ──► localhost.keltkey.k‹khash7›-logging.apk (debug key)
   │  (no key, not installable)                  │
   ▼                                             ▼
sign job (CI) / sign-dev-apk.sh (local)     adb install / emulator script (as today)
   │  key on ‹id›.dev list? sign, verify
   ▼
‹id›.dev-logging.apk ──► artifact / adb -d install -r / emulator script
```

At run time the app still decides between policy and stub with `hasSigningCertificate` (signed-build-policy M3).
There is no refusal (M8). The build line shows the actual signer whenever the stub is shown (M9).

A new pull request check, *proof of possession*, makes changes to the lists depend on a record the app id's domain
owner published.

Technology: Gradle Kotlin DSL and `buildSrc` Kotlin (AGP 9.5.3, Gradle 9.9.2), Kotlin for the app, POSIX `sh` for the
helper and its test, Bash for the inline CI steps, Python 3.8+ standard library and `dig` for the proof check, the SDK's
build-tools 37.0.0 (`apksigner`, `zipalign`, `aapt2`) and the JDK's `keytool`. No new dependency.

## 2. Files

| File | Change |
|---|---|
| `buildSrc/src/main/kotlin/app/keltkey/buildlogic/AppIds.kt` | new (§3.1) |
| `buildSrc/src/main/kotlin/app/keltkey/buildlogic/SigningCertificates.kt` | new (§3.1, §3.4) |
| `app/build.gradle.kts` | dev-key path removed; build kind, checks, per-variant values, the APK checks' input (§3) |
| `app/signing-certificates/app.keltkey/{debug,release}.txt` | deleted |
| `app/signing-certificates/app.keltkey/certificates.txt`, `app.keltkey.dev/certificates.txt` | new (§3.4) |
| `app/src/test/java/app/keltkey/buildlogic/AppIdsTest.kt`, `SigningCertificatesTest.kt` | new (§10.1) |
| `app/src/test/java/app/keltkey/BuildConfigTest.kt` | developer build instead of own key (§10.1) |
| `app/src/main/java/app/keltkey/verification/BuildKey.kt` | new (§4) |
| `app/src/test/java/app/keltkey/verification/BuildKeyTest.kt` | new (§10.2) |
| `app/src/main/java/app/keltkey/AppContainer.kt`, `ui/MainActivity.kt`, `ui/onboarding/InfoScreen.kt` | build line key (§4) |
| `docs/scripts/sign-dev-apk.sh`, `sdk-tools.sh`, `sign-dev-apk-test.sh` | new (§5, §10.3) |
| `docs/scripts/emulator-tee-bypass.sh` | ids, `adb` lookup, unsigned hint (§6.2) |
| `docs/scripts/update-verification-metadata.sh` | `unset` line without the `KELTKEY_DEV_*` names (§7.4) |
| `.run/Phone, with logging.run.xml`, `.run/Phone, without logging.run.xml`, the four `.run/Emulator, ….run.xml` | Shell configurations calling the helper (§6.1) |
| `.github/workflows/build-apk.yml` | build jobs without secrets, signing jobs (§7) |
| `.github/workflows/check-config.sh` | variables only (§7.4) |
| `.github/workflows/check-signing.sh`, `decode-keystore.sh` | deleted |
| `.github/workflows/signing-certificates.yml`, `check-signing-proof.py`, `check-signing-proof-test.py` | new (§8, §10.4) |
| `TECHNICAL.md`, `FORKING.md`, `.env.example`, `.kiro/steering/keltkey-build-env.md`, `TESTS.md`, `i18n/TRANSLATION_KEYS.md`, `tools/test-apps/README.md` | §11 |

`README.md` stays unchanged: its *Getting KeltKey* steps name the artifact `keltkey-dev-nolog-apk`, the file
`app.keltkey.dev-nolog.apk` and `adb install -r` with the same key, and all three stay as they are.

## 3. Gradle

### 3.1 Pure build logic in `buildSrc` (T1)

`AppIds.kt`:

```kotlin
val APP_ID_PATTERN = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")
const val APP_ID_RULE = "two or more segments, each starting with a letter, only letters, digits and _."
const val RESERVED_RULE = "may not start with localhost.; those are the app ids of key-less builds."
const val RELEASE_PLACEHOLDER = "localhost.keltkey.unset"

/** null, or "APPLICATION_ID ‹v› is not an app id: ‹rule›" / "APPLICATION_ID may not start with localhost.; …". */
fun appIdProblem(value: String): String?
/** The same rules for a list folder's name: null, APP_ID_RULE or "it ‹RESERVED_RULE›". */
fun folderNameProblem(value: String): String?
/** localhost.keltkey.pr‹n›.k‹khash7› when prNumber is not null, else localhost.keltkey.k‹khash7› (M12). */
fun keyLessApplicationId(khash7: String, prNumber: String?): String
/** "‹product› PR #‹n›" or "‹product› ‹khash7›". */
fun keyLessAppName(productName: String, khash7: String, prNumber: String?): String
```

Only `localhost.` is reserved (M13). The caller passes `prNumber` only when `GITHUB_ACTIONS` is `true`; the build id
code validates it as today (signed-build-policy T19).

`SigningCertificates.kt`:

```kotlin
class CertificateListException(message: String) : Exception(message)

/** One entry of app/signing-certificates/: its name, whether it is a folder, the names of its children that do not
 *  start with ".", and the text of its certificates.txt (null if absent). */
class CertificateFolder(val name: String, val isDirectory: Boolean, val children: List<String>, val certificates: String?)

/** The Play Console fingerprints of one file, in file order; throws on a malformed or repeated line. */
fun parseCertificateList(path: String, text: String): List<String>
/** Every folder validated (T4), sorted by name: folder name → its fingerprints. Throws on the first problem. */
fun readCertificateFolders(entries: List<CertificateFolder>): Map<String, List<String>>
/** The message of a missing folder for the dev or release build type of applicationId, or null (T3). */
fun missingDevFolder(applicationId: String, folders: Map<String, List<String>>): String?
fun missingReleaseFolder(applicationId: String, folders: Map<String, List<String>>): String?
/** Lowercase hex without colons, comma-joined (signed-build-policy T3). */
fun normalised(list: List<String>): String
```

`app/build.gradle.kts` builds the `CertificateFolder` list from `layout.projectDirectory.dir("signing-certificates")`
(entries starting with `.` skipped, as today) and reads every `certificates.txt` with `providers.fileContents(…)`, so
the files stay declared configuration inputs. It catches `CertificateListException` and throws
`GradleException(e.message)`. `appIdPattern`, `appIdRule`, `reservedRule`, `appIdProblem`, `folderNameProblem`,
`certificateList`, `certificateEntries`, `certificateLists` and `normalised` leave the build script.

### 3.2 Variables and the build kind (T2, T6)

Removed: `devKeystore`, `devKeystoreMissing`, `useDevKeystore`, `devKeystoreBytes`, the `signingConfigs { … }` block,
the `else` branch of `buildKind`, the alias rule and the line "APPLICATION_ID is ignored by the debug build …".
`certificateSha256`, `khash7` and `playConsoleFormat` stay for the default debug keystore; `playConsoleFormat` is
removed if nothing else uses it. Afterwards no Gradle file (`app/`, `buildSrc/`, `settings.gradle.kts`,
`build.gradle.kts`, `docs/scripts/aapt2-all-os.init.gradle.kts`) names a `KELTKEY_DEV_*` variable, and no check
looks for one (M24).

```kotlin
val applicationIdVariable: String? = buildVariable("APPLICATION_ID")
val applicationIdProblem: String? = applicationIdVariable?.let(::appIdProblem)
val validApplicationId: String? = applicationIdVariable?.takeIf { applicationIdProblem == null }

sealed interface BuildKind {
    object Pending : BuildKind                                     // key-less, debug.keystore missing
    data class KeyLess(val khash7: String) : BuildKind              // M3
    data class Developer(val applicationId: String?) : BuildKind    // M2; null: APPLICATION_ID invalid (T3)
}
val buildKind: BuildKind = if (applicationIdVariable != null) {
    BuildKind.Developer(validApplicationId)                         // reads no keystore (M1)
} else {
    // as today: AGP's debug signing configuration names the default debug keystore; no file → Pending
}
```

The developer variables' message keeps its text; its level is `warn` when `developerMissing.size == 1 ||
applicationIdVariable != null`, else `lifecycle` (T6).

In `buildTypes.create("dev")`, after `initWith(getByName("debug"))`: `if (applicationIdVariable != null)
signingConfig = null`. The `release` build type is unchanged. `defaultConfig.applicationId = validApplicationId ?:
RELEASE_PLACEHOLDER` (M13).

### 3.3 The variable checks (T3)

```kotlin
val checkDevVariables = tasks.register("checkDevVariables") {
    group = "verification"
    description = "Fails a dev build whose APPLICATION_ID is invalid or has no app/signing-certificates/‹id›.dev/ " +
        "(post-build-signing M4, T3)."
    val problem = when {
        applicationIdVariable == null -> null
        applicationIdProblem != null -> applicationIdProblem
        else -> missingDevFolder(validApplicationId!!, certificateLists)
    }
    doLast { problem?.let { throw GradleException(it) } }
}
tasks.named { it == "preDevBuild" }.configureEach { dependsOn(checkDevVariables) }
```

`checkReleaseVariables` adds `validApplicationId?.let { missingReleaseFolder(it, certificateLists) }` to its problems,
after the invalid-value text, so one message names everything. The messages:

- "APPLICATION_ID is ‹id›, so this dev build is ‹id›.dev, but app/signing-certificates/‹id›.dev/ does not exist. Create
  it with certificates.txt (see FORKING.md)."
- "APPLICATION_ID is ‹id›, but app/signing-certificates/‹id›/ does not exist. Create it with certificates.txt (see
  FORKING.md)." (inside the release check's message)

An empty but existing list passes both (M5). The dev build type of an invalid `APPLICATION_ID` gets the app id
`RELEASE_PLACEHOLDER`, which no dev task packages, because `checkDevVariables` fails first. `help`, `tasks` and an
Android Studio sync never fail for these reasons; `assembleDev`, `testDevDebugUnitTest` and `lintDevDebug` do (§13 F3).

### 3.4 The lists (T4, M4–M7)

`readCertificateFolders` checks, in folder-name order, and throws the first problem:

1. Not a folder: "app/signing-certificates/‹name› must be a folder named after an app id, holding certificates.txt."
2. `folderNameProblem(name)`: "app/signing-certificates/‹name› is not named after an app id: ‹rule›"
3. No `certificates.txt`: "app/signing-certificates/‹name›/certificates.txt is missing."
4. Another child: "app/signing-certificates/‹name› holds ‹child›; a list folder holds only certificates.txt. The
   lists of ‹base›.dev and ‹base› are two folders (see FORKING.md)."
5. A line, trimmed, that is neither empty, nor a `#` comment, nor a fingerprint in Play Console format:
   "app/signing-certificates/‹name›/certificates.txt line ‹n› is not a SHA-256 fingerprint in Play Console format
   (AA:BB:…, 32 bytes)."; a repeated fingerprint: "… line ‹n› repeats line ‹m›."
6. For every folder `X` with a folder `X.dev`, the first fingerprint on both: "‹fingerprint› is on both
   app/signing-certificates/‹X›/certificates.txt and app/signing-certificates/‹X›.dev/certificates.txt; a certificate
   belongs to one build type (signed-build-policy M6)." (M6)

A fingerprint may be in several folders otherwise. A folder `X.dev` without `X`, and the reverse, are valid.

The new files (M7):

```
# app/signing-certificates/app.keltkey.dev/certificates.txt
# SHA-256 fingerprints of the signing certificates whose builds of app.keltkey.dev show the privacy policy
# (post-build-signing M4). One per line in Play Console format: 32 uppercase hex bytes separated by colons.
# Lines starting with # are comments. A change needs the proof of possession (FORKING.md).
# Dev keystore of keltauth/keltkey-android, created 2026-12-02.
19:DB:C6:2D:88:8A:C7:A2:FE:DD:DF:D7:9B:5E:78:BC:89:79:03:E2:E6:C5:A8:4D:AB:2D:5D:44:7E:07:78:6A
```

`app.keltkey/certificates.txt` has the same three header lines for `app.keltkey` and "# Empty until the first Play
upload; see TECHNICAL.md, Release procedure (Google Play)." and no fingerprint.

### 3.5 The first run (T5)

`pending = buildKind is BuildKind.Pending`, as today. `prepareDebugKeystore` depends on `validateSigningDev` unless
`buildKind is BuildKind.Developer`; then it only logs at `lifecycle` "APPLICATION_ID is set, so the dev build is
unsigned and needs no debug keystore." and succeeds. `stopAfterKeystore` gets its `dependsOn("validateSigningDev")`
under the same condition. AGP 9.5.3 creates no `validateSigningDev` and no `installDev` for the unsigned dev variant
(§13 F1), so neither task may name them for a developer build.

### 3.6 Per-variant values (T7)

`onVariants`, dev build type:

| Kind | `applicationId` | `app_name` | `POLICY_CERTIFICATES` | `SIGNING_KEY_ID` | Output file |
|---|---|---|---|---|---|
| `KeyLess(h)` | `keyLessApplicationId(h, pr)` | `keyLessAppName(…)` | `""` | `h` | `‹id›-logging.apk` / `-nolog.apk` |
| `Pending` | `localhost.keltkey.pending` | `productName` | `""` | `""` | as above |
| `Developer(id)` | `‹id›.dev`, or `RELEASE_PLACEHOLDER` when `id` is null | `"$productName Dev"` | `normalised(lists["‹id›.dev"].orEmpty())` | `""` | `‹id›-logging-unsigned.apk` / `-nolog-unsigned.apk` |

`pr` is `prNumber` when `githubActions`, else null. Release build type: `POLICY_CERTIFICATES =
normalised(lists[validApplicationId].orEmpty())`, `SIGNING_KEY_ID = ""`, as today. The output file name is set with
`output.outputFileName` from `variant.applicationId`, adding `-unsigned` for a developer build. `LOGGING` and the
key-less warning (`keltkeyKeyLess = buildKind is BuildKind.KeyLess`) are unchanged.

### 3.7 The APK checks' input (T23)

The helper writes its signed output into `app/build/outputs/apk/dev/`, the `SingleArtifact.APK` directory that
`checkDevNoLogging` and `checkDevAssets` read. Today both open every `*.apk` there, so a signed copy, or a partial file
an interrupted helper run left, is opened by the next build whose `packageDev` is up to date (a non-zip file there
fails `checkDevAssets` with `ZipException`). Both task classes get

```kotlin
@get:Internal abstract val builtArtifactsLoader: Property<BuiltArtifactsLoader>
```

and replace the `listFiles` line with

```kotlin
val apks = builtArtifactsLoader.get().load(apkDirectory.get())?.elements.orEmpty().map { File(it.outputFile) }
    .sortedBy { it.name }
if (apks.isEmpty()) throw GradleException("$name: no APK in the output-metadata.json of ${apkDirectory.get().asFile}")
```

Each `onVariants` block sets `builtArtifactsLoader.set(variant.artifacts.getBuiltArtifactsLoader())` next to
`apkDirectory`, for all four instances. `apkDirectory` stays the `@InputFiles` input, so a new file in the folder only
makes the check run again; it is never opened. The release instances get the same code; their folder holds nothing but
Gradle's output. The import is `com.android.build.api.variant.BuiltArtifactsLoader` (§13 F9).

## 4. The build line (M9, T8)

`app/src/main/java/app/keltkey/verification/BuildKey.kt`:

```kotlin
/** ‹khash7› of a DER-encoded certificate: lowercase SHA-256, first 7 hex characters (fork-ready-builds T3). */
fun keyHash(certificate: ByteArray): String

/**
 * The key hash the build line shows, or null for none (post-build-signing M9): with the stub, the actual signer's
 * hash, or the compiled-in SIGNING_KEY_ID when [signer] returns null (none when that is empty); with the policy, none,
 * so the line is the origin alone. [signer] is called only for the stub.
 */
fun buildLineKey(access: PolicyAccess, compiledKeyId: String, signer: () -> ByteArray?): String? =
    when (access) {
        is PolicyAccess.Stub -> signer()?.let(::keyHash) ?: compiledKeyId.ifEmpty { null }
        is PolicyAccess.Policy -> null
    }
```

`AppContainer`:

```kotlin
/** The build line's key hash, once per process (post-build-signing M9, T8). */
val buildLineKey: String? by lazy { buildLineKey(policyAccess, BuildConfig.SIGNING_KEY_ID, ::ownSigner) }

/** The installed APK's certificate when it has exactly one current signer (singleSignerSha256's rule), else null. */
private fun ownSigner(): ByteArray? = try {
    val info = appContext.packageManager.getPackageInfo(
        appContext.packageName,
        PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
    ).signingInfo
    val signers = info?.apkContentsSigners
    if (info == null || info.hasMultipleSigners() || signers == null || signers.size != 1) null else signers[0].toByteArray()
} catch (e: Exception) {
    Log.w(TAG, "BuildKey: own signer not readable", e)
    null
}
```

`MainActivity` passes `buildLineKey = appContainer.buildLineKey` next to `policyAccess`. `InfoScreen` gets the
parameter `buildLineKey: String?` and replaces the `SIGNING_KEY_ID` test:

```kotlin
val build = buildLineKey?.let { stringResource(R.string.info_build_key, origin, it) } ?: origin
```

The comment above it names post-build-signing M9. Results: a key-less build signed by Gradle shows its own ‹khash7›,
as today. A key-less build re-signed with another key shows the actual key. A developer or release build signed with a
listed key shows the policy and no key. One signed with an unlisted key, or with any key while its list is empty,
shows "Build: ‹origin›, key ‹khash7 of the actual signer›". `getPackageInfo` is called at most once per process, on
the main thread when the Info page first composes; it is a local binder call.

## 5. The local signing helper (M10, T9, T15)

### 5.1 Interface

```
docs/scripts/sign-dev-apk.sh [--phone | --emulator set|remove]
docs/scripts/sign-dev-apk.sh APK …
```

- **Build mode** (no APK argument, with or without `--phone` or `--emulator`): the input is the one APK that
  `app/build/outputs/apk/dev/output-metadata.json` names, the output of the last `assembleDev`. AGP rewrites that file
  on every packaging, so an older APK in the folder is never taken for the current build. If that APK is an unsigned
  developer build, the helper signs it; if it is a key-less build, the helper passes it through unsigned (§5.2 step 2).
- **File mode** (one or more APK arguments, no option): it signs each named `‹app id›-logging-unsigned.apk` or
  `‹app id›-nolog-unsigned.apk`, for example an unsigned CI artifact, and writes the output next to it. `--phone` and
  `--emulator` cannot be combined with APK arguments, because the emulator script installs from the dev folder.
- `--phone`: then `adb -d install -r ‹APK›`, on the single phone connected by USB.
- `--emulator ACTION`: then `docs/scripts/emulator-tee-bypass.sh --install ACTION`.
- Inputs: `KELTKEY_DEV_KEYSTORE_FILE` and `KELTKEY_DEV_KEY_ALIAS`, each from the environment, else from a line
  `NAME=value` (optionally prefixed by `export `, value optionally in single or double quotes) of the repository's
  `.env`. The helper reads no other value from `.env` and no password variable; the passphrase comes only from
  apksigner's prompt or standard input (M24).
- Exit status: 0 done, 1 failed or interrupted, 2 usage.

`docs/scripts/sdk-tools.sh` is sourced by the helper and by `emulator-tee-bypass.sh`. It defines `find_sdk` (the
order of today's `find_adb`: `$ANDROID_HOME`, `sdk.dir` of `local.properties`, `~/Library/Android/sdk`,
`~/Android/Sdk`), `find_adb` (the SDK's `platform-tools/adb`, then `PATH`, with today's failure text) and
`find_build_tools` (the SDK's `build-tools/37.0.0`, the version of `BUILD_TOOLS_VERSION` in CI; it fails with
"build-tools 37.0.0 not found in ‹sdk›. Install it: sdkmanager \"build-tools;37.0.0\"").

### 5.2 Algorithm

1. Parse the arguments. An unknown option, `--emulator` without `set` or `remove`, or an option together with an APK
   argument is a usage error (exit 2).
2. **Inputs.** File mode: the arguments, each an existing file. Build mode:
   1. `app/build/outputs/apk/dev/output-metadata.json` must exist; otherwise fail with "No dev build in
      app/build/outputs/apk/dev. Build one with ./gradlew assembleDev (with APPLICATION_ID set for a developer
      build)."
   2. Its `"outputFile"` values (`sed -n 's/.*"outputFile": *"\([^"]*\)".*/\1/p'`) must be exactly one name, and that
      file must exist in the folder; otherwise fail with "app/build/outputs/apk/dev/output-metadata.json does not name
      exactly one existing APK; build again with ./gradlew assembleDev."
   3. Delete every other `*.apk` and every `*.idsig` in the folder (stale signed outputs, stale unsigned or key-less
      APKs of an earlier build, partial files), so the emulator script finds exactly one installable APK.
   4. If the name is `localhost.keltkey.*-logging.apk` or `localhost.keltkey.*-nolog.apk` (a key-less build):
      without an option, print "Key-less build ‹file› is signed by Gradle; nothing to sign." and exit 0; with
      `--phone` or `--emulator`, print "Key-less build ‹file›: nothing to sign." and go to step 6 with that file.
   5. If the name does not end in `-unsigned.apk`: fail with "‹file› is neither an unsigned developer build nor a
      key-less build."
3. **Variables and tools.** Find the build tools (`find_build_tools`); require `KELTKEY_DEV_KEYSTORE_FILE` (an
   existing file) and `KELTKEY_DEV_KEY_ALIAS`; name what is missing. Build-tools 37.0.0 are needed only from here on,
   so the key-less pass-through of step 2.4 needs only `adb` (step 6) or the emulator script, as today. If standard input is not a terminal, at most one APK may be signed (fail with "Signing several APKs
   needs a terminal for the passphrase; name one APK.").
4. **Sign**, for each input `‹dir›/‹app id›-‹logging|nolog›-unsigned.apk`; the output is
   `‹dir›/‹app id›-‹logging|nolog›.apk`:
   1. The name must match that form with `‹app id›` passing the app id pattern; `aapt2 dump packagename` must print
      `‹app id›`; `app/signing-certificates/‹app id›/certificates.txt` must exist.
   2. `zipalign -c -P 16 -v 4 ‹input›` must pass.
   3. Delete `‹output›` and `‹output›.idsig`. Set the trap `trap 'rm -f "$out" "$out.idsig"' EXIT` and
      `trap 'rm -f "$out" "$out.idsig"; exit 1' HUP INT TERM` (with `$out` the output), so an interrupted or failed
      run, for example Ctrl-C at the passphrase prompt or a closed Terminal tab (`HUP`), leaves no partial file. The
      signal trap deletes explicitly because POSIX does not say whether the `EXIT` trap runs when a signal ends the
      shell.
   4. `apksigner sign --ks "$KELTKEY_DEV_KEYSTORE_FILE" --ks-key-alias "$KELTKEY_DEV_KEY_ALIAS"` plus the flags of T15,
      `--out ‹output› ‹input›`. When standard input is a terminal, apksigner prompts for the passphrase itself.
      Otherwise `--ks-pass stdin` is added. For PKCS12 the key password is the store password; apksigner tries it
      first.
   5. `apksigner verify --print-certs ‹output›`; the SHA-256 digests (the `sed` of today's `check-signing.sh`) must be
      exactly one, and its Play Console form must be on the list (`#` and blank lines ignored, as in Gradle).
   6. `zipalign -c -P 16 -v 4 ‹output›` must pass.
   7. On any failure in 4–6: print the reason and exit 1; the trap deletes the output.
   8. Delete `‹output›.idsig` if one exists, clear the traps (`trap - EXIT HUP INT TERM`) and print "Signed ‹output› with
      ‹fingerprint›."
5. Without an option, exit 0.
6. `--phone`: `adb -d install -r ‹APK›` (fail: "Installing ‹file› on the phone failed (adb -d install -r)."). With
   `--emulator ACTION`: `exec "$ROOT/docs/scripts/emulator-tee-bypass.sh" --install ACTION`.

Messages of step 4 (stderr):

- "‹app id› is signed with ‹fingerprint›, which is not on app/signing-certificates/‹app id›/certificates.txt." For an
  empty list this is the line a fork adds (M5).
- "‹file› has ‹n› signing certificates; expected one."
- "‹file› is not aligned for 16 KB pages (zipalign -c -P 16 -v 4)."
- "‹file›'s package is ‹p›, not ‹app id›." / "‹file› is not named ‹app id›-logging-unsigned.apk or
  ‹app id›-nolog-unsigned.apk."
- "app/signing-certificates/‹app id›/certificates.txt does not exist."

The helper never prints the passphrase, the keystore path's content or apksigner's stdin. Gradle's checks never open
the helper's output (§3.7).

## 6. Run configurations and the emulator script

### 6.1 Run configurations (M11, T11)

All six are `<configuration type="ShConfigurationType">` with `SCRIPT_PATH` `$PROJECT_DIR$/docs/scripts/sign-dev-apk.sh`,
`INDEPENDENT_SCRIPT_WORKING_DIRECTORY` true and `SCRIPT_WORKING_DIRECTORY` `$PROJECT_DIR$`, `INTERPRETER_PATH`
`/bin/sh`, `EXECUTE_IN_TERMINAL` **true**, `EXECUTE_SCRIPT_FILE` true, and the before-launch
`<option name="Gradle.BeforeRunTask" enabled="true" tasks="assembleDev" externalProjectPath="$PROJECT_DIR$" …>` with
`<env name="LOGGING" value="on|off" />`, as the Emulator configurations have today.

| Name | `LOGGING` | `SCRIPT_OPTIONS` |
|---|---|---|
| Phone, with logging | on | `--phone` |
| Phone, without logging | off | `--phone` |
| Emulator, with logging, with bypass file | on | `--emulator set` |
| Emulator, with logging, without bypass file | on | `--emulator remove` |
| Emulator, without logging, with bypass file | off | `--emulator set` |
| Emulator, without logging, without bypass file | off | `--emulator remove` |

With `EXECUTE_IN_TERMINAL` true the Shell Script plugin hands the script to the Terminal tool window, which is an
interactive terminal, so apksigner's prompt can read the passphrase; the before-launch Gradle task still runs first
(§13 F2). The configurations must stay the outer configuration: used as a before-run step of another configuration,
a Shell configuration ignores `EXECUTE_IN_TERMINAL`.

Studio passes its own environment to Gradle and to the configurations. It gets `APPLICATION_ID` in one of two ways:
started from a shell where the variable is exported (on macOS `"/Applications/Android Studio.app/Contents/MacOS/studio"`,
on Linux `studio.sh`), or, when started from the Dock or a desktop launcher, from the login shell's environment, which
JetBrains IDEs load at startup, so an `export` in the shell profile works too. Studio reads its environment only at
startup, so a change needs a restart of Studio. With `APPLICATION_ID`, Studio builds the unsigned developer build and
the configurations sign it; without, it builds key-less, and the configurations install that build without signing
(§5.2 step 2.4). The *Phone, …* configurations now install on the one USB phone (`adb -d`), not on every connected
device. Studio's plain *Run ▶* installs Gradle's output directly, so it works only
for key-less builds.

### 6.2 `emulator-tee-bypass.sh` (T12)

- The installed-package pattern becomes `localhost\.keltkey\.k[0-9a-f]{7}|localhost\.keltkey\.pr[1-9][0-9]*\.k[0-9a-f]{7}`;
  the header and the failure message name `localhost.keltkey.pr<n>.k<khash7>`.
- `dev_ids` prints every folder name in `app/signing-certificates/` that ends in `.dev` (the folder is the package).
- `find_adb` comes from `sdk-tools.sh`.
- `find_apk`: when no `*-logging.apk` or `*-nolog.apk` exists but a `*-unsigned.apk` does, fail with "‹file› is not
  signed yet. Sign it with docs/scripts/sign-dev-apk.sh (or use docs/scripts/sign-dev-apk.sh --emulator ‹action›)."

## 7. CI: `build-apk.yml`

### 7.1 The build jobs (M14, T13)

Both jobs lose `HAS_DEV_KEY`, every `secrets.*`, *Decode dev keystore*, *Check the signing certificate* and *Remove dev
keystore*. The workflow's header comment says that the build jobs get no secret and the signing jobs are the only ones
that do. `build`:

| Step | Condition | Change |
|---|---|---|
| checkout, setup-java, setup-android, sdkmanager, setup-gradle (`basic`) | — | unchanged |
| Verification canary | — | unchanged |
| Test the signing helper: `docs/scripts/sign-dev-apk-test.sh` | — | new (T10) |
| Check the configuration: `check-config.sh` with `DEVELOPER_NAME`, `DEVELOPER_EMAIL` | `github.event_name != 'pull_request' \|\| env.APPLICATION_ID != ''` | no secrets |
| Prepare the debug keystore | `env.APPLICATION_ID == ''` | condition |
| Build, test and lint | — | no secrets; `DEVELOPER_*`, `PR_NUMBER`, `PR_HEAD_SHA`, `LOGGING: "on"` |
| upload `keltkey-dev-logging-unsigned`, path `app/build/outputs/apk/dev/*-unsigned.apk`, `retention-days: 1`, `if-no-files-found: error` | `env.APPLICATION_ID != ''` | replaces the APK upload |
| upload `reports` | `always()` | unchanged |

`build-nolog` gets the same changes with *Build without logging*, the artifact `keltkey-dev-nolog-unsigned` and its
`reports-nolog`; it runs only on pushes and manual runs, where *Check the configuration* already requires
`APPLICATION_ID`, so it has no *Prepare the debug keystore*. `cache-provider: basic` and `--no-daemon` stay, and
`BUILD_TOOLS_VERSION: "37.0.0"` stays for `sdkmanager`. The comments change as §11.7 lists.

### 7.2 The signing jobs (M15, M16, T14, T15)

```yaml
  # Signs the developer build of build (post-build-signing M15). The only jobs with the dev key: no checkout, no
  # Gradle, no cache and no third-party action, so no file of the checked-out tree and no build code runs where the
  # key is. That is why the signing logic is inline here and not a script next to the workflow (it overrides
  # signed-build-policy M12). The lists come from the run's commit through the API, never from the build's artifact.
  sign:
    needs: build
    if: vars.APPLICATION_ID != ''
    runs-on: ubuntu-latest
    timeout-minutes: 10
    permissions:
      contents: read
    defaults:
      run:
        shell: bash                     # bash -eo pipefail for every step
    env:
      VARIANT: logging
      BUILD_TOOLS: /usr/local/lib/android/sdk/build-tools/37.0.0   # preinstalled on the runner image; pinned
      APPLICATION_ID: ${{ vars.APPLICATION_ID }}
      DEVELOPER_NAME: ${{ vars.DEVELOPER_NAME }}
      DEVELOPER_EMAIL: ${{ vars.DEVELOPER_EMAIL }}
      EVENT_NAME: ${{ github.event_name }}
    steps: &sign-steps
      …
  # The dev build without logging, signed in the same way (post-build-signing M15).
  sign-nolog:
    needs: build-nolog
    if: vars.APPLICATION_ID != ''
    … (as sign, with VARIANT: nolog)
    steps: *sign-steps
```

The steps; every step after the first has `if: steps.secrets.outputs.skip == 'false'`, except the last:

1. **Check the signing secrets** (`id: secrets`; `env`: the four `KELTKEY_DEV_*` secrets). It collects the names of the
   blank ones. None blank: `skip=false`. Some blank on `pull_request`: notice "This pull request run has no dev key
   (‹names›); its APK stays unsigned." and `skip=true`. Some blank otherwise: error "Missing repository secrets:
   ‹names›. See FORKING.md." and exit 1 (M16). It never prints a value.
2. **Check the tools and the app id.** `apksigner`, `zipalign` and `aapt2` must be executable in `$BUILD_TOOLS`
   (error "‹path› is missing on this runner image."); `keytool` must be on `PATH` or in `$JAVA_HOME/bin` (§13 F6); `APPLICATION_ID` must match the app
   id pattern (it goes into a URL and file names).
3. `actions/download-artifact` (pinned as in `combine`) with `name: keltkey-dev-${{ env.VARIANT }}-unsigned`,
   `path: unsigned`.
4. **Read the certificate lists** (`env`: `GH_TOKEN: ${{ github.token }}`). For `‹id›.dev` and `‹id›`:
   `gh api -H "Accept: application/vnd.github.raw+json"
   "repos/$GITHUB_REPOSITORY/contents/app/signing-certificates/$name/certificates.txt?ref=$GITHUB_SHA"` into
   `lists/$name.txt`. A 404 for `‹id›` records "no folder"; a 404 for `‹id›.dev` or any other failure is an error
   naming the path.
5. **Decode the dev keystore** (`env`: `KELTKEY_DEV_KEYSTORE_BASE64`): `umask 077`, `base64 --decode` into
   `$RUNNER_TEMP/keltkey-dev.jks`.
6. **Sign and check** (`env`: `KELTKEY_DEV_KEYSTORE_PASSWORD`, `KELTKEY_DEV_KEY_ALIAS`, `KELTKEY_DEV_KEY_PASSWORD`),
   `set -euo pipefail`. A `trap … EXIT` writes the job summary with every value known so far (`—` for the others),
   and the log line "Signing certificate SHA-256 (Play Console format): ‹fingerprint›", so a failed check still shows
   the fingerprint. In order:
   1. `unsigned/` holds exactly `‹id›.dev-$VARIANT-unsigned.apk`; `aapt2 dump packagename` prints `‹id›.dev`.
   2. `keytool -list -v -keystore … -alias "$KELTKEY_DEV_KEY_ALIAS" -storepass:env KELTKEY_DEV_KEYSTORE_PASSWORD`; its
      `SHA256:` line is the key's fingerprint; keytool's output is never printed. The fingerprint must be on
      `lists/‹id›.dev.txt` (line rule of §3.4): otherwise "‹id›.dev would be signed with ‹fingerprint›, which is not
      on app/signing-certificates/‹id›.dev/certificates.txt; add the fingerprint there (with its proof) or use the
      right key." Nothing is signed.
   3. `zipalign -c -P 16 -v 4` on the input.
   4. `apksigner sign --ks … --ks-key-alias "$KELTKEY_DEV_KEY_ALIAS" --ks-pass env:KELTKEY_DEV_KEYSTORE_PASSWORD
      --key-pass env:KELTKEY_DEV_KEY_PASSWORD` plus the flags of T15, `--out signed/‹id›.dev-$VARIANT.apk`.
   5. `apksigner verify --print-certs`: exactly one SHA-256 digest, equal to the key's fingerprint, and exactly one
      DN; its CN values form the summary's first row (the `dn_cns` and `code_cell` functions of today's
      `check-signing.sh`, moved here unchanged).
   6. `zipalign -c -P 16 -v 4` on the output.
   7. Warning "The APK is signed with the dev keystore, but ‹names› is not set; its privacy policy names no developer."
      when a developer variable is blank; notice "The release list is empty; release builds show the stub." when
      `‹id›`'s list is empty.

   On a failure in 4–6 the step deletes `signed/`.
7. `actions/upload-artifact` with `name: keltkey-dev-${{ env.VARIANT }}-apk`, `path: signed/*.apk`,
   `if-no-files-found: error`.
8. **Remove the dev keystore** (`if: always()`): `rm -f "$RUNNER_TEMP/keltkey-dev.jks"`.

The summary, under "### Signing certificate of ‹file›":

| Row | Value |
|---|---|
| Certificate CN | the CN values, or "— (the DN has no CN)" |
| SHA-256 (Play Console format) | the fingerprint |
| Signed with | "dev keystore" once `apksigner sign` (step 6.4) succeeded; before that "— (not signed: ‹reason›)", with the reason of the failed check |
| On the list app/signing-certificates/‹id›.dev/certificates.txt | yes / no |
| Release list | "no folder", "empty: release builds show the stub until the Play app signing fingerprints are added (TECHNICAL.md, *Release procedure*)" or "‹n› fingerprints" |
| Developer variables | "both set" or "not set: ‹names›" |

No `run:` contains `${{`; every value reaches the scripts through `env`.

### 7.3 `combine` and the run types (M17)

`combine` gets `needs: [sign, sign-nolog]` and is otherwise unchanged; it downloads `keltkey-dev-*-apk`, which the
unsigned artifacts (`…-unsigned`) do not match.

| Run | `build` | Unsigned artifact | `sign` |
|---|---|---|---|
| push to `main`, manual run | developer build (the configuration check requires `APPLICATION_ID`) | yes | signs; fails without the secrets (M16) |
| pull request from a branch of the repository | developer build | yes | signs |
| pull request from a fork (no `vars`, no secrets) | key-less, `localhost.keltkey.pr‹n›.k‹khash7›` | no | skipped (`vars.APPLICATION_ID` is empty) |
| pull request Dependabot triggers | developer build if the run gets `vars`, else key-less | if developer | skips cleanly (no secrets), or is skipped |
| a run the maintainer triggers on a Dependabot pull request | developer build | yes | signs |

### 7.4 Scripts (T16)

- `check-config.sh` checks `APPLICATION_ID`, `DEVELOPER_NAME` and `DEVELOPER_EMAIL` and keeps its message "Missing
  repository configuration: ‹names›. See FORKING.md."; its header names this spec's conditions.
- `check-signing.sh` and `decode-keystore.sh` are deleted.
- `update-verification-metadata.sh` drops the four `KELTKEY_DEV_*` names from its `unset` line and keeps unsetting
  `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL`, `LOGGING`, `PR_NUMBER` and `PR_HEAD_SHA` (M24). Its step-3
  comment becomes "# 3. A key-less build: no build variable reaches Gradle." Its release step keeps
  `APPLICATION_ID=app.keltkey`, whose folder exists.

## 8. Proof of possession (M18–M20, M23)

### 8.1 The workflow (T17)

```yaml
name: signing-certificates

# A change to app/signing-certificates/ needs a proof published by the app id's domain (post-build-signing M18).
# The check runs only at pull request time and is not a security boundary: a pull request runs its own version of
# this workflow. The maintainer's review is the boundary (M19).
on:
  pull_request:
    paths:
      - "app/signing-certificates/**"
      - ".github/workflows/signing-certificates.yml"
      - ".github/workflows/check-signing-proof.py"
      - ".github/workflows/check-signing-proof-test.py"
      - "app/src/main/res/raw/public_suffix_list.dat"
      - "app/src/test/java/app/keltkey/verification/PublicSuffixListTest.kt"

permissions: {}

jobs:
  proof:
    name: proof of possession
    runs-on: ubuntu-latest
    timeout-minutes: 10
    permissions:
      contents: read
    steps:
      # The merge commit and its first parent, the base.
      - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7
        with:
          fetch-depth: 2
          persist-credentials: false
      - name: Test the check
        run: python3 .github/workflows/check-signing-proof-test.py
      - name: Check the proof of possession
        run: python3 .github/workflows/check-signing-proof.py HEAD^1 HEAD
```

A pull request that changes only the check's files or the bundled list has no changed folder and passes after the
test.

### 8.2 The script (T18)

`check-signing-proof.py BASE HEAD`, run from the repository root with `HEAD` checked out:

1. `git diff --name-only --no-renames BASE HEAD -- app/signing-certificates/`; the changed folders are the third path
   components, without names starting with `.`, sorted.
2. For each folder `F`:
   1. **Resulting list.** No entry `app/signing-certificates/F` in the working tree: deleted, expected set empty.
      Otherwise `F/certificates.txt` must exist and parse with the rules of §3.4 (fingerprints compared uppercase);
      a folder that is not one, or a malformed file, fails `F`.
   2. **Proof domain.** `F` must match the app id pattern and not start with `localhost.`. The base app id is `F`
      without a final `.dev` when that leaves at least two labels, else `F`. Its labels are reversed and lowercased,
      and every `_` becomes `-` (M23); the registrable domain (§8.3) of that name is the proof domain. None: fail `F` with "‹base› reversed is ‹name›, which is a
      public suffix; an app id needs a domain below one (see FORKING.md)."
   3. **Published entries** of the domain (§8.4), read once per domain.
   4. **Comparison** (§8.5).
3. Write the job summary (§8.6), one `::error::` line per failed folder, and exit 1 if any failed, else 0. A usage
   error exits 2. No changed folder: the summary says "No folder under app/signing-certificates changed." and the
   exit is 0.

`main(argv, dig=run_dig, fetch=fetch_https, root=Path.cwd())` takes the DNS and HTTPS functions as parameters, so the
test replaces them.

### 8.3 Public Suffix List (T19)

`PublicSuffixList(text)` parses `app/src/main/res/raw/public_suffix_list.dat` like `PublicSuffixList.kt`: each line
trimmed and cut at its first space or tab, empty lines and `//` comments skipped, `!` exception rules, a wildcard only
as the whole leftmost label of a normal rule (otherwise the rule is skipped), and every other label converted to its
ASCII form with `label.encode("idna").decode("ascii")` and lowercased; a rule with a label that does not convert is
skipped. After the mapping of M23 a proof name can hold A-labels (`xn--55qx5d.cn`, the rule `公司.cn`), so the
conversion is needed for the same results as the app.

- `is_public_suffix(name)` follows `PublicSuffixList.isPublicSuffix` exactly: an exception rule for the name or any
  of its suffixes → false; a single label → true (implicit rule `*`); else `name in rules or "*." + parent in rules`.
- `registrable_domain(name)`: the longest suffix of `name` (including `name`) with `is_public_suffix` true is the
  public suffix; the registrable domain is that suffix plus the next label to its left, or `None` when the public
  suffix is `name` itself.

Examples: `keltkey.app` → `keltkey.app`; `keltkey.jane.github.io` → `jane.github.io`; `keltkey.example.co.uk` →
`example.co.uk`; `github.io` → none; `www.ck` → `www.ck`; `b.c.kobe.jp` → `b.c.kobe.jp`. With the mapping of M23,
the base app id `com.my_site.keltkey` gives `keltkey.my-site.com` → `my-site.com`, and
`cn.xn__55qx5d.example.keltkey` gives `keltkey.example.xn--55qx5d.cn` → `example.xn--55qx5d.cn`.

### 8.4 Sources

**DNS first.** `dig +noall +comments +answer +time=5 +tries=2 -t TXT _keltkey-signing.‹domain›`:

- `dig` exits non-zero, or the header's status is neither `NOERROR` nor `NXDOMAIN`: fail every folder of the domain
  with "The DNS lookup of _keltkey-signing.‹domain› failed (‹status›); run the check again." (recoverable by a re-run).
- `NXDOMAIN`, or `NOERROR` without a `TXT` answer line: no TXT record; read the file.
- Otherwise every `TXT` answer line (a CNAME chain's `CNAME` lines are ignored) is parsed as a sequence of quoted
  character-strings with the escapes `\"`, `\\` and `\DDD`. Every string of every record, trimmed, is one entry;
  empty strings are ignored.

**File fallback.** `https://‹domain›/.well-known/keltkey-signing.txt` with `urllib.request`, certificate checked, a
20-second timeout, no redirect followed, at most 65 536 bytes read:

- 404 or 410: no proof at all; every folder of the domain fails with "No proof for ‹F›: there is no TXT record at
  _keltkey-signing.‹domain› and no https://‹domain›/.well-known/keltkey-signing.txt (see FORKING.md)."
- Any other status, a redirect, a TLS or connection error, a timeout, more than 65 536 bytes or text that is not
  UTF-8: fail with "https://‹domain›/.well-known/keltkey-signing.txt cannot be read (‹reason›), and there is no TXT
  record at _keltkey-signing.‹domain›."
- 200: every line, trimmed, that is neither empty nor starts with `#` is one entry.

**Entries.** Each entry must match `^(app id)=(-|AA:BB:… 32 bytes, either case)$`; anything else fails the whole
source with "‹source› holds an entry that is not ‹app id›=‹fingerprint› or ‹app id›=-: ‹entry›". The entries of one
source form a map from full app id to a set of uppercase fingerprints, or to `-`. An id with both `-` and a
fingerprint fails with "‹source› has both ‹id›=- and fingerprints for ‹id›." Entries for other app ids are allowed and
ignored for `F`. App ids are compared exactly.

### 8.5 Comparison

- No entry for `F`: fail, "‹source› has no entry for ‹F›. Publish ‹F›=‹fingerprint› for every fingerprint of
  app/signing-certificates/‹F›/certificates.txt, or ‹F›=- for an empty or deleted folder (see FORKING.md)."
- `F=-`: the resulting list must be empty (an empty file or a deleted folder); otherwise "‹source› says ‹F› has no
  certificates, but app/signing-certificates/‹F›/certificates.txt lists ‹n›."
- Fingerprints: the resulting list must equal them as a set; an empty or deleted folder with published fingerprints
  fails too. Otherwise "app/signing-certificates/‹F›/certificates.txt does not equal the set ‹source› publishes for
  ‹F›: only published: ‹…›; only listed: ‹…›."

`‹source›` is "the TXT record _keltkey-signing.‹domain›" or "https://‹domain›/.well-known/keltkey-signing.txt".

### 8.6 Output

The summary "### Proof of possession" has one row per changed folder: folder, change (added, changed, deleted), proof
domain, source, listed count, published count, result (✅ or the reason). Fingerprints are public; the summary and log
may show them.

### 8.7 This change's own proof (M20)

This change adds `app.keltkey.dev/` and changes `app.keltkey/` (two files deleted, `certificates.txt` added, empty).
Both have the proof domain `keltkey.app`. The maintainer publishes, at the name `_keltkey-signing.keltkey.app`, two TXT
records (or one record with both strings):

```
"app.keltkey.dev=19:DB:C6:2D:88:8A:C7:A2:FE:DD:DF:D7:9B:5E:78:BC:89:79:03:E2:E6:C5:A8:4D:AB:2D:5D:44:7E:07:78:6A"
"app.keltkey=-"
```

The implementation stops once the pull request exists, sends exactly this content to the maintainer, and re-runs the
job after the confirmation (check 356). The records may be removed after the merge (M19). The first Play upload later
needs `app.keltkey=‹fingerprint›` entries for its release list (§11.3, line 227).

## 9. Error handling

| Operation | Failure | Kind | Caller gets | Logged |
|---|---|---|---|---|
| Gradle configuration | malformed list folder, file or line; overlap (§3.4) | fatal, source error | build fails at configuration with the message | Gradle error |
| `checkDevVariables` / `checkReleaseVariables` | invalid `APPLICATION_ID`, missing folder | fatal until configured | the task fails with the message | Gradle error |
| key-less configuration | no `debug.keystore` | recoverable (second run) | `Pending`, then "Created the default debug keystore …" as today | Gradle error |
| `ownSigner` | `NameNotFoundException`, null `signingInfo`, any exception | recoverable | `null`; the line falls back (§4) | `Log.w` with the exception (builds with logging) |
| helper: arguments | unknown option, option with an APK argument | fatal for the run | exit 2 with the usage | stderr |
| helper: tools, inputs, variables | missing build-tools (only when something is to be signed), no or unreadable `output-metadata.json`, bad name, package mismatch, missing list, missing variable, several APKs without a terminal | fatal for the run | exit 1 with the message; nothing signed | stderr |
| helper: apksigner sign | wrong passphrase, alias, keystore | fatal for the run | exit 1, apksigner's own message; the trap deletes any output | stderr |
| helper: interrupted | Ctrl-C, `HUP` or `TERM` while signing or checking | fatal for the run | exit 1; the trap deletes the output and its `.idsig` | — |
| helper: verify, alignment | unlisted signer, several signers, misaligned | fatal for the run | exit 1, output and `.idsig` deleted | stderr |
| helper: adb | no phone or emulator, install failure | fatal for the run | exit 1; the signed APK stays | stderr |
| signing job: secrets | missing on a pull request | expected | job succeeds, steps skipped | notice |
| signing job: secrets | missing on push or manual run | fatal | job fails; `combine` skipped | error naming the secrets |
| signing job: tools, artifact, lists, keystore, checks | any (§7.2) | fatal | job fails before the upload; summary and fingerprint written | error annotation |
| proof: DNS | timeout, `SERVFAIL`, `REFUSED` | recoverable by re-run | the domain's folders fail | error annotation |
| proof: file, entries, comparison | §8.4, §8.5 | fatal until the proof is fixed | the folder fails | error annotation, summary row |

## 10. Testing

### 10.1 Build logic (JVM unit tests)

`AppIdsTest`: valid ids; one segment, a digit-led segment and a `-` rejected; `localhost.x` rejected for
`APPLICATION_ID` and folders; `invalid.x` accepted; `keyLessApplicationId("1a2b3c4", "12")` =
`localhost.keltkey.pr12.k1a2b3c4` and without a number `localhost.keltkey.k1a2b3c4`; the two app names.

`SigningCertificatesTest`, with `CertificateFolder` values: a valid pair `x.y` and `x.y.dev`; an empty list accepted;
the overlap fails with the message naming both files; a plain file, a `localhost.` folder, a folder without
`certificates.txt` and a folder with a stray `debug.txt` fail; a malformed and a repeated line fail with their line
numbers; `missingDevFolder` and `missingReleaseFolder` for a present and an absent folder, each independent of the other
folder; `normalised`.

`BuildConfigTest`: with `APPLICATION_ID` set, `POLICY_CERTIFICATES` equals the normalised list of
`signing-certificates/‹APPLICATION_ID›.dev/certificates.txt` and `SIGNING_KEY_ID` is empty; without it, both as a
key-less build today. The own-key logic and the `KELTKEY_DEV_*` reads are removed from the test.

### 10.2 The build line

`BuildKeyTest`: `keyHash` of a fixed byte array equals the first 7 hex characters of its SHA-256; stub with a signer →
its hash; stub with `null` and `"2a56d07"` → `"2a56d07"`; stub with `null` and `""` → `null`; policy with `"2a56d07"` → `null`
and the signer lambda not called.

### 10.3 The helper (`docs/scripts/sign-dev-apk-test.sh`)

The test copies `sign-dev-apk.sh`, `sdk-tools.sh` and a stub `emulator-tee-bypass.sh` into a temporary repository
layout with `app/signing-certificates/x.y.dev/certificates.txt` and points `ANDROID_HOME` to a temporary SDK whose
`build-tools/37.0.0/{apksigner,zipalign,aapt2}` and `platform-tools/adb` are shell stubs. The stubs log their
arguments and read their behaviour from files: the digest list `verify` prints, whether `zipalign` fails, the package
name, and whether `apksigner sign` writes a partial `--out` file and then sends `TERM` to the helper. Each case writes
its own `app/build/outputs/apk/dev/output-metadata.json` in AGP's format. It covers:

- a listed signer → output kept, "Signed … with …"; an unlisted signer → output deleted and the message of §5.2; two
  signers; a failed alignment of the input (nothing signed) and of the output;
- the input taken from `output-metadata.json`: with a stale `a.b.dev-logging-unsigned.apk` next to the named
  `x.y.dev-nolog-unsigned.apk`, only the latter is signed and the stale one is deleted; with `--emulator set` and a
  stale `x.y.dev-logging.apk` next to a key-less `localhost.keltkey.k1a2b3c4-logging.apk` that the metadata names, the
  stale APK is deleted, `apksigner` is not called, and the emulator script is called with `--install set`; the
  same key-less metadata with `--emulator set` and an SDK without `build-tools/37.0.0` → the emulator script is
  called, exit 0; an unsigned developer build with that SDK → exit 1 with the `find_build_tools` message;
- a stale `.idsig` and a stale signed APK removed; an interrupted `apksigner sign` → exit 1 and neither the partial
  output nor its `.idsig` left;
- no `output-metadata.json`, one naming two APKs or a missing file, a package mismatch, a bad file name, a missing
  list, a missing variable, two APK arguments without a terminal → exit 1; an unknown option and `--phone` with an
  APK argument → exit 2;
- the variables taken from `.env` (also with `export ` and quotes); the environment wins over `.env`;
- `--ks-pass stdin` passed when standard input is not a terminal; `--phone` → `adb -d install -r ‹output›`;
  `--emulator set` → the emulator script called with `--install set`; the key-less pass-through without an
  `apksigner` call; no password in any stub's argument log.

It runs in `build` and by hand.

### 10.4 The proof check (`check-signing-proof-test.py`)

`unittest`, loading the script with `importlib`. With stub `dig` and `fetch` functions: TXT equal (two strings in one
record and two records); TXT with a missing and with an extra fingerprint; no TXT record (`NXDOMAIN` and `NOERROR`
without an answer) and the file equal; a TXT record without an entry for the folder, with the file never fetched; `=-`
for an empty list and for a deleted folder; `=-` with listed fingerprints; `=-` together with a fingerprint; a
malformed entry; lowercase fingerprints accepted; `SERVFAIL` and a `dig` exit status 9; file 404, 500, a redirect, a
body over 65 536 bytes and invalid UTF-8; the parser of `dig` lines with `\"`, `\\` and `\065`. With the bundled list:
the `is_public_suffix` cases of `PublicSuffixListTest`'s ASCII lists (the file names that test so they stay in step)
and the registrable domains of §8.3, including `io.github` without one, `com.my_site.keltkey` → `my-site.com` (the
TXT lookup goes to `_keltkey-signing.my-site.com`) and `cn.xn__55qx5d.example.keltkey` → `example.xn--55qx5d.cn`. With a temporary git repository: an added, a
changed and a deleted folder are found, a dot-file is ignored.

### 10.5 Local gate and integration

Key-less: `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug` and `LOGGING=off ./gradlew --no-daemon
assembleDev`, with the environment of `keltkey-build-env.md`. Developer build: a throwaway PKCS12 key created with
`keytool` under `build/`, a scratch folder `app/signing-certificates/org.example.scratch.dev/` with its fingerprint (and
`org.example.scratch/` empty), `APPLICATION_ID=org.example.scratch ./gradlew --no-daemon assembleDev testDevDebugUnitTest`,
`apksigner verify` rejecting the unsigned output, then the helper with the passphrase on standard input signing it;
with a second throwaway key the helper deletes its output. Then F9: with a signed `‹id›-logging.apk` and a non-zip
`x-nolog.apk` in the dev folder, `assembleDev` again (`packageDev` up to date) passes `checkDevAssets`; with
`LOGGING=off`: build, put a non-zip `x-logging.apk` into the folder, build again unchanged, and `checkDevNoLogging`
and `checkDevAssets` pass. The
scratch folder and the keys are deleted afterwards and never committed. CI integration is checks 353–356.

## 11. Documentation (M21, T21)

This section gives every change to the documentation and to the comments of scripts, workflows and run
configurations. Line numbers are those of `origin/main` at `ef8cb3c`. §11.9 gives the search that finds every
affected line, and accounts for each hit: it is either changed in §11.1–§11.8 or still true. Earlier specs under
`.kiro/specs/` stay unchanged (`keltkey-specs.md`).

### 11.1 The build table

`FORKING.md` step 9 and `TECHNICAL.md` *Developer and signed builds* hold this table, identical in both files. It
replaces the nine-row table of today (`FORKING.md` lines 65–75, `TECHNICAL.md` lines 192–202).

```markdown
| Build | Signing | App id | Name | Privacy policy section | Warning |
|---|---|---|---|---|---|
| local, no `APPLICATION_ID` | default debug key, by Gradle | `localhost.keltkey.k‹khash7›` | KeltKey ‹khash7› | stub | yes |
| fork pull request in CI, or a Dependabot one whose run gets no `vars` | the runner's default debug key, by Gradle | `localhost.keltkey.pr‹n›.k‹khash7›` | KeltKey PR #‹n› | stub (APK not uploaded) | yes |
| `APPLICATION_ID` set: Gradle's output (local; CI's `build`; a Dependabot pull request whose run gets `vars` stops here) | none: `…-unsigned.apk`, not installable | `‹APPLICATION_ID›.dev` | KeltKey Dev | — | no |
| the same, signed by `docs/scripts/sign-dev-apk.sh` or CI's `sign` / `sign-nolog` with a key on `‹APPLICATION_ID›.dev/certificates.txt` | that key | `‹APPLICATION_ID›.dev` | KeltKey Dev | policy | no |
| the same, key not on that list (also: the list is empty) | — | — | — | not signed: the signing step refuses and names the fingerprint | — |
| `APPLICATION_ID` invalid, or `app/signing-certificates/‹APPLICATION_ID›.dev/` missing | — | — | — | no dev build | — |
| release | upload key (later release change) | `‹APPLICATION_ID›` | KeltKey | per `‹APPLICATION_ID›/certificates.txt` | no |
| release without `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL` or `LOGGING`, or without the folder `‹APPLICATION_ID›/` | — | — | — | no build | — |
| first key-less run without `debug.keystore` | — | — | — | no build; the keystore now exists | — |
```

### 11.2 `FORKING.md`

The file is replaced by this text. Steps 1–5 keep their numbers; the new step 6 is the proof, today's step 6 becomes
step 7, the new step 8 is signing, and today's step 7 becomes step 9.

````markdown
# Starting a fork of KeltKey

This file is for developers who build and give out their own version of KeltKey. KeltKey shows its privacy policy only in versions signed with a certificate listed for their app id; every other version shows a short notice instead, the stub. To give out a version that shows a policy, take the steps below in this order. The full behaviour of the build is in the [technical README](TECHNICAL.md), sections [Dev and release builds](TECHNICAL.md#dev-and-release-builds) and [Developer and signed builds](TECHNICAL.md#developer-and-signed-builds).

You do not need any of this to try KeltKey on an emulator: a build without configuration is a key-less build, which installs as its own app and shows the stub (see [Emulator](TECHNICAL.md#emulator)). Key-less builds need none of the steps below. A build that shows your policy needs an app id that names a domain you control (step 1) and the proof of possession published there (step 6).

## 1. Choose your app id

Your version needs its own app id that names a domain you control, for example `org.example.keltkey` for `example.org`; step 6 publishes its proof there. Upstream uses `app.keltkey`; do not reuse it. Write the domain's labels in reverse order and replace each `-` with `_`: `my-site.com` gives `com.my_site.keltkey`. The proof covers app ids, so a domain that cannot be written as an app id cannot be used for one. The build reads the app id from the variable `APPLICATION_ID`:

- two or more segments separated by dots, each starting with a letter, with only letters, digits and `_`;
- not starting with `localhost.`: those are the app ids of builds signed with the default debug key.

Your dev builds get `‹APPLICATION_ID›.dev`, your release builds `‹APPLICATION_ID›`. Set it locally (`export APPLICATION_ID=org.example.keltkey`) and as a repository variable of your fork (step 7). Without it, dev builds are key-less builds, and release builds fail.

## 2. Check the privacy policy

The privacy policy in the app describes what upstream's code does, under upstream's jurisdiction. Check that it matches your code and the law that applies to you, and adjust it where needed. It is made of the `app_privacy_*` strings in `app/src/main/res/values/strings.xml` and in every translation folder `app/src/main/res/values-*/strings.xml`; only the German version (`values-de-rDE`) is legally binding. Change every language, update `app_privacy_updated` and the catalog [`i18n/TRANSLATION_KEYS.md`](i18n/TRANSLATION_KEYS.md) in the same change, following [the translation rules](.kiro/steering/keltkey-i18n.md) and [the language registry](i18n/LANGUAGES.md). `TranslationCatalogTest` fails the build when they drift apart.

## 3. Set your developer details

The policy's *Developer* section reads "This version is developed by ‹name›. Contact: ‹e-mail›". The build takes them from `DEVELOPER_NAME` and `DEVELOPER_EMAIL`, as plain text. A release build fails without them; a dev build injects them as empty and logs which are missing. Set them locally and as repository variables (step 7).

## 4. Create your own keystore

Create one key for your dev builds and keep it outside the repository. Back it up privately: with another key, your builds install as a new app and can no longer update the old one. Gradle never gets this key: a separate step signs your builds with it (step 8).

```sh
keytool -genkeypair -v -keystore keltkey-dev.jks -alias keltkey-dev -keyalg EC -groupname secp256r1 \
  -validity 10000 -storetype PKCS12                                              # for PKCS12 the key password is the store password
keytool -list -v -keystore keltkey-dev.jks -alias keltkey-dev | grep 'SHA256:'   # line for certificates.txt
```

Never use the default debug key (`~/.android/debug.keystore`, alias `androiddebugkey`) as your dev key: Gradle signs key-less builds with it, so it would reach Gradle.

For the helper, set the keystore file and alias (no password):

```sh
export KELTKEY_DEV_KEYSTORE_FILE=/path/to/keltkey-dev.jks
export KELTKEY_DEV_KEY_ALIAS=keltkey-dev
```

Type the passphrase at the helper's prompt (apksigner asks for it), or pipe it through standard input; never store it in `.env` or the shell environment.

## 5. List your certificate

Create two folders, each holding only the file `certificates.txt`, modelled on upstream's [`app/signing-certificates/app.keltkey.dev/`](app/signing-certificates/app.keltkey.dev/certificates.txt) and [`app/signing-certificates/app.keltkey/`](app/signing-certificates/app.keltkey/certificates.txt):

- `app/signing-certificates/‹your app id›.dev/certificates.txt`: your keystore's SHA-256 fingerprint in Play Console format, one line. When it is missing, the signing helper (step 8) deletes the APK it signed and prints the line to add: "‹your app id›.dev is signed with ‹AA:BB:…›, which is not on app/signing-certificates/‹your app id›.dev/certificates.txt."; the signing job in CI names the same fingerprint. `keytool -list -v -keystore keltkey-dev.jks -alias keltkey-dev` prints the same value on its `SHA256:` line.
- `app/signing-certificates/‹your app id›/certificates.txt`: only comment lines (starting with `#`) until your first Play upload; then the Play app signing certificates, as in the [release procedure](TECHNICAL.md#release-procedure-google-play).

With `APPLICATION_ID` set, a dev build fails without the `.dev` folder, and a release build without the other one. A build compiles in only its own app id's list, so upstream's folders have no effect on your builds, and yours none on upstream's. Every folder is still checked in every build: its name must be a valid app id, it must hold `certificates.txt` and nothing else, and no fingerprint may be on both `‹your app id›/` and `‹your app id›.dev/`.

## 6. Publish the proof of possession

A pull request that adds, changes or deletes a folder in `app/signing-certificates/` must show that the owner of the folder's app id controls the domain that app id names. The check *proof of possession* reads the proof when the pull request arrives. The domain is the app id without a final `.dev`, its labels in reverse order with each `_` read as `-`, cut to the registrable domain by the Public Suffix List: `org.example.keltkey` and `org.example.keltkey.dev` name `example.org`, `io.github.jane.keltkey` names `jane.github.io`.

Publish one entry `‹full app id›=‹fingerprint›` for every fingerprint of every folder of the pull request, and `‹full app id›=-` for a folder that is empty or that the pull request deletes:

- **DNS TXT record** at `_keltkey-signing.‹domain›`, for example:

  ```
  _keltkey-signing.example.org.  TXT  "org.example.keltkey.dev=AA:BB:…"
  _keltkey-signing.example.org.  TXT  "org.example.keltkey=-"
  ```

  Each TXT string holds one entry; put several entries in separate strings or records, not in one string.
- **Or a file**, read only when that name has no TXT record: `https://‹domain›/.well-known/keltkey-signing.txt`, one entry per line, lines starting with `#` ignored. The file is read without following redirects, so serve it at exactly `https://‹domain›/.well-known/keltkey-signing.txt`. On GitHub Pages, add an empty `.nojekyll` file (Jekyll skips folders starting with `.`).

The published fingerprints of each app id must equal its `certificates.txt` exactly; otherwise the check fails and says what differs. The check runs only at pull request time: you may remove the records after the merge, and nothing checks them again. It is not a security boundary, because a pull request runs its own version of the workflow; the maintainer's review is.

## 7. Configure your fork's GitHub Actions

In your fork, under *Settings › Secrets and variables › Actions*:

- **Secrets:** `KELTKEY_DEV_KEYSTORE_BASE64` (the keystore as one line of Base64: `base64 -w0 keltkey-dev.jks` on Linux, `base64 < keltkey-dev.jks` on macOS), `KELTKEY_DEV_KEYSTORE_PASSWORD`, `KELTKEY_DEV_KEY_ALIAS` (`keltkey-dev`), `KELTKEY_DEV_KEY_PASSWORD`. Only the signing jobs `sign` and `sign-nolog` get them; the build jobs, and so Gradle, never do.
- **Variables:** `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL`.

Until the three variables are set, every push and manual run fails at the step *Check the configuration* with "Missing repository configuration: ‹names›. See FORKING.md.", and a pull request from a branch of your fork fails there too when `APPLICATION_ID` is set but `DEVELOPER_NAME` or `DEVELOPER_EMAIL` is not. Until the four secrets are set, the signing jobs `sign` and `sign-nolog` fail on pushes and manual runs with "Missing repository secrets: ‹names›. See FORKING.md."; on pull requests they skip signing with a notice.

## 8. Sign your builds

With `APPLICATION_ID` set, `./gradlew assembleDev` writes the unsigned `app/build/outputs/apk/dev/‹APPLICATION_ID›.dev-logging-unsigned.apk` (`-nolog-unsigned.apk` with `LOGGING=off`), which Android does not install. Sign it with the helper:

```sh
docs/scripts/sign-dev-apk.sh           # signs the APK of the last assembleDev: ‹APPLICATION_ID›.dev-logging.apk or -nolog.apk
docs/scripts/sign-dev-apk.sh --phone   # the same, then installs it on the phone connected by USB (adb -d install -r)
```

The helper signs with `apksigner`, checks that the signed APK has exactly one signer and that its certificate is on `‹APPLICATION_ID›.dev/certificates.txt`, and deletes the signed APK otherwise. `docs/scripts/sign-dev-apk.sh ‹file›-unsigned.apk` signs a named file, for example an unsigned CI artifact, next to it. Signing needs the SDK's build-tools 37.0.0 (`sdkmanager "build-tools;37.0.0"`, or Studio's SDK Manager); key-less builds do not.

In Android Studio, the shared run configurations *Phone, …* and *Emulator, …* build, sign in the Terminal tool window and install. Studio's Gradle sees `APPLICATION_ID` only when Studio has it in its environment (see [TECHNICAL.md, Building](TECHNICAL.md#building)). Studio's plain *Run ▶* installs Gradle's output directly, so it works only for key-less builds.

## 9. What to expect

‹the table of design §11.1›

‹khash7› is the key hash, the first 7 hex characters of the signing certificate's SHA-256; ‹n› is the pull request number.

- **An unlisted key never gives a signed APK:** the build succeeds, but the signing job refuses before signing, and the helper deletes its signed output, both with the message of step 5.
- **Pull requests to upstream** come from a fork, so upstream's CI builds them key-less: it builds, tests and lints them and uploads the reports, but no APK. A pull request that changes `app/signing-certificates/` also needs the proof of step 6.
- **A pull request that adds or changes a dependency** must also update `gradle/verification-metadata.xml`: run `docs/scripts/update-verification-metadata.sh`, or take the file from the artifact `verification-metadata` of the pull request's CI run (see [TECHNICAL.md, Dependency verification](TECHNICAL.md#dependency-verification)). Without it, the build fails with "Dependency verification failed".
- **The first key-less build on a new machine stops** after creating the default debug keystore, within seconds and without an APK: "Created the default debug keystore. Run the build again; it now gets its app id from this key. (Or run ./gradlew prepareDebugKeystore first.)" Run the build again.
- **A key-less build that packaged an APK ends with a warning** (the task `packageDev` ran; not when it was up to date) that its APK is for an emulator only (see [Emulator](TECHNICAL.md#emulator)).
````

Where today's lines go: 1–5 → the same (5 gains two sentences); 7–14 → step 1; 16–18 → step 2, unchanged; 20–22 →
step 3 ("(step 6)" → "(step 7)"); 24–43 → step 4; 45–52 → step 5; 54–61 → step 7; 63–83 → step 9 (the table of
§11.1, the "unlisted" bullet replaced, the upstream bullet extended, the other bullets unchanged).

### 11.3 `TECHNICAL.md`

Every changed line, with its new text. A line not listed here stays as it is (§11.9).

- **Line 9** (*Building*, the Studio bullet) becomes:

  > - **Android Studio:** *File › Open* the repository folder, wait for the Gradle sync, then *Run ▶* (the dev build with logging). Plain *Run ▶* installs Gradle's output directly, so it works only for key-less builds, without `APPLICATION_ID`. The six shared run configurations in `.run/` run `assembleDev` with `LOGGING` set to `on` or `off` as their *Before launch* task, then `docs/scripts/sign-dev-apk.sh` in the Terminal tool window, which signs a developer build (apksigner asks for the passphrase there) and passes a key-less build through unsigned. They need the bundled *Shell Script* plugin and Android Studio Panda 1 | 2025.3.1 or newer (see [Emulator](#emulator), step 4). *Phone, with logging* and *Phone, without logging* then install the build on the one phone connected by USB (`adb -d install -r`) and leave the TEE gate's bypass file alone; the four *Emulator, …* configurations install it on the emulator only and set or remove the TEE gate's bypass file there (see [Emulator](#emulator), step 4). Studio's Gradle sees `APPLICATION_ID` only in Studio's own environment: start Studio from a shell where it is exported (on macOS `"/Applications/Android Studio.app/Contents/MacOS/studio"`, on Linux `studio.sh`), or export it in your shell profile, which Studio loads at startup also when it is started from the Dock or a launcher. Either way, a change needs a restart of Studio.

- **Lines 13–14** (the command-line block) become these three lines, before the two unchanged test and lint lines:

  ```sh
  ./gradlew assembleDev               # the dev build with logging: app/build/outputs/apk/dev/‹application id›-logging.apk, with APPLICATION_ID ‹APPLICATION_ID›.dev-logging-unsigned.apk
  LOGGING=off ./gradlew assembleDev   # the dev build without logging: …-nolog.apk, with APPLICATION_ID …-nolog-unsigned.apk
  docs/scripts/sign-dev-apk.sh        # signs the developer build of the last assembleDev (see Dev and release builds, Local)
  ```

- **Line 25** (*Getting an APK without building*): the sentence "Pull request runs without the dev key, from forks or
  triggered by Dependabot, upload no APK." becomes "Pull request runs without the dev key upload no signed APK: a run
  of a fork's pull request uploads no APK at all, and a run Dependabot triggers uploads at most the unsigned
  `keltkey-dev-logging-unsigned`. The `…-unsigned` artifacts are internal: they are kept for one day, and Android
  installs them only once they are signed." The artifact `keltkey-dev-logging-apk` gets "(the dev build with logging,
  signed by the job `sign`)" instead of "(the dev build with logging)". The rest is unchanged.
- **Line 33** (*The canary*): "before the dev keystore is decoded" is removed.
- **Line 37** (*CI: the workflow `verification-metadata.yml`*): "so its CI runs as the maintainer's pull request, with
  the dev key." becomes "so its CI runs as the maintainer's pull request, and its signing jobs get the dev key."
- **Line 46** (*Rules on the GitHub side*): "gets the dev key, builds with it and uploads its APK." becomes "gets the
  dev key in its signing jobs, which sign its build and upload the signed APK."
- **Line 61** (*Emulator*, step 3): "without the `KELTKEY_DEV_*` variables" becomes "without `APPLICATION_ID`".
- **Line 64** (*Emulator*, step 4, Android Studio): "Each runs `assembleDev` with `LOGGING` set to `on` or `off` as
  its *Before launch* task, then the script below with `--install`, which installs the APK on the emulator only."
  becomes "Each runs `assembleDev` with `LOGGING` set to `on` or `off` as its *Before launch* task, then
  `docs/scripts/sign-dev-apk.sh --emulator set` or `--emulator remove` in the Terminal tool window, which signs a
  developer build (apksigner asks for the passphrase there) or passes a key-less build through, and then runs the
  script below with `--install`, which installs the APK on the emulator only." "the *Phone, …* configurations install
  on every connected device." becomes "the *Phone, …* configurations install on the one phone connected by USB." The
  sentence "They are *Shell Script* run configurations: …" becomes "All six shared run configurations, the two
  *Phone, …* ones included, are *Shell Script* run configurations: they need the *Shell Script* plugin, which is
  bundled and on by default (*Settings › Plugins*), and Android Studio Panda 1 | 2025.3.1 or newer, because older
  versions ignore the `LOGGING` variable of the *Before launch* task and build the dev build with logging."
- **Line 65** (*Emulator*, step 4, Script) becomes:

  > - **Script:** with a dev build installed on the emulator, run `docs/scripts/emulator-tee-bypass.sh set`; `remove` deletes the file. With `--install` first (`… --install set`), it first installs the APK of the last `./gradlew assembleDev`, `app/build/outputs/apk/dev/‹application id›-logging.apk` or `‹application id›-nolog.apk`, on the emulator with `adb -e install -r`; a developer build must be signed first, and when the folder holds only an unsigned APK the script says to run `docs/scripts/sign-dev-apk.sh`. The script changes only the emulator (`adb -e`) and finds `adb` even when it is not on `PATH`: in `$ANDROID_HOME/platform-tools`, then under `sdk.dir` of `local.properties`, then in `~/Library/Android/sdk` (macOS) and `~/Android/Sdk` (Linux), then on `PATH`. It acts on every KeltKey dev build installed on the emulator (`localhost.keltkey.k‹khash7›`, `localhost.keltkey.pr‹n›.k‹khash7›`, and each folder name in `app/signing-certificates/` that ends in `.dev`), or on the package given as second argument (`… set ‹package›`). Then it force-stops and starts each package and prints what it did. Without an emulator, `adb` or a dev build, or with `--install` without exactly one dev APK or when the install fails, it exits with status 1.

- **Line 98** (*Dev and release builds*, first bullet): the text up to "labelled *KeltKey PR #‹n›*." becomes "Dev builds are a
  **separate app** from release builds. Their app id and name depend on `APPLICATION_ID` (specs `fork-ready-builds`,
  `post-build-signing`): with it, a dev build is the **developer build** `‹APPLICATION_ID›.dev`, labelled *KeltKey Dev*
  (upstream: `app.keltkey.dev`), which Gradle writes unsigned and a separate step signs (see *Local* and *CI* below);
  without it, a dev build is a **key-less build**, signed by Gradle with the default debug key,
  `localhost.keltkey.k‹khash7›`, labelled *KeltKey ‹khash7›*, and on a GitHub Actions pull request
  `localhost.keltkey.pr‹n›.k‹khash7›`, labelled *KeltKey PR #‹n›*." The rest of the bullet is unchanged.
- **Line 99**: "\"KeltKey Dev\" for the developer build (listed dev builds)" becomes "\"KeltKey Dev\" for the developer
  build".
- **Lines 112–113** (the build table's *Automated CI checks*): "signing certificate check (check-signing.sh)" becomes
  "signing and its certificate check (job `sign`)"; in line 113 "signing certificate check" becomes "signing and its
  certificate check (job `sign-nolog`)".
- **Line 119** becomes "- Without `APPLICATION_ID`, dev builds are signed by Gradle with the default Android debug key
  of the machine and are key-less. So that builds from different machines and from CI can be installed over each
  other (`adb install -r` accepts only an APK signed with the same key) and show the policy, set `APPLICATION_ID` and
  create one dev key, kept **outside the repository** and backed up privately. Gradle never gets it; a separate step
  signs with it (post-build-signing M1):"
- **Line 124**: the comment `# line for debug.txt` becomes `# line for certificates.txt`. Line 125, the `base64`
  comment naming the `KELTKEY_DEV_KEYSTORE_BASE64` secret, stays (R10.5).
- **Line 131** (the *CI* bullet) becomes:

  > - **CI:** add four repository secrets, `KELTKEY_DEV_KEYSTORE_BASE64`, `KELTKEY_DEV_KEYSTORE_PASSWORD`, `KELTKEY_DEV_KEY_ALIAS` (`keltkey-dev`), `KELTKEY_DEV_KEY_PASSWORD`, and the repository variables `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL` (see [Developer and signed builds](#developer-and-signed-builds)). Only the signing jobs `sign` and `sign-nolog` reference the secrets; the build jobs reference none, so Gradle never runs where the dev key is (post-build-signing M14, M15). GitHub's rules decide which run gets them (dependency-verification M15): a pull request run from a fork gets no secrets and no variables, also after approval and on a re-run, and a run Dependabot triggers gets only the Dependabot secrets, a store that stays empty. A run the maintainer triggers on a Dependabot pull request, such as after *Update branch*, gets them in its signing jobs (dependency-verification M16). `vars.APPLICATION_ID` decides whether a run builds the developer build. The workflow `build-apk.yml` has five jobs:
  >   - `build` builds, tests and lints the dev build with logging on every push and pull request. A push, a manual run and a pull request run with `APPLICATION_ID` fail first at the step *Check the configuration* (`.github/workflows/check-config.sh`) when `APPLICATION_ID`, `DEVELOPER_NAME` or `DEVELOPER_EMAIL` is missing: "Missing repository configuration: ‹names›. See FORKING.md." With `APPLICATION_ID`, `build` uploads the unsigned developer build as the internal artifact `keltkey-dev-logging-unsigned`, kept for one day. Without it (a fork's pull request), it creates the default debug keystore (`./gradlew prepareDebugKeystore`), builds key-less, tests and lints, uploads the reports and uploads no APK.
  >   - `build-nolog` runs in parallel on pushes to the stable branches, listed once in the workflow's `on.push.branches` (now only `main`), and on manual runs with *LOGGING* set to `off`: it checks the configuration, builds the dev build without logging with its code scan and uploads `keltkey-dev-nolog-unsigned`.
  >   - `sign` and `sign-nolog` run after their build job when `APPLICATION_ID` is set. They check out nothing and run no Gradle and no cache: they download the unsigned APK, read both certificate lists of `APPLICATION_ID` at the run's commit through the GitHub API, decode the keystore, check that its certificate is on `‹APPLICATION_ID›.dev/certificates.txt` before signing, sign with `apksigner` of the runner's preinstalled build-tools 37.0.0, check the result and upload `keltkey-dev-logging-apk` or `keltkey-dev-nolog-apk` (see *CI* under [Developer and signed builds](#developer-and-signed-builds)). A pull request run without all four secrets skips signing with a notice; a push or manual run without them fails with "Missing repository secrets: ‹names›. See FORKING.md."
  >   - `combine` uploads both signed APKs as `keltkey-dev-apks` whenever both signing jobs ran.
  >
  >   CI builds no release. The workflow `verification-metadata.yml` keeps `gradle/verification-metadata.xml` current with its two jobs *verification metadata* and *push verification metadata* (see [Dependency verification](#dependency-verification)). The workflow `signing-certificates.yml` checks the proof of possession of a pull request that changes `app/signing-certificates/` (see [Developer and signed builds](#developer-and-signed-builds)).

- **Line 133** (caching): "Both jobs later get the signing secrets, so code that cannot be checked does not run in
  them." becomes "No build job has a secret, and code that cannot be checked does not run in CI." "so no Gradle
  process with the signing passwords in its environment is left running when the later steps run." becomes "so no
  Gradle process is left running when the later steps run. The signing jobs use no cache." The rest is unchanged.
- **Line 134** (the *Local* bullet) becomes:

  > - **Local:** Gradle never gets the dev key (post-build-signing M1). With `APPLICATION_ID` set, `./gradlew assembleDev` writes the unsigned developer build. Sign it with `docs/scripts/sign-dev-apk.sh`: it takes the APK that the last `assembleDev` wrote, signs it with `apksigner`, checks that its one signer is on `app/signing-certificates/‹APPLICATION_ID›.dev/certificates.txt` and deletes the signed file otherwise, and writes `‹APPLICATION_ID›.dev-logging.apk` or `-nolog.apk`; with `--phone` it then installs it with `adb -d install -r`, with `--emulator set` or `--emulator remove` it runs `docs/scripts/emulator-tee-bypass.sh --install set` or `--install remove`. `docs/scripts/sign-dev-apk.sh ‹file›-unsigned.apk` signs a named file. The helper reads only `KELTKEY_DEV_KEYSTORE_FILE` (path to the `.jks`) and `KELTKEY_DEV_KEY_ALIAS` (`keltkey-dev`), from the environment or else from `.env`. Type the passphrase at the helper's prompt (apksigner asks for it), or pipe it through standard input; never store it in `.env` or the shell environment. Signing needs the SDK's build-tools 37.0.0 (`sdkmanager "build-tools;37.0.0"`, or Studio's SDK Manager); key-less builds do not. With an invalid `APPLICATION_ID`, or without the folder `app/signing-certificates/‹APPLICATION_ID›.dev/`, every task that compiles, tests, lints or packages the dev build fails at `checkDevVariables`. Without `APPLICATION_ID`, the build is key-less.

- **Line 178** (`APPLICATION_ID`) becomes "- **`APPLICATION_ID`** is the app id, a build variable without a default
  (upstream sets `app.keltkey`). It must have two or more segments, each starting with a letter, with only letters,
  digits and `_`, and must not start with `localhost.`, which belongs to key-less builds. It chooses the developer
  build: with it, dev builds are `‹APPLICATION_ID›.dev` and unsigned, and an invalid value fails every dev build at
  `checkDevVariables` ("APPLICATION_ID ‹value› is not an app id: …"); without it, dev builds are key-less. A release
  build fails without it."
- **Line 179** (*Release check*): "unless `APPLICATION_ID` is set and valid and `DEVELOPER_NAME`, …" becomes "unless
  `APPLICATION_ID` is set and valid, the folder `app/signing-certificates/‹APPLICATION_ID›/` exists, and
  `DEVELOPER_NAME`, …"; after the quoted message it adds "A missing folder adds \"APPLICATION_ID is ‹id›, but
  app/signing-certificates/‹id›/ does not exist. Create it with certificates.txt (see FORKING.md).\"" The `LOGGING`
  sentence is unchanged.
- **Line 180** (*In GitHub*): "CI requires them, with the four keystore secrets, except on pull request runs without
  the keystore secret (fork pull requests, runs triggered by Dependabot), which build key-less and upload no APK" becomes
  "Pushes and manual runs require them, and so does a pull request run with `APPLICATION_ID`; a fork's pull request
  gets no variables and builds key-less, uploading no APK. The four keystore secrets reach only the signing jobs"; the
  link "(see [Dev and release builds](#dev-and-release-builds))" stays at the end.
- **Line 181** (*Certificate lists*) becomes:

  > - **Certificate lists.** One list per effective app id: `app/signing-certificates/‹APPLICATION_ID›.dev/certificates.txt` lists the certificates whose developer builds (`‹APPLICATION_ID›.dev`) show the policy, `app/signing-certificates/‹APPLICATION_ID›/certificates.txt` those of release builds (`‹APPLICATION_ID›`). Upstream's are `app/signing-certificates/app.keltkey.dev/certificates.txt`, holding only the dev keystore's certificate, and `app/signing-certificates/app.keltkey/certificates.txt`, for only the Play app signing certificates, empty until the first Play upload (see [Release procedure (Google Play)](#release-procedure-google-play)). A build compiles in only the list of its own effective app id, so a fork's folders have no effect on upstream's builds. One SHA-256 fingerprint per line in Play Console format (32 uppercase hex bytes separated by colons, `AB:CD:…`); lines starting with `#` are comments. A list may be empty, holding only comments: the build then compiles in an empty set and shows the stub, and for a developer build the signing steps refuse every key, naming its fingerprint. Every folder is checked in every build: a file directly in `app/signing-certificates/` (entries whose name starts with `.`, such as `.DS_Store`, are skipped), a folder not named after a valid app id, a folder without `certificates.txt` or with another file, a line in another format, a fingerprint twice in one file, or a fingerprint on both `‹X›/certificates.txt` and `‹X›.dev/certificates.txt` fails the build. A fingerprint may be in several folders otherwise. A listed certificate always comes from a keystore you create and back up, never from the default debug key; the upload key never goes on a list either. A change to a folder needs the proof of possession (below).

- **Lines 182–185** (*Build kinds*, without *First run*) become:

  > - **Build kinds.** `APPLICATION_ID` decides what a dev build is:
  >   - **Key-less**, without `APPLICATION_ID`: Gradle signs it with the default debug key. It has no certificate list, so it always shows the stub, and its app id and name carry the key hash ‹khash7› (see [Dev and release builds](#dev-and-release-builds)). `BuildConfig.SIGNING_KEY_ID` holds ‹khash7›. A key-less build that packaged an APK ends with the warning shown under [Emulator](#emulator).
  >   - **Developer**, with `APPLICATION_ID`: Gradle writes `‹APPLICATION_ID›.dev`, *KeltKey Dev*, unsigned, as `‹APPLICATION_ID›.dev-logging-unsigned.apk` or `-nolog-unsigned.apk`, with the list of `‹APPLICATION_ID›.dev/` compiled in. Android installs it only once it is signed. The signing steps, `docs/scripts/sign-dev-apk.sh` locally and the jobs `sign` and `sign-nolog` in CI, sign it only with a key on that list. They refuse an unlisted key, or any key while the list is empty, and name its fingerprint: "‹app id› is signed with ‹AA:BB:…›, which is not on app/signing-certificates/‹app id›/certificates.txt." (the helper, which deletes its signed output) or "‹app id› would be signed with ‹AA:BB:…›, which is not on app/signing-certificates/‹app id›/certificates.txt; add the fingerprint there (with its proof) or use the right key." (CI, before signing). Gradle has no unlisted build kind, because it never sees the key.

  Line 186 (*First run*) is unchanged.
- **Line 187** (*At run time*): the sentence "The app never refuses to run because of its signer; only the signing steps
  check the signer (post-build-signing M8)." is added at the end.
- **Line 188** (the *CI* bullet of *Developer and signed builds*) becomes:

  > - **CI** checks its configuration first (step *Check the configuration*, `.github/workflows/check-config.sh`): on pushes and manual runs, and on pull request runs with `APPLICATION_ID`, the run fails when one of `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL` is missing, naming them and never a value. The signing job `sign`, and `sign-nolog` for the build without logging, then signs the developer build and checks it: the APK's package is `‹APPLICATION_ID›.dev`; the keystore's certificate is on `app/signing-certificates/‹APPLICATION_ID›.dev/certificates.txt` before anything is signed; the signed APK has exactly one signer, the keystore's, with exactly one signer DN; input and output are aligned for 16 KB pages. The job prints the certificate in Play Console format to the job log ("Signing certificate SHA-256 (Play Console format): ‹fingerprint›", readable with `gh run view --log`) and writes the job summary, also when a check fails. The summary's first row is the certificate's CN (Common Name), such as `app.keltkey.dev`; the other rows say whether the APK was signed, whether the certificate is on the dev list, the size of the release list and whether both developer variables are set. A failed check stops the job before the upload; an empty release list gives a notice, and missing developer variables give a warning. A fork's pull request builds key-less, signed by Gradle with the runner's default debug key, and gets no signing job and no signing check.

- **Line 190** (*Build line*): "A key-less build adds its key hash: \"Build: local, key 2a56d07\", on a pull request
  \"Build: ‹owner›/‹repo›#‹n› (‹chash7›), key ‹khash7›\" (fork-ready-builds M13)." becomes "A build that shows the
  stub adds the key hash of the certificate that signed it: \"Build: local, key 2a56d07\", on a pull request
  \"Build: ‹owner›/‹repo›#‹n› (‹chash7›), key ‹khash7›\" (fork-ready-builds M13, post-build-signing M9). That is every
  key-less build, and a developer or release build signed with a key not on its list. A build that shows the policy
  names no key."
- **Lines 192–202**: the table of §11.1.
- **After line 204**, a new paragraph:

  > **Proof of possession** (spec `post-build-signing`). A pull request that adds, changes or deletes a folder in `app/signing-certificates/` runs the job *proof of possession* of the workflow `signing-certificates.yml`, read-only and without secrets. The proof is about app ids: does the owner of an app id control the DNS domain that app id names? For each changed folder the check takes the base app id (the folder name without a final `.dev`), writes its labels in reverse order with every `_` as `-`, and takes the registrable domain of that name by the bundled Public Suffix List (`app.keltkey` → `keltkey.app`, `io.github.jane.keltkey` → `jane.github.io`, `com.my_site.keltkey` → `my-site.com`). It reads the DNS TXT record `_keltkey-signing.‹domain›` and, only when that name has no TXT record, `https://‹domain›/.well-known/keltkey-signing.txt`, without following a redirect. Each entry is `‹full app id›=‹fingerprint›`, one per TXT string or per line of the file, several allowed; `‹full app id›=-` says that the app id has no certificates, and an empty or deleted folder needs it. The folder's resulting `certificates.txt` must equal the published fingerprints of its full app id as a set; otherwise the check fails, naming the folder, the domain and the source. The check runs only at pull request time: owners may remove the record after the merge, and nothing checks it again. It is not a security boundary, because a pull request runs its own version of the workflow; the maintainer's review is. [FORKING.md](FORKING.md), step 6, says how to publish a proof.

- **Line 227** (*Release procedure*, step 4) becomes "4. Publish the proof for them, one entry
  `app.keltkey=‹fingerprint›` per fingerprint in the TXT record `_keltkey-signing.keltkey.app` (see *Proof of
  possession* under [Developer and signed builds](#developer-and-signed-builds)); then add them to
  `app/signing-certificates/app.keltkey/certificates.txt` in a pull request, build again with a higher `versionCode`
  (an uploaded `versionCode` cannot be reused) and replace the bundle in the draft."
- **Line 388** (*Updating the Public Suffix List*): the sentence "The proof of possession (see [Developer and signed
  builds](#developer-and-signed-builds)) uses the same file, so a pull request that changes it also runs that check's
  test." is added after the first sentence.
- **The *Specs* table** gets the row "| — | Post-build signing: Gradle never gets the dev key | `post-build-signing` |"
  after `pinned-list-updates`.

### 11.4 `TESTS.md`

- **Line 11** (*Summary*): directly after "352 after the merge)" and before the following ";", the text " and 353–362
  (post-build signing, not run yet; 353–356 on GitHub before the merge, 357–361 by the maintainer, 362 after the
  merge)" is inserted.
- **Checks 281, 282, 284, 285, 341 and 344** keep their text (`keltkey-specs.md`); each gets a note in italics
  directly before its result:
  - 281: "*(Since post-build-signing, a local build is key-less when `APPLICATION_ID` is not set; Gradle no longer
    reads the `KELTKEY_DEV_*` variables.)*"
  - 282 and 285: "*(Since post-build-signing, Gradle never reads the dev keystore; the local build of this check is the
    key-less build without `APPLICATION_ID`.)*"
  - 284: "*(Since post-build-signing, every build that shows the stub names the key that signed it; see check 361.)*"
  - 341: "*(Since post-build-signing, a Dependabot run that gets the repository variables uploads the unsigned
    developer build, and its `sign` job uploads nothing; see check 362.)*"
  - 344: "*(Since post-build-signing, no build job has `HAS_DEV_KEY` or a secret: Dependabot's run and its re-run have
    a `sign` job that skips signing with a notice and uploads no signed APK, and the run after *Update branch* has a
    `sign` job that signs and uploads `keltkey-dev-logging-apk`.)*"
- **New checks** after 352:

  ```markdown
  353. ⬜ **The build job has no secret** — `build` references no secret, runs *Test the signing helper* and uploads `keltkey-dev-logging-unsigned` (1 day), which `apksigner verify` rejects. *Not run yet.*
  354. ⬜ **The signing job signs with the dev key** — `sign` has no checkout and no Gradle; its log and summary show `19:DB:C6:2D:88:8A:C7:A2:FE:DD:DF:D7:9B:5E:78:BC:89:79:03:E2:E6:C5:A8:4D:AB:2D:5D:44:7E:07:78:6A`, the CN, "On the list …: yes" and the empty release list; `keltkey-dev-logging-apk` has exactly that signer and is aligned. *Not run yet.*
  355. ⬜ **The dev build without logging** — a `workflow_dispatch` with *LOGGING* `off` passes `build-nolog`, `sign-nolog` and `combine`; `keltkey-dev-apks` holds both signed APKs and no unsigned one. *Not run yet.*
  356. ⬜ **The proof of possession** — fails before the TXT record `_keltkey-signing.keltkey.app` exists and passes after, `app.keltkey.dev` with 1 listed and 1 published, `app.keltkey` with 0 and `-`. *Not run yet.*
  357. ⬜ **Installing over the previous build** — the signed CI APKs install over the previous *KeltKey Dev* with `adb install -r`, keep the data, show the policy and no key in the build line. *Not run yet (by the maintainer).*
  358. ⬜ **The local helper with the dev key** — `docs/scripts/sign-dev-apk.sh --phone` with only the keystore file and alias in `.env` asks for the passphrase once, signs, installs over the CI build and leaves no `.idsig`; a wrong passphrase leaves no signed file. *Not run yet (by the maintainer).*
  359. ⬜ **The Phone run configurations** — with `APPLICATION_ID` in Studio's environment each builds, prompts in the Terminal tool window, signs and installs on the phone; without it, it installs a key-less build without a prompt. *Not run yet (by the maintainer).*
  360. ⬜ **The Emulator run configurations** — the prompt in the Terminal tool window, `app.keltkey.dev` installed on the emulator only with the bypass file set or removed; without `APPLICATION_ID` the key-less build installs without a prompt, also next to the signed developer APK of an earlier run. *Not run yet (by the maintainer).*
  361. ⬜ **The build line of a stub build** — a developer build signed by hand with a throwaway key shows the stub and "Build: local, key ‹khash7 of that key›"; a key-less build still shows its own key hash. *Not run yet (by the maintainer).*
  362. ⬜ **Fork and Dependabot pull requests** — a fork's pull request builds `localhost.keltkey.pr‹n›.k‹khash7›` without an APK and `sign` is skipped; a Dependabot pull request builds, and `sign` is skipped or ends with the notice without uploading. *Not run yet (after the merge).*
  ```

### 11.5 `.env.example` and `.kiro/steering/keltkey-build-env.md`

`.env.example` is replaced by:

```sh
# KeltKey build variables. Copy this file to .env (never committed) and run
#   dotenvx run -- ./gradlew assembleDev
# A key-less dev build needs none of them, so everything here is commented out. See TECHNICAL.md, Building and
# Developer and signed builds.

# --- App id and developer (all three required for release builds) ---
# With APPLICATION_ID, dev builds are the unsigned developer build <APPLICATION_ID>.dev; sign it with
# docs/scripts/sign-dev-apk.sh.
# APPLICATION_ID=app.keltkey
# DEVELOPER_NAME=
# DEVELOPER_EMAIL=

# --- Dev signing key: read only by docs/scripts/sign-dev-apk.sh; Gradle never reads them ---
# The passphrase is never stored here: apksigner asks for it, or you pipe it to the helper.
# KELTKEY_DEV_KEYSTORE_FILE=/path/outside/the/repository/keltkey-dev.jks
# KELTKEY_DEV_KEY_ALIAS=keltkey-dev

# --- Logging ---
# Dev builds: unset = on. Do not set LOGGING here: a release build requires it and must get it on the command line
# (LOGGING=off dotenvx run -- ./gradlew bundleRelease), so a dev setting here never turns a release into one with
# logging.
# LOGGING=on
```

`.kiro/steering/keltkey-build-env.md` gets this section after *Gate* (line 63 stays: release builds still need those
variables, and `app.keltkey/` exists):

```markdown
## Signing

The gate builds key-less. With `APPLICATION_ID` set, `assembleDev` writes an unsigned APK
(`‹APPLICATION_ID›.dev-logging-unsigned.apk`), which `apksigner verify` rejects and Android does not install. To check
signing, create a throwaway PKCS12 key with `keytool` under `build/` and a scratch folder
`app/signing-certificates/‹scratch id›.dev/` with its fingerprint, build with `APPLICATION_ID=‹scratch id›`, and sign
with `docs/scripts/sign-dev-apk.sh`, its passphrase piped to the helper's standard input from a file under `build/`.
Delete the key and the scratch folder afterwards and never commit either. Gradle names no `KELTKEY_DEV_*` variable, and
no password is put into an environment variable.
```

### 11.6 `i18n/TRANSLATION_KEYS.md`, `tools/test-apps/README.md`, `README.md`

`info_build_key` is now used in every build that shows the stub (M9). Per `keltkey-i18n.md` ("Change only where or how
a text is used"), the catalog contexts change and no string does:

- **Line 467** (`info_build`): "in a version signed with the default debug key it is `info_build_key` (\"local, key
  2a56d07\")" becomes "in a version that shows the privacy policy stub, such as one signed with the default debug key,
  it is `info_build_key` (\"local, key 2a56d07\")".
- **Line 469** (`info_build_key`): "Fills `%1$s` of `info_build` in a version signed with the default debug key."
  becomes "Fills `%1$s` of `info_build` in a version that shows the privacy policy stub, such as one signed with the
  default debug key."; "`%1$s` is the build's origin (`info_build_local`, or a pull request with its commit hash
  such as `keltauth/keltkey-android#5 (c06d0b2)`)" becomes "`%1$s` is the build's origin (`info_build_local`, a pull
  request with its commit hash such as `keltauth/keltkey-android#5 (c06d0b2)`, or a push such as
  `keltauth/keltkey-android@c06d0b2`)"; "`%2$s` the key hash, the first 7 characters of the signing key's fingerprint (`2a56d07`)"
  becomes "`%2$s` the key hash, the first 7 characters of the fingerprint of the key that signed this version
  (`2a56d07`)".
- **Every catalog folder:** each translation of `info_build_key` names the key or the signing key ("key",
  "Schlüssel", "signeringsnyckel", "署名鍵", …), which still fits; no folder changes.

`tools/test-apps/README.md` line 53: "A dev build's id depends on its signing key;" becomes "A dev build's id depends
on `APPLICATION_ID` and, for a key-less build, on its signing key;".

`README.md` stays unchanged (§2); its hits are in §11.9.

### 11.7 Comments of scripts, workflows and run configurations

`.github/workflows/build-apk.yml` (the code changes are §7; these are its comments):

| Line | New comment |
|---|---|
| 30–34 | `# No build job references a secret (post-build-signing M14): Gradle, its plugins and the cache never run where the dev key is. Only the signing jobs sign and sign-nolog get the four KELTKEY_DEV_* secrets (post-build-signing M15). GitHub decides which run gets them (dependency-verification M15): a pull_request run from a fork gets none and no variables, also after approval and on a re-run; a run Dependabot triggers gets only Dependabot secrets, and that store stays empty. A run the maintainer triggers on a Dependabot pull request gets the dev key in its signing jobs (dependency-verification M16); a re-run keeps the privileges of the run's original actor. vars.APPLICATION_ID decides whether a run builds the developer build.` (wrapped at 120 columns) |
| 39, 148 | `# sdkmanager; the signing jobs use the same version at its preinstalled path (post-build-signing M15)` |
| 57–58 | `# basic: the open-source cache on the GitHub Actions cache. The default provider, enhanced, loads the proprietary gradle-actions-caching library, and code that cannot be checked does not run in CI.` |
| 63 | `# A wrong checksum must fail the build (dependency-verification M21, T19).` |
| 67–68 | `# Fails early, naming every missing variable (fork-ready-builds M14). On a pull request only when APPLICATION_ID is set (post-build-signing T13).` |
| 104–105 | `# Every Gradle call in this job runs with --no-daemon, so no Gradle process is left running after its step.` |
| 108–109 | removed with the step |
| new, above the unsigned upload | `# The unsigned developer build for sign (post-build-signing T13): internal, kept one day, not installable.` |
| 140–142 | `# The dev build without logging (release-without-logging M28), in parallel to build: on pushes to the stable branches and on manual runs with LOGGING off. Never on pull requests. The canary runs only in build, which builds the same commit in the same run.` |
| 171 | `# Fails early, naming every missing variable (fork-ready-builds M14).` |
| 224 | `# Both signed dev APKs in one artifact whenever both signing jobs ran (release-without-logging M28); skipped with sign-nolog.` |

The comments at lines 5–6, 8–9, 11–12, 18, 85–86, 96, 99, 102, 166, 187 and 196 stay; the signing jobs' comment is
in §7.2.

`.github/workflows/check-config.sh`, lines 2–8 become:

```bash
# Checks that this repository's GitHub Actions configuration is complete before anything is built
# (fork-ready-builds M14; post-build-signing T16). Runs on every push and manual run, and on a pull request run with
# APPLICATION_ID set (post-build-signing T13). The signing jobs check the signing secrets (post-build-signing M16).
# Never prints a value, only the names of the missing ones.
#
# Inputs: APPLICATION_ID, DEVELOPER_NAME, DEVELOPER_EMAIL (variables).
```

`docs/scripts/emulator-tee-bypass.sh`:

- Lines 9–19 become:

  ```sh
  #   --install  first installs the dev APK of the last ./gradlew assembleDev
  #              (app/build/outputs/apk/dev/<application id>-logging.apk or -nolog.apk) on the emulator with
  #              adb -e install -r, then sets or removes the file as without it. A developer build must be signed
  #              first (docs/scripts/sign-dev-apk.sh); the script says so when it finds only an unsigned APK.
  #
  # Only the emulator is changed (adb -e), never a connected phone. Without a package, the script acts on every
  # KeltKey dev build installed on the emulator: localhost.keltkey.k<khash7>, localhost.keltkey.pr<n>.k<khash7> and
  # each folder name in app/signing-certificates/ that ends in .dev (post-build-signing T12). Then it force-stops each
  # package and starts it, so KeltKey reads the new state at once.
  #
  # adb comes from find_adb of docs/scripts/sdk-tools.sh: $ANDROID_HOME/platform-tools, then sdk.dir in
  # local.properties, then ~/Library/Android/sdk (macOS) and ~/Android/Sdk (Linux), then PATH. Exit status: 0 done,
  # 1 failed, 2 usage.
  ```

- Line 36 (the comment of the local `find_adb`) goes with the function, which moves to `sdk-tools.sh` (§5.1).
- Line 61: "The app id rules of app/build.gradle.kts" becomes "The app id pattern of buildSrc's AppIds.kt".
- Line 66 becomes `# The developer build ids: each folder name in app/signing-certificates/ that ends in .dev (post-build-signing T12).`
- Lines 74–75 stay: `app/build.gradle.kts` still names the signed outputs (§3.6), and the helper writes them.

`docs/scripts/update-verification-metadata.sh`: line 61 becomes `# 3. A key-less build: no build variable reaches
Gradle.`; lines 62–63 lose the four `KELTKEY_DEV_*` names (§7.4). Lines 8, 10, 74, 75, 78 and 79 stay: the script
still runs key-less and its release step's folder `app.keltkey/` exists.

`.github/workflows/check-signing.sh` and `decode-keystore.sh` are deleted (§7.4), with all their hits. The six
`.run/*.run.xml` are rewritten as §6.1 (their hits are the configuration names and types, and `installDev` of the two
*Phone, …* files).

### 11.8 New text elsewhere

The comment headers of the new files (`sign-dev-apk.sh`, `sdk-tools.sh`, `sign-dev-apk-test.sh`,
`signing-certificates.yml`, `check-signing-proof.py`, `check-signing-proof-test.py`) cite this spec's decisions and
name no removed thing (`HAS_DEV_KEY`, `check-signing.sh`, `decode-keystore.sh`, `debug.txt`, `release.txt`,
`invalid.`).

### 11.9 The search and the hits that stay

The search, run on `origin/main` at `ef8cb3c` from the repository root, prints one line per hit as `file:line:text`:

```sh
FILES=(README.md FORKING.md TECHNICAL.md TESTS.md .env.example i18n/TRANSLATION_KEYS.md '.kiro/steering/*' \
  'docs/scripts/*' tools/test-apps/README.md '.github/workflows/*' '.run/*')
CI='debug\.txt|release\.txt|signing-certificates|invalid\.|localhost\.keltkey\.pending|installDev|signingConfig|KELTKEY_DEV_|keystore|key-less|keyless|own key|prepareDebugKeystore|HAS_DEV_KEY|decode-keystore|check-signing|check-config|signed with|APPLICATION_ID|\.dev\b|run configuration|apksigner|unsigned|dev key|secret|listed|debug key|Run ▶|signing|signed|\(step [0-9]|seven|four variables'
CS='Pending|Phone|Emulator'
{ git grep -n -i -E "$CI" origin/main -- "${FILES[@]}"; git grep -n -E "$CS" origin/main -- "${FILES[@]}"; } \
  | sed 's/^origin\/main://' | sort -t: -k1,1 -k2,2n -u
```

It finds 435 lines. Each is changed in §11.1–§11.7, or stays because it is still true:

| File | Changed (where) | Stays, still true |
|---|---|---|
| `FORKING.md` (37) | all: the file is replaced (§11.2) | — |
| `TECHNICAL.md` (83) | 9, 25, 33, 37, 46, 61, 64, 65, 98, 99, 112, 113, 119, 124, 131, 133, 134, 178–185, 187, 188, 190, 192–202, 227 (§11.3) | 21, 79–82, 139, 142, 148–150, 154, 156, 158, 252, 254, 259 (Android Keystore, signing in, secret keys, listed sites); 35 (the script still runs key-less with the build variables unset); 40, 42 (the Dependabot secrets store and the fork options); 48, 162 (headings); 84, 88 (the key-less warning); 100, 101, 108 (logging builds; the debug key still signs key-less builds; both dev builds share one key); 122, 125, 129 (the keytool command, the `base64` comment and its note, R10.5); 164, 167, 168, 172 (the policy and stub texts); 186 (first run); 189 (reading a fingerprint of a signed APK); 204 (whose name the policy shows); 208, 212, 215, 224, 226 (release procedure); 245 (the Info page); 375 (the pinned-list job); 439 (the *Specs* row of `signed-build-policy`) |
| `TESTS.md` (47) | 11, 290 (281), 291 (282), 293 (284), 294 (285), 350 (341), 353 (344) (§11.4) | 5, 13, 25, 43, 44, 58, 84, 90, 159, 229, 232, 236, 240, 254, 261, 262, 266, 281, 285, 321, 323, 328, 330, 331, 333, 344, 355 (other features: signing in, secrets of codes, listed items, emulator); 15 (the developer build is still *KeltKey Dev*); 28 (10), 288 (279), 297 (288), 299–301 (290–292), 304 (295), 312 (303), 346 (337), 348 (339), 354 (345), 359 (350): still true, with a `sign` job holding the dev key where a check names it |
| `README.md` (14) | — | 42, 48, 51 (the artifact `keltkey-dev-nolog-apk`, `app.keltkey.dev-nolog.apk` and `adb install -r` with the same key are unchanged); 182 (copies not signed by a recognised developer show the stub); 7, 19, 36, 81, 82, 88, 120, 124, 207, 211 (other topics) |
| `i18n/TRANSLATION_KEYS.md` (85) | 467, 469 (§11.6) | 476, 477 (the stub texts still fit: a certificate is still added to `app/signing-certificates`); the other 81 lines are other messages (signing in, secret keys, listed sites, signed apps) |
| `.kiro/steering/keltkey-build-env.md` (1) | the new *Signing* section (§11.5) | 63 |
| `.kiro/steering/keltkey-i18n.md` (5) | — | 66 (`app.keltkey.dev` is still the developer build); 58, 77, 126, 226 (other topics) |
| `tools/test-apps/README.md` (4) | 53 (§11.6) | 6, 69, 75 (the test apps' own signing; Android Keystore) |
| `.env.example` (9) | all: the file is replaced (§11.5) | — |
| `docs/scripts/emulator-tee-bypass.sh` (7) | 14, 15, 66, 138 (§11.7); 68, 70 (the body of `dev_ids`, §6.2) | 3 |
| `docs/scripts/update-verification-metadata.sh` (9) | 61, 62, 63 (§7.4, §11.7) | 8, 10, 74, 75, 78, 79 |
| `docs/scripts/mklink.py` (4) | — | 8, 21, 22, 28 (TOTP test secrets) |
| `.github/workflows/build-apk.yml` (61) | all except those that stay: the jobs are rewritten (§7.1–§7.3, §11.7) | 8, 9, 85, 96, 99 (comments that stay); 40, 149 (`APPLICATION_ID` from `vars`); 87, 89 (the step *Prepare the debug keystore* and its command; its condition, line 88, changes) |
| `.github/workflows/check-config.sh` (6) | 3, 4, 7, 8, 12, 13 (§7.4, §11.7) | — |
| `.github/workflows/check-signing.sh` (40), `decode-keystore.sh` (9) | deleted (§7.4) | — |
| `.github/workflows/compare-pinned-lists.py`, `update-pinned-lists.sh`, `update-pinned-lists-test.sh`, `update-pinned-lists.yml`, `verification-metadata.yml` (6) | — | browser signing certificates, listed issues, "no secret"; the Dependabot secrets store |
| `.run/*.run.xml` (8) | all: rewritten (§6.1) | — |

The search covers the terms that this change makes false; sentences that are false without one of them were found by
reading the affected sections: `TECHNICAL.md` lines 13–14 and 388, `TESTS.md` check 284, and the comments of
`emulator-tee-bypass.sh` lines 9–11, 18–19 and 61, all listed above.

## 12. Security notes

- No build job has a secret, so Gradle, its plugins, its dependencies and the setup-gradle cache never run where the
  dev key is. Locally the passphrase reaches only `apksigner`, through its prompt or standard input, and no password
  is kept in a variable (M24). Nothing checks variable names: such a check would let a secret in any other variable
  through and so give false security. What keeps a secret away from Gradle is that no password is put into its
  environment, which `.env.example`, `TECHNICAL.md` and `FORKING.md` state (§11).
- The signing job still signs whatever APK the build job produced for a branch of this repository. The app id check
  and the list check limit what it signs, and the list comes from the commit, not from the build job. A GitHub
  environment for the signing jobs is a later step.
- For a pull request from a branch of this repository, the workflow file itself comes from that branch; people who can
  push branches are trusted with the key today too.
- The proof check runs the pull request's own code and could be edited by it. It makes the maintainer's review
  easier, and it makes a hostile removal of an owner's certificate (a denial of service against that owner) need the
  owner's `=-`. It is not a security boundary (M19).
- The unsigned artifact holds the same code as the signed one and is kept for one day; it adds no exposure.
- `keytool` gets the password with `-storepass:env`, `apksigner` with `env:` or its prompt; neither appears on a
  command line or in a log.

## 13. Facts to verify first (T22)

| # | Fact | How | If it does not hold |
|---|---|---|---|
| F1 | AGP 9.5.3 creates no `installDev` and no `validateSigningDev` for the unsigned dev variant, and tests, lint, the R8 build without logging, `checkDevNoLogging` and `checkDevAssets` work with and without `APPLICATION_ID`; the unsigned APK fails `apksigner verify`. | verified before this spec (feasibility check) | — |
| F2 | A Shell Script configuration with `EXECUTE_IN_TERMINAL` true runs in the Terminal tool window and can carry a before-launch Gradle task. | verified in the JetBrains sources before this spec | — |
| F3 | `preDevBuild` precedes `assembleDev`, `testDevUnitTest` and `lintDev`, so `checkDevVariables` fails each with an invalid `APPLICATION_ID` and with a missing `.dev` folder. | run the three with `APPLICATION_ID=org.example.missing` | make `compileDevKotlin`, `testDevUnitTest` and `lintAnalyzeDev`, whichever did not fail, depend on `checkDevVariables` |
| F4 | `zipalign -c -P 16 -v 4` passes on AGP's unsigned output; apksigner 37.0.0 accepts `--alignment-preserved`, and the same check passes on its output. | the local gate's signing | input check fails: stop and ask the maintainer; output check fails: drop `--alignment-preserved`, and if it still fails, stop and ask the maintainer |
| F5 | GitHub accepts the YAML anchor and alias between `sign` and `sign-nolog`. | the pull request's first run | write the step list out twice, identical, with a comment saying they must stay identical |
| F6 | The runner image has `/usr/local/lib/android/sdk/build-tools/37.0.0` with `apksigner`, `zipalign` and `aapt2`, `keytool` on `PATH` (else `$JAVA_HOME/bin/keytool`), and `dig` (image 20261122 lists build-tools 37.0.0 and `dnsutils`). | the first `sign` and proof runs | `keytool` only under `$JAVA_HOME/bin`: call it there; anything else missing: stop and ask the maintainer |
| F7 | `gh api` with `contents: read` reads a file at the pull request merge commit `GITHUB_SHA`. | check 354 | stop and ask |
| F8 | `aapt2 dump packagename` exists in build-tools 37.0.0. | the local gate | use `aapt2 dump badging` and its `package: name='…'` |
| F9 | `variant.artifacts.getBuiltArtifactsLoader().load(…)` in AGP 9.5.3 lists exactly Gradle's APK, so `checkDevAssets` and `checkDevNoLogging` pass with a non-zip `x-nolog.apk` next to it while `packageDev` is up to date. | the local gate (§10.5) | stop and ask the maintainer |

## 14. Manual checks

Checks 353–362 of [device-test.md](device-test.md). The implementer runs 353–356 on this change's pull request; 356
waits for the maintainer's TXT record (M20). The maintainer runs 357–361 on his phone, an emulator and Android Studio.
Check 362 waits for the first fork and Dependabot pull requests after the merge.
