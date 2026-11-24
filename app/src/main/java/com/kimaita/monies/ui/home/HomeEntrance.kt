package com.kimaita.monies.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/** Ease-out with a long settle: close to a spring, without the overshoot. */
val SettleEasing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

/**
 * Set when setup hands over to the app, so the Home visit that follows arrives with a flourish: the
 * balance counts up, recent transactions come in one by one and the tip fades in last. Home clears it
 * once read, so later visits show plainly.
 */
val LocalHomeEntrance = compositionLocalOf<MutableState<Boolean>> { mutableStateOf(false) }

/** True for the one Home visit right after setup; reading it uses it up. */
@Composable
internal fun rememberHomeEntrance(): Boolean {
    val entrance = LocalHomeEntrance.current
    val play = remember { entrance.value }
    LaunchedEffect(Unit) { entrance.value = false }
    return play
}

/** [content] fading and rising into place [delayMillis] after it first appears when [play]; shown as is otherwise. */
@Composable
internal fun EntranceReveal(play: Boolean, delayMillis: Int, content: @Composable () -> Unit) {
    val state = remember { MutableTransitionState(!play).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = state,
        enter = fadeIn(tween(360, delayMillis)) +
                slideInVertically(tween(480, delayMillis, easing = SettleEasing)) { it / 3 },
    ) { content() }
}

/** [target] counted up from zero the first time it is known when [play]; [target] itself otherwise and afterwards. */
@Composable
internal fun countedUp(target: Double?, play: Boolean): Double? {
    val value = remember { Animatable(0f) }
    var counting by remember { mutableStateOf(play) }
    LaunchedEffect(target != null) {
        if (target == null) return@LaunchedEffect
        if (counting) value.animateTo(target.toFloat(), tween(800, delayMillis = 250, easing = SettleEasing))
        counting = false
    }
    return if (counting && target != null) value.value.toDouble() else target
}
