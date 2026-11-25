package com.kimaita.monies.ui.settings

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kimaita.monies.data.AccountsRepository
import com.kimaita.monies.data.AnalyticsRepository
import com.kimaita.monies.data.SettingsRepository
import com.kimaita.monies.data.TransactionsRepository
import com.kimaita.monies.data.dao.dtos.AccountLine
import com.kimaita.monies.data.dao.dtos.CategoryMonth
import com.kimaita.monies.data.database.models.UnparsedMessage
import com.kimaita.monies.models.CategoryApplyMode
import com.kimaita.monies.models.Transaction
import com.kimaita.monies.services.SmsSyncer
import com.kimaita.monies.models.ThemeMode
import com.kimaita.monies.worker.SmsSyncWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val accountsRepository: AccountsRepository,
    private val analyticsRepository: AnalyticsRepository,
    private val settingsRepository: SettingsRepository,
    private val transactionsRepository: TransactionsRepository,
    private val smsSyncer: SmsSyncer,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private fun <T> Flow<T>.state(initial: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    val accounts = accountsRepository.getAccountLines().state(emptyList<AccountLine>())
    /** Null until the first read, so the Settings row stays empty instead of flashing "no categories". */
    val categoryMonth = analyticsRepository.getCategoryMonth().state<List<CategoryMonth>?>(null)
    val applyMode = settingsRepository.categoryApplyMode.state(CategoryApplyMode.ASK)
    val hideBalances = settingsRepository.hideBalances.state(false)
    val theme = settingsRepository.themeMode.state(ThemeMode.SYSTEM)
    val unparsedCount = transactionsRepository.getUnparsedCount().state(0)
    val unparsed = transactionsRepository.getUnparsedMessages().state(emptyList<UnparsedMessage>())

    /** The newest few transactions of a line, so lines can be told apart when merging. */
    fun samples(accountId: Int): Flow<List<Transaction>> = accountsRepository.getLineSamples(accountId, 3)

    fun renameAccount(id: Int, label: String) {
        viewModelScope.launch { accountsRepository.renameAccount(id, label) }
    }

    fun mergeAccounts(source: Int, target: Int) {
        viewModelScope.launch { accountsRepository.mergeAccounts(source, target) }
    }

    fun addCategory(name: String, budget: Double?) {
        viewModelScope.launch { transactionsRepository.addCategory(name, budget) }
    }

    fun editCategory(id: Int, name: String, budget: Double?) {
        viewModelScope.launch { transactionsRepository.editCategory(id, name, budget) }
    }

    fun deleteCategory(id: Int) {
        viewModelScope.launch { transactionsRepository.deleteCategory(id) }
    }

    fun setApplyMode(mode: CategoryApplyMode) {
        viewModelScope.launch { settingsRepository.setCategoryApplyMode(mode) }
    }

    fun setHideBalances(hide: Boolean) {
        viewModelScope.launch { settingsRepository.setHideBalances(hide) }
    }

    fun setTheme(mode: ThemeMode) {
        viewModelScope.launch {
            settingsRepository.setThemeMode(mode)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(UiModeManager::class.java)
                    .setApplicationNightMode(nightModeFor(mode))
            }
        }
    }

    fun reimport() {
        viewModelScope.launch {
            smsSyncer.exclusive { transactionsRepository.clearForReimport() }
            SmsSyncWorker.enqueueImport(context, firstRun = false)
        }
    }
}

/** The [UiModeManager] night mode that matches a theme choice. */
fun nightModeFor(mode: ThemeMode): Int = when (mode) {
    ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
    ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
    ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
}
