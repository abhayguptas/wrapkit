package dev.wrapkit.core.storage

import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.core.content.FileProvider
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.wrapkit.core.model.NumeralMode
import dev.wrapkit.core.model.RecentFileMetadata
import dev.wrapkit.core.model.RecentToolUsage
import dev.wrapkit.core.model.ThemeMode
import dev.wrapkit.core.model.UserPreferences
import dev.wrapkit.core.model.WrapKitFileType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

private val Context.wrapKitPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "wrapkit_user_preferences",
)

@Entity(tableName = "favorite_tools")
data class FavoriteToolEntity(
    @PrimaryKey val toolId: String,
    val addedEpochMs: Long,
)

@Entity(tableName = "recent_tools")
data class RecentToolEntity(
    @PrimaryKey val toolId: String,
    val lastUsedEpochMs: Long,
    val useCount: Int,
)

@Entity(tableName = "recent_files_metadata")
data class RecentFileMetadataEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val byteSize: Long,
    val mimeType: String,
    val detectedType: String,
    val lastOpenedEpochMs: Long,
    val lastToolId: String,
    val hasRetainedCopy: Boolean,
)

@Dao
interface WrapKitDao {
    @Query("SELECT toolId FROM favorite_tools ORDER BY addedEpochMs DESC")
    fun observeFavoriteIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFavorite(entity: FavoriteToolEntity)

    @Query("DELETE FROM favorite_tools WHERE toolId = :toolId")
    suspend fun removeFavorite(toolId: String)

    @Query("SELECT * FROM recent_tools ORDER BY lastUsedEpochMs DESC LIMIT 30")
    fun observeRecentTools(): Flow<List<RecentToolEntity>>

    @Query("SELECT * FROM recent_tools WHERE toolId = :toolId LIMIT 1")
    suspend fun getRecentTool(toolId: String): RecentToolEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecentTool(entity: RecentToolEntity)

    @Query("DELETE FROM recent_tools")
    suspend fun clearRecentTools()

    @Query("SELECT * FROM recent_files_metadata ORDER BY lastOpenedEpochMs DESC LIMIT 30")
    fun observeRecentFiles(): Flow<List<RecentFileMetadataEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecentFile(entity: RecentFileMetadataEntity)

    @Query("DELETE FROM recent_files_metadata")
    suspend fun clearRecentFiles()

    @Query("DELETE FROM favorite_tools")
    suspend fun clearFavorites()
}

@Database(
    entities = [FavoriteToolEntity::class, RecentToolEntity::class, RecentFileMetadataEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class WrapKitDatabase : RoomDatabase() {
    abstract fun dao(): WrapKitDao
}

/**
 * Encrypts optional user-opted retained recent-file copies using a non-extractable
 * AndroidKeyStore AES-256-GCM key. Off by default.
 */
@Singleton
class KeystoreRetainedCopyStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val alias = "wrapkit_retained_vault_aes256"
    private val retainedDir = File(context.filesDir, "retained_copies").apply { mkdirs() }

    fun saveEncryptedCopy(fileId: String, bytes: ByteArray) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(bytes)
        File(retainedDir, "$fileId.bin").outputStream().use { out ->
            out.write(iv.size)
            out.write(iv)
            out.write(encrypted)
        }
    }

    fun readEncryptedCopy(fileId: String): ByteArray? {
        val file = File(retainedDir, "$fileId.bin")
        if (!file.exists()) return null
        val all = file.readBytes()
        if (all.size < 14) return null
        val ivLen = all[0].toInt() and 0xFF
        val iv = all.copyOfRange(1, 1 + ivLen)
        val body = all.copyOfRange(1 + ivLen, all.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(body)
    }

    fun deleteAllCopies() {
        retainedDir.listFiles()?.forEach { it.deleteRecursively() }
        runCatching {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (ks.containsAlias(alias)) ks.deleteEntry(alias)
        }
    }

    fun totalRetainedBytes(): Long =
        retainedDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    private fun getOrCreateSecretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }
}

@Singleton
class WrapKitStorageRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: WrapKitDao,
    private val retainedCopyStore: KeystoreRetainedCopyStore,
) {
    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val APP_LANGUAGE_TAG = stringPreferencesKey("app_language_tag")
        val NUMERAL_MODE = stringPreferencesKey("numeral_mode")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("has_completed_onboarding")
        val REMEMBER_RECENT_FILES = booleanPreferencesKey("remember_recent_files")
        val KEEP_RETAINED_COPIES = booleanPreferencesKey("keep_retained_copies")
        val SCREENSHOT_SHIELD_ALL = booleanPreferencesKey("screenshot_shield_all")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
    }

    private val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }

    val preferences: Flow<UserPreferences> = context.wrapKitPrefsDataStore.data.map { prefs ->
        UserPreferences(
            themeMode = prefs[Keys.THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            appLanguageTag = prefs[Keys.APP_LANGUAGE_TAG] ?: "system",
            numeralMode = prefs[Keys.NUMERAL_MODE]?.let { runCatching { NumeralMode.valueOf(it) }.getOrNull() }
                ?: NumeralMode.AUTO,
            hasCompletedOnboarding = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            rememberRecentFilesMetadata = prefs[Keys.REMEMBER_RECENT_FILES] ?: true,
            keepEncryptedCopiesOfRecentFiles = prefs[Keys.KEEP_RETAINED_COPIES] ?: false,
            enforceScreenshotShieldEverywhere = prefs[Keys.SCREENSHOT_SHIELD_ALL] ?: false,
            biometricLockForSensitiveTools = prefs[Keys.BIOMETRIC_LOCK] ?: false,
        )
    }

    val favoriteToolIds: Flow<Set<String>> = dao.observeFavoriteIds().map { it.toSet() }

    val recentTools: Flow<List<RecentToolUsage>> = dao.observeRecentTools().map { rows ->
        rows.map { RecentToolUsage(it.toolId, it.lastUsedEpochMs, it.useCount) }
    }

    val recentFiles: Flow<List<RecentFileMetadata>> = dao.observeRecentFiles().map { rows ->
        rows.map {
            RecentFileMetadata(
                id = it.id,
                displayName = it.displayName,
                byteSize = it.byteSize,
                mimeType = it.mimeType,
                detectedType = runCatching { WrapKitFileType.valueOf(it.detectedType) }
                    .getOrDefault(WrapKitFileType.BINARY),
                lastOpenedEpochMs = it.lastOpenedEpochMs,
                lastToolId = it.lastToolId,
                hasRetainedCopy = it.hasRetainedCopy,
            )
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.wrapKitPrefsDataStore.edit { it[Keys.THEME] = mode.name }
    }

    suspend fun setAppLanguageTag(tag: String) {
        context.wrapKitPrefsDataStore.edit { it[Keys.APP_LANGUAGE_TAG] = tag }
    }

    suspend fun setNumeralMode(mode: NumeralMode) {
        context.wrapKitPrefsDataStore.edit { it[Keys.NUMERAL_MODE] = mode.name }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.wrapKitPrefsDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setRememberRecentFiles(enabled: Boolean) {
        context.wrapKitPrefsDataStore.edit { it[Keys.REMEMBER_RECENT_FILES] = enabled }
        if (!enabled) dao.clearRecentFiles()
    }

    suspend fun setKeepRetainedCopies(enabled: Boolean) {
        context.wrapKitPrefsDataStore.edit { it[Keys.KEEP_RETAINED_COPIES] = enabled }
        if (!enabled) retainedCopyStore.deleteAllCopies()
    }

    suspend fun setScreenshotShieldEverywhere(enabled: Boolean) {
        context.wrapKitPrefsDataStore.edit { it[Keys.SCREENSHOT_SHIELD_ALL] = enabled }
    }

    suspend fun setBiometricLock(enabled: Boolean) {
        context.wrapKitPrefsDataStore.edit { it[Keys.BIOMETRIC_LOCK] = enabled }
    }

    suspend fun toggleFavorite(toolId: String, currentlyFavorite: Boolean) {
        if (currentlyFavorite) {
            dao.removeFavorite(toolId)
        } else {
            dao.insertFavorite(FavoriteToolEntity(toolId, System.currentTimeMillis()))
        }
    }

    suspend fun recordToolUsage(toolId: String) {
        val prev = dao.getRecentTool(toolId)
        dao.upsertRecentTool(
            RecentToolEntity(
                toolId = toolId,
                lastUsedEpochMs = System.currentTimeMillis(),
                useCount = (prev?.useCount ?: 0) + 1,
            ),
        )
    }

    suspend fun recordRecentFile(
        metadata: RecentFileMetadata,
        retainCopyBytes: ByteArray? = null,
    ) {
        var retained = false
        if (retainCopyBytes != null && retainCopyBytes.size <= 25 * 1024 * 1024) {
            withContext(Dispatchers.IO) {
                retainedCopyStore.saveEncryptedCopy(metadata.id, retainCopyBytes)
            }
            retained = true
        }
        dao.upsertRecentFile(
            RecentFileMetadataEntity(
                id = metadata.id,
                displayName = metadata.displayName,
                byteSize = metadata.byteSize,
                mimeType = metadata.mimeType,
                detectedType = metadata.detectedType.name,
                lastOpenedEpochMs = metadata.lastOpenedEpochMs,
                lastToolId = metadata.lastToolId,
                hasRetainedCopy = retained,
            ),
        )
    }

    suspend fun clearRecentFiles() {
        dao.clearRecentFiles()
        retainedCopyStore.deleteAllCopies()
    }

    suspend fun clearRecentTools() {
        dao.clearRecentTools()
    }

    suspend fun eraseAllLocalData() {
        dao.clearFavorites()
        dao.clearRecentTools()
        dao.clearRecentFiles()
        retainedCopyStore.deleteAllCopies()
        exportsDir.listFiles()?.forEach { it.deleteRecursively() }
        context.wrapKitPrefsDataStore.edit { it.clear() }
    }

    fun stageForShare(sourceFile: File, suggestedName: String): Uri {
        exportsDir.mkdirs()
        val safeName = suggestedName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val out = File(exportsDir, safeName)
        sourceFile.copyTo(out, overwrite = true)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", out)
    }

    suspend fun calculateStorageUsageBytes(): Long = withContext(Dispatchers.IO) {
        val dbBytes = context.getDatabasePath("wrapkit_local.db").takeIf { it.exists() }?.length() ?: 0L
        val retainedBytes = retainedCopyStore.totalRetainedBytes()
        val exportsBytes = exportsDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        dbBytes + retainedBytes + exportsBytes
    }
}

@Module
@InstallIn(SingletonComponent::class)
object StorageModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): WrapKitDatabase =
        Room.databaseBuilder(context, WrapKitDatabase::class.java, "wrapkit_local.db")
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    @Provides
    fun provideDao(db: WrapKitDatabase): WrapKitDao = db.dao()
}
