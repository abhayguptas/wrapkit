package dev.wrapkit.engines.pure.design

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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** Generates modular typography scales with CSS custom properties and Compose tokens. */
class TypeScaleGeneratorEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "type-scale-generator",
        title = "Type Scale & Font Tokens",
        subtitle = "Generate modular sp/px/rem heading-to-caption scales for CSS and Compose",
        primaryCategory = ToolCategory.DESIGN,
        categories = persistentSetOf(ToolCategory.DESIGN, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.CALCULATOR_DOCUMENT,
        subGroup = "Design Tokens",
        relatedToolIds = persistentListOf("tactile-box-shadow-tokens", "color-shades-palette"),
        keywords = persistentListOf("typography", "scale", "font", "rem", "sp", "compose", "css"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "ratio",
                label = "Scale Ratio",
                defaultKey = "1.25",
                choices = listOf(
                    ChoiceItem("1.125", "Major Second (1.125)"),
                    ChoiceItem("1.200", "Minor Third (1.200)"),
                    ChoiceItem("1.25", "Major Third (1.250)"),
                    ChoiceItem("1.333", "Perfect Fourth (1.333)"),
                    ChoiceItem("1.618", "Golden Ratio (1.618)"),
                ),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy, allowEmpty = true)

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.TextResult> {
        val base = extractTextPayload(input, context).trim().ifEmpty { "16" }.toDoubleOrNull()?.coerceIn(8.0, 48.0) ?: 16.0
        val ratio = extractOptions(input)["ratio"]?.toDoubleOrNull() ?: 1.25
        val steps = listOf("display" to 4, "h1" to 3, "h2" to 2, "h3" to 1, "body" to 0, "small" to -1, "caption" to -2)
        val out = buildString {
            appendLine("=== MODULAR TYPE SCALE (Base ${base.toInt()}px, Ratio $ratio) ===")
            steps.forEach { (name, exp) ->
                val px = base * ratio.pow(exp.toDouble())
                val rem = px / 16.0
                val lh = (px * 1.35).roundToInt()
                appendLine(String.format(Locale.US, "%-8s %6.2fpx  (%.3frem)  line-height: %dpx", name, px, rem, lh))
            }
            appendLine()
            appendLine("/* CSS Variables */")
            appendLine(":root {")
            steps.forEach { (name, exp) ->
                val px = base * ratio.pow(exp.toDouble())
                appendLine(String.format(Locale.US, "  --text-%s: %.3frem;", name, px / 16.0))
            }
            appendLine("}")
            appendLine()
            appendLine("// Jetpack Compose Typography")
            steps.forEach { (name, exp) ->
                val px = (base * ratio.pow(exp.toDouble())).roundToInt()
                appendLine("val ${name}Size = $px.sp")
            }
        }.trim()
        return successText(out, format = "TOKENS", metrics = listOf(MetricItem("Base", "${base.toInt()}px"), MetricItem("Ratio", "$ratio")))
    }
}

/** Expands any #HEX / RGB seed color into a full 50..950 UI palette ramp with WCAG contrast. */
class ColorShadesPaletteEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "color-shades-palette",
        title = "50–950 Color Shade Generator",
        subtitle = "Expand any #HEX or RGB color into 11 Tailwind/Material shades with WCAG ratios",
        primaryCategory = ToolCategory.DESIGN,
        categories = persistentSetOf(ToolCategory.DESIGN, ToolCategory.IMAGES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.VISUAL_CANVAS,
        subGroup = "Color Systems",
        relatedToolIds = persistentListOf("color-contrast-checker", "css-gradient-generator"),
        keywords = persistentListOf("palette", "shades", "tints", "tailwind", "hex", "wcag"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy, allowEmpty = true)

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context).trim().ifEmpty { "#4D6FFF" }
        val seed = RgbColor.parse(raw) ?: return ToolResult.Failure("Enter a valid #HEX or rgb(r,g,b) seed color.", "COLOR_PARSE_ERROR")
        val white = RgbColor(255, 255, 255)
        val darkInk = RgbColor(20, 22, 26)
        val stops = listOf(
            "50" to 0.92, "100" to 0.84, "200" to 0.68, "300" to 0.50, "400" to 0.25,
            "500" to 0.0,
            "600" to -0.18, "700" to -0.35, "800" to -0.52, "900" to -0.68, "950" to -0.80,
        )
        fun mix(c: RgbColor, target: RgbColor, t: Double): RgbColor = RgbColor(
            r = (c.r + (target.r - c.r) * t).roundToInt().coerceIn(0, 255),
            g = (c.g + (target.g - c.g) * t).roundToInt().coerceIn(0, 255),
            b = (c.b + (target.b - c.b) * t).roundToInt().coerceIn(0, 255),
        )
        fun wcag(a: RgbColor, b: RgbColor): Double {
            val l1 = a.relativeLuminance()
            val l2 = b.relativeLuminance()
            return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
        }
        val out = buildString {
            appendLine("=== 50–950 SHADE RAMP FOR ${seed.toHex()} ===")
            stops.forEach { (step, amt) ->
                val c = if (amt >= 0.0) mix(seed, white, amt) else mix(seed, darkInk, -amt)
                val onWhite = wcag(c, white)
                val onDark = wcag(c, darkInk)
                val bestInk = if (onWhite >= onDark) "white (${String.format(Locale.US, "%.1f:1", onWhite)})"
                else "#14161A (${String.format(Locale.US, "%.1f:1", onDark)})"
                appendLine(String.format(Locale.US, "%-4s  %s   %-24s  Best ink: %s", step, c.toHex(), c.toOklchString(), bestInk))
            }
        }.trim()
        return successText(out, format = "PALETTE", metrics = listOf(MetricItem("Seed", seed.toHex()), MetricItem("Stops", "11")))
    }
}

/** Generates tactile hard/soft CSS box-shadows and Jetpack Compose Modifier border/shadow code. */
class TactileBoxShadowTokensEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "tactile-box-shadow-tokens",
        title = "Shadow & Border Code Gen",
        subtitle = "Build CSS box-shadow and Jetpack Compose border/elevation code snippets",
        primaryCategory = ToolCategory.DESIGN,
        categories = persistentSetOf(ToolCategory.DESIGN, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.CALCULATOR_DOCUMENT,
        subGroup = "Design Tokens",
        keywords = persistentListOf("shadow", "box-shadow", "elevation", "tactile", "compose", "css"),
        options = persistentListOf(
            ToolOptionSpec.IntSlider("offset_x", "Offset X (px)", -24, 24, defaultValue = 4),
            ToolOptionSpec.IntSlider("offset_y", "Offset Y (px)", -24, 24, defaultValue = 4),
            ToolOptionSpec.IntSlider("blur", "Blur Radius (px)", 0, 48, defaultValue = 0),
            ToolOptionSpec.IntSlider("opacity", "Opacity (%)", 5, 100, defaultValue = 100),
            ToolOptionSpec.IntSlider("radius", "Corner Radius (dp/px)", 0, 32, defaultValue = 12),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy, allowEmpty = true)

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context).trim().ifEmpty { "#14161A" }
        val color = RgbColor.parse(raw) ?: RgbColor(20, 22, 26)
        val opts = extractOptions(input)
        val ox = opts["offset_x"]?.toIntOrNull() ?: 4
        val oy = opts["offset_y"]?.toIntOrNull() ?: 4
        val blur = opts["blur"]?.toIntOrNull() ?: 0
        val alpha = (opts["opacity"]?.toIntOrNull() ?: 100) / 100.0
        val rad = opts["radius"]?.toIntOrNull() ?: 12
        val css = String.format(
            Locale.US,
            "box-shadow: %dpx %dpx %dpx rgba(%d, %d, %d, %.2f);\nborder-radius: %dpx;\nborder: 1.5px solid %s;",
            ox, oy, blur, color.r, color.g, color.b, alpha, rad, color.toHex(),
        )
        val compose = """
Surface(
    shape = RoundedCornerShape($rad.dp),
    shadowElevation = ${(blur / 2).coerceAtLeast(2)}.dp,
    border = BorderStroke(1.5.dp, Color(0xFF${color.toHex().removePrefix("#")})),
) { /* content */ }
        """.trimIndent()
        return successText("/* CSS */\n$css\n\n// Jetpack Compose\n$compose", format = "CSS / COMPOSE")
    }
}

/** Evaluates CSS cubic-bezier curves and Jetpack Compose Spring stiffness/damping specs. */
class BezierSpringEasingEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "bezier-spring-easing",
        title = "Cubic-Bezier & Spring Easing",
        subtitle = "Evaluate CSS cubic-bezier(x1,y1,x2,y2) control points and Compose Spring curves",
        primaryCategory = ToolCategory.DESIGN,
        categories = persistentSetOf(ToolCategory.DESIGN, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.CALCULATOR_DOCUMENT,
        subGroup = "Design Tokens",
        keywords = persistentListOf("bezier", "easing", "animation", "spring", "cubic", "motion"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "preset",
                label = "Animation Preset",
                defaultKey = "custom",
                choices = listOf(
                    ChoiceItem("custom", "Use Input (x1, y1, x2, y2)"),
                    ChoiceItem("standard", "M3 Standard (0.2, 0.0, 0.0, 1.0)"),
                    ChoiceItem("emphasized", "M3 Emphasized Decel (0.05, 0.7, 0.1, 1.0)"),
                    ChoiceItem("bounce", "Tactile Overshoot (0.34, 1.56, 0.64, 1.0)"),
                ),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy, allowEmpty = true)

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context).trim()
        val preset = extractOptions(input)["preset"] ?: "custom"
        val coords = when (preset) {
            "standard" -> listOf(0.2, 0.0, 0.0, 1.0)
            "emphasized" -> listOf(0.05, 0.7, 0.1, 1.0)
            "bounce" -> listOf(0.34, 1.56, 0.64, 1.0)
            else -> {
                val nums = Regex("-?\\d+(?:\\.\\d+)?").findAll(raw).map { it.value.toDouble() }.toList()
                if (nums.size >= 4) nums.take(4) else listOf(0.22, 1.0, 0.36, 1.0)
            }
        }
        val y1 = coords[1]
        val x1 = coords[0].coerceIn(0.0, 1.0)
        val x2 = coords[2].coerceIn(0.0, 1.0)
        val y2 = coords[3]
        fun evalY(t: Double): Double {
            val mt = 1.0 - t
            return 3 * mt * mt * t * y1 + 3 * mt * t * t * y2 + t * t * t
        }
        val samples = (0..10).joinToString("\n") { step ->
            val t = step / 10.0
            val p = evalY(t)
            val cols = (p * 20).roundToInt().coerceIn(0, 28)
            String.format(Locale.US, "t=%.1f -> %5.3f | %s*", t, p, " ".repeat(cols))
        }
        val out = buildString {
            appendLine(String.format(Locale.US, "CSS:     transition-timing-function: cubic-bezier(%.2f, %.2f, %.2f, %.2f);", x1, y1, x2, y2))
            appendLine(String.format(Locale.US, "Compose: CubicBezierEasing(%.2ff, %.2ff, %.2ff, %.2ff)", x1, y1, x2, y2))
            appendLine()
            appendLine("Sampled Curve Profile:")
            append(samples)
        }
        return successText(out, format = "EASING")
    }
}

/** Audits SVG path d="..." commands, calculates approximate bounding coordinates, and sanitizes SVG. */
class SvgPathInspectorEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "svg-path-optimizer",
        title = "SVG Path & Vector Audit",
        subtitle = "Sanitize SVG XML, inspect path d= command metrics, and compute coordinate bounds",
        primaryCategory = ToolCategory.DESIGN,
        categories = persistentSetOf(ToolCategory.DESIGN, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.SVG, WrapKitFileType.TEXT),
        outputType = WrapKitFileType.SVG,
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Vector & SVG",
        relatedToolIds = persistentListOf("svg-sanitizer", "svg-to-png"),
        keywords = persistentListOf("svg", "path", "vector", "commands", "bounds"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context).trim()
        val pathMatches = Regex("""d\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE).findAll(raw).map { it.groupValues[1] }.toList()
        val paths = if (pathMatches.isNotEmpty()) pathMatches else listOf(raw)
        val cmdCount = paths.sumOf { p -> Regex("[MmLlHhVvCcSsQqTtAaZz]").findAll(p).count() }
        val nums = paths.flatMap { p -> Regex("-?\\d+(?:\\.\\d+)?").findAll(p).mapNotNull { it.value.toDoubleOrNull() } }
        val minVal = nums.minOrNull() ?: 0.0
        val maxVal = nums.maxOrNull() ?: 0.0
        val body = if (raw.contains("<svg", ignoreCase = true)) {
            when (val res = SvgSanitizerEngine().execute(input, context)) {
                is ToolResult.Success -> res.output.primaryText
                is ToolResult.Failure -> return res
            }
        } else {
            raw
        }
        val spanInfo = "${String.format(Locale.US, "%.2f", minVal)} .. ${String.format(Locale.US, "%.2f", maxVal)}"
        val header = buildString {
            appendLine("// Path Count: ${paths.size}, Commands: $cmdCount, Value Span: [$spanInfo]")
            append(body)
        }
        return successText(
            text = header,
            format = "SVG",
            metrics = listOf(MetricItem("Paths", "${paths.size}"), MetricItem("Commands", "$cmdCount")),
        )
    }
}
