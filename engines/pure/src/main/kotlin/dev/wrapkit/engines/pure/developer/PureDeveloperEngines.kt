package dev.wrapkit.engines.pure.developer

import com.google.re2j.Pattern
import com.google.re2j.PatternSyntaxException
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class JsonFormatterEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "json-formatter",
        title = "JSON Formatter",
        subtitle = "Pretty-print or minify JSON locally with indentation control",
        primaryCategory = ToolCategory.DEVELOPER,
        categories = persistentSetOf(ToolCategory.DEVELOPER, ToolCategory.DATA),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.JSON, WrapKitFileType.TEXT),
        outputType = WrapKitFileType.JSON,
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        isFeatured = true,
        acceptsFiles = true,
        relatedToolIds = persistentListOf("json-validator", "base64-codec", "csv-viewer"),
        keywords = persistentListOf("json", "pretty", "beautify", "minify", "format"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "indent",
                label = "Indentation",
                defaultKey = "2",
                choices = listOf(
                    ChoiceItem("2", "2 spaces"),
                    ChoiceItem("4", "4 spaces"),
                    ChoiceItem("minify", "Minify"),
                ),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context)
        context.checkCancelled()
        val indentMode = extractOptions(input)["indent"] ?: "2"
        val element = try {
            Json.parseToJsonElement(raw)
        } catch (e: Exception) {
            return ToolResult.Failure(
                userMessage = e.message ?: "Invalid JSON syntax",
                diagnosticCode = "JSON_PARSE_ERROR",
            )
        }
        val formatted = when (indentMode) {
            "minify" -> Json { prettyPrint = false }.encodeToString(JsonElement.serializer(), element)
            "4" -> Json { prettyPrint = true; prettyPrintIndent = "    " }
                .encodeToString(JsonElement.serializer(), element)
            else -> Json { prettyPrint = true; prettyPrintIndent = "  " }
                .encodeToString(JsonElement.serializer(), element)
        }
        return successText(
            text = formatted,
            format = "JSON",
            metrics = listOf(
                MetricItem("Input", "${raw.length} chars"),
                MetricItem("Output", "${formatted.length} chars"),
            ),
        )
    }
}

class JsonValidatorEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "json-validator",
        title = "JSON Validator",
        subtitle = "Validate syntax and inspect root type, nesting depth, and key count",
        primaryCategory = ToolCategory.DEVELOPER,
        categories = persistentSetOf(ToolCategory.DEVELOPER, ToolCategory.DATA),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.JSON, WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.DIFF_INSPECTOR,
        acceptsFiles = true,
        relatedToolIds = persistentListOf("json-formatter", "csv-viewer"),
        keywords = persistentListOf("json", "lint", "validate", "syntax"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context)
        context.checkCancelled()
        val element = try {
            Json.parseToJsonElement(raw)
        } catch (e: Exception) {
            return ToolResult.Failure(
                userMessage = "Invalid JSON: ${e.message}",
                diagnosticCode = "JSON_INVALID",
            )
        }
        val stats = inspectStats(element)
        val rootKind = when (element) {
            is JsonObject -> "Object (${element.size} keys)"
            is JsonArray -> "Array (${element.size} items)"
            is JsonPrimitive -> if (element.isString) "String" else "Primitive"
        }
        val report = buildString {
            appendLine("VALID JSON")
            appendLine("Root type: $rootKind")
            appendLine("Max nesting depth: ${stats.maxDepth}")
            appendLine("Total keys: ${stats.keyCount}")
            appendLine("Total array elements: ${stats.arrayItems}")
            append("Total nodes: ${stats.nodeCount}")
        }
        return successText(
            text = report,
            format = "VALID",
            metrics = listOf(
                MetricItem("Depth", stats.maxDepth.toString()),
                MetricItem("Keys", stats.keyCount.toString()),
                MetricItem("Nodes", stats.nodeCount.toString()),
            ),
        )
    }

    private data class JsonStats(val maxDepth: Int, val keyCount: Int, val arrayItems: Int, val nodeCount: Int)

    private fun inspectStats(el: JsonElement, depth: Int = 1): JsonStats = when (el) {
        is JsonObject -> {
            var maxD = depth
            var keys = el.size
            var arr = 0
            var nodes = 1
            for (v in el.values) {
                val sub = inspectStats(v, depth + 1)
                if (sub.maxDepth > maxD) maxD = sub.maxDepth
                keys += sub.keyCount
                arr += sub.arrayItems
                nodes += sub.nodeCount
            }
            JsonStats(maxD, keys, arr, nodes)
        }
        is JsonArray -> {
            var maxD = depth
            var keys = 0
            var arr = el.size
            var nodes = 1
            for (v in el) {
                val sub = inspectStats(v, depth + 1)
                if (sub.maxDepth > maxD) maxD = sub.maxDepth
                keys += sub.keyCount
                arr += sub.arrayItems
                nodes += sub.nodeCount
            }
            JsonStats(maxD, keys, arr, nodes)
        }
        is JsonPrimitive -> JsonStats(depth, 0, 0, 1)
    }
}

class Base64CodecEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "base64-codec",
        title = "Base64 Encoder / Decoder",
        subtitle = "Encode or decode Base64 and URL-safe Base64 for text or files",
        primaryCategory = ToolCategory.DEVELOPER,
        categories = persistentSetOf(ToolCategory.DEVELOPER, ToolCategory.SECURITY),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT, WrapKitFileType.BINARY),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        acceptsFiles = true,
        relatedToolIds = persistentListOf("url-codec", "hash-generator"),
        keywords = persistentListOf("base64", "encode", "decode", "url safe"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "direction",
                label = "Mode",
                defaultKey = "encode",
                choices = listOf(
                    ChoiceItem("encode", "Encode → Base64"),
                    ChoiceItem("decode", "Decode ← Base64"),
                ),
            ),
            ToolOptionSpec.Toggle("urlSafe", "URL-safe alphabet (-_)", false),
            ToolOptionSpec.Toggle("stripPadding", "Omit '=' padding", false),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val opts = extractOptions(input)
        val direction = opts["direction"] ?: "encode"
        val urlSafe = opts["urlSafe"] == "true"
        val noPad = opts["stripPadding"] == "true"
        context.checkCancelled()

        return when (direction) {
            "decode" -> {
                val text = extractTextPayload(input, context).trim()
                val decodedBytes = try {
                    if (urlSafe || text.contains('-') || text.contains('_')) {
                        Base64.getUrlDecoder().decode(text)
                    } else {
                        Base64.getDecoder().decode(text)
                    }
                } catch (e: IllegalArgumentException) {
                    return ToolResult.Failure(
                        userMessage = "Invalid Base64 input: ${e.message}",
                        diagnosticCode = "BASE64_DECODE_ERROR",
                    )
                }
                successText(
                    text = decodedBytes.decodeToString(),
                    format = "DECODED",
                    metrics = listOf(MetricItem("Bytes", decodedBytes.size.toString())),
                )
            }
            else -> {
                val rawBytes = when (input) {
                    is ToolInput.SingleFile -> input.file.openBytes()
                    is ToolInput.Text -> input.text.encodeToByteArray()
                    else -> ByteArray(0)
                }
                var encoder = if (urlSafe) Base64.getUrlEncoder() else Base64.getEncoder()
                if (noPad) encoder = encoder.withoutPadding()
                val encoded = encoder.encodeToString(rawBytes)
                successText(
                    text = encoded,
                    format = "BASE64",
                    metrics = listOf(
                        MetricItem("Input", "${rawBytes.size} B"),
                        MetricItem("Output", "${encoded.length} chars"),
                    ),
                )
            }
        }
    }
}

class UrlCodecEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "url-codec",
        title = "URL Encoder / Decoder",
        subtitle = "Percent-encode, decode, and inspect URL query parameters",
        primaryCategory = ToolCategory.DEVELOPER,
        categories = persistentSetOf(ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        relatedToolIds = persistentListOf("base64-codec", "qr-generator"),
        keywords = persistentListOf("url", "uri", "percent", "query", "decode"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "mode",
                label = "Operation",
                defaultKey = "decode",
                choices = listOf(
                    ChoiceItem("decode", "Decode & Parse"),
                    ChoiceItem("encode", "Encode Component"),
                ),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context).trim()
        context.checkCancelled()
        val mode = extractOptions(input)["mode"] ?: "decode"
        return if (mode == "encode") {
            val encoded = URLEncoder.encode(raw, "UTF-8").replace("+", "%20")
            successText(encoded, format = "ENCODED")
        } else {
            val decoded = try {
                URLDecoder.decode(raw, "UTF-8")
            } catch (e: IllegalArgumentException) {
                return ToolResult.Failure("Malformed percent encoding: ${e.message}", "URL_DECODE_ERROR")
            }
            val parsedDetails = runCatching {
                val uri = URI(raw)
                buildString {
                    appendLine("Decoded: $decoded")
                    if (!uri.scheme.isNullOrBlank()) appendLine("Scheme: ${uri.scheme}")
                    if (!uri.host.isNullOrBlank()) appendLine("Host: ${uri.host}")
                    if (!uri.rawPath.isNullOrBlank()) appendLine("Path: ${uri.rawPath}")
                    val query = uri.rawQuery
                    if (!query.isNullOrBlank()) {
                        appendLine("Query Parameters:")
                        query.split("&").forEach { pair ->
                            val parts = pair.split("=", limit = 2)
                            val k = URLDecoder.decode(parts[0], "UTF-8")
                            val v = parts.getOrNull(1)?.let { URLDecoder.decode(it, "UTF-8") } ?: ""
                            appendLine("  • $k = $v")
                        }
                    }
                }.trimEnd()
            }.getOrDefault(decoded)
            successText(parsedDetails, format = "DECODED")
        }
    }
}

class UuidGeneratorEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    private val secureRandom = SecureRandom()

    override val definition = ToolDefinition(
        id = "uuid-generator",
        title = "UUID Generator",
        subtitle = "Generate cryptographic UUID v4 and time-ordered RFC 9562 UUID v7 IDs",
        primaryCategory = ToolCategory.DEVELOPER,
        categories = persistentSetOf(ToolCategory.DEVELOPER, ToolCategory.SECURITY),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        supportsManualText = false,
        relatedToolIds = persistentListOf("hash-generator", "password-generator"),
        keywords = persistentListOf("uuid", "v4", "v7", "guid", "identifier"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "version",
                label = "UUID Version",
                defaultKey = "v7",
                choices = listOf(
                    ChoiceItem("v7", "v7 (Time-ordered)"),
                    ChoiceItem("v4", "v4 (Random)"),
                ),
            ),
            ToolOptionSpec.IntSlider("count", "Count", min = 1, max = 50, defaultValue = 5),
            ToolOptionSpec.Toggle("uppercase", "Uppercase", false),
            ToolOptionSpec.Toggle("noHyphens", "Remove hyphens", false),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        ValidationResult.Valid

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val opts = extractOptions(input)
        val version = opts["version"] ?: "v7"
        val count = (opts["count"]?.toIntOrNull() ?: 5).coerceIn(1, 50)
        val upper = opts["uppercase"] == "true"
        val noHyphens = opts["noHyphens"] == "true"

        val generated = (1..count).map {
            context.checkCancelled()
            var value = if (version == "v7") nextUuidV7().toString() else nextUuidV4().toString()
            if (noHyphens) value = value.replace("-", "")
            if (upper) value = value.uppercase()
            value
        }

        return successText(
            text = generated.joinToString("\n"),
            format = "UUID ${version.uppercase()}",
            metrics = listOf(MetricItem("Generated", count.toString())),
        )
    }

    private fun nextUuidV4(): UUID {
        val bytes = ByteArray(16).also(secureRandom::nextBytes)
        bytes[6] = ((bytes[6].toInt() and 0x0F) or 0x40).toByte()
        bytes[8] = ((bytes[8].toInt() and 0x3F) or 0x80).toByte()
        val buf = ByteBuffer.wrap(bytes)
        return UUID(buf.long, buf.long)
    }

    private fun nextUuidV7(): UUID {
        val timestampMs = System.currentTimeMillis()
        val randomBytes = ByteArray(10).also(secureRandom::nextBytes)
        val bytes = ByteArray(16)
        bytes[0] = ((timestampMs shr 40) and 0xFF).toByte()
        bytes[1] = ((timestampMs shr 32) and 0xFF).toByte()
        bytes[2] = ((timestampMs shr 24) and 0xFF).toByte()
        bytes[3] = ((timestampMs shr 16) and 0xFF).toByte()
        bytes[4] = ((timestampMs shr 8) and 0xFF).toByte()
        bytes[5] = (timestampMs and 0xFF).toByte()
        bytes[6] = ((randomBytes[0].toInt() and 0x0F) or 0x70).toByte()
        bytes[7] = randomBytes[1]
        bytes[8] = ((randomBytes[2].toInt() and 0x3F) or 0x80).toByte()
        System.arraycopy(randomBytes, 3, bytes, 9, 7)
        val buf = ByteBuffer.wrap(bytes)
        return UUID(buf.long, buf.long)
    }
}

class TimestampConverterEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "timestamp-converter",
        title = "Timestamp Converter",
        subtitle = "Convert Unix epoch seconds/millis and ISO-8601 dates across zones",
        primaryCategory = ToolCategory.DEVELOPER,
        categories = persistentSetOf(ToolCategory.DEVELOPER, ToolCategory.UTILITIES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        relatedToolIds = persistentListOf("uuid-generator", "json-formatter"),
        keywords = persistentListOf("unix", "epoch", "iso8601", "timestamp", "date"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy, allowEmpty = true)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context).trim()
        context.checkCancelled()
        val instant = if (raw.isEmpty() || raw.equals("now", ignoreCase = true)) {
            Instant.now()
        } else {
            val numeric = raw.toLongOrNull()
            if (numeric != null) {
                if (kotlin.math.abs(numeric) >= 100_000_000_000L) {
                    Instant.ofEpochMilli(numeric)
                } else {
                    Instant.ofEpochSecond(numeric)
                }
            } else {
                try {
                    Instant.parse(raw)
                } catch (_: Exception) {
                    try {
                        ZonedDateTime.parse(raw).toInstant()
                    } catch (e: Exception) {
                        return ToolResult.Failure(
                            "Enter Unix seconds/millis, ISO-8601 (e.g. 2026-12-03T12:00:00Z), or leave empty for current time.",
                            "TIMESTAMP_PARSE_ERROR",
                        )
                    }
                }
            }
        }

        val utc = instant.atZone(ZoneId.of("UTC"))
        val local = instant.atZone(ZoneId.systemDefault())
        val out = buildString {
            appendLine("Unix Seconds: ${instant.epochSecond}")
            appendLine("Unix Milliseconds: ${instant.toEpochMilli()}")
            appendLine("ISO-8601 (UTC): ${DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(utc)}")
            appendLine("Local (${local.zone.id}): ${DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss z").format(local)}")
            append("RFC-1123: ${DateTimeFormatter.RFC_1123_DATE_TIME.format(utc)}")
        }
        return successText(
            text = out,
            format = "EPOCH",
            metrics = listOf(MetricItem("Epoch s", instant.epochSecond.toString())),
        )
    }
}

class HashGeneratorEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "hash-generator",
        title = "Hash & Checksum Generator",
        subtitle = "SHA-256, SHA-384, SHA-512, SHA-1, MD5, and HMAC for text or files",
        primaryCategory = ToolCategory.DEVELOPER,
        categories = persistentSetOf(ToolCategory.DEVELOPER, ToolCategory.SECURITY, ToolCategory.FILES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT, WrapKitFileType.BINARY),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        isFeatured = true,
        acceptsFiles = true,
        relatedToolIds = persistentListOf("file-inspector", "base64-codec", "uuid-generator"),
        keywords = persistentListOf("sha256", "sha512", "checksum", "hmac", "digest", "md5"),
        options = persistentListOf(
            ToolOptionSpec.TextField(
                key = "hmacKey",
                label = "Optional HMAC Key",
                placeholder = "Leave empty for plain hashes",
                isSensitive = true,
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val opts = extractOptions(input)
        val hmacKey = opts["hmacKey"].orEmpty()
        val bytes = when (input) {
            is ToolInput.SingleFile -> input.file.openBytes()
            is ToolInput.Text -> input.text.encodeToByteArray()
            else -> ByteArray(0)
        }
        context.checkCancelled()

        val sha256 = digest("SHA-256", bytes)
        val sha384 = digest("SHA-384", bytes)
        val sha512 = digest("SHA-512", bytes)
        val sha1 = digest("SHA-1", bytes)
        val md5 = digest("MD5", bytes)

        val out = buildString {
            appendLine("SHA-256: $sha256")
            appendLine("SHA-384: $sha384")
            appendLine("SHA-512: $sha512")
            appendLine("SHA-1 (legacy): $sha1")
            appendLine("MD5 (legacy): $md5")
            if (hmacKey.isNotEmpty()) {
                val mac = Mac.getInstance("HmacSHA256")
                mac.init(SecretKeySpec(hmacKey.encodeToByteArray(), "HmacSHA256"))
                append("HMAC-SHA256: ${mac.doFinal(bytes).toHex()}")
            }
        }.trimEnd()

        return successText(
            text = out,
            format = "DIGEST",
            metrics = listOf(MetricItem("Input Size", "${bytes.size} B")),
        )
    }

    private fun digest(algo: String, bytes: ByteArray): String =
        MessageDigest.getInstance(algo).digest(bytes).toHex()

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}

class RegexTesterEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "regex-tester",
        title = "Regex Tester (ReDoS-Safe)",
        subtitle = "Linear-time RE2 engine with capture groups and live replace",
        primaryCategory = ToolCategory.DEVELOPER,
        categories = persistentSetOf(ToolCategory.DEVELOPER, ToolCategory.TEXT),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.DIFF_INSPECTOR,
        isFeatured = true,
        relatedToolIds = persistentListOf("text-cleaner", "text-redactor"),
        keywords = persistentListOf("regex", "re2", "pattern", "match", "capture", "redos"),
        safetyNote = "Powered by Google RE2/J linear-time matching (no backtracking ReDoS). Backreferences and lookarounds are unsupported.",
        options = persistentListOf(
            ToolOptionSpec.TextField("pattern", "Regex Pattern", defaultValue = """\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b"""),
            ToolOptionSpec.TextField("replacement", "Optional Replace String", defaultValue = ""),
            ToolOptionSpec.Toggle("caseInsensitive", "Case-insensitive (i)", false),
            ToolOptionSpec.Toggle("multiline", "Multiline anchors (^/$)", true),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy, allowEmpty = true)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val text = extractTextPayload(input, context)
        val opts = extractOptions(input)
        val patternText = opts["pattern"].orEmpty()
        if (patternText.isEmpty()) {
            return ToolResult.Failure("Enter a regex pattern in Options.", "EMPTY_PATTERN")
        }
        if (patternText.length > 10_000) {
            return ToolResult.Failure("Pattern exceeds 10,000 characters.", "PATTERN_TOO_LONG")
        }

        var flags = 0
        if (opts["caseInsensitive"] == "true") flags = flags or Pattern.CASE_INSENSITIVE
        if (opts["multiline"] != "false") flags = flags or Pattern.MULTILINE

        val startNs = System.nanoTime()
        val compiled = try {
            Pattern.compile(patternText, flags)
        } catch (e: PatternSyntaxException) {
            return ToolResult.Failure(
                userMessage = "RE2 Syntax Error: ${e.description ?: e.message}. (Note: lookarounds & backreferences are excluded by design to prevent ReDoS.)",
                diagnosticCode = "RE2_SYNTAX_ERROR",
            )
        }

        val matcher = compiled.matcher(text)
        val matches = mutableListOf<String>()
        while (matcher.find() && matches.size < 500) {
            context.checkCancelled()
            val groups = (1..matcher.groupCount()).mapNotNull { g ->
                matcher.group(g)?.let { "g$g=\"$it\"" }
            }
            val groupInfo = if (groups.isEmpty()) "" else "  [${groups.joinToString(", ")}]"
            matches += "[${matcher.start()}..${matcher.end()}] \"${matcher.group(0)}\"$groupInfo"
            if (matcher.start() == matcher.end() && matcher.end() >= text.length) break
        }
        val replacement = opts["replacement"].orEmpty()
        val replaced = if (replacement.isNotEmpty()) {
            matcher.reset()
            matcher.replaceAll(replacement)
        } else {
            null
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L

        val out = buildString {
            appendLine("Matches found: ${matches.size} (${elapsedMs}ms)")
            if (matches.isEmpty()) {
                appendLine("No matches.")
            } else {
                matches.forEachIndexed { i, item -> appendLine("${i + 1}. $item") }
            }
            if (replaced != null) {
                appendLine()
                appendLine("--- Replaced Output ---")
                append(replaced)
            }
        }.trimEnd()

        return successText(
            text = out,
            format = "RE2",
            metrics = listOf(
                MetricItem("Matches", matches.size.toString()),
                MetricItem("Time", "${elapsedMs}ms"),
            ),
        )
    }
}
