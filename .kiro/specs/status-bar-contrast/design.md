# Design: status bar contrast in light mode

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [device-test checklist](device-test.md)

## Decision log

- **D1:** The status bar icon appearance is set in the theme (`KeltKeyTheme`), not separately in each activity. No earlier spec decision is overruled.

## Cause

`Theme.KeltKey` inherits from `android:Theme.Material.Light.NoActionBar`. Its window does not ask for light-status-bar appearance, so the system draws light icons. Compose's `KeltKeyTheme` picks a light or dark dynamic colour scheme but never told the window which icon appearance to use.

## Change

One file: `app/src/main/java/net/keltsch/keltkey/ui/theme/Theme.kt`.

`KeltKeyTheme` reads `isSystemInDarkTheme()` once. A `SideEffect` sets the appearance on the host activity's window:

```kotlin
val view = LocalView.current
if (!view.isInEditMode) {
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
    }
}
```

- `isAppearanceLightStatusBars = true` means dark icons, for a light background (R1.1). It is `false` in dark mode (R1.2).
- A system mode change recomposes `KeltKeyTheme` and the `SideEffect` runs again (R1.3).
- `MainActivity`, `CreatePasskeyActivity` and `GetPasskeyActivity` all use `KeltKeyTheme`, so they all get the fix (R1.4). If the host is not an `Activity`, nothing happens. The `isInEditMode` check keeps Compose previews working.
- `WindowCompat` comes from `androidx.core:core-ktx`, which is already a dependency. There are no new dependencies, no new strings, no schema change and no `versionCode` change.
