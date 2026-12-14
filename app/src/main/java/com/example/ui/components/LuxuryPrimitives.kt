package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LedgerEyebrowStyle
import com.example.ui.theme.LocalLedgerColors

/**
 * Tactile porcelain paper card with precision 1.dp hairline border and whisper-soft depth.
 */
@Composable
fun PaperCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = LocalLedgerColors.current.cardBorder,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shadowElev = if (LocalLedgerColors.current.isDark) 0.dp else 1.5.dp
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = shape,
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = shadowElev,
            modifier = modifier,
        ) {
            Column(content = content)
        }
    } else {
        Surface(
            shape = shape,
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = shadowElev,
            modifier = modifier,
        ) {
            Column(content = content)
        }
    }
}

/**
 * Signature bespoke private-banking hero card:
 * Deep lacquer jade gradient + organic champagne-gold orbital guilloché arcs + top-right silk bloom + crisp inner bevel.
 */
@Composable
fun EditorialHeroCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 28.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val semanticColors = LocalLedgerColors.current
    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (semanticColors.isDark) 6.dp else 14.dp,
                shape = shape,
                ambientColor = semanticColors.heroEnd.copy(alpha = 0.45f),
                spotColor = semanticColors.heroEnd.copy(alpha = 0.45f),
            )
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        semanticColors.heroStart,
                        semanticColors.heroMid,
                        semanticColors.heroEnd,
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(900f, 900f),
                )
            )
            .drawBehind {
                // Soft emerald silk bloom at top-right
                val glowCenter = Offset(size.width * 0.92f, size.height * 0.08f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            semanticColors.heroGlow.copy(alpha = 0.34f),
                            Color.Transparent,
                        ),
                        center = glowCenter,
                        radius = size.width * 0.62f,
                    ),
                    center = glowCenter,
                    radius = size.width * 0.62f,
                )

                // Warm champagne glint at bottom-left
                val warmCenter = Offset(size.width * 0.08f, size.height * 1.05f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            semanticColors.heroGoldLine.copy(alpha = 0.12f),
                            Color.Transparent,
                        ),
                        center = warmCenter,
                        radius = size.width * 0.48f,
                    ),
                    center = warmCenter,
                    radius = size.width * 0.48f,
                )

                // Architectural champagne-gold guilloché concentric arcs
                val arcOrigin = Offset(size.width * 0.96f, size.height * 0.14f)
                val goldStroke = semanticColors.heroGoldLine
                drawCircle(
                    color = goldStroke.copy(alpha = 0.16f),
                    radius = size.width * 0.36f,
                    center = arcOrigin,
                    style = Stroke(width = 0.9.dp.toPx()),
                )
                drawCircle(
                    color = goldStroke.copy(alpha = 0.10f),
                    radius = size.width * 0.50f,
                    center = arcOrigin,
                    style = Stroke(width = 0.75.dp.toPx()),
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.06f),
                    radius = size.width * 0.65f,
                    center = arcOrigin,
                    style = Stroke(width = 0.65.dp.toPx()),
                )
            }
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.24f),
                        semanticColors.heroGoldLine.copy(alpha = 0.26f),
                        Color.White.copy(alpha = 0.05f),
                    )
                ),
                shape = shape,
            )
            .padding(22.dp),
        content = content,
    )
}

/**
 * Split financial typography: refined smaller currency symbol, bold tabular integer, and delicate muted fractional cents.
 */
@Composable
fun SplitAmountText(
    formattedAmount: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    fractionalAlpha: Float = 0.66f,
    symbolScale: Float = 0.66f,
    fractionalScale: Float = 0.68f,
) {
    val annotated = buildAnnotatedString {
        val yenIndex = formattedAmount.indexOf('¥')
        val dotIndex = formattedAmount.lastIndexOf('.')

        val baseSize = style.fontSize
        val prefixPart = if (yenIndex >= 0) formattedAmount.substring(0, yenIndex + 1) else ""
        val remainder = if (yenIndex >= 0) formattedAmount.substring(yenIndex + 1) else formattedAmount
        val dotInRemainder = if (dotIndex >= 0) remainder.lastIndexOf('.') else -1

        val intPart = if (dotInRemainder >= 0) remainder.substring(0, dotInRemainder) else remainder
        val fracPart = if (dotInRemainder >= 0) remainder.substring(dotInRemainder) else ""

        if (prefixPart.isNotEmpty()) {
            withStyle(
                SpanStyle(
                    fontSize = (baseSize.value * symbolScale).sp,
                    fontWeight = FontWeight.Medium,
                    color = color.copy(alpha = 0.82f),
                )
            ) {
                append(prefixPart)
            }
        }
        withStyle(
            SpanStyle(
                fontSize = baseSize,
                fontWeight = style.fontWeight,
                color = color,
            )
        ) {
            append(intPart)
        }
        if (fracPart.isNotEmpty()) {
            withStyle(
                SpanStyle(
                    fontSize = (baseSize.value * fractionalScale).sp,
                    fontWeight = FontWeight.Medium,
                    color = color.copy(alpha = fractionalAlpha),
                )
            ) {
                append(fracPart)
            }
        }
    }

    Text(
        text = annotated,
        style = style,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/**
 * Refined squircle category/account emblem with soft tinted wash & crisp inner border.
 */
@Composable
fun SquircleIconBadge(
    icon: ImageVector,
    tint: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 21.dp,
    cornerRadius: Dp = 14.dp,
    filled: Boolean = false,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val bgColor = if (filled) tint else tint.copy(alpha = 0.12f)
    val borderColor = if (filled) tint.copy(alpha = 0.35f) else tint.copy(alpha = 0.22f)
    val iconColor = if (filled) Color.White else tint

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(bgColor)
            .border(0.8.dp, borderColor, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconColor,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Smooth spring-animated rounded capsule bar without M3's default stop dots.
 */
@Composable
fun LuxuryProgressBar(
    progress: Float,
    color: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
    secondaryColor: Color? = null,
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "luxury_progress",
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
    ) {
        val radius = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(
            color = trackColor,
            size = size,
            cornerRadius = radius,
        )
        if (animatedProgress > 0.004f) {
            val fillWidth = (size.width * animatedProgress).coerceAtLeast(size.height)
            val fillBrush = Brush.horizontalGradient(
                colors = listOf(
                    color,
                    secondaryColor ?: color.copy(alpha = 0.84f),
                )
            )
            drawRoundRect(
                brush = fillBrush,
                size = Size(fillWidth, size.height),
                cornerRadius = radius,
            )
        }
    }
}

/**
 * Editorial section header with optional monospace eyebrow + title + trailing action.
 */
@Composable
fun EditorialSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (eyebrow != null) {
                Text(
                    text = eyebrow.uppercase(),
                    style = LedgerEyebrowStyle,
                    color = LocalLedgerColors.current.goldAccent,
                )
                Spacer(modifier = Modifier.height(2.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        if (trailing != null) {
            trailing()
        }
    }
}

/**
 * Tactile segmented pill toggle with crisp active surface and hairline framing.
 */
@Composable
fun <T> EditorialSegmentedToggle(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalLedgerColors.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, semanticColors.cardBorder),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEach { (item, label) ->
                val isSelected = item == selected
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "seg_bg",
                )
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "seg_text",
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = bgColor,
                    shadowElevation = if (isSelected && !semanticColors.isDark) 1.5.dp else 0.dp,
                    border = if (isSelected) BorderStroke(0.75.dp, semanticColors.cardBorder) else null,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(item) }
                        .testTag("${testTagPrefix}_${item.toString().lowercase()}"),
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = textColor,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Subtle warm top ambient wash behind all screens so warm linen paper has natural depth.
 */
@Composable
fun AmbientAtelierBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val semanticColors = LocalLedgerColors.current
    val bgColor = MaterialTheme.colorScheme.background

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            semanticColors.ambientWash.copy(alpha = 0.65f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.5f, -size.height * 0.05f),
                        radius = size.width * 0.95f,
                    ),
                    center = Offset(size.width * 0.5f, -size.height * 0.05f),
                    radius = size.width * 0.95f,
                )
            },
        content = content,
    )
}
