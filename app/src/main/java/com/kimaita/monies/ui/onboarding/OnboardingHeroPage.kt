package com.kimaita.monies.ui.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.kimaita.monies.ui.theme.MoniesTheme

/**
 * A message and the transaction Monies makes of it, as the onboarding pictures draw them. [marks] are
 * ranges of [body] keyed by the pattern's group name: the code is drawn in the accent colour, every
 * other field on a tint. [details] are label and value pairs shown under the card, two to a row.
 */
internal data class MessagePicture(
    val header: String,
    val body: String,
    val marks: Map<String, IntRange>,
    val name: String,
    val sub: String,
    val amount: String,
    val isIncome: Boolean,
    val details: List<Pair<String, String>> = emptyList(),
)

/** The message the welcome page reads, and the stand-in when setup finds none of the user's own. */
internal val samplePicture = MessagePicture(
    header = "M-PESA · TODAY 2:02 PM",
    body = "WEF6X3K9LM Confirmed. Ksh1,500.00 paid to NAIVAS LIMITED. New M-PESA balance is Ksh8,420.00.",
    marks = mapOf("Code" to 0..9),
    name = "Naivas Limited",
    sub = "Pay bill · 14:02",
    amount = "−1,500",
    isIncome = false,
)

@Composable
internal fun HeroPage(active: Boolean, parallax: () -> Float) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center
    ) {
        MessageToTransaction(samplePicture, play = active, parallax = parallax)
        Spacer(Modifier.height(30.dp))
        Eyebrow("WELCOME TO MONIES")
        Spacer(Modifier.height(12.dp))
        OnbHeadline("Messages become\ntransactions")
        Spacer(Modifier.height(14.dp))
        OnbBody("M-PESA and Airtel Money, read on your phone.", Modifier.widthIn(max = 300.dp))
    }
}

/**
 * The message bubble, the "Monies reads it" line and the transaction card, coming in one after the
 * other each time [play] turns true and hidden while it is false.
 */
@Composable
internal fun MessageToTransaction(picture: MessagePicture, play: Boolean, parallax: () -> Float = { 0f }) {
    val t = remember { Animatable(0f) }
    LaunchedEffect(play) {
        if (play) {
            t.snapTo(0f); t.animateTo(1f, tween(750, easing = FastOutSlowInEasing))
        } else t.snapTo(0f)
    }
    Column {
        Box(Modifier.graphicsLayer {
            val p1 = (t.value * 1.7f).coerceIn(0f, 1f)
            alpha = p1; translationX = (1f - p1) * -30f + parallax() * 50f
        }) { SmsBubble(picture) }
        Spacer(Modifier.height(11.dp))
        ArrowBadge(Modifier.graphicsLayer { alpha = (t.value * 1.7f).coerceIn(0f, 1f) })
        Spacer(Modifier.height(12.dp))
        Box(Modifier.graphicsLayer {
            val p2 = ((t.value - 0.35f) / 0.65f).coerceIn(0f, 1f)
            alpha = p2; translationY = (1f - p2) * 28f; scaleX = lerp(0.96f, 1f, p2); scaleY =
            lerp(0.96f, 1f, p2)
        }) { RecordCard(picture) }
    }
}

@Composable
private fun SmsBubble(picture: MessagePicture) {
    val shape = RoundedCornerShape(16.dp, 16.dp, 16.dp, 5.dp)
    val accent = MoniesTheme.extra.outflow
    val markText = MaterialTheme.colorScheme.onPrimaryContainer
    val markBackground = MaterialTheme.colorScheme.primaryContainer
    val text = remember(picture, accent, markText, markBackground) {
        markedBody(picture, accent, markText, markBackground)
    }
    Column(
        Modifier
            .widthIn(max = 300.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary))
            Text(
                picture.header,
                fontFamily = onbLabel(),
                fontSize = 9.5.sp,
                letterSpacing = 1.2.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text,
            fontFamily = onbLabel(), fontSize = 12.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** [MessagePicture.body] with its marks applied; marks that fall outside the body are skipped. */
private fun markedBody(p: MessagePicture, accent: Color, markText: Color, markBackground: Color): AnnotatedString =
    buildAnnotatedString {
        append(p.body)
        p.marks.forEach { (group, range) ->
            if (range.isEmpty() || range.first < 0 || range.last >= p.body.length) return@forEach
            val style = if (group == "Code") SpanStyle(color = accent)
            else SpanStyle(color = markText, background = markBackground)
            addStyle(style, range.first, range.last + 1)
        }
    }

@Composable
private fun ArrowBadge(modifier: Modifier = Modifier) {
    Row(
        modifier.width(290.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Text(
            "Monies reads it",
            fontFamily = onbLabel(),
            fontWeight = FontWeight.Bold,
            fontSize = 10.5.sp,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier
                .clip(RoundedCornerShape(7.dp))
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(horizontal = 8.dp, vertical = 3.dp)
        )
        val dashColor = MaterialTheme.colorScheme.primaryContainer
        Canvas(Modifier
            .weight(1f)
            .height(2.dp)) {
            drawLine(
                dashColor,
                Offset(0f, size.height / 2),
                Offset(size.width, size.height / 2),
                strokeWidth = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 6.dp.toPx()))
            )
        }
        Text("↓", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
    }
}

@Composable
private fun RecordCard(picture: MessagePicture) {
    Column(
        Modifier
            .widthIn(max = 304.dp)
            .onbCard(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            Box(
                Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    picture.name.firstOrNull()?.uppercase() ?: "?",
                    fontFamily = onbDisplay(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    picture.name,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    picture.sub,
                    fontFamily = onbLabel(),
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                picture.amount,
                fontFamily = onbDisplay(),
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = if (picture.isIncome) MoniesTheme.extra.positive else MoniesTheme.extra.negative
            )
        }
        if (picture.details.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            picture.details.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { (label, value) -> Detail(label, value, Modifier.weight(1f)) }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun Detail(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(
            label,
            fontFamily = onbLabel(),
            fontSize = 9.5.sp,
            letterSpacing = 0.8.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            fontWeight = FontWeight.Bold,
            fontSize = 13.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
