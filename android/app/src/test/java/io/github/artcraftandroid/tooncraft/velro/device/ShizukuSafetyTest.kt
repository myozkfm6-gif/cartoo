package io.github.artcraftandroid.tooncraft.velro.device

import io.github.artcraftandroid.tooncraft.velro.tools.ToolCommands
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** أوامر Shizuku: المسموح فقط يمر، والخطير يُرفض قبل أن يصل إلى الجهاز. */
class ShizukuSafetyTest {
    @Test
    fun only_listed_commands_pass() {
        assertNull(ShizukuBridge.check("svc wifi enable"))
        assertNull(ShizukuBridge.check("am force-stop com.example.app"))
        assertNull(ShizukuBridge.check("input tap 100 200"))
        assertNotNull(ShizukuBridge.check("rm -rf /sdcard"))
        assertNotNull(ShizukuBridge.check("svc wifi enable; rm -rf /"))
        assertNotNull(ShizukuBridge.check("pm uninstall com.example"))
        assertNotNull(ShizukuBridge.check("reboot"))
        assertNotNull(ShizukuBridge.check("input text \$(cat /data)"))
    }

    @Test
    fun shizuku_commands_are_sensitive_device_commands() {
        val p = ToolCommands.parse("أطفي الواي فاي\nCMD shizuku.wifi off")
        assertEquals(1, p.calls.size)
        assertTrue(ToolCommands.isDevice("shizuku.wifi"))
        assertTrue(ToolCommands.spec("shizuku.wifi")!!.sensitive)
        assertNull(ToolCommands.validate(p.calls[0]))
        assertNotNull(ToolCommands.validate(ToolCommands.parse("CMD shizuku.forcestop ;rm").calls[0]))
    }
}
