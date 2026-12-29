package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LedgerDateUtils
import com.example.data.LedgerFormatters
import com.example.ui.LedgerDashboardState
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.tabular
import com.example.widget.LedgerWidgetUpdater
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetScaffold
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListButton
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.mochiListDivider
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.emphasized
import java.util.Calendar

private val PreviewCardShape = MochiRoundedRectangle(22.dp)
private val PreviewTileShape = MochiRoundedRectangle(14.dp)
private val PreviewHeatShape = MochiRoundedRectangle(4.dp)
private val PreviewHeatLight = listOf(Color(0xFFF0EFEA), Color(0xFFF6E3DA), Color(0xFFECBDA7), Color(0xFFDE8A68), Color(0xFFCC5A38))
private val PreviewHeatDark = listOf(Color(0xFF24262E), Color(0xFF4A2B24), Color(0xFF7A3E30), Color(0xFFB55A40), Color(0xFFE87956))

@Composable
fun WidgetGallerySheet(
    state: MochiSheetState,
    dashboardState: LedgerDashboardState,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val monthLabel = remember(dashboardState.selectedMonth) {
        "${dashboardState.selectedMonth.split("-").getOrNull(1)?.toIntOrNull() ?: 1}月支出"
    }
    val todayExpense = remember(dashboardState.dailyGroups) {
        val today = LedgerDateUtils.todayKey()
        dashboardState.dailyGroups.firstOrNull { it.dayKey == today }?.expenseCents ?: 0L
    }
    val sevenDayLevels = remember(dashboardState.rollingHeatmap) {
        val weekChars = arrayOf("日", "一", "二", "三", "四", "五", "六")
        val last7 = dashboardState.rollingHeatmap?.weeks?.flatten()?.filterNotNull().orEmpty().takeLast(7)
        if (last7.size == 7) {
            last7.mapIndexed { idx, cell ->
                (if (idx == 6) "今" else weekChars[cell.dayOfWeekSun0.coerceIn(0, 6)]) to cell.level.coerceIn(0, 4)
            }
        } else {
            val cal = Calendar.getInstance()
            (6 downTo 0).map { offset ->
                val c = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -offset) }
                (if (offset == 0) "今" else weekChars[(c.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]) to 0
            }
        }
    }

    MochiSheet(state = state, onDismiss = onDismiss) {
        MochiSheetScaffold(
            header = {
                MochiSheetHeader(
                    title = "桌面小组件",
                    navigationIcon = {
                        MochiBarIconButton(onClick = { state.hide() }, navId = "widget.leading", contentKey = "close") {
                            MochiLucideIcon("x", optical = false, contentDescription = stringResource(R.string.action_close))
                        }
                    },
                )
            },
        ) {
            MochiListSection(header = "极简概览（2×2）") {
                Box(
                    modifier = Modifier.fillMaxWidth().mochiListDivider(16.dp).padding(vertical = 18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CompactWidgetPreview(monthLabel, dashboardState.monthlyExpenseCents, todayExpense, dashboardState.monthlyRecordCount, dashboardState.monthlyBudgetLimitCents)
                }
                MochiListButton(
                    text = "添加到桌面",
                    centered = true,
                    onClick = {
                        if (!LedgerWidgetUpdater.requestPinWidget(context, wide = false)) onShowMessage("请长按桌面空白处，选择小组件并添加轻账本")
                    },
                    modifier = Modifier.testTag("pin_compact_widget_button"),
                )
            }
            MochiListSection(header = "收支与热力（4×2）") {
                Box(
                    modifier = Modifier.fillMaxWidth().mochiListDivider(16.dp).padding(horizontal = 16.dp, vertical = 18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    WideWidgetPreview(monthLabel, dashboardState.monthlyExpenseCents, todayExpense, dashboardState.monthlyRecordCount, dashboardState.monthlyBudgetLimitCents, sevenDayLevels)
                }
                MochiListButton(
                    text = "添加到桌面",
                    centered = true,
                    onClick = {
                        if (!LedgerWidgetUpdater.requestPinWidget(context, wide = true)) onShowMessage("请长按桌面空白处，选择小组件并添加轻账本")
                    },
                    modifier = Modifier.testTag("pin_wide_widget_button"),
                )
            }
        }
    }
}

@Composable
private fun CompactWidgetPreview(
    monthLabel: String,
    expenseCents: Long,
    todayExpenseCents: Long,
    recordCount: Int,
    budgetLimitCents: Long?,
) {
    val cs = MochiTheme.colorScheme
    val cardBg = if (cs.isDark) Color(0xFF181A22) else Color.White
    val stageBg = MochiDefaults.groupedBackground()
    Box(modifier = Modifier.background(stageBg, MochiRoundedRectangle(26.dp)).padding(10.dp)) {
        Column(
            modifier = Modifier.size(164.dp).background(cardBg, PreviewCardShape).padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(monthLabel, style = MochiTheme.textStyles.footnote.emphasized(), color = cs.onSurfaceVariant, maxLines = 1)
                Box(modifier = Modifier.size(32.dp).background(cs.primary, MochiCapsule), contentAlignment = Alignment.Center) {
                    MochiLucideIcon("plus", optical = false, tint = cs.onPrimary, size = 16.dp)
                }
            }
            Text(
                text = LedgerFormatters.formatYuan(expenseCents),
                style = MochiTheme.textStyles.titleLarge.emphasized().tabular(),
                color = cs.onSurface,
                maxLines = 1,
                minFontScale = 0.72f,
            )
            if (budgetLimitCents != null && budgetLimitCents > 0L) {
                val over = expenseCents > budgetLimitCents
                val label = if (over) "超支 ${LedgerFormatters.formatCompactYuan(expenseCents - budgetLimitCents)}" else "剩 ${LedgerFormatters.formatCompactYuan(budgetLimitCents - expenseCents)}"
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(label, style = MochiTheme.textStyles.labelSmall.tabular(), color = cs.onSurfaceVariant, maxLines = 1)
                    MochiProgressBar(
                        progress = (expenseCents.toFloat() / budgetLimitCents.toFloat()).coerceIn(0f, 1f),
                        color = if (over) cs.error else cs.primary,
                    )
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("今日 ¥${LedgerFormatters.formatCompactYuan(todayExpenseCents)}", style = MochiTheme.textStyles.labelSmall.tabular(), color = cs.onSurfaceVariant, maxLines = 1)
                    Text("${recordCount} 笔", style = MochiTheme.textStyles.labelSmall.tabular(), color = cs.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun WideWidgetPreview(
    monthLabel: String,
    expenseCents: Long,
    todayExpenseCents: Long,
    recordCount: Int,
    budgetLimitCents: Long?,
    sevenDayLevels: List<Pair<String, Int>>,
) {
    val cs = MochiTheme.colorScheme
    val cardBg = if (cs.isDark) Color(0xFF181A22) else Color.White
    val stageBg = MochiDefaults.groupedBackground()
    val heatRamp = if (cs.isDark) PreviewHeatDark else PreviewHeatLight
    val semantic = LocalLedgerColors.current

    Box(modifier = Modifier.fillMaxWidth().background(stageBg, MochiRoundedRectangle(26.dp)).padding(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(152.dp).background(cardBg, PreviewCardShape).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(monthLabel, style = MochiTheme.textStyles.footnote.emphasized(), color = cs.onSurfaceVariant, maxLines = 1)
                    Box(modifier = Modifier.background(MochiDefaults.fill(), MochiRoundedRectangle(8.dp)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                        Text("${recordCount} 笔", style = MochiTheme.textStyles.labelSmall.tabular(), color = cs.onSurfaceVariant, maxLines = 1)
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                    Text(
                        text = LedgerFormatters.formatYuan(expenseCents),
                        style = MochiTheme.textStyles.titleLarge.emphasized().tabular(),
                        color = cs.onSurface,
                        maxLines = 1,
                        minFontScale = 0.72f,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    val sub = if (budgetLimitCents != null && budgetLimitCents > 0L) {
                        if (expenseCents > budgetLimitCents) "超支 ¥${LedgerFormatters.formatCompactYuan(expenseCents - budgetLimitCents)}"
                        else "预算剩余 ¥${LedgerFormatters.formatCompactYuan(budgetLimitCents - expenseCents)}"
                    } else "今日支出 ¥${LedgerFormatters.formatCompactYuan(todayExpenseCents)}"
                    Text(sub, style = MochiTheme.textStyles.labelSmall.tabular(), color = if (budgetLimitCents != null && expenseCents > budgetLimitCents) semantic.expense else cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("近7天", style = MochiTheme.textStyles.labelSmall, color = cs.onSurfaceVariant)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        sevenDayLevels.take(7).forEach { (label, level) ->
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Box(modifier = Modifier.fillMaxWidth().height(13.dp).background(heatRamp[level.coerceIn(0, 4)], PreviewHeatShape))
                                Text(label, style = MochiTheme.textStyles.labelSmall, color = cs.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                }
            }
            Column(modifier = Modifier.width(78.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().background(cs.primary, PreviewTileShape),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    MochiLucideIcon("plus", optical = false, tint = cs.onPrimary, size = 18.dp)
                    Spacer(modifier = Modifier.height(3.dp))
                    Text("记一笔", style = MochiTheme.textStyles.labelSmall.emphasized(), color = cs.onPrimary, maxLines = 1)
                }
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().background(MochiDefaults.fill(), PreviewTileShape),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    MochiLucideIcon("arrow-left-right", optical = false, tint = cs.onSurface, size = 16.dp)
                    Spacer(modifier = Modifier.height(3.dp))
                    Text("转账", style = MochiTheme.textStyles.labelSmall.emphasized(), color = cs.onSurface, maxLines = 1)
                }
            }
        }
    }
}
