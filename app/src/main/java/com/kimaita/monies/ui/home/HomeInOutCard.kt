package com.kimaita.monies.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kimaita.monies.models.TimeFilter
import com.kimaita.monies.ui.analytics.signedAmount
import kotlin.math.abs
import com.kimaita.monies.ui.util.NEGLIGIBLE

@Composable
internal fun InOutCard(
    filter: TimeFilter, income: Double?, expense: Double?,
    /** What moved to and from M-Shwari and Fuliza, kept out of In and Out; see [transferLine]. */
    transfers: String?,
    onPeriod: (TimeFilter) -> Unit, onAnalytics: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val net = if (income != null && expense != null) income - expense else null
    val empty = income != null && expense != null && income < NEGLIGIBLE && expense < NEGLIGIBLE
    val inFraction = if (income != null && expense != null) {
        (income / (income + expense).coerceAtLeast(1.0)).toFloat()
    } else null

    Card(
        Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(
                    "IN & OUT",
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.onSurfaceVariant
                )
                PeriodSegment(filter, onPeriod)
            }
            Spacer(Modifier.height(16.dp))
            if (empty) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text(
                        "Nothing in or out ${periodWords(filter)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                    )
                    TextButton(onClick = onAnalytics, contentPadding = PaddingValues(0.dp)) { Text("Analytics ›") }
                }
                transfers?.let { TransferText(it) }
                return@Column
            }
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                IoColumn("IN", income, cs.primary, Modifier.weight(1f))
                IoColumn("OUT", expense, cs.onSurface, Modifier.weight(1f))
            }
            Spacer(Modifier.height(16.dp))
            if (inFraction == null) Spacer(Modifier.fillMaxWidth().height(7.dp))
            else Box(
                Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(cs.error.copy(alpha = 0.25f))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(inFraction)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(cs.primary)
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(
                    buildString {
                        append("Net ")
                        if (net == null) append(DASH) else {
                            append(if (net >= 0) "+" else "−"); append(money(abs(net)))
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (net == null) cs.onSurfaceVariant else if (net >= 0) cs.primary else cs.error,
                    fontWeight = FontWeight.SemiBold,
                )
                TextButton(
                    onClick = onAnalytics,
                    contentPadding = PaddingValues(0.dp)
                ) { Text("Analytics ›") }
            }
            transfers?.let { TransferText(it) }
        }
    }
}

@Composable
private fun TransferText(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

/**
 * "From M-Shwari +1,000 · to Fuliza −329": the transfers In and Out leave out, each signed as its
 * effect on the balance. Null when neither moved.
 */
internal fun transferLine(mshwari: Double, fuliza: Double): String? {
    val parts = buildList {
        if (abs(mshwari) >= NEGLIGIBLE) add((if (mshwari < 0) "to M-Shwari " else "from M-Shwari ") + signedAmount(mshwari))
        if (abs(fuliza) >= NEGLIGIBLE) add((if (fuliza < 0) "to Fuliza " else "from Fuliza ") + signedAmount(fuliza))
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")?.replaceFirstChar { it.uppercase() }
}

private fun periodWords(filter: TimeFilter) = when (filter) {
    TimeFilter.DAY -> "today"
    TimeFilter.WEEK -> "this week"
    TimeFilter.MONTH -> "this month"
    else -> "in this period"
}

@Composable
private fun IoColumn(label: String, value: Double?, color: Color, modifier: Modifier = Modifier) =
    Column(modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(color)
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            if (value == null) DASH else money(value),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(
                minFontSize = 14.sp,
                maxFontSize = MaterialTheme.typography.headlineSmall.fontSize
            ),
        )
    }

@Composable
private fun PeriodSegment(filter: TimeFilter, onPeriod: (TimeFilter) -> Unit) {
    val options =
        listOf("Day" to TimeFilter.DAY, "Week" to TimeFilter.WEEK, "Month" to TimeFilter.MONTH)
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(cs.surfaceVariant.copy(alpha = 0.6f))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        options.forEach { (label, value) ->
            val on = filter == value
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (on) cs.surface else Color.Transparent)
                    .clickable { onPeriod(value) }
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Text(
                    label, style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (on) cs.onSurface else cs.onSurfaceVariant
                )
            }
        }
    }
}
