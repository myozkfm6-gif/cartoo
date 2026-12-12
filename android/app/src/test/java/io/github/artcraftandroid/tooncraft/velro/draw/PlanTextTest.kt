package io.github.artcraftandroid.tooncraft.velro.draw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** قراءة ردود النماذج كما تصل فعلاً: مع تفكير، علامات شيفرة، كلام، أرقام عربية، وردود مقطوعة. */
class PlanTextTest {
    @Test
    fun strokeLinesAreReadWithColourWeightAndPoints() {
        val p = PlanText.parse(
            """
            TITLE قطة
            PALETTE #F28B45 #1A1A1A white
            S #1A1A1A thick 100,200 150,180 200,200 250,260
            S #333 thin 300,300 310,320
            F #F28B45 180,220
            """.trimIndent(),
        )
        assertEquals("قطة", p.title)
        assertEquals(listOf(0xF28B45, 0x1A1A1A, 0xFFFFFF), p.palette)
        assertEquals(2, p.strokes.size)
        assertEquals(StrokeWeight.THICK, p.strokes[0].weight)
        assertEquals(0x333333, p.strokes[1].colour)
        assertEquals(4, p.strokes[0].points.size)
        assertEquals(PPoint(250f, 260f), p.strokes[0].points[3])
        assertEquals(listOf(PFill(0xF28B45, 180f, 220f)), p.fills)
    }

    @Test
    fun aReplyCutOffMidLineKeepsEverythingBeforeTheCut() {
        // the reply hit the token limit inside the third stroke's numbers
        val p = PlanText.parse("S #000000 normal 10,10 20,20 30,30\nS #000000 normal 40,40 50,50\nS #000000 normal 60,60 70,7")
        assertEquals(3, p.strokes.size)
        assertEquals(2, p.strokes[1].points.size)
        assertEquals(PPoint(70f, 7f), p.strokes[2].points.last()) // a cut number is read as far as it goes
        val q = PlanText.parse("S #000000 normal 10,10 20,20\nS #000000 normal 40,")
        assertEquals(1, q.strokes.size)
        assertTrue(q.problems.isNotEmpty())
    }

    @Test
    fun thinkingFencesProseAndBulletsAroundThePlanAreIgnored() {
        val reply = """
            <think>The user wants a car. Let me plan {strokes} carefully [0,1]...</think>
            Sure! Here is the drawing:
            ```text
            1. S #222222 thick 100,500 300,450 500,450
            - S #222222 normal 120,560 160,600
            ```
            Enjoy!
        """.trimIndent()
        val p = PlanText.parse(reply)
        assertEquals(2, p.strokes.size)
        assertEquals(PPoint(100f, 500f), p.strokes[0].points[0])
    }

    @Test
    fun arabicDigitsAndCommasAreRead() {
        val p = PlanText.parse("S #000000 normal ١٠٠،٢٠٠ ١٥٠،٢٥٠\nF #FF0000 ٣٠٠،٤٠٠")
        assertEquals(listOf(PPoint(100f, 200f), PPoint(150f, 250f)), p.strokes[0].points)
        assertEquals(PFill(0xFF0000, 300f, 400f), p.fills[0])
    }

    @Test
    fun unitCoordinatesAreScaledToTheGrid() {
        val p = PlanText.parse("S #000000 normal 0.1,0.2 0.5,0.5 0.9,0.2", gridHeight = 563f)
        assertEquals(PPoint(100f, 112.6f).x, p.strokes[0].points[0].x, 0.01f)
        assertEquals(112.6f, p.strokes[0].points[0].y, 0.01f)
    }

    @Test
    fun commaSeparatedPairsAreNotMistakenForPressure() {
        val p = PlanText.parse("S #000000 normal 120,300, 140,310, 160,330")
        assertEquals(3, p.strokes[0].points.size)
        val q = PlanText.parse("S #000000 normal 120,300,0.4 140,310,0.9")
        assertEquals(listOf(PPoint(120f, 300f, 0.4f), PPoint(140f, 310f, 0.9f)), q.strokes[0].points)
    }

    @Test
    fun theOldJsonPlanIsReadEvenWhenCutOff() {
        // the kind of reply behind "JSON مكسور": cut inside the strokes
        val reply = """{"title":"كلب","strokes":[{"color":"#3B2A1A","w":"thick","pts":[[0.3,0.4],[0.35,0.38],[0.4,0.37]]},{"color":"#3B2A1A","w":"thin","pts":[[0.5,0.5],[0.52,0.51],[0.55"""
        val p = PlanText.parse(reply)
        assertEquals("كلب", p.title)
        assertEquals(2, p.strokes.size)
        assertEquals(StrokeWeight.THICK, p.strokes[0].weight)
        assertEquals(0x3B2A1A, p.strokes[0].colour)
        assertEquals(300f, p.strokes[0].points[0].x, 0.01f)
        val full = PlanText.parse("""{"strokes":[{"color":"#000","pts":[[10,10],[20,20]]}],"fills":[{"color":"#FF0000","at":[15,30]}]}""")
        assertEquals(1, full.strokes.size)
        assertEquals(listOf(PFill(0xFF0000, 15f, 30f)), full.fills)
    }

    @Test
    fun partsAreReadWithTheirLayerAndNote() {
        val p = PlanText.parse("TITLE قلعة\nPART السماء | background | the sky, 0,0 1000,500\nPART القلعة | lines | stone castle 300,150 700,600\nPART النوافذ | details")
        assertEquals(3, p.parts.size)
        assertEquals(PartLayer.BACKGROUND, p.parts[0].layer)
        assertEquals("stone castle 300,150 700,600", p.parts[1].note)
        assertEquals(PartLayer.DETAILS, p.parts[2].layer)
    }

    @Test
    fun nothingUsableGivesEmptyPlanNotACrash() {
        for (reply in listOf("", "عذراً لا أستطيع الرسم", "{", "S", "S #000000", "F #000000")) {
            val p = PlanText.parse(reply)
            assertTrue(p.strokes.isEmpty() && p.fills.isEmpty())
        }
    }
}
