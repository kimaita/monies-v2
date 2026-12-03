package com.kimaita.monies.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.kimaita.monies.data.AccountsRepository
import com.kimaita.monies.data.SettingsRepository
import com.kimaita.monies.ui.theme.TabularFigures
import com.kimaita.monies.ui.util.formatAmount
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The app-wide account choice, for the picker in each tab's app bar. */
@HiltViewModel
class AccountPickerViewModel @Inject constructor(
    private val repository: AccountsRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {
    /** A line for the menu: its [name], the SIM icon's [tag] and latest [balance], if known. */
    data class Line(val id: Int, val name: String, val tag: String, val balance: Double?)

    data class State(val lines: List<Line>, val selected: Int?, val hideBalances: Boolean)

    val state: StateFlow<State?> = combine(
        repository.getAccountBalances(),
        repository.getLineTags(),
        repository.selectedAccount,
        settingsRepository.hideBalances,
    ) { lines, tags, selected, hide ->
        State(lines.map { Line(it.accountId, it.name, tags[it.accountId] ?: "", it.balance) }, selected, hide)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun select(id: Int?) {
        viewModelScope.launch { repository.setSelectedAccount(id) }
    }
}

private const val HIDDEN = "••••"

/**
 * A SIM-card button for the selected line, with a menu to change it. Hidden with fewer than two
 * lines.
 */
@Composable
fun AccountPicker(vm: AccountPickerViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val s = state ?: return
    if (s.lines.size < 2) return
    var open by remember { mutableStateOf(false) }
    val current = s.lines.firstOrNull { it.id == s.selected }
    val total = s.lines.sumOf { it.balance ?: 0.0 }
    Box {
        IconButton(onClick = { open = true }) {
            SimGlyph(
                tag = current?.tag,
                under = MaterialTheme.colorScheme.surface,
                description = current?.let { "Line: ${it.name}" } ?: "All accounts",
            )
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.widthIn(min = 220.dp),
        ) {
            (listOf<AccountPickerViewModel.Line?>(null) + s.lines).forEach { line ->
                val selected = line?.id == current?.id
                val colors = MaterialTheme.colorScheme
                val onRow = if (selected) colors.onSecondaryContainer else colors.onSurface
                val amount = if (line == null) total else line.balance
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                line?.name ?: "All accounts",
                                Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                when {
                                    amount == null -> ""
                                    s.hideBalances -> HIDDEN
                                    else -> formatAmount(amount)
                                },
                                Modifier.padding(start = 12.dp),
                                color = onRow.copy(alpha = 0.7f),
                                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = TabularFigures),
                                maxLines = 1,
                            )
                        }
                    },
                    onClick = { open = false; if (!selected) vm.select(line?.id) },
                    modifier = if (selected) Modifier.background(colors.secondaryContainer) else Modifier,
                    leadingIcon = {
                        SimGlyph(
                            tag = line?.tag,
                            under = if (selected) colors.secondaryContainer else colors.surfaceContainer,
                            description = null,
                        )
                    },
                    colors = MenuDefaults.itemColors(textColor = onRow, leadingIconColor = onRow),
                )
            }
        }
    }
}

private const val SIM_PATH = "M8.5 3h6.8L19 6.7V19a2 2 0 0 1-2 2H8.5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z"

private val simPath: Path by lazy { PathParser().parsePathString(SIM_PATH).toPath() }

/**
 * A 26 dp SIM card, drawn on the mock's 24-unit grid. A null [tag] is two SIMs for all lines: the
 * back one faint, the front one filled with [under] (the surface behind the icon) to hide the overlap,
 * with a chip. A [tag] is one SIM filled with the primary container and the tag centred in bold.
 * The tag's size is fixed in dp, so the system font scale never makes it outgrow the card.
 */
@Composable
private fun SimGlyph(tag: String?, under: Color, description: String?) {
    val measurer = rememberTextMeasurer()
    val ink = LocalContentColor.current
    val colors = MaterialTheme.colorScheme
    val font = MaterialTheme.typography.labelSmall
    val base = if (description == null) Modifier else Modifier.semantics { contentDescription = description }
    Canvas(base.size(26.dp)) {
        val unit = size.width / 24f
        withTransform({ scale(unit, unit, Offset.Zero) }) {
            if (tag == null) drawAllLines(ink, under) else drawOneLine(colors.primaryContainer, colors.onPrimaryContainer)
        }
        if (tag != null) {
            val tagUnits = if (tag.length > 1) 7.2f else 9.5f
            val text = measurer.measure(
                tag,
                font.merge(TextStyle(fontSize = (tagUnits * unit).toSp(), fontWeight = FontWeight.Bold, color = colors.onPrimaryContainer)),
            )
            drawText(
                text,
                topLeft = Offset(
                    12.75f * unit - text.size.width / 2f,
                    (12.4f + tagUnits * 0.36f) * unit - text.firstBaseline,
                ),
            )
        }
    }
}

private fun DrawScope.drawAllLines(ink: Color, under: Color) {
    val stroke = Stroke(1.6f, join = StrokeJoin.Round)
    translate(-3.2f, 1.6f) { drawPath(simPath, ink.copy(alpha = 0.55f), style = stroke) }
    translate(1.3f, -0.6f) {
        drawPath(simPath, under)
        drawPath(simPath, ink, style = stroke)
        val chip = Stroke(1.2f, join = StrokeJoin.Round)
        drawRoundRect(ink, Offset(9.6f, 10f), Size(6.3f, 7.2f), CornerRadius(1.2f), style = chip)
        drawLine(ink, Offset(9.6f, 13.6f), Offset(15.9f, 13.6f), chip.width)
        drawLine(ink, Offset(12.75f, 10f), Offset(12.75f, 17.2f), chip.width)
    }
}

private fun DrawScope.drawOneLine(fill: Color, ink: Color) {
    drawPath(simPath, fill)
    drawPath(simPath, ink, style = Stroke(1.5f, join = StrokeJoin.Round))
}
