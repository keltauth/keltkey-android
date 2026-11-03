# Setup step, Settings tab and Info tabs: real-device checklist

Manual checks for the screen-lock gate, the setup step, the start view, the Settings tab, the Info tabs, the StrongBox switches, the product name and the dark splash screen ([design](design.md)). They are README maintainer checks **170–194**, with the same numbers and titles. Run them on a Pixel 7 (Android 14 or later) with the debug build `net.keltsch.keltkey.dev` (app name "KeltKey Dev").

**Result:** not run yet.

**Why a device is needed.** The unit tests pin the navigation and StrongBox rules. Only a device shows the real screen-lock state, Android's provider status, the returns from Android's settings, the splash screen, the system passkey sheet, TalkBack, the layouts and an upgrade install.

**Prerequisites.** `adb`; the build environment of `keltkey-build-env.md` for `./gradlew --no-daemon installDebug`; `oathtool` for code values. "Turn KeltKey on / off" means *KeltKey Dev* under *Settings › Passwords, passkeys & accounts › Additional services*. A fresh start is `adb shell am force-stop net.keltsch.keltkey.dev`, then opening KeltKey from the launcher. Stored settings are read with `adb shell run-as net.keltsch.keltkey.dev cat shared_prefs/app_settings.xml` and `… shared_prefs/totp_settings.xml`; log lines with `adb logcat -s KeltKey`. **Check 194 runs first**, on the KeltKey Dev install that exists before this change. **Checks 170–172 remove the screen lock**: Android then destroys every key that needs the lock, of every app on the phone, KeltKey Dev's included; run them after the other checks, or on a phone whose keys may be lost.

**General rule:** any deviation from an *Expected* line is a defect of this change; leave the check ⬜ and record it under *Findings*.

## Checks

- [ ] **170. Screen-lock gate on a fresh install** — remove the phone's screen lock, uninstall KeltKey Dev, `installDebug`, open KeltKey; press back; open it again.
  *Expected:* only the screen-lock gate: logo and "KeltKey Dev", the heading *Screen lock needed*, the text that KeltKey stores all keys in the phone's StrongBox or TEE and that they require a screen lock, and *Set screen lock*; no red note, no Welcome page, no navigation bar. Back leaves the app; reopening shows the gate again.

- [ ] **171. Setting the screen lock from the gate** — on the gate tap *Set screen lock*; return without setting a lock; tap it again, set a PIN and return.
  *Expected:* the button opens Android's screen-lock picker. After the first return the gate is still shown; after the second the Welcome page follows without a tap. `adb logcat -s KeltKey` shows `MainActivity: screen lock set`.

- [ ] **172. Keys destroyed by removing the lock** — with at least one passkey or code stored and setup done, remove the screen lock in Android's settings and return to KeltKey; then set a lock again and return.
  *Expected:* the gate with the red note *Keys destroyed*: Android destroyed all KeltKey keys, so existing KeltKey passkeys and TOTP codes no longer work. After setting the lock, the start view opens; the stored entries are shown as broken.

- [ ] **173. Splash screen in both themes** — with the dark theme, force-stop and open KeltKey; repeat with the light theme.
  *Expected:* in the dark theme the splash screen's background is black around the logo; in the light theme it looks as before this change.

- [ ] **174. Setup step after the Welcome page** — uninstall, `installDebug`, make sure KeltKey Dev is turned off and a screen lock is set, open KeltKey, tick the box and tap *Continue*.
  *Expected:* the setup step: logo and "KeltKey Dev", the heading *Setup*, the intro "Turn on KeltKey as a passkey provider …", "KeltKey is turned off", the two steps with "Turn on KeltKey Dev under Additional services", *Open passkey settings* and both hints, all expanded. No back arrow, no skip, no navigation bar. `provider_setup_done` is not in `app_settings.xml`.

- [ ] **175. No way past the setup step** — on the setup step, press system back; open KeltKey again; rotate the phone; force-stop and open it again.
  *Expected:* back leaves the app; every reopening, the rotation and the fresh start show the setup step again.

- [ ] **176. Finishing setup** — on the setup step tap *Open passkey settings*, turn KeltKey Dev on, return.
  *Expected:* the *Passkeys* tab, without a tap, never the Info page; `provider_setup_done` is `true`; the log shows `MainActivity: provider setup done`. Back leaves the app.

- [ ] **177. Start once set up** — force-stop and open KeltKey, with KeltKey Dev turned on, then with it turned off.
  *Expected:* the *Passkeys* tab both times (the default start view), never the setup step, the Info page or the Settings tab.

- [ ] **178. Tabs and one top bar** — switch between the tabs; with a search text and an expanded *Recently deleted* on both lists, switch tabs, open Info and rotate.
  *Expected:* the bar shows *Passkeys*, *Codes*, *Settings* in that order on all three tabs; each tab has the same top bar with the logo, "KeltKey Dev" and (i); (i) opens the Info page directly, never a menu. Search texts and expansions survive the tab switches, Info and the rotation.

- [ ] **179. Info tabs** — open (i) from *Passkeys*, from *Codes* and from *Settings*; on the Info page switch tabs, scroll, expand sections, rotate; then go back.
  *Expected:* the tabs read *Passkeys*, *Codes* in that order; the page opens on *Passkeys*, *Codes* and *Passkeys* respectively. *Passkeys* shows logo and "KeltKey Dev", the intro "KeltKey keeps passkeys, which let you sign in to sites without a password. … This protects it from theft: …", *Creating a passkey* with "Save another way → KeltKey Dev", the collapsed computer section and the collapsed red Warning; *Codes* shows logo and "KeltKey Dev", the intro "KeltKey keeps TOTP codes, … if they are turned on in Settings. …", *Adding a code* and the collapsed red Warning. Neither intro says "also"; the passkeys intro does not mention codes. The logo scrolls away with the content. Both tabs end with *Show passkeys* above *Show codes*, which open that tab. No Setup, no Attestation, no automatic scrolling. Each tab keeps its own position and expansion, also across the rotation. Back returns to the tab (i) was tapped on.

- [ ] **180. Settings tab: layout and Passkey provider** — with KeltKey Dev turned on, open *Settings*; expand and collapse each explanation; with the provider explanation and the TOTP subsection expanded, rotate, switch to *Passkeys* and back, open (i) and go back, then force-stop and open KeltKey; turn KeltKey Dev off, return, look at *Passkey provider* again.
  *Expected:* three sections in this order: *Passkey provider*, *Attestation*, *TOTP codes*, each with its heading, a collapsed *Explanation* row, then its control. Turned on: a check-circle icon in the theme's primary colour with "KeltKey is turned on" and no button. The provider explanation shows the two steps (with "KeltKey Dev" in step 2) and both hints. Turned off: "KeltKey is turned off" and *Open passkey settings*. No card on the Settings tab. The rotation, the tab switch and the Info round trip keep the expansions; the fresh start collapses them.

- [ ] **181. Settings tab: Attestation** — expand the Attestation explanation; toggle the switch by tapping its label and by tapping the switch; with it off, register on webauthn.io and look at the new passkey's tag.
  *Expected:* the explanation shows both attestation paragraphs, naming "KeltKey"; both taps toggle the switch; the new passkey is tagged *none*.

- [ ] **182. Turning TOTP codes off and on** — with codes stored, turn *Enable TOTP codes in KeltKey* off; look at the bar, the Info page and the TOTP subsection; turn it on again and show a code.
  *Expected:* off: the bar reads *Passkeys*, *Settings*; the Info page still has the *Codes* tab but no *Show codes*; the expanded subsection shows the three StrongBox switches and the start-view control disabled. `totp_enabled` is `false` in `app_settings.xml`. On again: the *Codes* tab is back with every code unchanged, and a code still matches `oathtool`.

- [ ] **183. Shares and links while TOTP codes are off** — with TOTP codes off and the start view *Passkeys*, force-stop KeltKey Dev, then share a QR code picture to KeltKey Dev; force-stop again and tap an `otpauth://` link; force-stop again and tap an `otpauth-migration://` link.
  *Expected:* each time KeltKey opens on its start view (*Passkeys*) and adds nothing; no result or check screen. The log shows `Receive: dropped (TOTP codes turned off)` for each.

- [ ] **184. Start view** — set the start view to *Codes*, force-stop and open KeltKey; turn TOTP codes off, force-stop and open it; turn them on again and set *Passkeys*.
  *Expected:* the segmented button shows *Passkeys | Codes* with *Passkeys* selected after installation. With *Codes*, the fresh start opens *Codes*; with TOTP codes off it opens *Passkeys*; `start_view` in `app_settings.xml` follows the choice.

- [ ] **185. StrongBox switches by hand** — expand the TOTP subsection; turn *Use StrongBox for SHA-1* off and add a SHA-1 code; turn it on and add another.
  *Expected:* all three switches are shown and on after installation. With SHA-1 off, the check screen shows the TEE key's code first (no *Code rejected, retry*), and the saved code's pill reads *TEE*; with it on again, the next SHA-1 code starts with the StrongBox key. Existing codes keep their security level throughout.

- [ ] **186. Automatic switch-off after three rejections** — add three SHA-1 codes and tap *Code rejected, retry* on each StrongBox code; look at the check screen after the third, then at *Settings*; turn the switch on again.
  *Expected:* no dialog at any point. After the third rejection the check screen shows a panel below its hint: codes from StrongBox were rejected three times in a row for SHA-1, KeltKey no longer tries StrongBox for new SHA-1 codes and it can be turned on again in Settings; the TEE code's prompt follows by itself. *Use StrongBox for SHA-1* is off; the log shows `TotpSettings: StrongBox for SHA1 off (rejected three times)`. Turned on again, the next SHA-1 code starts with the StrongBox key.

- [ ] **187. Direct StrongBox import failure** — not producible on a Pixel 7: its StrongBox accepts every TOTP import, and the import cannot be made to fail on demand. If a phone's StrongBox rejects an import: the check screen opens on the TEE key with a panel that StrongBox failed for the algorithm and that KeltKey no longer tries StrongBox for it, and the switch is off on the Settings tab.

- [ ] **188. Badge and card** — after 176, turn KeltKey Dev off and return to KeltKey.
  *Expected:* a red dot on the *Settings* item on all three tabs; on *Passkeys* and *Codes* a red card above the list saying KeltKey is turned off as a passkey provider, with *Show settings* and a close button; no card on *Settings*. *Show settings* opens the Settings tab, which shows "KeltKey is turned off".

- [ ] **189. Dismissing the card** — close the card on *Passkeys*; switch to *Codes*; rotate; open Info and go back; then force-stop and open KeltKey.
  *Expected:* the card is gone on both lists, also after the rotation and the Info round trip, while the badge stays; after the fresh start the card is back.

- [ ] **190. Back on** — with the badge and card shown, turn KeltKey Dev on and return.
  *Expected:* the badge and the card disappear; *Settings* shows the check-circle with "KeltKey is turned on".

- [ ] **191. TalkBack** — with TalkBack on and KeltKey Dev turned off after setup, move through the navigation bar, the card, the Info tabs, the Settings tab and the screen-lock gate (if 170–172 are run).
  *Expected:* the Settings item reads "Settings" with "KeltKey is turned off" and its selection state; the close button reads "Dismiss"; the Info tabs read as tabs "Passkeys" and "Codes" with their selection state; each *Explanation* row reads its collapsed or expanded state and "show" / "hide"; every switch row is one element with its state; the segmented buttons read their selection; the headings of the gate, the setup step and the Settings tab are announced as headings.

- [ ] **192. Unknown status before setup** — not producible on Android 17, as G1g check 82: the status query does not fail on demand. If a phone answers with an unknown status: after acceptance the setup step shows "Status unknown" and no *Continue*; after *Open passkey settings* and returning, *Continue* appears and leads to the start view, and a later fresh start with the status still unknown opens the start view without badge or card.

- [ ] **193. Product name and app name** — look at the launcher, the top bars, the large headers, the system passkey sheet on webauthn.io (*Save another way*), Android's *Additional services* list, and the running texts (status lines, the card, the Welcome statement and warning, the intros, the attestation texts, the setup intro, the Settings texts, an *Attested* pill's explanation).
  *Expected:* "KeltKey Dev" in the launcher, every top bar, every large header, the system sheet's KeltKey entry, *Additional services*, and the texts quoting them ("Save another way → KeltKey Dev", "Turn on KeltKey Dev under Additional services", "choose KeltKey Dev"); "KeltKey" in every other text.

- [ ] **194. Upgrade keeps the data** — run first. On the KeltKey Dev installed before this change (a build of `main` or of commit 56dc8d9), with KeltKey Dev turned on, at least one passkey and one code, attestation off, and SHA-256 stopped (three *Code rejected, retry* on SHA-256 StrongBox codes, then *Stop using StrongBox for SHA-256*), note the list; then `adb install -r` the new debug APK, signed with the same key, and open KeltKey.
  *Expected:* the install succeeds as an update of `net.keltsch.keltkey.dev`, without uninstalling. KeltKey asks once for the Welcome acceptance (its condition text now names "KeltKey"), then opens the start view without the setup step. Every passkey and code is listed with its name and security level; a code matches `oathtool`; a passkey signs in on webauthn.io; attestation is still off; *Use StrongBox for SHA-256* is off and the other two are on.

## Findings

None yet.
