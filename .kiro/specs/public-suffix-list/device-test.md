# Refuse an rpId that is a public suffix: device checklist

Checks of the public-suffix rule and the license entry ([design](design.md)). They are `TESTS.md` checks
**312–317**. The emulator cannot create passkeys or TOTP keys, so checks 312–316 need a real phone and are the
maintainer's. Check 317 runs on a computer, in the repository.

**Result:** 312, 313, 314 and 316 passed on 2026-11-30 on the maintainer's phone, with the dev build with logging.
315 was not run (no GitHub Pages site with a WebAuthn test page); 317 (optional) was not run.

**Prerequisites.**

- The dev build with logging (`app.keltkey.dev-logging.apk`) of this change, with KeltKey turned on as a passkey
  service.

- [x] **312 — Registering and signing in still work.** In Chrome on webauthn.io, register a passkey with KeltKey,
  then sign in with it. **Expected:** both work as before, and the passkey sheet appears as quickly as before (the
  first use reads the list). **Result:** passed 2026-11-30 (maintainer's phone).
- [x] **313 — An older passkey still works.** Sign in on a real site with a passkey created before this build.
  **Expected:** the passkey is offered and the sign-in works. **Result:** passed 2026-11-30 (maintainer's phone).
- [x] **314 — Signing in in an app still works.** Sign in with a KeltKey passkey in an app that uses passkeys (the
  app check). **Expected:** the sign-in works as before. **Result:** passed 2026-11-30 (maintainer's phone).
- [ ] **315 — A name below a private-section suffix.** Only with a GitHub Pages site (`‹you›.github.io`) that has a
  WebAuthn test page: register a passkey there with the rpId `‹you›.github.io`. **Expected:** the registration works,
  because a name below a suffix of the private section is registrable. **Result:** not run (no such site).
- [x] **316 — The license entry.** Open the Info page, *KeltKey* tab, *Open-source licenses*. **Expected:** the text
  "Mozilla Public License 2.0" is shown once, and *Included components* lists "Public Suffix List" with "Mozilla Public
  License 2.0". **Result:** passed 2026-11-30 (maintainer's phone).
- [ ] **317 — The pinned copy against publicsuffix.org (optional).** Download the list from publicsuffix.org with the
  command in `TECHNICAL.md` *Updating the Public Suffix List* and compare it with `git diff`. **Expected:** any
  difference is a normal list update: the pinned copy came from the upstream repository's copy on GitHub (T1).
  **Result:** not run yet.
