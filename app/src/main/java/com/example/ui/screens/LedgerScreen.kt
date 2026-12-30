package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LedgerDateUtils
import com.example.data.LedgerFormatters
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.ui.LedgerDashboardState
import com.example.ui.components.CalendarHeatmapCard
import com.example.ui.components.CompactMonthPopoverPicker
import com.example.ui.components.LedgerAmountCounter
import com.example.ui.components.TransactionListRow
import com.example.ui.theme.LocalLedgerColors
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.anim.MochiMotionTokens
import ui.feice.mochi.basic.MochiAlign
import ui.feice.mochi.basic.MochiBarGroup
import ui.feice.mochi.basic.MochiBarGroupItem
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiPopoverBox
import ui.feice.mochi.basic.MochiPopoverDefaults
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.MochiSearchBar
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.content.MochiRoomAxis
import ui.feice.mochi.effect.content.MochiRoomVisibility
import ui.feice.mochi.effect.elastic.mochiPressDeform
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.navigation.MochiCompactTitleScaffold
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.theme.MochiTheme

@Composable
fun LedgerScreen(
    state: LedgerDashboardState,
    onSelectMonth: (String) -> Unit,
    onSelectCalendarDay: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onFilterTypeChange: (TransactionType?) -> Unit,
    onOpenBudgetDialog: () -> Unit,
    onPostAllDueRecurring: () -> Unit,
    onAddClick: () -> Unit,
    onEditTransaction: (TransactionRecord) -> Unit,
    onOpenRefundTransaction: (TransactionRecord) -> Unit,
    onSwipeDeleteTransaction: (TransactionRecord) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = LocalLedgerColors.current
    val cs = MochiTheme.colorScheme
    val barColors = MochiButtonDefaults.barColors()
    val monthLabel = LedgerDateUtils.formatChineseYearMonth(state.selectedMonth)
    val popupPanelColor = if (cs.isDark) cs.surfaceContainerHigh else cs.surfaceContainerLowest
    val anchorHeight = MochiButtonDefaults.BarItemSize
    var monthPopoverExpanded by remember { mutableStateOf(false) }
    var showSearchBar by rememberSaveable { mutableStateOf(false) }
    var isCalendarMode by rememberSaveable { mutableStateOf(false) }
    val filterItems = remember { persistentListOf("全部", "支出", "收入") }
    val selectedFilterIdx = when (state.filterType) {
        null -> 0
        TransactionType.EXPENSE -> 1
        TransactionType.INCOME -> 2
        TransactionType.TRANSFER -> 0
    }

    val scrollState = rememberScrollState()
    LaunchedEffect(isCalendarMode) {
        if (isCalendarMode && scrollState.value > 0) {
            scrollState.animateScrollTo(0)
        }
    }

    MochiCompactTitleScaffold(
        title = "",
        modifier = modifier,
        scrollState = scrollState,
        contentSpacing = 0.dp,
        navigationIcon = {
            MochiPopoverBox(
                expanded = monthPopoverExpanded,
                onExpandedChange = { monthPopoverExpanded = it },
                width = 304.dp,
                align = MochiAlign.Start,
                anchorCornerRadius = anchorHeight / 2,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                colors = MochiPopoverDefaults.colors(
                    panel = popupPanelColor,
                    content = cs.onSurface,
                ),
                popover = {
                    CompactMonthPopoverPicker(
                        selectedMonth = state.selectedMonth,
                        monthRecordCounts = state.monthRecordCounts,
                        yearSummaries = state.yearSummaries,
                        onSelectMonth = { ym ->
                            onSelectMonth(ym)
                            monthPopoverExpanded = false
                        },
                    )
                },
            ) {
                Row(
                    modifier = Modifier
                        .height(anchorHeight)
                        .mochiPressDeform(scale = 0.96f, follow = 0.dp)
                        .background(barColors.container, MochiCapsule)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { monthPopoverExpanded = !monthPopoverExpanded },
                        )
                        .padding(MochiButtonDefaults.BarContentPadding)
                        .testTag("ledger_month_picker_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = monthLabel,
                        style = MochiTheme.textStyles.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = if (monthPopoverExpanded) cs.primary else barColors.content,
                        maxLines = 1,
                    )
                    MochiLucideIcon(
                        name = "chevron-down",
                        tint = if (monthPopoverExpanded) cs.primary else cs.onSurfaceVariant,
                        size = 14.dp,
                    )
                }
            }
        },
        actions = {
            MochiBarGroup(navId = "ledger.tools") {
                MochiBarGroupItem(
                    onClick = {
                        if (!isCalendarMode && showSearchBar) {
                            showSearchBar = false
                            if (state.searchQuery.isNotEmpty()) onSearchQueryChange("")
                        }
                        isCalendarMode = !isCalendarMode
                    },
                    navId = "ledger.view",
                    contentKey = if (isCalendarMode) "list" else "calendar",
                    modifier = Modifier.testTag("toggle_calendar_mode_button"),
                ) {
                    MochiBlurCrossfade(isCalendarMode) { calendarActive ->
                        MochiLucideIcon(
                            if (calendarActive) "list" else "calendar",
                            contentDescription = if (calendarActive) stringResource(R.string.ledger_view_list) else stringResource(R.string.ledger_view_calendar),
                        )
                    }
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
                        Spacer(modifier = Modifier.height(10.dp))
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
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
                MonthlyReadoutStage(
                    state = state,
                    isCalendarMode = isCalendarMode,
                    showSearchBar = showSearchBar,
                    onClearFilter = { onFilterTypeChange(null) },
                    onOpenBudgetDialog = onOpenBudgetDialog,
                )
                AnimatedVisibility(
                    visible = isCalendarMode,
                    enter = expandVertically(
                        animationSpec = spring(dampingRatio = 0.88f, stiffness = 380f),
                        expandFrom = Alignment.Top,
                    ) + fadeIn(
                        animationSpec = MochiMotionTokens.Fade,
                    ),
                    exit = shrinkVertically(
                        animationSpec = spring(dampingRatio = 0.94f, stiffness = 460f),
                        shrinkTowards = Alignment.Top,
                    ) + fadeOut(
                        animationSpec = MochiMotionTokens.FadeOut,
                    ),
                ) {
                    val cardScale by transition.animateFloat(
                        transitionSpec = {
                            if (targetState == EnterExitState.Visible) {
                                MochiMotionTokens.Present
                            } else {
                                MochiMotionTokens.QuickSettle
                            }
                        },
                        label = "calendar_card_scale",
                    ) { stateValue ->
                        if (stateValue == EnterExitState.Visible) 1f else 0.96f
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                scaleX = cardScale
                                scaleY = cardScale
                                transformOrigin = TransformOrigin(0.5f, 0f)
                            },
                    ) {
                        Spacer(modifier = Modifier.height(14.dp))
                        CalendarHeatmapCard(
                            cells = state.calendarCells,
                            selectedDayKey = state.selectedCalendarDayKey,
                            onSelectDay = onSelectCalendarDay,
                        )
                    }
                }

        AnimatedVisibility(
            visible = state.dueRecurringRules.isNotEmpty(),
            enter = expandVertically(
                animationSpec = spring(dampingRatio = 0.90f, stiffness = 400f),
                expandFrom = Alignment.Top,
            ) + fadeIn(MochiMotionTokens.Fade),
            exit = shrinkVertically(
                animationSpec = spring(dampingRatio = 0.94f, stiffness = 460f),
                shrinkTowards = Alignment.Top,
            ) + fadeOut(MochiMotionTokens.FadeOut),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(16.dp))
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

        state.dailyGroups.forEach { group ->
            key("day_${group.dayKey}") {
                val groupVisible = !isCalendarMode || group.dayKey == state.selectedCalendarDayKey
                AnimatedVisibility(
                    visible = groupVisible,
                    enter = expandVertically(
                        animationSpec = spring(dampingRatio = 0.90f, stiffness = 400f),
                        expandFrom = Alignment.Top,
                    ) + fadeIn(MochiMotionTokens.Fade),
                    exit = shrinkVertically(
                        animationSpec = spring(dampingRatio = 0.94f, stiffness = 460f),
                        shrinkTowards = Alignment.Top,
                    ) + fadeOut(MochiMotionTokens.FadeOut),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(modifier = Modifier.height(18.dp))
                        MochiListSection(header = group.headerLabel) {
                            group.items.forEach { record ->
                                key(record.id) {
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
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = isCalendarMode && state.selectedDayTransactions.isEmpty(),
            enter = expandVertically(
                animationSpec = spring(dampingRatio = 0.90f, stiffness = 400f),
                expandFrom = Alignment.Top,
            ) + fadeIn(MochiMotionTokens.Fade),
            exit = shrinkVertically(
                animationSpec = spring(dampingRatio = 0.94f, stiffness = 460f),
                shrinkTowards = Alignment.Top,
            ) + fadeOut(MochiMotionTokens.FadeOut),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(14.dp))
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
        }

        AnimatedVisibility(
            visible = !isCalendarMode && state.dailyGroups.isEmpty(),
            enter = expandVertically(
                animationSpec = spring(dampingRatio = 0.90f, stiffness = 400f),
                expandFrom = Alignment.Top,
            ) + fadeIn(MochiMotionTokens.Fade),
            exit = shrinkVertically(
                animationSpec = spring(dampingRatio = 0.94f, stiffness = 460f),
                shrinkTowards = Alignment.Top,
            ) + fadeOut(MochiMotionTokens.FadeOut),
        ) {
            val isSearching = state.searchQuery.isNotBlank() || state.filterType != null
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(14.dp))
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
        }

        if (isCalendarMode || state.dailyGroups.isNotEmpty()) {
            Spacer(modifier = Modifier.height(80.dp))
        }
    }
}

@Composable
private fun MonthlyReadoutStage(
    state: LedgerDashboardState,
    isCalendarMode: Boolean,
    showSearchBar: Boolean,
    onClearFilter: () -> Unit,
    onOpenBudgetDialog: () -> Unit,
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
            if (!isCalendarMode && !showSearchBar && state.filterType != null) {
                MochiChip(
                    label = if (state.filterType == TransactionType.EXPENSE) "仅支出 ×" else "仅收入 ×",
                    selected = true,
                    onClick = onClearFilter,
                    modifier = Modifier.testTag("ledger_active_filter_chip"),
                )
            }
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
        val budgetLimit = state.monthlyBudgetLimitCents
        if (budgetLimit != null && budgetLimit > 0L) {
            val ratio = (state.monthlyExpenseCents.toFloat() / budgetLimit.toFloat()).coerceIn(0f, 1f)
            val pct = ((state.monthlyExpenseCents.toDouble() / budgetLimit.toDouble()) * 100.0).toInt().coerceAtLeast(0)
            val remaining = budgetLimit - state.monthlyExpenseCents
            val over = remaining < 0L
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .mochiPressDeform(scale = 0.985f, follow = 0.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onOpenBudgetDialog,
                    )
                    .testTag("budget_row_button"),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.budget_label),
                            style = MochiTheme.textStyles.footnote,
                            color = cs.onSurfaceVariant,
                        )
                        Text(
                            text = if (over) {
                                stringResource(R.string.budget_exceeded, LedgerFormatters.formatYuan(-remaining))
                            } else {
                                stringResource(R.string.budget_remaining, LedgerFormatters.formatYuan(remaining))
                            },
                            style = MochiTheme.textStyles.footnote,
                            color = if (over) cs.error else cs.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = "$pct%",
                        style = MochiTheme.textStyles.footnote,
                        color = if (over) cs.error else cs.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                MochiProgressBar(
                    progress = ratio,
                    color = if (over) cs.error else cs.primary,
                )
            }
        }
    }
}
