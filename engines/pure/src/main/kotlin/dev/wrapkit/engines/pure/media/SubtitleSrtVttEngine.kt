package dev.wrapkit.engines.pure.media

import dev.wrapkit.core.model.ChoiceItem
import dev.wrapkit.core.model.MetricItem
import dev.wrapkit.core.model.ResourcePolicy
import dev.wrapkit.core.model.ToolCategory
import dev.wrapkit.core.model.ToolDefinition
import dev.wrapkit.core.model.ToolEngine
import dev.wrapkit.core.model.ToolExecutionContext
import dev.wrapkit.core.model.ToolInput
import dev.wrapkit.core.model.ToolOptionSpec
import dev.wrapkit.core.model.ToolOutput
import dev.wrapkit.core.model.ToolResult
import dev.wrapkit.core.model.ValidationResult
import dev.wrapkit.core.model.WorkspaceArchetype
import dev.wrapkit.core.model.WrapKitFileType
import dev.wrapkit.engines.pure.extractOptions
import dev.wrapkit.engines.pure.extractTextPayload
import dev.wrapkit.engines.pure.successText
import dev.wrapkit.engines.pure.validateTextInput
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import java.util.Locale

/** Converts .srt <-> .vtt subtitles, strips cue timestamps to plain script, and time-shifts cues cleanly. */
class SubtitleSrtVttEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "subtitle-srt-vtt",
        title = "SRT / VTT Subtitle Studio",
        subtitle = "Convert .srt <-> WebVTT, shift timing offset (+/- ms), or strip to plain script",
        primaryCategory = ToolCategory.MEDIA,
        categories = persistentSetOf(ToolCategory.MEDIA, ToolCategory.TEXT),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Subtitles & Sync",
        relatedToolIds = persistentListOf("media-inspector", "video-studio"),
        keywords = persistentListOf("srt", "vtt", "webvtt", "subtitles", "captions", "shift", "sync"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "action",
                label = "Action",
                defaultKey = "to_vtt",
                choices = listOf(
                    ChoiceItem("to_vtt", "SRT → WebVTT (.vtt)"),
                    ChoiceItem("to_srt", "WebVTT → SRT (.srt)"),
                    ChoiceItem("plain_text", "Strip Timestamps → Transcript"),
                ),
            ),
            ToolOptionSpec.IntSlider("shift_ms", "Timing Offset (ms)", -10_000, 10_000, step = 100, defaultValue = 0, unit = "ms"),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context).replace("\uFEFF", "").replace("\r\n", "\n")
        val opts = extractOptions(input)
        val action = opts["action"] ?: "to_vtt"
        val shiftMs = opts["shift_ms"]?.toLongOrNull() ?: 0L
        val cues = parseCues(raw)
        if (cues.isEmpty()) {
            return ToolResult.Failure("No valid SRT or WebVTT timestamp cues found.", "SUBTITLE_PARSE_ERROR")
        }
        val out = when (action) {
            "plain_text" -> cues.joinToString("\n") { it.textLines.joinToString(" ") }
            "to_srt" -> cues.mapIndexed { idx, cue ->
                val s = fmtTime((cue.startMs + shiftMs).coerceAtLeast(0L), ',')
                val e = fmtTime((cue.endMs + shiftMs).coerceAtLeast(0L), ',')
                "${idx + 1}\n$s --> $e\n${cue.textLines.joinToString("\n")}"
            }.joinToString("\n\n")
            else -> buildString {
                appendLine("WEBVTT")
                appendLine()
                cues.forEachIndexed { idx, cue ->
                    val s = fmtTime((cue.startMs + shiftMs).coerceAtLeast(0L), '.')
                    val e = fmtTime((cue.endMs + shiftMs).coerceAtLeast(0L), '.')
                    appendLine("${idx + 1}")
                    appendLine("$s --> $e")
                    cue.textLines.forEach(::appendLine)
                    appendLine()
                }
            }.trim()
        }
        return successText(
            text = out,
            format = action.uppercase(Locale.US),
            metrics = listOf(MetricItem("Cues", "${cues.size}"), MetricItem("Shift", "${shiftMs}ms")),
        )
    }

    private data class Cue(val startMs: Long, val endMs: Long, val textLines: List<String>)

    private fun parseCues(raw: String): List<Cue> {
        val tsRegex = Regex("""(\d{1,2}:)?\d{2}:\d{2}[.,]\d{3}\s*-->\s*(\d{1,2}:)?\d{2}:\d{2}[.,]\d{3}""")
        val lines = raw.lines()
        val cues = mutableListOf<Cue>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()
            if (tsRegex.containsMatchIn(line)) {
                val parts = line.split("-->")
                val startMs = parseTsMs(parts[0].trim())
                val endToken = parts[1].trim().split(Regex("\\s+")).first()
                val endMs = parseTsMs(endToken)
                val body = mutableListOf<String>()
                i++
                while (i < lines.size && lines[i].isNotBlank()) {
                    body += lines[i].trimEnd()
                    i++
                }
                if (body.isNotEmpty()) cues += Cue(startMs, endMs, body)
            }
            i++
        }
        return cues
    }

    private fun parseTsMs(ts: String): Long {
        val clean = ts.replace(',', '.')
        val hmsMs = clean.split('.')
        val ms = hmsMs.getOrNull(1)?.padEnd(3, '0')?.take(3)?.toLongOrNull() ?: 0L
        val parts = hmsMs[0].split(':').mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            3 -> ((parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000L) + ms
            2 -> ((parts[0] * 60 + parts[1]) * 1000L) + ms
            else -> ms
        }
    }

    private fun fmtTime(totalMs: Long, sep: Char): String {
        val h = totalMs / 3_600_000L
        val m = (totalMs % 3_600_000L) / 60_000L
        val s = (totalMs % 60_000L) / 1_000L
        val ms = totalMs % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d%c%03d", h, m, s, sep, ms)
    }
}
