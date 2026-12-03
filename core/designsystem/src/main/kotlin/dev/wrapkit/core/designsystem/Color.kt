@file:Suppress("MatchingDeclarationName")

package dev.wrapkit.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import dev.wrapkit.core.model.ToolCategory

@Immutable
data class WrapKitColors(
    val paper: Color,
    val paperSecondary: Color,
    val surface: Color,
    val surfaceMuted: Color,
    val field: Color,
    val ink: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val stroke: Color,
    val strokeSoft: Color,
    val accent: Color,
    val accentForeground: Color,
    val heroYellow: Color,
    val heroYellowDeep: Color,
    val emerald: Color,
    val emeraldSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val isDark: Boolean,
)

val DaylightPaperColors = WrapKitColors(
    paper = Color(0xFFF5F2EB),
    paperSecondary = Color(0xFFECE7DC),
    surface = Color(0xFFFFFDF9),
    surfaceMuted = Color(0xFFE7E1D4),
    field = Color(0xFFFFFFFF),
    ink = Color(0xFF14161A),
    inkSecondary = Color(0xFF3E3B35),
    inkMuted = Color(0xFF625E55),
    stroke = Color(0xFF14161A),
    strokeSoft = Color(0x2614161A),
    accent = Color(0xFF3554F5),
    accentForeground = Color(0xFFFFFFFF),
    heroYellow = Color(0xFFFFD84D),
    heroYellowDeep = Color(0xFFF3C623),
    emerald = Color(0xFF215A44),
    emeraldSoft = Color(0xFFE8ECE8),
    warning = Color(0xFF8C5A00),
    warningSoft = Color(0xFFF5EEDF),
    danger = Color(0xFFA82C26),
    dangerSoft = Color(0xFFF9ECEB),
    isDark = false,
)

val ObsidianStudioColors = WrapKitColors(
    paper = Color(0xFF111317),
    paperSecondary = Color(0xFF171A20),
    surface = Color(0xFF1C2027),
    surfaceMuted = Color(0xFF262B34),
    field = Color(0xFF0D0F12),
    ink = Color(0xFFF4F1EA),
    inkSecondary = Color(0xFFD4CFC4),
    inkMuted = Color(0xFF9E988D),
    stroke = Color(0xFF383F4C),
    strokeSoft = Color(0x2BF4F1EA),
    accent = Color(0xFF7E97FF),
    accentForeground = Color(0xFF111317),
    heroYellow = Color(0xFFFFD84D),
    heroYellowDeep = Color(0xFFE5BD32),
    emerald = Color(0xFF6F9E86),
    emeraldSoft = Color(0xFF1A211E),
    warning = Color(0xFFD9AE54),
    warningSoft = Color(0xFF242016),
    danger = Color(0xFFC9514B),
    dangerSoft = Color(0xFF241617),
    isDark = true,
)

val PureAmoledColors = ObsidianStudioColors.copy(
    paper = Color(0xFF000000),
    paperSecondary = Color(0xFF090A0D),
    surface = Color(0xFF121418),
    surfaceMuted = Color(0xFF1B1F26),
    field = Color(0xFF060709),
    stroke = Color(0xFF2D333E),
)

fun ToolCategory.accentColor(): Color = Color(accentHex)

fun ToolCategory.onAccentInk(): Color = Color(0xFF111317)
