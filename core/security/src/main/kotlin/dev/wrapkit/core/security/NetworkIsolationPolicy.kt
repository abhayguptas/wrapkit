package dev.wrapkit.core.security

/**
 * Defines WrapKit's network isolation guarantees and transparent trust boundaries.
 */
object NetworkIsolationPolicy {
    const val PROMISE_HEADLINE = "No network permission. No uploads. Local processing."
    const val PROMISE_DETAIL =
        "WrapKit omits INTERNET and network-state permissions in its manifest and processes all " +
            "supported files strictly on your device. No telemetry, analytics, or file uploads exist."
    const val TRUST_BOUNDARY_NOTE =
        "Cloud-backed Android Photo Picker items or third-party cloud document providers may " +
            "download your selected file onto your device before passing a content URI to WrapKit. " +
            "Files exported or shared out of WrapKit are handled by whichever external app you choose."

    val FORBIDDEN_PERMISSIONS = setOf(
        "android.permission.INTERNET",
        "android.permission.ACCESS_NETWORK_STATE",
        "android.permission.ACCESS_WIFI_STATE",
        "android.permission.CHANGE_WIFI_STATE",
        "android.permission.READ_EXTERNAL_STORAGE",
        "android.permission.WRITE_EXTERNAL_STORAGE",
        "android.permission.MANAGE_EXTERNAL_STORAGE",
    )
}
