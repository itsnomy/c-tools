# Changelog

All notable changes to C Tools are documented here.

## [1.2] - 2026-12-21

### Fixed
- Fixed inverse sine (`asin`) and inverse cosine (`acos`) returning misleading endpoint values for inputs such as `30` or `90`.
- Added strict inverse-trigonometric domain validation: `asin` and `acos` accept only values from `-1` through `1`.
- Preserved correct DEG and RAD results for valid inputs, including decimal and percentage expressions.
- Added regression tests covering valid values, invalid values, nested expressions, endpoint rounding, and both angle modes.

### Updated
- Refreshed the optimized APK with the calculator correction.
- Set the Android application version to `1.2` (version code `2`).

## [1.0.0]

- Initial public release with calculator, Solar/Islamic calendars, contacts, clipboard and notes, settings, themes, full app backup/restore, and GitHub Actions APK build/release automation.
