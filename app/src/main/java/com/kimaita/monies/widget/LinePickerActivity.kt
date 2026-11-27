package com.kimaita.monies.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.kimaita.monies.R
import com.kimaita.monies.data.SettingsRepository
import com.kimaita.monies.data.WidgetRepository
import com.kimaita.monies.data.dao.dtos.AccountLine
import com.kimaita.monies.ui.theme.AppTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * "Balance for": the line a Balance widget follows, asked when the widget is added and, on Android
 * 12+, from the widget's settings. With one line there is nothing to ask, so it saves that line
 * and closes before showing anything.
 */
@AndroidEntryPoint
class LinePickerActivity : ComponentActivity() {

    @Inject
    lateinit var repository: WidgetRepository

    @Inject
    lateinit var settings: SettingsRepository

    @Inject
    lateinit var updater: WidgetUpdater

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        setResult(RESULT_CANCELED, result(widgetId))
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        lifecycleScope.launch {
            val lines = repository.pickableLines()
            if (lines.size <= 1) {
                lines.firstOrNull()?.let { repository.setWidgetLine(widgetId, it) }
                done(widgetId)
                return@launch
            }
            val current = repository.widgetLine(widgetId)?.accountId
            val theme = settings.startupState().theme
            setContent {
                AppTheme(theme) {
                    LinePicker(
                        lines = lines,
                        current = current,
                        onPick = { line ->
                            lifecycleScope.launch {
                                repository.setWidgetLine(widgetId, line)
                                done(widgetId)
                            }
                        },
                        onDismiss = ::finish,
                    )
                }
            }
        }
    }

    private fun result(widgetId: Int) = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)

    /** Before Android 12 a widget with a picker gets no first update from the system: the picker sends it. */
    private fun done(widgetId: Int) {
        setResult(RESULT_OK, result(widgetId))
        updater.refresh()
        finish()
    }
}

@Composable
private fun LinePicker(lines: List<AccountLine>, current: Int?, onPick: (AccountLine) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Balance for") },
        text = {
            Column {
                lines.forEach { line ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { onPick(line) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(line.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        if (line.accountId == current) Icon(painterResource(R.drawable.check_24px), "Selected")
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
