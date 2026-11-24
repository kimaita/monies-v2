package com.kimaita.monies.ui.transactions

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TimePickerDialogDefaults
import androidx.compose.material3.TimePickerDisplayMode
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import com.kimaita.monies.R
import com.kimaita.monies.models.TraceStart
import com.kimaita.monies.models.Transaction
import com.kimaita.monies.ui.components.CurrencyText
import com.kimaita.monies.ui.components.TransactionBottomSheet
import com.kimaita.monies.ui.theme.MoniesTheme
import com.kimaita.monies.ui.util.formatAmount
import com.kimaita.monies.ui.util.toUtcDate
import com.kimaita.monies.ui.util.toUtcMillis
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val DASH = "—"
private const val HIDDEN = "••••"

private val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
private val dayYearFmt = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH)

/** The time column's width; the rail runs down the middle of the [RAIL] after it. */
private val TIME = 64.dp
private val RAIL = 28.dp

/** How far down a transaction row its dot sits: level with the name, its first line. */
private val DOT_Y = 18.dp

/** "Today", "Yesterday", else the day, with its year when that isn't this year. */
internal fun dayLabel(date: LocalDate, today: LocalDate = LocalDate.now()): String = when (date) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> date.format(if (date.year == today.year) dayFmt else dayYearFmt)
}

private fun timeText(t: LocalDateTime?) = t?.format(timeFmt).orEmpty()

private fun DrawScope.railLine(color: Color, from: Float = 0f, to: Float = size.height) {
    val x = (TIME + RAIL / 2).toPx()
    drawLine(color, Offset(x, from), Offset(x, to), strokeWidth = 2.dp.toPx())
}

private fun DrawScope.dot(y: Float, radius: Dp, color: Color, ring: Dp? = null) {
    val center = Offset((TIME + RAIL / 2).toPx(), y)
    drawCircle(color, radius.toPx(), center, style = ring?.let { Stroke(it.toPx()) } ?: Fill)
}

/**
 * A trace as a timeline, oldest first: where it starts, a row for each transaction with a heading
 * where the day changes, and "Now" once every row has loaded.
 */
@Composable
internal fun TraceTimeline(
    start: TraceStart,
    summary: TraceSummary?,
    rows: LazyPagingItems<Transaction>,
    hideBalances: Boolean,
    listState: LazyListState,
    onTraceFrom: (Transaction) -> Unit,
    onSubjectClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rail = MaterialTheme.colorScheme.outline
    val startDay = start.time.toLocalDate()
    LazyColumn(
        modifier = modifier,
        state = listState,
        contentPadding = PaddingValues(top = 4.dp, end = 16.dp, bottom = 32.dp),
    ) {
        item(key = "start", contentType = "start") {
            StartRow(start, summary, !hideBalances, rail)
        }
        items(
            count = rows.itemCount,
            key = rows.itemKey { it.id },
            contentType = { "row" },
        ) { index ->
            val t = rows[index] ?: return@items
            val day = t.transactionTime?.toLocalDate()
            val before = if (index == 0) startDay else rows.peek(index - 1)?.transactionTime?.toLocalDate()
            Column {
                if (day != null && day != before) DayRow(dayLabel(day), rail)
                TimelineRow(t, !hideBalances, rail, onTraceFrom, onSubjectClick)
            }
        }
        val refresh = rows.loadState.refresh
        val append = rows.loadState.append
        when {
            refresh is LoadState.Error -> item { RetryRow("Couldn't load transactions", rows::retry) }
            append is LoadState.Error -> item { RetryRow("Couldn't load more", rows::retry) }
            refresh is LoadState.Loading || append is LoadState.Loading -> item {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            append.endOfPaginationReached -> item(key = "now", contentType = "now") { NowRow(rail) }
        }
    }
}

@Composable
private fun StartRow(start: TraceStart, summary: TraceSummary?, showBalance: Boolean, rail: Color) {
    val primary = MaterialTheme.colorScheme.primary
    val halo = MaterialTheme.colorScheme.primaryContainer
    val anchor = summary?.anchor
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                val y = size.height / 2
                railLine(rail, from = y)
                dot(y, 12.dp, halo)
                dot(y, 8.dp, primary)
            }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TimeText(timeText(start.time), Modifier, primary, FontWeight.Bold)
        Spacer(Modifier.width(RAIL))
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, primary),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.weight(1f),
        ) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (start.afterId == null) {
                        Text(dayLabel(start.time.toLocalDate()), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    } else {
                        Text(
                            anchor?.let(::rowName) ?: DASH,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            listOfNotNull(anchor?.let(::typeLabel), dayLabel(start.time.toLocalDate())).joinToString(" · "),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Column(Modifier.padding(start = 8.dp), horizontalAlignment = Alignment.End) {
                    if (anchor != null) {
                        CurrencyText(anchor.amount, isInc = anchor.isInc) {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (anchor.isInc) MoniesTheme.extra.positive else MoniesTheme.extra.negative,
                            )
                        }
                    }
                    val then = summary?.balanceThen
                    if (showBalance && then != null) {
                        Text(
                            "Bal ${formatAmount(then)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayRow(label: String, rail: Color) {
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind { railLine(rail) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(TIME + RAIL))
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(50)) {
            Text(
                label,
                Modifier
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .semantics { heading() },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun TimelineRow(
    t: Transaction,
    showBalance: Boolean,
    rail: Color,
    onTraceFrom: (Transaction) -> Unit,
    onSubjectClick: (Long) -> Unit,
) {
    var showSheet by remember { mutableStateOf(false) }
    if (showSheet) {
        TransactionBottomSheet(
            transaction = t,
            onDismissRequest = { showSheet = false },
            onSubjectClick = {
                showSheet = false
                t.subject?.id?.let(onSubjectClick)
            },
            onTraceFrom = {
                showSheet = false
                onTraceFrom(t)
            },
        )
    }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val amountColor = if (t.isInc) MoniesTheme.extra.positive else MoniesTheme.extra.negative
    val paper = MaterialTheme.colorScheme.surface
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { showSheet = true }
            .drawBehind {
                railLine(rail)
                val y = DOT_Y.toPx()
                if (t.isInc) {
                    dot(y, 6.dp, amountColor)
                } else {
                    dot(y, 6.dp, paper)
                    dot(y, 5.dp, muted, ring = 2.dp)
                }
            }
            .padding(vertical = 8.dp)
    ) {
        TimeText(timeText(t.transactionTime), Modifier.padding(top = 2.dp), muted)
        Spacer(Modifier.width(RAIL))
        Column(Modifier.weight(1f)) {
            Text(
                rowName(t),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val fee = t.cost?.takeIf { it >= 0.5 }?.let { " · fee ${formatAmount(it)}" }.orEmpty()
            Text(typeLabel(t) + fee, style = MaterialTheme.typography.labelMedium, color = muted)
        }
        Column(Modifier.padding(start = 8.dp), horizontalAlignment = Alignment.End) {
            CurrencyText(t.amount, isInc = t.isInc) {
                Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = amountColor)
            }
            val balance = t.balance
            if (showBalance && balance != null) {
                Text("Bal ${formatAmount(balance)}", style = MaterialTheme.typography.labelMedium, color = muted)
            }
        }
    }
}

@Composable
private fun NowRow(rail: Color) {
    val primary = MaterialTheme.colorScheme.primary
    val paper = MaterialTheme.colorScheme.surface
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                val y = size.height / 2
                railLine(rail, to = y)
                dot(y, 7.dp, paper)
                dot(y, 5.5.dp, primary, ring = 3.dp)
            }
            .padding(vertical = 8.dp)
    ) {
        TimeText("Now", Modifier, primary, FontWeight.Bold)
    }
}

@Composable
private fun TimeText(text: String, modifier: Modifier, color: Color, weight: FontWeight? = null) {
    Text(
        text,
        modifier
            .width(TIME)
            .padding(end = 2.dp),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = weight,
        color = color,
        textAlign = TextAlign.End,
    )
}

private fun typeLabel(t: Transaction) = t.type.displayName ?: t.type.name

private fun rowName(t: Transaction) = (t.subject?.name ?: t.subject?.number)?.uppercase() ?: typeLabel(t)

/**
 * The trace's totals, docked under the timeline: the balance then and now, and on a tap what came
 * in, went out, the fees and the count. Starts open on a screen at least 800 dp tall, where the
 * extra row costs little. [summary] is null while it loads; figures show a dash.
 */
@Composable
internal fun TraceBar(summary: TraceSummary?, hideBalances: Boolean, modifier: Modifier = Modifier) {
    val tall = LocalConfiguration.current.screenHeightDp >= 800
    var open by rememberSaveable { mutableStateOf(tall) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val totals = summary?.totals
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier
                .navigationBarsPadding()
                .animateContentSize()
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = if (open) "Hide totals" else "Show totals") { open = !open }
                    .padding(start = 16.dp, end = 12.dp, top = 16.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Balance", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = muted)
                Text(
                    "${balanceText(summary?.balanceThen, hideBalances)} → ${balanceText(summary?.balanceNow, hideBalances)}",
                    style = MaterialTheme.typography.titleMedium,
                )
                Icon(
                    painterResource(R.drawable.collapse),
                    contentDescription = null,
                    tint = muted,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .rotate(if (open) 180f else 0f),
                )
            }
            if (open) {
                Row(
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Figure("In", totals?.income, MoniesTheme.extra.positive, Modifier.weight(1f))
                    Figure("Out", totals?.expense, MoniesTheme.extra.negative, Modifier.weight(1f))
                    Figure("Fees", totals?.fees, MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                    Figure("Count", totals?.count?.toDouble(), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                }
            }
        }
    }
}

private fun balanceText(v: Double?, hidden: Boolean) = when {
    hidden -> HIDDEN
    v == null -> DASH
    else -> formatAmount(v)
}

/** A labelled figure; a dash while loading, and muted when it rounds to zero, so a 0 doesn't read as a signal. */
@Composable
private fun Figure(label: String, amount: Double?, color: Color, modifier: Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = muted)
        Text(
            amount?.let(::formatAmount) ?: DASH,
            style = MaterialTheme.typography.titleSmall,
            color = if (amount == null || amount < 0.5) muted else color,
        )
    }
}

/**
 * Picks when a trace starts: a day, then a time on it (midnight unless changed). Days after today
 * can't be picked.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TraceStartDialog(
    initial: LocalDateTime?,
    onDismiss: () -> Unit,
    onPick: (LocalDateTime) -> Unit,
) {
    var dayMillis by rememberSaveable { mutableStateOf<Long?>(null) }
    val today = remember { LocalDate.now().toUtcMillis() }
    val day = dayMillis
    if (day == null) {
        val dates = rememberDatePickerState(
            initialSelectedDateMillis = initial?.toLocalDate()?.toUtcMillis() ?: today,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= today
            },
        )
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(
                    enabled = dates.selectedDateMillis != null,
                    onClick = { dayMillis = dates.selectedDateMillis },
                ) { Text("Next") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        ) { DatePicker(dates, showModeToggle = true) }
    } else {
        val time = rememberTimePickerState(initialHour = initial?.hour ?: 0, initialMinute = initial?.minute ?: 0)
        var mode by remember { mutableStateOf(TimePickerDisplayMode.Picker) }
        TimePickerDialog(
            onDismissRequest = onDismiss,
            title = { TimePickerDialogDefaults.Title(displayMode = mode) },
            confirmButton = {
                TextButton(onClick = { onPick(day.toUtcDate().atTime(time.hour, time.minute)) }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { dayMillis = null }) { Text("Back") } },
            modeToggleButton = {
                TimePickerDialogDefaults.DisplayModeToggle(
                    onDisplayModeChange = {
                        mode = if (mode == TimePickerDisplayMode.Picker) TimePickerDisplayMode.Input
                        else TimePickerDisplayMode.Picker
                    },
                    displayMode = mode,
                )
            },
        ) {
            if (mode == TimePickerDisplayMode.Picker) TimePicker(time) else TimeInput(time)
        }
    }
}
