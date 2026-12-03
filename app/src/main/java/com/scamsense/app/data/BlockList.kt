package com.scamsense.app.data

import com.scamsense.core.engine.KnowledgeBase
import com.scamsense.core.engine.PhoneAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** How a number got onto the block list (shown so the user knows why it is there). */
enum class BlockSource(val label: String) {
    LIVE_CALL("จับได้ระหว่างคุยโทรศัพท์"),
    MESSAGE("พบในข้อความอันตราย"),
    CHECK("บล็อกจากผลการตรวจ"),
    MANUAL("เพิ่มเอง"),
}

/** When and why a number was blocked. Numbers blocked before v1.27 have none. */
data class BlockMeta(val addedAt: Long, val source: BlockSource)

/** One row of the block list screen. */
data class BlockedEntry(val number: String, val meta: BlockMeta?)

object BlockList {
    /** Same number in any spelling (08x / +668x / dashes) has the same key. */
    fun key(number: String): String = PhoneAnalyzer.classify(number).digits

    /** Why [raw] cannot be added, or null when it can. */
    fun addError(raw: String, settings: AppSettings): String? {
        val d = key(raw)
        return when {
            d.length < 5 -> "เบอร์สั้นเกินไป กรุณาพิมพ์เบอร์ให้ครบ"
            d in KnowledgeBase.officialNumbers -> "เบอร์นี้เป็นเบอร์ทางการของ ${KnowledgeBase.officialNumbers[d]} จึงไม่บล็อก"
            settings.blockedNumbers.any { key(it) == d } -> "เบอร์นี้บล็อกไว้แล้ว"
            else -> null
        }
    }

    fun encodeMeta(meta: Map<String, BlockMeta>): JSONObject = JSONObject().apply {
        meta.forEach { (k, m) -> put(k, JSONObject().put("at", m.addedAt).put("src", m.source.name)) }
    }

    fun decodeMeta(o: JSONObject?): Map<String, BlockMeta> {
        if (o == null) return emptyMap()
        val out = HashMap<String, BlockMeta>()
        for (k in o.keys()) {
            val m = o.optJSONObject(k) ?: continue
            val src = BlockSource.entries.firstOrNull { it.name == m.optString("src") } ?: continue
            out[k] = BlockMeta(m.optLong("at"), src)
        }
        return out
    }
}

/**
 * [numbers] added to the block list with when and why: duplicates (in any spelling) and
 * official numbers (banks, 1441, …, which scam messages quote to look real) are left out.
 */
fun AppSettings.withBlocked(
    numbers: Collection<String>,
    source: BlockSource,
    now: Long = System.currentTimeMillis(),
): AppSettings {
    val have = blockedNumbers.map(BlockList::key).toMutableSet()
    val add = numbers.map(String::trim).filter { n ->
        val d = BlockList.key(n)
        d.length >= 5 && d !in KnowledgeBase.officialNumbers && have.add(d)
    }
    if (add.isEmpty()) return this
    val list = (blockedNumbers + add).takeLast(SettingsRepository.MAX_LIST)
    return copy(blockedNumbers = list, blockMeta = keepMeta(list, blockMeta + add.associate { BlockList.key(it) to BlockMeta(now, source) }))
}

/** [number] (any spelling) taken off the block list. */
fun AppSettings.withoutBlocked(number: String): AppSettings {
    val d = BlockList.key(number)
    return copy(blockedNumbers = blockedNumbers.filter { BlockList.key(it) != d }, blockMeta = blockMeta - d)
}

/** Undo of [withoutBlocked]: back on the list with its original date and reason. */
fun AppSettings.restoreBlocked(entry: BlockedEntry): AppSettings {
    val d = BlockList.key(entry.number)
    if (blockedNumbers.any { BlockList.key(it) == d }) return this
    val list = (blockedNumbers + entry.number).takeLast(SettingsRepository.MAX_LIST)
    return copy(blockedNumbers = list, blockMeta = keepMeta(list, entry.meta?.let { blockMeta + (d to it) } ?: blockMeta))
}

/** Newest first; numbers from before dates were kept come last, in the order they were added. */
fun AppSettings.blockEntries(): List<BlockedEntry> =
    blockedNumbers.reversed().map { BlockedEntry(it, blockMeta[BlockList.key(it)]) }
        .sortedByDescending { it.meta?.addedAt ?: 0L }

private fun keepMeta(list: List<String>, meta: Map<String, BlockMeta>): Map<String, BlockMeta> {
    val keys = list.map(BlockList::key).toSet()
    return meta.filterKeys { it in keys }
}

/** A call OnTumMai stopped: an incoming call rejected, or calling a scammer back cancelled. */
data class BlockedCall(val number: String, val at: Long, val outgoing: Boolean, val why: String)

/** Calls that were blocked, newest first, capped and encrypted at rest. */
class BlockedCallLog(private val store: BlobStore) {

    private val _items = MutableStateFlow<List<BlockedCall>>(emptyList())
    val items: StateFlow<List<BlockedCall>> = _items.asStateFlow()
    private val mutex = Mutex()
    @Volatile private var loaded = false

    suspend fun load() = withContext(Dispatchers.IO) { mutex.withLock { loadLocked() } }

    private fun loadLocked() {
        _items.value = store.read()?.let(::decode) ?: emptyList()
        loaded = true
    }

    suspend fun add(call: BlockedCall) = withContext(Dispatchers.IO) {
        mutex.withLock {
            // Written from the call services, which may run before the UI loaded the log.
            if (!loaded) loadLocked()
            val next = (listOf(call) + _items.value).take(MAX)
            _items.value = next
            runCatching { store.write(encode(next)) }
        }
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        mutex.withLock {
            _items.value = emptyList()
            loaded = true
            runCatching { store.write(encode(emptyList())) }
        }
    }

    companion object {
        const val MAX = 300

        fun encode(items: List<BlockedCall>): String = JSONArray().apply {
            items.forEach { put(JSONObject().put("n", it.number).put("at", it.at).put("out", it.outgoing).put("why", it.why)) }
        }.toString()

        fun decode(json: String): List<BlockedCall>? = runCatching {
            val a = JSONArray(json)
            (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                BlockedCall(o.optString("n").take(40), o.optLong("at"), o.optBoolean("out"), o.optString("why").take(200))
            }
        }.getOrNull()

        /** How many blocked calls came from (or went to) [number], in any spelling. */
        fun countFor(items: List<BlockedCall>, number: String): Int {
            val d = BlockList.key(number)
            return items.count { BlockList.key(it.number) == d }
        }
    }
}
