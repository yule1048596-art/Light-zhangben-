package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.LedgerFormatters
import com.example.ui.theme.tabular
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiCounterText
import ui.feice.mochi.effect.elastic.mochiPressDeform
import ui.feice.mochi.effect.glow.mochiPressGlow
import ui.feice.mochi.effect.glow.rememberMochiGlowState
import ui.feice.mochi.icons.MochiIconStyle
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.emphasized

/** G2 continuous-corner squircle icon tile using Lucide icons and theme containers. */
@Composable
fun LedgerIconBadge(
    iconName: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    cornerRadius: Dp = (size * 0.28f),
    contentDescription: String? = null,
) {
    val cs = MochiTheme.colorScheme
    val container by animateColorAsState(
        targetValue = if (selected) cs.primary else MochiDefaults.fill(),
        label = "badge_container",
    )
    val content by animateColorAsState(
        targetValue = if (selected) cs.onPrimary else cs.onSurface,
        label = "badge_content",
    )
    Box(
        modifier = modifier
            .size(size)
            .background(container, MochiRoundedRectangle(cornerRadius)),
        contentAlignment = Alignment.Center,
    ) {
        MochiLucideIcon(
            name = iconName,
            style = if (selected) MochiIconStyle.Filled else MochiIconStyle.Outline,
            tint = content,
            size = iconSize,
            contentDescription = contentDescription,
        )
    }
}

/** Rolling tabular currency readout powered by MochiCounterText. */
@Composable
fun LedgerAmountCounter(
    cents: Long,
    modifier: Modifier = Modifier,
    showSign: Boolean = false,
    style: TextStyle = MochiTheme.textStyles.displaySmall,
    color: Color = MochiTheme.colorScheme.onSurface,
) {
    MochiCounterText(
        value = cents,
        modifier = modifier,
        color = color,
        style = style.tabular(),
        format = { LedgerFormatters.formatYuan(it, showSign = showSign) },
    )
}

/** Tappable category / icon grid tile with Mochi press deformation and fingertip glow. */
@Composable
fun LedgerIconTile(
    iconName: String,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null,
) {
    val cs = MochiTheme.colorScheme
    val shape = MochiTheme.shapes.large
    val glow = rememberMochiGlowState()
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .mochiPressDeform()
            .mochiPressGlow(glow, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 6.dp, horizontal = 2.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    ) {
        LedgerIconBadge(
            iconName = iconName,
            selected = selected,
            size = 44.dp,
            iconSize = 20.dp,
            cornerRadius = 14.dp,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = if (selected) MochiTheme.textStyles.footnote.emphasized() else MochiTheme.textStyles.footnote,
            color = if (selected) cs.onSurface else cs.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
