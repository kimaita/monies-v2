package com.kimaita.monies.ui.components

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.style.TextOverflow
import com.kimaita.monies.ui.theme.MoniesTheme
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.kimaita.monies.models.applyToAllOfSubject
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kimaita.monies.R
import com.kimaita.monies.models.Category
import com.kimaita.monies.models.Subject
import com.kimaita.monies.models.Transaction
import com.kimaita.monies.models.TransactionType
import com.kimaita.monies.ui.theme.AppTheme
import com.kimaita.monies.ui.util.copyToClipboard
import com.kimaita.monies.ui.util.formatAmount
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.kimaita.monies.ui.theme.TabularFigures
import com.kimaita.monies.ui.util.toTitleCase
import com.kimaita.monies.ui.util.NEGLIGIBLE


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionBottomSheet(
    transaction: Transaction,
    onDismissRequest: () -> Unit,
    onSubjectClick: () -> Unit,
    onTraceFrom: (() -> Unit)? = null,
    viewModel: TransactionSheetViewModel = hiltViewModel(),
) {
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val mode by viewModel.mode.collectAsStateWithLifecycle()
    val showTraceTip by viewModel.showTraceTip.collectAsStateWithLifecycle()
    var pending by remember { mutableStateOf<Category?>(null) }
    val subject = transaction.subject

    fun assign(category: Category, all: Boolean, remember: Boolean = false) =
        viewModel.setCategory(transaction.id, subject?.id, category.id, all, remember)

    pending?.let { category ->
        var rememberChoice by remember(category) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Set category to ${category.name}") },
            text = {
                Column {
                    Text("Apply to this transaction only, or to everything from ${subject?.name ?: "this subject"}?")
                    Row(
                        Modifier
                            .padding(top = 8.dp)
                            .toggleable(value = rememberChoice, role = Role.Checkbox) { rememberChoice = it },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = rememberChoice, onCheckedChange = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Remember this choice")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { assign(category, true, rememberChoice); pending = null }) {
                    Text("All from ${subject?.name ?: "this subject"}")
                }
            },
            dismissButton = {
                TextButton(onClick = { assign(category, false, rememberChoice); pending = null }) {
                    Text("Only this transaction")
                }
            },
        )
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle() }) {
        TransactionContent(
            transaction = transaction,
            categories = categories.map { Category(it.id, it.name) },
            onCategoryChange = { picked ->
                val all = applyToAllOfSubject(mode, subject != null)
                if (all == null) pending = picked else assign(picked, all)
            },
            onSubjectClick = onSubjectClick,
            onTraceFrom = onTraceFrom,
            showTraceTip = showTraceTip,
            onDismissTraceTip = viewModel::dismissTraceTip,
        )
    }
}

private val sheetDateFmt = DateTimeFormatter.ofPattern("EEE d MMM, h:mm a", Locale.ENGLISH)

@Composable
fun TransactionContent(
    transaction: Transaction,
    categories: List<Category>,
    onCategoryChange: (Category) -> Unit,
    onSubjectClick: () -> Unit,
    onTraceFrom: (() -> Unit)? = null,
    showTraceTip: Boolean = false,
    onDismissTraceTip: () -> Unit = {},
) {
    val context = LocalContext.current
    val subject = transaction.subject
    val typeLabel = transaction.type.displayName ?: transaction.type.name
    val subjectName = subject?.name?.takeIf { it.isNotBlank() }?.toTitleCase()
    val initial = (subjectName ?: typeLabel).firstOrNull()?.uppercase() ?: "?"
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InitialAvatar(initial)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(typeLabel, style = MaterialTheme.typography.titleSmall)
                transaction.transactionTime?.format(sheetDateFmt)?.let {
                    Text(it, style = MaterialTheme.typography.labelMedium, color = muted)
                }
            }
        }

        CurrencyText(transaction.amount, isInc = transaction.isInc) { text ->
            Text(
                text,
                modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
                style = MaterialTheme.typography.displaySmall,
                color = if (transaction.isInc) MoniesTheme.extra.positive else MoniesTheme.extra.negative,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(maxFontSize = MaterialTheme.typography.displaySmall.fontSize)
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        DetailRow("Category") {
            CategoryButton(transaction.category?.name, categories, onCategoryChange)
        }
        val cost = transaction.cost
        if (cost != null && cost > 0) {
            DetailRow("Fee") { MoneyValue(cost) }
            DetailRow("Total") { MoneyValue(transaction.total) }
        }
        transaction.fuliza?.let { f ->
            DetailRow("Fuliza") {
                Text(
                    formatAmount(f.amount) + (f.fee.takeIf { it >= NEGLIGIBLE }?.let { " · fee ${formatAmount(it)}" } ?: ""),
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = TabularFigures),
                )
            }
        }
        DetailRow("Code") {
            Text(transaction.code, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = TabularFigures))
            CopyIcon("Copy transaction code") { copyToClipboard(context, "Transaction ID", transaction.code) }
        }

        if (subject != null) {
            val number = subject.number?.takeIf { it.isNotBlank() }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onSubjectClick)
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                InitialAvatar(initial)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(subjectName ?: number ?: typeLabel, style = MaterialTheme.typography.titleSmall)
                    if (subjectName != null && number != null) {
                        Text(number, style = MaterialTheme.typography.labelMedium, color = muted)
                    }
                }
                if (number != null && '*' !in number) {
                    CopyIcon("Copy phone") { copyToClipboard(context, "Phone", number) }
                }
                Icon(
                    painter = painterResource(R.drawable.keyboard_arrow_right),
                    contentDescription = "Open ${subjectName ?: "subject"}",
                    tint = muted
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

        val messages = listOfNotNull(transaction.message, transaction.fuliza?.message)
        SmsCard(messages) { copyToClipboard(context, "Message", messages.joinToString("\n\n")) }

        if (onTraceFrom != null && transaction.transactionTime != null) {
            OneTimeTip(
                visible = showTraceTip,
                text = "Lists everything after this one, with your balance after each.",
                onDismiss = onDismissTraceTip,
                modifier = Modifier.padding(top = 16.dp),
            )
            OutlinedButton(
                onClick = {
                    if (showTraceTip) onDismissTraceTip()
                    onTraceFrom()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary)
            ) { Text("Trace since this") }
        }
    }
}

@Composable
private fun InitialAvatar(initial: String) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Text(
            initial,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun DetailRow(label: String, value: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        value()
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun MoneyValue(amount: Double) {
    CurrencyText(amount) { Text(it, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = TabularFigures)) }
}

@Composable
private fun CopyIcon(description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
        Icon(
            painter = painterResource(R.drawable.outline_copy),
            contentDescription = description,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CategoryButton(
    current: String?, categories: List<Category>, onCategorySelected: (Category) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val accent = if (current == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface

    Box {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, if (current == null) accent else MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                .clickable { expanded = true }
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(current ?: "Add category", style = MaterialTheme.typography.labelLarge, color = accent)
            Icon(
                painter = painterResource(R.drawable.keyboard_arrow_right),
                contentDescription = null,
                modifier = Modifier
                    .size(20.dp)
                    .rotate(90f),
                tint = accent
            )
        }

        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            categories.forEach { category ->
                DropdownMenuItem(text = { Text(category.name) }, onClick = {
                    onCategorySelected(category)
                    expanded = false
                })
            }
        }
    }
}

/** The message, folded to three lines; unfolded, any [messages] after the first (the Fuliza loan's) follow it. */
@Composable
private fun SmsCard(messages: List<String>, onCopy: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
    ) {
        Column(
            Modifier
                .clickable { expanded = !expanded }
                .padding(start = 16.dp, end = 4.dp, top = 16.dp)
        ) {
            Text(
                if (expanded) messages.joinToString("\n\n") else messages.first(),
                modifier = Modifier.padding(end = 12.dp),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = if (expanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (expanded) "Show less" else "Show full message",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                CopyIcon("Copy message", onCopy)
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun PreviewSheetContent() {
    val mockData = Transaction(
        id = 1L,
        message = "RSL876GHJ1 Confirmed. Ksh2,300.00 sent to JOHN DOE 0712345678 on 12/12/25 at 4:21 PM. New M-PESA balance is Ksh12,450.00. Transaction cost, Ksh12.00.",
        amount = 2300.0,
        cost = 12.0,
        code = "RSL876GHJ1",
        transactionTime = LocalDateTime.now(),
        isInc = false,
        subject = Subject(id = 101L, name = "JOHN DOE", number = "0712345678"),
        type = TransactionType(id = 1, name = "send", isInc = false, displayName = "Send Money"),
        category = Category(id = 5, name = "Shopping"),
    )

    AppTheme {
        Box(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.surface)
                .padding(top = 16.dp)
        ) {
            TransactionContent(
                transaction = mockData,
                categories = listOf(Category(5, "Shopping")),
                onCategoryChange = {},
                onSubjectClick = {})
        }
    }
}
