package dev.wrapkit.core.model

import kotlinx.serialization.Serializable

/**
 * Controls digit script and regional grouping across calculators, finance tables, and UI counters.
 */
@Serializable
enum class NumeralMode {
    AUTO,
    LATIN_WESTERN,
    LATIN_INDIAN,
    NATIVE_SCRIPT,
}

/**
 * Strictly separated user preferences, recent file metadata, and optional retained file copies.
 */
data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val appLanguageTag: String = "system",
    val numeralMode: NumeralMode = NumeralMode.AUTO,
    val hasCompletedOnboarding: Boolean = false,
    val rememberRecentFilesMetadata: Boolean = true,
    val keepEncryptedCopiesOfRecentFiles: Boolean = false,
    val enforceScreenshotShieldEverywhere: Boolean = false,
    val biometricLockForSensitiveTools: Boolean = false,
)

data class RecentToolUsage(
    val toolId: String,
    val lastUsedEpochMs: Long,
    val useCount: Int,
)

data class RecentFileMetadata(
    val id: String,
    val displayName: String,
    val byteSize: Long,
    val mimeType: String,
    val detectedType: WrapKitFileType,
    val lastOpenedEpochMs: Long,
    val lastToolId: String,
    val hasRetainedCopy: Boolean = false,
)
