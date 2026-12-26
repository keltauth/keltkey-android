# Design: certificate-by-state, the upload certificate decided by the variable's state

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [docs rules](../../steering/keltkey-docs.md) · [cloud-hsm-signing design](../cloud-hsm-signing/design.md) · [cloud-hsm-cleanup design](../cloud-hsm-cleanup/design.md) · [prepare-play design](../prepare-play/design.md)

`prepare-play-hsm.yml` loses its input *certificate*. Three jobs get a job-level `if:` on the repository variable
`PLAY_UPLOAD_HSM_CERTIFICATE`, and the action `sign-bundle-hsm` loses its input `MODE`: it reads the HSM key's public
key through Cloud KMS first and then decides by the variable's state. Empty or wrong content, it creates the key's
upload certificate, writes the reason and the fix into the summary of `sign` and fails. Correct, it signs as before.
`version.py`, `check-bundle.sh`, `tests.yml`, `changes.sh` and `infra/play-signing/` do not change. The documentation
follows, and `TESTS.md` withdraws checks 446 and 447 and adds 457–459.

**Technology stack (locked).** Unchanged: GitHub Actions YAML; the JavaScript action on Node.js 24 built-ins
(`node:test` for its test); `google-github-actions/auth` at the pinned commit; Cloud KMS REST through the action's
`fetch`; `jarsigner`, `keytool`, `curl` and `tar` of the runner image; Markdown. No new tool, action, pin or
permission.

**Citation style.** This spec's maintainer decisions are **M1–M9**, its proposals **T1–T8**. Decisions of earlier
specs are always qualified with their spec folder name. In the workflow, the action and their comments, the first
citation of this spec in a comment is qualified (`certificate-by-state M1`).

## 0. Decision log

### Maintainer decisions

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MAY | **The state of `PLAY_UPLOAD_HSM_CERTIFICATE` decides what a run does; the input *certificate* goes.** Empty: `sign` creates the upload certificate of the HSM key and shows its PEM and SHA-256, with no version, no build and no release link. Wrong content (not the HSM key's, or malformed): `sign` creates a new upload certificate and offers it, with no signed bundle and no release link. Correct: build and sign. The workflow has no input; prepare-play T5 applies again as written. | **cloud-hsm-signing M24** and its **R5.1**, as far as a manual mode selected by an input creates the certificate once; **cloud-hsm-signing T1**, as far as the workflow has the input *certificate* and only `sign` runs when it is ticked; **cloud-hsm-cleanup M3**, as far as the input *certificate* stays |
| M2 | MAY | **The decision is made by job-level `if:` on the repository variable.** `version`, `build` and `release-link` run only when the variable is not empty (`vars.PLAY_UPLOAD_HSM_CERTIFICATE != ''`, combined with their other conditions); `version` changes in nothing else. `sign` always runs, in `google-play` and after the approval, and chooses: empty, create; set, compare with the HSM key's public key; wrong, create and offer; correct, sign. With wrong content, `version` and `build` have already run: their run number is used and nothing is uploaded. | **cloud-hsm-signing T6** and its **R5.4**, as far as `sign` refuses, creating nothing, when the variable already belongs to the key; **cloud-hsm-signing R5.5**, as far as a run with an empty variable builds a bundle and fails in `sign` |
| M3 | SHOULD | **A run that only created a certificate fails, with the reason and the fix in the summary of `sign`.** | — |
| M4 | SHOULD NOT | **A run without a bundle offers a release.** | — |
| M5 | MUST | **With wrong content, the reason is "wrong content", not an empty variable, and the fix is to replace the variable, not to set it.** | — |
| M6 | MAY | **Wrong content fails loudly: instead of requiring the variable to be deleted and the run started again, the run creates the certificate and offers it.** | **cloud-hsm-signing T6**, as far as a certificate is created only in certificate mode |
| M7 | MAY | **The wrong-content fix has two cases:** (1) if a certificate of this key is already registered in Play Console, replace the variable with exactly that certificate (the upload key certificate downloaded from Play Console), not with the offered one, because a new certificate needs an upload key reset; (2) if nothing is registered in Play yet, replace the variable with the offered certificate and register that in Play: start the workflow again, and the first upload registers it. The message has no sentence on an upload key reset for an app with another upload key. Case (1) names only the certificate downloaded from Play Console, and the message uses only the verb "replace" (maintainer's corrections after the first draft). | **cloud-hsm-cleanup M9**, as far as the summary that shows a new certificate names no upload key reset and its next steps are to set the variable and start a trial run; **cloud-hsm-signing T16**, as far as the certificate-mode summary's texts |
| M8 | MAY | **The empty-state fix has the same two cases, with "set" instead of "replace":** (1) if a certificate of this key is already registered in Play, set the variable to exactly that certificate (the upload key certificate downloaded from Play Console), not to the offered one, because a new certificate needs an upload key reset; (2) if nothing is registered in Play yet, set the variable to the offered certificate, start the workflow again and upload that bundle: the first upload registers it. The message has no sentence on an upload key reset for an app with another upload key. Case (1) names only the certificate downloaded from Play Console, and the message uses only the verb "set" (maintainer's corrections after the first draft). | **cloud-hsm-cleanup M9**, as far as the summary that shows a new certificate names no upload key reset; **cloud-hsm-signing T16**, as far as the certificate-mode summary's texts |
| M9 | MAY | **`TESTS.md`: checks 446 and 447 are withdrawn** under the existing convention: they keep their numbers and texts, get a note that the input no longer exists, and are listed among the withdrawn checks. **New checks cover the three states:** for upstream the correct state; the empty and the wrong state are optional, with a procedure for the maintainer. | **cloud-hsm-signing T14** and **cloud-hsm-cleanup M7**, as far as checks 446 and 447 are active checks |

### Proposals (technical decisions, not confirmed by the maintainer)

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **The action has no input `MODE`;** it decides by the state of `CERTIFICATE` after reading the HSM key's public key. | **cloud-hsm-signing T4**, as far as the action has the two modes `bundle` and `certificate` chosen by an input | §5 |
| T2 | **The state rule:** empty is the empty string, the definition of the job-level `if:`; otherwise exactly one PEM certificate block of an RSA 4096 key whose SubjectPublicKeyInfo equals the key version's is correct, and anything else is wrong content. | **cloud-hsm-signing design §7.2**, row `CERTIFICATE`, as far as an empty or malformed value fails and creates nothing | §3 |
| T3 | **The key lookup runs in every state, first:** exactly one enabled version, `RSA_SIGN_PKCS1_4096_SHA256`, protection level `HSM`, and its public key, as certificate mode did. The correct state compares before it downloads `libkmsp11`. | — | §5.2 |
| T4 | **`auth` writes the credentials file only when the variable is set;** its output `auth_token` serves the Cloud KMS calls in every state. | — | §4.2 |
| T5 | **Messages and summaries** as §5.3. | **cloud-hsm-signing T16** and **cloud-hsm-cleanup design §5**, as far as the texts for an unset or malformed variable, the refusal and the certificate-mode summary | §5.3 |
| T6 | **Documentation** as §6 and §7. | **cloud-hsm-cleanup T4** (design §7.1), as far as `TECHNICAL.md` describes the input *certificate*, certificate mode, its refusal and step 6 with *certificate* ticked | §6, §7 |
| T7 | **Tests** as §10. | — | §10 |
| T8 | **Facts** as §11. | — | §11 |

### Decisions of earlier specs this spec keeps

Every decision of cloud-hsm-signing, cloud-hsm-cleanup, drop-run-base and prepare-play that the tables above do not
overrule holds unchanged, with its strength; among them the MUSTs cloud-hsm-signing M1, M3 (with its exception for
the project's owner, M33), M4 and M29, prepare-play M3, M5, M6, M10, M12, M14 and M4 (MUST NOT). cloud-hsm-signing M9
no longer applies, because the files it protected are gone. cloud-hsm-cleanup M8 (no upload key reset in
`TECHNICAL.md`) and M9 (`TECHNICAL.md`, `FORKING.md` and comments describe only the current state) hold for this
change's documentation. §13 says how each MUST is checked.

## 1. Overview

```
Run workflow (no input), on main or diagnostic/‹topic›
  │
  ├─ PLAY_UPLOAD_HSM_CERTIFICATE == ''      version, build: skipped
  │                                         sign (google-play, approval): key lookup → empty
  │                                           → create the certificate → summary: reason, fix "set", PEM → fails
  │                                         release-link: skipped
  │
  └─ PLAY_UPLOAD_HSM_CERTIFICATE != ''      version → build → sign (google-play, approval): key lookup → compare
                                              ├─ wrong content → create a new certificate
                                              │    → summary: reason "wrong content", fix "replace", PEM → fails
                                              │  release-link: skipped (sign failed)
                                              └─ correct → libkmsp11 → jarsigner → checks → artifact
                                                 release-link: the link, as before
```

## 2. Files

| File | Change |
|---|---|
| `.github/workflows/prepare-play-hsm.yml` | no input; job conditions; the steps of `sign`; comments (§4) |
| `.github/actions/sign-bundle-hsm/action.yml` | no `MODE`; descriptions (§5.1) |
| `.github/actions/sign-bundle-hsm/sign-bundle-hsm.mjs` | the state decision, texts, comments (§5) |
| `.github/actions/sign-bundle-hsm/sign-bundle-hsm.test.mjs` | §10.1 |
| `TECHNICAL.md` | §6 |
| `TESTS.md` | §7 |
| `.kiro/specs/certificate-by-state/` | this spec |

Unchanged: `post.mjs`, `.github/workflows/prepare-play-hsm/` (`version.py`, `check-bundle.sh` and their tests),
`tests.yml` and `changes.sh` (the job `sign-bundle-hsm` already runs when `.github/actions/sign-bundle-hsm/` changes),
`infra/play-signing/`, `FORKING.md` (it names no input and no certificate mode), `README.md`, `.env.example`, every
other spec.

## 3. The states (T2)

The variable reaches the action unchanged as the input `CERTIFICATE`; inputs are never trimmed
(cloud-hsm-signing §7.2).

| State | Rule | Who decides |
|---|---|---|
| empty | the value is the empty string; an unset variable gives the empty string (§11 item 1) | the workflow, for `version`, `build`, `release-link` and two steps of `sign`; the action, for itself; both with the same rule |
| wrong content, malformed | not empty, and `uploadCertificate(value)` is `null`: not exactly one PEM certificate block, a block that does not parse, or a public key that is not RSA 4096. A value of only whitespace is malformed. | the action |
| wrong content, another key | `uploadCertificate(value)` parses, and its SubjectPublicKeyInfo (DER) differs from the key version's | the action |
| correct | `uploadCertificate(value)` parses, and its SubjectPublicKeyInfo equals the key version's | the action |

`uploadCertificate` stays as it is: text around the one PEM block is ignored. The comparison is the one certificate
mode used for its refusal; it checks the public key only, not the certificate's subject, validity or signature. A
certificate of the HSM key with another subject or validity therefore counts as correct and signs; the bundle's
signer check (cloud-hsm-signing §7.3 step 6) then compares against exactly that certificate.

A whitespace-only value is not empty for the job-level `if:`, so `version` and `build` have run; the action treats it
as malformed wrong content, so the summary never says "no version, no build" after a build.

## 4. The workflow `prepare-play-hsm.yml` (M1, M2, T4)

### 4.1 Trigger and jobs

```yaml
on:
  workflow_dispatch:
```

| Job | `if` | Otherwise |
|---|---|---|
| `version` | `${{ vars.PLAY_UPLOAD_HSM_CERTIFICATE != '' }}` | unchanged |
| `build` | `${{ vars.PLAY_UPLOAD_HSM_CERTIFICATE != '' }}` | unchanged; `needs: version`, so it also needs `version`'s success |
| `sign` | `${{ !cancelled() && (vars.PLAY_UPLOAD_HSM_CERTIFICATE == '' \|\| (needs.version.result == 'success' && needs.build.result == 'success')) }}` | `needs: [version, build]`, `environment: google-play`, `permissions: id-token: write`, as before; steps §4.2 |
| `release-link` | `${{ vars.PLAY_UPLOAD_HSM_CERTIFICATE != '' }}` | unchanged; `needs: [version, sign]`, so it runs only after `sign` succeeded |

A job-level `if:` without a status function implies `success()`, so `build` and `release-link` keep needing their
jobs' success. `sign` uses `!cancelled()` because, with an empty variable, `version` and `build` are skipped; as with
the old input, a skipped dependency does not skip `sign`.

### 4.2 The steps of `sign`

1. `actions/download-artifact` of `play-bundle-unsigned` to `unsigned`, with
   `if: ${{ vars.PLAY_UPLOAD_HSM_CERTIFICATE != '' }}`. In the wrong-content state the bundle is downloaded and not
   used.
2. *Check the HSM settings*: unchanged.
3. `google-github-actions/auth`, unchanged apart from `create_credentials_file:
   ${{ vars.PLAY_UPLOAD_HSM_CERTIFICATE != '' }}` and `export_environment_variables:
   ${{ vars.PLAY_UPLOAD_HSM_CERTIFICATE != '' }}` (T4). Its output `auth_token` is set in both cases (§11 item 3).
   With an empty variable no credentials file exists, because no bundle can be signed; with wrong content the file
   exists and is not used, and the post step of `auth` removes it as before.
4. *Sign and check*, `$/.github/actions/sign-bundle-hsm`, with the inputs of today minus `MODE`: `APPLICATION_ID`,
   `VERSION_CODE`, `VERSION_NAME` (empty when `version` was skipped), `KEY_RING`, `KEY`, `CERTIFICATE`,
   `DEVELOPER_NAME`, `AUTH_TOKEN`.
5. `actions/upload-artifact` of `signed/*.aab` as `keltkey-play-‹versionName›`, with no `if:`. The default
   `success()` runs it only when the action signed; in the other states the action has failed (§5.2).

### 4.3 Comments

Every comment describes the current state (cloud-hsm-cleanup M9).

- The header's last sentence becomes: "The repository variable PLAY_UPLOAD_HSM_CERTIFICATE decides what a run does
  (certificate-by-state M1, M2): when it is empty, only the job sign runs, creates the upload certificate of the HSM
  key and fails; when it is set, version and build run and sign compares it with the HSM key: the key's certificate
  signs the bundle, any other content gives a new certificate, no bundle and a failed run."
- `version`, `build`, `release-link`: their comments end with "Only when PLAY_UPLOAD_HSM_CERTIFICATE is set
  (certificate-by-state M2)."
- `sign`: "Signs the bundle with the HSM key when PLAY_UPLOAD_HSM_CERTIFICATE belongs to it; otherwise creates the
  key's upload certificate and fails (cloud-hsm-signing M4, M26; certificate-by-state M1–M3)." The rest of its comment
  (the environment, the approval, `id-token: write`, no secret, no checkout) stays.
- The comment of the `auth` step: "It writes the credentials file for libkmsp11 and sets GOOGLE_APPLICATION_CREDENTIALS
  only when PLAY_UPLOAD_HSM_CERTIFICATE is set, because only then can a bundle be signed; its post step removes the
  file. Its output auth_token serves the action's Cloud KMS calls."

No `run:` gets a `${{`; the variable reaches the action only through `with:`.

## 5. The action `sign-bundle-hsm` (M1–M7, T1, T3, T5)

### 5.1 `action.yml`

`MODE` goes. The descriptions, every one a user-visible string:

| Field | Text |
|---|---|
| `description` | `Compares PLAY_UPLOAD_HSM_CERTIFICATE with the upload key in Google Cloud HSM. When the certificate belongs to the key, signs the unsigned release bundle with it and checks the signature; otherwise creates the key's upload certificate and fails (cloud-hsm-signing M20; certificate-by-state M1).` |
| `APPLICATION_ID` | `vars.APPLICATION_ID; names the signed file (when it signs)` |
| `VERSION_CODE` | `The versionCode of the job version, for the summary (when it signs)` |
| `VERSION_NAME` | `The versionName of the job version; names the signed file (when it signs)` |
| `KEY_RING`, `KEY` | unchanged |
| `CERTIFICATE` | `vars.PLAY_UPLOAD_HSM_CERTIFICATE, a repository variable; empty or not the key's, the action creates the upload certificate` |
| `DEVELOPER_NAME` | `vars.DEVELOPER_NAME; names the upload certificate's subject (when it creates one)` |
| `AUTH_TOKEN` | `The output auth_token of google-github-actions/auth, for the Cloud KMS calls` |

The header comment says the same as `description`, and "Bundle mode reads …" becomes "When it signs, it reads
unsigned/app-release.aab in the workspace and writes signed/‹APPLICATION_ID›-‹VERSION_NAME›.aab."

### 5.2 The flow of `run`

Each step fails with one `::error::` line and exit 1 unless stated otherwise; nothing is written before the first
check that fails.

1. **Common inputs:** `KEY_RING`, `KEY` (rules and messages unchanged), then `AUTH_TOKEN` not blank, else "No Google
   access token: the step google-github-actions/auth did not run." (unchanged text). These three are checked in every
   state.
2. **The key lookup** (T3): the steps 1 and 2 of today's certificate mode, unchanged in requests and messages: the
   enabled versions (exactly one, `RSA_SIGN_PKCS1_4096_SHA256`, `HSM`) and its public key. A failure here creates and
   signs nothing and writes no summary.
3. **The state** (§3), from the pure function `certificateState(value, spki)`, exported for the tests. It returns
   `{ state: 'empty' }`, `{ state: 'wrong', previous: ‹fingerprint› | null }` (null: malformed) or
   `{ state: 'correct', x509 }`.
4. **Empty or wrong:**
   1. `DEVELOPER_NAME`: rules and messages unchanged.
   2. Today's certificate-mode steps 4–6: the to-be-signed part, `asymmetricSign`, the check against the public key.
      Their failures are unchanged; nothing is written to the summary then.
   3. The summary of §5.3 is appended, then the log lines "Upload certificate created; its PEM is in the job
      summary." and "Upload certificate SHA-256 (Play Console format): ‹SHA-256›" (unchanged), then the annotation of
      §5.3. Exit 1.
   `APPLICATION_ID`, `VERSION_CODE`, `VERSION_NAME` and `GOOGLE_APPLICATION_CREDENTIALS` are not read.
5. **Correct:** `APPLICATION_ID`, `VERSION_CODE`, `VERSION_NAME` and `GOOGLE_APPLICATION_CREDENTIALS`, rules and
   messages unchanged; then the sign phase of today's bundle mode, unchanged: the summary row, the download, the
   library's configuration, `keytool -list`, `jarsigner`, the checks, the summary and the fingerprint line also after
   a failure, `signed/` deleted on failure. `DEVELOPER_NAME` is not read.

Removed: `readSettings`'s `MODE` check and the message "MODE is neither bundle nor certificate."; the messages "The
repository variable PLAY_UPLOAD_HSM_CERTIFICATE is not set; …" and "… is not one PEM certificate of an RSA 4096
key. …"; the refusal "PLAY_UPLOAD_HSM_CERTIFICATE already belongs to this key; …". The function names follow the
target state: `createCertificate` creates and renders, `signBundle` signs; the word "mode" disappears from comments
and names.

The failure of `keytool -list` to list exactly the key with the configured certificate keeps its message "The HSM
key ‹KEY› in ‹KEY_RING› does not match PLAY_UPLOAD_HSM_CERTIFICATE." After the comparison of step 3 it means that
Google's library sees something else than the REST API, a defect or a key ring that is not the configuration's.

### 5.3 Messages and summaries (M3, M5–M8, T5)

`‹SEE›` is `See TECHNICAL.md, Signing with the Cloud HSM key.`, as today. In the summaries, the variable's name is a
code span. Each annotation is one `::error::` line (`command('error', …)` escapes line breaks).

**Annotation, empty:**

> The repository variable PLAY_UPLOAD_HSM_CERTIFICATE is empty, so no upload certificate is set: this run built no
> bundle and created the upload certificate of the HSM key. Set the variable, then start the workflow again. (1) If a
> certificate of this key is already registered in Play Console, set the variable to exactly that certificate, not to
> the one this run offers: a new certificate needs an upload key reset. (2) If nothing is registered in Play yet, set it to the offered certificate, start the
> workflow again and upload that bundle: the first upload registers it. The summary of sign shows the certificate.
> ‹SEE›

**Annotation, wrong content** (‹detail› below):

> PLAY_UPLOAD_HSM_CERTIFICATE has the wrong content: ‹detail›. Nothing was signed. Replace the variable, then start
> the workflow again. (1) If a certificate of this key is already registered in Play Console, replace the variable
> with exactly that certificate, not with the one this run offers: a new certificate needs an upload key reset. (2) If nothing is registered in Play yet, replace
> it with the offered certificate and register that in Play: start the workflow again and upload that bundle, and the
> first upload registers it. The summary of sign offers the certificate. ‹SEE›

| Case | ‹detail› |
|---|---|
| another key | `the certificate in it (SHA-256 ‹previous›) does not belong to the HSM key` |
| malformed | `it is not one PEM certificate of an RSA 4096 key, so it holds no certificate of the HSM key` |

**The renderer.** `renderCertificateSummary({ state, previous, pem, fingerprint, subject, notBefore, notAfter, version })`
renders both summaries: `state` is `'empty'` or `'wrong'`; for `'wrong'`, `previous` is the other key's
fingerprint, or `null` for malformed content; for `'empty'` it is ignored. The cells Subject and HSM key version stay
`codeCell`s and the validity stays `utc(…)` to `utc(…)`, as today; the SHA-256 stays a code span.

**Summary, empty** (`state: 'empty'`). `‹V›` stands for the code span
`` `PLAY_UPLOAD_HSM_CERTIFICATE` ``:

~~~
### ‹V› is empty: nothing was built or signed

**Reason:** no upload certificate is set: the repository variable ‹V› is empty. This run built no bundle and offers no release. It created the upload certificate of the HSM key, below.

**Fix:** set the repository variable ‹V›, then start the workflow again.

1. If a certificate of this key is already registered in Play Console, set the variable to exactly that certificate: the upload key certificate downloaded from *Manage Play app signing* in Play Console. Do not use the offered certificate: a new certificate needs an upload key reset.
2. If nothing is registered in Play yet, set it to the offered certificate, start the workflow again and upload that bundle: the first upload registers it.

**The certificate** (its PEM follows the table):

| | |
|---|---|
| Subject | `‹subject›` |
| Valid | ‹notBefore› to ‹notAfter› (30 years) |
| SHA-256 (Play Console format) | `‹SHA-256›` |
| HSM key version | `‹version›` |

```
‹PEM›
```
~~~

**Summary, wrong content** (`state: 'wrong'`):

~~~
### ‹V› has the wrong content: nothing was signed

**Reason:** wrong content. ‹Detail› This run signed no bundle and offers no release. It created a new upload certificate of the HSM key, below, and did not change the variable.

**Fix:** replace the repository variable ‹V›, then start the workflow again.

1. If a certificate of this key is already registered in Play Console, replace the variable with exactly that certificate: the upload key certificate downloaded from *Manage Play app signing* in Play Console. Do not use the offered certificate: a new certificate needs an upload key reset.
2. If nothing is registered in Play yet, replace it with the offered certificate and register that in Play: start the workflow again and upload that bundle, and the first upload registers it.

**The offered certificate** (its PEM follows the table):

‹the table of the empty summary›

```
‹PEM›
```
~~~

‹Detail›, a sentence, by case:

- another key: "The certificate in ‹V› (SHA-256 `‹previous›`) does not belong to the HSM key."
- malformed: "‹V› is not one PEM certificate of an RSA 4096 key, so it holds no certificate of the HSM key."

**The correct state** keeps today's bundle summary *Upload signature of ‹file›* and its texts.

### 5.4 What does not change in the action

The DER helpers, `subjectCn`, `validity`, `serialNumber`, `tbsCertificate`, `certificateDer`, `renderSummary`, the
KMS request helper `google` and its messages, the library download and its constants, `childEnv`, the tool wrapper,
the error classes and the handling of unexpected exceptions ("The sign action failed: ‹message›", stack on stderr).

## 6. `TECHNICAL.md` (T6)

Every passage this change writes describes the current state, without "input", "certificate mode", "no longer" or
any reference to an earlier behaviour (cloud-hsm-cleanup M9), and names no upload key reset (cloud-hsm-cleanup M8).

- **CI overview** (the paragraph on `prepare-play-hsm.yml`): the spec list becomes (specs `prepare-play`,
  `cloud-hsm-signing`, `drop-run-base`, `certificate-by-state`). The sentence "Its input *certificate* creates the
  key's upload certificate instead (see …)." becomes "When the repository variable `PLAY_UPLOAD_HSM_CERTIFICATE` is
  empty or does not hold the HSM key's upload certificate, `sign` creates that certificate instead and the run fails
  (see [Release procedure (Google Play)](#release-procedure-google-play) and [Signing with the Cloud HSM
  key](#signing-with-the-cloud-hsm-key))."
- ***Release procedure (Google Play)***, first paragraph: the same spec list. "It has one input, *certificate*, which
  stays off for a release or a diagnostic build, and a run on any other branch fails." becomes "It has no input, and
  a run on any other branch fails. The repository variable `PLAY_UPLOAD_HSM_CERTIFICATE` must hold the upload
  certificate of the HSM key; otherwise the run creates that certificate and fails (see [Signing with the Cloud HSM
  key](#signing-with-the-cloud-hsm-key))."
- The same section, "The run has four jobs." becomes "The run has four jobs; `version`, `build` and `release-link`
  run only when `PLAY_UPLOAD_HSM_CERTIFICATE` is set."
- ***Signing with the Cloud HSM key***, the paragraph on the action: after "`sign` gets the credentials from
  `google-github-actions/auth` and runs the repository's action `.github/actions/sign-bundle-hsm`." insert "The action
  first reads the public key of the HSM key's one enabled version through Cloud KMS and compares it with the
  certificate in `PLAY_UPLOAD_HSM_CERTIFICATE`. When the certificate belongs to the key, it downloads …", continuing
  with the existing text from "Google's PKCS #11 library".
- The lead-in "The workflow's input and its settings:" becomes "The upload certificate and the settings:". The
  bullet **The input *certificate*** is replaced by:

  > - **`PLAY_UPLOAD_HSM_CERTIFICATE` decides what a run does.**
  >
  >   | `PLAY_UPLOAD_HSM_CERTIFICATE` | The run |
  >   |---|---|
  >   | empty | Only `sign` runs, in the environment and after the approval. It creates the upload certificate of the HSM key and fails; its summary gives the reason, the fix and the certificate. |
  >   | wrong content: not one PEM certificate of an RSA 4096 key, or the certificate of another key | `version` and `build` run. `sign` signs nothing, creates a new upload certificate of the HSM key, offers it and fails; its summary gives the reason, the fix and the certificate. |
  >   | the upload certificate of the HSM key | the four jobs of [Release procedure (Google Play)](#release-procedure-google-play) |
  >
  >   The certificate is self-signed with the HSM key through Cloud KMS's REST method `asymmetricSign`: subject
  >   `CN=‹DEVELOPER_NAME› upload key (Cloud HSM)`, valid 30 years. The summary shows its subject, its validity, its
  >   SHA-256 in Play Console format, the key version and the PEM. A run that creates a certificate has no artifact and
  >   no release link. Each such run creates another certificate of the same key, with its own serial number, validity
  >   and SHA-256. Once Play has registered a certificate, only that certificate is the right one for the variable.
- The settings table's row `PLAY_UPLOAD_HSM_CERTIFICATE`: value "the PEM of the HSM key's upload certificate (step 6
  below)".
- "A release or a diagnostic build with `prepare-play-hsm` follows …, under *Actions › prepare-play-hsm › Run
  workflow* with *certificate* off; the branch must …" loses "with *certificate* off".
- ***One-time setup*, step 6** becomes: "**Create the upload certificate.** Leave `PLAY_UPLOAD_HSM_CERTIFICATE`
  unset. *Actions › prepare-play-hsm › Run workflow* on `main`, *Run workflow*, and approve the run. Only `sign`
  runs; it fails on purpose, and its summary shows the certificate. Copy the PEM from the summary, with its `BEGIN`
  and `END` lines, into the repository variable `PLAY_UPLOAD_HSM_CERTIFICATE`."
- **Step 7** loses "with *certificate* off".
- ***When a run of `prepare-play-hsm` fails***:
  - The bullet on "… is not set; …" and "… is not one PEM certificate of an RSA 4096 key." is replaced by two
    bullets:
    - "**`sign`: "The repository variable PLAY_UPLOAD_HSM_CERTIFICATE is empty, …":** the run created the upload
      certificate of the HSM key, as in step 6. Follow the fix in the summary of `sign`."
    - "**`sign`: "PLAY_UPLOAD_HSM_CERTIFICATE has the wrong content: …":** nothing was signed. Replace the variable
      as the summary of `sign` says: with the upload key certificate that Play Console shows, if a certificate of
      this key is registered there, or, if nothing is registered in Play yet, with the offered certificate, which the
      first upload then registers. `openssl x509 -noout
      -fingerprint -sha256 -in ‹file›` prints a certificate's SHA-256 in Play Console format, to compare them. If
      Play Console gives the certificate as a DER file, `openssl x509 -inform DER -in ‹file› -out upload.pem`
      converts it to PEM."
  - "The HSM key ‹KEY› in ‹KEY_RING› does not match PLAY_UPLOAD_HSM_CERTIFICATE.": the explanation becomes "the
    certificate belongs to the key, but Google's library does not offer the key with it. Check that the key ring is
    the configuration's and holds only its key, and report it."
  - "**Certificate mode: "‹method› ‹URL› failed with HTTP ‹status›: …"**" and "**Certificate mode: the key has not
    exactly one enabled version, …**" lose the prefix "Certificate mode: ", because the key lookup runs in every
    run of `sign`. "**Certificate mode: "DEVELOPER_NAME is not set; …"**" becomes "**Creating the upload
    certificate: "DEVELOPER_NAME is not set; …"**".
- ***Specs* table:** after the row `drop-run-base`, add
  `| — | The upload certificate decided by the state of PLAY_UPLOAD_HSM_CERTIFICATE | `certificate-by-state` |`.

## 7. `TESTS.md` (M9, T6)

The entries carry no run link, run id or run number (`keltkey-docs.md`). If pull request #99 (checks 453 and 456)
is merged before this change, the edits below apply to its text in the same way.

**Checks 446 and 447** keep their markers, texts and results; each gets a note at its end:

- 446: *(Withdrawn by certificate-by-state: the input certificate no longer exists; `sign` creates the upload
  certificate when `PLAY_UPLOAD_HSM_CERTIFICATE` is empty or has the wrong content, checks 458 and 459.)*
- 447: *(Withdrawn by certificate-by-state: the input certificate no longer exists, and a run whose
  `PLAY_UPLOAD_HSM_CERTIFICATE` belongs to the HSM key signs the bundle, check 457.)*

The other checks that name 446 or certificate mode (448–451, 454–456) stay as they are: they record what was run
then, and the certificate of 446 is still upstream's.

**Summary paragraph:** "Checks 7, 11, 19 and 360 are withdrawn." becomes "Checks 7, 11, 19, 360, 446 and 447 are
withdrawn." The list of checks not run gets, after the item on signing with the Cloud HSM key, "and 457–459 (the
upload certificate decided by the variable's state, not run yet; by the maintainer after the merge, 458 and 459
optional)". 446 and 447 stay in the list of checks that ran.

**New checks**, after 456, in this order of their numbers; the maintainer runs 458 and 459 before 457, so that 457
also shows that the variable was restored:

> 457. ⬜ **A run decided by the variable, correct** — after the merge of certificate-by-state, *Actions ›
> prepare-play-hsm › Run workflow* shows only the branch, no checkbox. A run on a branch `diagnostic/‹topic›` created
> from `main`, with `PLAY_UPLOAD_HSM_CERTIFICATE` holding the certificate of 446: `version` and `build` run; `sign`
> waits for the approval, signs, and its summary's SHA-256 equals that of 446; `release-link` writes the link. The
> bundle is not uploaded and the link is left unused. *Not run yet (by the maintainer after the merge, after 458 and
> 459 if they run).*
>
> 458. ⬜ **A run decided by the variable, empty** *(optional)* — save the variable (`gh variable get
> PLAY_UPLOAD_HSM_CERTIFICATE > upload.pem`, then check that `openssl x509 -noout -fingerprint -sha256 -in
> upload.pem` shows the SHA-256 of 446), delete it (`gh variable delete PLAY_UPLOAD_HSM_CERTIFICATE`), and start a
> run on a branch `diagnostic/‹topic›`: `version`, `build` and `release-link` are skipped; `sign` waits for the
> approval and fails; the annotation and the summary give the reason "no upload certificate is set" and the fix
> "set" in the two cases; the summary shows a new PEM with the subject of 446, valid 30 years, whose SHA-256 differs from that of
> 446; the run has no artifact `keltkey-play-*`. Do not register the new certificate. Then restore the variable
> (`gh variable set PLAY_UPLOAD_HSM_CERTIFICATE < upload.pem`) and check that `gh variable get
> PLAY_UPLOAD_HSM_CERTIFICATE | openssl x509 -noout -fingerprint -sha256` shows the SHA-256 of 446. *Not run yet
> (optional, by the maintainer after the merge).*
>
> 459. ⬜ **A run decided by the variable, wrong content** *(optional)* — save the variable as in 458, set it to the
> certificate of another RSA 4096 key (`openssl req -x509 -newkey rsa:4096 -nodes -keyout /dev/null -subj
> /CN=throwaway -days 1 | gh variable set PLAY_UPLOAD_HSM_CERTIFICATE`), and start a run on a branch
> `diagnostic/‹topic›`: `version` and `build` run; `sign` waits for the approval and fails; its annotation and its
> summary give the reason "wrong content" with the throwaway certificate's SHA-256, and the fix "replace" in the two
> cases, the second naming the first upload; the summary offers a new PEM of the HSM key;
> `release-link` is skipped and the run has no artifact `keltkey-play-*`. Restore the variable and check it as in
> 458. *Not run yet (optional, by the maintainer after the merge).*

While the variable is deleted or replaced, every run of `prepare-play-hsm` creates a certificate and fails; nothing
reaches Play. The certificates these checks create are never registered. Each such run uses up a run number, which
only leaves a gap in the `versionCode`s.

## 8. Error handling

| Operation | Failure | Recoverable? | Caller gets | Logged |
|---|---|---|---|---|
| the variable is empty | — (a state) | yes: the fix in the summary | the summary of §5.3, the annotation, exit 1; `release-link` skipped | annotation, summary, two log lines |
| the variable has the wrong content | — (a state) | yes: the fix in the summary | as above, with the wrong-content texts | as above |
| `KEY_RING`, `KEY`, `AUTH_TOKEN` | malformed or blank | yes, fix the variable or the step | one `::error::` (unchanged texts), nothing created or signed, no summary | annotation |
| the key lookup | HTTP not 2xx, network, a body without the fields; not exactly one enabled version; another algorithm or protection level | yes: a new run, or fix the key or the variables | `::error::` with method, URL, status and Google's message, or naming what differs (unchanged texts); no summary | annotation |
| `DEVELOPER_NAME` (empty or wrong state only) | blank, or a CN over 64 characters | yes, fix the repository variable | `::error::` (unchanged texts), nothing created | annotation |
| `asymmetricSign`, the check of the new certificate | as today | as today (cloud-hsm-signing §11) | `::error::`, no summary | annotation |
| the bundle inputs, `GOOGLE_APPLICATION_CREDENTIALS` (correct state only) | as today | as today | `::error::` (unchanged texts), no summary | annotation |
| the sign phase (correct state) | every failure of cloud-hsm-signing §11 | as there | as there; summary *not signed: ‹reason›*, `signed/` deleted | as there |
| the artifact is missing in the correct state (the variable changed during the run) | `download-artifact` fails, or the action's "The artifact does not hold exactly app-release.aab." | yes, a new run | the job fails before or in the sign phase; nothing signed | annotation |
| an unexpected exception | — | — | `::error::The sign action failed: ‹message›`, stack on stderr | log |

No message, summary or log line contains the token; the action never prints `AUTH_TOKEN`, and `auth` registers it as a
secret.

**Edge cases.**
- *The variable changes during a run.* Each job reads `vars` when it starts. If the variable is set after `version`
  was skipped, `sign` reaches the correct state without an artifact and fails at the download; if it is emptied after
  `build`, `sign` creates a certificate and fails. Both fail without signing.
- *An environment variable `PLAY_UPLOAD_HSM_CERTIFICATE` in `google-play`.* The job-level `if:`s see only the
  repository's value; the steps of `sign` see the environment's, which wins (§11 item 2). Mixed values fail as in the
  previous case. `TECHNICAL.md` already says to keep no such variable in the environment.
- *A run on a branch other than `main` or `diagnostic/*`.* With the variable set, `version` fails as before. With it
  empty, `version` is skipped and the environment's deployment branch rule refuses `sign`. Both fail without
  credentials.
- *A rejected or missing approval.* `sign` does not run; with wrong content `version` and `build` have run, with an
  empty variable nothing ran.
- *A re-run of a run that created a certificate.* It creates another certificate with another SHA-256, which is
  harmless; the summary of the latest attempt counts.

## 9. Invariants and their owners

| Invariant | Owner | Why there |
|---|---|---|
| Only `sign`, in `google-play` after the approval, can obtain the credentials and sign | Google Cloud (the provider's condition, the key ring's binding) and GitHub (the environment) | unchanged; independent of the workflow's text |
| Empty or not decides which jobs run | the workflow's job-level `if:`s | only they can skip `version` and `build` before anything is built |
| Wrong content or correct | the action (`certificateState` after the key lookup) | only `sign` can read the key's public key |
| A run that creates a certificate fails and offers no release | the action (exit 1); the workflow (`release-link` needs `sign`'s success and the variable; the upload of the artifact needs the action's success) | the action is the only place that knows "wrong content"; the workflow keeps the release link and the artifact behind `sign`'s success |
| The bundle's signer is the registered certificate | the action (comparison, `keytool -list`, the signer check) | unchanged; a wrong certificate is caught before an upload |

## 10. Testing

### 10.1 `sign-bundle-hsm.test.mjs` (`node:test`)

The fake `fetch` answers the key lookup in every test that reaches it; `INPUT_MODE` and `CERTIFICATE_ENV`'s `MODE`
go; the constants `MODE_RULE`, `CERT_NOT_SET`, `CERT_RULE` and `REFUSAL` go, and constants for the texts of §5.3
come in. Tests named "bundle mode …" and "certificate mode …" are renamed after the state they test ("signing …",
"the empty state …", "wrong content …").

- **`certificateState`** (pure): `''` is empty; the HSM key's certificate is correct (with `x509`), also with text
  or whitespace around its PEM block; another key's RSA 4096 certificate is wrong, with its fingerprint as
  `previous`; two blocks, a broken block, text without a block, an RSA 2048 and an EC certificate and `' \n'` are
  wrong, with `previous` null.
- **Common inputs**: a missing or malformed `KEY_RING` or `KEY`, a blank `AUTH_TOKEN`: in the empty and the correct
  state, one error, no request, no tool call, no summary.
- **The key lookup**: two versions, another algorithm, another protection level, HTTP 403 with Google's message, a
  network error: in the empty, the wrong and the correct state, the unchanged message, no summary, no tool call, no
  `asymmetricSign`, nothing signed; the message never contains the token.
- **The empty state** (`INPUT_CERTIFICATE` `''` or missing): requests list, publicKey, asymmetricSign in this order;
  no tool call and no `kmsp11` folder; exit 1; stdout is the two log lines then the empty annotation, exactly; the
  summary equals the empty summary of §5.3 for the created certificate; its one PEM verifies with the HSM key, has the
  CN and 30 years; `APPLICATION_ID`, `VERSION_CODE`, `VERSION_NAME` and `GOOGLE_APPLICATION_CREDENTIALS` may be
  absent; a blank `DEVELOPER_NAME` or a CN over 64 characters fails with its message before `asymmetricSign` and
  writes no summary.
- **Wrong content, another key** (`CERT_OTHER`): as the empty state, with the wrong-content annotation and summary,
  ‹previous› the fingerprint of `CERT_OTHER`; no `signed/`, no `kmsp11`, no tool call, also when `unsigned/` holds a
  bundle and the credentials file exists.
- **Wrong content, malformed** (each value of the `certificateState` list that is malformed): the malformed detail.
- **The texts of M5, M7 and M8**: the wrong-content annotation and summary contain "wrong content" and "replace",
  and match neither `/\bempty\b/i` nor `/\bset\b/i`; the empty annotation and summary contain "set" and not
  "replace". Both name the two cases: they contain "already registered", "first upload registers it" and, once,
  "upload key reset" (in case 1 only), and they contain neither "another upload key" nor "saved" (case 1 names only the certificate downloaded from
  Play Console).
- **The correct state**: today's signing tests, with the key lookup's two requests before the first tool call and no
  `asymmetricSign`; they pass without `DEVELOPER_NAME`; the summary, the stdout and the tool calls stay as today.
- **The correct state's failures**: today's failure tests of the sign phase, unchanged in their expectations.
- **`post.mjs`**: unchanged.

### 10.2 Static checks

- Acceptance criteria 2–9 with `git grep`, `git diff` and a YAML parser
  (`ruby -ryaml -e 'YAML.load_file(ARGV[0])' .github/workflows/prepare-play-hsm.yml`).
- `actionlint`, if available, on `prepare-play-hsm.yml`: nothing apart from the known message on
  `$/.github/actions/…`.
- `git diff --stat main... -- infra/ .github/workflows/prepare-play-hsm/ .github/workflows/tests.yml
  .github/workflows/tests/` prints nothing.

### 10.3 The other tests

The `run:` command of every job of `tests.yml` except `changes`, `play-signing-infra` (OpenTofu is not installed in
the agent's environment; `infra/` does not change) and `tests`, each where its tool is installed, as listed in
drop-run-base design §7 together with `python3 .github/workflows/prepare-play-hsm/version-test.py`; then the Gradle
gate (acceptance criterion 11). The change touches no Gradle input, so the gate shows that the build is unaffected.

### 10.4 What only GitHub and Google Cloud can show

The job-level `if:`s on a real run, the approval, the key lookup against Cloud KMS with the federated token, and the
three states end to end: checks 457–459 (§7). The pull request's `tests` runs `sign-bundle-hsm` because the action
changes.

## 11. Facts (T8)

Verified on 2026-12-26:

1. **A job-level `if:` can read `vars`.** GitHub's documentation *Contexts reference*
   (`content/actions/reference/workflows-and-actions/contexts.md` of `github/docs`, last changed 2026-12-16,
   commit `51b65b0154`), table *Context availability*: `jobs.<job_id>.if` has the contexts `github, needs, vars,
   inputs`. Its example (`data/reusables/actions/actions-vars-context-example-usage.md`) uses
   `if: ${{ vars.USE_VARIABLES == 'true' }}` on a job, and says: "If a configuration variable has not been set, the
   return value of a context referencing the variable will be an empty string."
2. **Environment variables come later.** The same page: "Configuration variables at the environment level are
   automatically available after their environment is declared by the runner." So a job-level `if:` sees the
   repository's `PLAY_UPLOAD_HSM_CERTIFICATE`, and the steps of `sign` an environment variable of the same name, if
   one exists (cloud-hsm-cleanup §11 item 1: the environment's value wins).
3. **`auth` always sets `auth_token`.** `src/main.ts` of `google-github-actions/auth` at the pinned commit
   `9f7340860df7cdfaba9f643d21e26ff0024a5e77`: the credentials file is written only `if (createCredentialsFile)`
   (line 147), and afterwards, unconditionally, `const authToken = await client.getToken(); … setOutput('auth_token',
   authToken);` (lines 231–234).
4. **The signer role already allows the key lookup.** `infra/play-signing/main.tf`, `google_project_iam_custom_role
   "signer"`: `cloudkms.cryptoKeys.list`, `cloudkms.cryptoKeyVersions.list`,
   `cloudkms.cryptoKeyVersions.viewPublicKey`, `cloudkms.cryptoKeyVersions.useToSign`. The lookup needs the second
   and third, so `infra/` needs no change.
5. **Each creation gives another certificate.** `serialNumber()` takes 16 random bytes and `validity()` starts at the
   time of the run, so two certificates of the same key differ in serial and validity, and so in their SHA-256.
6. **The maintainer's commands of §7** exist in `gh` 2.95.0: `gh variable get`, `gh variable delete` and
   `gh variable set NAME < file` (its help shows `gh variable set MYVARIABLE < myfile.txt`).

Not verified:

7. **That Play compares the upload certificate, not only its public key.** Google's help article *Use Play App
   Signing* (support.google.com, answer 9842756) describes registering the upload key's certificate in Play Console
   and requesting an upload key reset with a PEM certificate, and Play Console names the section *Upload key
   certificate*. No Google source found says whether Play's check of an uploaded bundle compares the whole
   certificate or only its public key. The messages of §5.3 therefore treat a new certificate of the same key as one
   that needs an upload key reset, which is right in either case: replacing the variable with the registered
   certificate always works.
8. **The format of Play Console's certificate download.** Not checked; `TECHNICAL.md` therefore gives the conversion
   only for the case that Play Console offers a DER file.

## 12. The maintainer's checks (for the pull request body)

1. The pull request's `tests` passes, with `sign-bundle-hsm`.
2. After the merge, optionally check 458 (empty) and check 459 (wrong content), each restoring the variable.
3. Check 457 (correct) on a branch `diagnostic/‹topic›`.
4. Record the results in `TESTS.md`, without run links, run ids or run numbers.

## 13. How each MUST is checked

| MUST | Static check (agent) | Real system (maintainer) |
|---|---|---|
| M5: "wrong content" and "replace" | §10.1, *The texts of M5, M7 and M8* | 459 |
| cloud-hsm-signing M3: only `sign`, in `google-play` after the approval, can sign | acceptance criterion 8; `git diff main... -- infra/` is empty | 457–459 (each `sign` waits for the approval) |
| cloud-hsm-signing M4: `sign` signs with the HSM key, no keystore secret | acceptance criterion 8 (no `secrets.`); the signing tests of §10.1 | 457 |
| cloud-hsm-signing M1, M29 | `git diff main... -- infra/` is empty | — |
| prepare-play M5 (tag check), M10, M12, M14 | `version.py` and its test unchanged (§10.2); `version` runs in the wrong and the correct state | 457 |
| prepare-play M4 (MUST NOT): the version is not an input | acceptance criterion 2 | — |
| prepare-play M3, M6: the environment's branches; no job can write | acceptance criterion 8; `environment: google-play` unchanged | 457 |

## 14. Revisions

### Maintainer's corrections after the first draft

1. Case (1) of M7 and M8 names only the upload key certificate downloaded from Play Console; "or the saved PEM" is
   gone from M7, M8, R2.3, R3.3, the summaries of §5.3, and §6 step 6 no longer asks to keep a copy. The test of
   §10.1 checks that no text contains "saved".
2. The empty state uses only "set", the wrong-content state only "replace"; each message names its own verb. No text
   of this spec says "set, or replace"; §10.1 already checks the verbs.

### Responses to spec review round 1

1. *The text test of §10.1 contradicts the annotations of §5.3*: addressed with option (a). Case (1) of both
   annotations ends with ": a new certificate needs an upload key reset.", so annotations and summaries each contain
   "upload key reset" once, in case 1, as M7 and M8 say.
2. *§6 widens case (2)*: addressed with the review's wording; the wrong-content bullet names case (2) as "if nothing
   is registered in Play yet", and the variable's bullet ends with "Once Play has registered a certificate, only that
   certificate is the right one for the variable."
3. *The decision log does not name every overruled decision*: addressed; T6 names cloud-hsm-cleanup T4 (design
   §7.1), M9 names cloud-hsm-signing T14 and cloud-hsm-cleanup M7, each with its scope.
4. *The renderer's signature and cells*: addressed in §5.3, *The renderer*; the Subject and key-version cells of the
   template are code spans.
5. *The list of checks that name 446*: addressed in §7 (448–451, 454–456).
