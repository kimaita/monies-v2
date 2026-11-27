package com.kimaita.monies.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import com.kimaita.monies.MainActivity
import com.kimaita.monies.R
import com.kimaita.monies.data.WidgetRepository
import com.kimaita.monies.di.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Draws every home-screen widget from one read of the data: after writes to the tables they read
 * (while the app's process runs), at midnight so Today starts again, and when the eye is tapped.
 */
@Singleton
class WidgetUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: WidgetRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val mutex = Mutex()
    private val following = AtomicBoolean(false)

    /**
     * Redraws the widgets [DEBOUNCE_MS] after the last write to their tables, for the life of the
     * process. Starts only once there is a widget, so a phone without one never opens the database for it.
     */
    @OptIn(FlowPreview::class)
    fun follow() {
        if (following.get()) return
        scope.launch {
            if (widgetIds().isEmpty() || !following.compareAndSet(false, true)) return@launch
            repository.changes().debounce(DEBOUNCE_MS).collect { update() }
        }
    }

    /** [update] without waiting, for callers that finish before it would. */
    fun refresh() {
        scope.launch { update() }
    }

    /** Flips Hide balances for the whole app, then redraws. */
    suspend fun toggleHide() {
        repository.toggleHideBalances()
        update()
    }

    suspend fun forget(widgetIds: IntArray) = repository.forgetWidgets(widgetIds)

    /** Runs [block] off the main thread, holding the broadcast open until it ends. */
    fun handle(pending: BroadcastReceiver.PendingResult, block: suspend WidgetUpdater.() -> Unit) {
        scope.launch {
            try {
                block()
            } finally {
                pending.finish()
            }
        }
    }

    /** Redraws every widget; with none left, cancels the midnight redraw. A failure is logged, not thrown. */
    suspend fun update() = mutex.withLock {
        try {
            draw()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Widget update failed")
        }
    }

    private fun manager(): AppWidgetManager? = context.getSystemService(AppWidgetManager::class.java)

    private fun ids(provider: Class<out AppWidgetProvider>): IntArray =
        manager()?.getAppWidgetIds(ComponentName(context, provider)) ?: IntArray(0)

    private fun widgetIds() = ids(BalanceWidget::class.java) + ids(BalancesWidget::class.java)

    private suspend fun draw() {
        val manager = manager() ?: return
        val balanceIds = ids(BalanceWidget::class.java)
        val balancesIds = ids(BalancesWidget::class.java)
        if (balanceIds.isEmpty() && balancesIds.isEmpty()) {
            alarms()?.cancel(midnightIntent())
            return
        }
        val hide = repository.hideBalances()
        val today = LocalDate.now()
        val lineData = balanceIds.associateWith { repository.lineData(it, today, MAX_ENTRIES) }
        val totals = if (balancesIds.isEmpty()) emptyList() else repository.allLines()
        withContext(Dispatchers.Main) {
            lineData.forEach { (id, line) ->
                val views = balanceViews(context, manager.getAppWidgetOptions(id), balanceText(line, hide, today), hide)
                manager.updateAppWidget(id, views)
            }
            val balancesText = linesText(totals, hide)
            balancesIds.forEach { id -> manager.updateAppWidget(id, balancesViews(context, manager.getAppWidgetOptions(id), balancesText, hide)) }
        }
        scheduleMidnight()
        follow()
    }

    private fun alarms() = context.getSystemService(AlarmManager::class.java)

    /** An inexact alarm that does not wake the phone: Today only needs to be right once the screen is on. */
    private fun scheduleMidnight() {
        val at = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        alarms()?.set(AlarmManager.RTC, at, midnightIntent())
    }

    private fun midnightIntent() = broadcastIntent(context, ACTION_REFRESH)

    companion object {
        const val ACTION_TOGGLE_HIDE = "com.kimaita.monies.widget.TOGGLE_HIDE"
        const val ACTION_REFRESH = "com.kimaita.monies.widget.REFRESH"

        /** Long enough that an import's batches redraw the widgets once at the end, not after each batch. */
        private const val DEBOUNCE_MS = 1_500L
    }
}

/** A broadcast of [action] to [BalanceWidget], which handles it for both widgets. */
private fun broadcastIntent(context: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
    context, 0, Intent(context, BalanceWidget::class.java).setAction(action),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
)

/** Opens the app as its launcher icon does. */
internal fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
    context, 0,
    Intent(context, MainActivity::class.java)
        .setAction(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_LAUNCHER)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
)

/** The eye beside the label: hidden until there is a balance to hide; a tap flips Hide balances. */
internal fun RemoteViews.eye(context: Context, shown: Boolean, hidden: Boolean) {
    setViewVisibility(R.id.eye, if (shown) View.VISIBLE else View.GONE)
    setImageViewResource(R.id.eye, if (hidden) R.drawable.visibility_off else R.drawable.visibility)
    setContentDescription(R.id.eye, if (hidden) "Show balances" else "Hide balances")
    setOnClickPendingIntent(R.id.eye, broadcastIntent(context, WidgetUpdater.ACTION_TOGGLE_HIDE))
}

/**
 * Colours [viewId]'s text. On Android 12+ the launcher resolves the colour itself, so it follows a
 * switch to or from dark mode; before that it is resolved here, in the app's current mode.
 */
internal fun RemoteViews.tone(context: Context, viewId: Int, tone: Tone) {
    val color = when (tone) {
        Tone.INK -> R.color.widget_ink
        Tone.POSITIVE -> R.color.widget_positive
        Tone.NEGATIVE -> R.color.widget_negative
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setColorStateList(viewId, "setTextColor", color)
    else setTextColor(viewId, context.getColor(color))
}
