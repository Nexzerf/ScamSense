package com.scamsense.checkapi

import java.io.File
import java.net.URI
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

    /** A list format this server can read. Which lists are enabled is the operator's choice (see docs). */
    data class Source(val name: String, val file: String, val threat: Threat, val maxAge: Duration, val parse: (String) -> List<String>)

    data class Snapshot(val source: Source, val urls: Set<String>, val fileTime: Instant, val entries: Int)

    data class Status(val name: String, val state: String, val entries: Int, val snapshotTime: Instant?)

    data class Match(val source: String, val threat: Threat, val snapshotTime: Instant)

    @Volatile private var snapshots: Map<String, Snapshot> = emptyMap()

    val sources: List<Source> = listOf(
        // OpenPhish community feed: one URL per line.
        Source("openphish", "openphish.txt", Threat.PHISHING, Duration.ofHours(24)) { text ->
            text.lineSequence().map { it.trim() }.filter { it.startsWith("http://") || it.startsWith("https://") }.toList()
        },
        // URLhaus CSV (csv_online): comment lines start with '#'; the third column is the URL.
        Source("urlhaus", "urlhaus.csv", Threat.MALWARE, Duration.ofHours(24)) { text ->
            text.lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }
                .mapNotNull { line -> csvFields(line).getOrNull(2)?.takeIf { it.startsWith("http://") || it.startsWith("https://") } }.toList()
        },
        // PhishTank verified_online.csv: header row, the second column is the URL.
        Source("phishtank", "phishtank.csv", Threat.PHISHING, Duration.ofHours(24)) { text ->
            text.lineSequence().drop(1).filter { it.isNotBlank() }
                .mapNotNull { line -> csvFields(line).getOrNull(1)?.takeIf { it.startsWith("http://") || it.startsWith("https://") } }.toList()
        },
    )

    /** Loads every snapshot file that is present. A file that does not parse keeps the last good one. */
    fun reload() {
        if (dir == null || !dir.isDirectory) { snapshots = emptyMap(); return }
        val next = HashMap(snapshots)
        for (s in sources) {
            val f = File(dir, s.file)
            if (!f.isFile) { next.remove(s.name); continue }
            if (f.length() > MAX_FILE_BYTES) continue
            val urls = runCatching { s.parse(f.readText(Charsets.UTF_8)) }.getOrNull() ?: continue
            if (urls.isEmpty()) continue
            next[s.name] = Snapshot(s, urls.mapNotNull(::normalize).toHashSet(), Instant.ofEpochMilli(f.lastModified()), urls.size)
        }
        snapshots = next
    }

    /**
     * Checks a new snapshot (size, format, at least one entry) and swaps it in atomically.
     * Returns false and keeps the old file when the new one is not usable.
     */
    fun install(name: String, bytes: ByteArray): Boolean {
        val s = sources.firstOrNull { it.name == name } ?: return false
        if (dir == null || bytes.size > MAX_FILE_BYTES) return false
        val urls = runCatching { s.parse(bytes.decodeToString()) }.getOrNull() ?: return false
        if (urls.isEmpty()) return false
        dir.mkdirs()
        val tmp = File(dir, s.file + ".tmp")
        tmp.writeBytes(bytes)
        Files.move(tmp.toPath(), File(dir, s.file).toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        reload()
        return true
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
        val key = normalize(url) ?: return emptyList()
        return snapshots.values.filter { key in it.urls }.map { Match(it.source.name, it.source.threat, it.fileTime) }
    }

    companion object {
        const val MAX_FILE_BYTES = 64L * 1024 * 1024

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
