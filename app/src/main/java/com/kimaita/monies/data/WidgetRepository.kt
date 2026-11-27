package com.kimaita.monies.data

import com.kimaita.monies.data.dao.AccountDao
import com.kimaita.monies.data.dao.SettingsDao
import com.kimaita.monies.data.dao.TransactionsDao
import com.kimaita.monies.data.dao.dtos.AccountLine
import com.kimaita.monies.data.database.AppDatabase
import com.kimaita.monies.data.database.models.Setting
import com.kimaita.monies.data.database.models.UserAccount
import com.kimaita.monies.data.database.toDomainModel
import com.kimaita.monies.models.Provider
import com.kimaita.monies.models.TimeFilter
import com.kimaita.monies.models.Transaction
import com.kimaita.monies.models.getDatesForFilter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

/** One line as a Balance widget shows it. */
data class LineWidgetData(
    val name: String,
    /** Null before any message gave the line a balance. */
    val balance: Double?,
    /** The day of [balance] when the line is dormant, so a stale figure is dated; null for an active line. */
    val asOf: LocalDate?,
    /** Money out today, as Home's In & Out counts it, for this line only. */
    val todayOut: Double,
    /** The line's newest transactions, newest first, as Home lists them. */
    val recent: List<Transaction>,
)

/** One active line as the Balances widget shows it; [mshwari] and [fulizaLeft] are null where the line has none. */
data class LineTotals(
    val name: String,
    val balance: Double,
    val mshwari: Double?,
    val fulizaLeft: Double?,
)

/** A widget's stored line: its id, and its provider for when a merge in Settings deletes that id. */
data class StoredLine(val accountId: Int, val provider: String)

/** What the home-screen widgets read and the one setting each Balance widget keeps: its line. */
@Singleton
class WidgetRepository @Inject constructor(
    private val db: AppDatabase,
    private val transactionsDao: TransactionsDao,
    private val accountDao: AccountDao,
    private val settingsDao: SettingsDao,
    private val accountsRepository: AccountsRepository,
    private val settingsRepository: SettingsRepository,
) {

    /** Emits after each write to a table the widgets read from. */
    fun changes(): Flow<Set<String>> =
        db.invalidationTracker.createFlow(*WATCHED_TABLES, emitInitialState = false)

    suspend fun hideBalances(): Boolean = settingsRepository.hideBalances.first()

    suspend fun toggleHideBalances() = settingsRepository.setHideBalances(!hideBalances())

    /** The lines a Balance widget can follow: the active ones, or every line when all are dormant. */
    suspend fun pickableLines(): List<AccountLine> {
        val all = accountsRepository.getAccountLines().first()
        return all.filterNot { it.dormant }.ifEmpty { all }
    }

    /** The line widget [widgetId] shows now, after merges; null when there are no lines yet. */
    suspend fun widgetLine(widgetId: Int): AccountLine? = resolveWidgetLine(
        storedLine(widgetId), accountDao.getAll().first(), accountsRepository.getAccountLines().first(),
    )

    suspend fun setWidgetLine(widgetId: Int, line: AccountLine) =
        settingsDao.saveSetting(Setting(lineKey(widgetId), "${line.provider}:${line.accountId}"))

    suspend fun forgetWidgets(widgetIds: IntArray) = widgetIds.forEach { settingsDao.deleteSetting(lineKey(it)) }

    private suspend fun storedLine(widgetId: Int): StoredLine? =
        settingsDao.getSetting(lineKey(widgetId))?.let(::parseStoredLine)

    /** What widget [widgetId] shows, with up to [rows] recent transactions; null when there are no lines yet. */
    suspend fun lineData(widgetId: Int, today: LocalDate, rows: Int): LineWidgetData? {
        val line = widgetLine(widgetId) ?: return null
        val balance = transactionsDao.getLineBalance(line.accountId)
        val (start, end) = getDatesForFilter(TimeFilter.DAY, today)
        val out = transactionsDao.getIncomeVsExpense(start, end, account = line.accountId).first().expense
        val recent = transactionsDao.getRecentTransactions(rows, today.toString(), line.accountId).first()
            .take(rows).map { it.toDomainModel() }
        return LineWidgetData(
            name = line.name,
            balance = balance?.balance,
            asOf = balance?.takeIf { line.dormant }?.let { LocalDateTime.parse(it.transactionTime).toLocalDate() },
            todayOut = out,
            recent = recent,
        )
    }

    /** Every active line with a balance, in Home's order, with M-Shwari and Fuliza for M-PESA lines. */
    suspend fun allLines(): List<LineTotals> =
        accountsRepository.getAccountBalances().first().mapNotNull { line ->
            val balance = line.balance ?: return@mapNotNull null
            val other = if (line.provider == Provider.MPESA.name) accountsRepository.otherBalances(line.accountId).first() else null
            LineTotals(line.name, balance, other?.mshwariBalance, other?.availableFuliza)
        }

    private companion object {
        /** Subjects too: a rename or merge changes the names on recent rows. */
        val WATCHED_TABLES = arrayOf("transactions", "accounts", "settings", "subjects")

        fun lineKey(widgetId: Int) = "widget_line_$widgetId"
    }
}

/** "MPESA:12" → its [StoredLine]; null for anything else. */
internal fun parseStoredLine(value: String): StoredLine? {
    val provider = value.substringBefore(':', "")
    val id = value.substringAfter(':', "").toIntOrNull() ?: return null
    return if (provider.isEmpty()) null else StoredLine(id, provider)
}

/**
 * The line a Balance widget follows. Its stored account, or the line that account was merged into;
 * when a merge in Settings deleted it, the first active line of the same provider; with nothing
 * stored, the first active line. A dormant line that is still there stays, so its last balance shows.
 */
internal fun resolveWidgetLine(stored: StoredLine?, accounts: List<UserAccount>, lines: List<AccountLine>): AccountLine? {
    val firstActive = lines.firstOrNull { !it.dormant } ?: lines.firstOrNull()
    if (stored == null) return firstActive
    val row = accounts.firstOrNull { it.id == stored.accountId }
    if (row != null) {
        val root = row.mergedInto ?: row.id
        lines.firstOrNull { it.accountId == root }?.let { return it }
    }
    return lines.firstOrNull { it.provider == stored.provider && !it.dormant }
        ?: lines.firstOrNull { it.provider == stored.provider }
        ?: firstActive
}
