package com.kimaita.monies.ui.transactions

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.Layout
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kimaita.monies.R
import com.kimaita.monies.data.database.models.Category
import com.kimaita.monies.data.database.models.TransactionType
import com.kimaita.monies.models.TraceStart
import com.kimaita.monies.models.TransactionFilters
import com.kimaita.monies.services.FilterEntries
import com.kimaita.monies.services.ListEntry
import com.kimaita.monies.services.TypeGroup
import com.kimaita.monies.services.selectionSummary
import com.kimaita.monies.services.shown
import com.kimaita.monies.services.toggleEntry
import com.kimaita.monies.ui.components.FilterList
import com.kimaita.monies.ui.components.FilterListPage
import com.kimaita.monies.ui.components.FilterListRow
import com.kimaita.monies.ui.theme.AppTheme
import com.kimaita.monies.ui.util.formatDayTime

/** The applied filters as removable chips, on at most two lines; see [ChipLines]. */
@Composable
fun ActiveFiltersGroup(
    filters: TransactionFilters,
    categoryMap: Map<Int, Category>,
    typeGroups: List<TypeGroup>,
    onRemoveFilter: (TransactionFilters) -> Unit
) {
    ChipLines {
        if (filters.natureFilter != null) {
            InputChip(
                selected = true,
                onClick = { onRemoveFilter(filters.copy(natureFilter = null)) },
                label = { Text(if (filters.natureFilter) "Incoming" else "Outgoing") },
                trailingIcon = {
                    Icon(
                        painterResource(R.drawable.close_small_24dp), null, Modifier.size(18.dp)
                    )
                })
        }
        typeGroups.filter { g -> g.ids.any { it in filters.typeFilters } }.forEach { group ->
            InputChip(
                selected = true,
                onClick = { onRemoveFilter(filters.copy(typeFilters = filters.typeFilters - group.ids.toSet())) },
                label = { Text(group.label) },
                trailingIcon = {
                    Icon(
                        painterResource(R.drawable.close_small_24dp), null, Modifier.size(18.dp)
                    )
                })
        }
        filters.categoryFilters.forEach { catId ->
            val catName = categoryMap[catId]?.name ?: "Category"
            InputChip(
                selected = true,
                onClick = { onRemoveFilter(filters.copy(categoryFilters = filters.categoryFilters - catId)) },
                label = { Text(catName) },
                trailingIcon = {
                    Icon(
                        painterResource(R.drawable.close_small_24dp), null, Modifier.size(18.dp)
                    )
                })
        }
    }
}

/**
 * Chips on one line when they fit the width, otherwise on two lines split where the longer line is
 * shortest; the lines scroll sideways together when that is still wider than the screen.
 */
@Composable
private fun ChipLines(content: @Composable () -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
    Layout(content, Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp)) { measurables, _ ->
        val room = maxWidth.roundToPx() - 32.dp.roundToPx()
        val gap = 8.dp.roundToPx()
        val chips = measurables.map { it.measure(Constraints()) }
        fun width(from: Int, to: Int) = (from until to).sumOf { chips[it].width } + gap * (to - from - 1).coerceAtLeast(0)
        val n = chips.size
        val split = if (n < 2 || width(0, n) <= room) n else (1 until n).minBy { maxOf(width(0, it), width(it, n)) }
        val lines = listOf(0 until split, split until n).filterNot { it.isEmpty() }
        layout(lines.maxOfOrNull { width(it.first, it.last + 1) } ?: 0, lines.sumOf { l -> l.maxOf { chips[it].height } }) {
            var y = 0
            for (line in lines) {
                var x = 0
                for (i in line) {
                    chips[i].placeRelative(x, y)
                    x += chips[i].width + gap
                }
                y += line.maxOf { chips[it].height }
            }
        }
    }
}

@Composable
fun FilterBottomSheetContent(
    filters: TransactionFilters,
    transactionTypes: List<TransactionType>,
    entries: FilterEntries,
    onApply: () -> Unit,
    onCancel: () -> Unit,
    onFilterChange: (TransactionFilters) -> Unit
) {

    val scrollState = rememberScrollState()
    var pickingStart by remember { mutableStateOf(false) }
    var page by rememberSaveable { mutableStateOf<FilterList?>(null) }
    BackHandler(enabled = page != null) { page = null }
    val pickedTypes = filters.typeFilters.toSet()
    val pickedCategories = filters.categoryFilters.toSet()

    if (pickingStart) {
        TraceStartDialog(
            initial = filters.since?.time,
            onDismiss = { pickingStart = false },
            onPick = {
                pickingStart = false
                onFilterChange(filters.copy(since = TraceStart(it)))
            })
    }

    val footer: @Composable () -> Unit = {
        HorizontalDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.End
        ) {
            Button(onClick = onCancel) { Text("CANCEL") }
            Spacer(modifier = Modifier.width(8.dp))
            Button(onClick = onApply) { Text("APPLY") }
        }
    }

    when (page) {
        FilterList.TYPE -> FilterListPage(
            list = FilterList.TYPE,
            entries = entries.types.shown(pickedTypes, filters.natureFilter),
            selected = pickedTypes,
            splitByDirection = filters.natureFilter == null,
            onToggle = { onFilterChange(filters.copy(typeFilters = pickedTypes.toggleEntry(it).toList())) },
            onClear = { onFilterChange(filters.copy(typeFilters = emptyList())) },
            onBack = { page = null },
            footer = footer,
        )

        FilterList.CATEGORY -> FilterListPage(
            list = FilterList.CATEGORY,
            entries = entries.categories.shown(pickedCategories),
            selected = pickedCategories,
            splitByDirection = false,
            onToggle = { onFilterChange(filters.copy(categoryFilters = pickedCategories.toggleEntry(it).toList())) },
            onClear = { onFilterChange(filters.copy(categoryFilters = emptyList())) },
            onBack = { page = null },
            footer = footer,
        )

        null -> Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(scrollState)
                    .padding(16.dp)
            ) {
                Text("SINCE", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    val since = filters.since
                    FilterChip(
                        selected = since != null,
                        onClick = { pickingStart = true },
                        leadingIcon = {
                            Icon(painterResource(R.drawable.date_range), null, Modifier.size(FilterChipDefaults.IconSize))
                        },
                        label = {
                            Text(
                                when {
                                    since == null -> "Any time"
                                    since.afterId != null -> "Just after ${formatDayTime(since.time)}"
                                    else -> formatDayTime(since.time)
                                }
                            )
                        })
                    if (since != null) {
                        TextButton(onClick = { onFilterChange(filters.copy(since = null)) }) { Text("Clear") }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text("DIRECTION", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = filters.natureFilter == true,
                        onClick = {
                            onFilterChange(
                                filters.withNature(if (filters.natureFilter == true) null else true, transactionTypes)
                            )
                        },
                        label = { Text("Incoming") })
                    FilterChip(
                        selected = filters.natureFilter == false,
                        onClick = {
                            onFilterChange(
                                filters.withNature(if (filters.natureFilter == false) null else false, transactionTypes)
                            )
                        },
                        label = { Text("Outgoing") })
                }
                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                FilterListRow("Type", selectionSummary(entries.types, pickedTypes)) { page = FilterList.TYPE }
                FilterListRow("Category", selectionSummary(entries.categories, pickedCategories)) { page = FilterList.CATEGORY }
            }
            footer()
        }
    }
}

/** The types to offer for a direction: all of them when [nature] is null, else those going that way. */
internal fun typesFor(nature: Boolean?, types: List<TransactionType>): List<TransactionType> =
    if (nature == null) types else types.filter { it.isInc == nature }

/** These filters with a new direction; selected types that go the other way are dropped. */
internal fun TransactionFilters.withNature(
    nature: Boolean?, types: List<TransactionType>
): TransactionFilters {
    if (nature == null) return copy(natureFilter = null)
    val allowed = typesFor(nature, types).map { it.id }.toSet()
    return copy(natureFilter = nature, typeFilters = typeFilters.filter { it in allowed })
}

@Preview(showBackground = true)
@Composable
fun FilterBottomSheetContentPreview() {
    AppTheme {
        FilterBottomSheetContent(
            filters = TransactionFilters(), transactionTypes = listOf(
                TransactionType(
                    name = "Sent", pattern = "", isInc = false
                ), TransactionType(
                    name = "Received", pattern = "", isInc = true
                ), TransactionType(
                    name = "Paybill", pattern = "", isInc = false
                ), TransactionType(
                    name = "Airtime", pattern = "", isInc = false
                )
            ), entries = FilterEntries(
                categories = listOf(
                    ListEntry(listOf(1), "Groceries", 12), ListEntry(listOf(2), "Transport", 5), ListEntry(listOf(3), "Rent", 1)
                )
            ), onApply = {}, onCancel = {}, onFilterChange = {})
    }
}
