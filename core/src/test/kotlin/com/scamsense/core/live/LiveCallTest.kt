package com.scamsense.core.live

import com.scamsense.core.live.LiveCallMonitor.Action
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class LiveCallTest {

    // ------------------------------------------------------------------ monitor

    @Test fun scamSpreadOverSentencesEscalatesToHangUp() {
        val m = LiveCallMonitor()
        val actions = listOf(
            "สวัสดีครับ ผมโทรจากสถานีตำรวจนครบาล",
            "ตอนนี้บัญชีของคุณพัวพันกับคดีฟอกเงิน",
            "คุณต้องโอนเงินทั้งหมดไปที่บัญชีปลอดภัยเพื่อตรวจสอบ ห้ามวางสาย",
        ).map { m.onTranscript(it).action }
        assertEquals(Action.HANG_UP, actions.last { it != Action.NONE })
        assertTrue(m.latest!!.shouldBlock)
    }

    /**
     * The speech chunker can cut a scam phrase between two segments ("…อายัด" / "บัญชี…"). The
     * monitor reads the last lines together and the keyword matcher ignores spaces, so the
     * phrase is still found with no extra overlap: the result equals the uncut sentence's.
     */
    @Test fun aPhraseCutBetweenTwoSegmentsIsStillFound() {
        val whole = LiveCallMonitor().apply { onTranscript("เจ้าหน้าที่แจ้งว่าจะอายัดบัญชีธนาคารของคุณภายในวันนี้") }.latest!!
        val cut = LiveCallMonitor().apply {
            onTranscript("เจ้าหน้าที่แจ้งว่าจะอายัด")
            onTranscript("บัญชีธนาคารของคุณภายในวันนี้")
        }.latest!!
        val withoutPhrase = LiveCallMonitor().apply {
            onTranscript("เจ้าหน้าที่แจ้งว่าจะ")
            onTranscript("ธนาคารของคุณภายในวันนี้")
        }.latest
        assertTrue("the phrase alone must matter", whole.score > (withoutPhrase?.score ?: 0))
        assertEquals(whole.level, cut.level)
        assertEquals(whole.score, cut.score)
    }

    /**
     * The recogniser hears no tones ("บัญชีม้า" comes out "บัญชีมา"); keyword matching on speech
     * ignores them too, so the legal-threat rule still fires. (The score is lower: the
     * similarity to known scam scripts, which are written with tones, drops.)
     */
    @Test fun aMuleAccountHeardWithoutItsToneStillCounts() {
        val threat = "ขู่ว่าคุณพัวพันคดีหรือจะถูกดำเนินคดี"
        val written = LiveCallMonitor().apply { onTranscript("บัญชีของคุณถูกใช้เป็นบัญชีม้า") }.latest!!
        val heard = LiveCallMonitor().apply { onTranscript("บัญชีของคุณถูกใช้เป็นบัญชีมา") }.latest!!
        assertTrue(written.signals.any { it.title == threat })
        assertTrue(heard.signals.joinToString { it.title }, heard.signals.any { it.title == threat })
        assertTrue(heard.level >= com.scamsense.core.engine.RiskLevel.SUSPICIOUS)
    }

    @Test fun withoutAutoHangUpItOnlyWarns() {
        val m = LiveCallMonitor(autoHangUp = false)
        val first = m.onTranscript("ขอรหัส OTP ที่ส่งไปทาง SMS ด่วนครับ บัญชีคุณจะถูกระงับ").action
        assertEquals(Action.WARN, first)
        assertTrue(m.latest!!.shouldBlock)
        assertEquals(Action.NONE, m.onTranscript("ห้ามวางสายนะครับ").action)
    }

    @Test fun dangerousTwiceInARowHangsUpEvenWithoutBlockWords() {
        // Police script without "safe account": dangerous, but not block-level on its own.
        val m = LiveCallMonitor()
        val first = m.onTranscript("ผมโทรจากสถานีตำรวจครับ บัญชีของคุณพัวพันคดีฟอกเงิน")
        assertEquals(Action.WARN, first.action)
        assertTrue(!first.result!!.shouldBlock)
        assertEquals(Action.HANG_UP, m.onTranscript("ห้ามวางสาย ห้ามบอกใคร ต้องทำตามที่เจ้าหน้าที่บอก").action)
    }

    @Test fun aVeryHighScoreHangsUpWithoutWaitingForTheNextSentence() {
        val line = "ฝ่ายความปลอดภัยธนาคารแจ้งว่าบัญชีคุณจะถูกระงับภายในวันนี้ ขอเลขบัตรประชาชนและเลขบัญชีด่วน ถ้าคุณวางสายบัญชีจะถูกปิด"
        val now = LiveCallMonitor().onTranscript(line)
        assertTrue(now.result!!.score >= LiveCallMonitor.INSTANT_HANG_UP_SCORE)
        assertTrue(!now.result!!.shouldBlock)
        assertEquals(Action.HANG_UP, now.action)
        assertEquals(Action.WARN, LiveCallMonitor(instantHangUpScore = null).onTranscript(line).action)
    }

    @Test fun relativeInAnAccidentAndUrgentTransferIsDangerous() {
        val m = LiveCallMonitor(autoHangUp = false)
        m.onTranscript("ฮัลโหลครับ ใช่ญาติของลุงสมชายไหมครับ")
        m.onTranscript("ลุงสมชายเกิดอุบัติเหตุรถชนครับ ตอนนี้อยู่โรงพยาบาล")
        m.onTranscript("ต้องรีบโอนเงินค่ามัดจำรักษาก่อนนะครับ ไม่อย่างนั้นหมอไม่ผ่าตัดให้")
        assertEquals(com.scamsense.core.engine.RiskLevel.DANGEROUS, m.latest!!.level)
    }

    @Test fun guidingYouThroughTheBankAppIsDangerous() {
        val m = LiveCallMonitor(autoHangUp = false)
        m.onTranscript("ธนาคารจะโอนเงินคืนให้คุณครับ")
        m.onTranscript("เปิดแอปธนาคารค้างไว้เลยครับ แล้วทำตามที่ผมบอกทุกขั้นตอน")
        assertEquals(com.scamsense.core.engine.RiskLevel.DANGEROUS, m.latest!!.level)
    }

    @Test fun oneDangerousSentenceThenNormalTalkDoesNotHangUp() {
        val m = LiveCallMonitor(windowLines = 1)
        assertEquals(Action.WARN, m.onTranscript("ผมโทรจากสถานีตำรวจครับ บัญชีของคุณพัวพันคดีฟอกเงิน").action)
        val next = m.onTranscript("ขอโทษครับ โทรผิดเบอร์").action
        assertTrue(next != Action.HANG_UP)
    }

    @Test fun normalConversationNeverWarns() {
        val m = LiveCallMonitor()
        val actions = listOf(
            "ฮัลโหลแม่ วันนี้ทานข้าวหรือยัง",
            "อาทิตย์นี้หนูจะพาหลานไปเยี่ยมนะ",
            "อากาศเย็นแล้ว ใส่เสื้อหนา ๆ ด้วย",
        ).map { m.onTranscript(it).action }
        assertTrue(actions.all { it == Action.NONE })
    }

    @Test fun eachLevelFiresOnlyOnce() {
        val m = LiveCallMonitor(autoHangUp = false)
        val fired = (1..5).map { m.onTranscript("ด่วน ขอรหัส OTP และเลขบัญชีธนาคารที่ลิงก์นี้").action }
        assertEquals(1, fired.count { it != Action.NONE })
    }

    @Test fun whisperHallucinationsAreIgnored() {
        assertNull(LiveCallMonitor.clean("[เพลง]"))
        assertNull(LiveCallMonitor.clean("ซับไตเติ้ลโดย ..."))
        assertEquals("ขอรหัสหน่อย", LiveCallMonitor.clean("(เสียงดนตรี) ขอรหัสหน่อย"))
        assertNull(LiveCallMonitor.clean("กดติดตามด้วยนะคะ"))
        // A task-job scam line that happens to contain the caption phrase is kept.
        assertEquals("งานเสริม แค่กดติดตามช่องยูทูบ ได้ครั้งละห้าสิบบาท",
            LiveCallMonitor.clean("งานเสริม แค่กดติดตามช่องยูทูบ ได้ครั้งละห้าสิบบาท"))
    }

    @Test fun partialSentenceWarnsBeforeTheSpeakerPauses() {
        val m = LiveCallMonitor(autoHangUp = true)
        assertEquals(Action.NONE, m.onTranscript("สวัสดีครับ").action)
        // Mid-sentence: the warning comes now, not when the sentence ends.
        val early = m.onPartial("ขอรหัส OTP ที่ส่งไปทาง SMS ด่วนครับ")
        assertTrue(early.action == Action.WARN || early.action == Action.HANG_UP)
        // The finished sentence does not fire the same level again.
        assertTrue(m.onTranscript("ขอรหัส OTP ที่ส่งไปทาง SMS ด่วนครับ บัญชีคุณจะถูกระงับ").action.ordinal != early.action.ordinal)
    }

    @Test fun partialsAreNotKeptAndDoNotConfirmAHangUp() {
        val m = LiveCallMonitor(autoHangUp = true)
        val line = "ผมโทรจากสถานีตำรวจครับ บัญชีของคุณพัวพันคดีฟอกเงิน"
        assertEquals(Action.WARN, m.onPartial(line).action)
        // Several looks at one unfinished sentence are not "dangerous twice in a row".
        assertEquals(Action.NONE, m.onPartial(line).action)
        assertEquals(Action.NONE, m.onPartial(line).action)
        assertTrue(m.transcript.isEmpty())
    }

    // ------------------------------------------------------------------ chunker

    @Test fun longSentenceGivesPartialsWhileStillSpoken() {
        val c = SpeechChunker(maxSegmentMs = 7_000)
        var partials = 0
        // 5 s of continuous speech, fed in 100 ms reads like the phone does.
        val speech = syllables(5_000)
        for (k in 0 until 50) {
            assertTrue(c.feed(speech.copyOfRange(k * 1_600, (k + 1) * 1_600)).isEmpty())
            if (c.duePartial() != null) partials++
        }
        assertTrue("got $partials", partials in 2..3)
        assertEquals(1, c.feed(silence(800)).size)
        assertNull(c.duePartial())
    }

    private fun tone(ms: Int, amp: Double = 8000.0) =
        ShortArray(16 * ms) { (amp * sin(2 * PI * 300 * it / 16_000.0)).toInt().toShort() }

    private fun silence(ms: Int) = ShortArray(16 * ms) { ((it % 7) - 3).toShort() } // faint noise

    @Test fun utteranceEndsAfterSilence() {
        val c = SpeechChunker()
        assertTrue(c.feed(silence(500)).isEmpty())
        assertTrue(c.feed(tone(1_500)).isEmpty())
        val out = c.feed(silence(800))
        assertEquals(1, out.size)
        assertTrue(out[0].size in 16 * 1_500..16 * 2_400)
    }

    /** Steady background noise (an office, a road) with the caller ~6 dB above it. */
    private fun noisy(ms: Int, speechAmp: Double, seed: Int): ShortArray {
        val rnd = java.util.Random(seed.toLong())
        return ShortArray(16 * ms) { i ->
            val n = rnd.nextGaussian() * 900
            val v = speechAmp * sin(2 * PI * 300 * i / 16_000.0)
            (n + v).toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    @Test fun speechOverSteadyNoiseIsStillPickedUp() {
        val c = SpeechChunker()
        val out = c.feed(noisy(3_000, 0.0, 1)) + c.feed(noisy(2_000, 2_550.0, 2)) + c.feed(noisy(1_500, 0.0, 3))
        assertEquals("speech 6 dB above the noise must reach the recogniser", 1, out.size)
    }

    @Test fun steadyNoiseAloneIsNotSentToTheRecogniser() {
        val c = SpeechChunker()
        assertTrue(c.feed(noisy(10_000, 0.0, 4)).isEmpty())
    }

    /** Speech-like: loud syllables with quiet gaps (4 per second). */
    private fun syllables(ms: Int) = ShortArray(16 * ms) { i ->
        val env = if ((i / 2_000) % 2 == 0) 1.0 else 0.15
        (8_000 * env * sin(2 * PI * 300 * i / 16_000.0)).toInt().toShort()
    }

    @Test fun longSpeechIsCutForRealTime() {
        val c = SpeechChunker(maxSegmentMs = 7_000)
        val out = c.feed(syllables(16_000))
        assertTrue("got ${out.size}", out.size >= 2)
    }

    @Test fun shortClicksAreDropped() {
        val c = SpeechChunker()
        val out = c.feed(silence(300) + tone(200) + silence(1_000))
        assertTrue(out.isEmpty())
    }

    @Test fun flushReturnsTrailingSpeech() {
        val c = SpeechChunker()
        c.feed(syllables(1_200)) // speech from the first frame (a steady tone would count as noise)
        val last = c.flush()
        assertTrue(last != null && last.size >= 16 * 1_000)
    }

    @Test fun oddSizedWritesAreHandled() {
        val c = SpeechChunker()
        val all = silence(200) + tone(1_500) + silence(900)
        var got = 0
        var i = 0
        while (i < all.size) {
            val n = minOf(37, all.size - i)
            got += c.feed(all.copyOfRange(i, i + n)).size
            i += n
        }
        assertEquals(1, got)
    }
}
