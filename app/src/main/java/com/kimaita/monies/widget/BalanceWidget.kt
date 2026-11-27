package com.kimaita.monies.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import com.kimaita.monies.R
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * What both widgets share. Android's update and resize broadcasts, the eye and the midnight alarm
 * all redraw every widget at once, off the main thread.
 */
abstract class MoniesWidgetProvider : AppWidgetProvider() {

    @Inject
    lateinit var updater: WidgetUpdater

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            WidgetUpdater.ACTION_TOGGLE_HIDE -> updater.handle(goAsync()) { toggleHide() }
            WidgetUpdater.ACTION_REFRESH -> updater.handle(goAsync()) { update() }
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) =
        updater.handle(goAsync()) { update() }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) =
        updater.handle(goAsync()) { update() }

    override fun onDisabled(context: Context) = updater.handle(goAsync()) { update() }
}

/**
 * One line's balance, picked when the widget is added. 2×1 and 4×1 show it with today's money out;
 * stretched taller, it becomes a ledger of the line's recent transactions under day headings.
 */
@AndroidEntryPoint
class BalanceWidget : MoniesWidgetProvider() {
    override fun onDeleted(context: Context, appWidgetIds: IntArray) = updater.handle(goAsync()) { forget(appWidgetIds) }
}

/** The three Balance layouts: 2×1, 4×1, and the ledger it becomes when stretched taller. */
internal enum class BalanceLayout { SMALL, WIDE, LEDGER }

/** A Balance layout and the smallest widget size, in dp, it is drawn for. */
internal data class BalanceSize(val width: Float, val height: Float, val layout: BalanceLayout)

/** Recent transactions read for a widget: more than any ledger height on a phone shows. */
internal const val MAX_ENTRIES = 10

/** The ledger's padding (16 dp top and bottom) and its 36 dp balance row; the rest holds headings and entries. */
internal const val LEDGER_TOP_DP = 68f

/**
 * Smallest first: 2×1, 4×1, then the ledger from the height that fits Today's heading and one entry,
 * a size per entry above that, so each widget height gets every entry that fits.
 */
internal val BALANCE_SIZES: List<BalanceSize> =
    listOf(BalanceSize(110f, 40f, BalanceLayout.SMALL), BalanceSize(250f, 40f, BalanceLayout.WIDE)) +
        (0 until MAX_ENTRIES).map { BalanceSize(250f, 121f + it * ENTRY_DP, BalanceLayout.LEDGER) }

/**
 * The layout for a widget of [width] × [height] dp, as Android 12+ picks among sized layouts: the
 * largest that fits, else the smallest. Before Android 12 the app has to pick it itself.
 */
internal fun fitBalanceSize(width: Float, height: Float): BalanceSize =
    BALANCE_SIZES.lastOrNull { it.width <= width && it.height <= height } ?: BALANCE_SIZES.first()

/** The widget's size in dp from [options] (portrait), or null before the launcher has said. */
internal fun widgetSize(options: Bundle): SizeF? {
    val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
    val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
    return if (width == 0 || height == 0) null else SizeF(width.toFloat(), height.toFloat())
}

/**
 * Every size's layout on Android 12+, where the launcher switches between them as the widget is
 * resized; before that, the one layout for the size in [options], 4×1 until it is known.
 */
internal fun balanceViews(context: Context, options: Bundle, text: BalanceText, hidden: Boolean): RemoteViews {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        return RemoteViews(BALANCE_SIZES.associate { SizeF(it.width, it.height) to sizedViews(context, it, it.height, text, hidden) })
    }
    val size = widgetSize(options)
    val layout = if (size == null) BALANCE_SIZES[1] else fitBalanceSize(size.width, size.height)
    return sizedViews(context, layout, size?.height ?: layout.height, text, hidden)
}

private fun sizedViews(context: Context, size: BalanceSize, height: Float, text: BalanceText, hidden: Boolean): RemoteViews {
    val layout = when (size.layout) {
        BalanceLayout.SMALL -> R.layout.widget_balance_small
        BalanceLayout.WIDE -> R.layout.widget_balance_wide
        BalanceLayout.LEDGER -> R.layout.widget_balance_rows
    }
    return RemoteViews(context.packageName, layout).apply {
        setTextViewText(R.id.label, text.name.ifEmpty { "BALANCE" })
        eye(context, text.eye, hidden)
        setTextViewText(R.id.balance, text.balance)
        setOnClickPendingIntent(android.R.id.background, openAppIntent(context))
        if (size.layout == BalanceLayout.LEDGER) {
            removeAllViews(R.id.rows)
            ledgerItems(text, height - LEDGER_TOP_DP, context.resources.configuration.fontScale).forEach {
                addView(R.id.rows, itemViews(context, it))
            }
        } else {
            setTextViewText(R.id.side_label, if (text.dated) "AS OF" else TODAY)
            setTextViewText(R.id.side, text.side)
            tone(context, R.id.side, text.sideTone)
        }
    }
}

private fun itemViews(context: Context, item: LedgerItem): RemoteViews = when (item) {
    is LedgerItem.Heading -> RemoteViews(context.packageName, R.layout.widget_ledger_heading).apply {
        setTextViewText(R.id.heading_text, item.text)
        setTextViewText(R.id.heading_total, item.total.orEmpty())
        tone(context, R.id.heading_total, item.tone)
    }
    is LedgerItem.Entry -> RemoteViews(context.packageName, R.layout.widget_ledger_entry).apply {
        setTextViewText(R.id.time, item.entry.time)
        setTextViewText(R.id.name, item.entry.name)
        setTextViewText(R.id.amount, item.entry.amount)
        tone(context, R.id.amount, item.entry.tone)
    }
}
