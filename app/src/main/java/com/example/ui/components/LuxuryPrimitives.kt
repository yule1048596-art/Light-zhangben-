package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.LedgerFormatters
import com.example.ui.theme.tabular
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.effect.content.MochiCounterText
import ui.feice.mochi.effect.elastic.mochiPressDeform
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
    val container = if (selected) cs.primary else MochiDefaults.fill()
    val content = if (selected) cs.onPrimary else cs.onSurface
    val shape = remember(cornerRadius) { MochiRoundedRectangle(cornerRadius) }
    Box(
        modifier = modifier
            .size(size)
            .background(container, shape),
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

private class LongHolder(var value: Long)

/**
 * Rolling tabular currency readout powered by MochiCounterText.
 * Keeps sign and '¥' outside the digit slot roller so '¥' never duplicates during digit-width
 * transitions and negative values roll in the true signed numerical direction.
 */
@Composable
fun LedgerAmountCounter(
    cents: Long,
    modifier: Modifier = Modifier,
    showSign: Boolean = false,
    style: TextStyle = MochiTheme.textStyles.displaySmall,
    color: Color = MochiTheme.colorScheme.onSurface,
) {
    val prev = remember { LongHolder(cents) }
    val direction = remember(cents) {
        val d = cents.compareTo(prev.value)
        prev.value = cents
        d
    }
    val signPrefix = when {
        cents < 0L -> "-"
        showSign && cents > 0L -> "+"
        else -> ""
    }
    val tabularStyle = style.tabular()
    val fullLabel = LedgerFormatters.formatYuan(cents, showSign = showSign)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.clearAndSetSemantics { contentDescription = fullLabel },
    ) {
        if (signPrefix.isNotEmpty()) {
            MochiBlurText(text = signPrefix, style = tabularStyle, color = color)
        }
        Text(text = "¥", style = tabularStyle, color = color, maxLines = 1)
        MochiCounterText(
            text = LedgerFormatters.formatUnsignedYuan(cents),
            direction = direction,
            color = color,
            style = tabularStyle,
        )
    }
}

/** Tappable category / icon grid tile with lightweight Mochi press deformation. */
@Composable
fun LedgerIconTile(
    iconName: String,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeSize: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    testTag: String? = null,
) {
    val cs = MochiTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .mochiPressDeform(scale = 0.94f, follow = 0.dp)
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
            size = badgeSize,
            iconSize = iconSize,
            cornerRadius = badgeSize * 0.32f,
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
