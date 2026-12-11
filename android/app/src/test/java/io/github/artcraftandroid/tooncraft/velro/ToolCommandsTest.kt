package io.github.artcraftandroid.tooncraft.velro

import io.github.artcraftandroid.tooncraft.velro.tools.ToolCommands
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolCommandsTest {
    @Test fun commands_are_taken_out_of_the_reply() {
        val reply = """<think>user wants red circle</think>
حاضر، أرسم دائرة حمراء.
```
CMD colour #E53935
CMD size 6
- CMD circle 500,500 200 thick
CMD fly away
```"""
        val p = ToolCommands.parse(reply)
        assertEquals("حاضر، أرسم دائرة حمراء.", p.text)
        assertEquals(listOf("colour", "size", "circle"), p.calls.map { it.name })
        assertEquals(1, p.rejected.size)
        p.calls.forEach { assertNull(it.raw, ToolCommands.validate(it)) }
    }

    @Test fun arguments_are_checked() {
        fun bad(line: String) = ToolCommands.validate(ToolCommands.parse(line).calls.single())
        assertNotNull(bad("CMD colour blurple"))
        assertNotNull(bad("CMD size 9000"))
        assertNotNull(bad("CMD layer.select 0"))
        assertNotNull(bad("CMD circle 500,500"))
        assertNotNull(bad("CMD fps 200"))
        assertNotNull(bad("CMD tool hammer"))
        assertNull(bad("CMD tool ممحاة"))
        assertNull(bad("CMD colour احمر"))
        assertNull(bad("CMD line 100,100 900,900 thin"))
        assertNull(bad("CMD stroke thin 10,10 50,60 90,10"))
    }

    @Test fun destructive_commands_are_marked_sensitive() {
        val sens = ToolCommands.tools.filter { it.sensitive }.map { it.name }.toSet()
        assertEquals(setOf("layer.clear", "layer.delete", "drawing.delete"), sens)
        assertTrue(ToolCommands.prompt().contains("CMD layer.delete"))
    }
}
