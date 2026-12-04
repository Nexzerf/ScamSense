package com.scamsense.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scamsense.app.ui.ScamSenseRoot
import com.scamsense.app.ui.theme.ScamSenseTheme
import com.scamsense.app.ui.theme.isAppInDarkTheme
import com.scamsense.app.util.Intents
import com.scamsense.app.calls.CallNotifications
import androidx.activity.compose.setContent

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels { MainViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        // System splash hands over immediately to the in-app branded loading screen.
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        if (savedInstanceState == null) handleShareIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            ScamSenseTheme(
                darkTheme = isAppInDarkTheme(settings.themeMode),
                textScale = settings.textScale.factor,
            ) {
                ScamSenseRoot(viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Keep the call-listening helper running (no-op unless live listening was set up).
        runCatching {
            com.scamsense.app.livecall.HelperStarter.watchWifi(this)
            com.scamsense.app.livecall.HelperStarter.ensureAsync(this)
            Thread { runCatching { com.scamsense.app.livecall.SpeechModel.removeLegacy(applicationContext) } }.start()
            // A scam-like call ended while the transfer guard could not start from the background.
            com.scamsense.app.guard.TransferGuard.resumeIfNeeded(this, viewModel.settings.value.transferGuard)
            // Another browser was chosen as default: link checking is off, hide the link opener again.
            com.scamsense.app.guard.LinkGuard.disableIfNotDefault(this)
            // Background check for risky apps (and the weekly caregiver summary).
            com.scamsense.app.guard.DailyCheckJob.schedule(this)
        }
    }

    public override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action == CallNotifications.ACTION_CHECK_CALL) {
            viewModel.requestVoiceCheck()
            return
        }
        if (intent?.action == com.scamsense.app.guard.MessageWatchService.ACTION_OPEN_RESULT) {
            viewModel.openHistoryAt(intent.getLongExtra(com.scamsense.app.guard.MessageWatchService.EXTRA_AT, 0L))
            return
        }
        if (intent?.action == CallNotifications.ACTION_OPEN_BLOCKED) {
            viewModel.requestBlockedList()
            return
        }
        if (intent?.action == com.scamsense.app.guard.AppScanNotifier.ACTION_OPEN_APP_SCAN) {
            viewModel.requestAppScan()
            return
        }
        viewModel.onSharedText(Intents.extractSharedText(intent))
    }
}
