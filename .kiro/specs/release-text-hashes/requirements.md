# Requirements: release-text-hashes, the SHA-256 values in the Play release text

Related: [design](design.md) ("M*n*", "T*n*") · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [docs rules](../../steering/keltkey-docs.md) · [prepare-play design](../prepare-play/design.md) · [cloud-hsm-signing design](../cloud-hsm-signing/design.md)

## Summary

The job `release-link` of `.github/workflows/prepare-play-hsm.yml` writes into the run's summary a link to GitHub's
release form, filled in. The form's release text names the run, the branch, the commit and the version. After this
change it also names:

1. the SHA-256 of the signed bundle, in hex as `sha256sum` prints it, which is the value that Play's API returns as
   `sha256` and that Play Console shows for the uploaded bundle's original file (German: *Originaldatei*);
2. the SHA-256 of the upload certificate the bundle was signed with, in Play Console's format
   (`15:65:F0:…:6F:A4`).

The maintainer can then compare the published GitHub release, Play Console and the run's artifact by hand. The
summary of `release-link` also shows the upload certificate's SHA-256.

The maintainer's decisions are M1–M3 in the [design's decision log](design.md#0-decision-log), with the strength
given there. Everything else is a proposal (T1–T6). No point is left open.

**Terms.**
- *The release text*: the `body` parameter of the link *Create the release ‹tag›*, which GitHub's form shows as the
  release's description.
- *The bundle*: the one `.aab` file in the artifact `keltkey-play-‹versionName›` of the run, the file the maintainer
  uploads to Play.
- *The upload certificate*: the certificate in `PLAY_UPLOAD_HSM_CERTIFICATE` that the job `sign` signed the bundle
  with and found as the bundle's only signer.

## Requirement 1: The release text

1. The release text names the bundle's SHA-256 as 64 lower-case hex digits, the same value `sha256sum` prints for
   the bundle.
2. The release text names the upload certificate's SHA-256 as 32 upper-case hex byte pairs separated by colons, the
   same value the summary of `sign` shows in its row *Upload certificate SHA-256 (Play Console format)*.
3. (M1, MAY) The certificate's SHA-256 is the one `sign` reports for the certificate it signed with and checked as
   the bundle's only signer.
4. (M2, MAY) The wording and the order of the release text are those of design §3: the line *Prepared by …* as
   today, then the line of the bundle's SHA-256, then the line of the certificate's SHA-256, then, for a diagnostic
   build only, the line *A diagnostic build with log messages, for its own testing track only.* The bundle's file
   name is not in the release text.
5. Everything else in the link stays as it is: the tag, the target, the title, *Set as a pre-release* for a
   diagnostic build, and the text of the line *Prepared by …*.

## Requirement 2: The summary of `release-link`

1. (M2, MAY) The summary's table gets a row *Upload certificate SHA-256 (Play Console format)* with the same value
   as the release text. The other rows stay as they are.
2. When `release-link` cannot name both values correctly, it fails with one `::error::` annotation and writes no
   link to the summary.

## Requirement 3: What `release-link` may do

1. (M3, MUST) `release-link` keeps `permissions: {}`.
2. (M3, MUST NOT) `release-link` runs repository code. It uses only the pinned `actions/download-artifact`,
   coreutils and Bash, as today; the values and texts it receives from other jobs are data.

## Requirement 4: Unchanged behaviour

1. The jobs `version`, `build` and `sign` behave as before for the maintainer: the same conditions, permissions,
   environment, artifacts, summaries and failures. `sign` makes the certificate's SHA-256 available to later jobs of
   the run only when it has signed the bundle and checked the signature.
2. A run with an empty or wrong `PLAY_UPLOAD_HSM_CERTIFICATE` behaves as before: no release link.

## Requirement 5: Tests

1. `version-test.py` next to `version.py` covers the release text of a release and of a diagnostic build, with the
   two new lines in place.
2. The test of the action `.github/actions/sign-bundle-hsm` covers that the certificate's SHA-256 is handed on after
   a signed bundle only, and not after a failure or a created certificate.
3. The checks of the pull request pass: the Gradle gate and the workflow-script tests of `tests.yml`. `actionlint`, if
   available, reports nothing new on `prepare-play-hsm.yml`.
4. Before the pull request is opened, the step *Write the release link* of `release-link` has been run locally with
   fixed inputs (design §8.3), and the pull request's description records the outcome.

## Requirement 6: Documentation

1. `TECHNICAL.md` describes the release text and the summary of `release-link` as they are after this change, and
   the release procedure says where to compare each value. It describes only the current state: no reference to
   the state before this change.
2. `TECHNICAL.md`'s *Specs* table gets a row for `release-text-hashes`.
3. `TESTS.md` gets new checks numbered from 471, for a run after the merge and for the comparison with Play Console.
   Their results, when recorded, name the date and time, the branch or commit and the observed values; never a link
   to a run, a run id or a run number.

## Out of scope

- Checking the values automatically against Play Console or Play's API.
- Any change to how the job `sign` signs, checks or creates certificates, or to its summary. Its only change is the
  output `certificate-sha256`.
- The release text of builds other than those of `prepare-play-hsm.yml`.
