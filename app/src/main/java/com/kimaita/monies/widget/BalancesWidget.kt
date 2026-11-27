package com.kimaita.monies.widget

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.kimaita.monies.R
import dagger.hilt.android.AndroidEntryPoint

/** Every active line's balance, with M-Shwari and Fuliza under each M-PESA line. */
@AndroidEntryPoint
class BalancesWidget : MoniesWidgetProvider()

/** The widget's padding, 16 dp top and bottom. */
private const val PADDING_DP = 32f

/** Heights the Balances widget is drawn for on Android 12+; each decides whether the sub-lines fit. */
private val BALANCES_HEIGHTS = listOf(80f, 100f, 120f, 140f, 160f, 180f, 200f, 220f, 240f, 270f, 300f, 340f)

/**
 * The Balances widget, a dash until any line has a balance. On Android 12+ one layout per height, so
 * the sub-lines show wherever they fit as the widget is resized; before that, the one for [options].
 */
internal fun balancesViews(context: Context, options: Bundle, lines: List<LineText>, hidden: Boolean): RemoteViews {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        return RemoteViews(BALANCES_HEIGHTS.associate { SizeF(180f, it) to sizedBalances(context, it, lines, hidden) })
    }
    return sizedBalances(context, widgetSize(options)?.height ?: 180f, lines, hidden)
}

private fun sizedBalances(context: Context, height: Float, lines: List<LineText>, hidden: Boolean) =
    RemoteViews(context.packageName, R.layout.widget_balances).apply {
        eye(context, shown = lines.isNotEmpty(), hidden)
        setOnClickPendingIntent(android.R.id.background, openAppIntent(context))
        removeAllViews(R.id.lines)
        val shown = lines.ifEmpty { listOf(LineText("", DASH, emptyList())) }
        val subs = subLinesFit(shown, height - PADDING_DP, context.resources.configuration.fontScale)
        val many = shown.size > 2
        shown.forEachIndexed { i, line -> addView(R.id.lines, lineViews(context, line, first = i == 0, many = many, subs = subs)) }
    }

private fun lineViews(context: Context, line: LineText, first: Boolean, many: Boolean, subs: Boolean) =
    RemoteViews(context.packageName, R.layout.widget_ledger_line).apply {
        setViewVisibility(R.id.line_rule, if (first) View.GONE else View.VISIBLE)
        setTextViewText(R.id.name, line.name)
        setTextViewText(R.id.amount, line.balance)
        setTextViewTextSize(R.id.amount, TypedValue.COMPLEX_UNIT_SP, if (many) 21f else 24f)
        if (!subs) return@apply
        line.extras.forEach { (label, value) ->
            if (many) {
                addView(R.id.subs_inline, RemoteViews(context.packageName, R.layout.widget_extra).apply {
                    setTextViewText(R.id.extra_label, label)
                    setTextViewText(R.id.extra_value, value)
                })
            } else {
                addView(R.id.subs_rows, RemoteViews(context.packageName, R.layout.widget_ledger_sub).apply {
                    setTextViewText(R.id.sub_label, label)
                    setTextViewText(R.id.sub_value, value)
                })
            }
        }
    }
