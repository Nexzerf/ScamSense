package com.scamsense.app.calls

import android.net.Uri
import android.os.Build
import android.telecom.CallRedirectionService
import android.telecom.PhoneAccountHandle
import androidx.annotation.RequiresApi
import com.scamsense.app.ScamSenseApplication
import com.scamsense.app.guard.ProtectionStats
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Sees every outgoing call (holder of the call-redirection role, Android 10+) and cancels
 * the ones to scam numbers. Never changes or reroutes a call; emergency numbers never
 * reach this service.
 */
@RequiresApi(Build.VERSION_CODES.Q)
class CallBackGuardService : CallRedirectionService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onPlaceCall(handle: Uri, initialPhoneAccount: PhoneAccountHandle, allowInteractiveResponse: Boolean) {
        val number = handle.schemeSpecificPart.orEmpty()
        scope.launch {
            // Must answer within a few seconds; settings normally load in milliseconds.
            val settings = withTimeoutOrNull(2_000) {
                (application as ScamSenseApplication).container.settingsRepository.ensureLoaded()
            }
            val block = settings != null && settings.blockCallBack &&
                CallBackGuard.isScamNumber(number, settings.blockedNumbers) && !CallBackGuard.isAllowed(this@CallBackGuardService, number)
            if (!block) { placeCallUnmodified(); return@launch }
            cancelCall()
            ProtectionStats.record(this@CallBackGuardService, ProtectionStats.Event.CALL_BACK_BLOCKED)
            CallBackGuard.showWarning(this@CallBackGuardService, number)
            if (settings.saveHistory) (application as ScamSenseApplication).container.blockedCallLog.add(
                com.scamsense.app.data.BlockedCall(number, System.currentTimeMillis(), outgoing = true, why = "หยุดการโทรกลับหาเบอร์มิจฉาชีพ"))
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
