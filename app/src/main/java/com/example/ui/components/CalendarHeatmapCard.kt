package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.LedgerFormatters
import com.example.ui.CalendarDayCellData
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.tabular
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.elastic.mochiPressDeform
import ui.feice.mochi.effect.glow.mochiPressGlow
import ui.feice.mochi.effect.glow.rememberMochiGlowState
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.emphasized

private val WeekDayLabels = listOf("一", "二", "三", "四", "五", "六", "日")

@Composable
fun CalendarHeatmapCard(
    cells: List<CalendarDayCellData>,
    selectedDayKey: String?,
    onSelectDay: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MochiTheme.colorScheme
    val semantic = LocalLedgerColors.current

    MochiListCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                WeekDayLabels.forEach { label ->
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            style = MochiTheme.textStyles.footnote,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
            }
            cells.chunked(7).forEach { week ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    week.forEach { cell ->
                        val dayKey = cell.slot.dayKey
                        val dayNum = cell.slot.dayOfMonth
                        if (dayKey == null || dayNum == null) {
                            Spacer(modifier = Modifier.weight(1f).height(46.dp))
                        } else {
                            val selected = dayKey == selectedDayKey
                            val cellShape = MochiRoundedRectangle(10.dp)
                            val targetBgColor = when {
                                selected -> cs.primary
                                cell.expenseCents > 0L -> cs.primary.copy(
                                    alpha = (0.08f + cell.heatIntensity * 0.22f).coerceIn(0.08f, 0.30f),
                                )
                                cell.incomeCents > 0L -> semantic.income.copy(alpha = 0.12f)
                                else -> Color.Transparent
                            }
                            val targetNumColor = when {
                                selected -> cs.onPrimary
                                cell.slot.isToday -> cs.primary
                                else -> cs.onSurface
                            }
                            val targetSubColor = when {
                                selected -> cs.onPrimary.copy(alpha = 0.85f)
                                cell.expenseCents > 0L -> semantic.expense
                                cell.incomeCents > 0L -> semantic.income
                                else -> cs.onSurfaceVariant
                            }
                            val colorSpec = remember { tween<Color>(durationMillis = 180) }
                            val bgColor by animateColorAsState(
                                targetValue = targetBgColor,
                                animationSpec = colorSpec,
                                label = "cal_cell_bg",
                            )
                            val numColor by animateColorAsState(
                                targetValue = targetNumColor,
                                animationSpec = colorSpec,
                                label = "cal_cell_num",
                            )
                            val subColor by animateColorAsState(
                                targetValue = targetSubColor,
                                animationSpec = colorSpec,
                                label = "cal_cell_sub",
                            )
                            val glow = rememberMochiGlowState()
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .mochiPressDeform()
                                    .background(bgColor, cellShape)
                                    .mochiPressGlow(glow, cellShape)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) { onSelectDay(dayKey) }
                                    .testTag("calendar_day_$dayKey"),
                            ) {
                                Text(
                                    text = "$dayNum",
                                    style = (if (selected || cell.slot.isToday) MochiTheme.textStyles.subhead.emphasized() else MochiTheme.textStyles.subhead).tabular(),
                                    color = numColor,
                                )
                                val tileLabel = when {
                                    cell.expenseCents > 0L -> "-${LedgerFormatters.formatShortTileYuan(cell.expenseCents)}"
                                    cell.incomeCents > 0L -> "+${LedgerFormatters.formatShortTileYuan(cell.incomeCents)}"
                                    else -> null
                                }
                                if (tileLabel != null) {
                                    Text(tileLabel, style = MochiTheme.textStyles.labelSmall.tabular(), color = subColor, maxLines = 1)
                                } else if (cell.slot.isToday && !selected) {
                                    Box(Modifier.padding(top = 2.dp).size(4.dp).background(cs.primary, CircleShape))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
