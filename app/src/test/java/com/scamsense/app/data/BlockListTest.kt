package com.scamsense.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.robolectric.annotation.Config

/** Robolectric: the saving tests use Android's org.json. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class BlockListTest {

    @Test fun blockingKeepsWhenAndWhy() {
        val s = AppSettings().withBlocked(listOf("081-234-5678"), BlockSource.LIVE_CALL, now = 1_000)
            .withBlocked(listOf("+66812345678", "0899999999"), BlockSource.MESSAGE, now = 2_000)
        // The same number in another spelling is not added twice, nor re-dated.
        assertEquals(listOf("081-234-5678", "0899999999"), s.blockedNumbers)
        assertEquals(BlockMeta(1_000, BlockSource.LIVE_CALL), s.blockMeta[BlockList.key("0812345678")])
        // Newest first.
        assertEquals(listOf("0899999999", "081-234-5678"), s.blockEntries().map { it.number })
    }

    @Test fun unblockThenUndoRestoresTheOriginalDate() {
        val s = AppSettings().withBlocked(listOf("0812345678"), BlockSource.CHECK, now = 5_000)
        val entry = s.blockEntries().single()
        val off = s.withoutBlocked("+66 81 234 5678")
        assertTrue(off.blockedNumbers.isEmpty())
        assertTrue(off.blockMeta.isEmpty())
        val back = off.restoreBlocked(entry)
        assertEquals(s.blockedNumbers, back.blockedNumbers)
        assertEquals(BlockMeta(5_000, BlockSource.CHECK), back.blockEntries().single().meta)
        // Undo twice does not duplicate.
        assertEquals(back, back.restoreBlocked(entry))
    }

    @Test fun numbersFromOlderVersionsHaveNoDateAndComeLast() {
        val s = AppSettings(blockedNumbers = listOf("0811111111")).withBlocked(listOf("0822222222"), BlockSource.MANUAL, now = 9)
        val e = s.blockEntries()
        assertEquals("0822222222", e.first().number)
        assertNull(e.last().meta)
    }

    @Test fun addingChecksTheNumber() {
        val s = AppSettings(blockedNumbers = listOf("0812345678"))
        assertNotNull(BlockList.addError("123", s))
        assertNotNull(BlockList.addError("+66812345678", s)) // already blocked
        assertNotNull(BlockList.addError("1441", s)) // official number
        assertNull(BlockList.addError("02-111-2222", s))
    }

    @Test fun metaAndCallLogSurviveSaving() {
        val meta = mapOf("0812345678" to BlockMeta(42, BlockSource.MESSAGE))
        assertEquals(meta, BlockList.decodeMeta(BlockList.encodeMeta(meta)))
        val calls = listOf(
            BlockedCall("0812345678", 10, outgoing = false, why = "เบอร์นี้คุณเคยรายงานว่าเป็นมิจฉาชีพ"),
            BlockedCall("+66812345678", 20, outgoing = true, why = "หยุดการโทรกลับหาเบอร์มิจฉาชีพ"),
        )
        assertEquals(calls, BlockedCallLog.decode(BlockedCallLog.encode(calls)))
        assertEquals(2, BlockedCallLog.countFor(calls, "081-234-5678"))
    }

    // ---------------------------------------------------------------- blocked message senders

    @Test fun senderKeyIgnoresSpellingButNotTheApp() {
        assertEquals(SenderBlock.key("ข้อความ", "081-234-5678"), SenderBlock.key("ข้อความ", "+66 81 234 5678"))
        assertEquals(SenderBlock.key("ข้อความ", "KBank"), SenderBlock.key("ข้อความ", " k bank "))
        assertTrue(SenderBlock.key("LINE", "KBank") != SenderBlock.key("ข้อความ", "KBank"))
        assertNull(SenderBlock.key("ข้อความ", "  "))
        assertTrue(SenderBlock.isPhone("+66 81 234 5678"))
        assertTrue(!SenderBlock.isPhone("4545") && !SenderBlock.isPhone("TH-POST"))
    }

    @Test fun blockingAPhoneSenderAlsoBlocksItsCalls() {
        val s = AppSettings().withBlockedSender("ข้อความ", "081-234-5678", now = 1_000)
        assertNotNull(SenderBlock.find(s.blockedSenders, "ข้อความ", "0812345678"))
        assertEquals(BlockMeta(1_000, BlockSource.MESSAGE), s.blockMeta[BlockList.key("0812345678")])
        // A name is only hidden as a message sender; twice is still once.
        val t = s.withBlockedSender("ข้อความ", "TH-POST", now = 2_000).withBlockedSender("ข้อความ", "th-post", now = 3_000)
        assertEquals(2, t.blockedSenders.size)
        assertEquals(listOf("081-234-5678"), t.blockedNumbers)
    }

    @Test fun officialNumbersAreHiddenButNeverBlockedForCalls() {
        val s = AppSettings().withBlockedSender("ข้อความ", "1441")
        assertEquals(1, s.blockedSenders.size)
        assertTrue(s.blockedNumbers.isEmpty())
    }

    @Test fun hiddenCountUnblockAndUndo() {
        val s = AppSettings().withBlockedSender("ข้อความ", "TH-POST", now = 1_000)
        val k = s.blockedSenders.single().key!!
        val hid = s.withSenderHidden(k, now = 5_000).withSenderHidden(k, now = 6_000)
        assertEquals(2, hid.blockedSenders.single().hidden)
        assertEquals(6_000L, hid.blockedSenders.single().lastHiddenAt)
        val sender = hid.blockedSenders.single()
        val off = hid.withoutBlockedSender(sender)
        assertTrue(off.blockedSenders.isEmpty())
        assertEquals(listOf(sender), off.restoreBlockedSender(sender).blockedSenders)
    }

    @Test fun blockedSendersSurviveSaving() {
        val list = listOf(BlockedSender("ข้อความ", "TH-POST", 1_000, 3, 4_000), BlockedSender("LINE", "Kerry Express", 2_000))
        assertEquals(list, SenderBlock.decode(org.json.JSONArray(SenderBlock.encode(list).toString()), 200))
        assertTrue(SenderBlock.decode(null, 200).isEmpty())
    }
}
