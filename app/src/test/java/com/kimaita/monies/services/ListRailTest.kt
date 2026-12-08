package com.kimaita.monies.services

import com.kimaita.monies.data.dao.dtos.KeyCount
import org.junit.Assert.assertEquals
import org.junit.Test

class ListRailTest {

    private fun months(vararg m: Pair<String, Int>) = m.map { KeyCount(it.first, it.second) }

    @Test
    fun labelNamesTheMonthOfEachRow() {
        val rail = RailIndex(months("2026-12" to 3, "2026-11" to 2), byAmount = false)
        assertEquals(5, rail.total)
        assertEquals("Dec 2026", rail.label(0))
        assertEquals("Dec 2026", rail.label(2))
        assertEquals("Nov 2026", rail.label(3))
        assertEquals("Nov 2026", rail.label(4))
    }

    @Test
    fun rowsPastEitherEndTakeTheNearestGroup() {
        val rail = RailIndex(months("2026-12" to 3, "2026-11" to 2), byAmount = false)
        assertEquals("Dec 2026", rail.label(-5))
        assertEquals("Nov 2026", rail.label(99))
    }

    @Test
    fun shortListsAreMarkedByMonth() {
        val rail = RailIndex(months("2026-12" to 3, "2026-11" to 2, "2026-10" to 4), byAmount = false)
        assertEquals(listOf(RailMark("Dec", 0), RailMark("Nov", 3), RailMark("Oct", 5)), rail.marks)
    }

    @Test
    fun longListsAreMarkedByYear() {
        val groups = (0 until 16).map { i ->
            KeyCount(java.time.YearMonth.of(2026, 12).minusMonths(i.toLong()).toString(), 10)
        }
        assertEquals(listOf(RailMark("2026", 0), RailMark("2025", 120)), RailIndex(groups, byAmount = false).marks)
    }

    @Test
    fun oldestFirstMarksEachYearWhereItStarts() {
        val groups = (0 until 16).map { i ->
            KeyCount(java.time.YearMonth.of(2025, 1).plusMonths(i.toLong()).toString(), 5)
        }
        assertEquals(listOf(RailMark("2025", 0), RailMark("2026", 60)), RailIndex(groups, byAmount = false).marks)
    }

    @Test
    fun amountsAreLabelledByBandAndMarkedCoarsely() {
        val rail = RailIndex(
            months("50000" to 1, "10000" to 2, "5000" to 4, "1000" to 3, "200" to 5, "0" to 6),
            byAmount = true,
        )
        assertEquals("50,000+", rail.label(0))
        assertEquals("5,000+", rail.label(3))
        assertEquals("Under 100", rail.label(rail.total - 1))
        assertEquals(
            listOf(RailMark("10k+", 0), RailMark("1k+", 3), RailMark("100+", 10), RailMark("<100", 15)),
            rail.marks,
        )
    }

    @Test
    fun anEmptyListHasNoLabels() {
        val rail = RailIndex(emptyList(), byAmount = false)
        assertEquals(0, rail.total)
        assertEquals("", rail.label(0))
    }

    @Test
    fun groupsOfTheOtherKindCountAsNone() {
        val monthsAsAmounts = RailIndex(months("2026-12" to 3, "2026-11" to 2), byAmount = true)
        assertEquals(0, monthsAsAmounts.total)
        assertEquals("", monthsAsAmounts.label(1))
        assertEquals(emptyList<RailMark>(), monthsAsAmounts.marks)
        val amountsAsMonths = RailIndex(months("5000" to 3, "0" to 2), byAmount = false)
        assertEquals(0, amountsAsMonths.total)
        assertEquals("", amountsAsMonths.label(0))
        assertEquals(emptyList<RailMark>(), amountsAsMonths.marks)
    }

    @Test
    fun bandsAreNamedWithThousandsSeparators() {
        assertEquals("100,000+", bandLabel(100000))
        assertEquals("Under 100", bandLabel(0))
    }
}
