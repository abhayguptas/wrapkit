package dev.wrapkit.android

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.wrapkit.core.designsystem.CategoryTileIcon
import dev.wrapkit.core.designsystem.TactileButton
import dev.wrapkit.core.designsystem.TactileCard
import dev.wrapkit.core.designsystem.TagPill
import dev.wrapkit.core.designsystem.WrapKitLogoMark
import dev.wrapkit.core.designsystem.WrapKitTheme
import dev.wrapkit.core.designsystem.WrapKitWindowWidthClass
import dev.wrapkit.core.i18n.LanguageCatalog
import dev.wrapkit.core.model.NumeralMode
import dev.wrapkit.core.model.ThemeMode
import dev.wrapkit.core.model.ToolCategory
import dev.wrapkit.core.model.UserPreferences
import dev.wrapkit.core.security.BiometricGate
import kotlinx.coroutines.launch

/**
 * Tactile Apple-inspired interactive card onboarding flow with live instant-preview language &
 * regional numeral selection, privacy shield visualization, and appearance configuration.
 */
@Suppress("LongMethod")
@Composable
fun WrapKitOnboardingStudio(
    preferences: UserPreferences,
    biometricAvailability: BiometricGate.Availability,
    widthClass: WrapKitWindowWidthClass,
    onSelectLanguage: (String) -> Unit,
    onSelectNumeralMode: (NumeralMode) -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onToggleScreenshotShield: (Boolean) -> Unit,
    onToggleBiometricLock: (Boolean) -> Unit,
    onFinishOnboarding: () -> Unit,
) {
    val colors = WrapKitTheme.colors
    val strings = WrapKitTheme.strings
    val haptic = LocalHapticFeedback.current
    val pagerState = rememberPagerState(pageCount = { 4 })
    val scope = rememberCoroutineScope()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.paper)
            .testTag("wrapkit_onboarding_studio"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = if (widthClass == WrapKitWindowWidthClass.COMPACT) 600.dp else 720.dp)
                .padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            // Top bar: Brand + Apple-style expanding capsule page indicator + Skip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WrapKitLogoMark(size = 28.dp)
                    Text(
                        text = strings.text("brand.name"),
                        style = WrapKitTheme.typography.titleMedium,
                        color = colors.ink,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    repeat(4) { idx ->
                        val active = pagerState.currentPage == idx
                        val pillWidth by animateDpAsState(
                            targetValue = if (active) 24.dp else 8.dp,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "onboardDotWidth",
                        )
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(pillWidth)
                                .clip(CircleShape)
                                .background(if (active) colors.ink else colors.strokeSoft),
                        )
                    }
                }

                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onFinishOnboarding()
                    },
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("wrapkit_onboard_skip"),
                ) {
                    Text(
                        text = strings.text("onboard.skip"),
                        style = WrapKitTheme.typography.titleMedium,
                        color = colors.inkMuted,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Smooth Horizontal Card Deck with depth transition
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                pageSpacing = 14.dp,
            ) { page ->
                val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                    .coerceIn(-1f, 1f)
                val absOffset = kotlin.math.abs(pageOffset)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val scale = 1f - 0.04f * absOffset
                            scaleX = scale
                            scaleY = scale
                            alpha = 1f - 0.25f * absOffset
                        },
                ) {
                    when (page) {
                        0 -> LanguageSetupOnboardingCard(
                            activeTag = strings.languageTag,
                            numeralMode = preferences.numeralMode,
                            onSelectLanguage = onSelectLanguage,
                            onSelectNumeralMode = onSelectNumeralMode,
                        )
                        1 -> PrivacyVaultOnboardingCard()
                        2 -> StudiosDeckOnboardingCard()
                        else -> ThemeAndLaunchOnboardingCard(
                            preferences = preferences,
                            biometricAvailability = biometricAvailability,
                            onSelectTheme = onSelectTheme,
                            onToggleScreenshotShield = onToggleScreenshotShield,
                            onToggleBiometricLock = onToggleBiometricLock,
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Tactile Bottom Action Dock
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnimatedVisibility(visible = pagerState.currentPage > 0) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.surface,
                        border = BorderStroke(1.5.dp, colors.stroke),
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                            },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = strings.text("onboard.back"),
                                tint = colors.ink,
                            )
                        }
                    }
                }

                val isLast = pagerState.currentPage == 3
                TactileButton(
                    label = if (isLast) strings.text("onboard.card4.cta") else strings.text("onboard.next"),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (isLast) {
                            onFinishOnboarding()
                        } else {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        }
                    },
                    containerColor = if (isLast) colors.heroYellow else colors.ink,
                    contentColor = if (isLast) Color(0xFF14161A) else colors.paper,
                    borderColor = colors.stroke,
                    leadingIcon = if (isLast) Icons.Rounded.AutoAwesome else Icons.AutoMirrored.Rounded.ArrowForward,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanguageSetupOnboardingCard(
    activeTag: String,
    numeralMode: NumeralMode,
    onSelectLanguage: (String) -> Unit,
    onSelectNumeralMode: (NumeralMode) -> Unit,
) {
    val colors = WrapKitTheme.colors
    val strings = WrapKitTheme.strings
    val haptic = LocalHapticFeedback.current

    TactileCard(
        modifier = Modifier.fillMaxSize(),
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(18.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.heroYellow)
                        .border(1.5.dp, colors.stroke, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Translate, contentDescription = null, tint = Color(0xFF14161A), modifier = Modifier.size(20.dp))
                }
                TagPill(strings.text("onboard.card1.badge"), containerColor = colors.paperSecondary, textColor = colors.ink)
            }

            AnimatedContent(
                targetState = activeTag,
                transitionSpec = { fadeIn(tween(180)).togetherWith(fadeOut(tween(120))) },
                label = "heroGreetingCrossfade",
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = strings.text("onboard.card1.title"),
                        style = WrapKitTheme.typography.displayHero,
                        color = colors.ink,
                    )
                    Text(
                        text = strings.text("onboard.card1.subtitle"),
                        style = WrapKitTheme.typography.bodyMedium,
                        color = colors.inkSecondary,
                    )
                }
            }

            // Large Spatial Language Selection Cards
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LanguageCatalog.activeLanguages.forEach { lang ->
                    val selected = lang.tag == activeTag
                    TactileCard(
                        modifier = Modifier.semantics { this.selected = selected },
                        containerColor = if (selected) colors.heroYellow.copy(alpha = if (colors.isDark) 0.16f else 0.34f) else colors.paperSecondary,
                        borderColor = if (selected) colors.stroke else colors.strokeSoft,
                        cornerRadius = 16.dp,
                        contentPadding = PaddingValues(14.dp),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectLanguage(lang.tag)
                        },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = lang.nativeName,
                                        style = WrapKitTheme.typography.titleLarge,
                                        color = colors.ink,
                                    )
                                    TagPill(lang.regionBadge)
                                }
                                Text(
                                    text = "${lang.englishName} · ${lang.samplePreview}",
                                    style = WrapKitTheme.typography.bodySmall,
                                    color = colors.inkSecondary,
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = strings.text("cd.selected"),
                                    tint = colors.emerald,
                                    modifier = Modifier.size(24.dp),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .border(1.5.dp, colors.strokeSoft, CircleShape),
                                )
                            }
                        }
                    }
                }
            }

            // Interactive Number Formatting Pill Strip when Hindi is active
            AnimatedVisibility(visible = activeTag == "hi") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.text("onboard.card1.numeral_title"),
                        style = WrapKitTheme.typography.labelCaps,
                        color = colors.inkMuted,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val options = listOf(
                            NumeralMode.LATIN_INDIAN to strings.text("settings.numeral.indian"),
                            NumeralMode.NATIVE_SCRIPT to strings.text("settings.numeral.devanagari"),
                            NumeralMode.LATIN_WESTERN to strings.text("settings.numeral.western"),
                        )
                        options.forEach { (mode, label) ->
                            val isSelected = numeralMode == mode || (numeralMode == NumeralMode.AUTO && mode == NumeralMode.LATIN_INDIAN)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) colors.ink else colors.field,
                                border = BorderStroke(1.25.dp, colors.stroke),
                                modifier = Modifier.clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectNumeralMode(mode)
                                },
                            ) {
                                Text(
                                    text = label,
                                    style = WrapKitTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isSelected) colors.paper else colors.ink,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Honest Roadmap Preview Chips for upcoming Indian + Global Scripts
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = strings.text("onboard.card1.roadmap_label"),
                    style = WrapKitTheme.typography.monoTag,
                    color = colors.inkMuted,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LanguageCatalog.roadmapLanguages.take(9).forEach { lang ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colors.field,
                            border = BorderStroke(1.dp, colors.strokeSoft),
                        ) {
                            Text(
                                text = "${lang.nativeName} · ${strings.text("onboard.card1.roadmap_soon")}",
                                style = WrapKitTheme.typography.monoTag,
                                color = colors.inkMuted,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyVaultOnboardingCard() {
    val colors = WrapKitTheme.colors
    val strings = WrapKitTheme.strings
    val pulse = rememberInfiniteTransition(label = "privacyPulse")
    val ringScale by pulse.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
        label = "ringScale",
    )

    TactileCard(
        modifier = Modifier.fillMaxSize(),
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(18.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            TagPill(strings.text("onboard.card2.badge"), containerColor = colors.emeraldSoft, textColor = colors.emerald)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.emeraldSoft)
                    .border(1.5.dp, colors.stroke, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(92.dp)) {
                    drawCircle(
                        color = Color(0xFF215A44).copy(alpha = 0.22f),
                        radius = (size.minDimension / 2f) * ringScale,
                        style = Stroke(width = 3.dp.toPx()),
                    )
                    drawCircle(
                        color = Color(0xFF215A44).copy(alpha = 0.14f),
                        radius = size.minDimension * 0.36f,
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = colors.emerald,
                    modifier = Modifier.size(42.dp),
                )
            }

            Text(
                text = strings.text("onboard.card2.title"),
                style = WrapKitTheme.typography.headlineLarge,
                color = colors.ink,
            )
            Text(
                text = strings.text("onboard.card2.subtitle"),
                style = WrapKitTheme.typography.bodyMedium,
                color = colors.inkSecondary,
            )

            OnboardingFeatureRow(
                icon = Icons.Rounded.Lock,
                tint = colors.emerald,
                container = colors.emeraldSoft,
                title = strings.text("onboard.card2.p1_title"),
                subtitle = strings.text("onboard.card2.p1_sub"),
            )
            OnboardingFeatureRow(
                icon = Icons.Rounded.Security,
                tint = colors.accent,
                container = colors.paperSecondary,
                title = strings.text("onboard.card2.p2_title"),
                subtitle = strings.text("onboard.card2.p2_sub"),
            )
            OnboardingFeatureRow(
                icon = Icons.Rounded.VerifiedUser,
                tint = colors.ink,
                container = colors.paperSecondary,
                title = strings.text("onboard.card2.p3_title"),
                subtitle = strings.text("onboard.card2.p3_sub"),
            )
        }
    }
}

@Composable
private fun StudiosDeckOnboardingCard() {
    val colors = WrapKitTheme.colors
    val strings = WrapKitTheme.strings
    val previewCats = listOf(
        ToolCategory.PDF,
        ToolCategory.IMAGES,
        ToolCategory.DEVELOPER,
        ToolCategory.BUSINESS,
        ToolCategory.MEDIA,
        ToolCategory.SECURITY,
    )

    TactileCard(
        modifier = Modifier.fillMaxSize(),
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(18.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            TagPill(strings.text("onboard.card3.badge"), containerColor = colors.heroYellow, textColor = Color(0xFF14161A))

            Text(
                text = strings.text("onboard.card3.title"),
                style = WrapKitTheme.typography.headlineLarge,
                color = colors.ink,
            )
            Text(
                text = strings.text("onboard.card3.subtitle"),
                style = WrapKitTheme.typography.bodyMedium,
                color = colors.inkSecondary,
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                previewCats.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pair.forEach { cat ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.paperSecondary,
                                border = BorderStroke(1.25.dp, colors.stroke),
                                modifier = Modifier.weight(1f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    CategoryTileIcon(cat, size = 30.dp)
                                    Column {
                                        Text(
                                            text = strings.categoryTitle(cat),
                                            style = WrapKitTheme.typography.titleMedium,
                                            color = colors.ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = strings.categoryDescription(cat),
                                            style = WrapKitTheme.typography.bodySmall,
                                            color = colors.inkMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.field,
                border = BorderStroke(1.25.dp, colors.strokeSoft),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.accent)
                    Text(
                        text = strings.text("onboard.card3.search_hint"),
                        style = WrapKitTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = colors.ink,
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeAndLaunchOnboardingCard(
    preferences: UserPreferences,
    biometricAvailability: BiometricGate.Availability,
    onSelectTheme: (ThemeMode) -> Unit,
    onToggleScreenshotShield: (Boolean) -> Unit,
    onToggleBiometricLock: (Boolean) -> Unit,
) {
    val colors = WrapKitTheme.colors
    val strings = WrapKitTheme.strings
    val haptic = LocalHapticFeedback.current

    TactileCard(
        modifier = Modifier.fillMaxSize(),
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(18.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            TagPill(strings.text("onboard.card4.badge"), containerColor = colors.paperSecondary, textColor = colors.ink)

            Text(
                text = strings.text("onboard.card4.title"),
                style = WrapKitTheme.typography.headlineLarge,
                color = colors.ink,
            )
            Text(
                text = strings.text("onboard.card4.subtitle"),
                style = WrapKitTheme.typography.bodyMedium,
                color = colors.inkSecondary,
            )

            Text(strings.text("settings.section.theme"), style = WrapKitTheme.typography.labelCaps, color = colors.inkMuted)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val themeChoices = listOf(
                    Triple(ThemeMode.LIGHT, strings.text("settings.theme.light"), Color(0xFFF5F2EB)),
                    Triple(ThemeMode.DARK, strings.text("settings.theme.dark"), Color(0xFF171A20)),
                    Triple(ThemeMode.AMOLED, strings.text("settings.theme.amoled"), Color(0xFF000000)),
                    Triple(ThemeMode.SYSTEM, strings.text("settings.theme.system"), colors.heroYellow),
                )
                themeChoices.forEach { (mode, label, swatch) ->
                    val selected = preferences.themeMode == mode
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) colors.ink else colors.paperSecondary,
                        border = BorderStroke(1.5.dp, if (selected) colors.heroYellow else colors.strokeSoft),
                        modifier = Modifier
                            .weight(1f)
                            .semantics { this.selected = selected }
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectTheme(mode)
                            },
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(1.25.dp, colors.stroke, CircleShape),
                            )
                            Text(
                                text = label,
                                style = WrapKitTheme.typography.monoTag,
                                color = if (selected) colors.paper else colors.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            TactileCard(
                containerColor = colors.paperSecondary,
                borderColor = colors.strokeSoft,
                cornerRadius = 14.dp,
                contentPadding = PaddingValues(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(strings.text("settings.flag_secure.title"), style = WrapKitTheme.typography.titleMedium, color = colors.ink)
                        Text(strings.text("settings.flag_secure.sub"), style = WrapKitTheme.typography.bodySmall, color = colors.inkMuted)
                    }
                    Switch(checked = preferences.enforceScreenshotShieldEverywhere, onCheckedChange = onToggleScreenshotShield)
                }

                if (biometricAvailability == BiometricGate.Availability.AVAILABLE) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(strings.text("settings.biometric.title"), style = WrapKitTheme.typography.titleMedium, color = colors.ink)
                            Text(strings.text("settings.biometric.available"), style = WrapKitTheme.typography.bodySmall, color = colors.inkMuted)
                        }
                        Switch(checked = preferences.biometricLockForSensitiveTools, onCheckedChange = onToggleBiometricLock)
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingFeatureRow(
    icon: ImageVector,
    tint: Color,
    container: Color,
    title: String,
    subtitle: String,
) {
    val colors = WrapKitTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(container)
                .border(1.25.dp, colors.stroke, RoundedCornerShape(11.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = WrapKitTheme.typography.titleMedium, color = colors.ink)
            Text(subtitle, style = WrapKitTheme.typography.bodySmall, color = colors.inkMuted)
        }
    }
}
