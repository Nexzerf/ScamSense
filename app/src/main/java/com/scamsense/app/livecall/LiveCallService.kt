package com.scamsense.app.livecall

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.tts.TextToSpeech
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.scamsense.app.MainActivity
import com.scamsense.app.R
import com.scamsense.app.ScamSenseApplication
import com.scamsense.app.data.withBlocked
import com.scamsense.core.engine.RiskLevel
import com.scamsense.core.engine.TextNormalizer
import com.scamsense.core.live.LiveCallMonitor
import com.scamsense.core.live.LiveCallStats
import com.scamsense.core.live.SpeechChunker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

/**
 * Listens to the other party during a call from an unknown number and warns — or hangs
 * up — as soon as the conversation matches a scam script.
 *
 * Pipeline: shell-uid helper process via Shizuku (VOICE_DOWNLINK PCM) → pipe → [SpeechChunker] →
 * speech-to-text (Thai Zipformer, on device) → [LiveCallMonitor] (same engine as the app) → action.
 * Audio is never written to storage; only the final verdict and a masked transcript
 * preview are kept in the encrypted history.
 */
@RequiresApi(Build.VERSION_CODES.R) // started only on Android 11+ (see ScamCallScreeningService)
class LiveCallService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var audio: ShellAudio.Stream? = null
    private val audioLock = Any()
    private var captureJob: Job? = null
    private var sttJob: Job? = null
    private var timeoutJob: Job? = null
    private var hangUpJob: Job? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var monitor = LiveCallMonitor()
    private var caller = ""
    private var answered = false
    private val phase = CallPhaseTracker()
    private var watching = false
    @Volatile private var finished = false
    /** Speech-to-text is CPU-heavy: give it its own thread so it never starves other coroutines. */
    private val sttDispatcher = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "OnTumMai-STT").apply { priority = Thread.NORM_PRIORITY - 1 }
    }.asCoroutineDispatcher()
    private var callbackRegistration: Any? = null
    /** Loudest sample seen so far: tells "the phone gives us silence" apart from "nobody spoke". */
    @Volatile private var peak = 0
    private var silenceJob: Job? = null
    private var switchJob: Job? = null
    /** Set while a switch to VOICE_CALL may happen; completes with the new stream, or null. */
    @Volatile private var replacement: kotlinx.coroutines.CompletableDeferred<ShellAudio.Stream?>? = null
    /** The full-screen warning and caregiver SMS happen once per call. */
    @Volatile private var alertRaised = false
    @Volatile private var alertPhase = ScamAlert.Phase.WARNING
    /** The speech model, loaded while the phone rings so listening starts the moment it is answered. */
    private var preload: kotlinx.coroutines.Deferred<SpeechToText?>? = null
    /** Timing of this call, written to the diagnostics log when it ends. */
    private var stats: LiveCallStats? = null
    private var statsModel = ""
    /** What the caller says, floating over the call screen (null when turned off or not allowed). */
    @Volatile private var caption: CaptionOverlay? = null

    /** A finished utterance and when the speaker stopped (for the "behind the caller" timing). */
    private class Utterance(val pcm: FloatArray, val endedAt: Long)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_WATCH -> startWatching(intent.getStringExtra(EXTRA_CALLER).orEmpty())
            ACTION_HANG_UP -> hangUpNow()
            ACTION_CANCEL_HANG_UP -> {
                hangUpJob?.cancel(); hangUpJob = null
                ScamAlert.update { it.copy(phase = ScamAlert.Phase.WARNING) }
                notifyStatus("ยกเลิกการวางสายอัตโนมัติแล้ว", RiskLevel.DANGEROUS, withActions = true)
            }
            ACTION_SHOW_CAPTION -> { caption?.reopen(); refreshStatus() }
            ACTION_STOP -> finish()
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    // ------------------------------------------------------------------ lifecycle

    private fun startWatching(display: String) {
        if (watching || finished) return // a second WATCH for the same call is ignored
        watching = true
        caller = display
        ensureChannel(this)
        val n = buildNotification("OnTumMai พร้อมฟังสายนี้", "สายจาก ${display.ifBlank { "เบอร์ที่ไม่รู้จัก" }} — จะเริ่มตรวจเมื่อรับสาย", RiskLevel.SAFE, false)
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, n,
                if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        } catch (_: RuntimeException) {
            stopSelf(); return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            finish(); return
        }
        // While it rings, make sure the shell helper is up so listening starts instantly on answer.
        HelperStarter.ensureAsync(this)
        listenToCallState()
        initTts()
        // Loading the model takes a moment: do it while it rings.
        preload = scope.async(sttDispatcher) { SpeechModel.load(this@LiveCallService) }
        // The AI model (its call head reads the conversation) also loads while it rings, if downloaded.
        scope.launch(Dispatchers.IO) {
            val settings = (application as ScamSenseApplication).container.settingsRepository.ensureLoaded()
            runCatching { com.scamsense.app.ai.MessageAi.current(this@LiveCallService, settings.messageAi) }
        }
        // Ringing that is never answered: give up after a while.
        timeoutJob = scope.launch { delay(RING_TIMEOUT_MS); if (!answered) finish() }
    }

    private fun onCallState(state: Int) {
        when (phase.on(state)) {
            CallPhaseTracker.Event.ANSWERED -> { answered = true; timeoutJob?.cancel(); beginCapture() }
            CallPhaseTracker.Event.ENDED -> finish()
            CallPhaseTracker.Event.NONE -> Unit
        }
    }

    private fun beginCapture() {
        scope.launch {
            val settings = (application as ScamSenseApplication).container.settingsRepository.ensureLoaded()
            monitor = LiveCallMonitor(analyzer = (application as ScamSenseApplication).container.analyzer, autoHangUp = settings.liveAutoHangUp)
            if (settings.liveCaptions && ScamAlert.canShowOnTop(this@LiveCallService) && !finished) {
                val c = CaptionOverlay(this@LiveCallService)
                c.onUserClosed = { refreshStatus() } // adds "แสดงคำพูดบนจอ" to the notification
                caption = c
                launch { ScamAlert.onScreen.collect { c.alertOnScreen(it) } }
                if (finished) { c.remove(); caption = null } // the call ended meanwhile
            }
            if (!SpeechModel.isInstalled(this@LiveCallService) || !SpeechModel.isAvailable) {
                notifyStatus("ยังฟังไม่ได้: ไม่มีโมเดลแปลงเสียง", RiskLevel.SUSPICIOUS, false); return@launch
            }
            if (!ShellAudio.isAvailable(this@LiveCallService)) {
                notifyStatus("ยังฟังไม่ได้: ยังไม่ได้ตั้งค่าการฟังในหน้าป้องกันสายโทร", RiskLevel.SUSPICIOUS, false); return@launch
            }
            notifyStatus("กำลังเตรียมการฟัง…", RiskLevel.SAFE, false)
            val opened = kotlinx.coroutines.withContext(Dispatchers.IO) {
                ShellAudio.open(this@LiveCallService, MediaRecorder.AudioSource.VOICE_DOWNLINK, SAMPLE_RATE)
            }
            when (opened) {
                is ShellAudio.Opened.Failed -> notifyStatus(
                    if (opened.reason == "no-audio-source") "เครื่องนี้ไม่อนุญาตให้ฟังเสียงในสาย"
                    else "ยังฟังไม่ได้ (รหัส: ${opened.reason})",
                    RiskLevel.SUSPICIOUS, false,
                )
                is ShellAudio.Opened.Ok -> {
                    // The call may have ended while the helper was starting: hand the stream
                    // over under the same lock finish() uses, so it is never left recording.
                    val keep = synchronized(audioLock) { if (finished) false else { audio = opened.stream; true } }
                    if (!keep) { opened.stream.close(); return@launch }
                    stream(opened.stream)
                }
            }
        }
    }

    private fun stream(audioStream: ShellAudio.Stream) {
        notifyStatus("กำลังฟังและตรวจสายนี้…", RiskLevel.SAFE, false)
        // Some phones hand the shell an all-zero stream for call audio. Say so instead of
        // staying silent, so the user knows this phone cannot be protected this way.
        silenceJob = scope.launch {
            delay(SILENCE_CHECK_MS)
            if (peak < SILENCE_PEAK) notifyStatus(
                "ยังไม่ได้ยินเสียงปลายสาย เครื่องนี้อาจปิดกั้นเสียงในสาย (ลองเปิดลำโพงแล้วพูดใหม่ หรือแจ้งผู้พัฒนา)",
                RiskLevel.SUSPICIOUS, false,
            )
        }

        // Some phones hand the shell an all-zero downlink stream. VOICE_CALL (both sides of the
        // call) often still works there: switch to it quickly instead of listening to nothing.
        if (audioStream.source == MediaRecorder.AudioSource.VOICE_DOWNLINK) {
            replacement = kotlinx.coroutines.CompletableDeferred()
            switchJob = scope.launch(Dispatchers.IO) { switchSourceIfSilent(audioStream) }
        }

        val callStats = LiveCallStats().also { stats = it; statsModel = SpeechModel.ID }
        // If transcription falls behind, utterances wait here and are decoded together (see
        // LiveCallStats.join); only a very long backlog drops the oldest.
        val utterances = Channel<Utterance>(UTTERANCE_QUEUE, BufferOverflow.DROP_OLDEST)
        // A look at a long sentence while it is still being spoken, so a warning does not wait
        // for the caller to pause. Newest look wins; finished speech first.
        val partials = Channel<FloatArray>(Channel.CONFLATED)
        captureJob = scope.launch(Dispatchers.IO) {
            val chunker = SpeechChunker(sampleRate = SAMPLE_RATE)
            var current: ShellAudio.Stream = audioStream
            while (isActive) {
                readPcm(current, chunker, utterances, partials, callStats)
                // The stream ended: either the call is over, or the source was switched.
                val next = replacement?.takeIf { !finished }?.let { r -> withTimeoutOrNull(SWITCH_WAIT_MS) { r.await() } }
                replacement = null
                if (next == null || finished) break
                current = next
            }
            chunker.flush()?.let { callStats.heard(); utterances.trySend(Utterance(it, System.currentTimeMillis())) }
            utterances.close()
        }
        sttJob = scope.launch(sttDispatcher) {
            val stt = runCatching { preload?.await() }.getOrNull().also { preload = null }
                ?: SpeechModel.load(this@LiveCallService)
            if (stt == null) {
                notifyStatus("โหลดโมเดลแปลงเสียงไม่สำเร็จ", RiskLevel.SUSPICIOUS, false)
                return@launch
            }
            stt.use { w ->
                var held: Utterance? = null
                while (true) {
                    // Finished utterances always go first (select prefers the first clause).
                    val first: Utterance? = held
                    held = null
                    val got: Any = first ?: select<Any> {
                        utterances.onReceiveCatching { r -> r.getOrNull() ?: Unit }
                        partials.onReceive { it }
                    }
                    when (got) {
                        is Utterance -> {
                            partials.tryReceive() // a look at the sentence that just finished is stale
                            // Whatever queued meanwhile is decoded with it, up to MAX_BATCH_SAMPLES.
                            val batch = arrayListOf(got)
                            var size = got.pcm.size
                            while (true) {
                                val more = utterances.tryReceive().getOrNull() ?: break
                                if (size + more.pcm.size > MAX_BATCH_SAMPLES) { held = more; break }
                                batch += more; size += more.pcm.size
                            }
                            val t0 = System.currentTimeMillis()
                            val pcm = LiveCallStats.join(batch.map { it.pcm }, BATCH_GAP_SAMPLES)
                            val text = w.transcribe(com.scamsense.core.live.AudioLevel.normalize(pcm))
                            val now = System.currentTimeMillis()
                            callStats.decoded(batch.size, now - t0, now - got.endedAt)
                            if (text.isNotBlank()) { caption?.line(text); handle(monitor.onTranscript(text), text, callStats) }
                        }
                        is FloatArray -> {
                            val text = w.transcribe(com.scamsense.core.live.AudioLevel.normalize(got))
                            callStats.partial()
                            if (text.isNotBlank()) { caption?.partial(text); handle(monitor.onPartial(text), text, callStats) }
                        }
                        else -> break // no more speech: the call ended
                    }
                }
            }
        }
    }

    private fun handle(u: LiveCallMonitor.Update, text: String, callStats: LiveCallStats) {
        callStats.action(u.action)
        // Show what was heard while nothing is wrong: proof that listening works.
        if (u.action == LiveCallMonitor.Action.NONE && monitor.latest?.level != RiskLevel.DANGEROUS &&
            hangUpJob == null
        ) notifyStatus("ได้ยินล่าสุด: \u201c${TextNormalizer.preview(text, 80)}\u201d", RiskLevel.SAFE, false)
        onUpdate(u)
    }

    /** Reads 16-bit little-endian PCM until the stream ends, feeding finished utterances on. */
    private fun kotlinx.coroutines.CoroutineScope.readPcm(
        stream: ShellAudio.Stream, chunker: SpeechChunker, utterances: Channel<Utterance>,
        partials: Channel<FloatArray>?, callStats: LiveCallStats,
    ) {
        val bytes = ByteArray(3_200)
        val shorts = ShortArray(bytes.size / 2 + 1)
        var carry = -1
        try {
            val input = stream.input
            while (isActive) {
                val n = input.read(bytes)
                if (n < 0) break
                var count = 0
                var i = 0
                if (carry >= 0 && n > 0) { shorts[count++] = ((bytes[0].toInt() shl 8) or carry).toShort(); i = 1; carry = -1 }
                while (i + 1 < n) { shorts[count++] = ((bytes[i + 1].toInt() shl 8) or (bytes[i].toInt() and 0xff)).toShort(); i += 2 }
                if (i < n) carry = bytes[i].toInt() and 0xff
                if (peak < SILENCE_PEAK) for (k in 0 until count) { val a = kotlin.math.abs(shorts[k].toInt()); if (a > peak) peak = a }
                val done = chunker.feed(shorts, count)
                for (u in done) { callStats.heard(); utterances.trySend(Utterance(u, System.currentTimeMillis())) }
                if (partials != null && done.isEmpty()) chunker.duePartial(PARTIAL_EVERY_MS)?.let { partials.trySend(it) }
            }
        } catch (_: java.io.IOException) {
            // helper closed the pipe (call ended, or the source was switched)
        }
    }

    /**
     * After [SOURCE_SWITCH_MS], if the downlink has carried nothing but digital silence, opens
     * VOICE_CALL and hands it to the capture loop through [replacement]. The old stream is
     * closed first (one helper stream at a time), which ends the loop's current read.
     */
    private suspend fun switchSourceIfSilent(downlink: ShellAudio.Stream) {
        val r = replacement ?: return
        delay(SOURCE_SWITCH_MS)
        if (finished || !shouldSwitchSource(downlink.source, peak)) { r.complete(null); return }
        com.scamsense.app.livecall.adb.AdbLog.add("downlink silent for ${SOURCE_SWITCH_MS / 1000} s: switching to VOICE_CALL")
        runCatching { downlink.close() }
        val opened = ShellAudio.open(this, MediaRecorder.AudioSource.VOICE_CALL, SAMPLE_RATE)
        val next = (opened as? ShellAudio.Opened.Ok)?.stream
        if (next == null) com.scamsense.app.livecall.adb.AdbLog.add("VOICE_CALL: ${(opened as ShellAudio.Opened.Failed).reason}")
        val kept = next?.let { n -> synchronized(audioLock) { if (finished) null else { audio = n; n } } }
        if (next != null && kept == null) runCatching { next.close() }
        if (kept != null) peak = 0
        r.complete(kept)
    }

    // ------------------------------------------------------------------ decisions

    private fun onUpdate(u: LiveCallMonitor.Update) {
        val r = u.result ?: return
        val why = r.signals.firstOrNull { it.weight > 0 }?.title.orEmpty()
        when (u.action) {
            LiveCallMonitor.Action.NONE -> Unit
            LiveCallMonitor.Action.CAUTION -> {
                caption?.level(RiskLevel.SUSPICIOUS)
                openRiskWindow(r, dangerous = false)
                vibrate(longArrayOf(0, 200, 150, 200))
                notifyStatus("ระวัง สายนี้น่าสงสัย: $why", RiskLevel.SUSPICIOUS, withActions = true)
            }
            LiveCallMonitor.Action.WARN -> {
                caption?.level(RiskLevel.DANGEROUS)
                openRiskWindow(r, dangerous = true)
                vibrate(longArrayOf(0, 500, 200, 500, 200, 500))
                speak("คำเตือนจากแอป โอนทำไม สายนี้อาจเป็นมิจฉาชีพ อย่าโอนเงิน และอย่าบอกรหัสใด ๆ")
                notifyStatus("อันตราย! อาจเป็นมิจฉาชีพ: $why", RiskLevel.DANGEROUS, withActions = true, fullScreen = true)
                raiseAlert(r, why, countdown = false)
            }
            LiveCallMonitor.Action.HANG_UP -> {
                if (hangUpJob != null) return // already counting down
                caption?.level(RiskLevel.DANGEROUS)
                openRiskWindow(r, dangerous = true)
                vibrate(longArrayOf(0, 800, 200, 800))
                speak("แอป โอนทำไม พบมิจฉาชีพ กำลังวางสายให้")
                notifyStatus("พบมิจฉาชีพ! จะวางสายให้ใน ${HANG_UP_DELAY_MS / 1000} วินาที (แตะยกเลิกได้)", RiskLevel.DANGEROUS,
                    withActions = true, countdown = true, fullScreen = true)
                raiseAlert(r, why, countdown = true)
                hangUpJob = scope.launch { delay(HANG_UP_DELAY_MS); hangUpNow() }
            }
        }
    }

    private fun hangUpNow() {
        hangUpJob?.cancel()
        scope.launch(Dispatchers.IO) {
            val ok = ShellAudio.endCall(this@LiveCallService)
            if (ok) com.scamsense.app.guard.ProtectionStats.record(this@LiveCallService, com.scamsense.app.guard.ProtectionStats.Event.HUNG_UP)
            ScamAlert.update { it.copy(phase = if (ok) ScamAlert.Phase.HUNG_UP else ScamAlert.Phase.HANG_UP_FAILED) }
            if (!ok) notifyStatus("วางสายอัตโนมัติไม่สำเร็จ กรุณากดวางสายเอง", RiskLevel.DANGEROUS, withActions = false)
        }
    }

    /**
     * Full-screen warning over the call screen, plus — once per call — an SMS to the
     * caregiver so the family can call back before any money moves.
     */
    private fun raiseAlert(r: com.scamsense.core.engine.RiskResult, why: String, countdown: Boolean) {
        val phase = if (countdown) ScamAlert.Phase.COUNTDOWN else ScamAlert.Phase.WARNING
        alertPhase = phase
        if (alertRaised) {
            // Escalation (warning -> countdown) while the warning is already up.
            ScamAlert.update { it.copy(phase = phase, hangUpAt = System.currentTimeMillis() + HANG_UP_DELAY_MS, reason = why.ifBlank { it.reason }) }
        } else {
            alertRaised = true
            com.scamsense.app.guard.ProtectionStats.record(this, com.scamsense.app.guard.ProtectionStats.Event.SCAM_CALL)
            scope.launch {
                val settings = (application as ScamSenseApplication).container.settingsRepository.ensureLoaded()
                val message = CaregiverAlert.message(caller, r.matchedScamType, System.currentTimeMillis(), countdown)
                val sms = when {
                    !settings.hasCaregiver -> ScamAlert.CaregiverStatus.NO_CAREGIVER
                    !settings.alertCaregiverSms -> ScamAlert.CaregiverStatus.OFF
                    !CaregiverAlert.hasSmsPermission(this@LiveCallService) -> ScamAlert.CaregiverStatus.NO_PERMISSION
                    else -> ScamAlert.CaregiverStatus.SENDING
                }
                ScamAlert.post(
                    ScamAlert.State(
                        caller = caller, reason = why, scamType = r.matchedScamType, score = r.score, phase = alertPhase,
                        hangUpAt = System.currentTimeMillis() + HANG_UP_DELAY_MS,
                        caregiverName = settings.caregiverName, caregiverPhone = settings.caregiverPhone,
                        caregiverEmail = settings.caregiverEmail, sms = sms, message = message,
                    ),
                )
                ScamAlert.show(this@LiveCallService)
                if (sms == ScamAlert.CaregiverStatus.SENDING) {
                    val res = kotlinx.coroutines.withContext(Dispatchers.IO) {
                        CaregiverAlert.sendSmsConfirmed(this@LiveCallService, settings.caregiverPhone, message)
                    }
                    com.scamsense.app.livecall.adb.AdbLog.add("caregiver SMS: ${res.outcome} ${res.detail}")
                    ScamAlert.update { it.copy(sms = if (res.sent) ScamAlert.CaregiverStatus.SENT else ScamAlert.CaregiverStatus.FAILED) }
                }
            }
        }
    }

    /**
     * Scam-like words on this call: for the next half hour, opening a banking app brings up
     * "stop before you transfer" (the scammer often walks the victim through the bank app).
     */
    private fun openRiskWindow(r: com.scamsense.core.engine.RiskResult, dangerous: Boolean) {
        scope.launch {
            val settings = (application as ScamSenseApplication).container.settingsRepository.ensureLoaded()
            val now = System.currentTimeMillis()
            com.scamsense.app.guard.TransferGuard.onRisk(this@LiveCallService, com.scamsense.app.guard.RiskWindow(
                startedAt = now,
                until = now + if (dangerous) com.scamsense.app.guard.RiskWindow.DANGEROUS_MS else com.scamsense.app.guard.RiskWindow.SUSPICIOUS_MS,
                who = caller, dangerous = dangerous, source = com.scamsense.app.guard.RiskWindow.Source.LIVE_CALL,
                scamType = r.matchedScamType,
            ), settings.transferGuard)
        }
    }

    // ------------------------------------------------------------------ finish

    private fun finish() {
        val stream = synchronized(audioLock) {
            if (finished) return
            finished = true
            audio
        }
        caption?.remove(); caption = null
        // The warning stays up after the call (with "call your family" buttons) until closed.
        ScamAlert.update {
            if (it.phase == ScamAlert.Phase.WARNING || it.phase == ScamAlert.Phase.COUNTDOWN) it.copy(phase = ScamAlert.Phase.CALL_ENDED) else it
        }
        scope.launch {
            silenceJob?.cancel()
            switchJob?.cancel()
            replacement?.complete(null)
            runCatching { stream?.close() }
            // Let the last utterances finish transcribing so the verdict is complete.
            withTimeoutOrNull(FINAL_STT_TIMEOUT_MS) { captureJob?.join(); sttJob?.join() }
            stats?.let { com.scamsense.app.livecall.adb.AdbLog.add(it.summary(statsModel)) }
            saveResult()
            unregisterCallState()
            tts?.shutdown()
            ServiceCompat.stopForeground(this@LiveCallService, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private suspend fun saveResult() {
        val result = monitor.latest ?: return
        val lines = monitor.transcript
        if (lines.isEmpty()) return
        val container = (application as ScamSenseApplication).container
        val settings = container.settingsRepository.ensureLoaded()
        val saved = result.copy(
            summary = "สายจาก ${caller.ifBlank { "เบอร์ที่ไม่รู้จัก" }}: ${result.summary}",
            inputPreview = TextNormalizer.preview(lines.joinToString(" "), 280),
            extractedPhones = listOfNotNull(caller.takeIf { it.isNotBlank() }),
            analyzedAt = System.currentTimeMillis(),
        )
        if (settings.saveHistory) container.historyRepository.add(saved)
        // A confirmed scammer: block their next call, and calling them back (CallBackGuard).
        if (saved.level == RiskLevel.DANGEROUS && settings.autoBlockScamNumbers && caller.any { it.isDigit() }) {
            container.settingsRepository.update { it.withBlocked(listOf(caller), com.scamsense.app.data.BlockSource.LIVE_CALL) }
        }
        if (saved.level != RiskLevel.SAFE) {
            // The half hour after the call is when the money moves: keep watching from now.
            val dangerous = saved.level == RiskLevel.DANGEROUS
            com.scamsense.app.guard.TransferGuard.onRisk(this, com.scamsense.app.guard.RiskWindow(
                startedAt = saved.analyzedAt,
                until = saved.analyzedAt + if (dangerous) com.scamsense.app.guard.RiskWindow.DANGEROUS_MS else com.scamsense.app.guard.RiskWindow.SUSPICIOUS_MS,
                who = caller, dangerous = dangerous, source = com.scamsense.app.guard.RiskWindow.Source.LIVE_CALL,
                scamType = saved.matchedScamType,
            ), settings.transferGuard)
            val nm = getSystemService(NotificationManager::class.java)
            runCatching {
                nm?.notify(SUMMARY_ID, buildNotification(
                    "สายเมื่อกี้: ${if (saved.level == RiskLevel.DANGEROUS) "อันตราย" else "น่าสงสัย"} (${saved.score}/100)",
                    "${saved.matchedScamType ?: saved.summary} — แตะเพื่อดูและส่งให้ลูกหลาน", saved.level, false, autoCancel = true,
                ))
            }
        }
    }

    // ------------------------------------------------------------------ helpers

    @Suppress("DEPRECATION")
    private fun listenToCallState() {
        val tm = getSystemService(TelephonyManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val cb = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                override fun onCallStateChanged(state: Int) = onCallState(state)
            }
            runCatching { tm.registerTelephonyCallback(ContextCompat.getMainExecutor(this), cb) }
            callbackRegistration = cb
        } else {
            val l = object : PhoneStateListener() {
                override fun onCallStateChanged(state: Int, phoneNumber: String?) = onCallState(state)
            }
            runCatching { tm.listen(l, PhoneStateListener.LISTEN_CALL_STATE) }
            callbackRegistration = l
        }
    }

    @Suppress("DEPRECATION")
    private fun unregisterCallState() {
        val tm = getSystemService(TelephonyManager::class.java) ?: return
        val r = callbackRegistration
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && r is TelephonyCallback) {
            runCatching { tm.unregisterTelephonyCallback(r) }
        } else if (r is PhoneStateListener) {
            runCatching { tm.listen(r, PhoneStateListener.LISTEN_NONE) }
        }
        callbackRegistration = null
    }

    private fun initTts() {
        tts = TextToSpeech(applicationContext) { status ->
            val t = tts ?: return@TextToSpeech
            if (status == TextToSpeech.SUCCESS) {
                val res = t.setLanguage(Locale("th", "TH"))
                // Played on the call's voice path: the user hears it in the earpiece.
                t.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).build())
                ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
            }
        }
    }

    private fun speak(text: String) {
        if (ttsReady) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "scamsense-live")
    }

    private fun vibrate(pattern: LongArray) {
        val v = getSystemService(Vibrator::class.java) ?: return
        runCatching { v.vibrate(VibrationEffect.createWaveform(pattern, -1)) }
    }

    /** The last status shown, so it can be shown again with different buttons. */
    @Volatile private var lastStatus: (() -> Unit)? = null

    private fun refreshStatus() { lastStatus?.invoke() }

    private fun notifyStatus(text: String, level: RiskLevel, withActions: Boolean, countdown: Boolean = false, fullScreen: Boolean = false) {
        // Shown again without the full-screen intent, so a refresh never re-opens the warning.
        lastStatus = { notifyStatus(text, level, withActions, countdown, fullScreen = false) }
        val nm = getSystemService(NotificationManager::class.java) ?: return
        runCatching {
            nm.notify(NOTIFICATION_ID, buildNotification("OnTumMai ฟังสายนี้อยู่", text, level, withActions, countdown = countdown, fullScreen = fullScreen))
        }
    }

    private fun buildNotification(
        title: String, text: String, level: RiskLevel, withActions: Boolean,
        countdown: Boolean = false, autoCancel: Boolean = false, fullScreen: Boolean = false,
    ): Notification {
        // While a warning is up, tapping the notification brings the warning back.
        val open = if (ScamAlert.state.value != null || fullScreen) ScamAlert.fullScreenIntent(this)
        else PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val b = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_logo)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setOnlyAlertOnce(level == RiskLevel.SAFE)
            .setOngoing(!autoCancel)
            .setAutoCancel(autoCancel)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(if (level == RiskLevel.SAFE) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_MAX)
            .setColor(when (level) { RiskLevel.DANGEROUS -> 0xFFC81E1E.toInt(); RiskLevel.SUSPICIOUS -> 0xFFB45309.toInt(); else -> 0xFF1E4FD8.toInt() })
        // Lock screen / screen off: Android opens the warning full screen by itself.
        if (fullScreen) b.setFullScreenIntent(ScamAlert.fullScreenIntent(this), true)
        if (withActions) {
            b.addAction(0, "วางสายเลย", service(ACTION_HANG_UP, 1))
            if (countdown) b.addAction(0, "ยกเลิก ยังคุยต่อ", service(ACTION_CANCEL_HANG_UP, 2))
        }
        // Android shows at most three buttons: bringing the caption back gives way to the warning's.
        val buttons = (if (withActions) 1 else 0) + (if (withActions && countdown) 1 else 0) + (if (!autoCancel) 1 else 0)
        if (!autoCancel && buttons < 3 && caption?.closedByUser == true) b.addAction(0, "แสดงคำพูดบนจอ", service(ACTION_SHOW_CAPTION, 4))
        if (!autoCancel) b.addAction(0, "หยุดฟังสายนี้", service(ACTION_STOP, 3))
        return b.build()
    }

    private fun service(action: String, code: Int) = PendingIntent.getService(
        this, code, Intent(this, LiveCallService::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE,
    )

    override fun onDestroy() {
        preload?.let { p -> if (p.isCompleted && !p.isCancelled) runCatching { p.getCompleted()?.close() } else p.cancel() }
        preload = null
        caption?.remove(); caption = null
        unregisterCallState()
        tts?.shutdown()
        runCatching { audio?.close() }
        scope.cancel()
        sttDispatcher.close()
        super.onDestroy()
    }

    companion object {
        const val ACTION_WATCH = "com.scamsense.app.live.WATCH"
        const val ACTION_HANG_UP = "com.scamsense.app.live.HANG_UP"
        const val ACTION_CANCEL_HANG_UP = "com.scamsense.app.live.CANCEL_HANG_UP"
        const val ACTION_STOP = "com.scamsense.app.live.STOP"
        const val ACTION_SHOW_CAPTION = "com.scamsense.app.live.SHOW_CAPTION"
        const val EXTRA_CALLER = "caller"
        private const val CHANNEL_ID = "live_call"
        private const val NOTIFICATION_ID = 4101
        private const val SUMMARY_ID = 4102
        private const val MANUAL_START_ID = 4103
        private const val SAMPLE_RATE = 16_000
        private const val RING_TIMEOUT_MS = 90_000L
        private const val HANG_UP_DELAY_MS = 4_000L
        private const val FINAL_STT_TIMEOUT_MS = 15_000L
        private const val SILENCE_CHECK_MS = 12_000L
        private const val SOURCE_SWITCH_MS = 3_000L
        private const val SWITCH_WAIT_MS = 35_000L
        /** About a minute of speech can wait for a slow recogniser before the oldest is dropped. */
        private const val UTTERANCE_QUEUE = 16
        /** One decode joins queued utterances up to 28 s. */
        private const val MAX_BATCH_SAMPLES = SAMPLE_RATE * 28
        private const val BATCH_GAP_SAMPLES = SAMPLE_RATE / 5
        /** A long sentence is looked at every 1.5 s while it is still being spoken. */
        private const val PARTIAL_EVERY_MS = 1_500
        /**
         * A blocked downlink is digital silence (all zeros). A working one carries line noise even
         * while the caller says nothing, so a silent caller does not trigger a switch.
         */
        internal const val DIGITAL_SILENCE_PEAK = 2

        internal fun shouldSwitchSource(source: Int, peak: Int): Boolean =
            source == MediaRecorder.AudioSource.VOICE_DOWNLINK && peak <= DIGITAL_SILENCE_PEAK
        /** 16-bit peak below this for the whole window = effectively silent capture. */
        private const val SILENCE_PEAK = 200

        fun ensureChannel(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "ฟังระหว่างคุย", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "เตือนทันทีเมื่อปลายสายพูดแบบมิจฉาชีพ"
                })
            }
        }

        /** Started by the call screening service for calls from numbers not in contacts. */
        fun watch(context: Context, callerDisplay: String): Boolean {
            val intent = Intent(context, LiveCallService::class.java).setAction(ACTION_WATCH).putExtra(EXTRA_CALLER, callerDisplay)
            val started = runCatching { ContextCompat.startForegroundService(context, intent); true }.getOrDefault(false)
            if (!started) offerManualStart(context, intent, callerDisplay)
            return started
        }

        /**
         * Android 12+ may refuse to start a foreground service from the background
         * (unless the app is exempt from battery optimisation — the setup screen asks for
         * that). Fall back to a notification: a tap is a user action, which is allowed.
         */
        private fun offerManualStart(context: Context, intent: Intent, callerDisplay: String) {
            ensureChannel(context)
            val pi = PendingIntent.getForegroundService(context, 9, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_logo)
                .setContentTitle("สายจาก ${callerDisplay.ifBlank { "เบอร์ที่ไม่รู้จัก" }}")
                .setContentText("แตะเพื่อให้ OnTumMai ฟังและตรวจสายนี้")
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            runCatching { context.getSystemService(NotificationManager::class.java)?.notify(MANUAL_START_ID, n) }
        }

        /** Exempt from battery optimisation = allowed to start the listener from the background. */
        fun isBackgroundStartAllowed(context: Context): Boolean =
            context.getSystemService(android.os.PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true
    }
}
