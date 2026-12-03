package dev.wrapkit.engines.pure

import dev.wrapkit.core.model.ToolEngine
import dev.wrapkit.core.model.ToolInput
import dev.wrapkit.core.model.ToolOutput
import dev.wrapkit.engines.pure.business.CompoundInterestEngine
import dev.wrapkit.engines.pure.business.FreelanceHourlyRateEngine
import dev.wrapkit.engines.pure.business.LoanAmortizationEngine
import dev.wrapkit.engines.pure.business.MarginMarkupCalculatorEngine
import dev.wrapkit.engines.pure.business.OfflineCustomCurrencyEngine
import dev.wrapkit.engines.pure.business.RoiBreakEvenEngine
import dev.wrapkit.engines.pure.business.SaasMrrChurnEngine
import dev.wrapkit.engines.pure.business.SplitBillAndTipEngine
import dev.wrapkit.engines.pure.business.TaxAndDiscountCalculatorEngine
import dev.wrapkit.engines.pure.data.CsvCleanerEngine
import dev.wrapkit.engines.pure.data.CsvFrequencyHistogramEngine
import dev.wrapkit.engines.pure.data.CsvToJsonEngine
import dev.wrapkit.engines.pure.data.CsvViewerEngine
import dev.wrapkit.engines.pure.data.DataStatsEngine
import dev.wrapkit.engines.pure.data.JsonToCsvEngine
import dev.wrapkit.engines.pure.data.LinearRegressionEngine
import dev.wrapkit.engines.pure.data.ListSetOpsEngine
import dev.wrapkit.engines.pure.data.MarkdownTableCsvEngine
import dev.wrapkit.engines.pure.data.SqlInsertFromCsvEngine
import dev.wrapkit.engines.pure.design.BezierSpringEasingEngine
import dev.wrapkit.engines.pure.design.ColorAndContrastEngine
import dev.wrapkit.engines.pure.design.ColorShadesPaletteEngine
import dev.wrapkit.engines.pure.design.CssGradientEngine
import dev.wrapkit.engines.pure.design.SvgPathInspectorEngine
import dev.wrapkit.engines.pure.design.SvgSanitizerEngine
import dev.wrapkit.engines.pure.design.TactileBoxShadowTokensEngine
import dev.wrapkit.engines.pure.design.TypeScaleGeneratorEngine
import dev.wrapkit.engines.pure.developer.Base64CodecEngine
import dev.wrapkit.engines.pure.developer.ChmodCalculatorEngine
import dev.wrapkit.engines.pure.developer.CidrSubnetEngine
import dev.wrapkit.engines.pure.developer.CronExplainerEngine
import dev.wrapkit.engines.pure.developer.CurlParserEngine
import dev.wrapkit.engines.pure.developer.EnvIniTomlConverterEngine
import dev.wrapkit.engines.pure.developer.EscapeUnescapeEngine
import dev.wrapkit.engines.pure.developer.HashGeneratorEngine
import dev.wrapkit.engines.pure.developer.HttpStatusMimeRefEngine
import dev.wrapkit.engines.pure.developer.JsonDiffEngine
import dev.wrapkit.engines.pure.developer.JsonFormatterEngine
import dev.wrapkit.engines.pure.developer.JsonMinifySortEngine
import dev.wrapkit.engines.pure.developer.JsonValidatorEngine
import dev.wrapkit.engines.pure.developer.JwtInspectorEngine
import dev.wrapkit.engines.pure.developer.NumberBaseAsciiEngine
import dev.wrapkit.engines.pure.developer.RegexTesterEngine
import dev.wrapkit.engines.pure.developer.SqlFormatterEngine
import dev.wrapkit.engines.pure.developer.TimestampConverterEngine
import dev.wrapkit.engines.pure.developer.UrlCodecEngine
import dev.wrapkit.engines.pure.developer.UuidGeneratorEngine
import dev.wrapkit.engines.pure.developer.XmlFormatterEngine
import dev.wrapkit.engines.pure.developer.YamlJsonEngine
import dev.wrapkit.engines.pure.media.SubtitleSrtVttEngine
import dev.wrapkit.engines.pure.security.AesTextCipherEngine
import dev.wrapkit.engines.pure.security.PassphraseGeneratorEngine
import dev.wrapkit.engines.pure.security.PasswordGeneratorEngine
import dev.wrapkit.engines.pure.security.PasswordStrengthEngine
import dev.wrapkit.engines.pure.security.ShamirSecretShareEngine
import dev.wrapkit.engines.pure.security.TextRedactorEngine
import dev.wrapkit.engines.pure.security.Totp2faInspectorEngine
import dev.wrapkit.engines.pure.social.HashtagDedupManagerEngine
import dev.wrapkit.engines.pure.social.SocialBioFormatterEngine
import dev.wrapkit.engines.pure.social.UtmLinkCleanerEngine
import dev.wrapkit.engines.pure.text.CaseConverterEngine
import dev.wrapkit.engines.pure.text.CharacterCounterEngine
import dev.wrapkit.engines.pure.text.FindAndReplaceEngine
import dev.wrapkit.engines.pure.text.InvisibleCharCleanerEngine
import dev.wrapkit.engines.pure.text.MarkdownPreviewEngine
import dev.wrapkit.engines.pure.text.MorseNatoCodecEngine
import dev.wrapkit.engines.pure.text.RegexEntityExtractorEngine
import dev.wrapkit.engines.pure.text.SlugifyTextEngine
import dev.wrapkit.engines.pure.text.SortDedupLinesEngine
import dev.wrapkit.engines.pure.text.TextCleanerEngine
import dev.wrapkit.engines.pure.text.TextDiffEngine
import dev.wrapkit.engines.pure.text.TextSimilarityEngine
import dev.wrapkit.engines.pure.text.WordCounterEngine
import dev.wrapkit.engines.pure.utilities.AgeMilestoneCalcEngine
import dev.wrapkit.engines.pure.utilities.BmiHealthMetricsEngine
import dev.wrapkit.engines.pure.utilities.DateDiffWorkdaysEngine
import dev.wrapkit.engines.pure.utilities.DpiAspectRatioEngine
import dev.wrapkit.engines.pure.utilities.PercentageCalculatorEngine
import dev.wrapkit.engines.pure.utilities.QrCodeGeneratorEngine
import dev.wrapkit.engines.pure.utilities.RandomDicePickerEngine
import dev.wrapkit.engines.pure.utilities.RomanNumeralCodecEngine
import dev.wrapkit.engines.pure.utilities.TimezonePlannerEngine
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
        // Design (8)
        ColorAndContrastEngine(),
        CssGradientEngine(),
        SvgSanitizerEngine(),
        TypeScaleGeneratorEngine(),
        ColorShadesPaletteEngine(),
        TactileBoxShadowTokensEngine(),
        BezierSpringEasingEngine(),
        SvgPathInspectorEngine(),
        // Utilities (10)
        UnitConverterEngine(),
        PercentageCalculatorEngine(),
        QrCodeGeneratorEngine(),
        DateDiffWorkdaysEngine(),
        TimezonePlannerEngine(),
        DpiAspectRatioEngine(),
        BmiHealthMetricsEngine(),
        AgeMilestoneCalcEngine(),
        RandomDicePickerEngine(),
        RomanNumeralCodecEngine(),
        // Wave 1 Developer (9)
        CronExplainerEngine(),
        CidrSubnetEngine(),
        ChmodCalculatorEngine(),
        EnvIniTomlConverterEngine(),
        CurlParserEngine(),
        HttpStatusMimeRefEngine(),
        NumberBaseAsciiEngine(),
        EscapeUnescapeEngine(),
        JsonMinifySortEngine(),
        // Wave 1 Text (6)
        SlugifyTextEngine(),
        SortDedupLinesEngine(),
        MorseNatoCodecEngine(),
        RegexEntityExtractorEngine(),
        InvisibleCharCleanerEngine(),
        TextSimilarityEngine(),
        // Wave 1 Data (5)
        ListSetOpsEngine(),
        MarkdownTableCsvEngine(),
        SqlInsertFromCsvEngine(),
        CsvFrequencyHistogramEngine(),
        LinearRegressionEngine(),
        // Wave 1 Business (5)
        LoanAmortizationEngine(),
        RoiBreakEvenEngine(),
        FreelanceHourlyRateEngine(),
        OfflineCustomCurrencyEngine(),
        SaasMrrChurnEngine(),
        // Wave 1 Security (2)
        Totp2faInspectorEngine(),
        ShamirSecretShareEngine(),
        // Wave 1 Social (3)
        UtmLinkCleanerEngine(),
        SocialBioFormatterEngine(),
        HashtagDedupManagerEngine(),
        // Wave 1 Media Subtitles (1)
        SubtitleSrtVttEngine(),
    )
}
