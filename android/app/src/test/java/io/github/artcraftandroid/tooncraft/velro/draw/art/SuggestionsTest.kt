package io.github.artcraftandroid.tooncraft.velro.draw.art

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * كل اقتراح في المحادثة يُفهم ويُرسم بلا مزود: لا كلمات مجهولة، لا مشهد فارغ، والخيارات (حركة، أسلوب)
 * تُفهم من الجملة نفسها. اقتراحات الحركة تُرسم إطاراتها كلها وتختلف بينها.
 */
class SuggestionsTest {
    private val out = File(System.getProperty("velro.art.out") ?: "build/art-previews/suggestions").apply { mkdirs() }

    @Test fun there_are_more_than_thirty_suggestions_and_no_duplicates() {
        assertTrue(Suggestions.all.size >= 30)
        assertEquals(Suggestions.all.size, Suggestions.all.toSet().size)
    }

    @Test fun every_suggestion_is_understood_and_drawn() {
        for ((i, text) in Suggestions.all.withIndex()) {
            val subject = text.removePrefix("ارسم ").trim()
            assertTrue("لم يُفهم: $text", Composer.understands(subject))
            assertTrue("كلمات مجهولة في «$text»: ${Composer.unknownWords(subject)}", Composer.unknownWords(subject).isEmpty())
            val opts = DrawOptions.fromText(subject)
            val spec = opts.apply(Composer.parse(subject))
            assertTrue("$text: لا شيء يُرسم", spec.study != null || spec.items.isNotEmpty() || spec.backdrop != Backdrop.MEADOW)
            val c = Composer.compose(spec)
            val strokes = c.groups.sumOf { it.strokes.size }
            assertTrue("$text: strokes $strokes", strokes > 4)
            AdomiRigTest.render(c, File(out, "s%02d.png".format(i)))
        }
    }

    @Test fun frame_by_frame_suggestions_animate_with_the_right_motion() {
        val expected = mapOf(
            "يرقص" to Motion.DANCE, "يمشي" to Motion.WALK, "يركض" to Motion.RUN, "يقفز" to Motion.JUMP, "يلوح" to Motion.WAVE,
            "يضحك" to Motion.LAUGH, "يغني" to Motion.SING, "نايم" to Motion.SLEEP, "يبكي" to Motion.CRY, "ياكل" to Motion.EAT, "قطة وكلب" to Motion.BOUNCE,
        )
        val group = Suggestions.groups.first { it.title.contains("فريم") }
        for ((i, text) in group.items.withIndex()) {
            val subject = text.removePrefix("ارسم ").trim()
            assertTrue(text, DrawOptions.wantsAnimation(subject))
            val opts = DrawOptions.fromText(subject)
            val want = expected.entries.first { subject.contains(it.key) }.value
            assertEquals(text, want, opts.motion)
            val spec = opts.apply(Composer.parse(subject))
            val n = opts.motion.frames
            val frames = (0 until n).map { k -> Composer.composeLayered(spec.copy(phase = k / n.toFloat(), animated = true)).actors }
            frames.forEach { assertTrue(text, it.groups.isNotEmpty()) }
            if (opts.motion.pose != null) {
                // إطاران متتاليان على الأقل مختلفان في خطوطهما (الحركة حقيقية لا إزاحة فقط)
                val pts = frames.map { f -> f.groups.flatMap { g -> g.strokes.flatMap { it.points } } }
                assertTrue(text, (1 until n).any { k -> pts[k] != pts[k - 1] })
            }
            AdomiRigTest.render(frames[0], File(out, "anim%02d_f0.png".format(i)))
            AdomiRigTest.render(frames[n / 2], File(out, "anim%02d_f%d.png".format(i, n / 2)))
        }
    }

    @Test fun options_come_from_the_sentence_without_a_card() {
        assertEquals(StyleMode.CARICATURE, DrawOptions.fromText("ادومي يضحك كاريكاتير").style)
        assertEquals(StyleMode.ANIME, DrawOptions.fromText("غابة كبيرة بأسلوب انمي").style)
        assertEquals(Motion.STILL, DrawOptions.fromText("ادومي ياكل").motion)
        assertNotEquals(CanvasSize.SQUARE, DrawOptions.fromText("مربع").size)
        assertEquals(CanvasSize.SQUARE, DrawOptions.fromText("قطة بلوحة مربعة").size)
        assertTrue(!DrawOptions.wantsCard("ارسم قطة"))
        assertTrue(DrawOptions.wantsCard("ارسم قطة واعطني خيارات"))
    }
}
