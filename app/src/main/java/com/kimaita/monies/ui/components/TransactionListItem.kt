package com.kimaita.monies.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow.Companion.Ellipsis
import androidx.compose.ui.unit.dp
import com.kimaita.monies.models.Transaction
import com.kimaita.monies.ui.theme.MoniesTheme
import com.kimaita.monies.ui.transactions.dayLabel
import com.kimaita.monies.ui.util.formatAmount
import java.text.DecimalFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round
import java.text.DecimalFormatSymbols

enum class TransactionItemStyle {
    SINGLE_LINE, TWO_LINE
}

internal val timeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private val weekdayFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)

/** Only touched from the main thread, inside composition: DecimalFormat is not thread-safe. */
private val centsFormat = DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.ENGLISH))

/** Signed whole shillings, with cents only when the amount has some. */
internal fun signedAmount(amount: Double, isInc: Boolean): String {
    val a = abs(amount)
    val text = if (abs(a - round(a)) < 0.005) formatAmount(a) else centsFormat.format(a)
    return (if (isInc) "+" else "-") + text
}

/** "Fuliza" when a Fuliza loan paid for all of the transaction, "Fuliza 400" when it paid part; else null. */
internal fun fulizaTag(t: Transaction): String? = t.fuliza?.let {
    if (it.covers(t.amount)) "Fuliza" else "Fuliza ${formatAmount(it.amount)}"
}

/** Today, Yesterday, the weekday for the rest of the past week, else the date as [dayLabel] gives it. */
fun relativeDay(date: LocalDate, today: LocalDate = LocalDate.now()): String =
    if (date.isBefore(today.minusDays(1)) && date.isAfter(today.minusDays(7))) date.format(weekdayFmt)
    else dayLabel(date, today)

/** Whether a row on [date] needs a day heading above it: the first row, or the first of a new day. */
fun startsDay(date: LocalDate, before: LocalDate?, first: Boolean): Boolean = first || date != before

/** A heading for the rows of one day, named as [relativeDay] names it. */
@Composable
fun DayHeading(date: LocalDate, modifier: Modifier = Modifier) {
    Text(
        relativeDay(date),
        modifier = modifier.semantics { heading() },
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * One transaction. [TransactionItemStyle.TWO_LINE]: who, with their initial (a tap on it opens
 * the subject), then its type and when, and the amount green for money in and red for money out. [TransactionItemStyle.SINGLE_LINE], for a list of one
 * subject's transactions: the amount first, green for money in, over the time (or Sent / Received
 * with [showDirection]), with the day and any fee on the right.
 */
@Composable
fun TransactionListItem(
    modifier: Modifier = Modifier,
    transaction: Transaction,
    style: TransactionItemStyle = TransactionItemStyle.SINGLE_LINE,
    /** The row sits under its day's heading, so it gives the time; otherwise it gives the day. */
    showTime: Boolean = false,
    /** SINGLE_LINE: name the direction under the amount, for a subject money went both ways with. */
    showDirection: Boolean = false,
    /** The words [showDirection] uses for money in and money out. */
    directionWords: Pair<String, String> = "Received" to "Sent",
    /** Offered in the sheet as "Trace since this" when set. */
    onTraceFrom: ((Transaction) -> Unit)? = null,
    onSubjectClick: (Long) -> Unit,
) {
    val subject = transaction.subject
    val transactionType = transaction.type
    val typeLabel = transactionType.displayName ?: transactionType.name
    var showSheet by remember { mutableStateOf(false) }

    if (showSheet) {
        TransactionBottomSheet(
            transaction = transaction,
            onDismissRequest = { showSheet = false },
            onSubjectClick = {
                showSheet = false
                subject?.id?.let { onSubjectClick(it) }
            },
            onTraceFrom = onTraceFrom?.let { trace ->
                {
                    showSheet = false
                    trace(transaction)
                }
            })
    }

    if (style == TransactionItemStyle.TWO_LINE) {
        val time = transaction.transactionTime
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        Row(
            modifier = modifier
                .fillMaxWidth()
                .clickable { showSheet = true }
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .then(
                        if (subject != null) Modifier.clickable(onClickLabel = "Open subject") { onSubjectClick(subject.id) }
                        else Modifier
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = (subject?.name?.firstOrNull() ?: typeLabel.firstOrNull())?.uppercase() ?: "?",
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = (subject?.name ?: subject?.number)?.uppercase() ?: typeLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = Ellipsis
                )
                val fee = transaction.cost?.takeIf { it >= 0.5 }?.let { " · fee ${formatAmount(it)}" }.orEmpty()
                val whenText = when {
                    time == null -> null
                    showTime -> time.format(timeFmt)
                    else -> relativeDay(time.toLocalDate())
                }
                Text(
                    text = listOfNotNull(typeLabel, whenText).joinToString(" · ") + fee,
                    style = MaterialTheme.typography.labelMedium,
                    color = muted,
                    maxLines = 1,
                    overflow = Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = signedAmount(transaction.amount, transaction.isInc),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (transaction.isInc) MoniesTheme.extra.positive else MoniesTheme.extra.negative,
                )
                fulizaTag(transaction)?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = muted) }
            }
        }
        return
    }

    val time = transaction.transactionTime
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val day = time?.let { relativeDay(it.toLocalDate()) }
    val clock = time?.format(timeFmt).orEmpty()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { showSheet = true }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = signedAmount(transaction.amount, transaction.isInc),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (transaction.isInc) MoniesTheme.extra.positive else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = if (showDirection) (if (transaction.isInc) directionWords.first else directionWords.second) else clock,
                style = MaterialTheme.typography.bodySmall,
                color = muted,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = if (showDirection && day == "Today") "$day · $clock" else day.orEmpty(),
                style = MaterialTheme.typography.labelMedium,
                color = muted,
            )
            transaction.cost?.takeIf { it >= 0.5 }?.let {
                Text("Fee ${formatAmount(it)}", style = MaterialTheme.typography.labelMedium, color = muted)
            }
            fulizaTag(transaction)?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = muted) }
        }
    }
}
