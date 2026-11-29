package com.scamsense.app.livecall

import com.scamsense.app.livecall.shell.HelperProtocol
import com.scamsense.app.livecall.shell.HelperProtocol.Command
import com.scamsense.app.livecall.shell.ShellDaemon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HelperProtocolTest {

    @Test fun parsesRequests() {
        assertEquals(Command.Ping, HelperProtocol.parse("PING"))
        assertEquals(Command.Quit, HelperProtocol.parse("QUIT\r"))
        assertEquals(Command.Audio(4, 16_000), HelperProtocol.parse("AUDIO 4 16000"))
        assertEquals(Command.Audio(1, 16_000), HelperProtocol.parse("AUDIO 1 999999")) // bad rate -> default
        assertEquals(Command.Shell("input keyevent KEYCODE_ENDCALL"), HelperProtocol.parse("SH input keyevent KEYCODE_ENDCALL"))
    }

    @Test fun rejectsJunk() {
        assertNull(HelperProtocol.parse(""))
        assertNull(HelperProtocol.parse("AUDIO x"))
        assertNull(HelperProtocol.parse("SH   "))
        assertNull(HelperProtocol.parse("rm -rf /"))
        assertNull(HelperProtocol.shell("echo a\nrm b")) // one line per request
    }

    @Test fun portsAreStableLoopbackRange() {
        val a = ShellDaemon.ports(10_234)
        assertEquals(a, ShellDaemon.ports(10_234))
        assertEquals(6, a.count())
        assertTrue(a.first >= 47_000 && a.last < 57_000)
    }

    @Test fun startCommandDetachesAndQuotes() {
        val cmd = HelperClient.startCommand("/data/app/x/base.apk", 10_234, 25, "ab12cd34ef56ab12cd34")!!
        // Regression: "setsid CLASSPATH=... app_process" runs a program named "CLASSPATH=...".
        assertTrue(cmd.startsWith("export CLASSPATH='/data/app/x/base.apk';"))
        assertTrue("( setsid /system/bin/app_process " in cmd)
        assertTrue("&" in cmd && HelperClient.LOG in cmd)
        assertTrue("( nohup /system/bin/app_process " in HelperClient.startCommand("/a.apk", 1, 1, "ab12cd34ef56ab12", "nohup")!!)
        assertNull(HelperClient.startCommand("/a.apk", 1, 1, "ab12cd34ef56ab12", "rm"))
        assertTrue(HelperClient.startCommand("/a.apk", 1, 1, "ab12cd34ef56ab12", "setsid", 6)!!.endsWith("sleep 6; echo started"))
        assertNull(HelperClient.startCommand("/a.apk", 1, 1, "ab12cd34ef56ab12", "setsid", 99))
        val probe = HelperClient.probeCommand("/a.apk", 1, 1, "ab12cd34ef56ab12")!!
        assertTrue("timeout 4 /system/bin/app_process" in probe && "pidof scamsense_shell" in probe)
        assertTrue(cmd.contains("ShellDaemon 10234 25 ab12cd34ef56ab12cd34"))
        assertNull(HelperClient.startCommand("/data/app/it's/base.apk", 1, 1, "ab12cd34ef56ab12"))
        assertNull(HelperClient.startCommand("/a.apk", 1, 1, "bad token; reboot"))
    }

    @Test fun selfTestMessagesArePlainThai() {
        val m = LiveSelfTest.failureMessage("built-in:connect")
        assertTrue("Wi‑Fi" in m && "Shizuku" !in m && "(รหัส: built-in:connect)" in m)
    }
}
