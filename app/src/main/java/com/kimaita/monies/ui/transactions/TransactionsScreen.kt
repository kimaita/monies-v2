package com.kimaita.monies.ui.transactions

import com.kimaita.monies.data.dao.dtos.KeyCount
import com.kimaita.monies.services.RailIndex
import com.kimaita.monies.ui.components.ListRail
import com.kimaita.monies.ui.components.ROW_HEIGHT
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.LocalTextStyle
import androidx.compose.foundation.text.TextAutoSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.paging.LoadState
import androidx.paging.PagingData
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.kimaita.monies.R
import com.kimaita.monies.data.dao.dtos.SubjectCount
import com.kimaita.monies.data.database.models.Category
import com.kimaita.monies.data.database.models.TransactionType
import com.kimaita.monies.models.SortOrder
import com.kimaita.monies.models.TraceStart
import com.kimaita.monies.models.Transaction
import com.kimaita.monies.models.TransactionFilters
import com.kimaita.monies.services.FilterEntries
import com.kimaita.monies.services.typeGroups
import com.kimaita.monies.ui.components.DayHeading
import com.kimaita.monies.ui.components.SortMenu
import com.kimaita.monies.ui.components.startsDay
import com.kimaita.monies.ui.components.TransactionItemStyle
import com.kimaita.monies.ui.navigateSingleTop
import com.kimaita.monies.ui.navigateToTab
import com.kimaita.monies.ui.components.TransactionListItem
import com.kimaita.monies.ui.theme.AppTheme
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/**
 * The Transactions list, tracing what came after [t]; null when [t] has no time. The ISO time needs
 * no escaping: digits, '-', ':', '.' and 'T' are all plain in a query.
 */
fun traceRoute(t: Transaction): String? = t.transactionTime?.let {
    "transactions?$TRACE_SINCE_ARG=${TraceStart(it, t.id).start}&$TRACE_AFTER_ARG=${t.id}"
}

@Composable
fun TransactionsScreen(
    modifier: Modifier = Modifier,
    navController: NavHostController,
    viewModel: TransactionsViewModel = hiltViewModel(),
    openSearch: Boolean = false,
) {
    val filteredTransactions = viewModel.filteredTransactions.collectAsLazyPagingItems()
    val transactionTypes by viewModel.transactionTypes.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val filterEntries by viewModel.filterEntries.collectAsStateWithLifecycle()
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val subjectMatches by viewModel.subjectMatches.collectAsStateWithLifecycle()
    val trace by viewModel.trace.collectAsStateWithLifecycle()
    val hideBalances by viewModel.hideBalances.collectAsStateWithLifecycle()
    val listGroups by viewModel.listGroups.collectAsStateWithLifecycle()
    val tracingHere = filters.since != null && !viewModel.openedTracing
    BackHandler(enabled = tracingHere) { viewModel.setTrace(null) }

    TransactionsScreenContent(
        modifier = modifier,
        filteredTransactions = filteredTransactions,
        subjectMatches = subjectMatches,
        transactionTypes = transactionTypes,
        categories = categories,
        filterEntries = filterEntries,
        filters = filters,
        trace = trace,
        hideBalances = hideBalances,
        listGroups = listGroups,
        openSearch = openSearch,
        onSetSearchQuery = viewModel::setSearchQuery,
        onSetSortOrder = viewModel::setSortOrder,
        onUpdateFilters = viewModel::updateFilters,
        onTrace = viewModel::setTrace,
        onExport = {
            viewModel.exportResults()
            navController.popBackStack()
            navController.navigateToTab("export")
        },
        onBack = { if (tracingHere) viewModel.setTrace(null) else navController.popBackStack() },
        onTransactionClick = { subjectId ->
            navController.navigateSingleTop("subject/$subjectId")
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreenContent(
    modifier: Modifier = Modifier,
    filteredTransactions: LazyPagingItems<Transaction>,
    subjectMatches: List<SubjectCount> = emptyList(),
    transactionTypes: List<TransactionType>,
    categories: List<Category>,
    filterEntries: FilterEntries = FilterEntries(),
    filters: TransactionFilters,
    trace: TraceSummary? = null,
    hideBalances: Boolean = false,
    /** The rows by month or amount band, for the scrollbar; see [TransactionsViewModel.listGroups]. */
    listGroups: List<KeyCount> = emptyList(),
    openSearch: Boolean = false,
    onSetSearchQuery: (String) -> Unit,
    onSetSortOrder: (SortOrder) -> Unit,
    onUpdateFilters: (TransactionFilters) -> Unit,
    onTrace: (TraceStart?) -> Unit = {},
    onExport: () -> Unit,
    onBack: () -> Unit = {},
    onTransactionClick: (Long) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    var showBottomSheet by remember { mutableStateOf(false) }
    var showStartPicker by rememberSaveable { mutableStateOf(false) }
    var searchVisible by rememberSaveable { mutableStateOf(openSearch) }

    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    val since = filters.since
    val traceFrom: (Transaction) -> Unit = remember(onTrace) {
        { t -> t.transactionTime?.let { onTrace(TraceStart(it, t.id)) } }
    }
    val traceKey = since?.let { "${it.start}/${it.afterId}" }
    var scrolledFor by rememberSaveable { mutableStateOf(traceKey) }
    LaunchedEffect(traceKey) {
        if (traceKey != scrolledFor) {
            scrolledFor = traceKey
            listState.requestScrollToItem(0)
        }
    }

    val subjectIds = subjectMatches.map { it.subjectId }
    LaunchedEffect(subjectIds) {
        if (subjectIds.isNotEmpty() && listState.firstVisibleItemIndex <= subjectIds.size) {
            listState.requestScrollToItem(0)
        }
    }

    val closeSearch = {
        searchVisible = false
        onSetSearchQuery("")
    }
    BackHandler(enabled = searchVisible, onBack = closeSearch)

    LaunchedEffect(searchVisible) {
        if (searchVisible) {
            focusRequester.requestFocus()
        }
    }

    val hasActiveFilters =
        filters.natureFilter != null || filters.typeFilters.isNotEmpty() || filters.categoryFilters.isNotEmpty()

    Scaffold(topBar = {
        TopAppBar(title = {
            if (searchVisible) {
                TextField(
                    value = filters.searchQuery,
                    onValueChange = onSetSearchQuery,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    placeholder = { Text("Search...") },
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    )
                )
            } else if (since != null) {
                Column {
                    Text("Trace")
                    trace?.lineName?.let {
                        Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                Text(
                    "Transactions",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = LocalTextStyle.current.fontSize),
                )
            }
        }, navigationIcon = {
            IconButton(onClick = { if (searchVisible) closeSearch() else onBack() }) {
                Icon(
                    painter = painterResource(id = R.drawable.outline_arrow_back_24),
                    contentDescription = if (searchVisible) "Close search" else "Back"
                )
            }
        }, actions = {
            if (!searchVisible) {
                IconButton(onClick = { searchVisible = true }) {
                    Icon(
                        painter = painterResource(id = R.drawable.search), contentDescription = "Search"
                    )
                }
            }
            if (since != null) {
                IconButton(onClick = { showStartPicker = true }) {
                    Icon(painterResource(R.drawable.date_range), contentDescription = "Change start")
                }
            }
            IconButton(onClick = { showBottomSheet = true }) {
                Icon(
                    painter = painterResource(id = R.drawable.filter), contentDescription = "Filter"
                )
            }
            if (since == null && (hasActiveFilters || filters.searchQuery.isNotBlank())) {
                IconButton(onClick = onExport) {
                    Icon(painterResource(R.drawable.csv_export), contentDescription = "Export these results")
                }
            }
            if (since == null) SortMenu(filters.sortOrder, onSetSortOrder)

        })
    }, bottomBar = {
        if (since != null) TraceBar(trace, hideBalances)
    }) { paddingValues ->
        Column(
            modifier = modifier
                .padding(paddingValues)
                .fillMaxSize()
        ) {
            if (hasActiveFilters) {
                val categoryMap = remember(categories) { categories.associateBy { it.id } }
                val groups = remember(transactionTypes) { typeGroups(transactionTypes) }

                ActiveFiltersGroup(
                    filters = filters,
                    categoryMap = categoryMap,
                    typeGroups = groups,
                    onRemoveFilter = onUpdateFilters
                )
            }
            if (since != null) {
                TraceTimeline(
                    start = since,
                    summary = trace,
                    rows = filteredTransactions,
                    hideBalances = hideBalances,
                    listState = listState,
                    onTraceFrom = traceFrom,
                    onSubjectClick = onTransactionClick,
                    modifier = Modifier.weight(1f),
                )
            } else {
                if (hasActiveFilters) Spacer(modifier = Modifier.height(8.dp))
                val refresh = filteredTransactions.loadState.refresh
                if (filteredTransactions.itemCount == 0 && refresh !is LoadState.NotLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (refresh is LoadState.Error) {
                            RetryRow("Couldn't load transactions", filteredTransactions::retry)
                        } else {
                            CircularProgressIndicator()
                        }
                    }
                } else if (filteredTransactions.itemCount == 0) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "No transactions found",
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    val byDate = filters.sortOrder == SortOrder.DATE_DESC || filters.sortOrder == SortOrder.DATE_ASC
                    val rail = remember(listGroups, byDate) { RailIndex(listGroups, byAmount = !byDate) }
                    Box(Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 32.dp),
                    ) {
                        items(subjectMatches, key = { "subject_${it.subjectId}" }) { match ->
                            SubjectMatchRow(match, onClick = { onTransactionClick(match.subjectId) })
                        }
                        items(
                            count = filteredTransactions.itemCount,
                            key = filteredTransactions.itemKey { it.id },
                            contentType = { "transaction_item" }) { index ->
                            val transaction = filteredTransactions[index]
                            if (transaction == null) {
                                Spacer(Modifier.height(ROW_HEIGHT))
                            } else {
                                val day = transaction.transactionTime?.toLocalDate()
                                val before = if (index == 0) null
                                else filteredTransactions.peek(index - 1)?.transactionTime?.toLocalDate()
                                Column {
                                    if (byDate && day != null && (index == 0 || before != null) && startsDay(day, before, index == 0)) {
                                        DayHeading(day, Modifier.padding(top = if (index == 0) 0.dp else 8.dp))
                                    }
                                    TransactionListItem(
                                        transaction = transaction,
                                        style = TransactionItemStyle.TWO_LINE,
                                        showTime = byDate,
                                        onTraceFrom = traceFrom,
                                        onSubjectClick = onTransactionClick
                                    )
                                }
                            }

                        }
                        when (filteredTransactions.loadState.append) {
                            is LoadState.Loading -> item { CircularProgressIndicator() }
                            is LoadState.Error -> item {
                                RetryRow("Couldn't load more", filteredTransactions::retry)
                            }
                            else -> {}
                        }
                    }
                    ListRail(listState, rail, firstRow = subjectMatches.size)
                    }
                }
            }
        }

        if (showStartPicker && since != null) {
            TraceStartDialog(
                initial = since.time,
                onDismiss = { showStartPicker = false },
                onPick = {
                    showStartPicker = false
                    onTrace(TraceStart(it))
                },
            )
        }

        if (showBottomSheet) {
            ModalBottomSheet(
                onDismissRequest = { showBottomSheet = false }, sheetState = sheetState
            ) {
                var stagedFilters by remember { mutableStateOf(filters) }

                FilterBottomSheetContent(
                    filters = stagedFilters,
                    transactionTypes = transactionTypes,
                    entries = filterEntries,
                    onApply = {
                        onUpdateFilters(stagedFilters)
                        scope.launch { sheetState.hide() }.invokeOnCompletion {
                            if (!sheetState.isVisible) {
                                showBottomSheet = false
                            }
                        }
                    },
                    onCancel = {
                        scope.launch { sheetState.hide() }.invokeOnCompletion {
                            if (!sheetState.isVisible) {
                                showBottomSheet = false
                            }
                        }
                    },
                    onFilterChange = { stagedFilters = it })
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun TransactionsScreenPreview() {
    AppTheme {
        val navController = rememberNavController()
        val mockTransactions = listOf<Transaction>(
            Transaction(
                id = 1L,
                message = "Money received from John Doe",
                amount = 1500.0,
                cost = 0.0,
                code = "RKJ82910",
                transactionTime = LocalDateTime.now(),
                subject = null,
                type = com.kimaita.monies.models.TransactionType(
                    name = "Received",
                    isInc = true,
                    id = 1,
                    displayName = "Received",
                ),
                category = com.kimaita.monies.models.Category(id = 1, name = "General"),
                isInc = true
            ),
            Transaction(
                id = 2L,
                message = "Paid to Supermarket",
                amount = 2450.0,
                cost = 25.0,
                code = "SPO29102",
                transactionTime = LocalDateTime.now().minusDays(1),
                subject = null,
                type = com.kimaita.monies.models.TransactionType(
                    name = "Paybill",
                    isInc = false,
                    id = 2,
                    displayName = "Paybill"
                ),
                category = com.kimaita.monies.models.Category(id = 2, name = "Groceries"),
                isInc = false
            ),
            Transaction(
                id = 3L,
                message = "Sent to Jane Smith",
                amount = 500.0,
                cost = 12.0,
                code = "TRX11022",
                transactionTime = LocalDateTime.now().minusHours(5),
                subject = null,
                type = com.kimaita.monies.models.TransactionType(
                    name = "Sent",
                    isInc = false,
                    id = 3,
                    displayName = "Send Money"
                ),
                category = null,
                isInc = false
            )
        )
        val pagingData = PagingData.from(mockTransactions)
        val filteredTransactions =
            flowOf(pagingData).collectAsLazyPagingItems()

        TransactionsScreenContent(
            filteredTransactions = filteredTransactions,
            transactionTypes = emptyList(),
            categories = emptyList(),
            filters = TransactionFilters(),
            onSetSearchQuery = {},
            onSetSortOrder = {},
            onUpdateFilters = {},
            onExport = {},
            onTransactionClick = {})
    }
}
