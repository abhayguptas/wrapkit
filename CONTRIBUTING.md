# Contributing to WrapKit

Thank you for helping improve WrapKit! Because WrapKit is a privacy-focused, offline-first Android suite, every pull request must preserve strict architectural, security, and UI invariants.

---

## 1. Local Development Setup

1. Install **JDK 21** (`JAVA_HOME` pointing to Java 21) and **Android Studio / Android SDK** with API 36/37 platforms and Build-Tools 36.1.0+.
2. Set `sdk.dir=/path/to/Android/sdk` inside gitignored `local.properties` (Android Studio generates this automatically).
3. Build and run static checks, license audit, and JVM unit tests:
   ```bash
   ./gradlew detekt :app:licenseeAndroidRelease :benchmark:assembleBenchmark assembleDebug :app:testDebugUnitTest :core:i18n:test :core:catalog:test :core:security:testDebugUnitTest :core:ui-workbench:testDebugUnitTest :engines:pure:test :engines:platform:testDebugUnitTest
   ```
4. For instrumented UI & real ART PDF redaction tests, start an Android emulator (`API 26–36`) and run:
   ```bash
   ./gradlew :app:connectedDebugAndroidTest
   ```

---

## 2. Non-Negotiable Architecture Rules

1. **Zero Network Permissions:**
   * Never add `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, telemetry SDKs, crash SDKs, or external HTTP clients to any module.
   * `NetworkIsolationManifestTest` fails automatically if any transitive AAR pulls network permissions into the merged manifest.
2. **Keep `:engines:pure` Android-Free:**
   * Code inside `:engines:pure` MUST contain zero `android.*` or `androidx.*` imports.
   * Use `:engines:platform` whenever Android APIs (`Bitmap`, `PdfRenderer`, `PDFBoxResourceLoader`, `Media3`, `MediaMetadataRetriever`, `ContentResolver`) are required.
3. **Central File Access Only:**
   * Engines receive abstracted `InputStreamSource` handles — never assume `content://` maps directly to filesystem paths and never read clipboard outside explicit user actions.
   * Stage intermediate files exclusively via `context.workspace.allocateTempFile(...)` inside `EphemeralWorkspaceManager` so temporary artifacts remain encrypted per-job and get wiped on completion/cancellation.
4. **Resource Safety & Cancellation:**
   * Respect `ResourcePolicy` limits (`maxInputBytes`, `maxTextChars`, `maxImagePixels`, `maxPdfPages`).
   * Call `context.checkCancelled()` inside processing loops, report meaningful progress, and never execute blocking work on Android's main thread.
5. **Financial & Security Tooling Invariants:**
   * Monetary/tax calculations must use `BigDecimal` (`RoundingMode.HALF_UP`), never `Double`/`Float`.
   * Untrusted regex tooling must use Google **RE2/J** (never Java backtracking `Pattern` on arbitrary patterns).
   * XML/SVG parsers must disable `DOCTYPE` declarations and external entities.
   * Any tool handling sensitive user secrets/redactions must mark `isSensitive = true` on its `ToolDefinition` so `FLAG_SECURE` activates automatically.

---

## 3. How to Add a New Tool (4 Steps)

1. **Implement `ToolEngine<I, O>`:**
   * Choose `:engines:pure` (JVM-only) or `:engines:platform` (Android APIs).
   * Assign a unique kebab-case `id`, single `primaryCategory`, relevant `categories`, `acceptedInputTypes`, appropriate `WorkspaceArchetype`, `ResourcePolicy`, and `options`.
   * Implement clear, user-helpful `validate(...)` messages and cancellable `execute(...)`.
2. **Register the Engine:**
   * Append your engine instance in `PureEngines.all()` or `PlatformEngines.all(context)`. `ToolRegistry` enforces unique IDs automatically.
3. **Update UI End-to-End Verification (if tool count changes):**
   * Verify `ToolsBrowserScreen` category filters and update any exact tool-count assertion in `WrapKitEndToEndUiTest.kt` if needed.
4. **Write Focused Tests:**
   * Add unit tests covering happy paths, malformed/empty input validation, and security/resource edge cases (`engines/pure/src/test` or `engines/platform/src/test`), plus instrumented tests on real Android ART when touching Canvas/Bitmap/PDFBox/Media3 APIs.

---

## 4. UI & Design Guidelines

* Reuse design tokens from `:core:designsystem` (`WrapKitTheme.colors`, `WrapKitTheme.typography`) — never hardcode bright neon colors or raw `AlertDialog` popups (use `TactileCard`, `TactileButton`, `WrapKitOverlayDialog`, `WrapKitSearchField`).
* Test all UI changes across **Daylight Paper (Light)**, **Obsidian Studio (Dark)**, and **Pure AMOLED**, ensuring dynamic edge-to-edge inset readability and `>= 48dp` interactive touch targets.

---

## 5. Pull Request Checklist

* [ ] No `INTERNET` or broad storage permissions added (`NetworkIsolationManifestTest` passes).
* [ ] Zero `android.*` / `androidx.*` imports in `:engines:pure`.
* [ ] `detekt`, `:app:licenseeAndroidRelease`, all unit tests, `:app:lintVitalRelease`, `:benchmark:assembleBenchmark`, and `:app:assembleRelease` succeed cleanly.
* [ ] New UI screenshots attached for visual layout changes (Light + Dark).
