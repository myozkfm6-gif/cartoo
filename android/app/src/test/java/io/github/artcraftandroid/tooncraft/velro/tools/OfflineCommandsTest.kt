package io.github.artcraftandroid.tooncraft.velro.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineCommandsTest {
    private fun names(t: String) = OfflineCommands.parse(t).map { it.name + (if (it.args.isEmpty()) "" else " " + it.args.joinToString(" ")) }

    @Test fun common_studio_requests_become_commands_without_a_provider() {
        assertEquals(listOf("undo"), names("تراجع"))
        assertEquals(listOf("undo 3"), names("تراجع ٣ خطوات"))
        assertEquals(listOf("colour #E0453A"), names("غير اللون للأحمر"))
        assertEquals(listOf("colour #1E1E24"), names("خلي اللون اسود"))
        assertEquals(listOf("size 12"), names("حجم الفرشاة 12"))
        assertEquals(listOf("size 24"), names("كبر الفرشاة"))
        assertEquals(listOf("tool eraser"), names("الممحاة"))
        assertEquals(listOf("tool fill"), names("اختار الدلو"))
        assertEquals(listOf("layer.add طبقة أدومي"), names("اضف طبقة"))
        assertEquals(listOf("layer.delete 2"), names("احذف الطبقة 2"))
        assertEquals(listOf("layer.hide 1"), names("اخفي الطبقة الأولى"))
        assertEquals(listOf("play"), names("شغل الحركة"))
        assertEquals(listOf("fps 12"), names("السرعة 12"))
        assertEquals(listOf("save"), names("احفظ"))
        assertEquals(listOf("undo"), names("undo"))
    }

    @Test fun ordinary_chat_is_not_a_command() {
        assertTrue(names("شلونك اليوم").isEmpty())
        assertTrue(names("احكيلي قصة عن قطة").isEmpty())
        assertTrue(names("هلا").isEmpty())
    }

    @Test fun deleting_a_layer_still_asks_for_confirmation() {
        val calls = OfflineCommands.parse("احذف الطبقة 2")
        assertTrue(ToolCommands.spec(calls.single().name)!!.sensitive)
    }
}
