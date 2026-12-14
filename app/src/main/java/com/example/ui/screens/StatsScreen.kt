package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PieChartOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.LedgerCatalog
import com.example.data.LedgerDateUtils
import com.example.data.LedgerFormatters
import com.example.data.TransactionType
import com.example.ui.AnnualReportData
import com.example.ui.CategoryBudgetProgress
import com.example.ui.CategoryStat
import com.example.ui.LedgerDashboardState
import com.example.ui.MonthlyTrendPoint
import com.example.ui.components.EditorialHeroCard
import com.example.ui.components.EditorialSegmentedToggle
import com.example.ui.components.LuxuryProgressBar
import com.example.ui.components.PaperCard
import com.example.ui.components.SplitAmountText
import com.example.ui.components.SquircleIconBadge
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LedgerAmountDisplay
import com.example.ui.theme.LedgerAmountMedium
import com.example.ui.theme.LedgerAmountRow
import com.example.ui.theme.LedgerEyebrowStyle
import com.example.ui.theme.LocalLedgerColors
import kotlin.math.min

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
    val semanticColors = LocalLedgerColors.current
    var periodMode by rememberSaveable { mutableStateOf(StatsPeriodMode.MONTHLY) }
    val activeType = if (state.statsType == TransactionType.INCOME) TransactionType.INCOME else TransactionType.EXPENSE

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Editorial Masthead
        item(key = "stats_masthead") {
            Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                Text(
                    text = "ANALYTICS & INSIGHTS",
                    style = LedgerEyebrowStyle,
                    color = semanticColors.goldAccent,
                )
                Text(
                    text = stringResource(R.string.nav_stats),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        // Monthly vs Annual Tactile Segmented Toggle
        item(key = "stats_mode_bar") {
            EditorialSegmentedToggle(
                options = listOf(
                    StatsPeriodMode.MONTHLY to stringResource(R.string.stats_mode_monthly),
                    StatsPeriodMode.ANNUAL to stringResource(R.string.stats_mode_annual),
                ),
                selected = periodMode,
                onSelect = { periodMode = it },
                testTagPrefix = "stats_mode",
            )
        }

        // Period Navigation Pill + Expense/Income Switch
        item(key = "stats_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, semanticColors.cardBorder),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    if (periodMode == StatsPeriodMode.MONTHLY) onShiftMonth(-1) else onShiftYear(-1)
                                }
                                .minimumInteractiveComponentSize()
                                .size(38.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = if (periodMode == StatsPeriodMode.MONTHLY) {
                                    stringResource(R.string.action_prev_month)
                                } else stringResource(R.string.action_prev_year),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Text(
                            text = if (periodMode == StatsPeriodMode.MONTHLY) {
                                LedgerDateUtils.formatChineseYearMonth(state.selectedMonth)
                            } else {
                                "${state.selectedYear}年"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    if (periodMode == StatsPeriodMode.MONTHLY) onShiftMonth(1) else onShiftYear(1)
                                }
                                .minimumInteractiveComponentSize()
                                .size(38.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = if (periodMode == StatsPeriodMode.MONTHLY) {
                                    stringResource(R.string.action_next_month)
                                } else stringResource(R.string.action_next_year),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, semanticColors.cardBorder),
                ) {
                    Row(modifier = Modifier.padding(4.dp)) {
                        listOf(TransactionType.EXPENSE, TransactionType.INCOME).forEach { type ->
                            val selected = activeType == type
                            val bg by animateColorAsState(
                                targetValue = when {
                                    !selected -> Color.Transparent
                                    type == TransactionType.EXPENSE -> semanticColors.expense
                                    else -> semanticColors.income
                                },
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "stats_type_bg",
                            )
                            val fg = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(bg)
                                    .clickable { onStatsTypeChange(type) }
                                    .padding(horizontal = 15.dp, vertical = 7.dp)
                                    .testTag("stats_type_${type.name.lowercase()}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = type.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = fg,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (periodMode == StatsPeriodMode.ANNUAL) {
            val annual = state.annualReport
            if (annual != null) {
                item(key = "annual_hero") {
                    AnnualHeroCard(annual = annual)
                }

                item(key = "annual_12m_chart") {
                    PaperCard(
                        shape = RoundedCornerShape(26.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text(
                                        text = "CASHFLOW · 12M",
                                        style = LedgerEyebrowStyle,
                                        color = semanticColors.goldAccent,
                                    )
                                    Text(
                                        text = stringResource(R.string.stats_twelve_month_trend),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    LegendDot(semanticColors.expense, stringResource(R.string.type_expense))
                                    LegendDot(semanticColors.income, stringResource(R.string.type_income))
                                }
                            }
                            Spacer(modifier = Modifier.height(20.dp))
                            CashflowBarChart(
                                points = annual.monthlyPoints,
                                compactLabels = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(186.dp),
                            )
                        }
                    }
                }

                item(key = "annual_highlights") {
                    PaperCard(
                        shape = RoundedCornerShape(26.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text(
                                text = "YEARLY HIGHLIGHTS",
                                style = LedgerEyebrowStyle,
                                color = semanticColors.goldAccent,
                            )
                            Text(
                                text = stringResource(R.string.stats_annual_highlights),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                HighlightTile(
                                    label = stringResource(R.string.annual_avg_monthly),
                                    value = LedgerFormatters.formatYuan(annual.averageMonthlyExpenseCents),
                                    modifier = Modifier.weight(1f),
                                )
                                HighlightTile(
                                    label = stringResource(R.string.annual_peak_expense),
                                    value = annual.peakExpenseMonth?.let { LedgerFormatters.formatYuan(it.expenseCents) } ?: "¥0.00",
                                    subtitle = annual.peakExpenseMonth?.label,
                                    accentColor = semanticColors.expense,
                                    modifier = Modifier.weight(1f),
                                )
                                HighlightTile(
                                    label = stringResource(R.string.annual_best_saving),
                                    value = annual.bestSavingMonth?.let {
                                        LedgerFormatters.formatYuan(it.incomeCents - it.expenseCents, showSign = true)
                                    } ?: "—",
                                    subtitle = annual.bestSavingMonth?.label,
                                    accentColor = semanticColors.income,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                item(key = "annual_donut") {
                    CategoryDonutSectionCard(
                        eyebrow = "ANNUAL DISTRIBUTION",
                        title = "${annual.year}年${activeType.label}${stringResource(R.string.stats_category_share)}",
                        centerLabel = "年度总${activeType.label}",
                        totalCents = if (activeType == TransactionType.EXPENSE) annual.totalExpenseCents else annual.totalIncomeCents,
                        stats = annual.categoryStats,
                    )
                }
            }
        } else {
            val activeTotalCents = if (activeType == TransactionType.EXPENSE) {
                state.monthlyExpenseCents
            } else {
                state.monthlyIncomeCents
            }

            item(key = "monthly_donut") {
                CategoryDonutSectionCard(
                    eyebrow = "CATEGORY BREAKDOWN",
                    title = "${activeType.label}${stringResource(R.string.stats_category_share)}",
                    centerLabel = "总${activeType.label}",
                    totalCents = activeTotalCents,
                    stats = state.categoryStats,
                )
            }

            item(key = "category_budgets_card") {
                CategoryBudgetsSectionCard(
                    budgets = state.categoryBudgets,
                    onAdd = onAddCategoryBudget,
                    onEdit = onEditCategoryBudget,
                )
            }

            item(key = "highlights") {
                PaperCard(
                    shape = RoundedCornerShape(26.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                    ) {
                        Text(
                            text = "MONTHLY PULSE",
                            style = LedgerEyebrowStyle,
                            color = semanticColors.goldAccent,
                        )
                        Text(
                            text = stringResource(R.string.stats_highlights),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            HighlightTile(
                                label = stringResource(R.string.stats_daily_avg),
                                value = LedgerFormatters.formatYuan(state.dailyAverageExpenseCents),
                                modifier = Modifier.weight(1f),
                            )
                            HighlightTile(
                                label = stringResource(R.string.stats_max_expense),
                                value = state.maxSingleExpense?.let {
                                    LedgerFormatters.formatYuan(it.amountCents)
                                } ?: "¥0.00",
                                subtitle = state.maxSingleExpense?.let {
                                    it.note.ifBlank {
                                        LedgerCatalog.findCategory(it.categoryId, TransactionType.EXPENSE, state.customCategories).name
                                    }
                                },
                                accentColor = semanticColors.expense,
                                modifier = Modifier.weight(1f),
                            )
                            HighlightTile(
                                label = stringResource(R.string.stats_savings_rate),
                                value = state.savingsRatePercent?.let { "$it%" } ?: "—",
                                accentColor = semanticColors.income,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            item(key = "six_month_trend") {
                PaperCard(
                    shape = RoundedCornerShape(26.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = "CASHFLOW · 6M",
                                    style = LedgerEyebrowStyle,
                                    color = semanticColors.goldAccent,
                                )
                                Text(
                                    text = stringResource(R.string.stats_six_month_trend),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                LegendDot(semanticColors.expense, stringResource(R.string.type_expense))
                                LegendDot(semanticColors.income, stringResource(R.string.type_income))
                            }
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                        CashflowBarChart(
                            points = state.sixMonthTrend,
                            compactLabels = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(182.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnnualHeroCard(annual: AnnualReportData) {
    val semanticColors = LocalLedgerColors.current
    EditorialHeroCard {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${annual.year} · ${stringResource(R.string.annual_net_balance)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = semanticColors.onHeroMuted,
                )
                Surface(
                    color = Color.White.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(0.75.dp, semanticColors.heroGoldLine.copy(alpha = 0.4f)),
                ) {
                    Text(
                        text = stringResource(R.string.stats_total_records, annual.recordCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = semanticColors.heroGoldLine,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            SplitAmountText(
                formattedAmount = LedgerFormatters.formatYuan(annual.balanceCents, showSign = true),
                style = LedgerAmountDisplay,
                color = semanticColors.onHero,
                fractionalAlpha = 0.65f,
            )
            Spacer(modifier = Modifier.height(18.dp))
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.White.copy(alpha = 0.09f),
                border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.14f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.annual_total_expense),
                            style = MaterialTheme.typography.labelSmall,
                            color = semanticColors.onHeroMuted,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        SplitAmountText(
                            formattedAmount = LedgerFormatters.formatYuan(annual.totalExpenseCents),
                            style = LedgerAmountMedium,
                            color = semanticColors.onHero,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 8.dp)
                            .width(1.dp)
                            .height(28.dp)
                            .background(Color.White.copy(alpha = 0.16f)),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.annual_total_income),
                            style = MaterialTheme.typography.labelSmall,
                            color = semanticColors.onHeroMuted,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        SplitAmountText(
                            formattedAmount = LedgerFormatters.formatYuan(annual.totalIncomeCents),
                            style = LedgerAmountMedium,
                            color = semanticColors.onHero,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 8.dp)
                            .width(1.dp)
                            .height(28.dp)
                            .background(Color.White.copy(alpha = 0.16f)),
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = stringResource(R.string.stats_savings_rate),
                            style = MaterialTheme.typography.labelSmall,
                            color = semanticColors.onHeroMuted,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = annual.savingsRatePercent?.let { "$it%" } ?: "—",
                            style = LedgerAmountMedium,
                            color = semanticColors.heroGoldLine,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryBudgetsSectionCard(
    budgets: List<CategoryBudgetProgress>,
    onAdd: () -> Unit,
    onEdit: (CategoryBudgetProgress) -> Unit,
) {
    val semanticColors = LocalLedgerColors.current

    PaperCard(
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "CATEGORY BUDGETS",
                        style = LedgerEyebrowStyle,
                        color = semanticColors.goldAccent,
                    )
                    Text(
                        text = stringResource(R.string.cat_budget_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                TextButton(
                    onClick = onAdd,
                    modifier = Modifier.testTag("add_category_budget_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.cat_budget_add), fontWeight = FontWeight.SemiBold)
                }
            }

            if (budgets.isEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, semanticColors.cardBorder.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.cat_budget_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    budgets.forEach { item ->
                        val remaining = item.limitCents - item.spentCents
                        val pct = (item.progress * 100f).toInt().coerceAtLeast(0)
                        val barColor = when {
                            item.progress >= 1f -> semanticColors.expense
                            item.progress >= 0.8f -> semanticColors.warning
                            else -> item.category.color
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onEdit(item) }
                                .padding(vertical = 4.dp)
                                .testTag("cat_budget_row_${item.category.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SquircleIconBadge(
                                icon = item.category.icon,
                                tint = item.category.color,
                                contentDescription = item.category.name,
                                size = 40.dp,
                                iconSize = 19.dp,
                                cornerRadius = 13.dp,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = item.category.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = barColor.copy(alpha = 0.14f),
                                        ) {
                                            Text(
                                                text = "$pct%",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold,
                                                color = barColor,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${LedgerFormatters.formatYuan(item.spentCents)} / ${LedgerFormatters.formatYuan(item.limitCents)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = JetBrainsMonoFamily,
                                        color = if (remaining < 0L) semanticColors.expense else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(modifier = Modifier.height(7.dp))
                                LuxuryProgressBar(
                                    progress = item.progress,
                                    color = barColor,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    height = 6.dp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryDonutSectionCard(
    eyebrow: String,
    title: String,
    centerLabel: String,
    totalCents: Long,
    stats: List<CategoryStat>,
) {
    val semanticColors = LocalLedgerColors.current
    var highlightedCategoryId by remember(stats) { mutableStateOf<String?>(null) }
    val focusedStat = stats.firstOrNull { it.category.id == highlightedCategoryId }

    PaperCard(
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
        ) {
            Text(
                text = eyebrow,
                style = LedgerEyebrowStyle,
                color = semanticColors.goldAccent,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(16.dp))

            if (stats.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.PieChartOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.size(44.dp),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.stats_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(216.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CategoryDonutCanvas(
                        stats = stats,
                        highlightedCategoryId = highlightedCategoryId,
                        modifier = Modifier.size(200.dp),
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 36.dp),
                    ) {
                        Text(
                            text = focusedStat?.category?.name ?: centerLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = focusedStat?.category?.color ?: MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        SplitAmountText(
                            formattedAmount = LedgerFormatters.formatYuan(focusedStat?.totalCents ?: totalCents),
                            style = LedgerAmountMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (focusedStat != null) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${(focusedStat.share * 100f).toInt()}% · ${focusedStat.count}笔",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFamily,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    stats.forEach { stat ->
                        val isSelected = highlightedCategoryId == stat.category.id
                        CategoryBreakdownRow(
                            stat = stat,
                            isSelected = isSelected,
                            onClick = {
                                highlightedCategoryId = if (isSelected) null else stat.category.id
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryDonutCanvas(
    stats: List<CategoryStat>,
    highlightedCategoryId: String?,
    modifier: Modifier = Modifier,
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val guideColor = LocalLedgerColors.current.goldAccent.copy(alpha = 0.25f)
    var animationReady by remember(stats) { mutableStateOf(false) }
    LaunchedEffect(stats) { animationReady = true }

    val sweepProgress by animateFloatAsState(
        targetValue = if (animationReady) 1f else 0f,
        animationSpec = tween(durationMillis = 620),
        label = "donut_sweep",
    )

    Canvas(modifier = modifier) {
        val diameter = min(size.width, size.height)
        val strokeWidth = diameter * 0.145f
        val inset = strokeWidth / 2f + 4.dp.toPx()
        val arcSize = Size(diameter - inset * 2f, diameter - inset * 2f)
        val topLeft = Offset((size.width - arcSize.width) / 2f, (size.height - arcSize.height) / 2f)

        // Delicate inner editorial guide ring
        drawCircle(
            color = guideColor,
            radius = (arcSize.width / 2f) - strokeWidth * 0.72f,
            center = Offset(size.width / 2f, size.height / 2f),
            style = Stroke(
                width = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f), 0f),
            ),
        )

        drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth),
        )

        var startAngle = -90f
        val gap = if (stats.size > 1) 3f else 0f
        stats.forEach { stat ->
            val rawSweep = stat.share * 360f * sweepProgress
            val sweep = (rawSweep - gap).coerceAtLeast(1.5f)
            val isHighlighted = highlightedCategoryId == null || highlightedCategoryId == stat.category.id
            val segWidth = if (highlightedCategoryId == stat.category.id) strokeWidth * 1.16f else strokeWidth
            drawArc(
                color = stat.category.color.copy(alpha = if (isHighlighted) 1f else 0.28f),
                startAngle = startAngle,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = segWidth, cap = StrokeCap.Butt),
            )
            startAngle += rawSweep
        }
    }
}

@Composable
private fun CategoryBreakdownRow(
    stat: CategoryStat,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val semanticColors = LocalLedgerColors.current
    val pct = (stat.share * 100f).toInt().coerceIn(0, 100)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (isSelected) stat.category.color.copy(alpha = 0.08f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SquircleIconBadge(
            icon = stat.category.icon,
            tint = stat.category.color,
            contentDescription = stat.category.name,
            size = 40.dp,
            iconSize = 19.dp,
            cornerRadius = 13.dp,
            filled = isSelected,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stat.category.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${pct}% · ${stat.count}笔",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                SplitAmountText(
                    formattedAmount = LedgerFormatters.formatYuan(stat.totalCents),
                    style = LedgerAmountRow,
                    color = MaterialTheme.colorScheme.onSurface,
                    fractionalAlpha = 0.6f,
                    symbolScale = 0.78f,
                    fractionalScale = 0.78f,
                )
            }
            Spacer(modifier = Modifier.height(7.dp))
            LuxuryProgressBar(
                progress = stat.share,
                color = stat.category.color,
                trackColor = semanticColors.cardBorder.copy(alpha = 0.5f),
                height = 5.5.dp,
            )
        }
    }
}

@Composable
private fun HighlightTile(
    label: String,
    value: String,
    subtitle: String? = null,
    accentColor: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalLedgerColors.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, semanticColors.cardBorder.copy(alpha = 0.75f)),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color),
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CashflowBarChart(
    points: List<MonthlyTrendPoint>,
    compactLabels: Boolean,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalLedgerColors.current
    val gridColor = semanticColors.cardBorder.copy(alpha = 0.7f)
    val maxVal = points.maxOfOrNull { maxOf(it.expenseCents, it.incomeCents) }?.coerceAtLeast(100L) ?: 100L
    val peakExpenseIdx = points.indices.maxByOrNull { points[it].expenseCents }
        ?.takeIf { points[it].expenseCents > 0L }

    var animateBars by remember(points) { mutableStateOf(false) }
    LaunchedEffect(points) { animateBars = true }
    val growth by animateFloatAsState(
        targetValue = if (animateBars) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
        label = "bar_growth",
    )

    Column(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            val chartHeight = size.height
            val chartWidth = size.width
            val gridSteps = 3
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            for (i in 0..gridSteps) {
                val y = chartHeight * (i.toFloat() / gridSteps.toFloat())
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(chartWidth, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = if (i == gridSteps) null else dashEffect,
                )
            }

            if (points.isEmpty()) return@Canvas
            val slotWidth = chartWidth / points.size
            val barWidth = if (compactLabels) {
                (slotWidth * 0.29f).coerceIn(4.dp.toPx(), 9.dp.toPx())
            } else {
                (slotWidth * 0.25f).coerceIn(7.dp.toPx(), 16.dp.toPx())
            }
            val barGap = if (compactLabels) 2.dp.toPx() else 4.dp.toPx()
            val radius = CornerRadius(4.dp.toPx(), 4.dp.toPx())

            points.forEachIndexed { idx, pt ->
                val centerX = slotWidth * idx + slotWidth / 2f
                val expHeight = (pt.expenseCents.toFloat() / maxVal.toFloat()) * (chartHeight * 0.88f) * growth
                val incHeight = (pt.incomeCents.toFloat() / maxVal.toFloat()) * (chartHeight * 0.88f) * growth

                if (expHeight > 0f) {
                    val h = expHeight.coerceAtLeast(3.dp.toPx())
                    val topY = chartHeight - h
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(semanticColors.expense, semanticColors.expense.copy(alpha = 0.65f)),
                            startY = topY,
                            endY = chartHeight,
                        ),
                        topLeft = Offset(centerX - barWidth - barGap / 2f, topY),
                        size = Size(barWidth, h),
                        cornerRadius = radius,
                    )
                    if (idx == peakExpenseIdx && growth > 0.85f) {
                        drawCircle(
                            color = semanticColors.goldAccent,
                            radius = 2.5.dp.toPx(),
                            center = Offset(centerX - barWidth / 2f - barGap / 2f, (topY - 6.dp.toPx()).coerceAtLeast(3.dp.toPx())),
                        )
                    }
                }
                if (incHeight > 0f) {
                    val h = incHeight.coerceAtLeast(3.dp.toPx())
                    val topY = chartHeight - h
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(semanticColors.income, semanticColors.income.copy(alpha = 0.62f)),
                            startY = topY,
                            endY = chartHeight,
                        ),
                        topLeft = Offset(centerX + barGap / 2f, topY),
                        size = Size(barWidth, h),
                        cornerRadius = radius,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            points.forEachIndexed { idx, pt ->
                val isPeak = idx == peakExpenseIdx
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (compactLabels) pt.label.removeSuffix("月") else pt.label,
                        fontSize = if (compactLabels) 10.sp else 11.sp,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = if (isPeak) FontWeight.Bold else FontWeight.Normal,
                        color = if (isPeak) semanticColors.expense else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
