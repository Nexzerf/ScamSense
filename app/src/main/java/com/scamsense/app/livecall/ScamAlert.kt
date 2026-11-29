package com.scamsense.app.livecall

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.scamsense.app.ui.alert.ScamAlertActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The full-screen "stop, this is a scam" warning shown over the call screen.
 * [LiveCallService] owns the call; [ScamAlertActivity] only shows this state and sends
 * the user's choices (hang up now / keep talking) back to the service.
 */
object ScamAlert {

    enum class Phase {
        /** Scam likely; the user decides (auto hang-up is off). */
        WARNING,
        /** Hanging up after a short countdown the user can cancel. */
        COUNTDOWN,
        HUNG_UP,
        HANG_UP_FAILED,
        /** The call ended some other way (the other side or the user hung up). */
        CALL_ENDED,
    }

    enum class CaregiverStatus { OFF, NO_CAREGIVER, NO_PERMISSION, SENDING, SENT, FAILED }

    data class State(
        val caller: String,
        val reason: String,
        val scamType: String?,
        val score: Int,
        val phase: Phase,
        /** Wall-clock time of the automatic hang-up while [phase] is COUNTDOWN. */
        val hangUpAt: Long = 0L,
        val caregiverName: String = "",
        val caregiverPhone: String = "",
        val caregiverEmail: String = "",
        val sms: CaregiverStatus = CaregiverStatus.OFF,
        /** The message sent (or to send) to the caregiver. */
        val message: String = "",
        /** Preview from the setup screen: buttons don't touch a real call. */
        val demo: Boolean = false,
    ) {
        val callOver get() = phase == Phase.HUNG_UP || phase == Phase.CALL_ENDED
    }

    private val _state = MutableStateFlow<State?>(null)
    val state: StateFlow<State?> = _state.asStateFlow()

    fun post(s: State) { _state.value = s }

    fun update(f: (State) -> State) = _state.update { it?.let(f) }

    fun dismiss() { _state.value = null }

    /** "Display over other apps": lets the warning open on top of the call screen. */
    fun canShowOnTop(context: Context): Boolean =
        Settings.canDrawOverlays(context)

    private fun intent(context: Context) = Intent(context, ScamAlertActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_USER_ACTION)

    /** Opens the warning. From the background this needs [canShowOnTop]; the notification's full-screen intent covers the rest. */
    fun show(context: Context): Boolean = runCatching { context.startActivity(intent(context)); true }.getOrDefault(false)

    fun fullScreenIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(context, 77, intent(context), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** Preview for the family during setup. */
    fun demo(context: Context, caregiverName: String, caregiverPhone: String, caregiverEmail: String) {
        val now = System.currentTimeMillis()
        post(
            State(
                caller = "02-123-4567", reason = "อ้างเป็นเจ้าหน้าที่ตำรวจ และให้โอนเงินไป \"บัญชีปลอดภัย\"",
                scamType = "แก๊งคอลเซ็นเตอร์อ้างเป็นตำรวจ", score = 96, phase = Phase.COUNTDOWN, hangUpAt = now + 5_000,
                caregiverName = caregiverName, caregiverPhone = caregiverPhone, caregiverEmail = caregiverEmail,
                sms = if (caregiverPhone.isBlank()) CaregiverStatus.NO_CAREGIVER else CaregiverStatus.SENT,
                message = CaregiverAlert.message("02-123-4567", "แก๊งคอลเซ็นเตอร์อ้างเป็นตำรวจ", now, true),
                demo = true,
            ),
        )
        show(context)
    }
}
