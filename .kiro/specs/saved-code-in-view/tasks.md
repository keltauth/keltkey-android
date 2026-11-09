# Tasks: the saved code in view

Related: [requirements](requirements.md) · [design](design.md) · [device test](device-test.md)

Every Gradle command runs with the environment of [`keltkey-build-env.md`](../../steering/keltkey-build-env.md): `ANDROID_HOME=/projects/sandbox/.android-sdk ANDROID_USER_HOME=/projects/sandbox/.android GRADLE_USER_HOME=/projects/sandbox/.gradle`. Only the files of design §2 *Files* change.

- [x] 1. **Display, then the TalkBack timing** — `SavedJump`, `savedRowIndex` and `fullyVisible` in `ui/codes/CodeListSections.kt` (design §2.3); `CodesRoute`'s `registerSavedRowJump` and `jumpToSavedRow` with `requestScrollToItem` (§2.2, T1–T3); in `MainActivity`, `revealSavedRow` in place of `focusSavedRow` for every save, with `codesQueryClear`, the frame wait, the `savedRowRun` ticket (also advanced by `cancelFocusMoves()`) and the jump check before the delivery; `composed` for `awaitFocusMoveReady` and `moveFocusEarly` (§2.1, T4). KDoc of the changed functions as the design. (R1, R2, R3; M1–M7)
- [x] 2. **Gate** — `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` passes: 627 tests, none failing; lint 0 errors and 26 warnings, the same count as the base commit, none in the changed files. (R4.1)
- [x] 3. **Device check and README** — the maintainer runs check 244 on the build of task 1 and records it. After it passed: README *TOTP codes*, replace "after a save TalkBack's focus moves to the new row" with "after a save the list shows the new row, clearing a search that hides it and jumping to the row if it is off screen, and TalkBack's focus moves to it"; add check 244 to *Maintainer-verified checks*. (R4.2)
