package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LedgerCatalog
import com.example.data.LedgerCategory
import com.example.data.LedgerDateUtils
import com.example.data.LedgerFormatters
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.ui.DailyTransactionGroup
import com.example.ui.LedgerDashboardState
import com.example.ui.components.CalendarHeatmapCard
import com.example.ui.components.EditorialHeroCard
import com.example.ui.components.LuxuryProgressBar
import com.example.ui.components.PaperCard
import com.example.ui.components.SplitAmountText
import com.example.ui.components.SquircleIconBadge
import com.example.ui.theme.LedgerAmountDisplay
import com.example.ui.theme.LedgerAmountMedium
import com.example.ui.theme.LedgerAmountRow
import com.example.ui.theme.LedgerEyebrowStyle
import com.example.ui.theme.LocalLedgerColors

@Composable
fun LedgerScreen(
    state: LedgerDashboardState,
    onShiftMonth: (Int) -> Unit,
    onSelectCalendarDay: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onFilterTypeChange: (TransactionType?) -> Unit,
    onOpenBudgetDialog: () -> Unit,
    onPostAllDueRecurring: () -> Unit,
    onAddClick: () -> Unit,
    onEditTransaction: (TransactionRecord) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalLedgerColors.current
    var showSearchBar by remember { mutableStateOf(false) }
    var isCalendarMode by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Editorial Masthead
        item(key = "masthead") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "QING LEDGER",
                        style = LedgerEyebrowStyle,
                        color = semanticColors.goldAccent,
                    )
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }

                Surface(
                    onClick = { isCalendarMode = !isCalendarMode },
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, semanticColors.cardBorder),
                    shadowElevation = if (semanticColors.isDark) 0.dp else 1.5.dp,
                    modifier = Modifier.testTag("toggle_calendar_mode_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (isCalendarMode) Icons.AutoMirrored.Rounded.FormatListBulleted else Icons.Rounded.CalendarMonth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isCalendarMode) stringResource(R.string.ledger_view_list)
                            else stringResource(R.string.ledger_view_calendar),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        // Signature Lacquer-Gold Hero Summary Card
        item(key = "hero_summary") {
            MonthlyHeroCard(
                state = state,
                onShiftMonth = onShiftMonth,
                onOpenBudgetDialog = onOpenBudgetDialog,
            )
        }

        // Due Recurring Bills Editorial Banner
        if (state.dueRecurringRules.isNotEmpty()) {
            item(key = "due_recurring_banner") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = semanticColors.goldContainer,
                    border = BorderStroke(1.dp, semanticColors.goldAccent.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SquircleIconBadge(
                            icon = Icons.Rounded.EventRepeat,
                            tint = semanticColors.goldAccent,
                            contentDescription = null,
                            size = 36.dp,
                            iconSize = 18.dp,
                            cornerRadius = 11.dp,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.recurring_due_banner, state.dueRecurringRules.size),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        Surface(
                            onClick = onPostAllDueRecurring,
                            shape = RoundedCornerShape(12.dp),
                            color = semanticColors.goldAccent,
                            modifier = Modifier.testTag("banner_post_all_due"),
                        ) {
                            Text(
                                text = stringResource(R.string.recurring_post_all),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                    }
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

            item(key = "calendar_day_records") {
                val dayItems = state.selectedDayTransactions
                if (dayItems.isEmpty()) {
                    PaperCard(
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(semanticColors.goldAccent.copy(alpha = 0.6f)),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "${state.selectedCalendarDayKey ?: ""} · ${stringResource(R.string.calendar_day_empty)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    val group = DailyTransactionGroup(
                        dayKey = state.selectedCalendarDayKey.orEmpty(),
                        headerLabel = LedgerDateUtils.formatDayHeader(dayItems.first().occurredAtMillis),
                        expenseCents = dayItems.filter { it.resolvedType() == TransactionType.EXPENSE }.sumOf { it.amountCents },
                        incomeCents = dayItems.filter { it.resolvedType() == TransactionType.INCOME }.sumOf { it.amountCents },
                        items = dayItems,
                    )
                    DailyGroupCard(
                        group = group,
                        customCategories = state.customCategories,
                        onEditTransaction = onEditTransaction,
                    )
                }
            }
        } else {
            // Refined Tactile Filter Strip + Search
            item(key = "filter_bar") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LedgerFilterPill(
                                label = stringResource(R.string.type_all),
                                selected = state.filterType == null,
                                testTag = "filter_all",
                                onClick = { onFilterTypeChange(null) },
                            )
                            LedgerFilterPill(
                                label = stringResource(R.string.type_expense),
                                selected = state.filterType == TransactionType.EXPENSE,
                                testTag = "filter_expense",
                                onClick = { onFilterTypeChange(TransactionType.EXPENSE) },
                            )
                            LedgerFilterPill(
                                label = stringResource(R.string.type_income),
                                selected = state.filterType == TransactionType.INCOME,
                                testTag = "filter_income",
                                onClick = { onFilterTypeChange(TransactionType.INCOME) },
                            )
                        }

                        Surface(
                            onClick = {
                                if (showSearchBar && state.searchQuery.isNotEmpty()) {
                                    onSearchQueryChange("")
                                }
                                showSearchBar = !showSearchBar
                            },
                            shape = CircleShape,
                            color = if (showSearchBar) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, semanticColors.cardBorder),
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("toggle_search_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (showSearchBar) Icons.Rounded.Close else Icons.Rounded.Search,
                                    contentDescription = stringResource(R.string.action_search),
                                    tint = if (showSearchBar) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = showSearchBar || state.searchQuery.isNotEmpty()) {
                        OutlinedTextField(
                            value = state.searchQuery,
                            onValueChange = onSearchQueryChange,
                            placeholder = {
                                Text(
                                    stringResource(R.string.ledger_search_placeholder),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            },
                            trailingIcon = if (state.searchQuery.isNotEmpty()) {
                                {
                                    IconButton(onClick = { onSearchQueryChange("") }) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.action_clear_search),
                                        )
                                    }
                                }
                            } else null,
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedBorderColor = semanticColors.cardBorder,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ledger_search_input"),
                        )
                    }
                }
            }

            when {
                state.isLoading -> {
                    item(key = "loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 56.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 2.5.dp,
                            )
                        }
                    }
                }

                state.errorMessage != null -> {
                    item(key = "error") {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = state.errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }

                state.dailyGroups.isEmpty() -> {
                    item(key = "empty") {
                        EmptyLedgerState(
                            isFiltered = state.searchQuery.isNotBlank() || state.filterType != null,
                            onAddClick = onAddClick,
                        )
                    }
                }

                else -> {
                    items(state.dailyGroups, key = { it.dayKey }) { group ->
                        DailyGroupCard(
                            group = group,
                            customCategories = state.customCategories,
                            onEditTransaction = onEditTransaction,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LedgerFilterPill(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val semanticColors = LocalLedgerColors.current
    val bgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "filter_bg",
    )
    val fgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "filter_fg",
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = bgColor,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) Color.Transparent else semanticColors.cardBorder,
        ),
        shadowElevation = if (selected && !semanticColors.isDark) 2.dp else 0.dp,
        modifier = Modifier.testTag(testTag),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = fgColor,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
        )
    }
}

@Composable
private fun MonthlyHeroCard(
    state: LedgerDashboardState,
    onShiftMonth: (Int) -> Unit,
    onOpenBudgetDialog: () -> Unit,
) {
    val semanticColors = LocalLedgerColors.current

    EditorialHeroCard {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Month selector pill row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.11f),
                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.16f)),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { onShiftMonth(-1) }
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .testTag("prev_month_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = stringResource(R.string.action_prev_month),
                                tint = semanticColors.onHero,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Text(
                            text = LedgerDateUtils.formatChineseYearMonth(state.selectedMonth),
                            style = MaterialTheme.typography.titleSmall,
                            color = semanticColors.onHero,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { onShiftMonth(1) }
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .testTag("next_month_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = stringResource(R.string.action_next_month),
                                tint = semanticColors.onHero,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                // Subtle record count seal
                Text(
                    text = "${state.dailyGroups.sumOf { it.items.size }} 笔账目",
                    style = MaterialTheme.typography.labelSmall,
                    color = semanticColors.heroGoldLine,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = stringResource(R.string.summary_monthly_expense),
                style = MaterialTheme.typography.labelMedium,
                color = semanticColors.onHeroMuted,
            )
            Spacer(modifier = Modifier.height(2.dp))
            SplitAmountText(
                formattedAmount = LedgerFormatters.formatYuan(state.monthlyExpenseCents),
                style = LedgerAmountDisplay,
                color = semanticColors.onHero,
                fractionalAlpha = 0.62f,
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Frosted Glass Income | Balance Dock
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.White.copy(alpha = 0.09f),
                border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.14f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.summary_monthly_income),
                            style = MaterialTheme.typography.labelSmall,
                            color = semanticColors.onHeroMuted,
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        SplitAmountText(
                            formattedAmount = LedgerFormatters.formatYuan(state.monthlyIncomeCents),
                            style = LedgerAmountMedium,
                            color = semanticColors.onHero,
                            fractionalAlpha = 0.65f,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .width(1.dp)
                            .height(30.dp)
                            .background(Color.White.copy(alpha = 0.16f)),
                    )

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.summary_monthly_balance),
                            style = MaterialTheme.typography.labelSmall,
                            color = semanticColors.onHeroMuted,
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        SplitAmountText(
                            formattedAmount = LedgerFormatters.formatYuan(state.monthlyBalanceCents, showSign = true),
                            style = LedgerAmountMedium,
                            color = semanticColors.heroGoldLine,
                            fractionalAlpha = 0.72f,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Budget Gauge Interactive Strip
            Surface(
                onClick = onOpenBudgetDialog,
                shape = RoundedCornerShape(16.dp),
                color = Color.White.copy(alpha = 0.11f),
                border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.14f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("budget_card_button"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    val limit = state.monthlyBudgetLimitCents
                    if (limit == null || limit <= 0L) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.budget_not_set),
                                style = MaterialTheme.typography.labelMedium,
                                color = semanticColors.onHeroMuted,
                            )
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = stringResource(R.string.budget_label),
                                tint = semanticColors.heroGoldLine,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else {
                        val rawProgress = state.monthlyExpenseCents.toFloat() / limit.toFloat()
                        val remaining = limit - state.monthlyExpenseCents
                        val pct = (rawProgress * 100f).toInt().coerceAtLeast(0)
                        val barColor = when {
                            rawProgress >= 1f -> Color(0xFFFF8F7A)
                            rawProgress >= 0.8f -> semanticColors.heroGoldLine
                            else -> Color(0xFF7BE6C4)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${stringResource(R.string.budget_label)} ${LedgerFormatters.formatYuan(limit)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = semanticColors.onHero,
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = barColor.copy(alpha = 0.22f),
                                ) {
                                    Text(
                                        text = "$pct%",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = barColor,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                                    )
                                }
                            }
                            Text(
                                text = if (remaining >= 0L) {
                                    stringResource(R.string.budget_remaining, LedgerFormatters.formatYuan(remaining))
                                } else {
                                    stringResource(R.string.budget_exceeded, LedgerFormatters.formatYuan(-remaining))
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (remaining < 0L) Color(0xFFFFB4A2) else semanticColors.onHero,
                            )
                        }
                        Spacer(modifier = Modifier.height(9.dp))
                        LuxuryProgressBar(
                            progress = rawProgress,
                            color = barColor,
                            trackColor = Color.White.copy(alpha = 0.18f),
                            height = 6.dp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyGroupCard(
    group: DailyTransactionGroup,
    customCategories: List<LedgerCategory>,
    onEditTransaction: (TransactionRecord) -> Unit,
) {
    val semanticColors = LocalLedgerColors.current

    PaperCard(
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(horizontal = 18.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = group.headerLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (group.incomeCents > 0L) {
                    Text(
                        text = "收 ${LedgerFormatters.formatYuan(group.incomeCents)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = semanticColors.income,
                    )
                }
                if (group.expenseCents > 0L) {
                    Text(
                        text = "支 ${LedgerFormatters.formatYuan(group.expenseCents)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        HorizontalDivider(color = semanticColors.cardBorder.copy(alpha = 0.65f))

        group.items.forEachIndexed { index, record ->
            TransactionRowItem(
                record = record,
                customCategories = customCategories,
                onClick = { onEditTransaction(record) },
            )
            if (index < group.items.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = 74.dp, end = 18.dp),
                    color = semanticColors.cardBorder.copy(alpha = 0.55f),
                )
            }
        }
    }
}

@Composable
private fun TransactionRowItem(
    record: TransactionRecord,
    customCategories: List<LedgerCategory>,
    onClick: () -> Unit,
) {
    val semanticColors = LocalLedgerColors.current
    val type = record.resolvedType()
    val category = LedgerCatalog.findCategory(record.categoryId, type, customCategories)
    val amountText = when (type) {
        TransactionType.EXPENSE -> "-${LedgerFormatters.formatYuan(record.amountCents)}"
        TransactionType.INCOME -> "+${LedgerFormatters.formatYuan(record.amountCents)}"
        TransactionType.TRANSFER -> LedgerFormatters.formatYuan(record.amountCents)
    }
    val amountColor = when (type) {
        TransactionType.EXPENSE -> MaterialTheme.colorScheme.onSurface
        TransactionType.INCOME -> semanticColors.income
        TransactionType.TRANSFER -> semanticColors.transfer
    }
    val subtitle = if (type == TransactionType.TRANSFER && !record.toAccountName.isNullOrBlank()) {
        "${record.accountName} → ${record.toAccountName} · ${LedgerDateUtils.formatTime(record.occurredAtMillis)}"
    } else {
        "${category.name} · ${record.accountName} · ${LedgerDateUtils.formatTime(record.occurredAtMillis)}"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp)
            .testTag("transaction_row_${record.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SquircleIconBadge(
            icon = category.icon,
            tint = category.color,
            contentDescription = category.name,
            size = 44.dp,
            iconSize = 21.dp,
            cornerRadius = 15.dp,
        )

        Spacer(modifier = Modifier.width(13.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = record.note.ifBlank { category.name },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        SplitAmountText(
            formattedAmount = amountText,
            style = LedgerAmountRow,
            color = amountColor,
            fractionalAlpha = 0.6f,
            symbolScale = 0.78f,
            fractionalScale = 0.78f,
        )
    }
}

@Composable
private fun EmptyLedgerState(
    isFiltered: Boolean,
    onAddClick: () -> Unit,
) {
    val semanticColors = LocalLedgerColors.current
    PaperCard(
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, semanticColors.cardBorder),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_empty_ledger_1797233456801),
                    contentDescription = stringResource(R.string.ledger_empty_cd),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(204.dp)
                        .aspectRatio(4f / 3f),
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = if (isFiltered) stringResource(R.string.ledger_empty_search)
                else stringResource(R.string.ledger_empty_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!isFiltered) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.ledger_empty_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = onAddClick,
                    shape = RoundedCornerShape(15.dp),
                    modifier = Modifier.testTag("empty_state_add_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.ledger_first_record_cta))
                }
            }
        }
    }
}
