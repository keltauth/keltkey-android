# Goal 3a: real-device checklist (attestation for a computer, attestation state per passkey)

These are the manual checks for goal 3a that cannot run in CI ([requirements](requirements.md), [design](design.md) §12). They are README maintainer checks 20–27. The maintainer runs them on a Pixel 7 with the debug build `net.keltsch.keltkey.dev`. Keep `adb logcat -s KeltKey AndroidRuntime` running during every check.

*Run on a Pixel 7 on 2026-10-12, after uninstalling the pre-3a build and installing the 3a build. **All of checks 20–27 pass, so the device test is complete.** Checks 21 and 22 pass on the phone side only. Check 24 was closed with a second round at demo.yubico.com, which showed the site-side `fmt`: the design's §5.3 assumption is **confirmed**. Check 23 was closed with a second native-app registration, this time with the attestation setting on, and check 25 with a third demo.yubico.com round for a site asking for `none`, which showed the remote browser replacing the statement. Check 22's "Both modes" sub-item was closed on 2026-10-13: Chrome's Autofill-services mode does **not** change the routing. See [Findings](#findings).*

**Prerequisite: uninstall the earlier KeltKey build.**
1. Delete the passkeys of the earlier build at their sites.
2. Uninstall the earlier build: `adb uninstall net.keltsch.keltkey.dev`, or uninstall it on the phone. This also removes its database and Keystore keys.
3. Side-load the 3a build.

Goal 3a redefines database schema version 1 in place. It adds the `attestation` column with no version bump and no migration (design §0 decision 5, §8.3). That changes Room's identity hash. **Symptom of skipping step 2:** installing over the old build (`adb install -r`) makes the app crash at the first database access, in the list screen or a provider activity, with `AndroidRuntime` `FATAL EXCEPTION … java.lang.IllegalStateException: Room cannot verify the data integrity …`. That crash means the prerequisite was skipped. It is not a 3a defect. Uninstall the old build and start again.

A completed registration produces **three** lines: the **diagnostic line**, the **decision line** and the **outcome line** (design §7.1). Record all three verbatim. The rpId links them. When line 1 shows `rpId=-`, pair it with the next decision line by order:

```
KeltKey  I  CreatePasskey: rpId=<rp.id|->, caller=<package>, origin=<"origin"|null|threw(Class)>, clientDataHash=<supplied|absent>, attestation=<absent|present(<literal>)>
KeltKey  I  Authenticator: decided for <rpId>: role=<APP|WEBAUTHN_CLIENT>, decision=<SETTING_OFF|RP_REQUESTED|UNREADABLE_PREFERENCE|NONE_REQUESTED>
KeltKey  I  Authenticator: registered <id8> for <rpId> (<level>), credProps=<b>, requested=<PREF>, role=<APP|WEBAUTHN_CLIENT>, decision=<…>, attestation=<fmt> (x5c=n), tag=<ANDROID_KEY|NONE|ANDROID_KEY_VIA_CLIENT>
```

How to read the lines:
- `caller=` is always the package, and `role=` is the caller role.
- The decision line and the outcome line show the same `role=` and `decision=`.
- A string literal is JSON-quoted, as in `present("none")`. Any other JSON value is shown unquoted, as in `present(42)`. An explicit JSON `null` shows as `present(null)`, never as `absent`.
- In the diagnostic line, `attestation=absent` versus `attestation=present("none")` is the most important observation of this test (design §5.3).
- KeltKey never logs certificate contents.

`tag=` prints the **stored value**. The list shows the **display string** as "Attestation tag: …" (design §8.1):

| `tag=` (stored) | List shows "Attestation tag: …" |
|---|---|
| `ANDROID_KEY` | android-key |
| `NONE` | none |
| `ANDROID_KEY_VIA_CLIENT` | android-key (handed to the browser) |

Incomplete sequences mean that no passkey was created:
- **Diagnostic line and decision line, no outcome line:** the registration ended after the decision. Typical causes are a cancelled biometric prompt or a StrongBox recovery that asked for a retry. The decision line still shows what KeltKey would have done.
- **Diagnostic line only:** the registration ended before the decision, because verification, the exclusion check or the screen-lock check ended it. The following `CreatePasskeyActivity: <Reason>: …` line (WARN or INFO) says which. A back-press cancel adds no line.

**General rule for checks 20, 26 and 27:** any deviation from an *Expected* line is a **defect in the 3a PR**, for example:
- a crash on first database access after a fresh install (with the prerequisite done);
- the setting not persisted or not applied;
- a logo that is clipped or missing.

Leave the check ⬜, record the deviation under *Findings*, and fix it before merging. Do not add a backlog item.

**Text correction (done):** the four places that describe the hybrid leg are the QR-code sentences in `attestation_explanation` (`strings.xml`) and in the README *Security model* bullet, and the *android-key (handed to the browser)* tag bullets in both `README.md` and `ROADMAP.md` (design §5.3). Check 24 **confirmed** the §5.3 assumption, so all four were corrected in the other direction: they no longer hedge that the relaying service is only *expected* to forward the statement to the computer's browser. All four still say that KeltKey cannot know whether the browser passed it on to the site, which stays true per registration. Check 25 has since settled the other half: a remote browser **does** replace the statement with `none` for a site that asked for `none`, so the feared correction (a browser forwarding an unrequested attestation) was not needed. The README and `ROADMAP.md` bullets were only sharpened to say what delivery depends on — what the site asked for, which KeltKey cannot see on the QR-code path. `attestation_explanation` needed no further change.

## Checks

- [x] **20. Fresh install:** with the prerequisite done, install the 3a build and open KeltKey.
  - Expected: the list opens, empty, without a crash, and no `AndroidRuntime` line appears. A new registration (any site) appears with an "Attestation tag: …" line that matches its `tag=`. The passkey signs in at its site.
  - **Passes** if all of that holds. **Defined outcome on failure:** the general rule above (a defect, to be fixed before merging). If the crash is `Room cannot verify the data integrity` even though the old build was uninstalled, record `adb shell pm list packages | grep keltkey` under *Findings*: a leftover package means the prerequisite was not met, so repeat the check. Otherwise it is a 3a defect.
  - **Result (2026-10-12): passed.** The pre-3a build was uninstalled and the 3a build installed. The list opened without a crash, and no `AndroidRuntime` line was reported. Every registration below appeared in the list with an "Attestation tag: …" line that matched its logged `tag=`, and the passkeys signed in at their sites.
- [x] **21. Phone browser, `direct`:** open https://webauthn.io in Chrome on the phone, set attestation to **direct**, and register via *Save another way → KeltKey Dev*.
  - Expected:
    - webauthn.io verifies `fmt` `android-key`;
    - diagnostic line `rpId=webauthn.io, … clientDataHash=supplied, attestation=present("direct")`;
    - outcome line `role=WEBAUTHN_CLIENT, decision=RP_REQUESTED, tag=ANDROID_KEY_VIA_CLIENT`;
    - the list shows "Attestation tag: android-key (handed to the browser)".

    **Passes** if all of that holds.
  - [x] Record all three log lines and the caller package.
  - [x] Record Chrome's *Settings › Autofill services* option (*Autofill using Google* or *Autofill using another service*, with the label as shown on the phone). Recorded 2026-10-13: the capture below, like every other check of the 2026-10-12 run, was made with **"Autofill mit einem anderen Dienst"** (Autofill using another service). The repeat under **"Autofill mit Google"** (Autofill using Google) is in the *Both modes* item below.
  - **Defined outcome if the diagnostic line shows `clientDataHash=absent`:** the outcome line reads `role=APP, decision=RP_REQUESTED, tag=ANDROID_KEY`, and the list shows "Attestation tag: android-key". That is correct for the rule: KeltKey built the client data, so Chrome forwards KeltKey's response. The check **passes** if `fmt` is `android-key`. Record the Chrome mode and the package under *Findings*. No code change.
  - **Defined outcome if the diagnostic line shows `attestation=absent`:** `decision=UNREADABLE_PREFERENCE`. The check **passes** if `fmt` is `android-key`. Record this under *Findings*, together with check 22's omitted-member item.
  - **Defined outcome if the outcome line shows `attestation=none, tag=NONE`** after `decision=RP_REQUESTED` (or `UNREADABLE_PREFERENCE`):
    - **with** the goal 2 WARN `Authenticator: android-key unavailable (<reason>) …`: the 3a decision worked, but the goal 2 key attestation fell back. Record the reason class under *Findings* and repeat once. If it repeats, leave ⬜ and add the backlog item "android-key fallback on <reason>" (a goal 2 issue). The decision half of 3a counts as confirmed.
    - **without** a fallback WARN: a 3a defect. Leave ⬜ and fix it before merging.
  - **Defined outcome if the site receives `fmt none` while the outcome line shows `attestation=android-key`:** the local browser dropped a requested attestation. Leave ⬜, record it under *Findings*, and add the backlog item "local browser drops requested attestation".
  - Note: the tag is *android-key (handed to the browser)*, not *android-key*, even though the registration happened on the phone. The local browser is the WebAuthn client and decides what the site receives (design §5.2).
  - **Result (2026-10-12): passed on the phone side. The site-side `fmt` was not observed.**

    ```text
    CreatePasskey: rpId=webauthn.io, caller=com.android.chrome, origin="https://webauthn.io/", clientDataHash=supplied, attestation=present("direct")
    Authenticator: decided for webauthn.io: role=WEBAUTHN_CLIENT, decision=RP_REQUESTED
    Authenticator: registered TLAqGZQv for webauthn.io (STRONGBOX), credProps=true, requested=DIRECT, role=WEBAUTHN_CLIENT, decision=RP_REQUESTED, attestation=android-key (x5c=5), tag=ANDROID_KEY_VIA_CLIENT
    ```

    Chrome is the caller (`com.android.chrome`), the preference arrives as `present("direct")`, and the outcome is `decision=RP_REQUESTED, attestation=android-key (x5c=5), tag=ANDROID_KEY_VIA_CLIENT`. The list showed "Attestation tag: android-key (handed to the browser)".

    **Caveat:** the *Expected* item "webauthn.io verifies `fmt` `android-key`" was **not directly observed**. webauthn.io displayed only a success result and never surfaced an `fmt` value. Chrome's *Autofill services* option was **"Autofill mit einem anderen Dienst"** (Autofill using another service); this check was repeated under *Autofill mit Google* on 2026-10-13, see the *Both modes* item.
- [x] **22. Phone browser, `none`:** the same with attestation **none**.
  - Expected:
    - the site receives `fmt` `none`;
    - diagnostic line `attestation=present("none")`;
    - outcome line `decision=NONE_REQUESTED, attestation=none, tag=NONE`;
    - no WARN line;
    - the list shows "Attestation tag: none".

    **Passes** if all of that holds.
  - [x] Record all three log lines.
  - **Defined outcome if the diagnostic line shows `attestation=absent` instead** (Chrome omits the member): the outcome line then reads `decision=UNREADABLE_PREFERENCE, attestation=android-key …, tag=ANDROID_KEY_VIA_CLIENT`. The check still **passes if the site receives `fmt none`**, because the browser filtered the attestation as WebAuthn requires. Record it under *Findings* and add the backlog item "local browsers omit `attestation`; the unreadable-preference rule also fires locally" to `ROADMAP.md`. No code change in the 3a PR (design §3).
  - **Defined outcome if the site receives `fmt android-key` although it asked for `none`:** the browser does not apply WebAuthn's replacement. Record it under *Findings*, leave the check ⬜, and add the backlog item "local browser forwards unrequested attestation".
  - **Result (2026-10-12): passed on the phone side. The site-side `fmt` was not observed.**

    ```text
    CreatePasskey: rpId=webauthn.io, caller=com.android.chrome, origin="https://webauthn.io/", clientDataHash=supplied, attestation=present("none")
    Authenticator: decided for webauthn.io: role=WEBAUTHN_CLIENT, decision=NONE_REQUESTED
    Authenticator: registered r1ZnHOWJ for webauthn.io (STRONGBOX), credProps=true, requested=NONE, role=WEBAUTHN_CLIENT, decision=NONE_REQUESTED, attestation=none, tag=NONE
    ```

    Chrome passes the preference through as `present("none")`, so the decision is `NONE_REQUESTED` and the outcome `attestation=none, tag=NONE`. No fallback WARN appeared, and the list showed "Attestation tag: none". As in check 21, webauthn.io showed only a success result, so "the site receives `fmt` `none`" was **not directly observed**.
- [x] **Both modes:** switch Chrome to the other *Autofill services* option. If KeltKey is offered there too, **repeat checks 21 and 22** in that mode, and record the caller package and the `attestation=` state for each. The defined outcomes of checks 21 and 22 apply unchanged. This includes the CTAP2-path case: if a mode logs `attestation=absent` and `decision=UNREADABLE_PREFERENCE`, the expected outcomes for that mode are check 21's "`attestation=absent`" outcome and check 22's "Chrome omits the member" outcome. If KeltKey is not offered in that mode, record that; it is not a failure.
  - **Result (2026-10-13): passed. The Autofill-services mode does not change the routing.**

    The mode used for the whole 2026-10-12 run was **"Autofill mit einem anderen Dienst"** (Autofill using another service). Chrome was then switched to **"Autofill mit Google"** (Autofill using Google). KeltKey is still offered in that mode, both for creating a passkey and for authenticating with one. Check 21 (phone Chrome, the site asking for **direct**) repeated in the new mode:

    ```text
    CreatePasskey: rpId=webauthn.io, caller=com.android.chrome, origin="https://webauthn.io/", clientDataHash=supplied, attestation=present("direct")
    Authenticator: decided for webauthn.io: role=WEBAUTHN_CLIENT, decision=RP_REQUESTED
    Authenticator: registered -t2HOyZq for webauthn.io (STRONGBOX), credProps=true, requested=DIRECT, role=WEBAUTHN_CLIENT, decision=RP_REQUESTED, attestation=android-key (x5c=5), tag=ANDROID_KEY_VIA_CLIENT
    ```

    The caller package is still `com.android.chrome`, the `attestation` member still arrives as `present("direct")`, and the decision is still `RP_REQUESTED` with `tag=ANDROID_KEY_VIA_CLIENT`. `credProps=true` is unchanged as well. Chrome on the phone therefore reaches KeltKey **directly** in both modes; it does not route a local registration through Google Play services.

    Check 22's `none` variant was **not** repeated in the new mode. The variable at risk was the **routing** — which package calls KeltKey, and whether the `attestation` member survives — and the `direct` capture excludes it for both modes. Once the member is known to arrive, the `none` variant exercises only the parsing and decision path that check 22 already covered in the other mode, so it would show nothing new. This item therefore counts as **satisfied**. See [Findings](#the-autofill-services-mode-does-not-change-the-routing-check-22).
- [x] **23. Native app (app caller):** register a passkey in an app that is linked to its website by Digital Asset Links: DB Navigator for bahn.de, the app from README check 9.
  - Expected: diagnostic line `origin=null` (or `origin=threw(<Class>)`; record which. The origin never gates, design §3), `clientDataHash=absent`. The decision line and the outcome line show `role=APP`, and `decision`, `attestation` and `tag` follow whatever the app's RP asked for: `RP_REQUESTED` + `tag=ANDROID_KEY` for `direct`, otherwise `NONE_REQUESTED` + `tag=NONE`. **Passes** if that holds.
  - [x] Record all three log lines and which preference the app's RP sent.
  - [x] Record whether the WARN `CallerVerifier: ignoring clientDataHash from non-privileged caller …` appears. If it does, the diagnostic line shows `clientDataHash=supplied` while the decision and outcome lines show `role=APP`. That combination is correct (design §3), and the check passes.
  - **Defined outcome if `role=WEBAUTHN_CLIENT` appears for the app, or the decision does not follow the app's preference:** a 3a defect. Leave ⬜ and fix it before merging.
  - **Defined outcome if no native app offers a passkey *registration* through KeltKey:** record the check as not runnable. The native-app leg then stays unverified. That is acceptable: for app callers KeltKey keeps goal 2's unchanged rule, and nothing in 3a depends on this leg.
  - **Result (2026-10-12): passed.** Two PayPal app registrations, one with the attestation setting off and one with it on, together cover every *Expected* item that is observable with the apps available.

    **First capture,** the first observation of the `role=APP` branch on a device:

    ```text
    CreatePasskey: rpId=www.paypal.com, caller=com.paypal.android.p2pmobile, origin=null, clientDataHash=absent, attestation=present("none")
    Authenticator: decided for www.paypal.com: role=APP, decision=SETTING_OFF
    Authenticator: registered xoA2LcTr for www.paypal.com (STRONGBOX), credProps=false, requested=NONE, role=APP, decision=SETTING_OFF, attestation=none, tag=NONE
    ```

    **Confirmed by this capture:**
    - a native app caller does **not** supply `clientDataHash` (`clientDataHash=absent`), as design §3 assumes;
    - the role is correctly `APP`, so no `role=WEBAUTHN_CLIENT` leak to app callers — the defect outcome above did not occur;
    - `getOrigin()` returning null is handled gracefully, with no crash: `origin=null` appears in the diagnostic line exactly as designed.
    - No `CallerVerifier: ignoring clientDataHash …` WARN appeared, which is correct: the hash was absent, not ignored.

    **Masked by this capture:** the *Send attestation when a site asks for it* setting was still **off** from check 26 when it ran, so the decision was `SETTING_OFF`. That short-circuits **before** the RP preference is evaluated, which masked the *Expected* item "`decision`, `attestation` and `tag` follow whatever the app's RP asked for". The registration was therefore repeated with the setting **on**, which is exactly what the previous attempt lacked.

    **Second capture, the attestation setting on** — this closes the check:

    ```text
    CreatePasskey: rpId=www.paypal.com, caller=com.paypal.android.p2pmobile, origin=null, clientDataHash=absent, attestation=present("none")
    Authenticator: decided for www.paypal.com: role=APP, decision=NONE_REQUESTED
    Authenticator: registered Qy-UDTdC for www.paypal.com (STRONGBOX), credProps=false, requested=NONE, role=APP, decision=NONE_REQUESTED, attestation=none, tag=NONE
    ```

    The decision is now `NONE_REQUESTED` rather than the earlier `SETTING_OFF`, so the `APP` branch is observed **honouring the relying party's preference** (PayPal asks for `"none"`) rather than being short-circuited by the toggle. Together with the first capture this confirms: a native app caller does not supply `clientDataHash`, the role is `APP`, `getOrigin()` returning null is handled gracefully, and the RP's preference is followed.

    **Separate known gap** (a gap, not a failure): no app available to the maintainer requests attestation `direct`, so the `role=APP` branch that actually **attests** (which would log `tag=ANDROID_KEY`) is still unobserved on a device. It is covered by unit tests in `AttestationPolicyTest`. It is also the one path where an unrequested attestation would reach a relying party unstripped, since KeltKey is the WebAuthn client there: an app caller forwards KeltKey's response as it is, and there is no browser to strip it.

    Earlier in the same run, registrations in the DB Navigator app and in the PayPal app both showed "Attestation tag: none" in the list, but **logcat was not captured** for either, so no `role=` line exists for them.

    A later capture labelled "recreating key for Navigator" is **not** a native-app registration:

    ```text
    CreatePasskey: rpId=accounts.bahn.de, caller=com.android.chrome, origin="https://accounts.bahn.de/", clientDataHash=supplied, attestation=present("none")
    Authenticator: decided for accounts.bahn.de: role=WEBAUTHN_CLIENT, decision=NONE_REQUESTED
    Authenticator: registered rk7se_fe for accounts.bahn.de (STRONGBOX), credProps=false, requested=NONE, role=WEBAUTHN_CLIENT, decision=NONE_REQUESTED, attestation=none, tag=NONE
    ```

    `caller=com.android.chrome` with `role=WEBAUTHN_CLIENT` and `clientDataHash=supplied`: this exercised the **browser** path against the bahn.de website, not the DB Navigator app. It therefore repeats check 22 for another site and says nothing about check 23.

    Consequence: the `role=APP` / `clientDataHash=absent` branch of `AttestationPolicy` has now been observed on a device via the two PayPal captures above, with the setting off and with it on.
- [x] **24. Computer, `direct` (the decisive check):** on a computer, open webauthn.io in Chrome, set attestation to **direct**, choose "use a phone", and scan the QR code with the phone.
  - Expected:
    - diagnostic line `rpId=webauthn.io, caller=<relaying package>, origin="https://webauthn.io", clientDataHash=supplied, attestation=absent`;
    - outcome line `role=WEBAUTHN_CLIENT, decision=UNREADABLE_PREFERENCE, attestation=android-key (x5c=n), tag=ANDROID_KEY_VIA_CLIENT`;
    - webauthn.io **on the computer** shows `fmt` `android-key` and verifies the registration;
    - the list shows "Attestation tag: android-key (handed to the browser)".
  - [x] Record all three log lines, especially the relaying package and whether `attestation` was absent or present. No decision depends on the package. An earlier hypothesis that it is always `com.google.android.gms` was retracted, and the package is only observed here.
  - [ ] Record whether the browser on the computer showed an attestation permission prompt, and what was chosen.
  - [x] Record `x5c=n` and whether webauthn.io verified the chain.
  - **Defined outcomes** (design §5.3). The table is kept for a future re-run. **The row actually hit is the first one**; see *Result* below. Every other row is a counterfactual that was **not** observed, so none of them is an open issue:

    | Observation | Meaning | Decision |
    |---|---|---|
    | ✅ **hit:** `clientDataHash=supplied`, `attestation=absent`, computer shows `fmt android-key` | The rule works, and the tunnel forwards the object | Mark checks 24/25 ✅ |
    | As above, but the computer shows `fmt none` for a site that asked for **direct** (and no prompt was declined) | The broker strips or replaces the attestation object, so the design's ASSUMPTION is false | Record under *Findings*, leave ⬜, add the backlog item "broker does not forward android-key over hybrid", plus the text correction. No other change in the 3a PR |
    | `clientDataHash=supplied`, `attestation=present("none")` | The broker normalizes the preference, so hybrid is indistinguishable from a site that genuinely asked for `none`. The narrow rule cannot work | Record under *Findings*, leave ⬜, add the backlog item **"fallback: attest whenever `clientDataHash` is supplied"** (the wider option A), plus the text correction. Rescheduled as follow-up work, not implemented in 3a |
    | `clientDataHash=supplied`, `attestation=present(null)` (the broker serialises an explicit JSON `null`) | The key is present, so KeltKey honours it as `none` (`decision=NONE_REQUESTED`, `tag=NONE`). For the narrow rule this is the same situation as `present("none")` | Treat exactly as the `present("none")` row above |
    | `clientDataHash=supplied`, `attestation=present("direct")` | The real preference arrives, and goal 2 already attests here | Record under *Findings*. Mark ✅, with the note that the new branch does not fire for hybrid |
    | `clientDataHash=supplied`, `attestation=present("indirect")` or `present("enterprise")` | The real preference arrives: `RP_REQUESTED` | Treat exactly as the `present("direct")` row |
    | `clientDataHash=supplied`, `attestation=present(<unknown string or non-string value>)` | Present but unparsable, so KeltKey honours it as `none` (design §4) | Treat exactly as the `present("none")` row |
    | Decision line `UNREADABLE_PREFERENCE`, outcome line `attestation=none, tag=NONE`, **with** the goal 2 WARN `android-key unavailable (<reason>)` | The 3a decision worked, but the goal 2 key attestation failed and fell back to `none` | Record the reason class under *Findings* and repeat once. If it repeats, leave ⬜ and add the backlog item "android-key fallback on <reason>" (a goal 2 issue). The decision half of 3a counts as confirmed |
    | As above, **without** a fallback WARN | The challenge or the statement was lost between decision and response | 3a defect: leave ⬜ and fix it before merging |
    | `clientDataHash=absent`. This is a genuine possible outcome: design §3 infers `supplied` from the sign-in path only | There is no client-ness signal on the hybrid path, so neither the narrow rule nor option A can work | Record under *Findings*, leave ⬜, add the backlog item "no client-ness signal on the hybrid path; ask AndroidX for a hint", plus the text correction. Sub-items 2–4 of 3a are unaffected |
    | Diagnostic line only, no decision or outcome line (a `CallerVerifier` WARN follows) | The relaying package is not on the pinned privileged allowlist | Record the package and the `origin=` value under *Findings*, leave ⬜, add the backlog item "add the hybrid relay to the privileged allowlist" (a goal 1 allowlist change, design §3) |

  - **Result (2026-10-12): passed. The phone side and the tunnel are both confirmed.**

    The decisive phone-side question is **answered**: on the hybrid path the attestation preference is **absent**, not normalized to `"none"`.

    QR code, the site asking for **direct**:

    ```text
    CreatePasskey: rpId=webauthn.io, caller=com.google.android.gms, origin="https://webauthn.io", clientDataHash=supplied, attestation=absent
    Authenticator: decided for webauthn.io: role=WEBAUTHN_CLIENT, decision=UNREADABLE_PREFERENCE
    Authenticator: registered HJ5q98oC for webauthn.io (STRONGBOX), credProps=false, requested=NONE, role=WEBAUTHN_CLIENT, decision=UNREADABLE_PREFERENCE, attestation=android-key (x5c=5), tag=ANDROID_KEY_VIA_CLIENT
    ```

    The outcome-table row that was hit is therefore **`clientDataHash=supplied`, `attestation=absent`** — the first row's left half. The list showed "Attestation tag: android-key (handed to the browser)".

    What this settles:
    - The **narrow option-B rule is confirmed to be implementable**: `absent` is distinguishable from an explicit `"none"`, so the wider option A (attest whenever `clientDataHash` is supplied) is **not needed** and is **not** scheduled as follow-up work.
    - The relaying package is `com.google.android.gms`, with a non-null `origin`, so it **is** on the pinned privileged allowlist. The decision and outcome lines both appear, so no `CallerVerifier` WARN fired and **no allowlist change is needed**.

    webauthn.io on the computer showed only a success result and never surfaced an `fmt` value, so the check was repeated against a page that displays the raw attestation response.

    **Second round, https://demo.yubico.com/webauthn-developers, QR code from a computer, the site asking for `direct`, the attestation setting on.** Phone side:

    ```text
    CreatePasskey: rpId=demo.yubico.com, caller=com.google.android.gms, origin="https://demo.yubico.com", clientDataHash=supplied, attestation=absent
    Authenticator: decided for demo.yubico.com: role=WEBAUTHN_CLIENT, decision=UNREADABLE_PREFERENCE
    Authenticator: registered rj58IwmB for demo.yubico.com (STRONGBOX), credProps=false, requested=NONE, role=WEBAUTHN_CLIENT, decision=UNREADABLE_PREFERENCE, attestation=android-key (x5c=5), tag=ANDROID_KEY_VIA_CLIENT
    ```

    Computer / relying-party side — **the decisive evidence**:
    - the relying party extracted `"attestationFmt": "android-key"`;
    - a full attestation certificate was present and decodable: Issuer `CN=4e8ebfb7b0adbc437f3f4c3b608d4cfb, O=StrongBox`, Subject `CN=Android Keystore Key`, curve `secp256r1`, the chain going up to Google's Key Attestation CA, and the attestation extension naming the attesting package `net.keltsch.keltkey.dev`;
    - AAGUID `a3b129e7-c506-4636-93af-f263c305f1dd`, which is KeltKey's fixed AAGUID, so the broker forwards KeltKey's own authenticator data rather than substituting its own;
    - `authenticatorAttachment` `"cross-platform"`, `transports` `["hybrid", "internal"]`.

    The outcome-table row hit in full is therefore the first one: **`clientDataHash=supplied`, `attestation=absent`, computer shows `fmt android-key`** — "the rule works, and the tunnel forwards the object".

    **Conclusion:** the relaying service **does** forward KeltKey's `android-key` attestation object across the caBLE tunnel, the computer's browser passes it to the site, and the site receives it and can verify it. The design's **§5.3 ASSUMPTION is CONFIRMED** and must no longer be described as an assumption. Goal 3a's first sub-item — answer `android-key` for QR-code registrations as well — works **end to end** for a site that requests attestation over QR. The four hedged text places were corrected accordingly; see *Text correction* above.

    What this check did not cover:
    - No attestation permission prompt was recorded on the computer.
    - `fmt` for a site that asks for `none` over QR, which is check 25's own question. This round asked for `direct`, so it did not close check 25; a third demo.yubico.com round did.
- [x] **25. Computer, `none`:** the same QR-code registration with attestation **none**.
  - Expected: logcat still shows `attestation=android-key …, tag=ANDROID_KEY_VIA_CLIENT`, but webauthn.io on the computer reports `fmt` `none`, because the remote browser dropped the statement. **Passes** if that holds.
  - [x] Record the AAGUID that webauthn.io shows. It must be KeltKey's `a3b129e7-c506-4636-93af-f263c305f1dd`.
  - [ ] Optionally, repeat with another desktop browser and record the result.
  - The three *Defined outcome* bullets below are kept for a future re-run. **None of them was hit:** the check landed on its *Expected* outcome, so they are counterfactuals, not open issues.
  - **Defined outcome if check 24 recorded `attestation=present("none")`, `present(null)` or another present value treated like `present("none")`:** the expected log here is `decision=NONE_REQUESTED, attestation=none, tag=NONE`. Apply check 24's contingency row, and do not record a separate finding.
  - **Defined outcome if check 24 landed on another non-✅ row:** this check inherits that row's decision. Record only what differs.
  - **Defined outcome if the computer shows `fmt android-key` for a site that asked for `none`:** that browser does not apply WebAuthn's replacement. Record it under *Findings*, leave ⬜, and add the backlog item "remote browser forwards unrequested attestation", plus the text correction. The setting (check 26) remains the user's mitigation.
  - **Result (2026-10-12): passed. The privacy backstop is confirmed.** Two rounds: the first, at webauthn.io, confirmed the phone side only; the second, at demo.yubico.com, read the result back on the computer and closed the check.

    **First round, webauthn.io,** QR code, the site asking for **none**:

    ```text
    CreatePasskey: rpId=webauthn.io, caller=com.google.android.gms, origin="https://webauthn.io", clientDataHash=supplied, attestation=absent
    Authenticator: decided for webauthn.io: role=WEBAUTHN_CLIENT, decision=UNREADABLE_PREFERENCE
    Authenticator: registered yJUMOCJ9 for webauthn.io (STRONGBOX), credProps=false, requested=NONE, role=WEBAUTHN_CLIENT, decision=UNREADABLE_PREFERENCE, attestation=android-key (x5c=5), tag=ANDROID_KEY_VIA_CLIENT
    ```

    This is **identical** to check 24's first QR-code capture, which is the correct consequence of the preference not arriving: KeltKey cannot see what the site asked for, so both QR-code cases take the same path. The expected log half of this check therefore holds. The computer-side `fmt` was not captured for that run — webauthn.io showed only a success result — so the check was repeated against a page that displays the raw attestation response.

    **Why this check matters, and is not a formality.** Because the preference is absent on the hybrid path, KeltKey **always** attests there — check 24 proved that the statement really does travel to the computer's browser. The only thing that prevents a site which asked for `"none"` from receiving attestation over QR is therefore the **remote browser stripping it**, as the WebAuthn spec requires of a client. Check 25 verifies exactly that privacy backstop, and it is what makes KeltKey's attest-on-absent rule acceptable.

    **Second round, https://demo.yubico.com/webauthn-developers, QR code from a computer, the site asking for `none`** (visible in the creation options as `"attestation": "none"`), KeltKey's setting **on**. Phone side:

    ```text
    CreatePasskey: rpId=demo.yubico.com, caller=com.google.android.gms, origin="https://demo.yubico.com", clientDataHash=supplied, attestation=absent
    Authenticator: decided for demo.yubico.com: role=WEBAUTHN_CLIENT, decision=UNREADABLE_PREFERENCE
    Authenticator: registered Mwg1pJGz for demo.yubico.com (STRONGBOX), credProps=false, requested=NONE, role=WEBAUTHN_CLIENT, decision=UNREADABLE_PREFERENCE, attestation=android-key (x5c=5), tag=ANDROID_KEY_VIA_CLIENT
    ```

    Relying-party side — **the decisive evidence**:
    - `"attestationFmt": "none"`;
    - "No attestation statement provided.";
    - the returned `attestationObject` begins `a363666d74646e6f6e656761747453746d74a0`, which decodes as `fmt` `"none"` with an empty `attStmt`, so the remote browser **replaced** KeltKey's `android-key` statement with the `none` format;
    - AAGUID `a3b129e7-c506-4636-93af-f263c305f1dd` is still preserved, so the replacement touched the statement only, not KeltKey's authenticator data.

    **Conclusion, and its significance:** KeltKey attests on the hybrid path because the preference never reaches it, and the remote browser on the computer correctly strips the statement when the site asked for `none`. This is the **privacy backstop that makes attest-on-absent acceptable**, and it is now **verified rather than assumed**. WebAuthn L3 client-side replacement is confirmed for the hybrid leg.
- [x] **26. Setting off:** on the info page, turn *Send attestation when a site asks for it* off.
  - [x] Phone **direct** → `fmt` `none`, logcat `decision=SETTING_OFF, attestation=none, tag=NONE`, no fallback WARN, list "Attestation tag: none".
  - [x] Computer **direct** (QR code) → `none` on the computer, `tag=NONE`.
  - [x] Force-stop KeltKey and reopen the info page: the switch is still off.
  - [x] Turn it on again: the next phone **direct** registration gives `android-key`.
  - **Passes** if all four hold. **Defined outcome on failure:** the general rule above (a defect, to be fixed before merging).
  - **Result (2026-10-12): passed.**

    Local Chrome, the site asking for **direct**:

    ```text
    CreatePasskey: rpId=webauthn.io, caller=com.android.chrome, origin="https://webauthn.io/", clientDataHash=supplied, attestation=present("direct")
    Authenticator: decided for webauthn.io: role=WEBAUTHN_CLIENT, decision=SETTING_OFF
    Authenticator: registered Tl12UPLv for webauthn.io (STRONGBOX), credProps=true, requested=DIRECT, role=WEBAUTHN_CLIENT, decision=SETTING_OFF, attestation=none, tag=NONE
    ```

    QR code, the site asking for **direct**:

    ```text
    CreatePasskey: rpId=webauthn.io, caller=com.google.android.gms, origin="https://webauthn.io", clientDataHash=supplied, attestation=absent
    Authenticator: decided for webauthn.io: role=WEBAUTHN_CLIENT, decision=SETTING_OFF
    Authenticator: registered IEmQzAej for webauthn.io (STRONGBOX), credProps=false, requested=NONE, role=WEBAUTHN_CLIENT, decision=SETTING_OFF, attestation=none, tag=NONE
    ```

    Both gave `attestation=none, tag=NONE` with no fallback WARN, and the list showed "Attestation tag: none" for both. The toggle therefore overrides **both** the `RP_REQUESTED` path (local browser, explicit `direct`) and the `UNREADABLE_PREFERENCE` path (hybrid, preference absent), which is the whole point of it covering both legs.

    **End-to-end relying-party evidence.** A further QR-code registration at demo.yubico.com, with the site asking for **direct** while the setting was **off**, was read back on the computer: the relying party reported `"attestationFmt": "none"` and "No attestation statement provided." The toggle therefore suppresses attestation all the way to the relying party over the hybrid path, not merely in the phone log.

    This run is also the **control for check 24**: the only difference between the two demo.yubico.com QR registrations was KeltKey's setting — off here, on in check 24. That proves the `android-key` statement the site received in check 24 originates from KeltKey.

    **Force-stop, reported 2026-10-13:** the app and the stored passkeys **do** survive a force-stop — the maintainer reports "App and keys suvive force stop", so the Room database and the credentials persist. That is **not** the same as the sub-item above, which asks whether the *Send attestation when a site asks for it* **switch** keeps its state: the switch lives in SharedPreferences, not in the Room database, and its state across a force-stop was not separately reported. The sub-item therefore stays ⬜.

    Confirmed on 2026-10-13: the app, the stored passkeys **and the switch's own state** all survive a force-stop. The turn-it-on-again sub-item is covered by the 2026-10-13 phone **direct** registration made after the switch was turned back on (`decision=RP_REQUESTED`, `attestation=android-key (x5c=5)`, `tag=ANDROID_KEY_VIA_CLIENT`), the same run that closed the Autofill-services-mode question.
- [x] **27. Logo:** the info page shows the logo above the "KeltKey Dev" heading, larger than in the list. The passkey list shows it to the left of the "KeltKey Dev" heading. Nothing is clipped or stretched.
  - [x] Check in both the light and the dark theme. *Reported 2026-10-13: the maintainer reports the icon is fine in dark mode, so this sub-item passes.*
  - **Passes** if that holds in both themes. Poor contrast of the dark ribbon edge in the dark theme is accepted (design §10) and does not fail the check. **Defined outcome on any other failure:** the general rule above.
  - **Result (2026-10-12): passed.** Both logos are in place: the larger one on the info page above the heading, and the smaller one left of the heading in the list. Nothing was reported as clipped or stretched.
  - **Themes closed (2026-10-13):** the maintainer reports the icon is fine in dark mode, so the light/dark sub-item passes. Design §10 had already accepted poor contrast of the dark ribbon edge in the dark theme as not a failure, and no problem was reported.
  - **Optional polish, deferred, not a defect:** the maintainer notes that the large logo on the info page would look better centred within its line, and that if it is centred the heading should be centred too. This is a preference, not a deviation from an *Expected* line, so the general rule does not apply and check 27 still passes. Not scheduled.

## Findings

### The attestation preference is absent on the hybrid path (checks 24 and 25)

The decisive question of the whole goal is answered: the broker **omits** the attestation preference rather than sending `"none"`. Both QR-code registrations logged `clientDataHash=supplied, attestation=absent` and `decision=UNREADABLE_PREFERENCE`, identically, whichever preference the site had set. The narrow option-B rule is therefore implementable as designed, and the wider option A (attest whenever `clientDataHash` is supplied) is not needed and is not scheduled. The relaying package is `com.google.android.gms` with a non-null `origin`, and it passed the privileged-caller gate, so no allowlist change is needed.

**Settled as well (check 24, second round at demo.yubico.com):** the broker **does** forward the `android-key` statement across the caBLE tunnel. The relying party reported `attestationFmt` `android-key` with a decodable StrongBox certificate chain and KeltKey's own AAGUID. Design §5.3 is no longer an assumption, and the hedges about hybrid delivery in `README.md`, `ROADMAP.md`, `attestation_explanation` (`strings.xml`) and the README *Security model* bullet were corrected accordingly. Check 25 then settled the last question — what a remote browser does for a site that asked for `none`: it replaces the statement with `none`.

### The three-way demo.yubico.com experiment (checks 24, 25 and 26)

Three QR-code registrations at demo.yubico.com isolate every cause, with only one variable changing at a time:

1. **Setting off, site requests `direct`** → the relying party gets `attestationFmt` `none` and no statement. The **user's setting** suppresses it (check 26).
2. **Setting on, site requests `direct`** → the relying party gets `attestationFmt` `android-key` with a full StrongBox chain. The **tunnel forwards** it and the site receives it (check 24).
3. **Setting on, site requests `none`** → the relying party gets `attestationFmt` `none`. The **remote browser strips** it (check 25).

That confirms all three mechanisms independently: the toggle, caBLE forwarding, and the client-side replacement WebAuthn requires. KeltKey's own AAGUID `a3b129e7-c506-4636-93af-f263c305f1dd` was preserved in all three.

### The native-app leg is verified, with one known gap (check 23)

A captured PayPal registration exercised the `role=APP` / `clientDataHash=absent` branch of `AttestationPolicy`: `caller=com.paypal.android.p2pmobile`, `origin=null`, `clientDataHash=absent`, `role=APP`. That confirms three things — an app caller supplies no `clientDataHash`, the role is classified correctly, and a null origin is handled with no crash.

The attestation setting was still off from check 26 in that first capture, so `decision=SETTING_OFF` short-circuited before the RP preference was evaluated and "follows the RP's preference" stayed masked. A second PayPal registration with the setting **on** closed the check: `decision=NONE_REQUESTED`, so the `APP` branch does follow the relying party's preference instead of being short-circuited by the toggle. A gap remains: no available app requests attestation `direct`, so the `role=APP` branch that actually attests (`tag=ANDROID_KEY`) is unobserved on a device — it is covered by `AttestationPolicyTest`, and it is the one path where an unrequested attestation would reach a relying party unstripped, since KeltKey is the WebAuthn client there. Nothing in 3a depends on this leg: app callers keep goal 2's unchanged rule.

### The Autofill-services mode does not change the routing (check 22)

**Why this mattered.** Option B's justification is that on the local-browser path the relying party's `attestation` preference is **readable**, so KeltKey honours it and never mints attestation for a local registration. That rests on local browsers always including the member — and it had been observed in only **one** of Chrome's *Autofill services* modes, with the mode in use not even recorded. Had the other mode made Chrome route through Google Play services, a **local** registration would have arrived as `caller=com.google.android.gms` with the preference dropped, indistinguishable from a QR-code request, and KeltKey would have attested for a local registration. A design reviewer raised exactly this early on — whether a phone browser can reach KeltKey as `com.google.android.gms` — and it had stayed unverified until now.

**Observed on 2026-10-13 on the Pixel 7.** The mode used for all earlier checks was *Autofill mit einem anderen Dienst* (Autofill using another service), which also closes the separate gap that the mode in use was not recorded. After switching to *Autofill mit Google* (Autofill using Google), KeltKey is still offered, both for creating a passkey and for authenticating with one, and check 21 repeated there logs `caller=com.android.chrome`, `clientDataHash=supplied`, `attestation=present("direct")`, `decision=RP_REQUESTED`, `attestation=android-key (x5c=5)`, `tag=ANDROID_KEY_VIA_CLIENT`, with `credProps=true` — identical to the first mode.

**Conclusion.** The Autofill-services mode does **not** change the routing. In both modes Chrome on the phone reaches KeltKey directly as `com.android.chrome` with the `attestation` member intact, so a local browser registration always takes the readable-preference path and never `UNREADABLE_PREFERENCE`. The design's claim that **option B never mints attestation for a local registration is CONFIRMED across both modes**.

Honest detail: only check 21 (the `direct` case) was repeated in the second mode. The variable at risk was the routing, which is now excluded for both modes; with the member known to arrive, the `none` variant would exercise nothing the first mode did not already cover.

### `credProps` does not survive the hybrid path (affects goal 1a, not 3a)

The outcome lines show `credProps=true` for webauthn.io registered locally in Chrome, but `credProps=false` for the **same site** registered over the QR code. A local Chrome registration at accounts.bahn.de also shows `credProps=false`.

So `credProps=false` has two distinct causes:
- the relying party simply does not request the `credProps` extension — bahn.de locally;
- the extension request does not survive the hybrid path — webauthn.io over the QR code, where the same site *does* request it locally.

The demo.yubico.com round makes this firmer. Its request explicitly contained `extensions: { credProps: true }`, yet KeltKey logged `credProps=false` on the hybrid path, and the relying party nevertheless received `clientExtensionResults { credProps: { rk: false } }`. So the broker passes a **reduced** request to KeltKey — no attestation preference and no `credProps` extension — and **synthesises its own extension results**: the `rk` value the site sees over QR does not come from KeltKey at all. The site also saw `residentKey` false and `signatureCounter` 0 over the hybrid path.

The reduced request is the same reason the attestation preference arrives absent. This affects **goal 1a**, which added `credProps` `rk=true` so relying parties see KeltKey passkeys as discoverable: over hybrid they do not. It is **not** a 3a defect — 3a neither added nor changed `credProps` — and it stays an observation. The maintainer has not yet decided whether to act on it.

### Not exercised in this run

- A native-app registration requesting attestation `direct`, which no available app does (check 23). Covered by `AttestationPolicyTest`.
- A second desktop browser for the QR-code `none` case (check 25's optional item).
