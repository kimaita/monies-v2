package com.kimaita.monies.widget

import com.kimaita.monies.data.LineTotals
import com.kimaita.monies.data.LineWidgetData
import com.kimaita.monies.models.Transaction
import com.kimaita.monies.ui.components.relativeDay
import com.kimaita.monies.ui.components.signedAmount
import com.kimaita.monies.ui.components.timeFmt
import com.kimaita.monies.ui.util.dayMonthFmt
import com.kimaita.monies.ui.util.formatAmount
import com.kimaita.monies.ui.util.formatKes
import java.time.LocalDate

/** Which colour a figure takes; amounts turn [INK] while balances are hidden, so the sign does not show. */
internal enum class Tone { INK, POSITIVE, NEGATIVE }

/** One recent transaction as a ledger entry; [day] names the section it sits under ("TODAY", "WEDNESDAY"). */
internal data class EntryText(val day: String, val time: String, val name: String, val amount: String, val tone: Tone)

/** A Balance widget's words and figures, for any of its sizes. */
internal data class BalanceText(
    /** The line's name in capitals, or empty before there is any line. */
    val name: String,
    val balance: String,
    /** True for "As of" with a date (a dormant line); false for today's money out. */
    val dated: Boolean,
    val side: String,
    val sideTone: Tone,
    /** No eye before there is a balance to hide. */
    val eye: Boolean,
    val entries: List<EntryText>,
)

/** One line on the Balances widget, with M-Shwari and Fuliza under an M-PESA line. */
internal data class LineText(val name: String, val balance: String, val extras: List<Pair<String, String>>)

/** A row of the stretched Balance widget: a day heading (Today's with its money out) or an entry under one. */
internal sealed interface LedgerItem {
    data class Heading(val text: String, val total: String?, val tone: Tone) : LedgerItem
    data class Entry(val entry: EntryText) : LedgerItem
}

internal const val HIDDEN = "••••"
internal const val DASH = "—"
internal const val TODAY = "TODAY"

/** A heading's padding and rule, in dp; its text adds [HEADING_TEXT_DP] times the font scale. */
private const val HEADING_DP = 10f
private const val HEADING_TEXT_DP = 16f

/** An entry's fixed height, in dp, as in widget_ledger_entry.xml. */
internal const val ENTRY_DP = 26f

/** [line] as a Balance widget words it on [today]; null [line] is a phone with no lines yet. */
internal fun balanceText(line: LineWidgetData?, hide: Boolean, today: LocalDate): BalanceText {
    val balance = line?.balance
    val asOf = line?.asOf
    val out = line?.todayOut ?: 0.0
    return BalanceText(
        name = line?.name?.uppercase().orEmpty(),
        balance = when {
            balance == null -> DASH
            hide -> "KES $HIDDEN"
            else -> formatKes(balance)
        },
        dated = asOf != null,
        side = when {
            asOf != null -> asOf.format(dayMonthFmt)
            balance == null && out < 0.5 -> "0"
            hide -> HIDDEN
            out < 0.5 -> "0"
            else -> signedAmount(out, isInc = false)
        },
        sideTone = if (asOf == null && !hide && out >= 0.5) Tone.NEGATIVE else Tone.INK,
        eye = balance != null,
        entries = line?.recent.orEmpty().map { entryText(it, hide, today) },
    )
}

/** Who, when, and the signed amount; the type is left to the app, as the ledger has no room for it. */
private fun entryText(t: Transaction, hide: Boolean, today: LocalDate): EntryText {
    val subject = t.subject
    val time = t.transactionTime
    val date = time?.toLocalDate()
    return EntryText(
        day = when (date) {
            null -> ""
            today -> TODAY
            else -> relativeDay(date, today).uppercase()
        },
        time = time?.format(timeFmt).orEmpty(),
        name = (subject?.name ?: subject?.number)?.uppercase() ?: (t.type.displayName ?: t.type.name),
        amount = if (hide) HIDDEN else signedAmount(t.amount, t.isInc),
        tone = when {
            hide -> Tone.INK
            t.isInc -> Tone.POSITIVE
            else -> Tone.NEGATIVE
        },
    )
}

/**
 * The headings and entries that fit [heightDp], the space under the balance. Today's heading always
 * shows (a dormant line's reads "AS OF" its date); then entries, newest first, each under its day's
 * heading. It stops at the first entry that does not fit with its heading, so an older entry never
 * shows under a newer day.
 */
internal fun ledgerItems(text: BalanceText, heightDp: Float, fontScale: Float): List<LedgerItem> {
    val heading = HEADING_DP + HEADING_TEXT_DP * fontScale
    val items = mutableListOf<LedgerItem>(
        if (text.dated) LedgerItem.Heading("AS OF", text.side, Tone.INK)
        else LedgerItem.Heading(TODAY, text.side, text.sideTone),
    )
    var used = heading
    var day: String? = if (text.dated) null else TODAY
    for (entry in text.entries) {
        val newDay = entry.day != day
        val need = ENTRY_DP + if (newDay) heading else 0f
        if (used + need > heightDp) break
        if (newDay) items += LedgerItem.Heading(entry.day, null, Tone.INK)
        items += LedgerItem.Entry(entry)
        day = entry.day
        used += need
    }
    return items
}

/** Every line for the Balances widget; masked amounts when [hide]. */
internal fun linesText(lines: List<LineTotals>, hide: Boolean): List<LineText> {
    fun amount(v: Double) = if (hide) HIDDEN else formatAmount(v)
    return lines.map { l ->
        LineText(
            name = l.name.uppercase(),
            balance = amount(l.balance),
            extras = listOfNotNull(
                l.mshwari?.let { "M-Shwari" to amount(it) },
                l.fulizaLeft?.let { "Fuliza left" to amount(it) },
            ),
        )
    }
}

/**
 * Whether [lines] and all their M-Shwari and Fuliza sub-lines fit [heightDp], the space inside the
 * padding. When they do not, every sub-line goes, so no line is lost and none looks as if it had no
 * Fuliza. With three or more lines each line's sub-lines share one row.
 */
internal fun subLinesFit(lines: List<LineText>, heightDp: Float, fontScale: Float): Boolean {
    val many = lines.size > 2
    val header = 26f * fontScale
    val body = lines.sumOf { l ->
        val row = (if (many) 27f else 30f) * fontScale + 7f
        val subs = when {
            l.extras.isEmpty() -> 0f
            many -> 17f * fontScale
            else -> 19f * fontScale * l.extras.size
        }
        (row + subs).toDouble()
    }
    return header + body <= heightDp
}
