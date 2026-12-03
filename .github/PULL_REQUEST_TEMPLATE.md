## Summary

Describe the changes made in this PR and which tool(s) or module(s) are affected.

## Architecture & Security Verification

- [ ] **Zero network permissions:** Verified no `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, or telemetry SDK was added (`NetworkIsolationManifestTest` passes).
- [ ] **Module boundaries:** `:engines:pure` still contains zero `android.*` or `androidx.*` imports.
- [ ] **Ephemeral files & caps:** Temp artifacts stay inside `context.workspace` and enforce `ResourcePolicy` limits + `context.checkCancelled()`.
- [ ] **Tests & Build:** All unit tests, `:app:lintVitalRelease`, and `:app:assembleRelease` pass locally.
- [ ] **Visual QA (if UI changed):** Tested on both Daylight Paper (Light) and Obsidian Studio (Dark).
