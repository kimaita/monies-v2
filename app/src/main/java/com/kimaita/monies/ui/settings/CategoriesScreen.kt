package com.kimaita.monies.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.kimaita.monies.R
import com.kimaita.monies.data.dao.dtos.CategoryMonth
import com.kimaita.monies.ui.home.Pill
import com.kimaita.monies.ui.util.formatAmount
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/**
 * Every category with this month's money out, most spent first, so the ones in use are easy to find.
 * Categories with nothing this month sit below as chips. Tapping either opens [CategorySheet].
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CategoriesScreen(navController: NavController, viewModel: SettingsViewModel = hiltViewModel()) {
    val rows by viewModel.categoryMonth.collectAsStateWithLifecycle()
    val month = remember { LocalDate.now().month.getDisplayName(TextStyle.FULL, Locale.UK) }
    var editing by remember { mutableStateOf<CategoryMonth?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<CategoryMonth?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Categories") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(painterResource(R.drawable.outline_arrow_back_24), "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { adding = true }) {
                        Icon(painterResource(R.drawable.add_24), "Add category")
                    }
                },
            )
        },
    ) { pad ->
        val (used, unused) = rows.orEmpty().partition { it.spent > 0 }
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 32.dp),
        ) {
            if (used.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    SectionLabel(month.uppercase())
                    SectionLabel(formatAmount(used.sumOf { it.spent }))
                }
                Spacer(Modifier.height(12.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(vertical = 4.dp),
                ) {
                    used.forEachIndexed { i, c ->
                        if (i > 0) HorizontalDivider(
                            Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                        CategoryRow(c) { editing = c }
                    }
                }
            }
            if (unused.isNotEmpty()) {
                if (used.isNotEmpty()) Spacer(Modifier.height(24.dp))
                SectionLabel("UNUSED")
                Spacer(Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    unused.forEach { c ->
                        Pill(onClick = { editing = c }) {
                            Text(c.name, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }

    if (adding) CategorySheet(
        initial = null, month = month,
        onDismiss = { adding = false },
        onSave = { name, budget -> viewModel.addCategory(name, budget); adding = false },
        onDelete = null,
    )
    editing?.let { c ->
        CategorySheet(
            initial = c, month = month,
            onDismiss = { editing = null },
            onSave = { name, budget -> viewModel.editCategory(c.id, name, budget); editing = null },
            onDelete = { deleting = c; editing = null },
        )
    }
    deleting?.let { c ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${c.name}?") },
            text = { Text("Transactions and people in this category become uncategorised.") },
            confirmButton = {
                TextButton(onClick = { viewModel.deleteCategory(c.id); deleting = null }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SectionLabel(text: String) = Text(
    text,
    style = MaterialTheme.typography.labelSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

/** Name and this month's spending; with a budget, a bar and what is left of it, or how far over. */
@Composable
private fun CategoryRow(c: CategoryMonth, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val accent = if (c.isOver) cs.error else cs.primary
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(c.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text(
                formatAmount(c.spent),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = if (c.isOver) cs.error else cs.onSurface,
            )
        }
        c.budget?.let { budget ->
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LinearProgressIndicator(
                    progress = { if (budget <= 0.0) 1f else (c.spent / budget).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.weight(1f),
                    color = accent,
                )
                Text(
                    if (c.isOver) "${formatAmount(c.spent - budget)} over" else "of ${formatAmount(budget)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (c.isOver) cs.error else cs.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Add or edit one category. A blank budget means none. Delete is offered only when editing and goes
 * through a confirmation, since it clears the category from transactions and people.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategorySheet(
    initial: CategoryMonth?,
    month: String,
    onDismiss: () -> Unit,
    onSave: (String, Double?) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var budget by remember { mutableStateOf(initial?.budget?.let(::formatBudget).orEmpty()) }
    val valid = name.isNotBlank() && (budget.isBlank() || budget.toDoubleOrNull() != null)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        ) {
            Text(initial?.name ?: "New category", style = MaterialTheme.typography.titleLarge)
            initial?.let { c ->
                Text(
                    if (c.spent <= 0.0) "Not used in $month"
                    else "${formatAmount(c.spent)} in $month · ${c.count} ${if (c.count == 1) "payment" else "payments"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Spacer(Modifier.height(24.dp))
            OutlinedTextField(
                name, { name = it },
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                budget, { budget = it },
                label = { Text("Monthly budget") },
                placeholder = { Text("None") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(24.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                onDelete?.let {
                    TextButton(
                        onClick = it,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text("Delete") }
                }
                Spacer(Modifier.weight(1f))
                Button(enabled = valid, onClick = { onSave(name.trim(), budget.toDoubleOrNull()) }) { Text("Save") }
            }
        }
    }
}

private fun formatBudget(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
