package com.kimaita.monies.ui.transactions

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.kimaita.monies.services.NO_RAIL
import com.kimaita.monies.services.RailIndex
import com.kimaita.monies.services.byAmount
import com.kimaita.monies.data.AccountsRepository
import com.kimaita.monies.data.SettingsRepository
import com.kimaita.monies.data.TransactionsRepository
import com.kimaita.monies.data.dao.dtos.SubjectCount
import com.kimaita.monies.data.dao.dtos.TraceTotals
import com.kimaita.monies.data.database.models.Category
import com.kimaita.monies.data.database.models.TransactionType
import com.kimaita.monies.models.SortOrder
import com.kimaita.monies.models.TraceStart
import com.kimaita.monies.models.Transaction
import com.kimaita.monies.models.TransactionFilters
import com.kimaita.monies.models.listDates
import com.kimaita.monies.models.traceStartOf
import com.kimaita.monies.services.FilterEntries
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Navigation arguments that open the list already tracing; see [traceRoute]. */
internal const val TRACE_SINCE_ARG = "since"
internal const val TRACE_AFTER_ARG = "after"

/** Whether the screen was opened to trace; kept so a restored screen still knows. */
private const val OPENED_TRACING = "openedTracing"

/**
 * The trace's summary bar and start: [totals] of the listed rows, and the balance of the trace's
 * line at the start and now, so they match the balance on each row.
 */
data class TraceSummary(
    val start: TraceStart,
    val totals: TraceTotals,
    val balanceThen: Double?,
    val balanceNow: Double?,
    /** The transaction the trace starts after; null for a trace from a date and time. */
    val anchor: Transaction?,
    val lineName: String?,
)

@HiltViewModel
class TransactionsViewModel @Inject constructor(
    private val accountsRepository: AccountsRepository,
    private val settingsRepository: SettingsRepository,
    private val transactionsRepository: TransactionsRepository,
    private val args: SavedStateHandle,
) : ViewModel() {

    private val _filters = MutableStateFlow(
        TransactionFilters(since = traceStartOf(args[TRACE_SINCE_ARG], args[TRACE_AFTER_ARG]))
    )
    val filters = _filters.asStateFlow()

    /** Back leaves a screen opened to trace; a trace started on the list goes back to the list. */
    val openedTracing: Boolean = args.get<Boolean>(OPENED_TRACING)
        ?: (_filters.value.since != null).also { args[OPENED_TRACING] = it }

    val transactionTypes: StateFlow<List<TransactionType>> = transactionsRepository.getTransactionTypes().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val categories: StateFlow<List<Category>> = transactionsRepository.getCategories().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    /** The types and categories the filter lists offer, counted on the selected line. */
    val filterEntries: StateFlow<FilterEntries> = transactionsRepository.getFilterEntries().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = FilterEntries()
    )

    val hideBalances: StateFlow<Boolean> = settingsRepository.hideBalances.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false
    )

    @OptIn(FlowPreview::class)
    private val searchQuery = _filters.map { it.searchQuery }.distinctUntilChanged()
        .debounce { if (it.isEmpty()) 0L else 300L }

    /** Subjects whose name matches the search, shown as rows above the results. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val subjectMatches: StateFlow<List<SubjectCount>> =
        searchQuery.flatMapLatest { transactionsRepository.getMatchingSubjects(it) }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    /** The filters with the search debounced: what the list and the trace card both query. */
    private val listFilters: Flow<TransactionFilters> = combine(
        searchQuery,
        _filters.map { it.copy(searchQuery = "") }.distinctUntilChanged()
    ) { query, filtersWithoutQuery ->
        filtersWithoutQuery.copy(searchQuery = query)
    }

    /** [listFilters] as queried: a trace follows one line, oldest first. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val queryFilters: Flow<TransactionFilters> = listFilters.flatMapLatest { f ->
        val start = f.since ?: return@flatMapLatest flowOf(f)
        transactionsRepository.getTraceLine(f, start).map { line ->
            f.copy(accountFilter = line, sortOrder = SortOrder.DATE_ASC)
        }
    }.distinctUntilChanged().shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    @OptIn(ExperimentalCoroutinesApi::class)
    val filteredTransactions: Flow<PagingData<Transaction>> = queryFilters.flatMapLatest { filters ->
        val (startDate, endDate) = filters.listDates()
        transactionsRepository.getTransactions(
            startDate = startDate,
            endDate = endDate,
            transactionFilters = filters,
        )
    }.cachedIn(viewModelScope)

    /**
     * The list's scrollbar: its rows by month, or by amount band when sorted by amount, built with the
     * sort its groups were counted for; none in a trace.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val rail: StateFlow<RailIndex> = queryFilters.flatMapLatest { f ->
        if (f.since != null) return@flatMapLatest flowOf(NO_RAIL)
        val (startDate, endDate) = f.listDates()
        transactionsRepository.getListGroups(f, startDate, endDate).map { RailIndex(it, byAmount(f.sortOrder)) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NO_RAIL)

    /** Null when not tracing, and while a new trace loads. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val trace: StateFlow<TraceSummary?> =
        queryFilters.flatMapLatest { f ->
            val start = f.since ?: return@flatMapLatest flowOf(null)
            val (startDate, endDate) = f.listDates()
            val line = f.accountFilter
            combine(
                transactionsRepository.getTraceTotals(f, startDate, endDate),
                line?.let { transactionsRepository.getTraceBalances(start, it) } ?: flowOf(null to null),
                start.afterId?.let { transactionsRepository.getTransaction(it) } ?: flowOf(null),
                line?.let { accountsRepository.getLineName(it) } ?: flowOf(null),
            ) { totals, (then, now), anchor, name ->
                TraceSummary(start, totals, then, now, anchor, name)
            }.onStart<TraceSummary?> { emit(null) }
        }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = null
            )


    fun updateFilters(updatedFilters: TransactionFilters) {
        setFilters(updatedFilters)
    }

    fun setSearchQuery(query: String) {
        _filters.value = _filters.value.copy(searchQuery = query)
    }

    fun setSortOrder(sortOrder: SortOrder) {
        _filters.value = _filters.value.copy(sortOrder = sortOrder)
    }

    /** Starts a trace at [start] in place, or stops tracing with null. */
    fun setTrace(start: TraceStart?) = setFilters(_filters.value.copy(since = start))

    /**
     * Keeps the navigation arguments in step with the trace, so a screen restored after the process
     * was killed does not bring back a trace that was cleared or replaced.
     */
    private fun setFilters(f: TransactionFilters) {
        _filters.value = f
        args[TRACE_SINCE_ARG] = f.since?.start
        args[TRACE_AFTER_ARG] = f.since?.afterId ?: -1L
    }

    /** Hands the current filters and search to the Export screen. */
    fun exportResults() = transactionsRepository.handOffToExport(_filters.value)
}
