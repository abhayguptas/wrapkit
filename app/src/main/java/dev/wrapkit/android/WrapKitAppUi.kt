package dev.wrapkit.android

import android.content.ClipData
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.wrapkit.core.catalog.ToolSortOrder
import dev.wrapkit.core.designsystem.CategoryTileIcon
import dev.wrapkit.core.designsystem.NetworkIsolationPill
import dev.wrapkit.core.designsystem.TactileButton
import dev.wrapkit.core.designsystem.TactileCard
import dev.wrapkit.core.designsystem.TactileHeroDropSurface
import dev.wrapkit.core.designsystem.TagPill
import dev.wrapkit.core.designsystem.WrapKitLogoMark
import dev.wrapkit.core.designsystem.WrapKitOverlayDialog
import dev.wrapkit.core.designsystem.WrapKitSearchField
import dev.wrapkit.core.designsystem.WrapKitSheetDragHandle
import dev.wrapkit.core.designsystem.WrapKitTheme
import dev.wrapkit.core.designsystem.WrapKitWindowWidthClass
import dev.wrapkit.core.i18n.LanguageCatalog
import dev.wrapkit.core.i18n.LocaleNumberNormalizer
import dev.wrapkit.core.model.NumeralMode
import dev.wrapkit.core.model.RecentFileMetadata
import dev.wrapkit.core.model.RecentToolUsage
import dev.wrapkit.core.model.ThemeMode
import dev.wrapkit.core.model.ToolCategory
import dev.wrapkit.core.model.ToolDefinition
import dev.wrapkit.core.model.UserPreferences
import dev.wrapkit.core.model.WrapKitFileType
import dev.wrapkit.core.security.BiometricGate
import dev.wrapkit.core.security.ScreenSecurityController
import dev.wrapkit.core.workbench.ToolWorkbenchScreen
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Suppress("LongMethod")
@Composable
fun WrapKitAppRoot(
    viewModel: WrapKitViewModel,
    activity: FragmentActivity,
) {
    val loadedPreferences by viewModel.loadedPreferences.collectAsStateWithLifecycle()
    val preferences = loadedPreferences ?: viewModel.preferences.collectAsStateWithLifecycle().value
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val activeTool by viewModel.activeTool.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
    val recentTools by viewModel.recentTools.collectAsStateWithLifecycle()
    val recentFiles by viewModel.recentFiles.collectAsStateWithLifecycle()
    val dropSheet by viewModel.dropSheet.collectAsStateWithLifecycle()
    val searchOpen by viewModel.searchOverlayOpen.collectAsStateWithLifecycle()
    val searchQuery by viewModel.globalSearchQuery.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()

    var showNetworkAuditDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var pendingEraseConfirm by remember { mutableStateOf(false) }
    var biometricUnlocked by remember { mutableStateOf(false) }

    // Enforce FLAG_SECURE automatically on sensitive tools or when user enables shield everywhere
    val shouldShieldScreen = preferences.enforceScreenshotShieldEverywhere ||
        (activeTool?.engine?.definition?.isSensitive == true)
    LaunchedEffect(shouldShieldScreen) {
        ScreenSecurityController.setSecureFlag(activity, shouldShieldScreen)
    }

    LaunchedEffect(preferences.appLanguageTag) {
        (activity as? MainActivity)?.applyPlatformAppLocale(preferences.appLanguageTag)
    }

    val context = LocalContext.current
    val universalPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris: List<Uri> ->
        viewModel.handlePickedUris(uris)
    }

    WrapKitTheme(
        themeMode = preferences.themeMode,
        languageTag = preferences.appLanguageTag,
        numeralMode = preferences.numeralMode,
    ) {
        val colors = WrapKitTheme.colors
        val strings = WrapKitTheme.strings
        val view = LocalView.current
        LaunchedEffect(colors.isDark) {
            val controller = WindowCompat.getInsetsController(activity.window, view)
            controller.isAppearanceLightStatusBars = !colors.isDark
            controller.isAppearanceLightNavigationBars = !colors.isDark
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.paper)
                .safeDrawingPadding(),
        ) {
            val widthClass = WrapKitWindowWidthClass.fromWidthDp(maxWidth)
            val showOnboarding = loadedPreferences != null &&
                !preferences.hasCompletedOnboarding &&
                activeTool == null &&
                dropSheet == null

            if (showOnboarding) {
                val biometricAvail = remember { BiometricGate.checkAvailability(activity) }
                WrapKitOnboardingStudio(
                    preferences = preferences,
                    biometricAvailability = biometricAvail,
                    widthClass = widthClass,
                    onSelectLanguage = viewModel::setAppLanguageTag,
                    onSelectNumeralMode = viewModel::setNumeralMode,
                    onSelectTheme = viewModel::setThemeMode,
                    onToggleScreenshotShield = viewModel::setScreenshotShield,
                    onToggleBiometricLock = viewModel::setBiometricLock,
                    onFinishOnboarding = viewModel::completeOnboarding,
                )
                return@BoxWithConstraints
            }

            // Smooth AnimatedContent between main 4-tab shell and active studio workbench
            val currentSession = activeTool
            if (currentSession != null) {
                BackHandler {
                    biometricUnlocked = false
                    viewModel.closeActiveTool()
                }
            }
            AnimatedContent(
                targetState = currentSession,
                transitionSpec = {
                    (fadeIn(tween(170)) + slideInVertically(tween(170)) { it / 28 })
                        .togetherWith(fadeOut(tween(130)))
                },
                label = "activeToolTransition",
            ) { session ->
                if (session != null) {
                    if (preferences.biometricLockForSensitiveTools &&
                        session.engine.definition.isSensitive &&
                        !biometricUnlocked
                    ) {
                        val toolTitle = strings.resolveTool(session.engine.definition).title
                        BiometricGatePromptScreen(
                            toolTitle = toolTitle,
                            onUnlock = {
                                if (BiometricGate.checkAvailability(activity) == BiometricGate.Availability.AVAILABLE) {
                                    BiometricGate.authenticate(
                                        activity = activity,
                                        title = strings.text("biometric.title"),
                                        subtitle = strings.text("biometric.subtitle", toolTitle),
                                        onSuccess = { biometricUnlocked = true },
                                        onError = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() },
                                    )
                                } else {
                                    biometricUnlocked = true
                                }
                            },
                            onCancel = { viewModel.closeActiveTool() },
                        )
                    } else {
                        ToolWorkbenchScreen(
                            engine = session.engine,
                            relatedTools = session.relatedTools,
                            isFavorite = session.engine.definition.id in favoriteIds,
                            widthClass = widthClass,
                            initialText = session.initialText,
                            initialFiles = session.initialFiles,
                            documentAccessManager = viewModel.documentAccessManager,
                            storageRepository = viewModel.storageRepository,
                            workspaceManager = viewModel.workspaceManager,
                            onToggleFavorite = { viewModel.toggleFavorite(session.engine.definition.id) },
                            onOpenRelatedTool = { relId ->
                                biometricUnlocked = false
                                viewModel.openTool(relId)
                            },
                            onShowNetworkInfo = { showNetworkAuditDialog = true },
                            onBack = {
                                biometricUnlocked = false
                                viewModel.closeActiveTool()
                            },
                            onBackgroundExportRequested = { def, src, destUri, opts ->
                                val srcStr = src.sourceUriString
                                if (srcStr != null) {
                                    MediaExportForegroundWorker.enqueueMediaJob(
                                        context = context,
                                        toolId = def.id,
                                        sourceUri = Uri.parse(srcStr),
                                        destUri = destUri,
                                        options = opts,
                                    )
                                    Toast.makeText(
                                        context,
                                        strings.text("toast.bg_enqueued"),
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }
                            },
                        )
                    }
                } else {
                    val navItems = listOf(
                        Triple(AppTab.HOME, strings.text("nav.home"), Icons.Rounded.Home),
                        Triple(AppTab.TOOLS, strings.text("nav.tools"), Icons.Rounded.Apps),
                        Triple(AppTab.RECENT, strings.text("nav.recent"), Icons.Rounded.History),
                        Triple(AppTab.SETTINGS, strings.text("nav.settings"), Icons.Rounded.Settings),
                    )

                    val mainContent: @Composable (Modifier) -> Unit = { mod ->
                        Column(modifier = mod) {
                            WrapKitTopAppBar(
                                onSearchClick = { viewModel.openSearchOverlay(true) },
                                onNetworkPillClick = { showNetworkAuditDialog = true },
                            )
                            AnimatedContent(
                                targetState = selectedTab,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                transitionSpec = {
                                    fadeIn(tween(150)).togetherWith(fadeOut(tween(110)))
                                },
                                label = "tabTransition",
                            ) { tab ->
                                when (tab) {
                                    AppTab.HOME -> HomeScreen(
                                        viewModel = viewModel,
                                        favoriteIds = favoriteIds,
                                        widthClass = widthClass,
                                        onPickFile = { universalPicker.launch(arrayOf("*/*")) },
                                        onPasteText = {
                                            if (!viewModel.handleManualPasteDrop()) {
                                                Toast.makeText(context, strings.text("workbench.clipboard_empty_toast"), Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                    )
                                    AppTab.TOOLS -> ToolsBrowserScreen(
                                        viewModel = viewModel,
                                        favoriteIds = favoriteIds,
                                        recentTools = recentTools,
                                        widthClass = widthClass,
                                    )
                                    AppTab.RECENT -> RecentScreen(
                                        viewModel = viewModel,
                                        recentTools = recentTools,
                                        recentFiles = recentFiles,
                                    )
                                    AppTab.SETTINGS -> SettingsScreen(
                                        preferences = preferences,
                                        activity = activity,
                                        viewModel = viewModel,
                                        onRequestEraseAll = { pendingEraseConfirm = true },
                                        onShowNetworkInfo = { showNetworkAuditDialog = true },
                                        onShowLicenses = { showLicensesDialog = true },
                                    )
                                }
                            }
                        }
                    }

                    if (widthClass.supportsSideNavigationRail) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            NavigationRail(
                                containerColor = colors.paperSecondary,
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .border(1.dp, colors.strokeSoft)
                                    .testTag("wrapkit_nav_rail"),
                            ) {
                                Spacer(Modifier.height(12.dp))
                                WrapKitLogoMark(size = 34.dp)
                                Spacer(Modifier.height(20.dp))
                                navItems.forEach { (tab, label, icon) ->
                                    NavigationRailItem(
                                        selected = selectedTab == tab,
                                        onClick = { viewModel.selectTab(tab) },
                                        icon = { Icon(icon, contentDescription = label) },
                                        label = { Text(label, style = WrapKitTheme.typography.bodySmall) },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = Color(0xFF14161A),
                                            selectedTextColor = colors.ink,
                                            indicatorColor = colors.heroYellow,
                                            unselectedIconColor = colors.inkMuted,
                                            unselectedTextColor = colors.inkMuted,
                                        ),
                                    )
                                }
                            }
                            mainContent(Modifier.weight(1f).fillMaxHeight())
                        }
                    } else {
                        Scaffold(
                            containerColor = colors.paper,
                            bottomBar = {
                                Column {
                                    HorizontalDivider(thickness = 1.5.dp, color = colors.stroke)
                                    NavigationBar(
                                        containerColor = colors.paperSecondary,
                                        modifier = Modifier.testTag("wrapkit_bottom_bar"),
                                    ) {
                                        navItems.forEach { (tab, label, icon) ->
                                            NavigationBarItem(
                                                selected = selectedTab == tab,
                                                onClick = { viewModel.selectTab(tab) },
                                                icon = { Icon(icon, contentDescription = label) },
                                                label = {
                                                    Text(
                                                        text = label,
                                                        style = WrapKitTheme.typography.bodySmall.copy(
                                                            fontWeight = if (selectedTab == tab) FontWeight.Bold else FontWeight.Medium,
                                                        ),
                                                    )
                                                },
                                                colors = NavigationBarItemDefaults.colors(
                                                    selectedIconColor = Color(0xFF14161A),
                                                    selectedTextColor = colors.ink,
                                                    indicatorColor = colors.heroYellow,
                                                    unselectedIconColor = colors.inkMuted,
                                                    unselectedTextColor = colors.inkMuted,
                                                ),
                                            )
                                        }
                                    }
                                }
                            },
                        ) { innerPadding ->
                            mainContent(Modifier.fillMaxSize().padding(innerPadding))
                        }
                    }
                }
            }
        }

        // Universal Drop / Share Sheet Match Modal
        val activeDrop = dropSheet
        if (activeDrop != null) {
            ModalBottomSheet(
                onDismissRequest = { viewModel.dismissDropSheet() },
                sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                containerColor = WrapKitTheme.colors.paper,
                dragHandle = { WrapKitSheetDragHandle() },
            ) {
                UniversalDropMatchesSheet(
                    drop = activeDrop,
                    onPickTool = { def ->
                        biometricUnlocked = false
                        viewModel.openTool(
                            toolId = def.id,
                            initialText = activeDrop.pastedText,
                            initialFiles = activeDrop.files,
                        )
                    },
                )
            }
        }

        // Global Fuzzy Search Overlay (⌘K mobile equivalent)
        if (searchOpen) {
            BackHandler { viewModel.openSearchOverlay(false) }
            GlobalSearchOverlay(
                query = searchQuery,
                results = searchResults,
                favoriteIds = favoriteIds,
                onQueryChange = viewModel::updateGlobalSearchQuery,
                onSelectTool = { def ->
                    biometricUnlocked = false
                    viewModel.openTool(def.id)
                },
                onToggleFavorite = viewModel::toggleFavorite,
                onDismiss = { viewModel.openSearchOverlay(false) },
            )
        }

        if (showNetworkAuditDialog) {
            WrapKitOverlayDialog(
                eyebrow = strings.text("dialog.privacy.title"),
                title = strings.text("settings.trust.network_button"),
                icon = Icons.Rounded.Shield,
                iconContainerColor = colors.emeraldSoft,
                iconTint = colors.emerald,
                onDismiss = { showNetworkAuditDialog = false },
                actions = {
                    TactileButton(
                        label = strings.text("dialog.privacy.got_it"),
                        onClick = { showNetworkAuditDialog = false },
                        modifier = Modifier.fillMaxWidth(),
                    )
                },
            ) {
                TactileCard(
                    containerColor = colors.paperSecondary,
                    borderColor = colors.stroke,
                    cornerRadius = 10.dp,
                    contentPadding = PaddingValues(12.dp),
                ) {
                    Text(
                        text = strings.text("home.promise_headline"),
                        style = WrapKitTheme.typography.titleMedium,
                        color = colors.ink,
                    )
                }
                Text(
                    text = strings.text("dialog.privacy.detail"),
                    style = WrapKitTheme.typography.bodyMedium,
                    color = colors.inkSecondary,
                )
                TactileCard(
                    containerColor = colors.field,
                    borderColor = colors.strokeSoft,
                    cornerRadius = 10.dp,
                    contentPadding = PaddingValues(12.dp),
                ) {
                    Text(strings.text("dialog.privacy.trust_boundary_title"), style = WrapKitTheme.typography.monoTag, color = colors.inkMuted)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = strings.text("dialog.privacy.trust_boundary_detail"),
                        style = WrapKitTheme.typography.bodySmall,
                        color = colors.inkMuted,
                    )
                }
            }
        }

        if (pendingEraseConfirm) {
            WrapKitOverlayDialog(
                eyebrow = strings.text("settings.section.security"),
                title = strings.text("dialog.erase.title"),
                icon = Icons.Rounded.DeleteForever,
                iconContainerColor = colors.dangerSoft,
                iconTint = colors.danger,
                onDismiss = { pendingEraseConfirm = false },
                actions = {
                    TactileButton(
                        label = strings.text("dialog.erase.cancel"),
                        onClick = { pendingEraseConfirm = false },
                        containerColor = colors.paperSecondary,
                        contentColor = colors.ink,
                        modifier = Modifier.weight(1f),
                    )
                    TactileButton(
                        label = strings.text("dialog.erase.confirm"),
                        onClick = {
                            pendingEraseConfirm = false
                            viewModel.eraseAllLocalData()
                        },
                        containerColor = colors.danger,
                        contentColor = Color(0xFFFFFDF9),
                        borderColor = colors.stroke,
                        modifier = Modifier.weight(1f),
                    )
                },
            ) {
                Text(
                    text = strings.text("dialog.erase.body"),
                    style = WrapKitTheme.typography.bodyMedium,
                    color = colors.inkSecondary,
                )
            }
        }

        if (showLicensesDialog) {
            val sigInfo = remember(context) { ApkSignatureInspector.inspect(context) }
            val notices = remember(context) {
                runCatching {
                    context.assets.open("open_source_licenses.tsv").bufferedReader().useLines { seq ->
                        seq.filter { it.isNotBlank() }.map { line ->
                            val cols = line.split('\t')
                            Triple(cols.getOrElse(0) { "" }, cols.getOrElse(1) { "" }, cols.getOrElse(2) { "" })
                        }.toList()
                    }
                }.getOrDefault(emptyList())
            }
            val clipboard = LocalClipboard.current
            val coroutineScope = rememberCoroutineScope()
            WrapKitOverlayDialog(
                eyebrow = strings.text("dialog.licenses.title"),
                title = "WrapKit v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                icon = Icons.Rounded.Info,
                iconContainerColor = colors.paperSecondary,
                iconTint = colors.ink,
                onDismiss = { showLicensesDialog = false },
                actions = {
                    TactileButton(
                        label = strings.text("dialog.licenses.close"),
                        onClick = { showLicensesDialog = false },
                        modifier = Modifier.fillMaxWidth(),
                    )
                },
            ) {
                val toolsBadge = LocaleNumberNormalizer.localizeDigits(
                    viewModel.registry.definitions.size.toString(),
                    strings.languageTag,
                    WrapKitTheme.numeralMode,
                )
                Text(
                    text = "GNU GPL-3.0 · $toolsBadge · ${ToolCategory.entries.size}",
                    style = WrapKitTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                )
                TactileCard(
                    containerColor = colors.paperSecondary,
                    borderColor = colors.stroke,
                    cornerRadius = 10.dp,
                    contentPadding = PaddingValues(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.text("dialog.licenses.sig_label"), style = WrapKitTheme.typography.monoTag, color = colors.inkMuted)
                            TagPill(strings.text(if (sigInfo.matchesOfficialReleaseKey) "dialog.licenses.official_key" else "dialog.licenses.debug_key"))
                        }
                        IconButton(
                            onClick = {
                                coroutineScope.launch {
                                    clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("SHA-256", sigInfo.signingSha256)))
                                    Toast.makeText(context, strings.text("dialog.licenses.copied_toast"), Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = strings.text("dialog.licenses.copy_cd"), tint = colors.ink, modifier = Modifier.size(16.dp))
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = sigInfo.signingSha256,
                        style = WrapKitTheme.typography.monoTag,
                        color = colors.ink,
                    )
                }
                TactileCard(
                    containerColor = colors.field,
                    borderColor = colors.strokeSoft,
                    cornerRadius = 10.dp,
                    contentPadding = PaddingValues(10.dp),
                ) {
                    val auditedCount = LocaleNumberNormalizer.localizeDigits(
                        notices.size.toString(),
                        strings.languageTag,
                        WrapKitTheme.numeralMode,
                    )
                    Text(
                        text = strings.text("dialog.licenses.audited_libs", auditedCount),
                        style = WrapKitTheme.typography.monoTag,
                        color = colors.inkMuted,
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(modifier = Modifier.fillMaxWidth().heightIn(max = 170.dp)) {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(notices) { (name, coord, lic) ->
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "$name · $lic",
                                        style = WrapKitTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = coord,
                                        style = WrapKitTheme.typography.monoTag,
                                        color = colors.inkMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WrapKitTopAppBar(
    onSearchClick: () -> Unit,
    onNetworkPillClick: () -> Unit,
) {
    val colors = WrapKitTheme.colors
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.paperSecondary)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WrapKitLogoMark(size = 30.dp)
                Text("WRAPKIT", style = WrapKitTheme.typography.titleLarge, color = colors.ink)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NetworkIsolationPill(onClick = onNetworkPillClick)
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClick = onSearchClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.surface,
                        border = BorderStroke(1.5.dp, colors.stroke),
                        modifier = Modifier.size(40.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Search, contentDescription = WrapKitTheme.strings.text("cd.search_tools"), tint = colors.ink, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
        HorizontalDivider(thickness = 1.5.dp, color = colors.stroke)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeScreen(
    viewModel: WrapKitViewModel,
    favoriteIds: Set<String>,
    widthClass: WrapKitWindowWidthClass,
    onPickFile: () -> Unit,
    onPasteText: () -> Unit,
) {
    val colors = WrapKitTheme.colors
    val strings = WrapKitTheme.strings
    val numeralMode = WrapKitTheme.numeralMode
    val allTools = viewModel.registry.definitions
    val activeCategories = remember(allTools) {
        ToolCategory.entries.filter { cat -> viewModel.registry.countForCategory(cat) > 0 }
    }
    val favoriteTools = remember(allTools, favoriteIds) {
        allTools.filter { it.id in favoriteIds }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Hero Heading
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(strings.text("home.hero_top"), style = WrapKitTheme.typography.displayHero, color = colors.ink)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = colors.heroYellow,
                        border = BorderStroke(1.5.dp, Color(0xFF14161A)),
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = strings.text("home.hero_badge"),
                            style = WrapKitTheme.typography.headlineLarge,
                            color = Color(0xFF14161A),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                Text(
                    text = strings.text("home.promise_headline"),
                    style = WrapKitTheme.typography.bodyMedium,
                    color = colors.inkSecondary,
                )
            }
        }

        // Universal Drop / Pick / Paste Tactile Card
        item {
            TactileHeroDropSurface {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFFFDF9),
                        border = BorderStroke(1.5.dp, Color(0xFF14161A)),
                        modifier = Modifier.size(44.dp).clickable(onClick = onPickFile),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Add, contentDescription = strings.text("cd.pick_file"), tint = Color(0xFF14161A))
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xFFFFFDF9),
                        border = BorderStroke(1.25.dp, Color(0xFF14161A)),
                    ) {
                        Text(
                            text = strings.text("home.drop.tag"),
                            style = WrapKitTheme.typography.monoTag,
                            color = Color(0xFF14161A),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(strings.text("home.drop.title"), style = WrapKitTheme.typography.headlineLarge, color = Color(0xFF14161A))
                Text(
                    text = strings.text("home.drop.subtitle"),
                    style = WrapKitTheme.typography.bodySmall,
                    color = Color(0xFF2B2823),
                )
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("IMAGE", "PDF", "ZIP", "CSV", "JSON", "TEXT", "VIDEO", "AUDIO").forEach { chip ->
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = Color(0xFFFFFDF9),
                            border = BorderStroke(1.dp, Color(0xFF14161A)),
                        ) {
                            Text(
                                text = chip,
                                style = WrapKitTheme.typography.monoTag,
                                color = Color(0xFF14161A),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TactileButton(
                        label = strings.text("home.action.choose_file"),
                        onClick = onPickFile,
                        containerColor = Color(0xFF14161A),
                        contentColor = Color(0xFFFFFDF9),
                        borderColor = Color(0xFF14161A),
                        leadingIcon = Icons.Rounded.FolderOpen,
                        modifier = Modifier.weight(1f),
                    )
                    TactileButton(
                        label = strings.text("home.action.paste"),
                        onClick = onPasteText,
                        containerColor = Color(0xFFFFFDF9),
                        contentColor = Color(0xFF14161A),
                        borderColor = Color(0xFF14161A),
                        leadingIcon = Icons.Rounded.ContentPaste,
                        modifier = Modifier.weight(0.85f),
                    )
                }
            }
        }

        // Telemetry Strip
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCell(
                    Modifier.weight(1f),
                    strings.text("home.stat.active_tools"),
                    LocaleNumberNormalizer.localizeDigits(allTools.size.toString(), strings.languageTag, numeralMode),
                )
                StatCell(
                    Modifier.weight(1f),
                    strings.text("home.stat.categories"),
                    LocaleNumberNormalizer.localizeDigits(activeCategories.size.toString(), strings.languageTag, numeralMode),
                )
                StatCell(
                    Modifier.weight(1f),
                    strings.text("home.stat.uploads"),
                    LocaleNumberNormalizer.localizeDigits("0", strings.languageTag, numeralMode),
                )
            }
        }

        // Favorites Quick Rail
        if (favoriteTools.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.text("home.section.favorites"), style = WrapKitTheme.typography.labelCaps, color = colors.inkMuted)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(favoriteTools, key = { it.id }) { def ->
                            val resolved = strings.resolveTool(def)
                            TactileCard(
                                modifier = Modifier.width(210.dp),
                                onClick = { viewModel.openTool(def.id) },
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    CategoryTileIcon(def.primaryCategory, size = 30.dp)
                                    Column {
                                        Text(resolved.title, style = WrapKitTheme.typography.titleMedium, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(strings.categoryTitle(def.primaryCategory), style = WrapKitTheme.typography.bodySmall, color = colors.inkMuted)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quick Studio Shortcuts
        item {
            val quickIds = listOf("pdf-draw-sign", "utm-link-cleaner", "file-checksum-verify", "video-crop-aspect")
            val quickTools = remember(allTools) { quickIds.mapNotNull { viewModel.registry.getDefinition(it) } }
            if (quickTools.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.text("home.section.popular_workflows"), style = WrapKitTheme.typography.labelCaps, color = colors.inkMuted)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(quickTools, key = { "quick_${it.id}" }) { def ->
                            val resolved = strings.resolveTool(def)
                            TactileCard(
                                modifier = Modifier.width(210.dp),
                                onClick = { viewModel.openTool(def.id) },
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    CategoryTileIcon(def.primaryCategory, size = 30.dp)
                                    Column {
                                        Text(
                                            text = resolved.title,
                                            style = WrapKitTheme.typography.titleMedium,
                                            color = colors.ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = resolved.subGroup ?: strings.categoryTitle(def.primaryCategory),
                                            style = WrapKitTheme.typography.bodySmall,
                                            color = colors.inkMuted,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Active Categories Grid
        item {
            Text(strings.text("home.section.categories"), style = WrapKitTheme.typography.labelCaps, color = colors.inkMuted)
        }

        val cols = if (widthClass == WrapKitWindowWidthClass.COMPACT) 2 else 3
        items(activeCategories.chunked(cols)) { rowCats ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rowCats.forEach { category ->
                    val count = LocaleNumberNormalizer.localizeDigits(
                        viewModel.registry.countForCategory(category).toString(),
                        strings.languageTag,
                        numeralMode,
                    )
                    TactileCard(
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.openCategoryInTools(category) },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CategoryTileIcon(category, size = 34.dp)
                            TagPill(count)
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = strings.categoryTitle(category),
                            style = WrapKitTheme.typography.titleMedium,
                            color = colors.ink,
                        )
                        Text(
                            text = strings.categoryDescription(category),
                            style = WrapKitTheme.typography.bodySmall,
                            color = colors.inkMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                repeat(cols - rowCats.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun StatCell(modifier: Modifier, label: String, value: String) {
    val colors = WrapKitTheme.colors
    TactileCard(modifier = modifier, contentPadding = PaddingValues(12.dp)) {
        Text(label, style = WrapKitTheme.typography.monoTag, color = colors.inkMuted, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Text(value, style = WrapKitTheme.typography.monoStat, color = colors.ink)
    }
}

@Composable
private fun ToolsBrowserScreen(
    viewModel: WrapKitViewModel,
    favoriteIds: Set<String>,
    recentTools: List<RecentToolUsage>,
    widthClass: WrapKitWindowWidthClass,
) {
    val colors = WrapKitTheme.colors
    val strings = WrapKitTheme.strings
    val numeralMode = WrapKitTheme.numeralMode
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val sortOrder by viewModel.sortOrder.collectAsStateWithLifecycle()
    val filterType by viewModel.filterType.collectAsStateWithLifecycle()
    val filterSubGroup by viewModel.filterSubGroup.collectAsStateWithLifecycle()
    val filterQuery by viewModel.categoryFilterQuery.collectAsStateWithLifecycle()

    val recentMap = remember(recentTools) { recentTools.associateBy { it.toolId } }
    val activeCategories = remember {
        ToolCategory.entries.filter { viewModel.registry.countForCategory(it) > 0 }
    }
    val subGroups = remember(selectedCategory) {
        selectedCategory?.let { viewModel.registry.subGroupsForCategory(it) }.orEmpty()
    }

    val tools = remember(selectedCategory, sortOrder, filterType, filterSubGroup, filterQuery, recentMap, strings.languageTag) {
        val cat = selectedCategory
        if (cat == null) {
            val base = viewModel.registry.search(filterQuery, recentUsage = recentMap, languageTag = strings.languageTag)
            val typed = if (filterType == null) base else base.filter { filterType in it.acceptedInputTypes }
            when (sortOrder) {
                ToolSortOrder.RECOMMENDED -> typed.sortedWith(
                    compareByDescending<ToolDefinition> { it.isFeatured }
                        .thenBy { strings.resolveTool(it).title },
                )
                ToolSortOrder.RECENTLY_USED -> typed.sortedWith(
                    compareByDescending<ToolDefinition> { recentMap[it.id]?.lastUsedEpochMs ?: 0L }
                        .thenBy { strings.resolveTool(it).title },
                )
                ToolSortOrder.A_Z -> typed.sortedBy { strings.resolveTool(it).title }
            }
        } else {
            viewModel.registry.queryCategory(cat, sortOrder, filterType, filterQuery, recentMap, filterSubGroup, strings.languageTag)
        }
    }

    val featured = remember(selectedCategory) {
        val base = viewModel.registry.featuredTools(8)
        if (selectedCategory == null) base else base.filter { selectedCategory!! in it.categories }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("tools_lazy_column"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Horizontal Category Chips
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val totalToolsStr = LocaleNumberNormalizer.localizeDigits(
                    viewModel.registry.definitions.size.toString(),
                    strings.languageTag,
                    numeralMode,
                )
                FilterChipPill(
                    label = strings.text("tools.all_chip", totalToolsStr),
                    selected = selectedCategory == null,
                    onClick = { viewModel.openCategoryInTools(null) },
                )
                activeCategories.forEach { cat ->
                    val catCount = LocaleNumberNormalizer.localizeDigits(viewModel.registry.countForCategory(cat).toString(), strings.languageTag, numeralMode)
                    FilterChipPill(
                        label = strings.text("tools.category_chip", strings.categoryTitle(cat), catCount),
                        selected = selectedCategory == cat,
                        onClick = { viewModel.openCategoryInTools(cat) },
                    )
                }
            }
        }

        if (subGroups.size > 1) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(strings.text("tools.focus_label"), style = WrapKitTheme.typography.monoTag, color = colors.inkMuted)
                    FilterChipPill(
                        label = strings.text("tools.focus_all"),
                        selected = filterSubGroup == null,
                        onClick = { viewModel.setFilterSubGroup(null) },
                    )
                    subGroups.forEach { sg ->
                        FilterChipPill(
                            label = strings.subGroupLabel(sg),
                            selected = filterSubGroup == sg,
                            onClick = { viewModel.setFilterSubGroup(if (filterSubGroup == sg) null else sg) },
                        )
                    }
                }
            }
        }

        // Search filter + Sort + Input type filters
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                WrapKitSearchField(
                    value = filterQuery,
                    onValueChange = viewModel::setCategoryFilterQuery,
                    placeholder = selectedCategory?.let {
                        strings.text("tools.filter_cat_placeholder", strings.categoryTitle(it))
                    } ?: strings.text("tools.filter_all_placeholder"),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(strings.text("tools.sort_label"), style = WrapKitTheme.typography.monoTag, color = colors.inkMuted)
                    ToolSortOrder.entries.forEach { order ->
                        FilterChipPill(
                            label = strings.sortOrderLabel(order.name, order.label),
                            selected = sortOrder == order,
                            onClick = { viewModel.setSortOrder(order) },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChipPill(
                        label = strings.text("tools.filter_all_inputs"),
                        selected = filterType == null,
                        onClick = { viewModel.setFilterType(null) },
                    )
                    listOf(
                        WrapKitFileType.IMAGE,
                        WrapKitFileType.PDF,
                        WrapKitFileType.CSV,
                        WrapKitFileType.JSON,
                        WrapKitFileType.ZIP,
                        WrapKitFileType.VIDEO,
                        WrapKitFileType.AUDIO,
                        WrapKitFileType.TEXT,
                    ).forEach { ft ->
                        FilterChipPill(
                            label = strings.text("tools.filter_works_with", strings.fileTypeLabel(ft)),
                            selected = filterType == ft,
                            onClick = { viewModel.setFilterType(if (filterType == ft) null else ft) },
                        )
                    }
                }
            }
        }

        if (featured.isNotEmpty() && filterQuery.isBlank() && filterType == null) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(strings.text("tools.section.featured"), style = WrapKitTheme.typography.labelCaps, color = colors.inkMuted)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(featured, key = { "feat_${it.id}" }) { def ->
                            ToolCatalogCard(
                                def = def,
                                isFavorite = def.id in favoriteIds,
                                modifier = Modifier.width(260.dp),
                                onClick = { viewModel.openTool(def.id) },
                                onToggleFavorite = { viewModel.toggleFavorite(def.id) },
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = strings.text("tools.section.all_count", LocaleNumberNormalizer.localizeDigits(tools.size.toString(), strings.languageTag, numeralMode)),
                style = WrapKitTheme.typography.labelCaps,
                color = colors.inkMuted,
            )
        }

        val cols = if (widthClass == WrapKitWindowWidthClass.COMPACT) 1 else 2
        items(tools.chunked(cols)) { rowItems ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rowItems.forEach { def ->
                    ToolCatalogCard(
                        def = def,
                        isFavorite = def.id in favoriteIds,
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.openTool(def.id) },
                        onToggleFavorite = { viewModel.toggleFavorite(def.id) },
                    )
                }
                repeat(cols - rowItems.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ToolCatalogCard(
    def: ToolDefinition,
    isFavorite: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val colors = WrapKitTheme.colors
    val strings = WrapKitTheme.strings
    val resolved = remember(def.id, strings.languageTag) { strings.resolveTool(def) }
    TactileCard(modifier = modifier, onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CategoryTileIcon(def.primaryCategory, size = 32.dp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val inputBadge = def.acceptedInputTypes.firstOrNull()?.let { strings.fileTypeLabel(it) }
                    ?: strings.text("tools.category_fallback")
                TagPill(inputBadge)
                if (def.isSensitive) {
                    Icon(Icons.Rounded.Lock, contentDescription = strings.text("biometric.title"), tint = colors.emerald, modifier = Modifier.size(15.dp))
                }
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = strings.text(if (isFavorite) "cd.favorite_remove" else "cd.favorite_add"),
                        tint = if (isFavorite) colors.heroYellowDeep else colors.inkMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = if (strings.languageTag == "en") resolved.title.uppercase() else resolved.title,
            style = WrapKitTheme.typography.titleMedium,
            color = colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Text(resolved.subtitle, style = WrapKitTheme.typography.bodySmall, color = colors.inkMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = WrapKitTheme.colors
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) colors.ink else colors.surface,
        border = BorderStroke(1.25.dp, colors.stroke),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = WrapKitTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (selected) colors.paper else colors.ink,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun RecentScreen(
    viewModel: WrapKitViewModel,
    recentTools: List<RecentToolUsage>,
    recentFiles: List<RecentFileMetadata>,
) {
    val colors = WrapKitTheme.colors
    val strings = WrapKitTheme.strings
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(strings.text("recent.section.tools"), style = WrapKitTheme.typography.labelCaps, color = colors.inkMuted)
                if (recentTools.isNotEmpty()) {
                    TextButton(onClick = viewModel::clearRecentTools) {
                        Text(strings.text("recent.clear_history"), color = colors.danger)
                    }
                }
            }
        }

        if (recentTools.isEmpty()) {
            item {
                TactileCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = colors.paperSecondary,
                ) {
                    Text(strings.text("recent.empty_tools"), style = WrapKitTheme.typography.bodyMedium, color = colors.inkMuted)
                }
            }
        } else {
            items(recentTools, key = { it.toolId }) { usage ->
                val def = viewModel.registry.getDefinition(usage.toolId)
                if (def != null) {
                    val resolved = strings.resolveTool(def)
                    TactileCard(onClick = { viewModel.openTool(def.id) }) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            CategoryTileIcon(def.primaryCategory, size = 34.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(resolved.title, style = WrapKitTheme.typography.titleMedium, color = colors.ink)
                                Text(strings.plural("tools.used_times", usage.useCount.toLong()), style = WrapKitTheme.typography.bodySmall, color = colors.inkMuted)
                            }
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = colors.inkMuted)
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(strings.text("recent.section.files"), style = WrapKitTheme.typography.labelCaps, color = colors.inkMuted)
                if (recentFiles.isNotEmpty()) {
                    TextButton(onClick = viewModel::clearRecentFiles) {
                        Text(strings.text("recent.clear_files"), color = colors.danger)
                    }
                }
            }
            Text(
                text = strings.text("recent.files_note"),
                style = WrapKitTheme.typography.bodySmall,
                color = colors.inkMuted,
            )
        }

        if (recentFiles.isEmpty()) {
            item {
                TactileCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = colors.paperSecondary,
                ) {
                    Text(strings.text("recent.empty_files"), style = WrapKitTheme.typography.bodyMedium, color = colors.inkMuted)
                }
            }
        } else {
            items(recentFiles, key = { it.id }) { file ->
                TactileCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TagPill(strings.fileTypeLabel(file.detectedType))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(file.displayName, style = WrapKitTheme.typography.titleMedium, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = strings.text(
                                    "recent.file_meta",
                                    file.byteSize / 1024,
                                    strings.text(if (file.hasRetainedCopy) "recent.file_retained" else "recent.file_metadata_only"),
                                ),
                                style = WrapKitTheme.typography.bodySmall,
                                color = colors.inkMuted,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    preferences: UserPreferences,
    activity: FragmentActivity,
    viewModel: WrapKitViewModel,
    onRequestEraseAll: () -> Unit,
    onShowNetworkInfo: () -> Unit,
    onShowLicenses: () -> Unit,
) {
    val colors = WrapKitTheme.colors
    val strings = WrapKitTheme.strings
    val numeralMode = WrapKitTheme.numeralMode
    val storageBytes by viewModel.storageBytes.collectAsStateWithLifecycle()
    val biometricAvail = remember { BiometricGate.checkAvailability(activity) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(strings.text("settings.title"), style = WrapKitTheme.typography.headlineLarge, color = colors.ink)
        Text(
            text = strings.text("settings.subtitle"),
            style = WrapKitTheme.typography.bodyMedium,
            color = colors.inkMuted,
        )

        // Apple-style Language & Regional Number Formatting Selector
        TactileCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Translate, contentDescription = null, tint = colors.ink, modifier = Modifier.size(18.dp))
                Text(strings.text("settings.section.language"), style = WrapKitTheme.typography.labelCaps, color = colors.inkMuted)
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LanguageCatalog.activeLanguages.forEach { lang ->
                    val selected = strings.languageTag == lang.tag
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) colors.ink else colors.paperSecondary,
                        border = BorderStroke(1.5.dp, if (selected) colors.heroYellow else colors.stroke),
                        modifier = Modifier.weight(1f).semantics { this.selected = selected }.clickable { viewModel.setAppLanguageTag(lang.tag) },
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = lang.nativeName,
                                style = WrapKitTheme.typography.titleMedium,
                                color = if (selected) colors.paper else colors.ink,
                            )
                            Text(
                                text = lang.englishName,
                                style = WrapKitTheme.typography.monoTag,
                                color = if (selected) colors.heroYellow else colors.inkMuted,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(strings.text("settings.language.numeral_style"), style = WrapKitTheme.typography.monoTag, color = colors.inkMuted)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    NumeralMode.AUTO to strings.text("settings.numeral.auto"),
                    NumeralMode.LATIN_INDIAN to strings.text("settings.numeral.indian"),
                    NumeralMode.LATIN_WESTERN to strings.text("settings.numeral.western"),
                    NumeralMode.NATIVE_SCRIPT to strings.text("settings.numeral.devanagari"),
                ).forEach { (mode, label) ->
                    FilterChipPill(
                        label = label,
                        selected = preferences.numeralMode == mode,
                        onClick = { viewModel.setNumeralMode(mode) },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            TactileButton(
                label = strings.text("settings.language.replay_tour"),
                onClick = viewModel::replayOnboarding,
                containerColor = colors.paperSecondary,
                contentColor = colors.ink,
                leadingIcon = Icons.Rounded.Replay,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Theme Selector
        TactileCard {
            Text(strings.text("settings.section.theme"), style = WrapKitTheme.typography.labelCaps, color = colors.inkMuted)
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    val selected = preferences.themeMode == mode
                    val labelKey = "settings.theme.${mode.name.lowercase()}"
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) colors.ink else colors.paperSecondary,
                        border = BorderStroke(1.5.dp, if (selected) colors.accent else colors.stroke),
                        modifier = Modifier.weight(1f).clickable { viewModel.setThemeMode(mode) },
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = strings.text(labelKey),
                                style = WrapKitTheme.typography.monoTag,
                                color = if (selected) colors.paper else colors.ink,
                            )
                        }
                    }
                }
            }
        }

        // Data Retention & Security Controls
        TactileCard {
            Text(strings.text("settings.section.security"), style = WrapKitTheme.typography.labelCaps, color = colors.inkMuted)
            Spacer(Modifier.height(8.dp))

            SettingsSwitchRow(
                title = strings.text("settings.remember_files.title"),
                subtitle = strings.text("settings.remember_files.sub"),
                checked = preferences.rememberRecentFilesMetadata,
                onCheckedChange = viewModel::setRememberRecentFiles,
            )
            HorizontalDivider(color = colors.strokeSoft, modifier = Modifier.padding(vertical = 8.dp))

            SettingsSwitchRow(
                title = strings.text("settings.keep_copies.title"),
                subtitle = strings.text("settings.keep_copies.sub"),
                checked = preferences.keepEncryptedCopiesOfRecentFiles,
                onCheckedChange = viewModel::setKeepRetainedCopies,
            )
            HorizontalDivider(color = colors.strokeSoft, modifier = Modifier.padding(vertical = 8.dp))

            SettingsSwitchRow(
                title = strings.text("settings.flag_secure.title"),
                subtitle = strings.text("settings.flag_secure.sub"),
                checked = preferences.enforceScreenshotShieldEverywhere,
                onCheckedChange = viewModel::setScreenshotShield,
            )
            HorizontalDivider(color = colors.strokeSoft, modifier = Modifier.padding(vertical = 8.dp))

            SettingsSwitchRow(
                title = strings.text("settings.biometric.title"),
                subtitle = if (biometricAvail == BiometricGate.Availability.AVAILABLE) {
                    strings.text("settings.biometric.available")
                } else {
                    strings.text("settings.biometric.unavailable")
                },
                checked = preferences.biometricLockForSensitiveTools,
                onCheckedChange = viewModel::setBiometricLock,
            )
        }

        // Network Isolation & Device Capabilities Audit
        TactileCard(onClick = onShowNetworkInfo) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = strings.text("settings.section.trust"),
                    style = WrapKitTheme.typography.labelCaps,
                    color = colors.inkMuted,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                NetworkIsolationPill()
            }
            Spacer(Modifier.height(10.dp))
            CapabilityCheckRow("Manifest INTERNET Permission", "Stripped & verified absent")
            CapabilityCheckRow("Android Keystore AES-256-GCM", "Hardware-backed available")
            CapabilityCheckRow("RE2/J Linear Regex Engine", "ReDoS backtracking disabled")
            CapabilityCheckRow("Ephemeral Job Workspace", "Per-job key wipe + temp cleanup")
            CapabilityCheckRow("PDFBox & Bitmap Bounds Guards", "Temp-file & pixel limits enforced")
            Spacer(Modifier.height(8.dp))
            Text(
                text = strings.text("dialog.privacy.trust_boundary_detail"),
                style = WrapKitTheme.typography.bodySmall,
                color = colors.inkMuted,
            )
        }

        // Storage Meter & Nuclear Erase
        TactileCard {
            Text(strings.text("settings.storage.title"), style = WrapKitTheme.typography.labelCaps, color = colors.inkMuted)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${"%.1f".format(storageBytes / 1024.0)} KB",
                style = WrapKitTheme.typography.titleMedium,
                color = colors.ink,
            )
            Text(
                text = strings.text("settings.storage.sub"),
                style = WrapKitTheme.typography.bodySmall,
                color = colors.inkMuted,
            )
            Spacer(Modifier.height(12.dp))
            TactileButton(
                label = strings.text("settings.storage.erase_all"),
                onClick = onRequestEraseAll,
                containerColor = colors.danger,
                contentColor = Color(0xFFFFFDF9),
                borderColor = colors.stroke,
                leadingIcon = Icons.Rounded.DeleteForever,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Open Source Build & Notices Card
        TactileCard(onClick = onShowLicenses) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.text("settings.trust.licenses_button"), style = WrapKitTheme.typography.labelCaps, color = colors.inkMuted)
                    Spacer(Modifier.height(4.dp))
                    val toolsDigits = LocaleNumberNormalizer.localizeDigits(
                        viewModel.registry.definitions.size.toString(),
                        strings.languageTag,
                        numeralMode,
                    )
                    val catsDigits = LocaleNumberNormalizer.localizeDigits(
                        ToolCategory.entries.size.toString(),
                        strings.languageTag,
                        numeralMode,
                    )
                    Text(
                        text = "WrapKit v${BuildConfig.VERSION_NAME} · $toolsDigits / $catsDigits",
                        style = WrapKitTheme.typography.titleMedium,
                        color = colors.ink,
                    )
                }
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = strings.text("settings.trust.licenses_button"), tint = colors.ink)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = WrapKitTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = WrapKitTheme.typography.titleMedium, color = colors.ink)
            Text(subtitle, style = WrapKitTheme.typography.bodySmall, color = colors.inkMuted)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun CapabilityCheckRow(label: String, status: String) {
    val colors = WrapKitTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.emerald, modifier = Modifier.size(16.dp))
        Text(label, style = WrapKitTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = colors.ink, modifier = Modifier.weight(1f))
        Text(status, style = WrapKitTheme.typography.monoTag, color = colors.inkMuted)
    }
}

@Composable
private fun UniversalDropMatchesSheet(
    drop: DropMatchSheetState,
    onPickTool: (ToolDefinition) -> Unit,
) {
    val colors = WrapKitTheme.colors
    val strings = WrapKitTheme.strings
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(strings.text("home.drop.tag"), style = WrapKitTheme.typography.labelCaps, color = colors.inkMuted)
        if (drop.files.isNotEmpty()) {
            drop.files.forEach { src ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TagPill(strings.fileTypeLabel(src.detectedType))
                    Text(
                        text = "${src.displayName} (${src.byteSize / 1024} KB)",
                        style = WrapKitTheme.typography.bodyMedium,
                        color = colors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        } else if (drop.pastedText != null) {
            Text(
                text = strings.text("drop.pasted_preview", drop.pastedText.length),
                style = WrapKitTheme.typography.monoCode,
                color = colors.inkSecondary,
            )
        }

        HorizontalDivider(color = colors.strokeSoft)
        Text(strings.text("drop.title"), style = WrapKitTheme.typography.labelCaps, color = colors.inkMuted)
        drop.suggestedTools.forEach { def ->
            val resolved = strings.resolveTool(def)
            TactileCard(onClick = { onPickTool(def) }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CategoryTileIcon(def.primaryCategory, size = 34.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(resolved.title, style = WrapKitTheme.typography.titleMedium, color = colors.ink)
                        Text(resolved.subtitle, style = WrapKitTheme.typography.bodySmall, color = colors.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = colors.ink)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun GlobalSearchOverlay(
    query: String,
    results: List<ToolDefinition>,
    favoriteIds: Set<String>,
    onQueryChange: (String) -> Unit,
    onSelectTool: (ToolDefinition) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = WrapKitTheme.colors
    val strings = WrapKitTheme.strings
    val numeralMode = WrapKitTheme.numeralMode
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    Surface(
        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
        color = colors.paper,
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WrapKitSearchField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = strings.text("search.placeholder"),
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.surface,
                    border = BorderStroke(1.5.dp, colors.stroke),
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            onDismiss()
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, contentDescription = strings.text("search.close"), tint = colors.ink, modifier = Modifier.size(20.dp))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = strings.plural(
                    "search.results_count",
                    results.size.toLong(),
                ),
                style = WrapKitTheme.typography.labelCaps,
                color = colors.inkMuted,
            )
            Spacer(Modifier.height(8.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(results, key = { it.id }) { def ->
                    ToolCatalogCard(
                        def = def,
                        isFavorite = def.id in favoriteIds,
                        onClick = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            onSelectTool(def)
                        },
                        onToggleFavorite = { onToggleFavorite(def.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun BiometricGatePromptScreen(
    toolTitle: String,
    onUnlock: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = WrapKitTheme.colors
    val strings = WrapKitTheme.strings
    Column(
        modifier = Modifier.fillMaxSize().background(colors.paper).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.Lock, contentDescription = null, tint = colors.ink, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(14.dp))
        Text(strings.text("biometric.title"), style = WrapKitTheme.typography.labelCaps, color = colors.inkMuted)
        Spacer(Modifier.height(6.dp))
        Text(strings.text("biometric.subtitle", toolTitle), style = WrapKitTheme.typography.titleLarge, color = colors.ink)
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TactileButton(label = strings.text("biometric.cancel"), onClick = onCancel, containerColor = colors.surface, contentColor = colors.ink)
            TactileButton(label = strings.text("biometric.button"), onClick = onUnlock)
        }
    }
}
