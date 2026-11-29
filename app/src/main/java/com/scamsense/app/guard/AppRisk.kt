package com.scamsense.app.guard

import java.util.Locale

/** What ScamSense knows about one installed app (collected by [AppScanner]). */
data class AppFacts(
    val packageName: String,
    val label: String,
    val system: Boolean = false,
    /** Package that installed it (store), null when installed from a file or over USB. */
    val installer: String? = null,
    val accessibilityEnabled: Boolean = false,
    val deviceAdmin: Boolean = false,
    val notificationAccess: Boolean = false,
    val readsSms: Boolean = false,
    val drawsOverApps: Boolean = false,
    val hiddenIcon: Boolean = false,
    val firstInstalled: Long = 0L,
)

/** An app worth a look, with plain-Thai reasons. */
data class RiskyApp(val facts: AppFacts, val dangerous: Boolean, val reasons: List<String>)

/**
 * Rules for the "dangerous app" check. Scam gangs get victims to install a remote-control
 * app (AnyDesk, RustDesk, …) or a fake government/bank app from a link; once it has
 * accessibility access it reads the screen and taps the bank app by itself. Pure: no
 * Android calls, so every rule is unit-tested.
 */
object AppRisk {

    /** App stores. Anything else (a browser, LINE, a file manager, USB) counts as "from a file". */
    private val STORES = setOf(
        "com.android.vending", "com.google.android.feedback",
        "com.heytap.market", "com.oppo.market", "com.coloros.appstore",
        "com.sec.android.app.samsungapps", "com.huawei.appmarket",
        "com.xiaomi.market", "com.xiaomi.mipicks", "com.xiaomi.discover",
        "com.vivo.appstore", "com.bbk.appstore", "com.amazon.venezia",
        "com.transsion.phoenix", "com.android.packageinstaller.store",
    )

    private val REMOTE_CONTROL = listOf(
        "com.anydesk.", "com.teamviewer.", "com.carriez.flutter_hbb", "com.rustdesk.", "com.sand.airdroid",
        "com.sand.airmirror", "com.zoho.assist", "com.splashtop.sos", "com.realvnc.server", "com.ammyy.",
        "com.remotepc.", "com.screenleap.", "net.supremo.",
    )

    /** Who scammers pretend to be. A real app of theirs comes from a store. */
    private val OFFICIAL_NAMES = listOf(
        "กรมที่ดิน", "ที่ดิน", "การไฟฟ้า", "กฟภ", "กฟน", "การประปา", "สรรพากร", "ภาษี", "ประกันสังคม", "ตำรวจ", "สอบสวน",
        "dsi", "ปปง", "amlo", "กสทช", "nbtc", "ศาล", "กรมการขนส่ง", "ขนส่ง", "dlt", "กรมการปกครอง", "ทางรัฐ", "thaid",
        "ไปรษณีย์", "thailand post", "เป๋าตัง", "คนละครึ่ง", "เงินดิจิทัล", "บำนาญ", "เบี้ยยังชีพ", "กรมบัญชีกลาง",
        "pea", "mea", "pwa", "mwa", "sso", "revenue", "police", "land department",
    )

    fun fromStore(installer: String?): Boolean = installer != null && installer in STORES

    fun isRemoteControl(pkg: String): Boolean = REMOTE_CONTROL.any { pkg.startsWith(it) || pkg == it.trimEnd('.') }

    fun impersonates(label: String): Boolean {
        val name = label.lowercase(Locale.ROOT)
        val words = name.split(Regex("[^a-z0-9ก-๙]+")).filter { it.isNotEmpty() }.toSet()
        return OFFICIAL_NAMES.any { key ->
            if (key.all { it in 'a'..'z' } && key.length <= 4) key in words else key in name
        } || BankApps.isBankApp("", label)
    }

    /** Null when the app looks fine. */
    fun assess(f: AppFacts, ownPackage: String = "com.scamsense.app"): RiskyApp? {
        if (f.system || f.packageName == ownPackage || f.packageName.startsWith("$ownPackage.")) return null
        val sideloaded = !fromStore(f.installer)
        val danger = ArrayList<String>()
        val caution = ArrayList<String>()

        if (isRemoteControl(f.packageName)) {
            danger += "แอปควบคุมเครื่องจากระยะไกล มิจฉาชีพใช้ดูหน้าจอและกดโอนเงินแทนคุณ ถ้าไม่ได้ติดตั้งเองให้ลบทันที"
        }
        if (sideloaded && impersonates(f.label)) {
            danger += "ชื่อเหมือนหน่วยงานรัฐหรือธนาคาร แต่ไม่ได้มาจาก Play Store (แอปของจริงต้องโหลดจากร้านแอปเท่านั้น)"
        }
        if (f.accessibilityEnabled) {
            if (sideloaded) danger += "ติดตั้งจากไฟล์ และเปิดสิทธิ์ \"การช่วยเหลือพิเศษ\" ไว้ ซึ่งอ่านหน้าจอและกดแทนคุณได้"
            else caution += "เปิดสิทธิ์ \"การช่วยเหลือพิเศษ\" ไว้ อ่านหน้าจอและกดแทนคุณได้ ถ้าไม่ได้ตั้งใจเปิด ให้ปิด"
        }
        if (f.deviceAdmin && sideloaded) {
            danger += "ตั้งตัวเองเป็น \"ผู้ดูแลอุปกรณ์\" ทำให้ลบยาก"
        }
        if (sideloaded) {
            if (f.readsSms) caution += "อ่าน SMS ได้ อาจขโมยรหัส OTP"
            if (f.notificationAccess) caution += "อ่านการแจ้งเตือนได้ อาจเห็นรหัส OTP"
            if (f.drawsOverApps) caution += "แสดงทับแอปอื่นได้ อาจทำหน้าจอปลอมหลอกให้กรอกรหัส"
            if (f.hiddenIcon) caution += "ไม่มีไอคอนบนหน้าจอ (ซ่อนตัว)"
        }
        if (danger.isEmpty() && caution.isEmpty()) return null
        // Several warning signs together from an app installed from a file: treat as dangerous.
        val dangerous = danger.isNotEmpty() || (sideloaded && caution.size >= 2)
        return RiskyApp(f, dangerous, danger + caution)
    }

    /** Most dangerous first, then the most recently installed. */
    fun sort(apps: List<RiskyApp>): List<RiskyApp> =
        apps.sortedWith(compareByDescending<RiskyApp> { it.dangerous }.thenByDescending { it.reasons.size }.thenByDescending { it.facts.firstInstalled })
}
