# KeltKey — Goal 3a design: attestation for a computer, and attestation state per passkey

Related: [requirements](requirements.md) ("R*n*") · [device test](device-test.md) · [Goal 2 design](../android-key-attestation/design.md) ("G2 §*n*") · [Goal 1 design](../on-device-passkeys/design.md) ("G1 §*n*") · [roadmap](../../../ROADMAP.md) item 3a

## 0. Decision log (authority)

**Standing note.** The contract is the task brief **as amended by this decision log**. Where they conflict, this log wins. It is expected that a later maintainer decision overrides the original brief, and that is not a defect. All six decisions are maintainer decisions relayed by the orchestrator. The quotes are verbatim.

| # | Decision | Maintainer quote | Supersedes |
|---|---|---|---|
| 1 | **Detect client-ness, not transport.** The gate is a caller-supplied `clientDataHash` **alone** (`VerifiedClient.callerIsWebAuthnClient`). A caller that supplies it is the WebAuthn client, so that caller applies the RP's preference. "Caller-supplied" means the hash that KeltKey actually signs. On the non-privileged (native) path, `CallerVerifier` ignores a supplied hash, so the flag is `false` there (§3). `getOrigin` is logged but never gates, and both its null and its throwing cases are handled. The format stays `android-key`, never `packed`. | Forwarded reframing: "You don't need to know whether the request is QR. You need to know whether the caller is a WebAuthn client …" | The rule "hybrid = the caller is `com.google.android.gms`" (retracted). The gate `origin != null && clientDataHash != null` and its `packed` format |
| 2 | **Option B (narrow).** Attest only when `clientDataHash` is supplied AND the `attestation` key is genuinely **absent**. A readable preference is honoured. The user setting gates everything. **Option A** (always attest when `clientDataHash` is non-null) is the recorded contingency. If the device test shows that the broker normalizes the key to a literal `"none"`, option A is rescheduled as follow-up work. It is not implemented now (§5.3). | "I messed it up - I want B" · "The order was strange, you stated B before A" · "\"implement B now; if the device test shows the narrow rule can't work, reschedule A as follow-up\" - exactly!" | Option A as the implementation |
| 3 | **Diagnostic logging is a deliverable** (§7). Each registration logs the package, the origin probe, whether the hash was supplied, whether the key is present (with its literal) or absent, the decision and the tag. Absent is never collapsed. The device test has native, local-browser and hybrid legs with defined outcomes. caBLE forwarding was an **ASSUMPTION** (§5.3), since **CONFIRMED** by device check 24. | — (task brief) | — |
| 4 | **Exactly three per-passkey states**, with the meanings in §8.1. | 'it will be "none", "attestation", and "attestation/client" or similar. This is independent of A or B.' | The roadmap's *attestation/CTAP2*. Decision 6 later replaced the display names given here |
| 5 | **No migration.** `KeltKeyDatabase` stays at `version = 1`, and the column becomes part of the version-1 schema. With `exportSchema = true`, the build regenerates `1.json` in place. There is no `AutoMigration`, no `2.json`, no backfill and no destructive fallback. The old app is uninstalled first (§8.3). | "I can also _remove_ the old app, not only the old _passkeys_. That way not only the backfill is not needed, but also the migration is unnecessary. The app could simply initialize the DB in the way it is needed from now on." The choice between (a) keeping `version = 1` and regenerating `1.json`, and (b) `version = 2` + `fallbackToDestructiveMigration()`: "(a) is fine." | **Revokes** the brief's "Room AutoMigration 1→2 adding the column with a default" and its criterion that the version bump must produce a "newly exported schema JSON". Also iteration 7, which wrongly reinstated both |
| 6 | **Display strings `android-key`, `none`, `android-key (handed to the browser)`.** The stored values are `ANDROID_KEY`, `NONE` and `ANDROID_KEY_VIA_CLIENT` (§8.1). | "NIT5: \"android-key\", \"none\" and \"android-key (handed to the browser)\" is better than my choice" | Decision 4's display names and the stored values `ATTESTATION` / `ATTESTATION_CLIENT`. Also iteration 7, which wrongly reverted to them |

There are no open decision points. Every remaining question is a device-test observation with a pre-defined outcome.

## 1. Overview and stack

A pure-Kotlin `AttestationPolicy` replaces Goal 2's one-line check (`requestsAttestation`). Its inputs are the parsed preference, whether the key is present, the caller role and the setting. It adds one attest case: an absent key from a WebAuthn client, which is the expected QR case.

Beyond the policy:
- Each passkey stores a tag, and the list shows it.
- A setting turns attestation off.
- Three log lines settle the open questions.
- A cropped logo is added.

The key generation, the chain check, the fallback, the `android-key` format, sign-in, the AAGUID, verification and `versionCode` (2) do not change.

**Stack (locked, no new dependencies).** Kotlin and Compose (existing BOM), Room 2.8.5 at `version = 1` with `exportSchema = true` and no migration API, SharedPreferences, `org.json`, `android.util.Log` (`TAG = "KeltKey"`, one class-prefixed line per entry), JUnit 4, and `design/gen_logo.py` (cairosvg and pillow, run in an external venv). The three new pure files are `authenticator/AttestationPolicy.kt`, `authenticator/RegistrationDiagnostics.kt` and `data/AttestationTag.kt`; they import nothing from `android.*`, do not use `R`, and do not call `Log` (JVM tests cannot run it). `data/AppSettings.kt` is the fourth new file and is not pure.

## 2. Files to change

Paths are under `app/src/main/java/net/keltsch/keltkey/` unless stated otherwise.

| File | § |
|---|---|
| new `authenticator/AttestationPolicy.kt`, `authenticator/RegistrationDiagnostics.kt`, `data/AttestationTag.kt`, `data/AppSettings.kt` | 5, 7.3, 8.1, 9 |
| `verification/VerifiedClient.kt`, `CallerVerifier.kt` (flag only, no rule change) | 3 |
| `webauthn/json/CreationOptions.kt` (two fields appended after `credPropsRequested`) | 4 |
| `data/CredentialEntity.kt`: `@ColumnInfo(name = "attestation") val attestation: AttestationTag`, **no `defaultValue`** | 8.2 |
| `data/KeltKeyDatabase.kt` (KDoc only, annotation unchanged) and `app/schemas/…/1.json` (regenerated in place, the only schema file) | 8.3 |
| `authenticator/Authenticator.kt`, `provider/CreatePasskeyActivity.kt`, `AppContainer.kt`, `keystore/HardwareKeyStore.kt` (KDoc) | 6, 7.2, 9 |
| `ui/MainActivity.kt`, `OnboardingScreen.kt`, `CredentialListScreen.kt`, `strings.xml` (7 strings), new `drawable/ic_logo.xml`, `design/gen_logo.py`, `design/README.md` | 8.4, 9, 10 |
| new tests `AttestationPolicyTest`, `RegistrationDiagnosticsTest`; new methods in `CreationOptionsTest` | 11 |
| `README.md`, `ROADMAP.md`, `device-test.md` | 12 |

**Type homes.** `enum class AttestationPresence { PRESENT, ABSENT }` goes in `webauthn/json/CreationOptions.kt`, next to `AttestationPreference`. `enum class CallerRole { APP, WEBAUTHN_CLIENT }` (with `companion object { fun of(isClient: Boolean) }`) and `enum class AttestationDecision` go in `authenticator/AttestationPolicy.kt`. `OriginProbe` goes in `authenticator/RegistrationDiagnostics.kt`.

**Not changed:** sign-in, the service, `ProviderErrors`, the allowlist, the DAO (its `SELECT *` picks up the new column), the repository, the Gradle files, the manifest, the backup rules and the launcher icons.

## 3. Detection rule (R1.1, R1.2, R1.7)

No field of `ProviderCreateCredentialRequest` (`callingRequest`, `callingAppInfo`, `biometricPromptResult`) names the transport. Client-ness is observable instead. A caller supplies `clientDataHash` only if it built `clientDataJSON` itself, and `CallerVerifier.verifyPrivileged` then signs that hash. That makes the caller the WebAuthn client, which applies the RP's preference (WebAuthn L3 §5.1.3). An app caller forwards KeltKey's response verbatim.

| Case | Hash supplied | Who filters | KeltKey must |
|---|---|---|---|
| Native app | no | nobody | honour `requestJson` |
| Local privileged browser | yes | the local browser | may hand over attestation |
| QR code from a computer | yes (**CONFIRMED** by check 24) | the remote browser | attest; the preference is missing |

Row 3 is inferred from sign-in. Hybrid sign-in (README check 15) verified a signature over the caller-supplied hash. The Goal 2 QR registration proves nothing, because `fmt none` is unsigned. Device check 24 measures it.

**How the flag is set.** `VerifiedClient.callerIsWebAuthnClient: Boolean` goes last, after `isPrivileged`, and is passed as a named argument at both `CallerVerifier` construction sites.
- `verifyPrivileged`: `callerIsWebAuthnClient = requestClientDataHash != null`.
- `verifyNative`: `false`. This path already ignores the hash (with a WARN) and signs KeltKey's own client data, so the flag means exactly "KeltKey signed the caller's client data". The `false` is not a hidden origin gate.
- `CallerRole.of(flag)`: `true` maps to `WEBAUTHN_CLIENT`, `false` to `APP`.

**The origin never gates.** For an unmatched caller, `getOrigin` returns `null` or throws `IllegalStateException`; both are handled, and device check 23 observed `null` on a Pixel 7. For a malformed allowlist it throws `IllegalArgumentException`. Requiring the origin would tie the attestation decision to origin handling. Today, `CallerVerifier` rejects such callers before any decision is made (`CallerNotVerified`, a pre-existing fail-closed path). But if verification is ever relaxed for a relay that is not allowlisted, the conjunction would silently answer `none` there. `decide` and `tag` take no origin parameter.

**Rejected signals:** the caller package (a retracted hypothesis, now only logged), `preferImmediatelyAvailableCredentials`, `transports` (get-side), `authenticatorAttachment`/`hints` (not in CTAP2, forgeable), and a per-registration prompt.

**Bounded misclassification:**
- A local browser that omits the key receives attestation it must filter. This is option B's widest exposure, and it did not arise on the device: local Chrome sent the key (`present("none")`), so check 22 passed without exercising it.
- A client that does not filter is a residual risk, mitigated by the setting.

## 4. Parsing the `attestation` key (R1.4)

`parse` keeps Goal 2's block and adds two values. The single positional constructor call appends them after `credPropsRequested`:
- **`attestationPresence`:** `PRESENT` if `root.has("attestation")`, else `ABSENT`. An explicit JSON `null` counts as present.
- **`attestationLiteral`:** `null` if the key is absent.
  - A string becomes `JSONObject.quote(JsonInput.clean(s))`. That gives `"none"`, with an embedded `"` escaped.
  - Any other value becomes `JsonInput.clean(raw.toString())`, for example `42`, `{}` or `null`.

Validation rules:
- **Required:** no. Absence is legal and is the §5 signal, and parsing never fails on this key.
- **Type:** any. Only `"indirect"`, `"direct"` and `"enterprise"` request attestation. Everything else (`"none"`, unknown strings, non-strings, `null`) is honoured as `none`: the sender expressed some intent, and `none` is the privacy-safe reading of it.
- **Limits:** `JsonInput.clean` strips `\p{Cc}` (no log injection) and truncates to 128 characters before quoting. `requestJson` is already capped at 64 KB.
- The literal is used only in the log, never in a decision.
- The parser owns the invariant PRESENT ⇒ `attestationLiteral != null`, which is why §7.3's `present()` rendering for a null literal is unreachable.

The parser owns the invariant "`requestsAttestation` ⇒ `PRESENT`". `decide` does not rely on it, because it checks `requestsAttestation` first.

**Note: hybrid detection rests on Play Services behaviour, not on a contract (a fragility, not a defect).** Hybrid detection works because Google Play services supplies `clientDataHash` and omits the `attestation` member. **Nothing in the provider API contracts either behaviour.** Both are observed, not guaranteed, and a Play Services or OS update may change them. The evidence is a single Pixel 7 on one OS build.

The failure mode is benign and diagnosable in both directions:
- If the member ever starts arriving on the hybrid path, KeltKey honours it and returns `none`. That silently reverts to Goal 2 behaviour for QR-code registrations, with no crash.
- If `clientDataHash` ever stops arriving, the caller is classified `role=APP`, the preference is honoured, and the answer is again `none`.

Either way the per-registration diagnostic line (§7.1) shows which way it went. Re-run device check 24 after major Play Services or Android updates.

## 5. Attestation decision (R1.3–R1.6, R3.3)

### 5.1 Policy

```kotlin
enum class AttestationDecision(val attempts: Boolean) {
    SETTING_OFF(false), RP_REQUESTED(true), UNREADABLE_PREFERENCE(true), NONE_REQUESTED(false)
}
object AttestationPolicy {
    fun decide(preference: AttestationPreference, presence: AttestationPresence,
               caller: CallerRole, sendAttestation: Boolean) = when {
        !sendAttestation -> AttestationDecision.SETTING_OFF
        preference.requestsAttestation -> AttestationDecision.RP_REQUESTED
        presence == AttestationPresence.ABSENT && caller == CallerRole.WEBAUTHN_CLIENT ->
            AttestationDecision.UNREADABLE_PREFERENCE
        else -> AttestationDecision.NONE_REQUESTED
    }
    fun tag(caller: CallerRole, androidKey: Boolean) = when {
        !androidKey -> AttestationTag.NONE
        caller == CallerRole.WEBAUTHN_CLIENT -> AttestationTag.ANDROID_KEY_VIA_CLIENT
        else -> AttestationTag.ANDROID_KEY
    }
}
```

### 5.2 Decision table

The setting is on in every row except the first. "(fb)" means Goal 2's fallback to `none`, which gives the tag `NONE`.

| Caller | `attestation` key | Decision | Statement | Stored tag |
|---|---|---|---|---|
| any | any, setting **off** | `SETTING_OFF` | `none`, no challenge | `NONE` |
| `APP` | absent | `NONE_REQUESTED` | `none` | `NONE` |
| either | `"none"`, unknown, non-string, `null` | `NONE_REQUESTED` | `none` | `NONE` |
| `APP` | `"indirect"` / `"direct"` / `"enterprise"` | `RP_REQUESTED` | `android-key` (fb) | `ANDROID_KEY` |
| `WEBAUTHN_CLIENT` | `"indirect"` / `"direct"` / `"enterprise"` | `RP_REQUESTED` | `android-key` (fb) | `ANDROID_KEY_VIA_CLIENT` |
| `WEBAUTHN_CLIENT` | **absent** | `UNREADABLE_PREFERENCE` | `android-key` (fb) | `ANDROID_KEY_VIA_CLIENT` |

**Why option B rather than A.** Option A would hand the device-identifying chain to the browser on *every* local-browser registration, including those where the site said `none`. The only case where KeltKey cannot respect the RP's wish is the case where that wish never arrives. Whether the key is present is what distinguishes the two.

**The tag follows the role, not the decision.** A local browser asking for `direct` still decides what the site receives. Its registration is therefore tagged `ANDROID_KEY_VIA_CLIENT`, and check 21 expects that.

### 5.3 The unverified question and the option-A contingency (R1.9)

Option B works only if the hybrid path **omits** the key. When this design was written that was **UNVERIFIED**, because Goal 2's `requested=NONE` could not tell a missing key from `"none"`. A second point was an **ASSUMPTION**: that the broker forwards the `android-key` object over caBLE. The device test **CONFIRMED both**: the hybrid path logs `attestation=absent`, so the narrow rule is implementable and the wider option A is not needed; and the relying party at demo.yubico.com received `attestationFmt` `android-key`, so the object is forwarded.

Device check 24 settles both. `device-test.md` has the full table, which reduces to these rules:
- **`supplied` + `absent`:** confirmed if the computer shows `android-key`. If it shows `none` for `direct`, the assumption is false: record a backlog item and change no 3a code.
- **`supplied` + `present("none")`, or any present value honoured as `none`:** the broker normalizes the key, so B cannot work. **Option A ("attest whenever `clientDataHash` is supplied") is rescheduled as follow-up and is not implemented in 3a.**
- **`supplied` + `present("direct"|"indirect"|"enterprise")`:** nothing to fix. Pass, with a note.
- **`clientDataHash=absent`:** neither A nor B can work. Backlog: ask AndroidX for a hint.
- **Diagnostic line only, then a `CallerVerifier` WARN:** the relay is not allowlisted. Backlog (Goal 1).
- **Attestation attempted but `none` returned:** with Goal 2's fallback WARN, it is a Goal 2 issue (repeat, then backlog). Without the WARN, it is a 3a defect, fixed before merge.

Every non-confirming row also triggers a fix of the QR sentences in `attestation_explanation` and the README. Sub-items 2–4 do not depend on the outcome.

## 6. `Authenticator` wiring

- **Constructor:** it becomes `Authenticator(context, keyStore, repository, settings: AppSettings)`.
- **`generateRegistrationKey`:** after the alias `do/while`, the existing `val challenge = if (options.requestedAttestation.requestsAttestation) …` becomes:
  ```kotlin
  val role = CallerRole.of(client.callerIsWebAuthnClient)
  val decision = AttestationPolicy.decide(options.requestedAttestation, options.attestationPresence,
      role, settings.sendAttestation)   // read once per registration
  Log.i(TAG, "Authenticator: decided for ${client.rpId}: role=$role, decision=$decision")
  val challenge = if (decision.attempts) client.clientDataHash else null
  ```
- **`PreparedRegistration`:** add `internal val decision` after `x5c`.
- **`completeRegistration`:** recompute the role locally as `val role = CallerRole.of(prepared.client.callerIsWebAuthnClient)` — `role` is a local of `generateRegistrationKey`, and `PreparedRegistration` stores only `decision`. Because `client` is the same object, the two cannot diverge, and no second field is needed. Then set `attestation = AttestationPolicy.tag(role, statement is AttestationStatement.AndroidKey)` on the row. It derives from the same `statement` as the attestation object, so the two cannot disagree. The outcome line gains `role=`, `decision=` and `tag=`.
- **KDoc updates:** the `generateCredentialKey` challenge is the hash iff `decision.attempts`. On `requestedAttestation`: absent and `"none"` both parse to `NONE`; use `attestationPresence` to tell them apart.
- **Unchanged:** the fallback, the StrongBox recovery, cancellation and the key-plus-row invariant.

## 7. Logging specification (R5.4)

### 7.1 Lines

All three lines are INFO, use `TAG = "KeltKey"`, and are one line each. The `rpId` pairs them. When line 1 shows `rpId=-`, pair it with the next decision line by order.

```
CreatePasskey: rpId=<raw rp.id|->, caller=<package>, origin=<"https://…"|null|threw(SimpleClassName)>, clientDataHash=<supplied|absent>, attestation=<absent|present(<literal>)>
Authenticator: decided for <rpId>: role=<APP|WEBAUTHN_CLIENT>, decision=<SETTING_OFF|RP_REQUESTED|UNREADABLE_PREFERENCE|NONE_REQUESTED>
Authenticator: registered <id8> for <rpId> (<level>), credProps=<b>, requested=<PREF>, role=<…>, decision=<…>, attestation=<fmt>[ (x5c=n)], tag=<ANDROID_KEY|NONE|ANDROID_KEY_VIA_CLIENT>
```

Field rules:
- `caller=` is the package, and `role=` is the caller role.
- `tag=` is the **stored value**, not the display string.
- `absent` appears only when the key is missing. `present("none")`, `present(null)`, `present(42)` and `present("42")` are all distinct.
- The hash value, exception messages and certificate data are never logged.
- `requested=` keeps its collapsed Goal 2 meaning. Line 1 and `decision=` carry the distinction.

### 7.2 Emission

- **Diagnostic line:** logged in `CreatePasskeyActivity.register()`, right after `CreationOptions.parse` and **before** `callerVerifier.verify`, with the origin from `RegistrationDiagnostics.probe { callingAppInfo.getOrigin(container.allowlist.json) }`. A relay that fails verification is therefore still visible. Failures before the parse are covered by existing WARNs.
- **Decision line:** logged at the decision (§6), so a cancelled prompt or a retry still shows the path taken.
- **Partial sequences:** diagnostic + decision lines without an outcome line mean the registration ended after the decision. A diagnostic line alone means that verification, the exclusion check or the screen-lock check ended the registration. The following `CreatePasskeyActivity: <Reason>: …` line (WARN or INFO) says which. A back-press cancel adds no line.

### 7.3 `RegistrationDiagnostics` (pure)

- **`OriginProbe`:** a sealed type with `Present(origin)`, `Absent` and `Threw(exceptionClass)`.
- **`probe(getOrigin: () -> String?)`:** catches **`Exception`** and returns `Threw(simpleName)`. The broad catch is deliberate. The probe only feeds a log, so it must never fail a registration (R1.7).
- **`line(rpId, packageName, origin, clientDataHashSupplied, presence, literal)`:** builds line 1 and cannot throw. Its inputs are already validated: `rpId` by `RpIdValidator`, and the literal is cleaned.
- **Origin rendering (spec-gap decision):** `OriginProbe.Present(o)` renders as `"` + `JsonInput.clean(o)` + `"`, not via `JSONObject.quote`. Android's `quote` escapes `/` (`https:\/\/…`), which would break device check 24's expected `origin="https://webauthn.io"`. `clean` already strips control characters, so log injection is prevented.
- **`present()` with a null literal (spec-gap decision):** cannot occur, because the parser invariant is PRESENT ⇒ literal ≠ null. `line` renders it as `present()` so that the function stays total.

## 8. Tag and database (R2)

### 8.1 Stored value to display string (decisions 4 and 6)

This table is the single mapping between stored values and display strings. The stored value is the enum name, persisted in `credentials.attestation` and logged as `tag=`. The display string lives only in `strings.xml`. **The database never stores parentheses or spaces.**

| Stored (`AttestationTag`, DB, `tag=`) | String resource | Display string | Meaning |
|---|---|---|---|
| `ANDROID_KEY` | `attestation_tag_android_key` | `android-key` | An `android-key` statement was returned, and KeltKey has reason to believe it reaches the RP: an app caller forwards the response verbatim |
| `NONE` | `attestation_tag_none` | `none` | `none` was returned: not requested, fallback, or the setting was off |
| `ANDROID_KEY_VIA_CLIENT` | `attestation_tag_android_key_via_client` | `android-key (handed to the browser)` | An `android-key` statement was created and handed to a WebAuthn client: the remote browser over hybrid, or a local privileged browser. Delivery to the site is unknown |

**Rationale.** `android-key` and `none` are the real WebAuthn `fmt` values, so the list shows what was actually produced instead of inventing vocabulary. "Handed to the browser" states exactly what KeltKey knows, and nothing more. State 3 deliberately covers **both** the hybrid case and the local-privileged-browser case. That is why it says "the browser" and not "CTAP2".

The enum's KDoc says "stored by name; never rename". It has no `@StringRes`, so it can be tested on the JVM.

### 8.2 Entity

The new last field is `@ColumnInfo(name = "attestation") val attestation: AttestationTag`, stored as `TEXT NOT NULL` like `security_level`.
- **No `defaultValue`.** No `ALTER TABLE` needs one, and a default would only act as a silent fallback.
- **No Kotlin default.** The only constructor call, in `completeRegistration`, must pass the computed tag, and the compiler enforces that.

### 8.3 Database rules (decision 5)

- `@Database(entities = [CredentialEntity::class], version = 1, exportSchema = true)` is **unchanged**. There are no `autoMigrations`, no `Migration` and no `fallbackToDestructiveMigration…()`, and `create()` is unchanged.
- New KDoc on the class: "Version 1 was redefined in goal 3a (`credentials.attestation`) without a version bump, by maintainer decision; builds before 3a must be uninstalled first. Every later schema change needs a version bump and a migration."
- The build **regenerates `1.json` in place**. It keeps `"version": 1` and gains the `attestation` field (`TEXT`, `notNull: true`, no `defaultValue`). Its identity hash changes from `1a52e6486499e4f1bcaf76f74a3f926a`. It is the only modified schema file, and **no `2.json` exists**.
- **Consequence:** the identity hash changes. Opening a database that the old build created throws `IllegalStateException: Room cannot verify the data integrity …` at first DB access, both for `adb install -r` over the old build and for a downgrade. This is a **hard crash, not a graceful wipe**. `fallbackToDestructiveMigration()` would **not** rescue it, because it covers only a missing migration path between *different* versions, never a same-version identity-hash mismatch. Remedy: uninstall the old app first. This is a device-test prerequisite and a README note (§12).
- **No backfill:** uninstalling removes the old passkeys, so no pre-3a row exists.
- **Closed note.** The maintainer considered and rejected `version = 2` + `fallbackToDestructiveMigration()`, in favour of version 1 regenerated.

### 8.4 List

`CredentialCard` gets `Text(stringResource(R.string.attestation_label, stringResource(e.attestation.label())), style = bodySmall)`:
- Place it right after "Sign counter" and outside the `hasKey` branch, so broken rows show it too (R2.6).
- A private `AttestationTag.label()` maps each value to its resource in §8.1.
- `attestation_label` is `Attestation tag: %1$s`, placed after `sign_count`.

## 9. Setting (R3)

**`AppSettings`** uses SharedPreferences file `app_settings`, key `send_attestation`:
- **Getter:** `getBoolean(…, true)`. A `ClassCastException` (the file was edited by hand) counts as **off**, the privacy-safe side, with WARN `AppSettings: send_attestation unreadable; treating as off`. A missing or corrupt file gives the default, on.
- **Setter:** `if (!prefs.edit().putBoolean(KEY_SEND_ATTESTATION, value).commit()) Log.w(TAG, "AppSettings: cannot save send_attestation")`. The explicit `edit()` is required: the KTX `prefs.edit(commit = true) { … }` that `disableStrongBox()` uses returns `Unit`, so it cannot report a failed `commit()`.
- **Wiring:** `AppContainer.settings` is passed to `Authenticator`, which reads it once per registration. That is how `CreatePasskeyActivity` reaches it. `MainActivity` reads and writes it. Everything runs in one process, so the next registration sees a change (R3.4).
- **Backup:** none, already excluded (R3.5).
- **Why:** this is the existing pattern. DataStore would add a dependency for a single boolean. The setting gets its own file rather than `ui_prefs` because the registration path reads it.

**UI.** `MainActivity` holds `var sendAttestation by mutableStateOf(true)`, loaded before `setContent`, and passes it to `OnboardingScreen` with `onSendAttestationChange = { container.settings.sendAttestation = it; sendAttestation = it }`. After "Creating a passkey", add a `titleLarge` heading, then one `toggleable(role = Role.Switch)` row containing the label and `Switch(onCheckedChange = null)`, then the explanation.

Strings, placed before `warning_heading`:
- `attestation_heading`: "Attestation"
- `attestation_toggle`: "Send attestation when a site asks for it"
- `attestation_explanation`: "When on, %1$s answers a site that asks for attestation with a certificate chain from the phone\'s secure hardware. It proves that the passkey cannot leave this phone, but sites that receive it can also tell that several passkeys come from the same phone. When a browser\'s request does not say whether the site wants attestation, %1$s still includes the attestation in its answer. This can happen when you register from a computer by scanning a QR code. %1$s cannot tell whether the site then receives it. When off, %1$s never sends attestation, and a site that requires it may refuse the passkey."

  The middle sentences state only what KeltKey itself does (R3.6). They originally did not say that the attestation reaches the remote browser or the site, because caBLE forwarding was the §5.3 ASSUMPTION. Device check 24 confirmed it, so the shipped string now states that the attestation does reach the browser on the computer, while still not claiming that the site receives it. "a **browser's** request" is kept (rather than "a request"), because the policy attests for WebAuthn-client callers only: an app caller whose request carries no preference gets `none` (§5.2 row 2).

The explanation states only what KeltKey does (R3.6).

## 10. Logo (R4) and privacy (R1.8)

**Logo.** `gen_logo.py` gets `write_vector(name, els, t, comment, viewbox=(0, 0, 108, 108))`, which takes the size and viewport from the viewbox and translates by `t − (x, y)`. With the default viewbox the output is byte-identical to today's.

`__main__` also writes `res/drawable/ic_logo.xml` from `tight_viewbox` (65 × 40, translate 23.50 / 20.00). If any existing output changes, stop and report. Update `design/README.md` and the docstring.

Placement:
- **Info page:** 156 × 96 dp, above the app name.
- **List:** 52 × 32 dp plus a 12 dp spacer, in the `TopAppBar` `title` row. Not in `navigationIcon`, so it gets no touch target.

The logo uses `contentDescription = null` (R4.4) and lives in `main`.

Poor contrast of the dark ribbon edge in the dark theme is accepted for 3a; a dark-mode variant is backlog (§12).

**Privacy: accepted.** Sites receive the chain only if they asked for it, or if a client fails to filter. What they learn is what Goal 2 already discloses, including **RKP linkability**: `x5c[1]` stays identical until the key rotates (G2 §9.2). The user's own browsers may see a chain that they should not forward. The broker learns nothing new, because Google issues the certificates, and caBLE is end-to-end encrypted. The setting removes all attestation (R3.3) but cannot retract attestation that was already sent (R3.7).

Rejected alternatives: keeping `none` (the finding stays), option A (more exposure), and default off (contradicts the roadmap).

## 11. Invariants, errors, tests

| Invariant | Owner |
|---|---|
| Setting off: no challenge, `none` | `decide` (pure, tested). The challenge is set only when `attempts` |
| Role = "KeltKey signed the caller's client data" | `CallerVerifier`, which owns caller identity (G1 §9) |
| The origin never decides; diagnostics never fail | The signatures of `decide`/`tag`; `probe` |
| Absent ≠ `"none"` | `CreationOptions.parse`, the only reader of the raw JSON |
| Stored tag = statement returned; every row has a real tag | `completeRegistration`; no SQL or Kotlin default |
| Stored values are punctuation-free and stable; display strings are never stored | The `AttestationTag` names (pinned by a test); `strings.xml` |
| A single schema version (1) | `@Database`, enforced by the build checks |

| Operation | Failure | Recoverable | Caller receives | Log |
|---|---|---|---|---|
| `decide`, `tag`, `line` | cannot fail (pure, total) | — | — | — |
| `probe` | `getOrigin` throws | yes, contained | nothing; the origin is ignored | `origin=threw(Class)` |
| Key parsing | any odd value | yes | `NONE` + `PRESENT`; the registration proceeds | the literal |
| `AppSettings` get | `ClassCastException` / missing file | yes | off / on | WARN / none |
| `AppSettings` set | `commit()` returns `false` | partly (in memory until the process dies) | the switch shows the new value | WARN |
| Attestation | any Goal 2 failure | yes | fallback to `none`, tag `NONE` | Goal 2 WARNs |
| Verification | populated origin that cannot be resolved | no | `CallerNotVerified` → `SecurityError` (pre-existing) | existing WARN |
| First DB access over an old-build DB | identity-hash mismatch | no (uninstall) | `IllegalStateException`, crash | `AndroidRuntime` FATAL. **Not caught on purpose**: no code path can recover the old rows, and the prerequisite prevents this |
| Row insert | as in Goal 1 | as in Goal 1 | `CreateCredentialUnknownException` | ERROR |

No new error reasons and no new user-facing error text.

**JVM unit tests (JUnit 4):**
- **`AttestationPolicyTest`:** all 32 `decide` combinations against §5.2 (AC 1–4), plus ABSENT + `DIRECT` → `RP_REQUESTED`. Also covers `CallerRole.of`, the three `tag` outcomes (AC 6), and a name pin: `entries.map { it.name } == listOf("ANDROID_KEY", "NONE", "ANDROID_KEY_VIA_CLIENT")`, each name matching `[A-Z_]+`.
- **`RegistrationDiagnosticsTest`:** `absent`, `present("none")` and `present(null)` are pairwise distinct, and so are `present(42)` and `present("42")` (AC 7). Also covers the origin variants, `rpId=-`, and `probe` with a value, with null, and with a lambda that throws `IllegalArgumentException` or `IllegalStateException`. `probe` never throws (AC 8).
- **`CreationOptionsTest`** (new methods only): presence and literal for a missing key, `"none"`, `"direct"`, `"bogus"`, `42`, `{}` and `null`, with `requestedAttestation` unchanged from Goal 2. Control characters are stripped. A `"` becomes `\"`. Keep `/` out of test values: Android's `JSONObject.quote` escapes it, the JVM `org.json` does not.
- The `CallerVerifier` flag, the `Log.i` call site, `AppSettings`, the UI and the schema need Android, so the device test and the build checks cover them.

**Build and static checks:**
- `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` succeeds.
- **Schema:**
  - The schema folder holds only `1.json`, and `git status --porcelain app/schemas` shows exactly ` M …/1.json`.
  - `1.json` has `"version": 1`, a `createSql` containing `` `attestation` TEXT NOT NULL ``, the field `"columnName": "attestation"` with no `defaultValue`, and an `identityHash` other than `1a52e6486499e4f1bcaf76f74a3f926a`.
  - A rebuild leaves the folder clean.
- `grep -rnE "AutoMigration|Migration\(|fallbackToDestructiveMigration|2\.json" app/src/main/java app/schemas` finds nothing.
- `grep -rnE "ATTESTATION_CLIENT|AttestationTag\.ATTESTATION\b|tag=ATTESTATION\b|attestation/client|attestation/CTAP2" app/src/main/java README.md ROADMAP.md .kiro/specs/ctap2-attestation-state/{requirements,device-test}.md` finds nothing. This catches reverted tag names and the roadmap's old *attestation/CTAP2* vocabulary. design.md and tasks.md are excluded, because §0 quotes the old names and tasks.md records which names were replaced.
- The pure files import neither `android` nor `R`.
- `getOrigin` has exactly three call sites: `CallerVerifier`, `originHost` (sign-in) and the probe.
- No `com.google.android.gms` in `app/src/main/java`.
- The logo outputs are unchanged, and `versionCode` is still 2.

## 12. Device test, README, ROADMAP

**`device-test.md`** contains checks 20–27. For each check, the maintainer records the three log lines verbatim. Each check defines an outcome for a pass and for every way it can fail.

**Prerequisite:** delete the earlier build's passkeys at the sites, then **uninstall** that build before side-loading 3a. If this is skipped, the app crashes as described in §8.3.

The checks:
- 20: fresh install
- 21 and 22: local Chrome with `direct` and `none`, run in both *Autofill services* modes
- 23: native app
- 24: QR `direct`, the decisive check, with the full §5.3 table
- 25: QR `none`
- 26: setting off
- 27: logo

**README:**
- *Status*: 3a implemented, device test pending.
- *Security model*: "KeltKey includes `android-key` in its answer when a WebAuthn client's request carries no attestation preference. For QR registration this is now confirmed on a Pixel 7 at demo.yubico.com: the statement reached the computer's browser, and a site that asked for attestation received and verified it. KeltKey cannot tell whether the site then receives it, and for a site that asks for `none` the computer's browser drops it — also confirmed at demo.yubico.com." Also cover the setting and the three list tags with their meanings. (The wording was hedged with "expected for QR registration but not yet confirmed" until device check 24 settled forwarding; check 25 then settled what a site asking for `none` receives.)
- *Privacy*: the setting prevents this.
- *Upgrading*: uninstall any build older than 3a first. Installing over one crashes, because the schema changed without a version bump. Uninstalling deletes the passkeys, so delete them at the sites too.
- Checks 20–27 are marked ⬜.

**ROADMAP:**
- 3a ✅ "Implemented; Pixel 7 device test pending".
- The state bullets become *android-key*, *none* (adding "or the setting was off") and *android-key (handed to the browser)*, with the meanings in §8.1.
- The open question on hybrid detection is answered: KeltKey detects client-ness, not transport.

**Deviations:**
- R3 revises G2-R1.4.
- Decision 6 renames the roadmap states. The old *attestation* covered every phone registration; the new *android-key* covers app callers only.
- Decision 5 replaces the brief's AutoMigration.
- The GMS-caller rule is removed.

**Backlog:**
- option A and the conditional items in §5.3 and `device-test.md`
- an androidx transport hint
- a dark-mode logo
- `attestationFormats`
- a `versionCode` chore PR

## 13. Responses to the round-7 review

The responses to rounds 1–6 are folded into the text above. Iteration 7's reversion of decisions 5 and 6 is **undone** (§0).

- **M1 (check 21 tag):** resolved the other way. Under decision 6, `ANDROID_KEY_VIA_CLIENT` *is* the correct value. The old names are replaced everywhere, and the proposed grep is inverted to catch them (§11).
- **M2 (`defaultValue` conflict):** resolved by removal. Without a migration there is no `ALTER TABLE`, so the column has no default (§8.2), and a build check confirms that `1.json` has none.
- **N3 (R1.2 rationale), N4 ("alone" vs the native path), N5 (escaping):** addressed as proposed. See R1.2, §0 row 1, §3, `JSONObject.quote` in §4, and the test in §11.
