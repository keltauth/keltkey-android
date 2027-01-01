# KeltKey — Design: no secret in a frame after leaving

Related: [requirements](requirements.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [totp-codes design](../totp-codes/design.md) ("totp-codes M*n*") · [build-warnings design](../build-warnings/design.md) ("build-warnings M*n*")

**Citation style.** Maintainer decisions **M1–M5**, technical decisions **T1–T6** (proposals). Decisions of earlier specs are qualified.

## 0. Decision log (authority)

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MUST | **No frame of a secret screen reaches a screenshot or screen recording after it is left** (the text screen, an open row, the check screen with a code). | build-warnings M17 ("cleared when the text screen is left"), totp-codes M18 ("only while a code is shown"), as far as the flag stays until the frame without the secret is on screen |
| M2 | MAY | **The flag is cleared once the display has taken the first frame without the secret**, reported by a transaction-committed callback. | — |
| M3 | MAY | **Checked both on the emulator and by a screen recording on the phone.** | — |
| M4 | MAY | **Opening is covered too:** the first frame that shows a secret screen is protected. | — |
| M5 | MAY | **The flag is set before the secret can appear:** when the fingerprint prompt of a row or of the check screen starts; cleared again as M2 after a cancelled or failed prompt. The text screen is drawn one committed frame after the flag is set. | totp-codes M18, as far as the flag is on while the prompt is open |

## 1. Today

`MainActivity` derives `secure = secureWindow(screen, shown, codeShows, checkCodeShows, textScreenOpen)` (`InfoRules.kt`) and applies it in `DisposableEffect(secure)` with `addFlags` / `clearFlags`. The effect runs in the composition that removes the secret, before that frame is drawn. `clearFlags` relayouts the window, so the system drops the protection while the old buffer, with the secret, is still on screen. This holds for:

- the text screen: `CodesRoute`'s `DisposableEffect(textShown)` reports `false` when `screen` leaves `TEXT`;
- an open row: `codesVm.showsCode` turns false when `_open` is cleared (tap, expiry, `onLeave`, `onStop`);
- the check screen: `addVm.showsCode` turns false when `check` is cleared (`leave()`, save).

Opening: `onUseText` and `onAdd` call `onTextScreen(true)` and set `screen = TEXT` in the same handler, so the flag and the text screen arrive in one composition.

## 2. Design

### Technical decisions (proposals)

| # | Decision | Overrules |
|---|---|---|
| T1 | **`SecureWindow` owns the flag.** New class in `ui/SecureWindow.kt`, created in `onCreate`. `set(secure)`: `true` adds the flag at once and cancels a pending clear; `false` clears it only after a committed frame (T2). A ticket (an `Int`, advanced by every `set` and `raise`) drops only a pending clear; `then` of `raise` always runs once, and T4's `screen == from` guards it. `raise(then)`: adds the flag at once, then runs `then` after a committed frame. It takes two functions, `setFlag: (Boolean) -> Unit` and `afterCommit: (() -> Unit) -> Unit`, so its logic is tested on the JVM. | — |
| T2 | **The committed frame (M2).** `afterCommit(block)`: `window.rootSurfaceControl` (API 33; minSdk 34); null → `block()` at once (no surface, nothing shown). Otherwise `applyTransactionOnDraw(SurfaceControl.Transaction().addTransactionCommittedListener(mainExecutor) { block() })` and `window.decorView.invalidate()`, so a draw follows. The transaction rides on the next draw, the first one without the secret, and the listener runs once SurfaceFlinger has committed it. | — |
| T3 | **The prompt in the expression (M5).** `MainActivity.promptSecure` (Compose state, activity field) is set to true in `promptCode` and `promptCheck` after the `confirming`/`pending`/`alias` early returns, before `closeOpen()` and the launch. It turns false on a cancelled or failed prompt; after a success, `LaunchedEffect(codeShows, checkCodeShows) { if (codeShows \|\| checkCodeShows) promptSecure = false }` clears it once the code is in the composition. `secureWindow(…, promptOpen)` becomes `(screen == MAIN && view == CODES && (codeShows \|\| textScreenOpen)) \|\| checkCodeShows \|\| promptOpen`. `DisposableEffect(secure)` becomes `SideEffect { secureWindow.set(secure) }`, so the flag is added while the composition is applied. | totp-codes T16, build-warnings T8 (the expression) |
| T4 | **The text screen after a secure frame (M5).** `CodesRoute` gets `onSecureFrame: (() -> Unit) -> Unit` (= `SecureWindow.raise`). `onUseText` and `onAdd`'s TEXT case call `onTextScreen(true)`, then `onSecureFrame { if (screen == from) screen = TEXT }`, `from` being the screen at the tap. A screen change in between drops the switch. | — |
| T5 | **A recreated window starts secure.** With `savedInstanceState != null`, `onCreate` calls `window.addFlags(FLAG_SECURE)` before `setContent`, and `SecureWindow` starts as set. The first composition then keeps or clears it (T1). This covers a rotation with a shown code or the text screen. | — |
| T6 | **Log lines (DEBUG, no secret):** `Secure: on`; `Secure: off after a committed frame (<n> ms)`; `Secure: off at once (no surface)`. The checks read their order. | — |

### 2.1 Files

- `ui/SecureWindow.kt` (new): T1, T2, T6.
- `ui/MainActivity.kt`: T3, T5; passes `onSecureFrame`.
- `ui/onboarding/InfoRules.kt`: `secureWindow` with `promptOpen` (T3).
- `ui/codes/CodesRoute.kt`: T4.
- `app/src/test/.../ui/SecureWindowTest.kt` (new), `InfoRulesTest.kt`.
- `.github/workflows/emulator-checks/g5.py`: checks 511, 512 in G5e.
- `TESTS.md` (checks 511–513; the emulator list), `TECHNICAL.md` (*Emulator checks on GitHub*, the count; one line on the secure window).

No string, resource or database change.

## 3. Edge cases

| Situation | Behaviour |
|---|---|
| Secret screen left, another shown before the commit (row to row, check to text screen) | `set(true)` advances the ticket; the pending clear is dropped; the flag stays. |
| Tap another row | `promptCode` sets `promptSecure` after the early returns, before `closeOpen()`; the flag stays through the prompt. |
| Background (Home, `onStop` closes the row) | No draw while stopped; the clear waits for the next committed frame after the return. The flag stays on meanwhile (safe). |
| Prompt cancelled or failed | `promptSecure` false → cleared after a committed frame; the window showed no secret. |
| Back on the camera screen before the text screen's frame | T4 drops the switch; `onTextScreen(false)` follows from the leave; cleared after a commit. |
| Rotation with no secret | One secure frame after the rotation (T5), then cleared. |
| Activity destroyed with a pending clear | The window goes with it; nothing to do. |

## 4. Errors

| Operation | Failure | Handling |
|---|---|---|
| `rootSurfaceControl` | null (not attached) | Clear at once; `Secure: off at once (no surface)`. Recoverable. |
| Committed listener | never runs (window stopped, surface gone) | Flag stays on until the next `set`. Safe side; not logged. |
| `addFlags` / `clearFlags` | none expected | Not caught, as today. |

## 5. Testing

- Unit (JVM): `SecureWindowTest`: ticket order (clear dropped by a later `set(true)`, `raise` runs `then` once, a clear after `raise`), with fake `setFlag` and `afterCommit`. `InfoRulesTest`: `promptOpen`.
- Emulator (G5e): checks 511, 512. They read `dumpsys window` and raw frames from `screencap`, since screenshots under `FLAG_SECURE` are black. The checks pass on the `dumpsys window` order and the log order; frames can miss the single bad frame and are extra evidence only.
- Phone: check 513, a screen recording looked at frame by frame.
