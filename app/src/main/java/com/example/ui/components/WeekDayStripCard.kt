package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.WeekStripDay
import com.example.ui.theme.tabular
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.elastic.mochiPressDeform
import ui.feice.mochi.effect.glow.mochiPressGlow
import ui.feice.mochi.effect.glow.rememberMochiGlowState
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.emphasized

@Composable
fun WeekDayStripCard(
    weekDays: List<WeekStripDay>,
    selectedDayKey: String,
    onSelectDay: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (weekDays.isEmpty()) return
    val cs = MochiTheme.colorScheme
    val cellShape = MochiRoundedRectangle(12.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        weekDays.forEach { day ->
            val isSelected = day.dayKey == selectedDayKey
            val bgColor = when {
                isSelected -> cs.primary
                day.isToday -> cs.primary.copy(alpha = if (cs.isDark) 0.20f else 0.11f)
                else -> Color.Transparent
            }
            val weekColor = when {
                isSelected -> cs.onPrimary.copy(alpha = 0.80f)
                day.isToday -> cs.primary
                else -> cs.onSurfaceVariant
            }
            val numColor = when {
                isSelected -> cs.onPrimary
                day.isToday -> cs.primary
                else -> cs.onSurface
            }
            val dotColor = if (isSelected) cs.onPrimary else cs.primary
            val glow = rememberMochiGlowState()

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .weight(1f)
                    .mochiPressDeform()
                    .background(bgColor, cellShape)
                    .mochiPressGlow(glow, cellShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onSelectDay(day.dayKey) }
                    .padding(vertical = 8.dp)
                    .testTag("week_strip_${day.dayKey}"),
            ) {
                Text(
                    text = day.weekLabel,
                    style = MochiTheme.textStyles.labelSmall,
                    color = weekColor,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${day.dayOfMonth}",
                    style = (if (isSelected || day.isToday) MochiTheme.textStyles.body.emphasized() else MochiTheme.textStyles.body).tabular(),
                    color = numColor,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .background(if (day.recordCount > 0) dotColor else Color.Transparent, CircleShape),
                )
            }
        }
    }
}
