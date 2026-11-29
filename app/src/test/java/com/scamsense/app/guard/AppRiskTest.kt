package com.scamsense.app.guard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppRiskTest {

    private val play = "com.android.vending"
    private fun app(pkg: String, label: String, installer: String? = null) = AppFacts(pkg, label, installer = installer)

    @Test fun remoteControlAppsAreDangerousEvenFromTheStore() {
        listOf("com.anydesk.anydeskandroid", "com.teamviewer.quicksupport.market", "com.carriez.flutter_hbb", "com.sand.airdroid")
            .forEach { pkg ->
                val r = AppRisk.assess(app(pkg, "Remote", play))
                assertNotNull(pkg, r); assertTrue(pkg, r!!.dangerous)
            }
    }

    @Test fun fakeGovernmentOrBankAppFromAFileIsDangerous() {
        listOf("กรมที่ดิน", "การไฟฟ้าส่วนภูมิภาค", "สรรพากร ภาษีคืน", "PEA Smart Plus", "K PLUS", "ประกันสังคม").forEach { label ->
            val r = AppRisk.assess(app("com.x.${label.hashCode().toUInt()}", label, installer = "com.android.chrome"))
            assertNotNull(label, r); assertTrue(label, r!!.dangerous)
        }
    }

    @Test fun realGovernmentAndBankAppsFromTheStoreAreFine() {
        listOf("ทางรัฐ", "PEA Smart Plus", "K PLUS", "SSO Connect", "ThaID").forEach { label ->
            assertNull(label, AppRisk.assess(app("th.go.${label.length}", label, play)))
        }
    }

    @Test fun shortNamesOnlyMatchWholeWords() {
        assertFalse(AppRisk.impersonates("Peach Puzzle"))
        assertFalse(AppRisk.impersonates("Measure Tape"))
        assertTrue(AppRisk.impersonates("MEA Smart Life"))
    }

    @Test fun accessibilityFromAFileIsDangerousFromTheStoreACaution() {
        val sideloaded = AppRisk.assess(AppFacts("com.evil.helper", "Helper", installer = null, accessibilityEnabled = true))!!
        assertTrue(sideloaded.dangerous)
        val store = AppRisk.assess(AppFacts("com.passwords", "Passwords", installer = play, accessibilityEnabled = true))!!
        assertFalse(store.dangerous)
        assertEquals(1, store.reasons.size)
    }

    @Test fun severalWarningSignsFromAFileAddUpToDangerous() {
        val one = AppRisk.assess(AppFacts("com.a", "Flashlight", installer = "com.google.android.packageinstaller", readsSms = true))!!
        assertFalse(one.dangerous)
        val two = AppRisk.assess(AppFacts("com.b", "Flashlight", installer = null, readsSms = true, hiddenIcon = true))!!
        assertTrue(two.dangerous)
        assertEquals(2, two.reasons.size)
    }

    @Test fun storeAppsWithPermissionsAreNotFlagged() {
        assertNull(AppRisk.assess(AppFacts("com.google.android.apps.messaging2", "Messages", installer = play, readsSms = true,
            drawsOverApps = true, notificationAccess = true)))
        assertNull(AppRisk.assess(AppFacts("com.oppo.thing", "Thing", installer = "com.heytap.market", hiddenIcon = true)))
    }

    @Test fun systemAppsAndScamSenseItselfAreSkipped() {
        assertNull(AppRisk.assess(AppFacts("com.android.talkback", "TalkBack", system = true, accessibilityEnabled = true)))
        assertNull(AppRisk.assess(AppFacts("com.scamsense.app", "ScamSense", installer = null, notificationAccess = true, readsSms = true)))
    }

    @Test fun plainSideloadedAppIsNotFlagged() {
        assertNull(AppRisk.assess(AppFacts("com.game", "My Game", installer = null)))
    }

    @Test fun deviceAdminFromAFileIsDangerous() {
        assertTrue(AppRisk.assess(AppFacts("com.lock", "System Update", installer = null, deviceAdmin = true))!!.dangerous)
    }

    @Test fun sortPutsDangerousFirst() {
        val a = AppRisk.assess(AppFacts("com.a", "A", installer = null, readsSms = true))!!
        val b = AppRisk.assess(app("com.anydesk.anydeskandroid", "AnyDesk", play))!!
        assertEquals(listOf(b, a), AppRisk.sort(listOf(a, b)))
    }
}
