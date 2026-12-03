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
