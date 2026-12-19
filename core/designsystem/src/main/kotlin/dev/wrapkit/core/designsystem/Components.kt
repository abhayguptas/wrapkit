package dev.wrapkit.core.designsystem

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.BusinessCenter
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.wrapkit.core.model.ToolCategory

/**
 * Custom modular bento WrapKit emblem: 4 category-tinted blocks wrapped with a precision
 * diagonal corner fold accent.
 */
@Composable
fun WrapKitLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
) {
    val strokeColor = WrapKitTheme.colors.ink
    val cdLogo = WrapKitTheme.strings.text("cd.logo")
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = cdLogo },
    ) {
        val w = this.size.width
        val h = this.size.height
        val gap = w * 0.08f
        val cell = (w - gap) / 2f
        val radius = CornerRadius(w * 0.12f, w * 0.12f)
        val borderStroke = Stroke(width = (w * 0.06f).coerceAtLeast(2f))

        // Top-left: Cobalt
        drawRoundRect(Color(0xFF4D6FFF), Offset.Zero, Size(cell, cell), radius)
        drawRoundRect(strokeColor, Offset.Zero, Size(cell, cell), radius, style = borderStroke)

        // Bottom-left: Coral
        drawRoundRect(Color(0xFFFF6B5E), Offset(0f, cell + gap), Size(cell, cell), radius)
        drawRoundRect(strokeColor, Offset(0f, cell + gap), Size(cell, cell), radius, style = borderStroke)

        // Bottom-right: Mint
        drawRoundRect(Color(0xFF5CE1A3), Offset(cell + gap, cell + gap), Size(cell, cell), radius)
        drawRoundRect(strokeColor, Offset(cell + gap, cell + gap), Size(cell, cell), radius, style = borderStroke)

        // Top-right: Wrapped folded Amber badge slightly lifted
        val lift = w * 0.04f
        val trTopLeft = Offset(cell + gap + lift * 0.3f, -lift * 0.2f)
        drawRoundRect(Color(0xFFFFD84D), trTopLeft, Size(cell, cell), radius)
        drawRoundRect(strokeColor, trTopLeft, Size(cell, cell), radius, style = borderStroke)

        val foldPath = Path().apply {
            val sx = trTopLeft.x + cell * 0.28f
            val sy = trTopLeft.y + cell * 0.52f
            moveTo(sx, sy)
            lineTo(trTopLeft.x + cell * 0.46f, trTopLeft.y + cell * 0.70f)
            lineTo(trTopLeft.x + cell * 0.76f, trTopLeft.y + cell * 0.32f)
        }
        drawPath(foldPath, color = Color(0xFF14161A), style = Stroke(width = (w * 0.06f).coerceAtLeast(1.8f), cap = StrokeCap.Round))
    }
}

/**
 * Tactile studio card with crisp 1.5dp ink border and responsive spring feedback.
 */
@Composable
fun TactileCard(
    modifier: Modifier = Modifier,
    containerColor: Color = WrapKitTheme.colors.surface,
    borderColor: Color = WrapKitTheme.colors.stroke,
    cornerRadius: Dp = 14.dp,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (isPressed && onClick != null) 0.975f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "tactileCardScale",
    )

    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onClick()
                        },
                    )
                } else {
                    Modifier
                },
            ),
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.5.dp, borderColor),
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

/**
 * Hero diagonal-striped yellow drop container inspired by the studio workspace card.
 */
@Composable
fun TactileHeroDropSurface(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = WrapKitTheme.colors
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.heroYellow)
            .drawBehind {
                val stripeColor = colors.heroYellowDeep.copy(alpha = 0.55f)
                val step = 28.dp.toPx()
                val stroke = 10.dp.toPx()
                var x = -size.height
                while (x < size.width + size.height) {
                    drawLine(
                        color = stripeColor,
                        start = Offset(x, size.height),
                        end = Offset(x + size.height, 0f),
                        strokeWidth = stroke,
                    )
                    x += step
                }
            }
            .border(1.75.dp, Color(0xFF14161A), shape)
            .padding(18.dp),
    ) {
        Column(content = content)
    }
}

@Composable
fun TactileButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = WrapKitTheme.colors.ink,
    contentColor: Color = WrapKitTheme.colors.paper,
    borderColor: Color = WrapKitTheme.colors.stroke,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(10.dp)
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(shape)
            .clickable(enabled = enabled, role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        shape = shape,
        color = if (enabled) containerColor else containerColor.copy(alpha = 0.45f),
        border = BorderStroke(1.5.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = label,
                style = WrapKitTheme.typography.titleMedium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun CategoryTileIcon(
    category: ToolCategory,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
) {
    val shape = RoundedCornerShape(9.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(category.accentColor())
            .border(1.5.dp, WrapKitTheme.colors.stroke, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = category.iconVector(),
            contentDescription = WrapKitTheme.strings.categoryTitle(category),
            tint = category.onAccentInk(),
            modifier = Modifier.size(size * 0.56f),
        )
    }
}

@Composable
fun NetworkIsolationPill(
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = WrapKitTheme.colors
    val shape = RoundedCornerShape(999.dp)
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 32.dp)
            .clip(shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                },
            ),
        shape = shape,
        color = colors.surface,
        border = BorderStroke(1.25.dp, colors.stroke),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(colors.emerald),
            )
            Text(
                text = WrapKitTheme.strings.text("pill.local_zero_uploads"),
                style = WrapKitTheme.typography.monoTag,
                color = colors.ink,
                maxLines = 1,
            )
        }
    }
}

/**
 * Tactile single-line search bar matching Kinetic Studio borders without Material OutlinedTextField bloat.
 */
@Composable
fun WrapKitSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSearch: (() -> Unit)? = null,
) {
    val colors = WrapKitTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(12.dp)

    Surface(
        modifier = modifier.height(50.dp),
        shape = shape,
        color = colors.field,
        border = BorderStroke(1.5.dp, if (focused) colors.accent else colors.stroke),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = if (focused) colors.accent else colors.inkMuted,
                modifier = Modifier.size(20.dp),
            )
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                interactionSource = interactionSource,
                textStyle = WrapKitTheme.typography.bodyMedium.copy(color = colors.ink),
                cursorBrush = SolidColor(colors.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() }),
                modifier = Modifier.weight(1f),
                decorationBox = { innerTextField ->
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (value.isEmpty()) {
                            Text(
                                text = placeholder,
                                style = WrapKitTheme.typography.bodyMedium,
                                color = colors.inkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        innerTextField()
                    }
                },
            )
            if (value.isNotEmpty()) {
                IconButton(
                    onClick = { onValueChange("") },
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = WrapKitTheme.strings.text("cd.clear_search"),
                        tint = colors.inkMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

/**
 * Custom Kinetic Tactile Studio layover dialog card replacing generic Material AlertDialog.
 */
@Composable
fun WrapKitOverlayDialog(
    eyebrow: String,
    title: String,
    icon: ImageVector,
    iconContainerColor: Color = WrapKitTheme.colors.paperSecondary,
    iconTint: Color = WrapKitTheme.colors.ink,
    onDismiss: () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = WrapKitTheme.colors
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        TactileCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 420.dp),
            containerColor = colors.surface,
            borderColor = colors.stroke,
            cornerRadius = 18.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(iconContainerColor)
                        .border(1.5.dp, colors.stroke, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(eyebrow, style = WrapKitTheme.typography.monoTag, color = colors.inkMuted)
                    Text(title, style = WrapKitTheme.typography.titleLarge, color = colors.ink)
                }
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = colors.paperSecondary,
                        border = BorderStroke(1.25.dp, colors.stroke),
                        modifier = Modifier.size(34.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Close, contentDescription = WrapKitTheme.strings.text("search.close"), tint = colors.ink, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(thickness = 1.dp, color = colors.strokeSoft)
            Spacer(Modifier.height(14.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp), content = content)

            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                content = actions,
            )
        }
    }
}

@Composable
fun WrapKitSheetDragHandle() {
    val colors = WrapKitTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(42.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(colors.stroke),
        )
    }
}

@Composable
fun TagPill(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = WrapKitTheme.colors.paperSecondary,
    textColor: Color = WrapKitTheme.colors.inkSecondary,
) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(containerColor)
            .border(1.dp, WrapKitTheme.colors.strokeSoft, shape)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            style = WrapKitTheme.typography.monoTag,
            color = textColor,
            maxLines = 1,
        )
    }
}

fun ToolCategory.iconVector(): ImageVector = when (this) {
    ToolCategory.IMAGES -> Icons.Rounded.Image
    ToolCategory.PDF -> Icons.Rounded.Description
    ToolCategory.DATA -> Icons.Rounded.TableChart
    ToolCategory.DEVELOPER -> Icons.Rounded.Code
    ToolCategory.TEXT -> Icons.Rounded.TextFields
    ToolCategory.DESIGN -> Icons.Rounded.Palette
    ToolCategory.FILES -> Icons.Rounded.FolderOpen
    ToolCategory.UTILITIES -> Icons.Rounded.Build
    ToolCategory.BUSINESS -> Icons.Rounded.BusinessCenter
    ToolCategory.SOCIAL -> Icons.Rounded.Share
    ToolCategory.SECURITY -> Icons.Rounded.Security
    ToolCategory.MEDIA -> Icons.Rounded.PermMedia
}
