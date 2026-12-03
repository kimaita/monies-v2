package com.kimaita.monies.services

import com.kimaita.monies.data.dao.dtos.IdCount
import com.kimaita.monies.data.database.models.Category
import com.kimaita.monies.data.database.models.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterListsTest {
    private val airtimeA = TransactionType(id = 1, name = "airtime", isInc = false, displayName = "Airtime")
    private val airtimeB = TransactionType(id = 2, name = "airtel.airtime", isInc = false, displayName = "Airtime")
    private val till = TransactionType(id = 3, name = "till", isInc = false, displayName = "Till")
    private val received = TransactionType(id = 4, name = "received", isInc = true, displayName = "Received")
    private val types = listOf(airtimeA, airtimeB, till, received)

    private fun entry(label: String, count: Int, vararg ids: Int, inc: Boolean? = null) =
        ListEntry(ids.toList(), label, count, inc)

    @Test
    fun typesWithTheSameDisplayNameAreOneEntryWithTheirCountsAdded() {
        val entries = typeEntries(types, listOf(IdCount(1, 4), IdCount(2, 3), IdCount(4, 1)))
        assertEquals(listOf("Airtime", "Till", "Received"), entries.map { it.label })
        assertEquals(listOf(7, 0, 1), entries.map { it.count })
        assertEquals(listOf(1, 2), entries[0].ids)
        assertEquals(listOf(false, false, true), entries.map { it.inc })
    }

    @Test
    fun categoriesCarryTheirCountAndZeroWhenUnused() {
        val entries = categoryEntries(
            listOf(Category(id = 1, name = "Rent"), Category(id = 2, name = "Fuel")), listOf(IdCount(2, 9)),
        )
        assertEquals(listOf(0, 9), entries.map { it.count })
    }

    @Test
    fun onlyEntriesWithTransactionsAreShownExceptSelectedOnes() {
        val entries = listOf(entry("A", 2, 1), entry("B", 0, 2), entry("C", 0, 3))
        assertEquals(listOf("A"), entries.shown(emptySet()).map { it.label })
        assertEquals(listOf("A", "C"), entries.shown(setOf(3)).map { it.label })
    }

    @Test
    fun aDirectionKeepsOnlyTypesGoingThatWay() {
        val entries = typeEntries(types, listOf(IdCount(1, 1), IdCount(3, 1), IdCount(4, 1)))
        assertEquals(listOf("Airtime", "Till"), entries.shown(emptySet(), false).map { it.label })
        assertEquals(listOf("Received"), entries.shown(emptySet(), true).map { it.label })
        assertEquals(3, entries.shown(emptySet(), null).size)
    }

    @Test
    fun summaryReadsAnyOneOrTwoNamesOrTwoAndTheRest() {
        val entries = listOf(entry("Till", 1, 1), entry("Airtime", 1, 2, 3), entry("Paybill", 1, 4), entry("Sent", 1, 5))
        assertEquals("Any", selectionSummary(entries, emptySet()))
        assertEquals("Till", selectionSummary(entries, setOf(1)))
        assertEquals("Airtime, Till", selectionSummary(entries, setOf(1, 2, 3)))
        assertEquals("Airtime, Paybill +1", selectionSummary(entries, setOf(1, 2, 3, 4)))
        assertEquals("Airtime, Paybill +2", selectionSummary(entries, setOf(1, 2, 3, 4, 5)))
    }

    @Test
    fun aGroupIsTickedOnlyWhenAllItsIdsAreAndTogglesAsOne() {
        val airtime = entry("Airtime", 7, 1, 2)
        assertTrue(airtime.isSelected(setOf(1, 2)))
        assertEquals(false, airtime.isSelected(setOf(1)))
        assertEquals(setOf(1, 2, 9), setOf(9).toggleEntry(airtime))
        assertEquals(setOf(9), setOf(1, 2, 9).toggleEntry(airtime))
    }

    @Test
    fun sectionsSortAZIgnoringCaseAndSplitByDirection() {
        val entries = listOf(
            entry("till", 1, 1, inc = false), entry("Received", 1, 2, inc = true),
            entry("Airtime", 1, 3, inc = false), entry("Deposit", 1, 4, inc = true),
        )
        val split = listSections(entries, "", true)
        assertEquals(listOf("Money out", "Money in"), split.map { it.heading })
        assertEquals(listOf("Airtime", "till"), split[0].entries.map { it.label })
        assertEquals(listOf("Deposit", "Received"), split[1].entries.map { it.label })
        val flat = listSections(entries, "", false)
        assertEquals(listOf(null), flat.map { it.heading })
        assertEquals(listOf("Airtime", "Deposit", "Received", "till"), flat[0].entries.map { it.label })
    }

    @Test
    fun searchMatchesPartOfTheNameAndAnEmptySectionIsLeftOut() {
        val entries = listOf(
            entry("Till", 1, 1, inc = false), entry("Paybill", 1, 2, inc = false), entry("Received", 1, 3, inc = true),
        )
        val hit = listSections(entries, " BILL ", true)
        assertEquals(listOf("Money out"), hit.map { it.heading })
        assertEquals(listOf("Paybill"), hit[0].entries.map { it.label })
        assertTrue(listSections(entries, "zzz", true).isEmpty())
    }

    @Test
    fun pickerSuggestsTheThreeMostUsedThenListsAllAZ() {
        val entries = listOf(
            entry("Rent", 2, 1), entry("Fuel", 9, 2), entry("Meals", 5, 3), entry("Gifts", 7, 4), entry("Unused", 0, 5),
        )
        val rows = categoryPickerRows(entries, "")
        assertEquals(listOf("Fuel", "Gifts", "Meals"), rows.suggested.map { it.label })
        assertEquals(listOf("Fuel", "Gifts", "Meals", "Rent", "Unused"), rows.all.map { it.label })
        assertNull(rows.newName)
    }

    @Test
    fun pickerSuggestsNothingWhenNoCategoryIsUsed() {
        assertTrue(categoryPickerRows(listOf(entry("Rent", 0, 1)), "").suggested.isEmpty())
    }

    @Test
    fun pickerSearchListsMatchesAndOffersNewWithTheTypedTextUnlessItExists() {
        val entries = listOf(entry("Groceries", 3, 1), entry("Grocery run", 1, 2), entry("Rent", 1, 3))
        val partial = categoryPickerRows(entries, " gro ")
        assertEquals(listOf("Groceries", "Grocery run"), partial.all.map { it.label })
        assertTrue(partial.suggested.isEmpty())
        assertEquals("gro", partial.newName)
        assertNull(categoryPickerRows(entries, "RENT").newName)
        assertEquals("Fees", categoryPickerRows(entries, "Fees").newName)
    }

    @Test
    fun aDirectionDropsSelectedTypesGoingTheOtherWay() {
        val entries = typeEntries(types, emptyList())
        assertEquals(listOf(1, 2, 3), typeIdsFor(false, listOf(1, 2, 3, 4), entries))
        assertEquals(listOf(4), typeIdsFor(true, listOf(1, 2, 3, 4), entries))
        assertEquals(listOf(1, 4), typeIdsFor(null, listOf(1, 4), entries))
        assertEquals(listOf(99), typeIdsFor(true, listOf(99), entries))
    }
}
