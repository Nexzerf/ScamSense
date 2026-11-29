package com.scamsense.app.guard

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.edit

/** Reads installed apps into [AppFacts] and runs [AppRisk] over them. Call off the main thread. */
object AppScanner {

    data class Result(val scanned: Int, val risky: List<RiskyApp>, val at: Long)

    private const val PREFS = "app_scan"

    fun scan(context: Context): Result {
        val pm = context.packageManager
        val packages = installed(pm)
        val ctx = Shared(context)
        val risky = packages.mapNotNull { p -> runCatching { AppRisk.assess(facts(context, pm, p, ctx), context.packageName) }.getOrNull() }
        return Result(packages.size, AppRisk.sort(risky), System.currentTimeMillis())
    }

    /** One app (e.g. just installed). */
    fun check(context: Context, packageName: String): RiskyApp? = runCatching {
        val pm = context.packageManager
        val p = packageInfo(pm, packageName)
        AppRisk.assess(facts(context, pm, p, Shared(context)), context.packageName)
    }.getOrNull()

    /**
     * Risky apps not reported before. Each counts once in [ProtectionStats], so the
     * weekly summary and repeated scans do not count the same app twice.
     */
    fun newlyFound(context: Context, risky: List<RiskyApp>): List<RiskyApp> {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seen = p.getStringSet("seen", emptySet()).orEmpty()
        val fresh = risky.filter { it.facts.packageName !in seen }
        if (fresh.isNotEmpty()) {
            fresh.forEach { ProtectionStats.record(context, ProtectionStats.Event.RISKY_APP) }
            p.edit { putStringSet("seen", (seen + fresh.map { it.facts.packageName }).toSet()) }
        }
        return fresh
    }

    // ------------------------------------------------------------------ actions

    fun uninstallIntent(pkg: String): Intent = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", pkg, null))

    fun appInfoIntent(pkg: String): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null))

    fun accessibilitySettings(): Intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)

    /** The "device admin apps" list; the admin must be switched off before the app can be removed. */
    fun deviceAdminSettings(): Array<Intent> = arrayOf(
        Intent().setClassName("com.android.settings", "com.android.settings.DeviceAdminSettings"),
        Intent(Settings.ACTION_SECURITY_SETTINGS),
    )

    // ------------------------------------------------------------------ collection

    /** Settings read once per scan. */
    private class Shared(context: Context) {
        val accessibility: Set<String> = enabledPackages(context, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        val listeners: Set<String> = enabledPackages(context, "enabled_notification_listeners")
        val admins: Set<String> = runCatching {
            context.getSystemService(DevicePolicyManager::class.java)?.activeAdmins.orEmpty().map { it.packageName }.toSet()
        }.getOrDefault(emptySet())
    }

    private fun enabledPackages(context: Context, key: String): Set<String> =
        Settings.Secure.getString(context.contentResolver, key).orEmpty()
            .split(':').mapNotNull { it.substringBefore('/').trim().takeIf { s -> s.isNotEmpty() } }.toSet()

    @Suppress("DEPRECATION")
    private fun installed(pm: PackageManager): List<PackageInfo> =
        if (Build.VERSION.SDK_INT >= 33) pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
        else pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)

    @Suppress("DEPRECATION")
    private fun packageInfo(pm: PackageManager, pkg: String): PackageInfo =
        if (Build.VERSION.SDK_INT >= 33) pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
        else pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS)

    private fun facts(context: Context, pm: PackageManager, p: PackageInfo, s: Shared): AppFacts {
        val ai = p.applicationInfo
        val system = ai != null && (ai.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
        val granted = p.requestedPermissions.orEmpty().filterIndexed { i, _ ->
            val flags = p.requestedPermissionsFlags?.getOrNull(i) ?: 0
            flags and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0
        }.toSet()
        val requested = p.requestedPermissions.orEmpty().toSet()
        return AppFacts(
            packageName = p.packageName,
            label = ai?.let { runCatching { pm.getApplicationLabel(it).toString() }.getOrNull() } ?: p.packageName,
            system = system,
            installer = installer(pm, p.packageName),
            accessibilityEnabled = p.packageName in s.accessibility,
            deviceAdmin = p.packageName in s.admins,
            notificationAccess = p.packageName in s.listeners,
            readsSms = Manifest.permission.READ_SMS in granted || Manifest.permission.RECEIVE_SMS in granted,
            drawsOverApps = Manifest.permission.SYSTEM_ALERT_WINDOW in requested,
            hiddenIcon = !system && pm.getLaunchIntentForPackage(p.packageName) == null,
            firstInstalled = p.firstInstallTime,
        )
    }

    @Suppress("DEPRECATION")
    fun installer(pm: PackageManager, pkg: String): String? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) pm.getInstallSourceInfo(pkg).installingPackageName
        else pm.getInstallerPackageName(pkg)
    }.getOrNull()
}
