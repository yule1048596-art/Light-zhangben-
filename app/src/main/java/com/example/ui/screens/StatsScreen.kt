package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LedgerDateUtils
import com.example.data.LedgerFormatters
import com.example.data.TransactionType
import com.example.ui.AnnualReportData
import com.example.ui.CategoryBudgetProgress
import com.example.ui.CategoryStat
import com.example.ui.LedgerDashboardState
import com.example.ui.MonthlyTrendPoint
import com.example.ui.components.LedgerAmountCounter
import com.example.ui.theme.LocalLedgerColors
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiBarGroup
import ui.feice.mochi.basic.MochiBarGroupItem
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.Text
import ui.feice.mochi.chart.MochiBarArrangement
import ui.feice.mochi.chart.MochiBarChart
import ui.feice.mochi.chart.MochiChartPoint
import ui.feice.mochi.chart.MochiChartSeries
import ui.feice.mochi.chart.MochiSectorChart
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListButton
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import ui.feice.mochi.theme.MochiTheme
import kotlin.math.roundToInt

private enum class StatsPeriodMode { MONTHLY, ANNUAL }

@Composable
fun StatsScreen(
    state: LedgerDashboardState,
    onShiftMonth: (Int) -> Unit,
    onShiftYear: (Int) -> Unit,
    onStatsTypeChange: (TransactionType) -> Unit,
    onAddCategoryBudget: () -> Unit,
    onEditCategoryBudget: (CategoryBudgetProgress) -> Unit,
    modifier: Modifier = Modifier,
) {
    var periodMode by rememberSaveable { mutableStateOf(StatsPeriodMode.MONTHLY) }
    val activeType = if (state.statsType == TransactionType.INCOME) TransactionType.INCOME else TransactionType.EXPENSE
    val typeLabels = remember { persistentListOf("支出", "收入") }
    val typeIndex = if (activeType == TransactionType.EXPENSE) 0 else 1
    val categoryShareHeader = stringResource(R.string.stats_category_share)
    val catBudgetHeader = stringResource(R.string.cat_budget_title)

    MochiLazyCompactTitleScaffold(
        title = if (periodMode == StatsPeriodMode.MONTHLY) {
            LedgerDateUtils.formatChineseYearMonth(state.selectedMonth)
        } else {
            "${state.selectedYear}年"
        },
        modifier = modifier,
        navigationIcon = {
            MochiBarGroup(navId = "stats.period") {
                MochiBarGroupItem(
                    onClick = { if (periodMode == StatsPeriodMode.MONTHLY) onShiftMonth(-1) else onShiftYear(-1) },
                    navId = "stats.prev",
                    contentKey = "chevron-left",
                ) {
                    MochiLucideIcon(
                        "chevron-left",
                        optical = false,
                        contentDescription = if (periodMode == StatsPeriodMode.MONTHLY) stringResource(R.string.action_prev_month) else stringResource(R.string.action_prev_year),
                    )
                }
                MochiBarGroupItem(
                    onClick = { if (periodMode == StatsPeriodMode.MONTHLY) onShiftMonth(1) else onShiftYear(1) },
                    navId = "stats.next",
                    contentKey = "chevron-right",
                ) {
                    MochiLucideIcon(
                        "chevron-right",
                        optical = false,
                        contentDescription = if (periodMode == StatsPeriodMode.MONTHLY) stringResource(R.string.action_next_month) else stringResource(R.string.action_next_year),
                    )
                }
            }
        },
        actions = {
            MochiBarButton(
                text = if (periodMode == StatsPeriodMode.MONTHLY) "年度" else "月度",
                onClick = {
                    periodMode = if (periodMode == StatsPeriodMode.MONTHLY) StatsPeriodMode.ANNUAL else StatsPeriodMode.MONTHLY
                },
                navId = "stats.mode",
                modifier = Modifier.testTag("stats_mode_toggle"),
            )
        },
    ) {
        item(key = "stats_type_segment") {
            MochiSegmentedControl(
                selectedIndex = typeIndex,
                onSelect = { idx -> onStatsTypeChange(if (idx == 0) TransactionType.EXPENSE else TransactionType.INCOME) },
                items = typeLabels,
                modifier = Modifier.fillMaxWidth().testTag("stats_type_segment"),
            )
        }
        if (periodMode == StatsPeriodMode.ANNUAL) {
            val annual = state.annualReport
            if (annual != null) {
                item(key = "annual_readout") { AnnualReadoutStage(annual = annual) }
                item(key = "annual_trend_chart") {
                    TrendBarSection(
                        header = stringResource(R.string.stats_twelve_month_trend),
                        points = annual.monthlyPoints,
                    )
                }
                item(key = "annual_highlights") {
                    MochiListSection(header = stringResource(R.string.stats_annual_highlights)) {
                        MochiListRow(title = stringResource(R.string.annual_avg_monthly), value = LedgerFormatters.formatYuan(annual.averageMonthlyExpenseCents))
                        MochiListRow(
                            title = stringResource(R.string.annual_peak_expense),
                            subtitle = annual.peakExpenseMonth?.label,
                            value = annual.peakExpenseMonth?.let { LedgerFormatters.formatYuan(it.expenseCents) } ?: "¥0.00",
                        )
                        MochiListRow(
                            title = stringResource(R.string.annual_best_saving),
                            subtitle = annual.bestSavingMonth?.label,
                            value = annual.bestSavingMonth?.let {
                                LedgerFormatters.formatYuan(it.incomeCents - it.expenseCents, showSign = true)
                            } ?: "无",
                        )
                    }
                }
                if (annual.categoryStats.isNotEmpty()) {
                    item(key = "annual_donut") {
                        CategorySectorStage(
                            stats = annual.categoryStats,
                            totalCents = annual.totalExpenseCents,
                            totalLabel = stringResource(R.string.annual_total_expense),
                        )
                    }
                    mochiListSection("annual_cats", header = categoryShareHeader) {
                        rows(annual.categoryStats, key = { it.category.id }) { item ->
                            CategoryRankRow(item = item)
                        }
                    }
                }
            }
        } else {
            val totalCents = if (activeType == TransactionType.INCOME) state.monthlyIncomeCents else state.monthlyExpenseCents
            item(key = "monthly_stats_readout") {
                MonthlyStatsReadoutStage(state = state, activeType = activeType, totalCents = totalCents)
            }
            if (state.categoryStats.isEmpty()) {
                item(key = "stats_empty") {
                    MochiEmptyState(
                        title = stringResource(R.string.stats_empty),
                        message = "记下几笔账目后将在这里展示分类分布",
                        icon = { MochiLucideIcon("chart-pie", size = 44.dp) },
                    )
                }
            } else {
                item(key = "monthly_donut") {
                    CategorySectorStage(
                        stats = state.categoryStats,
                        totalCents = totalCents,
                        totalLabel = if (activeType == TransactionType.INCOME) stringResource(R.string.summary_monthly_income) else stringResource(R.string.summary_monthly_expense),
                    )
                }
                mochiListSection("monthly_cats", header = categoryShareHeader) {
                    rows(state.categoryStats, key = { it.category.id }) { item ->
                        CategoryRankRow(item = item)
                    }
                }
            }

            if (state.sixMonthTrend.isNotEmpty()) {
                item(key = "six_month_trend") {
                    TrendBarSection(
                        header = stringResource(R.string.stats_six_month_trend),
                        points = state.sixMonthTrend,
                    )
                }
            }

            if (activeType == TransactionType.EXPENSE) {
                mochiListSection("cat_budgets", header = catBudgetHeader) {
                    rows(state.categoryBudgets, key = { it.docId }) { budget ->
                        val over = budget.spentCents > budget.limitCents && budget.limitCents > 0L
                        Column(modifier = Modifier.fillMaxWidth()) {
                            MochiListRow(
                                title = budget.category.name,
                                subtitle = "已用 ${LedgerFormatters.formatYuan(budget.spentCents)}",
                                value = LedgerFormatters.formatYuan(budget.limitCents),
                                leading = { MochiLucideIcon(budget.category.iconName) },
                                chevron = true,
                                onClick = { onEditCategoryBudget(budget) },
                            )
                            MochiProgressBar(
                                progress = budget.progress.coerceIn(0f, 1f),
                                color = if (over) MochiTheme.colorScheme.error else MochiTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 56.dp, end = 16.dp, bottom = 12.dp),
                            )
                        }
                    }
                    row(key = "add_cat_budget") {
                        MochiListButton(
                            text = stringResource(R.string.cat_budget_add),
                            onClick = onAddCategoryBudget,
                            modifier = Modifier.testTag("stats_add_cat_budget_button"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthlyStatsReadoutStage(
    state: LedgerDashboardState,
    activeType: TransactionType,
    totalCents: Long,
) {
    val cs = MochiTheme.colorScheme
    val semantic = LocalLedgerColors.current
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
        Text(
            text = if (activeType == TransactionType.INCOME) stringResource(R.string.summary_monthly_income) else stringResource(R.string.summary_monthly_expense),
            style = MochiTheme.textStyles.subhead,
            color = cs.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(4.dp))
        LedgerAmountCounter(
            cents = totalCents,
            style = MochiTheme.textStyles.displaySmall,
            color = if (activeType == TransactionType.INCOME) semantic.income else cs.onSurface,
        )
        Spacer(modifier = Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column {
                Text(stringResource(R.string.stats_daily_avg), style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                Spacer(modifier = Modifier.height(2.dp))
                LedgerAmountCounter(state.dailyAverageExpenseCents, style = MochiTheme.textStyles.titleMedium, color = cs.onSurface)
            }
            Column {
                Text(stringResource(R.string.stats_savings_rate), style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                Spacer(modifier = Modifier.height(2.dp))
                MochiBlurText(
                    text = state.savingsRatePercent?.let { "$it%" } ?: "暂无",
                    style = MochiTheme.textStyles.titleMedium,
                    color = cs.onSurface,
                )
            }
            state.maxSingleExpense?.let { maxTx ->
                Column {
                    Text(stringResource(R.string.stats_max_expense), style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(2.dp))
                    LedgerAmountCounter(maxTx.amountCents, style = MochiTheme.textStyles.titleMedium, color = semantic.expense)
                }
            }
        }
    }
}

@Composable
private fun AnnualReadoutStage(annual: AnnualReportData) {
    val cs = MochiTheme.colorScheme
    val semantic = LocalLedgerColors.current
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
        Text(stringResource(R.string.annual_net_balance), style = MochiTheme.textStyles.subhead, color = cs.onSurfaceVariant)
        Spacer(modifier = Modifier.height(4.dp))
        LedgerAmountCounter(
            cents = annual.balanceCents,
            style = MochiTheme.textStyles.displaySmall,
            color = if (annual.balanceCents < 0L) semantic.expense else cs.onSurface,
        )
        Spacer(modifier = Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column {
                Text(stringResource(R.string.annual_total_expense), style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                Spacer(modifier = Modifier.height(2.dp))
                LedgerAmountCounter(annual.totalExpenseCents, style = MochiTheme.textStyles.titleMedium, color = semantic.expense)
            }
            Column {
                Text(stringResource(R.string.annual_total_income), style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                Spacer(modifier = Modifier.height(2.dp))
                LedgerAmountCounter(annual.totalIncomeCents, style = MochiTheme.textStyles.titleMedium, color = semantic.income)
            }
            Column {
                Text(stringResource(R.string.stats_savings_rate), style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                Spacer(modifier = Modifier.height(2.dp))
                MochiBlurText(
                    text = annual.savingsRatePercent?.let { "$it%" } ?: "暂无",
                    style = MochiTheme.textStyles.titleMedium,
                    color = cs.onSurface,
                )
            }
        }
    }
}

@Composable
private fun CategorySectorStage(
    stats: List<CategoryStat>,
    totalCents: Long,
    totalLabel: String,
) {
    val cs = MochiTheme.colorScheme
    val points = remember(stats) {
        stats.map { MochiChartPoint(label = it.category.name, value = (it.totalCents / 100f).coerceAtLeast(0.01f)) }.toImmutableList()
    }
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MochiSectorChart(
            points = points,
            modifier = Modifier.size(224.dp),
            valueFormatter = { "¥${it.roundToInt()}" },
        ) { selectedIndex ->
            val picked = selectedIndex?.let { stats.getOrNull(it) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                MochiBlurText(
                    text = picked?.category?.name ?: totalLabel,
                    style = MochiTheme.textStyles.footnote,
                    color = cs.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(2.dp))
                LedgerAmountCounter(
                    cents = picked?.totalCents ?: totalCents,
                    style = MochiTheme.textStyles.titleMedium,
                    color = cs.onSurface,
                )
            }
        }
    }
}

@Composable
private fun CategoryRankRow(item: CategoryStat) {
    val pct = (item.share * 100f).roundToInt()
    MochiListRow(
        title = item.category.name,
        subtitle = "${item.count} 笔，占比 $pct%",
        value = LedgerFormatters.formatYuan(item.totalCents),
        leading = { MochiLucideIcon(item.category.iconName) },
    )
}

@Composable
private fun TrendBarSection(
    header: String,
    points: List<MonthlyTrendPoint>,
) {
    val semantic = LocalLedgerColors.current
    val series = remember(points, semantic) {
        persistentListOf(
            MochiChartSeries(
                name = "支出",
                color = semantic.expense,
                points = points.map { MochiChartPoint(it.label, it.expenseCents / 100f) }.toImmutableList(),
            ),
            MochiChartSeries(
                name = "收入",
                color = semantic.income,
                points = points.map { MochiChartPoint(it.label, it.incomeCents / 100f) }.toImmutableList(),
            ),
        )
    }
    MochiListSection(header = header) {
        MochiBarChart(
            series = series,
            arrangement = MochiBarArrangement.Grouped,
            valueFormatter = { "¥${it.roundToInt()}" },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 16.dp)
                .height(196.dp),
        )
    }
}
