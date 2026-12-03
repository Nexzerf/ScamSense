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
}
