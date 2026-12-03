package dev.wrapkit.engines.pure

import dev.wrapkit.core.model.ToolEngine
import dev.wrapkit.core.model.ToolInput
import dev.wrapkit.core.model.ToolOutput
import dev.wrapkit.engines.pure.business.CompoundInterestEngine
import dev.wrapkit.engines.pure.business.MarginMarkupCalculatorEngine
import dev.wrapkit.engines.pure.business.SplitBillAndTipEngine
import dev.wrapkit.engines.pure.business.TaxAndDiscountCalculatorEngine
import dev.wrapkit.engines.pure.data.CsvCleanerEngine
import dev.wrapkit.engines.pure.data.CsvToJsonEngine
import dev.wrapkit.engines.pure.data.CsvViewerEngine
import dev.wrapkit.engines.pure.data.DataStatsEngine
import dev.wrapkit.engines.pure.data.JsonToCsvEngine
import dev.wrapkit.engines.pure.design.ColorAndContrastEngine
import dev.wrapkit.engines.pure.design.CssGradientEngine
import dev.wrapkit.engines.pure.design.SvgSanitizerEngine
import dev.wrapkit.engines.pure.developer.Base64CodecEngine
import dev.wrapkit.engines.pure.developer.HashGeneratorEngine
import dev.wrapkit.engines.pure.developer.JsonDiffEngine
import dev.wrapkit.engines.pure.developer.JsonFormatterEngine
import dev.wrapkit.engines.pure.developer.JsonValidatorEngine
import dev.wrapkit.engines.pure.developer.JwtInspectorEngine
import dev.wrapkit.engines.pure.developer.RegexTesterEngine
import dev.wrapkit.engines.pure.developer.SqlFormatterEngine
import dev.wrapkit.engines.pure.developer.TimestampConverterEngine
import dev.wrapkit.engines.pure.developer.UrlCodecEngine
import dev.wrapkit.engines.pure.developer.UuidGeneratorEngine
import dev.wrapkit.engines.pure.developer.XmlFormatterEngine
import dev.wrapkit.engines.pure.developer.YamlJsonEngine
import dev.wrapkit.engines.pure.security.AesTextCipherEngine
import dev.wrapkit.engines.pure.security.PassphraseGeneratorEngine
import dev.wrapkit.engines.pure.security.PasswordGeneratorEngine
import dev.wrapkit.engines.pure.security.PasswordStrengthEngine
import dev.wrapkit.engines.pure.security.TextRedactorEngine
import dev.wrapkit.engines.pure.text.CaseConverterEngine
import dev.wrapkit.engines.pure.text.CharacterCounterEngine
import dev.wrapkit.engines.pure.text.FindAndReplaceEngine
import dev.wrapkit.engines.pure.text.MarkdownPreviewEngine
import dev.wrapkit.engines.pure.text.TextCleanerEngine
import dev.wrapkit.engines.pure.text.TextDiffEngine
import dev.wrapkit.engines.pure.text.WordCounterEngine
import dev.wrapkit.engines.pure.utilities.PercentageCalculatorEngine
import dev.wrapkit.engines.pure.utilities.QrCodeGeneratorEngine
import dev.wrapkit.engines.pure.utilities.UnitConverterEngine

object PureEngines {
    fun all(): List<ToolEngine<out ToolInput, out ToolOutput>> = listOf(
        // Text (7)
        WordCounterEngine(),
        CharacterCounterEngine(),
        CaseConverterEngine(),
        TextCleanerEngine(),
        MarkdownPreviewEngine(),
        TextDiffEngine(),
        FindAndReplaceEngine(),
        // Developer (13)
        JsonFormatterEngine(),
        JsonValidatorEngine(),
        JsonDiffEngine(),
        Base64CodecEngine(),
        UrlCodecEngine(),
        UuidGeneratorEngine(),
        TimestampConverterEngine(),
        HashGeneratorEngine(),
        RegexTesterEngine(),
        JwtInspectorEngine(),
        XmlFormatterEngine(),
        SqlFormatterEngine(),
        YamlJsonEngine(),
        // Security (5)
        PasswordGeneratorEngine(),
        PassphraseGeneratorEngine(),
        PasswordStrengthEngine(),
        TextRedactorEngine(),
        AesTextCipherEngine(),
        // Data (5)
        CsvViewerEngine(),
        CsvCleanerEngine(),
        JsonToCsvEngine(),
        CsvToJsonEngine(),
        DataStatsEngine(),
        // Business (4)
        TaxAndDiscountCalculatorEngine(),
        MarginMarkupCalculatorEngine(),
        CompoundInterestEngine(),
        SplitBillAndTipEngine(),
        // Design (3)
        ColorAndContrastEngine(),
        CssGradientEngine(),
        SvgSanitizerEngine(),
        // Utilities (3)
        UnitConverterEngine(),
        PercentageCalculatorEngine(),
        QrCodeGeneratorEngine(),
    )
}
