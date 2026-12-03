package com.kimaita.monies.data

import com.kimaita.monies.data.dao.dtos.LineBalance
import com.kimaita.monies.data.dao.dtos.lineNames
import com.kimaita.monies.data.dao.dtos.lineTags
import org.junit.Assert.assertEquals
import org.junit.Test

class LineTagsTest {

    private fun line(id: Int, provider: String, label: String? = null) = LineBalance(id, provider, label, null)

    @Test
    fun letterIsTheProvidersAndNumberStartsAtTheSecondLine() {
        val tags = lineTags(listOf(line(1, "MPESA"), line(2, "AIRTEL"), line(3, "MPESA"), line(4, "AIRTEL"), line(5, "MPESA")))
        assertEquals(mapOf(1 to "M", 2 to "A", 3 to "M2", 4 to "A2", 5 to "M3"), tags)
    }

    @Test
    fun aLabelDoesNotChangeTheTag() {
        val tags = lineTags(listOf(line(1, "MPESA", "Work"), line(2, "MPESA", "Home")))
        assertEquals(mapOf(1 to "M", 2 to "M2"), tags)
    }

    @Test
    fun tagsAreNumberedAsNamesAre() {
        val lines = listOf(line(1, "MPESA"), line(2, "AIRTEL"), line(3, "MPESA"), line(4, "AIRTEL"))
        val names = lineNames(lines)
        val tags = lineTags(lines)
        assertEquals("M-PESA 2", names[3])
        assertEquals("M2", tags[3])
        assertEquals("Airtel Money 2", names[4])
        assertEquals("A2", tags[4])
    }

    @Test
    fun unknownProviderUsesItsKey() {
        assertEquals(mapOf(1 to "X"), lineTags(listOf(line(1, "xyz"))))
    }
}
