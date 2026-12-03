@file:Suppress("MatchingDeclarationName")

package dev.wrapkit.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.wrapkit.core.i18n.LanguageCatalog

@Immutable
data class WrapKitTypography(
    val displayHero: TextStyle,
    val headlineLarge: TextStyle,
    val titleLarge: TextStyle,
    val titleMedium: TextStyle,
    val bodyLarge: TextStyle,
    val bodyMedium: TextStyle,
    val bodySmall: TextStyle,
    val labelCaps: TextStyle,
    val monoStat: TextStyle,
    val monoCode: TextStyle,
    val monoTag: TextStyle,
)

val DefaultWrapKitTypography = WrapKitTypography(
    displayHero = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Black,
        fontSize = 32.sp,
        lineHeight = 35.sp,
        letterSpacing = (-0.9).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 24.sp,
        lineHeight = 29.sp,
        letterSpacing = (-0.5).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.25).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.1).sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 23.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelCaps = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.8.sp,
    ),
    monoStat = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 30.sp,
        fontFeatureSettings = "tnum",
    ),
    monoCode = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
    ),
    monoTag = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.6.sp,
    ),
)

private val INDIC_PLATFORM_STYLE = PlatformTextStyle(includeFontPadding = true)

private val IndicWrapKitTypography = WrapKitTypography(
    displayHero = DefaultWrapKitTypography.displayHero.copy(
        lineHeight = 44.sp,
        letterSpacing = 0.sp,
        platformStyle = INDIC_PLATFORM_STYLE,
    ),
    headlineLarge = DefaultWrapKitTypography.headlineLarge.copy(
        lineHeight = 34.sp,
        letterSpacing = 0.sp,
        platformStyle = INDIC_PLATFORM_STYLE,
    ),
    titleLarge = DefaultWrapKitTypography.titleLarge.copy(
        lineHeight = 27.sp,
        letterSpacing = 0.sp,
        platformStyle = INDIC_PLATFORM_STYLE,
    ),
    titleMedium = DefaultWrapKitTypography.titleMedium.copy(
        lineHeight = 23.sp,
        letterSpacing = 0.sp,
        platformStyle = INDIC_PLATFORM_STYLE,
    ),
    bodyLarge = DefaultWrapKitTypography.bodyLarge.copy(
        lineHeight = 26.sp,
        letterSpacing = 0.sp,
        platformStyle = INDIC_PLATFORM_STYLE,
    ),
    bodyMedium = DefaultWrapKitTypography.bodyMedium.copy(
        lineHeight = 23.sp,
        letterSpacing = 0.sp,
        platformStyle = INDIC_PLATFORM_STYLE,
    ),
    bodySmall = DefaultWrapKitTypography.bodySmall.copy(
        lineHeight = 19.sp,
        letterSpacing = 0.sp,
        platformStyle = INDIC_PLATFORM_STYLE,
    ),
    labelCaps = DefaultWrapKitTypography.labelCaps.copy(
        lineHeight = 17.sp,
        letterSpacing = 0.sp,
        platformStyle = INDIC_PLATFORM_STYLE,
    ),
    monoStat = DefaultWrapKitTypography.monoStat.copy(
        lineHeight = 34.sp,
        platformStyle = INDIC_PLATFORM_STYLE,
    ),
    monoCode = DefaultWrapKitTypography.monoCode.copy(
        lineHeight = 22.sp,
        platformStyle = INDIC_PLATFORM_STYLE,
    ),
    monoTag = DefaultWrapKitTypography.monoTag.copy(
        lineHeight = 16.sp,
        letterSpacing = 0.sp,
        platformStyle = INDIC_PLATFORM_STYLE,
    ),
)

/**
 * Selects script-safe typography preventing Devanagari/Indic matra clipping and conjunct breaking.
 */
fun wrapKitTypographyFor(languageTag: String): WrapKitTypography =
    if (LanguageCatalog.usesComplexIndicMetrics(languageTag)) {
        IndicWrapKitTypography
    } else {
        DefaultWrapKitTypography
    }
