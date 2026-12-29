package com.example.ui.components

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LedgerDateUtils
import com.example.ui.StatsPeriodMode
import com.example.ui.YearSummaryData
import com.example.ui.theme.tabular
import java.util.Locale
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiChipGroup
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetScaffold
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.effect.elastic.mochiPressDeform
import ui.feice.mochi.effect.glow.mochiPressGlow
import ui.feice.mochi.effect.glow.rememberMochiGlowState
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.picker.MochiCalendar
import ui.feice.mochi.picker.MochiDate
import ui.feice.mochi.picker.MochiDateSelection
import ui.feice.mochi.picker.MochiWheelPicker
import ui.feice.mochi.picker.MochiWheelPickerGroup
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.emphasized

private const val MIN_PICKER_YEAR = 2000
private const val MAX_PICKER_YEAR = 2099

@Composable
fun PeriodPickerSheet(
    state: MochiSheetState,
    mode: StatsPeriodMode,
    selectedMonth: String,
    selectedYear: Int,
    selectedDayKey: String,
    monthRecordCounts: Map<String, Int>,
    yearSummaries: Map<Int, YearSummaryData>,
    onSelectMonth: (String) -> Unit,
    onSelectYear: (Int) -> Unit,
    onSelectDay: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetTitle = when (mode) {
        StatsPeriodMode.DAILY -> "选择日期"
        StatsPeriodMode.MONTHLY -> "选择月份"
        StatsPeriodMode.ANNUAL -> "选择年份"
    }
    val todayActionLabel = when (mode) {
        StatsPeriodMode.DAILY -> "今天"
        StatsPeriodMode.MONTHLY -> "本月"
        StatsPeriodMode.ANNUAL -> "今年"
    }
    MochiSheet(state = state, onDismiss = onDismiss) {
        MochiSheetScaffold(
            header = {
                MochiSheetHeader(
                    title = sheetTitle,
                    navigationIcon = {
                        MochiBarIconButton(onClick = { state.hide() }, modifier = Modifier.testTag("period_picker_close")) {
                            MochiLucideIcon("x", optical = false, contentDescription = stringResource(R.string.action_close))
                        }
                    },
                    actions = {
                        MochiBarButton(
                            text = todayActionLabel,
                            onClick = {
                                when (mode) {
                                    StatsPeriodMode.DAILY -> onSelectDay(LedgerDateUtils.todayKey())
                                    StatsPeriodMode.MONTHLY -> onSelectMonth(LedgerDateUtils.currentYearMonth())
                                    StatsPeriodMode.ANNUAL -> onSelectYear(LedgerDateUtils.currentYear())
                                }
                                state.hide()
                            },
                            modifier = Modifier.testTag("period_picker_jump_current"),
                        )
                    },
                )
            },
        ) {
            when (mode) {
                StatsPeriodMode.MONTHLY -> MonthGridPickerContent(
                    selectedMonth = selectedMonth,
                    monthRecordCounts = monthRecordCounts,
                    yearSummaries = yearSummaries,
                    onPickMonth = { ym -> onSelectMonth(ym); state.hide() },
                )
                StatsPeriodMode.DAILY -> DayCalendarPickerContent(
                    selectedDayKey = selectedDayKey,
                    onPickDay = { dayKey -> onSelectDay(dayKey); state.hide() },
                )
                StatsPeriodMode.ANNUAL -> YearGridPickerContent(
                    selectedYear = selectedYear,
                    yearSummaries = yearSummaries,
                    onPickYear = { year -> onSelectYear(year); state.hide() },
                )
            }
        }
    }
}

@Composable
private fun MonthGridPickerContent(
    selectedMonth: String,
    monthRecordCounts: Map<String, Int>,
    yearSummaries: Map<Int, YearSummaryData>,
    onPickMonth: (String) -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val currentYm = remember { LedgerDateUtils.currentYearMonth() }
    var displayYear by remember(selectedMonth) { mutableIntStateOf(LedgerDateUtils.yearOf(selectedMonth)) }
    var showYearWheel by remember { mutableStateOf(false) }
    val yearLabels = remember { (MIN_PICKER_YEAR..MAX_PICKER_YEAR).map { "${it}年" }.toImmutableList() }
    val yearRecordCount = yearSummaries[displayYear]?.recordCount ?: 0

    MochiListCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MochiIconButton(
                    onClick = { if (displayYear > MIN_PICKER_YEAR) displayYear -= 1 },
                    enabled = displayYear > MIN_PICKER_YEAR,
                    style = MochiButtonStyle.Tonal,
                    size = 36.dp,
                    modifier = Modifier.testTag("month_picker_prev_year"),
                ) {
                    MochiLucideIcon("chevron-left", optical = false, contentDescription = stringResource(R.string.action_prev_year))
                }
                val yearPillShape = MochiRoundedRectangle(12.dp)
                val yearGlow = rememberMochiGlowState()
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .mochiPressDeform()
                        .background(
                            if (showYearWheel) cs.primary.copy(alpha = 0.12f) else cs.surfaceVariant.copy(alpha = 0.45f),
                            yearPillShape,
                        )
                        .mochiPressGlow(yearGlow, yearPillShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { showYearWheel = !showYearWheel }
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                        .testTag("month_picker_year_toggle"),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MochiBlurText(
                            text = "${displayYear}年",
                            style = MochiTheme.textStyles.titleMedium.emphasized().tabular(),
                            color = if (showYearWheel) cs.primary else cs.onSurface,
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        MochiLucideIcon(
                            name = if (showYearWheel) "chevron-up" else "chevron-down",
                            size = 15.dp,
                            tint = if (showYearWheel) cs.primary else cs.onSurfaceVariant,
                            optical = false,
                        )
                    }
                    if (yearRecordCount > 0) {
                        Text(
                            text = "全年 $yearRecordCount 笔",
                            style = MochiTheme.textStyles.labelSmall.tabular(),
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
                MochiIconButton(
                    onClick = { if (displayYear < MAX_PICKER_YEAR) displayYear += 1 },
                    enabled = displayYear < MAX_PICKER_YEAR,
                    style = MochiButtonStyle.Tonal,
                    size = 36.dp,
                    modifier = Modifier.testTag("month_picker_next_year"),
                ) {
                    MochiLucideIcon("chevron-right", optical = false, contentDescription = stringResource(R.string.action_next_year))
                }
            }

            MochiBlurCrossfade(showYearWheel) { wheelOpen ->
                if (wheelOpen) {
                    MochiWheelPickerGroup(modifier = Modifier.fillMaxWidth()) {
                        MochiWheelPicker(
                            items = yearLabels,
                            selectedIndex = (displayYear - MIN_PICKER_YEAR).coerceIn(0, yearLabels.lastIndex),
                            onSelectedIndexChange = { idx -> displayYear = MIN_PICKER_YEAR + idx },
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        (1..12).chunked(4).forEach { rowMonths ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                rowMonths.forEach { month ->
                                    val ym = String.format(Locale.US, "%04d-%02d", displayYear, month)
                                    val isSelected = ym == selectedMonth
                                    val isCurrent = ym == currentYm
                                    val hasRecords = (monthRecordCounts[ym] ?: 0) > 0
                                    MonthGridCell(
                                        label = "${month}月",
                                        selected = isSelected,
                                        isCurrent = isCurrent,
                                        hasRecords = hasRecords,
                                        onClick = { onPickMonth(ym) },
                                        modifier = Modifier.weight(1f).testTag("month_cell_$ym"),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(modifier = Modifier.size(6.dp).background(cs.primary, CircleShape))
        Text(
            text = "圆点表示该月已有账单记录，点顶部年份可滚轮跨年",
            style = MochiTheme.textStyles.footnote,
            color = cs.onSurfaceVariant,
        )
    }
}

@Composable
private fun MonthGridCell(
    label: String,
    selected: Boolean,
    isCurrent: Boolean,
    hasRecords: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MochiTheme.colorScheme
    val shape = MochiRoundedRectangle(14.dp)
    val bgColor = when {
        selected -> cs.primary
        isCurrent -> cs.primary.copy(alpha = if (cs.isDark) 0.22f else 0.12f)
        else -> cs.surfaceVariant.copy(alpha = if (cs.isDark) 0.42f else 0.52f)
    }
    val textColor = when {
        selected -> cs.onPrimary
        isCurrent -> cs.primary
        else -> cs.onSurface
    }
    val dotColor = if (selected) cs.onPrimary else cs.primary
    val glow = rememberMochiGlowState()

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .height(56.dp)
            .mochiPressDeform()
            .background(bgColor, shape)
            .mochiPressGlow(glow, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
    ) {
        Text(
            text = label,
            style = (if (selected || isCurrent) MochiTheme.textStyles.body.emphasized() else MochiTheme.textStyles.body).tabular(),
            color = textColor,
        )
        Spacer(modifier = Modifier.height(5.dp))
        Box(
            modifier = Modifier
                .size(5.dp)
                .background(if (hasRecords) dotColor else androidx.compose.ui.graphics.Color.Transparent, CircleShape),
        )
    }
}

@Composable
private fun DayCalendarPickerContent(
    selectedDayKey: String,
    onPickDay: (String) -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val todayKey = remember { LedgerDateUtils.todayKey() }
    val yesterdayKey = remember { LedgerDateUtils.shiftDayKey(todayKey, -1) }
    val selectedDate = remember(selectedDayKey) {
        LedgerDateUtils.parseDayKey(selectedDayKey)?.let { (y, m, d) -> MochiDate(y, m, d) } ?: MochiDate.today()
    }

    MochiChipGroup(wrap = true, contentPadding = PaddingValues(0.dp)) {
        MochiChip(
            label = stringResource(R.string.sheet_date_today),
            selected = selectedDayKey == todayKey,
            onClick = { onPickDay(todayKey) },
            modifier = Modifier.testTag("day_picker_today_chip"),
        )
        MochiChip(
            label = stringResource(R.string.sheet_date_yesterday),
            selected = selectedDayKey == yesterdayKey,
            onClick = { onPickDay(yesterdayKey) },
            modifier = Modifier.testTag("day_picker_yesterday_chip"),
        )
    }

    MochiListCard(modifier = Modifier.fillMaxWidth()) {
        MochiCalendar(
            selection = MochiDateSelection.Single(selectedDate),
            onSelectionChange = { next ->
                val picked = (next as? MochiDateSelection.Single)?.date ?: return@MochiCalendar
                onPickDay(LedgerDateUtils.formatDayKey(picked.year, picked.month, picked.day))
            },
            min = MochiDate(MIN_PICKER_YEAR, 1, 1),
            max = MochiDate(MAX_PICKER_YEAR, 12, 31),
            modifier = Modifier.fillMaxWidth().padding(12.dp),
        )
    }

    Text(
        text = "左右滑翻月，点左上角年月可滚轮跨年",
        style = MochiTheme.textStyles.footnote,
        color = cs.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

@Composable
private fun YearGridPickerContent(
    selectedYear: Int,
    yearSummaries: Map<Int, YearSummaryData>,
    onPickYear: (Int) -> Unit,
) {
    val cs = MochiTheme.colorScheme
    val currentYear = remember { LedgerDateUtils.currentYear() }
    var pageStart by remember(selectedYear) {
        mutableIntStateOf(((selectedYear - 4).coerceIn(MIN_PICKER_YEAR, MAX_PICKER_YEAR - 8)))
    }
    val years = remember(pageStart) { (pageStart..(pageStart + 8).coerceAtMost(MAX_PICKER_YEAR)).toList() }

    MochiListCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MochiIconButton(
                    onClick = { pageStart = (pageStart - 9).coerceAtLeast(MIN_PICKER_YEAR) },
                    enabled = pageStart > MIN_PICKER_YEAR,
                    style = MochiButtonStyle.Tonal,
                    size = 36.dp,
                ) {
                    MochiLucideIcon("chevron-left", optical = false, contentDescription = stringResource(R.string.action_prev_year))
                }
                MochiBlurText(
                    text = "${years.first()}年 – ${years.last()}年",
                    style = MochiTheme.textStyles.titleMedium.emphasized().tabular(),
                    color = cs.onSurface,
                )
                MochiIconButton(
                    onClick = { pageStart = (pageStart + 9).coerceAtMost(MAX_PICKER_YEAR - 8) },
                    enabled = pageStart + 8 < MAX_PICKER_YEAR,
                    style = MochiButtonStyle.Tonal,
                    size = 36.dp,
                ) {
                    MochiLucideIcon("chevron-right", optical = false, contentDescription = stringResource(R.string.action_next_year))
                }
            }
            years.chunked(3).forEach { rowYears ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowYears.forEach { year ->
                        val summary = yearSummaries[year]
                        val isSelected = year == selectedYear
                        val isCurrent = year == currentYear
                        val shape = MochiRoundedRectangle(14.dp)
                        val bgColor = when {
                            isSelected -> cs.primary
                            isCurrent -> cs.primary.copy(alpha = if (cs.isDark) 0.22f else 0.12f)
                            else -> cs.surfaceVariant.copy(alpha = if (cs.isDark) 0.42f else 0.52f)
                        }
                        val fgColor = when {
                            isSelected -> cs.onPrimary
                            isCurrent -> cs.primary
                            else -> cs.onSurface
                        }
                        val subColor = if (isSelected) cs.onPrimary.copy(alpha = 0.85f) else cs.onSurfaceVariant
                        val glow = rememberMochiGlowState()
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(62.dp)
                                .mochiPressDeform()
                                .background(bgColor, shape)
                                .mochiPressGlow(glow, shape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { onPickYear(year) }
                                .testTag("year_cell_$year"),
                        ) {
                            Text(
                                text = "${year}年",
                                style = (if (isSelected || isCurrent) MochiTheme.textStyles.body.emphasized() else MochiTheme.textStyles.body).tabular(),
                                color = fgColor,
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            if (summary != null && summary.recordCount > 0) {
                                Text(
                                    text = "${summary.recordCount} 笔",
                                    style = MochiTheme.textStyles.labelSmall.tabular(),
                                    color = subColor,
                                )
                            } else {
                                Box(modifier = Modifier.size(4.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
