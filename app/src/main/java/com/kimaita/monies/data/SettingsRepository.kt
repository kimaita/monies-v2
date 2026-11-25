package com.kimaita.monies.data

import com.kimaita.monies.data.dao.SettingsDao
import com.kimaita.monies.data.dao.TransactionsDao
import com.kimaita.monies.data.database.models.Setting
import com.kimaita.monies.models.CategoryApplyMode
import com.kimaita.monies.models.ThemeMode
import com.kimaita.monies.services.SmsSyncer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/** The settings table: theme, balance hiding, category mode, onboarding and the one-time tips. */
@Singleton
class SettingsRepository @Inject constructor(
    private val transactionsDao: TransactionsDao,
    private val settingsDao: SettingsDao,
) {

    /**
     * Checks if the initial sync has been performed.
     * @return true if the sync timestamp does not exist, indicating a first run.
     */
    suspend fun isFirstRun(): Boolean {
        return settingsDao.getSetting(SmsSyncer.LAST_SMS_SYNC_ID_KEY) == null
    }

    /** The theme and the onboarding flag, from one read of the settings table. */
    suspend fun startupState(): StartupState {
        val values = settingsDao.getSettings(listOf(THEME_KEY, ONBOARDING_COMPLETE_KEY))
            .associate { it.key to it.value }
        return StartupState(
            theme = ThemeMode.fromKey(values[THEME_KEY]),
            onboardingComplete = values[ONBOARDING_COMPLETE_KEY] == "true",
        )
    }

    suspend fun setOnboardingComplete() =
        settingsDao.saveSetting(Setting(ONBOARDING_COMPLETE_KEY, "true"))

    /** How many transactions there are and when the earliest was made, for the end of setup. */
    suspend fun importSummary() = ImportSummary(
        count = transactionsDao.countAll(),
        since = transactionsDao.getEarliestTransactionTime(null)?.let {
            runCatching { LocalDateTime.parse(it, DateTimeFormatter.ISO_LOCAL_DATE_TIME) }.getOrNull()
        },
    )

    /** True until the one-time tip under [key] is dismissed. */
    fun tipShown(key: String): Flow<Boolean> = setting(key).map { it != TIP_DISMISSED }
    suspend fun dismissTip(key: String) = save(key, TIP_DISMISSED)

    private fun setting(key: String) = settingsDao.observeSetting(key)
    private suspend fun save(key: String, value: String) = settingsDao.saveSetting(Setting(key, value))

    val themeMode: Flow<ThemeMode> = setting(THEME_KEY).map { ThemeMode.fromKey(it) }

    suspend fun setThemeMode(mode: ThemeMode) = save(THEME_KEY, mode.key)

    val hideBalances: Flow<Boolean> = setting(HIDE_BALANCES_KEY).map { it == "true" }
    suspend fun setHideBalances(hide: Boolean) = save(HIDE_BALANCES_KEY, hide.toString())

    val categoryApplyMode: Flow<CategoryApplyMode> =
        setting(CATEGORY_APPLY_MODE_KEY).map { CategoryApplyMode.fromKey(it) }

    suspend fun setCategoryApplyMode(mode: CategoryApplyMode) =
        save(CATEGORY_APPLY_MODE_KEY, mode.key)

    companion object {
        const val THEME_KEY = "theme"
        const val HIDE_BALANCES_KEY = "hide_balances"
        const val CATEGORY_APPLY_MODE_KEY = "category_apply_mode"
        const val ONBOARDING_COMPLETE_KEY = "onboarding_complete"
        const val TIP_TRANSACTIONS_KEY = "tip_transactions"
        const val TIP_TRACE_KEY = "tip_trace"
        const val TIP_EXPORT_KEY = "tip_export"
        private const val TIP_DISMISSED = "dismissed"
    }

}

/** The transactions setup found: [count], and [since] the time of the earliest; null when there are none. */
data class ImportSummary(val count: Int, val since: LocalDateTime?)

/** What the first frame needs from settings. */
data class StartupState(val theme: ThemeMode, val onboardingComplete: Boolean)
