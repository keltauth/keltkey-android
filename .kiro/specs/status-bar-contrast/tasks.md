# Implementation Plan: status bar contrast in light mode

Related: [requirements](requirements.md) ("R*n*") · [design](design.md)

## Tasks

- [x] 1. Set the status bar icon appearance in `KeltKeyTheme`
  - In `app/src/main/java/net/keltsch/keltkey/ui/theme/Theme.kt`, set `isAppearanceLightStatusBars = !isSystemInDarkTheme()` on the host activity's window through `WindowCompat.getInsetsController`, as described in the design.
  - Verify: CI `build-apk` (assemble, unit tests, lint) passes; the maintainer checks on the device ([device-test.md](device-test.md)).
  - _Requirements: 1.1–1.4_
