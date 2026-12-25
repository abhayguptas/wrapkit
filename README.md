<div align="center">

<img src="docs/assets/wrapkit-icon.png" width="112" alt="WrapKit App Icon" />

<h1>WrapKit</h1>

<p><strong>No network permission. No uploads. Local processing.</strong></p>

<p>
A native Android offline utility suite (Kotlin + Jetpack Compose) bringing <strong>139 tools across 12 categories</strong> in <strong>English &amp; हिन्दी</strong> directly onto your device — with zero internet permissions, an interactive 4-card onboarding experience, script-aware numeral &amp; PDF processing, hardware-backed encryption helpers, RE2/J linear-time regex safety, structural PDF redaction, and offline Media3 video/audio processing.
</p>

<p>
  <a href="https://github.com/abhayguptas/wrapkit/actions/workflows/ci.yml"><img alt="WrapKit CI" src="https://img.shields.io/github/actions/workflow/status/abhayguptas/wrapkit/ci.yml?branch=main&style=for-the-badge&label=CI"></a>
  <a href="https://github.com/abhayguptas/wrapkit/releases"><img alt="Latest Release" src="https://img.shields.io/github/v/release/abhayguptas/wrapkit?style=for-the-badge&color=215A44"></a>
  <a href="LICENSE"><img alt="License: GPL-3.0-or-later" src="https://img.shields.io/badge/License-GPL%203.0--or--later-215A44?style=for-the-badge"></a>
  <img alt="Network Permission: None" src="https://img.shields.io/badge/INTERNET%20Permission-NONE-14161A?style=for-the-badge">
  <img alt="Android 8.0+ (API 26+)" src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-4D6FFF?style=for-the-badge">
  <img alt="Tools: 139" src="https://img.shields.io/badge/Tools-139%20Offline-FFD84D?style=for-the-badge&labelColor=14161A">
  <img alt="Languages: English and Hindi" src="https://img.shields.io/badge/Languages-English%20%C2%B7%20%E0%A4%B9%E0%A4%BF%E0%A4%A8%E0%A5%8D%E0%A4%A6%E0%A5%80-215A44?style=for-the-badge">
  <a href="https://github.com/abhayguptas/wrapkit/issues"><img alt="Good First Issues" src="https://img.shields.io/github/issues/abhayguptas/wrapkit/good%20first%20issue?style=for-the-badge&label=Good%20First%20Issues&color=FFD84D&labelColor=14161A"></a>
</p>

<p>
  <a href="#contribute-to-wrapkit"><strong>Contribute to WrapKit</strong></a> &bull;
  <a href="https://github.com/abhayguptas/wrapkit/issues"><strong>Open Starter Issues</strong></a> &bull;
  <a href="CONTRIBUTING.md"><strong>Contribution Guide</strong></a>
</p>

</div>

---

## Screenshots

| Home (Daylight Paper) | Home (Obsidian Dark) | Hindi Studio (हिन्दी Home) | Tools Catalog (139 Tools) |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/prod_home_light.png" width="210" alt="WrapKit Home Light" /> | <img src="docs/screenshots/prod_home_dark.png" width="210" alt="WrapKit Home Dark" /> | <img src="docs/screenshots/prod_hindi_home.png" width="210" alt="WrapKit Hindi Home" /> | <img src="docs/screenshots/prod_tools_catalog.png" width="210" alt="WrapKit Tools Catalog" /> |

| Onboarding (Language Choice) | Onboarding (हिन्दी & भारतीय अंक) | Draw & Sign PDF | Licenses & Signed SHA-256 |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/prod_onboard_language.png" width="210" alt="WrapKit Onboarding Language Selector" /> | <img src="docs/screenshots/prod_onboard_hindi.png" width="210" alt="WrapKit Hindi Onboarding and Indian Numerals" /> | <img src="docs/screenshots/prod_signature_pad.png" width="210" alt="Draw and Sign PDF Signature Pad" /> | <img src="docs/screenshots/prod_about_licenses_dark.png" width="210" alt="Open Source Licenses and Official Release SHA-256" /> |

---

## Download & Verify

> [!NOTE]
> WrapKit omits `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `READ_EXTERNAL_STORAGE`, and `WRITE_EXTERNAL_STORAGE` from its Android manifest. Release APKs (`v2` + `v3` APK Signature Schemes) and App Bundles (`.aab`) are reproducibly built with Google dependency metadata disabled and verified with `apksigner`, `jarsigner`, and `aapt2`.

* **Direct APK / AAB (GitHub Releases):** Download the signed `WrapKit-v1.1.1.apk` (`~7.2 MB`) or `WrapKit-v1.1.1.aab` (`~13 MB`) + `SHA256SUMS.txt` from [GitHub Releases](https://github.com/abhayguptas/wrapkit/releases) (Android 8.0 / API 26+, targetSdk 36).
* **Obtainium:** Add [`https://github.com/abhayguptas/wrapkit`](https://github.com/abhayguptas/wrapkit) in [Obtainium](https://obtainium.im/) to receive automatic signed APK updates directly from GitHub Releases.
* **Signing Certificate Fingerprint (Official Release Key — `CN=WrapKit`, RSA 2048):**
  ```text
  SHA-256: 9f:b0:b2:8f:77:63:af:ef:79:fc:e8:a9:5e:26:5a:2f:35:8c:e3:bf:e7:f9:be:c6:37:59:0d:2a:64:41:f6:90
  ```
  Verify any downloaded APK or bundle locally before installing:
  ```bash
  apksigner verify --verbose --print-certs WrapKit-v1.1.1.apk
  jarsigner -verify -verbose -certs WrapKit-v1.1.1.aab
  aapt2 dump permissions WrapKit-v1.1.1.apk
  ```

<details><summary>Sideloading & Verification FAQ</summary>

**1. Which file should I download (`APK` vs. `AAB`), and how does Obtainium work?**
* Releases (from `v*.*.*` tags) publish `WrapKit-<tag>.apk`, `WrapKit-<tag>.aab`, and `SHA256SUMS.txt` (currently `v1.1.1`). Phones and tablets install the **`.apk`** directly (Android 8.0 / API 26+); the **`.aab`** is the Play Store bundle format and isn't installed by tapping it.
* For updates, add `https://github.com/abhayguptas/wrapkit` in [Obtainium](https://obtainium.im/) — it watches GitHub Releases for new `v*.*.*` tags and fetches the `.apk`. Android only updates in place when the new `.apk` uses the same signing key; verify updates against [Download & Verify](#download--verify).

**2. What does `SHA256SUMS.txt` protect against vs. the signing certificate fingerprint?**
* **`SHA256SUMS.txt`** lists SHA-256 hashes for both the `.apk` and `.aab`. It catches corrupted, incomplete, or altered downloads relative to that file, not who published the release on its own.
* **The signing certificate fingerprint** in [Download & Verify](#download--verify) proves who published it (same signing key), and `apksigner verify` confirms the APK signature is valid and unaltered.
* Check both. Because `SHA256SUMS.txt` lists both files, plain `sha256sum -c SHA256SUMS.txt` errors if you only downloaded one (replace `WrapKit-v1.1.1.apk` with your file/tag as needed):

```bash
# Linux (GNU sha256sum, skips missing files)
sha256sum -c --ignore-missing SHA256SUMS.txt
```

```bash
# macOS (shasum lacks --ignore-missing)
grep -F "WrapKit-v1.1.1.apk" SHA256SUMS.txt | shasum -a 256 -c -
```

```powershell
# Windows (PowerShell; letter case doesn't matter)
Get-FileHash -Algorithm SHA256 WrapKit-v1.1.1.apk
Get-Content SHA256SUMS.txt
```

**3. Which install prompts are normal, and when should I stop?**
* **Normal:** *"Install unknown apps"* (allowing your browser, file manager, or Obtainium to install APKs) and Play Protect *"unknown developer"* notices (expected for independently signed apps outside Google Play).
* **Stop and do not install** if: the checksum mismatches `SHA256SUMS.txt`; `apksigner verify` fails (including unsigned APKs); the `SHA-256` digest doesn't match [Download & Verify](#download--verify) (compare the 64 hex characters ignoring colons and case); `aapt2 dump permissions` shows `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `READ_EXTERNAL_STORAGE`, or `WRITE_EXTERNAL_STORAGE`; or Android rejects an update for a signing conflict (don't uninstall first without verifying the new APK).

**4. Where do `apksigner` and `aapt2` live?**
* They live in `<Android SDK>/build-tools/<version>/` (WrapKit uses `36.1.0+`; `jarsigner` comes with JDK 21). If they aren't on `PATH`, prefix the three commands above in [Download & Verify](#download--verify) with your OS path (replace `<version>`, e.g. `36.1.0`):
  * **Linux:** `~/Android/Sdk/build-tools/<version>/` (or `$ANDROID_HOME/build-tools/<version>/`)
  * **macOS:** `~/Library/Android/sdk/build-tools/<version>/` (or `$ANDROID_HOME/build-tools/<version>/`)
  * **Windows (PowerShell):** `& "$env:LOCALAPPDATA\Android\Sdk\build-tools\<version>\apksigner.bat"` and `aapt2.exe` (or `$env:ANDROID_HOME\build-tools\<version>\`); checksum uses the PowerShell commands in Q2.

</details>

---

## Contribute to WrapKit

First time contributing to open source or raising your first PR? WrapKit maintains curated starter issues across two clear tracks:

* **[Browse All Open Issues](https://github.com/abhayguptas/wrapkit/issues)** — pick an unassigned issue and ask to get started.
* **[Very Easy Track (`difficulty: very easy`)](https://github.com/abhayguptas/wrapkit/labels/difficulty%3A%20very%20easy)** — docs, Hindi localization, privacy policy parity, and release notes (**any tech stack**, no Android Studio setup needed).
* **[Easy Track (`difficulty: easy`)](https://github.com/abhayguptas/wrapkit/labels/difficulty%3A%20easy)** — scoped Kotlin, Jetpack Compose UI, accessibility, and unit test improvements (**JDK 21 + Android SDK** setup).
* **[Contribution Guide (`CONTRIBUTING.md`)](CONTRIBUTING.md)** & **[PR Template (`.github/PULL_REQUEST_TEMPLATE.md`)](.github/PULL_REQUEST_TEMPLATE.md)** — local build/test commands, offline architecture rules, and PR structure.

### Contribution Process & Rules
1. **Comment with your proposed approach:** Before coding, comment on the issue explaining how you plan to solve it.
2. **Wait for maintainer assignment:** Requests are reviewed before assigning an issue — avoid opening unsolicited PRs silently.
3. **One open issue per contributor:** Hold only **one open assigned issue** at a time in this repository.
4. **24-hour PR turnaround:** Once assigned, please raise a draft or ready PR within **1 day (24 hours)**; otherwise the issue may be unassigned so another contributor can pick it up.
5. **Reviewed against Acceptance Criteria:** PRs are evaluated directly against the issue's stated Acceptance Criteria and must follow [`.github/PULL_REQUEST_TEMPLATE.md`](.github/PULL_REQUEST_TEMPLATE.md) (with Light + Dark screenshots for visual changes).

For security disclosures see [SECURITY.md](SECURITY.md), and for community expectations see [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md).

---

## Multilingual Support (`English` + `हिन्दी`) & Onboarding

* **First-Run 4-Card Onboarding Studio:** Interactive swipe cards to select language (**English** / **हिन्दी**), preview regional number formatting (`1,23,456` Indian grouping, `१,२३,४५६` native Devanagari, or `1,234` Global), inspect zero-network vault protections, browse the 12 tool studios, and set theme + `FLAG_SECURE` preferences before entering Home (replayable anytime via **Settings → Replay Welcome Onboarding Tour**).
* **Cross-Script Search & Phonetic Hinglish (`IndicTransliterator`):** Search `139` tools in English, Devanagari (`पासवर्ड`), or Hinglish (`pasward`) completely offline with `Collator`-aware localization and `System Settings → App Languages` sync on Android 13+.
* **Script-Aware Math, Dates & HarfBuzz PDF Rendering:** Calculators and financial engines normalize Devanagari (`०–९`), regional Indic, and Arabic-Indic numerals into `BigDecimal`, parse `DD/MM/YYYY` alongside ISO dates, count Unicode grapheme clusters (`BreakIterator`), detect Aadhaar/PAN PII, and stamp Hindi/Devanagari + `₹` glyphs cleanly inside PDFs using HarfBuzz `StaticLayout` XObjects without `WinAnsiEncoding` crashes.
* **Pre-Wired Language Roadmap:** `:core:i18n` cleanly isolates locale packs (`ui_*.json`, `tools_*.json`, CLDR plurals) and typography/RTL direction support for upcoming regional Indian (`mr`, `bn`, `ta`, `te`, `kn`, `gu`, `ml`) and international (`es`, `fr`, `de`, `ja`, `ar`, `ur`) expansions.

---

## Why WrapKit Is Built Safety-First

1. **Manifest-Enforced Network Isolation (`NetworkIsolationManifestTest`):**
   * Network and legacy storage permissions are explicitly blocked with `tools:node="remove"` in [AndroidManifest.xml](app/src/main/AndroidManifest.xml) and gated in CI tests + release APK `aapt2` checks.
   * Zero telemetry, analytics SDKs, crash reporters, or background sync services.
2. **Honest Android Trust Boundaries ([PRIVACY.md](PRIVACY.md)):**
   * If you pick cloud-hosted files inside Android's Photo Picker or a cloud `DocumentsProvider`, that system provider may fetch the file locally before passing a `content://` URI to WrapKit.
   * Files saved or shared out via Android's Sharesheet / SAF are handled by whichever external app you choose.
3. **Ephemeral Job Workspace (`EphemeralWorkspaceManager`):**
   * Temporary intermediates are staged only in app-private `cacheDir/ephemeral_work/` using per-job AES-256-GCM keys and wiped cleanly after completion, cancellation, or app restart.
   * Sensitive screens (`Security`, `PDF Redactor`, `JWT Inspector`, `TOTP`, `Shamir Secret Share`) automatically enable Android `FLAG_SECURE`, and optional `BiometricPrompt` gating is available in Settings.
4. **Adversarially Tested High-Risk Engines:**
   * **Secure PDF Redactor (`pdf-redact`):** Strips interactive annotations, AcroForm widgets, hidden OCG layers, XMP/Info metadata, and incremental save history, then rasterizes & regenerates a fresh flattened PDF audited against `PDFTextStripper` and raw byte leaks.
   * **RE2/J Linear Regex (`re2j`):** Prevents catastrophic ReDoS backtracking on untrusted expressions.
   * **Zip-Slip & Zip-Bomb Protection (`ZipSecurityGuard`):** Enforces canonical target paths, entry caps, uncompressed byte limits, and compression ratio bounds during archive extraction.
   * **XXE & Script Stripping:** XML Formatter and SVG Sanitizer disable `DOCTYPE` & external entities and remove `<script>`, `on*` handlers, `<foreignObject>`, and unsafe URIs.

---

## Full 12-Category Tool Suite (`139` Tools)

* **Images:** Photo Transform & Filter, Image Privacy Pixelate, Image Compressor, Image Resizer, Image Converter (`PNG`/`JPEG`/`WebP`), Batch Image Optimizer, EXIF Viewer & Stripper, Images to PDF, Palette from Image, Offline QR Scanner, Vector SVG-to-PNG (`AndroidSVG`), App Icon & Favicon Pack Generator, Collage & Stitcher, Colorblindness Simulator, Image-to-ASCII Art, PNG LSB Steganography.
* **PDF:** Secure PDF Redactor, Interactive Draw & Sign PDF (handwritten signature pad + vector export), PDF Viewer/Text & Metadata Extractor, Merge PDF, Split & Extract PDF, PDF Page Organizer, PDF Size Compressor, PDF Watermark Stamp (HarfBuzz Indic + `₹`), PDF Password Protect (AES-256), Remove PDF Metadata, PDF Page Numbers, Extract Embedded PDF Images, N-Up Sheet Imposition, Offline Markdown/HTML-to-PDF.
* **Data:** CSV Studio & Viewer, CSV Cleaner & Normalizer, JSON <-> CSV, Statistics & Quartiles (`BigDecimal`), List & Set Ops (`Union`/`Intersect`/`Diff`), Markdown Table <-> CSV, SQL `INSERT` Generator from CSV, CSV Frequency Histogram, Linear Regression & Forecast.
* **Developer:** JSON Formatter, JSON Validator, JSON Semantic Diff, JSON Minify & Key Sort, JWT Decoder & HMAC Verifier, XML Formatter, SQL Formatter, YAML <-> JSON Converter, `.env`/INI/TOML Converter, Base64 Codec, URL Codec, Escape/Unescape Codec, Number Base & ASCII Table, UUID v4/v7 Generator, Timestamp Converter, Hash Generator (`SHA-256`/`384`/`512`/`MD5`/HMAC), RE2/J Regex Tester, Cron Explainer & Next Runs, CIDR & IPv4/IPv6 Subnet Calc, Unix `chmod` Calc, `curl` Command Parser, HTTP Status & MIME Reference.
* **Text:** Word & Char Counters (Unicode grapheme aware), Case Converter, Slugify & URL Name Generator (Devanagari transliteration), Text Cleaner, Line Sort/Dedup/Shuffle/Reverse, Invisible Character & Homoglyph Cleaner, Morse & NATO Phonetic Codec, RE2/J Entity Extractor, Text Similarity (`Jaccard`/`Levenshtein`), Markdown Preview (sanitized), Text Diff Checker, Find & Replace (RE2/J).
* **Design:** Color & WCAG 2.1 Contrast (`HEX`/`RGB`/`HSL`/`OKLCH`), Tailwind-Style Color Shades (`50`–`950`), Fluid Type Scale Generator, CSS & Compose Gradient Builder, Box Shadow Token Builder, Cubic-Bezier & Spring Easing Curves, Palette from Image, SVG Sanitizer & Path Inspector.
* **Files:** File Inspector & Hex Dump (`SHA-256`, Shannon entropy), File Checksum Verifier, Duplicate File Finder, ZIP Archive Creator, ZIP Archive Inspector, ZIP Tree Viewer, Safe ZIP Extractor, Binary File Compare, Line Ending (`CRLF`/`LF`) & UTF-8 BOM Fixer, Batch Rename Previewer.
* **Business:** Offline PDF Invoice Builder (`BigDecimal` + Indian grouping/`₹`), Tax & Discount Calculator, Margin & Markup Calculator, Compound Interest Schedule, Loan & EMI Amortization, ROI & Break-Even Analyzer, Freelance Hourly Rate Calculator, Offline Custom Currency Converter, SaaS MRR & Churn Modeler, Split Bill & Tip Calculator.
* **Security:** Password Generator, Passphrase Generator (Diceware), Password Strength Audit, AES-256-GCM Text Cipher, File AES-256-GCM Encrypt/Decrypt (`PBKDF2WithHmacSHA256`), TOTP 2FA Inspector (`otpauth://`), Shamir Secret Sharing (`GF(256)`), PEM X.509 Certificate Inspector, Text PII Redactor (with Aadhaar/PAN patterns), Secure PDF Redactor, PDF Protect / Scrub, EXIF & Media Metadata Strippers.
* **Media:** Audio & Video Container Inspector, Video Trim & Compress (`Media3`), Video Crop & Aspect Ratio (`Media3`), Video Speed & Reverse/Mute (`Media3`), Video-to-Animated GIF (`GIF89a`), AAC Audio Extractor & Trimmer (`Media3`), Audio Gain & Fade (`WAV`/`PCM`), Audio Waveform Visualizer, Video Frame Extractor, Lossless Metadata Container Remuxer, `SRT`/`VTT` Subtitle Editor & Time-Shifter.
* **Utilities & Social:** Offline QR Generator & Live CameraX/ZXing Scanner, Unit Converter, Percentage Calc, Date Diff & Workdays, World Timezone Planner, Screen DPI & Aspect Ratio, BMI/BMR/Macro Calc, Age & Milestone Calc, Random Dice/Coin/Spinner Picker, Roman Numeral Codec, Social Screenshot Studio, Social Grid Splitter (`3x1`..`3x3`), Reel/Short Safe-Zone Overlay, UTM Tracking Link Cleaner, Social Bio Formatter, Hashtag Set Dedup & Organizer.

---

## Architecture & Modules (`11` Modules)

```text
app                 Compose navigation shell, 4-card onboarding, Share Sheet ingestion, Hilt DI, Baseline Profiles
core:model          ToolEngine<I, O>, ToolDefinition, ResourcePolicy, Theme/Numeral/History contracts
core:i18n           Pure-JVM EN/HI packs, IndicTransliterator, LocaleNumberNormalizer, CLDR plurals, roadmap slots
core:security       NetworkIsolationPolicy, EphemeralWorkspaceManager, MagicByteSniffer, ZipSecurityGuard, RE2/J, Biometrics
core:storage        DocumentAccessManager (ContentResolver/SAF streams), Room DB, DataStore
core:catalog        Deduplicated ToolRegistry, bilingual + Hinglish phonetic search, file-sniffing drop suggestions
core:designsystem   Daylight Paper / Obsidian Studio / Pure AMOLED themes, script-aware typography, Tactile UI components
core:ui-workbench   Unified adaptive Phone/Tablet Studio shell, CSV Studio, Image canvas, Signature Pad, CameraX QR extension
engines:pure        83 pure JVM engines (strictly zero Android/Compose dependencies)
engines:platform    56 Android engines (Images, PDFBox + HarfBuzz + PdfRenderer + AndroidSVG, Media3 Transformer, ZIP/Files)
benchmark           Jetpack Macrobenchmark startup and frame-timing harness targeting release builds
```

---

## Build & Sign from Source

### Prerequisites
* **JDK 21** (`JAVA_HOME` configured)
* **Android SDK** (`compileSdk` API 37 minor 1, `build-tools` 36.1.0+, Android SDK Platform 36)

### Commands
```bash
# Clone the repository
git clone https://github.com/abhayguptas/wrapkit.git
cd wrapkit

# Build debug APK
./gradlew assembleDebug

# Run static analysis, license audit, and JVM unit tests across all modules
./gradlew detekt :app:licenseeAndroidRelease :app:testDebugUnitTest :core:i18n:test :core:catalog:test :core:security:testDebugUnitTest :core:storage:testDebugUnitTest :core:ui-workbench:testDebugUnitTest :engines:pure:test :engines:platform:testDebugUnitTest

# Run Lint, Macrobenchmark APK, and signed release APK + AAB
./gradlew :app:lintVitalRelease :benchmark:assembleBenchmark :app:assembleRelease :app:bundleRelease
```

### Release Signing Setup
To produce **signed APK (v2 + v3) and App Bundle (`.aab`)** artifacts locally, supply credentials via a gitignored root `keystore.properties` file (or environment variables `WRAPKIT_KEYSTORE_PATH`, `WRAPKIT_STORE_PASSWORD`, `WRAPKIT_KEY_ALIAS`, `WRAPKIT_KEY_PASSWORD`):
```properties
storeFile=/absolute/path/to/wrapkit-release.jks
storePassword=...
keyAlias=wrapkit_release
keyPassword=...
```
In GitHub Actions (`.github/workflows/release.yml`), tag pushes matching `v*.*.*` automatically decode `WRAPKIT_KEYSTORE_BASE64`, `WRAPKIT_STORE_PASSWORD`, `WRAPKIT_KEY_ALIAS`, and `WRAPKIT_KEY_PASSWORD` from encrypted repository Secrets, verify `apksigner` / `jarsigner` + `aapt2` zero-network permissions, and attach signed `WrapKit-<tag>.apk`, `WrapKit-<tag>.aab`, and `SHA256SUMS.txt` to the GitHub Release.

---

## License

WrapKit is licensed under the **GNU General Public License v3.0 or later ([LICENSE](LICENSE))**.  
Third-party library attributions are documented in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
Publicly redistributed forks should change the Android `applicationId`, app name, and icon set to avoid confusing users about official signed builds.
