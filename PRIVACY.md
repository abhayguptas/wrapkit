# WrapKit Privacy Policy

**Promise:** *No network permission. No uploads. Local processing.*

## 1. Zero Data Collection or Network Access
WrapKit (`dev.wrapkit.android`) removes and omits Android network permissions (`INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE`) as well as legacy broad external-storage permissions at Android manifest merge time.

* **No analytics, telemetry, crash SDKs, ads, or user accounts** exist in the application.
* **No background synchronization:** Files, clipboard text, camera frames, and outputs remain strictly inside your device memory and app-private storage (`cacheDir/ephemeral_work/`).

## 2. Optional Permissions & Triggering Conditions
* **Camera (`CAMERA`):** Requested **only** when you tap **Open Camera** inside **Offline QR & Barcode Scanner**. Camera frames are decoded strictly on-device via ZXing (`MultiFormatReader`) and immediately discarded.
* **Biometrics (`USE_BIOMETRIC` / `USE_FINGERPRINT`):** Used **only** if you explicitly turn on **Biometric lock for sensitive tools** in Settings.

## 3. Local Storage Separation
1. **Preferences & Tool History:** Theme selection, favorites, and tool usage timestamps live locally in DataStore/Room and can be cleared individually anytime.
2. **Recent File Metadata:** Display names, sizes, detected types, and timestamps can be disabled or cleared in Settings without affecting preferences.
3. **Retained Encrypted Copies (OFF by default):** WrapKit does not keep copies of your opened files unless you explicitly enable optional encrypted copy retention (AES-256-GCM backed by Android Keystore).
4. **Ephemeral Job Workspace:** Temporary intermediate files live exclusively inside app-private `cacheDir/ephemeral_work/`, protected per-job by ephemeral AES-256-GCM keys and deleted automatically after each task finishes, fails, cancels, or restarts.
5. **Clipboard:** Clipboard data is never read automatically in the background; it is read **only** when you explicitly tap **Paste**.

## 4. Honest Android Trust Boundaries
* **Cloud-Backed Photo Picker / Document Providers:** If you choose a photo or file stored in a cloud service through Android's Photo Picker or a third-party `DocumentsProvider`, that external provider may download the file onto your device before sharing its `content://` URI with WrapKit.
* **Sharing or Exporting Out:** When you tap **Save** or **Share**, the exported file is handed to the file manager or destination app you selected.
* **No-Cloud Backup:** `android:allowBackup="false"` and strict `dataExtractionRules.xml` exclude WrapKit app data from Android Auto Backup and device-to-device transfers.

Use **Settings -> Erase All Local Data** to wipe all locally stored history, metadata, preferences, and temporary caches at once.
