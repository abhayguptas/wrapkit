package dev.wrapkit.core.workbench

import dev.wrapkit.core.i18n.LanguageCatalog
import dev.wrapkit.core.i18n.WrapKitStrings
import dev.wrapkit.core.model.EphemeralJobWorkspace
import dev.wrapkit.core.model.InputStreamSource
import dev.wrapkit.core.model.NumeralMode
import dev.wrapkit.core.model.ProgressReporter
import dev.wrapkit.core.model.RecentFileMetadata
import dev.wrapkit.core.model.ToolDefinition
import dev.wrapkit.core.model.ToolEngine
import dev.wrapkit.core.model.ToolExecutionContext
import dev.wrapkit.core.model.ToolInput
import dev.wrapkit.core.model.ToolOutput
import dev.wrapkit.core.model.ToolResult
import dev.wrapkit.core.model.ValidationResult
import dev.wrapkit.core.security.EphemeralWorkspaceManager
import dev.wrapkit.core.storage.SafWriteCleaner
import dev.wrapkit.core.storage.WrapKitStorageRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.CoroutineContext

/**
 * Deterministic Undo/Redo operation history stack for editor & text states.
 */
class OperationHistoryStack<S>(private val maxCapacity: Int = 30) {
    private val undoStack = ArrayDeque<S>()
    private val redoStack = ArrayDeque<S>()
    private var current: S? = null

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun reset(initial: S) {
        undoStack.clear()
        redoStack.clear()
        current = initial
    }

    fun push(next: S) {
        val prev = current
        if (prev == next) return
        if (prev != null) {
            if (undoStack.size >= maxCapacity) undoStack.removeFirst()
            undoStack.addLast(prev)
        }
        current = next
        redoStack.clear()
    }

    fun undo(): S? {
        if (undoStack.isEmpty()) return null
        current?.let { redoStack.addLast(it) }
        val target = undoStack.removeLast()
        current = target
        return target
    }

    fun redo(): S? {
        if (redoStack.isEmpty()) return null
        current?.let { undoStack.addLast(it) }
        val target = redoStack.removeLast()
        current = target
        return target
    }
}

sealed interface ExecutionUiState {
    data object Idle : ExecutionUiState
    data class Running(val progress: Float, val statusMessage: String) : ExecutionUiState
    data class Success(val output: ToolOutput, val elapsedMs: Long) : ExecutionUiState
    data class Error(val message: String, val diagnosticCode: String = "") : ExecutionUiState
}

/**
 * Runs ToolEngine invocations off the main thread inside EphemeralWorkspaceManager, managing
 * cancellation, progress streaming, and metadata persistence.
 */
class ToolExecutionCoordinator(
    private val workspaceManager: EphemeralWorkspaceManager,
    private val storageRepository: WrapKitStorageRepository,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<ExecutionUiState>(ExecutionUiState.Idle)
    val state: StateFlow<ExecutionUiState> = _state.asStateFlow()

    private var activeJob: Job? = null
    private var lastStagedOutputs: List<File> = emptyList()

    fun cancelActive() {
        activeJob?.cancel()
        activeJob = null
        _state.value = ExecutionUiState.Idle
    }

    fun resetOutput() {
        _state.value = ExecutionUiState.Idle
    }

    @Suppress("UNCHECKED_CAST")
    fun runTool(
        engine: ToolEngine<out ToolInput, out ToolOutput>,
        input: ToolInput,
    ) {
        activeJob?.cancel()
        activeJob = scope.launch {
            val activePrefs = storageRepository.preferences.first()
            val effectiveLocale = LanguageCatalog.resolveEffectiveTag(activePrefs.appLanguageTag)
            val effectiveNumerals = activePrefs.numeralMode
            val def = engine.definition
            val typedEngine = engine as ToolEngine<ToolInput, ToolOutput>
            val validation = withContext(Dispatchers.Default) {
                typedEngine.validate(input, def.resourcePolicy)
            }
            if (validation is ValidationResult.Invalid) {
                _state.value = ExecutionUiState.Error(validation.reason, "VALIDATION_FAILED")
                return@launch
            }

            _state.value = ExecutionUiState.Running(0f, WrapKitStrings.forTag(effectiveLocale).text("workbench.processing"))
            val started = System.currentTimeMillis()
            try {
                // Keep output artifacts in a managed workspace cleaned when superseded or app stops
                val result = workspaceManager.withJobWorkspace(encryptTempArtifacts = def.isSensitive) { session ->
                    val execContext = object : ToolExecutionContext {
                        override val coroutineContext: CoroutineContext = this@launch.coroutineContext
                        override val workspace: EphemeralJobWorkspace = session
                        override val policy = def.resourcePolicy
                        override val localeTag: String = effectiveLocale
                        override val numeralMode: NumeralMode = effectiveNumerals
                        override val progress = ProgressReporter { fraction, msg ->
                            _state.value = ExecutionUiState.Running(fraction.coerceIn(0f, 1f), msg)
                        }

                        override fun checkCancelled() {
                            this@launch.coroutineContext.ensureActive()
                        }
                    }

                    val engineResult = withContext(Dispatchers.Default) {
                        typedEngine.execute(input, execContext)
                    }
                    // Copy final output files outside the transient job dir only for active UI preview/export
                    preserveExportableArtifacts(engineResult, def)
                }

                when (result) {
                    is ToolResult.Success -> {
                        storageRepository.recordToolUsage(def.id)
                        recordRecentInputFilesIfEnabled(input, def)
                        val elapsed = System.currentTimeMillis() - started
                        _state.value = ExecutionUiState.Success(result.output, elapsed)
                    }
                    is ToolResult.Failure -> {
                        _state.value = ExecutionUiState.Error(result.userMessage, result.diagnosticCode)
                    }
                }
            } catch (_: CancellationException) {
                _state.value = ExecutionUiState.Idle
            } catch (
                @Suppress("TooGenericExceptionCaught")
                t: Throwable,
            ) {
                val msg = if (SafWriteCleaner.isOutOfSpaceError(t)) {
                    SafWriteCleaner.userMessageForFailure("Export failed", t)
                } else {
                    t.message ?: "Unexpected processing error."
                }
                _state.value = ExecutionUiState.Error(
                    msg,
                    if (SafWriteCleaner.isOutOfSpaceError(t)) "OUT_OF_SPACE" else "ENGINE_EXCEPTION",
                )
            }
        }
    }

    internal fun preserveExportableArtifacts(
        result: ToolResult<ToolOutput>,
        def: ToolDefinition,
        stagedRoot: File = File(System.getProperty("java.io.tmpdir") ?: "/tmp", "wrapkit_preview"),
    ): ToolResult<ToolOutput> {
        if (result !is ToolResult.Success) return result
        clearPreviousStagedOutputs()
        val stagedDir = stagedRoot.apply { mkdirs() }
        val newFiles = mutableListOf<File>()

        try {
            val updatedOutput = when (val out = result.output) {
                is ToolOutput.FileResult -> {
                    val moved = out.artifacts.map { art ->
                        val dest = File(stagedDir, "${def.id}_${System.nanoTime()}_${art.suggestedFileName}")
                        copyOrRollback(art.file, dest)
                        newFiles += dest
                        art.copy(file = dest)
                    }
                    out.copy(artifacts = moved)
                }
                is ToolOutput.ImagePreviewResult -> {
                    val dest = File(stagedDir, "${def.id}_${System.nanoTime()}_${out.artifact.suggestedFileName}")
                    copyOrRollback(out.artifact.file, dest)
                    newFiles += dest
                    out.copy(artifact = out.artifact.copy(file = dest))
                }
                else -> out
            }
            lastStagedOutputs = newFiles
            return ToolResult.Success(updatedOutput)
        } catch (
            @Suppress("TooGenericExceptionCaught")
            t: Throwable,
        ) {
            newFiles.forEach { runCatching { it.delete() } }
            throw t
        }
    }

    private fun copyOrRollback(source: File, dest: File) {
        try {
            source.copyTo(dest, overwrite = true)
        } catch (
            @Suppress("TooGenericExceptionCaught")
            t: Throwable,
        ) {
            runCatching { dest.delete() }
            throw t
        }
    }

    private fun clearPreviousStagedOutputs() {
        lastStagedOutputs.forEach { it.delete() }
        lastStagedOutputs = emptyList()
    }

    private suspend fun recordRecentInputFilesIfEnabled(input: ToolInput, def: ToolDefinition) {
        val prefs = storageRepository.preferences.first()
        if (!prefs.rememberRecentFilesMetadata) return
        val sources: List<InputStreamSource> = when (input) {
            is ToolInput.SingleFile -> listOf(input.file)
            is ToolInput.MultiFile -> input.files
            else -> emptyList()
        }
        for (src in sources) {
            val copyBytes = if (prefs.keepEncryptedCopiesOfRecentFiles && !def.isSensitive) {
                runCatching { src.openBytes() }.getOrNull()
            } else null
            storageRepository.recordRecentFile(
                metadata = RecentFileMetadata(
                    id = src.id,
                    displayName = src.displayName,
                    byteSize = src.byteSize,
                    mimeType = src.declaredMimeType ?: "application/octet-stream",
                    detectedType = src.detectedType,
                    lastOpenedEpochMs = System.currentTimeMillis(),
                    lastToolId = def.id,
                ),
                retainCopyBytes = copyBytes,
            )
        }
    }
}
