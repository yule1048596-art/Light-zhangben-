package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.HeatmapDayCell
import com.example.data.LedgerFormatters
import com.example.data.SpendingHeatmapData
import com.example.data.TransactionType
import com.example.ui.theme.tabular
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.Text
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.emphasized

private val CellSize = 13.dp
private val CellGap = 3.5.dp
private val CellStep = CellSize + CellGap
private val CellCorner = 3.5.dp
private val MonthHeaderHeight = 18.dp
private val MonthHeaderGap = 6.dp
private val WeekdayRailWidth = 20.dp

private val WeekDayFullNames = arrayOf("周日", "周一", "周二", "周三", "周四", "周五", "周六")

private val ExpenseRampLight = listOf(
    Color(0xFFF0EFEA),
    Color(0xFFF6E3DA),
    Color(0xFFECBDA7),
    Color(0xFFDE8A68),
    Color(0xFFCC5A38),
)

private val ExpenseRampDark = listOf(
    Color(0xFF24262E),
    Color(0xFF4A2B24),
    Color(0xFF7A3E30),
    Color(0xFFB55A40),
    Color(0xFFE87956),
)

private val IncomeRampLight = listOf(
    Color(0xFFF0EFEA),
    Color(0xFFDBF2E7),
    Color(0xFF9CD9BD),
    Color(0xFF54B68C),
    Color(0xFF1E845C),
)

private val IncomeRampDark = listOf(
    Color(0xFF24262E),
    Color(0xFF1D3C30),
    Color(0xFF2A614B),
    Color(0xFF3B906E),
    Color(0xFF4CC796),
)

@Composable
fun SpendingHeatmapContent(
    data: SpendingHeatmapData,
    flowType: TransactionType = TransactionType.EXPENSE,
    scrollToEndInitially: Boolean = true,
    onJumpToDay: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val cs = MochiTheme.colorScheme
    val isIncome = flowType == TransactionType.INCOME
    val palette = remember(cs.isDark, isIncome) {
        when {
            isIncome && cs.isDark -> IncomeRampDark
            isIncome -> IncomeRampLight
            cs.isDark -> ExpenseRampDark
            else -> ExpenseRampLight
        }
    }
    var selectedCell by remember(data) { mutableStateOf<HeatmapDayCell?>(null) }
    val scrollState = rememberScrollState()
    LaunchedEffect(data, scrollToEndInitially) {
        scrollState.scrollTo(if (scrollToEndInitially) scrollState.maxValue else 0)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("spending_heatmap_card"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HeatmapMatrixRow(
            data = data,
            palette = palette,
            selectedCell = selectedCell,
            scrollState = scrollState,
            onToggleCell = { hit ->
                selectedCell = if (hit != null && hit.dayKey == selectedCell?.dayKey) null else hit
            },
        )
        HeatmapFooterRow(
            data = data,
            selectedCell = selectedCell,
            isIncome = isIncome,
            palette = palette,
            onJumpToDay = onJumpToDay,
        )
    }
}

@Composable
private fun HeatmapMatrixRow(
    data: SpendingHeatmapData,
    palette: List<Color>,
    selectedCell: HeatmapDayCell?,
    scrollState: androidx.compose.foundation.ScrollState,
    onToggleCell: (HeatmapDayCell?) -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val weekCount = data.weeks.size.coerceAtLeast(1)
    val gridWidth = CellStep * weekCount - CellGap
    val gridHeight = CellStep * 7 - CellGap
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val stepPx = with(density) { CellStep.toPx() }
    val cellPx = with(density) { CellSize.toPx() }
    val ringPadDp = 2.dp
    val ringPadPx = with(density) { ringPadDp.toPx() }
    val cellOutline = remember(cellPx, density, layoutDirection) {
        MochiRoundedRectangle(CellCorner).createOutline(Size(cellPx, cellPx), layoutDirection, density)
    }
    val todayOutline = remember(cellPx, density, layoutDirection) {
        MochiRoundedRectangle(CellCorner).createOutline(Size(cellPx - 1.5f, cellPx - 1.5f), layoutDirection, density)
    }
    val selectedOutline = remember(cellPx, density, layoutDirection) {
        MochiRoundedRectangle(CellCorner + 1.dp).createOutline(Size(cellPx + 3f, cellPx + 3f), layoutDirection, density)
    }
    val ringColor = cs.onSurface
    val todayRingColor = palette[3]

    Row(modifier = Modifier.fillMaxWidth()) {
        WeekdayRail(modifier = Modifier.padding(top = MonthHeaderHeight + MonthHeaderGap + ringPadDp))
        Spacer(modifier = Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(scrollState),
        ) {
            Column(modifier = Modifier.width(gridWidth + ringPadDp * 2 + 8.dp)) {
                Box(modifier = Modifier.fillMaxWidth().height(MonthHeaderHeight)) {
                    data.monthLabels.forEach { ml ->
                        Text(
                            text = ml.label,
                            style = MochiTheme.textStyles.labelSmall.tabular(),
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.offset(x = ringPadDp + CellStep * ml.weekIndex),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(MonthHeaderGap))
                Canvas(
                    modifier = Modifier
                        .width(gridWidth + ringPadDp * 2)
                        .height(gridHeight + ringPadDp * 2)
                        .pointerInput(data, stepPx, ringPadPx) {
                            detectTapGestures { offset ->
                                val col = ((offset.x - ringPadPx) / stepPx).toInt()
                                val row = ((offset.y - ringPadPx) / stepPx).toInt()
                                onToggleCell(data.weeks.getOrNull(col)?.getOrNull(row))
                            }
                        },
                ) {
                    data.weeks.forEachIndexed { col, week ->
                        val x = ringPadPx + col * stepPx
                        week.forEachIndexed { row, cell ->
                            if (cell != null) {
                                val y = ringPadPx + row * stepPx
                                translate(x, y) {
                                    drawOutline(outline = cellOutline, color = palette[cell.level.coerceIn(0, 4)])
                                }
                                if (cell.isToday && selectedCell?.dayKey != cell.dayKey && cell.level == 0) {
                                    translate(x + 0.75f, y + 0.75f) {
                                        drawOutline(outline = todayOutline, color = todayRingColor, style = Stroke(width = 1.5f))
                                    }
                                }
                                if (selectedCell?.dayKey == cell.dayKey) {
                                    translate(x - 1.5f, y - 1.5f) {
                                        drawOutline(outline = selectedOutline, color = ringColor, style = Stroke(width = 2.2f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekdayRail(modifier: Modifier = Modifier) {
    val cs = MochiTheme.colorScheme
    Column(
        modifier = modifier.width(WeekdayRailWidth),
        verticalArrangement = Arrangement.spacedBy(CellGap),
    ) {
        for (row in 0..6) {
            val label = when (row) {
                1 -> "一"
                3 -> "三"
                5 -> "五"
                else -> ""
            }
            Box(
                modifier = Modifier.width(WeekdayRailWidth).height(CellSize),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (label.isNotEmpty()) {
                    Text(
                        text = label,
                        style = MochiTheme.textStyles.labelSmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun HeatmapFooterRow(
    data: SpendingHeatmapData,
    selectedCell: HeatmapDayCell?,
    isIncome: Boolean,
    palette: List<Color>,
    onJumpToDay: ((String) -> Unit)?,
) {
    val cs = MochiTheme.colorScheme
    val flowWord = if (isIncome) "收入" else "支出"

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selectedCell != null) {
            val weekName = WeekDayFullNames[selectedCell.dayOfWeekSun0.coerceIn(0, 6)]
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${selectedCell.month}月${selectedCell.dayOfMonth}日 $weekName",
                    style = MochiTheme.textStyles.footnote,
                    color = cs.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = if (selectedCell.amountCents > 0L) {
                            LedgerFormatters.formatYuan(selectedCell.amountCents)
                        } else {
                            "无${flowWord}"
                        },
                        style = MochiTheme.textStyles.subhead.emphasized().tabular(),
                        color = cs.onSurface,
                    )
                    if (selectedCell.recordCount > 0) {
                        Text(
                            text = "${selectedCell.recordCount} 笔",
                            style = MochiTheme.textStyles.footnote.tabular(),
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
            }
            if (onJumpToDay != null) {
                MochiChip(
                    label = "查看当日",
                    selected = false,
                    onClick = { onJumpToDay(selectedCell.dayKey) },
                    modifier = Modifier.testTag("heatmap_jump_day_chip"),
                )
            }
        } else {
            val summaryText = if (data.activeDaysCount > 0) {
                "共 ${data.activeDaysCount} 天有${flowWord}"
            } else {
                "暂无每日${flowWord}记录"
            }
            Text(
                text = summaryText,
                style = MochiTheme.textStyles.footnote.tabular(),
                color = cs.onSurfaceVariant,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("少", style = MochiTheme.textStyles.labelSmall, color = cs.onSurfaceVariant)
                val legendShape = MochiRoundedRectangle(2.5.dp)
                palette.forEach { swatch ->
                    Box(modifier = Modifier.size(10.dp).background(swatch, legendShape))
                }
                Text("多", style = MochiTheme.textStyles.labelSmall, color = cs.onSurfaceVariant)
            }
        }
    }
}
