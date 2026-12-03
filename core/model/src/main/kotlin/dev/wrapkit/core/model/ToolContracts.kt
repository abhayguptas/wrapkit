package dev.wrapkit.core.model

import kotlin.coroutines.CoroutineContext
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import java.io.File

/**
 * Resource boundaries enforced per tool execution to prevent OOM and runaway work.
 */
data class ResourcePolicy(
    val maxInputBytes: Long = 50L * 1024L * 1024L,
    val maxTotalInputBytes: Long = 150L * 1024L * 1024L,
    val maxTextChars: Int = 2_000_000,
    val maxImagePixels: Long = 48_000_000L,
    val maxPdfPages: Int = 250,
    val timeoutMillis: Long = 30_000L,
)

/**
 * Declarative option specification rendered dynamically by workbench inspector panels.
 */
sealed interface ToolOptionSpec {
    val key: String
    val label: String

    data class Toggle(
        override val key: String,
        override val label: String,
        val defaultValue: Boolean,
        val hint: String? = null,
    ) : ToolOptionSpec

    data class Choice(
        override val key: String,
        override val label: String,
        val choices: List<ChoiceItem>,
        val defaultKey: String,
    ) : ToolOptionSpec

    data class IntSlider(
        override val key: String,
        override val label: String,
        val min: Int,
        val max: Int,
        val step: Int = 1,
        val defaultValue: Int,
        val unit: String = "",
    ) : ToolOptionSpec

    data class TextField(
        override val key: String,
        override val label: String,
        val defaultValue: String = "",
        val placeholder: String = "",
        val isSingleLine: Boolean = true,
        val isSensitive: Boolean = false,
    ) : ToolOptionSpec
}

data class ChoiceItem(
    val key: String,
    val label: String,
)

/**
 * Canonical, deduplicated descriptor for a single registered tool in WrapKit.
 */
data class ToolDefinition(
    val id: String,
    val title: String,
    val subtitle: String,
    val primaryCategory: ToolCategory,
    val categories: ImmutableSet<ToolCategory> = persistentSetOf(primaryCategory),
    val acceptedInputTypes: ImmutableSet<WrapKitFileType> = persistentSetOf(WrapKitFileType.TEXT),
    val outputType: WrapKitFileType = WrapKitFileType.TEXT,
    val archetype: WorkspaceArchetype,
    val isSensitive: Boolean = false,
    val isFeatured: Boolean = false,
    val acceptsFiles: Boolean = false,
    val acceptsMultipleFiles: Boolean = false,
    val supportsManualText: Boolean = true,
    val relatedToolIds: ImmutableList<String> = persistentListOf(),
    val keywords: ImmutableList<String> = persistentListOf(),
    val options: ImmutableList<ToolOptionSpec> = persistentListOf(),
    val resourcePolicy: ResourcePolicy = ResourcePolicy(),
    val safetyNote: String? = null,
    val subGroup: String? = null,
)

/**
 * Platform-neutral file source descriptor passed into engines without exposing UI or raw paths directly.
 */
data class InputStreamSource(
    val id: String,
    val displayName: String,
    val declaredMimeType: String?,
    val detectedType: WrapKitFileType,
    val byteSize: Long,
    val openBytes: suspend () -> ByteArray,
    val copyToFile: suspend (target: File) -> Unit,
    val sourceUriString: String? = null,
)

sealed interface ToolInput {
    data class Text(
        val text: String,
        val secondaryText: String = "",
        val options: Map<String, String> = emptyMap(),
    ) : ToolInput

    data class SingleFile(
        val file: InputStreamSource,
        val options: Map<String, String> = emptyMap(),
    ) : ToolInput

    data class MultiFile(
        val files: List<InputStreamSource>,
        val options: Map<String, String> = emptyMap(),
    ) : ToolInput

    data class Parameters(
        val values: Map<String, String>,
    ) : ToolInput
}

data class GeneratedArtifact(
    val suggestedFileName: String,
    val mimeType: String,
    val file: File,
    val byteSize: Long,
    val summaryMetrics: Map<String, String> = emptyMap(),
)

sealed interface ToolOutput {
    data class TextResult(
        val primaryText: String,
        val formatLabel: String = "TEXT",
        val metrics: List<MetricItem> = emptyList(),
        val warnings: List<String> = emptyList(),
        val renderAsSanitizedMarkdown: Boolean = false,
    ) : ToolOutput

    data class TableResult(
        val headers: List<String>,
        val rows: List<List<String>>,
        val totalRowsBeforeCap: Int,
        val columnProfiles: List<ColumnProfile> = emptyList(),
        val exportedCsvText: String? = null,
    ) : ToolOutput

    data class StructuredInspectorResult(
        val title: String,
        val sections: List<InspectorSection>,
        val rawSummaryText: String,
    ) : ToolOutput

    data class FileResult(
        val artifacts: List<GeneratedArtifact>,
        val headline: String,
        val details: List<MetricItem> = emptyList(),
    ) : ToolOutput

    data class ImagePreviewResult(
        val artifact: GeneratedArtifact,
        val widthPx: Int,
        val heightPx: Int,
        val originalBytes: Long?,
        val metadataEntries: List<Pair<String, String>> = emptyList(),
    ) : ToolOutput
}

data class MetricItem(
    val label: String,
    val value: String,
)

data class ColumnProfile(
    val name: String,
    val nonEmptyCount: Int,
    val uniqueCount: Int,
    val inferredType: String,
)

data class InspectorSection(
    val title: String,
    val entries: List<Pair<String, String>>,
)

sealed interface ValidationResult {
    data object Valid : ValidationResult
    data class Invalid(val reason: String) : ValidationResult
}

sealed interface ToolResult<out O : ToolOutput> {
    data class Success<O : ToolOutput>(val output: O) : ToolResult<O>
    data class Failure(
        val userMessage: String,
        val diagnosticCode: String,
        val recoverable: Boolean = true,
    ) : ToolResult<Nothing>
}

fun interface ProgressReporter {
    suspend fun report(fraction: Float, message: String)
}

interface EphemeralJobWorkspace {
    val rootDir: File
    fun allocateTempFile(prefix: String, suffix: String): File
}

interface ToolExecutionContext {
    val coroutineContext: CoroutineContext
    val workspace: EphemeralJobWorkspace
    val progress: ProgressReporter
    val policy: ResourcePolicy
    val localeTag: String get() = "en"
    val numeralMode: NumeralMode get() = NumeralMode.AUTO
    fun checkCancelled()
}

/**
 * Explicit processing contract separated cleanly from Compose UI and Android transport layers.
 */
interface ToolEngine<I : ToolInput, O : ToolOutput> {
    val definition: ToolDefinition
    suspend fun validate(input: I, policy: ResourcePolicy): ValidationResult
    suspend fun execute(input: I, context: ToolExecutionContext): ToolResult<O>
}
