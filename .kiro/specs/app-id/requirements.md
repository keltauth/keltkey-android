# Requirements: app ID `app.keltkey`

Related: [design](design.md) · [spec conventions](../../steering/keltkey-specs.md) · [setup step, Settings tab and Info tabs design](../setup-settings-info-tabs/design.md) ("G1i M*n*")

## Introduction

KeltKey's app ID is `net.keltsch.keltkey` (debug `net.keltsch.keltkey.dev`), after the maintainer's personal domain. The maintainer has reserved `keltkey.app` for the product, so the app ID becomes `app.keltkey`.

The change is made now because KeltKey is not in production use yet. Once released, a new app ID would make it a different app: Keystore keys belong to the installed app and cannot be exported, so every user would have to register every passkey and set up every code again. Android's developer verification also registers package names to a verified developer; the name registered should be the final one.

The Kotlin namespace and packages move with it. Android remembers the enabled passkey provider by its component name (package and class), so renaming the service's class after a release would turn KeltKey off as a provider for every user after the update.

The maintainer's decisions **M1–M4** are recorded in the [design's decision log](design.md#0-decision-log-authority), which is the authority. Where this document and the log differ, the log wins. Requirements marked *[design]* are technical choices the design makes.

## Requirements

### Requirement 1: App ID

**User Story:** As the maintainer, I want KeltKey's identity to be the product's own domain before the first release, so it never has to change afterwards.

1. THE release build's `applicationId` SHALL be `app.keltkey`.
2. THE debug build's `applicationId` SHALL be `app.keltkey.dev`; its displayed name stays "KeltKey Beta" (G1i M20).
3. Both builds SHALL keep their signing configurations.

### Requirement 2: Namespace and packages

**User Story:** As the maintainer, I want the code's packages to match the app ID, so no component name has to change after a release.

1. THE Gradle `namespace` SHALL be `app.keltkey`.
2. EVERY Kotlin source and test file SHALL move from `net.keltsch.keltkey` to `app.keltkey`, with its folder, keeping its sub-package (`app.keltkey.data`, `app.keltkey.totp`, …).
3. THE exported Room schema folder SHALL follow the database class's new name. *[design]* The schema version and its contents stay as they are.
4. THE manifest's components, including the credential provider service, SHALL have their new class names.
5. EVERY string literal and resource that names the old package (intent actions, extras, the clip marker, the provider's settings activity) SHALL name the new one. No stored value depends on the old name, because no data is migrated (R3).
6. File names, preference names, log tags and the database name SHALL NOT change.

### Requirement 3: No migration

**User Story:** As the maintainer, I accept that builds under the old app ID are replaced, not upgraded.

1. THE app SHALL NOT migrate data from an installation under the old app ID. An installation under `app.keltkey` or `app.keltkey.dev` is a new app next to the old one.
2. THE README SHALL say that builds before this change must be uninstalled, that their passkeys and codes are lost, and that KeltKey must be turned on again as a passkey provider.

### Requirement 4: Documents

**User Story:** As a reader, I want the documents to name the current app ID.

1. THE README, the ROADMAP's current text, the steering files and the CI workflows SHALL use the new app ID and package wherever they name the current one (for example in `adb` commands and logcat filters).
2. Earlier specs, including their device tests, SHALL NOT be changed (spec conventions).
3. THE domain `keltkey.app` is used for the documentation. Nothing in the app SHALL depend on it. Setting up the documentation site is not part of this spec.

## Out of scope

- Registering `app.keltkey` under Android's developer verification. The maintainer registers it later, once the functionality is settled.
