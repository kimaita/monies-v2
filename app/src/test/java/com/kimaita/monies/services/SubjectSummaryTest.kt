package com.kimaita.monies.services

import com.kimaita.monies.data.dao.dtos.ActivityCell
import com.kimaita.monies.data.dao.dtos.SubjectDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class SubjectSummaryTest {

    private val saturday = LocalDate.of(2026, 11, 14)

    private fun out(day: String, amount: Double, n: Int = 1) = SubjectDay(day, 0.0, amount, 0, n)
    private fun got(day: String, amount: Double) = SubjectDay(day, amount, 0.0, 1, 0)

    @Test
    fun gridRunsNewestFirstAndBlanksDaysAfterToday() {
        val weeks = activityWeeks(listOf(out("2026-11-12", 185.0, 2)), saturday)
        assertEquals(24, weeks.size)
        val thisWeek = weeks.first()
        assertEquals(LocalDate.of(2026, 11, 9), thisWeek.days.first()!!.date)
        assertNull(thisWeek.days.last())
        assertEquals(2, thisWeek.days[3]!!.count)
        assertEquals(185.0, thisWeek.days[3]!!.total, 0.0)
    }

    @Test
    fun gridReachesBackToTheFirstPaymentAndNamesMonths() {
        val weeks = activityWeeks(listOf(out("2025-06-02", 300.0), out("2026-11-12", 185.0)), saturday)
        assertEquals(LocalDate.of(2025, 6, 2), weeks.last().days.first()!!.date)
        assertEquals("Nov", weeks.first { w -> w.days.any { it?.date == LocalDate.of(2026, 11, 1) } }.label)
        assertEquals("2026", weeks.first { w -> w.days.any { it?.date == LocalDate.of(2026, 1, 1) } }.label)
    }

    @Test
    fun monthBandsSumEachMonth() {
        val totals = monthTotals(listOf(out("2026-11-03", 795.0), out("2026-11-12", 185.0, 2), got("2026-10-22", 3000.0)))
        val nov = totals.getValue(YearMonth.of(2026, 11))
        assertEquals("980 · 3 payments", monthSummary(nov, bothShown = false, incoming = false))
        assertEquals("-980", monthSummary(nov, bothShown = true, incoming = false))
        assertEquals("3,000", monthSummary(totals.getValue(YearMonth.of(2026, 10)), bothShown = false, incoming = true))
    }

    @Test
    fun howOftenGivesTheRateAndTheBusySlot() {
        val evenings = (1..5).map { ActivityCell(weekday = it, slot = 2, count = 40) } + ActivityCell(6, 0, 20)
        assertEquals(
            "About **5 times a week**, mostly on weekday evenings.",
            howOften(352, LocalDate.of(2025, 6, 2), saturday, evenings),
        )
        assertEquals("About **once a month**.", howOften(21, LocalDate.of(2025, 4, 5), saturday, emptyList()))
        assertEquals("About **twice a month**.", howOften(6, LocalDate.of(2026, 8, 14), saturday, emptyList()))
    }

    @Test
    fun howOftenSaysNothingBelowThreePayments() {
        assertNull(howOften(2, LocalDate.of(2026, 11, 2), saturday, emptyList()))
    }

    @Test
    fun noSlotWhenTheTimesAreSpread() {
        val spread = (0..3).map { ActivityCell(weekday = 2, slot = it, count = 3) }
        assertEquals("About **once a month**.", howOften(17, LocalDate.of(2025, 3, 8), saturday, spread))
    }

    @Test
    fun countSpan_sinceWhileActiveBetweenOnceDormant() {
        val today = LocalDate.of(2026, 11, 29)
        assertEquals("since Mar", countSpan(LocalDate.of(2026, 3, 2), LocalDate.of(2026, 11, 20), today))
        assertEquals("since Jan 2021", countSpan(LocalDate.of(2021, 1, 5), LocalDate.of(2026, 10, 1), today))
        assertEquals("between Jan and Dec 2021", countSpan(LocalDate.of(2021, 1, 5), LocalDate.of(2021, 12, 3), today))
        assertEquals("between Jan 2021 and Mar 2023", countSpan(LocalDate.of(2021, 1, 5), LocalDate.of(2023, 3, 9), today))
        assertEquals("in Mar 2021", countSpan(LocalDate.of(2021, 3, 1), LocalDate.of(2021, 3, 28), today))
    }

    @Test
    fun activityWeeks_markTheWeekAYearStarts() {
        val weeks = activityWeeks(emptyList(), LocalDate.of(2026, 1, 20))
        val marked = weeks.filter { it.newYear }
        assertEquals(1, marked.size)
        assertEquals("2026", marked.single().label)
    }
}
