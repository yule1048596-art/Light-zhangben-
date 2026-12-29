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
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.ui.LedgerDashboardState
import com.example.ui.components.CalendarHeatmapCard
import com.example.ui.components.LedgerAmountCounter
import com.example.ui.components.TransactionListRow
import com.example.ui.theme.LocalLedgerColors
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiBarGroup
import ui.feice.mochi.basic.MochiBarGroupItem
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.MochiSearchBar
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.content.MochiRoomAxis
import ui.feice.mochi.effect.content.MochiRoomVisibility
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import ui.feice.mochi.theme.MochiTheme

@Composable
fun LedgerScreen(
    state: LedgerDashboardState,
    onShiftMonth: (Int) -> Unit,
    onOpenMonthPicker: () -> Unit,
    onSelectCalendarDay: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onFilterTypeChange: (TransactionType?) -> Unit,
    onOpenBudgetDialog: () -> Unit,
    onOpenRecurringManager: () -> Unit,
    onPostAllDueRecurring: () -> Unit,
    onAddClick: () -> Unit,
    onEditTransaction: (TransactionRecord) -> Unit,
    onOpenRefundTransaction: (TransactionRecord) -> Unit,
    onSwipeDeleteTransaction: (TransactionRecord) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = LocalLedgerColors.current
    var showSearchBar by rememberSaveable { mutableStateOf(false) }
    var isCalendarMode by rememberSaveable { mutableStateOf(false) }
    val filterItems = remember { persistentListOf("全部", "支出", "收入") }
    val selectedFilterIdx = when (state.filterType) {
        null -> 0
        TransactionType.EXPENSE -> 1
        TransactionType.INCOME -> 2
        TransactionType.TRANSFER -> 0
    }

    MochiLazyCompactTitleScaffold(
        title = LedgerDateUtils.formatChineseYearMonth(state.selectedMonth),
        modifier = modifier,
        navigationIcon = {
            MochiBarGroup(navId = "period.step") {
                MochiBarGroupItem(
                    onClick = { onShiftMonth(-1) },
                    navId = "period.prev",
                    contentKey = "chevron-left",
                    modifier = Modifier.testTag("prev_month_button"),
                ) { MochiLucideIcon("chevron-left", optical = false, contentDescription = stringResource(R.string.action_prev_month)) }
                MochiBarGroupItem(
                    onClick = { onShiftMonth(1) },
                    navId = "period.next",
                    contentKey = "chevron-right",
                    modifier = Modifier.testTag("next_month_button"),
                ) { MochiLucideIcon("chevron-right", optical = false, contentDescription = stringResource(R.string.action_next_month)) }
            }
        },
        actions = {
            MochiBarGroup(navId = "ledger.tools") {
                MochiBarGroupItem(
                    onClick = onOpenMonthPicker,
                    navId = "period.picker",
                    contentKey = "calendar-days",
                    modifier = Modifier.testTag("ledger_month_picker_button"),
                ) {
                    MochiLucideIcon(
                        "calendar-days",
                        contentDescription = stringResource(R.string.action_pick_month),
                    )
                }
                MochiBarGroupItem(
                    onClick = {
                        if (isCalendarMode) isCalendarMode = false
                        if (showSearchBar && state.searchQuery.isNotEmpty()) onSearchQueryChange("")
                        showSearchBar = !showSearchBar
                    },
                    navId = "ledger.search",
                    contentKey = if (showSearchBar) "x" else "search",
                    modifier = Modifier.testTag("toggle_search_button"),
                ) {
                    MochiBlurCrossfade(showSearchBar) { active ->
                        MochiLucideIcon(if (active) "x" else "search", optical = false, contentDescription = stringResource(R.string.action_search))
                    }
                }
            }
        },
    ) {
        item(key = "monthly_readout_stage") {
            Column(modifier = Modifier.fillMaxWidth()) {
                MochiRoomVisibility(visible = showSearchBar && !isCalendarMode, axis = MochiRoomAxis.Vertical) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        MochiSearchBar(
                            query = state.searchQuery,
                            onQueryChange = onSearchQueryChange,
                            placeholder = stringResource(R.string.ledger_search_placeholder),
                            onCancel = {
                                showSearchBar = false
                                if (state.searchQuery.isNotEmpty()) onSearchQueryChange("")
                            },
                            modifier = Modifier.fillMaxWidth().testTag("ledger_search_input"),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
                MonthlyReadoutStage(
                    state = state,
                    isCalendarMode = isCalendarMode,
                    onToggleCalendarMode = {
                        if (!isCalendarMode && showSearchBar) {
                            showSearchBar = false
                            if (state.searchQuery.isNotEmpty()) onSearchQueryChange("")
                        }
                        isCalendarMode = !isCalendarMode
                    },
                    onOpenBudgetDialog = onOpenBudgetDialog,
                    onOpenRecurringManager = onOpenRecurringManager,
                )
            }
        }

        if (state.dueRecurringRules.isNotEmpty()) {
            item(key = "due_recurring_banner") {
                MochiListCard {
                    MochiListRow(
                        title = stringResource(R.string.recurring_due_banner, state.dueRecurringRules.size),
                        leading = { MochiLucideIcon("repeat", tint = semantic.warning) },
                        trailing = {
                            MochiButton(
                                onClick = onPostAllDueRecurring,
                                style = MochiButtonStyle.Tonal,
                                modifier = Modifier.testTag("banner_post_all_due"),
                            ) { Text(stringResource(R.string.recurring_post_all)) }
                        },
                    )
                }
            }
        }

        if (isCalendarMode) {
            item(key = "calendar_heatmap") {
                CalendarHeatmapCard(
                    cells = state.calendarCells,
                    selectedDayKey = state.selectedCalendarDayKey,
                    onSelectDay = onSelectCalendarDay,
                )
            }
            val dayItems = state.selectedDayTransactions
            if (dayItems.isEmpty()) {
                item(key = "calendar_empty") {
                    Box(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 208.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        MochiEmptyState(
                            title = state.selectedCalendarDayKey ?: "当日无账目",
                            message = stringResource(R.string.calendar_day_empty),
                            icon = { MochiLucideIcon("calendar", size = 44.dp) },
                        )
                    }
                }
            } else {
                mochiListSection(
                    key = "cal_day_${state.selectedCalendarDayKey}",
                    header = state.selectedCalendarDayKey ?: "当日账单",
                ) {
                    rows(dayItems, key = { it.id }) { record ->
                        TransactionListRow(
                            record = record,
                            customCategories = state.customCategories,
                            onClick = { onEditTransaction(record) },
                            onOpenRefund = { onOpenRefundTransaction(record) },
                            onSwipeDelete = { onSwipeDeleteTransaction(record) },
                        )
                    }
                }
            }
            item(key = "calendar_fab_clearance") {
                Spacer(modifier = Modifier.height(64.dp))
            }
        } else {
            item(key = "filter_segment") {
                MochiSegmentedControl(
                    selectedIndex = selectedFilterIdx,
                    onSelect = { idx ->
                        val next = when (idx) {
                            1 -> TransactionType.EXPENSE
                            2 -> TransactionType.INCOME
                            else -> null
                        }
                        onFilterTypeChange(next)
                    },
                    items = filterItems,
                    modifier = Modifier.fillMaxWidth().testTag("ledger_filter_segment"),
                )
            }

            if (state.dailyGroups.isEmpty()) {
                item(key = "ledger_empty") {
                    val isSearching = state.searchQuery.isNotBlank() || state.filterType != null
                    Box(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 208.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        MochiEmptyState(
                            title = if (isSearching) stringResource(R.string.ledger_empty_search) else stringResource(R.string.ledger_empty_title),
                            message = if (isSearching) "更换筛选条件或搜索关键词再试试" else "点右下角加号记下第一笔收支",
                            icon = { MochiLucideIcon("receipt-text", size = 44.dp) },
                            action = if (!isSearching) {
                                {
                                    MochiButton(onClick = onAddClick, style = MochiButtonStyle.Tonal) {
                                        Text(stringResource(R.string.ledger_first_record_cta))
                                    }
                                }
                            } else null,
                        )
                    }
                }
            } else {
                state.dailyGroups.forEach { group ->
                    mochiListSection(key = "day_${group.dayKey}", header = group.headerLabel) {
                        rows(group.items, key = { it.id }) { record ->
                            TransactionListRow(
                                record = record,
                                customCategories = state.customCategories,
                                onClick = { onEditTransaction(record) },
                                onOpenRefund = { onOpenRefundTransaction(record) },
                                onSwipeDelete = { onSwipeDeleteTransaction(record) },
                            )
                        }
                    }
                }
                item(key = "fab_clearance") {
                    Spacer(modifier = Modifier.height(64.dp))
                }
            }
        }
    }
}

@Composable
private fun MonthlyReadoutStage(
    state: LedgerDashboardState,
    isCalendarMode: Boolean,
    onToggleCalendarMode: () -> Unit,
    onOpenBudgetDialog: () -> Unit,
    onOpenRecurringManager: () -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val semantic = LocalLedgerColors.current

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.summary_monthly_expense),
                    style = MochiTheme.textStyles.subhead,
                    color = cs.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.stats_total_records, state.monthlyRecordCount),
                    style = MochiTheme.textStyles.footnote,
                    color = cs.onSurfaceVariant,
                )
            }
            MochiChip(
                label = if (isCalendarMode) stringResource(R.string.ledger_view_list) else stringResource(R.string.ledger_view_calendar),
                selected = isCalendarMode,
                onClick = onToggleCalendarMode,
                modifier = Modifier.testTag("toggle_calendar_mode_button"),
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        LedgerAmountCounter(cents = state.monthlyExpenseCents, style = MochiTheme.textStyles.displaySmall, color = cs.onSurface)
        Spacer(modifier = Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column {
                Text(stringResource(R.string.summary_monthly_income), style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                Spacer(modifier = Modifier.height(2.dp))
                LedgerAmountCounter(state.monthlyIncomeCents, style = MochiTheme.textStyles.titleMedium, color = semantic.income)
            }
            Column {
                Text(stringResource(R.string.summary_monthly_balance), style = MochiTheme.textStyles.footnote, color = cs.onSurfaceVariant)
                Spacer(modifier = Modifier.height(2.dp))
                LedgerAmountCounter(
                    state.monthlyBalanceCents,
                    style = MochiTheme.textStyles.titleMedium,
                    color = if (state.monthlyBalanceCents < 0L) semantic.expense else cs.onSurface,
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        val budgetLimit = state.monthlyBudgetLimitCents
        MochiListCard {
            if (budgetLimit != null && budgetLimit > 0L) {
                val ratio = (state.monthlyExpenseCents.toFloat() / budgetLimit.toFloat()).coerceIn(0f, 1f)
                val remaining = budgetLimit - state.monthlyExpenseCents
                val over = remaining < 0L
                Column(modifier = Modifier.fillMaxWidth()) {
                    MochiListRow(
                        title = stringResource(R.string.budget_label),
                        subtitle = if (over) stringResource(R.string.budget_exceeded, LedgerFormatters.formatYuan(-remaining))
                        else stringResource(R.string.budget_remaining, LedgerFormatters.formatYuan(remaining)),
                        value = LedgerFormatters.formatYuan(budgetLimit),
                        chevron = true,
                        onClick = onOpenBudgetDialog,
                        modifier = Modifier.testTag("budget_row_button"),
                    )
                    MochiProgressBar(
                        progress = ratio,
                        color = if (over) cs.error else cs.primary,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    )
                }
            } else {
                MochiListRow(
                    title = stringResource(R.string.budget_monthly_title),
                    value = stringResource(R.string.action_go_set),
                    chevron = true,
                    onClick = onOpenBudgetDialog,
                    modifier = Modifier.testTag("budget_row_button"),
                )
            }
            val fixedActive = state.activeRecurringCount
            MochiListRow(
                title = stringResource(R.string.recurring_section_title),
                value = if (fixedActive > 0) {
                    "${fixedActive} 项，¥${LedgerFormatters.formatCompactYuan(state.monthlyFixedExpenseCents)}/月"
                } else {
                    stringResource(R.string.action_go_set)
                },
                chevron = true,
                onClick = onOpenRecurringManager,
                modifier = Modifier.testTag("ledger_fixed_expense_entry"),
            )
        }
    }
}
