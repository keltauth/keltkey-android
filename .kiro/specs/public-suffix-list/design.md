# KeltKey — Design: refuse an rpId that is a public suffix

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [on-device-passkeys design](../on-device-passkeys/design.md) · [network-on-request design](../network-on-request/design.md) · [setup-settings-info-tabs design](../setup-settings-info-tabs/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M6**, its technical decisions **T1–T10**. Decisions of
earlier specs are always qualified with their spec folder name.

## 0. Decision log (authority)

### Maintainer decisions

| # | Decision | Overrules |
|---|---|---|
| M1 | **KeltKey ships a pinned snapshot of the Public Suffix List**, its ICANN and private sections, verbatim, with its date and SHA-256 stated in `TECHNICAL.md`. It is updated by hand, like `privileged_apps.json`, and never downloaded at runtime. Automated updates are a later topic. | **passkey-list-polish D3** and **AC10**, as far as no public-suffix list is shipped in the app; the normalized name keeps its heuristic and does not read the list |
| M2 | **KeltKey matches the list with a small matcher of its own**, the list's formal algorithm, with no new dependency. | — |
| M3 | **A browser follows the WebAuthn/HTML rule:** it may use an rpId that is a public suffix only when the rpId equals the origin's host (`https://github.io` with `github.io`), never as a suffix of a longer host (`https://evil.github.io` with `github.io`). | **on-device-passkeys §9**, as far as the privileged path has no public-suffix check |
| M4 | **A native app may never use an rpId that is a public suffix.** WebAuthn's rule covers web origins only, and an app has no host that could equal the rpId. | **on-device-passkeys §9**, as far as the native-app path accepts any explicit rpId that passed §7 |
| M5 | **The query phase applies the same rule**, so the passkey sheet shows no KeltKey entry for a create request and no passkey for a sign-in request that the selection phase would refuse. | **on-device-passkeys §12.1**, as far as every well-formed rpId gets a create entry and has its passkeys listed |
| M6 | **The Public Suffix List is listed in *Open-source licenses* under MPL-2.0**, with the generic license text, as Material Symbols is listed under Apache-2.0. | — |

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **The pinned copy** is `app/src/main/res/raw/public_suffix_list.dat`, `R.raw.public_suffix_list`: the list of 2026-11-29, 346,114 bytes, SHA-256 `09b3c047888590d40e413a2e8a80beeb7a482c3c3b17be93d70210bcfec5a6c4`, with the MPL header and both section markers. It was taken from the upstream repository's copy, `https://raw.githubusercontent.com/publicsuffix/list/main/public_suffix_list.dat`, because publicsuffix.org answered 403 from the build sandbox; the update procedure downloads from publicsuffix.org. | — | §4.1 |
| T2 | **`PublicSuffixList(read: () -> String)`** in `verification/` parses the text into two hash sets, the rules (wildcards stored as `*.‹rest›`) and the exceptions (without the `!`). A line is read up to its first whitespace; empty lines and `//` comments are skipped. Every label other than `*` is converted with `IDN.toASCII(label, IDN.ALLOW_UNASSIGNED)` and lower-cased with `Locale.ROOT`, so `公司.cn` is `xn--55qx5d.cn`. A rule that cannot be converted, a `*` other than the whole leftmost label, and a `*` in an exception rule are skipped and listed in `skippedRules`; the bundled list has none, and a unit test keeps it so. | — | §4.2 |
| T3 | **Read once, at first use:** the sets are a `by lazy` value, so `read` runs at the first `isPublicSuffix`, once per instance. `AppContainer.publicSuffixes` is one `by lazy` instance that reads `R.raw.public_suffix_list` the way `PrivilegedAllowlist` reads `R.raw.privileged_apps`. | — | §4.2 |
| T4 | **The rule is one function, `isRpIdAllowed(rpId, browserHost, suffixes)`** in `CallerVerifier.kt`: `rpId == browserHost || !suffixes.isPublicSuffix(rpId)`, with `browserHost` null for a native app. `CallerVerifier` and the query phase both call it. `RpIdValidator` is unchanged, because it also validates a browser's rpId that equals the host, which M3 allows. | — | §4.3 |
| T5 | **The browser path is the pure function `checkBrowserOrigin(rawOrigin, rawRpId, suffixes): BrowserOrigin`**, the origin check that was inline in `verifyPrivileged`, with the same exceptions; `verifyPrivileged` logs the same WARN line for an `OriginMismatch` and rethrows. After the rpId is resolved and before the subdomain check, an rpId the rule refuses throws `OriginMismatch` with `Refusal.OriginOutsideSite(host, rpId)`, so the user sees `error_origin_outside_site` (network-on-request M13, T18). | — | §4.3 |
| T6 | **The native path starts with `checkNativeRpId(rawRpId, suffixes)`**: a missing rpId and an rpId the rule refuses throw `InvalidRequest`, shown as `error_invalid_request`. It runs before the signer check, the app-check question and the app-list download. | — | §4.3 |
| T7 | **The query phase** (`KeltKeyCredentialProviderService.rpIdAllowed`) passes the host of an allowlisted browser's origin (`originHost`), or null. A create request whose `rp.id` is present and refused is `CreateOffer.MALFORMED` (no entry; a missing `rp.id` is resolved later as before); a sign-in option whose rpId is refused is skipped. Both log `Service: rpId is a public suffix; no entry`. | — | §4.3 |
| T8 | **The license entry** is `app/aboutlibraries/libraries/public-suffix-list.json` (`public-suffix-list`, "Public Suffix List", `MPL-2.0`, no version) and `app/aboutlibraries/licenses/MPL-2.0.json` (the keys of `Apache-2.0.json`; the full generic text with Exhibits A and B, from SPDX license-list-data, because mozilla.org answered 403 from the build sandbox). `GENERIC_LICENSE_IDS` becomes `setOf("Apache-2.0", "MPL-2.0")`, so the text is shown once, headed "Mozilla Public License 2.0", without a component. MPL-2.0 has no copyright line of its own, so `buildSrc` `LicenseFiles.kt` needs no change. | **setup-settings-info-tabs M27**, as far as every license text after Apache's is headed "‹license name› · ‹component›" and its unit test fails on a license text other than the Apache License 2.0 that is not labelled with exactly one component; **setup-settings-info-tabs T20** and **setup-settings-info-tabs non-functional requirement 4**, as far as every license text other than the Apache License 2.0 belongs to exactly one component; **setup-settings-info-tabs T21**, as far as Apache-2.0 is the only license headed by its name alone | §5 |
| T9 | **The list is a unit-test input:** `app/build.gradle.kts` declares it in `tasks.withType<Test>()` (`publicSuffixList`, relative path sensitivity), so an update re-runs the tests. The tests read it through `bundledPublicSuffixes` (`BundledPublicSuffixes.kt`). | — | §7 |
| T10 | **Documentation:** `TECHNICAL.md` *Security model* (a *Public suffixes* bullet), the new section *Updating the Public Suffix List*, *Testing* ("public-suffix matching") and *Third-party components* (the list, its license, and the MPL-2.0 bullet). README, the strings and the privacy texts are unchanged: no new text and no network access. | — | §6 |

## 1. Overview

KeltKey ships the Public Suffix List as a pinned file and reads it once per process with a matcher of its own. One
rule decides whether a caller may use an rpId that is a public suffix: a browser only when the rpId is its origin's
host, as WebAuthn allows; a native app never. `CallerVerifier` applies the rule in the selection phase, the service in
the query phase. The refusals use the existing error texts, and the license list names the list under MPL-2.0.

**Technology stack (locked):** the app's own (Kotlin, AGP 9.4.1, JVM unit tests with JUnit 4) and `java.net.IDN`. No
new dependency, no new permission, no schema change, no new string.

## 2. Files

| File | Change |
|---|---|
| `app/src/main/res/raw/public_suffix_list.dat` (new) | the pinned copy (T1) |
| `verification/PublicSuffixList.kt` (new) | the matcher (T2, T3) |
| `verification/CallerVerifier.kt` | `isRpIdAllowed`, `checkBrowserOrigin`, `checkNativeRpId`; constructor parameter `publicSuffixes` (T4–T6) |
| `provider/KeltKeyCredentialProviderService.kt` | the rule in both queries (T7) |
| `AppContainer.kt` | `publicSuffixes`, passed to `CallerVerifier` (T3) |
| `ui/onboarding/Licenses.kt` | `GENERIC_LICENSE_IDS` (T8) |
| `app/aboutlibraries/libraries/public-suffix-list.json`, `app/aboutlibraries/licenses/MPL-2.0.json` (new) | the license entry (T8) |
| `app/build.gradle.kts` | the list as a test input (T9) |
| tests under `app/src/test/java/app/keltkey/` | §7 |
| `TECHNICAL.md` | §6 |

Source paths without a prefix are under `app/src/main/java/app/keltkey/`.

## 3. The rule (M3–M5, T4)

| Caller | Host | rpId | Result |
|---|---|---|---|
| browser | `github.io` | `github.io` or none | allowed: the rpId is the host |
| browser | `evil.github.io` | `github.io` | refused: `OriginMismatch`, `OriginOutsideSite(evil.github.io, github.io)` |
| browser | `evil.github.io` | `evil.github.io` | allowed: not a public suffix |
| browser | `login.example.com` | `example.com` | allowed |
| browser | `a.www.ck` | `www.ck` | allowed: the exception `!www.ck` beats the wildcard `*.ck` |
| browser | `a.c.kobe.jp` | `c.kobe.jp` | refused: covered by the wildcard `*.kobe.jp` |
| native app | — | `github.io`, `co.uk`, `test.ck` | refused: `InvalidRequest` |
| native app | — | `example.com`, `evil.github.io` | allowed; the app check follows as before |

A browser request without an rpId uses its host, which the rule always allows. A passkey stored earlier for an rpId
that is a public suffix stays in KeltKey's list; it is offered and used only where the rule allows it.

## 4. Code

### 4.1 The pinned copy (M1, T1)

The file is the list as published, unchanged, so the pinned file is exactly what is matched. On 2026-11-29 it held
10,512 rules, 321 wildcard rules (all with `*` as the leftmost label) and 8 exception rules (`!www.ck` and seven
`!city.‹city›.jp`). Its rules hold 493 labels that are not ASCII; all of them convert with `IDN.ALLOW_UNASSIGNED`,
and `PublicSuffixListTest` requires that no rule of the bundled list is skipped.

### 4.2 `PublicSuffixList` (M2, T2, T3)

```kotlin
class PublicSuffixList(private val read: () -> String) {
    internal val skippedRules: List<String>
    fun isPublicSuffix(domain: String): Boolean
}
```

`isPublicSuffix(domain)` takes a lower-case ASCII DNS name, as `RpIdValidator` returns it, and lower-cases it again
with `Locale.ROOT`:

1. If the name or any suffix of it at a label boundary is an exception, it is not a public suffix: an exception
   always prevails, and the public suffix is then shorter than the name.
2. A single label is a public suffix (the implicit rule `*`).
3. Otherwise it is a public suffix if it is a rule, or if `*.‹parent›` is a rule.

That is at most one set lookup per label plus two. The KDoc names the source, both sections, the pinned file with a
pointer to `TECHNICAL.md`, and the formal algorithm
(<https://github.com/publicsuffix/list/wiki/Format#formal-algorithm>).

The alternatives were not used:

- **OkHttp's list** is in OkHttp's own format inside its artifact, so its date and SHA-256 cannot be pinned and
  documented like `privileged_apps.json`, and it changes only with an OkHttp update. KeltKey leaves it out of the APK
  and uses no OkHttp feature that reads it (okhttp M9).
- **Guava's `InternetDomainName`** adds about 3 MB of Guava and compiles the list into Guava's classes, with the same
  pinning problem.

### 4.3 Where the rule applies (M3–M5, T4–T7)

- **Browser:** `checkBrowserOrigin` parses the origin (`OriginMismatch` without a refusal if it is unparsable or not
  `https`), normalises it (`https://‹host›`, plus `:‹port›` only for a port other than 443), resolves a missing rpId
  to `RpIdValidator.validate(host)`, then applies the rule (T5), then the existing subdomain check
  (`OriginOutsideSite`). It returns `BrowserOrigin(origin, rpId)`.
- **Native app:** `checkNativeRpId` (T6), then the signer check, the app-check question and the app list as before
  (network-on-request T6).
- **Query phase:** `onBeginCreateCredentialRequest` treats a present `rp.id` the rule refuses like a malformed
  request; `entriesFor` skips an option whose resolved rpId the rule refuses (T7). The query phase still verifies no
  caller; the selection phase decides again through `CallerVerifier`.

## 5. Licenses (M6, T8)

The Info page's *KeltKey* tab, *Open-source licenses*, shows "Mozilla Public License 2.0" once among the generic
texts, sorted after the Apache License 2.0, and under *Included components* the line "Public Suffix List · Mozilla
Public License 2.0". The name and the text are license data, shown in English in every locale. The list is shipped
unchanged, so the file is its own source form.

## 6. Documentation (T10)

- `TECHNICAL.md` *Security model*: the bullet *Public suffixes*: the pinned list and its sections, the browser rule
  with `https://github.io` and `https://evil.github.io`, the error a website and an app get, and that the passkey sheet
  offers no entry for such a request.
- `TECHNICAL.md` *Updating the Public Suffix List*, after *Updating the privileged-browser list*: the file, its date
  and SHA-256, the `curl` command for `https://publicsuffix.org/list/public_suffix_list.dat`, then
  `./gradlew testDevDebugUnitTest` (which fails if a rule cannot be read), the new date and SHA-256, and the commit.
- `TECHNICAL.md` *Testing*: "public-suffix matching" in the list of unit tests.
- `TECHNICAL.md` *Third-party components*: the list's paragraph (MPL-2.0, shipped unchanged) and the bullet that the
  MPL-2.0 text, like Apache's, names no product's copyright holder and is shown once.

## 7. Testing (T9)

| Class | What it covers |
|---|---|
| `verification/PublicSuffixListTest` | both section markers in the bundled list; public suffixes (`com`, `COM`, `co.uk`, `github.io`, `GitHub.IO`, `blogspot.com`, `test.ck`, `c.kobe.jp`, `xn--55qx5d.cn`, the single label `example`); registrable names (`example.com`, `evil.github.io`, `foo.blogspot.com`, `www.ck`, `city.kobe.jp`, `b.c.kobe.jp`, `xn--85x722f.xn--55qx5d.cn`, `example.example`); the ASCII cases of the PSL's `tests/test_psl.txt`; no skipped rule in the bundled list; on synthetic lists, an exception beating a wildcard, comments and text after whitespace ignored, unsupported wildcards skipped, a Unicode rule matching its A-label form; the list read once and not on construction |
| `verification/CallerVerifierTest` | the rows of §3 for `checkBrowserOrigin` and `checkNativeRpId`, also with `co.uk` and `blogspot.com`; `isRpIdAllowed` as the query phase calls it; the unchanged origin rules: a host outside the rpId, `badexample.com`, `http`, an unparsable origin, port 443 dropped and 8443 kept |
| `ui/onboarding/LicenseDataTest` | the Public Suffix List entry with `MPL-2.0`, and the MPL-2.0 text with "Mozilla Public License Version 2.0" and "Exhibit B" |
| `ui/onboarding/LicensesTest` | MPL-2.0 shown as one text without a component, after Apache |
| `buildlogic/LicenseFilesTest` | MPL-2.0 has no copyright line of its own |

The gate: `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug`, with no new lint baseline or
suppression.

## 8. Device checks

The emulator cannot create passkeys or TOTP keys, so checks 312–316 of [device-test.md](device-test.md) run on the
maintainer's phone with the dev build with logging. Check 317 compares the pinned copy with publicsuffix.org's on a
computer.
