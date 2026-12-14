package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.LedgerFormatters
import com.example.ui.CalendarDayCellData
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalLedgerColors

@Composable
fun CalendarHeatmapCard(
    cells: List<CalendarDayCellData>,
    selectedDayKey: String?,
    onSelectDay: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalLedgerColors.current
    val weekHeaders = listOf("一", "二", "三", "四", "五", "六", "日")
    val rows = cells.chunked(7)

    PaperCard(
        shape = RoundedCornerShape(26.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("calendar_heatmap_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
        ) {
            // Weekday header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                weekHeaders.forEachIndexed { idx, label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (idx >= 5) semanticColors.goldAccent
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                rows.forEach { week ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        week.forEach { cell ->
                            val dayKey = cell.slot.dayKey
                            val dayNum = cell.slot.dayOfMonth
                            if (dayKey == null || dayNum == null) {
                                Spacer(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(0.92f)
                                )
                            } else {
                                val isSelected = dayKey == selectedDayKey
                                val tileShape = RoundedCornerShape(12.dp)
                                val heatBg = when {
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    cell.heatIntensity > 0f -> semanticColors.expense.copy(
                                        alpha = (0.09f + cell.heatIntensity * 0.30f).coerceIn(0.09f, 0.39f)
                                    )
                                    cell.incomeCents > 0L -> semanticColors.income.copy(alpha = 0.14f)
                                    else -> MaterialTheme.colorScheme.surfaceContainerLow
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(0.9f)
                                        .clip(tileShape)
                                        .background(heatBg)
                                        .then(
                                            when {
                                                isSelected -> Modifier.border(
                                                    1.2.dp,
                                                    semanticColors.heroGoldLine.copy(alpha = 0.7f),
                                                    tileShape,
                                                )
                                                cell.slot.isToday -> Modifier.border(
                                                    1.2.dp,
                                                    semanticColors.goldAccent,
                                                    tileShape,
                                                )
                                                else -> Modifier.border(
                                                    0.6.dp,
                                                    semanticColors.cardBorder.copy(alpha = 0.55f),
                                                    tileShape,
                                                )
                                            }
                                        )
                                        .clickable { onSelectDay(dayKey) }
                                        .padding(vertical = 3.dp, horizontal = 2.dp)
                                        .testTag("calendar_day_$dayKey"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = dayNum.toString(),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = if (isSelected || cell.slot.isToday) FontWeight.Bold else FontWeight.Medium,
                                                color = when {
                                                    isSelected -> Color.White
                                                    cell.slot.isToday -> MaterialTheme.colorScheme.primary
                                                    else -> MaterialTheme.colorScheme.onSurface
                                                },
                                            )
                                            if (cell.slot.isToday && !isSelected) {
                                                Spacer(modifier = Modifier.width(2.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .size(4.dp)
                                                        .clip(CircleShape)
                                                        .background(semanticColors.goldAccent),
                                                )
                                            }
                                        }
                                        if (cell.expenseCents > 0L) {
                                            Text(
                                                text = "-${LedgerFormatters.formatShortTileYuan(cell.expenseCents)}",
                                                fontSize = 8.5.sp,
                                                lineHeight = 10.sp,
                                                fontFamily = JetBrainsMonoFamily,
                                                color = if (isSelected) Color.White.copy(alpha = 0.88f)
                                                else semanticColors.expense,
                                                maxLines = 1,
                                                overflow = TextOverflow.Clip,
                                            )
                                        } else if (cell.incomeCents > 0L) {
                                            Text(
                                                text = "+${LedgerFormatters.formatShortTileYuan(cell.incomeCents)}",
                                                fontSize = 8.5.sp,
                                                lineHeight = 10.sp,
                                                fontFamily = JetBrainsMonoFamily,
                                                color = if (isSelected) semanticColors.heroGoldLine
                                                else semanticColors.income,
                                                maxLines = 1,
                                                overflow = TextOverflow.Clip,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = semanticColors.cardBorder.copy(alpha = 0.6f))
            Spacer(modifier = Modifier.height(10.dp))

            // Minimalist Editorial Legend Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(semanticColors.goldAccent),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "今日",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.calendar_heat_legend),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    listOf(0.10f, 0.20f, 0.31f, 0.42f).forEach { alpha ->
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 2.dp)
                                .size(12.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(semanticColors.expense.copy(alpha = alpha)),
                        )
                    }
                }
            }
        }
    }
}
