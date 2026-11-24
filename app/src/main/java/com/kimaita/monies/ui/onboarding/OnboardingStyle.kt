package com.kimaita.monies.ui.onboarding

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import com.kimaita.monies.ui.theme.MoniesTheme
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun onbLabel(): FontFamily? = MaterialTheme.typography.labelSmall.fontFamily

@Composable
fun onbDisplay(): FontFamily? = MaterialTheme.typography.titleLarge.fontFamily

/** Fades and slides [content] in once [active], [index] x 120 ms after the page appears; hides it again when the page leaves. */
@Composable
fun Reveal(active: Boolean, index: Int, durationMillis: Int, content: @Composable () -> Unit) {
    var show by remember(active) { mutableStateOf(false) }
    LaunchedEffect(active) {
        if (active) {
            delay((120L * index).milliseconds); show = true
        } else show = false
    }
    AnimatedVisibility(
        show,
        enter = fadeIn(tween(durationMillis)) + slideInVertically(tween(durationMillis)) { it / 4 }) {
        content()
    }
}

@Composable
fun Modifier.onbCard(): Modifier = this
    .shadow(4.dp, RoundedCornerShape(18.dp), clip = false)
    .clip(RoundedCornerShape(18.dp))
    .background(MaterialTheme.colorScheme.surfaceContainerLow)
    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
    .padding(horizontal = 15.dp, vertical = 13.dp)

@Composable
fun Eyebrow(text: String, color: Color = MoniesTheme.extra.outflow) =
    Text(text, fontFamily = onbLabel(), fontSize = 12.sp, letterSpacing = 1.7.sp, color = color)

@Composable
fun OnbHeadline(text: String, fontSize: TextUnit = 34.sp, modifier: Modifier = Modifier) =
    Text(
        text,
        modifier,
        fontFamily = onbDisplay(),
        fontWeight = FontWeight.Bold,
        fontSize = fontSize,
        lineHeight = fontSize * 1.05f,
        letterSpacing = (-1).sp,
        color = MaterialTheme.colorScheme.onSurface
    )

@Composable
fun OnbBody(text: String, modifier: Modifier = Modifier, fontSize: TextUnit = 15.5.sp) =
    Text(
        text,
        modifier,
        fontSize = fontSize,
        lineHeight = fontSize * 1.5f,
        color = MaterialTheme.colorScheme.onSurface
    )

/** How many steps setup has: welcome, allow messages, read them. */
const val SETUP_STEPS = 3

/**
 * A setup screen: [content] above the step dots (at [step], counted from 0) and one wide button reading
 * [button]. With no [button] its space is kept empty, so the screen does not shift when one appears.
 */
@Composable
fun OnboardingFrame(
    step: Int,
    button: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(modifier = modifier, containerColor = MaterialTheme.colorScheme.surface) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Column(Modifier.weight(1f), content = content)
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 26.dp)
                    .padding(top = 6.dp, bottom = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                StepIndicator(step)
                Spacer(Modifier.height(20.dp))
                if (button == null) Spacer(Modifier.height(56.dp)) else Button(
                    onClick = onClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                ) {
                    Text(button, fontFamily = onbDisplay(), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                }
            }
        }
    }
}

@Composable
private fun StepIndicator(current: Int) {
    Row(
        Modifier.semantics { contentDescription = "Step ${current + 1} of $SETUP_STEPS" },
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        repeat(SETUP_STEPS) { i ->
            val selected = i == current
            val w by animateDpAsState(if (selected) 28.dp else 8.dp, label = "w")
            val c by animateColorAsState(
                if (selected) MoniesTheme.extra.outflow else MaterialTheme.colorScheme.outlineVariant,
                label = "c"
            )
            Box(
                Modifier
                    .height(8.dp)
                    .width(w)
                    .clip(CircleShape)
                    .background(c)
            )
        }
    }
}
