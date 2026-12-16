# Changelog

## [1.1.1] - 2026-12-04

### Fixed
* **Atomic SAF Rollback & Media Export Cleanup:** Automatic rollback and cleanup on out-of-space (`ENOSPC`) errors or cancelled media exports, preventing partial/zero-byte video and audio files from lingering in Photos/Files while preserving original media, with proper coroutine cancellation across Media3 engines.

## [1.1.0] - 2026-12-03

### Added (English + हिन्दी Localization, Apple-Style Onboarding & Wave 1 Expansion -> `139` Total Offline Tools)
* **Multilingual Support (`English` + `हिन्दी`) & `:core:i18n` Architecture:** Pure-JVM localization bundle (`139` tools, `230` options, `258` choices, `32` sub-groups, `12` categories, CLDR plurals), pre-wired for upcoming Indian & global RTL/LTR language packs.
* **Script-Aware Converters & PDF Stamping:** Offline Devanagari/Indic/Arabic-Indic numeral normalization, Indian grouping (`1,23,456.78` / `१,२३,४५६.७८`), Hinglish cross-script phonetic search (`pasward` -> `पासवर्ड जनरेटर`), transliterated URL slugs, Unicode `BreakIterator` grapheme counting, Aadhaar/PAN PII redaction, and HarfBuzz `StaticLayout` XObject PDF rendering for Devanagari and `₹`.
* **Apple-Style 4-Card Onboarding Studio & Settings Language Switcher:** Interactive setup for language, regional numerals, privacy vault overview, 139-tool catalog preview, theme & `FLAG_SECURE` defaults, API 33+ `LocaleManager` sync, and Replay Tour action in Settings.
* **Interactive PDF Signing & Document Extensions:** Draw & Sign PDF (tactile on-device Canvas signature pad), Page Numbers & Bates Stamping, Embedded PDF Image Extractor, 2-Up / 4-Up Handout Imposition, Markdown/HTML to A4 PDF renderer.
* **Video, Audio DSP & Subtitles (`Media` `5 -> 11`):** Media3 Video Aspect Crop (`9:16`/`1:1`/`4:5`), Playback Speed (`0.5×–2.0×`) + Sonic pitch lock, pure-Kotlin animated GIF89a maker, 16-bit WAV Peak Normalization/Gain/Fade DSP, Audio Waveform dBFS Spectrogram, SRT <-> WebVTT subtitle converter & sync shifter.
* **Security & Files (`+9`):** Streaming PBKDF2-SHA256 + AES-256-GCM File Vault (`.wkitenc`), Offline RFC 6238 TOTP 2FA tester, GF(256) Shamir Secret Splitting (`M-of-N`), PNG LSB Steganography, X.509 PEM/CRT SSL Inspector, Checksum Verifier (`SHA-256`/`512`/`MD5`/`CRC32`), Duplicate File Detector, ZIP Directory Tree, Line Ending/BOM Normalizer, Batch Renamer & Zipper.
* **Social, Images, Design, Developer, Data, Business, Text & Utilities (`+48`):** `3×3` Grid & Carousel splitter, Reels/Shorts Safe-Zone guide, Tracking Link Cleaner (`utm_*`/`fbclid`/`gclid`), SVG-to-PNG (`AndroidSVG` Apache-2.0 sanitized via `MarkupSanitizer`), App Icon & Favicon ZIP pack, Photo Stitch & Collage, Colorblindness simulator, Image to ASCII art, Cron schedule explainer, CIDR & IPv4/IPv6 Subnet Calc, Unix Chmod Calc, `.env`/INI/TOML <-> JSON, offline cURL parser, HTTP/MIME guide, Linear Regression (`OLS`/`R²`), `BigDecimal` Loan Amortization / ROI / Freelance Rate / SaaS MRR / Offline FX tools, Date & Workdays / Offline World Timezones / Aspect & DP / BMI / Age Milestones / Dice Picker / Roman Numerals.
* **Catalog Discoverability:** Focus sub-group filter pills in Tools catalog, Quick Workflows strip on Home, smart cURL/PEM/TOTP/UTM Share/Paste suggestions, and interactive PDF signature pad in Workbench.

## [1.0.0] - 2026-12-03

### Added
* **71 Working Offline Tools across all 12 Categories:**
  * **Images (`12`) & Social:** Photo Transform & Filter, Privacy Block Pixelate, Image Compressor, Image Resizer, Image Converter (`PNG`/`JPEG`/`WebP`), Batch Image Optimizer, EXIF Viewer & Stripper, Images to PDF, Social Screenshot Studio (`1:1`, `4:5`, `9:16`, `16:9`).
  * **PDF Suite (`11`) + Isolated Milestone 4B:** Secure PDF Redactor (pre-clean stripping interactive forms/annotations/OCG layers/XMP + blackened raster regeneration + post-redaction `PDFTextStripper`/raw-byte self-audit), PDF Text & Metadata Extractor, Page Organizer (rotate/delete/reverse), Watermark Stamp, AES-256 Password Protect/Unlock, Size Compressor, Remove Metadata, Merge PDF, Split PDF.
  * **Media (`5`):** Offline Media3 Video Trim & Compress, AAC Audio Extractor & Trimmer, Video Frame Grab, Audio/Video Container Inspector, Lossless Container Metadata Stripper (remux).
  * **Files (`5+`):** ZIP Creator, ZIP Safe Inspector, Safe ZIP Extractor (`ZipSecurityGuard` Zip-Slip/Zip-Bomb defense), File Inspector & Hex Dump, Binary File Compare.
  * **Business (`5+`):** Offline PDF Invoice Builder, `BigDecimal` Tax & Discount, Margin & Markup, Compound Interest Schedule, and Split Bill & Tip calculators.
  * **Design (`5`):** Color & WCAG 2.1 Audit (`HEX`/`RGB`/`HSL`/`OKLCH`), CSS & Compose Gradient Builder, Palette from Image, XXE-safe SVG Sanitizer.
  * **Developer, Data, Text & Security:** Diff Checkers (`Text` & semantic `JSON`), Offline JWT + HMAC Verifier, XXE-hardened XML Formatter, SQL Formatter, YAML <-> JSON Converter, JSON <-> CSV converters, Descriptive Stats & Quartiles, RE2/J Find & Replace, Password Strength Audit, AES-256-GCM Text Cipher.
* **Production Hardening & Open-Source Polish:**
  * Custom tactile overlays (`WrapKitOverlayDialog`), `WrapKitSearchField`, muted pine/sage & editorial oxblood semantics, smooth `AnimatedContent` navigation, haptic feedback, `SavedStateHandle` process-death recovery, in-app **About & Open Source Licenses** audit, `androidx.profileinstaller` Baseline Profiles (`baseline-prof.txt`), reproducible signed release APK/AAB configuration, GitHub Actions CI & release workflows, and F-Droid/Obtainium metadata.
