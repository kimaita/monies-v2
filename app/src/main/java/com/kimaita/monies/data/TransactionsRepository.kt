package com.kimaita.monies.data

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource.LoadResult.Page.Companion.COUNT_UNDEFINED
import androidx.paging.map
import com.kimaita.monies.data.dao.CategoryDao
import com.kimaita.monies.data.dao.SubjectDao
import com.kimaita.monies.data.dao.TransactionTypeDao
import com.kimaita.monies.data.dao.TransactionsDao
import com.kimaita.monies.data.dao.UnparsedMessageDao
import com.kimaita.monies.data.dao.dtos.ActivityCell
import com.kimaita.monies.data.dao.dtos.KeyCount
import com.kimaita.monies.data.dao.dtos.SubjectCount
import com.kimaita.monies.data.dao.dtos.SubjectDay
import com.kimaita.monies.data.dao.dtos.SubjectStats
import com.kimaita.monies.data.dao.dtos.TraceTotals
import com.kimaita.monies.data.database.models.Category
import com.kimaita.monies.data.database.models.Subject
import com.kimaita.monies.data.database.models.TransactionType
import com.kimaita.monies.data.database.models.TransactionWithDetails
import com.kimaita.monies.data.database.models.UnparsedMessage
import com.kimaita.monies.data.database.toDomainModel
import com.kimaita.monies.models.SortOrder
import com.kimaita.monies.models.TraceStart
import com.kimaita.monies.models.Transaction
import com.kimaita.monies.models.TransactionFilters
import com.kimaita.monies.models.export.ExportFilters
import com.kimaita.monies.models.export.FilterOptions
import com.kimaita.monies.models.export.NamedRef
import com.kimaita.monies.services.FilterEntries
import com.kimaita.monies.services.ListEntry
import com.kimaita.monies.services.SmsSyncer
import com.kimaita.monies.services.categoryEntries
import com.kimaita.monies.services.typeEntries
import com.kimaita.monies.services.typeGroups
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Transaction lists, traces, subjects, categories, types, exports and unparsed messages. */
@Singleton
class TransactionsRepository @Inject constructor(
    private val transactionsDao: TransactionsDao,
    private val categoryDao: CategoryDao,
    private val transactionTypeDao: TransactionTypeDao,
    private val subjectDao: SubjectDao,
    private val unparsedDao: UnparsedMessageDao,
    private val accounts: AccountsRepository,
) {

    /** The transactions of [today], or the newest [least] when it has fewer. */
    fun getRecentTransactions(least: Int, today: java.time.LocalDate): Flow<List<Transaction>> =
        accounts.forAccount { transactionsDao.getRecentTransactions(least, today.toString(), it) }
            .map { list -> list.map { it.toDomainModel() } }
            .flowOn(Dispatchers.Default)

    /**
     * With a trace in the filters, [startDate] is its start, as [com.kimaita.monies.models.listDates] gives.
     * Outside a trace the list counts every row up front, with gaps for rows not yet read, so its
     * scrollbar can jump anywhere; the trace's timeline reads its rows in order and keeps no gaps.
     */
    fun getTransactions(
        transactionFilters: TransactionFilters?,
        startDate: String?,
        endDate: String?,
    ): Flow<PagingData<Transaction>> {
        val search = searchTermsOf(transactionFilters?.searchQuery)
        val query = when (transactionFilters?.sortOrder) {
            SortOrder.DATE_ASC -> transactionsDao::getTransactionsOldest
            SortOrder.AMOUNT_DESC -> transactionsDao::getTransactionsLargest
            SortOrder.AMOUNT_ASC -> transactionsDao::getTransactionsSmallest
            SortOrder.DATE_DESC, null -> transactionsDao::getTransactionsNewest
        }
        val jumps = transactionFilters?.since == null
        return accounts.forAccount { selected ->
            Pager(
                config = PagingConfig(
                    pageSize = 50, prefetchDistance = 10, enablePlaceholders = jumps, maxSize = 300,
                    jumpThreshold = if (jumps) 150 else COUNT_UNDEFINED,
                ), pagingSourceFactory = {
                    query(
                        startDate,
                        endDate,
                        transactionFilters?.since?.afterId,
                        transactionFilters?.subjectFilter,
                        transactionFilters?.categoryFilters?.takeIf { it.isNotEmpty() },
                        transactionFilters?.typeFilters?.takeIf { it.isNotEmpty() },
                        transactionFilters?.accountFilter ?: selected,
                        transactionFilters?.natureFilter,
                        search.fts,
                        search.amount,
                        search.subjectLike
                    )
                }).flow
        }.map { list -> list.map { it.toDomainModel() } }.flowOn(Dispatchers.Default)
    }

    /**
     * The groups of the rows [getTransactions] lists for the same arguments, in list order: months,
     * or amount bands when sorted by amount.
     */
    fun getListGroups(f: TransactionFilters, startDate: String?, endDate: String?): Flow<List<KeyCount>> {
        val search = searchTermsOf(f.searchQuery)
        val byAmount = f.sortOrder == SortOrder.AMOUNT_DESC || f.sortOrder == SortOrder.AMOUNT_ASC
        return accounts.forAccount { selected ->
            transactionsDao.getListGroups(
                byAmount,
                startDate,
                endDate,
                f.since?.afterId,
                f.subjectFilter,
                f.categoryFilters.takeIf { it.isNotEmpty() },
                f.typeFilters.takeIf { it.isNotEmpty() },
                f.accountFilter ?: selected,
                f.natureFilter,
                search.fts,
                search.amount,
                search.subjectLike
            )
        }.map { groups ->
            when (f.sortOrder) {
                SortOrder.DATE_ASC -> groups.sortedBy { it.key }
                SortOrder.AMOUNT_DESC -> groups.sortedByDescending { it.key.toInt() }
                SortOrder.AMOUNT_ASC -> groups.sortedBy { it.key.toInt() }
                SortOrder.DATE_DESC -> groups.sortedByDescending { it.key }
            }
        }
    }

    /** The totals of the rows [getTransactions] lists for the same arguments. */
    fun getTraceTotals(f: TransactionFilters, startDate: String?, endDate: String?): Flow<TraceTotals> {
        val search = searchTermsOf(f.searchQuery)
        return accounts.forAccount { selected ->
            transactionsDao.getTraceTotals(
                startDate,
                endDate,
                f.since?.afterId,
                f.subjectFilter,
                f.categoryFilters.takeIf { it.isNotEmpty() },
                f.typeFilters.takeIf { it.isNotEmpty() },
                f.accountFilter ?: selected,
                f.natureFilter,
                search.fts,
                search.amount,
                search.subjectLike
            )
        }
    }

    /**
     * The one line a trace follows, so its rows' balances run in one series: [f]'s account filter,
     * else the selected line, else the line of the transaction [start] is after, or of the first
     * transaction after its time. Null when none of those exists.
     */
    fun getTraceLine(f: TransactionFilters, start: TraceStart): Flow<Int?> = accounts.forAccount { selected ->
        (f.accountFilter ?: selected)?.let { flowOf(it) }
            ?: transactionsDao.getTraceLine(start.start, start.afterId)
    }

    /** [line]'s balance at [start] and now; either is null when no balance is recorded by then. */
    fun getTraceBalances(start: TraceStart, line: Int): Flow<Pair<Double?, Double?>> = combine(
        transactionsDao.getBalanceAt(start.start, start.afterId, line),
        transactionsDao.getBalanceAt(null, null, line),
    ) { then, now -> then to now }

    fun getTransaction(id: Long): Flow<Transaction?> =
        transactionsDao.getTransactionWithDetails(id).map { it?.toDomainModel() }

    /** Subjects whose display name matches [query], for the rows above the search results. */
    fun getMatchingSubjects(query: String): Flow<List<SubjectCount>> = accounts.forAccount { account ->
        subjectLikeOf(query)?.let { subjectDao.matchingSubjects(it, account) } ?: flowOf(emptyList())
    }

    fun getTransactionTypes(): Flow<List<TransactionType>> =
        transactionTypeDao.getAll()

    fun getCategories(searchQuery: String? = null): Flow<List<Category>> =
        categoryDao.getAll(searchQuery)

    fun getSubjects(subjectID: Long): Flow<List<Subject>> =
        subjectDao.getSubjects(subjectID)


    fun getSubjectStats(
        subjectId: Long,
        startDate: String?,
        endDate: String?
    ): Flow<SubjectStats> =
        accounts.forAccount { subjectDao.getSubjectStats(subjectId, startDate, endDate, it) }

    fun getSubjectDays(subjectId: Long): Flow<List<SubjectDay>> =
        accounts.forAccount { subjectDao.getSubjectDays(subjectId, it) }

    /** When in the day and week the subject's payments fall, for the line on how often they come. */
    fun getSubjectTimeOfDay(subjectId: Long): Flow<List<ActivityCell>> =
        accounts.forAccount { transactionsDao.getActivityByTimeOfDay(subjectId = listOf(subjectId), account = it) }

    /** The subject's category, for it and every one of its transactions. */
    suspend fun setSubjectCategory(subjectId: Long, categoryId: Int) =
        transactionsDao.setCategoryForAllOfSubject(subjectId, categoryId)


    suspend fun forEachExportBatch(
        filters: ExportFilters,
        onPage: suspend (List<TransactionWithDetails>) -> Unit,
    ) {
        val search = searchTermsOf(filters.search)
        var afterId: Long? = null
        while (true) {
            currentCoroutineContext().ensureActive()
            val batch = transactionsDao.getExportBatch(
                afterId = afterId,
                limit = EXPORT_PAGE_SIZE,
                startDate = filters.startDate,
                endDate = filters.endDate,
                subjectId = filters.subjectId?.takeIf { it.isNotEmpty() },
                categoryId = filters.categoryId?.takeIf { it.isNotEmpty() },
                transactionType = filters.transactionType?.takeIf { it.isNotEmpty() },
                account = filters.account,
                natureFilter = filters.natureFilter,
                fts = search.fts,
                amountQuery = search.amount,
                subjectLike = search.subjectLike,
            )
            if (batch.isEmpty()) break
            onPage(batch)
            afterId =
                batch.last().transaction.id
            if (batch.size < EXPORT_PAGE_SIZE) break
        }
    }

    suspend fun countForExport(filters: ExportFilters): Int {
        val search = searchTermsOf(filters.search)
        return transactionsDao.countForExport(
            startDate = filters.startDate,
            endDate = filters.endDate,
            subjectId = filters.subjectId?.takeIf { it.isNotEmpty() },
            categoryId = filters.categoryId?.takeIf { it.isNotEmpty() },
            transactionType = filters.transactionType?.takeIf { it.isNotEmpty() },
            account = filters.account,
            natureFilter = filters.natureFilter,
            fts = search.fts,
            amountQuery = search.amount,
            subjectLike = search.subjectLike,
        )
    }

    private val exportHandoff = MutableStateFlow<TransactionFilters?>(null)

    /** Hands the Transactions filters to the Export screen; the account is the one the list shows. */
    fun handOffToExport(filters: TransactionFilters) {
        exportHandoff.value = filters.copy(accountFilter = filters.accountFilter ?: accounts.resolvedSelection.replayCache.firstOrNull())
    }

    /** The filters handed over by [handOffToExport], once; null when there are none. */
    fun takeExportHandoff(): TransactionFilters? = exportHandoff.getAndUpdate { null }

    suspend fun searchSubjects(trim: String) =
        subjectDao.searchSubjects(trim).map { NamedRef(it.id, it.name) }

    suspend fun renameSubject(id: Long, name: String) {
        name.trim().takeIf { it.isNotEmpty() }?.let { subjectDao.rename(id, it) }
    }

    /** Moves [source]'s transactions to [target] and merges it into it; false if refused. */
    suspend fun mergeSubject(source: Long, target: Long) = subjectDao.merge(source, target)

    suspend fun getSubjects(ids: List<Long>): List<NamedRef<Long>> =
        if (ids.isEmpty()) emptyList() else subjectDao.getSubjects(ids)
            .map { NamedRef(it.id, it.name) }


    suspend fun topSubjects() = subjectDao.topSubjects().map {
        NamedRef(
            it.id,
            it.name
        )
    }

    fun getFilterOptions(): Flow<FilterOptions> = combine(
        categoryDao.getAll(), transactionTypeDao.getAll(),
    ) { categories, types ->
        FilterOptions(
            categories = categories.map { NamedRef(it.id, it.name) },
            types = typeGroups(types),
        )
    }.flowOn(Dispatchers.Default)

    /**
     * Every type and category with its transaction count on the selected line, for the filter
     * lists. Categories are counted by the column the category filter matches.
     */
    fun getFilterEntries(): Flow<FilterEntries> = accounts.forAccount { line ->
        combine(
            transactionTypeDao.getAll(), categoryDao.getAll(),
            transactionsDao.typeCounts(line), transactionsDao.categoryCounts(line),
        ) { types, categories, typeCounts, categoryCounts ->
            FilterEntries(typeEntries(types, typeCounts), categoryEntries(categories, categoryCounts))
        }
    }.flowOn(Dispatchers.Default)

    /** Every category with its transaction count across all lines, for the category picker. */
    fun getCategoryChoices(): Flow<List<ListEntry>> =
        combine(categoryDao.getAll(), transactionsDao.categoryCounts(null), ::categoryEntries)
            .flowOn(Dispatchers.Default)

    /** The new category's id. */
    suspend fun addCategory(name: String, monthlyBudget: Double?): Int =
        categoryDao.insert(Category(name = name.trim(), monthlyBudget = monthlyBudget)).toInt()

    /** The category called [name], ignoring case, added when there is none; null for a blank name. */
    suspend fun getOrAddCategory(name: String): Category? {
        val trimmed = name.trim().takeIf { it.isNotEmpty() } ?: return null
        return categoryDao.findByName(trimmed) ?: Category(id = addCategory(trimmed, null), name = trimmed)
    }

    suspend fun editCategory(id: Int, name: String, monthlyBudget: Double?) =
        categoryDao.edit(id, name.trim(), monthlyBudget)

    suspend fun deleteCategory(categoryId: Int) = categoryDao.deleteCategory(categoryId)

    /** Sets a transaction's category, or the subject's category and all its transactions. */
    suspend fun assignCategory(
        transactionId: Long, subjectId: Long?, categoryId: Int, allFromSubject: Boolean
    ) {
        if (allFromSubject && subjectId != null) transactionsDao.setCategoryForAllOfSubject(subjectId, categoryId)
        else transactionsDao.setCategory(transactionId, categoryId)
    }

    fun getUnparsedMessages(): Flow<List<UnparsedMessage>> = unparsedDao.getAll()
    fun getUnparsedCount(): Flow<Int> = unparsedDao.count()

    /** Deletes all transactions and unparsed messages and rewinds the SMS cursor. */
    suspend fun clearForReimport() = transactionsDao.clearForReimport(SmsSyncer.LAST_SMS_SYNC_ID_KEY)

    companion object {
        const val EXPORT_PAGE_SIZE = 500
    }

}
