# Third-Party Open Source Attributions

WrapKit is built cleanly on open-source software without proprietary tracking or network SDKs. Core libraries declared in `gradle/libs.versions.toml` include:

| Library | Group / Artifact | License | Usage in WrapKit |
| :--- | :--- | :--- | :--- |
| **AndroidX Jetpack** (Compose, Core, Lifecycle, Navigation, Room, DataStore, WorkManager, CameraX, Biometric, ExifInterface, ProfileInstaller, SplashScreen) | `androidx.*` | Apache License 2.0 | UI shell, local storage, CameraX preview, biometrics, EXIF, baseline profile |
| **AndroidX Media3** (`media3-transformer`, `media3-effect`, `media3-common`) | `androidx.media3:*` | Apache License 2.0 | Offline on-device video/audio inspection, trimming, scaling, AAC extraction |
| **Kotlin & Coroutines / Serialization / Immutable Collections** | `org.jetbrains.kotlin*` / `org.jetbrains.kotlinx*` | Apache License 2.0 | Language runtime, structured concurrency, JSON serialization |
| **Dagger Hilt** | `com.google.dagger:hilt-android` | Apache License 2.0 | Compile-time dependency injection |
| **PdfBox-Android** | `com.tom-roush:pdfbox-android` | Apache License 2.0 | Offline PDF inspection, merging, splitting, watermarking, protection, and redaction audit |
| **Google RE2/J** | `com.google.re2j:re2j` | BSD 3-Clause License | Linear-time ReDoS-resistant regex matching |
| **ZXing Core** | `com.google.zxing:core` | Apache License 2.0 | Offline QR generation and barcode/QR decoding |
| **BouncyCastle** (`bcprov-jdk18on`, `bcpkix-jdk18on`) | `org.bouncycastle:*` | MIT / Bouncy Castle License | Cryptographic primitives & PDFBox security dependency |
| **Testing Stack** (`junit`, `truth`, `turbine`, `espresso`) | `junit:junit`, `com.google.truth:truth`, `app.cash.turbine:turbine` | EPL-1.0 / Apache-2.0 | Automated unit and instrumented test verification |

Consult individual Maven artifact POMs / `LICENSE` notices inside transitive dependency archives for full upstream copyright notices.
