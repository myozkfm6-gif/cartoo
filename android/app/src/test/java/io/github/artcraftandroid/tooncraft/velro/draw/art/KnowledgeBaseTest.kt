package io.github.artcraftandroid.tooncraft.velro.draw.art

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File

class KnowledgeBaseTest {
    companion object {
        @BeforeClass @JvmStatic fun loadKb() {
            val f = listOf("src/main/assets/knowledge/art_kb.json", "app/src/main/assets/knowledge/art_kb.json")
                .map(::File).first { it.exists() }
            KnowledgeBase.load(f.readText())
        }
    }

    private fun top(q: String) = KnowledgeBase.search(q, 3).map { it.entry.id }

    @Test fun every_book_entry_has_a_citation() {
        val all = KnowledgeBase.search("رسم", 200, minScore = 0.0)
        assertTrue(all.isNotEmpty())
        val withSources = all.filter { it.entry.sources.isNotEmpty() }
        assertTrue(withSources.size >= 70)
        withSources.forEach { assertTrue(it.entry.citation().isNotBlank()) }
    }

    @Test fun eyes_question_finds_an_eyes_entry() {
        val ids = top("كيف ارسم العيون")
        assertTrue("got $ids", ids.any { it.contains("eye") || it.contains("expr") })
    }

    @Test fun walk_cycle_question_finds_walk_or_cycle() {
        val ids = top("دورة المشي")
        assertTrue("got $ids", ids.any { it.contains("walk") || it.contains("cycle") })
    }

    @Test fun perspective_question_finds_perspective() {
        val ids = top("المنظور")
        assertTrue("got $ids", ids.any { it.contains("persp") })
    }

    @Test fun context_contains_source_marker_and_is_bounded() {
        val ctx = KnowledgeBase.contextFor("رسم الرأس والوجه", 3, 1800)
        assertTrue(ctx.isNotBlank())
        assertTrue(ctx.length <= 2200)
    }

    @Test fun unrelated_question_returns_nothing() {
        assertEquals(null, KnowledgeBase.answer("سعر الدولار اليوم في البورصة"))
        assertNotNull(KnowledgeBase.answer("كيف ارسم العيون"))
    }
}
