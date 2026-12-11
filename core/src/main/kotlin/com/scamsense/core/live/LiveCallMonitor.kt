package com.scamsense.core.live

import com.scamsense.core.engine.AnalysisOutcome
import com.scamsense.core.engine.CheckType
import com.scamsense.core.engine.RiskLevel
import com.scamsense.core.engine.RiskResult
import com.scamsense.core.engine.ScamAnalyzer
import com.scamsense.core.engine.TextNormalizer

/**
 * Decides, utterance by utterance, what to do while a call is in progress.
 *
 * The caller's words arrive as speech-to-text lines. The recent window is re-checked with
 * the same [ScamAnalyzer] the app uses for messages, so a scam script is recognised even
 * when it is spread over several sentences ("ผมโทรจากตำรวจ" … "บัญชีคุณพัวพันคดี" … "ต้องโอน…").
 *
 * Escalation only goes up, and each level fires once, so the user is not nagged:
 * NONE → CAUTION (suspicious) → WARN (dangerous) → HANG_UP (if allowed).
 *
 * HANG_UP comes from a block-level pattern ("safe account", remote-control app, OTP + link…)
 * or a very high score ([instantHangUpScore]) at once, or from the call staying DANGEROUS for
 * [confirmations] utterances in a row (unless the call AI is nearly sure the call is normal,
 * see [aiHangUpVeto]):
 * speech-to-text on a phone line often misses the exact block words, and one misheard
 * sentence alone should not end a call.
 */
class LiveCallMonitor(
    private val analyzer: ScamAnalyzer = ScamAnalyzer(),
    private val autoHangUp: Boolean = true,
    private val windowLines: Int = 12,
    private val confirmations: Int = 2,
    /** Caution as soon as the caller claims to be an official body (calls from unknown numbers). */
    private val earlyCaution: Boolean = true,
    /**
     * A score this high hangs up without waiting for the next utterance (null: always wait).
     * Measured: on held-out calls 47/65 scams hung up instead of 43 (35 vs 33 as heard by the
     * recogniser), with no new hang-up on their normal calls and one more on 494 look-alike
     * normal calls; 70 caught more scams but also hung up more normal calls.
     */
    private val instantHangUpScore: Int? = INSTANT_HANG_UP_SCORE,
    /**
     * When the call AI is installed and scores the recent lines below this, a rules-only
     * confirmation (two DANGEROUS utterances, or the instant score) warns instead of hanging up.
     * Block-level patterns still hang up. Null: the AI never holds back a hang-up.
     *
     * Measured with model v3-mix:
     * - Normal calls that sound like scams, on rounds the model never trained on: hang-ups fell
     *   from 10 to 0 of 76 (9 to 0 as heard by the recogniser).
     * - 127 scam calls of types the model never saw: hang-ups fell from 88 to 86 (58 to 52 as
     *   heard). These calls still get the full warning.
     * - Held-out scam types: no change.
     *
     * With model v6 (call branch v4c) on test2026, which tuned nothing: 3 of 151 normal calls hung
     * up (v3-mix: 1), text and as heard; scam calls hung up 55 and 40 of 82 (v3-mix: 52 and 35).
     */
    private val aiHangUpVeto: Float? = AI_HANG_UP_VETO,
) {
    enum class Action { NONE, CAUTION, WARN, HANG_UP }

    data class Update(val action: Action, val result: RiskResult?)

    private val lines = ArrayList<String>()
    private var lastResult: RiskResult? = null
    private var escalation = Action.NONE
    private var dangerStreak = 0

    val transcript: List<String> get() = lines.toList()
    val latest: RiskResult? get() = lastResult

    fun onTranscript(raw: String): Update {
        val text = clean(raw) ?: return Update(Action.NONE, lastResult)
        lines += text
        val window = lines.takeLast(windowLines).joinToString(" ")
        val result = (analyzer.analyze(CheckType.MESSAGE, window, speech = true, conversation = true) as? AnalysisOutcome.Success)?.result
            ?: return Update(Action.NONE, lastResult)
        lastResult = result
        val dangerous = result.level == RiskLevel.DANGEROUS
        dangerStreak = if (dangerous) dangerStreak + 1 else 0
        val sure = instantHangUpScore != null && dangerous && result.score >= instantHangUpScore
        val p = result.callAiProbability
        val aiSaysNormal = aiHangUpVeto != null && p != null && p < aiHangUpVeto
        return escalate(decide(result, (dangerStreak >= confirmations || sure) && !aiSaysNormal), result)
    }

    /**
     * An early look at the utterance still being spoken (see SpeechChunker.partial): checked
     * together with the recent lines, so a warning does not wait for the speaker to pause.
     * It is not kept in the transcript and does not count towards the confirmations for
     * hanging up; a block-level pattern still acts at once.
     */
    fun onPartial(raw: String): Update {
        val text = clean(raw) ?: return Update(Action.NONE, lastResult)
        val window = (lines.takeLast(windowLines - 1) + text).joinToString(" ")
        val result = (analyzer.analyze(CheckType.MESSAGE, window, speech = true) as? AnalysisOutcome.Success)?.result
            ?: return Update(Action.NONE, lastResult)
        return escalate(decide(result, confirmed = false), result)
    }

    private fun decide(result: RiskResult, confirmed: Boolean): Action = when {
        autoHangUp && (result.shouldBlock || confirmed) -> Action.HANG_UP
        result.shouldBlock || result.level == RiskLevel.DANGEROUS -> Action.WARN
        result.level == RiskLevel.SUSPICIOUS -> Action.CAUTION
        // An unknown caller who says they are the police, a government office, or that you are
        // part of a case: say so at once, before the script reaches money (a gentle caution).
        earlyCaution && result.signals.any { it.weight > 0 && it.title in EARLY_CAUTION_TITLES } -> Action.CAUTION
        else -> Action.NONE
    }

    private fun escalate(wanted: Action, result: RiskResult): Update =
        if (wanted.ordinal > escalation.ordinal) {
            escalation = wanted
            Update(wanted, result)
        } else {
            Update(Action.NONE, result)
        }

    companion object {
        const val INSTANT_HANG_UP_SCORE = 80
        const val AI_HANG_UP_VETO = 0.01f

        private val EARLY_CAUTION_TITLES: Set<String> = com.scamsense.core.engine.KnowledgeBase.rules
            .filter { it.id in setOf("authority", "identity_misuse", "call_transfer", "threat_legal") }
            .map { it.title }.toSet()

        /**
         * Whisper sometimes "hears" captions or music tags in silence or noise. Those lines
         * are dropped so they can neither trigger nor dilute a decision.
         */
        private val HALLUCINATIONS = listOf(
            "ซับไตเติ้ล", "คำบรรยาย", "subtitles", "thanks for watching", "ขอบคุณที่รับชม",
            "กดติดตาม", "subscribe", "โปรดติดตามตอนต่อไป",
        )

        /** Letters allowed around a caption tag (e.g. "กดติดตามด้วยนะคะ") for the line still to count as one. */
        private const val HALLUCINATION_SLACK = 10

        fun clean(raw: String): String? {
            var t = TextNormalizer.sanitizeInput(raw)
            // Remove bracketed annotations: [เพลง], (เสียงดนตรี), *music*
            t = t.replace(Regex("""\[[^\]]{0,40}]|\([^)]{0,40}\)|\*[^*]{0,40}\*"""), " ").trim()
            if (TextNormalizer.compact(TextNormalizer.normalize(t)).length < 2) return null
            // Only when the line is (almost) nothing but the tag: "กดติดตาม" is also part of task-job
            // scams ("กดติดตามช่องได้ครั้งละ 50 บาท"), which must not be thrown away.
            val compact = TextNormalizer.compact(TextNormalizer.normalize(t))
            if (HALLUCINATIONS.any { h ->
                    val hc = TextNormalizer.compact(TextNormalizer.normalize(h))
                    compact.contains(hc) && compact.length <= hc.length + HALLUCINATION_SLACK
                }
            ) return null
            return t.take(500)
        }
    }
}
