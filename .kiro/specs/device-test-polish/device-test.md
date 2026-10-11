# Goal 1a: real-device re-verification checklist

Manual checks for goal 1a ([requirements](requirements.md), [design](design.md) §8.3) that cannot run in CI. Run by the maintainer on a Pixel 7 with the debug build `net.keltsch.keltkey.dev`, installed with `adb install -r` over the Goal 1 build so the existing passkeys are kept.

- [x] **`credProps` seen by the RP:** after registering a new passkey on https://webauthn.io in Chrome (*Save another way → KeltKey Dev*), the result changed from "device bound credential of unknown discoverability" to "device-bound passkey".
- [x] **Sign counter in the list:** KeltKey shows the sign counter for each passkey. Passkeys created under Goal 1 show counts that include their earlier sign-ins, as expected.
- [x] **Icon in the selector:** the system passkey selector shows the KeltKey icon on KeltKey entries.
