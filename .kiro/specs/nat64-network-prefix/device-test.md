# The network's NAT64 prefixes in the address rule: device checklist

The check of how Android's resolver reports an empty `ipv4only.arpa` answer ([design §8.1](design.md#81-emulator-check-432-t12),
T12). It is `TESTS.md` check **432**. It runs on an emulator, by hand, before the merge.

**Result:** not run yet.

**Prerequisites.**

- An emulator of API 34 or newer with the insecure test build with logging of this change, set up as in
  `TECHNICAL.md` *Emulator* (screen lock, fingerprint, past the red notice), no proxy set, and
  `adb logcat -s KeltKey` running.
- On the computer that runs the emulator, `dig AAAA ipv4only.arpa` shows `status: NOERROR` and no answer section.
  If it shows anything else, the computer's DNS does not give the empty answer this check needs; use another network.

- [ ] **432 — A picture download works on a network without DNS64.** Run
  `adb shell am start -a android.intent.action.VIEW -d 'otpauth://totp/Check432:a?secret=JBSWY3DPEHPK3PXP&issuer=Check432&image=https%3A%2F%2Fwww.google.com%2Ffavicon.ico'`,
  save the code, tick only the picture download in *Code saved* and tap *Download*. **Expected:** the picture
  appears on the code, and the log reads `Icon offer: image from www.google.com, …`. **Failure:** the log reads
  `Icon offer: no image from www.google.com: Nat64UnknownException`; then Android reports the empty answer in a way
  the design treats as a failure (U2), every download without a proxy on such a network would fail, and the change
  is not merged until the maintainer has decided. Any other reason in that line is a different fault and is
  recorded as it is. **Result:** _pending._
