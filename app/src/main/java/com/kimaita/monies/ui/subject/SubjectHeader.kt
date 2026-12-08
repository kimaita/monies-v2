package com.kimaita.monies.ui.subject

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimaita.monies.R
import com.kimaita.monies.models.Category
import com.kimaita.monies.services.GridDay
import com.kimaita.monies.services.ListEntry
import com.kimaita.monies.services.GridWeek
import com.kimaita.monies.ui.analytics.boldRuns
import com.kimaita.monies.ui.components.CategoryPickerPage
import com.kimaita.monies.ui.components.relativeDay
import kotlinx.coroutines.launch
import com.kimaita.monies.ui.util.formatAmount
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Name, number with a copy button, and the category chip that sets the category for all of the subject. */
@Composable
fun SubjectTitle(
    name: String,
    number: String,
    category: String?,
    categories: List<ListEntry>,
    onCategoryPick: (Category) -> Unit,
    onCategoryCreate: suspend (String) -> Category?,
    onCopyNumber: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 20.dp)) {
        Text(name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        if (number.isNotBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(number, style = MaterialTheme.typography.bodyMedium, color = muted)
                IconButton(onClick = onCopyNumber) {
                    Icon(painterResource(R.drawable.outline_copy), "Copy number", Modifier.size(16.dp), tint = muted)
                }
            }
        }
        CategoryChip(category, categories, onCategoryPick, onCategoryCreate, Modifier.padding(top = 8.dp))
    }
}

/** The category chip; tapping it opens the category picker in a sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryChip(
    current: String?,
    categories: List<ListEntry>,
    onPick: (Category) -> Unit,
    onCreate: suspend (String) -> Category?,
    modifier: Modifier,
) {
    var open by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(8.dp)
    val fg = if (current == null) cs.primary else cs.onSecondaryContainer
    Box(modifier) {
        Row(
            Modifier
                .clip(shape)
                .then(if (current == null) Modifier.border(1.dp, cs.primary, shape) else Modifier.background(cs.secondaryContainer))
                .clickable(onClickLabel = "Change category") { open = true }
                .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(painterResource(R.drawable.label), null, Modifier.size(16.dp), tint = fg)
            Text(current ?: "Add category", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = fg)
            Icon(painterResource(R.drawable.keyboard_arrow_right), null, Modifier.size(18.dp).rotate(90f), tint = fg)
        }
    }
    if (open) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val scope = rememberCoroutineScope()
        val close: (Category?) -> Unit = { picked ->
            scope.launch { sheetState.hide() }.invokeOnCompletion {
                open = false
                picked?.let(onPick)
            }
        }
        ModalBottomSheet(onDismissRequest = { open = false }, sheetState = sheetState) {
            CategoryPickerPage(
                entries = categories, current = current,
                onBack = { close(null) }, onPick = { close(it) }, onCreate = onCreate,
            )
        }
    }
}

/** One total beside the count; [sub] sits under the value (fees). */
data class TotalCell(val label: String, val value: String, val sub: String? = null)

/**
 * The count, large, with what is counted beside it and "since …" or the span ("Jan – Dec 2021") under it, so the
 * dates get a line of their own; then the totals, in one ruled row. [noun] names what is counted,
 * one and many. The count, each total and its fees shrink to fit their cell rather than wrap or lose digits.
 */
@Composable
fun SubjectTotals(count: Int, since: String, cells: List<TotalCell>, noun: Pair<String, String> = "payment" to "payments") {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    HorizontalDivider()
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Column(Modifier.weight(1.4f).padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row {
                Text(
                    formatAmount(count.toDouble()), Modifier.alignByBaseline(), maxLines = 1, softWrap = false,
                    style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold,
                    autoSize = TextAutoSize.StepBased(
                        minFontSize = 16.sp, maxFontSize = MaterialTheme.typography.headlineLarge.fontSize,
                    ),
                )
                Text(
                    if (count == 1) noun.first else noun.second,
                    Modifier.alignByBaseline().padding(start = 6.dp), maxLines = 1,
                    style = MaterialTheme.typography.labelMedium, color = muted,
                )
            }
            Text(since, style = MaterialTheme.typography.labelMedium, color = muted)
        }
        cells.forEach { c ->
            VerticalDivider(Modifier.fillMaxHeight())
            Column(Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(c.label, style = MaterialTheme.typography.labelMedium, color = muted)
                Text(
                    c.value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    maxLines = 1, softWrap = false,
                    autoSize = TextAutoSize.StepBased(
                        minFontSize = 12.sp, maxFontSize = MaterialTheme.typography.titleLarge.fontSize,
                    ),
                )
                c.sub?.let {
                    Text(
                        it, style = MaterialTheme.typography.labelMedium, color = muted,
                        maxLines = 1, softWrap = false,
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = 9.sp, maxFontSize = MaterialTheme.typography.labelMedium.fontSize,
                        ),
                    )
                }
            }
        }
    }
    HorizontalDivider()
}

/** The line on how often payments come, its `**` run bold; see [com.kimaita.monies.services.howOften]. */
@Composable
fun HowOften(text: String) {
    Text(
        boldRuns(text),
        Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
        style = MaterialTheme.typography.bodyLarge,
    )
}

/** 0 for none, then 1, 2, and 3 for three or more payments in a day. */
private fun level(count: Int) = count.coerceIn(0, 3)

private fun levelColor(level: Int, base: Color, empty: Color, surface: Color): Color = when (level) {
    0 -> empty
    1 -> base.copy(alpha = 0.4f).compositeOver(surface)
    2 -> base.copy(alpha = 0.7f).compositeOver(surface)
    else -> base
}

private val dayLetters = listOf("M", "", "W", "", "F", "", "")

/**
 * Payments by day, a column a week, newest on the right; the row scrolls back to the first week and
 * opens at the last payment, so a subject quiet for months doesn't open on empty weeks. A year
 * starts at a rule with the year in bold. [base] is the subject's colour: green in, red out, the
 * primary colour both ways. A tap on a day names it under the grid.
 */
@Composable
fun ActivityGrid(weeks: List<GridWeek>, base: Color, today: LocalDate) {
    val cs = MaterialTheme.colorScheme
    val muted = cs.onSurfaceVariant
    val empty = cs.surfaceVariant
    val cell = RoundedCornerShape(3.dp)
    var picked by remember { mutableStateOf<GridDay?>(null) }
    val lastWeek = remember(weeks) { weeks.indexOfFirst { w -> w.days.any { (it?.count ?: 0) > 0 } } }
    val rowState = rememberLazyListState(initialFirstVisibleItemIndex = (lastWeek - 2).coerceAtLeast(0))
    val rule = cs.outline
    Column(Modifier.fillMaxWidth().padding(top = 20.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("By day", style = MaterialTheme.typography.labelMedium, color = muted)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Less", style = MaterialTheme.typography.labelSmall, color = muted)
                (0..3).forEach {
                    Box(Modifier.size(10.dp).background(levelColor(it, base, empty, cs.surface), RoundedCornerShape(2.dp)))
                }
                Text("More", style = MaterialTheme.typography.labelSmall, color = muted)
            }
        }
        Row(Modifier.padding(start = 16.dp)) {
            Column(Modifier.width(14.dp).padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                dayLetters.forEach {
                    Text(it, Modifier.height(12.dp), fontSize = 9.sp, lineHeight = 12.sp, color = muted)
                }
            }
            Spacer(Modifier.width(2.dp))
            LazyRow(
                state = rowState,
                reverseLayout = true,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = PaddingValues(end = 16.dp),
            ) {
                items(weeks, key = { it.days.first()?.date ?: it.hashCode() }) { week ->
                    Column(
                        Modifier
                            .width(12.dp)
                            .then(
                                if (week.newYear) Modifier.drawBehind {
                                    val x = -1.dp.toPx()
                                    drawLine(rule, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
                                } else Modifier
                            ),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Box(Modifier.height(16.dp)) {
                            week.label?.let {
                                Text(
                                    it, Modifier.wrapContentWidth(Alignment.Start, unbounded = true).padding(start = if (week.newYear) 2.dp else 0.dp),
                                    fontSize = 10.sp, lineHeight = 16.sp, softWrap = false, maxLines = 1,
                                    color = if (week.newYear) cs.onSurface else muted,
                                    fontWeight = if (week.newYear) FontWeight.Bold else null,
                                )
                            }
                        }
                        week.days.forEach { d ->
                            if (d == null) Spacer(Modifier.size(12.dp))
                            else Box(
                                Modifier
                                    .size(12.dp)
                                    .clip(cell)
                                    .background(levelColor(level(d.count), base, empty, cs.surface))
                                    .then(
                                        when {
                                            picked?.date == d.date -> Modifier.border(2.dp, cs.onSurface, cell)
                                            d.date == today -> Modifier.border(1.5.dp, cs.onSurface, cell)
                                            else -> Modifier
                                        }
                                    )
                                    .clickable { picked = d }
                                    .semantics { contentDescription = dayNote(d) }
                            )
                        }
                    }
                }
            }
        }
        Text(
            picked?.let(::dayNote) ?: "Tap a day",
            Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            style = MaterialTheme.typography.labelMedium, color = muted,
        )
    }
}

/** "Thursday · 2 payments · 1,240", or "… · none". */
private fun dayNote(d: GridDay): String =
    relativeDay(d.date) + " · " +
            if (d.count == 0) "none" else "${d.count} ${if (d.count == 1) "payment" else "payments"} · ${formatAmount(d.total)}"

private val monthFmt = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH)
private val monthYearFmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

/** A full-width band opening a month of the list, with the month's total on the right. */
@Composable
fun MonthBand(month: YearMonth, summary: String?) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics { heading() },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            month.format(if (month.year == LocalDate.now().year) monthFmt else monthYearFmt),
            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
        )
        summary?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
