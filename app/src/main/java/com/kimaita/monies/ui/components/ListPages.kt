package com.kimaita.monies.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimaita.monies.R
import com.kimaita.monies.models.Category
import com.kimaita.monies.services.ListEntry
import com.kimaita.monies.services.categoryPickerRows
import com.kimaita.monies.services.isSelected
import com.kimaita.monies.services.listSections
import kotlinx.coroutines.launch

/** The two lists a filter sheet opens as pages. */
enum class FilterList(val title: String) { TYPE("Type"), CATEGORY("Category") }

/** A filter's row: [label], what is picked in muted text, and a chevron. A divider closes it; callers put one above the first. */
@Composable
fun FilterListRow(label: String, summary: String, onClick: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClickLabel = "Pick $label", onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.padding(end = 12.dp), style = MaterialTheme.typography.bodyLarge)
        Text(
            summary, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = muted,
            textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Icon(painterResource(R.drawable.keyboard_arrow_right), null, Modifier.padding(start = 4.dp).size(20.dp), tint = muted)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** The page's fixed top: back, [title], [onClear] as "Clear" when given, then the search field. */
@Composable
private fun ListPageTop(title: String, query: String, onQuery: (String) -> Unit, onBack: () -> Unit, onClear: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 4.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(painterResource(R.drawable.outline_arrow_back_24), "Back") }
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (onClear != null) TextButton(onClick = onClear) { Text("Clear") }
    }
    OutlinedTextField(
        value = query, onValueChange = onQuery, singleLine = true,
        placeholder = { Text("Search") },
        leadingIcon = { Icon(painterResource(R.drawable.search), null) },
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun SectionLabel(text: String) = Text(
    text, Modifier.padding(start = 4.dp, top = 14.dp, bottom = 2.dp),
    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
)

/**
 * A sheet's page listing [entries] as a checklist with their counts, A–Z, and a search. The
 * header and search stay put while the list scrolls; [footer] is pinned under it. Types go under
 * "Money out" and "Money in" when [splitByDirection].
 */
@Composable
fun FilterListPage(
    list: FilterList,
    entries: List<ListEntry>,
    selected: Set<Int>,
    splitByDirection: Boolean,
    onToggle: (ListEntry) -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit,
    footer: @Composable () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val sections = listSections(entries, query, splitByDirection)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth().fillMaxHeight().imePadding()) {
        ListPageTop(list.title, query, { query = it }, onBack, onClear.takeIf { selected.isNotEmpty() })
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp)) {
            sections.forEach { section ->
                section.heading?.let { item(key = "h-$it") { SectionLabel(it) } }
                items(section.entries, key = { "${section.heading}-${it.ids.first()}" }) { entry ->
                    val on = entry.isSelected(selected)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .toggleable(value = on, role = Role.Checkbox) { onToggle(entry) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Checkbox(checked = on, onCheckedChange = null)
                        Text(
                            entry.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        Text(entry.count.toString(), style = MaterialTheme.typography.labelMedium, color = muted)
                    }
                }
            }
            if (sections.isEmpty()) item { Text("No match", Modifier.padding(horizontal = 4.dp, vertical = 24.dp), style = MaterialTheme.typography.bodyMedium, color = muted) }
        }
        footer()
    }
}

/**
 * The category picker page, for a sheet: back, "Category", a search, then "Suggested" (the most
 * used) and "All", or the matches while searching, and a last row that opens a dialog to add one.
 * [current] gets a check. [onCreate] adds the category (or finds the one of that name) and returns
 * it, and it is then picked like any other.
 */
@Composable
fun CategoryPickerPage(
    entries: List<ListEntry>,
    current: String?,
    onBack: () -> Unit,
    onPick: (Category) -> Unit,
    onCreate: suspend (String) -> Category?,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val rows = categoryPickerRows(entries, query)
    val primary = MaterialTheme.colorScheme.primary

    if (adding) {
        TextDialog(
            title = "New category", initial = rows.newName.orEmpty(), label = "Name",
            requireText = true, confirmLabel = "Add",
            onDismiss = { adding = false },
            onConfirm = { name ->
                adding = false
                scope.launch { onCreate(name)?.let(onPick) }
            },
        )
    }

    Column(Modifier.fillMaxWidth().fillMaxHeight().imePadding()) {
        ListPageTop("Category", query, { query = it }, onBack, null)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp)) {
            if (rows.suggested.isNotEmpty()) {
                item(key = "sh") { SectionLabel("Suggested") }
                items(rows.suggested, key = { "s-${it.ids.first()}" }) { CategoryRow(it, current, onPick) }
                item(key = "ah") { SectionLabel("All") }
            }
            items(rows.all, key = { "a-${it.ids.first()}" }) { CategoryRow(it, current, onPick) }
            item(key = "new") {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { adding = true },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Icon(painterResource(R.drawable.add_24), null, Modifier.padding(start = 4.dp), tint = primary)
                    Text(
                        rows.newName?.let { "New “$it”" } ?: "New category", style = MaterialTheme.typography.bodyLarge,
                        color = primary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryRow(entry: ListEntry, current: String?, onPick: (Category) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onPick(Category(entry.ids.first(), entry.label)) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            entry.label, Modifier.weight(1f).padding(horizontal = 4.dp), style = MaterialTheme.typography.bodyLarge,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (entry.label.equals(current, ignoreCase = true)) {
            Icon(painterResource(R.drawable.check_24px), "Current", Modifier.padding(end = 4.dp), tint = MaterialTheme.colorScheme.primary)
        }
    }
}
