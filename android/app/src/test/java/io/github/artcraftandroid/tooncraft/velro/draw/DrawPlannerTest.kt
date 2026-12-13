package io.github.artcraftandroid.tooncraft.velro.draw

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** المخطط على خطوات مع نموذج وهمي يرد كما ترد النماذج الحقيقية أحياناً: كلام، ردود فارغة، أخطاء. */
class DrawPlannerTest {
    private class Scripted(vararg replies: String) : PlanModel {
        val queue = ArrayDeque(replies.toList())
        val asked = ArrayList<String>()
        override suspend fun complete(system: String, user: String, maxTokens: Int): String {
            asked.add(user)
            return queue.removeFirstOrNull() ?: ""
        }
    }

    @Test
    fun theDrawingIsPlannedPartByPartAndABadReplyIsAskedAgain() = runBlocking {
        val model = Scripted(
            "TITLE بيت\nPALETTE #C0392B #F5D33B\nPART الجدران | lines | 300,400 700,800\nPART السقف | lines | 250,200 750,420",
            "S #222222 thick 300,400 700,400 700,800 300,800 300,400",
            "عذراً، إليك الوصف بدلاً من ذلك.", // unusable: asked again
            "S #222222 thick 250,420 500,200 750,420 250,420",
            "F #C0392B 500,600\nF #F5D33B 500,350",
        )
        val p = DrawPlanner(model)
        val outline = p.outline("بيت صغير")
        assertEquals("بيت", outline.title)
        assertEquals(2, outline.parts.size)
        val walls = p.part(outline, outline.parts[0], emptyList())
        val roof = p.part(outline, outline.parts[1], listOf(walls))
        assertEquals(1, walls.strokes.size)
        assertEquals(2, roof.attempts)
        assertTrue("the second part is told what was drawn", model.asked[2].contains("الجدران"))
        assertTrue("the retry says why", model.asked[3].contains("no usable stroke lines"))
        val fills = p.fills(outline, listOf(walls, roof))
        assertEquals(2, fills.size)
    }

    @Test
    fun anUnreadableOutlineFallsBackToOnePartAndAPartThatNeverComesIsSkipped() = runBlocking {
        val model = Scripted("", "blah", "nope")
        val p = DrawPlanner(model, retries = 2)
        val outline = p.outline("قلعة فوق جبل")
        assertEquals(1, outline.parts.size)
        val part = p.part(outline, outline.parts[0], emptyList())
        assertTrue(part.strokes.isEmpty())
        assertEquals(3, part.attempts)
    }

    @Test
    fun theShaperDrawsASmoothTaperedStrokeInCanvasPixels() {
        val shaper = StrokeShaper(scale = 1.92f, spacing = 3f)
        val ink = shaper.shape(listOf(PPoint(100f, 100f), PPoint(200f, 150f), PPoint(300f, 100f)), StrokeWeight.NORMAL)
        assertTrue(ink.size > 50)
        assertEquals(192f, ink.first().x, 0.5f)
        assertEquals(576f, ink.last().x, 0.5f)
        // even spacing, no jumps
        for (i in 1 until ink.size) assertTrue(hypot(ink[i].x - ink[i - 1].x, ink[i].y - ink[i - 1].y) < 6f)
        // light at the ends, firm in the middle
        val mid = ink[ink.size / 2].pressure
        assertTrue(ink.first().pressure < mid && ink.last().pressure < mid)
        // a closed shape keeps an even pressure
        val ring = shaper.shape(listOf(PPoint(0f, 0f), PPoint(100f, 0f), PPoint(100f, 100f), PPoint(0f, 100f), PPoint(0f, 0f)), StrokeWeight.THICK)
        assertTrue(ring.all { it.pressure > 0.8f })
    }
}
