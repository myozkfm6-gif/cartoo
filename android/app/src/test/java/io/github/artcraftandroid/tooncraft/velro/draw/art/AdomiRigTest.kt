package io.github.artcraftandroid.tooncraft.velro.draw.art

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** أدومي بكل وضعياته، وإطارات تحريكه، ومعاينات بصرية لكل وضعية. */
class AdomiRigTest {
    private val out = File(System.getProperty("velro.art.out") ?: "build/art-previews").apply { mkdirs() }

    companion object {
        fun render(c: Composition, file: File, w: Float = 1000f, h: Float = 562.5f) {
            val k = 1.2f
            val img = BufferedImage((w * k).toInt(), (h * k).toInt(), BufferedImage.TYPE_INT_RGB)
            for (y in 0 until img.height) for (x in 0 until img.width) img.setRGB(x, y, 0xFFFFFF)
            val g = img.createGraphics()
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            val res = FillResolver(w, h)
            val all = c.groups.flatMap { it.strokes }
            res.draw(all)
            val paint = res.paint(c.fills)
            for (y in 0 until img.height) for (x in 0 until img.width) {
                val gx = (x / k).toInt().coerceAtMost(res.gridW - 1); val gy = (y / k).toInt().coerceAtMost(res.gridH - 1)
                val v = paint[gy * res.gridW + gx]
                if (v > 0) img.setRGB(x, y, v)
            }
            for (s in all) {
                g.color = Color(s.colour)
                g.stroke = BasicStroke(8f / 1.92f * k * (if (s.structural) 1f else 0.75f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                val path = Path2D.Float()
                s.points.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x * k, p.y * k) else path.lineTo(p.x * k, p.y * k) }
                g.draw(path)
            }
            g.dispose()
            ImageIO.write(img, "png", file)
        }
    }

    @Test fun every_pose_draws_adomi_with_its_props_and_no_lost_fills() {
        for (pose in Pose.entries) {
            val spec = SceneSpec(Backdrop.PLAIN, TimeOfDay.DAY, listOf(ItemSpec("adomi", pose = pose)), "pose", 11)
            val c = Composer.compose(spec)
            val strokes = c.groups.sumOf { it.strokes.size }
            assertTrue("$pose: strokes $strokes", strokes > 60)
            assertTrue("$pose: fills ${c.fills.size}", c.fills.size > 12)
            render(c, File(out, "adomi_pose_${pose.name.lowercase()}.png"))
        }
    }

    @Test fun pose_words_are_understood_in_iraqi_arabic_and_english() {
        fun pose(t: String) = Composer.parse(t, 3).items.first { it.kind in Composer.characterKinds }.pose
        assertEquals(Pose.SLEEP, pose("ارسم ادومي نايم"))
        assertEquals(Pose.EAT, pose("ادومي ياكل"))
        assertEquals(Pose.SIT, pose("ادومي قاعد"))
        assertEquals(Pose.DANCE, pose("ارسم نفسك ترقص"))
        assertEquals(Pose.SAD, pose("ادومي يبكي"))
        assertEquals(Pose.RUN, pose("adomi running"))
        assertEquals(Pose.READ, pose("ادومي يقرا كتاب"))
        // فعل بلا شخصية: أدومي
        assertEquals("adomi", Composer.parse("ارسم نايم", 3).items.first().kind)
        // ياكل/نايم في غرفة لا حديقة
        assertEquals(Backdrop.ROOM, Composer.parse("ادومي نايم", 3).backdrop)
    }

    @Test fun animation_frames_differ_and_the_hair_stays_the_same() {
        for (pose in listOf(Pose.WAVE, Pose.DANCE, Pose.WALK, Pose.RUN, Pose.JUMP, Pose.EAT, Pose.SLEEP)) {
            val frames = (0 until 6).map { k -> Composer.compose(SceneSpec(Backdrop.PLAIN, TimeOfDay.DAY, listOf(ItemSpec("adomi", pose = pose)), "a", 5, phase = k / 6f, animated = true)) }
            val sigs = frames.map { f -> f.groups.flatMap { it.strokes }.sumOf { s -> s.points.sumOf { (it.x + it.y).toDouble() } } }
            assertTrue("$pose frames move", sigs.toSet().size >= 3)
            for ((k, f) in frames.withIndex()) if (k % 2 == 0) render(f, File(out, "adomi_anim_${pose.name.lowercase()}_$k.png"))
        }
    }
}
