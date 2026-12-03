package dev.wrapkit.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.wrapkit.core.model.ThemeMode

val LocalWrapKitColors = staticCompositionLocalOf { DaylightPaperColors }
val LocalWrapKitTypography = staticCompositionLocalOf { DefaultWrapKitTypography }

object WrapKitTheme {
    val colors: WrapKitColors
        @Composable get() = LocalWrapKitColors.current

    val typography: WrapKitTypography
        @Composable get() = LocalWrapKitTypography.current
}

/**
 * Full Android 16/17 adaptive width classes avoiding premature cramped split panes at 600dp.
 */
enum class WrapKitWindowWidthClass {
    COMPACT,     // < 600dp
    MEDIUM,      // 600..839dp
    EXPANDED,    // 840..1199dp
    LARGE,       // 1200..1599dp
    EXTRA_LARGE, // >= 1600dp
    ;

    val supportsSideNavigationRail: Boolean
        get() = this != COMPACT

    val supportsDualPaneStudio: Boolean
        get() = this == EXPANDED || this == LARGE || this == EXTRA_LARGE

    companion object {
        fun fromWidthDp(widthDp: Dp): WrapKitWindowWidthClass = when {
            widthDp < 600.dp -> COMPACT
            widthDp < 840.dp -> MEDIUM
            widthDp < 1200.dp -> EXPANDED
            widthDp < 1600.dp -> LARGE
            else -> EXTRA_LARGE
        }
    }
}

@Composable
fun WrapKitTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val colors = when (themeMode) {
        ThemeMode.LIGHT -> DaylightPaperColors
        ThemeMode.DARK -> ObsidianStudioColors
        ThemeMode.AMOLED -> PureAmoledColors
        ThemeMode.SYSTEM -> if (systemDark) ObsidianStudioColors else DaylightPaperColors
    }

    val materialScheme = if (colors.isDark) {
        darkColorScheme(
            primary = colors.accent,
            onPrimary = colors.accentForeground,
            background = colors.paper,
            onBackground = colors.ink,
            surface = colors.surface,
            onSurface = colors.ink,
            surfaceVariant = colors.paperSecondary,
            onSurfaceVariant = colors.inkSecondary,
            error = colors.danger,
            outline = colors.stroke,
        )
    } else {
        lightColorScheme(
            primary = colors.accent,
            onPrimary = colors.accentForeground,
            background = colors.paper,
            onBackground = colors.ink,
            surface = colors.surface,
            onSurface = colors.ink,
            surfaceVariant = colors.paperSecondary,
            onSurfaceVariant = colors.inkSecondary,
            error = colors.danger,
            outline = colors.stroke,
        )
    }

    CompositionLocalProvider(
        LocalWrapKitColors provides colors,
        LocalWrapKitTypography provides DefaultWrapKitTypography,
    ) {
        MaterialTheme(
            colorScheme = materialScheme,
            content = content,
        )
    }
}
