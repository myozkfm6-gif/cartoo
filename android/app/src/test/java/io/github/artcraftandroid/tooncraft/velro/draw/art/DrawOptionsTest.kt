package io.github.artcraftandroid.tooncraft.velro.draw.art

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** خيارات بطاقة الرسم، والفصل بين الشخصيات والخلفية للتحريك إطاراً بإطار. */
class DrawOptionsTest {
    private val out = File(System.getProperty("velro.art.out") ?: "build/art-previews").apply { mkdirs() }

    /** طبقات فوق بعض كما في المحرك: كل طبقة تلوينها محسوب على خطوطها، والطبقة العليا مزاحة [dy]. */
    private fun render(layers: List<Pair<Composition, Float>>, name: String, w: Float = 1000f, h: Float = 562.5f) {
        val k = 1.2f
        val img = BufferedImage((w * k).toInt(), (h * k).toInt(), BufferedImage.TYPE_INT_RGB)
        for (y in 0 until img.height) for (x in 0 until img.width) img.setRGB(x, y, 0xFFFFFF)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        for ((c, dy) in layers) {
            val res = FillResolver(w, h)
            val all = c.groups.flatMap { it.strokes }
            res.draw(all)
            val paint = res.paint(c.fills)
            for (y in 0 until img.height) for (x in 0 until img.width) {
                val gx = (x / k).toInt().coerceAtMost(res.gridW - 1); val gy = ((y / k) - dy).toInt()
                if (gy !in 0 until res.gridH) continue
                val v = paint[gy * res.gridW + gx]
                if (v > 0) img.setRGB(x, y, v)
            }
            for (s in all) {
                g.color = Color(s.colour)
                g.stroke = BasicStroke(8f / 1.92f * k * (if (s.structural) 1f else 0.75f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                val path = Path2D.Float()
                s.points.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x * k, (p.y + dy) * k) else path.lineTo(p.x * k, (p.y + dy) * k) }
                g.draw(path)
            }
        }
        g.dispose()
        ImageIO.write(img, "png", File(out, "$name.png"))
    }

    @Test fun options_change_the_scene_and_auto_keeps_what_was_understood() {
        val spec = Composer.parse("قطة في حديقة", 7)
        assertEquals(spec, DrawOptions().apply(spec).copy(dropDecor = false))
        val o = DrawOptions(character = "dog", backdrop = Backdrop.SNOW, time = TimeOfDay.NIGHT, mood = Mood.SAD, facing = Facing.LEFT)
        val s = o.apply(spec)
        assertEquals("dog", s.items.first { it.kind in Composer.characterKinds }.kind)
        assertEquals(Backdrop.SNOW, s.backdrop)
        assertEquals(TimeOfDay.NIGHT, s.time)
        assertTrue(s.items.filter { it.kind in Composer.characterKinds }.all { it.mood == Mood.SAD && it.mirror == true })
        assertTrue(o.summary().contains("كلب"))
    }

    @Test fun a_plain_colour_makes_a_plain_backdrop_of_that_colour() {
        val s = DrawOptions(paper = 0xDCEBF7).apply(Composer.parse("ولد", 3))
        assertEquals(Backdrop.PLAIN, s.backdrop)
        val c = Composer.compose(s)
        assertTrue(c.fills.any { it.colour == 0xDCEBF7 })
    }

    @Test fun styles_really_change_the_drawing() {
        val spec = Composer.parse("بنت وقطة في حديقة فيها شجرة", 11)
        val plain = Composer.compose(spec)
        val simple = Composer.compose(DrawOptions(style = StyleMode.SIMPLE).apply(spec))
        assertTrue("simple has no decoration lines", simple.groups.flatMap { it.strokes }.none { !it.structural })
        assertTrue(plain.groups.flatMap { it.strokes }.any { !it.structural })
        val bg = DrawOptions(style = StyleMode.CINEMATIC_BG).apply(spec)
        assertTrue(bg.items.none { it.kind in Composer.characterKinds })
        val car = DrawOptions(style = StyleMode.CARICATURE).apply(spec)
        assertTrue(car.items.filter { it.kind in Composer.characterKinds }.all { it.big })
        render(listOf(simple to 0f), "style_simple")
        render(listOf(Composer.compose(bg) to 0f), "style_cinematic_bg")
        render(listOf(Composer.compose(car) to 0f), "style_caricature")
        render(listOf(Composer.compose(DrawOptions(facing = Facing.LEFT).apply(spec)) to 0f), "facing_left")
    }

    @Test fun layered_scene_puts_characters_alone_over_a_complete_background() {
        for ((name, text) in listOf("anim_meadow" to "بنت وكلب في حديقة وقت الغروب", "anim_adomi" to "أدومي", "anim_rain" to "ولد بالمطر مع مظلة")) {
            val spec = Composer.parse(text, 5)
            val l = Composer.composeLayered(spec)
            val fg = l.actors.groups.flatMap { it.strokes }
            assertTrue("$name: characters drawn", fg.isNotEmpty())
            assertTrue("$name: characters coloured", l.actors.fills.size >= 3)
            // الخلفية بلا شخصيات، وتلوينها كامل كما لو لم تكن هناك شخصية
            assertTrue("$name: background coloured", l.background.fills.isNotEmpty())
            assertFalse(l.background.spec.items.any { it.kind in Composer.characterKinds })
            render(listOf(l.background to 0f, l.actors to 0f), "${name}_f1")
            render(listOf(l.background to 0f, l.actors to -30f), "${name}_f4")
        }
    }

    @Test fun bones_motion_is_not_offered_as_working() {
        assertFalse(Motion.BONES.available)
        assertTrue(Motion.entries.filter { it.available }.containsAll(listOf(Motion.STILL, Motion.BOUNCE, Motion.BREATH)))
    }
}
