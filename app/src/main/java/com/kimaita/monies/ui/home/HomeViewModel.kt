package com.kimaita.monies.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kimaita.monies.data.AccountsRepository
import com.kimaita.monies.data.AnalyticsRepository
import com.kimaita.monies.data.SettingsRepository
import com.kimaita.monies.data.TransactionsRepository
import com.kimaita.monies.data.dao.dtos.AccountBalance
import com.kimaita.monies.data.dao.dtos.IncExp
import com.kimaita.monies.data.dao.dtos.WalkTotals
import com.kimaita.monies.services.fulizaNet
import com.kimaita.monies.services.mshwariNet
import com.kimaita.monies.models.OtherBalances
import com.kimaita.monies.models.Provider
import com.kimaita.monies.models.StatsFilter
import com.kimaita.monies.models.TimeFilter
import com.kimaita.monies.models.Transaction
import com.kimaita.monies.models.getDatesForFilter
import com.kimaita.monies.services.SmsSyncer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import java.time.LocalDate
import javax.inject.Inject

/**
 * What Home shows. A field the screen cannot fill because its stream failed with no earlier value
 * is null (the card shows a dash); "still loading" is the whole state being null.
 */
data class HomeUiState(
    /** The selected account's balance, or the sum across accounts when none is selected. */
    val mpesaBalance: Double? = null,
    val accountBalances: List<AccountBalance> = emptyList(),
    val selectedAccount: Int? = null,
    val hideBalances: Boolean = false,
    val incomeVsExpense: IncExp? = null,
    /** Net from M-Shwari and from Fuliza in the In & Out period, signed as their effect on the balance. */
    val mshwariMoved: Double = 0.0,
    val fulizaMoved: Double = 0.0,
    val recentTransactions: List<Transaction>? = null,
    val availableFuliza: Double? = null,
    val outstandingFuliza: Double? = null,
    val lockSavings: Double? = null,
    val mshwariBalance: Double? = null,
    val mshwariLoan: Double? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val accountsRepository: AccountsRepository,
    private val analyticsRepository: AnalyticsRepository,
    private val settingsRepository: SettingsRepository,
    private val transactionsRepository: TransactionsRepository,
    private val smsSyncer: SmsSyncer,
) : ViewModel() {


    private val _timeFilter = MutableStateFlow<TimeFilter>(TimeFilter.DAY)
    val filters: StateFlow<TimeFilter> = _timeFilter.asStateFlow()

    /**
     * The sync on every open usually finds nothing new in ~200 ms; showing the bar only once a sync
     * has run for 500 ms keeps that check from flashing it. Hiding is immediate.
     */
    @OptIn(FlowPreview::class)
    val isSyncing: StateFlow<Boolean> =
        smsSyncer.isSyncing
            .debounce { if (it) 500L else 0L }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _errorEvents = MutableSharedFlow<String>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val errorEvents: SharedFlow<String> = _errorEvents.asSharedFlow()

    /** The one-time tip over recent transactions, until it is dismissed. */
    val showTransactionsTip: StateFlow<Boolean> =
        settingsRepository.tipShown(SettingsRepository.TIP_TRANSACTIONS_KEY)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun dismissTransactionsTip() {
        viewModelScope.launch { settingsRepository.dismissTip(SettingsRepository.TIP_TRANSACTIONS_KEY) }
    }

    fun toggleHideBalances() {
        val hidden = uiState.value?.hideBalances ?: return
        viewModelScope.launch { settingsRepository.setHideBalances(!hidden) }
    }

    fun setTimeFilter(filter: TimeFilter) {
        _timeFilter.value = filter
    }

    /** The calendar day the Day, Week and Month ranges end on; the screen refreshes it on each start. */
    private val today = MutableStateFlow(LocalDate.now())

    /** Called when the screen starts: a process kept alive past midnight moves to the new day. */
    fun refreshToday() {
        today.value = LocalDate.now()
    }

    private val dateRange: Flow<Pair<String?, String?>> =
        combine(_timeFilter, today) { filter, day -> getDatesForFilter(filter, day) }.distinctUntilChanged()

    /** Money in and out for the In & Out period, and what moved to and from M-Shwari and Fuliza. */
    private val inOut: Flow<Pair<IncExp?, WalkTotals?>> = dateRange.flatMapLatest { (start, end) ->
        combine(
            analyticsRepository.getIncomeVsExpense(StatsFilter(start, end)).guarded(),
            analyticsRepository.getWalkTotals(start, end).guarded(),
        ) { incExp, walk -> incExp to walk }
    }


    /** Null until the first emission. */
    val uiState: StateFlow<HomeUiState?> = combine(
        combine(
            accountsRepository.getAccountBalances().guarded(),
            accountsRepository.selectedAccount,
            settingsRepository.hideBalances,
        ) { lines, selected, hide ->
            Triple(lines?.filter { it.balance != null }, selected, lines.orEmpty()) to hide
        },
        today.flatMapLatest { transactionsRepository.getRecentTransactions(7, it).guarded() },
        accountsRepository.getOtherBalances().guarded(),
        inOut,
    ) { (balancesAndSelected, hide), recent, otherOrNull, (incExp, walk) ->
        val (balancesOrNull, selected, lines) = balancesAndSelected
        val balances = balancesOrNull.orEmpty()
        val other = otherOrNull ?: OtherBalances()
        val shown = if (selected == null) balances else balances.filter { it.accountId == selected }
        val mpesaView = selected == null || lines.any { it.accountId == selected && it.provider == Provider.MPESA.name }
        HomeUiState(
            mpesaBalance = balancesOrNull?.let { shown.sumOf { b -> b.balance ?: 0.0 } },
            accountBalances = balances,
            selectedAccount = selected,
            hideBalances = hide,
            incomeVsExpense = incExp,
            mshwariMoved = walk?.mshwariNet ?: 0.0,
            fulizaMoved = walk?.fulizaNet ?: 0.0,
            recentTransactions = recent,
            availableFuliza = other.availableFuliza.takeIf { mpesaView },
            outstandingFuliza = other.outstandingFuliza.takeIf { mpesaView },
            mshwariBalance = other.mshwariBalance.takeIf { mpesaView },
            mshwariLoan = other.mshwariLoan.takeIf { mpesaView && it != null && it > 0.0 },
            lockSavings = other.lockSavings.takeIf { mpesaView },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null,
    )


    /**
     * Retries a failing stream twice, then gives up with a snackbar. After giving up the stream's last
     * good value stays (re-emitted, so a restart of the screen's collection keeps it); with none it emits
     * null, which the card shows as a dash. "Still loading" is a stream that has not emitted at all.
     */
    private fun <T : Any> Flow<T>.guarded(): Flow<T?> {
        var last: T? = null
        return flow {
            emitAll(
                this@guarded
                    .onEach { last = it }
                    .retryWhen { cause, attempt -> cause !is CancellationException && attempt < 2 }
                    .map<T, T?> { it }
                    .catch { e ->
                        if (e is CancellationException) throw e
                        Timber.e(e, "Home data stream failed")
                        _errorEvents.tryEmit("Couldn't refresh dashboard data.")
                        emit(last)
                    }
            )
        }
    }
}
