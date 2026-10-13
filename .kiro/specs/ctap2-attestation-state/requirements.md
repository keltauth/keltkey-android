# Requirements: KeltKey Goal 3a — attestation for a computer, and attestation state per passkey

Related: [design](design.md) · [roadmap](../../../ROADMAP.md) item 3a · [Goal 2 device test](../android-key-attestation/device-test.md) (*Findings*) · [Goal 2 requirements](../android-key-attestation/requirements.md) ("G2-R*n*") · [Goal 2 design](../android-key-attestation/design.md) ("G2 §*n*") · [research report](../../../docs/research/android-credential-provider.md) Q6, Q11

## Introduction

The Goal 2 device test (Pixel 7) found that a QR-code registration from a computer gets `none` even when the site asks for `direct`. Logcat showed `requested=NONE`. This is a protocol limit: CTAP2 `authenticatorMakeCredential` has no attestation-preference field, so the broker that relays the request (Google Play services on Android) has no preference to pass on. Whether it then omits the `attestation` member or synthesises `"none"` is **unknown** — the Goal 2 log line could not tell the two apart — and settling that is what R5.4 exists for. CTAP2 expects the authenticator to always attest. WebAuthn requires that the computer's browser then replaces the statement with `none` when the site did not ask for attestation.

Goal 3a makes four changes:

1. KeltKey answers `android-key` when the RP's attestation preference is genuinely unreadable *and* the caller is itself a WebAuthn client — which is the QR-code (hybrid) case.
2. Each passkey stores an attestation tag, and KeltKey's passkey list shows it.
3. A setting on the info page, **"Send attestation when a site asks for it"** (default on), turns attestation off everywhere. This revises Goal 2's "no user setting" decision (G2-R1.4, G2 §4.2).
4. The transparent KeltKey logo appears on the info page and in the passkey list's top bar.

The `android-key` statement itself, the key generation order, the chain check, the fallback, the AAGUID and sign-in are unchanged from Goal 2 (G2-R2, G2-R4–R6).

**KeltKey does not try to detect the transport.** The provider API exposes no hybrid/QR signal, and the earlier hypothesis that the system broker reliably appears as the calling package was withdrawn and never verified. What KeltKey needs to know is not *how* the request arrived but *who applies the RP's `attestation` preference*: a caller that built its own `clientDataJSON` is the WebAuthn client and does that itself; an app caller does not, because it forwards KeltKey's response to the site verbatim. That property is observable (R1).

**Sources.** These requirements implement the task brief **as amended by** [design §0](design.md#0-decision-log-authority) (*Decision log (authority)*), which records decisions 1–6 with the maintainer's verbatim words. Where the brief and §0 conflict, §0 wins. In particular:
- Decision 5 revokes the brief's Room AutoMigration 1→2 and its "newly exported schema JSON". The database stays at version 1, and the old app is uninstalled first.
- Decision 6 sets the tag display strings.

Criteria marked *[design]* are technical choices made in [design.md](design.md). Criteria marked *[decide in design]* are open decision points that the design MUST settle explicitly, with reasoning.

## Glossary

- **Hybrid / caBLE:** the CTAP 2.2 transport behind "use a phone" on a computer: QR code, Bluetooth proximity check, and an encrypted tunnel. On Android, Google Play services runs it and passes the request to a Credential Manager provider (research Q11). The **broker** is whichever system component relays such a request to KeltKey.
- **WebAuthn-client caller:** a caller that built `clientDataJSON` itself and supplied only its SHA-256 hash (`CreatePublicKeyCredentialRequest.clientDataHash`), which KeltKey then signs instead of building its own. Such a caller *is* the WebAuthn client, so it — not KeltKey — applies the RP's `attestation` preference to the response. A local privileged browser and the remote browser behind a QR-code registration are both of this kind.
- **App caller:** a caller without a usable `clientDataHash`. KeltKey builds `clientDataJSON` itself and the app forwards KeltKey's response to the RP verbatim, so an attestation the site did not ask for *would* reach the site.
- **Unreadable preference:** the `attestation` member is **absent** from `requestJson`, so the RP's intent cannot be read. This is distinct from the member being **present** with the value `"none"`, which is a readable preference.
- **Attestation tag:** a per-passkey value in KeltKey's database. It records what KeltKey returned at registration and has three states (decisions 4 and 6). Each state has a display string, which is shown in the list, and a stored value. Stored values are stable and contain no punctuation or spaces. Display strings are never stored.
  - *android-key* (stored `ANDROID_KEY`): an `android-key` statement was returned, and KeltKey has reason to believe it reaches the RP (app caller).
  - *none* (stored `NONE`): `none` was returned, because it was not requested, because of a fallback, or because the setting of R3 is off.
  - *android-key (handed to the browser)* (stored `ANDROID_KEY_VIA_CLIENT`): an `android-key` statement was created and handed to a WebAuthn client. That client is either the remote browser over hybrid or a local privileged browser. Delivery to the site is unknown. This state deliberately covers both cases, which is why it is phrased around "the browser" rather than CTAP2.
- **Info page:** the "Setup & warnings" screen (`OnboardingScreen`), opened from the list's info icon. Its heading is the app label, which reads "KeltKey Dev" in debug builds (`app/src/debug/res/values/strings.xml`).
- **Transparent logo:** the KeltKey logo without the launcher icon's background (`design/logo-transparent.svg`; on Android the `ic_launcher_foreground` artwork).

Other terms as in the [Goal 2 glossary](../android-key-attestation/requirements.md#glossary).

## Requirements

### Requirement 1: Attestation where the RP's preference is unreadable

**User Story:** As a user who registers a passkey on a computer by scanning a QR code, I want sites that ask for attestation to get the same hardware proof as on the phone, so that the passkey works at sites that require it.

1. *[decide in design]* THE design SHALL define how KeltKey decides whether the caller applies the RP's `attestation` preference itself. It SHALL state plainly what the provider API exposes (`ProviderCreateCredentialRequest`, `CallingAppInfo`, `CreatePublicKeyCredentialRequest`) and which facts were **unverified at design time**. (The device test has since settled all of them; the design records the outcomes.)
2. THE signal SHALL be the presence of a caller-supplied `clientDataHash` **alone**. "Caller-supplied" means the hash that KeltKey actually signs. On the non-privileged (native) path, `CallerVerifier` ignores a supplied hash, so the flag is `false` there (design §3).

   `CallingAppInfo.getOrigin(...)` SHALL NOT be part of the decision. It returns null or throws `IllegalStateException` for a caller that is not on the privileged allowlist. It throws `IllegalArgumentException` on a malformed allowlist. Requiring it would tie the attestation decision to origin handling. Today `CallerVerifier` rejects such callers before any decision. If verification is ever relaxed for a relay that is not allowlisted, the conjunction would silently answer `none` there.

   The origin SHALL be a logged diagnostic field only (R5.4).
3. WHEN the caller is a WebAuthn-client caller AND the `attestation` member is **absent** from `requestJson` AND the setting of R3 is on, THE KeltKey app SHALL attempt `android-key`, using Goal 2's key generation, chain check and fallback unchanged (G2-R2, G2-R5, G2-R6).
4. WHEN the `attestation` member is **present**, THE KeltKey app SHALL decide exactly as in Goal 2 (G2-R1.1), for both kinds of caller: `indirect`, `direct`, `enterprise` → `android-key`; anything else, including `"none"`, an unknown value and an explicit JSON `null` → `none`. A key with the value `null` counts as present, not absent.
5. WHEN the caller is an app caller, THE KeltKey app SHALL honour the RP's preference whether or not the member is present; an absent member means `none` (WebAuthn's default).
6. THE attestation format SHALL stay `android-key`, as in Goal 2. No other format (for example `packed`) SHALL be introduced.
7. THE diagnostic origin probe of R5.4 SHALL NOT influence any decision and SHALL NOT be able to fail a registration, including when `getOrigin(...)` throws.
8. *[decide in design]* THE design SHALL record explicitly whether attesting an unreadable preference is an acceptable privacy trade-off. It SHALL consider that the RKP attestation key links this phone's attested passkeys until it rotates (G2 §9.2, Goal 2 device check 16), who sees the statement, and how the R3 setting mitigates it.
9. THE design SHALL state plainly that the rule of R1.3 rests on an empirical question — whether the hybrid path really omits the `attestation` member — and SHALL define the contingency: if the broker normalizes the member to a literal `"none"`, so that hybrid cannot be told from a site that genuinely asked for `none`, the fallback is to attest whenever a `clientDataHash` is present, accepting the wider exposure. That fallback SHALL be **rescheduled as follow-up work, not implemented in 3a**, and the decision outcome SHALL be recorded in the device-test checklist either way.

   **Resolved by the device test.** The member **is** omitted (`attestation=absent`, device check 24), so the narrow rule of R1.3 stands. The contingency above — option A — was **not triggered** and is kept only as the record of the decision.
10. THE statement SHALL obey the Goal 2 privacy rules: no device-ID attestation, no certificate logging, no certificate storage (G2-R3.1–R3.3).

### Requirement 2: Attestation tag per passkey

**User Story:** As a user and as the maintainer, I want to see for each passkey whether attestation was sent, so that I know what sites learned and can check the behaviour during device tests.

1. THE KeltKey app SHALL store an attestation tag with each new passkey, in a new column of the credentials table, with exactly the three states of the glossary.
2. THE stored tag SHALL be derived from the attestation statement actually returned in the registration response, not from what was attempted. A fallback to `none` (G2-R5) SHALL be tagged *none*.
3. THE tag SHALL distinguish delivery KeltKey can vouch for from delivery it cannot:
   - An `android-key` statement handed to a WebAuthn-client caller SHALL be tagged *android-key (handed to the browser)*, whether the site asked for it or not.
   - An `android-key` statement handed to an app caller SHALL be tagged *android-key*.
4. *[decision 5]* THERE SHALL be no database migration.
   - `KeltKeyDatabase` SHALL stay at `version = 1` with `exportSchema = true`. The column SHALL be part of the version-1 schema, as `TEXT NOT NULL` with no SQL default.
   - THE build SHALL regenerate `app/schemas/net.keltsch.keltkey.data.KeltKeyDatabase/1.json` in place. No `2.json` SHALL exist.
   - No `AutoMigration`, `Migration` or `fallbackToDestructiveMigration()` SHALL be added.
   - The old app SHALL be uninstalled before the 3a build is installed. Installing over it crashes at first DB access with Room's identity-hash `IllegalStateException`, which a destructive fallback would not prevent.
5. THERE SHALL be no backfill. The old app and its passkeys are removed, so no pre-3a row exists. Every row SHALL carry one of the three states, with no fourth "unknown" state. Every row SHALL carry the tag computed at registration.
6. THE passkey list SHALL show the tag on every card, including broken rows (Keystore key missing).
7. THE tag is local metadata. THE KeltKey app SHALL NOT send it anywhere, and SHALL still not store the certificate chain (G2-R3.3).
8. *[decision 6]* THE stored tag values SHALL be the stable identifiers `ANDROID_KEY`, `NONE` and `ANDROID_KEY_VIA_CLIENT`, with no punctuation and no spaces. THE list SHALL display them as `android-key`, `none` and `android-key (handed to the browser)`, respectively. Display strings SHALL NOT be stored.

### Requirement 3: Setting "Send attestation when a site asks for it"

**User Story:** As a user, I want to turn attestation off, so that sites cannot link this phone's passkeys through the attestation key.

1. THE info page SHALL show a switch labelled exactly **"Send attestation when a site asks for it"**. Its default SHALL be **on**.
2. *[decide in design]* THE design SHALL choose how the setting is persisted, consistent with the existing code (SharedPreferences, or DataStore if already used, and the `AppContainer` wiring). The setting SHALL be readable by the registration path (`CreatePasskeyActivity` → `Authenticator`) and by the UI.
3. WHEN the setting is off, THE KeltKey app SHALL answer `none` for every caller and every preference, SHALL NOT set an attestation challenge on the new key, and SHALL tag the new passkey *none*.
4. A change SHALL take effect for the next registration without an app restart.
5. THE setting SHALL NOT be backed up or transferred (consistent with `allowBackup="false"` and `data_extraction_rules.xml`). After a reinstall it is on again.
6. THE info page SHALL explain next to the switch what attestation proves, that it lets sites link this phone's passkeys, and what KeltKey does when a browser's request carries no attestation preference (the expected QR-code case). User-visible text SHALL describe what KeltKey does. What the broker and the remote browser do is now **verified** — the relaying service forwards the statement to the computer's browser (device check 24), and a remote browser replaces it with `none` for a site that asked for `none` (device check 25) — so those facts MAY be stated as facts. Anything still unobserved SHALL NOT be. In particular, the text SHALL NOT claim that the site receives the statement, because KeltKey cannot see, per registration, what the site asked for.
7. THE setting SHALL NOT affect sign-in or existing passkeys. Turning it off does not retract attestation that was already sent.

### Requirement 4: KeltKey logo in the app

**User Story:** As a user, I want to see the KeltKey logo in the app, so that I recognize it.

1. THE info page SHALL show the transparent KeltKey logo above the app-name heading, larger than the logo in the list.
2. THE passkey list SHALL show the transparent logo left of the app-name heading in its top bar.
3. *[design]* THE logo SHALL come from the existing generated artwork (`design/gen_logo.py`), with no new artwork, and SHALL work in debug and release builds.
4. THE logo is decorative next to the app name. It SHALL NOT be announced separately by screen readers.

### Requirement 5: Diagnostic logging, tests, documentation and versioning

**User Story:** As the maintainer, I want every registration to log the facts the decision rests on, so that one device test settles the unverified questions, and I want the decision logic covered by automated tests.

1. THE project SHALL have JVM unit tests for the attempt decision over every combination of preference literal, member presence, caller kind and setting (R1.3–R1.5, R3.3), for the tag derivation (R2.2, R2.3), for the presence parsing (R1.4) and for the diagnostic log text (R5.4). *[design: the logic is placed in pure Kotlin so that it can be unit-tested]*
2. The existing unit tests SHALL still pass unchanged.
3. `./gradlew assembleDebug testDebugUnitTest lintDebug` SHALL succeed. The regenerated `1.json` SHALL be committed, and a rebuild SHALL reproduce it unchanged.
4. EVERY passkey registration SHALL log, at INFO level and following the existing logging approach of the provider classes, all of:
   - the raw rpId from the request, so that the line can be paired with the outcome line;
   - `callingAppInfo.packageName`;
   - whether `getOrigin(...)` returned non-null and its value, or that it threw and with which exception class;
   - whether a caller-supplied `clientDataHash` was present;
   - whether the `attestation` key is **present or absent** in `requestJson`, and if present its literal value;
   - the resolved decision path and the resulting attestation tag.

   Absent and present-with-value-`"none"` SHALL be distinguishable in the log. A missing key SHALL NOT be collapsed into a default before logging, and a present key SHALL NOT be logged as absent. That includes a key with an explicit JSON `null`, which is logged as `present(null)`. The decision path SHALL be logged as soon as it is decided, so that a registration that ends afterwards still shows it. No log line SHALL contain certificate contents (G2-R3.2).
5. THE spec folder SHALL get a `device-test.md` checklist in the style of the [Goal 2 one](../android-key-attestation/device-test.md), covering at least a local native-app registration, a local browser registration and a QR/hybrid registration from a computer, each with the expected log output and a **defined outcome for passing and for every way the expectation can fail** (R1.9). It SHALL start with the prerequisite that the earlier KeltKey build is **uninstalled** before the 3a build is side-loaded. It SHALL name the symptom of skipping that step: the identity-hash crash at first DB access (R2.4).
6. THE README SHALL describe:
   - the new attestation behaviour, under the wording rule of R3.6;
   - the setting;
   - the tag in the list;
   - the updated privacy note;
   - an upgrade note: uninstall builds older than 3a first, and delete their passkeys at the sites (R2.4). It SHALL list the new on-device checks under *Maintainer-verified checks*, marked as not run yet. (Superseded, as in R5.18: the device test ran against the branch build before merge, so the checks ship as ✅ with their results and their remaining caveats.)
7. THE ROADMAP item 3a SHALL be marked implemented by this change, noting the state of the Pixel 7 device test. (Written expecting the test to follow in a later PR, as in earlier goals. It ran before merge instead, so the ROADMAP records the device test as complete.)
8. THE change SHALL NOT bump `versionCode` (separate `chore` PR, as in Goals 1a and 2).

## Acceptance criteria

1. With the setting on, a WebAuthn-client caller and the `attestation` member **absent**, the attempt decision is true (unit test).
2. With the setting on and a WebAuthn-client caller, the decision is false for a present `"none"`, for a present unknown value and for a present JSON `null`, and true for `"indirect"`, `"direct"` and `"enterprise"` (unit test).
3. With the setting on and an app caller, the decision is false for an absent member, for `"none"` and for an unknown value, and true for `"indirect"`, `"direct"` and `"enterprise"` (unit test). This is Goal 2's behaviour.
4. With the setting off, the decision is false for every combination of member presence, literal value and caller kind (unit test).
5. `CreationOptions.parse` reports the member as absent only for a request without the key. It reports it as present with its literal value for `"none"`, `"direct"`, an unknown string, a non-string value and an explicit JSON `null` (literal `null`, honoured as `none`); the parsed `AttestationPreference` is unchanged from Goal 2 in every case (unit test).
6. The tag is:
   - `ANDROID_KEY_VIA_CLIENT` for `android-key` + a WebAuthn-client caller;
   - `ANDROID_KEY` for `android-key` + an app caller;
   - `NONE` whenever the returned statement is `none`, including the Goal 2 fallback.

   The enum names are exactly `ANDROID_KEY`, `NONE` and `ANDROID_KEY_VIA_CLIENT`, and each matches `[A-Z_]+` (unit test).
7. The diagnostic log text contains the raw rpId (or `-`), the caller package, the origin probe result (value, `null`, or the exception class), the `clientDataHash` state and the `attestation` state. The texts for *absent*, for present-`"none"` and for present-`null` all differ, and so do those for the string `"42"` and the number `42` (unit test). A registration logs its decision path as soon as it is decided, before key generation (design review).
8. No function of the attestation policy takes an origin parameter, and the registration still succeeds when the origin probe throws (unit test with a throwing probe; design review for the signature).
9. The database schema meets all of the following:
   - `KeltKeyDatabase` still has `version = 1` and `exportSchema = true`.
   - There is no `AutoMigration`, no `Migration` and no `fallbackToDestructiveMigration`.
   - `app/schemas/net.keltsch.keltkey.data.KeltKeyDatabase/1.json` is **modified** and is the only schema file. It contains the new column (`` `attestation` TEXT NOT NULL ``, no `defaultValue`) and has a new identity hash.
   - **No `2.json` exists** (build check).
10. After the earlier build is uninstalled, a fresh install of the 3a build opens an empty list without a crash. A new registration appears with a valid tag and signs in (device check 20).
11. On a Pixel 7, using Chrome on the phone with webauthn.io and attestation **direct**:
    - `fmt` is `android-key`;
    - the list shows "Attestation tag: android-key (handed to the browser)";
    - logcat shows `clientDataHash=supplied`, `attestation=present("direct")`, `role=WEBAUTHN_CLIENT` and `tag=ANDROID_KEY_VIA_CLIENT`.

    Every other observation has a defined outcome (device check 21).
12. The same with attestation **none**: the site receives `fmt` `none`. Logcat shows whether Chrome sent the member; if it sent `present("none")`, KeltKey answered `none` and tagged *none*; if it omitted the member, the defined outcome of device check 22 applies (device check 22).
13. A native-app registration (an app linked by Digital Asset Links, as in README check 9) logs `clientDataHash=absent` and follows the RP's preference (device check 23).
14. A QR-code registration from a computer on webauthn.io with attestation **direct** logs `clientDataHash=supplied` and `attestation=absent`, returns `fmt` `android-key` to the computer where webauthn.io verifies it, and the list shows "Attestation tag: android-key (handed to the browser)". Every other observed combination has a defined outcome in device check 24, including the contingency of R1.9 (device check 24).
15. The same with attestation **none**: KeltKey still attests (logcat), but the site receives `fmt` `none` (device check 25).
16. With the setting off, a phone **direct** and a QR-code **direct** registration both give `none` and tag *none*, with no fallback WARN. The setting survives a force-stop (device check 26).
17. The info page shows the logo above the "KeltKey Dev" heading, larger than in the list; the list shows it left of the "KeltKey Dev" heading (device check 27, light and dark theme).
18. `./gradlew assembleDebug testDebugUnitTest lintDebug` succeeds; `versionCode` is unchanged; the README lists the new maintainer checks. Earlier goals shipped them as ⬜ and recorded the results in a follow-up PR. Goal 3a deviates deliberately: the device test ran against the branch build before merge, so the checks ship as ✅ with their results and with the sub-items that were not exercised named explicitly.

## Assumptions

- A caller that supplies `clientDataHash` is the WebAuthn client. This is near-definitional: the hash exists only because the caller built its own `clientDataJSON`, and KeltKey signs that hash instead of its own client data. **Verified in code** for the KeltKey side (`CallerVerifier` uses the caller's hash when it is present on the privileged path and ignores it otherwise). Which callers supply it in practice was the open part, and device checks 21–24 have now all run: local Chrome supplies it, the `com.google.android.gms` relay that forwards a QR-code request supplies it too, and the PayPal native app does not. For registration over hybrid it is **inferred from the sign-in path only**: the hybrid QR-code sign-in of README check 15 verified an assertion signature over the caller-supplied hash. The Goal 2 QR-code registration proves nothing here, because it returned `none`, which carries no signature (design §3).
- The hybrid path omits the `attestation` member, rather than normalizing it to `"none"`. The Goal 2 device test logged `requested=NONE`, which cannot tell the two apart, because `CreationOptions` collapsed absent and `"none"` into the same value. **CONFIRMED** by device check 24: the hybrid path logs `attestation=absent`, so the narrow rule is implementable and the R1.9 contingency (the wider option A) is not needed.
- The broker forwards KeltKey's `android-key` attestation object across the caBLE tunnel to the computer rather than stripping it or replacing it with `none`. This was an **ASSUMPTION** when the design was written: nothing in the provider API or the documentation says what the broker does with `registrationResponseJson` on the hybrid path, so it could not be checked without hardware. It is now **CONFIRMED** by device check 24 on a Pixel 7 at demo.yubico.com: the relying party received `attestationFmt` `android-key` with a decodable StrongBox certificate chain and KeltKey's own AAGUID.
- The remote browser on the computer follows WebAuthn and replaces an `android-key` statement with `none` when the site asked for `none` (WebAuthn L3 §5.1.3). **CONFIRMED** for hybrid by device check 25 at demo.yubico.com: the site asked for `none`, KeltKey's log shows `attestation=android-key`, and the relying party received `attestationFmt` `none` with no statement, KeltKey's AAGUID preserved. This is the privacy backstop of the R1.3 rule.
- A local privileged browser, being the WebAuthn client, would apply the same replacement. Under option B this is **never relied upon**: KeltKey honours a readable preference, so it never hands a local browser an attestation the site did not ask for. Device check 22 passed without exercising it — local Chrome sent `present("none")`, so KeltKey answered `none` itself.
- Which package relays a QR-code request is **not** load-bearing for any decision in 3a. It is logged as a diagnostic so that the retracted "the broker is `com.google.android.gms`" hypothesis can finally be observed instead of assumed.
- KeltKey is not in production use. Its only installation, the maintainer's, can be uninstalled before the 3a build is installed, so redefining schema version 1 in place loses nothing that needs to be kept (decision 5, design §8.3).

## Out of scope

- Detecting the transport (hybrid/QR) as such. The platform exposes no signal, and 3a deliberately does not try to infer one from the caller package.
- Attesting on every request from a WebAuthn-client caller regardless of the RP's preference (the wider "option A" rule). It stays the defined contingency of R1.9 and is follow-up work only if the device test shows the narrow rule cannot work.
- Building hybrid inside KeltKey, Bluetooth HID or NFC (roadmap goal 5).
- `credProps` on the hybrid path. The computer's browser computes it (Goal 2 device test).
- Backfilling the tags of existing passkeys, or an "unknown" state.
- Any database migration (AutoMigration, a hand-written `Migration`, a version bump) or destructive fallback. Decision 5: the old app is uninstalled instead.
- Per-site attestation settings, or a setting that forces attestation for sites that did not ask.
- Changes to the `android-key` statement, key generation, the attestation format, the AAGUID, sign-in or the caller-verification rules themselves.
- New logo artwork, launcher icon changes.
- A `versionCode` bump.
