package com.kimaita.monies.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * A tip shown where a feature is, in place of a tour, while [visible]. It stays until "Got it" is
 * pressed; the caller stores that through [onDismiss] so it never shows again. It fades and folds in
 * and out, so the screen eases around it rather than jumping when the stored answer loads or changes.
 */
@Composable
fun OneTimeTip(visible: Boolean, text: String, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) { TipCard(text, onDismiss, modifier) }
}

@Composable
private fun TipCard(text: String, onDismiss: () -> Unit, modifier: Modifier) {
    val onContainer = MaterialTheme.colorScheme.onPrimaryContainer
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(start = 14.dp, top = 12.dp, end = 6.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = onContainer,
            modifier = Modifier.padding(end = 8.dp),
        )
        TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
            Text("Got it", color = onContainer, fontWeight = FontWeight.Bold)
        }
    }
}
