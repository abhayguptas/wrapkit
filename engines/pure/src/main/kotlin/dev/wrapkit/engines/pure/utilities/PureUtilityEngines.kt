package dev.wrapkit.engines.pure.utilities

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import dev.wrapkit.core.i18n.LocaleNumberNormalizer
import dev.wrapkit.core.model.ChoiceItem
import dev.wrapkit.core.model.GeneratedArtifact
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
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.util.zip.CRC32
import java.util.zip.Deflater

class UnitConverterEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    private val mc = MathContext(16, RoundingMode.HALF_UP)

    override val definition = ToolDefinition(
        id = "unit-converter",
        title = "Unit Converter",
        subtitle = "High-precision length, weight, temperature, bytes, speed, and area",
        primaryCategory = ToolCategory.UTILITIES,
        categories = persistentSetOf(ToolCategory.UTILITIES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.CALCULATOR_DOCUMENT,
        isFeatured = true,
        relatedToolIds = persistentListOf("percentage-calculator"),
        keywords = persistentListOf("unit", "convert", "length", "weight", "temperature", "bytes", "kg", "mb"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "dimension",
                label = "Dimension",
                defaultKey = "length",
                choices = listOf(
                    ChoiceItem("length", "Length"),
                    ChoiceItem("weight", "Weight"),
                    ChoiceItem("temp", "Temperature"),
                    ChoiceItem("bytes", "Digital Bytes"),
                    ChoiceItem("speed", "Speed"),
                ),
            ),
            ToolOptionSpec.TextField("fromUnit", "Source Unit (e.g. km, lb, C, MB, mph)", defaultValue = "km"),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val text = when (input) {
            is ToolInput.Text -> input.text.trim()
            else -> return ValidationResult.Invalid("Enter a numeric value.")
        }
        return if (LocaleNumberNormalizer.parseBigDecimal(text) == null) {
            ValidationResult.Invalid("Enter a valid number (e.g. 42.5).")
        } else {
            ValidationResult.Valid
        }
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context).trim()
        val value = LocaleNumberNormalizer.parseBigDecimal(raw, context.localeTag)
            ?: return ToolResult.Failure("Enter a valid numeric value.", "INVALID_NUMBER")
        val opts = extractOptions(input)
        val dim = opts["dimension"] ?: "length"
        val unit = opts["fromUnit"]?.trim().orEmpty()

        val conversions: List<Pair<String, BigDecimal>> = when (dim) {
            "length" -> convertFactorMap(value, unit.ifEmpty { "km" }, LENGTH_TO_METERS)
            "weight" -> convertFactorMap(value, unit.ifEmpty { "kg" }, WEIGHT_TO_GRAMS)
            "bytes" -> convertFactorMap(value, unit.ifEmpty { "MB" }, BYTES_TO_BYTES)
            "speed" -> convertFactorMap(value, unit.ifEmpty { "km/h" }, SPEED_TO_MPS)
            "temp" -> convertTemperature(value, unit.ifEmpty { "C" })
            else -> convertFactorMap(value, "km", LENGTH_TO_METERS)
        } ?: return ToolResult.Failure("Unknown unit '$unit' for $dim.", "UNKNOWN_UNIT")

        val out = conversions.joinToString("\n") { (label, result) ->
            "$label: ${result.setScale(6, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()}"
        }
        return successText(
            text = out,
            format = dim.uppercase(),
            metrics = listOf(MetricItem("Input", raw)),
        )
    }

    private fun convertFactorMap(
        value: BigDecimal,
        fromKey: String,
        factors: Map<String, BigDecimal>,
    ): List<Pair<String, BigDecimal>>? {
        val matched = factors.entries.firstOrNull { it.key.equals(fromKey, ignoreCase = true) }
            ?: return null
        val baseValue = value.multiply(matched.value, mc)
        return factors.map { (k, factor) -> k to baseValue.divide(factor, mc) }
    }

    private fun convertTemperature(value: BigDecimal, from: String): List<Pair<String, BigDecimal>>? {
        val c = when (from.uppercase()) {
            "C", "°C" -> value
            "F", "°F" -> value.subtract(BigDecimal("32")).multiply(BigDecimal("5")).divide(BigDecimal("9"), mc)
            "K" -> value.subtract(BigDecimal("273.15"))
            else -> return null
        }
        val f = c.multiply(BigDecimal("9")).divide(BigDecimal("5"), mc).add(BigDecimal("32"))
        val k = c.add(BigDecimal("273.15"))
        return listOf("°C (Celsius)" to c, "°F (Fahrenheit)" to f, "K (Kelvin)" to k)
    }

    companion object {
        private val LENGTH_TO_METERS = mapOf(
            "mm" to BigDecimal("0.001"),
            "cm" to BigDecimal("0.01"),
            "m" to BigDecimal("1"),
            "km" to BigDecimal("1000"),
            "in" to BigDecimal("0.0254"),
            "ft" to BigDecimal("0.3048"),
            "yd" to BigDecimal("0.9144"),
            "mi" to BigDecimal("1609.344"),
        )
        private val WEIGHT_TO_GRAMS = mapOf(
            "mg" to BigDecimal("0.001"),
            "g" to BigDecimal("1"),
            "kg" to BigDecimal("1000"),
            "oz" to BigDecimal("28.349523125"),
            "lb" to BigDecimal("453.59237"),
            "t" to BigDecimal("1000000"),
        )
        private val BYTES_TO_BYTES = mapOf(
            "B" to BigDecimal("1"),
            "KB" to BigDecimal("1000"),
            "MB" to BigDecimal("1000000"),
            "GB" to BigDecimal("1000000000"),
            "KiB" to BigDecimal("1024"),
            "MiB" to BigDecimal("1048576"),
            "GiB" to BigDecimal("1073741824"),
        )
        private val SPEED_TO_MPS = mapOf(
            "m/s" to BigDecimal("1"),
            "km/h" to BigDecimal("0.2777777777777778"),
            "mph" to BigDecimal("0.44704"),
            "knots" to BigDecimal("0.5144444444444445"),
        )
    }
}

class PercentageCalculatorEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    private val mc = MathContext(16, RoundingMode.HALF_UP)

    override val definition = ToolDefinition(
        id = "percentage-calculator",
        title = "Percentage & GST/Margin",
        subtitle = "Exact BigDecimal percentage, change, discount, and tax add/remove",
        primaryCategory = ToolCategory.UTILITIES,
        categories = persistentSetOf(ToolCategory.UTILITIES, ToolCategory.BUSINESS),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.CALCULATOR_DOCUMENT,
        relatedToolIds = persistentListOf("unit-converter"),
        keywords = persistentListOf("percentage", "discount", "gst", "vat", "tax", "margin", "change"),
        options = persistentListOf(
            ToolOptionSpec.TextField("rate", "Percentage / Tax Rate (%)", defaultValue = "18"),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val text = (input as? ToolInput.Text)?.text?.trim()
            ?: return ValidationResult.Invalid("Enter base amount.")
        return if (LocaleNumberNormalizer.parseBigDecimal(text) == null) {
            ValidationResult.Invalid("Enter a valid numeric base amount.")
        } else {
            ValidationResult.Valid
        }
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val base = LocaleNumberNormalizer.parseBigDecimal(extractTextPayload(input, context), context.localeTag)
            ?: return ToolResult.Failure("Invalid base number.", "INVALID_NUMBER")
        val rate = extractOptions(input)["rate"]?.let {
            LocaleNumberNormalizer.parseBigDecimal(it, context.localeTag)
        } ?: BigDecimal("18")
        val hundred = BigDecimal("100")
        val fraction = rate.divide(hundred, mc)
        val amount = base.multiply(fraction, mc)
        val added = base.add(amount)
        val discounted = base.subtract(amount)
        val taxExtracted = base.divide(BigDecimal.ONE.add(fraction), mc)
        val taxComponent = base.subtract(taxExtracted)

        fun BigDecimal.fmt(): String = setScale(2, RoundingMode.HALF_UP).toPlainString()
        val out = buildString {
            appendLine("${rate.stripTrailingZeros().toPlainString()}% of ${base.fmt()} = ${amount.fmt()}")
            appendLine("Add ${rate.stripTrailingZeros().toPlainString()}% (+Tax / Markup): ${added.fmt()}")
            appendLine("Subtract ${rate.stripTrailingZeros().toPlainString()}% (Discount): ${discounted.fmt()}")
            append("Reverse Extract Tax (Inclusive ${base.fmt()}): Net ${taxExtracted.fmt()} + Tax ${taxComponent.fmt()}")
        }
        return successText(
            text = out,
            format = "BIGDECIMAL",
            metrics = listOf(
                MetricItem("Rate Amount", amount.fmt()),
                MetricItem("Total (+%)", added.fmt()),
                MetricItem("Discount (-%)", discounted.fmt()),
            ),
        )
    }
}

class QrCodeGeneratorEngine : ToolEngine<ToolInput, ToolOutput.ImagePreviewResult> {
    override val definition = ToolDefinition(
        id = "qr-generator",
        title = "QR Code Generator",
        subtitle = "Generate crisp offline PNG QR codes for URLs, text, or Wi-Fi config",
        primaryCategory = ToolCategory.UTILITIES,
        categories = persistentSetOf(ToolCategory.UTILITIES, ToolCategory.DESIGN),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        outputType = WrapKitFileType.IMAGE,
        archetype = WorkspaceArchetype.VISUAL_CANVAS,
        isFeatured = true,
        relatedToolIds = persistentListOf("qr-scanner", "url-codec"),
        keywords = persistentListOf("qr", "barcode", "wifi", "generator", "png"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "ecc",
                label = "Error Correction",
                defaultKey = "M",
                choices = listOf(
                    ChoiceItem("L", "Low (7%)"),
                    ChoiceItem("M", "Medium (15%)"),
                    ChoiceItem("Q", "Quartile (25%)"),
                    ChoiceItem("H", "High (30%)"),
                ),
            ),
            ToolOptionSpec.IntSlider("sizePx", "Image Size", min = 256, max = 1024, step = 128, defaultValue = 512, unit = "px"),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.ImagePreviewResult> {
        val text = extractTextPayload(input, context)
        context.checkCancelled()
        val opts = extractOptions(input)
        val sizePx = (opts["sizePx"]?.toIntOrNull() ?: 512).coerceIn(256, 1024)
        val ecc = when (opts["ecc"]) {
            "L" -> ErrorCorrectionLevel.L
            "Q" -> ErrorCorrectionLevel.Q
            "H" -> ErrorCorrectionLevel.H
            else -> ErrorCorrectionLevel.M
        }

        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ecc,
            EncodeHintType.MARGIN to 2,
            EncodeHintType.CHARACTER_SET to "UTF-8",
        )
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pngBytes = encodeBitMatrixToPng(matrix.width, matrix.height) { x, y -> matrix.get(x, y) }
        val file = context.workspace.allocateTempFile("wrapkit_qr", ".png")
        file.writeBytes(pngBytes)

        return ToolResult.Success(
            ToolOutput.ImagePreviewResult(
                artifact = GeneratedArtifact(
                    suggestedFileName = "wrapkit_qr_${sizePx}px.png",
                    mimeType = "image/png",
                    file = file,
                    byteSize = pngBytes.size.toLong(),
                ),
                widthPx = sizePx,
                heightPx = sizePx,
                originalBytes = null,
                metadataEntries = listOf(
                    "Format" to "PNG (Grayscale 8-bit)",
                    "Dimensions" to "${sizePx}×${sizePx} px",
                    "Error Correction" to ecc.name,
                    "Payload Length" to "${text.length} chars",
                ),
            ),
        )
    }

    private fun encodeBitMatrixToPng(width: Int, height: Int, isBlack: (Int, Int) -> Boolean): ByteArray {
        val raw = ByteArray(height * (1 + width))
        var pos = 0
        for (y in 0 until height) {
            raw[pos++] = 0 // Filter type None
            for (x in 0 until width) {
                raw[pos++] = if (isBlack(x, y)) 0x14.toByte() else 0xFF.toByte()
            }
        }
        val compressed = deflate(raw)
        val out = ByteArrayOutputStream()
        val dos = DataOutputStream(out)
        dos.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))

        val ihdr = ByteArrayOutputStream().apply {
            DataOutputStream(this).apply {
                writeInt(width)
                writeInt(height)
                writeByte(8) // bit depth
                writeByte(0) // grayscale
                writeByte(0) // compression
                writeByte(0) // filter
                writeByte(0) // interlace
            }
        }.toByteArray()
        writeChunk(dos, "IHDR", ihdr)
        writeChunk(dos, "IDAT", compressed)
        writeChunk(dos, "IEND", ByteArray(0))
        dos.flush()
        return out.toByteArray()
    }

    private fun deflate(raw: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_SPEED)
        deflater.setInput(raw)
        deflater.finish()
        val buf = ByteArray(8192)
        val out = ByteArrayOutputStream()
        while (!deflater.finished()) {
            val count = deflater.deflate(buf)
            out.write(buf, 0, count)
        }
        deflater.end()
        return out.toByteArray()
    }

    private fun writeChunk(dos: DataOutputStream, type: String, data: ByteArray) {
        val typeBytes = type.encodeToByteArray()
        dos.writeInt(data.size)
        dos.write(typeBytes)
        dos.write(data)
        val crc = CRC32().apply {
            update(typeBytes)
            update(data)
        }.value.toInt()
        dos.writeInt(crc)
    }
}
