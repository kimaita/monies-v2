package com.kimaita.monies.services

import com.kimaita.monies.data.dao.dtos.IdCount
import com.kimaita.monies.data.database.models.Category
import com.kimaita.monies.data.database.models.TransactionType

/**
 * One row of a type or category list: the ids it stands for (a type shared by several ids is one
 * row), its name, how many transactions have it, and for a type which way the money goes.
 */
data class ListEntry(val ids: List<Int>, val label: String, val count: Int, val inc: Boolean? = null)

/** Every type and category, with counts; [shown] picks what a list offers. */
data class FilterEntries(val types: List<ListEntry> = emptyList(), val categories: List<ListEntry> = emptyList())

/** A heading ("Money out") over some rows; null for one unheaded list. */
data class ListSection(val heading: String?, val entries: List<ListEntry>)

/** What the category picker lists: the most used, then every category, plus the name a New row would add. */
data class CategoryPickerRows(val suggested: List<ListEntry>, val all: List<ListEntry>, val newName: String?)

private const val SUGGESTED = 3

/** Types by display name, so two "Airtime" types are one row; [counts] is by type id. */
fun typeEntries(types: List<TransactionType>, counts: List<IdCount>): List<ListEntry> {
    val byId = counts.associate { it.id to it.count }
    val inc = types.associate { it.id to it.isInc }
    return typeGroups(types).map { g -> ListEntry(g.ids, g.label, g.ids.sumOf { byId[it] ?: 0 }, inc[g.ids.first()]) }
}

/** One entry per category; [counts] is by category id. */
fun categoryEntries(categories: List<Category>, counts: List<IdCount>): List<ListEntry> {
    val byId = counts.associate { it.id to it.count }
    return categories.map { ListEntry(listOf(it.id), it.name, byId[it.id] ?: 0) }
}

/** Every id of the entry is selected. */
fun ListEntry.isSelected(selected: Set<Int>): Boolean = ids.isNotEmpty() && selected.containsAll(ids)

/** Selects all of the entry's ids, or deselects them when they are all selected already. */
fun Set<Int>.toggleEntry(entry: ListEntry): Set<Int> =
    if (entry.isSelected(this)) this - entry.ids.toSet() else this + entry.ids

/**
 * The entries a list offers: those with transactions, going the way [nature] says (any way when
 * null). One with a selected id stays even at zero, so it can be unticked.
 */
fun List<ListEntry>.shown(selected: Set<Int>, nature: Boolean? = null): List<ListEntry> = filter {
    (it.count > 0 || it.ids.any { id -> id in selected }) && (nature == null || it.inc == null || it.inc == nature)
}

/** "Any" when nothing is picked, else the picked names A–Z: "A, B", or "A, B +N" past two. */
fun selectionSummary(entries: List<ListEntry>, selected: Set<Int>): String {
    val names = entries.filter { it.isSelected(selected) }.map { it.label }.sortedWith(String.CASE_INSENSITIVE_ORDER)
    return when {
        names.isEmpty() -> "Any"
        names.size <= 2 -> names.joinToString(", ")
        else -> "${names[0]}, ${names[1]} +${names.size - 2}"
    }
}

private fun List<ListEntry>.matching(query: String): List<ListEntry> =
    filter { it.label.contains(query.trim(), ignoreCase = true) }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })

/** The rows of a list page: those matching [query], A–Z, under "Money out" and "Money in" when [splitByDirection]. */
fun listSections(entries: List<ListEntry>, query: String, splitByDirection: Boolean): List<ListSection> {
    val hit = entries.matching(query)
    val sections = if (splitByDirection) {
        listOf(ListSection("Money out", hit.filter { it.inc != true }), ListSection("Money in", hit.filter { it.inc == true }))
    } else {
        listOf(ListSection(null, hit))
    }
    return sections.filter { it.entries.isNotEmpty() }
}

/**
 * The category picker's rows. With no [query]: the three most used categories (those with
 * transactions), then all A–Z. With one: the matches A–Z, and [CategoryPickerRows.newName] is the
 * trimmed text when no category has exactly that name, ignoring case.
 */
fun categoryPickerRows(entries: List<ListEntry>, query: String): CategoryPickerRows {
    val q = query.trim()
    if (q.isEmpty()) {
        val used = entries.filter { it.count > 0 }
            .sortedWith(compareByDescending<ListEntry> { it.count }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.label })
        return CategoryPickerRows(used.take(SUGGESTED), entries.matching(""), null)
    }
    return CategoryPickerRows(emptyList(), entries.matching(q), q.takeIf { entries.none { e -> e.label.equals(it, ignoreCase = true) } })
}

/** [selected] type ids without those that go the other way from [nature]; unchanged when it is null. */
fun typeIdsFor(nature: Boolean?, selected: Collection<Int>, types: List<ListEntry>): List<Int> =
    if (nature == null) selected.toList()
    else selected.filter { id -> types.firstOrNull { id in it.ids }?.inc.let { it == null || it == nature } }
