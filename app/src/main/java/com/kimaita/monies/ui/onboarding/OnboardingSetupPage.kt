package com.kimaita.monies.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimaita.monies.R
import com.kimaita.monies.data.ImportSummary
import com.kimaita.monies.services.LatestMessage
import com.kimaita.monies.ui.StartupScreen
import com.kimaita.monies.ui.util.formatAmount
import com.kimaita.monies.ui.util.toTitleCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

private const val CAPTION_INTERVAL_MS = 1300L

private val yearLines: List<(Int) -> String> = listOf(
    { y -> "Retrieving $y" },
    { y -> "Unpacking your $y" },
    { y -> "Sorting through $y" },
    { y -> "Catching up on $y" },
    { y -> "Bado tuko $y" },
    { y -> "Tallying up $y" },
)

private val creativeLines: List<String> = listOf(
    "Counting every bob",
    "Following the money",
    "Matching merchants",
    "Reading your mobile money texts",
    "Pole pole…",
    "Sorting sent from received",
    "Tukiendelea…",
    "Crunching the numbers",
)

/** Before any batch reports a year. */
private val readingLines: List<String> = listOf(
    "Reading your message history",
    "Tunasoma messages zako",
    "Going through your texts",
    "Opening your inbox",
)

private val finishingLines: List<String> = listOf(
    "Almost there",
    "Bado kidogo",
    "Tunamaliza",
    "Nearly done",
)

/**
 * Deterministic from (tick, year, fraction). Even ticks show a year line, odd ticks a
 * creative line, so the year is woven through rather than parked on screen.
 */
private fun importCaption(tick: Int, year: Int?, fraction: Float?): String = when {
    fraction != null && fraction >= 0.92f -> finishingLines[Math.floorMod(tick, finishingLines.size)]
    year == null -> readingLines[Math.floorMod(tick, readingLines.size)]
    tick % 2 == 0 -> yearLines[Math.floorMod(tick / 2, yearLines.size)](year)
    else -> creativeLines[Math.floorMod(tick / 2, creativeLines.size)]
}

private val headerTimeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private val cardTimeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
private val headerDayFmt = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val sinceFmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

/** How long the finished total stays up before setup opens the app: the count-up, the check, a beat. */
private const val DONE_HOLD_MS = 2200L

/** A slow inbox query gives up after this and the sample stands in, so the card never stays blank. */
private const val LATEST_TIMEOUT_MS = 2500L

/**
 * The last setup step, shown while the inbox is read: the newest mobile-money message as Monies reads
 * it, the import's progress under it, then the total, after which [onOpen] runs by itself. [screen] is
 * the import's state from [com.kimaita.monies.ui.startupScreen]: an import shows progress, a failed one
 * offers [onRetry], and [StartupScreen.App] means it finished. When no message can be read, a sample
 * stands in and says so.
 */
@Composable
fun SetupScreen(
    screen: StartupScreen,
    loadLatest: suspend () -> LatestMessage?,
    loadSummary: suspend () -> ImportSummary,
    onRetry: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val import = screen as? StartupScreen.Import
    val failed = import?.failed == true
    val done = screen == StartupScreen.App

    var looked by remember { mutableStateOf(false) }
    var latest by remember { mutableStateOf<LatestMessage?>(null) }
    LaunchedEffect(Unit) {
        latest = orNull("latest message") { withTimeoutOrNull(LATEST_TIMEOUT_MS.milliseconds) { loadLatest() } }
        looked = true
    }
    val summary by produceState<ImportSummary?>(null, done) {
        value = if (done) orNull("import summary") { loadSummary() } else null
    }
    LaunchedEffect(done) {
        if (done) {
            delay(DONE_HOLD_MS.milliseconds)
            onOpen()
        }
    }
    val picture = remember(latest) { latest?.toPicture(LocalDate.now()) ?: samplePicture }
    val count by animateIntAsState(
        targetValue = summary?.count ?: 0,
        animationSpec = tween(900, easing = FastOutSlowInEasing),
        label = "count",
    )

    val finished = done && summary != null
    val headline = when {
        failed -> "Reading stopped"
        finished -> if (summary?.count == 0) "All set" else "All caught up"
        latest != null -> "That's one.\nNow the rest."
        else -> "Reading your\nmessages"
    }
    val body = when {
        failed -> "Try again to carry on."
        !finished -> ""
        summary?.count == 0 -> "No transactions found yet."
        else -> summary?.let { totalLine(count, it.since) }.orEmpty()
    }
    val textAlpha by animateFloatAsState(if (looked) 1f else 0f, tween(300), label = "text")

    OnboardingFrame(
        step = SETUP_STEPS - 1,
        button = if (failed) "Try again" else null,
        onClick = onRetry,
        modifier = modifier,
    ) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            MessageToTransaction(picture, play = looked)
            Spacer(Modifier.height(26.dp))
            Column(Modifier.graphicsLayer { alpha = textAlpha }) {
                Eyebrow(if (latest != null) "YOUR LATEST MESSAGE" else "AN EXAMPLE MESSAGE")
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OnbHeadline(headline, fontSize = 28.sp)
                    if (finished) DoneCheck()
                }
                if (body.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    OnbBody(body, Modifier.widthIn(max = 300.dp), fontSize = 14.5.sp)
                }
            }
            if (!failed) {
                Spacer(Modifier.height(18.dp))
                ImportProgress(import, done)
            }
        }
    }
}

/** Pops in once the count-up has had time to land. */
@Composable
private fun DoneCheck() {
    val scale = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(800.milliseconds)
        scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow))
    }
    Box(
        Modifier
            .size(28.dp)
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(R.drawable.check_24px),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** The caption, count and bar while reading; once [done], the bar alone, run to the end. */
@Composable
private fun ImportProgress(import: StartupScreen.Import?, done: Boolean) {
    val total = import?.total
    val fractionTarget = if (done) 1f
    else total?.takeIf { it > 0 }?.let { (import.processed.toFloat() / it).coerceIn(0f, 1f) }
    val fraction by animateFloatAsState(
        targetValue = fractionTarget ?: 0f,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "fraction",
    )
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(CAPTION_INTERVAL_MS.milliseconds)
            tick++
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (import != null && !done) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                AnimatedContent(
                    targetState = importCaption(tick, import.year, fractionTarget),
                    transitionSpec = { fadeIn(tween(350)) togetherWith fadeOut(tween(350)) },
                    label = "caption",
                    modifier = Modifier.weight(1f),
                ) { text ->
                    Text(text, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                }
                Text(
                    if (total != null) "%,d of %,d".format(Locale.ENGLISH, import.processed, total) else "%,d".format(Locale.ENGLISH, import.processed),
                    fontFamily = onbLabel(),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        val track = MaterialTheme.colorScheme.surfaceContainerHighest
        if (fractionTarget != null) {
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth(),
                trackColor = track,
                strokeCap = StrokeCap.Round,
            )
        } else {
            LinearProgressIndicator(Modifier.fillMaxWidth(), trackColor = track, strokeCap = StrokeCap.Round)
        }
    }
}

/** "3,412 transactions since March 2021." */
private fun totalLine(count: Int, since: LocalDateTime?): String {
    val noun = if (count == 1) "transaction" else "transactions"
    val sinceText = since?.let { " since ${it.format(sinceFmt)}" }.orEmpty()
    return "%,d %s%s.".format(Locale.ENGLISH, count, noun, sinceText)
}

/** Amounts in the card's details keep their cents, so they match the message above them. */
private fun exact(v: Double): String = String.format(Locale.ENGLISH, "%,.2f", v)

/** This message as the setup picture draws it: a header like the inbox's, the card, the fields the parser took. */
private fun LatestMessage.toPicture(today: LocalDate): MessagePicture {
    val t = transaction.transactionTime
    val day = when (t.toLocalDate()) {
        today -> "TODAY"
        today.minusDays(1) -> "YESTERDAY"
        else -> t.format(headerDayFmt).uppercase()
    }
    val name = subjectName?.toTitleCase() ?: typeLabel
    return MessagePicture(
        header = "${provider.displayName.uppercase()} · $day ${t.format(headerTimeFmt).uppercase()}",
        body = body,
        marks = fields,
        name = name,
        sub = "$typeLabel · ${t.format(cardTimeFmt)}",
        amount = (if (isIncome) "+" else "−") + formatAmount(transaction.amount),
        isIncome = isIncome,
        details = buildList {
            if (subjectName != null) add((if (isIncome) "FROM" else "TO") to name)
            add("AMOUNT" to exact(transaction.amount))
            if ("Cost" in fields) add("FEE" to exact(transaction.cost ?: 0.0))
            transaction.balance?.let { add("BALANCE AFTER" to exact(it)) }
        },
    )
}

/** Runs [block], logging and returning null if it fails; setup carries on with less to show. */
private suspend fun <T> orNull(what: String, block: suspend () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Timber.w(e, "Setup could not load the %s", what)
    null
}
