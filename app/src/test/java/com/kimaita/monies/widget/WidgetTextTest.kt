package com.kimaita.monies.widget

import com.kimaita.monies.data.LineTotals
import com.kimaita.monies.data.LineWidgetData
import com.kimaita.monies.models.Subject
import com.kimaita.monies.models.Transaction
import com.kimaita.monies.models.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class WidgetTextTest {

    private val today = LocalDate.of(2026, 11, 27)

    private fun txn(name: String?, amount: Double, isInc: Boolean, at: LocalDateTime) = Transaction(
        id = 1, message = "", amount = amount, cost = 0.0, code = "TKR1ABCDEF", transactionTime = at,
        subject = name?.let { Subject(1, it, null) },
        type = TransactionType(id = 1, name = "paybill", isInc = isInc, displayName = if (isInc) "Received" else "Pay bill"),
        category = null, isInc = isInc,
    )

    private val payBill = txn("Kplc Prepaid", 1000.0, isInc = false, at = today.atTime(14, 32))
    private val buyGoods = txn("Mama Mboga", 70.0, isInc = false, at = today.atTime(12, 5))
    private val received = txn("Jane Doe", 3000.0, isInc = true, at = today.minusDays(2).atTime(18, 40))
    private val airtime = txn(null, 100.0, isInc = false, at = today.minusDays(2).atTime(9, 15))

    private val line = LineWidgetData(
        name = "M-PESA", balance = 12480.0, asOf = null, todayOut = 1070.0,
        recent = listOf(payBill, buyGoods, received, airtime),
    )

    private val shown = balanceText(line, hide = false, today)

    @Test
    fun shownLine() {
        assertEquals("M-PESA", shown.name)
        assertEquals("KES 12,480", shown.balance)
        assertEquals("-1,070", shown.side)
        assertEquals(Tone.NEGATIVE, shown.sideTone)
        assertFalse(shown.dated)
        assertTrue(shown.eye)
        assertEquals(EntryText("TODAY", "2:32 PM", "KPLC PREPAID", "-1,000", Tone.NEGATIVE), shown.entries[0])
        assertEquals(EntryText("WEDNESDAY", "6:40 PM", "JANE DOE", "+3,000", Tone.POSITIVE), shown.entries[2])
        assertEquals("Pay bill", shown.entries[3].name)
    }

    /** Hidden masks every amount and turns it neutral; names and times stay. */
    @Test
    fun hiddenLine() {
        val t = balanceText(line, hide = true, today)
        assertEquals("KES ••••", t.balance)
        assertEquals("••••", t.side)
        assertEquals(Tone.INK, t.sideTone)
        assertEquals(EntryText("TODAY", "2:32 PM", "KPLC PREPAID", "••••", Tone.INK), t.entries[0])
    }

    @Test
    fun nothingOutToday() {
        val t = balanceText(line.copy(todayOut = 0.0), hide = false, today)
        assertEquals("0", t.side)
        assertEquals(Tone.INK, t.sideTone)
    }

    /** A dormant line dates its last balance in place of Today; the date stays when hidden. */
    @Test
    fun dormantLineIsDated() {
        val old = line.copy(asOf = LocalDate.of(2026, 8, 3), todayOut = 0.0, recent = emptyList())
        val t = balanceText(old, hide = true, today)
        assertTrue(t.dated)
        assertEquals("3 Aug", t.side)
        assertEquals(Tone.INK, t.sideTone)
    }

    /** No line or no balance yet: a dash, nothing out, and no eye. */
    @Test
    fun noData() {
        for (t in listOf(balanceText(null, hide = true, today), balanceText(line.copy(balance = null, todayOut = 0.0), hide = true, today))) {
            assertEquals("—", t.balance)
            assertEquals("0", t.side)
            assertFalse(t.eye)
        }
        assertEquals("", balanceText(null, hide = false, today).name)
    }

    private fun headings(items: List<LedgerItem>) = items.filterIsInstance<LedgerItem.Heading>().map { it.text }
    private fun entries(items: List<LedgerItem>) = items.filterIsInstance<LedgerItem.Entry>().map { it.entry.time }

    /** Today's heading carries the money out; entries sit under their day's heading, newest first. */
    @Test
    fun ledgerGroupsByDay() {
        val items = ledgerItems(shown, heightDp = 500f, fontScale = 1f)
        assertEquals(LedgerItem.Heading("TODAY", "-1,070", Tone.NEGATIVE), items.first())
        assertEquals(listOf("TODAY", "WEDNESDAY"), headings(items))
        assertEquals(listOf("2:32 PM", "12:05 PM", "6:40 PM", "9:15 AM"), entries(items))
    }

    /** Room for one more entry but not a new day's heading with it: the older day does not start. */
    @Test
    fun ledgerStopsAtTheFirstMisfit() {
        val heading = 26f
        val twoToday = heading + 2 * ENTRY_DP
        assertEquals(listOf("2:32 PM", "12:05 PM"), entries(ledgerItems(shown, twoToday + ENTRY_DP, fontScale = 1f)))
        assertEquals(listOf("TODAY"), headings(ledgerItems(shown, twoToday + ENTRY_DP, fontScale = 1f)))
        assertEquals(listOf("2:32 PM", "12:05 PM", "6:40 PM"), entries(ledgerItems(shown, twoToday + heading + ENTRY_DP, fontScale = 1f)))
    }

    /** With nothing today, Today's heading still shows; larger text fits fewer entries. */
    @Test
    fun ledgerKeepsTodayAndFollowsFontScale() {
        val quiet = balanceText(line.copy(todayOut = 0.0, recent = listOf(received, airtime)), hide = false, today)
        val items = ledgerItems(quiet, heightDp = 200f, fontScale = 1f)
        assertEquals(listOf("TODAY", "WEDNESDAY"), headings(items))
        assertEquals(LedgerItem.Heading("TODAY", "0", Tone.INK), items.first())
        assertEquals(3, entries(ledgerItems(shown, 135f, fontScale = 1f)).size)
        assertEquals(2, entries(ledgerItems(shown, 135f, fontScale = 1.3f)).size)
    }

    @Test
    fun dormantLedgerStartsAsOf() {
        val old = balanceText(line.copy(asOf = LocalDate.of(2026, 8, 3), recent = listOf(received)), hide = false, today)
        assertEquals(listOf("AS OF", "WEDNESDAY"), headings(ledgerItems(old, 200f, fontScale = 1f)))
    }

    private val three = listOf(
        LineTotals("M-PESA", 12480.0, mshwari = 4000.0, fulizaLeft = 1150.0),
        LineTotals("M-PESA 2", 860.0, mshwari = null, fulizaLeft = 500.0),
        LineTotals("Airtel Money", 2310.0, mshwari = null, fulizaLeft = null),
    )

    @Test
    fun linesWithExtras() {
        assertEquals(
            listOf(
                LineText("M-PESA", "12,480", listOf("M-Shwari" to "4,000", "Fuliza left" to "1,150")),
                LineText("M-PESA 2", "860", listOf("Fuliza left" to "500")),
                LineText("AIRTEL MONEY", "2,310", emptyList()),
            ),
            linesText(three, hide = false),
        )
        assertEquals(LineText("M-PESA 2", "••••", listOf("Fuliza left" to "••••")), linesText(three, hide = true)[1])
    }

    /** Sub-lines show only when all of them fit; larger text needs more room. */
    @Test
    fun subLinesFitByHeight() {
        val text = linesText(three, hide = false)
        assertTrue(subLinesFit(text, heightDp = 191f, fontScale = 1f))
        assertFalse(subLinesFit(text, heightDp = 140f, fontScale = 1f))
        assertFalse(subLinesFit(text, heightDp = 191f, fontScale = 1.3f))
    }

    @Test
    fun sizeFitsLikeAndroid12() {
        assertEquals(BalanceLayout.SMALL, fitBalanceSize(180f, 300f).layout)
        assertEquals(BalanceLayout.WIDE, fitBalanceSize(300f, 101f).layout)
        assertEquals(BalanceLayout.LEDGER, fitBalanceSize(300f, 180f).layout)
        assertEquals(173f, fitBalanceSize(300f, 180f).height)
        assertEquals(BALANCE_SIZES.last(), fitBalanceSize(300f, 900f))
        assertEquals(BALANCE_SIZES.first(), fitBalanceSize(80f, 30f))
    }
}
