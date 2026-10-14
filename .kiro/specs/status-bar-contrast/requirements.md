# Requirements: status bar contrast in light mode

Related: [design](design.md) · [tasks](tasks.md) · [device-test checklist](device-test.md)

## Introduction

In light mode, the phone's status bar (clock, battery, notification icons) used light icons on KeltKey's light background, so it was barely visible. In dark mode it was correct: light icons on a dark background.

## Requirements

### Requirement 1: Status bar icons follow the theme

**User Story:** As a user, I want to read the status bar while KeltKey is open, in both light and dark mode.

1. WHILE the system is in light mode, THE KeltKey app SHALL show the status bar with dark icons and text.
2. WHILE the system is in dark mode, THE KeltKey app SHALL show the status bar with light icons and text, as before.
3. WHEN the system switches between light and dark mode while KeltKey is open, THE KeltKey app SHALL update the status bar icons to match.
4. THE KeltKey app SHALL apply this on every screen that uses the KeltKey theme.
