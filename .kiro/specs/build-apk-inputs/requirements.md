# Requirements: two checkboxes for the manual build-apk run

Related: [design](design.md) ("M*n*", "T*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md)

## Introduction

A manual run of `.github/workflows/build-apk.yml` can build the dev build without logging (N) when *LOGGING* is set to
`off`, and the insecure test build (I) when *INSECURE* is ticked. After this change, *LOGGING* is a checkbox too, and a
third checkbox builds a release APK signed with a throwaway key (R), with its own app id, so that it never stands in
the way of the Play version. The emulator checks of the Play version use R (release-without-logging T10).

The decisions are in the [design's decision log](design.md#0-decision-log-authority), which is the authority.

## Requirements

### Requirement 1: The checkbox for the dev build without logging (M4, T1)

1. The manual run SHALL offer a checkbox *Also build the dev build without logging*, unticked by default, in place of
   the *LOGGING* choice.
2. Ticked, the run SHALL build and sign N as a manual run with *LOGGING* `off` did; pushes to the stable branches
   SHALL build N as before.

### Requirement 2: The checkbox for the release build with a throwaway key (M1–M3, T1–T4)

1. The manual run SHALL offer a checkbox *Also build a release build signed with a throwaway key*, unticked by
   default. Only a manual run with it ticked SHALL build R.
2. R SHALL be a release APK without logging, with the app id `‹APPLICATION_ID›.fakerelease`, built with the release
   checks of the normal release build (`checkReleaseVariables`, `checkReleaseNoLogging`).
3. R SHALL be signed with a key created in the same run and used for nothing else; the job SHALL reference no secret.
4. The run SHALL upload R as the artifact `keltkey-fakerelease-apk` and show the throwaway certificate's SHA-256 in
   its summary.
5. `app/signing-certificates/app.keltkey.fakerelease/certificates.txt` SHALL exist with no certificate, so that R shows
   the privacy-policy stub.

### Requirement 3: Documentation (T5)

1. `TECHNICAL.md` and `FORKING.md` SHALL describe the two checkboxes, R and its folder; `TESTS.md` SHALL list checks
   414 and 415 as not run.
