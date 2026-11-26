package com.kimaita.monies.data

import com.kimaita.monies.data.dao.CategoryDao
import com.kimaita.monies.data.dao.SubjectDao
import com.kimaita.monies.data.dao.TransactionTypeDao
import com.kimaita.monies.data.dao.TransactionsDao
import com.kimaita.monies.data.dao.dtos.CategoryBudget
import com.kimaita.monies.data.dao.dtos.CategoryMonth
import com.kimaita.monies.models.StatsFilter
import com.kimaita.monies.services.RecurringDetector
import com.kimaita.monies.services.BalanceUnit
import com.kimaita.monies.services.sumLineSlices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/** Totals, breakdowns and trends for Analytics, Home's summary and the budgets, for the selected account. */
@Singleton
class AnalyticsRepository @Inject constructor(
    private val transactionsDao: TransactionsDao,
    private val categoryDao: CategoryDao,
    private val transactionTypeDao: TransactionTypeDao,
    private val subjectDao: SubjectDao,
    private val recurringDetector: RecurringDetector,
    private val accounts: AccountsRepository,
) {

    fun getIncomeVsExpense(f: StatsFilter) = accounts.forAccount {
        transactionsDao.getIncomeVsExpense(f.start, f.end, f.subjects, f.categories, f.types, it)
    }

    fun getCashFlow(bucketFormat: String, f: StatsFilter) = accounts.forAccount {
        transactionsDao.getCashFlow(bucketFormat, f.start, f.end, f.subjects, f.categories, f.types, it)
    }

    fun getCategorySpending(f: StatsFilter, natureFilter: Boolean? = null) = accounts.forAccount {
        categoryDao.getCategorySpending(
            f.start, f.end, f.subjects, f.categories, f.types, natureFilter, it
        )
    }

    fun getTypeSpending(f: StatsFilter, natureFilter: Boolean? = null) = accounts.forAccount {
        transactionTypeDao.getTypeSpending(
            f.start, f.end, f.subjects, f.categories, f.types, natureFilter, it
        )
    }

    fun getActivityByTimeOfDay(f: StatsFilter, natureFilter: Boolean? = null) = accounts.forAccount {
        transactionsDao.getActivityByTimeOfDay(
            f.start, f.end, f.subjects, f.categories, f.types, natureFilter, it
        )
    }

    /**
     * One line: its balance per [unit]. All: the lines' balances added up (what Home's total shows),
     * see [sumLineSlices].
     */
    fun getBalanceTrend(unit: BalanceUnit, startDate: String?, endDate: String?) =
        accounts.forAccount {
            if (it != null) transactionsDao.getBalanceSlices(unit.format, unit.shift, unit.snap, startDate, endDate, it)
            else transactionsDao.getLineBalanceSlices(unit.format, unit.shift, unit.snap, startDate, endDate)
                .map(::sumLineSlices)
        }.flowOn(Dispatchers.Default)

    /**
     * The balance just before [startDate]: the selected line's, or the lines' added up as
     * [getBalanceTrend] adds them. Null when nothing is recorded before it, or with no start.
     */
    fun getOpeningBalance(startDate: String?): Flow<Double?> =
        if (startDate == null) flowOf(null)
        else accounts.forAccount {
            if (it != null) transactionsDao.getBalanceBefore(startDate, it)
            else transactionsDao.getLineBalancesBefore(startDate)
                .map { rows -> rows.takeIf { r -> r.isNotEmpty() }?.sumOf { r -> r.balance.toDouble() } }
        }

    fun getWalkTotals(startDate: String?, endDate: String?) =
        accounts.forAccount { transactionsDao.getWalkTotals(startDate, endDate, it) }

    fun getPaymentsOut(startDate: String?, endDate: String?) =
        accounts.forAccount { transactionsDao.getPaymentsOut(startDate, endDate, it) }

    fun getTypeFees(f: StatsFilter) = accounts.forAccount {
        transactionsDao.getTypeFees(f.start, f.end, f.subjects, f.categories, f.types, it)
    }

    fun getLargestPayments(startDate: String?, endDate: String?) =
        accounts.forAccount { transactionsDao.getLargestPayments(startDate, endDate, it) }

    fun getWeekdayCounts(f: StatsFilter, natureFilter: Boolean? = null) = accounts.forAccount {
        transactionsDao.getWeekdayCounts(
            f.start, f.end, f.subjects, f.categories, f.types, natureFilter, it
        )
    }

    fun getDailyTotals(startDate: String?, endDate: String?, natureFilter: Boolean?) =
        accounts.forAccount { transactionsDao.getDailyTotals(startDate, endDate, natureFilter, it) }

    fun getTopSubjectsByAmount(f: StatsFilter, natureFilter: Boolean?, limit: Int) = accounts.forAccount {
        subjectDao.getTopSubjectsByAmount(
            f.start, f.end, f.subjects, f.categories, f.types, natureFilter, limit, it
        )
    }

    fun getTopSubjectsByCount(f: StatsFilter, natureFilter: Boolean?, limit: Int) = accounts.forAccount {
        subjectDao.getTopSubjectsByCount(
            f.start, f.end, f.subjects, f.categories, f.types, natureFilter, limit, it
        )
    }

    fun getIncomeBySource(f: StatsFilter, limit: Int) = accounts.forAccount {
        subjectDao.getIncomeBySource(f.start, f.end, f.subjects, f.categories, f.types, limit, it)
    }

    suspend fun getRecurringPayments() =
        recurringDetector.detect(account = accounts.resolvedSelection.first())

    suspend fun getEarliestTransactionDate(): LocalDateTime? =
        transactionsDao.getEarliestTransactionTime(accounts.resolvedSelection.first())?.let {
            runCatching { LocalDateTime.parse(it, DateTimeFormatter.ISO_LOCAL_DATE_TIME) }.getOrNull()
        }

    /** Every category with this calendar month's money out, for the selected account; most spent first. */
    fun getCategoryMonth(): Flow<List<CategoryMonth>> = accounts.forAccount { account ->
        val today = LocalDate.now()
        val fmt = DateTimeFormatter.ISO_LOCAL_DATE_TIME
        val start = today.withDayOfMonth(1).atStartOfDay().format(fmt)
        val end = today.withDayOfMonth(today.lengthOfMonth()).atTime(LocalTime.MAX).withNano(0).format(fmt)
        categoryDao.getCategoryMonth(start, end, account)
    }

    /** Budgeted categories with this calendar month's spending, for the selected account, by name. */
    fun getBudgets(): Flow<List<CategoryBudget>> = getCategoryMonth().map { rows ->
        rows.mapNotNull { r -> r.budget?.let { CategoryBudget(r.id, r.name, it, r.spent) } }.sortedBy { it.name }
    }

}
