# CardScan — Offline Excel Barcode & QR Data Card Scanner

CardScan is a native offline-first Android application (Kotlin + Jetpack Compose + Material 3 + CameraX + ML Kit + Room) that turns any Excel (`.xlsx`, `.xlsm`) or `.csv` / `.tsv` spreadsheet into an instant barcode and QR code lookup system with fully customizable data cards and label templates.

## Features (v2.0.0 — Industrial Emerald)

- **Industrial Emerald Light & Night Ops Dark Theme**: Persisted `System / Light / Dark` theme selector, High-Contrast Reticle toggle, adaptive edge-to-edge system bars, and a dedicated **Settings & About** screen.
- **Offline Excel & CSV Import**: Pure-Kotlin streaming OOXML `.xlsx`/`.xlsm` and RFC-4180 `.csv`/`.tsv` parser with multi-worksheet support, starred key-column indexing, and WAL-mode SQLite (Room) storage.
- **Fast Camera & Photo Scanning**: CameraX + bundled ML Kit Barcode Scanning (QR, EAN-13, EAN-8, UPC-A, Code-128, Code-39, DataMatrix, PDF417, Aztec) with live HUD (`LIVE/PAUSED · CONTINUOUS/SINGLE-SHOT`), `1x / 2x / 3x` zoom, amber torch toggle, Auto-Torch, independent beep and haptic feedback, repeat-scan cooldown, and gallery photo scan.
- **Manual & Handheld Scanner Input**: Sticky top lookup bar with hardware-scanner Enter/newline handling and automatic Excel numeric cleanup (`.0` stripping, scientific-notation recovery, and leading-zero fallback).
- **Card Studio (Full Card & Per-Section Customization)**:
  - Create, rename, switch, reset, and delete multiple custom card/label templates per worksheet.
  - Customize card-wide dimensions, shape, colors, alignment, density, and font scale.
  - Independently style every section (`Top Banner`, `Title & Subtitle`, `Pill Tags`, `Spec Grid`, `Full-Width Rows`) with its own width, height, padding, corner radius, border, background/text colors, alignment, and font scale, plus reorder sections and toggle visibility.
  - Customize individual fields: show/hide, assign slot roles, rename labels, reorder up/down, bold/highlight, and set per-field colors and text size with live preview.
- **Scan History, Count Tally & Export**: Grouped `Tally` and chronological `Log` views with matched/missing counters, `All / Matched / Missing` filters, and export to `CSV` (UTF-8 BOM + formula-injection neutralization), `TSV`, `JSON`, `Markdown`, or `HTML`.

## Supported Formats & File-Size Limits

- **Excel Workbooks (`.xlsx`, `.xlsm`)**: Multi-worksheet support, 1900 & 1904 date systems, custom zero-padded formats, and configurable header rows. Safety limits: **25 MB** max uncompressed XML per worksheet and **60 MB** max total uncompressed XML per workbook.
- **Delimited Text (`.csv`, `.tsv`)**: Auto-detects comma (`,`) vs. semicolon (`;`), validates UTF-8 across the entire file with automatic Windows-1252 fallback, preserves display decimals verbatim (`12.00`, `1.0`), flags Excel-truncated scientific barcodes (`8.90E+12`), and recovers from stray unclosed quotes. Safety limit: **25 MB** per file.
- **Unsupported**: Legacy binary `.xls` (Excel 97–2003) files must be saved as `.xlsx` or `.csv` before importing.

## Building the APK via GitHub Actions (No Desktop IDE Required)

1. Push the contents of this folder to your GitHub repository.
2. GitHub Actions (`.github/workflows/android-build.yml`) runs automatically on every push to `main` and builds:
   - `CardScan-debug-apk` (ready to install immediately on Android 7.0+ / API 24+)
   - `CardScan-release-apk`
3. For signed release APKs, add these GitHub Repository Secrets:
   - `KEYSTORE_BASE64`
   - `KEYSTORE_PASSWORD`
   - `KEY_ALIAS`
   - `KEY_PASSWORD`
4. Push a version tag (e.g. `v2.0.0`) to automatically publish a GitHub Release with attached APKs.

## License

This project is licensed under the [MIT License](LICENSE).
