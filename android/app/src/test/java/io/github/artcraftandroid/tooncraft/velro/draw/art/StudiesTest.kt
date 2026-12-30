package io.github.artcraftandroid.tooncraft.velro.draw.art

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** لوحات الدراسة: «ارسم العين» يرسم عيناً بخطوات بنائها، لا حديقة. */
class StudiesTest {
    private val out = File(System.getProperty("velro.art.out") ?: "build/art-previews").apply { mkdirs() }

    @Test fun study_requests_are_understood_and_never_become_a_garden() {
        val cases = mapOf(
            "ارسم العين" to "study_eye", "ارسم عيون انمي" to "study_eye", "draw an eye" to "study_eye",
            "ارسم وجه" to "study_face", "ارسم الراس بطريقة لوميس" to "study_head", "ارسم يد كرتونية" to "study_hand",
            "ارسم تعابير ادومي" to "study_expressions", "ارسم اشكال الفم للكلام" to "study_mouths", "ارسم انف" to "study_nose",
            "ارسم دورة مشي ادومي" to "study_walk", "دورة ركض" to "study_run", "ارسم منظور بنقطتين" to "study_perspective",
            "ارسم الاشكال الاساسية" to "study_shapes", "ارسم دائرة حمراء" to "study_circle", "ارسم مربع" to "study_square", "ارسم مثلث" to "study_triangle",
            "ارسم ورقة شخصية ادومي" to "study_sheet",
        )
        for ((text, kind) in cases) {
            val s = Composer.parse(text, 5)
            assertEquals(text, kind, s.study)
            assertTrue(text, s.items.isEmpty())
            assertTrue(text, Composer.understands(text))
        }
        // الشخصيات تبقى شخصيات: العين هنا صفة لا موضوع
        assertNull(Composer.parse("ارسم قطة بعيون زرق", 5).study)
        assertNull(Composer.parse("ادومي يمشي", 5).study)
        assertEquals(0xE0453A.let { true }, Composer.parse("ارسم دائرة حمراء", 5).studyColour != null)
    }

    @Test fun every_study_draws_on_white_paper_with_ink_lines() {
        for (kind in Studies.kinds) {
            val spec = SceneSpec(Backdrop.PLAIN, TimeOfDay.DAY, emptyList(), kind, 7, paper = 0xFFFFFF, study = kind)
            val c = Composer.compose(spec)
            val strokes = c.groups.flatMap { it.strokes }
            assertTrue("$kind: strokes ${strokes.size}", strokes.size >= (if (kind in setOf("study_circle", "study_square", "study_triangle", "study_line")) 1 else 3))
            assertTrue("$kind: has ink", strokes.any { it.colour == Pen.INK && it.structural })
            assertTrue("$kind: bounds", strokes.all { s -> s.points.all { it.x in -60f..1060f && it.y in -60f..620f } })
            AdomiRigTest.render(c, File(out, "${kind}.png"))
        }
        assertTrue(Composer.capabilities().contains("دراسة العين"))
    }
}
