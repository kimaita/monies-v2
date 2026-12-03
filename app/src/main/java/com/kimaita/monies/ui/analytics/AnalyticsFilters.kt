package com.kimaita.monies.ui.analytics

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kimaita.monies.R
import com.kimaita.monies.services.selectionSummary
import com.kimaita.monies.services.shown
import com.kimaita.monies.services.toggleEntry
import com.kimaita.monies.ui.charts.*
import com.kimaita.monies.ui.components.FilterList
import com.kimaita.monies.ui.components.FilterListPage
import com.kimaita.monies.ui.components.FilterListRow
import com.kimaita.monies.ui.components.Segmented

private val natureOptions: List<Pair<String, Boolean?>> =
    listOf("All" to null, "Money in" to true, "Money out" to false)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun FiltersSheet(vm: AnalyticsViewModel, onDismiss: () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val filters by vm.filters.collectAsStateWithLifecycle()
    val entries by vm.filterEntries.collectAsStateWithLifecycle()
    val query by vm.subjectQuery.collectAsStateWithLifecycle()
    val results by vm.subjectResults.collectAsStateWithLifecycle()
    val chosen by vm.selectedSubjects.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf<FilterList?>(null) }
    BackHandler(enabled = page != null) { page = null }
    val pickedTypes = filters.typeFilters.toSet()
    val pickedCategories = filters.categoryFilters.toSet()

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        when (page) {
            FilterList.TYPE -> FilterListPage(
                list = FilterList.TYPE,
                entries = entries.types.shown(pickedTypes, filters.natureFilter),
                selected = pickedTypes,
                splitByDirection = filters.natureFilter == null,
                onToggle = { vm.setTypeFilters(pickedTypes.toggleEntry(it).toList()) },
                onClear = { vm.setTypeFilters(emptyList()) },
                onBack = { page = null },
                footer = { DoneFooter(onDismiss) },
            )

            FilterList.CATEGORY -> FilterListPage(
                list = FilterList.CATEGORY,
                entries = entries.categories.shown(pickedCategories),
                selected = pickedCategories,
                splitByDirection = false,
                onToggle = { vm.setCategoryFilters(pickedCategories.toggleEntry(it).toList()) },
                onClear = { vm.setCategoryFilters(emptyList()) },
                onBack = { page = null },
                footer = { DoneFooter(onDismiss) },
            )

            null -> Column(Modifier.fillMaxWidth().imePadding()) {
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        "Filters",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )

                    Text("Direction", style = MaterialTheme.typography.labelLarge)
                    Segmented(natureOptions, filters.natureFilter, vm::setNature)

                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        FilterListRow("Type", selectionSummary(entries.types, pickedTypes)) { page = FilterList.TYPE }
                        FilterListRow("Category", selectionSummary(entries.categories, pickedCategories)) { page = FilterList.CATEGORY }
                    }

                    Text("Subjects", style = MaterialTheme.typography.labelLarge)
                    if (chosen.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        chosen.forEach { ref ->
                            InputChip(
                                selected = true,
                                onClick = { vm.removeSubject(ref) },
                                label = { Text(ref.name) },
                                trailingIcon = {
                                    Icon(
                                        painterResource(R.drawable.close_small_24dp),
                                        null,
                                        Modifier.size(16.dp)
                                    )
                                },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = query, onValueChange = vm::setSubjectQuery,
                        placeholder = { Text("Search subjects") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions.Default,
                    )
                    if (results.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        results.take(12).forEach { ref ->
                            val on = chosen.any { it.id == ref.id }
                            FilterChip(
                                selected = on,
                                onClick = { if (on) vm.removeSubject(ref) else vm.addSubject(ref) },
                                label = { Text(ref.name) },
                            )
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = vm::clearFilters,
                        modifier = Modifier.weight(1f)
                    ) { Text("Clear") }
                    Button(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Done") }
                }
            }
        }
    }
}

@Composable
private fun DoneFooter(onDone: () -> Unit) {
    Button(
        onClick = onDone,
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp),
    ) { Text("Done") }
}
