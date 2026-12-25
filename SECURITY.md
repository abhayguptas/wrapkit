# WrapKit Security Policy

Security and predictable offline execution are core design requirements of WrapKit.

## Supported Versions

| Version | Supported |
| :--- | :--- |
| `1.1.x` (Latest Release) | Yes |
| `1.0.x` | Upgrade to `1.1.x` |
| `< 1.0.0` | No (Upgrade) |

## High-Priority Security Scope

We especially welcome security audits and vulnerability reports covering:

1. **Network Isolation Regressions:** Any manifest, library, Intent, WebView, or dependency change that introduces `INTERNET`, `ACCESS_NETWORK_STATE`, or unrequested network calls.
2. **PDF Redaction Leaks:** Any case where content processed by **Secure PDF Redactor (`pdf-redact`)** remains searchable via `PDFTextStripper`, extractable via raw PDF operators, comments, form fields, OCG hidden layers, XMP packets, or document info dictionaries.
3. **Parser & Archive Safety:** Zip-Slip traversal or Zip-Bomb decompression bypasses in `ZipSecurityGuard`, XXE/DOCTYPE entity injection in `XmlFormatterEngine`/`SvgSanitizerEngine`, XSS/script vectors in `MarkupSanitizer`, or ReDoS backtracking regressions.
4. **Resource Exhaustion / OOM:** Specially crafted files bypassing `ResourcePolicy` caps, pixel-bound guards, or ephemeral key destruction.

## Reporting a Vulnerability

Please report security issues **privately** before opening a public issue:
* Use GitHub's **Private Vulnerability Reporting** ("Security -> Advisories -> Report a vulnerability") on the repository.
* Include your Android version, app version/commit, reproduction steps, and (when possible) a non-sensitive sample payload demonstrating the issue.

Public issues should only be opened for non-sensitive bugs or once a fix has been coordinated.


## Security Verification & Code Map

Use this map to verify WrapKit's security claims directly in the source. Each row points to the code that implements a guarantee and, where available, the automated guard that checks it.

| Security claim | Where to verify | Automated guard |
| :--- | :--- | :--- |
| No `INTERNET` or `ACCESS_NETWORK_STATE` permission (network isolation) | `app/src/main/AndroidManifest.xml`; `core/security/src/main/kotlin/dev/wrapkit/core/security/NetworkIsolationPolicy.kt` | `core/security/src/test/kotlin/dev/wrapkit/core/security/NetworkIsolationManifestTest.kt`; `.github/workflows/ci.yml` |
| Ephemeral workspace creation and cleanup | `core/security/src/main/kotlin/dev/wrapkit/core/security/EphemeralWorkspaceManager.kt` | - |
| Zip-Slip traversal and Zip-Bomb decompression guards | `core/security/src/main/kotlin/dev/wrapkit/core/security/ZipSecurityGuard.kt` | - |
| Markup sanitization | `core/security/src/main/kotlin/dev/wrapkit/core/security/MarkupSanitizer.kt` | - |
| Linear-time regex execution (ReDoS resistance) | `core/security/src/main/kotlin/dev/wrapkit/core/security/LinearRegexEngine.kt` | - |
| Structural PDF redaction | `feature/pdf/src/main/kotlin/dev/wrapkit/feature/pdf/PlatformPdfRedactorEngine.kt` | `feature/pdf/src/test/kotlin/dev/wrapkit/feature/pdf/PdfRedactionSecurityTest.kt` |
| Resource limits for tool execution | `ResourcePolicy` in `core/model/src/main/kotlin/dev/wrapkit/core/model/ToolContracts.kt` | - |
