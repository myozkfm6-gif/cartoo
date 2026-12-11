package io.github.artcraftandroid.tooncraft.velro.ai

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapabilitiesTest {
    @Test fun a_good_model_passes_every_check() = runBlocking {
        val checks = Capabilities.run(true) { sys, user, img ->
            when {
                img != null -> "Red"
                sys.startsWith("Reply ONLY") -> "S #000000 thick " + (0..16).joinToString(" ") { i -> val a = i * Math.PI / 8; "${(500 + 200 * Math.cos(a)).toInt()},${(500 + 200 * Math.sin(a)).toInt()}" }
                user.contains("أحمر") -> "حاضر\nCMD tool brush\nCMD colour #FF0000"
                else -> "ready"
            }
        }
        assertEquals(4, checks.size)
        assertTrue(checks.joinToString { it.name + it.note }, checks.all { it.ok })
    }

    @Test fun a_chatty_model_fails_the_plan_check_without_crashing() = runBlocking {
        val checks = Capabilities.run(false) { _, _, _ -> "Sure! Here is a lovely circle for you." }
        assertTrue(checks.first { it.name == "المحادثة" }.ok)
        assertFalse(checks.first { it.name == "خطة الرسم" }.ok)
        assertFalse(checks.first { it.name == "أوامر الاستوديو" }.ok)
    }

    @Test fun a_network_error_is_reported_per_check() = runBlocking {
        val checks = Capabilities.run(false) { _, _, _ -> throw IllegalStateException("انقطع") }
        assertTrue(checks.filter { it.name != "الرؤية" }.all { !it.ok && it.note == "انقطع" })
    }
}
