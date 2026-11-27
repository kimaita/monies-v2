package com.kimaita.monies.data

import com.kimaita.monies.data.dao.dtos.AccountLine
import com.kimaita.monies.data.database.models.UserAccount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetLineTest {

    private fun line(id: Int, provider: String, name: String, dormant: Boolean = false) =
        AccountLine(id, name, provider, count = 10, lastActivity = null, dormant = dormant)

    private val mpesa = line(1, "MPESA", "M-PESA")
    private val mpesa2 = line(4, "MPESA", "M-PESA 2")
    private val airtel = line(3, "AIRTEL", "Airtel Money")
    private val oldSim = line(5, "MPESA", "M-PESA 3", dormant = true)

    private val accounts = listOf(
        UserAccount(id = 1, provider = "MPESA", subscriptionId = 1),
        UserAccount(id = 2, provider = "MPESA", subscriptionId = 2, mergedInto = 1),
        UserAccount(id = 3, provider = "AIRTEL", subscriptionId = 1),
        UserAccount(id = 4, provider = "MPESA", subscriptionId = 3),
        UserAccount(id = 5, provider = "MPESA", subscriptionId = 4),
    )
    private val lines = listOf(mpesa, airtel, mpesa2, oldSim)

    @Test
    fun storedLineStays() = assertEquals(mpesa2, resolveWidgetLine(StoredLine(4, "MPESA"), accounts, lines))

    /** A swapped SIM's account was merged into the line: the widget follows the line. */
    @Test
    fun mergedAccountFollowsItsLine() = assertEquals(mpesa, resolveWidgetLine(StoredLine(2, "MPESA"), accounts, lines))

    /** A merge in Settings deletes the source line's accounts: the widget falls back to the provider's first active line. */
    @Test
    fun deletedLineFallsBackToSameProvider() {
        val afterMerge = accounts.filterNot { it.id == 3 } + UserAccount(id = 6, provider = "AIRTEL", subscriptionId = 2)
        val airtel2 = line(6, "AIRTEL", "Airtel Money 2")
        assertEquals(airtel2, resolveWidgetLine(StoredLine(3, "AIRTEL"), afterMerge, listOf(mpesa, airtel2)))
    }

    /** A dormant line that still exists keeps its widget, which then shows its last balance with a date. */
    @Test
    fun dormantLineStays() = assertEquals(oldSim, resolveWidgetLine(StoredLine(5, "MPESA"), accounts, lines))

    @Test
    fun nothingStoredTakesFirstActiveLine() {
        assertEquals(mpesa, resolveWidgetLine(null, accounts, lines))
        assertEquals(airtel, resolveWidgetLine(null, accounts, listOf(oldSim, airtel)))
        assertEquals(oldSim, resolveWidgetLine(null, accounts, listOf(oldSim)))
        assertNull(resolveWidgetLine(null, emptyList(), emptyList()))
    }

    @Test
    fun storedLineParses() {
        assertEquals(StoredLine(12, "MPESA"), parseStoredLine("MPESA:12"))
        assertNull(parseStoredLine("MPESA"))
        assertNull(parseStoredLine(":12"))
        assertNull(parseStoredLine("MPESA:x"))
    }
}
