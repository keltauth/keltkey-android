# Requirements: the privacy policy belongs to the signed build

Related: [design](design.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [app privacy policy design](../app-privacy-policy/design.md) ("app-privacy-policy M*n*")

## Introduction

The repository is MIT-licensed source code, and a privacy policy belongs to a published app, not to source code.
Today `app_privacy_responsible` names {name} and `{contact}` in all 35 catalog folders, so every
build by anyone, modified or not, shows him as the responsible developer.

After this change the developer's name and contact come from two build variables, and the app shows the privacy
policy only when its own signing certificate is on a list in the source, with separate lists for debug and release
builds. Every other build shows a short stub that names nobody and contains no link and no URL. CI prints the debug
APK's signing certificate and checks it against the lists. Missing variables fail only a release build. The Info page
also shows a build line that names the repository and commit a build came from.

The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log-authority), which is
the authority.

## Glossary

- **Developer variables:** the environment variables `DEVELOPER_NAME` and `DEVELOPER_EMAIL` the build reads. In GitHub
  Actions they are configuration variables (`vars.*`), not secrets. A value that is blank after trimming is unset.
- **Certificate list:** a file in the source with the SHA-256 fingerprints of the signing certificates whose builds
  show the policy. There are two: the **debug list** (`app.keltkey.dev`) and the **release list** (`app.keltkey`).
- **Play Console format:** a SHA-256 fingerprint as 32 uppercase hex bytes separated by colons
  (`AB:CD:…`, 95 characters).
- **Listed build:** a build whose own signing certificate is on its build type's certificate list.
- **Policy:** the full app privacy policy of app-privacy-policy and network-on-request, with the developer sentence
  filled from the developer variables.
- **Stub:** the fixed text the app shows instead of the policy in a build that is not listed.
- **Build line:** the line "Build: …" on the Info page that names where a build came from.
- **Dev keystore:** the maintainer's debug signing key (CI secret `KELTKEY_DEV_KEYSTORE_BASE64`, TECHNICAL.md *Dev and
  release builds*). **Fallback key:** the default Android debug key a build uses without the dev keystore; it is new on
  every CI runner.

## Requirements

### Requirement 1: Name and contact come from the build

**User Story:** As the maintainer, I want my name and contact only in my builds, so that the MIT source does not make
me responsible for other people's builds.

1. THE build SHALL read the developer's name from `DEVELOPER_NAME` and the contact from `DEVELOPER_EMAIL` (M1).
2. THE source SHALL NOT contain the maintainer's name or e-mail address in any string resource except
   `copyright_holder` (M1, M2).
3. THE copyright line `copyright_holder` and `LICENSE` SHALL NOT change (M2).
4. THE build SHALL NOT validate the developer variables: it SHALL trim outer whitespace, treat a blank value as unset,
   and otherwise inject each value as given, with every character represented in `BuildConfig` (M11).
5. THE app SHALL show the name and the contact as plain text, as the build injected them; the contact SHALL NOT be a
   link (M14).
6. THE CI workflow SHALL pass `vars.DEVELOPER_NAME` and `vars.DEVELOPER_EMAIL` to the build step through `env:` (M1).

### Requirement 2: Missing variables fail only a release build

**User Story:** As a contributor, I want my pull request and my local debug build to build without any variables. As
the maintainer, I want a release build without my name and contact to be impossible.

1. WHEN one or both developer variables are unset, a debug build, a pull request build and every other build that is
   not a release build SHALL succeed, with the unset values empty in `BuildConfig` (M9).
2. WHEN one or both developer variables are unset, `assembleRelease` and `bundleRelease` SHALL fail before
   `preReleaseBuild` and every task that depends on it, with a message that names the unset variables and no value (M10).
3. WHEN a developer variable is unset, THE build SHALL log one line naming it; at warning level when exactly one is
   set or the dev keystore is configured (design §4.6).
4. THE developer variables SHALL NOT decide between policy and stub (M3, M9).
5. THE build and the workflow SHALL NOT detect forks, pull requests, repositories or events to choose a policy text or
   the stub (M9).

### Requirement 3: The policy only in a listed build

**User Story:** As the maintainer, I want only builds signed with a listed certificate to show the policy, so that a
build is attributed to whoever signed it.

1. AT run time THE app SHALL check its own signing certificate against its build type's certificate list with
   `PackageManager.hasSigningCertificate(packageName, sha256, CERT_INPUT_SHA256)` (M3).
2. IN a listed build THE app SHALL show the policy with the name and contact the build injected, also when they are
   empty (M3, design T17).
3. IN every other build THE app SHALL show the stub instead of the policy: when the certificate is not on the list,
   when the list is empty, and when the check itself fails (M3).
4. THE stub SHALL name nobody and SHALL contain no link, no URL, no e-mail address and no placeholder (M4).
5. THE stub SHALL replace the whole body of the section *Privacy policy*: no binding notice, no *Show German version*
   button, no AI notice, no part of the policy (M4, M5).
6. EVERY place that shows the policy SHALL use the same check: the *Privacy policy* section of the Info page's Legal
   block and the German screen (M5).
7. THE policy body SHALL keep referring to "the developer" (M3).
8. THE result of the check SHALL NOT change while the app runs.

### Requirement 4: Separate certificate lists

**User Story:** As the maintainer, I want debug and release builds to trust different certificates, so that a beta key
never makes a Play build show the policy.

1. THE debug list SHALL hold only the dev keystore's certificate; THE release list SHALL hold only Play app signing
   certificates (M6).
2. A debug build SHALL check only the debug list and a release build only the release list (M6).
3. THE release list SHALL start empty; a release build SHALL then show the stub (M7).
4. THE lists SHALL store fingerprints in Play Console format, so they can be copied from Play Console and from the CI
   summary unchanged (M8).
5. THE build SHALL fail WHEN a list file is missing, holds a line that is not a fingerprint in Play Console format,
   holds a fingerprint twice, or WHEN a fingerprint is on both lists (design §4.3).
6. THE upload key and the fallback key SHALL never be on a list (M6, M12).

### Requirement 5: CI prints and checks the signing certificate

**User Story:** As the maintainer, I want CI to show me the beta's certificate in the format Play Console uses and to
stop when the lists do not fit the key.

1. THE workflow SHALL print the built debug APK's signing certificate SHA-256 in Play Console format to the job
   log and the job summary, read from the APK with `apksigner verify --print-certs` (M12).
2. THE log and the summary SHALL state which key signed the APK: the dev keystore or the fallback key, and for the
   fallback key that it must never be added to a list (M12).
3. WHEN the dev keystore signed the APK and its certificate is not on the debug list, THE workflow SHALL fail after
   printing the summary (M13).
4. WHEN the fallback key signed the APK, THE workflow SHALL note it and SHALL NOT fail (M13).
5. WHEN the dev keystore's certificate is on the release list, THE workflow SHALL fail (M13).
6. WHEN the release list is empty, THE workflow SHALL show a notice and SHALL NOT fail (M7, M13).
7. WHEN the dev keystore signed the APK and a developer variable is unset, THE workflow SHALL warn and SHALL NOT fail
   (design T17).
8. THE workflow SHALL keep the rules of `jk-github-repo`: shell over five lines in a script next to the workflow, no
   `${{ }}` inside `run:`; and it SHALL NOT use `pull_request_target` (M12).

### Requirement 6: The developer sentence and the stub text

**User Story:** As a translator, I want one template whose placeholders are explained, so that every language reads
correctly for any name.

1. `app_privacy_responsible` SHALL become a template with `%1$s` (name) and `%2$s` (contact) in all 35 catalog
   folders, from each folder's existing translation: the name replaced by `%1$s`, the whole e-mail link by `%2$s`,
   no `mailto:`, no `<a href>`, and no final period after `%2$s` (M14).
2. NO translation SHALL assume that `%1$s` is a person or has a gender (M14).
3. THE stub SHALL be the new key `app_privacy_stub`, translated in all 35 folders, with the English and the binding
   German text of design §5.2 (M4).
4. `i18n/TRANSLATION_KEYS.md` SHALL describe the changed and the new keys and their placeholders, and the context of
   `app_privacy_responsible_heading` SHALL no longer say "him" (M14); the contexts of the existing keys whose use the
   stub or the build line changes SHALL say so (design §5.4).
5. THE German version SHALL still be recognised by app-privacy-policy T6 (`values-de-rDE` shows no notices).

### Requirement 7: The build line

**User Story:** As the maintainer, I want to see on the Info page which build is installed.

1. THE Info page's *KeltKey* tab SHALL show the line `info_build` ("Build: %1$s") directly above the heading *Legal*,
   in `bodyMedium` and `onSurfaceVariant`, in every build, whatever the signature (M18).
2. `%1$s` SHALL be `<owner>/<repo>@<7-character commit>` for a push or a manual run, `<owner>/<repo>#<number>
   (<7-character head commit>)` for a pull request, and `info_build_local` for a build outside GitHub Actions (M19).
3. ON GitHub Actions THE build SHALL fail WHEN `GITHUB_REPOSITORY`, the used commit or `PR_NUMBER` does not match its
   pattern, or WHEN only one of `PR_NUMBER` and `PR_HEAD_SHA` is set (design T19, §4.4).
4. `info_build` and `info_build_local` SHALL be translated in all 35 folders and described in the catalog (M18).

### Requirement 8: Release procedure and documentation

1. `TECHNICAL.md` SHALL describe the developer variables, the release check, the certificate lists, the CI check, how
   to read a fingerprint locally, the build line, and the Play upload order of M16 as the release procedure.
2. THE release procedure in `TECHNICAL.md` SHALL state that building and signing the release bundle is defined by a
   later release change that runs in CI, and SHALL list what that change must meet (M20): the release build gets
   `DEVELOPER_NAME` and `DEVELOPER_EMAIL` from `vars.*` and fails without them; it is signed with the upload key,
   which is never on the release list; `versionCode` increases for every upload, including the re-upload after the
   first draft; the Play upload order of M16 applies. It SHALL NOT give instructions for building or signing a
   release bundle.
3. `README.md` SHALL say in *Privacy* that a build not signed by a publisher KeltKey recognises shows a notice instead
   of the policy.
4. `TESTS.md` and `device-test.md` SHALL carry the device checks of design §10; the `TECHNICAL.md` *Specs* table SHALL
   get a row for this spec.

### Requirement 9: Gate

1. `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` SHALL pass with and without the developer
   variables, with no new lint error, baseline or suppression.
2. THE pure parts of the check (design §6.1) SHALL be unit-tested; the build logic SHALL be verified by running Gradle
   with prepared environments and list files (design §9).

## Acceptance criteria

1. With `DEVELOPER_NAME` and `DEVELOPER_EMAIL` unset, `./gradlew --no-daemon assembleDebug` succeeds and logs one
   line naming both variables; `BuildConfig` holds two empty developer fields.
2. With only `DEVELOPER_NAME` set, `assembleDebug` succeeds and logs a warning naming `DEVELOPER_EMAIL`;
   `BuildConfig.DEVELOPER_NAME` holds the trimmed value and `BuildConfig.DEVELOPER_EMAIL` is empty.
3. With both set, `BuildConfig.DEVELOPER_NAME` and `BuildConfig.DEVELOPER_EMAIL` equal the trimmed values, including a
   name with `\`, `"`, a non-ASCII letter, a line feed, a carriage return, a tab and U+202E, and an e-mail value that
   is not an address (`BuildConfigTest`); the build does not reject either.
4. `./gradlew --no-daemon assembleRelease` with either developer variable unset fails at `checkReleaseDeveloper`
   before `preReleaseBuild`, and the message names the unset variables and no value; with both set the check passes.
5. A list line `ab:cd:…` (lowercase), a line with 31 bytes, a duplicate line or a fingerprint on both lists fails the
   build with a message naming the file and line number (or, for both lists, the fingerprint).
6. `grep -rn "Joachim\|keltkey\.app" app/src/main/res` finds only `copyright_holder` in `values/strings.xml`.
7. `PrivacyPolicyTest` passes: in `values/` and every registered folder `app_privacy_responsible` holds `%1$s` and
   `%2$s` once each, ends with `%2$s`, and holds no `<a`, `mailto:`, `Joachim` or `keltkey.app`; `app_privacy_stub`
   holds no `%`, `<`, `@`, `://`, `www.` or `.app`; `info_build` holds `%1$s` once.
8. `PolicyAccessTest` passes for: an empty list (stub, no certificate query), no listed certificate matches (stub),
   the second of two entries matches (policy), a match with empty developer values (policy with the empty values), a
   query that throws (stub).
9. `BuildConfigTest` passes locally (`BUILD_ID` empty) and in CI on a push (`<owner>/<repo>@<7 hex>`) and on a pull
   request (`<owner>/<repo>#<n> (<7 hex>)`).
10. With `GITHUB_ACTIONS=true`, a `GITHUB_REPOSITORY` without a slash, or `PR_NUMBER` set without `PR_HEAD_SHA`, fails
    the build with a message naming the variable.
11. A CI run with the dev keystore whose certificate is on the debug list and both developer variables set: the job
    summary shows the fingerprint in Play Console format, "dev keystore" and "both set"; the run passes. (Push to
    `main`, or a manual run.)
12. A CI run with the dev keystore whose certificate is not on the debug list: the summary shows the fingerprint, the
    run fails at the step *Check the signing certificate*, and the APK artifact is not uploaded. Triggered with
    `workflow_dispatch` on a throwaway branch (`gh workflow run build-apk.yml --ref <branch>`), never on `main`.
13. Without the dev keystore: the summary shows the fallback key's fingerprint, says it must never be added to a list,
    and the check passes. Evidence is either a fork pull request's run or a local run of `check-signing.sh` against
    an APK built without the `KELTKEY_DEV_*` variables (same-repository runs always have the secrets).
14. With an empty release list the check shows a notice and passes; with the dev fingerprint on the release list it
    fails (a local run of `check-signing.sh` with a prepared list, or a `workflow_dispatch` run on a throwaway
    branch).
15. `build-apk.yml` has no `${{ }}` inside a `run:` and no `pull_request_target`.
16. On the device, checks 279–285 of design §10 pass: the dev build with variables shows the policy with the
    variables' name; a build without variables signed with the fallback key and a build with variables signed with
    the fallback key show the stub; the stub has no name, link or URL; the German screen and the Info section agree;
    the build line shows the run's repository and commit, or "local". Checks 286 and 287 run at step 5 of the release
    procedure (M16), after the later release change (M20), and are not part of this change's acceptance.
17. `TECHNICAL.md` *Release procedure (Google Play)* lists the four requirements of R8.2 for the later release change
    and contains no command or Android Studio menu for building or signing a release bundle.

## Out of scope

- keltweb, which takes the developer sentence from the app and fills its placeholders itself (a later task).
- Any other wording of the privacy policy.
- The release process (M20): the release build pipeline in CI, local or Android Studio release builds, a release
  signing configuration, where `versionCode` lives, and a release workflow. They belong to a later release change,
  which must meet R8.2.
