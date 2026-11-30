# Downloads through OkHttp: device checklist

Checks of the icon, picture and app-list downloads through OkHttp ([design](design.md)). They are `TESTS.md` checks
**305–311**. The emulator cannot create passkeys or TOTP keys, so all of them need a real phone and are the
maintainer's.

**Result:** 305–309 and 311 passed on 2026-11-30 on the maintainer's phone, with the dev build with logging. Check
310 (behind an HTTP proxy) was not run: the maintainer skipped it.

**Prerequisites.**

- The dev build with logging (`app.keltkey.dev-logging.apk`).
- Filter the log on `KeltKey` (`adb logcat -s KeltKey`).
- For 306 and 308: the host names `192-168-1-1.nip.io`, `10-0-0-1.nip.io` and `127-0-0-1.nip.io` resolve to the
  private address in their name. If the log shows `UnknownHostException` instead, the router's DNS-rebind protection
  blocked the answer: repeat on mobile data, or with Private DNS set to `dns.google`.

- [x] **305 — Normal icons still download.** Tap the icon of passkeys or codes for webauthn.io, github.com,
  accounts.bahn.de (redirects to `www.bahn.de:443`), login.microsoft.com (icon linked from another site) and
  oraclecloud.com. **Expected:** each icon appears as before, and the log has a `Favicon refresh: ‹host› from …` line.
  **Result:** passed 2026-11-30 (maintainer's phone).
- [x] **306 — Private hosts are refused.** Give a TOTP code the domain `192-168-1-1.nip.io`, then `10-0-0-1.nip.io`,
  then `127-0-0-1.nip.io`, and tap its icon each time. **Expected:** the spinner ends, no icon appears and no message
  is shown. The log reads `none for …: … PrivateAddress`. **Result:** passed 2026-11-30 (maintainer's phone).
- [x] **307 — A port other than 443 is ignored.** Run
  `adb shell am start -a android.intent.action.VIEW -d 'otpauth://totp/Test:me?secret=JBSWY3DPEHPK3PXP&issuer=example.com&image=https%3A%2F%2Fwww.example.com%3A8443%2Flogo.png'`
  and save the code. **Expected:** *Code saved* offers no picture download, only the domain and icon of
  `example.com`. **Result:** passed 2026-11-30 (maintainer's phone).
- [x] **308 — A private `image` host is refused.** Use the link of 307 with
  `image=https%3A%2F%2F192-168-1-1.nip.io%2Flogo.png` and tick the picture download. **Expected:** no icon appears,
  and the log reads `no image from 192-168-1-1.nip.io: PrivateAddress`. **Result:** passed 2026-11-30 (maintainer's
  phone).
- [x] **309 — App checks still work.** Sign in with a KeltKey passkey in an app (not a browser) that supports
  passkeys. To see the question again, first reset the checks in Settings, *App checks*. **Expected:** *Download the
  app list of ‹site›?* appears. After *Allow*, the passkey flow continues as before, and the log has
  `DAL: ‹package› linked to ‹site›`. **Result:** passed 2026-11-30 (maintainer's phone).
- [ ] **310 — Behind an HTTP proxy.** Set an HTTP proxy on the Wi-Fi network (*Proxy: Manual*, or a PAC URL), then
  repeat 305 and 309. **Expected:** the icons and the app check work. The proxy's log shows `CONNECT webauthn.io:443`
  with the host name, not an IP address. Optional: tap the icon of the `192-168-1-1.nip.io` code of 306. KeltKey
  does not refuse it itself; the proxy's log shows `CONNECT 192-168-1-1.nip.io:443`, and the result depends on the
  proxy's rules (M4). **Result:** not run (skipped by the maintainer).
- [x] **311 — Offline still fails as before.** In airplane mode, tap an icon. **Expected:** the download fails with
  no message, and the log shows `UnknownHostException`. **Result:** passed 2026-11-30 (maintainer's phone).
