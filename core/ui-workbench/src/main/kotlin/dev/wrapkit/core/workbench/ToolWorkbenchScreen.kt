package dev.wrapkit.core.workbench

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.wrapkit.core.designsystem.CategoryTileIcon
import dev.wrapkit.core.designsystem.NetworkIsolationPill
import dev.wrapkit.core.designsystem.TactileButton
import dev.wrapkit.core.designsystem.TactileCard
import dev.wrapkit.core.designsystem.TagPill
import dev.wrapkit.core.designsystem.WrapKitSearchField
import dev.wrapkit.core.designsystem.WrapKitSheetDragHandle
import dev.wrapkit.core.designsystem.WrapKitTheme
import dev.wrapkit.core.designsystem.WrapKitWindowWidthClass
import dev.wrapkit.core.model.GeneratedArtifact
import dev.wrapkit.core.model.InputStreamSource
import dev.wrapkit.core.model.ToolDefinition
import dev.wrapkit.core.model.ToolEngine
import dev.wrapkit.core.model.ToolInput
import dev.wrapkit.core.model.ToolOptionSpec
import dev.wrapkit.core.model.ToolOutput
import dev.wrapkit.core.model.WorkspaceArchetype
import dev.wrapkit.core.model.WrapKitFileType
import dev.wrapkit.core.security.EphemeralWorkspaceManager
import dev.wrapkit.core.storage.DocumentAccessManager
import dev.wrapkit.core.storage.WrapKitStorageRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Suppress("LongMethod", "CyclomaticComplexMethod")
@Composable
fun ToolWorkbenchScreen(
    engine: ToolEngine<out ToolInput, out ToolOutput>,
    relatedTools: List<ToolDefinition>,
    isFavorite: Boolean,
    widthClass: WrapKitWindowWidthClass,
    initialText: String?,
    initialFiles: List<InputStreamSource>,
    documentAccessManager: DocumentAccessManager,
    storageRepository: WrapKitStorageRepository,
    workspaceManager: EphemeralWorkspaceManager,
    onToggleFavorite: () -> Unit,
    onOpenRelatedTool: (String) -> Unit,
    onShowNetworkInfo: () -> Unit,
    onBack: () -> Unit,
    onBackgroundExportRequested: ((ToolDefinition, InputStreamSource, Uri, Map<String, String>) -> Unit)? = null,
) {
    val def = engine.definition
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val haptic = LocalHapticFeedback.current
    val coordinator = remember(def.id) {
        ToolExecutionCoordinator(workspaceManager, storageRepository, scope)
    }
    DisposableEffect(def.id) {
        onDispose { coordinator.cancelActive() }
    }

    val execState by coordinator.state.collectAsStateWithLifecycle()
    LaunchedEffect(execState) {
        if (execState is ExecutionUiState.Success) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    val history = remember(def.id) { OperationHistoryStack<String>() }
    var textValue by remember(def.id) {
        mutableStateOf(initialText.orEmpty()).also { history.reset(initialText.orEmpty()) }
    }
    var secondaryTextValue by remember(def.id) { mutableStateOf("") }
    var selectedFiles by remember(def.id) { mutableStateOf(initialFiles) }
    val optionValues = remember(def.id) {
        mutableStateMapOf<String, String>().apply {
            def.options.forEach { opt ->
                when (opt) {
                    is ToolOptionSpec.Toggle -> put(opt.key, opt.defaultValue.toString())
                    is ToolOptionSpec.Choice -> put(opt.key, opt.defaultKey)
                    is ToolOptionSpec.IntSlider -> put(opt.key, opt.defaultValue.toString())
                    is ToolOptionSpec.TextField -> put(opt.key, opt.defaultValue)
                }
            }
        }
    }

    var showOptionsSheet by remember { mutableStateOf(false) }
    var pendingSaveArtifact by remember { mutableStateOf<GeneratedArtifact?>(null) }
    var pendingBgSource by remember { mutableStateOf<InputStreamSource?>(null) }

    val singlePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                documentAccessManager.inspectUri(uri, def.resourcePolicy).onSuccess { src ->
                    selectedFiles = listOf(src)
                    if (!def.supportsManualText && def.id != "pdf-draw-sign") {
                        coordinator.runTool(engine, ToolInput.SingleFile(src, optionValues.toMap()))
                    }
                }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Cannot open file", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val multiPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val loaded = uris.mapNotNull { documentAccessManager.inspectUri(it, def.resourcePolicy).getOrNull() }
                if (loaded.isNotEmpty()) {
                    selectedFiles = (selectedFiles + loaded).distinctBy { it.id }
                }
            }
        }
    }

    val safCreateLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*"),
    ) { destUri: Uri? ->
        val art = pendingSaveArtifact ?: return@rememberLauncherForActivityResult
        pendingSaveArtifact = null
        if (destUri != null) {
            scope.launch {
                documentAccessManager.writeToSafDestination(art.file, destUri)
                    .onSuccess {
                        Toast.makeText(context, "Saved ${art.suggestedFileName}", Toast.LENGTH_SHORT).show()
                    }
                    .onFailure {
                        Toast.makeText(context, "Save failed: ${it.message}", Toast.LENGTH_LONG).show()
                    }
            }
        }
    }

    val bgCreateLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*"),
    ) { destUri: Uri? ->
        val src = pendingBgSource ?: return@rememberLauncherForActivityResult
        pendingBgSource = null
        if (destUri != null) {
            onBackgroundExportRequested?.invoke(def, src, destUri, optionValues.toMap())
        }
    }

    fun triggerRun() {
        focusManager.clearFocus()
        keyboardController?.hide()
        val input: ToolInput = when {
            def.acceptsMultipleFiles && selectedFiles.isNotEmpty() ->
                ToolInput.MultiFile(selectedFiles, optionValues.toMap())
            selectedFiles.isNotEmpty() ->
                ToolInput.SingleFile(selectedFiles.first(), optionValues.toMap())
            else -> ToolInput.Text(textValue, secondaryText = secondaryTextValue, options = optionValues.toMap())
        }
        coordinator.runTool(engine, input)
    }

    // Auto-run if files arrived from Share Sheet or non-manual generators are opened
    LaunchedEffect(def.id, initialFiles) {
        if (initialFiles.isNotEmpty()) {
            triggerRun()
        } else if (!def.supportsManualText && !def.acceptsFiles) {
            triggerRun()
        }
    }

    fun pickFiles() {
        val mimes = def.acceptedInputTypes.flatMap { it.mimePrefixes }.map {
            if (it.endsWith("/")) "$it*" else it
        }.ifEmpty { listOf("*/*") }.toTypedArray()
        if (def.acceptsMultipleFiles) multiPickerLauncher.launch(mimes) else singlePickerLauncher.launch(mimes)
    }

    fun saveArtifact(artifact: GeneratedArtifact) {
        pendingSaveArtifact = artifact
        safCreateLauncher.launch(artifact.suggestedFileName)
    }

    fun shareArtifact(artifact: GeneratedArtifact) {
        val shareUri = storageRepository.stageForShare(artifact.file, artifact.suggestedFileName)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = artifact.mimeType
            putExtra(Intent.EXTRA_STREAM, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share ${artifact.suggestedFileName}"))
    }

    val colors = WrapKitTheme.colors
    val strings = WrapKitTheme.strings
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.paper),
    ) {
        StudioHeaderBar(
            def = def,
            isFavorite = isFavorite,
            hasOptions = def.options.isNotEmpty(),
            onBack = onBack,
            onToggleFavorite = onToggleFavorite,
            onOpenOptions = { showOptionsSheet = true },
            onShowNetworkInfo = onShowNetworkInfo,
        )

        val bodyModifier = Modifier
            .weight(1f)
            .fillMaxWidth()

        if (widthClass.supportsDualPaneStudio) {
            Row(modifier = bodyModifier) {
                WorkbenchPrimaryColumn(
                    modifier = Modifier
                        .weight(0.62f)
                        .fillMaxHeight(),
                    def = def,
                    textValue = textValue,
                    secondaryTextValue = secondaryTextValue,
                    selectedFiles = selectedFiles,
                    execState = execState,
                    canUndo = history.canUndo,
                    canRedo = history.canRedo,
                    relatedTools = relatedTools,
                signatureStrokes = optionValues["signature_strokes"].orEmpty(),
                onSignatureStrokesChange = { optionValues["signature_strokes"] = it },
                    onTextChange = {
                        history.push(it)
                        textValue = it
                    },
                    onSecondaryTextChange = { secondaryTextValue = it },
                    onSwapDiffInputs = {
                        val oldPrimary = textValue
                        history.push(secondaryTextValue)
                        textValue = secondaryTextValue
                        secondaryTextValue = oldPrimary
                    },
                    onUndo = { history.undo()?.let { textValue = it } },
                    onRedo = { history.redo()?.let { textValue = it } },
                    onManualPaste = {
                        val clip = documentAccessManager.readClipboardOnUserAction()
                        if (clip != null) {
                            history.push(clip)
                            textValue = clip
                        } else {
                            Toast.makeText(
                                context,
                                strings.text("workbench.clipboard_empty_toast"),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                    onPickFiles = ::pickFiles,
                    onRemoveFile = { idx -> selectedFiles = selectedFiles.toMutableList().also { it.removeAt(idx) } },
                    onMoveFile = { from, to ->
                        val mutable = selectedFiles.toMutableList()
                        val item = mutable.removeAt(from)
                        mutable.add(to, item)
                        selectedFiles = mutable
                    },
                    onClear = {
                        history.push("")
                        textValue = ""
                        secondaryTextValue = ""
                        selectedFiles = emptyList()
                        coordinator.resetOutput()
                    },
                    onRun = ::triggerRun,
                    onBackgroundExport = if (
                        onBackgroundExportRequested != null &&
                        def.archetype == WorkspaceArchetype.MEDIA_TIMELINE &&
                        def.outputType in setOf(WrapKitFileType.VIDEO, WrapKitFileType.AUDIO) &&
                        selectedFiles.firstOrNull()?.sourceUriString != null
                    ) {
                        {
                            val src = selectedFiles.first()
                            pendingBgSource = src
                            val ext = if (def.outputType == WrapKitFileType.AUDIO) "m4a" else "mp4"
                            bgCreateLauncher.launch("${src.displayName.substringBeforeLast('.')}_bg.$ext")
                        }
                    } else null,
                    onCancel = coordinator::cancelActive,
                    onQrScanned = { scanned ->
                        textValue = scanned
                        coordinator.runTool(engine, ToolInput.Text(scanned))
                    },
                    onCopyText = { text ->
                        scope.launch {
                            clipboard.setClipEntry(
                                ClipEntry(ClipData.newPlainText("copied_text", text))
                            )
                            Toast.makeText(
                                context,
                                strings.text("workbench.copied_toast"),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },

                    onSwapOutputToInput = { text ->
                        history.push(text)
                        textValue = text
                    },
                    onSaveArtifact = ::saveArtifact,
                    onShareArtifact = ::shareArtifact,
                    onOpenRelatedTool = onOpenRelatedTool,
                )

                if (def.options.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .weight(0.38f)
                            .fillMaxHeight()
                            .background(colors.paperSecondary)
                            .border(1.dp, colors.strokeSoft)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                    ) {
                        Text("INSPECTOR & OPTIONS", style = WrapKitTheme.typography.labelCaps, color = colors.inkMuted)
                        Spacer(Modifier.height(12.dp))
                        OptionsControlList(
                            options = def.options,
                            values = optionValues,
                            onOptionChanged = { k, v ->
                                optionValues[k] = v
                                if (!def.acceptsFiles || selectedFiles.isNotEmpty()) triggerRun()
                            },
                        )
                    }
                }
            }
        } else {
            WorkbenchPrimaryColumn(
                modifier = bodyModifier,
                def = def,
                textValue = textValue,
                secondaryTextValue = secondaryTextValue,
                selectedFiles = selectedFiles,
                execState = execState,
                canUndo = history.canUndo,
                canRedo = history.canRedo,
                relatedTools = relatedTools,
                signatureStrokes = optionValues["signature_strokes"].orEmpty(),
                onSignatureStrokesChange = { optionValues["signature_strokes"] = it },
                onTextChange = {
                    history.push(it)
                    textValue = it
                },
                onSecondaryTextChange = { secondaryTextValue = it },
                onSwapDiffInputs = {
                    val oldPrimary = textValue
                    history.push(secondaryTextValue)
                    textValue = secondaryTextValue
                    secondaryTextValue = oldPrimary
                },
                onUndo = { history.undo()?.let { textValue = it } },
                onRedo = { history.redo()?.let { textValue = it } },
                onManualPaste = {
                    val clip = documentAccessManager.readClipboardOnUserAction()
                    if (clip != null) {
                        history.push(clip)
                        textValue = clip
                    } else {
                        Toast.makeText(context, "Clipboard has no plain text.", Toast.LENGTH_SHORT).show()
                    }
                },
                onPickFiles = ::pickFiles,
                onRemoveFile = { idx -> selectedFiles = selectedFiles.toMutableList().also { it.removeAt(idx) } },
                onMoveFile = { from, to ->
                    val mutable = selectedFiles.toMutableList()
                    val item = mutable.removeAt(from)
                    mutable.add(to, item)
                    selectedFiles = mutable
                },
                onClear = {
                    history.push("")
                    textValue = ""
                    secondaryTextValue = ""
                    selectedFiles = emptyList()
                    coordinator.resetOutput()
                },
                onRun = ::triggerRun,
                onBackgroundExport = if (
                    onBackgroundExportRequested != null &&
                    def.archetype == WorkspaceArchetype.MEDIA_TIMELINE &&
                    def.outputType in setOf(WrapKitFileType.VIDEO, WrapKitFileType.AUDIO) &&
                    selectedFiles.firstOrNull()?.sourceUriString != null
                ) {
                    {
                        val src = selectedFiles.first()
                        pendingBgSource = src
                        val ext = if (def.outputType == WrapKitFileType.AUDIO) "m4a" else "mp4"
                        bgCreateLauncher.launch("${src.displayName.substringBeforeLast('.')}_bg.$ext")
                    }
                } else null,
                onCancel = coordinator::cancelActive,
                onQrScanned = { scanned ->
                    textValue = scanned
                    coordinator.runTool(engine, ToolInput.Text(scanned))
                },
                onCopyText = { text ->
                    scope.launch {
                        clipboard.setClipEntry(
                            ClipEntry(ClipData.newPlainText("copied_text", text))
                        )
                        Toast.makeText(
                            context,
                            strings.text("workbench.copied_toast"),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },

                onSwapOutputToInput = { text ->
                    history.push(text)
                    textValue = text
                },
                onSaveArtifact = ::saveArtifact,
                onShareArtifact = ::shareArtifact,
                onOpenRelatedTool = onOpenRelatedTool,
            )
        }
    }

    if (showOptionsSheet && def.options.isNotEmpty()) {
        ModalBottomSheet(
            onDismissRequest = { showOptionsSheet = false },
            sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(
                SheetValue.Hidden, SheetValue.Expanded)),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            containerColor = colors.paper,
            dragHandle = { WrapKitSheetDragHandle() },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Text(WrapKitTheme.strings.text("workbench.options_title"), style = WrapKitTheme.typography.labelCaps, color = colors.inkMuted)
                Spacer(Modifier.height(12.dp))
                OptionsControlList(
                    options = def.options,
                    values = optionValues,
                    toolId = def.id,
                    onOptionChanged = { k, v -> optionValues[k] = v },
                )
                Spacer(Modifier.height(16.dp))
                TactileButton(
                    label = WrapKitTheme.strings.text("workbench.options_apply"),
                    onClick = {
                        showOptionsSheet = false
                        triggerRun()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun StudioHeaderBar(
    def: ToolDefinition,
    isFavorite: Boolean,
    hasOptions: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenOptions: () -> Unit,
    onShowNetworkInfo: () -> Unit,
) {
    val colors = WrapKitTheme.colors
    val strings = WrapKitTheme.strings
    val resolvedDef = remember(def.id, strings.languageTag) { strings.resolveTool(def) }
    Surface(color = colors.paperSecondary) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.text("cd.back"), tint = colors.ink)
                }
                CategoryTileIcon(category = def.primaryCategory, size = 34.dp)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = resolvedDef.title,
                        style = WrapKitTheme.typography.titleMedium,
                        color = colors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = strings.categoryTitle(def.primaryCategory).uppercase(),
                        style = WrapKitTheme.typography.monoTag,
                        color = colors.inkMuted,
                    )
                }
                if (hasOptions) {
                    IconButton(onClick = onOpenOptions, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Tune, contentDescription = strings.text("cd.options"), tint = colors.ink)
                    }
                }
                IconButton(onClick = onToggleFavorite, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = strings.text(if (isFavorite) "cd.favorite_remove" else "cd.favorite_add"),
                        tint = if (isFavorite) colors.heroYellowDeep else colors.ink,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = resolvedDef.subtitle,
                    style = WrapKitTheme.typography.bodySmall,
                    color = colors.inkMuted,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                NetworkIsolationPill(onClick = onShowNetworkInfo)
            }
            HorizontalDivider(thickness = 1.5.dp, color = colors.stroke)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkbenchPrimaryColumn(
    modifier: Modifier,
    def: ToolDefinition,
    textValue: String,
    secondaryTextValue: String,
    selectedFiles: List<InputStreamSource>,
    execState: ExecutionUiState,
    canUndo: Boolean,
    canRedo: Boolean,
    relatedTools: List<ToolDefinition>,
    signatureStrokes: String,
    onSignatureStrokesChange: (String) -> Unit,
    onTextChange: (String) -> Unit,
    onSecondaryTextChange: (String) -> Unit,
    onSwapDiffInputs: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onManualPaste: () -> Unit,
    onPickFiles: () -> Unit,
    onRemoveFile: (Int) -> Unit,
    onMoveFile: (Int, Int) -> Unit,
    onClear: () -> Unit,
    onRun: () -> Unit,
    onBackgroundExport: (() -> Unit)? = null,
    onCancel: () -> Unit,
    onQrScanned: (String) -> Unit,
    onCopyText: (String) -> Unit,
    onSwapOutputToInput: (String) -> Unit,
    onSaveArtifact: (GeneratedArtifact) -> Unit,
    onShareArtifact: (GeneratedArtifact) -> Unit,
    onOpenRelatedTool: (String) -> Unit,
) {
    val colors = WrapKitTheme.colors
    val strings = WrapKitTheme.strings
    val resolvedDef = remember(def.id, strings.languageTag) { strings.resolveTool(def) }
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (resolvedDef.safetyNote != null) {
            TactileCard(
                containerColor = colors.emeraldSoft,
                borderColor = colors.stroke,
                contentPadding = PaddingValues(12.dp),
            ) {
                Text(
                    text = resolvedDef.safetyNote!!,
                    style = WrapKitTheme.typography.bodySmall,
                    color = colors.ink,
                )
            }
        }

        // Specialized QR Scanner extension
        if (def.archetype == WorkspaceArchetype.CUSTOM_QR_SCANNER) {
            CameraQrScannerExtension(
                onCodeDetected = onQrScanned,
                onPickImage = onPickFiles,
            )
        }

        // Input Card (supports manual text, file selection, or document ordered queue)
        if (def.supportsManualText || def.acceptsFiles) {
            TactileCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(strings.text("workbench.input"), style = WrapKitTheme.typography.labelCaps, color = colors.inkMuted)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        WorkbenchInputActionRow(
                            supportsManualText = def.supportsManualText,
                            acceptsFiles = def.acceptsFiles,
                            hasContent = textValue.isNotEmpty() || selectedFiles.isNotEmpty(),
                            canUndo = canUndo,
                            canRedo = canRedo,
                            onUndo = onUndo,
                            onRedo = onRedo,
                            onManualPaste = onManualPaste,
                            onPickFiles = onPickFiles,
                            onClear = onClear,
                        )
                    }
                }

                if (selectedFiles.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        selectedFiles.forEachIndexed { idx, file ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.paperSecondary)
                                    .border(1.dp, colors.strokeSoft, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TagPill(file.detectedType.label)
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(file.displayName, style = WrapKitTheme.typography.titleMedium, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${file.byteSize / 1024} KB", style = WrapKitTheme.typography.monoTag, color = colors.inkMuted)
                                }
                                if (def.acceptsMultipleFiles && selectedFiles.size > 1) {
                                    if (idx > 0) {
                                        IconButton(onClick = { onMoveFile(idx, idx - 1) }, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)) {
                                            Icon(Icons.Rounded.ArrowUpward, contentDescription = strings.text("cd.move_up"), tint = colors.ink)
                                        }
                                    }
                                    if (idx < selectedFiles.lastIndex) {
                                        IconButton(onClick = { onMoveFile(idx, idx + 1) }, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)) {
                                            Icon(Icons.Rounded.ArrowDownward, contentDescription = strings.text("cd.move_down"), tint = colors.ink)
                                        }
                                    }
                                }
                                IconButton(onClick = { onRemoveFile(idx) }, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)) {
                                    Icon(Icons.Rounded.Close, contentDescription = strings.text("cd.remove_file"), tint = colors.inkMuted)
                                }
                            }
                        }
                    }
                    if (def.acceptsMultipleFiles) {
                        Spacer(Modifier.height(8.dp))
                        TactileButton(
                            label = strings.text("workbench.add_more_files"),
                            onClick = onPickFiles,
                            containerColor = colors.surface,
                            contentColor = colors.ink,
                            leadingIcon = Icons.Rounded.Add,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else if (def.supportsManualText) {
                    Spacer(Modifier.height(8.dp))
                    if (def.archetype == WorkspaceArchetype.DIFF_INSPECTOR) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("INPUT A (ORIGINAL)", style = WrapKitTheme.typography.monoTag, color = colors.inkMuted)
                            IconButton(onClick = onSwapDiffInputs, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)) {
                                Icon(Icons.Rounded.SwapVert, contentDescription = strings.text("cd.swap_a_b"), tint = colors.ink)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                    OutlinedTextField(
                        value = textValue,
                        onValueChange = onTextChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = if (def.archetype == WorkspaceArchetype.DIFF_INSPECTOR) 96.dp else 120.dp, max = 240.dp),
                        placeholder = {
                            Text(
                                text = strings.text("workbench.text_placeholder"),
                                style = WrapKitTheme.typography.bodyMedium,
                                color = colors.inkMuted,
                            )
                        },
                        textStyle = WrapKitTheme.typography.monoCode.copy(color = colors.ink),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = colors.field,
                            unfocusedContainerColor = colors.field,
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.strokeSoft,
                        ),
                    )
                    if (def.archetype == WorkspaceArchetype.DIFF_INSPECTOR) {
                        Spacer(Modifier.height(10.dp))
                        Text(strings.text("workbench.secondary_label"), style = WrapKitTheme.typography.monoTag, color = colors.inkMuted)
                        Spacer(Modifier.height(4.dp))
                        OutlinedTextField(
                            value = secondaryTextValue,
                            onValueChange = onSecondaryTextChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 96.dp, max = 220.dp),
                            placeholder = {
                                Text(
                                    text = strings.text("workbench.secondary_placeholder"),
                                    style = WrapKitTheme.typography.bodyMedium,
                                    color = colors.inkMuted,
                                )
                            },
                            textStyle = WrapKitTheme.typography.monoCode.copy(color = colors.ink),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = colors.field,
                                unfocusedContainerColor = colors.field,
                                focusedBorderColor = colors.accent,
                                unfocusedBorderColor = colors.strokeSoft,
                            ),
                        )
                    }
                } else if (def.acceptsFiles) {
                    Spacer(Modifier.height(8.dp))
                    TactileButton(
                        label = strings.text("workbench.choose_file"),
                        onClick = onPickFiles,
                        containerColor = colors.heroYellow,
                        contentColor = Color(0xFF14161A),
                        leadingIcon = Icons.Rounded.FolderOpen,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // Primary Signature Ink Pad for Draw & Sign PDF
        if (def.id == "pdf-draw-sign") {
            SignaturePadCard(
                strokesSerialized = signatureStrokes,
                onStrokesChanged = onSignatureStrokesChange,
            )
        }

        // Primary Execute CTA
        TactileButton(
            label = if (execState is ExecutionUiState.Running) strings.text("workbench.processing") else strings.text("workbench.run_prefix", resolvedDef.title),
            onClick = onRun,
            leadingIcon = Icons.Rounded.PlayArrow,
            enabled = execState !is ExecutionUiState.Running,
            modifier = Modifier.fillMaxWidth(),
        )
        if (onBackgroundExport != null) {
            TactileButton(
                label = WrapKitTheme.strings.text("workbench.bg_export"),
                onClick = onBackgroundExport,
                containerColor = colors.surface,
                contentColor = colors.ink,
                leadingIcon = Icons.Rounded.Download,
                enabled = execState !is ExecutionUiState.Running,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        AnimatedVisibility(visible = execState is ExecutionUiState.Running) {
            val running = execState as? ExecutionUiState.Running
            if (running != null) {
                TactileCard(containerColor = colors.paperSecondary) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(running.statusMessage, style = WrapKitTheme.typography.bodyMedium, color = colors.ink)
                        IconButton(onClick = onCancel, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = strings.text("workbench.cancel"), tint = colors.danger)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { running.progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.accent,
                    )
                }
            }
        }

        if (execState is ExecutionUiState.Error) {
            TactileCard(containerColor = colors.dangerSoft, borderColor = colors.stroke) {
                Text("ACTION NEEDED", style = WrapKitTheme.typography.labelCaps, color = colors.danger)
                Spacer(Modifier.height(4.dp))
                Text(execState.message, style = WrapKitTheme.typography.bodyMedium, color = colors.ink)
            }
        }

        if (execState is ExecutionUiState.Success) {
            WorkbenchOutputView(
                output = execState.output,
                elapsedMs = execState.elapsedMs,
                supportsSwap = def.supportsManualText,
                onCopyText = onCopyText,
                onSwapToInput = onSwapOutputToInput,
                onSaveArtifact = onSaveArtifact,
                onShareArtifact = onShareArtifact,
            )
        }

        if (relatedTools.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(WrapKitTheme.strings.text("workbench.related_tools"), style = WrapKitTheme.typography.labelCaps, color = colors.inkMuted)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                relatedTools.forEach { rel ->
                    val relTitle = WrapKitTheme.strings.resolveTool(rel).title
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colors.surface,
                        border = BorderStroke(1.25.dp, colors.stroke),
                        modifier = Modifier.clickable { onOpenRelatedTool(rel.id) },
                    ) {
                        Text(
                            text = relTitle,
                            style = WrapKitTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.ink,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun WorkbenchInputActionRow(
    supportsManualText: Boolean,
    acceptsFiles: Boolean,
    hasContent: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onManualPaste: () -> Unit,
    onPickFiles: () -> Unit,
    onClear: () -> Unit,
) {
    val colors = WrapKitTheme.colors
    val strings = WrapKitTheme.strings
    if (supportsManualText) {
        IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Undo,
                contentDescription = strings.text("workbench.undo"),
                tint = if (canUndo) colors.ink else colors.inkMuted.copy(alpha = 0.4f),
            )
        }
        IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Redo,
                contentDescription = strings.text("workbench.redo"),
                tint = if (canRedo) colors.ink else colors.inkMuted.copy(alpha = 0.4f),
            )
        }
        IconButton(onClick = onManualPaste, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)) {
            Icon(Icons.Rounded.ContentPaste, contentDescription = strings.text("workbench.paste"), tint = colors.ink)
        }
    }
    if (acceptsFiles) {
        IconButton(onClick = onPickFiles, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)) {
            Icon(Icons.Rounded.FolderOpen, contentDescription = strings.text("workbench.choose_file"), tint = colors.ink)
        }
    }
    if (hasContent) {
        IconButton(onClick = onClear, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)) {
            Icon(Icons.Rounded.Delete, contentDescription = strings.text("workbench.clear"), tint = colors.danger)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkbenchOutputView(
    output: ToolOutput,
    elapsedMs: Long,
    supportsSwap: Boolean,
    onCopyText: (String) -> Unit,
    onSwapToInput: (String) -> Unit,
    onSaveArtifact: (GeneratedArtifact) -> Unit,
    onShareArtifact: (GeneratedArtifact) -> Unit,
) {
    val colors = WrapKitTheme.colors
    val strings = WrapKitTheme.strings
    when (output) {
        is ToolOutput.TextResult -> {
            TactileCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("OUTPUT", style = WrapKitTheme.typography.labelCaps, color = colors.inkMuted)
                        TagPill(output.formatLabel)
                        TagPill("${elapsedMs}ms")
                    }
                    Row {
                        if (supportsSwap) {
                            IconButton(onClick = { onSwapToInput(output.primaryText) }, modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Rounded.SwapVert, contentDescription = strings.text("cd.move_output_to_input"), tint = colors.ink)
                            }
                        }
                        IconButton(onClick = { onCopyText(output.primaryText) }, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = strings.text("cd.copy_output"), tint = colors.ink)
                        }
                    }
                }
                if (output.metrics.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        output.metrics.forEach { metric ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = colors.paperSecondary,
                                border = BorderStroke(1.dp, colors.strokeSoft),
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                    Text(metric.label.uppercase(), style = WrapKitTheme.typography.monoTag, color = colors.inkMuted)
                                    Text(metric.value, style = WrapKitTheme.typography.titleMedium, color = colors.ink)
                                }
                            }
                        }
                    }
                }
                if (output.warnings.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    output.warnings.forEach { w ->
                        Text("⚠ $w", style = WrapKitTheme.typography.bodySmall, color = colors.warning)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.field)
                        .border(1.dp, colors.strokeSoft, RoundedCornerShape(10.dp))
                        .padding(12.dp),
                ) {
                    Text(
                        text = output.primaryText,
                        style = if (output.renderAsSanitizedMarkdown) WrapKitTheme.typography.bodyMedium else WrapKitTheme.typography.monoCode,
                        color = colors.ink,
                    )
                }
            }
        }
        is ToolOutput.TableResult -> CsvDataStudioOutput(output, onCopyText)
        is ToolOutput.StructuredInspectorResult -> {
            TactileCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(output.title, style = WrapKitTheme.typography.titleMedium, color = colors.ink)
                    IconButton(onClick = { onCopyText(output.rawSummaryText) }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = strings.text("cd.copy_summary"), tint = colors.ink)
                    }
                }
                output.sections.forEach { section ->
                    Spacer(Modifier.height(10.dp))
                    Text(section.title, style = WrapKitTheme.typography.labelCaps, color = colors.inkMuted)
                    Spacer(Modifier.height(4.dp))
                    section.entries.forEach { (k, v) ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                        ) {
                            Text(k, style = WrapKitTheme.typography.bodySmall, color = colors.inkMuted)
                            Text(v, style = WrapKitTheme.typography.monoCode, color = colors.ink)
                        }
                    }
                }
            }
        }
        is ToolOutput.ImagePreviewResult -> {
            ImagePreviewCanvasOutput(output, onSaveArtifact, onShareArtifact)
        }
        is ToolOutput.FileResult -> {
            TactileCard {
                Text(output.headline, style = WrapKitTheme.typography.titleMedium, color = colors.ink)
                if (output.details.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        output.details.forEach { d -> TagPill("${d.label}: ${d.value}") }
                    }
                }
                output.artifacts.forEach { art ->
                    Spacer(Modifier.height(12.dp))
                    if (output.artifacts.size > 1) {
                        Text(
                            text = "${art.suggestedFileName} (${art.byteSize / 1024} KB)",
                            style = WrapKitTheme.typography.monoTag,
                            color = colors.inkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TactileButton(
                            label = WrapKitTheme.strings.text("workbench.output_save"),
                            onClick = { onSaveArtifact(art) },
                            leadingIcon = Icons.Rounded.Download,
                            modifier = Modifier.weight(1f),
                        )
                        TactileButton(
                            label = WrapKitTheme.strings.text("workbench.output_share"),
                            onClick = { onShareArtifact(art) },
                            leadingIcon = Icons.Rounded.Share,
                            containerColor = colors.surface,
                            contentColor = colors.ink,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CsvDataStudioOutput(
    table: ToolOutput.TableResult,
    onCopyText: (String) -> Unit,
) {
    val colors = WrapKitTheme.colors
    val strings = WrapKitTheme.strings
    var filterQuery by remember { mutableStateOf("") }
    var sortCol by remember { mutableStateOf<Int?>(null) }
    var sortAsc by remember { mutableStateOf(true) }

    val filteredRows = remember(table, filterQuery, sortCol, sortAsc) {
        val base = if (filterQuery.isBlank()) {
            table.rows
        } else {
            val q = filterQuery.lowercase()
            table.rows.filter { row -> row.any { it.lowercase().contains(q) } }
        }
        val col = sortCol
        if (col == null) base else {
            val comparator = compareBy<List<String>> { it.getOrElse(col) { "" } }
            if (sortAsc) base.sortedWith(comparator) else base.sortedWith(comparator.reversed())
        }
    }

    TactileCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("CSV STUDIO (${filteredRows.size}/${table.totalRowsBeforeCap} rows)", style = WrapKitTheme.typography.labelCaps, color = colors.inkMuted)
            IconButton(
                onClick = {
                    val txt = buildString {
                        appendLine(table.headers.joinToString(","))
                        filteredRows.take(500).forEach { appendLine(it.joinToString(",")) }
                    }
                    onCopyText(txt)
                },
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = strings.text("cd.copy_visible_csv"), tint = colors.ink)
            }
        }
        if (table.columnProfiles.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                table.columnProfiles.forEach { prof ->
                    TagPill("${prof.name} · ${prof.inferredType} (${prof.uniqueCount} uniq)")
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        WrapKitSearchField(
            value = filterQuery,
            onValueChange = { filterQuery = it },
            placeholder = "Filter table rows…",
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        val hScroll = rememberScrollState()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 160.dp, max = 360.dp)
                .border(1.dp, colors.strokeSoft, RoundedCornerShape(8.dp)),
        ) {
            LazyColumn(modifier = Modifier.fillMaxSize().horizontalScroll(hScroll)) {
                stickyHeader {
                    Row(modifier = Modifier.background(colors.ink)) {
                        table.headers.forEachIndexed { idx, header ->
                            Text(
                                text = header + if (sortCol == idx) (if (sortAsc) " ↑" else " ↓") else "",
                                style = WrapKitTheme.typography.monoTag,
                                color = colors.paper,
                                modifier = Modifier
                                    .width(128.dp)
                                    .clickable {
                                        if (sortCol == idx) sortAsc = !sortAsc else {
                                            sortCol = idx
                                            sortAsc = true
                                        }
                                    }
                                    .padding(10.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                itemsIndexed(filteredRows.take(500)) { rowIdx, row ->
                    Row(
                        modifier = Modifier.background(if (rowIdx % 2 == 0) colors.field else colors.paperSecondary),
                    ) {
                        row.forEach { cell ->
                            Text(
                                text = cell,
                                style = WrapKitTheme.typography.bodySmall,
                                color = colors.ink,
                                modifier = Modifier
                                    .width(128.dp)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ImagePreviewCanvasOutput(
    preview: ToolOutput.ImagePreviewResult,
    onSaveArtifact: (GeneratedArtifact) -> Unit,
    onShareArtifact: (GeneratedArtifact) -> Unit,
) {
    val colors = WrapKitTheme.colors
    val strings = WrapKitTheme.strings
    var bitmap by remember(preview.artifact.file.absolutePath) { mutableStateOf<Bitmap?>(null) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(preview.artifact.file.absolutePath) {
        bitmap = withContext(Dispatchers.IO) {
            val opts = BitmapFactory.Options().apply { inSampleSize = 1 }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(preview.artifact.file.absolutePath, bounds)
            val maxEdge = maxOf(bounds.outWidth, bounds.outHeight)
            if (maxEdge > 1440) opts.inSampleSize = (maxEdge / 1080).coerceAtLeast(1)
            BitmapFactory.decodeFile(preview.artifact.file.absolutePath, opts)
        }
    }

    TactileCard {
        Text("LIVE PREVIEW CANVAS", style = WrapKitTheme.typography.labelCaps, color = colors.inkMuted)
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .clip(RoundedCornerShape(10.dp))
                .drawBehind {
                    val cell = 14.dp.toPx()
                    val c1 = if (colors.isDark) Color(0xFF1A1D24) else Color(0xFFE9E4D8)
                    val c2 = if (colors.isDark) Color(0xFF232730) else Color(0xFFF7F4EC)
                    val cols = (size.width / cell).toInt() + 1
                    val rows = (size.height / cell).toInt() + 1
                    for (r in 0..rows) {
                        for (c in 0..cols) {
                            drawRect(
                                color = if ((r + c) % 2 == 0) c1 else c2,
                                topLeft = Offset(c * cell, r * cell),
                                size = Size(cell, cell),
                            )
                        }
                    }
                }
                .border(1.5.dp, colors.stroke, RoundedCornerShape(10.dp))
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 4f)
                        offset = if (scale == 1f) Offset.Zero else offset + pan
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            val bmp = bitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = strings.text("cd.processed_image_preview"),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            preview.metadataEntries.forEach { (k, v) ->
                TagPill("$k: $v")
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TactileButton(
                label = "Save",
                onClick = { onSaveArtifact(preview.artifact) },
                leadingIcon = Icons.Rounded.Download,
                modifier = Modifier.weight(1f),
            )
            TactileButton(
                label = "Share",
                onClick = { onShareArtifact(preview.artifact) },
                leadingIcon = Icons.Rounded.Share,
                containerColor = colors.surface,
                contentColor = colors.ink,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun CameraQrScannerExtension(
    onCodeDetected: (String) -> Unit,
    onPickImage: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = WrapKitTheme.colors
    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var cameraActive by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPerm = granted
        if (granted) cameraActive = true
    }

    TactileCard {
        Text("OFFLINE CAMERA SCANNER", style = WrapKitTheme.typography.labelCaps, color = colors.inkMuted)
        Spacer(Modifier.height(8.dp))
        if (cameraActive && hasCameraPerm) {
            val executor = remember { Executors.newSingleThreadExecutor() }
            DisposableEffect(Unit) { onDispose { executor.shutdown() } }
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.5.dp, colors.stroke, RoundedCornerShape(10.dp)),
                factory = { ctx ->
                    val previewView = PreviewView(ctx)
                    val cameraFuture = ProcessCameraProvider.getInstance(ctx)
                    cameraFuture.addListener({
                        val provider = cameraFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                        analysis.setAnalyzer(executor) { imageProxy ->
                            try {
                                val bmp = imageProxy.toBitmap()
                                val buffer = IntArray(bmp.width * bmp.height)
                                bmp.getPixels(buffer, 0, bmp.width, 0, 0, bmp.width, bmp.height)
                                val src = com.google.zxing.RGBLuminanceSource(bmp.width, bmp.height, buffer)
                                val bin = com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(src))
                                val decoded = runCatching {
                                    com.google.zxing.MultiFormatReader().decode(bin).text
                                }.getOrNull()
                                if (!decoded.isNullOrBlank()) {
                                    previewView.post {
                                        cameraActive = false
                                        onCodeDetected(decoded)
                                    }
                                }
                            } finally {
                                imageProxy.close()
                            }
                        }
                        runCatching {
                            provider.unbindAll()
                            provider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                analysis,
                            )
                        }
                    }, ContextCompat.getMainExecutor(ctx))
                    previewView
                },
            )
            Spacer(Modifier.height(8.dp))
            TactileButton(
                label = "Stop Camera",
                onClick = { cameraActive = false },
                containerColor = colors.surface,
                contentColor = colors.ink,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TactileButton(
                    label = "Open Camera",
                    onClick = {
                        if (hasCameraPerm) cameraActive = true
                        else permissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    leadingIcon = Icons.Rounded.QrCodeScanner,
                    modifier = Modifier.weight(1f),
                )
                TactileButton(
                    label = "From Image",
                    onClick = onPickImage,
                    leadingIcon = Icons.Rounded.FolderOpen,
                    containerColor = colors.surface,
                    contentColor = colors.ink,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OptionsControlList(
    options: List<ToolOptionSpec>,
    values: MutableMap<String, String>,
    toolId: String = "",
    onOptionChanged: (String, String) -> Unit,
) {
    val colors = WrapKitTheme.colors
    val strings = WrapKitTheme.strings
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        options.forEach { spec ->
            val optLabel = strings.optionLabel(toolId, spec.key, spec.label)
            when (spec) {
                is ToolOptionSpec.Toggle -> {
                    val checked = (values[spec.key]?.toBooleanStrictOrNull() ?: spec.defaultValue)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(optLabel, style = WrapKitTheme.typography.bodyMedium, color = colors.ink, modifier = Modifier.weight(1f))
                        Switch(
                            checked = checked,
                            onCheckedChange = {
                                values[spec.key] = it.toString()
                                onOptionChanged(spec.key, it.toString())
                            },
                        )
                    }
                }
                is ToolOptionSpec.Choice -> {
                    val activeKey = values[spec.key] ?: spec.defaultKey
                    Column {
                        Text(optLabel, style = WrapKitTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = colors.ink)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            spec.choices.forEach { choice ->
                                val selected = choice.key == activeKey
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (selected) colors.ink else colors.field,
                                    border = BorderStroke(1.25.dp, colors.stroke),
                                    modifier = Modifier.clickable {
                                        values[spec.key] = choice.key
                                        onOptionChanged(spec.key, choice.key)
                                    },
                                ) {
                                    Text(
                                        text = strings.choiceLabel(toolId, spec.key, choice.key, choice.label),
                                        style = WrapKitTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (selected) colors.paper else colors.ink,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                is ToolOptionSpec.IntSlider -> {
                    val current = (values[spec.key]?.toIntOrNull() ?: spec.defaultValue).coerceIn(spec.min, spec.max)

                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(optLabel, style = WrapKitTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = colors.ink)
                            TagPill("$current${spec.unit}")
                        }
                        val sliderState = remember(toolId, spec.key) {
                            SliderState(
                                value = current.toFloat(),
                                trackRange = spec.min.toFloat()..spec.max.toFloat(),
                            )
                        }

                        LaunchedEffect(current) {
                            if (sliderState.value != current.toFloat()) {
                                sliderState.value = current.toFloat()
                            }
                        }

                        Slider(
                            state = sliderState,
                            onValueChange = { raw ->
                                val stepped = ((raw / spec.step).toInt() * spec.step).coerceIn(spec.min, spec.max)
                                sliderState.value = stepped.toFloat()
                                values[spec.key] = stepped.toString()
                            },
                            onValueChangeFinished = {
                                onOptionChanged(spec.key, values[spec.key] ?: current.toString())
                            },
                            colors = SliderDefaults.colors(thumbColor = colors.ink, activeTrackColor = colors.accent)
                        )
                    }
                }

                is ToolOptionSpec.TextField -> {
                    val current = values[spec.key] ?: spec.defaultValue
                    val optPh = strings.optionPlaceholder(toolId, spec.key, spec.placeholder)
                    Column {
                        Text(optLabel, style = WrapKitTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = colors.ink)
                        Spacer(Modifier.height(4.dp))
                        OutlinedTextField(
                            value = current,
                            onValueChange = {
                                values[spec.key] = it
                                onOptionChanged(spec.key, it)
                            },
                            singleLine = spec.isSingleLine,
                            visualTransformation = if (spec.isSensitive) PasswordVisualTransformation() else VisualTransformation.None,
                            placeholder = if (optPh.isNotEmpty()) {
                                { Text(optPh, style = WrapKitTheme.typography.bodySmall) }
                            } else {
                                null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SignaturePadCard(
    strokesSerialized: String,
    onStrokesChanged: (String) -> Unit,
) {
    val colors = WrapKitTheme.colors
    var strokePaths by remember { mutableStateOf<List<List<Offset>>>(emptyList()) }
    var activeStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var canvasSize by remember { mutableStateOf(Size(1f, 1f)) }

    LaunchedEffect(strokesSerialized) {
        if (strokesSerialized.isEmpty()) {
            strokePaths = emptyList()
            activeStroke = emptyList()
        }
    }

    fun emitNormalized(paths: List<List<Offset>>, size: Size) {
        if (size.width <= 1f || size.height <= 1f) return
        val serialized = paths.filter { it.isNotEmpty() }.joinToString("|") { stroke ->
            stroke.joinToString(";") { pt ->
                val nx = (pt.x / size.width).coerceIn(0f, 1f)
                val ny = (pt.y / size.height).coerceIn(0f, 1f)
                String.format(java.util.Locale.US, "%.4f,%.4f", nx, ny)
            }
        }
        onStrokesChanged(serialized)
    }

    TactileCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(WrapKitTheme.strings.text("workbench.signature_pad"), style = WrapKitTheme.typography.labelCaps, color = colors.inkMuted)
            TactileButton(
                label = WrapKitTheme.strings.text("workbench.signature_clear"),
                onClick = {
                    strokePaths = emptyList()
                    activeStroke = emptyList()
                    onStrokesChanged("")
                },
                containerColor = colors.surface,
                contentColor = colors.ink,
            )
        }
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFFFFDF9))
                .border(1.5.dp, colors.stroke, RoundedCornerShape(12.dp)),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { start ->
                                canvasSize = Size(size.width.toFloat(), size.height.toFloat())
                                activeStroke = listOf(start)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                activeStroke = activeStroke + change.position
                            },
                            onDragEnd = {
                                if (activeStroke.isNotEmpty()) {
                                    val updated = strokePaths + listOf(activeStroke)
                                    strokePaths = updated
                                    activeStroke = emptyList()
                                    emitNormalized(updated, canvasSize)
                                }
                            },
                            onDragCancel = { activeStroke = emptyList() },
                        )
                    },
            ) {
                val allStrokes = if (activeStroke.isNotEmpty()) strokePaths + listOf(activeStroke) else strokePaths
                allStrokes.forEach { pts ->
                    if (pts.isNotEmpty()) {
                        val path = Path().apply {
                            moveTo(pts.first().x, pts.first().y)
                            pts.drop(1).forEach { p -> lineTo(p.x, p.y) }
                        }
                        drawPath(
                            path = path,
                            color = Color(0xFF14161A),
                            style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                }
            }
            if (strokePaths.isEmpty() && activeStroke.isEmpty()) {
                Text(
                    text = WrapKitTheme.strings.text("workbench.signature_hint"),
                    style = WrapKitTheme.typography.bodySmall,
                    color = colors.inkMuted,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
    }
}
