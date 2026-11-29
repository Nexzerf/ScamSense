package com.scamsense.core.asr

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Reads the tensor index of a PyTorch checkpoint (`torch.save` zip format: `<name>/data.pkl`
 * + one raw entry per storage in `<name>/data/<key>`), without PyTorch.
 *
 * Only what a model state dict needs is understood: a restricted pickle reader that accepts
 * plain containers, numbers, strings and the few torch globals used to rebuild tensors.
 * Anything else is rejected instead of executed, so an untrusted file cannot run code.
 * Storage entries must be stored uncompressed (torch always writes them that way), which
 * lets the converter read each tensor straight from the file like a safetensors one.
 */
object TorchCheckpoint {

    /** A tensor: absolute byte range of its data inside [file]. */
    data class Tensor(val name: String, val dtype: String, val shape: List<Long>, val begin: Long, val end: Long)

    fun isTorchZip(file: File): Boolean = runCatching {
        RandomAccessFile(file, "r").use { raf -> raf.length() > 4 && Integer.reverseBytes(raf.readInt()) == 0x04034b50 }
    }.getOrDefault(false)

    fun read(file: File): List<Tensor> = RandomAccessFile(file, "r").use { raf ->
        val entries = centralDirectory(raf)
        val pkl = entries.keys.firstOrNull { it.endsWith("/data.pkl") || it == "data.pkl" }
            ?: throw IOException("not a torch checkpoint (no data.pkl)")
        val prefix = pkl.removeSuffix("data.pkl")
        val pklEntry = entries.getValue(pkl)
        val pklBytes = ByteArray(pklEntry.size.toInt().also { if (it > 64_000_000) throw IOException("data.pkl too large") })
        raf.seek(dataOffset(raf, pklEntry)); raf.readFully(pklBytes)

        val root = Unpickler(pklBytes).load()
        val dict = (root as? Map<*, *>) ?: throw IOException("checkpoint is not a state dict")
        dict.mapNotNull { (k, v) ->
            val t = v as? PTensor ?: return@mapNotNull null
            val name = k as? String ?: return@mapNotNull null
            val entry = entries[prefix + "data/" + t.storage.key] ?: throw IOException("missing storage ${t.storage.key}")
            if (entry.method != 0) throw IOException("compressed storage ${t.storage.key}")
            val elemSize = when (t.storage.dtype) { "F32" -> 4; "F16", "BF16" -> 2; else -> 0 }
            var expect = 1L
            for (i in t.shape.indices.reversed()) {
                if (t.shape[i] != 1L && t.stride[i] != expect) throw IOException("non-contiguous tensor $name")
                expect *= t.shape[i]
            }
            val begin = dataOffset(raf, entry) + t.offset * elemSize
            val end = begin + expect * elemSize
            if (end > dataOffset(raf, entry) + entry.size) throw IOException("tensor $name outside its storage")
            Tensor(name, t.storage.dtype, t.shape, begin, end)
        }
    }

    // ------------------------------------------------------------------ zip

    private class Entry(val method: Int, val size: Long, val localHeader: Long)

    private fun RandomAccessFile.u16(at: Long): Int { seek(at); return (read() or (read() shl 8)) }
    private fun RandomAccessFile.u32(at: Long): Long { seek(at); val b = ByteArray(4); readFully(b); return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xffffffffL }
    private fun RandomAccessFile.u64(at: Long): Long { seek(at); val b = ByteArray(8); readFully(b); return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).long }

    private fun centralDirectory(raf: RandomAccessFile): Map<String, Entry> {
        val len = raf.length()
        val tailStart = maxOf(0L, len - 65_557)
        val tail = ByteArray((len - tailStart).toInt()).also { raf.seek(tailStart); raf.readFully(it) }
        var eocd = -1L
        for (i in tail.size - 22 downTo 0) {
            if (tail[i] == 0x50.toByte() && tail[i + 1] == 0x4b.toByte() && tail[i + 2] == 0x05.toByte() && tail[i + 3] == 0x06.toByte()) { eocd = tailStart + i; break }
        }
        if (eocd < 0) throw IOException("not a zip file")
        var count = raf.u16(eocd + 10).toLong()
        var cdOffset = raf.u32(eocd + 16)
        // ZIP64 (files over 4 GB, or written that way).
        if (cdOffset == 0xffffffffL || count == 0xffffL) {
            val loc = eocd - 20
            if (raf.u32(loc) != 0x07064b50L) throw IOException("zip64 locator missing")
            val z64 = raf.u64(loc + 8)
            if (raf.u32(z64) != 0x06064b50L) throw IOException("zip64 directory missing")
            count = raf.u64(z64 + 32); cdOffset = raf.u64(z64 + 48)
        }
        val out = HashMap<String, Entry>()
        var p = cdOffset
        repeat(count.toInt()) {
            if (raf.u32(p) != 0x02014b50L) throw IOException("bad zip directory")
            val method = raf.u16(p + 10)
            var size = raf.u32(p + 20)
            val nameLen = raf.u16(p + 28); val extraLen = raf.u16(p + 30); val commentLen = raf.u16(p + 32)
            var local = raf.u32(p + 42)
            val name = ByteArray(nameLen).also { raf.seek(p + 46); raf.readFully(it) }.toString(Charsets.UTF_8)
            if (size == 0xffffffffL || local == 0xffffffffL) {
                var e = p + 46 + nameLen
                val endE = e + extraLen
                while (e + 4 <= endE) {
                    val id = raf.u16(e); val dlen = raf.u16(e + 2)
                    if (id == 0x0001) {
                        var q = e + 4
                        if (raf.u32(p + 24) == 0xffffffffL) q += 8 // uncompressed size
                        if (size == 0xffffffffL) { size = raf.u64(q); q += 8 }
                        if (local == 0xffffffffL) local = raf.u64(q)
                    }
                    e += 4 + dlen
                }
            }
            out[name] = Entry(method, size, local)
            p += 46 + nameLen + extraLen + commentLen
        }
        return out
    }

    private fun dataOffset(raf: RandomAccessFile, e: Entry): Long {
        if (raf.u32(e.localHeader) != 0x04034b50L) throw IOException("bad zip entry")
        return e.localHeader + 30 + raf.u16(e.localHeader + 26) + raf.u16(e.localHeader + 28)
    }

    // ------------------------------------------------------------------ restricted pickle

    private data class Global(val module: String, val name: String)
    private class PStorage(val dtype: String, val key: String)
    private class PTensor(val storage: PStorage, val offset: Long, val shape: List<Long>, val stride: List<Long>)
    private object Mark

    private val STORAGE_TYPES = mapOf("FloatStorage" to "F32", "HalfStorage" to "F16", "BFloat16Storage" to "BF16")

    private class Unpickler(private val b: ByteArray) {
        private var i = 0
        private val stack = ArrayList<Any?>()
        private val memo = HashMap<Long, Any?>()

        private fun u8() = b[i++].toInt() and 0xff
        private fun le(n: Int): Long { var v = 0L; for (k in 0 until n) v = v or ((b[i + k].toLong() and 0xff) shl (8 * k)); i += n; return v }
        private fun str(n: Int): String { val s = String(b, i, n, Charsets.UTF_8); i += n; return s }
        private fun line(): String { val start = i; while (b[i] != '\n'.code.toByte()) i++; return String(b, start, i++ - start, Charsets.US_ASCII) }
        private fun pop(): Any? = stack.removeAt(stack.size - 1)
        private fun popMark(): List<Any?> {
            val m = stack.lastIndexOf(Mark); if (m < 0) throw IOException("pickle: no mark")
            val items = ArrayList(stack.subList(m + 1, stack.size)); while (stack.size > m) stack.removeAt(stack.size - 1); return items
        }
        private fun global(module: String, name: String): Global {
            val ok = (module == "collections" && name == "OrderedDict") ||
                (module == "torch._utils" && name in setOf("_rebuild_tensor_v2", "_rebuild_parameter")) ||
                (module == "torch" && name in STORAGE_TYPES)
            if (!ok) throw IOException("pickle: unsupported global $module.$name")
            return Global(module, name)
        }
        private fun num(x: Any?): Long = (x as? Long) ?: (x as? Int)?.toLong() ?: throw IOException("pickle: expected number")

        @Suppress("UNCHECKED_CAST")
        fun load(): Any? {
            while (i < b.size) {
                when (val op = u8()) {
                    0x80 -> u8() // PROTO
                    0x95 -> i += 8 // FRAME
                    '.'.code -> return pop() // STOP
                    '('.code -> stack.add(Mark)
                    '}'.code -> stack.add(LinkedHashMap<Any?, Any?>())
                    ']'.code -> stack.add(ArrayList<Any?>())
                    ')'.code -> stack.add(emptyList<Any?>())
                    't'.code -> stack.add(popMark())
                    'l'.code -> stack.add(ArrayList(popMark()))
                    'd'.code -> { val it = popMark(); stack.add(LinkedHashMap<Any?, Any?>().apply { for (k in it.indices step 2) put(it[k], it[k + 1]) }) }
                    0x85 -> stack.add(listOf(pop()))
                    0x86 -> { val y = pop(); val x = pop(); stack.add(listOf(x, y)) }
                    0x87 -> { val z = pop(); val y = pop(); val x = pop(); stack.add(listOf(x, y, z)) }
                    'q'.code -> memo[u8().toLong()] = stack.last()
                    'r'.code -> memo[le(4)] = stack.last()
                    0x94 -> memo[memo.size.toLong()] = stack.last()
                    'h'.code -> stack.add(memo[u8().toLong()])
                    'j'.code -> stack.add(memo[le(4)])
                    'J'.code -> stack.add(le(4).toInt().toLong())
                    'K'.code -> stack.add(u8().toLong())
                    'M'.code -> stack.add(le(2))
                    0x8a -> { val n = u8(); var v = le(n); if (n in 1..7 && (v shr (8 * n - 1)) and 1L == 1L) v -= 1L shl (8 * n); stack.add(v) }
                    'X'.code -> stack.add(str(le(4).toInt()))
                    0x8c -> stack.add(str(u8()))
                    0x8d -> stack.add(str(le(8).toInt()))
                    'U'.code -> stack.add(str(u8()))
                    'T'.code -> stack.add(str(le(4).toInt()))
                    'C'.code -> { val n = u8(); stack.add(b.copyOfRange(i, i + n)); i += n }
                    'B'.code -> { val n = le(4).toInt(); stack.add(b.copyOfRange(i, i + n)); i += n }
                    'G'.code -> stack.add(java.lang.Double.longBitsToDouble(java.lang.Long.reverseBytes(le(8)))) // big-endian
                    'N'.code -> stack.add(null)
                    0x88 -> stack.add(true)
                    0x89 -> stack.add(false)
                    'c'.code -> { val m = line(); val n = line(); stack.add(global(m, n)) }
                    0x93 -> { val n = pop() as String; val m = pop() as String; stack.add(global(m, n)) }
                    '0'.code -> pop()
                    '1'.code -> popMark()
                    '2'.code -> stack.add(stack.last())
                    'Q'.code -> { // BINPERSID: ('storage', type, key, location, numel)
                        val pid = pop() as? List<*> ?: throw IOException("pickle: bad persistent id")
                        val type = pid.getOrNull(1) as? Global ?: throw IOException("pickle: bad storage type")
                        stack.add(PStorage(STORAGE_TYPES[type.name] ?: throw IOException("unsupported storage ${type.name}"), pid[2].toString()))
                    }
                    'R'.code -> { // REDUCE
                        val args = pop() as? List<*> ?: throw IOException("pickle: bad args")
                        val fn = pop() as? Global ?: throw IOException("pickle: bad callable")
                        stack.add(when (fn.name) {
                            "OrderedDict" -> LinkedHashMap<Any?, Any?>()
                            "_rebuild_tensor_v2" -> PTensor(args[0] as PStorage, num(args[1]),
                                (args[2] as List<*>).map(::num), (args[3] as List<*>).map(::num))
                            "_rebuild_parameter" -> args[0]
                            else -> throw IOException("pickle: cannot call ${fn.name}")
                        })
                    }
                    'b'.code -> { val state = pop(); val target = stack.last(); if (target is MutableMap<*, *> && state is Map<*, *>) (target as MutableMap<Any?, Any?>).putAll(state) }
                    's'.code -> { val v = pop(); val k = pop(); (stack.last() as MutableMap<Any?, Any?>)[k] = v }
                    'u'.code -> { val it = popMark(); val m = stack.last() as MutableMap<Any?, Any?>; for (k in it.indices step 2) m[it[k]] = it[k + 1] }
                    'a'.code -> { val v = pop(); (stack.last() as MutableList<Any?>).add(v) }
                    'e'.code -> { val it = popMark(); (stack.last() as MutableList<Any?>).addAll(it) }
                    else -> throw IOException("pickle: unsupported opcode 0x${op.toString(16)}")
                }
            }
            throw IOException("pickle: no STOP")
        }
    }
}
