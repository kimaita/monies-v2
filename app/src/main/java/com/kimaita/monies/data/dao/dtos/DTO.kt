package com.kimaita.monies.data.dao.dtos

/**
 * Data class to hold the result of the income vs. expense query.
 */
data class IncExp(
    val income: Double = 0.0,
    val expense: Double = 0.0,
    val incomeCount: Int = 0,
    val incomeCost: Double = 0.0,
    val expenseCost: Double = 0.0,
    val expenseCount: Int = 0
)

/** What a trace's rows add up to (transfers' amounts left out). */
data class TraceTotals(
    val count: Int = 0,
    val income: Double = 0.0,
    val expense: Double = 0.0,
    val fees: Double = 0.0,
)

/**
 * Data class to hold the result of the category spending query.
 */
data class CategorySpending(
    val name: String,
    val total: Double,
    val totalCost: Double,
    val count: Int = 0,
)

/**
 * Data class to hold the result of the period total query.
 */
data class DailyTotal(
    val day: String,
    val total: Double,
    val count: Int
)

/** A subject that is one of the user's own accounts: a loan (Fuliza, M-Shwari loan) or savings (M-Shwari, Lock Savings). */
enum class AccountKind { LOAN, SAVINGS }

/**
 * A subject's totals, transfers included. [isPerson]: any of its transactions is a send to or
 * receipt from a person. [account]: the kind of account the subject is, when it is one.
 */
data class SubjectStats(
    val incomingTotal: Double = 0.0,
    val outgoingTotal: Double = 0.0,
    val incomingCount: Int = 0,
    val outgoingCount: Int = 0,
    val totalCost: Double = 0.0,
    val firstTime: java.time.LocalDateTime? = null,
    val lastTime: java.time.LocalDateTime? = null,
    val isPerson: Boolean = false,
    val account: AccountKind? = null,
)

/** One day of a subject's transactions, money in and out apart; [day] is ISO yyyy-MM-dd. */
data class SubjectDay(
    val day: String,
    val incoming: Double,
    val outgoing: Double,
    val incomingCount: Int,
    val outgoingCount: Int,
)

data class CashFlowBucket(
    val bucket: String,
    val income: Double,
    val expense: Double,
    val cost: Double
)


data class ActivityCell(val weekday: Int, val slot: Int, val count: Int)

/** What moved the balance in a range: see [com.kimaita.monies.data.dao.TransactionsDao.getWalkTotals]. */
data class WalkTotals(
    val income: Double = 0.0,
    val expense: Double = 0.0,
    val fees: Double = 0.0,
    val mshwariIn: Double = 0.0,
    val mshwariOut: Double = 0.0,
    val fulizaIn: Double = 0.0,
    val fulizaOut: Double = 0.0,
    val fulizaFees: Double = 0.0,
)

/** The biggest single payment in ([isInc]) or out of a range; [time] is ISO text. */
data class LargestPayment(val isInc: Boolean, val amount: Double, val time: String, val category: String?)

/** One payment out on the calendar's tapped day; [time] is ISO text, [name] null without a subject. */
data class DayPayment(val name: String?, val time: String, val amount: Double)

/** Fees paid on one transaction type in a range, and on how many transactions. */
data class TypeFees(val name: String, val fees: Double, val count: Int)

/** One bucket of the balance line: the balance it closed on, and the lowest and highest after any of its transactions. */
data class BalanceSlice(val bucket: String, val closing: Float, val low: Float, val high: Float)

/** A line's [BalanceSlice]; [bucket] is null for its balance just before the range starts (all three the same). */
data class LineBalanceSlice(val lineId: Int, val bucket: String?, val closing: Float, val low: Float, val high: Float)

/** A line's latest balance in a bucket; [bucket] is null for its balance just before the range starts. */
data class LineBalanceBucket(val lineId: Int, val bucket: String?, val balance: Float)

/** Subject ranked by spend (top subjects, cross-filterable). */
data class SubjectAmount(val subjectId: Long, val name: String, val amount: Double, val count: Int = 0)

/** Subject ranked by frequency (leaderboard). */
data class SubjectCount(val subjectId: Long, val name: String, val count: Int)

/** Income grouped by source (treemap). */
data class SourceAmount(val subjectId: Long, val name: String, val amount: Double, val count: Int = 0)

data class WeekdayCount(val weekday: Int, val count: Int, val total: Double)

/** Raw rows for recurring detection (grouped + analysed in Kotlin). */
data class SubjectOccurrence(
    val subjectId: Long, val name: String,
    val transactionTime: String, val amount: Double,
)

/** A line (root account) with its latest known balance, as read from the database. */
data class LineBalance(
    val accountId: Int,
    val provider: String,
    val label: String?,
    val balance: Double?,
)

/** A balance and the time (ISO text) of the message that gave it. */
data class BalanceAt(val balance: Double, val transactionTime: String)

/** A line with its display name (see [lineNames]) and latest balance. */
data class AccountBalance(
    val accountId: Int,
    val name: String,
    val balance: Double?,
    val provider: String,
)

/** A Fuliza or M-Shwari loan transaction: type name, time (ISO text), amount, and the stored message. */
data class FulizaRow(
    val typeName: String,
    val transactionTime: String,
    val amount: Double,
    val message: String,
)

/** The display name of a stored provider key, or the key itself when no [com.kimaita.monies.models.Provider] matches. */
fun providerName(provider: String): String =
    com.kimaita.monies.models.Provider.entries.firstOrNull { it.name == provider }?.displayName ?: provider

/**
 * The one place account names are made: the label if set, else the provider's display name,
 * numbered ("M-PESA", "M-PESA 2") when a provider has several lines. [lines] must be in order of
 * first activity.
 */
fun lineNames(lines: List<LineBalance>): Map<Int, String> {
    val perProvider = lines.groupingBy { it.provider }.eachCount()
    val seen = HashMap<String, Int>()
    return lines.associate { l ->
        val n = (seen[l.provider] ?: 0) + 1
        seen[l.provider] = n
        val base = providerName(l.provider)
        l.accountId to (l.label?.takeIf { it.isNotBlank() } ?: if (perProvider.getValue(l.provider) > 1 && n > 1) "$base $n" else base)
    }
}

/**
 * The short tag of each line for the top bar's SIM icon: the provider's first letter, numbered from
 * its second line ("M", "M2", "A"). Numbered exactly as [lineNames] is, over the same [lines] (dormant
 * included), and never changed by a label.
 */
fun lineTags(lines: List<LineBalance>): Map<Int, String> {
    val seen = HashMap<String, Int>()
    return lines.associate { l ->
        val n = (seen[l.provider] ?: 0) + 1
        seen[l.provider] = n
        val letter = providerName(l.provider).firstOrNull()?.uppercaseChar() ?: '?'
        l.accountId to if (n > 1) "$letter$n" else "$letter"
    }
}

/** A line as read for Settings: provider, label, transaction count and the time of its last transaction. */
data class LineSummary(
    val accountId: Int,
    val provider: String,
    val label: String?,
    val count: Int,
    val lastActivity: String?,
)

/** A line for the Settings list; [dormant] lines have been quiet for over 90 days before the newest transaction. */
data class AccountLine(
    val accountId: Int,
    val name: String,
    val provider: String,
    val count: Int,
    val lastActivity: String?,
    val dormant: Boolean,
)

fun accountLines(lines: List<LineSummary>): List<AccountLine> {
    val names = lineNames(lines.map { LineBalance(it.accountId, it.provider, it.label, null) })
    val newest = lines.mapNotNull { it.lastActivity }.maxOrNull()?.let { java.time.LocalDateTime.parse(it) }
    return lines.map {
        val last = it.lastActivity
        val dormant = last != null && newest != null &&
            java.time.LocalDateTime.parse(last).isBefore(newest.minusDays(90))
        AccountLine(it.accountId, names.getValue(it.accountId), it.provider, it.count, last, dormant)
    }
}

/** A category with a monthly budget and what was spent against it. */
data class CategoryBudget(val id: Int, val name: String, val budget: Double, val spent: Double) {
    /** Share of the budget used, 0..1 for the bar. */
    val progress: Float get() = if (budget <= 0.0) 0f else (spent / budget).toFloat().coerceIn(0f, 1f)
    val isOver: Boolean get() = spent > budget
}

/** A category with this calendar month's money out ([spent], over [count] payments) and its budget, if any. */
data class CategoryMonth(val id: Int, val name: String, val budget: Double?, val spent: Double, val count: Int) {
    val isOver: Boolean get() = budget != null && spent > budget
}
