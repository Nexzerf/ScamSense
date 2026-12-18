package com.scamsense.checkapi

import java.io.File
import java.net.ProxySelector
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.Instant

/**
 * Downloads the URLhaus list into [store] with the operator's free abuse.ch Auth-Key
 * (env URLHAUS_AUTH_KEY). Only the list is downloaded: a visitor's link is never sent anywhere.
 *
 * URLhaus Community API (checked 2026-12-18 at https://urlhaus.abuse.ch/api/): the key goes in the
 * URL, files are regenerated every 5 minutes, use is under abuse.ch's fair use principles. This
 * fetches far less often than that ([INTERVAL]). The download streams to a file and is read
 * line by line, so the 40 MB list never sits in memory whole.
 *
 * The key is part of the request URL, so neither the URL nor an exception message is ever logged:
 * only the HTTP status, a byte count, or the exception's class name.
 */
class FeedFetcher(
    private val store: FeedStore,
    private val authKey: String,
    /** Downloads [URI] into the file; returns the HTTP status. */
    private val get: (URI, File) -> Int = ::httpGet,
    private val log: (String) -> Unit = ::println,
) {
    @Volatile var lastAttempt: Instant? = null; private set
    @Volatile var lastResult: String = "not_run"; private set

    /** One download and install. Returns true when a new snapshot is in use. */
    fun fetchUrlhaus(): Boolean {
        lastAttempt = Instant.now()
        val tmp = store.tempFileFor("urlhaus") ?: run { lastResult = "no_feed_dir"; log("check-api: urlhaus download $lastResult"); return false }
        val result = runCatching { get(URI.create("$BASE/$authKey/$FILE"), tmp) }
        val bytes = if (tmp.isFile) tmp.length() else 0L
        val ok = result.fold(
            onSuccess = { status ->
                when {
                    status != 200 -> { lastResult = "http_$status"; tmp.delete(); false }
                    !store.installFile("urlhaus", tmp) -> { lastResult = "rejected"; false }
                    else -> { lastResult = "ok"; true }
                }
            },
            onFailure = { e -> lastResult = "error_${e.javaClass.simpleName}"; tmp.delete(); false },
        )
        val entries = store.status().firstOrNull { it.name == "urlhaus" }?.entries
        log("check-api: urlhaus download $lastResult${if (ok) " ($bytes bytes, $entries entries)" else ""}")
        return ok
    }

    companion object {
        const val BASE = "https://urlhaus-api.abuse.ch/v2/files/exports"
        /** URLs added in the last 30 days (the export the URLhaus API page shows as its example). */
        const val FILE = "recent.csv"
        /** Once an hour: the file is about 40 MB, and abuse.ch asks for fair use. */
        val INTERVAL: Duration = Duration.ofMinutes(60)

        // The JVM's proxy settings, if any (none on Render; used where outbound traffic goes through a proxy).
        private val client: HttpClient = HttpClient.newBuilder().proxy(ProxySelector.getDefault())
            .connectTimeout(Duration.ofSeconds(20)).followRedirects(HttpClient.Redirect.NORMAL).build()

        fun httpGet(uri: URI, into: File): Int {
            val req = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(120))
                .header("User-Agent", "OnTumMai-check-api/1 (link checker; downloads the list only)").GET().build()
            val res = client.send(req, HttpResponse.BodyHandlers.ofInputStream())
            var total = 0L
            res.body().use { input ->
                into.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        total += n
                        if (total > FeedStore.MAX_FILE_BYTES) return 413
                        out.write(buf, 0, n)
                    }
                }
            }
            return res.statusCode()
        }
    }
}
