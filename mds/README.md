# FIDO MDS metadata statement

KeltKey's entry in the [FIDO Metadata Service](https://fidoalliance.org/metadata/) (MDS), so that sites can show "KeltKey" and its logo next to a passkey. It is pasted into the MDS portal under *Metadata Management › Add New*, following the [FIDO MDS migration guide](https://github.com/passkeydeveloper/passkey-authenticator-aaguids/wiki/FIDO-MDS-Migration) and [Metadata Statement v3.1.1](https://fidoalliance.org/specs/mds/fido-metadata-statement-v3.1.1-ps-20260105.html).

| File | Contents |
|---|---|
| `metadata-statement.json` | The statement to paste into the portal. Generated; do not edit. |
| `logo-tiny-ps.svg` | The logo in SVG Tiny PS, used for both `providerLogoLight` and `providerLogoDark`. Generated from `design/logo-transparent.svg`. |
| `to_tiny_ps.py` | Converts the logo: clipped strokes become filled outlines (Tiny PS has no clip paths), and the viewBox becomes square. |
| `build_statement.py` | Builds the statement, including the descriptions in every language. |

Regenerate both files after a change to the logo or the statement:

```sh
pip install shapely
python3 mds/to_tiny_ps.py design/logo-transparent.svg mds/logo-tiny-ps.svg
python3 mds/build_statement.py mds/logo-tiny-ps.svg mds/metadata-statement.json
```

## Changes from the portal's template

The statement starts from the portal's *Sample FIDO2 Non-CTAP* template. The guide says to leave its other fields alone, but several template values are false for KeltKey:

| Field | Template | KeltKey | Why |
|---|---|---|---|
| `aaguid` | sample | `a3b129e7-c506-4636-93af-f263c305f1dd` | KeltKey's fixed AAGUID |
| `friendlyNames` | sample, four languages | `en-US`: "KeltKey" | The name is the same in every language |
| `description` | sample | Device-bound passkeys, keys kept in StrongBox or the TEE | At most 200 characters, only letters, digits, spaces and commas: the portal rejects anything else as "non-English characters", even ASCII punctuation such as `:` `'` `(`. TOTP codes are left out because MDS describes passkey authenticators |
| `alternativeDescriptions` | absent | the description in every language of the app | One entry per folder in `i18n/LANGUAGES.md`, using its terms for passkeys, StrongBox and TEE; the English folders are left out because their text equals `description` |
| `providerLogoLight` / `providerLogoDark` | sample | `logo-tiny-ps.svg` | The same transparent logo on both backgrounds |
| `keyProtection` | `software` | `hardware`, `tee`, `secure_element` | StrongBox where supported, TEE otherwise; software keys are refused |
| `matcherProtection` | `software` | `tee` | Android matches strong biometrics and the screen lock in the TEE |
| `multiDeviceCredentialSupport` | `implicit` | `unsupported` | Passkeys are device-bound (BE=0, BS=0) |
| `userVerificationDetails` | absent | fingerprint, face, PIN/password (at least 4 digits), pattern | Keys require `AUTH_BIOMETRIC_STRONG or AUTH_DEVICE_CREDENTIAL` |
| `isFreshUserVerificationRequired` | absent | `true` | Auth timeout `0`: every use needs verification |
| `cryptoStrength` | absent | `128` | P-256 |
| `cxConfigURL` | present | removed | Not used yet, per the guide |
| `authenticatorGetInfo` | absent | `versions` `FIDO_2_0`, the AAGUID without dashes, options `plat`, `rk`, `up`, `uv`, algorithm `-7` | The portal requires it for FIDO2 although v3.1.1 says platform-API authenticators must not provide it; it holds only values that are true for KeltKey. Its `aaguid` must equal the statement's, written as 32 hex digits |

Kept from the template:

- `attestationTypes: ["none"]` with no `attestationRootCertificates`. KeltKey's `android-key` statements chain to Google's Keystore roots, which are not dedicated to KeltKey and so cannot be its trust anchor; sites still verify `android-key` without MDS.
- `authenticationAlgorithms: ["secp256r1_ecdsa_sha256_raw"]` and `publicKeyAlgAndEncodings: ["cose"]`: KeltKey creates ES256 keys only.
- An empty `upv`: KeltKey does not speak CTAP itself.

If the portal rejects one of the added fields, remove it in `build_statement.py` and regenerate.
