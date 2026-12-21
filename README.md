# C Tools (`com.ctools.itsnomy`)

**C Tools** is an all-in-one Android utility app built with Kotlin and Jetpack Compose (Material 3) that combines four everyday tools in a single lightweight, R8-optimized APK.

---

## Features

### 1. Calculator (Simple + Scientific)
- **Dual Mode**: Switch seamlessly between **Simple** and **Scientific** keypads.
- **Scientific Functions**: `sin`, `cos`, `tan`, inverse trig (`sin⁻¹`, `cos⁻¹`, `tan⁻¹`), `ln`, `log`, `eˣ`, `10ˣ`, `√`, `x²`, `xʸ`, `n!` (factorial), `|x|`, constants `π` and `e`.
- **Angle Mode**: Toggle between **DEG** (Degrees) and **RAD** (Radians).
- **Smart Parser**: Supports operator precedence, implicit multiplication (`2π`, `2(3+4)`), percentage (`%`), live result preview, and clear math error messages (`Divide by zero`, `Domain error`).
- **Persistent History**: Saves recent calculations locally so you can tap any past result to reuse it.

### 2. Calendars (Solar + Islamic / Hijri)
- **Dual-Date Grid**: View both **Solar (Gregorian)** and **Islamic (Hijri)** dates in every day cell, and switch primary view between Solar and Islamic months.
- **Location-Based Moon Sighting**: Region presets for **Pakistan (Ruet-e-Hilal, -1d)**, **India / Bangladesh (-1d)**, **Saudi Arabia (Umm al-Qura, 0d)**, **Morocco / West Africa (-1d)**, and **Turkey / Europe (0d)**, plus manual **-2 to +2 day** fine-tuning (auto-detects device timezone on first launch).
- **Date Details**: Displays full Solar & Islamic dates, lunar phase label (e.g., *New Moon*, *Waxing Crescent*, *Full Moon*), and notable Islamic dates (Ramadan, Eid al-Fitr, Eid al-Adha, Ashura, White Days, etc.).
- **Solar ↔ Islamic Converter**: Convert any Solar date (`YYYY-MM-DD`) to Hijri or any Hijri date to Solar and jump straight to it on the calendar.

### 3. Contacts (View / Add / Backup / Restore)
- **View & Search**: Browse device contacts alphabetically with instant search by name, phone number, or email.
- **Contact Details**: Tap any contact to view all phone numbers and emails with one-tap **Call** and **Copy** actions.
- **Add Contact**: Create new contacts (Name, Phone, Email) directly in Android Contacts.
- **Backup & Restore**:
  - Export all contacts to standard **vCard (`.vcf`)** files via the system file picker.
  - Import & restore contacts from `.vcf` files with automatic duplicate skipping.
  - Create and restore one-tap **Local Snapshots** inside app storage.

### 4. Clipboard (Manage + Save Notes)
- **System Clipboard Capture**: Reads the current system clipboard on resume/refresh with quick **Save Clip**, **Save as Note**, and **Clear** actions.
- **Saved Clips**: Search, pin/unpin, copy back to clipboard, promote to a note, or delete saved clips.
- **Saved Notes**: Create, edit, search, pin/unpin, copy, and delete persistent notes stored locally.

### 5. Settings, Themes & Full App Backup
- **Theme Customization**: Choose **System**, **Light**, or **Dark** mode and pick from 5 accent color presets (*Ocean Blue*, *Emerald Teal*, *Royal Purple*, *Forest Green*, *Amber Orange*).
- **Full App Data Backup & Restore**: Export and restore a single `.json` backup file to device storage containing Calculator history, Calendar region/offset settings, Contacts, Clipboard clips, Saved Notes, and Theme preferences.
- **Adaptive App Icon**: Custom 2x2 vector adaptive icon (`ic_launcher` / `ic_launcher_round`).

---

## Build & Release

This repository includes a GitHub Actions workflow at `.github/workflows/build-release.yml`:
- **On every push to `main`**: Builds the R8-optimized APK and uploads it as a workflow artifact.
- **On pushing a version tag (e.g. `v1.2`) or manual `workflow_dispatch`**: Builds the APK and automatically creates a GitHub Release with the APK attached.

See [CHANGELOG.md](CHANGELOG.md) for the release history.

### Local Build
```bash
gradle assembleDebug
```

---

## Developer & Contact
- **Package Name**: `com.ctools.itsnomy`
- **Email**: `itsnomy@gmail.com`
- **GitHub**: [github.com/itsnomy](https://github.com/itsnomy)
