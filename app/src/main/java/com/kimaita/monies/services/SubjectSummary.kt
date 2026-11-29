package com.kimaita.monies.services

import com.kimaita.monies.data.dao.dtos.ActivityCell
import com.kimaita.monies.data.dao.dtos.SubjectDay
import com.kimaita.monies.ui.util.formatAmount
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

/** One square of a subject's activity grid. */
data class GridDay(val date: LocalDate, val count: Int, val total: Double)

/**
 * A Monday-to-Sunday column of the grid; [label] names the month whose 1st falls in it, or the
 * year for January, when [newYear] is set. Days after today are null.
 */
data class GridWeek(val label: String?, val days: List<GridDay?>, val newYear: Boolean = false)

private val spanMonth = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)
private val spanMonthYear = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)

/** A subject is dormant when its last payment is older than this: its counts then cover first to last, not to today. */
private const val DORMANT_MONTHS = 2L

fun isDormant(last: LocalDate, today: LocalDate): Boolean = last.isBefore(today.minusMonths(DORMANT_MONTHS))

/**
 * What follows "10 payments": "since Mar" (or "since Mar 2021") while payments go on, and for a
 * dormant subject "between Jan and Dec 2021", "between Jan 2021 and Mar 2023" or "in Mar 2021".
 */
fun countSpan(first: LocalDate, last: LocalDate, today: LocalDate): String {
    if (!isDormant(last, today)) return "since " + first.format(if (first.year == today.year) spanMonth else spanMonthYear)
    return when {
        YearMonth.from(first) == YearMonth.from(last) -> "in " + last.format(spanMonthYear)
        first.year == last.year -> "between ${first.format(spanMonth)} and ${last.format(spanMonthYear)}"
        else -> "between ${first.format(spanMonthYear)} and ${last.format(spanMonthYear)}"
    }
}

/** One month of a subject's transactions, in and out apart. */
data class MonthTotal(val incoming: Double, val outgoing: Double, val incomingCount: Int, val outgoingCount: Int)

private val monthFmt = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)

/**
 * The grid's weeks, newest first, from the week of the first payment to this week, and never fewer
 * than [minWeeks] so a young subject still fills the row.
 */
fun activityWeeks(days: List<SubjectDay>, today: LocalDate, minWeeks: Int = 24): List<GridWeek> {
    val byDate = days.associateBy { LocalDate.parse(it.day) }
    val thisMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val firstMonday = (byDate.keys.minOrNull() ?: today).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val count = maxOf(minWeeks, ChronoUnit.WEEKS.between(firstMonday, thisMonday).toInt() + 1)
    return (0 until count).map { w ->
        val monday = thisMonday.minusWeeks(w.toLong())
        val dates = (0..6).map { monday.plusDays(it.toLong()) }
        val first = dates.firstOrNull { it.dayOfMonth == 1 }
        GridWeek(
            label = first?.let { if (it.monthValue == 1) it.year.toString() else it.format(monthFmt) },
            newYear = first?.monthValue == 1,
            days = dates.map { d ->
                if (d.isAfter(today)) null
                else byDate[d].let { GridDay(d, (it?.incomingCount ?: 0) + (it?.outgoingCount ?: 0), (it?.incoming ?: 0.0) + (it?.outgoing ?: 0.0)) }
            },
        )
    }
}

fun monthTotals(days: List<SubjectDay>): Map<YearMonth, MonthTotal> =
    days.groupBy { YearMonth.from(LocalDate.parse(it.day)) }.mapValues { (_, ds) ->
        MonthTotal(ds.sumOf { it.incoming }, ds.sumOf { it.outgoing }, ds.sumOf { it.incomingCount }, ds.sumOf { it.outgoingCount })
    }

/**
 * A month's band text. With both directions shown: "-1,500 · +5,000", leaving out a side with
 * nothing. Otherwise the one direction ([incoming], else out) as "3,150 · 6 payments", the count
 * only when more than one; [plural] names what is counted.
 */
fun monthSummary(t: MonthTotal, bothShown: Boolean, incoming: Boolean, plural: String = "payments"): String {
    if (bothShown) {
        return listOfNotNull(
            t.outgoing.takeIf { t.outgoingCount > 0 }?.let { "-" + formatAmount(it) },
            t.incoming.takeIf { t.incomingCount > 0 }?.let { "+" + formatAmount(it) },
        ).joinToString(" · ")
    }
    val total = if (incoming) t.incoming else t.outgoing
    val count = if (incoming) t.incomingCount else t.outgoingCount
    return formatAmount(total) + if (count > 1) " · $count $plural" else ""
}

/**
 * "About **5 times a week**, mostly on weekday evenings." from [count] payments since [first], with
 * the time of day only when one slot holds at least half of five or more payments ([cells]). Null
 * below three payments, where a rate says nothing.
 */
fun howOften(count: Int, first: LocalDate, today: LocalDate, cells: List<ActivityCell>): String? {
    if (count < 3) return null
    val days = maxOf(7L, ChronoUnit.DAYS.between(first, today) + 1)
    return "About **${rate(count * 7.0 / days)}**" + (mostly(cells)?.let { ", $it." } ?: ".")
}

private fun times(n: Int, per: String) = when (n) {
    1 -> "once a $per"
    2 -> "twice a $per"
    else -> "$n times a $per"
}

private fun rate(perWeek: Double): String {
    val perMonth = perWeek * 52 / 12
    return when {
        perWeek >= 0.75 -> times(perWeek.roundToInt(), "week")
        perMonth >= 0.75 -> times(perMonth.roundToInt(), "month")
        else -> times(maxOf(1, (perWeek * 52).roundToInt()), "year")
    }
}

private val slotNames = listOf("mornings", "afternoons", "evenings", "nights")

/** "mostly on weekday evenings" when one slot (weekday 0 = Sunday) holds half or more of five or more payments. */
private fun mostly(cells: List<ActivityCell>): String? {
    val total = cells.sumOf { it.count }
    if (total < 5) return null
    val slot = (0..3).maxByOrNull { s -> cells.filter { it.slot == s }.sumOf { it.count } } ?: return null
    val inSlot = cells.filter { it.slot == slot }
    if (inSlot.sumOf { it.count } * 2 < total) return null
    val weekdayRate = inSlot.filter { it.weekday in 1..5 }.sumOf { it.count } / 5.0
    val weekendRate = inSlot.filter { it.weekday == 0 || it.weekday == 6 }.sumOf { it.count } / 2.0
    val name = slotNames[slot]
    return when {
        weekdayRate > weekendRate * 1.5 -> "mostly on weekday $name"
        weekendRate > weekdayRate * 1.5 -> "mostly on weekend $name"
        else -> "mostly in the $name"
    }
}
