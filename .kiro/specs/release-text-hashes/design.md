# KeltKey — Design: release-text-hashes, the SHA-256 values in the Play release text

Related: [requirements](requirements.md) ("R*n*") · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [docs rules](../../steering/keltkey-docs.md) · [prepare-play design](../prepare-play/design.md) · [cloud-hsm-signing design](../cloud-hsm-signing/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M3**, its proposals **T1–T6**. Decisions of earlier
specs are qualified with their spec folder name. In the workflow, the scripts, the action and the comments of this
change, the first citation in a comment is qualified (`release-text-hashes M1`).

## 0. Decision log

### Maintainer decisions

A MAY is a decision the maintainer confirmed without a keyword; this design follows it and it binds no later change.
A MUST or MUST NOT is checked strictly; §9 says how.

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MAY | **The upload certificate's SHA-256 is an output of the job `sign`:** the value of the certificate `sign` signed the bundle with and found as its only signer. The bundle's SHA-256 is computed by `release-link` from the artifact it downloaded. | — |
| M2 | MAY | **The release text and the summary:** after the line *Prepared by …*, a line ``Bundle SHA-256: `‹hex›` (as sha256sum and the Play Console's original file show it)`` and a line ``Upload certificate SHA-256: `‹AA:BB:…›` (Play Console format)``; for a diagnostic build, the line *A diagnostic build with log messages, for its own testing track only.* follows them. The bundle's file name is not in the release text. The summary's table of `release-link` gets a row *Upload certificate SHA-256 (Play Console format)*. | **prepare-play M21**, as far as the release text names only the run, the branch, the commit and the version; **prepare-play T7**, as far as the table of `release-link` holds the run, the commit, the `versionName`, the `versionCode`, the file name and the SHA-256 only |
| M3 | MUST, MUST NOT | **`release-link` MUST keep `permissions: {}` and MUST NOT run repository code;** it uses only the pinned `actions/download-artifact`, coreutils and Bash. | — |

How each decision was asked and answered:

- M1. Asked: "Should the certificate SHA-256 be an output of the job `sign` (the certificate it signed with and checked
  as the bundle's only signer), rather than the hash of the DER of `PLAY_UPLOAD_HSM_CERTIFICATE` in `release-link`?"
  Answer: "yes". A confirmed "should" gives MAY.
- M2. Asked: "I write the release text and the summary row as proposed" (the wording of §3 and the new row of §5).
  Answer: "yes". A confirmed "I do X" gives MAY.
- M3. Asked: "`release-link` MUST keep `permissions: {}` and MUST NOT run repository code; it uses only the pinned
  `actions/download-artifact`, coreutils and Bash?" Answer: "yes". The maintainer's MUST and MUST NOT keep their
  strength.

Under M3, `release-link` adds the two values to the link in Bash: T1 places the two lines with placeholders in the
link that `version.py` builds, and §5 gives the exact Bash that checks and fills in the placeholders.

### Proposals (technical decisions, not confirmed by the maintainer)

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **`version.py` writes the whole release text, with two placeholders** for the values that exist only after `sign`; `release-link` replaces each placeholder by its checked value. | — | §3 |
| T2 | **The action `sign-bundle-hsm` gets an output `certificate-sha256`,** written only after the bundle was signed and its signer checked; the job `sign` passes it on as a job output. | — | §4 |
| T3 | **`release-link` checks both values and both placeholders before it writes anything;** any failed check fails the job with one annotation and no link. | — | §5 |
| T4 | **Messages** as §5 and §6. | — | §5, §6 |
| T5 | **Tests** as §8, including the required local dry run of §8.3. | — | §8 |
| T6 | **Documentation and manual checks** as §7: `TESTS.md` checks 471 and 472. | — | §7 |

## 1. Overview

The release text is built in the job `version` (`version.py`, `release_form`), which runs before `build` and `sign`,
so neither SHA-256 exists yet when the link is made. The link reaches `release-link` as the job output
`release-form`. `release-link` is the first job that has both values: it downloads the signed bundle and computes its
SHA-256 today, and after this change it also receives the certificate's SHA-256 from `sign`.

Under M3, `release-link` cannot run `version.py` or any other script of the repository. So the wording stays in
`version.py`, where `version-test.py` tests it, and `release-link` does only a text substitution in Bash on the link
it received (T1). The values it inserts are checked against a strict pattern first, so they need no URL encoding
except the certificate's colons.

```
version   ──release-form (with two placeholders)──────────────┐
build                                                         ▼
sign      ──certificate-sha256 (AA:BB:…, after the check)──▶ release-link: download, sha256sum, check, replace,
                                                              summary
```

**Technology:** unchanged. `version.py` Python 3.8+ standard library; the action Node.js 24 built-ins; the job
`release-link` Bash and coreutils on `ubuntu-latest`; tests with `unittest` and `node --test`, run by
`.github/workflows/tests.yml`.

## 2. Files

| File | Change |
|---|---|
| `.github/workflows/prepare-play-hsm/version.py` | `release_form` adds the two lines with placeholders (§3); docstrings |
| `.github/workflows/prepare-play-hsm/version-test.py` | tests of §8.1 |
| `.github/actions/sign-bundle-hsm/action.yml` | `outputs: certificate-sha256` (§4) |
| `.github/actions/sign-bundle-hsm/sign-bundle-hsm.mjs` | writes the output after a signed and checked bundle (§4) |
| `.github/actions/sign-bundle-hsm/sign-bundle-hsm.test.mjs` | tests of §8.2 |
| `.github/workflows/prepare-play-hsm.yml` | `sign`: step id and job output; `release-link`: the checks, the replacement, the new row, comments (§4, §5) |
| `TECHNICAL.md`, `TESTS.md` | §7 |

`tests.yml` and `tests/changes.sh` need no change: the jobs `play-hsm-version` and `sign-bundle-hsm` already run when
these files change.

## 3. The release text (`version.py`, M2, T1)

`release_form` builds the body as today and inserts two lines after the line *Prepared by …*:

```
Prepared by [prepare-play-hsm run #‹r›](‹run url›) from `‹branch›` at ‹sha›: versionName `‹name›`, versionCode ‹code›.
Bundle SHA-256: `:bundle-sha256:` (as sha256sum and the Play Console's original file show it)
Upload certificate SHA-256: `:certificate-sha256:` (Play Console format)
A diagnostic build with log messages, for its own testing track only.        ← diagnostic builds only
```

The lines are joined with `\n`, as the diagnostic line is today. The body is encoded as today
(`urllib.parse.quote(value, safe='')`), so the placeholders appear in the link as `%3Abundle-sha256%3A` and
`%3Acertificate-sha256%3A`. The parameters and their order stay `tag`, `target`, `title`, [`prerelease`,] `body`.

The placeholders contain `:`, which a Git ref name cannot contain, and a `%` in the branch is encoded as `%25`, so no
other part of the link can produce them. `release-link` still checks that each occurs exactly once (§5).

The placeholder strings are module constants of `version.py` (`BUNDLE_SHA256 = ":bundle-sha256:"`,
`CERTIFICATE_SHA256 = ":certificate-sha256:"`), so the tests use the same values. Their encoded forms are written
literally in `release-link`, with a comment naming `version.py`; §8.1 tests the encoded forms, so a change on one
side fails the test.

The summary of `version` and the outputs other than `release-form` do not change.

## 4. The certificate's SHA-256 from `sign` (M1, T2)

**The action.** `action.yml` gets:

```yaml
outputs:
  certificate-sha256:
    description: The SHA-256 of PLAY_UPLOAD_HSM_CERTIFICATE in Play Console format, set only after the bundle was signed with it and its only signer checked
```

In `signBundle` of `sign-bundle-hsm.mjs`, after the last signer check (step 7, *Exactly one signing certificate, the
configured one*) and before `row.signed` is set, the action appends `certificate-sha256=${row.fingerprint}\n` to
`env.GITHUB_OUTPUT` with `appendFileSync`:

```js
appendFileSync(env.GITHUB_OUTPUT, `certificate-sha256=${row.fingerprint}\n`);   // release-text-hashes M1, T2
row.signed = 'yes, with jarsigner and the Cloud HSM key (SHA256withRSA, SHA-256)';
```

`row.fingerprint` is `X509Certificate.fingerprint256` of `PLAY_UPLOAD_HSM_CERTIFICATE`, the value `signBundle` has
just compared with the key store's certificate and the bundle's only signer, and the value of the summary row *Upload
certificate SHA-256 (Play Console format)*. Node.js gives it as 32 upper-case hex pairs separated by `:`.

Nothing is written to `GITHUB_OUTPUT` on any other path: not when a certificate is created (that path throws before
the sign phase), not when signing or a check fails. If the write itself fails (for example `GITHUB_OUTPUT` unset),
the exception reaches the existing `catch` of `run()` as a non-`Failure`: the action prints `::error::The sign action
failed: ‹message›`, logs the stack to stderr, deletes `signed/` in `finally` because `row.passed` is still false, and
returns 1. Because `row.signed` is still empty, the summary row *Signed* shows `— (not signed: the job failed)`.
Nothing is uploaded and `release-link` does not run. This is fatal for the run; a new run is the remedy, as for every
failure of `sign`.

**The workflow.** The step *Sign and check* gets `id: sign`; the job `sign` gets

```yaml
outputs:
  certificate-sha256: ${{ steps.sign.outputs.certificate-sha256 }}
```

The value holds no secret (it is the hash of a public certificate) and GitHub does not mask it.

## 5. `release-link` (M2, M3, T3)

The job keeps `permissions: {}`, `needs: [version, sign]`, its `if:`, `timeout-minutes` and its one
`download-artifact` step. Its `env:` gets `CERTIFICATE_SHA256: ${{ needs.sign.outputs.certificate-sha256 }}`; the
`run:` script uses no `${{ }}`.

The step *Write the release link* does, in this order, and stops at the first failure with one `::error::` line and
exit 1, before anything is written to `GITHUB_STEP_SUMMARY`:

| # | Check or action | Failure annotation |
|---|---|---|
| 1 | exactly one `signed/*.aab`, a regular file (unchanged) | `The artifact must hold exactly one bundle, found: ‹list›` (unchanged) |
| 2 | file name matches `^[A-Za-z0-9._-]+\.aab$` (unchanged) | `Unexpected bundle name: ‹file›` (unchanged) |
| 3 | `sha256sum` gives `^[0-9a-f]{64}$` (unchanged) | `Could not compute the SHA-256 of ‹file›` (unchanged) |
| 4 | `CERTIFICATE_SHA256` matches `^([0-9A-F]{2}:){31}[0-9A-F]{2}$` | `The job sign gave no upload certificate SHA-256 in Play Console format.` |
| 5 | `RELEASE_FORM` contains `%3Abundle-sha256%3A` exactly once and `%3Acertificate-sha256%3A` exactly once | `The release link of the job version does not hold the SHA-256 placeholders exactly once.` |
| 6 | replace the first placeholder by the bundle's SHA-256, the second by `CERTIFICATE_SHA256` with every `:` written as `%3A`, in the form given below | — |
| 6a | the replaced link holds neither placeholder and holds the bundle's SHA-256 | `Could not fill the SHA-256 values into the release link.` |
| 7 | append the summary: as today, with the replaced link and a new last table row `\| Upload certificate SHA-256 (Play Console format) \| \`‹AA:BB:…›\` \|` | — |

Checks 5, 6 and 6a are written in this form. Each pattern is a quoted variable expansion (`"$bundle_p"`), because in
Bash a pattern that starts with `%` is anchored at the end of the string, and both a literal `%3A…` pattern and an
unquoted `$p` match nothing, which would leave the placeholders in the link without an error:

```bash
bundle_p='%3Abundle-sha256%3A'; cert_p='%3Acertificate-sha256%3A'   # version.py BUNDLE_SHA256 / CERTIFICATE_SHA256, encoded
once() { local rest=${RELEASE_FORM#*"$1"}; [[ "$rest" != "$RELEASE_FORM" && "$rest" != *"$1"* ]]; }
once "$bundle_p" && once "$cert_p" || { echo "::error::The release link of the job version does not hold the SHA-256 placeholders exactly once."; exit 1; }
link=${RELEASE_FORM/"$bundle_p"/$sum}
link=${link/"$cert_p"/${CERTIFICATE_SHA256//:/%3A}}
[[ "$link" != *"$bundle_p"* && "$link" != *"$cert_p"* && "$link" == *"$sum"* ]] || { echo "::error::Could not fill the SHA-256 values into the release link."; exit 1; }
```

With `patsub_replacement` (on by default in Bash 5.2), a `&` in a replacement would stand for the match. The inserted
values hold only `[0-9a-f]`, `[0-9A-F]` and `%3A` after checks 3 and 4, so no `&` can occur.

Annotation 4 does not echo the value: it comes from another job and is not trusted to be printable. A missing output
(empty string) fails at 4. The inserted values contain only `[0-9a-f]`, `[0-9A-F]` and `%3A`, so the link stays a
valid URL and the Markdown link of the summary is not broken.

**Edge cases.**
- *A re-run of only `release-link`* (after it failed): GitHub keeps the outputs of the succeeded jobs `version` and
  `sign`, so the re-run gets the same link and certificate value and downloads the same artifact.
- *An artifact replaced by a later attempt of `sign`*: a re-run of `sign` signs again and sets the output again; the
  values in `release-link` belong to the same attempt as the artifact it downloads.
- *A diagnostic build*: the diagnostic line follows the two new lines; *Set as a pre-release* stays.
- *An empty or wrong `PLAY_UPLOAD_HSM_CERTIFICATE`*: `release-link` does not run (unchanged `if:` and `needs`).

The job's comment states that it has no permission, checks out nothing and runs no repository code, and that it
fills in the two values of release-text-hashes M2 from `sign` (M1) and the artifact.

## 6. Invariants and their owners

| Invariant | Owner | Why there |
|---|---|---|
| The certificate value is the bundle's signer | the action (`signBundle`, then the output) | only `sign` sees the key store and verifies the signature |
| The certificate value is in Play Console format | the action produces it; `release-link` checks it (§5, 4) | the job boundary is a trust boundary for the link's content |
| The bundle value is the uploaded file's SHA-256 | `release-link` | it holds the exact artifact the maintainer downloads |
| The wording and order of the release text | `version.py` | it is unit tested there; `release-link` may not run repository code (M3) |
| Each placeholder exactly once | `release-link` (§5, 5) | a mismatch between the two sides fails the run instead of publishing a wrong text |

## 7. Documentation (R6, T6)

**`TECHNICAL.md`, *Release procedure (Google Play)*, the paragraph "The run has four jobs; …".** Its last sentences
become: "`release-link` has no permission and runs no repository code: it checks that the artifact holds exactly one
bundle and computes its SHA-256. It writes into the run's summary the link *Create the release ‹tag›*, whose release
text names the run, the branch, the commit, the version, the bundle's SHA-256 and the upload certificate's SHA-256
that `sign` signed with, and a table with the run, the commit, the `versionName`, the `versionCode`, the bundle's file
name, its SHA-256 and the upload certificate's SHA-256 (Play Console format). The workflow uploads nothing to Google
Play and creates no release."

**The same section, *Each release or diagnostic build*.** Step 4: "…the title and a short text filled in: the run, the
branch, the commit, the version, the bundle's SHA-256 and the upload certificate's SHA-256." Step 5 becomes: "Download
the artifact `keltkey-play-‹versionName›` from the same run and unzip it. Check that `sha256sum` of the bundle equals
the bundle's SHA-256 in the release text, and that the upload certificate's SHA-256 in the release text equals the
*Upload key certificate* in Play Console. Then, in Play Console, …" (the rest of the step as it is). After the
upload sentence: "Play Console then shows the same SHA-256 for the bundle's original file (German: *Originaldatei*)
as the release text."

**The overview bullet** of `prepare-play-hsm.yml` near the top of *Dev and release builds* adds
`release-text-hashes` to its list of specs and, where it describes `release-link`, says that the release text names
both SHA-256 values.

**The *Specs* table:** a row `| — | The SHA-256 values in the Play release text | \`release-text-hashes\` |` after
`check-play-signing`.

**`TESTS.md`**, appended after 470:

> 471. ⬜ **The SHA-256 values in the release text** — after the merge of release-text-hashes, a run of
> `prepare-play-hsm` on a branch `diagnostic/‹topic›` created from `main`: when `release-link` has passed, the form
> opened from its link shows the text *Prepared by …*, then ``Bundle SHA-256: `‹hex›` (as sha256sum and the Play
> Console's original file show it)``, then ``Upload certificate SHA-256: `‹AA:BB:…›` (Play Console format)``, then the
> diagnostic line, and *Set as a pre-release* ticked. The bundle's value equals `sha256sum` of the bundle unzipped
> from the run's artifact and the row *SHA-256* of the summary of `release-link`; the certificate's value equals the
> new row *Upload certificate SHA-256 (Play Console format)* of that summary and the row of the same name in the
> summary of `sign`.
>
> 472. ⬜ **The values match Play Console** — the bundle of 471 (or of the next release) uploaded to its track: Play
> Console shows the release text's bundle SHA-256 for the bundle's original file (*Originaldatei*), and its *Upload
> key certificate* SHA-256 equals the release text's certificate value.

A result, when recorded, names the date and time, the branch or commit and the observed values (the two SHA-256
values); no run link, run id or run number. `TECHNICAL.md` describes the current state only, with no reference to the
text before this change.

## 8. Tests (R5, T5)

### 8.1 `version-test.py` (unit, job `play-hsm-version`)

- `test_release`: the body equals exactly the three lines of §3 with the literal placeholders `:bundle-sha256:` and
  `:certificate-sha256:`; the parameter order stays `tag, target, title, body`.
- `test_diagnostic`: the body has four lines in the order of §3, the diagnostic line last.
- A new test: the raw query contains `%3Abundle-sha256%3A` and `%3Acertificate-sha256%3A` exactly once each, for a
  release and for a diagnostic build, including the special-character branch of the existing test; the constants
  `version.BUNDLE_SHA256` and `version.CERTIFICATE_SHA256` encode to these strings.
- `test_special_characters_arrive_unchanged_apart_from_the_backtick` stays and passes: the encoded placeholders use
  only characters of its allowed set.
- The tests of `main()` that check the output `release-form` take the new body.

### 8.2 `sign-bundle-hsm.test.mjs` (unit with stubbed tools, job `sign-bundle-hsm`)

The test environment gets `GITHUB_OUTPUT` pointing to a file in the test's temporary folder.

- A signed run: the file holds exactly `certificate-sha256=‹FP›\n`, `FP` being `fingerprint256` of `CERT_HSM`.
- Every failing sign-phase case (for example the key store with another certificate, a failed `jarsigner`, another
  signer in the bundle) and the certificate-creating cases (empty, wrong, malformed variable): the file is missing or
  holds no `certificate-sha256=` line.
- `GITHUB_OUTPUT` unset in a run that would sign: exit 1, `::error::The sign action failed: …`, `signed/` removed,
  and the summary's row *Signed* begins with `— (not signed`.

### 8.3 The workflow (static and manual)

`release-link`'s Bash is inline in the workflow and runs only on GitHub. No workflow of the repository runs
`actionlint`; the implementer runs it locally if it is available, and it reports nothing new on
`prepare-play-hsm.yml`.

**Local dry run (required, R5.4).** The implementer runs the `run:` script of the step *Write the release link*
locally in Bash, with `GITHUB_STEP_SUMMARY` pointing to a temporary file and these fixed inputs:

| Input | Expected result |
|---|---|
| `RELEASE_FORM` from `version.py` for a release, a sample `signed/‹name›.aab`, a valid `CERTIFICATE_SHA256` | exit 0; the link in the summary parses with `urllib.parse.parse_qs` to the §3 body with both values filled in; the summary's last row holds the certificate value |
| the same for a diagnostic build | as above, with the diagnostic line last and `prerelease=1` |
| `CERTIFICATE_SHA256` empty | exit 1, one `::error::` (annotation 4), the summary file empty |
| `CERTIFICATE_SHA256` of the wrong format (lower case, or 31 pairs) | exit 1, one `::error::` (annotation 4), the summary file empty |
| `RELEASE_FORM` without a placeholder, or with one twice | exit 1, one `::error::` (annotation 5), the summary file empty |

The pull request's description records the outcome of each row. Checks 471 and 472 test the step on GitHub.

## 9. How the MUST and MUST NOT are checked

| Decision | Check |
|---|---|
| M3, `permissions: {}` | review of the diff: the job `release-link` keeps `permissions: {}` and the workflow's top-level `permissions: {}` |
| M3, no repository code | review of the diff: `release-link` has no `actions/checkout`, no `uses: ./…` or `$/…`, and its `run:` calls no file of the repository; its only `uses:` is the pinned `actions/download-artifact` |

## 10. Responses to the spec review

| Finding | Response |
|---|---|
| The placeholder replacement in Bash was unspecified | Addressed: §5 gives the exact Bash with quoted patterns, and the new check 6a fails the job if a placeholder remains |
| `actionlint` is not run by any workflow | Addressed: R5.3 runs `actionlint` locally, if available; R5.4 and §8.3 require a local dry run with fixed inputs, its outcome recorded in the pull request |
| The summary of `sign` could say "signed" after a failed output write | Addressed: §4 writes the output inside `signBundle` before `row.signed` is set; §8.2 asserts the row *Signed* |
| *Out of scope* conflicted with the new output | Addressed: the item names the output `certificate-sha256` as the job `sign`'s only change |
| The origin of M1–M3 was not recorded | Addressed: §0 records each question with its RFC 2119 word and the maintainer's answer |
