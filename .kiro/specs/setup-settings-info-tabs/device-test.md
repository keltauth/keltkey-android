# Setup step, Settings tab and Info tabs: real-device checklist

Manual checks for the setup step, the Settings tab and the Info tabs ([design](design.md)). They are README maintainer checks **170–182**, with the same numbers and titles. Run them on a Pixel 7 (Android 14 or later) with the debug build `net.keltsch.keltkey.dev` (app name "KeltKey Dev").

**Result:** not run yet.

**Why a device is needed.** The unit tests pin the navigation rules. Only a device shows Android's real provider status, the return from Android's passkey settings, the badge and card, TalkBack and the layouts.

**Prerequisites.** `adb`; the build environment of `keltkey-build-env.md` for `./gradlew --no-daemon installDebug`. "Turn KeltKey on / off" means *KeltKey Dev* under *Settings › Passwords, passkeys & accounts › Additional services*. A fresh start is `adb shell am force-stop net.keltsch.keltkey.dev`, then opening KeltKey from the launcher. The setup flag is read with `adb shell run-as net.keltsch.keltkey.dev cat shared_prefs/app_settings.xml`.

**General rule:** any deviation from an *Expected* line is a defect of this change; leave the check ⬜ and record it under *Findings*.

## Checks

- [ ] **170. Setup step after the Welcome page** — uninstall, `installDebug`, make sure KeltKey Dev is turned off, open KeltKey, tick the box and tap *Continue*.
  *Expected:* the setup step: logo and app name, the heading *Setup*, the intro sentence, "KeltKey Dev is turned off", the two steps, *Open passkey settings* and both hints. No back arrow, no skip, no navigation bar. `provider_setup_done` is not in the file.

- [ ] **171. No way past the setup step** — on the setup step, press system back; open KeltKey again; rotate the phone; force-stop and open it again.
  *Expected:* back leaves the app; every reopening, the rotation and the fresh start show the setup step again.

- [ ] **172. Finishing setup** — on the setup step tap *Open passkey settings*, turn KeltKey Dev on, return.
  *Expected:* the Info page on its *Passkeys* tab, without a tap; `provider_setup_done` is `true`; `adb logcat -s KeltKey` shows `MainActivity: provider setup done`. Back shows *Codes*.

- [ ] **173. Start once set up** — force-stop and open KeltKey, with KeltKey Dev turned on, then with it turned off.
  *Expected:* *Codes* both times, never the setup step, the Info page or the Settings tab.

- [ ] **174. Three tabs and one top bar** — switch between *Codes*, *Passkeys* and *Settings*.
  *Expected:* the bar shows *Codes*, *Passkeys*, *Settings* in that order on all three tabs; each tab has the same top bar with logo, "KeltKey Dev" and (i). With a search text and an expanded *Recently deleted* on both lists, switching tabs, opening Info and rotating keep both.

- [ ] **175. Info tabs** — open (i) from *Codes*, from *Passkeys* and from *Settings*; on the Info page switch tabs, scroll, expand sections, rotate; then go back.
  *Expected:* the tabs read *Codes*, *Passkeys* in that order; the page opens on *Codes*, *Passkeys* and *Passkeys* respectively; *Codes* shows the codes intro, *Adding a code* and the collapsed red Warning; *Passkeys* shows intro, *Creating a passkey*, the collapsed computer section and the collapsed red Warning; both tabs end with *Show codes* and *Show passkeys*, which open that list; both Warnings show the four paragraphs, the date line and the accepted statement. There is no Setup and no Attestation, and the page never scrolls on its own. Each tab keeps its own position and expansion, also across the rotation. Back returns to the tab (i) was tapped on, also after switching Info tabs.

- [ ] **176. Settings tab** — with KeltKey Dev turned on, open *Settings*; toggle the attestation switch, register on webauthn.io, check the new passkey's tag.
  *Expected:* *Passkey provider* with "KeltKey Dev is turned on" and the setup content; *Attestation* with both paragraphs and the switch row; no *StrongBox* section and no card. The switch works by tapping its label or the switch; with it off, the new passkey is tagged *none*.

- [ ] **177. StrongBox section** — get an algorithm stopped (three *Code rejected, retry* on StrongBox codes of one algorithm, then *Stop using StrongBox for ‹algorithm›*), open *Settings*, tap *Try StrongBox again for ‹algorithm›*.
  *Expected:* the *StrongBox* section with the explanation and one button per stopped algorithm; after the tap the button is gone, and the section is gone once no algorithm is stopped. (i) on every tab opens Info directly, never a menu.

- [ ] **178. Badge and card** — after 172, turn KeltKey Dev off and return to KeltKey.
  *Expected:* a red dot on the *Settings* item on all three tabs; on *Codes* and *Passkeys* a red card above the list saying KeltKey Dev is turned off as a passkey provider, with *Show settings* and a close button; no card on *Settings*. *Show settings* opens the Settings tab, which shows "KeltKey Dev is turned off".

- [ ] **179. Dismissing the card** — close the card on *Codes*; switch to *Passkeys*; rotate; open Info and go back; then force-stop and open KeltKey.
  *Expected:* the card is gone on both lists, also after the rotation and the Info round trip, while the badge stays; after the fresh start the card is back.

- [ ] **180. Back on** — with the badge and card shown, turn KeltKey Dev on and return.
  *Expected:* the badge and the card disappear; "KeltKey Dev is turned on" on *Settings*.

- [ ] **181. TalkBack** — with TalkBack on and KeltKey Dev turned off after setup, move through the navigation bar, the card and the Info tabs.
  *Expected:* the Settings item reads "Settings" with "KeltKey Dev is turned off" and its selection state; the close button reads "Dismiss"; the Info tabs read as tabs "Passkeys" and "Codes" with their selection state; the setup step's and the Settings tab's headings are announced as headings.

- [ ] **182. Unknown status before setup** — not producible on Android 17, as G1g check 82: the status query does not fail on demand. If a phone answers with an unknown status: after acceptance the setup step shows "Status unknown" and no *Continue*; after *Open passkey settings* and returning, *Continue* appears and leads to the Info page on *Passkeys*, and a later fresh start with the status still unknown opens *Codes* without badge or card.

## Findings

None yet.
