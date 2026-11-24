package com.kimaita.monies.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch

/**
 * The first two setup steps: the welcome page and the page that asks for SMS access, which can be
 * swiped between. [startAtAllow] opens on the second, for someone who finished setup before but has
 * since taken the permission away. [onAllow] runs when the second page's button is pressed in the
 * [ask] state shown.
 */
@Composable
fun OnboardingScreen(
    startAtAllow: Boolean,
    ask: SmsAsk,
    onAllow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState(initialPage = if (startAtAllow) 1 else 0, pageCount = { 2 })
    val scope = rememberCoroutineScope()
    val onAllowPage = pagerState.currentPage == 1

    BackHandler(enabled = onAllowPage && !startAtAllow) {
        scope.launch { pagerState.animateScrollToPage(0) }
    }

    OnboardingFrame(
        step = pagerState.currentPage,
        button = if (onAllowPage) ask.buttonLabel() else "Next",
        onClick = { if (onAllowPage) onAllow() else scope.launch { pagerState.animateScrollToPage(1) } },
        modifier = modifier,
    ) {
        HorizontalPager(state = pagerState, modifier = Modifier.weight(1f)) { page ->
            when (page) {
                0 -> HeroPage(
                    active = pagerState.currentPage == 0,
                    parallax = { (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction }
                )

                else -> AllowPage(active = pagerState.currentPage == 1, ask = ask)
            }
        }
    }
}
