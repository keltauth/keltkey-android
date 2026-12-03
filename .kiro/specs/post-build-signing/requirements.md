# Requirements: post-build signing

Related: [design](design.md) ("M*n*", "T*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [i18n rules](../../steering/keltkey-i18n.md)

## Introduction

Until now Gradle signed a dev build with the dev key whenever the four `KELTKEY_DEV_*` variables were set, locally and
in CI, so Gradle, its plugins and every dependency ran in a process that had the key. After this change the dev key
never reaches Gradle, in CI or locally. With `APPLICATION_ID` set, Gradle builds the dev build `‹APPLICATION_ID›.dev`
unsigned. A separate step signs it with `apksigner`: in CI a signing job without checkout and without Gradle, locally
a helper script that the shared Android Studio run configurations call. Without `APPLICATION_ID` a dev build stays
key-less, signed with the default debug key, as today. Release builds stay unsigned in Gradle.

The certificate lists move to one folder per effective app id,
`app/signing-certificates/‹effective app id›/certificates.txt`. A pull request that changes a folder must prove that
its author controls the app id's domain, through a DNS TXT record or a file on the domain's web server. The Info page's
build line names the actual signer's key hash whenever the app shows the privacy policy stub.

The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log-authority), which is
the authority.

## Glossary

- **Dev key:** the keystore of `keltauth/keltkey-android`'s dev builds (or a fork's own), named by
  `KELTKEY_DEV_KEYSTORE_FILE` and `KELTKEY_DEV_KEY_ALIAS` locally and held in the four `KELTKEY_DEV_*` secrets in CI.
- **Key-less build:** a dev build without `APPLICATION_ID`, signed by Gradle with the default debug key:
  `localhost.keltkey.k‹khash7›`, or `localhost.keltkey.pr‹n›.k‹khash7›` on a GitHub Actions pull request.
- **Developer build:** a dev build with `APPLICATION_ID` set: `‹APPLICATION_ID›.dev`, *KeltKey Dev*. Gradle outputs it
  unsigned; it becomes installable only through a signing step.
- **Effective app id:** `APPLICATION_ID` for the release build type, `‹APPLICATION_ID›.dev` for the dev build type.
- **List:** `app/signing-certificates/‹effective app id›/certificates.txt`, the SHA-256 fingerprints in Play Console
  format of the certificates whose builds of that app id show the privacy policy. An **empty list** holds only comments.
- **Signing step:** the CI signing job (`sign`, `sign-nolog`) or the local helper `docs/scripts/sign-dev-apk.sh`.
- **‹khash7›:** the first 7 lowercase hex characters of a signing certificate's SHA-256 (fork-ready-builds T3).
- **Base app id:** a folder name without a final `.dev`.
- **Proof domain:** the domain an app id names: the registrable domain, by the Public Suffix List, of the base app
  id's labels in reverse order with every `_` written as `-` (`app.keltkey` → `keltkey.app`;
  `io.github.jane.keltkey` → `jane.github.io`; `com.my_site.keltkey` → `my-site.com`).
- **Proof:** the entries `‹full app id›=‹fingerprint›` or `‹full app id›=-` published in the DNS TXT record
  `_keltkey-signing.‹proof domain›` or, when no such TXT record exists, in
  `https://‹proof domain›/.well-known/keltkey-signing.txt`.

## Requirements

### Requirement 1: Gradle never gets the dev key (M1, M2, M3, M24)

1. Gradle code (`app/`, `buildSrc/`, `settings.gradle.kts`, `build.gradle.kts` and the init scripts) SHALL name no
   `KELTKEY_DEV_*` variable: it SHALL neither read nor check one, and no Gradle check SHALL fail because one is set
   (M24). Gradle SHALL read no keystore other than AGP's default debug keystore, and that one only for a key-less
   build.
2. WHEN `APPLICATION_ID` is set, THEN the dev build type SHALL have no signing configuration; `assembleDev` SHALL write
   `app/build/outputs/apk/dev/‹APPLICATION_ID›.dev-logging-unsigned.apk` (or `-nolog-unsigned.apk` with `LOGGING=off`),
   named *KeltKey Dev*, and SHALL read no debug keystore.
3. WHEN `APPLICATION_ID` is not set, THEN a dev build SHALL be a key-less build as today (app id, name, stub, warning,
   first-run keystore creation), except the pull request app id of Requirement 6.
4. Release builds SHALL stay unsigned in Gradle, with `checkReleaseVariables` as today plus Requirement 2.4.
5. Unit tests, lint, the dev build without logging (R8), `checkDevNoLogging` and `checkDevAssets` SHALL work with and
   without `APPLICATION_ID`.
6. `./gradlew prepareDebugKeystore` SHALL succeed without doing anything when `APPLICATION_ID` is set.
7. `checkDevNoLogging`, `checkDevAssets` and their release counterparts SHALL open only the APKs that the build's
   `output-metadata.json` names, so a signed copy or a partial file next to Gradle's output never fails them.

### Requirement 2: Certificate lists (M4–M7)

1. Every entry of `app/signing-certificates/` whose name does not start with `.` SHALL be a folder named after a valid
   app id (not starting with `localhost.`) holding exactly one file, `certificates.txt`, besides entries starting with
   `.`; otherwise every build SHALL fail, naming the folder.
2. `certificates.txt` SHALL hold zero or more fingerprints in Play Console format, one per line, with `#` comment lines
   and blank lines allowed; a malformed or repeated line SHALL fail every build, naming the file and line.
3. WHEN folders `X/` and `X.dev/` both exist and one fingerprint is on both lists, THEN every build SHALL fail, naming
   the fingerprint and both files.
4. WHEN `APPLICATION_ID` is set and the folder of a build type's effective app id does not exist, THEN the build of
   that type SHALL fail with a message naming the missing folder and FORKING.md: for the dev build type every task that
   compiles, tests, lints or packages it, for the release build type `assembleRelease` and `bundleRelease` (through
   `checkReleaseVariables`). The other build type SHALL be unaffected, and configuration and `help` SHALL not fail.
5. The `BuildConfig.POLICY_CERTIFICATES` of a build SHALL be the list of its effective app id, possibly empty; a
   key-less build's SHALL be empty.
6. An empty list SHALL be allowed for both build types (M5).
7. Upstream's lists SHALL be `app/signing-certificates/app.keltkey.dev/certificates.txt` with the dev key
   `19:DB:C6:2D:88:8A:C7:A2:FE:DD:DF:D7:9B:5E:78:BC:89:79:03:E2:E6:C5:A8:4D:AB:2D:5D:44:7E:07:78:6A` and
   `app/signing-certificates/app.keltkey/certificates.txt`, empty; `debug.txt` and `release.txt` SHALL be gone.

### Requirement 3: At run time (M8, M9)

1. The app SHALL NOT refuse to run because of its signer; the policy or the stub SHALL be decided as today
   (signed-build-policy M3).
2. WHEN the app shows the stub and Android reports exactly one current signer, THEN the Info page's build line SHALL
   show that signer's ‹khash7› with `info_build_key` ("Build: ‹origin›, key ‹khash7›").
3. WHEN the app shows the stub and the signer cannot be read, THEN the build line SHALL show `BuildConfig.SIGNING_KEY_ID`
   with `info_build_key` if it is not empty, and the origin alone otherwise.
4. WHEN the app shows the policy, THEN the build line SHALL be the origin alone, as today.
5. No string SHALL be added or changed.
6. The contexts of `info_build` and `info_build_key` in `i18n/TRANSLATION_KEYS.md` SHALL say that the key hash is
   shown in every build that shows the stub; no catalog folder SHALL change.

### Requirement 4: Local signing helper (M10, M24)

1. Without APK arguments, `docs/scripts/sign-dev-apk.sh` SHALL take the one APK that
   `app/build/outputs/apk/dev/output-metadata.json` names (the output of the last `assembleDev`) and fail when that file
   is missing or does not name exactly one existing APK. With APK arguments (and no option) it SHALL sign each named
   unsigned APK. It SHALL sign with `apksigner sign` from the SDK's build-tools 37.0.0, deriving the app id from the
   file name and checking it against the APK's package name.
2. It SHALL take only the keystore file and alias from the environment, as `KELTKEY_DEV_KEYSTORE_FILE` and
   `KELTKEY_DEV_KEY_ALIAS`, or else from the repository's `.env`. It SHALL read no password variable, warn about
   none, and never accept a password as an argument; the passphrase SHALL come from apksigner's own terminal prompt,
   or from standard input when standard input is not a terminal (M24).
3. It SHALL write `‹app id›-logging.apk` or `‹app id›-nolog.apk` next to the input, with v1 and v4 signing off. Without
   APK arguments it SHALL first delete every other APK and every `.idsig` file in `app/build/outputs/apk/dev/`; with
   APK arguments, only each output and its `.idsig`. An interrupted or failed run SHALL leave no partial output.
4. After signing it SHALL verify that the output has exactly one signer whose fingerprint is on
   `app/signing-certificates/‹app id›/certificates.txt` and that it is aligned; otherwise it SHALL delete the output
   and fail with "‹app id› is signed with ‹fingerprint›, which is not on
   app/signing-certificates/‹app id›/certificates.txt." (or the alignment or signer-count reason).
5. With `--phone` it SHALL then install the signed APK with `adb -d install -r`; with `--emulator set|remove` it SHALL
   then run `docs/scripts/emulator-tee-bypass.sh --install set|remove`. In both modes, WHEN the APK of
   `output-metadata.json` is a key-less build, THEN it SHALL skip signing and install that one, needing no
   build-tools 37.0.0 for it. `--phone` and `--emulator` SHALL not take APK arguments.
6. Exit status 0 on success, 1 on failure, 2 on a usage error.

### Requirement 5: Android Studio (M11)

1. *Phone, with logging* and *Phone, without logging* SHALL be Shell Script run configurations with the before-launch
   Gradle task `assembleDev` (`LOGGING` `on` or `off`) that run the helper with `--phone` in the Terminal tool window
   (`EXECUTE_IN_TERMINAL` true).
2. The four *Emulator, …* configurations SHALL run the helper with `--emulator set` or `--emulator remove` in the
   Terminal tool window, after the same before-launch task as today.
3. `TECHNICAL.md` SHALL say that Studio's plain *Run ▶* works only for key-less builds, and how Studio's Gradle gets
   `APPLICATION_ID`.

### Requirement 6: App ids (M12, M13)

1. A key-less build on a GitHub Actions pull request SHALL be `localhost.keltkey.pr‹n›.k‹khash7›`, named
   *KeltKey PR #‹n›*.
2. The release placeholder without a valid `APPLICATION_ID` SHALL be `localhost.keltkey.unset`.
3. `APPLICATION_ID` and folder names SHALL be rejected only for starting with `localhost.` (besides the pattern); the
   `invalid.` namespace SHALL be gone from code and current documentation.

### Requirement 7: CI build jobs (M14, M17)

1. The jobs `build` and `build-nolog` of `.github/workflows/build-apk.yml` SHALL reference no `secrets.` context and
   decode no keystore; `vars.APPLICATION_ID` SHALL be the only signal for a developer build.
2. WHEN `APPLICATION_ID` is set, THEN each SHALL upload its unsigned APK as the artifact `keltkey-dev-logging-unsigned`
   or `keltkey-dev-nolog-unsigned` with a retention of 1 day; WHEN it is empty, THEN `build` SHALL prepare the debug
   keystore, build key-less and upload no APK, and `build-nolog` SHALL fail at *Check the configuration*.
3. The verification canary, the tests, lint, the reports artifact and the code scan SHALL stay as today.
4. A push or manual run without `APPLICATION_ID`, `DEVELOPER_NAME` or `DEVELOPER_EMAIL` SHALL fail at *Check the
   configuration*, naming them; a pull request run SHALL run that check only when `APPLICATION_ID` is set.

### Requirement 8: CI signing jobs (M15–M17)

1. Jobs `sign` (needs `build`) and `sign-nolog` (needs `build-nolog`) SHALL run when `vars.APPLICATION_ID` is set, with
   no checkout, no Gradle, no cache and no third-party action, and SHALL be the only jobs that reference the four
   `KELTKEY_DEV_*` secrets.
2. Their logic SHALL be inline in the workflow, with a comment that says why.
3. They SHALL use `/usr/local/lib/android/sdk/build-tools/37.0.0` and fail if `apksigner`, `zipalign` or `aapt2` is
   missing there.
4. WHEN a pull request run lacks any of the four secrets, THEN the job SHALL skip its remaining steps and succeed with a
   notice; WHEN a push or manual run lacks any, THEN it SHALL fail, naming the missing secrets (M16).
5. In this order they SHALL: download the unsigned artifact; read both lists of `APPLICATION_ID` at the run's commit;
   decode the keystore into `$RUNNER_TEMP` with `umask 077`; check the APK's package name with `aapt2`; check that the
   keystore's certificate is on the dev list before signing; check alignment; sign; check exactly one signer equal to
   the keystore's certificate; check alignment again; write the job summary; upload `keltkey-dev-logging-apk` or
   `keltkey-dev-nolog-apk`; and always remove the keystore.
6. A failed check SHALL stop the job before the upload, after the job summary and log line with the fingerprint are
   written.
7. The job summary SHALL hold the rows of today's *Check the signing certificate*: the certificate's CN, its SHA-256 in
   Play Console format, what signed it, whether it is on the dev list, the release list's size, and the developer
   variables' state.
8. `combine` SHALL need `sign` and `sign-nolog` and otherwise stay as today.

### Requirement 9: Proof of possession (M18–M20, M23)

1. A pull request whose diff adds, changes or deletes anything under `app/signing-certificates/` SHALL run the job
   *proof of possession*, read-only and without secrets.
2. For each changed folder it SHALL derive the proof domain with the bundled Public Suffix List, by the rules of
   `PublicSuffixList.kt` (including their conversion of rules to ASCII), after writing every `_` of the reversed base
   app id as `-`, and fail the folder when that name has no registrable domain.
3. It SHALL read the DNS TXT record `_keltkey-signing.‹proof domain›` and, only when that name has no TXT record, the
   file `https://‹proof domain›/.well-known/keltkey-signing.txt`.
4. It SHALL pass a folder only when the published fingerprints for the folder's full app id equal the folder's
   resulting `certificates.txt` as a set; a deleted folder or an empty list SHALL need the explicit entry
   `‹full app id›=-` and no fingerprint entry for that id.
5. It SHALL fail when an entry is malformed, when a source cannot be read (other than a missing TXT record or a
   missing file), and when no entry names the folder's app id, naming the folder, the domain and the source.
6. `TECHNICAL.md` and `FORKING.md` SHALL say that the check runs only at pull request time, that owners may remove the
   record after the merge, and that it is not a security boundary: the maintainer's review is.

### Requirement 10: Scripts and documentation (M17, M21, M22, M24)

1. `.github/workflows/check-signing.sh` and `decode-keystore.sh` SHALL be removed; `check-config.sh` SHALL check only
   `APPLICATION_ID`, `DEVELOPER_NAME` and `DEVELOPER_EMAIL`; `update-verification-metadata.sh` SHALL drop the four
   `KELTKEY_DEV_*` names from its `unset` line and keep unsetting `APPLICATION_ID`, `DEVELOPER_NAME`,
   `DEVELOPER_EMAIL`, `LOGGING`, `PR_NUMBER` and `PR_HEAD_SHA`.
2. `docs/scripts/emulator-tee-bypass.sh` SHALL recognise `localhost.keltkey.pr‹n›.k‹khash7›` and the developer builds of
   every folder whose name ends in `.dev`, and say to run the helper when only an unsigned APK exists.
3. `FORKING.md`, `TECHNICAL.md`, `TESTS.md`, `.env.example`, `.kiro/steering/keltkey-build-env.md`,
   `i18n/TRANSLATION_KEYS.md`, `tools/test-apps/README.md` and the comments of the changed scripts, workflows and run
   configurations SHALL describe the new behaviour with no contradiction left; every line that the search of design
   §11.9 finds SHALL be changed as design §11 says, or stay because it is still true. `README.md` changes only where
   it describes signing or installation.
   `.env.example` SHALL have no password line, and `TECHNICAL.md` and `FORKING.md` SHALL say that the passphrase is
   typed at the helper's prompt or piped through standard input and never stored in `.env` or the shell environment.
   No migration note SHALL be added (M24).
4. `TECHNICAL.md`'s *Specs* table SHALL have one row for this spec; `TESTS.md` and `device-test.md` SHALL hold checks
   353–362.
5. `KELTKEY_DEV_KEYSTORE_PASSWORD`, `KELTKEY_DEV_KEY_PASSWORD` and `KELTKEY_DEV_KEYSTORE_BASE64` SHALL appear,
   outside earlier specs and the historical check texts of `TESTS.md`, only as the secret names of the CI signing
   jobs: in the jobs `sign` and `sign-nolog`, and where `FORKING.md` and `TECHNICAL.md` tell how to create those
   repository secrets (including the `base64` comment of `TECHNICAL.md`'s keytool block).

## Non-functional requirements

1. The helper and its test are POSIX `sh` with BSD or GNU tools, so they run on the maintainer's Mac and on Linux.
2. The proof check and its test use Python 3.8 or later with the standard library only, plus `dig`.
3. No password, keystore or private key is printed, written to the repository or passed on a command line. Throwaway
   test keys live only under `build/` or a temporary folder and are never committed.
4. Every `uses:` is pinned to a full commit SHA; no `run:` contains `${{`.
5. No repository content, commit, branch or pull request text names finding ids or the analysis they came from.

## Acceptance criteria

1. `SigningCertificatesTest` and `AppIdsTest` pass: a missing folder for each build type, an empty list, the overlap of
   `X/` and `X.dev/`, a stray file in a folder, a folder without `certificates.txt`, a malformed and a repeated line,
   `localhost.` rejected and `invalid.` accepted as a prefix, the pull request id `localhost.keltkey.pr12.k1a2b3c4`.
2. `BuildKeyTest` passes: stub with a readable signer, stub without one with and without a compiled key hash, policy.
3. `.github/workflows/check-signing-proof-test.py` passes: TXT equal; TXT different (missing and extra fingerprint);
   no TXT record and the file equal; a TXT record without an entry for the id (no fallback); an explicit `=-` for an
   empty list and a deleted folder; `=-` together with a fingerprint; a malformed entry; a DNS failure; an HTTP error,
   a redirect and an oversized file; registrable domains of `app.keltkey`, `io.github.jane.keltkey`,
   `uk.co.example.keltkey`, `com.my_site.keltkey` (`my-site.com`), `cn.xn__55qx5d.example.keltkey`
   (`example.xn--55qx5d.cn`), `io.github` (none) and the wildcard and exception rules of the bundled list.
4. `docs/scripts/sign-dev-apk-test.sh` passes with a stub `apksigner`, `zipalign`, `aapt2` and `adb`: a listed signer
   keeps the output; an unlisted signer, two signers and a failed alignment delete it with the message of
   Requirement 4.4; an interrupted signing leaves no output; stale `.idsig` files and stale APKs are removed and only
   the APK of `output-metadata.json` is signed or installed; a missing or ambiguous `output-metadata.json`, a missing
   list and a package-name mismatch fail; no password reaches any stub's arguments; `--phone` installs with
   `adb -d install -r`; the key-less pass-through installs without signing.
5. The local gate passes key-less: `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug` and
   `LOGGING=off ./gradlew --no-daemon assembleDev`.
6. With `APPLICATION_ID` set to a scratch id whose folder holds a throwaway key's fingerprint, `assembleDev` produces
   `‹id›.dev-logging-unsigned.apk`, which `apksigner verify` rejects, and the helper signs it with the throwaway key
   (passphrase on standard input); with a second throwaway key it deletes the output and prints the message of
   Requirement 4.4. With a non-zip `.apk` next to Gradle's output, an unchanged `assembleDev` (also with `LOGGING=off`)
   passes `checkDevAssets` and `checkDevNoLogging`. Neither key nor the scratch folder is committed.
7. `grep -n 'secrets\.' .github/workflows/build-apk.yml` shows secrets only inside the jobs `sign` and `sign-nolog`;
   `git grep -nE 'KELTKEY_DEV_' -- app/ buildSrc/ '*.gradle.kts' docs/scripts/update-verification-metadata.sh`
   prints nothing; `git grep -nE 'KELTKEY_DEV_(KEYSTORE_PASSWORD|KEY_PASSWORD|KEYSTORE_BASE64)' -- docs/ .env.example`
   prints nothing;
   `git grep -n 'invalid\.keltkey' -- ':!.kiro/specs'` prints nothing.
8. On the pull request: `build` uploads `keltkey-dev-logging-unsigned`; `sign` uploads `keltkey-dev-logging-apk` and
   its summary shows `19:DB:C6:2D:88:8A:C7:A2:FE:DD:DF:D7:9B:5E:78:BC:89:79:03:E2:E6:C5:A8:4D:AB:2D:5D:44:7E:07:78:6A`
   (checks 353, 354); one `workflow_dispatch` with `LOGGING=off` runs `build-nolog`, `sign-nolog` and `combine`
   (check 355); *proof of possession* passes after the maintainer published the TXT record for `keltkey.app`
   (check 356).
9. `git grep -nE 'FIND-[0-9]+|threat.?model'` prints nothing.

## Out of scope

- A run-time refusal of a build signed with an unlisted key (M8).
- A GitHub environment for the signing jobs; it belongs to the branch protection set up after the repository is public.
- Release signing and the release pipeline (signed-build-policy M20); `bundleRelease` stays unsigned.
- A periodic re-check of published proofs (M19).
- Studio's plain *Run ▶* for developer builds (M11).
- New or changed strings (M9).
