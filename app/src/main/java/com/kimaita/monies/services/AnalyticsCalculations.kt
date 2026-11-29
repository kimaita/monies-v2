package com.kimaita.monies.services


import com.kimaita.monies.data.dao.dtos.ActivityCell
import com.kimaita.monies.data.dao.dtos.BalanceSlice
import com.kimaita.monies.data.dao.dtos.CategorySpending
import com.kimaita.monies.data.dao.dtos.LineBalanceSlice
import com.kimaita.monies.data.dao.dtos.DailyTotal
import com.kimaita.monies.data.dao.dtos.WeekdayCount
import com.kimaita.monies.data.database.models.TransactionType
import com.kimaita.monies.models.TimeFilter
import com.kimaita.monies.models.analytics.BalancePoint
import com.kimaita.monies.models.export.NamedRef
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

data class StreakSummary(
    val currentStreak: Int,
    val longestActive: Int,
    val longestNoSpend: Int,
    val intensities: Map<LocalDate, Double>,
)

/** Active = a day with any spending. Walks the inclusive [start, end] range. */
fun computeStreaks(daily: List<DailyTotal>, start: LocalDate, end: LocalDate): StreakSummary {
    val byDay = daily.associate { LocalDate.parse(it.day) to it.total }
    var longestActive = 0;
    var longestNoSpend = 0
    var runActive = 0;
    var runIdle = 0;
    var current = 0
    var d = start
    while (!d.isAfter(end)) {
        val active = (byDay[d] ?: 0.0) > 0.0
        if (active) {
            runActive++; runIdle = 0; longestActive = maxOf(longestActive, runActive)
        } else {
            runIdle++; runActive = 0; longestNoSpend = maxOf(longestNoSpend, runIdle)
        }
        d = d.plusDays(1)
    }
    d = end
    while (!d.isBefore(start) && (byDay[d] ?: 0.0) > 0.0) {
        current++; d = d.minusDays(1)
    }
    return StreakSummary(current, longestActive, longestNoSpend, byDay)
}

/** A breakdown row: the label shown, its amount, and the ids tapping it narrows the entries to. */
data class SliceValue(
    val label: String,
    val value: Float,
    val categoryIds: List<Int> = emptyList(),
    val typeIds: List<Int> = emptyList(),
    /** How many payments the row adds up. */
    val count: Int = 0,
)

fun categorySlices(rows: List<CategorySpending>, categories: List<NamedRef<Int>>): List<SliceValue> =
    rows.map { r ->
        SliceValue(r.name, r.total.toFloat(), categories.filter { it.name == r.name }.map { it.id }, count = r.count)
    }.sortedByDescending { it.value }

/** The types that share one display name ("Airtime"), shown as a single choice. */
data class TypeGroup(val label: String, val ids: List<Int>)

fun typeGroups(types: List<TransactionType>): List<TypeGroup> =
    types.groupBy { it.finalDisplayName }.map { (label, group) -> TypeGroup(label, group.map { it.id }) }

/** Every id of the group is selected. */
fun TypeGroup.isSelected(selected: Set<Int>): Boolean = ids.isNotEmpty() && selected.containsAll(ids)

/** Selects all of the group's ids, or deselects them when they are all selected already. */
fun Set<Int>.toggleGroup(group: TypeGroup): Set<Int> =
    if (group.isSelected(this)) this - group.ids.toSet() else this + group.ids

/** How many choices the selected ids make up: a group counts once however many of its ids are in. */
fun countTypeChoices(selected: Set<Int>, groups: List<TypeGroup>): Int =
    groups.count { g -> g.ids.any { it in selected } } + selected.count { id -> groups.none { id in it.ids } }

/** Which filter an active-filter chip stands for, so tapping it clears that one. */
enum class FilterKind { DIRECTION, TYPE, CATEGORY, SUBJECT }

/** One active-filter chip; [ids] are the types or the category a TYPE or CATEGORY chip removes. */
data class ActiveFilter(val kind: FilterKind, val label: String, val ids: List<Int> = emptyList())

/**
 * The chips for the filters in use, in the sheet's order: "Money out", each type by name
 * ("Airtime", "Till"), each category by name ("Food", "Rent"), and a single subject by name or
 * several as a count ("Subjects · 4"). Before the names load, a type or category reads as "Type"
 * or "Category".
 */
fun activeFilters(
    nature: Boolean?,
    typeIds: List<Int>,
    categoryIds: List<Int>,
    subjects: List<NamedRef<Long>>,
    types: List<TypeGroup>,
    categories: List<NamedRef<Int>>,
): List<ActiveFilter> = buildList {
    nature?.let { add(ActiveFilter(FilterKind.DIRECTION, if (it) "Money in" else "Money out")) }
    val pickedTypes = typeIds.toSet()
    types.filter { g -> g.ids.any { it in pickedTypes } }.forEach { g ->
        add(ActiveFilter(FilterKind.TYPE, g.label, g.ids))
    }
    typeIds.filter { id -> types.none { id in it.ids } }.forEach { id ->
        add(ActiveFilter(FilterKind.TYPE, "Type", listOf(id)))
    }
    categoryIds.forEach { id ->
        add(ActiveFilter(FilterKind.CATEGORY, categories.firstOrNull { it.id == id }?.name ?: "Category", listOf(id)))
    }
    if (subjects.isNotEmpty()) {
        add(ActiveFilter(FilterKind.SUBJECT, subjects.singleOrNull()?.name ?: "Subjects · ${subjects.size}"))
    }
}

/** Rows by type, under the type's display name. Types sharing a display name ("Airtime") become one row. */
fun typeSlices(rows: List<CategorySpending>, types: List<TransactionType>): List<SliceValue> {
    val labelOf = types.associate { it.name to it.finalDisplayName }
    val idsOf = typeGroups(types).associate { it.label to it.ids }
    return rows.groupBy { labelOf[it.name] ?: it.name }
        .map { (label, group) ->
            SliceValue(label, group.sumOf { it.total }.toFloat(), typeIds = idsOf[label].orEmpty(), count = group.sumOf { it.count })
        }
        .sortedByDescending { it.value }
}

/** Tapping the selected row clears the selection. */
fun toggleSlice(current: String?, tapped: String?): String? = if (current == tapped) null else tapped

/**
 * The (categories, types) the entries below the breakdown are narrowed to: the selected row's ids,
 * else the filters already in force. A selection whose row has gone narrows nothing.
 */
fun sliceFilter(
    slices: List<SliceValue>, selected: String?, categories: List<Int>?, types: List<Int>?,
): Pair<List<Int>?, List<Int>?> {
    val s = slices.firstOrNull { it.label == selected }
    return (s?.categoryIds?.takeIf { it.isNotEmpty() } ?: categories) to
            (s?.typeIds?.takeIf { it.isNotEmpty() } ?: types)
}

/**
 * For bucket keys that start with the year ("2026-03", "2026-45", "2026-03-14 09"): the year at each
 * bucket where a new one begins, null elsewhere. The first bucket is marked only when the buckets
 * span several years, so one year of data carries no markers.
 */
fun yearStarts(buckets: List<String>): List<String?> {
    val years = buckets.map { it.take(4) }
    val several = years.distinct().size > 1
    return years.mapIndexed { i, y -> if (if (i == 0) several else y != years[i - 1]) y else null }
}

private val dateFmt = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val dateYearFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
private val dateShortYearFmt = DateTimeFormatter.ofPattern("d MMM yy", Locale.ENGLISH)
private val hourFmt = DateTimeFormatter.ofPattern("HH:00", Locale.ENGLISH)
private val monthYearFmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
private val monthShortYearFmt = DateTimeFormatter.ofPattern("MMM yy", Locale.ENGLISH)
private val monthMarkFmt = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)

private const val SAME = "+0 days"

/**
 * How finely the balance line is cut, as strftime arguments: [format] names the bucket after the
 * [shift] and [snap] modifiers, so a week is named by its Monday.
 */
enum class BalanceUnit(val format: String, val shift: String = SAME, val snap: String = SAME) {
    HOUR("%Y-%m-%d %H"),
    DAY("%Y-%m-%d"),
    WEEK("%Y-%m-%d", "-6 days", "weekday 1"),
    MONTH("%Y-%m"),
}

/** The unit for a period [days] long: hours up to a week, days up to about four months, weeks up to two years, then months. */
fun balanceUnitFor(days: Long): BalanceUnit = when {
    days <= 7 -> BalanceUnit.HOUR
    days <= 120 -> BalanceUnit.DAY
    days <= 730 -> BalanceUnit.WEEK
    else -> BalanceUnit.MONTH
}

/**
 * The days from [start] to [end] (ISO text, end exclusive). An open start is [first], where history
 * starts, and with neither the period counts as long; an open end is tomorrow.
 */
fun periodDays(start: String?, end: String?, first: LocalDate?, today: LocalDate): Long {
    val from = start?.let { LocalDate.parse(it.take(10)) } ?: first ?: return Long.MAX_VALUE
    val to = end?.let { LocalDate.parse(it.take(10)) } ?: today.plusDays(1)
    return ChronoUnit.DAYS.between(from, to)
}

private fun bucketStart(bucket: String, unit: BalanceUnit): LocalDateTime = when (unit) {
    BalanceUnit.HOUR -> LocalDateTime.parse(bucket.replace(' ', 'T') + ":00")
    BalanceUnit.DAY, BalanceUnit.WEEK -> LocalDate.parse(bucket).atStartOfDay()
    BalanceUnit.MONTH -> YearMonth.parse(bucket).atDay(1).atStartOfDay()
}

private fun next(t: LocalDateTime, unit: BalanceUnit): LocalDateTime = when (unit) {
    BalanceUnit.HOUR -> t.plusHours(1)
    BalanceUnit.DAY -> t.plusDays(1)
    BalanceUnit.WEEK -> t.plusWeeks(1)
    BalanceUnit.MONTH -> t.plusMonths(1)
}

/**
 * The balance line from [rows], ascending buckets of [unit]. A bucket with no transactions between two
 * that have some gets the balance carried over, so the points are evenly spaced in time. Each point's
 * low and high take in its opening (the closing before it, or [opening] for the first) and its change
 * is closing less opening. The tooltip names the hour, the day, "Week of 3 Mar 2025" or "March 2024";
 * the axis gives the hour when every point is on one day, and two-digit years across years.
 */
fun balancePoints(rows: List<BalanceSlice>, unit: BalanceUnit, opening: Float? = null): List<BalancePoint> {
    if (rows.isEmpty()) return emptyList()
    val filled = ArrayList<Pair<LocalDateTime, BalanceSlice>>(rows.size)
    var prev: Pair<LocalDateTime, BalanceSlice>? = null
    for (r in rows) {
        val at = bucketStart(r.bucket, unit)
        prev?.let { (t, p) ->
            var gap = next(t, unit)
            while (gap < at) {
                filled += gap to BalanceSlice(r.bucket, p.closing, p.closing, p.closing)
                gap = next(gap, unit)
            }
        }
        filled += at to r
        prev = at to r
    }
    val firstDay = filled.first().first.toLocalDate()
    val lastDay = filled.last().first.toLocalDate()
    val sameDay = firstDay == lastDay
    val several = firstDay.year != lastDay.year
    var open = opening
    return filled.map { (t, r) ->
        val day = t.toLocalDate()
        val o = open
        open = r.closing
        BalancePoint(
            label = when (unit) {
                BalanceUnit.HOUR -> "${day.format(dateFmt)} ${t.format(hourFmt)}"
                BalanceUnit.DAY -> day.format(dateYearFmt)
                BalanceUnit.WEEK -> "Week of ${day.format(dateYearFmt)}"
                BalanceUnit.MONTH -> day.format(monthYearFmt)
            },
            balance = r.closing,
            axisLabel = when {
                unit == BalanceUnit.HOUR && sameDay -> t.format(hourFmt)
                unit == BalanceUnit.MONTH -> day.format(monthShortYearFmt)
                several -> day.format(dateShortYearFmt)
                else -> day.format(dateFmt)
            },
            start = day,
            end = when (unit) {
                BalanceUnit.HOUR, BalanceUnit.DAY -> day
                BalanceUnit.WEEK -> day.plusDays(6)
                BalanceUnit.MONTH -> day.plusMonths(1).minusDays(1)
            },
            low = if (o == null) r.low else minOf(r.low, o),
            high = if (o == null) r.high else maxOf(r.high, o),
            change = o?.let { r.closing - it },
            mark = when (unit) {
                BalanceUnit.HOUR, BalanceUnit.DAY -> day.format(dateFmt)
                BalanceUnit.WEEK -> "week of ${day.format(dateFmt)}"
                BalanceUnit.MONTH -> day.format(monthMarkFmt)
            },
        )
    }
}

/**
 * Fees as a percentage of [expense] (outgoing money excluding transfers and fees), or null when
 * nothing was spent.
 */
fun feeShare(fees: Double, expense: Double): Double? = if (expense > 0.0) fees / expense * 100 else null

private val slotNames = listOf("mornings", "afternoons", "evenings", "nights")
private val slotRanges = listOf("5 am to 12 pm", "12 to 5 pm", "5 to 10 pm", "10 pm to 5 am")

/**
 * One sentence on when the activity is, from the time-of-day cells (slot 0 morning .. 3 night,
 * weekday 0 = Sunday): the busiest slot, and "weekday" or "weekend" when that slot's per-day rate is
 * over 1.5 times the other's. The slot is between `**` marks, to be shown bold. Null when there are
 * fewer than 5 transactions.
 */
fun activeSummary(cells: List<ActivityCell>): String? {
    if (cells.sumOf { it.count } < 5) return null
    val slot = (0..3).maxByOrNull { s -> cells.filter { it.slot == s }.sumOf { it.count } } ?: return null
    val inSlot = cells.filter { it.slot == slot }
    val weekdayRate = inSlot.filter { it.weekday in 1..5 }.sumOf { it.count } / 5.0
    val weekendRate = inSlot.filter { it.weekday == 0 || it.weekday == 6 }.sumOf { it.count } / 2.0
    val name = slotNames[slot]
    val range = slotRanges[slot]
    return when {
        weekdayRate > weekendRate * 1.5 -> "Most active on **weekday $name**, $range."
        weekendRate > weekdayRate * 1.5 -> "Most active on **weekend $name**, $range."
        else -> "Most active in the **$name**, $range."
    }
}

/**
 * The lines' slices added up per bucket, each line carrying its last closing (from before the range
 * too) into buckets where it has no transactions. A line's low and high take in its own opening, and
 * the sum adds the lines' lows and highs, so the band is the widest the lines could have spread
 * together, a little wider than the true combined one when two lines dipped on different days.
 */
fun sumLineSlices(rows: List<LineBalanceSlice>): List<BalanceSlice> {
    val current = rows.filter { it.bucket == null }.associate { it.lineId to it.closing }.toMutableMap()
    val byBucket = rows.filter { it.bucket != null }.groupBy { it.bucket!! }
    return byBucket.keys.sorted().map { b ->
        val here = byBucket.getValue(b).associateBy { it.lineId }
        var closing = 0f
        var low = 0f
        var high = 0f
        for (line in current.keys + here.keys) {
            val before = current[line]
            val r = here[line]
            if (r == null) {
                closing += before!!; low += before; high += before
            } else {
                closing += r.closing
                low += if (before == null) r.low else minOf(r.low, before)
                high += if (before == null) r.high else maxOf(r.high, before)
            }
        }
        here.values.forEach { current[it.lineId] = it.closing }
        BalanceSlice(b, closing, low, high)
    }
}

/** The days of [daily] on or after [start]; one query over a wide window serves several shorter ones. */
fun daysFrom(daily: List<DailyTotal>, start: LocalDate): List<DailyTotal> {
    val from = start.toString()
    return daily.filter { it.day >= from }
}

fun bucketFormatFor(tf: TimeFilter): String = when (tf) {
    TimeFilter.DAY -> "%Y-%m-%d %H"
    TimeFilter.WEEK -> "%Y-%m-%d"
    TimeFilter.MONTH -> "%Y-%W"
    TimeFilter.SIX_MONTHS, TimeFilter.YTD, TimeFilter.ALL -> "%Y-%m"
    is TimeFilter.CustomRange -> "%Y-%m-%d"
}

private val monthAbbrev =
    arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

fun bucketLabel(bucket: String, tf: TimeFilter): String = when (tf) {
    TimeFilter.DAY -> bucket.substringAfter(" ", bucket) + "h"
    TimeFilter.WEEK, is TimeFilter.CustomRange -> bucket.substringAfterLast("-")
    TimeFilter.MONTH -> "Wk " + bucket.substringAfterLast("-")
    else -> bucket.substringAfterLast("-").toIntOrNull()
        ?.let { monthAbbrev.getOrElse(it - 1) { bucket } } ?: bucket
}

fun daysForFilter(tf: TimeFilter, spanDays: Int?, today: LocalDate = LocalDate.now()): Int = when (tf) {
    TimeFilter.DAY -> 1
    TimeFilter.WEEK -> 7
    TimeFilter.MONTH -> 30
    TimeFilter.SIX_MONTHS -> 182
    TimeFilter.YTD -> today.dayOfYear
    TimeFilter.ALL -> spanDays ?: 1
    is TimeFilter.CustomRange ->
        (ChronoUnit.DAYS.between(
            tf.startDate.toLocalDate(),
            tf.endDate.toLocalDate()
        ) + 1).toInt()
            .coerceAtLeast(1)
}


/**
 * The days a "%Y-%W" bucket covers, as SQLite counts weeks: week 1 starts on the year's first Monday,
 * week 0 is the days before it. Kept within the year. Null for another key.
 */
fun weekDays(bucket: String): ClosedRange<LocalDate>? {
    val year = bucket.take(4).toIntOrNull() ?: return null
    val week = bucket.substringAfter('-', "").toIntOrNull() ?: return null
    val jan1 = LocalDate.of(year, 1, 1)
    val firstMonday = jan1.with(java.time.temporal.TemporalAdjusters.nextOrSame(java.time.DayOfWeek.MONDAY))
    val start = if (week == 0) jan1 else firstMonday.plusWeeks(week - 1L)
    val end = if (week == 0) firstMonday.minusDays(1) else start.plusDays(6)
    return start..minOf(end, LocalDate.of(year, 12, 31))
}

/** "2 to 8 Nov", or "28 Oct to 3 Nov" across months. */
fun dayRangeLabel(r: ClosedRange<LocalDate>): String =
    if (r.start.month == r.endInclusive.month) "${r.start.dayOfMonth} to ${r.endInclusive.format(dateFmt)}"
    else "${r.start.format(dateFmt)} to ${r.endInclusive.format(dateFmt)}"
