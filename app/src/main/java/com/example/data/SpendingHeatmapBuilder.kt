package com.example.data

import java.util.Calendar

object SpendingHeatmapBuilder {

    /**
     * Builds a GitHub/Claude-style rolling daily heatmap ending on [endDayKey] (inclusive),
     * spanning [weekColumns] Sunday-first week columns. Cells outside [start..endDayKey] are null.
     */
    fun buildRolling(
        endDayKey: String,
        weekColumns: Int,
        dailyAmounts: Map<String, Long>,
        dailyCounts: Map<String, Int>,
    ): SpendingHeatmapData {
        val (endY, endM, endD) = LedgerDateUtils.parseDayKey(endDayKey)
            ?: LedgerDateUtils.parseDayKey(LedgerDateUtils.todayKey())!!
        val endCal = Calendar.getInstance().apply {
            clear()
            set(endY, endM - 1, endD)
        }
        val endDowSun0 = endCal.get(Calendar.DAY_OF_WEEK) - 1
        val totalDays = (weekColumns.coerceAtLeast(4) - 1) * 7 + endDowSun0 + 1
        val startCal = (endCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -(totalDays - 1))
        }
        return buildBetween(startCal, endCal, dailyAmounts, dailyCounts)
    }

    /**
     * Builds a full calendar-year heatmap from Jan 1 through Dec 31 of [year].
     */
    fun buildYear(
        year: Int,
        dailyAmounts: Map<String, Long>,
        dailyCounts: Map<String, Int>,
    ): SpendingHeatmapData {
        val startCal = Calendar.getInstance().apply {
            clear()
            set(year, Calendar.JANUARY, 1)
        }
        val endCal = Calendar.getInstance().apply {
            clear()
            set(year, Calendar.DECEMBER, 31)
        }
        return buildBetween(startCal, endCal, dailyAmounts, dailyCounts)
    }

    private fun buildBetween(
        startCal: Calendar,
        endCal: Calendar,
        dailyAmounts: Map<String, Long>,
        dailyCounts: Map<String, Int>,
    ): SpendingHeatmapData {
        val todayKey = LedgerDateUtils.todayKey()
        val rawDays = mutableListOf<RawDay>()
        val cursor = startCal.clone() as Calendar
        while (!cursor.after(endCal)) {
            val y = cursor.get(Calendar.YEAR)
            val m = cursor.get(Calendar.MONTH) + 1
            val d = cursor.get(Calendar.DAY_OF_MONTH)
            val dowSun0 = cursor.get(Calendar.DAY_OF_WEEK) - 1
            val key = LedgerDateUtils.formatDayKey(y, m, d)
            rawDays.add(
                RawDay(
                    dayKey = key,
                    month = m,
                    dayOfMonth = d,
                    dowSun0 = dowSun0,
                    amountCents = (dailyAmounts[key] ?: 0L).coerceAtLeast(0L),
                    recordCount = (dailyCounts[key] ?: 0).coerceAtLeast(0),
                    isToday = key == todayKey,
                )
            )
            cursor.add(Calendar.DAY_OF_YEAR, 1)
        }
        val thresholds = computeThresholds(rawDays.mapNotNull { it.amountCents.takeIf { v -> v > 0L } })
        val weeks = mutableListOf<MutableList<HeatmapDayCell?>>()
        var currentWeek = MutableList<HeatmapDayCell?>(7) { null }
        var activeDays = 0
        var totalAmount = 0L
        var peakDay: HeatmapDayCell? = null

        rawDays.forEachIndexed { idx, raw ->
            if (idx > 0 && raw.dowSun0 == 0) {
                weeks.add(currentWeek)
                currentWeek = MutableList(7) { null }
            }
            val cell = HeatmapDayCell(
                dayKey = raw.dayKey,
                month = raw.month,
                dayOfMonth = raw.dayOfMonth,
                dayOfWeekSun0 = raw.dowSun0,
                amountCents = raw.amountCents,
                recordCount = raw.recordCount,
                level = classifyLevel(raw.amountCents, thresholds),
                isToday = raw.isToday,
            )
            currentWeek[raw.dowSun0] = cell
            if (raw.amountCents > 0L) {
                activeDays += 1
                totalAmount += raw.amountCents
                val currentPeak = peakDay
                if (currentPeak == null || raw.amountCents > currentPeak.amountCents) peakDay = cell
            }
        }
        weeks.add(currentWeek)

        return SpendingHeatmapData(
            weeks = weeks,
            monthLabels = computeMonthLabels(weeks),
            activeDaysCount = activeDays,
            totalAmountCents = totalAmount,
            peakDay = peakDay,
        )
    }

    private fun computeMonthLabels(weeks: List<List<HeatmapDayCell?>>): List<HeatmapMonthLabel> {
        val raw = mutableListOf<HeatmapMonthLabel>()
        var lastMonth = -1
        weeks.forEachIndexed { col, week ->
            val firstDayOfMonth = week.firstOrNull { it != null && it.dayOfMonth == 1 }
            val fallbackFirst = if (col == 0) week.firstOrNull { it != null } else null
            val target = firstDayOfMonth ?: fallbackFirst
            if (target != null && target.month != lastMonth) {
                raw.add(HeatmapMonthLabel(weekIndex = col, label = "${target.month}月"))
                lastMonth = target.month
            }
        }
        return raw.filterIndexed { index, item ->
            val next = raw.getOrNull(index + 1)
            next == null || (next.weekIndex - item.weekIndex) >= 3
        }
    }

    private data class LevelThresholds(val t1: Long, val t2: Long, val t3: Long, val allEqual: Boolean)

    private fun computeThresholds(nonZero: List<Long>): LevelThresholds? {
        if (nonZero.isEmpty()) return null
        val sorted = nonZero.sorted()
        val maxVal = sorted.last()
        val minVal = sorted.first()
        if (maxVal == minVal) return LevelThresholds(maxVal, maxVal, maxVal, allEqual = true)
        if (sorted.size < 4) {
            return LevelThresholds(
                t1 = (maxVal * 0.25).toLong().coerceAtLeast(1L),
                t2 = (maxVal * 0.55).toLong().coerceAtLeast(1L),
                t3 = (maxVal * 0.80).toLong().coerceAtLeast(1L),
                allEqual = false,
            )
        }
        fun pct(p: Double): Long = sorted[((sorted.size - 1) * p).toInt().coerceIn(0, sorted.lastIndex)]
        return LevelThresholds(t1 = pct(0.25), t2 = pct(0.55), t3 = pct(0.85), allEqual = false)
    }

    private fun classifyLevel(amountCents: Long, thresholds: LevelThresholds?): Int {
        if (amountCents <= 0L || thresholds == null) return 0
        if (thresholds.allEqual) return 3
        return when {
            amountCents <= thresholds.t1 -> 1
            amountCents <= thresholds.t2 -> 2
            amountCents <= thresholds.t3 -> 3
            else -> 4
        }
    }

    private data class RawDay(
        val dayKey: String,
        val month: Int,
        val dayOfMonth: Int,
        val dowSun0: Int,
        val amountCents: Long,
        val recordCount: Int,
        val isToday: Boolean,
    )
}
