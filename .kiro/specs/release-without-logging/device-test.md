# Builds with and without logging: device checklist

Checks of the Play build without logging and the two dev builds ([design](design.md)). They are `TESTS.md` checks
**293–298**. Checks 293–297 run on emulators in CI, each with the build it is about (T10). Check 298 needs a real
phone and is the maintainer's.

**Result:** 293–297 passed on 2026-11-27 on emulators in CI (Google Play x86_64 images, API 34 / Android 14 and
API 37 / Android 17), emulator-checks run 45960894860 on the throwaway branch `scratch/dev-builds-emulator-checks`,
head `fb8d233`, whose only change from `7a5b8a4` is the workflow file (the branch is deleted). That run built D
(`LOGGING=on assembleDev`), N (`LOGGING=off assembleDev`), both with the dev keystore as `build-apk.yml` builds them,
and R (`LOGGING=off assembleRelease`, throwaway key), so their build line reads `keltauth/keltkey-android@fb8d233`:

- D and N: `app.keltkey.dev`, "KeltKey Dev", versionCode 2, the same signer, file names
  `app.keltkey.dev-logging.apk` and `app.keltkey.dev-nolog.apk`. Their sizes (43,531,838 and 7,802,709 bytes) equal
  those of `keltkey-dev-apks` of build-apk run 45949983419.
- D is debuggable and has 1639 `android.util.Log` calls; it holds the probe text.
- N is not debuggable; `checkDevNoLogging` found 0 `Log` calls in 1 dex file; the probe text is not a string of its
  dex.
- R: `app.keltkey`, "KeltKey", not debuggable; `checkReleaseNoLogging` found 0 `Log` calls in 2 dex files.

Runs 45951225363 and 45955772983 failed on the harness only (a visibility margin, the section state read from the
title text instead of its header, a stale accessibility tree after reading event sources, empty character bounds once).
Each fix changed the workflow file, not the app.

Check 298 passed on 2026-11-27 on the maintainer's real phone, with D and N from `keltkey-dev-apks` of build-apk run
45969930510 (`LOGGING` set to `off`, head `483c9b4`).

**Prerequisites.**

- **Emulator:** a *Google Play* x86_64 system image of API 34 and of API 37, with a screen lock, as in `TECHNICAL.md`
  *Emulator*.
- APKs:
  - **R** — the Play build without logging: a release APK built with `LOGGING=off assembleRelease`,
    `APPLICATION_ID=app.keltkey` and the developer variables, signed with a throwaway key for installing
    (`apksigner sign`). Its key is on no list, so it shows the stub.
  - **D** — the dev build with logging, `app.keltkey.dev-logging.apk`, from a CI run of the branch.
  - **N** — the dev build without logging, `app.keltkey.dev-nolog.apk`, from the same CI run (`keltkey-dev-apks`).
  D and N are the same app (`app.keltkey.dev`, M26); install the one a check names with `adb install -r`.
- Clear the log before each check with `adb logcat -c`; read KeltKey's process with
  `adb logcat --pid=$(adb shell pidof <package>)`.
- "The block" means: Info page (i), *KeltKey* tab, block *Version* above *Legal*.

- [x] **293 — The build without logging writes no messages.** Install N, then run the walkthrough of check 296 with the
  log recorded for N's process from its start. **Expected:** no line with the tag `KeltKey`, not even the probe line
  "Build with diagnostic messages (version for testing and troubleshooting)" (M18), and no line from a library tag
  such as `CameraX`, `Camera2CameraImpl`, `CameraManagerGlobal` written by N's own code; record every remaining line of
  N's process with its tag (Android's own messages, M12). For comparison, the same walkthrough with D logs `KeltKey`
  lines. **Result:** passed 2026-11-27 (API 34 and API 37, run 45960894860). N's process log over its whole phase,
  from its install through the walkthrough of 296 and the checks of 294, 295 and 297 (API 34: 8 pids, 478 lines;
  API 37: 8 pids, 448 lines), has no line with the tag `KeltKey` and no probe line. A fresh start (force-stop N,
  `adb logcat -c`, start N) gave 0 `KeltKey` lines and 0 probe lines. No line comes from `CameraX`,
  `Camera2CameraImpl` or another tag of N's own code. `CameraManagerGlobal` wrote one line, "Connecting to camera
  service", which comes from Android's camera code; on API 37 `Surface` is a string of N's dex, but its messages
  ("Creating surface for consumer …") come from Android's graphics stack. The remaining tags are Android's own:
  - API 34: EGL_emulation 187, GraphicsEnvironment 48, app.keltkey.dev 45 (ART), CompatibilityChangeReporter 41,
    OpenGLRenderer 33, libEGL 24, WindowOnBackDispatcher 24, ApplicationLoaders 16, ImeTracker 16, Choreographer 10,
    nativeloader 8, Gralloc4 8, InsetsController 7, SurfaceSyncGroup 4, InputMethodManager 4, CameraManagerGlobal 1,
    AssistStructure 1, System 1.
  - API 37: HWUI 52, GraphicsEnvironment 48, app.keltkey.dev 40, CompatChangeReporter 40, WindowOnBackDispatcher 37,
    Surface 34, ImeTracker 28, InsetsController 21, GFXSTREAM 18, libc 17, nativeloader 16, ApplicationLoaders 16,
    Choreographer 16, VRI[MainActivity] 15, libprocessgroup 9, Zygote 8, DisplayManager 8, DesktopExperienceFlags 8,
    ViewRootImpl 6, VRI[CreatePasskeyActivity] 3, AssistStructure 2, ConsumerBase 2, CameraManagerGlobal 1,
    InteractionJankMonitor 1, AutofillManager 1, System 1.

  D's process log over the same walkthrough has `KeltKey` lines (API 34: 375, API 37: 22).
- [x] **294 — The block in the builds without logging.** With N, `en-US`. **Expected:** the heading "Version", then the
  build line, then "System log: no messages (normal version)", in the small grey text of the build line; the heading
  is a TalkBack heading like *Legal*. With R, `en-US`: the launcher and the top bars name it "KeltKey", the policy shows
  the stub (its key is on no release list), the block shows the same three lines, and R is not debuggable
  (`adb shell run-as app.keltkey true` fails). **Result:** passed 2026-11-27 (API 34 and API 37, run 45960894860).
  - N: the block reads `Version`, `Build: keltauth/keltkey-android@fb8d233`, `System log: no messages (normal
    version)`, directly above `Legal`. `Version` and `Legal` are heading nodes in the accessibility tree. The
    screenshot `N-en/20-block.png` shows the log line in the build line's small grey text.
  - R: "KeltKey" in the app drawer and in the main screen's top bar, and "KeltKey Dev" on neither R screen. The
    block reads the same three lines above `Legal`, and `Version` is a heading node. The section *Privacy policy*
    shows the stub "KeltKey shows its privacy policy only in versions signed by a developer it recognizes. …" and no
    policy text. `adb shell run-as app.keltkey true` fails with "run-as: package not debuggable: app.keltkey" (exit
    1), and R's badging has no `application-debuggable`.
- [x] **295 — The developer build.** Install D, `en-US`; before reading, force-stop D, clear the log and start D.
  **Expected:** D's process log holds `I KeltKey: Build with diagnostic messages (version for testing and
  troubleshooting)` once from that start (M18), and the block shows "System log: with diagnostic messages (version for
  testing and troubleshooting)". Then install N. **Expected:** the launcher, the top bars and the system passkey sheet
  name it "KeltKey Dev". In the section *Privacy policy*, *System log* holds, in this order: "Whether KeltKey writes
  messages to Android's system log depends on the version you have:", the list items "The normal version, …" and
  "Versions for testing and troubleshooting …", the paragraph "You can see which version you have on the ⟨icon⟩ Info
  page, in the section "Version" above the privacy policy: …", where ⟨icon⟩ is the filled Info icon of the top bar's
  button, on the text line directly before "Info page", and TalkBack reads nothing for it (no "(i)" and no
  "{info_icon}" text), and "Android itself also writes messages …"; *Changes* shows the implementation date. The Info
  page's top bar reads "← ⓘ Info": the filled Info icon directly before the title, in its colour and size, not
  clickable, TalkBack reads "Info" (M20). In the check paragraph "Version" is a link (TalkBack: link); with the section
  expanded and the block out of view, a tap on it scrolls the *KeltKey* tab until the block *Version* is in view, its
  heading has focus, and the section stays expanded (M19). In the German view opened with *Show German version*,
  „Version“ in the same paragraph is plain text: no link, a tap does nothing. **Result:** passed 2026-11-27 (API 34
  and API 37, run 45960894860). TalkBack was not turned on; what TalkBack reads is taken from the accessibility tree.
  - D: after force-stop, `adb logcat -c` and start, D's process log holds exactly one `I KeltKey: Build with
    diagnostic messages (version for testing and troubleshooting)` (API 34 pid 16769, API 37 pid 16281). The block
    reads `Version`, `Build: keltauth/keltkey-android@fb8d233`, `System log: with diagnostic messages (version for
    testing and troubleshooting)`, directly above `Legal`.
  - N's name: "KeltKey Dev" in the app drawer, the main screen's top bar and the Info page, and on API 37 in the
    system passkey sheet.
  - N's section: *System log* holds the five texts in order and *Changes* shows `Last updated: November 26, 2026`.
    The section shows neither "(i)" nor "{info_icon}". In the accessibility tree the check paragraph has only a space
    where the icon is. The character bounds put the icon directly before "Info page" on the same line, 10 px from its
    first letter.
  - The top bar title is a node with the text "  Info": no description, not clickable. The icon (70×74 px, as tall
    as the title's glyphs) stands left of the title.
  - The quoted "Version" carries an `AccessibilityClickableSpan`, so TalkBack reads it as a link. With the block out
    of view, a tap on it put the heading `Version` wholly in view at the top of the tab, with the block's lines below
    it. The heading node then has the focus, and the section header still has the state "expanded".
  - In the German view „Version“ has no span and no clickable node. A tap on it changed nothing: no scroll, focus or
    click event.
  - Outside the check: the only `TYPE_VIEW_FOCUSED` event after the tap comes from the app's host view, not from the
    heading node. Whether TalkBack moves its own focus to the heading (M19) needs a check with TalkBack on.
- [x] **296 — The build without logging works.** With N: accept the Welcome page, finish the setup step, open the Info
  page and its three tabs, the Settings tab, *Add code* › *Use text instead* with a test key (refused on the emulator,
  as fork-ready-builds check 289), the camera screen for adding a code, and, on API 37, a passkey registration on
  webauthn.io (refused). **Expected:** no crash and the same screens and refusals as with D; the refusal texts appear.
  **Result:** passed 2026-11-27 (API 34 and API 37, run 45960894860). With N the Welcome page was accepted; the setup
  step was passed through the provider setting on API 37 and through *Continue* on API 34. The Info page and its tabs
  KeltKey, Passkeys and Codes, the Settings tab and the camera screen of *Add code* opened. *Use text instead* with a
  test key was refused with "This code's key could only be stored outside the phone's StrongBox and TEE, so KeltKey
  rejected it.", and no code was added. On API 37 the webauthn.io registration (system sheet naming "KeltKey Dev")
  was refused with "The passkey's key could only be stored outside the phone's StrongBox and TEE, so KeltKey rejected
  it.". There was no crash and no ANR of N, D or R in their logs. D, installed fresh, showed the same screens and
  refusals.
- [x] **297 — German and right to left.** With D in `de-DE`: the block reads „Version“, „Build: …“, „Systemprotokoll:
  mit Diagnosemeldungen (Version zum Testen und zur Fehlersuche)“. With N in `de-DE`: „Systemprotokoll: keine Meldungen
  (normale Version)“, and *Systemprotokoll* in the policy holds the five German texts of design §5.1. With N in `ar`:
  the block and the section are mirrored, and the build line's repository and commit read left to right in one piece.
  With N, in `de-DE` the check paragraph reads "… auf der ⟨icon⟩ Info-Seite im Abschnitt „Version“ über der
  Datenschutzerklärung …", the icon directly before „Info-Seite“; in `ar` the icon stands directly before «المعلومات»
  in reading order (after «صفحة»), and the phrase reads «في قسم «الإصدار»». In both, the title icon stands before the
  title (in `ar` to the right of «معلومات», mirrored) and the link works as in 295. **Result:** passed 2026-11-27 (API
  34 and API 37, run 45960894860).
  - D in `de-DE`: `Version`, `Build: keltauth/keltkey-android@fb8d233`, `Systemprotokoll: mit Diagnosemeldungen
    (Version zum Testen und zur Fehlersuche)`, directly above `Rechtliches`.
  - N in `de-DE`: `Systemprotokoll: keine Meldungen (normale Version)` above `Rechtliches`. *Systemprotokoll* holds
    the five German texts in order, and *Änderungen* shows `Zuletzt aktualisiert: 26. November 2026`. The icon stands
    at the end of the line after "auf der", and „Info-Seite“ starts the next line.
  - N in `ar`: the block above `معلومات قانونية`, and the five texts of the section in order, among them «في قسم
    «الإصدار»». The block heading spans 876–1027 px and the section header ends at 985 of 1080 px, so both are
    mirrored. The build line holds `keltauth/keltkey-android@fb8d233` in one piece. The icon stands directly left of
    «المعلومات» on the same line, after «صفحة» in reading order (screenshot `N-ar/313-section.png`).
  - In both locales the section shows neither "(i)" nor "{info_icon}". The title icon stands before the title: left
    of "Info" in `de-DE`, and right of «معلومات» in `ar`. The link works as in 295: the heading is wholly in view, it
    has the focus, and the section header still reads expanded („maximiert“, «تم التوسيع»).
- [x] **298 — Install over each other** (manual, real phone, maintainer; M26). Use D and N of one CI run.
  1. Install D.
  2. Create a passkey on webauthn.io and add a TOTP code.
  3. `adb install -r` N. **Expected:** the install succeeds; passkey sign-in on webauthn.io and the code still work,
     no passkey, code or setting is lost, and the Info line reads "no messages (normal version)".
  4. `adb install -r` D again. **Expected:** the same, and the Info line reads "with diagnostic messages (version for
     testing and troubleshooting)".

  **Result:** passed 2026-11-27 (maintainer, real phone, build-apk run 45969930510): N installed over D and D over N
  again; in both directions the passkeys kept working and no passkey, code or setting was lost, and the Info line
  changed as expected.

  **Result:** not run (the emulator cannot create TOTP codes, and KeltKey refuses the software passkeys of API 37).
