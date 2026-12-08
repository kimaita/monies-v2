package com.kimaita.monies.services

import com.kimaita.monies.data.dao.dtos.KeyCount
import com.kimaita.monies.models.SortOrder
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The band floors the list's amount groups use, largest first; the SQL in TransactionsDao.getListGroups matches. */
val AMOUNT_BANDS = listOf(100000, 50000, 20000, 10000, 5000, 2000, 1000, 500, 200, 100, 0)

/** The coarser floors the rail marks amounts with, so a handful of marks cover the range. */
private val AMOUNT_MARKS = listOf(100000, 10000, 1000, 100, 0)

/** A rail marks years when the list spans more months than this, otherwise months. */
const val MONTHS_BY_YEAR = 14

/** Lists shorter than this many rows get no scrollbar: a few flicks reach either end. */
const val LONG_LIST = 100

private val monthYear = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)
private val monthOnly = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)

private val MONTH_KEY = Regex("""\d{4}-\d{2}""")

/** True when [sort] lists by amount, so its rail groups by amount band. */
fun byAmount(sort: SortOrder): Boolean = sort == SortOrder.AMOUNT_DESC || sort == SortOrder.AMOUNT_ASC

/** A label on the rail and the row it starts at. */
data class RailMark(val label: String, val row: Int)

/**
 * A list's rows, [counted] in list order (months, or amount bands when [byAmount]), for its scrollbar:
 * which group a row falls in, what the bubble beside the thumb says, and where the marks go. Groups
 * of the other kind (months with [byAmount], bands without) count as none, so a sort change that
 * reaches the screen before its new groups shows no rail for a moment rather than failing.
 */
class RailIndex(counted: List<KeyCount>, private val byAmount: Boolean) {
    private val groups: List<KeyCount> =
        if (counted.all { if (byAmount) it.key.toIntOrNull() != null else MONTH_KEY.matches(it.key) }) counted else emptyList()

    private val starts = IntArray(groups.size).also { s ->
        var at = 0
        groups.forEachIndexed { i, g -> s[i] = at; at += g.count }
    }

    /** How many rows the list holds. */
    val total: Int = groups.sumOf { it.count }

    /**
     * The index of the group [row] falls in; rows past either end fall in the first or last group.
     * Groups are never empty (they come from GROUP BY), so [starts] rises strictly.
     */
    private fun groupAt(row: Int): Int {
        val i = starts.asList().binarySearch(row.coerceIn(0, (total - 1).coerceAtLeast(0)))
        return if (i >= 0) i else -i - 2
    }

    /** What the bubble says for [row]: "Nov 2026", or "5,000+" and "Under 100" by amount. Empty for an empty list. */
    fun label(row: Int): String {
        if (groups.isEmpty()) return ""
        val key = groups[groupAt(row)].key
        return if (byAmount) bandLabel(key.toInt()) else YearMonth.parse(key).format(monthYear)
    }

    /**
     * The marks: years when the list spans more than [MONTHS_BY_YEAR] months, else months; by amount,
     * the coarse floors in [AMOUNT_MARKS]. Each sits at the first row of its year, month or range.
     */
    val marks: List<RailMark> = when {
        groups.isEmpty() -> emptyList()
        byAmount -> marksBy { k -> AMOUNT_MARKS.first { k.toInt() >= it }.let { if (it == 0) "<100" else "${short(it)}+" } }
        spanMonths() > MONTHS_BY_YEAR -> marksBy { it.take(4) }
        else -> marksBy { YearMonth.parse(it).format(monthOnly) }
    }

    private fun marksBy(name: (String) -> String): List<RailMark> {
        val out = ArrayList<RailMark>()
        groups.forEachIndexed { i, g ->
            val n = name(g.key)
            if (out.lastOrNull()?.label != n) out += RailMark(n, starts[i])
        }
        return out
    }

    private fun spanMonths(): Long {
        val months = groups.map { YearMonth.parse(it.key) }
        return java.time.temporal.ChronoUnit.MONTHS.between(months.min(), months.max()) + 1
    }
}

/** A rail with no rows, shown as none: the start value, and the trace's. */
val NO_RAIL = RailIndex(emptyList(), byAmount = false)

/** "5,000+" for a band floor, "Under 100" for the lowest. */
fun bandLabel(floor: Int): String = if (floor == 0) "Under 100" else "%,d+".format(Locale.ENGLISH, floor)

private fun short(n: Int): String = if (n >= 1000) "${n / 1000}k" else n.toString()
