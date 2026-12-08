package com.kimaita.monies.ui.subject

import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import com.kimaita.monies.data.dao.dtos.KeyCount
import com.kimaita.monies.services.RailIndex
import com.kimaita.monies.ui.components.ListRail
import com.kimaita.monies.ui.components.ROW_HEIGHT
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.paging.PagingData
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.kimaita.monies.R
import com.kimaita.monies.data.dao.dtos.ActivityCell
import com.kimaita.monies.data.dao.dtos.SubjectDay
import com.kimaita.monies.data.dao.dtos.AccountKind
import com.kimaita.monies.data.dao.dtos.SubjectStats
import com.kimaita.monies.models.Category
import com.kimaita.monies.models.SortOrder
import com.kimaita.monies.models.Subject
import com.kimaita.monies.models.Transaction
import com.kimaita.monies.models.TransactionFilters
import com.kimaita.monies.models.TransactionType
import com.kimaita.monies.models.export.NamedRef
import com.kimaita.monies.services.ListEntry
import com.kimaita.monies.services.activityWeeks
import com.kimaita.monies.services.countSpan
import com.kimaita.monies.services.isDormant
import com.kimaita.monies.services.howOften
import com.kimaita.monies.services.monthSummary
import com.kimaita.monies.services.monthTotals
import com.kimaita.monies.ui.components.Segmented
import com.kimaita.monies.ui.components.SortMenu
import com.kimaita.monies.ui.components.TextDialog
import com.kimaita.monies.ui.components.TransactionListItem
import com.kimaita.monies.ui.navigateSingleTop
import com.kimaita.monies.ui.theme.AppTheme
import com.kimaita.monies.ui.theme.MoniesTheme
import com.kimaita.monies.ui.transactions.dayLabel
import com.kimaita.monies.ui.transactions.traceRoute
import com.kimaita.monies.ui.util.copyToClipboard
import com.kimaita.monies.ui.util.formatAmount
import kotlinx.coroutines.flow.flowOf
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import com.kimaita.monies.ui.util.NEGLIGIBLE

/** The grid shows for subjects with more than this many payments; below it a grid is mostly empty squares. */
private const val GRID_AFTER = 10

@Composable
fun SubjectScreen(
    modifier: Modifier = Modifier,
    navController: NavController,
    viewModel: SubjectViewModel = hiltViewModel()
) {
    val transactions = viewModel.subjectTransactions.collectAsLazyPagingItems()
    val subject by viewModel.subjectDetails.collectAsStateWithLifecycle()
    val stats by viewModel.subjectStats.collectAsStateWithLifecycle()
    val categoryName by viewModel.categoryName.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val days by viewModel.days.collectAsStateWithLifecycle()
    val timeOfDay by viewModel.timeOfDay.collectAsStateWithLifecycle()
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val listGroups by viewModel.listGroups.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var dialog by remember { mutableStateOf(SubjectDialog.None) }
    var target by remember { mutableStateOf<NamedRef<Long>?>(null) }

    when (dialog) {
        SubjectDialog.Rename -> {
            TextDialog(
                title = "Rename", initial = subject?.name ?: "", requireText = true,
                onDismiss = { dialog = SubjectDialog.None },
                onConfirm = { viewModel.rename(it); dialog = SubjectDialog.None },
            )
        }

        SubjectDialog.Pick -> {
            val query by viewModel.subjectQuery.collectAsStateWithLifecycle()
            val results by viewModel.subjectResults.collectAsStateWithLifecycle()
            AlertDialog(
                onDismissRequest = { dialog = SubjectDialog.None },
                title = { Text("Merge into…") },
                text = {
                    Column {
                        OutlinedTextField(
                            value = query, onValueChange = viewModel::setSubjectQuery, singleLine = true,
                            placeholder = { Text("Search subjects…") },
                        )
                        LazyColumn(Modifier.heightIn(max = 280.dp)) {
                            items(results.take(10), key = { it.id }) { ref ->
                                Text(
                                    ref.name,
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { target = ref; dialog = SubjectDialog.Confirm }
                                        .padding(vertical = 12.dp),
                                )
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { dialog = SubjectDialog.None }) { Text("Cancel") } },
            )
        }

        SubjectDialog.Confirm -> target?.let { t ->
            AlertDialog(
                onDismissRequest = { dialog = SubjectDialog.None },
                title = { Text("Merge into ${t.name}?") },
                text = {
                    Text("All transactions of ${subject?.name.orEmpty()} move to ${t.name}, and new messages from it will go there too.")
                },
                confirmButton = {
                    TextButton(onClick = {
                        dialog = SubjectDialog.None
                        viewModel.mergeInto(t) { navController.navigateUp() }
                    }) { Text("Merge") }
                },
                dismissButton = { TextButton(onClick = { dialog = SubjectDialog.None }) { Text("Cancel") } },
            )
        }

        SubjectDialog.None -> Unit
    }

    val number = subject?.number.orEmpty()
    SubjectScreenContent(
        modifier = modifier,
        transactions = transactions,
        filters = filters,
        name = subject?.name ?: "",
        number = number,
        category = categoryName,
        categories = categories,
        stats = stats,
        days = days,
        timeOfDay = timeOfDay,
        listGroups = listGroups,
        onBackClick = { navController.navigateUp() },
        onSortOrderChange = viewModel::setSortOrder,
        onDirectionChange = viewModel::setDirection,
        onCategoryPick = viewModel::setCategory,
        onCategoryCreate = viewModel::createCategory,
        onCopyNumber = { copyToClipboard(context, "Number", number) },
        onRenameClick = { dialog = SubjectDialog.Rename },
        onMergeClick = { viewModel.setSubjectQuery(""); dialog = SubjectDialog.Pick },
        onTraceFrom = { t -> traceRoute(t)?.let { navController.navigateSingleTop(it) } },
    )
}

private enum class SubjectDialog { None, Rename, Pick, Confirm }

/**
 * One subject: its name and category, the count and totals, how often payments come, a day grid
 * when there are more than [GRID_AFTER], then the transactions by month. With money both ways a
 * switch narrows the list to Sent or Received.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubjectScreenContent(
    modifier: Modifier = Modifier,
    transactions: LazyPagingItems<Transaction>,
    filters: TransactionFilters,
    name: String,
    number: String,
    category: String?,
    categories: List<ListEntry>,
    stats: SubjectStats,
    days: List<SubjectDay>?,
    timeOfDay: List<ActivityCell>,
    /** The rows by month or amount band, for the scrollbar; see [SubjectViewModel.listGroups]. */
    listGroups: List<KeyCount> = emptyList(),
    onBackClick: () -> Unit,
    onSortOrderChange: (SortOrder) -> Unit,
    onDirectionChange: (Boolean?) -> Unit = {},
    onCategoryPick: (Category) -> Unit = {},
    onCategoryCreate: suspend (String) -> Category? = { null },
    onCopyNumber: () -> Unit = {},
    onRenameClick: () -> Unit = {},
    onMergeClick: () -> Unit = {},
    onTraceFrom: (Transaction) -> Unit = {},
) {
    val today = remember { LocalDate.now() }
    val both = stats.incomingCount > 0 && stats.outgoingCount > 0
    val count = stats.incomingCount + stats.outgoingCount
    val words = wordsFor(stats.account)
    val counted = when (words.counts) {
        true -> stats.incomingCount
        false -> stats.outgoingCount
        null -> count
    }
    val first = stats.firstTime?.toLocalDate()
    val last = stats.lastTime?.toLocalDate() ?: today
    val rateUntil = if (isDormant(last, today)) last else today
    val months = remember(days) { days?.let(::monthTotals).orEmpty() }
    val weeks = remember(days, today) { days?.let { activityWeeks(it, today) } }
    val often = remember(count, first, timeOfDay, rateUntil) { first?.let { howOften(count, it, rateUntil, timeOfDay) } }
    val dateSort = filters.sortOrder == SortOrder.DATE_DESC || filters.sortOrder == SortOrder.DATE_ASC
    val bandIncoming = filters.natureFilter ?: (stats.outgoingCount == 0)
    val bandBoth = both && filters.natureFilter == null
    val base = when {
        both -> MaterialTheme.colorScheme.primary
        stats.incomingCount > 0 -> MoniesTheme.extra.positive
        else -> MoniesTheme.extra.negative
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(painterResource(R.drawable.outline_arrow_back_24), "Back")
                    }
                },
                actions = { SubjectMenu(onRenameClick, onMergeClick) },
            )
        }) { paddingValues ->
        val listState = rememberLazyListState()
        val rail = remember(listGroups, dateSort) { RailIndex(listGroups, byAmount = !dateSort) }
        val hasTotals = count > 0 && first != null
        val hasGrid = count > GRID_AFTER && weeks != null
        val firstRow = 2 + listOf(hasTotals, often != null, hasGrid).count { it }
        val density = LocalDensity.current
        var barHeight by remember { mutableStateOf(0.dp) }
        Box(
            modifier
                .padding(paddingValues)
                .fillMaxSize()
        ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            item(key = "title") {
                SubjectTitle(name, number, category, categories, onCategoryPick, onCategoryCreate, onCopyNumber)
            }
            if (hasTotals) {
                item(key = "totals") {
                    SubjectTotals(
                        count = counted,
                        since = if (count == 1) "on ${dayLabel(first, today)}" else countSpan(first, last, today),
                        cells = totalCells(stats, both, words),
                        noun = when (words.counts) {
                            true -> words.inNoun
                            false -> words.outNoun
                            null -> "payment" to "payments"
                        },
                    )
                }
            }
            often?.let { item(key = "often") { HowOften(it) } }
            if (hasGrid && weeks != null) {
                item(key = "grid") { ActivityGrid(weeks, base, today) }
            }
            stickyHeader(key = "listHeader") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .onSizeChanged { barHeight = with(density) { it.height.toDp() } }
                        .padding(start = 16.dp, end = 4.dp, top = 16.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (both) {
                        val sides = listOf(
                            "${words.outLabel} ${stats.outgoingCount}" to false,
                            "${words.inLabel} ${stats.incomingCount}" to true,
                        )
                        Segmented(
                            options = listOf("All $count" to null) + if (words.counts == true) sides.reversed() else sides,
                            selected = filters.natureFilter,
                            onSelect = onDirectionChange,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Text(
                            "Transactions", Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        )
                    }
                    SortMenu(filters.sortOrder, onSortOrderChange)
                }
            }

            items(transactions.itemCount, key = transactions.itemKey { it.id }) { index ->
                val row = transactions[index]
                if (row == null) Spacer(Modifier.height(ROW_HEIGHT))
                row?.let { transaction ->
                    Column {
                        val month = transaction.transactionTime?.let { YearMonth.from(it) }
                        val before = if (index > 0) transactions.peek(index - 1)?.transactionTime?.let { YearMonth.from(it) } else null
                        if (dateSort && month != null && (index == 0 || (before != null && month != before))) {
                            MonthBand(month, months[month]?.let {
                                monthSummary(it, bandBoth, bandIncoming, (if (bandIncoming) words.inNoun else words.outNoun).second)
                            })
                        }
                        TransactionListItem(
                            transaction = transaction,
                            showDirection = both,
                            directionWords = words.inLabel to words.outLabel,
                            onTraceFrom = onTraceFrom,
                            onSubjectClick = {},
                        )
                    }
                }
            }
        }
        ListRail(listState, rail, firstRow, Modifier.padding(top = barHeight))
        }
    }
}

/**
 * How a subject page names money in and out and what it counts, one and many. [counts]: the side
 * the big count counts, in (true) or out (false), or null for both.
 */
private data class SubjectWords(
    val inLabel: String,
    val outLabel: String,
    val inNoun: Pair<String, String>,
    val outNoun: Pair<String, String>,
    val counts: Boolean?,
)

/** Borrowed and Repaid for a loan, Deposited and Withdrawn for savings, else Received and Sent. */
private fun wordsFor(account: AccountKind?) = when (account) {
    AccountKind.LOAN -> SubjectWords("Borrowed", "Repaid", "loan" to "loans", "repayment" to "repayments", counts = true)
    AccountKind.SAVINGS -> SubjectWords("Withdrawn", "Deposited", "withdrawal" to "withdrawals", "deposit" to "deposits", counts = false)
    null -> SubjectWords("Received", "Sent", "payment" to "payments", "payment" to "payments", counts = null)
}

/**
 * Sent or Spent (Sent for a person), then Received; for an account, the counted side first (Borrowed,
 * or Deposited), then the other. Fees sit under the first total.
 */
private fun totalCells(stats: SubjectStats, both: Boolean, words: SubjectWords): List<TotalCell> {
    val count = stats.incomingCount + stats.outgoingCount
    val fees = stats.totalCost.takeIf { it >= NEGLIGIBLE }?.let { (if (count == 1) "fee " else "fees ") + formatAmount(it) }
    if (words.counts != null) {
        val incoming = TotalCell(words.inLabel, formatAmount(stats.incomingTotal)).takeIf { stats.incomingCount > 0 }
        val outgoing = TotalCell(words.outLabel, formatAmount(stats.outgoingTotal)).takeIf { stats.outgoingCount > 0 }
        val cells = listOfNotNull(*(if (words.counts) arrayOf(incoming, outgoing) else arrayOf(outgoing, incoming)))
        return cells.mapIndexed { i, c -> if (i == 0) c.copy(sub = fees) else c }
    }
    return buildList {
        if (stats.outgoingCount > 0) {
            add(TotalCell(if (both || stats.isPerson) "Sent" else "Spent", formatAmount(stats.outgoingTotal), fees))
        }
        if (stats.incomingCount > 0) {
            add(TotalCell("Received", formatAmount(stats.incomingTotal), fees.takeIf { stats.outgoingCount == 0 }))
        }
    }
}

@Composable
private fun SubjectMenu(onRenameClick: () -> Unit, onMergeClick: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.more_vert), "More")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text("Rename") }, onClick = { expanded = false; onRenameClick() })
            DropdownMenuItem(text = { Text("Merge into…") }, onClick = { expanded = false; onMergeClick() })
        }
    }
}

private fun previewTransaction(id: Long, isInc: Boolean, amount: Double) = Transaction(
    id = id,
    amount = amount,
    code = "XYZ${100 + id}",
    transactionTime = LocalDateTime.now().minusDays(id * 9),
    isInc = isInc,
    cost = if (isInc) 0.0 else 23.0,
    message = "Preview",
    subject = Subject(id = 1, name = "Otieno K.", number = "0712345678"),
    type = TransactionType(id = 1, name = "send_money", isInc = isInc, displayName = "Send Money"),
    category = Category(id = 1, name = "Family"),
)

@Preview(showBackground = true, name = "Subject, both ways")
@Composable
fun SubjectPreview() {
    AppTheme {
        val list = (1L..6L).map { previewTransaction(it, it % 3 == 0L, 500.0 * it) }
        val items = flowOf(PagingData.from(list)).collectAsLazyPagingItems()
        SubjectScreenContent(
            transactions = items,
            filters = TransactionFilters(),
            name = "Otieno K.",
            number = "0712 345 678",
            category = "Family",
            categories = emptyList(),
            stats = SubjectStats(6000.0, 7500.0, 2, 4, 92.0, LocalDateTime.now().minusMonths(3), isPerson = true),
            days = emptyList(),
            timeOfDay = emptyList(),
            onBackClick = {},
            onSortOrderChange = {},
        )
    }
}
