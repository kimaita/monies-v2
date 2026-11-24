package com.kimaita.monies

import android.Manifest
import android.content.pm.PackageManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.kimaita.monies.data.TransactionsRepository
import com.kimaita.monies.models.ThemeMode
import com.kimaita.monies.services.SmsContentObserver
import com.kimaita.monies.services.SmsSyncer
import com.kimaita.monies.ui.MainScaffold
import com.kimaita.monies.ui.AppGate
import com.kimaita.monies.ui.SmsSyncProgress
import com.kimaita.monies.ui.StartupScreen
import com.kimaita.monies.ui.appGate
import com.kimaita.monies.ui.home.LocalHomeEntrance
import com.kimaita.monies.ui.home.SettleEasing
import com.kimaita.monies.ui.onboarding.OnboardingScreen
import com.kimaita.monies.ui.onboarding.SetupScreen
import com.kimaita.monies.ui.onboarding.SmsAsk
import com.kimaita.monies.ui.rememberSmsImportProgress
import com.kimaita.monies.ui.shouldStartFirstRunImport
import com.kimaita.monies.ui.startupScreen
import com.kimaita.monies.ui.theme.AppTheme
import com.kimaita.monies.worker.SmsSyncWorker
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var repository: TransactionsRepository

    @Inject
    lateinit var smsSyncer: SmsSyncer

    @Inject
    lateinit var smsContentObserver: SmsContentObserver

    /**
     * Only SMS access is asked for. Notifications are not: the import and export still run as
     * foreground work without them (Android then lists them in its active-apps panel instead of the
     * notification shade), and both screens show their own progress.
     */
    private val permissionsToRequest = arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            var themeMode by remember { mutableStateOf(ThemeMode.SYSTEM) }
            AppTheme(themeMode) {
                val scope = rememberCoroutineScope()
                var onboardingComplete by remember { mutableStateOf<Boolean?>(null) }
                var hasRequiredPermissions by remember { mutableStateOf(checkPermissions()) }
                var smsAsk by rememberSaveable { mutableStateOf(SmsAsk.FIRST) }
                val homeEntrance = remember { mutableStateOf(false) }

                LaunchedEffect(Unit) {
                    val startup = repository.startupState()
                    themeMode = startup.theme
                    onboardingComplete = startup.onboardingComplete
                    repository.themeMode.collect { themeMode = it }
                }

                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                    hasRequiredPermissions = checkPermissions()
                }
                val permissionsLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) { result ->
                    hasRequiredPermissions = checkPermissions()
                    if (!hasRequiredPermissions && result.isNotEmpty()) {
                        smsAsk = if (shouldShowRequestPermissionRationale(Manifest.permission.READ_SMS))
                            SmsAsk.REFUSED else SmsAsk.BLOCKED
                    }
                }

                val importProgress by rememberSmsImportProgress(applicationContext)
                val noImportWork = importProgress == SmsSyncProgress.Idle
                val firstRun by produceState<Boolean?>(null, noImportWork) {
                    value = null
                    value = repository.isFirstRun()
                }
                val screen = startupScreen(importProgress, firstRun)

                if (hasRequiredPermissions) {
                    val startImport = shouldStartFirstRunImport(importProgress, firstRun)
                    LaunchedEffect(startImport) {
                        if (startImport) SmsSyncWorker.enqueueImport(applicationContext, firstRun = true)
                    }
                    LaunchedEffect(screen == StartupScreen.Blank) {
                        if (screen == StartupScreen.App) smsSyncer.syncAll()
                    }
                    ObserveIncomingSms(smsContentObserver)
                }

                val gate = appGate(onboardingComplete, hasRequiredPermissions, screen)
                AnimatedContent(
                    targetState = gate,
                    contentKey = { it::class },
                    transitionSpec = { gateTransition() },
                    label = "gate",
                ) { g ->
                    when (g) {
                        AppGate.Blank -> Box(
                            Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surface)
                        )

                        is AppGate.Intro -> OnboardingScreen(
                            startAtAllow = g.startAtAllow,
                            ask = smsAsk,
                            onAllow = {
                                if (smsAsk == SmsAsk.BLOCKED) startActivity(
                                    Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.fromParts("package", packageName, null)
                                    )
                                )
                                else permissionsLauncher.launch(permissionsToRequest)
                            },
                        )

                        AppGate.Setup -> SetupScreen(
                            screen = screen,
                            loadLatest = smsSyncer::latestMessage,
                            loadSummary = repository::importSummary,
                            onRetry = { SmsSyncWorker.enqueueImport(applicationContext, firstRun = true) },
                            onOpen = {
                                homeEntrance.value = true
                                scope.launch { repository.setOnboardingComplete() }
                                onboardingComplete = true
                            },
                        )

                        AppGate.App -> CompositionLocalProvider(LocalHomeEntrance provides homeEntrance) {
                            MainScaffold()
                        }
                    }
                }
            }
        }
    }

    private fun checkPermissions(): Boolean {
        return ContextCompat.checkSelfPermission(
            this, Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED
    }
}


@Composable
private fun ObserveIncomingSms(observer: SmsContentObserver) {
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            observer.start()
            try {
                awaitCancellation()
            } finally {
                observer.stop()
            }
        }
    }
}

/**
 * Leaving setup for the app: setup lifts away while the app rises into place a beat behind it. Every
 * other change of top-level screen is a plain cross-fade.
 */
private fun AnimatedContentTransitionScope<AppGate>.gateTransition(): ContentTransform =
    if (initialState == AppGate.Setup && targetState == AppGate.App) {
        (fadeIn(tween(480, delayMillis = 140)) +
                slideInVertically(tween(680, delayMillis = 140, easing = SettleEasing)) { it / 16 } +
                scaleIn(tween(680, delayMillis = 140, easing = SettleEasing), initialScale = 0.98f)) togetherWith
                (fadeOut(tween(420)) +
                        slideOutVertically(tween(560, easing = SettleEasing)) { -it / 12 } +
                        scaleOut(tween(560, easing = SettleEasing), targetScale = 0.96f))
    } else {
        fadeIn(tween(300)) togetherWith fadeOut(tween(300))
    }
