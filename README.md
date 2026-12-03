<div align="center">

<img src="docs/assets/wrapkit-icon.png" width="112" alt="WrapKit App Icon" />

<h1>WrapKit</h1>

<p><strong>No network permission. No uploads. Local processing.</strong></p>

<p>
A native Android offline utility suite (Kotlin + Jetpack Compose) bringing <strong>139 tools across 12 categories</strong> directly onto your device — with zero internet permissions, hardware-backed encryption helpers, RE2/J linear-time regex safety, structural PDF redaction, and offline Media3 video/audio processing.
</p>

<p>
  <a href="https://github.com/abhayguptas/wrapkit/actions/workflows/ci.yml"><img alt="WrapKit CI" src="https://img.shields.io/github/actions/workflow/status/abhayguptas/wrapkit/ci.yml?branch=main&style=for-the-badge&label=CI"></a>
  <a href="https://github.com/abhayguptas/wrapkit/releases"><img alt="Latest Release" src="https://img.shields.io/github/v/release/abhayguptas/wrapkit?style=for-the-badge&color=215A44"></a>
  <a href="LICENSE"><img alt="License: GPL-3.0-or-later" src="https://img.shields.io/badge/License-GPL%203.0--or--later-215A44?style=for-the-badge"></a>
  <img alt="Network Permission: None" src="https://img.shields.io/badge/INTERNET%20Permission-NONE-14161A?style=for-the-badge">
  <img alt="Android 8.0+ (API 26+)" src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-4D6FFF?style=for-the-badge">
  <img alt="Tools: 139" src="https://img.shields.io/badge/Tools-139%20Offline-FFD84D?style=for-the-badge&labelColor=14161A">
</p>

</div>

---

## Screenshots

| Home (Daylight Paper) | Home (Obsidian Dark) | Tools Catalog (139 Tools) | Design & WCAG Studio |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/prod_home_light.png" width="210" alt="WrapKit Home Light" /> | <img src="docs/screenshots/prod_home_dark.png" width="210" alt="WrapKit Home Dark" /> | <img src="docs/screenshots/prod_tools_catalog.png" width="210" alt="WrapKit Tools Catalog" /> | <img src="docs/screenshots/prod_color_wcag_tool.png" width="210" alt="Color and WCAG Contrast" /> |

---

## Download & Verify

> [!NOTE]
> WrapKit omits `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `READ_EXTERNAL_STORAGE`, and `WRITE_EXTERNAL_STORAGE` from its Android manifest. All releases are built cleanly and verified with `apksigner` and `aapt2`.

* **Direct APK (GitHub Releases):** Download the signed `app-release.apk` (~`7.1 MB`) from the **Releases** page once published (Android 8.0 / API 26+).
* **Obtainium:** Add [`https://github.com/abhayguptas/wrapkit`](https://github.com/abhayguptas/wrapkit) in [Obtainium](https://obtainium.im/) to receive automatic signed APK updates directly from GitHub Releases.
* **Signing Certificate Fingerprint (Official Release Key):**
  ```text
  SHA-256: 9f:b0:b2:8f:77:63:af:ef:79:fc:e8:a9:5e:26:5a:2f:35:8c:e3:bf:e7:f9:be:c6:37:59:0d:2a:64:41:f6:90
  ```
  Verify any downloaded APK locally with Android build-tools:
  ```bash
  apksigner verify --verbose --print-certs WrapKit-release.apk
  ```

---

## Why WrapKit Is Built Safety-First

1. **Manifest-Enforced Network Isolation (`NetworkIsolationManifestTest`):**
   * Network and legacy storage permissions are explicitly blocked with `tools:node="remove"` in [AndroidManifest.xml](app/src/main/AndroidManifest.xml) and gated in CI tests.
   * Zero telemetry, analytics SDKs, crash reporters, or background sync services.
2. **Honest Android Trust Boundaries ([PRIVACY.md](PRIVACY.md)):**
   * If you pick cloud-hosted files inside Android's Photo Picker or a cloud `DocumentsProvider`, that system provider may fetch the file locally before passing a `content://` URI to WrapKit.
   * Files saved or shared out via Android's Sharesheet / SAF are handled by whichever external app you choose.
3. **Ephemeral Job Workspace (`EphemeralWorkspaceManager`):**
   * Temporary intermediates are staged only in app-private `cacheDir/ephemeral_work/` using per-job AES-256-GCM keys and wiped cleanly after completion, cancellation, or app restart.
   * Sensitive screens (`Security`, `PDF Redactor`, `JWT Inspector`) automatically enable Android `FLAG_SECURE`, and optional `BiometricPrompt` gating is available in Settings.
4. **Adversarially Tested High-Risk Engines:**
   * **Secure PDF Redactor (`pdf-redact`):** Strips interactive annotations, AcroForm widgets, hidden OCG layers, XMP/Info metadata, and incremental save history, then rasterizes & regenerates a fresh flattened PDF audited against `PDFTextStripper` and raw byte leaks.
   * **RE2/J Linear Regex (`re2j`):** Prevents catastrophic ReDoS backtracking on untrusted expressions.
   * **Zip-Slip & Zip-Bomb Protection (`ZipSecurityGuard`):** Enforces canonical target paths, entry caps, uncompressed byte limits, and compression ratio bounds during archive extraction.
   * **XXE & Script Stripping:** XML Formatter and SVG Sanitizer disable `DOCTYPE` & external entities and remove `<script>`, `on*` handlers, `<foreignObject>`, and unsafe URIs.

---

## Full 12-Category Tool Suite (`139` Tools)

* **Images:** Photo Transform & Filter, Image Privacy Pixelate, Image Compressor, Image Resizer, Image Converter (`PNG`/`JPEG`/`WebP`), Batch Image Optimizer, EXIF Viewer & Stripper, Images to PDF, Palette from Image, Offline QR Scanner, Vector SVG-to-PNG (`AndroidSVG`), App Icon & Favicon Pack Generator, Collage & Stitcher, Colorblindness Simulator, Image-to-ASCII Art, PNG LSB Steganography.
* **PDF:** Secure PDF Redactor, Interactive Draw & Sign PDF (handwritten signature pad + vector export), PDF Viewer/Text & Metadata Extractor, Merge PDF, Split & Extract PDF, PDF Page Organizer, PDF Size Compressor, PDF Watermark Stamp, PDF Password Protect (AES-256), Remove PDF Metadata, PDF Page Numbers, Extract Embedded PDF Images, N-Up Sheet Imposition, Offline Markdown/HTML-to-PDF.
* **Data:** CSV Studio & Viewer, CSV Cleaner & Normalizer, JSON <-> CSV, Statistics & Quartiles (`BigDecimal`), List & Set Ops (`Union`/`Intersect`/`Diff`), Markdown Table <-> CSV, SQL `INSERT` Generator from CSV, CSV Frequency Histogram, Linear Regression & Forecast.
* **Developer:** JSON Formatter, JSON Validator, JSON Semantic Diff, JSON Minify & Key Sort, JWT Decoder & HMAC Verifier, XML Formatter, SQL Formatter, YAML <-> JSON Converter, `.env`/INI/TOML Converter, Base64 Codec, URL Codec, Escape/Unescape Codec, Number Base & ASCII Table, UUID v4/v7 Generator, Timestamp Converter, Hash Generator (`SHA-256`/`384`/`512`/`MD5`/HMAC), RE2/J Regex Tester, Cron Explainer & Next Runs, CIDR & IPv4 Subnet Calc, Unix `chmod` Calc, `curl` Command Parser, HTTP Status & MIME Reference.
* **Text:** Word & Char Counters, Case Converter, Slugify & URL Name Generator, Text Cleaner, Line Sort/Dedup/Shuffle/Reverse, Invisible Character & Homoglyph Cleaner, Morse & NATO Phonetic Codec, RE2/J Entity Extractor, Text Similarity (`Jaccard`/`Levenshtein`), Markdown Preview (sanitized), Text Diff Checker, Find & Replace (RE2/J).
* **Design:** Color & WCAG 2.1 Contrast (`HEX`/`RGB`/`HSL`/`OKLCH`), Tailwind-Style Color Shades (`50`–`950`), Fluid Type Scale Generator, CSS & Compose Gradient Builder, Box Shadow Token Builder, Cubic-Bezier & Spring Easing Curves, Palette from Image, SVG Sanitizer & Path Inspector.
* **Files:** File Inspector & Hex Dump (`SHA-256`, Shannon entropy), File Checksum Verifier, Duplicate File Finder, ZIP Archive Creator, ZIP Archive Inspector, ZIP Tree Viewer, Safe ZIP Extractor, Binary File Compare, Line Ending (`CRLF`/`LF`) & UTF-8 BOM Fixer, Batch Rename Previewer.
* **Business:** Offline PDF Invoice Builder, Tax & Discount Calculator (`BigDecimal`), Margin & Markup Calculator, Compound Interest Schedule, Loan & EMI Amortization (`BigDecimal`), ROI & Break-Even Analyzer, Freelance Hourly Rate Calculator, Offline Custom Currency Converter, SaaS MRR & Churn Modeler, Split Bill & Tip Calculator.
* **Security:** Password Generator, Passphrase Generator (Diceware), Password Strength Audit, AES-256-GCM Text Cipher, File AES-256-GCM Encrypt/Decrypt (`PBKDF2WithHmacSHA256`), TOTP 2FA Inspector (`otpauth://`), Shamir Secret Sharing (`GF(256)`), PEM X.509 Certificate Inspector, Text PII Redactor, Secure PDF Redactor, PDF Protect / Scrub, EXIF & Media Metadata Strippers.
* **Media:** Audio & Video Container Inspector, Video Trim & Compress (`Media3`), Video Crop & Aspect Ratio (`Media3`), Video Speed & Reverse/Mute (`Media3`), Video-to-Animated GIF (`GIF89a`), AAC Audio Extractor & Trimmer (`Media3`), Audio Gain & Fade (`WAV`/`PCM`), Audio Waveform Visualizer, Video Frame Extractor, Lossless Metadata Container Remuxer, `SRT`/`VTT` Subtitle Editor & Time-Shifter.
* **Utilities & Social:** Offline QR Generator & Live CameraX/ZXing Scanner, Unit Converter, Percentage Calc, Date Diff & Workdays, World Timezone Planner, Screen DPI & Aspect Ratio, BMI/BMR/Macro Calc, Age & Milestone Calc, Random Dice/Coin/Spinner Picker, Roman Numeral Codec, Social Screenshot Studio, Social Grid Splitter (`3x1`..`3x3`), Reel/Short Safe-Zone Overlay, UTM Tracking Link Cleaner, Social Bio Formatter, Hashtag Set Dedup & Organizer.

---

## Architecture & Modules

```text
app                 Compose navigation shell, Share Sheet ingestion, Hilt DI, Baseline Profiles
core:model          ToolEngine<I, O>, ToolDefinition, ResourcePolicy, Theme/History contracts
core:security       NetworkIsolationPolicy, EphemeralWorkspaceManager, MagicByteSniffer, ZipSecurityGuard, RE2/J, Biometrics
core:storage        DocumentAccessManager (ContentResolver/SAF streams), Room DB, DataStore
core:catalog        Deduplicated ToolRegistry, fuzzy search, file-sniffing drop suggestions
core:designsystem   Daylight Paper / Obsidian Studio / Pure AMOLED themes, custom Tactile cards/dialogs/search bars
core:ui-workbench   Unified adaptive Phone/Tablet Studio shell, CSV Studio, Image canvas, CameraX QR extension
engines:pure        83 pure JVM engines (strictly zero Android/Compose dependencies)
engines:platform    56 Android engines (Images, PDFBox + PdfRenderer + AndroidSVG, Media3 Transformer, ZIP/Files, CameraX/ZXing)
benchmark           Jetpack Macrobenchmark startup and frame-timing harness targeting release builds
```

---

## Build from Source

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

# Run static analysis, license audit, and JVM unit tests across every module
./gradlew detekt :app:licenseeAndroidRelease :app:testDebugUnitTest :core:catalog:test :core:security:testDebugUnitTest :core:ui-workbench:testDebugUnitTest :engines:pure:test :engines:platform:testDebugUnitTest

# Run lint, Macrobenchmark APK, and release build (unsigned unless keystore.properties / env vars are configured)
./gradlew :app:lintVitalRelease :benchmark:assembleBenchmark :app:assembleRelease
```

To produce a **signed release APK/AAB**, supply credentials via a gitignored root `keystore.properties` file (or environment variables `WRAPKIT_KEYSTORE_PATH`, `WRAPKIT_STORE_PASSWORD`, `WRAPKIT_KEY_ALIAS`, `WRAPKIT_KEY_PASSWORD`):
```properties
storeFile=/absolute/path/to/your-release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

---

## Contributing & Community

* Read [CONTRIBUTING.md](CONTRIBUTING.md) for code architecture boundaries (`:engines:pure` purity rule, network isolation gates, `ResourcePolicy` limits) and a step-by-step guide to adding new tools.
* Review [SECURITY.md](SECURITY.md) for private security disclosures and [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) for community expectations.

## License

WrapKit is licensed under the **GNU General Public License v3.0 or later ([LICENSE](LICENSE))**.  
Third-party library attributions are documented in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
Publicly redistributed forks should change the Android `applicationId`, app name, and icon set to avoid confusing users about official signed builds.
