package com.scamsense.checkapi

import java.io.File
import java.net.URI
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Duration
import java.time.Instant

/**
 * Threat lists, matched inside this server: a visitor's link is never sent to anyone.
 *
 * Each list is a read-only snapshot file in [dir] (FEED_DIR), put there by an operator or by
 * [install]. Nothing is fetched by default: a list is used only once its file is present, parses,
 * and is younger than its maximum age. A list that is missing or stale is reported as such and
 * never counts as "no match".
 *
 * Matching is exact, by the kind of entry: a URL entry matches only that URL (after the same
 * normalisation on both sides); a dangerous path is never widened to its whole domain.
 */
class FeedStore(private val dir: File?, private val clock: () -> Instant = Instant::now) {

    enum class Threat { PHISHING, MALWARE }

    /**
     * A list format this server can read, one line at a time. [urlOf] gets the line's index (0 = first
     * line) and the line, and returns the URL on it or null. Which lists are enabled is the operator's
     * choice (see docs).
     */
    data class Source(val name: String, val file: String, val threat: Threat, val maxAge: Duration, val urlOf: (Int, String) -> String?)

    /**
     * A loaded list, kept as the sorted 64-bit keys of its normalised URLs (see [key]) rather than the
     * URLs themselves: the URLhaus list has about 155,000 entries (40 MB of CSV), which as strings would
     * not fit the server's small heap. Two different URLs share a key with odds of about 1 in 10^14 per
     * check at that size.
     */
    class Snapshot(val source: Source, val keys: LongArray, val fileTime: Instant, val entries: Int)

    data class Status(val name: String, val state: String, val entries: Int, val snapshotTime: Instant?)

    data class Match(val source: String, val threat: Threat, val snapshotTime: Instant)

    @Volatile private var snapshots: Map<String, Snapshot> = emptyMap()

    val sources: List<Source> = listOf(
        // OpenPhish's free Community Feed is not listed: its terms (checked 2026-12-18) allow personal use
        // only and forbid customer protection and showing its data to others. See URL-CHECK.md.
        // URLhaus CSV export (needs a free abuse.ch Auth-Key): '#' comment lines; the third column is the URL.
        Source("urlhaus", "urlhaus.csv", Threat.MALWARE, Duration.ofHours(24)) { _, line ->
            if (line.isBlank() || line.startsWith("#")) null else csvFields(line).getOrNull(2)?.takeIf(::isWebUrl)
        },
        // PhishTank online-valid.csv (hourly; an application key from free registration): header row, second column is the URL.
        Source("phishtank", "phishtank.csv", Threat.PHISHING, Duration.ofHours(24)) { i, line ->
            if (i == 0 || line.isBlank()) null else csvFields(line).getOrNull(1)?.takeIf(::isWebUrl)
        },
    )

    /** Loads every snapshot file that is present. A file that does not parse keeps the last good one. */
    fun reload() {
        if (dir == null || !dir.isDirectory) { snapshots = emptyMap(); return }
        val next = HashMap(snapshots)
        for (s in sources) {
            val f = File(dir, s.file)
            if (!f.isFile) { next.remove(s.name); continue }
            val loaded = next[s.name]
            if (loaded != null && loaded.fileTime == Instant.ofEpochMilli(f.lastModified())) continue
            read(s, f)?.let { next[s.name] = it }
        }
        snapshots = next
    }

    /** Reads one list file line by line; null when it is too big, unreadable, or holds no URL. */
    private fun read(s: Source, f: File): Snapshot? {
        if (f.length() > MAX_FILE_BYTES) return null
        return runCatching {
            var keys = LongArray(1024); var n = 0; var entries = 0
            f.bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.forEachIndexed { i, line ->
                    val url = s.urlOf(i, line) ?: return@forEachIndexed
                    entries++
                    val k = normalize(url)?.let(::key) ?: return@forEachIndexed
                    if (n == keys.size) keys = keys.copyOf(n * 2)
                    keys[n++] = k
                }
            }
            if (entries == 0) return null
            val sorted = keys.copyOf(n).also { it.sort() }
            Snapshot(s, sorted, Instant.ofEpochMilli(f.lastModified()), entries)
        }.getOrNull().also {
            // Reading a big list leaves tens of MB of short-lived strings; a full collection lets the
            // serial collector give that heap back, which matters on a 512 MB server. Rare: once per new file.
            if (f.length() > 1_000_000) System.gc()
        }
    }

    /**
     * Checks a new snapshot file (size, format, at least one entry) and moves it in atomically.
     * Returns false, deletes [candidate] and keeps the old list when the new one is not usable.
     */
    fun installFile(name: String, candidate: File): Boolean {
        val s = sources.firstOrNull { it.name == name }
        val snap = if (s != null && dir != null) read(s, candidate) else null
        if (s == null || dir == null || snap == null) { candidate.delete(); return false }
        dir.mkdirs()
        val target = File(dir, s.file)
        Files.move(candidate.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        snapshots = snapshots + (s.name to Snapshot(s, snap.keys, Instant.ofEpochMilli(target.lastModified()), snap.entries))
        return true
    }

    /** [installFile] for a list already in memory (tests, small lists). */
    fun install(name: String, bytes: ByteArray): Boolean {
        val s = sources.firstOrNull { it.name == name } ?: return false
        if (dir == null || bytes.size > MAX_FILE_BYTES) return false
        dir.mkdirs()
        val tmp = File(dir, s.file + ".tmp")
        tmp.writeBytes(bytes)
        return installFile(name, tmp)
    }

    /** Where a download of list [name] should be written before [installFile]; null if none. */
    fun tempFileFor(name: String): File? {
        val s = sources.firstOrNull { it.name == name } ?: return null
        return dir?.let { it.mkdirs(); File(it, s.file + ".tmp") }
    }

    fun status(): List<Status> = sources.map { s ->
        val snap = snapshots[s.name]
        when {
            snap == null -> Status(s.name, "missing", 0, null)
            Duration.between(snap.fileTime, clock()) > s.maxAge -> Status(s.name, "stale", snap.entries, snap.fileTime)
            else -> Status(s.name, "fresh", snap.entries, snap.fileTime)
        }
    }

    /** "completed": every loaded list is fresh and at least one is; "partial"; "stale"; or "unavailable". */
    fun coverage(): String {
        val st = status().filter { it.state != "missing" }
        return when {
            st.isEmpty() -> "unavailable"
            st.all { it.state == "fresh" } -> "completed"
            st.any { it.state == "fresh" } -> "partial"
            else -> "stale"
        }
    }

    /** Exact matches of this URL in the lists that are loaded (fresh or stale; the report says which). */
    fun match(url: String): List<Match> {
        val k = normalize(url)?.let(::key) ?: return emptyList()
        return snapshots.values.filter { it.keys.binarySearch(k) >= 0 }.map { Match(it.source.name, it.source.threat, it.fileTime) }
    }

    companion object {
        const val MAX_FILE_BYTES = 64L * 1024 * 1024

        private fun isWebUrl(u: String) = u.startsWith("http://") || u.startsWith("https://")

        /** The first 8 bytes of the SHA-256 of a normalised URL. */
        fun key(normalized: String): Long =
            ByteBuffer.wrap(MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))).long

        /**
         * The same key for a link and for a list entry: scheme and host in lower case (host in ASCII),
         * default port dropped, an empty path written "/", the fragment dropped. Path and query stay
         * exactly as written, not decoded, so their meaning does not change.
         */
        fun normalize(url: String): String? {
            val u = when (val p = UrlInput.parse(url)) { is LinkInput.Ok -> p.link; else -> return null }
            val defaultPort = (u.scheme == "http" && u.port == 80) || (u.scheme == "https" && u.port == 443)
            val port = if (u.port == null || defaultPort) "" else ":${u.port}"
            var rest = u.rest.substringBefore('#')
            if (rest.isEmpty() || rest.startsWith("?")) rest = "/$rest"
            return runCatching { URI("${u.scheme}://${u.asciiHost}$port$rest").toString() }.getOrNull()
        }

        /** One CSV line (quoted fields with "" escapes). */
        fun csvFields(line: String): List<String> {
            val out = ArrayList<String>(); val sb = StringBuilder(); var q = false; var i = 0
            while (i < line.length) {
                val c = line[i]
                when {
                    q && c == '"' && line.getOrNull(i + 1) == '"' -> { sb.append('"'); i++ }
                    c == '"' -> q = !q
                    c == ',' && !q -> { out += sb.toString(); sb.setLength(0) }
                    else -> sb.append(c)
                }
                i++
            }
            out += sb.toString()
            return out
        }
    }
}
