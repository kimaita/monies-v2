package com.kimaita.monies.models.analytics

import java.time.LocalDate
import java.time.LocalDateTime

/**
 * One slice of the balance line. [balance] is where it closed; [low] and [high] how far it went, its
 * opening included; [change] closing less opening, null when the opening is unknown. [label] names it
 * in the tooltip, [axisLabel] under the axis and [mark] beside a High or Low marker. It covers the days
 * [start] to [end].
 */
data class BalancePoint(
    val label: String,
    val balance: Float,
    val axisLabel: String,
    val start: LocalDate,
    val end: LocalDate = start,
    val low: Float = balance,
    val high: Float = balance,
    val change: Float? = null,
    val mark: String = axisLabel,
)

data class RecurringPayment(
    val name: String,
    /** "Weekly", "Monthly", "Every 3 days", "~Monthly"… */
    val cadenceLabel: String,
    val typicalAmount: Double,
    val lastDate: LocalDateTime,
    val nextEstimate: LocalDateTime,
    val occurrences: Int,
    val irregular: Boolean,
    /** The cadence as a whole period: 7 for weekly, 30.44 for monthly (see `nominalPeriodDays`). */
    val periodDays: Double,
)
