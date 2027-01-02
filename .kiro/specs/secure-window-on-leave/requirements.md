# Requirements: no secret in a frame after leaving

Related: [design](design.md) ("M*n*", "T*n*") · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [totp-codes design](../totp-codes/design.md) · [build-warnings design](../build-warnings/design.md)

## Introduction

KeltKey's window has `FLAG_SECURE` while a secret is on screen: a shown code (an open row, the check screen) or the text screen (totp-codes M18, build-warnings M17). When that screen is left, the flag is cleared in the same frame that removes the secret. The system drops the protection before the new frame is on screen, so a screen recording keeps one frame with the secret (TESTS.md check 500, the text screen left with Back on an Android 17 phone). By the code, closing an open row and leaving the check screen with a shown code have the same gap.

The decisions are in the [design's decision log](design.md#0-decision-log-authority), which is the authority.

## Glossary

- **Secret screen:** the text screen, an open row with its code, or the check screen with its code.
- **Leave:** any change after which no secret screen is shown (Back, a tap that closes the row, the code expiring, another screen, the background).

## Requirements

### Requirement 1: Leaving (M1, M2)

1. AFTER a secret screen is left, NO frame of it SHALL reach a screenshot or a screen recording, masked or shown secret alike (M1).
2. THE window SHALL lose `FLAG_SECURE` once no secret screen is shown and the first frame without it is on screen (M2).

### Requirement 2: Opening (M4, M5)

1. THE first frame that shows a secret screen MAY be protected as well (M4).
2. *Proposal:* the window keeps `FLAG_SECURE` while the fingerprint prompt for a code is open, and loses it again as R1.2 after a cancelled or failed prompt (M5).

### Requirement 3: Unchanged

1. *Proposal:* with no secret screen shown and no prompt open, screenshots and recordings show KeltKey as today, apart from the first frame after a rotation (design §3).
2. *Proposal:* no user-visible text changes.

### Requirement 4: Verification (M3)

1. THE gate `./gradlew --no-daemon --warning-mode all assembleDev testDevDebugUnitTest lintDevDebug` SHALL pass with no warnings.
2. R1 MAY be checked both on the emulator (checks 511, 512) and by a screen recording on the maintainer's phone (check 513) (M3).
