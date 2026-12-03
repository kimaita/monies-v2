package com.kimaita.monies.data

import com.kimaita.monies.data.dao.AccountDao
import com.kimaita.monies.data.dao.SettingsDao
import com.kimaita.monies.data.dao.TransactionTypeDao
import com.kimaita.monies.data.dao.TransactionsDao
import com.kimaita.monies.data.dao.dtos.AccountBalance
import com.kimaita.monies.data.dao.dtos.LineBalance
import com.kimaita.monies.data.dao.dtos.accountLines
import com.kimaita.monies.data.dao.dtos.lineNames
import com.kimaita.monies.data.dao.dtos.lineTags
import com.kimaita.monies.data.dao.dtos.providerName
import com.kimaita.monies.data.database.models.Setting
import com.kimaita.monies.data.database.models.UserAccount
import com.kimaita.monies.data.database.toDomainModel
import com.kimaita.monies.di.ApplicationScope
import com.kimaita.monies.models.BalanceField
import com.kimaita.monies.models.OtherBalances
import com.kimaita.monies.models.Transaction
import com.kimaita.monies.services.computeFuliza
import com.kimaita.monies.services.computeMshwariLoan
import com.kimaita.monies.services.extractBalances
import com.kimaita.monies.services.fulizaEvent
import com.kimaita.monies.services.mshwariLoanEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Singleton: the selected account is state held here, so every screen's view model must share one
 * instance or a choice made on Home would never reach Analytics.
 */
@Singleton
class AccountsRepository @Inject constructor(
    private val transactionsDao: TransactionsDao,
    private val transactionTypeDao: TransactionTypeDao,
    private val accountDao: AccountDao,
    private val settingsDao: SettingsDao,
    @ApplicationScope private val scope: CoroutineScope,
) {

    /** The stored choice. No value until it is read from settings, so nothing resolves before that. */
    private val storedAccount = MutableSharedFlow<Int?>(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /**
     * Balance of every active line, queried once for the selection and [getAccountBalances].
     * The replay cache is dropped when nobody listens so a late subscriber never
     * sees an old balance first.
     */
    private val lines = transactionsDao.getAccountBalances()
        .shareIn(scope, SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), replay = 1)

    /**
     * The stored choice resolved against the current lines, so it follows merges and dormancy. It has
     * no initial value: every query waits for it, so none runs for "All" first when a line is stored.
     */
    internal val resolvedSelection: SharedFlow<Int?> = combine(
        storedAccount, accountDao.getAll(), lines
    ) { stored, accounts, active ->
        effectiveSelection(stored, accounts, active.map { it.accountId }.toSet())
    }.distinctUntilChanged()
        .shareIn(scope, SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), replay = 1)

    /**
     * The account every list, total and balance is limited to; null means all accounts. For the UI:
     * [resolvedSelection] as state, null until it resolves, which also means All.
     */
    val selectedAccount: StateFlow<Int?> =
        resolvedSelection.stateIn(scope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        scope.launch {
            storedAccount.emit(settingsDao.getSetting(SELECTED_ACCOUNT_KEY)?.toIntOrNull())
        }
    }

    suspend fun setSelectedAccount(accountId: Int?) {
        storedAccount.emit(accountId)
        if (accountId == null) settingsDao.deleteSetting(SELECTED_ACCOUNT_KEY)
        else settingsDao.saveSetting(Setting(SELECTED_ACCOUNT_KEY, accountId.toString()))
    }

    /** Re-runs [query] with the selected account each time the selection changes. */
    @OptIn(ExperimentalCoroutinesApi::class)
    internal fun <T> forAccount(query: (Int?) -> Flow<T>): Flow<T> =
        resolvedSelection.flatMapLatest(query)

    /** [line]'s name as Home shows it. */
    fun getLineName(line: Int): Flow<String?> = allLineNames().map { it[line] }

    /** Names of every line, dormant included, so a line's name never depends on which lines are active. */
    private fun allLineNames(): Flow<Map<Int, String>> = accountDao.getLineSummaries().map { lines ->
        lineNames(lines.map { LineBalance(it.accountId, it.provider, it.label, null) })
    }

    /** [lineTags] of every line, dormant included, so a tag never depends on which lines are active. */
    fun getLineTags(): Flow<Map<Int, String>> = accountDao.getLineSummaries().map { lines ->
        lineTags(lines.map { LineBalance(it.accountId, it.provider, it.label, null) })
    }

    /**
     * Latest known balance of every account, unaffected by [selectedAccount].
     *
     * The balances and the names are two queries that re-run on their own, so a line that a sync
     * has just created can arrive before its name does. It takes the provider's name until the next
     * names emission corrects it.
     */
    fun getAccountBalances(): Flow<List<AccountBalance>> =
        combine(lines, allLineNames()) { active, names ->
            active.map {
                AccountBalance(it.accountId, names[it.accountId] ?: providerName(it.provider), it.balance, it.provider)
            }
        }.flowOn(Dispatchers.Default)

    /** [otherBalances] of the selected line, following the selection. */
    fun getOtherBalances(): Flow<OtherBalances> = forAccount(::otherBalances)

    /** M-Shwari, Lock Savings and Fuliza of [account]'s line, or of every line when it is null. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun otherBalances(account: Int?): Flow<OtherBalances> =
        transactionTypeDao.getAll().flatMapLatest { types ->

            val regexByType: Map<Int, Regex> = types.mapNotNull { t ->
                t.pattern?.let { p -> t.id to balanceRegex(p) }
            }.toMap()

            val balanceTypeIds = types.filter { t ->
                val p = t.pattern ?: return@filter false
                BalanceField.entries.any { field -> p.contains("(?<${field.group}>") }
            }.map { it.id }

            val fulizaRegex = types.filter { it.name.startsWith("fuliza.") }
                .mapNotNull { t -> regexByType[t.id]?.let { t.name to it } }.toMap()

            val loanRegex = types.firstOrNull { it.name == "mshwari.loan_repayment" }
                ?.let { regexByType[it.id] }

            val savings = if (balanceTypeIds.isEmpty()) flowOf(emptyList())
            else transactionsDao.getLatestPerType(balanceTypeIds, account)

            combine(
                savings,
                transactionsDao.getFulizaRows(account),
                transactionsDao.getMshwariLoanRows(account),
            ) { rows, fulizaRows, loanRows ->
                val fuliza = computeFuliza(fulizaRows.mapNotNull { fulizaEvent(it, fulizaRegex) })
                val loan = computeMshwariLoan(loanRows.asReversed().mapNotNull { mshwariLoanEvent(it, loanRegex) })
                extractBalances(rows, regexByType).copy(
                    availableFuliza = fuliza.available,
                    outstandingFuliza = fuliza.outstanding,
                    mshwariLoan = loan,
                )
            }
        }.flowOn(Dispatchers.Default)

    /** Compiled once per pattern for the life of the process, not each time the types table emits. */
    private val balanceRegexes = ConcurrentHashMap<String, Regex>()

    private fun balanceRegex(pattern: String) =
        balanceRegexes.getOrPut(pattern) { pattern.toRegex(BALANCE_REGEX_OPTIONS) }

    /** Every line, dormant ones included. */
    fun getAccountLines() = accountDao.getLineSummaries().map { accountLines(it) }.flowOn(Dispatchers.Default)

    /** The newest [limit] transactions of a line, including accounts merged into it. */
    fun getLineSamples(accountId: Int, limit: Int): Flow<List<Transaction>> =
        transactionsDao.getLatestTransactions(limit, accountId)
            .map { list -> list.map { it.toDomainModel() } }
            .flowOn(Dispatchers.Default)

    suspend fun renameAccount(accountId: Int, label: String?) =
        accountDao.setLabel(accountId, label?.trim()?.takeIf { it.isNotEmpty() })

    suspend fun mergeAccounts(sourceId: Int, targetId: Int) =
        accountDao.mergeLines(sourceId, targetId)

    companion object {
        const val SELECTED_ACCOUNT_KEY = "selected_account"
        private val BALANCE_REGEX_OPTIONS =
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    }

}

/**
 * Resolves a stored account id to a line id: a merged row selects its root; an unknown or dormant
 * (not in [activeLines]) account selects nothing, i.e. All.
 */
internal fun effectiveSelection(
    stored: Int?, accounts: List<UserAccount>, activeLines: Set<Int>
): Int? {
    val row = accounts.firstOrNull { it.id == stored } ?: return null
    return (row.mergedInto ?: row.id).takeIf { it in activeLines }
}
