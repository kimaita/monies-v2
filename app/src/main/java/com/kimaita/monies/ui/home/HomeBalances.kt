package com.kimaita.monies.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Fuliza, M-Shwari, its loan and Lock savings in one card under the balance, each on its own row;
 * Fuliza with a bar of how much of its limit is used. Only the balances the messages gave show.
 */
@Composable
fun OtherBalances(
    availableFuliza: Double?,
    outstandingFuliza: Double?,
    mshwariBalance: Double?,
    mshwariLoan: Double? = null,
    lockSavings: Double?,
    hide: Boolean = false,
) {
    fun bal(v: Double) = if (hide) HIDDEN else money(v)
    val cs = MaterialTheme.colorScheme
    val fulizaMax = (availableFuliza ?: 0.0) + (outstandingFuliza ?: 0.0)
    val owedFuliza = (outstandingFuliza ?: 0.0) > 0.0
    var first = true
    fun divider() = !first.also { first = false }

    Column(Modifier.fillMaxWidth()) {
        Text(
            "OTHER BALANCES",
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(cs.surfaceContainerLow)
                .padding(horizontal = 16.dp),
        ) {
            if (fulizaMax > 0.0) PanelRow(divider()) {
                RowLine(
                    "Fuliza",
                    if (owedFuliza) "${bal(outstandingFuliza ?: 0.0)} used" else "${bal(availableFuliza ?: 0.0)} available",
                    owed = owedFuliza
                )
                Spacer(Modifier.height(8.dp))
                val used = ((outstandingFuliza ?: 0.0) / fulizaMax).toFloat()
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(cs.surfaceVariant)
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(used)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(4.dp))
                            .background(cs.error)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (owedFuliza) "${bal(availableFuliza ?: 0.0)} available · ${bal(fulizaMax)} limit"
                    else "Nothing used · ${bal(fulizaMax)} limit",
                    style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant
                )
            }
            mshwariBalance?.let { PanelRow(divider()) { RowLine("M-Shwari", bal(it)) } }
            mshwariLoan?.let { PanelRow(divider()) { RowLine("M-Shwari loan", bal(it), owed = true) } }
            lockSavings?.let { PanelRow(divider()) { RowLine("Lock savings", bal(it)) } }
        }
    }
}

@Composable
private fun PanelRow(divider: Boolean, content: @Composable ColumnScope.() -> Unit) {
    if (divider) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    Column(Modifier.padding(vertical = 12.dp), content = content)
}

@Composable
private fun RowLine(name: String, value: String, owed: Boolean = false) =
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(name, style = MaterialTheme.typography.bodyMedium)
        Text(
            value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
            color = if (owed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
    }

@Composable
internal fun Pill(onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .border(1.dp, cs.outlineVariant, RoundedCornerShape(50))
            .background(cs.surface)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
internal fun Svc(t: String) = Text(
    t,
    style = MaterialTheme.typography.labelMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant
)

@Composable
internal fun Strong(t: String) =
    Text(t, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
