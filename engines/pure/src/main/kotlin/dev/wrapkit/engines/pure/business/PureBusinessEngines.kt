package dev.wrapkit.engines.pure.business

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
import dev.wrapkit.engines.pure.validateTextInput
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

internal object MoneyMath {
    private val HUNDRED = BigDecimal("100")
    private val ONE = BigDecimal.ONE
    private val formatter = DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US))

    fun parseDecimal(raw: String, localeTag: String = "en"): BigDecimal? =
        LocaleNumberNormalizer.parseBigDecimal(raw, localeTag)

    fun fmt(value: BigDecimal, currency: String = "$"): String {
        val scaled = value.setScale(2, RoundingMode.HALF_UP)
        val formatted = if (currency == "₹") {
            LocaleNumberNormalizer.formatNumber(scaled, 2, "hi")
        } else {
            synchronized(formatter) { formatter.format(scaled) }
        }
        return if (currency.isEmpty()) formatted else "$currency$formatted"
    }

    fun pct(ratePercent: BigDecimal): BigDecimal =
        ratePercent.divide(HUNDRED, MathContext.DECIMAL128)

    fun onePlusRate(ratePercent: BigDecimal): BigDecimal =
        ONE.add(pct(ratePercent), MathContext.DECIMAL128)
}

/**
 * Exact BigDecimal VAT / GST / Sales Tax and chained discount calculator.
 */
class TaxAndDiscountCalculatorEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "tax-discount-calculator",
        title = "Tax & Discount Calculator",
        subtitle = "Exact BigDecimal VAT/GST, tax-inclusive extraction, and stacked discounts",
        primaryCategory = ToolCategory.BUSINESS,
        categories = persistentSetOf(ToolCategory.BUSINESS, ToolCategory.UTILITIES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        outputType = WrapKitFileType.TEXT,
        archetype = WorkspaceArchetype.CALCULATOR_DOCUMENT,
        isFeatured = true,
        relatedToolIds = persistentListOf("margin-markup-calculator", "split-bill-calculator", "percentage-calculator"),
        keywords = persistentListOf("tax", "vat", "gst", "sales tax", "discount", "price"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "mode",
                label = "Mode",
                defaultKey = "exclusive",
                choices = listOf(
                    ChoiceItem("exclusive", "Add Tax"),
                    ChoiceItem("inclusive", "Extract Tax"),
                    ChoiceItem("discount_tax", "Discount + Tax"),
                ),
            ),
            ToolOptionSpec.TextField("tax_rate", "Tax Rate (%)", defaultValue = "18", placeholder = "e.g. 18"),
            ToolOptionSpec.TextField("discount_rate", "Discount (%)", defaultValue = "10", placeholder = "e.g. 10"),
            ToolOptionSpec.Choice(
                key = "currency",
                label = "Currency",
                defaultKey = "$",
                choices = listOf(
                    ChoiceItem("$", "$ USD"),
                    ChoiceItem("€", "€ EUR"),
                    ChoiceItem("£", "£ GBP"),
                    ChoiceItem("₹", "₹ INR"),
                    ChoiceItem("", "None"),
                ),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val textCheck = validateTextInput(input, policy)
        if (textCheck is ValidationResult.Invalid) return textCheck
        val text = (input as? ToolInput.Text)?.text.orEmpty()
        val amount = MoneyMath.parseDecimal(text)
            ?: return ValidationResult.Invalid("Enter a valid numeric amount (e.g. 199.99).")
        if (amount < BigDecimal.ZERO) return ValidationResult.Invalid("Amount cannot be negative.")
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val raw = extractTextPayload(input, context)
        context.checkCancelled()
        val opts = extractOptions(input)
        val amount = MoneyMath.parseDecimal(raw)
            ?: return ToolResult.Failure("Enter a valid numeric amount.", "INVALID_AMOUNT")
        val taxRate = MoneyMath.parseDecimal(opts["tax_rate"] ?: "18")
            ?: return ToolResult.Failure("Invalid tax rate percentage.", "INVALID_TAX_RATE")
        val discountRate = MoneyMath.parseDecimal(opts["discount_rate"] ?: "10")
            ?: return ToolResult.Failure("Invalid discount percentage.", "INVALID_DISCOUNT_RATE")
        if (taxRate < BigDecimal.ZERO || discountRate < BigDecimal.ZERO || discountRate > BigDecimal("100")) {
            return ToolResult.Failure("Rates must be non-negative (discount <= 100%).", "RANGE_ERROR")
        }

        val currency = opts["currency"] ?: "$"
        val mode = opts["mode"] ?: "exclusive"

        val entries = mutableListOf<Pair<String, String>>()
        when (mode) {
            "inclusive" -> {
                val base = amount.divide(MoneyMath.onePlusRate(taxRate), MathContext.DECIMAL128)
                    .setScale(2, RoundingMode.HALF_UP)
                val taxAmount = amount.subtract(base).setScale(2, RoundingMode.HALF_UP)
                entries += "Gross Total Entered" to MoneyMath.fmt(amount, currency)
                entries += "Tax Rate" to "${taxRate.stripTrailingZeros().toPlainString()}%"
                entries += "Net Pre-Tax Amount" to MoneyMath.fmt(base, currency)
                entries += "Extracted Tax Amount" to MoneyMath.fmt(taxAmount, currency)
            }
            "discount_tax" -> {
                val discountAmt = amount.multiply(MoneyMath.pct(discountRate), MathContext.DECIMAL128)
                    .setScale(2, RoundingMode.HALF_UP)
                val subtotal = amount.subtract(discountAmt).setScale(2, RoundingMode.HALF_UP)
                val taxAmt = subtotal.multiply(MoneyMath.pct(taxRate), MathContext.DECIMAL128)
                    .setScale(2, RoundingMode.HALF_UP)
                val finalTotal = subtotal.add(taxAmt).setScale(2, RoundingMode.HALF_UP)
                entries += "List Price" to MoneyMath.fmt(amount, currency)
                entries += "Discount (${discountRate.stripTrailingZeros().toPlainString()}%)" to "-${MoneyMath.fmt(discountAmt, currency)}"
                entries += "Discounted Subtotal" to MoneyMath.fmt(subtotal, currency)
                entries += "Tax (${taxRate.stripTrailingZeros().toPlainString()}%)" to "+${MoneyMath.fmt(taxAmt, currency)}"
                entries += "Final Total" to MoneyMath.fmt(finalTotal, currency)
            }
            else -> {
                val taxAmt = amount.multiply(MoneyMath.pct(taxRate), MathContext.DECIMAL128)
                    .setScale(2, RoundingMode.HALF_UP)
                val total = amount.add(taxAmt).setScale(2, RoundingMode.HALF_UP)
                entries += "Net Pre-Tax Price" to MoneyMath.fmt(amount, currency)
                entries += "Tax (${taxRate.stripTrailingZeros().toPlainString()}%)" to "+${MoneyMath.fmt(taxAmt, currency)}"
                entries += "Gross Total" to MoneyMath.fmt(total, currency)
            }
        }

        val summary = entries.joinToString("\n") { "${it.first}: ${it.second}" }
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "TAX & DISCOUNT BREAKDOWN",
                sections = listOf(InspectorSection("EXACT BIGDECIMAL CALCULATION", entries)),
                rawSummaryText = summary,
            ),
        )
    }
}

/**
 * Computes gross profit, gross margin %, markup %, and cost ratio from Cost and Sale Price.
 */
class MarginMarkupCalculatorEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "margin-markup-calculator",
        title = "Margin & Markup Calculator",
        subtitle = "Calculate gross profit, profit margin %, markup %, and revenue multiples",
        primaryCategory = ToolCategory.BUSINESS,
        categories = persistentSetOf(ToolCategory.BUSINESS),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        outputType = WrapKitFileType.TEXT,
        archetype = WorkspaceArchetype.CALCULATOR_DOCUMENT,
        relatedToolIds = persistentListOf("tax-discount-calculator", "compound-interest"),
        keywords = persistentListOf("margin", "markup", "profit", "cost", "pricing"),
        options = persistentListOf(
            ToolOptionSpec.TextField("sell_price", "Selling Price (or Target Margin % if blank)", defaultValue = "100", placeholder = "e.g. 100"),
            ToolOptionSpec.TextField("target_margin", "Target Margin % (optional)", defaultValue = "", placeholder = "e.g. 35"),
            ToolOptionSpec.Choice(
                key = "currency",
                label = "Currency",
                defaultKey = "$",
                choices = listOf(
                    ChoiceItem("$", "$ USD"),
                    ChoiceItem("€", "€ EUR"),
                    ChoiceItem("£", "£ GBP"),
                    ChoiceItem("₹", "₹ INR"),
                ),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val textCheck = validateTextInput(input, policy)
        if (textCheck is ValidationResult.Invalid) return textCheck
        val cost = MoneyMath.parseDecimal((input as? ToolInput.Text)?.text.orEmpty())
            ?: return ValidationResult.Invalid("Enter unit cost as a number (e.g. 60).")
        if (cost <= BigDecimal.ZERO) return ValidationResult.Invalid("Cost must be greater than zero.")
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val raw = extractTextPayload(input, context)
        context.checkCancelled()
        val opts = extractOptions(input)
        val cost = MoneyMath.parseDecimal(raw)
            ?: return ToolResult.Failure("Invalid unit cost.", "INVALID_COST")
        val currency = opts["currency"] ?: "$"
        val targetMarginRaw = opts["target_margin"].orEmpty().trim()
        val sellPrice = if (targetMarginRaw.isNotEmpty()) {
            val targetM = MoneyMath.parseDecimal(targetMarginRaw)
                ?: return ToolResult.Failure("Invalid target margin %.", "INVALID_MARGIN")
            if (targetM >= BigDecimal("100") || targetM < BigDecimal.ZERO) {
                return ToolResult.Failure("Target margin must be between 0% and 99.99%.", "INVALID_MARGIN")
            }
            val factor = BigDecimal.ONE.subtract(MoneyMath.pct(targetM), MathContext.DECIMAL128)
            cost.divide(factor, MathContext.DECIMAL128).setScale(2, RoundingMode.HALF_UP)
        } else {
            MoneyMath.parseDecimal(opts["sell_price"] ?: "100")
                ?: return ToolResult.Failure("Invalid selling price.", "INVALID_PRICE")
        }
        if (sellPrice <= BigDecimal.ZERO) {
            return ToolResult.Failure("Selling price must be greater than zero.", "INVALID_PRICE")
        }

        val profit = sellPrice.subtract(cost).setScale(2, RoundingMode.HALF_UP)
        val marginPct = profit.multiply(BigDecimal("100"), MathContext.DECIMAL128)
            .divide(sellPrice, MathContext.DECIMAL128).setScale(2, RoundingMode.HALF_UP)
        val markupPct = profit.multiply(BigDecimal("100"), MathContext.DECIMAL128)
            .divide(cost, MathContext.DECIMAL128).setScale(2, RoundingMode.HALF_UP)
        val multiple = sellPrice.divide(cost, MathContext.DECIMAL128).setScale(2, RoundingMode.HALF_UP)

        val entries = listOf(
            "Unit Cost" to MoneyMath.fmt(cost, currency),
            "Selling Price" to MoneyMath.fmt(sellPrice, currency),
            "Gross Profit / Unit" to MoneyMath.fmt(profit, currency),
            "Profit Margin (% of Revenue)" to "$marginPct%",
            "Markup (% over Cost)" to "$markupPct%",
            "Price-to-Cost Multiple" to "${multiple}x",
        )
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "MARGIN & MARKUP ANALYSIS",
                sections = listOf(InspectorSection("UNIT ECONOMICS", entries)),
                rawSummaryText = entries.joinToString("\n") { "${it.first}: ${it.second}" },
            ),
        )
    }
}

/**
 * Compound interest & recurring contribution projection with exact BigDecimal math.
 */
class CompoundInterestEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "compound-interest",
        title = "Compound Interest Calculator",
        subtitle = "Project principal + monthly contributions over years using BigDecimal math",
        primaryCategory = ToolCategory.BUSINESS,
        categories = persistentSetOf(ToolCategory.BUSINESS, ToolCategory.UTILITIES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        outputType = WrapKitFileType.TEXT,
        archetype = WorkspaceArchetype.CALCULATOR_DOCUMENT,
        relatedToolIds = persistentListOf("margin-markup-calculator", "tax-discount-calculator"),
        keywords = persistentListOf("compound", "interest", "savings", "investment", "apy"),
        options = persistentListOf(
            ToolOptionSpec.TextField("rate", "Annual Rate (%)", defaultValue = "8.0", placeholder = "e.g. 8.0"),
            ToolOptionSpec.IntSlider("years", "Years", min = 1, max = 40, defaultValue = 10, unit = " yr"),
            ToolOptionSpec.TextField("monthly_add", "Monthly Contribution", defaultValue = "200", placeholder = "0"),
            ToolOptionSpec.Choice(
                key = "currency",
                label = "Currency",
                defaultKey = "$",
                choices = listOf(ChoiceItem("$", "$"), ChoiceItem("€", "€"), ChoiceItem("£", "£"), ChoiceItem("₹", "₹")),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val textCheck = validateTextInput(input, policy)
        if (textCheck is ValidationResult.Invalid) return textCheck
        val p = MoneyMath.parseDecimal((input as? ToolInput.Text)?.text.orEmpty())
            ?: return ValidationResult.Invalid("Enter starting principal (e.g. 10000).")
        if (p < BigDecimal.ZERO) return ValidationResult.Invalid("Principal cannot be negative.")
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context)
        val opts = extractOptions(input)
        val principal = MoneyMath.parseDecimal(raw)
            ?: return ToolResult.Failure("Enter valid numeric principal.", "INVALID_PRINCIPAL")
        val annualRate = MoneyMath.parseDecimal(opts["rate"] ?: "8.0")
            ?: return ToolResult.Failure("Enter valid annual interest rate %.", "INVALID_RATE")
        val monthlyAdd = MoneyMath.parseDecimal(opts["monthly_add"] ?: "0") ?: BigDecimal.ZERO
        val years = (opts["years"]?.toIntOrNull() ?: 10).coerceIn(1, 40)
        val currency = opts["currency"] ?: "$"
        if (annualRate < BigDecimal.ZERO || monthlyAdd < BigDecimal.ZERO) {
            return ToolResult.Failure("Rate and contribution cannot be negative.", "RANGE_ERROR")
        }

        val monthlyRate = annualRate.divide(BigDecimal("1200"), MathContext.DECIMAL128)
        var balance = principal
        var totalContributed = principal
        val schedule = StringBuilder("Year | Contributed | Balance | Interest\n")

        for (yr in 1..years) {
            context.checkCancelled()
            repeat(12) {
                balance = balance.multiply(BigDecimal.ONE.add(monthlyRate, MathContext.DECIMAL128), MathContext.DECIMAL128)
                    .add(monthlyAdd, MathContext.DECIMAL128)
                totalContributed = totalContributed.add(monthlyAdd)
            }
            val yrInterest = balance.subtract(totalContributed)
            schedule.appendLine(
                "${yr.toString().padStart(2)}   | ${MoneyMath.fmt(totalContributed, currency)} | ${MoneyMath.fmt(balance, currency)} | ${MoneyMath.fmt(yrInterest, currency)}",
            )
        }
        val finalInterest = balance.subtract(totalContributed)
        return ToolResult.Success(
            ToolOutput.TextResult(
                primaryText = schedule.toString().trimEnd(),
                formatLabel = "SCHEDULE",
                metrics = listOf(
                    MetricItem("Final Balance", MoneyMath.fmt(balance, currency)),
                    MetricItem("Total Contributed", MoneyMath.fmt(totalContributed, currency)),
                    MetricItem("Interest Earned", MoneyMath.fmt(finalInterest, currency)),
                ),
            ),
        )
    }
}

/**
 * Exact remainder-safe BigDecimal restaurant / group bill splitter with tip and tax.
 */
class SplitBillAndTipEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "split-bill-calculator",
        title = "Split Bill & Tip Calculator",
        subtitle = "Split subtotal + tax + tip evenly with exact cent distribution",
        primaryCategory = ToolCategory.BUSINESS,
        categories = persistentSetOf(ToolCategory.BUSINESS, ToolCategory.UTILITIES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        outputType = WrapKitFileType.TEXT,
        archetype = WorkspaceArchetype.CALCULATOR_DOCUMENT,
        relatedToolIds = persistentListOf("tax-discount-calculator", "percentage-calculator"),
        keywords = persistentListOf("split", "bill", "tip", "dining", "restaurant"),
        options = persistentListOf(
            ToolOptionSpec.IntSlider("people", "People", min = 1, max = 20, defaultValue = 4),
            ToolOptionSpec.IntSlider("tip_pct", "Tip", min = 0, max = 35, defaultValue = 15, unit = "%"),
            ToolOptionSpec.TextField("tax_pct", "Tax (%)", defaultValue = "0", placeholder = "0"),
            ToolOptionSpec.Choice(
                key = "currency",
                label = "Currency",
                defaultKey = "$",
                choices = listOf(ChoiceItem("$", "$"), ChoiceItem("€", "€"), ChoiceItem("£", "£"), ChoiceItem("₹", "₹")),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val textCheck = validateTextInput(input, policy)
        if (textCheck is ValidationResult.Invalid) return textCheck
        val subtotal = MoneyMath.parseDecimal((input as? ToolInput.Text)?.text.orEmpty())
            ?: return ValidationResult.Invalid("Enter bill subtotal amount (e.g. 128.50).")
        if (subtotal <= BigDecimal.ZERO) return ValidationResult.Invalid("Bill subtotal must be positive.")
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val raw = extractTextPayload(input, context)
        context.checkCancelled()
        val opts = extractOptions(input)
        val subtotal = MoneyMath.parseDecimal(raw)
            ?: return ToolResult.Failure("Invalid subtotal.", "INVALID_AMOUNT")
        val people = (opts["people"]?.toIntOrNull() ?: 4).coerceIn(1, 20)
        val tipPct = BigDecimal(opts["tip_pct"]?.toIntOrNull() ?: 15)
        val taxPct = MoneyMath.parseDecimal(opts["tax_pct"] ?: "0") ?: BigDecimal.ZERO
        val currency = opts["currency"] ?: "$"

        val taxAmt = subtotal.multiply(MoneyMath.pct(taxPct), MathContext.DECIMAL128).setScale(2, RoundingMode.HALF_UP)
        val tipAmt = subtotal.multiply(MoneyMath.pct(tipPct), MathContext.DECIMAL128).setScale(2, RoundingMode.HALF_UP)
        val grandTotal = subtotal.add(taxAmt).add(tipAmt).setScale(2, RoundingMode.HALF_UP)

        val totalCents = grandTotal.movePointRight(2).longValueExact()
        val baseCents = totalCents / people
        val extraCount = (totalCents % people).toInt()
        val baseShare = BigDecimal.valueOf(baseCents, 2)
        val highShare = BigDecimal.valueOf(baseCents + 1, 2)

        val entries = mutableListOf(
            "Subtotal" to MoneyMath.fmt(subtotal, currency),
            "Tax (${taxPct.stripTrailingZeros().toPlainString()}%)" to MoneyMath.fmt(taxAmt, currency),
            "Tip ($tipPct%)" to MoneyMath.fmt(tipAmt, currency),
            "Grand Total" to MoneyMath.fmt(grandTotal, currency),
        )
        if (extraCount == 0) {
            entries += "Per Person ($people)" to MoneyMath.fmt(baseShare, currency)
        } else {
            entries += "$extraCount Person(s)" to "${MoneyMath.fmt(highShare, currency)} (incl. 0.01 remainder)"
            entries += "${people - extraCount} Person(s)" to MoneyMath.fmt(baseShare, currency)
        }
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "BILL SPLIT SUMMARY",
                sections = listOf(InspectorSection("EXACT TOTALS", entries)),
                rawSummaryText = entries.joinToString("\n") { "${it.first}: ${it.second}" },
            ),
        )
    }
}
