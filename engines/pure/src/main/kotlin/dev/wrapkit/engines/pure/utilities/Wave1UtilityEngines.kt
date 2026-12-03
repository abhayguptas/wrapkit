package dev.wrapkit.engines.pure.utilities

import dev.wrapkit.core.i18n.LocaleNumberNormalizer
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
import dev.wrapkit.engines.pure.successText
import dev.wrapkit.engines.pure.validateTextInput
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import java.security.SecureRandom
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.IsoFields
import java.util.Locale
import kotlin.math.sqrt

/** Computes calendar days, Mon–Fri business workdays, ISO week numbers, and exact Y/M/D difference. */
class DateDiffWorkdaysEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "date-diff-workdays",
        title = "Date & Business Days Calc",
        subtitle = "Count exact calendar days, Mon–Fri business days, and ISO week metrics between dates",
        primaryCategory = ToolCategory.UTILITIES,
        categories = persistentSetOf(ToolCategory.UTILITIES, ToolCategory.BUSINESS),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.CALCULATOR_DOCUMENT,
        subGroup = "Date & Time",
        relatedToolIds = persistentListOf("age-milestone-calc", "timezone-meeting-planner"),
        keywords = persistentListOf("date", "days", "workdays", "business", "duration", "calendar"),
        options = persistentListOf(
            ToolOptionSpec.TextField("start_date", "Start Date (YYYY-MM-DD)", defaultValue = "", placeholder = "Today if empty"),
            ToolOptionSpec.TextField("end_date", "End Date (YYYY-MM-DD)", defaultValue = "", placeholder = "2026-12-31"),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy, allowEmpty = true)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val raw = extractTextPayload(input, context).trim()
        val opts = extractOptions(input)
        val tokens = raw.split('\n', ',', ' ')
            .map { it.trim() }
            .filter { LocaleNumberNormalizer.parseFlexibleDate(it) != null }
        val startStr = opts["start_date"]?.trim()?.takeIf { it.isNotEmpty() } ?: tokens.getOrNull(0)
        val endStr = opts["end_date"]?.trim()?.takeIf { it.isNotEmpty() } ?: tokens.getOrNull(1)
        val d1 = if (startStr != null) LocaleNumberNormalizer.parseFlexibleDate(startStr) ?: return badDate(startStr) else LocalDate.now()
        val d2 = if (endStr != null) LocaleNumberNormalizer.parseFlexibleDate(endStr) ?: return badDate(endStr) else LocalDate.of(d1.year, 12, 31)

        val lo = if (d1 <= d2) d1 else d2
        val hi = if (d1 <= d2) d2 else d1
        val totalDays = ChronoUnit.DAYS.between(lo, hi)
        val period = Period.between(lo, hi)
        var workdays = 0L
        var weekends = 0L
        var cur = lo
        while (cur.isBefore(hi)) {
            context.checkCancelled()
            if (cur.dayOfWeek == DayOfWeek.SATURDAY || cur.dayOfWeek == DayOfWeek.SUNDAY) weekends++ else workdays++
            cur = cur.plusDays(1)
        }
        val entries = listOf(
            "Range" to "$lo → $hi",
            "Total Calendar Days" to "$totalDays days (${totalDays / 7} wks ${totalDays % 7} d)",
            "Business Days (Mon–Fri)" to "$workdays days",
            "Weekend Days (Sat–Sun)" to "$weekends days",
            "Y / M / D Breakdown" to "${period.years}y ${period.months}m ${period.days}d",
            "End ISO Week" to "W${hi.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)} (${hi.dayOfWeek})",
        )
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "DATE & WORKDAYS REPORT",
                sections = listOf(InspectorSection("CALENDAR METRICS", entries)),
                rawSummaryText = entries.joinToString("\n") { "${it.first}: ${it.second}" },
            ),
        )
    }

    private fun badDate(v: String) = ToolResult.Failure("Invalid date '$v' (expected YYYY-MM-DD).", "DATE_PARSE_ERROR")
}

/** Converts timestamps simultaneously across major global IANA timezones strictly offline. */
class TimezonePlannerEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "timezone-meeting-planner",
        title = "World Clock & Timezone Matrix",
        subtitle = "Convert any time across global IANA zones offline without network APIs",
        primaryCategory = ToolCategory.UTILITIES,
        categories = persistentSetOf(ToolCategory.UTILITIES, ToolCategory.BUSINESS),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.CALCULATOR_DOCUMENT,
        subGroup = "Date & Time",
        relatedToolIds = persistentListOf("timestamp-converter", "date-diff-workdays"),
        keywords = persistentListOf("timezone", "utc", "est", "pst", "ist", "jst", "clock", "meeting"),
        options = persistentListOf(
            ToolOptionSpec.TextField("source_zone", "Source Zone ID", defaultValue = "local", placeholder = "local or UTC"),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy, allowEmpty = true)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val raw = extractTextPayload(input, context).trim()
        val srcZoneStr = extractOptions(input)["source_zone"]?.trim().orEmpty()
        val srcZone = if (srcZoneStr.isEmpty() || srcZoneStr.equals("local", true)) {
            ZoneId.systemDefault()
        } else {
            runCatching { ZoneId.of(srcZoneStr) }.getOrElse {
                return ToolResult.Failure("Unknown ZoneId: $srcZoneStr", "TZ_UNKNOWN")
            }
        }
        val instant = when {
            raw.isEmpty() -> Instant.now()
            raw.toLongOrNull() != null -> Instant.ofEpochSecond(raw.toLong())
            else -> runCatching { ZonedDateTime.parse(raw).toInstant() }.getOrElse {
                runCatching { LocalDateTime.parse(raw.replace(' ', 'T')).atZone(srcZone).toInstant() }
                    .getOrElse { return ToolResult.Failure("Enter YYYY-MM-DD HH:mm, ISO-8601, or leave empty for now.", "TZ_TIME_ERROR") }
            }
        }
        val fmt = DateTimeFormatter.ofPattern("EEE dd MMM · HH:mm (z)")
        val zones = listOf(
            "Your Device (${ZoneId.systemDefault().id})" to ZoneId.systemDefault(),
            "UTC" to ZoneId.of("UTC"),
            "San Francisco (PST/PDT)" to ZoneId.of("America/Los_Angeles"),
            "New York (EST/EDT)" to ZoneId.of("America/New_York"),
            "London (GMT/BST)" to ZoneId.of("Europe/London"),
            "Berlin / Paris (CET)" to ZoneId.of("Europe/Berlin"),
            "India (IST)" to ZoneId.of("Asia/Kolkata"),
            "Singapore (SGT)" to ZoneId.of("Asia/Singapore"),
            "Tokyo (JST)" to ZoneId.of("Asia/Tokyo"),
            "Sydney (AEST/AEDT)" to ZoneId.of("Australia/Sydney"),
        )
        val entries = zones.map { (label, z) -> label to fmt.format(instant.atZone(z)) }
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "OFFLINE WORLD TIMEZONES",
                sections = listOf(InspectorSection("GLOBAL SCHEDULE", entries)),
                rawSummaryText = entries.joinToString("\n") { "${it.first}: ${it.second}" },
            ),
        )
    }
}

/** Computes aspect ratio, screen PPI density, and Android dp/px conversions across DPI buckets. */
class DpiAspectRatioEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "dpi-aspect-ratio-calc",
        title = "Aspect Ratio & Android DP/PPI",
        subtitle = "Reduce W×H aspect ratios, compute diagonal PPI, and map px <-> Android dp buckets",
        primaryCategory = ToolCategory.UTILITIES,
        categories = persistentSetOf(ToolCategory.UTILITIES, ToolCategory.DESIGN, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.CALCULATOR_DOCUMENT,
        subGroup = "Measurement",
        relatedToolIds = persistentListOf("unit-converter", "type-scale-generator"),
        keywords = persistentListOf("aspect", "ratio", "dpi", "ppi", "dp", "px", "resolution"),
        options = persistentListOf(
            ToolOptionSpec.TextField("diagonal_in", "Physical Diagonal (Inches, optional)", defaultValue = "6.3"),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy, allowEmpty = true)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val raw = extractTextPayload(input, context).trim().ifEmpty { "1080x2400" }
        val nums = Regex("\\d+").findAll(raw).mapNotNull { it.value.toIntOrNull() }.filter { it > 0 }.toList()
        if (nums.size < 2) return ToolResult.Failure("Enter width and height pixels (e.g. 1920x1080 or 1080 2400).", "DIM_PARSE_ERROR")
        val w = nums[0]
        val h = nums[1]
        val gcd = gcd(w, h)
        val diagIn = extractOptions(input)["diagonal_in"]?.toDoubleOrNull()?.takeIf { it > 0.0 }
        val ppiStr = if (diagIn != null) {
            val diagPx = sqrt((w.toDouble() * w) + (h.toDouble() * h))
            String.format(Locale.US, "%.1f PPI (at %.2f\")", diagPx / diagIn, diagIn)
        } else {
            "N/A"
        }
        val buckets = listOf(1.0, 1.5, 2.0, 3.0, 4.0)
        val dpEntries = buckets.map { d ->
            "Scale ${d}x (${(d * 160).toInt()} dpi)" to "${(w / d).toInt()} × ${(h / d).toInt()} dp"
        }
        val main = listOf(
            "Resolution" to "$w × $h px",
            "Simplified Aspect Ratio" to "${w / gcd}:${h / gcd} (${String.format(Locale.US, "%.3f", w.toDouble() / h)})",
            "Total Megapixels" to String.format(Locale.US, "%.2f MP", (w.toLong() * h) / 1_000_000.0),
            "Pixel Density" to ppiStr,
        )
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "ASPECT & DENSITY INSPECTOR",
                sections = listOf(InspectorSection("GEOMETRY", main), InspectorSection("ANDROID DP BUCKETS", dpEntries)),
                rawSummaryText = (main + dpEntries).joinToString("\n") { "${it.first}: ${it.second}" },
            ),
        )
    }

    private fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
}

/** Calculates BMI classification and Mifflin-St Jeor BMR/TDEE energy baseline offline. */
class BmiHealthMetricsEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "bmi-health-metrics",
        title = "BMI & Daily Energy Baseline",
        subtitle = "Compute standard BMI index and Mifflin-St Jeor calorie estimates (informational)",
        primaryCategory = ToolCategory.UTILITIES,
        categories = persistentSetOf(ToolCategory.UTILITIES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.CALCULATOR_DOCUMENT,
        subGroup = "Measurement",
        keywords = persistentListOf("bmi", "bmr", "tdee", "calories", "weight", "height"),
        options = persistentListOf(
            ToolOptionSpec.IntSlider("height_cm", "Height (cm)", 100, 230, defaultValue = 175, unit = "cm"),
            ToolOptionSpec.IntSlider("age", "Age (yrs)", 10, 100, defaultValue = 28),
            ToolOptionSpec.Choice(
                key = "sex",
                label = "Reference Profile",
                defaultKey = "male",
                choices = listOf(ChoiceItem("male", "Mifflin Male (+5)"), ChoiceItem("female", "Mifflin Female (-161)")),
            ),
        ),
        safetyNote = "Informational reference formulas only—not medical advice.",
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy, allowEmpty = true)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val raw = extractTextPayload(input, context).trim().ifEmpty { "70" }
        val weightKg = LocaleNumberNormalizer.parseDouble(raw, context.localeTag)?.coerceIn(20.0, 400.0)
            ?: return ToolResult.Failure("Enter body weight in kg (e.g. 70).", "BMI_WEIGHT_ERR")
        val opts = extractOptions(input)
        val heightCm = (opts["height_cm"]?.toIntOrNull() ?: 175).toDouble()
        val age = (opts["age"]?.toIntOrNull() ?: 28).toDouble()
        val hM = heightCm / 100.0
        val bmi = weightKg / (hM * hM)
        val band = when {
            bmi < 18.5 -> "Underweight (<18.5)"
            bmi < 25.0 -> "Normal (18.5–24.9)"
            bmi < 30.0 -> "Overweight (25.0–29.9)"
            else -> "Obesity Class (≥30.0)"
        }
        val sOffset = if (opts["sex"] == "female") -161.0 else 5.0
        val bmr = (10.0 * weightKg) + (6.25 * heightCm) - (5.0 * age) + sOffset
        val entries = listOf(
            "BMI Score" to String.format(Locale.US, "%.1f kg/m² (%s)", bmi, band),
            "Basal Metabolic Rate (BMR)" to "${bmr.toInt()} kcal/day",
            "Sedentary (×1.2)" to "${(bmr * 1.2).toInt()} kcal/day",
            "Moderate Exercise (×1.55)" to "${(bmr * 1.55).toInt()} kcal/day",
            "Active Athlete (×1.725)" to "${(bmr * 1.725).toInt()} kcal/day",
        )
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "BMI & ENERGY REFERENCE",
                sections = listOf(InspectorSection("METRICS (${weightKg.toInt()} kg · ${heightCm.toInt()} cm)", entries)),
                rawSummaryText = entries.joinToString("\n") { "${it.first}: ${it.second}" },
            ),
        )
    }
}

/** Calculates exact age, total days/hours lived, next birthday countdown, and 1,000-day milestones. */
class AgeMilestoneCalcEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "age-milestone-calc",
        title = "Age & Day Milestone Calc",
        subtitle = "Exact age in Y/M/D, days alive, next birthday countdown, and 1,000-day milestones",
        primaryCategory = ToolCategory.UTILITIES,
        categories = persistentSetOf(ToolCategory.UTILITIES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.CALCULATOR_DOCUMENT,
        subGroup = "Date & Time",
        keywords = persistentListOf("age", "birthday", "milestone", "days", "date"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy, allowEmpty = true)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val raw = extractTextPayload(input, context).trim().ifEmpty { "2000-01-01" }
        val dob = LocaleNumberNormalizer.parseFlexibleDate(raw)
            ?: return ToolResult.Failure("Enter birth date as YYYY-MM-DD or DD/MM/YYYY.", "DOB_PARSE_ERR")
        val today = LocalDate.now()
        if (dob.isAfter(today)) return ToolResult.Failure("Birth date must not be in the future.", "DOB_FUTURE")
        val period = Period.between(dob, today)
        val totalDays = ChronoUnit.DAYS.between(dob, today)
        var nextBday = dob.withYear(today.year)
        if (!nextBday.isAfter(today)) nextBday = nextBday.plusYears(1)
        val daysToBday = ChronoUnit.DAYS.between(today, nextBday)
        val nextThousand = ((totalDays / 1000L) + 1L) * 1000L
        val entries = listOf(
            "Exact Age" to "${period.years} years, ${period.months} months, ${period.days} days",
            "Total Days Lived" to "$totalDays days (${totalDays * 24L} hours)",
            "Born Day of Week" to "${dob.dayOfWeek}",
            "Next Birthday" to "$nextBday (in $daysToBday days)",
            "Next ${nextThousand}-Day Mark" to "${dob.plusDays(nextThousand)} (in ${nextThousand - totalDays} days)",
        )
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "AGE & MILESTONES",
                sections = listOf(InspectorSection("SUMMARY ($dob)", entries)),
                rawSummaryText = entries.joinToString("\n") { "${it.first}: ${it.second}" },
            ),
        )
    }
}

/** SecureRandom wheel/list picker, multi-dice roller (d4..d100), and coin flipper. */
class RandomDicePickerEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "random-dice-picker",
        title = "Random Picker & Dice Roller",
        subtitle = "Fair SecureRandom picks from custom line items, weighted dice (d6–d100), or coins",
        primaryCategory = ToolCategory.UTILITIES,
        categories = persistentSetOf(ToolCategory.UTILITIES, ToolCategory.SECURITY),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.CALCULATOR_DOCUMENT,
        subGroup = "Generators",
        keywords = persistentListOf("random", "dice", "coin", "wheel", "pick", "sample", "d20"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "mode",
                label = "Mode",
                defaultKey = "list",
                choices = listOf(
                    ChoiceItem("list", "Pick from Input Lines"),
                    ChoiceItem("d6", "Roll d6 Dice"),
                    ChoiceItem("d20", "Roll d20 Dice"),
                    ChoiceItem("d100", "Roll d100"),
                    ChoiceItem("coin", "Flip Coin(s)"),
                ),
            ),
            ToolOptionSpec.IntSlider("count", "Count / Draws", 1, 10, defaultValue = 1),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy, allowEmpty = true)

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context)
        val opts = extractOptions(input)
        val mode = opts["mode"] ?: "list"
        val count = (opts["count"]?.toIntOrNull() ?: 1).coerceIn(1, 50)
        val rng = SecureRandom()

        val result = when (mode) {
            "d6", "d20", "d100" -> {
                val sides = mode.removePrefix("d").toInt()
                val rolls = List(count) { rng.nextInt(sides) + 1 }
                "Rolled ${count}x $mode:\n${rolls.joinToString(", ")}\n\nTotal Sum: ${rolls.sum()}"
            }
            "coin" -> {
                val flips = List(count) { if (rng.nextBoolean()) "HEADS" else "TAILS" }
                val heads = flips.count { it == "HEADS" }
                "Flipped $count coin(s):\n${flips.joinToString(", ")}\n\nHeads: $heads · Tails: ${count - heads}"
            }
            else -> {
                val items = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
                if (items.isEmpty()) {
                    val roll = rng.nextInt(6) + 1
                    "No list entered—rolled default d6: $roll"
                } else {
                    val picks = items.toMutableList().apply { shuffle(rng) }.take(count)
                    "Picked ${picks.size} of ${items.size} option(s):\n${picks.mapIndexed { i, v -> "${i + 1}. $v" }.joinToString("\n")}"
                }
            }
        }
        return successText(result, format = "RANDOM")
    }
}

/** Bidirectional standard Roman numeral <-> decimal integer converter (1..3999). */
class RomanNumeralCodecEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "roman-numeral-codec",
        title = "Roman Numeral Converter",
        subtitle = "Convert decimal numbers (1–3999) <-> standard subtractive Roman numerals",
        primaryCategory = ToolCategory.UTILITIES,
        categories = persistentSetOf(ToolCategory.UTILITIES, ToolCategory.TEXT),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Measurement",
        keywords = persistentListOf("roman", "numeral", "mcm", "decimal", "integer"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context).trim()
        val num = LocaleNumberNormalizer.toAsciiDigits(raw).toIntOrNull()
        if (num != null) {
            if (num !in 1..3999) return ToolResult.Failure("Standard Roman numerals support 1..3999.", "ROMAN_RANGE")
            return successText(toRoman(num), format = "ROMAN", metrics = listOf(MetricItem("Decimal", "$num")))
        }
        val upper = raw.uppercase(Locale.US)
        val parsed = fromRoman(upper) ?: return ToolResult.Failure("Invalid integer or Roman numeral: $raw", "ROMAN_PARSE")
        return successText(parsed.toString(), format = "DECIMAL", metrics = listOf(MetricItem("Roman", upper)))
    }

    private fun toRoman(nIn: Int): String {
        var n = nIn
        val sb = StringBuilder()
        for ((v, sym) in TABLE) {
            while (n >= v) {
                sb.append(sym)
                n -= v
            }
        }
        return sb.toString()
    }

    private fun fromRoman(s: String): Int? {
        if (s.isEmpty() || !s.matches(Regex("^[IVXLCDM]+$"))) return null
        val map = mapOf('I' to 1, 'V' to 5, 'X' to 10, 'L' to 50, 'C' to 100, 'D' to 500, 'M' to 1000)
        var sum = 0
        for (i in s.indices) {
            val cur = map[s[i]] ?: return null
            val next = if (i + 1 < s.length) map[s[i + 1]] ?: return null else 0
            sum += if (cur < next) -cur else cur
        }
        if (sum !in 1..3999 || toRoman(sum) != s) return null
        return sum
    }

    private companion object {
        val TABLE = listOf(
            1000 to "M", 900 to "CM", 500 to "D", 400 to "CD",
            100 to "C", 90 to "XC", 50 to "L", 40 to "XL",
            10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I",
        )
    }
}
