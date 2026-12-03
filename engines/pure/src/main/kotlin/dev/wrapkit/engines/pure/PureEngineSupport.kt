@file:Suppress("MatchingDeclarationName")

package dev.wrapkit.engines.pure

import dev.wrapkit.core.model.MetricItem
import dev.wrapkit.core.model.ResourcePolicy
import dev.wrapkit.core.model.ToolExecutionContext
import dev.wrapkit.core.model.ToolInput
import dev.wrapkit.core.model.ToolResult
import dev.wrapkit.core.model.ValidationResult
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json

internal object PureJsonFormats {
    @OptIn(ExperimentalSerializationApi::class)
    val PRETTY_2: Json = Json {
        prettyPrint = true
        prettyPrintIndent = "  "
    }
}

internal fun validateTextInput(
    input: ToolInput,
    policy: ResourcePolicy,
    allowEmpty: Boolean = false,
): ValidationResult {
    return when (input) {
        is ToolInput.Text -> {
            if (!allowEmpty && input.text.isBlank()) {
                ValidationResult.Invalid("Enter or paste text to process.")
            } else if (input.text.length > policy.maxTextChars) {
                ValidationResult.Invalid("Text exceeds ${policy.maxTextChars} character limit.")
            } else {
                ValidationResult.Valid
            }
        }
        is ToolInput.SingleFile -> {
            if (input.file.byteSize > policy.maxInputBytes) {
                ValidationResult.Invalid("File exceeds size limit.")
            } else {
                ValidationResult.Valid
            }
        }
        else -> ValidationResult.Invalid("Expected text or file input.")
    }
}

internal suspend fun extractTextPayload(
    input: ToolInput,
    context: ToolExecutionContext,
): String {
    context.checkCancelled()
    return when (input) {
        is ToolInput.Text -> input.text
        is ToolInput.SingleFile -> {
            val bytes = input.file.openBytes()
            if (bytes.size > context.policy.maxTextChars * 4) {
                throw IllegalArgumentException("Text file exceeds character buffer policy.")
            }
            bytes.decodeToString()
        }
        else -> throw IllegalArgumentException("Unsupported input type for text tool.")
    }
}

internal fun extractOptions(input: ToolInput): Map<String, String> = when (input) {
    is ToolInput.Text -> input.options
    is ToolInput.SingleFile -> input.options
    is ToolInput.MultiFile -> input.options
    is ToolInput.Parameters -> input.values
}

internal fun successText(
    text: String,
    format: String = "TEXT",
    metrics: List<MetricItem> = emptyList(),
    warnings: List<String> = emptyList(),
    markdown: Boolean = false,
): ToolResult.Success<dev.wrapkit.core.model.ToolOutput.TextResult> =
    ToolResult.Success(
        dev.wrapkit.core.model.ToolOutput.TextResult(
            primaryText = text,
            formatLabel = format,
            metrics = metrics,
            warnings = warnings,
            renderAsSanitizedMarkdown = markdown,
        ),
    )
