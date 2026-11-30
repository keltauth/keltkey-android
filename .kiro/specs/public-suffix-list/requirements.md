# Requirements: refuse an rpId that is a public suffix

Related: [design](design.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md)

## Introduction

Before this change, KeltKey accepted any rpId that passed `RpIdValidator` and, for a browser, was the origin's host
or a suffix of it. A website at `https://evil.github.io` could therefore create and use passkeys for `github.io`, a
suffix under which anyone can publish a site, so a passkey for such an rpId was open to every site below it. After
this change, KeltKey ships a pinned copy of the Public Suffix List and applies the WebAuthn/HTML rule: a browser may
use an rpId that is a public suffix only when it equals the origin's host, never as a suffix of a longer host. A
native app may never use one. The query phase applies the same rule, so the passkey sheet offers nothing for a request
KeltKey would refuse. No text changes.

The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log-authority), which is
the authority.

## Glossary

- **Public Suffix List (PSL):** the list published at [publicsuffix.org](https://publicsuffix.org/), with its ICANN
  and private sections.
- **Public suffix:** a name the PSL's formal algorithm returns as a public suffix: a normal rule, a name covered by a
  wildcard rule and not by an exception rule, or a single label (the implicit rule `*`). Examples: `com`, `co.uk`,
  `github.io`, `blogspot.com`, `test.ck`.
- **Pinned copy:** the file `app/src/main/res/raw/public_suffix_list.dat` (M1, T1).
- **Browser host:** the lower-cased host of the origin an allowlisted browser reports; there is none for a native app.
- **The rule:** `isRpIdAllowed(rpId, browserHost, suffixes)`: an rpId is allowed when it equals the browser host or
  is not a public suffix (M3–M5, T4).

## Requirements

### Requirement 1: The pinned list

1. THE app SHALL ship a verbatim copy of the PSL, both its ICANN and its private section, as a raw resource (M1, T1).
2. THE app SHALL NOT download the list at runtime (M1).
3. `TECHNICAL.md` SHALL state the copy's date and SHA-256 and the manual update procedure, in a section written like
   *Updating the privileged-browser list* (M1, T10).

### Requirement 2: The matcher

1. THE app SHALL decide whether a name is a public suffix with its own matcher of the PSL's formal algorithm: normal
   rules, wildcard rules, exception rules and the implicit rule `*`, case-insensitively (M2, T2).
2. THE matcher SHALL compare rules in their ASCII form, so a Unicode rule matches the A-labels `RpIdValidator`
   accepts (T2).
3. A rule the matcher cannot read SHALL be skipped, not thrown, and a unit test SHALL fail when the pinned copy has
   such a rule (T2).
4. THE list SHALL be read and parsed once per process, at its first use, not when the app starts (T3).
5. No dependency SHALL be added for it (M2).

### Requirement 3: Browsers

1. WHEN an allowlisted browser uses an rpId that is a public suffix and differs from its origin's host, THE app SHALL
   refuse the request with `OriginMismatch` and the existing error for a website outside the passkey's site (M3, T5).
2. WHEN the rpId equals the origin's host, THE app SHALL accept it even if it is a public suffix (M3).
3. THE other origin rules SHALL stay as they were: `https` only, the host equal to the rpId or below it, the origin
   normalised with a non-default port kept (T5).

### Requirement 4: Native apps

1. WHEN a native app uses an rpId that is a public suffix, THE app SHALL refuse the request with `InvalidRequest`
   and the existing error for an invalid request, before the app-check question and before any download (M4, T6).

### Requirement 5: The query phase

1. WHEN a create request names an rpId the rule refuses, THE service SHALL offer no KeltKey entry (M5, T7).
2. WHEN a sign-in request's rpId is refused by the rule, THE service SHALL list no passkey for it (M5, T7).

### Requirement 6: License

1. THE license list SHALL name the component "Public Suffix List" with the license "Mozilla Public License 2.0", and
   SHALL show the generic MPL-2.0 text once, headed by its name (M6, T8).

### Requirement 7: Documentation and gate

1. `TECHNICAL.md` SHALL be updated per design §6; README, the strings and the privacy texts SHALL stay unchanged
   (T10).
2. The gate of design §7 SHALL pass, with no new lint baseline or suppression.

## Acceptance criteria

1. `PublicSuffixListTest`, `CallerVerifierTest`, `LicenseDataTest`, `LicensesTest` and `LicenseFilesTest` pass,
   without network access.
2. `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug` passes.
3. The generated `aboutlibraries.json` lists `public-suffix-list` with `MPL-2.0`.
4. `sha256sum app/src/main/res/raw/public_suffix_list.dat` prints the SHA-256 that `TECHNICAL.md` states.
5. Checks 312–317 are in `device-test.md` and `TESTS.md`, with their results.

## Out of scope

- Automated updates of the pinned list (M1).
- The normalized name of a passkey and the parent domain of the icon download: both keep the heuristic of
  `NormalizedName.kt` (passkey-list-polish D3) and do not read the list.
- OkHttp's own copy of the list, which stays out of the APK (okhttp M9).
- `RpIdValidator` and its rules (on-device-passkeys §7), new strings, and the privacy policy.
