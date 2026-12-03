package dev.wrapkit.engines.pure.business

import dev.wrapkit.core.i18n.LocaleNumberNormalizer
import dev.wrapkit.core.model.ChoiceItem
import dev.wrapkit.core.model.ColumnProfile
import dev.wrapkit.core.model.InspectorSection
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
import dev.wrapkit.engines.pure.data.CsvCodec
import dev.wrapkit.engines.pure.extractOptions
import dev.wrapkit.engines.pure.extractTextPayload
import dev.wrapkit.engines.pure.validateTextInput
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

private val FIN_MC = MathContext.DECIMAL128

private fun fmtMoney(v: BigDecimal): String = v.setScale(2, RoundingMode.HALF_UP).toPlainString()

/** BigDecimal EMI and full monthly loan amortization table generator. */
class LoanAmortizationEngine : ToolEngine<ToolInput, ToolOutput.TableResult> {
    override val definition = ToolDefinition(
        id = "loan-amortization",
        title = "Loan & EMI Amortization",
        subtitle = "Compute exact EMI, total interest, and month-by-month amortization CSV",
        primaryCategory = ToolCategory.BUSINESS,
        categories = persistentSetOf(ToolCategory.BUSINESS, ToolCategory.DATA),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        outputType = WrapKitFileType.CSV,
        archetype = WorkspaceArchetype.CALCULATOR_DOCUMENT,
        subGroup = "Finance & Loans",
        relatedToolIds = persistentListOf("compound-interest"),
        keywords = persistentListOf("loan", "emi", "mortgage", "amortization", "interest"),
        options = persistentListOf(
            ToolOptionSpec.TextField("rate_pct", "Annual Interest Rate (%)", defaultValue = "8.5"),
            ToolOptionSpec.IntSlider("months", "Loan Term (Months)", min = 1, max = 360, step = 1, defaultValue = 60, unit = "mo"),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        if (input is ToolInput.Text && input.text.isNotBlank() &&
            LocaleNumberNormalizer.parseBigDecimal(input.text) == null
        ) {
            return ValidationResult.Invalid("Enter loan principal amount (e.g. 250000).")
        }
        return ValidationResult.Valid
    }

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.TableResult> {
        val principalText = (input as? ToolInput.Text)?.text?.trim()?.takeIf { it.isNotEmpty() } ?: "100000"
        val principal = LocaleNumberNormalizer.parseBigDecimal(principalText, context.localeTag)
            ?: return ToolResult.Failure("Invalid principal.", "INVALID_PRINCIPAL")
        if (principal <= BigDecimal.ZERO) return ToolResult.Failure("Principal must be positive.", "INVALID_PRINCIPAL")
        val opts = extractOptions(input)
        val annualPct = opts["rate_pct"]?.let { LocaleNumberNormalizer.parseBigDecimal(it, context.localeTag) }
            ?: BigDecimal("8.5")
        val months = (opts["months"]?.let { LocaleNumberNormalizer.toAsciiDigits(it).toIntOrNull() } ?: 60)
            .coerceIn(1, 480)
        val monthlyRate = annualPct.divide(BigDecimal("1200"), FIN_MC)

        val emi: BigDecimal = if (monthlyRate.compareTo(BigDecimal.ZERO) == 0) {
            principal.divide(BigDecimal(months), FIN_MC)
        } else {
            val onePlusR = BigDecimal.ONE.add(monthlyRate, FIN_MC)
            val pow = onePlusR.pow(months, FIN_MC)
            val numerator = principal.multiply(monthlyRate, FIN_MC).multiply(pow, FIN_MC)
            val denom = pow.subtract(BigDecimal.ONE, FIN_MC)
            numerator.divide(denom, FIN_MC)
        }

        val headers = listOf("Month", "Payment", "Principal", "Interest", "Remaining Balance")
        val rows = mutableListOf<List<String>>()
        var balance = principal
        var totalInterest = BigDecimal.ZERO
        for (m in 1..months) {
            context.checkCancelled()
            val interest = balance.multiply(monthlyRate, FIN_MC)
            val actualPayment = if (m == months) balance.add(interest) else emi
            val prinPaid = (actualPayment.subtract(interest)).min(balance)
            balance = balance.subtract(prinPaid).max(BigDecimal.ZERO)
            totalInterest = totalInterest.add(interest)
            rows += listOf("$m", fmtMoney(actualPayment), fmtMoney(prinPaid), fmtMoney(interest), fmtMoney(balance))
        }
        val csv = CsvCodec.format(listOf(headers) + rows, ',')
        return ToolResult.Success(
            ToolOutput.TableResult(
                headers = headers,
                rows = rows,
                totalRowsBeforeCap = rows.size,
                columnProfiles = listOf(
                    ColumnProfile("Monthly EMI", months, 1, fmtMoney(emi)),
                    ColumnProfile("Total Interest", months, 1, fmtMoney(totalInterest)),
                ),
                exportedCsvText = csv,
            ),
        )
    }
}

/** Break-even units, contribution margin, and ROI calculator using BigDecimal. */
class RoiBreakEvenEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "roi-break-even",
        title = "Break-Even & ROI Calculator",
        subtitle = "Calculate contribution margin, break-even volume, and BigDecimal ROI%",
        primaryCategory = ToolCategory.BUSINESS,
        categories = persistentSetOf(ToolCategory.BUSINESS),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.CALCULATOR_DOCUMENT,
        subGroup = "Pricing & Growth",
        relatedToolIds = persistentListOf("margin-markup-calculator", "saas-mrr-churn"),
        keywords = persistentListOf("roi", "break-even", "profit", "fixed cost", "margin"),
        options = persistentListOf(
            ToolOptionSpec.TextField("unit_price", "Selling Price / Unit", defaultValue = "49"),
            ToolOptionSpec.TextField("var_cost", "Variable Cost / Unit", defaultValue = "14"),
            ToolOptionSpec.IntSlider("units_sold", "Projected Units", min = 1, max = 10_000, defaultValue = 500),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy, allowEmpty = true)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val raw = extractTextPayload(input, context).trim().ifEmpty { "10000" }
        val fixedCost = LocaleNumberNormalizer.parseBigDecimal(raw, context.localeTag)
            ?: return ToolResult.Failure("Enter fixed / initial investment cost.", "INVALID_FIXED")
        val opts = extractOptions(input)
        val price = opts["unit_price"]?.let { LocaleNumberNormalizer.parseBigDecimal(it, context.localeTag) }
            ?: BigDecimal("49")
        val varCost = opts["var_cost"]?.let { LocaleNumberNormalizer.parseBigDecimal(it, context.localeTag) }
            ?: BigDecimal("14")
        val units = BigDecimal(opts["units_sold"]?.let { LocaleNumberNormalizer.toAsciiDigits(it).toIntOrNull() } ?: 500)
        val contrib = price.subtract(varCost)
        if (contrib <= BigDecimal.ZERO) return ToolResult.Failure("Unit price must exceed variable cost.", "NEGATIVE_CONTRIBUTION")

        val beUnits = fixedCost.divide(contrib, 0, RoundingMode.CEILING)
        val beRevenue = beUnits.multiply(price)
        val revenue = price.multiply(units)
        val totalCost = fixedCost.add(varCost.multiply(units))
        val netProfit = revenue.subtract(totalCost)
        val roiPct = if (totalCost > BigDecimal.ZERO) netProfit.divide(totalCost, FIN_MC).multiply(BigDecimal("100")) else BigDecimal.ZERO

        val entries = listOf(
            "Fixed Investment" to fmtMoney(fixedCost),
            "Contribution / Unit" to fmtMoney(contrib),
            "Break-Even Units" to "$beUnits units",
            "Break-Even Revenue" to fmtMoney(beRevenue),
            "Projected Revenue ($units u)" to fmtMoney(revenue),
            "Net Profit / Loss" to fmtMoney(netProfit),
            "ROI" to "${fmtMoney(roiPct)}%",
        )
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "BREAK-EVEN & ROI ANALYSIS",
                sections = listOf(InspectorSection("UNIT ECONOMICS", entries)),
                rawSummaryText = entries.joinToString("\n") { "${it.first}: ${it.second}" },
            ),
        )
    }
}

/** Calculates minimum freelance hourly, daily, and project rates factoring tax and PTO. */
class FreelanceHourlyRateEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "freelance-hourly-rate",
        title = "Freelance Hourly Rate Calc",
        subtitle = "Compute target hourly/day rates after PTO weeks, non-billable time, overhead & taxes",
        primaryCategory = ToolCategory.BUSINESS,
        categories = persistentSetOf(ToolCategory.BUSINESS),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.CALCULATOR_DOCUMENT,
        subGroup = "Pricing & Growth",
        keywords = persistentListOf("freelance", "hourly", "rate", "salary", "consulting"),
        options = persistentListOf(
            ToolOptionSpec.IntSlider("hours_per_week", "Billable Hours / Week", min = 5, max = 60, defaultValue = 30),
            ToolOptionSpec.IntSlider("pto_weeks", "Vacation + Holiday Weeks", min = 0, max = 16, defaultValue = 4),
            ToolOptionSpec.IntSlider("tax_pct", "Tax Reserve (%)", min = 0, max = 55, defaultValue = 25),
            ToolOptionSpec.TextField("overhead_year", "Annual Business Expenses", defaultValue = "6000"),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy, allowEmpty = true)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val raw = extractTextPayload(input, context).trim().ifEmpty { "90000" }
        val targetNet = LocaleNumberNormalizer.parseBigDecimal(raw, context.localeTag)
            ?: return ToolResult.Failure("Enter target annual take-home income.", "INVALID_INCOME")
        val opts = extractOptions(input)
        val hrsWk = (opts["hours_per_week"]?.toIntOrNull() ?: 30).coerceAtLeast(1)
        val pto = (opts["pto_weeks"]?.toIntOrNull() ?: 4).coerceIn(0, 50)
        val taxPct = (opts["tax_pct"]?.let { LocaleNumberNormalizer.parseBigDecimal(it, context.localeTag) }
            ?: BigDecimal("25")).coerceIn(BigDecimal.ZERO, BigDecimal("80"))
        val overhead = opts["overhead_year"]?.let { LocaleNumberNormalizer.parseBigDecimal(it, context.localeTag) }
            ?: BigDecimal("6000")

        val taxKeepFactor = BigDecimal.ONE.subtract(taxPct.divide(BigDecimal("100"), FIN_MC))
        val grossNeeded = targetNet.divide(taxKeepFactor, FIN_MC).add(overhead)
        val billableWeeks = 52 - pto
        val annualHours = BigDecimal(billableWeeks * hrsWk)
        val hourly = grossNeeded.divide(annualHours, FIN_MC)
        val entries = listOf(
            "Desired Take-Home Net" to fmtMoney(targetNet),
            "Required Gross Revenue" to fmtMoney(grossNeeded),
            "Billable Weeks / Hours" to "$billableWeeks wks ($annualHours hrs)",
            "Minimum Hourly Rate" to "${fmtMoney(hourly)} / hr",
            "Equivalent Day Rate (8h)" to "${fmtMoney(hourly.multiply(BigDecimal(8)))} / day",
            "Monthly Billing Avg" to "${fmtMoney(grossNeeded.divide(BigDecimal(12), FIN_MC))} / mo",
        )
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "FREELANCE RATE BREAKDOWN",
                sections = listOf(InspectorSection("RATE TARGETS", entries)),
                rawSummaryText = entries.joinToString("\n") { "${it.first}: ${it.second}" },
            ),
        )
    }
}

/** Zero-network BigDecimal currency converter using user-defined offline rate pairs. */
class OfflineCustomCurrencyEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "currency-custom-converter",
        title = "Offline Currency Converter",
        subtitle = "Convert amounts across editable local FX rate tables (strictly 0 network calls)",
        primaryCategory = ToolCategory.BUSINESS,
        categories = persistentSetOf(ToolCategory.BUSINESS, ToolCategory.UTILITIES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.CALCULATOR_DOCUMENT,
        subGroup = "Finance & Loans",
        keywords = persistentListOf("currency", "fx", "exchange", "offline", "usd", "eur", "inr"),
        options = persistentListOf(
            ToolOptionSpec.TextField(
                key = "rates",
                label = "Rates per 1 Base Unit (CODE=RATE, ...)",
                defaultValue = "USD=1.00, EUR=0.92, GBP=0.79, INR=84.50, JPY=152.00, CAD=1.40",
            ),
            ToolOptionSpec.Choice(
                key = "from_code",
                label = "Source Currency",
                defaultKey = "USD",
                choices = listOf(
                    ChoiceItem("USD", "USD"),
                    ChoiceItem("EUR", "EUR"),
                    ChoiceItem("GBP", "GBP"),
                    ChoiceItem("INR", "INR"),
                    ChoiceItem("JPY", "JPY"),
                    ChoiceItem("CAD", "CAD"),
                ),
            ),
        ),
        safetyNote = "Rates are strictly user-editable offline values—WrapKit never fetches live internet FX feeds.",
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy, allowEmpty = true)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val raw = extractTextPayload(input, context).trim().ifEmpty { "100" }
        val amount = LocaleNumberNormalizer.parseBigDecimal(raw, context.localeTag)
            ?: return ToolResult.Failure("Enter a numeric amount to convert.", "INVALID_AMOUNT")
        val opts = extractOptions(input)
        val ratesRaw = opts["rates"].orEmpty().ifBlank { "USD=1.00, EUR=0.92, GBP=0.79, INR=84.50, JPY=152.00, CAD=1.40" }
        val rates = linkedMapOf<String, BigDecimal>()
        for (pair in ratesRaw.split(',', '\n')) {
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val code = pair.substring(0, idx).trim().uppercase()
                val v = pair.substring(idx + 1).trim().toBigDecimalOrNull()
                if (code.isNotEmpty() && v != null && v > BigDecimal.ZERO) rates[code] = v
            }
        }
        val fromCode = opts["from_code"] ?: "USD"
        val baseRate = rates[fromCode] ?: rates.values.firstOrNull()
            ?: return ToolResult.Failure("Provide at least one valid CODE=RATE pair in Options.", "FX_RATE_ERROR")
        val inBase = amount.divide(baseRate, FIN_MC)
        val entries = rates.map { (code, r) ->
            code to fmtMoney(inBase.multiply(r, FIN_MC))
        }
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "OFFLINE FX CONVERSION ($amount $fromCode)",
                sections = listOf(InspectorSection("CONVERTED AMOUNTS (CUSTOM LOCAL RATES)", entries)),
                rawSummaryText = entries.joinToString("\n") { "${it.first}: ${it.second}" },
            ),
        )
    }
}

/** Projects 12-month SaaS MRR, ARR, NRR, and customer LTV from churn and expansion inputs. */
class SaasMrrChurnEngine : ToolEngine<ToolInput, ToolOutput.TableResult> {
    override val definition = ToolDefinition(
        id = "saas-mrr-churn",
        title = "SaaS MRR / ARR & Churn",
        subtitle = "Forecast 12-month recurring revenue, LTV, and NRR under churn/expansion",
        primaryCategory = ToolCategory.BUSINESS,
        categories = persistentSetOf(ToolCategory.BUSINESS, ToolCategory.DATA),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        outputType = WrapKitFileType.CSV,
        archetype = WorkspaceArchetype.CALCULATOR_DOCUMENT,
        subGroup = "Pricing & Growth",
        keywords = persistentListOf("saas", "mrr", "arr", "churn", "ltv", "nrr", "retention"),
        options = persistentListOf(
            ToolOptionSpec.TextField("new_mrr", "New MRR Added / Month", defaultValue = "2000"),
            ToolOptionSpec.TextField("churn_pct", "Monthly Logo Churn (%)", defaultValue = "3.0"),
            ToolOptionSpec.TextField("exp_pct", "Monthly Expansion (%)", defaultValue = "1.5"),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy, allowEmpty = true)

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.TableResult> {
        val raw = extractTextPayload(input, context).trim().ifEmpty { "25000" }
        var mrr = LocaleNumberNormalizer.parseBigDecimal(raw, context.localeTag)
            ?: return ToolResult.Failure("Enter starting MRR (e.g. 25000).", "INVALID_MRR")
        val opts = extractOptions(input)
        val newMrr = opts["new_mrr"]?.let { LocaleNumberNormalizer.parseBigDecimal(it, context.localeTag) }
            ?: BigDecimal("2000")
        val churn = (opts["churn_pct"]?.let { LocaleNumberNormalizer.parseBigDecimal(it, context.localeTag) }
            ?: BigDecimal("3.0")).divide(BigDecimal("100"), FIN_MC)
        val exp = (opts["exp_pct"]?.let { LocaleNumberNormalizer.parseBigDecimal(it, context.localeTag) }
            ?: BigDecimal("1.5")).divide(BigDecimal("100"), FIN_MC)

        val headers = listOf("Month", "Starting MRR", "Churned", "Expansion", "New MRR", "Ending MRR", "Run-Rate ARR")
        val rows = mutableListOf<List<String>>()
        for (m in 1..12) {
            context.checkCancelled()
            val lost = mrr.multiply(churn, FIN_MC)
            val gained = mrr.multiply(exp, FIN_MC)
            val end = mrr.subtract(lost).add(gained).add(newMrr).max(BigDecimal.ZERO)
            val arr = end.multiply(BigDecimal(12))
            rows += listOf("M$m", fmtMoney(mrr), fmtMoney(lost), fmtMoney(gained), fmtMoney(newMrr), fmtMoney(end), fmtMoney(arr))
            mrr = end
        }
        val nrrPct = BigDecimal.ONE.subtract(churn).add(exp).multiply(BigDecimal("100"))
        val csv = CsvCodec.format(listOf(headers) + rows, ',')
        return ToolResult.Success(
            ToolOutput.TableResult(
                headers = headers,
                rows = rows,
                totalRowsBeforeCap = 12,
                columnProfiles = listOf(
                    ColumnProfile("Month-12 ARR", 12, 12, fmtMoney(mrr.multiply(BigDecimal(12)))),
                    ColumnProfile("Monthly NRR", 12, 1, "${fmtMoney(nrrPct)}%"),
                ),
                exportedCsvText = csv,
            ),
        )
    }
}
