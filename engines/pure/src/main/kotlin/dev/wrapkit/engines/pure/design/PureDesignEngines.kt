package dev.wrapkit.engines.pure.design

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
import dev.wrapkit.engines.pure.extractOptions
import dev.wrapkit.engines.pure.extractTextPayload
import dev.wrapkit.engines.pure.validateTextInput
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import java.io.StringWriter
import java.util.Locale
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal data class RgbColor(val r: Int, val g: Int, val b: Int) {
    fun toHex(): String = String.format(Locale.US, "#%02X%02X%02X", r, g, b)

    fun relativeLuminance(): Double {
        fun lin(c: Int): Double {
            val s = c / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b)
    }

    fun toHslString(): String {
        val rf = r / 255.0
        val gf = g / 255.0
        val bf = b / 255.0
        val maxC = max(rf, max(gf, bf))
        val minC = min(rf, min(gf, bf))
        val l = (maxC + minC) / 2.0
        val d = maxC - minC
        var h = 0.0
        val s = if (d == 0.0) 0.0 else d / (1.0 - abs(2.0 * l - 1.0))
        if (d != 0.0) {
            h = when (maxC) {
                rf -> ((gf - bf) / d) % 6.0
                gf -> (bf - rf) / d + 2.0
                else -> (rf - gf) / d + 4.0
            }
            h *= 60.0
            if (h < 0) h += 360.0
        }
        return String.format(Locale.US, "hsl(%d, %d%%, %d%%)", h.roundToInt(), (s * 100).roundToInt(), (l * 100).roundToInt())
    }

    fun toOklchString(): String {
        fun srgbToLinear(c: Int): Double {
            val s = c / 255.0
            return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        val lr = srgbToLinear(r)
        val lg = srgbToLinear(g)
        val lb = srgbToLinear(b)
        val l = 0.4122214708 * lr + 0.5363325363 * lg + 0.0514459929 * lb
        val m = 0.2119034982 * lr + 0.6806995451 * lg + 0.1073969566 * lb
        val s = 0.0883024619 * lr + 0.2817188376 * lg + 0.6299787005 * lb
        val lRoot = cbrt(l)
        val mRoot = cbrt(m)
        val sRoot = cbrt(s)
        val okL = 0.2104542553 * lRoot + 0.7936177850 * mRoot - 0.0040720468 * sRoot
        val okA = 1.9779984951 * lRoot - 2.4285922050 * mRoot + 0.4505937099 * sRoot
        val okB = 0.0259040371 * lRoot + 0.7827717662 * mRoot - 0.8086757660 * sRoot
        val okC = sqrt(okA * okA + okB * okB)
        var okH = Math.toDegrees(atan2(okB, okA))
        if (okH < 0) okH += 360.0
        return String.format(Locale.US, "oklch(%.3f %.4f %.1fdeg)", okL, okC, okH)
    }

    companion object {
        @Suppress("ReturnCount")
        fun parse(token: String): RgbColor? {
            val cleaned = token.trim()
            if (cleaned.startsWith("#")) {
                val hex = cleaned.removePrefix("#")
                return when (hex.length) {
                    3 -> {
                        val r = "${hex[0]}${hex[0]}".toIntOrNull(16) ?: return null
                        val g = "${hex[1]}${hex[1]}".toIntOrNull(16) ?: return null
                        val b = "${hex[2]}${hex[2]}".toIntOrNull(16) ?: return null
                        RgbColor(r, g, b)
                    }
                    6 -> {
                        val r = hex.substring(0, 2).toIntOrNull(16) ?: return null
                        val g = hex.substring(2, 4).toIntOrNull(16) ?: return null
                        val b = hex.substring(4, 6).toIntOrNull(16) ?: return null
                        RgbColor(r, g, b)
                    }
                    8 -> {
                        val r = hex.substring(2, 4).toIntOrNull(16) ?: return null
                        val g = hex.substring(4, 6).toIntOrNull(16) ?: return null
                        val b = hex.substring(6, 8).toIntOrNull(16) ?: return null
                        RgbColor(r, g, b)
                    }
                    else -> null
                }
            }
            val rgbMatch = Regex("""rgb\(\s*(\d{1,3})\s*,\s*(\d{1,3})\s*,\s*(\d{1,3})\s*\)""", RegexOption.IGNORE_CASE)
                .matchEntire(cleaned)
            if (rgbMatch != null) {
                val r = rgbMatch.groupValues[1].toIntOrNull() ?: return null
                val g = rgbMatch.groupValues[2].toIntOrNull() ?: return null
                val b = rgbMatch.groupValues[3].toIntOrNull() ?: return null
                if (r in 0..255 && g in 0..255 && b in 0..255) return RgbColor(r, g, b)
            }
            return null
        }

        fun contrastRatio(a: RgbColor, b: RgbColor): Double {
            val l1 = a.relativeLuminance()
            val l2 = b.relativeLuminance()
            val lighter = max(l1, l2)
            val darker = min(l1, l2)
            return (lighter + 0.05) / (darker + 0.05)
        }
    }
}

/**
 * Converts HEX/RGB to HSL & OKLCH and checks WCAG 2.1 AA/AAA contrast ratios between colors.
 */
class ColorAndContrastEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "color-contrast-checker",
        title = "Color & WCAG Contrast",
        subtitle = "Convert HEX/RGB to OKLCH & HSL and audit WCAG 2.1 AA/AAA contrast",
        primaryCategory = ToolCategory.DESIGN,
        categories = persistentSetOf(ToolCategory.DESIGN, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        outputType = WrapKitFileType.TEXT,
        archetype = WorkspaceArchetype.CALCULATOR_DOCUMENT,
        isFeatured = true,
        relatedToolIds = persistentListOf("css-gradient-generator", "svg-sanitizer"),
        keywords = persistentListOf("color", "hex", "rgb", "oklch", "hsl", "wcag", "contrast", "a11y"),
        options = persistentListOf(
            ToolOptionSpec.TextField("bg_color", "Background Color (when 1 color entered)", defaultValue = "#FFFDF9", placeholder = "#FFFDF9"),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val raw = extractTextPayload(input, context)
        context.checkCancelled()
        val opts = extractOptions(input)

        val parts = raw.split(Regex("""\s+(?:vs|on|/|\n)\s+|[\n;]""", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val fg = parts.getOrNull(0)?.let(RgbColor::parse)
            ?: return ToolResult.Failure("Enter a valid HEX (#215A44) or rgb(33,90,68) color.", "COLOR_PARSE_ERROR")
        val bgRaw = parts.getOrNull(1) ?: opts["bg_color"] ?: "#FFFDF9"
        val bg = RgbColor.parse(bgRaw)
            ?: return ToolResult.Failure("Invalid background color: $bgRaw", "BG_COLOR_PARSE_ERROR")

        val ratio = RgbColor.contrastRatio(fg, bg)
        val ratioFmt = String.format(Locale.US, "%.2f:1", ratio)

        val fgEntries = listOf(
            "HEX" to fg.toHex(),
            "RGB" to "rgb(${fg.r}, ${fg.g}, ${fg.b})",
            "HSL" to fg.toHslString(),
            "OKLCH" to fg.toOklchString(),
            "Luminance" to String.format(Locale.US, "%.4f", fg.relativeLuminance()),
        )
        val wcagEntries = listOf(
            "Pair" to "${fg.toHex()} on ${bg.toHex()}",
            "Contrast Ratio" to ratioFmt,
            "AA Normal Text (>= 4.5:1)" to if (ratio >= 4.5) "PASS" else "FAIL",
            "AA Large Text (>= 3.0:1)" to if (ratio >= 3.0) "PASS" else "FAIL",
            "AAA Normal Text (>= 7.0:1)" to if (ratio >= 7.0) "PASS" else "FAIL",
            "AAA Large Text (>= 4.5:1)" to if (ratio >= 4.5) "PASS" else "FAIL",
        )
        val summary = (fgEntries + wcagEntries).joinToString("\n") { "${it.first}: ${it.second}" }
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "COLOR & WCAG 2.1 AUDIT",
                sections = listOf(
                    InspectorSection("FOREGROUND COLOR SPACES", fgEntries),
                    InspectorSection("WCAG 2.1 CONTRAST", wcagEntries),
                ),
                rawSummaryText = summary,
            ),
        )
    }
}

/**
 * Generates CSS gradient declarations and Compose Brush snippets from hex color stops.
 */
class CssGradientEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "css-gradient-generator",
        title = "CSS & Compose Gradient",
        subtitle = "Build CSS linear/radial gradients and Jetpack Compose Brush code locally",
        primaryCategory = ToolCategory.DESIGN,
        categories = persistentSetOf(ToolCategory.DESIGN, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        outputType = WrapKitFileType.TEXT,
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        relatedToolIds = persistentListOf("color-contrast-checker", "svg-sanitizer"),
        keywords = persistentListOf("css", "gradient", "linear", "radial", "compose", "brush"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "type",
                label = "Gradient Type",
                defaultKey = "linear",
                choices = listOf(ChoiceItem("linear", "Linear"), ChoiceItem("radial", "Radial")),
            ),
            ToolOptionSpec.IntSlider("angle", "Angle", min = 0, max = 360, step = 15, defaultValue = 135, unit = "°"),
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
        val colors = raw.split(Regex("[,\\s\\n]+"))
            .filter { it.isNotBlank() }
            .mapNotNull(RgbColor::parse)
        if (colors.size < 2) {
            return ToolResult.Failure("Provide at least 2 valid HEX colors (e.g. #FFD84D, #4D6FFF).", "INSUFFICIENT_STOPS")
        }

        val type = opts["type"] ?: "linear"
        val angle = opts["angle"]?.toIntOrNull() ?: 135
        val hexList = colors.joinToString(", ") { it.toHex() }
        val css = if (type == "radial") {
            "background: radial-gradient(circle, $hexList);"
        } else {
            "background: linear-gradient(${angle}deg, $hexList);"
        }
        val composeColors = colors.joinToString(", ") { "Color(0xFF${it.toHex().removePrefix("#")})" }
        val compose = if (type == "radial") {
            "Brush.radialGradient(colors = listOf($composeColors))"
        } else {
            "Brush.linearGradient(colors = listOf($composeColors))"
        }
        return ToolResult.Success(
            ToolOutput.TextResult(
                primaryText = "/* CSS */\n$css\n\n// Jetpack Compose\nval gradient = $compose",
                formatLabel = "CSS + COMPOSE",
                metrics = listOf(MetricItem("Stops", "${colors.size}")),
            ),
        )
    }
}

/**
 * XXE-hardened offline SVG XML sanitizer stripping scripts, event handlers, javascript URIs, and foreignObject nodes.
 */
class SvgSanitizerEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "svg-sanitizer",
        title = "SVG Sanitizer & Audit",
        subtitle = "Strip scripts, event handlers, foreignObject, and unsafe URIs from SVGs",
        primaryCategory = ToolCategory.DESIGN,
        categories = persistentSetOf(ToolCategory.DESIGN, ToolCategory.SECURITY, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.SVG, WrapKitFileType.XML, WrapKitFileType.TEXT),
        outputType = WrapKitFileType.SVG,
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        isSensitive = true,
        acceptsFiles = true,
        relatedToolIds = persistentListOf("xml-formatter", "color-contrast-checker"),
        keywords = persistentListOf("svg", "sanitize", "xss", "strip", "script", "clean"),
        safetyNote = "Parses SVG XML with XXE/DOCTYPE disabled and removes active script vectors locally.",
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context)
        context.checkCancelled()

        val doc = try {
            val dbf = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                setFeature("http://xml.org/sax/features/external-general-entities", false)
                setFeature("http://xml.org/sax/features/external-parameter-entities", false)
                isXIncludeAware = false
                isExpandEntityReferences = false
            }
            dbf.newDocumentBuilder().parse(InputSource(StringReader(raw)))
        } catch (e: Exception) {
            return ToolResult.Failure("Unsafe or malformed SVG XML: ${e.message}", "SVG_PARSE_ERROR")
        }

        var strippedTags = 0
        var strippedAttrs = 0
        val blockedTags = setOf("script", "foreignobject", "iframe", "object", "embed", "applet")

        fun walkAndSanitize(node: Node) {
            context.checkCancelled()
            val children = (0 until node.childNodes.length).map { node.childNodes.item(it) }
            for (child in children) {
                if (child is Element) {
                    val local = (child.localName ?: child.tagName).lowercase(Locale.US)
                    if (local in blockedTags) {
                        node.removeChild(child)
                        strippedTags++
                        continue
                    }
                    val attrs = child.attributes
                    val removeNames = mutableListOf<String>()
                    for (i in 0 until attrs.length) {
                        val attr = attrs.item(i)
                        val name = attr.nodeName.lowercase(Locale.US)
                        val v = attr.nodeValue.orEmpty().trim().lowercase(Locale.US)
                        val isEventAttr = name.startsWith("on")
                        val isUnsafeHref = (name == "href" || name == "xlink:href" || name == "src") &&
                            (v.startsWith("javascript:") || v.startsWith("vbscript:") || v.startsWith("data:text/html") ||
                                v.startsWith("http://") || v.startsWith("https://"))
                        if (isEventAttr || isUnsafeHref || v.contains("javascript:")) {
                            removeNames += attr.nodeName
                        }
                    }
                    removeNames.forEach {
                        child.removeAttribute(it)
                        strippedAttrs++
                    }
                }
                walkAndSanitize(child)
            }
        }

        walkAndSanitize(doc)

        val tf = TransformerFactory.newInstance().apply {
            setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
        }.newTransformer().apply {
            setOutputProperty(OutputKeys.INDENT, "yes")
            setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2")
            setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no")
        }
        val out = StringWriter()
        tf.transform(DOMSource(doc), StreamResult(out))
        return ToolResult.Success(
            ToolOutput.TextResult(
                primaryText = out.toString().trim(),
                formatLabel = "SAFE SVG",
                metrics = listOf(
                    MetricItem("Blocked Tags", "$strippedTags"),
                    MetricItem("Stripped Attrs", "$strippedAttrs"),
                ),
            ),
        )
    }
}
