package com.kimaita.monies.ui.onboarding

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimaita.monies.R
import com.kimaita.monies.ui.theme.MoniesTheme

/** Where the SMS permission request stands: not asked yet, refused, or refused for good. */
enum class SmsAsk { FIRST, REFUSED, BLOCKED }

/** The button under the Allow page for each [SmsAsk]. */
fun SmsAsk.buttonLabel(): String = when (this) {
    SmsAsk.FIRST -> "Allow access to messages"
    SmsAsk.REFUSED -> "Try again"
    SmsAsk.BLOCKED -> "Open settings"
}

private data class AllowReason(val icon: Int, val title: String, val text: String)

/**
 * What Monies does with the SMS permission, shown before Android asks. "No internet access" holds
 * because the merged manifest has no INTERNET permission; a dependency that adds one makes it untrue.
 */
private val allowReasons = listOf(
    AllowReason(
        R.drawable.ic_sms, "Only money messages",
        "M-PESA and Airtel Money. Nothing else.",
    ),
    AllowReason(
        R.drawable.ic_lock, "Stays on your phone",
        "Monies has no internet access.",
    ),
    AllowReason(
        R.drawable.ic_sync, "Always up to date",
        "New messages are read as they arrive.",
    ),
    AllowReason(
        R.drawable.visibility, "Never sends texts",
        "Android says “send and view SMS”. Monies only reads.",
    ),
)

@Composable
internal fun AllowPage(active: Boolean, ask: SmsAsk) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Eyebrow("BEFORE WE START")
        Spacer(Modifier.height(12.dp))
        OnbHeadline("Let Monies read\nyour messages", fontSize = 30.sp)
        Spacer(Modifier.height(12.dp))
        allowReasons.forEachIndexed { i, r ->
            Reveal(active, i, 300) { ReasonRow(r) }
        }
        AnimatedVisibility(ask != SmsAsk.FIRST) {
            AskNote(
                if (ask == SmsAsk.BLOCKED) "Turn on SMS for Monies in Settings › Permissions."
                else "Monies can't work without this."
            )
        }
    }
}

@Composable
private fun ReasonRow(item: AllowReason) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painterResource(item.icon),
                null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(22.dp)
            )
        }
        Column(Modifier.weight(1f)) {
            Text(item.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(3.dp))
            Text(
                item.text,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AskNote(text: String) {
    Row(
        Modifier
            .padding(top = 14.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .padding(top = 6.dp)
                .size(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MoniesTheme.extra.outflow)
        )
        Text(text, fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}
