package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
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
import com.example.data.LedgerCategory
import com.example.data.LedgerDateUtils
import com.example.data.LedgerFormatters
import com.example.data.SpendingHeatmapData
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.ui.AnnualReportData
import com.example.ui.CategoryBudgetProgress
import com.example.ui.CategoryStat
import com.example.ui.DailyReportData
import com.example.ui.LedgerDashboardState
import com.example.ui.MonthlyTrendPoint
import com.example.ui.StatsPeriodMode
import com.example.ui.components.LedgerAmountCounter
import com.example.ui.components.MemoryEntryCard
import com.example.ui.components.MemoryGalleryScope
import com.example.ui.components.SpendingHeatmapContent
import com.example.ui.components.TransactionListRow
import com.example.ui.components.WeekDayStripCard
import com.example.ui.theme.LocalLedgerColors
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiBarGroup
import ui.feice.mochi.basic.MochiBarGroupItem
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.MochiSegmentedBehavior
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.Text
import ui.feice.mochi.chart.MochiBarArrangement
import ui.feice.mochi.chart.MochiBarChart
import ui.feice.mochi.chart.MochiChartBehavior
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

@Composable
fun StatsScreen(
    state: LedgerDashboardState,
    onShiftDay: (Int) -> Unit,
    onSelectDay: (String) -> Unit,
    onShiftMonth: (Int) -> Unit,
    onShiftYear: (Int) -> Unit,
    onOpenPeriodPicker: (StatsPeriodMode) -> Unit,
    onStatsTypeChange: (TransactionType) -> Unit,
    onAddCategoryBudget: () -> Unit,
    onEditCategoryBudget: (CategoryBudgetProgress) -> Unit,
    onOpenMemoryGallery: (MemoryGalleryScope) -> Unit,
    onEditTransaction: (TransactionRecord) -> Unit,
    onOpenRefundTransaction: (TransactionRecord) -> Unit,
    onSwipeDeleteTransaction: (TransactionRecord) -> Unit,
    modifier: Modifier = Modifier,
) {
    var periodMode by rememberSaveable { mutableStateOf(StatsPeriodMode.MONTHLY) }
    val activeType = if (state.statsType == TransactionType.INCOME) TransactionType.INCOME else TransactionType.EXPENSE
    val periodLabels = remember { persistentListOf("按日", "按月", "按年") }
    val categoryShareHeader = stringResource(R.string.stats_category_share)
    val catBudgetHeader = stringResource(R.string.cat_budget_title)
    val dailyRecordsHeader = stringResource(R.string.stats_daily_records)

    val titleText = when (periodMode) {
        StatsPeriodMode.DAILY -> LedgerDateUtils.formatChineseDayTitle(state.selectedStatsDayKey)
        StatsPeriodMode.MONTHLY -> LedgerDateUtils.formatChineseYearMonth(state.selectedMonth)
        StatsPeriodMode.ANNUAL -> "${state.selectedYear}年"
    }
    val subtitleText = if (periodMode == StatsPeriodMode.DAILY) {
        LedgerDateUtils.formatChineseDaySubtitle(state.selectedStatsDayKey)
    } else null

    MochiLazyCompactTitleScaffold(
        title = titleText,
        subtitle = subtitleText,
        modifier = modifier,
        navigationIcon = {
            MochiBarGroup(navId = "period.step") {
                MochiBarGroupItem(
                    onClick = {
                        when (periodMode) {
                            StatsPeriodMode.DAILY -> onShiftDay(-1)
                            StatsPeriodMode.MONTHLY -> onShiftMonth(-1)
                            StatsPeriodMode.ANNUAL -> onShiftYear(-1)
                        }
                    },
                    navId = "period.prev",
                    contentKey = "chevron-left",
                    modifier = Modifier.testTag("stats_prev_button"),
                ) {
                    MochiLucideIcon(
                        "chevron-left",
                        optical = false,
                        contentDescription = when (periodMode) {
                            StatsPeriodMode.DAILY -> stringResource(R.string.action_prev_day)
                            StatsPeriodMode.MONTHLY -> stringResource(R.string.action_prev_month)
                            StatsPeriodMode.ANNUAL -> stringResource(R.string.action_prev_year)
                        },
                    )
                }
                MochiBarGroupItem(
                    onClick = {
                        when (periodMode) {
                            StatsPeriodMode.DAILY -> onShiftDay(1)
                            StatsPeriodMode.MONTHLY -> onShiftMonth(1)
                            StatsPeriodMode.ANNUAL -> onShiftYear(1)
                        }
                    },
                    navId = "period.next",
                    contentKey = "chevron-right",
                    modifier = Modifier.testTag("stats_next_button"),
                ) {
                    MochiLucideIcon(
                        "chevron-right",
                        optical = false,
                        contentDescription = when (periodMode) {
                            StatsPeriodMode.DAILY -> stringResource(R.string.action_next_day)
                            StatsPeriodMode.MONTHLY -> stringResource(R.string.action_next_month)
                            StatsPeriodMode.ANNUAL -> stringResource(R.string.action_next_year)
                        },
                    )
                }
            }
        },
        actions = {
            MochiBarIconButton(
                onClick = { onOpenPeriodPicker(periodMode) },
                navId = "period.picker",
                contentKey = "calendar-days",
                modifier = Modifier.testTag("stats_period_picker_button"),
            ) {
                MochiLucideIcon(
                    "calendar-days",
                    contentDescription = stringResource(R.string.action_pick_period),
                )
            }
        },
    ) {
        item(key = "stats_period_segment") {
            MochiSegmentedControl(
                selectedIndex = periodMode.ordinal,
                onSelect = { idx -> periodMode = StatsPeriodMode.entries[idx] },
                items = periodLabels,
                modifier = Modifier.fillMaxWidth().testTag("stats_period_segment"),
            )
        }
        when (periodMode) {
            StatsPeriodMode.DAILY -> state.dailyReport?.let { daily ->
                dailyStatsItems(
                    daily = daily,
                    activeType = activeType,
                    customCategories = state.customCategories,
                    categoryShareHeader = categoryShareHeader,
                    dailyRecordsHeader = dailyRecordsHeader,
                    onSelectDay = onSelectDay,
                    onStatsTypeChange = onStatsTypeChange,
                    onEditTransaction = onEditTransaction,
                    onOpenRefundTransaction = onOpenRefundTransaction,
                    onSwipeDeleteTransaction = onSwipeDeleteTransaction,
                )
            }

            StatsPeriodMode.ANNUAL -> state.annualReport?.let { annual ->
                annualStatsItems(
                    annual = annual,
                    annualHeatmap = state.annualHeatmap,
                    annualMemories = state.annualMemories,
                    activeType = activeType,
                    categoryShareHeader = categoryShareHeader,
                    onStatsTypeChange = onStatsTypeChange,
                    onOpenMemoryGallery = { onOpenMemoryGallery(MemoryGalleryScope.ANNUAL) },
                    onJumpToDay = { dayKey ->
                        onSelectDay(dayKey)
                        periodMode = StatsPeriodMode.DAILY
                    },
                )
            }

            StatsPeriodMode.MONTHLY -> monthlyStatsItems(
                state = state,
                activeType = activeType,
                categoryShareHeader = categoryShareHeader,
                catBudgetHeader = catBudgetHeader,
                onStatsTypeChange = onStatsTypeChange,
                onAddCategoryBudget = onAddCategoryBudget,
                onEditCategoryBudget = onEditCategoryBudget,
                onOpenMemoryGallery = { onOpenMemoryGallery(MemoryGalleryScope.MONTHLY) },
                onJumpToDay = { dayKey ->
                    onSelectDay(dayKey)
                    periodMode = StatsPeriodMode.DAILY
                },
            )
        }
    }
}

@Composable
private fun FlowTypeCompactSwitch(
    activeType: TransactionType,
    onStatsTypeChange: (TransactionType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val typeLabels = remember { persistentListOf("支出", "收入") }
    val selectedIndex = if (activeType == TransactionType.EXPENSE) 0 else 1
    MochiSegmentedControl(
        selectedIndex = selectedIndex,
        onSelect = { idx -> onStatsTypeChange(if (idx == 0) TransactionType.EXPENSE else TransactionType.INCOME) },
        items = typeLabels,
        behavior = MochiSegmentedBehavior(height = 30.dp, segmentPadding = 12.dp),
        modifier = modifier.testTag("stats_type_segment"),
    )
}

@Composable
private fun DailyReadoutStage(
    daily: DailyReportData,
    activeType: TransactionType,
    onStatsTypeChange: (TransactionType) -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val semantic = LocalLedgerColors.current
    val isIncome = activeType == TransactionType.INCOME
    val primaryCents = if (isIncome) daily.incomeCents else daily.expenseCents
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (isIncome) stringResource(R.string.stats_daily_income) else stringResource(R.string.stats_daily_expense),
                style = MochiTheme.textStyles.subhead,
                color = cs.onSurfaceVariant,
            )
            FlowTypeCompactSwitch(activeType = activeType, onStatsTypeChange = onStatsTypeChange)
        }
        Spacer(modifier = Modifier.height(4.dp))
        LedgerAmountCounter(
            cents = primaryCents,
            style = MochiTheme.textStyles.displaySmall,
            color = if (isIncome) semantic.income else cs.onSurface,
        )
        Spacer(modifier = Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column {
                Text(
                    text = if (isIncome) stringResource(R.string.stats_daily_expense) else stringResource(R.string.stats_daily_income),
                    style = MochiTheme.textStyles.footnote,
                    color = cs.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(2.dp))
                LedgerAmountCounter(
                    cents = if (isIncome) daily.expenseCents else daily.incomeCents,
                    style = MochiTheme.textStyles.titleMedium,
                    color = if (isIncome) semantic.expense else semantic.income,
                )
            }
            Column {
                Text(stringResource(R.string.stats_daily_balance), style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                Spacer(modifier = Modifier.height(2.dp))
                LedgerAmountCounter(
                    cents = daily.balanceCents,
                    style = MochiTheme.textStyles.titleMedium,
                    color = if (daily.balanceCents < 0L) semantic.expense else cs.onSurface,
                )
            }
            Column {
                Text("当日笔数", style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                Spacer(modifier = Modifier.height(2.dp))
                MochiBlurText(
                    text = "${daily.recordCount} 笔",
                    style = MochiTheme.textStyles.titleMedium,
                    color = cs.onSurface,
                )
            }
        }
    }
}

@Composable
private fun MonthlyStatsReadoutStage(
    state: LedgerDashboardState,
    activeType: TransactionType,
    totalCents: Long,
    onStatsTypeChange: (TransactionType) -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val semantic = LocalLedgerColors.current
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (activeType == TransactionType.INCOME) stringResource(R.string.summary_monthly_income) else stringResource(R.string.summary_monthly_expense),
                style = MochiTheme.textStyles.subhead,
                color = cs.onSurfaceVariant,
            )
            FlowTypeCompactSwitch(activeType = activeType, onStatsTypeChange = onStatsTypeChange)
        }
        Spacer(modifier = Modifier.height(4.dp))
        LedgerAmountCounter(
            cents = totalCents,
            style = MochiTheme.textStyles.displaySmall,
            color = if (activeType == TransactionType.INCOME) semantic.income else cs.onSurface,
        )
        Spacer(modifier = Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            val isIncome = activeType == TransactionType.INCOME
            Column {
                Text(
                    text = if (isIncome) "日均收入" else stringResource(R.string.stats_daily_avg),
                    style = MochiTheme.textStyles.footnote,
                    color = cs.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(2.dp))
                LedgerAmountCounter(
                    cents = if (isIncome) state.dailyAverageIncomeCents else state.dailyAverageExpenseCents,
                    style = MochiTheme.textStyles.titleMedium,
                    color = cs.onSurface,
                )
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
            val maxTx = if (isIncome) state.maxSingleIncome else state.maxSingleExpense
            maxTx?.let { tx ->
                Column {
                    Text(stringResource(R.string.stats_max_expense), style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(2.dp))
                    LedgerAmountCounter(
                        cents = tx.netAmountCents,
                        style = MochiTheme.textStyles.titleMedium,
                        color = if (isIncome) semantic.income else semantic.expense,
                    )
                }
            }
        }
    }
}

@Composable
private fun AnnualReadoutStage(
    annual: AnnualReportData,
    activeType: TransactionType,
    onStatsTypeChange: (TransactionType) -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val semantic = LocalLedgerColors.current
    val isIncome = activeType == TransactionType.INCOME
    val primaryCents = if (isIncome) annual.totalIncomeCents else annual.totalExpenseCents
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (isIncome) stringResource(R.string.annual_total_income) else stringResource(R.string.annual_total_expense),
                style = MochiTheme.textStyles.subhead,
                color = cs.onSurfaceVariant,
            )
            FlowTypeCompactSwitch(activeType = activeType, onStatsTypeChange = onStatsTypeChange)
        }
        Spacer(modifier = Modifier.height(4.dp))
        LedgerAmountCounter(
            cents = primaryCents,
            style = MochiTheme.textStyles.displaySmall,
            color = if (isIncome) semantic.income else cs.onSurface,
        )
        Spacer(modifier = Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column {
                Text(
                    text = if (isIncome) stringResource(R.string.annual_total_expense) else stringResource(R.string.annual_total_income),
                    style = MochiTheme.textStyles.footnote,
                    color = cs.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(2.dp))
                LedgerAmountCounter(
                    cents = if (isIncome) annual.totalExpenseCents else annual.totalIncomeCents,
                    style = MochiTheme.textStyles.titleMedium,
                    color = if (isIncome) semantic.expense else semantic.income,
                )
            }
            Column {
                Text(stringResource(R.string.annual_net_balance), style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                Spacer(modifier = Modifier.height(2.dp))
                LedgerAmountCounter(
                    cents = annual.balanceCents,
                    style = MochiTheme.textStyles.titleMedium,
                    color = if (annual.balanceCents < 0L) semantic.expense else cs.onSurface,
                )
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
        val chartBehavior = remember(stats.size) {
            MochiChartBehavior(selectable = stats.size > 1)
        }
        MochiSectorChart(
            points = points,
            modifier = Modifier.size(224.dp),
            valueFormatter = { "¥${it.roundToInt()}" },
            behavior = chartBehavior,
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

private fun LazyListScope.dailyStatsItems(
    daily: DailyReportData,
    activeType: TransactionType,
    customCategories: List<LedgerCategory>,
    categoryShareHeader: String,
    dailyRecordsHeader: String,
    onSelectDay: (String) -> Unit,
    onStatsTypeChange: (TransactionType) -> Unit,
    onEditTransaction: (TransactionRecord) -> Unit,
    onOpenRefundTransaction: (TransactionRecord) -> Unit,
    onSwipeDeleteTransaction: (TransactionRecord) -> Unit,
) {
    item(key = "daily_week_strip") {
        WeekDayStripCard(
            weekDays = daily.weekDays,
            selectedDayKey = daily.dayKey,
            onSelectDay = onSelectDay,
        )
    }
    item(key = "daily_readout") {
        DailyReadoutStage(
            daily = daily,
            activeType = activeType,
            onStatsTypeChange = onStatsTypeChange,
        )
    }
    if (daily.categoryStats.isNotEmpty()) {
        val dailyTotal = if (activeType == TransactionType.INCOME) daily.incomeCents else daily.expenseCents
        item(key = "daily_donut") {
            CategorySectorStage(
                stats = daily.categoryStats,
                totalCents = dailyTotal,
                totalLabel = if (activeType == TransactionType.INCOME) {
                    stringResource(R.string.stats_daily_income)
                } else {
                    stringResource(R.string.stats_daily_expense)
                },
            )
        }
        mochiListSection("daily_cats", header = categoryShareHeader) {
            rows(daily.categoryStats, key = { it.category.id }) { item ->
                CategoryRankRow(item = item)
            }
        }
    } else if (daily.transactions.isNotEmpty()) {
        item(key = "daily_type_hint") {
            val typeWord = if (activeType == TransactionType.INCOME) "收入" else "支出"
            Text(
                text = "当日暂无${typeWord}记录，下方展示当日全部账单",
                style = MochiTheme.textStyles.footnote,
                color = MochiTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
    if (daily.transactions.isEmpty()) {
        item(key = "daily_empty") {
            Box(
                modifier = Modifier.fillMaxWidth().heightIn(min = 208.dp),
                contentAlignment = Alignment.Center,
            ) {
                MochiEmptyState(
                    title = stringResource(R.string.stats_daily_empty),
                    message = "点右上角日历可快速选择其他日期查看",
                    icon = { MochiLucideIcon("calendar", size = 44.dp) },
                )
            }
        }
    } else {
        mochiListSection(key = "daily_txs_${daily.dayKey}", header = dailyRecordsHeader) {
            rows(daily.transactions, key = { it.id }) { record ->
                TransactionListRow(
                    record = record,
                    customCategories = customCategories,
                    onClick = { onEditTransaction(record) },
                    onOpenRefund = { onOpenRefundTransaction(record) },
                    onSwipeDelete = { onSwipeDeleteTransaction(record) },
                )
            }
        }
    }
}

private fun LazyListScope.annualStatsItems(
    annual: AnnualReportData,
    annualHeatmap: SpendingHeatmapData?,
    annualMemories: List<TransactionRecord>,
    activeType: TransactionType,
    categoryShareHeader: String,
    onStatsTypeChange: (TransactionType) -> Unit,
    onOpenMemoryGallery: () -> Unit,
    onJumpToDay: (String) -> Unit,
) {
    item(key = "annual_readout") {
        AnnualReadoutStage(
            annual = annual,
            activeType = activeType,
            onStatsTypeChange = onStatsTypeChange,
        )
    }
    item(key = "annual_memories_${annual.year}") {
        MemoryEntryCard(
            title = "${annual.year}年时光印记",
            memories = annualMemories,
            emptyHint = "回看这一年值得记住的画面与手记",
            onClick = onOpenMemoryGallery,
            modifier = Modifier.testTag("stats_annual_memories_card"),
        )
    }
    if (annualHeatmap != null) {
        val isCurrentYear = annual.year == LedgerDateUtils.currentYear()
        item(key = "annual_heatmap_${annual.year}") {
            SpendingHeatmapSection(
                header = if (activeType == TransactionType.INCOME) "全年收入热力" else "全年消费热力",
                data = annualHeatmap,
                flowType = activeType,
                scrollToEndInitially = isCurrentYear,
                onJumpToDay = onJumpToDay,
            )
        }
    }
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
                totalCents = if (activeType == TransactionType.INCOME) annual.totalIncomeCents else annual.totalExpenseCents,
                totalLabel = if (activeType == TransactionType.INCOME) {
                    stringResource(R.string.annual_total_income)
                } else {
                    stringResource(R.string.annual_total_expense)
                },
            )
        }
        mochiListSection("annual_cats", header = categoryShareHeader) {
            rows(annual.categoryStats, key = { it.category.id }) { item ->
                CategoryRankRow(item = item)
            }
        }
    }
}

private fun LazyListScope.monthlyStatsItems(
    state: LedgerDashboardState,
    activeType: TransactionType,
    categoryShareHeader: String,
    catBudgetHeader: String,
    onStatsTypeChange: (TransactionType) -> Unit,
    onAddCategoryBudget: () -> Unit,
    onEditCategoryBudget: (CategoryBudgetProgress) -> Unit,
    onOpenMemoryGallery: () -> Unit,
    onJumpToDay: (String) -> Unit,
) {
    val totalCents = if (activeType == TransactionType.INCOME) state.monthlyIncomeCents else state.monthlyExpenseCents
    item(key = "monthly_stats_readout") {
        MonthlyStatsReadoutStage(
            state = state,
            activeType = activeType,
            totalCents = totalCents,
            onStatsTypeChange = onStatsTypeChange,
        )
    }
    item(key = "monthly_memories_${state.selectedMonth}") {
        MemoryEntryCard(
            title = "本月时光印记",
            memories = state.monthlyMemories,
            emptyHint = "为值得记住的消费附上照片或手记",
            onClick = onOpenMemoryGallery,
            modifier = Modifier.testTag("stats_monthly_memories_card"),
        )
    }
    if (state.categoryStats.isEmpty()) {
        item(key = "stats_empty") {
            Box(
                modifier = Modifier.fillMaxWidth().heightIn(min = 208.dp),
                contentAlignment = Alignment.Center,
            ) {
                MochiEmptyState(
                    title = stringResource(R.string.stats_empty),
                    message = "记下几笔账目后将在这里展示分类分布",
                    icon = { MochiLucideIcon("chart-pie", size = 44.dp) },
                )
            }
        }
    } else {
        item(key = "monthly_donut") {
            CategorySectorStage(
                stats = state.categoryStats,
                totalCents = totalCents,
                totalLabel = if (activeType == TransactionType.INCOME) {
                    stringResource(R.string.summary_monthly_income)
                } else {
                    stringResource(R.string.summary_monthly_expense)
                },
            )
        }
        mochiListSection("monthly_cats", header = categoryShareHeader) {
            rows(state.categoryStats, key = { it.category.id }) { item ->
                CategoryRankRow(item = item)
            }
        }
    }

    state.rollingHeatmap?.let { heatmap ->
        item(key = "monthly_heatmap_${state.selectedMonth}") {
            SpendingHeatmapSection(
                header = if (activeType == TransactionType.INCOME) "近半年收入热力" else "近半年消费热力",
                data = heatmap,
                flowType = activeType,
                scrollToEndInitially = true,
                onJumpToDay = onJumpToDay,
            )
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

@Composable
private fun SpendingHeatmapSection(
    header: String,
    data: SpendingHeatmapData,
    flowType: TransactionType,
    scrollToEndInitially: Boolean,
    onJumpToDay: (String) -> Unit,
) {
    MochiListSection(header = header) {
        SpendingHeatmapContent(
            data = data,
            flowType = flowType,
            scrollToEndInitially = scrollToEndInitially,
            onJumpToDay = onJumpToDay,
        )
    }
}
