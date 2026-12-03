package dev.wrapkit.engines.pure.developer

import dev.wrapkit.core.model.ChoiceItem
import dev.wrapkit.core.model.InspectorSection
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
import dev.wrapkit.engines.pure.PureJsonFormats
import dev.wrapkit.engines.pure.extractOptions
import dev.wrapkit.engines.pure.extractTextPayload
import dev.wrapkit.engines.pure.successText
import dev.wrapkit.engines.pure.validateTextInput
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.xml.sax.InputSource
import java.io.StringReader
import java.io.StringWriter
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.Instant
import java.util.Base64
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

/**
 * Semantic JSON diff engine that ignores object key ordering and reports Added, Removed, and Changed JSON paths.
 */
class JsonDiffEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "json-diff",
        title = "JSON Semantic Diff",
        subtitle = "Compare two JSON documents recursively while ignoring object key order",
        primaryCategory = ToolCategory.DEVELOPER,
        categories = persistentSetOf(ToolCategory.DEVELOPER, ToolCategory.DATA),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.JSON, WrapKitFileType.TEXT),
        outputType = WrapKitFileType.TEXT,
        archetype = WorkspaceArchetype.DIFF_INSPECTOR,
        relatedToolIds = persistentListOf("json-formatter", "json-validator", "text-diff"),
        keywords = persistentListOf("json", "diff", "compare", "patch", "changes"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val t = input as? ToolInput.Text
            ?: return ValidationResult.Invalid("Enter Input A and Input B JSON documents.")
        if (t.text.isBlank() || t.secondaryText.isBlank()) {
            return ValidationResult.Invalid("Enter JSON in both Input A and Input B to compare.")
        }
        if (t.text.length + t.secondaryText.length > policy.maxTextChars) {
            return ValidationResult.Invalid("Combined inputs exceed limit.")
        }
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val t = input as? ToolInput.Text
            ?: return ToolResult.Failure("Expected two JSON inputs.", "INVALID_INPUT")
        val left = try {
            Json.parseToJsonElement(t.text)
        } catch (e: Exception) {
            return ToolResult.Failure("Input A invalid JSON: ${e.message}", "JSON_A_PARSE_ERROR")
        }
        val right = try {
            Json.parseToJsonElement(t.secondaryText)
        } catch (e: Exception) {
            return ToolResult.Failure("Input B invalid JSON: ${e.message}", "JSON_B_PARSE_ERROR")
        }

        val diffs = mutableListOf<String>()
        var added = 0
        var removed = 0
        var changed = 0

        fun walk(path: String, a: JsonElement, b: JsonElement) {
            context.checkCancelled()
            if (diffs.size >= 500) return
            when {
                a is JsonObject && b is JsonObject -> {
                    val allKeys = (a.keys + b.keys).sorted()
                    for (k in allKeys) {
                        val subPath = if (path == "$") "$.$k" else "$path.$k"
                        when {
                            k !in a -> {
                                diffs += "+ ADDED   $subPath = ${b[k]}"
                                added++
                            }
                            k !in b -> {
                                diffs += "- REMOVED $subPath (was ${a[k]})"
                                removed++
                            }
                            else -> walk(subPath, a.getValue(k), b.getValue(k))
                        }
                    }
                }
                a is JsonArray && b is JsonArray -> {
                    val maxIdx = maxOf(a.size, b.size)
                    for (idx in 0 until maxIdx) {
                        val subPath = "$path[$idx]"
                        when {
                            idx >= a.size -> {
                                diffs += "+ ADDED   $subPath = ${b[idx]}"
                                added++
                            }
                            idx >= b.size -> {
                                diffs += "- REMOVED $subPath (was ${a[idx]})"
                                removed++
                            }
                            else -> walk(subPath, a[idx], b[idx])
                        }
                    }
                }
                a != b -> {
                    diffs += "~ CHANGED $path: $a  ->  $b"
                    changed++
                }
            }
        }

        walk("$", left, right)
        val body = if (diffs.isEmpty()) {
            "Semantically identical JSON documents (0 differences)."
        } else {
            diffs.joinToString("\n")
        }
        return successText(
            text = body,
            format = "JSON DIFF",
            metrics = listOf(
                MetricItem("Added", "+$added"),
                MetricItem("Removed", "-$removed"),
                MetricItem("Changed", "~$changed"),
            ),
        )
    }
}

/**
 * Offline JWT header & payload decoder with timestamp inspection and constant-time HMAC verification.
 */
class JwtInspectorEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "jwt-inspector",
        title = "JWT Decoder & HMAC Verify",
        subtitle = "Decode JWT header/claims, check expiry, and verify HS256/384/512 offline",
        primaryCategory = ToolCategory.DEVELOPER,
        categories = persistentSetOf(ToolCategory.DEVELOPER, ToolCategory.SECURITY),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        outputType = WrapKitFileType.JSON,
        archetype = WorkspaceArchetype.CALCULATOR_DOCUMENT,
        isSensitive = true,
        isFeatured = true,
        relatedToolIds = persistentListOf("base64-codec", "json-formatter", "hash-generator"),
        keywords = persistentListOf("jwt", "token", "bearer", "hmac", "hs256", "claims"),
        safetyNote = "Decodes & verifies tokens strictly in local memory with FLAG_SECURE active.",
        options = persistentListOf(
            ToolOptionSpec.TextField(
                key = "hmac_secret",
                label = "Optional HMAC Secret (verify HS256/384/512)",
                defaultValue = "",
                placeholder = "Leave blank to decode only",
                isSensitive = true,
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val base = validateTextInput(input, policy)
        if (base is ValidationResult.Invalid) return base
        val token = (input as? ToolInput.Text)?.text?.trim().orEmpty()
        if (token.count { it == '.' } != 2) {
            return ValidationResult.Invalid("JWT must contain 3 dot-separated Base64URL parts.")
        }
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val token = extractTextPayload(input, context).trim().removePrefix("Bearer ").trim()
        context.checkCancelled()
        val parts = token.split(".")
        if (parts.size != 3) {
            return ToolResult.Failure("Malformed JWT (expected 3 segments).", "JWT_FORMAT_ERROR")
        }

        val urlDecoder = Base64.getUrlDecoder()
        val prettyJson = PureJsonFormats.PRETTY_2
        val headerObj = try {
            val hText = urlDecoder.decode(parts[0]).toString(StandardCharsets.UTF_8)
            Json.parseToJsonElement(hText) as? JsonObject
                ?: return ToolResult.Failure("JWT header is not a JSON object.", "JWT_HEADER_ERROR")
        } catch (e: Exception) {
            return ToolResult.Failure("Failed to decode JWT header: ${e.message}", "JWT_DECODE_ERROR")
        }

        val payloadObj = try {
            val pText = urlDecoder.decode(parts[1]).toString(StandardCharsets.UTF_8)
            Json.parseToJsonElement(pText) as? JsonObject
                ?: return ToolResult.Failure("JWT payload is not a JSON object.", "JWT_PAYLOAD_ERROR")
        } catch (e: Exception) {
            return ToolResult.Failure("Failed to decode JWT payload: ${e.message}", "JWT_DECODE_ERROR")
        }

        val alg = (headerObj["alg"] as? JsonPrimitive)?.content.orEmpty()
        val typ = (headerObj["typ"] as? JsonPrimitive)?.content ?: "JWT"
        val nowSec = Instant.now().epochSecond

        val timingEntries = mutableListOf<Pair<String, String>>()
        listOf("iat" to "Issued At", "nbf" to "Not Before", "exp" to "Expires At").forEach { (key, label) ->
            val epoch = (payloadObj[key] as? JsonPrimitive)?.content?.toLongOrNull()
            if (epoch != null) {
                val iso = Instant.ofEpochSecond(epoch).toString()
                val note = if (key == "exp") {
                    if (epoch < nowSec) " (EXPIRED)" else " (ACTIVE)"
                } else {
                    ""
                }
                timingEntries += label to "$iso ($epoch)$note"
            }
        }
        if (timingEntries.isEmpty()) timingEntries += "Timestamps" to "No exp/iat/nbf claims present"

        val secret = extractOptions(input)["hmac_secret"].orEmpty()
        val sigStatus = if (secret.isEmpty()) {
            "Not verified (provide HMAC secret in Options for HS256/HS384/HS512)"
        } else {
            val jcaAlg = when (alg.uppercase(Locale.US)) {
                "HS256" -> "HmacSHA256"
                "HS384" -> "HmacSHA384"
                "HS512" -> "HmacSHA512"
                else -> null
            }
            if (jcaAlg == null) {
                "Unsupported local HMAC alg '$alg' (supports HS256/HS384/HS512)"
            } else {
                val signingInput = "${parts[0]}.${parts[1]}".toByteArray(StandardCharsets.US_ASCII)
                val mac = Mac.getInstance(jcaAlg).apply {
                    init(SecretKeySpec(secret.toByteArray(StandardCharsets.UTF_8), jcaAlg))
                }
                val expectedSig = mac.doFinal(signingInput)
                val actualSig = runCatching { urlDecoder.decode(parts[2]) }.getOrElse { ByteArray(0) }
                if (actualSig.isNotEmpty() && MessageDigest.isEqual(expectedSig, actualSig)) {
                    "VALID ($alg signature verified)"
                } else {
                    "INVALID ($alg signature mismatch)"
                }
            }
        }

        val headerFormatted = prettyJson.encodeToString(JsonObject.serializer(), headerObj)
        val payloadFormatted = prettyJson.encodeToString(JsonObject.serializer(), payloadObj)

        val sections = listOf(
            InspectorSection(
                "TOKEN OVERVIEW",
                listOf(
                    "Algorithm / Type" to "$alg / $typ",
                    "Signature Check" to sigStatus,
                ) + timingEntries,
            ),
            InspectorSection("HEADER", listOf("JSON" to headerFormatted)),
            InspectorSection("PAYLOAD CLAIMS", listOf("JSON" to payloadFormatted)),
        )
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "JWT INSPECTOR",
                sections = sections,
                rawSummaryText = "HEADER:\n$headerFormatted\n\nPAYLOAD:\n$payloadFormatted\n\nSIGNATURE: $sigStatus",
            ),
        )
    }
}

/**
 * XXE-hardened offline XML Formatter and Validator.
 */
class XmlFormatterEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "xml-formatter",
        title = "XML Formatter & Audit",
        subtitle = "Pretty-print or minify XML locally with XXE protection enabled",
        primaryCategory = ToolCategory.DEVELOPER,
        categories = persistentSetOf(ToolCategory.DEVELOPER, ToolCategory.DATA),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.XML, WrapKitFileType.SVG, WrapKitFileType.TEXT),
        outputType = WrapKitFileType.XML,
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        acceptsFiles = true,
        relatedToolIds = persistentListOf("svg-sanitizer", "json-formatter", "yaml-json-converter"),
        keywords = persistentListOf("xml", "format", "pretty", "validate", "xxe", "svg"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "mode",
                label = "Format",
                defaultKey = "2",
                choices = listOf(ChoiceItem("2", "2 spaces"), ChoiceItem("4", "4 spaces"), ChoiceItem("minify", "Minify")),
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
        val mode = extractOptions(input)["mode"] ?: "2"
        return try {
            val dbf = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                setFeature("http://xml.org/sax/features/external-general-entities", false)
                setFeature("http://xml.org/sax/features/external-parameter-entities", false)
                isXIncludeAware = false
                isExpandEntityReferences = false
            }
            val doc = dbf.newDocumentBuilder().parse(InputSource(StringReader(raw)))
            stripWhitespaceTextNodes(doc.documentElement)

            val tf = TransformerFactory.newInstance().apply {
                setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
            }.newTransformer()
            if (mode == "minify") {
                tf.setOutputProperty(OutputKeys.INDENT, "no")
            } else {
                tf.setOutputProperty(OutputKeys.INDENT, "yes")
                tf.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", mode)
            }
            val writer = StringWriter()
            tf.transform(DOMSource(doc), StreamResult(writer))
            val out = writer.toString().trim()
            successText(
                text = out,
                format = "XML",
                metrics = listOf(MetricItem("Root", doc.documentElement.tagName), MetricItem("Chars", "${out.length}")),
            )
        } catch (e: Exception) {
            ToolResult.Failure("XML error (DOCTYPE & external entities blocked): ${e.message}", "XML_PARSE_ERROR")
        }
    }

    private fun stripWhitespaceTextNodes(node: org.w3c.dom.Node) {
        val list = node.childNodes
        for (i in list.length - 1 downTo 0) {
            val child = list.item(i)
            if (child.nodeType == org.w3c.dom.Node.TEXT_NODE && child.nodeValue.isBlank()) {
                node.removeChild(child)
            } else if (child.nodeType == org.w3c.dom.Node.ELEMENT_NODE) {
                stripWhitespaceTextNodes(child)
            }
        }
    }
}

/**
 * Quote-aware SQL query formatter and minifier.
 */
class SqlFormatterEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "sql-formatter",
        title = "SQL Formatter & Minifier",
        subtitle = "Beautify or collapse SQL queries locally without altering string literals",
        primaryCategory = ToolCategory.DEVELOPER,
        categories = persistentSetOf(ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        outputType = WrapKitFileType.TEXT,
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        acceptsFiles = true,
        relatedToolIds = persistentListOf("json-formatter", "xml-formatter", "regex-tester"),
        keywords = persistentListOf("sql", "query", "select", "join", "format", "minify"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "mode",
                label = "Mode",
                defaultKey = "pretty",
                choices = listOf(ChoiceItem("pretty", "Pretty Clauses"), ChoiceItem("minify", "Single Line")),
            ),
            ToolOptionSpec.Toggle("uppercase", "Uppercase SQL keywords", defaultValue = true),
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
        val opts = extractOptions(input)
        val minify = (opts["mode"] ?: "pretty") == "minify"
        val uppercase = opts["uppercase"]?.toBooleanStrictOrNull() ?: true

        val clauseKeywords = setOf(
            "SELECT", "FROM", "WHERE", "GROUP", "HAVING", "ORDER", "LIMIT",
            "OFFSET", "UNION", "VALUES", "SET", "INTO", "INSERT", "UPDATE", "DELETE",
            "LEFT", "RIGHT", "INNER", "OUTER", "CROSS", "FULL", "JOIN", "WITH",
        )
        val allKeywords = clauseKeywords + setOf(
            "AND", "OR", "ON", "AS", "BY", "ASC", "DESC", "IN", "IS", "NULL", "NOT",
            "DISTINCT", "CASE", "WHEN", "THEN", "ELSE", "END", "BETWEEN", "LIKE", "ALL",
        )

        val tokens = tokenizeSql(raw)
        val out = StringBuilder()
        var idx = 0
        while (idx < tokens.size) {
            context.checkCancelled()
            idx += appendFormattedSqlToken(
                tokens = tokens,
                idx = idx,
                minify = minify,
                uppercase = uppercase,
                clauseKeywords = clauseKeywords,
                allKeywords = allKeywords,
                out = out,
            )
        }

        val result = out.toString().trim()
        return successText(
            text = result,
            format = "SQL",
            metrics = listOf(MetricItem("Tokens", "${tokens.size}")),
        )
    }

    @Suppress("LongParameterList")
    private fun appendFormattedSqlToken(
        tokens: List<String>,
        idx: Int,
        minify: Boolean,
        uppercase: Boolean,
        clauseKeywords: Set<String>,
        allKeywords: Set<String>,
        out: StringBuilder,
    ): Int {
        fun trimTrailingSpaceAndBreak(prefix: String = "\n") {
            while (out.endsWith(" ")) out.deleteCharAt(out.length - 1)
            if (out.isNotEmpty()) out.append(prefix)
        }
        val tok = tokens[idx]
        val upper = tok.uppercase(Locale.US)
        val isQuoted = tok.startsWith("'") || tok.startsWith("\"") || tok.startsWith("`")
        val formattedTok = if (!isQuoted && uppercase && upper in allKeywords) upper else tok
        val nextUpper = tokens.getOrNull(idx + 1)?.uppercase(Locale.US)

        return when {
            !minify && !isQuoted && upper in setOf("LEFT", "RIGHT", "INNER", "OUTER", "CROSS", "FULL") && nextUpper == "JOIN" -> {
                trimTrailingSpaceAndBreak()
                out.append(formattedTok).append(' ')
                out.append(if (uppercase) "JOIN" else tokens[idx + 1]).append(' ')
                2
            }
            !minify && !isQuoted && upper in setOf("GROUP", "ORDER") && nextUpper == "BY" -> {
                trimTrailingSpaceAndBreak()
                out.append(formattedTok).append(' ')
                out.append(if (uppercase) "BY" else tokens[idx + 1]).append(' ')
                2
            }
            !minify && !isQuoted && upper in clauseKeywords -> {
                trimTrailingSpaceAndBreak()
                out.append(formattedTok).append(' ')
                1
            }
            !minify && !isQuoted && (upper == "AND" || upper == "OR") -> {
                trimTrailingSpaceAndBreak("\n  ")
                out.append(formattedTok).append(' ')
                1
            }
            !minify && !isQuoted && tok == "," -> {
                while (out.endsWith(" ")) out.deleteCharAt(out.length - 1)
                out.append(",\n  ")
                1
            }
            else -> {
                appendPlainSqlToken(tok, formattedTok, out)
                1
            }
        }
    }

    private fun appendPlainSqlToken(
        tok: String,
        formattedTok: String,
        out: StringBuilder,
    ) {
        if (tok == "(" || tok == ")") {
            if (tok == ")" && out.endsWith(" ")) out.deleteCharAt(out.length - 1)
            out.append(tok)
            if (tok == ")") out.append(' ')
        } else if (tok == "," || tok == ";") {
            if (out.endsWith(" ")) out.deleteCharAt(out.length - 1)
            out.append(tok).append(' ')
        } else {
            out.append(formattedTok).append(' ')
        }
    }

    private fun tokenizeSql(sql: String): List<String> {
        val tokens = mutableListOf<String>()
        val cur = StringBuilder()
        var i = 0
        var quote: Char? = null
        while (i < sql.length) {
            val c = sql[i]
            if (quote != null) {
                cur.append(c)
                if (c == quote) {
                    if (i + 1 < sql.length && sql[i + 1] == quote) {
                        cur.append(sql[i + 1])
                        i++
                    } else {
                        tokens += cur.toString()
                        cur.clear()
                        quote = null
                    }
                }
            } else when {
                c == '\'' || c == '"' || c == '`' -> {
                    if (cur.isNotEmpty()) {
                        tokens += cur.toString()
                        cur.clear()
                    }
                    quote = c
                    cur.append(c)
                }
                c.isWhitespace() -> {
                    if (cur.isNotEmpty()) {
                        tokens += cur.toString()
                        cur.clear()
                    }
                }
                c in charArrayOf('(', ')', ',', ';') -> {
                    if (cur.isNotEmpty()) {
                        tokens += cur.toString()
                        cur.clear()
                    }
                    tokens += c.toString()
                }
                else -> cur.append(c)
            }
            i++
        }
        if (cur.isNotEmpty()) tokens += cur.toString()
        return tokens
    }
}

/**
 * Bidirectional offline YAML <-> JSON converter for config files and structured documents.
 */
class YamlJsonEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "yaml-json-converter",
        title = "YAML <-> JSON Converter",
        subtitle = "Convert indentation-based YAML to JSON or JSON back to clean YAML",
        primaryCategory = ToolCategory.DEVELOPER,
        categories = persistentSetOf(ToolCategory.DEVELOPER, ToolCategory.DATA),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.YAML, WrapKitFileType.JSON, WrapKitFileType.TEXT),
        outputType = WrapKitFileType.TEXT,
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        acceptsFiles = true,
        relatedToolIds = persistentListOf("json-formatter", "xml-formatter", "csv-to-json"),
        keywords = persistentListOf("yaml", "yml", "json", "convert", "config"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "direction",
                label = "Direction",
                defaultKey = "auto",
                choices = listOf(
                    ChoiceItem("auto", "Auto-detect"),
                    ChoiceItem("yaml_to_json", "YAML -> JSON"),
                    ChoiceItem("json_to_yaml", "JSON -> YAML"),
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
        val direction = extractOptions(input)["direction"] ?: "auto"
        val isJson = when (direction) {
            "json_to_yaml" -> true
            "yaml_to_json" -> false
            else -> raw.startsWith("{") || raw.startsWith("[")
        }

        return try {
            if (isJson) {
                val elem = Json.parseToJsonElement(raw)
                val yaml = renderYaml(elem, indent = 0)
                successText(yaml, format = "YAML", metrics = listOf(MetricItem("Direction", "JSON -> YAML")))
            } else {
                val elem = parseSimpleYaml(raw)
                val json = PureJsonFormats.PRETTY_2.encodeToString(JsonElement.serializer(), elem)
                successText(json, format = "JSON", metrics = listOf(MetricItem("Direction", "YAML -> JSON")))
            }
        } catch (e: Exception) {
            ToolResult.Failure("Conversion failed: ${e.message}", "YAML_JSON_ERROR")
        }
    }

    private fun renderYaml(elem: JsonElement, indent: Int): String {
        val pad = "  ".repeat(indent)
        return when (elem) {
            is JsonNull -> "null"
            is JsonPrimitive -> if (elem.isString) quoteYamlString(elem.content) else elem.content
            is JsonObject -> {
                if (elem.isEmpty()) return "{}"
                elem.entries.joinToString("\n") { (k, v) ->
                    when (v) {
                        is JsonObject -> if (v.isEmpty()) "$pad$k: {}" else "$pad$k:\n${renderYaml(v, indent + 1)}"
                        is JsonArray -> if (v.isEmpty()) "$pad$k: []" else "$pad$k:\n${renderYaml(v, indent + 1)}"
                        else -> "$pad$k: ${renderYaml(v, 0)}"
                    }
                }
            }
            is JsonArray -> {
                if (elem.isEmpty()) return "[]"
                elem.joinToString("\n") { item ->
                    when (item) {
                        is JsonObject -> {
                            val nested = renderYaml(item, indent + 1).lines()
                            val first = nested.firstOrNull()?.trimStart().orEmpty()
                            val rest = nested.drop(1).joinToString("\n")
                            if (rest.isEmpty()) "$pad- $first" else "$pad- $first\n$rest"
                        }
                        is JsonArray -> "$pad-\n${renderYaml(item, indent + 1)}"
                        else -> "$pad- ${renderYaml(item, 0)}"
                    }
                }
            }
        }
    }

    private fun quoteYamlString(s: String): String {
        val needsQuote = s.isEmpty() || s.contains(':') || s.contains('#') ||
            s == "true" || s == "false" || s == "null" || s.toBigDecimalOrNull() != null
        return if (needsQuote) "\"${s.replace("\"", "\\\"")}\"" else s
    }

    private fun parseSimpleYaml(text: String): JsonElement {
        val lines = text.lines()
            .mapNotNull { line ->
                val trimmed = line.trim()
                if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed == "---" || trimmed == "...") null else line
            }
        if (lines.isEmpty()) return JsonObject(emptyMap())
        val (elem, _) = parseBlock(lines, 0, indentOf(lines.first()))
        return elem
    }

    private fun indentOf(line: String): Int = line.indexOfFirst { it != ' ' }.coerceAtLeast(0)

    private fun parseBlock(lines: List<String>, startIdx: Int, expectedIndent: Int): Pair<JsonElement, Int> {
        val firstTrim = lines[startIdx].trim()
        return if (firstTrim.startsWith("- ") || firstTrim == "-") {
            parseList(lines, startIdx, expectedIndent)
        } else {
            parseMap(lines, startIdx, expectedIndent)
        }
    }

    private fun parseMap(lines: List<String>, startIdx: Int, baseIndent: Int): Pair<JsonElement, Int> {
        val map = linkedMapOf<String, JsonElement>()
        var i = startIdx
        while (i < lines.size) {
            val ind = indentOf(lines[i])
            if (ind < baseIndent) break
            if (ind > baseIndent) break
            val trim = lines[i].trim()
            if (trim.startsWith("- ")) break
            val colon = trim.indexOf(':')
            require(colon > 0) { "Expected 'key: value' near '$trim'" }
            val key = trim.substring(0, colon).trim().removeSurrounding("\"").removeSurrounding("'")
            val rest = trim.substring(colon + 1).trim()
            if (rest.isNotEmpty()) {
                map[key] = parseScalar(rest)
                i++
            } else {
                val next = lines.getOrNull(i + 1)
                if (next == null || indentOf(next) <= baseIndent) {
                    map[key] = JsonNull
                    i++
                } else {
                    val (child, nextIdx) = parseBlock(lines, i + 1, indentOf(next))
                    map[key] = child
                    i = nextIdx
                }
            }
        }
        return JsonObject(map) to i
    }

    private fun parseList(lines: List<String>, startIdx: Int, baseIndent: Int): Pair<JsonElement, Int> {
        val list = mutableListOf<JsonElement>()
        var i = startIdx
        while (i < lines.size) {
            val ind = indentOf(lines[i])
            if (ind < baseIndent) break
            val trim = lines[i].trim()
            if (!trim.startsWith("-")) break
            val afterDash = trim.removePrefix("-").trim()
            if (afterDash.isEmpty()) {
                val next = lines.getOrNull(i + 1)
                if (next != null && indentOf(next) > baseIndent) {
                    val (child, nextIdx) = parseBlock(lines, i + 1, indentOf(next))
                    list += child
                    i = nextIdx
                } else {
                    list += JsonNull
                    i++
                }
            } else if (afterDash.contains(':')) {
                // Inline map item in sequence
                val syntheticIndent = ind + 2
                val syntheticLines = lines.toMutableList()
                syntheticLines[i] = " ".repeat(syntheticIndent) + afterDash
                val (child, nextIdx) = parseMap(syntheticLines, i, syntheticIndent)
                list += child
                i = nextIdx
            } else {
                list += parseScalar(afterDash)
                i++
            }
        }
        return JsonArray(list) to i
    }

    private fun parseScalar(raw: String): JsonElement {
        val v = raw.trim()
        if ((v.startsWith("\"") && v.endsWith("\"")) || (v.startsWith("'") && v.endsWith("'"))) {
            return JsonPrimitive(v.substring(1, v.length - 1))
        }
        if (v == "null" || v == "~") return JsonNull
        if (v == "true" || v == "false") return JsonPrimitive(v.toBoolean())
        v.toLongOrNull()?.let { return JsonPrimitive(it) }
        v.toDoubleOrNull()?.let { return JsonPrimitive(it) }
        return JsonPrimitive(v)
    }
}
