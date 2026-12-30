package com.example.ui.components

import android.annotation.SuppressLint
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.LedgerDateUtils
import com.example.ui.YearSummaryData
import com.example.ui.theme.tabular
import java.util.Locale
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.elastic.mochiPressDeform
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.emphasized

private const val MIN_POPOVER_YEAR = 2000
private const val MAX_POPOVER_YEAR = 2099
private val PopoverCellShape = MochiRoundedRectangle(12.dp)

@SuppressLint("MochiInstantCounter") // 4x3 month and 3x3 year grid cells must not slot-roll when paging years.
@Composable
fun CompactMonthPopoverPicker(
    selectedMonth: String,
    monthRecordCounts: Map<String, Int>,
    yearSummaries: Map<Int, YearSummaryData>,
    onSelectMonth: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MochiTheme.colorScheme
    val selectedFill = MochiDefaults.selectedIndicator()
    val selectedInk = MochiDefaults.selectedContent()
    val currentYm = remember { LedgerDateUtils.currentYearMonth() }
    val currentYear = remember { LedgerDateUtils.currentYear() }
    var displayYear by remember(selectedMonth) { mutableIntStateOf(LedgerDateUtils.yearOf(selectedMonth)) }
    var showYearGrid by remember(selectedMonth) { mutableStateOf(false) }
    var yearPageStart by remember(displayYear) {
        mutableIntStateOf((displayYear - 4).coerceIn(MIN_POPOVER_YEAR, MAX_POPOVER_YEAR - 8))
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .mochiPressDeform(scale = 0.94f, follow = 0.dp)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        if (!showYearGrid) {
                            yearPageStart = (displayYear - 4).coerceIn(MIN_POPOVER_YEAR, MAX_POPOVER_YEAR - 8)
                        }
                        showYearGrid = !showYearGrid
                    }
                    .padding(horizontal = 2.dp, vertical = 2.dp)
                    .testTag("month_popover_year_toggle"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val rangeEnd = (yearPageStart + 8).coerceAtMost(MAX_POPOVER_YEAR)
                Text(
                    text = if (showYearGrid) "${yearPageStart}–${rangeEnd}年" else "${displayYear}年",
                    style = MochiTheme.textStyles.titleSmall.emphasized().tabular(),
                    color = if (showYearGrid) cs.primary else cs.onSurface,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.width(4.dp))
                MochiLucideIcon(
                    name = if (showYearGrid) "chevron-up" else "chevron-down",
                    optical = false,
                    tint = if (showYearGrid) cs.primary else cs.onSurfaceVariant,
                    size = 14.dp,
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            if (displayYear != currentYear || selectedMonth != currentYm) {
                Text(
                    text = "本月",
                    style = MochiTheme.textStyles.footnote.emphasized(),
                    color = cs.primary,
                    modifier = Modifier
                        .mochiPressDeform(scale = 0.92f, follow = 0.dp)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            onSelectMonth(currentYm)
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("month_popover_current_button"),
                )
            }
            listOf(-1 to "chevron-left", 1 to "chevron-right").forEach { (delta, icon) ->
                val enabled = if (showYearGrid) {
                    if (delta < 0) yearPageStart > MIN_POPOVER_YEAR else yearPageStart + 8 < MAX_POPOVER_YEAR
                } else {
                    if (delta < 0) displayYear > MIN_POPOVER_YEAR else displayYear < MAX_POPOVER_YEAR
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .mochiPressDeform(scale = 0.9f, follow = 0.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            enabled = enabled,
                        ) {
                            if (showYearGrid) {
                                yearPageStart = (yearPageStart + delta * 9)
                                    .coerceIn(MIN_POPOVER_YEAR, MAX_POPOVER_YEAR - 8)
                            } else {
                                displayYear = (displayYear + delta).coerceIn(MIN_POPOVER_YEAR, MAX_POPOVER_YEAR)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    MochiLucideIcon(
                        name = icon,
                        optical = false,
                        tint = if (enabled) cs.onSurfaceVariant else cs.onSurfaceVariant.copy(alpha = 0.35f),
                        size = 18.dp,
                        contentDescription = if (delta < 0) "上一页" else "下一页",
                    )
                }
            }
        }
        MochiBlurCrossfade(showYearGrid) { yearMode ->
            if (yearMode) {
                val rangeEnd = (yearPageStart + 8).coerceAtMost(MAX_POPOVER_YEAR)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    (yearPageStart..rangeEnd).chunked(3).forEach { rowYears ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            rowYears.forEach { year ->
                                PopoverGridCell(
                                    label = "${year}年",
                                    selected = year == displayYear,
                                    isCurrent = year == currentYear,
                                    hasRecords = (yearSummaries[year]?.recordCount ?: 0) > 0,
                                    selectedFill = selectedFill,
                                    selectedInk = selectedInk,
                                    onClick = {
                                        displayYear = year
                                        showYearGrid = false
                                    },
                                    modifier = Modifier.weight(1f).testTag("month_popover_year_$year"),
                                )
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..12).chunked(4).forEach { rowMonths ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            rowMonths.forEach { month ->
                                val ym = String.format(Locale.US, "%04d-%02d", displayYear, month)
                                PopoverGridCell(
                                    label = "${month}月",
                                    selected = ym == selectedMonth,
                                    isCurrent = ym == currentYm,
                                    hasRecords = (monthRecordCounts[ym] ?: 0) > 0,
                                    selectedFill = selectedFill,
                                    selectedInk = selectedInk,
                                    onClick = { onSelectMonth(ym) },
                                    modifier = Modifier.weight(1f).testTag("month_popover_cell_$ym"),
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
private fun PopoverGridCell(
    label: String,
    selected: Boolean,
    isCurrent: Boolean,
    hasRecords: Boolean,
    selectedFill: Color,
    selectedInk: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MochiTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .height(46.dp)
            .mochiPressDeform(scale = 0.92f, follow = 0.dp)
            .background(if (selected) selectedFill else Color.Transparent, PopoverCellShape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
    ) {
        Text(
            text = label,
            style = (if (selected || isCurrent) MochiTheme.textStyles.body.emphasized() else MochiTheme.textStyles.body).tabular(),
            color = when {
                selected -> selectedInk
                isCurrent -> cs.primary
                else -> cs.onSurface
            },
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .size(4.dp)
                .background(
                    color = when {
                        !hasRecords -> Color.Transparent
                        selected -> selectedInk
                        else -> cs.primary
                    },
                    shape = CircleShape,
                ),
        )
    }
}
