# KeltKey — Design: app ID `app.keltkey`

Related: [requirements](requirements.md) · [spec conventions](../../steering/keltkey-specs.md) · [setup step, Settings tab and Info tabs design](../setup-settings-info-tabs/design.md) ("G1i M*n*")

**Citation style.** This spec's maintainer decisions are **M1–M4**, its technical decisions **T1–T2**. Decisions of earlier specs are always qualified (`G1i M20`).

## 0. Decision log (authority)

| # | Decision | Overrules |
|---|---|---|
| M1 | **The app ID is `app.keltkey`, the debug build's `app.keltkey.dev`.** | **G1i M20** as far as the debug build's package stays `net.keltsch.keltkey.dev` |
| M2 | **The namespace and all Kotlin packages move to `app.keltkey`** in the same change, before any release. | — |
| M3 | **No migration:** builds under the old app ID are uninstalled; their passkeys and codes are lost. | — |
| M4 | **`keltkey.app` is the documentation's domain;** the app does not depend on it. | — |

### Technical decisions

| # | Decision | Overrules | Section |
|---|---|---|---|
| T1 | **The move is mechanical and in one commit:** `git mv` of the source trees and the schema folder, then a rewrite of every `net.keltsch.keltkey` occurrence in `app/`, so `git log --follow` keeps each file's history. | — | §2 |
| T2 | **Every literal with the old package follows** (R2.5): `EXTRA_CREDENTIAL_ID`, `CLIP_MARKER`, `ACTION_RECEIVED_LINK`, the provider's `settingsActivity`, the test's own-package constant. | — | §2 |

## 1. Overview

Two Gradle values, one folder move per source set, one schema folder move, and a text rewrite. The manifest names components relative to the namespace (`.ui.MainActivity`), so it needs no edit; `res/xml/provider.xml` names its settings activity in full and does.

## 2. Changes

| Where | Change |
|---|---|
| `app/build.gradle.kts` | `namespace = "app.keltkey"`, `applicationId = "app.keltkey"`; `applicationIdSuffix = ".dev"` stays, so the debug build is `app.keltkey.dev` |
| `app/src/main/java/net/keltsch/keltkey/` | `git mv` to `app/src/main/java/app/keltkey/`; the empty `net/` folders go |
| `app/src/test/java/net/keltsch/keltkey/` | `git mv` to `app/src/test/java/app/keltkey/` |
| `app/schemas/net.keltsch.keltkey.data.KeltKeyDatabase/` | `git mv` to `app/schemas/app.keltkey.data.KeltKeyDatabase/`; `1.json` unchanged |
| Every `.kt` file | `package net.keltsch.keltkey…` → `package app.keltkey…`; every `import net.keltsch.keltkey.` and fully qualified reference (`OtpAuthUri.kt`, the KDoc link in `SettingsScreen.kt`) likewise |
| `provider/PendingIntents.kt` | `EXTRA_CREDENTIAL_ID = "app.keltkey.extra.CREDENTIAL_ID"` |
| `totp/CodeClipboard.kt` | `CLIP_MARKER = "app.keltkey.CLIP_MARKER"` |
| `ui/ReceivedInbox.kt` | `ACTION_RECEIVED_LINK = "app.keltkey.action.RECEIVED_LINK"` |
| `test/…/ui/codes/ReceivedRulesTest.kt` | `own = "app.keltkey"` |
| `res/xml/provider.xml` | `settingsActivity="app.keltkey.ui.MainActivity"`; its comment names `app.keltkey` |
| `README.md` | *Dev and release builds*: the packages `app.keltkey` and `app.keltkey.dev`; a note that builds before this change are a different app and must be uninstalled, losing their passkeys and codes, and that KeltKey must be turned on again as a passkey provider (R3.2); the line on installing over KeltKey Dev is replaced by that note; every `adb` command with the new package |
| `.kiro/steering/keltkey-i18n.md` | The `adb shell cmd locale set-app-locales` example with `app.keltkey.dev` |
| `ROADMAP.md` | Only text that names the current package; item 1i's description of what it shipped stays as written |

Unchanged (R2.6): SharedPreferences names (`app_settings`, `totp_settings`, `keystore_prefs`, `clipboard`, `hardware_capabilities`), the database file name, the log tag `KeltKey`, Keystore alias prefixes, the CI artifact name `keltkey-dev-apk`, the dev signing configuration. Earlier specs are not touched (R4.2).

## 3. Verification

- The gate: `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug`, with the Room schema check reading the moved folder.
- `git grep -n "net\.keltsch\|net/keltsch" -- ':!.kiro/specs'` finds nothing, except lines that describe earlier builds on purpose (the README note of R3.2 naming the old package).
- `aapt2 dump badging` (or `apkanalyzer manifest application-id`) of the debug APK reads `app.keltkey.dev`.
- The device checks 228–231.
