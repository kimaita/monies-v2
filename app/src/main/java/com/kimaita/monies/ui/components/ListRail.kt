package com.kimaita.monies.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimaita.monies.services.LONG_LIST
import com.kimaita.monies.services.RailIndex
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * A scrollbar over the right edge of a long list. While the list scrolls, a thumb shows with the
 * marks of [rail] (years, months or amounts) along a line; dragging the thumb jumps through the list
 * with the month or amount of the top row in a bubble, and tapping a mark goes to its first row. It
 * hides 1.5 s after scrolling stops, and lists shorter than [LONG_LIST] rows get none. [firstRow] is
 * the list index of the first row [rail] counts, after any items above the rows such as headers.
 * Marks that would crowd one another are dropped, so larger text shows fewer.
 */
@Composable
fun ListRail(state: LazyListState, rail: RailIndex, firstRow: Int, modifier: Modifier = Modifier) {
    if (rail.total < LONG_LIST) return
    val cs = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    val scrolling = state.isScrollInProgress
    LaunchedEffect(scrolling, dragging) {
        if (scrolling || dragging) shown = true
        else {
            delay(1500)
            shown = false
        }
    }
    val fade by animateFloatAsState(if (shown) 1f else 0f, label = "rail")
    if (fade == 0f) return

    val row by remember(firstRow) { derivedStateOf { (state.firstVisibleItemIndex - firstRow).coerceAtLeast(0) } }
    val onScreen by remember { derivedStateOf { state.layoutInfo.visibleItemsInfo.size } }
    val span = (rail.total - onScreen).coerceAtLeast(1)

    BoxWithConstraints(modifier.fillMaxSize()) {
        val pad = 8.dp
        val thumbH = if (dragging) 36.dp else 28.dp
        val track = (maxHeight - pad * 2 - thumbH).coerceAtLeast(1.dp)
        fun yOf(r: Int): Dp = pad + track * (r.toFloat() / span).coerceIn(0f, 1f)
        val markH = with(density) { 16.sp.toDp() } + 6.dp
        val gap = with(density) { 24.sp.toDp() }
        val marks = remember(rail, track, span, gap) {
            var last = (-1000).dp
            rail.marks.filter { m -> (yOf(m.row) - last >= gap).also { if (it) last = yOf(m.row) } }
        }

        Canvas(Modifier.align(Alignment.TopEnd).fillMaxHeight().width(14.dp).alpha(fade)) {
            val x = size.width - 7.dp.toPx()
            val half = thumbH.toPx() / 2
            drawLine(cs.outlineVariant, Offset(x, pad.toPx() + half), Offset(x, size.height - pad.toPx() - half), 1.dp.toPx())
            if (rail.monthStarts.size > 1 && track / rail.monthStarts.size >= 3.dp) {
                rail.monthStarts.forEach { r -> drawCircle(cs.outline, 1.5.dp.toPx(), Offset(x, yOf(r).toPx() + half)) }
            }
        }
        marks.forEach { m ->
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-18).dp, y = yOf(m.row) + thumbH / 2 - markH / 2)
                    .height(markH)
                    .alpha(fade * if (dragging) 0.35f else 1f)
                    .clip(RoundedCornerShape(50))
                    .background(cs.surfaceContainerHigh)
                    .clickable { scope.launch { state.scrollToItem(firstRow + m.row) } }
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(m.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, maxLines = 1)
            }
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = (-4).dp, y = yOf(row))
                .size(width = if (dragging) 8.dp else 6.dp, height = thumbH)
                .alpha(fade)
                .clip(RoundedCornerShape(4.dp))
                .background(if (dragging) cs.primary else cs.onSurfaceVariant)
        )
        if (dragging) {
            val bubbleH = with(density) { 24.sp.toDp() } + 20.dp
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-40).dp, y = yOf(row) + thumbH / 2 - bubbleH / 2)
                    .height(bubbleH)
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomEnd = 4.dp, bottomStart = 24.dp))
                    .background(cs.primaryContainer)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    rail.label(row), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    color = cs.onPrimaryContainer, maxLines = 1,
                )
            }
        }

        val jump by rememberUpdatedState { y: Float ->
            val frac = ((y - with(density) { (pad + thumbH / 2).toPx() }) / with(density) { track.toPx() }).coerceIn(0f, 1f)
            (frac * span).roundToInt().coerceIn(0, rail.total - 1)
        }
        val drag = remember { object { var job: Job? = null } }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .fillMaxHeight()
                .width(28.dp)
                .pointerInput(firstRow) {
                    fun go(y: Float) {
                        val target = firstRow + jump(y)
                        drag.job?.cancel()
                        drag.job = scope.launch { state.scrollToItem(target) }
                    }
                    detectVerticalDragGestures(
                        onDragStart = { dragging = true; go(it.y) },
                        onDragEnd = { dragging = false },
                        onDragCancel = { dragging = false },
                    ) { change, _ ->
                        change.consume()
                        go(change.position.y)
                    }
                }
        )
    }
}
