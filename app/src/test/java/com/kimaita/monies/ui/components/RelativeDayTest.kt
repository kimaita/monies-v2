package com.kimaita.monies.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class RelativeDayTest {

    private val today = LocalDate.parse("2026-11-25")

    /** Wednesday 25 Nov 2026: the past week is named by weekday, older days by date. */
    @Test
    fun recentDaysAreNamedOlderOnesDated() {
        assertEquals("Today", relativeDay(today, today))
        assertEquals("Yesterday", relativeDay(today.minusDays(1), today))
        assertEquals("Monday", relativeDay(today.minusDays(2), today))
        assertEquals("Thursday", relativeDay(today.minusDays(6), today))
        assertEquals("Wed 18 Nov", relativeDay(today.minusDays(7), today))
        assertEquals("Thu 25 Dec 2025", relativeDay(LocalDate.parse("2025-12-25"), today))
    }

    @Test
    fun amountsAreSignedWithCentsOnlyWhenPresent() {
        assertEquals("-2,000", signedAmount(2000.0, isInc = false))
        assertEquals("+45,000", signedAmount(45000.0, isInc = true))
        assertEquals("+1,234.50", signedAmount(1234.5, isInc = true))
    }
}
