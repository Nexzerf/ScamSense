package com.scamsense.app.guard

import java.util.Locale

/**
 * Recognises banking and e-wallet apps — the apps a scammer walks a victim through to move
 * money. Known Thai package names first; otherwise the app's name (any bank renames or
 * new e-wallet still says "bank", "ธนาคาร", its brand, …).
 */
object BankApps {

    private val PACKAGES = setOf(
        "com.kasikorn.retail.mbanking.wap", // K PLUS
        "com.kasikornbank.kbiz",            // K BIZ
        "com.kbank.make",                   // MAKE by KBank
        "com.scb.phone",                    // SCB EASY
        "ktbcs.netbank",                    // Krungthai NEXT
        "com.ktb.customer.qr",              // เป๋าตัง
        "com.bbl.mobilebanking",            // Bualuang mBanking
        "com.krungsri.kma",                 // KMA Krungsri
        "com.krungsri.kept",                // Kept
        "com.TMBTOUCH.PRODUCTION",          // ttb touch
        "com.mobilife.gsb.mymo",            // MyMo (ออมสิน)
        "th.co.truemoney.wallet",           // TrueMoney
        "com.uob.mighty.th",                // UOB TMRW
        "com.cimbthai.digital",             // CIMB THAI
        "com.baac.amobileplus",             // ธ.ก.ส. A-Mobile
        "com.ghbank.ghball",                // GHB ALL
        "com.kiatnakin.kkpmobile",          // KKP Mobile
        "com.lhbank.mobile",                // LH Bank
        "com.icbcthai.mobile",              // ICBC (Thai)
        "com.shopeepay.th",                 // ShopeePay
        "com.paypal.android.p2pmobile",
    )

    /** Matched anywhere in the app name (long enough not to hit unrelated apps). */
    private val NAME_PARTS = listOf(
        "ธนาคาร", "แบงก์", "แบงค์", "bank", "banking", "เป๋าตัง", "paotang", "truemoney", "ทรูมันนี่",
        "k plus", "kplus", "scb easy", "krungthai", "กรุงไทย", "krungsri", "กรุงศรี", "bualuang", "บัวหลวง",
        "ttb touch", "mymo", "ออมสิน", "ธ.ก.ส", "a-mobile", "ghb all", "ธอส", "wallet",
    )

    /** Short brands: must be a whole word ("SCB", not "scbx-games"). */
    private val NAME_WORDS = setOf("scb", "ktb", "bbl", "kbank", "ttb", "uob", "cimb", "kkp", "baac", "gsb", "ghb", "tmrw", "kept")

    /** Names that contain a keyword but are not for moving money. */
    private val NOT_MONEY = listOf("power bank", "powerbank", "food bank", "question bank", "wallpaper", "google wallet")

    fun isBankApp(packageName: String, label: String?): Boolean {
        if (packageName in PACKAGES) return true
        val name = label?.lowercase(Locale.ROOT)?.trim().orEmpty()
        if (name.isEmpty()) return false
        if (NOT_MONEY.any { it in name }) return false
        if (NAME_PARTS.any { it in name }) return true
        val words = name.split(Regex("[^a-z0-9ก-๙]+")).filter { it.isNotEmpty() }
        return words.any { it in NAME_WORDS }
    }
}
