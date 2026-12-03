package dev.wrapkit.android

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.wrapkit.core.catalog.ToolRegistry
import dev.wrapkit.core.catalog.ToolSortOrder
import dev.wrapkit.core.i18n.LanguageCatalog
import dev.wrapkit.core.model.InputStreamSource
import dev.wrapkit.core.model.NumeralMode
import dev.wrapkit.core.model.RecentFileMetadata
import dev.wrapkit.core.model.RecentToolUsage
import dev.wrapkit.core.model.ThemeMode
import dev.wrapkit.core.model.ToolCategory
import dev.wrapkit.core.model.ToolDefinition
import dev.wrapkit.core.model.ToolEngine
import dev.wrapkit.core.model.ToolInput
import dev.wrapkit.core.model.ToolOutput
import dev.wrapkit.core.model.UserPreferences
import dev.wrapkit.core.model.WrapKitFileType
import dev.wrapkit.core.security.EphemeralWorkspaceManager
import dev.wrapkit.core.storage.DocumentAccessManager
import dev.wrapkit.core.storage.IncomingDropPayload
import dev.wrapkit.core.storage.WrapKitStorageRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class AppTab(val label: String) {
    HOME("Home"),
    TOOLS("Tools"),
    RECENT("Recent"),
    SETTINGS("Settings"),
}

data class DropMatchSheetState(
    val files: List<InputStreamSource> = emptyList(),
    val pastedText: String? = null,
    val suggestedTools: List<ToolDefinition> = emptyList(),
)

data class ActiveToolSession(
    val engine: ToolEngine<out ToolInput, out ToolOutput>,
    val relatedTools: List<ToolDefinition>,
    val initialText: String? = null,
    val initialFiles: List<InputStreamSource> = emptyList(),
)

@Suppress("TooManyFunctions")
@HiltViewModel
class WrapKitViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    val registry: ToolRegistry,
    val documentAccessManager: DocumentAccessManager,
    val storageRepository: WrapKitStorageRepository,
    val workspaceManager: EphemeralWorkspaceManager,
) : ViewModel() {

    private companion object {
        const val KEY_TAB = "wrapkit_selected_tab"
        const val KEY_CAT = "wrapkit_selected_category"
        const val KEY_TOOL_ID = "wrapkit_active_tool_id"
    }

    private val _selectedTab = MutableStateFlow(
        savedStateHandle.get<String>(KEY_TAB)
            ?.let { raw -> AppTab.entries.firstOrNull { it.name == raw } }
            ?: AppTab.HOME,
    )
    val selectedTab: StateFlow<AppTab> = _selectedTab

    private val _selectedCategory = MutableStateFlow<ToolCategory?>(
        savedStateHandle.get<String>(KEY_CAT)
            ?.let { raw -> ToolCategory.entries.firstOrNull { it.name == raw } },
    )
    val selectedCategory: StateFlow<ToolCategory?> = _selectedCategory

    private val _sortOrder = MutableStateFlow(ToolSortOrder.RECOMMENDED)
    val sortOrder: StateFlow<ToolSortOrder> = _sortOrder

    private val _filterType = MutableStateFlow<WrapKitFileType?>(null)
    val filterType: StateFlow<WrapKitFileType?> = _filterType

    private val _filterSubGroup = MutableStateFlow<String?>(null)
    val filterSubGroup: StateFlow<String?> = _filterSubGroup

    private val _categoryFilterQuery = MutableStateFlow("")
    val categoryFilterQuery: StateFlow<String> = _categoryFilterQuery

    private val _searchOverlayOpen = MutableStateFlow(false)
    val searchOverlayOpen: StateFlow<Boolean> = _searchOverlayOpen

    private val _globalSearchQuery = MutableStateFlow("")
    val globalSearchQuery: StateFlow<String> = _globalSearchQuery

    private val _dropSheet = MutableStateFlow<DropMatchSheetState?>(null)
    val dropSheet: StateFlow<DropMatchSheetState?> = _dropSheet

    private val _activeTool = MutableStateFlow<ActiveToolSession?>(null)
    val activeTool: StateFlow<ActiveToolSession?> = _activeTool

    private val _storageBytes = MutableStateFlow(0L)
    val storageBytes: StateFlow<Long> = _storageBytes

    val preferences: StateFlow<UserPreferences> = storageRepository.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    val loadedPreferences: StateFlow<UserPreferences?> = storageRepository.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val favoriteIds: StateFlow<Set<String>> = storageRepository.favoriteToolIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val recentTools: StateFlow<List<RecentToolUsage>> = storageRepository.recentTools
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentFiles: StateFlow<List<RecentFileMetadata>> = storageRepository.recentFiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val searchResults: StateFlow<List<ToolDefinition>> = combine(
        _globalSearchQuery,
        recentTools,
        preferences,
    ) { q, recents, prefs ->
        val usageMap = recents.associateBy { it.toolId }
        val lang = LanguageCatalog.resolveEffectiveTag(prefs.appLanguageTag)
        registry.search(q, recentUsage = usageMap, languageTag = lang)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), registry.definitions)

    init {
        refreshStorageMetrics()
        savedStateHandle.get<String>(KEY_TOOL_ID)?.let { savedToolId ->
            if (_activeTool.value == null) {
                openTool(savedToolId)
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
        savedStateHandle[KEY_TAB] = tab.name
        if (tab == AppTab.SETTINGS) refreshStorageMetrics()
    }

    fun openCategoryInTools(category: ToolCategory?) {
        _selectedCategory.value = category
        savedStateHandle[KEY_CAT] = category?.name
        _filterType.value = null
        _filterSubGroup.value = null
        _categoryFilterQuery.value = ""
        _selectedTab.value = AppTab.TOOLS
        savedStateHandle[KEY_TAB] = AppTab.TOOLS.name
    }

    fun setSortOrder(order: ToolSortOrder) {
        _sortOrder.value = order
    }

    fun setFilterType(fileType: WrapKitFileType?) {
        _filterType.value = fileType
    }

    fun setFilterSubGroup(subGroup: String?) {
        _filterSubGroup.value = subGroup
    }

    fun setCategoryFilterQuery(q: String) {
        _categoryFilterQuery.value = q
    }

    fun openSearchOverlay(open: Boolean) {
        _searchOverlayOpen.value = open
        if (!open) _globalSearchQuery.value = ""
    }

    fun updateGlobalSearchQuery(query: String) {
        _globalSearchQuery.value = query
    }

    fun openTool(
        toolId: String,
        initialText: String? = null,
        initialFiles: List<InputStreamSource> = emptyList(),
    ) {
        val engine = registry.getEngine(toolId) ?: return
        val related = engine.definition.relatedToolIds.mapNotNull { registry.getDefinition(it) }
        _dropSheet.value = null
        _searchOverlayOpen.value = false
        savedStateHandle[KEY_TOOL_ID] = toolId
        _activeTool.value = ActiveToolSession(
            engine = engine,
            relatedTools = related,
            initialText = initialText,
            initialFiles = initialFiles,
        )
    }

    fun closeActiveTool() {
        savedStateHandle.remove<String>(KEY_TOOL_ID)
        _activeTool.value = null
        refreshStorageMetrics()
    }

    fun dismissDropSheet() {
        _dropSheet.value = null
    }

    fun toggleFavorite(toolId: String) {
        val current = toolId in favoriteIds.value
        viewModelScope.launch {
            storageRepository.toggleFavorite(toolId, current)
        }
    }

    fun handleIncomingIntent(intent: Intent?) {
        viewModelScope.launch {
            when (val payload = documentAccessManager.extractIncomingShareUris(intent)) {
                is IncomingDropPayload.Files -> {
                    val keepPersistable = preferences.value.keepEncryptedCopiesOfRecentFiles
                    payload.uris.forEach {
                        documentAccessManager.takePersistableReadPermissionIfOptedIn(it, keepPersistable)
                    }
                    val types = payload.sources.map { it.detectedType }.toSet()
                    val suggestions = registry.suggestForFiles(types, payload.sources.size)
                    _dropSheet.value = DropMatchSheetState(
                        files = payload.sources,
                        suggestedTools = suggestions,
                    )
                }
                is IncomingDropPayload.SharedText -> {
                    val suggestions = registry.suggestForPastedText(payload.text)
                    _dropSheet.value = DropMatchSheetState(
                        pastedText = payload.text,
                        suggestedTools = suggestions,
                    )
                }
                IncomingDropPayload.Empty -> Unit
            }
        }
    }

    fun handlePickedUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val sources = uris.mapNotNull { documentAccessManager.inspectUri(it).getOrNull() }
            if (sources.isNotEmpty()) {
                val keepPersistable = preferences.value.keepEncryptedCopiesOfRecentFiles
                uris.forEach { documentAccessManager.takePersistableReadPermissionIfOptedIn(it, keepPersistable) }
                val suggestions = registry.suggestForFiles(sources.map { it.detectedType }.toSet(), sources.size)
                _dropSheet.value = DropMatchSheetState(files = sources, suggestedTools = suggestions)
            }
        }
    }

    fun handleManualPasteDrop(): Boolean {
        val pasted = documentAccessManager.readClipboardOnUserAction() ?: return false
        val suggestions = registry.suggestForPastedText(pasted)
        _dropSheet.value = DropMatchSheetState(pastedText = pasted, suggestedTools = suggestions)
        return true
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { storageRepository.setThemeMode(mode) }
    }

    fun setAppLanguageTag(tag: String) {
        viewModelScope.launch { storageRepository.setAppLanguageTag(tag) }
    }

    fun setNumeralMode(mode: NumeralMode) {
        viewModelScope.launch { storageRepository.setNumeralMode(mode) }
    }

    fun completeOnboarding() {
        viewModelScope.launch { storageRepository.setOnboardingCompleted(true) }
    }

    fun replayOnboarding() {
        viewModelScope.launch { storageRepository.setOnboardingCompleted(false) }
    }

    fun setRememberRecentFiles(enabled: Boolean) {
        viewModelScope.launch {
            storageRepository.setRememberRecentFiles(enabled)
            refreshStorageMetrics()
        }
    }

    fun setKeepRetainedCopies(enabled: Boolean) {
        viewModelScope.launch {
            storageRepository.setKeepRetainedCopies(enabled)
            refreshStorageMetrics()
        }
    }

    fun setScreenshotShield(enabled: Boolean) {
        viewModelScope.launch { storageRepository.setScreenshotShieldEverywhere(enabled) }
    }

    fun setBiometricLock(enabled: Boolean) {
        viewModelScope.launch { storageRepository.setBiometricLock(enabled) }
    }

    fun clearRecentFiles() {
        viewModelScope.launch {
            storageRepository.clearRecentFiles()
            refreshStorageMetrics()
        }
    }

    fun clearRecentTools() {
        viewModelScope.launch {
            storageRepository.clearRecentTools()
            refreshStorageMetrics()
        }
    }

    fun eraseAllLocalData() {
        viewModelScope.launch {
            storageRepository.eraseAllLocalData()
            workspaceManager.sweepStaleTempFiles()
            refreshStorageMetrics()
        }
    }

    fun refreshStorageMetrics() {
        viewModelScope.launch {
            val appBytes = storageRepository.calculateStorageUsageBytes()
            val tempBytes = workspaceManager.totalTempBytes()
            _storageBytes.value = appBytes + tempBytes
        }
    }
}
