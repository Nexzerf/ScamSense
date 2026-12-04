package com.scamsense.app.guard

import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Browser
import android.provider.Settings
import androidx.core.content.edit
import com.scamsense.app.ui.alert.LinkCheckActivity
import com.scamsense.core.engine.RiskLevel
import org.json.JSONArray
import org.json.JSONObject

/**
 * "Check every link before it opens." When the family turns it on, OnTumMai becomes the
 * phone's link opener (the browser role): a tapped link reaches [LinkCheckActivity] first.
 * A safe link goes straight on to the real browser with nothing shown; a risky link, or any
 * link from a message OnTumMai flagged, is stopped with a full-screen warning.
 *
 * The link-opener activity is disabled until the feature is turned on, so other people never
 * see OnTumMai in a "open with" chooser.
 */
object LinkGuard {

    private const val PREFS = "link_guard"
    private const val KEY_BROWSER = "browser"

    private fun component(context: Context) = ComponentName(context, LinkCheckActivity::class.java)

    private fun webIntent() = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/")).addCategory(Intent.CATEGORY_BROWSABLE)

    /** OnTumMai is the phone's default link opener right now. */
    fun isActive(context: Context): Boolean {
        if (!isComponentEnabled(context)) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_BROWSER)) return rm.isRoleHeld(RoleManager.ROLE_BROWSER)
        }
        val def = context.packageManager.resolveActivity(webIntent(), PackageManager.MATCH_DEFAULT_ONLY)
        return def?.activityInfo?.packageName == context.packageName
    }

    private fun isComponentEnabled(context: Context): Boolean =
        context.packageManager.getComponentEnabledSetting(component(context)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    /**
     * Step 1 of turning it on: remember the browser in use (links go on to it), make the
     * link-opener activity visible to the system, and return the intent that asks the user to
     * pick OnTumMai as default (the system's own dialog, or the default-apps settings page).
     */
    fun prepare(context: Context): Intent {
        val pm = context.packageManager
        val current = pm.resolveActivity(webIntent(), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        if (current != null && current != context.packageName && current != "android") rememberBrowser(context, current)
        pm.setComponentEnabledSetting(component(context), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_BROWSER)) return rm.createRequestRoleIntent(RoleManager.ROLE_BROWSER)
        }
        return defaultAppsSettings()
    }

    /** Where the user picks another browser to turn link checking off. */
    fun defaultAppsSettings(): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
        else Intent(Settings.ACTION_SETTINGS)

    /** Turned off in settings (another browser chosen): hide the link-opener activity again. */
    fun disableIfNotDefault(context: Context) {
        if (isComponentEnabled(context) && !isActive(context)) {
            context.packageManager.setComponentEnabledSetting(component(context),
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, PackageManager.DONT_KILL_APP)
        }
    }

    private fun rememberBrowser(context: Context, pkg: String) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(KEY_BROWSER, pkg) }

    /** Installed browsers other than OnTumMai. */
    fun browsers(context: Context): List<String> {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val all = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) pm.queryIntentActivities(webIntent(), PackageManager.MATCH_ALL)
        else pm.queryIntentActivities(webIntent(), 0)
        return all.map { it.activityInfo.packageName }.filter { it != context.packageName }.distinct()
    }

    /** The browser a checked link goes on to: the one in use before, else Chrome, else any. */
    fun realBrowser(context: Context): String? {
        val list = browsers(context)
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_BROWSER, null)
        return LinkGuardPolicy.pickBrowser(saved, list)
    }

    /** Opens [uri] in the real browser. False when there is none. */
    fun forward(context: Context, uri: Uri, from: Intent?): Boolean {
        val pkg = realBrowser(context) ?: return false
        val i = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE).setPackage(pkg)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        from?.getStringExtra(Browser.EXTRA_APPLICATION_ID)?.let { i.putExtra(Browser.EXTRA_APPLICATION_ID, it) }
        return runCatching { context.startActivity(i); true }.getOrDefault(false)
    }

    /** True for an installed app that opens web links (used to spot a browser coming to the front). */
    fun isBrowser(context: Context, pkg: String): Boolean = pkg in browsers(context)
}

/** Links found in messages OnTumMai flagged, for 7 days (app-private prefs). */
object FlaggedLinks {
    private const val PREFS = "flagged_links"
    private const val KEY = "links"
    const val KEEP_MS = 7 * 24 * 60 * 60_000L
    private const val MAX = 100

    data class Entry(val key: String, val at: Long, val dangerous: Boolean, val from: String)

    private fun load(context: Context): List<Entry> = runCatching {
        val a = JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]"))
        (0 until a.length()).map { a.getJSONObject(it) }.map {
            Entry(it.getString("k"), it.getLong("t"), it.getBoolean("d"), it.optString("f"))
        }
    }.getOrDefault(emptyList())

    @Synchronized
    fun add(context: Context, urls: List<String>, dangerous: Boolean, from: String, now: Long = System.currentTimeMillis()) {
        if (urls.isEmpty()) return
        val keys = urls.mapNotNull { LinkGuardPolicy.key(it) }.toSet()
        val kept = load(context).filter { now - it.at < KEEP_MS && it.key !in keys }
        val all = (kept + keys.map { Entry(it, now, dangerous, from) }).takeLast(MAX)
        val a = JSONArray()
        for (e in all) a.put(JSONObject().put("k", e.key).put("t", e.at).put("d", e.dangerous).put("f", e.from))
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(KEY, a.toString()) }
    }

    fun find(context: Context, url: String, now: Long = System.currentTimeMillis()): Entry? {
        val k = LinkGuardPolicy.key(url) ?: return null
        return load(context).lastOrNull { it.key == k && now - it.at < KEEP_MS }
    }

    /** The newest dangerous message with a link, if it came within [withinMs]. */
    fun latestDangerous(context: Context, withinMs: Long, now: Long = System.currentTimeMillis()): Entry? =
        load(context).lastOrNull { it.dangerous && now - it.at in 0 until withinMs }
}

/** The decisions, with no Android in them (unit-tested). */
object LinkGuardPolicy {

    enum class Verdict { OPEN, WARN, BLOCK }

    /** Same link however it is written: no scheme, "www.", fragment or trailing slash; host in lower case. */
    fun key(url: String): String? {
        var s = url.trim().trimEnd('.', ',', ')', ']', '>', '"', '\'')
        s = s.replace(Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://"), "")
        s = s.substringBefore('#')
        if (s.isBlank()) return null
        val slash = s.indexOfFirst { it == '/' || it == '?' }
        var host = (if (slash < 0) s else s.substring(0, slash)).lowercase().substringAfterLast('@').substringBefore(':')
        if (host.startsWith("www.")) host = host.removePrefix("www.")
        if (host.isBlank() || '.' !in host) return null
        val rest = (if (slash < 0) "" else s.substring(slash)).trimEnd('/')
        return host + rest
    }

    /**
     * A link from a message OnTumMai called dangerous is blocked, whatever it looks like; from a
     * suspicious message, warned. Otherwise the link checker's own level decides.
     */
    fun decide(linkLevel: RiskLevel?, flagged: FlaggedLinks.Entry?): Verdict = when {
        flagged?.dangerous == true -> Verdict.BLOCK
        linkLevel == RiskLevel.DANGEROUS -> Verdict.BLOCK
        flagged != null || linkLevel == RiskLevel.SUSPICIOUS -> Verdict.WARN
        else -> Verdict.OPEN
    }

    /** Seconds before "open anyway" can be pressed. */
    fun holdSeconds(verdict: Verdict): Int = if (verdict == Verdict.BLOCK) 10 else 5

    fun pickBrowser(saved: String?, installed: List<String>): String? = when {
        saved != null && saved in installed -> saved
        "com.android.chrome" in installed -> "com.android.chrome"
        else -> installed.firstOrNull()
    }

    /** A browser in front soon after a dangerous message with a link: warn, unless just warned. */
    const val BROWSER_WINDOW_MS = 30 * 60_000L
    const val BROWSER_RESHOW_MS = 60_000L
    const val BROWSER_SNOOZE_MS = 10 * 60_000L

    fun shouldWarnBrowser(now: Long, latestDangerousAt: Long?, snoozedUntil: Long, lastWarnAt: Long, linkGuardActive: Boolean): Boolean {
        if (linkGuardActive) return false // every link was already checked on the way in
        if (latestDangerousAt == null || now - latestDangerousAt !in 0 until BROWSER_WINDOW_MS) return false
        if (now < snoozedUntil) return false
        return now - lastWarnAt >= BROWSER_RESHOW_MS
    }
}
