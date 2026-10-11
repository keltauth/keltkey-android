# Requirements: KeltKey Goal 1a — polish from the first device test

Related: [design](design.md) · [device-test checklist](device-test.md) · [roadmap](../../../ROADMAP.md) item 1a · [Goal 1 device test](../on-device-passkeys/device-test.md) · [Goal 1 requirements](../on-device-passkeys/requirements.md) ("G1-R*n*")

## Introduction

The first real-device test of Goal 1 (Pixel 7, Chrome, webauthn.io) found three rough edges:

- webauthn.io shows "unknown discoverability", because KeltKey returns no `credProps` extension output;
- the sign counter cannot be seen in the app;
- the system passkey selector shows the generic passkey icon on KeltKey entries.

Goal 1a fixes these three before Goal 2 (`android-key` attestation). It changes no security behaviour: no key, flag, attestation or caller-verification logic changes.

Criteria marked *[design]* are technical choices made in [design.md](design.md), not maintainer decisions.

## Glossary

- **`credProps`:** the WebAuthn "Credential Properties" client extension. An RP asks for it with `extensions: {"credProps": true}` in the creation options. The answer `clientExtensionResults.credProps.rk` tells the RP whether the new credential is discoverable.
- **Sign counter:** the 32-bit `signCount` in authenticator data. KeltKey stores it per credential (`sign_count` column) and raises it by one for every assertion (G1-R6.4).
- **Passkey selector:** the Android Credential Manager system sheet in which the user picks a passkey (sign-in) or a provider (registration).

Other terms as in the [Goal 1 glossary](../on-device-passkeys/requirements.md#glossary).

## Requirements

### Requirement 1: `credProps` in registration responses

**User Story:** As a user, I want relying parties to learn that my KeltKey passkey is discoverable, so that they can offer username-less sign-in with it and do not treat it as a second-factor-only key.

1. WHEN a registration succeeds and the creation options contain `extensions.credProps` with the JSON value `true`, THE KeltKey app SHALL return `"credProps": {"rk": true}` in the response's `clientExtensionResults`.
2. WHEN `extensions.credProps` is absent or anything other than JSON `true`, THE KeltKey app SHALL return an empty `clientExtensionResults` object, as today. *[design]*
3. THE KeltKey app SHALL report `rk: true` whatever `authenticatorSelection.residentKey` or `requireResidentKey` say, because every KeltKey credential is stored as discoverable (G1-R4.4).
4. IF `extensions` is present but is not a JSON object, THEN THE KeltKey app SHALL treat the request as having no extensions and SHALL NOT fail the registration. *[design]*
5. THE KeltKey app SHALL NOT add any extension output to assertion responses and SHALL NOT change authenticator data (no ED flag, no authenticator extension outputs).

### Requirement 2: Sign counter in the passkey list

**User Story:** As a user, I want to see each passkey's sign counter in KeltKey, so that I can check how often a passkey has been used without a site that shows the authenticator data.

1. THE KeltKey app SHALL show, on every card in the credential list, the credential's stored sign counter as a decimal number, labelled "Sign counter". The number SHALL use ASCII digits without grouping separators in every locale, so that it matches the `signatureCounter` shown by RP debug pages. *[design]*
2. THE KeltKey app SHALL show the counter on broken rows (Keystore key missing) as well.
3. WHEN a sign-in raises the counter, THE KeltKey app SHALL show the new value the next time the list is visible, without an app restart.
4. THE KeltKey app SHALL read the existing `sign_count` column and SHALL NOT change the Room schema or the database version. *[design: no migration is needed, see design §3]*

### Requirement 3: KeltKey icon in the passkey selector

**User Story:** As a user, I want KeltKey entries in the system sheet to show the KeltKey logo, so that I can tell them apart from passkeys of my password manager.

1. WHEN the KeltKey app returns sign-in entries, THE KeltKey app SHALL set the KeltKey app icon on every `PublicKeyCredentialEntry`.
2. WHEN the KeltKey app returns a create entry, THE KeltKey app SHALL set the same icon on the `CreateEntry`.
3. THE icon SHALL come from the app's own launcher icon resource, so that the debug build ("KeltKey Dev") and the release build both work and no new artwork is needed. *[design]*

### Requirement 4: Tests, documentation and versioning

**User Story:** As the maintainer, I want the new behaviour checked automatically where possible and listed for my next device test, so that I know what to verify on the phone.

1. THE project SHALL have JVM unit tests for the `credProps` request parsing and the `clientExtensionResults` output (R1.1–R1.5). *[design: this extends G1-R15.2, which limited unit tests to the codec]*
2. `./gradlew assembleDebug testDebugUnitTest lintDebug` SHALL succeed.
3. THE README SHALL list the three new on-device checks under *Maintainer-verified checks*, marked as not run yet.
4. THE change SHALL NOT bump `versionCode`. *[design: version bumps are separate `chore` PRs in this repo, see design §6]*

## Acceptance criteria

1. With `extensions: {"credProps": true}` in the creation options, the registration JSON contains `clientExtensionResults: {"credProps": {"rk": true}}` (unit test).
2. Without `extensions`, with `extensions: {}`, with `extensions: {"credProps": false}`, with `extensions: {"credProps": "true"}` and with `extensions: "x"`, parsing succeeds and the registration JSON contains `clientExtensionResults: {}` (unit test).
3. The assertion JSON always contains `clientExtensionResults: {}` (unit test).
4. On a phone, webauthn.io in Chrome reports the new KeltKey passkey as discoverable instead of "unknown discoverability" (maintainer check).
5. Every card in the credential list shows "Sign counter: N". After one more sign-in, the value is one higher when the user returns to the app (maintainer check).
6. `app/schemas/net.keltsch.keltkey.data.KeltKeyDatabase/` still contains only `1.json`, unchanged, and `KeltKeyDatabase` still has `version = 1`.
7. On a phone, KeltKey entries in the sign-in sheet and the KeltKey create entry show the KeltKey logo, not the generic passkey icon (maintainer check).
8. `./gradlew assembleDebug testDebugUnitTest lintDebug` succeeds; `versionCode` in `app/build.gradle.kts` is still 2.
9. README *Maintainer-verified checks* lists checks for criteria 4, 5 and 7 as ⬜.

## Out of scope

- The "Provider name: (Unavailable)" finding on webauthn.io: it needs the AAGUID in the community AAGUID list (an external submission), not a code change.
- Other WebAuthn extensions (`prf`, `largeBlob`, `minPinLength`, …) and authenticator extension outputs.
- Any change to how the counter is stored or incremented, and a counter in the system sheet.
- New icon artwork, or per-RP icons.
- A versionCode bump, Goal 2.
