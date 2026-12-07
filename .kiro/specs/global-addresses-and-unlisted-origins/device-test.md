# Globally reachable addresses and browsers not on the list: device checklist

Checks of the address rule and of browsers that are not on KeltKey's list of trusted browsers
([design](design.md)). They are `TESTS.md` checks **400–403**. The emulator cannot create or use passkeys or TOTP
keys, so all of them need a real phone and are the maintainer's. Check 401 extends `TESTS.md` check 319
(app-check-on-use) with an origin set.

**Result:** not run yet.

**Prerequisites.**

- The dev build with logging of this change, KeltKey turned on as a passkey provider, notifications allowed, and
  `adb logcat -s KeltKey` running (for 401 and 402 also `adb logcat -s KeltKeyProbe`).
- For 400: the host names `198-18-0-1.sslip.io`, `240-0-0-1.sslip.io`, `192-0-2-1.sslip.io`,
  `64-ff9b--a00-1.sslip.io` (AAAA `64:ff9b::a00:1`), `64-ff9b-1--808-808.sslip.io` (AAAA `64:ff9b:1::808:808`) and
  `64-ff9b--808-808.sslip.io` (AAAA `64:ff9b::808:808`) resolve to the address in their name. The three IPv6 names
  need a network with IPv6 (for example mobile data with IPv6): without IPv6 Android does not ask for AAAA records,
  and the log shows `UnknownHostException`. If a router's DNS-rebind protection blocks an answer, repeat on mobile
  data or with Private DNS set to `dns.google`. 400 uses a code's `image` picture, not the icon tap, because an icon
  download also tries `https://sslip.io/favicon.ico`, which is not refused.
- For 401: Android's *Notification cooldown* (Settings › Notifications, Android 15 and later) turned off, so that a
  repeated notification alerts at full volume.
- For 401 and 402: the probe test app of [design §8.2](design.md#82-the-probe-test-app-t11), built from
  `tools/test-apps/probe/`, with KeltKey's package in its first field. "Probe" is its label.
- For 401 and 402: a site A that KeltKey holds a passkey for and whose `assetlinks.json` does not name the probe (for
  example webauthn.io), and a site B that KeltKey holds no passkey for.
- For 401: run merged check 319 (app-check-on-use `device-test.md`, `TESTS.md` 319) first in the same session, with
  *Origin* empty and the rpIds A and B, and record its result there and in `TESTS.md`. Then swipe the probe's
  notification from 319 (*"Probe" wants to use passkeys for 1 site.*) away without opening it, so that 401 shows
  that a request with an origin does not post it again.
- For 403: Chrome and a passkey for webauthn.io registered in Chrome.

- [ ] **400 — Addresses that are not globally reachable are refused.** For each name ‹n› of the prerequisites, in
  this order, run
  `adb shell am start -a android.intent.action.VIEW -d 'otpauth://totp/Check400:‹n›?secret=JBSWY3DPEHPK3PXP&issuer=Check400&image=https%3A%2F%2F‹n›%2Fi.png'`,
  save the code, tick only the picture download in *Code saved* and tap *Download*. **Expected** for `198-18-0-1.sslip.io`,
  `240-0-0-1.sslip.io`, `192-0-2-1.sslip.io` and, on a network with IPv6, `64-ff9b--a00-1.sslip.io` and
  `64-ff9b-1--808-808.sslip.io`: no picture appears, no message is shown, and the log reads
  `Icon offer: no image from ‹n›: PrivateAddress`. **Expected** for `64-ff9b--808-808.sslip.io`: no picture either,
  but the `no image from` line names another reason (for example a connection or certificate error), not
  `PrivateAddress`. **Result:** _pending._
- [ ] **401 — A browser not on the list gets nothing, and the user gets a notification.** In the probe, set *Origin*
  to `https://‹A›` and the rpIds to A and B. (a) Tap *One after another*. **Expected:** `hasCredentialResults=false`
  for both, no system sheet; exactly one new notification, with sound and a pop-up over the probe, titled *KeltKey*,
  reading *KeltKey does not accept passkey requests from the browser "app.keltkey.testapp.probe", because it is not
  on KeltKey's list of trusted browsers.*, with no button; the notification *"Probe" wants to use passkeys for 1
  site.* does not come back; the log shows `Service: app.keltkey.testapp.probe set an origin but is not on the
  trusted-browser list; no entries` for each request and never the origin. (b) Tap *One after another* again.
  **Expected:** the same answers and a second notification with the same text, again with sound and a pop-up; the
  first one is still there (Android may bundle them). (c) Tap one of the notifications, then swipe it away. **Expected:** the tap
  does nothing (nothing opens and the notification stays); the swipe removes it. (d) Tap *Sign in with the sheet*. **Expected:** no system sheet appears, because no provider
  offers an entry (if Android shows a sheet anyway, it has no KeltKey entry and no account name of A); the probe shows
  `sign-in ‹A›: error …`; one more notification with the same text appears; the log shows the `not on the
  trusted-browser list` line once more. **Result:**
  _pending._
- [ ] **402 — The selection phase still refuses a browser not on the list.** In the probe, keep *Origin* at
  `https://‹A›`, set the create rpId to A and leave the excludeCredentials id empty. Tap *Create with
  excludeCredentials* and choose KeltKey in the system sheet. **Expected:** without a fingerprint or screen-lock
  prompt, KeltKey shows *KeltKey does not accept passkey requests from the browser "app.keltkey.testapp.probe",
  because it is not on KeltKey's list of trusted browsers.* with *OK*; the probe shows `create ‹A›: error …`; KeltKey's
  passkey list has no new passkey for A; no notification is posted. **Result:** _pending._
- [ ] **403 — A listed browser is unchanged.** In Chrome on webauthn.io, register a new passkey and sign in.
  **Expected:** the sheet shows the account names; the prompts read *Create passkey for webauthn.io* and *Sign in to
  webauthn.io*; there is no waiting state, no download and no notification; the log has no `not on the
  trusted-browser list` line. **Result:** _pending._
