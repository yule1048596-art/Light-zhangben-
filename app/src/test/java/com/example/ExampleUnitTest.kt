package com.example

import com.example.data.LedgerDateUtils
import com.example.data.SpendingHeatmapBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun shiftDayKey_handlesMonthAndLeapYearBoundaries() {
        assertEquals("2024-02-29", LedgerDateUtils.shiftDayKey("2024-03-01", -1))
        assertEquals("2024-03-01", LedgerDateUtils.shiftDayKey("2024-02-29", 1))
        assertEquals("2026-12-31", LedgerDateUtils.shiftDayKey("2027-01-01", -1))
        assertEquals("2027-01-01", LedgerDateUtils.shiftDayKey("2026-12-31", 1))
    }

    @Test
    fun yearMonthOf_andParseDayKey_validateInputs() {
        assertEquals("2026-12", LedgerDateUtils.yearMonthOf("2026-12-27"))
        assertEquals(Triple(2026, 12, 27), LedgerDateUtils.parseDayKey("2026-12-27"))
        assertNull(LedgerDateUtils.parseDayKey("bad-date"))
        assertEquals("12月27日", LedgerDateUtils.formatChineseDayTitle("2026-12-27"))
    }

    @Test
    fun buildWeekStrip_anchorsMondayToSundayAcrossMonthBoundary() {
        // 2026-12-02 is Wednesday -> Monday is 2026-11-30, Sunday is 2026-12-06
        val strip = LedgerDateUtils.buildWeekStrip("2026-12-02")
        assertEquals(7, strip.size)
        assertEquals("2026-11-30", strip.first().dayKey)
        assertEquals("一", strip.first().weekLabel)
        assertEquals("2026-12-06", strip.last().dayKey)
        assertEquals("日", strip.last().weekLabel)
    }

    @Test
    fun spendingHeatmap_rollingBuildsExactWeekColumnsAndNoCollidingLabels() {
        val amounts = mapOf(
            "2026-12-25" to 2350L,
            "2026-12-26" to 4660L,
            "2026-12-27" to 3390L,
        )
        val counts = mapOf("2026-12-25" to 2, "2026-12-26" to 4, "2026-12-27" to 3)
        val data = SpendingHeatmapBuilder.buildRolling("2026-12-27", 26, amounts, counts)

        assertEquals(26, data.weeks.size)
        assertEquals(3, data.activeDaysCount)
        assertEquals(10400L, data.totalAmountCents)
        assertEquals("2026-12-26", data.peakDay?.dayKey)
        // Sunday 2026-12-27 sits in slot 0 of the final week; slots 1..6 are null (future days)
        val lastWeek = data.weeks.last()
        assertEquals("2026-12-27", lastWeek[0]?.dayKey)
        assertNull(lastWeek[1])
        // No two adjacent month labels are closer than 3 columns
        for (i in 0 until data.monthLabels.lastIndex) {
            assertTrue(data.monthLabels[i + 1].weekIndex - data.monthLabels[i].weekIndex >= 3)
        }
    }

    @Test
    fun spendingHeatmap_robustQuantilesPreventOutlierFlattening() {
        val amounts = mapOf(
            "2026-12-01" to 1000L,
            "2026-12-02" to 2000L,
            "2026-12-03" to 3500L,
            "2026-12-04" to 6000L,
            "2026-12-05" to 500000L, // huge rent outlier
        )
        val counts = amounts.mapValues { 1 }
        val data = SpendingHeatmapBuilder.buildYear(2026, amounts, counts)
        val byKey = data.weeks.flatten().filterNotNull().associateBy { it.dayKey }

        assertEquals(1, byKey["2026-12-01"]?.level)
        assertTrue((byKey["2026-12-04"]?.level ?: 0) >= 3)
        assertEquals(4, byKey["2026-12-05"]?.level)
    }
}
