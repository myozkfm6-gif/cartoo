package io.github.artcraftandroid.tooncraft.velro.draw.art

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * أشياء المشهد. كل دالة ترسم بإحداثيات محلية أصلها منتصف القاعدة (حيث يلمس الشيء الأرض)، وارتفاع
 * الشيء نحو 100–200 وحدة عند المقياس 1. الأجزاء تُرسم من الخلف للأمام وكل جزء مغلق يحجب ما خلفه.
 */
object Props {
    private const val INK = Pen.INK
    private fun rect(x0: Float, y0: Float, x1: Float, y1: Float) = listOf(Pt(x0, y0), Pt(x1, y0), Pt(x1, y1), Pt(x0, y1))

    fun house(p: Pen, x: Float, y: Float, s: Float, pal: Palette, wall: Int = pal.wall, roof: Int = pal.roof) = p.at(x, y, s) {
        named("بيت") {
            shape(rect(28f, -132f, 46f, -88f), fill = 0xB5654A, smooth = false)                        // مدخنة
            shape(rect(-58f, 0f, 58f, -84f), fill = wall, smooth = false, wobble = 0.4f)                // الجدار
            shape(listOf(Pt(-72f, -78f), Pt(0f, -140f), Pt(72f, -78f)), fill = roof, smooth = false)    // السقف
            line(listOf(Pt(-40f, -94f), Pt(40f, -94f)), colour = Palettes.shade(roof, 0.75f), wobble = 0.3f, structural = false)
            shape(rect(-15f, 0f, 15f, -46f), fill = pal.wood, smooth = false)                          // الباب
            ellipse(8f, -23f, 2.6f, 2.6f, fill = 0xE8C35A, wobble = 0f, n = 10)
            for (wx in listOf(-38f, 38f)) window(this, wx, -50f, 13f, pal.window)
        }
    }

    /** نافذة مربعة بإطار صليبي: أربعة ألواح يلوَّن كل منها. */
    fun window(p: Pen, cx: Float, cy: Float, r: Float, glass: Int) {
        p.shape(rect(cx - r, cy - r, cx + r, cy + r), smooth = false, wobble = 0.2f)
        p.line(listOf(Pt(cx, cy - r), Pt(cx, cy + r)), wobble = 0f, smooth = false)
        p.line(listOf(Pt(cx - r, cy), Pt(cx + r, cy)), wobble = 0f, smooth = false)
        for (dx in listOf(-0.5f, 0.5f)) for (dy in listOf(-0.5f, 0.5f)) p.seed(glass, r * r * 1.6f, Pt(cx + dx * r, cy + dy * r))
    }

    fun tree(p: Pen, x: Float, y: Float, s: Float, pal: Palette, leaf: Int = pal.leaf) = p.at(x, y, s) {
        named("شجرة") {
            shape(listOf(Pt(-12f, 0f), Pt(-8f, -40f), Pt(-9f, -100f), Pt(9f, -100f), Pt(8f, -40f), Pt(12f, 0f)), fill = pal.trunk, colour = Palettes.shade(pal.trunk, 0.6f))
            Backgrounds.cloud(this, 0f, -108f, 120f, 88f, leaf, Palettes.shade(leaf, 0.75f))
            if (rnd.nextFloat() < 0.4f) for (k in 0..2) ellipse(-30f + k * 28f + rnd.nextFloat() * 8f, -118f + rnd.nextFloat() * 18f, 5f, 5f, fill = 0xE0453A, colour = 0x9E2A22, wobble = 0f, n = 10)
        }
    }

    fun pine(p: Pen, x: Float, y: Float, s: Float, pal: Palette, snow: Boolean = false) = p.at(x, y, s) {
        named("شجرة صنوبر") {
            shape(rect(-7f, 0f, 7f, -26f), fill = pal.trunk, colour = Palettes.shade(pal.trunk, 0.6f), smooth = false)
            val green = if (snow) Palettes.mix(pal.leafShade, 0x2E5A4A, 0.4f) else pal.leafShade
            for ((i, t) in listOf(Triple(-24f, 46f, 54f), Triple(-58f, 38f, 46f), Triple(-88f, 28f, 40f)).withIndex()) {
                val (by, hw, th) = t
                val pts = ArrayList<Pt>()
                pts.add(Pt(0f, by - th))
                for (k in 0..6) { val xx = hw - 2f * hw * k / 6f; pts.add(Pt(xx, by + (if (k % 2 == 0) 0f else 7f))) }
                shape(pts, fill = green, colour = Palettes.shade(green, 0.7f), smooth = false, wobble = 0.3f)
                if (snow) shape(listOf(Pt(0f, by - th), Pt(hw * 0.45f, by - th * 0.55f), Pt(hw * 0.15f, by - th * 0.48f), Pt(-hw * 0.15f, by - th * 0.56f), Pt(-hw * 0.45f, by - th * 0.5f)), fill = 0xF4F8FC, colour = 0xB8C6DA, smooth = false, wobble = 0.2f)
            }
        }
    }

    fun flower(p: Pen, x: Float, y: Float, size: Float, colour: Int, small: Boolean = false) = p.at(x, y, 1f) {
        named("زهرة") {
            if (!small) line(listOf(Pt(0f, 0f), Pt(size * 0.4f, -size * 2f), Pt(0f, -size * 3.8f)), colour = 0x4E8C3A, structural = false, wobble = 0f)
            val cy = if (small) -size else -size * 4f
            val petals = List(40) { i -> val a = 2f * PI.toFloat() * i / 40; val r = size * (0.72f + 0.28f * cos(5f * a)); Pt(r * cos(a), cy + r * sin(a)) }
            shape(petals, fill = colour, colour = Palettes.shade(colour, 0.7f), wobble = 0f, smooth = false)
            ellipse(0f, cy, size * 0.3f, size * 0.3f, fill = 0xF5C33B, colour = 0xC0902A, wobble = 0f, n = 10)
        }
    }

    fun bush(p: Pen, x: Float, y: Float, s: Float, pal: Palette) = p.at(x, y, s) {
        named("شجيرة") { Backgrounds.cloud(this, 0f, -26f, 90f, 52f, pal.leaf, Palettes.shade(pal.leaf, 0.75f)) }
    }

    fun rock(p: Pen, x: Float, y: Float, s: Float) = p.at(x, y, s) {
        named("صخرة") {
            shape(listOf(Pt(-38f, 0f), Pt(-34f, -22f), Pt(-14f, -38f), Pt(12f, -34f), Pt(34f, -18f), Pt(40f, 0f)), fill = 0xA4A6B0, colour = 0x5E606C)
            line(listOf(Pt(-10f, -30f), Pt(-2f, -16f), Pt(10f, -12f)), colour = 0x6E707C, structural = false, wobble = 0.2f)
        }
    }

    fun car(p: Pen, x: Float, y: Float, s: Float, colour: Int, flip: Boolean = false) = p.at(x, y, s, flip) {
        named("سيارة") {
            shape(listOf(Pt(-34f, -46f), Pt(-22f, -72f), Pt(26f, -72f), Pt(40f, -46f)), fill = Palettes.shade(colour, 0.9f), smooth = false)
            shape(listOf(Pt(-80f, -14f), Pt(-82f, -36f), Pt(-62f, -48f), Pt(64f, -48f), Pt(84f, -34f), Pt(82f, -14f)), fill = colour)
            shape(listOf(Pt(-27f, -50f), Pt(-18f, -67f), Pt(0f, -67f), Pt(0f, -50f)), fill = 0xBFE3F5, smooth = false, wobble = 0.2f)
            shape(listOf(Pt(6f, -50f), Pt(6f, -67f), Pt(23f, -67f), Pt(33f, -50f)), fill = 0xBFE3F5, smooth = false, wobble = 0.2f)
            ellipse(74f, -32f, 6f, 5f, fill = 0xFFE9A0, wobble = 0f, n = 12)
            line(listOf(Pt(0f, -46f), Pt(0f, -18f)), colour = Palettes.shade(colour, 0.6f), wobble = 0f, structural = false)
            for (wx in listOf(-48f, 50f)) {
                ellipse(wx, -14f, 17f, 17f, fill = 0x3A3A44, wobble = 0.2f)
                ellipse(wx, -14f, 7f, 7f, fill = 0xC8CCD6, wobble = 0f, n = 14)
            }
        }
    }

    fun castle(p: Pen, x: Float, y: Float, s: Float, pal: Palette) = p.at(x, y, s) {
        named("قلعة") {
            val stone = Palettes.mix(0xC9C2D6, pal.wall, 0.3f)
            val dark = Palettes.shade(stone, 0.85f)
            // البرجان الخلفيان والجدار
            for (tx in listOf(-70f, 70f)) {
                shape(rect(tx - 22f, 0f, tx + 22f, -150f), fill = dark, smooth = false)
                shape(listOf(Pt(tx - 28f, -146f), Pt(tx, -205f), Pt(tx + 28f, -146f)), fill = pal.roof, smooth = false)
                line(listOf(Pt(tx, -205f), Pt(tx, -228f)), wobble = 0f, smooth = false)
                shape(listOf(Pt(tx, -228f), Pt(tx + 20f, -222f), Pt(tx, -215f)), fill = 0xF28B45, smooth = false, wobble = 0f)
                shape(listOf(Pt(tx - 5f, -95f), Pt(tx - 5f, -112f), Pt(tx, -118f), Pt(tx + 5f, -112f), Pt(tx + 5f, -95f)), fill = pal.window, smooth = false, wobble = 0f)
            }
            val wall = ArrayList<Pt>()
            wall.add(Pt(-52f, 0f)); wall.add(Pt(-52f, -96f))
            var cx = -52f
            var up = true
            while (cx < 52f) { val nx = (cx + 13f).coerceAtMost(52f); if (up) { wall.add(Pt(cx, -108f)); wall.add(Pt(nx, -108f)) } else { wall.add(Pt(cx, -96f)); wall.add(Pt(nx, -96f)) }; up = !up; cx = nx }
            wall.add(Pt(52f, -96f)); wall.add(Pt(52f, 0f))
            shape(wall, fill = stone, smooth = false, wobble = 0.2f)
            // البوابة المقوسة
            val gate = listOf(Pt(-20f, 0f), Pt(-20f, -40f)) + Pen.quad(Pt(-20f, -40f), Pt(0f, -72f), Pt(20f, -40f), 10).drop(1) + listOf(Pt(20f, 0f))
            shape(gate, fill = pal.wood, smooth = false, wobble = 0.2f)
            line(listOf(Pt(0f, -57f), Pt(0f, 0f)), wobble = 0f, smooth = false)
            seed(Palettes.shade(pal.wood, 0.85f), 1200f, Pt(-9f, -20f)); seed(pal.wood, 1200f, Pt(9f, -20f))
            for (wx in listOf(-32f, 32f)) shape(listOf(Pt(wx - 5f, -62f), Pt(wx - 5f, -78f), Pt(wx, -84f), Pt(wx + 5f, -78f), Pt(wx + 5f, -62f)), fill = pal.window, smooth = false, wobble = 0f)
            // البرج الأوسط الأمامي
            shape(rect(-16f, -96f, 16f, -180f), fill = stone, smooth = false)
            shape(listOf(Pt(-22f, -176f), Pt(0f, -238f), Pt(22f, -176f)), fill = pal.roof, smooth = false)
            shape(listOf(Pt(-5f, -132f), Pt(-5f, -150f), Pt(0f, -156f), Pt(5f, -150f), Pt(5f, -132f)), fill = pal.window, smooth = false, wobble = 0f)
        }
    }

    fun boat(p: Pen, x: Float, y: Float, s: Float, colour: Int) = p.at(x, y, s) {
        named("قارب") {
            shape(listOf(Pt(6f, -32f), Pt(6f, -150f), Pt(70f, -40f)), fill = 0xFAF6EC, smooth = false)
            shape(listOf(Pt(-2f, -40f), Pt(-2f, -128f), Pt(-52f, -44f)), fill = 0xF2E6C8, smooth = false)
            line(listOf(Pt(2f, -24f), Pt(2f, -160f)), wobble = 0f, smooth = false)
            shape(listOf(Pt(-80f, -32f), Pt(84f, -32f), Pt(58f, 0f), Pt(-58f, 0f)), fill = colour, smooth = false)
            line(listOf(Pt(-74f, -22f), Pt(78f, -22f)), colour = Palettes.shade(colour, 0.6f), wobble = 0.2f)
            seed(0xFAF6EC, 6000f, Pt(0f, -27f))
        }
    }

    fun balloon(p: Pen, x: Float, y: Float, s: Float, colour: Int) = p.at(x, y, s) {
        named("منطاد") {
            shape(rect(-14f, 0f, 14f, -20f), fill = 0xA8703F, smooth = false)
            line(listOf(Pt(-12f, -20f), Pt(-34f, -70f)), wobble = 0f, smooth = false, structural = false)
            line(listOf(Pt(12f, -20f), Pt(34f, -70f)), wobble = 0f, smooth = false, structural = false)
            val env = List(48) { i -> val a = 2f * PI.toFloat() * i / 48; val r = 1f + 0.18f * sin(a); Pt(58f * cos(a) * (if (sin(a) > 0f) 1f - 0.45f * sin(a) else 1f), -128f + 64f * r * sin(a)) }
            shape(env, fill = null, smooth = false)
            // شرائط ملونة
            line(Pen.quad(Pt(0f, -190f), Pt(-40f, -128f), Pt(-8f, -66f), 14), wobble = 0f, smooth = false)
            line(Pen.quad(Pt(0f, -190f), Pt(40f, -128f), Pt(8f, -66f), 14), wobble = 0f, smooth = false)
            seed(colour, 20000f, Pt(-40f, -130f)); seed(0xFAF6EC, 20000f, Pt(0f, -130f)); seed(colour, 20000f, Pt(40f, -130f))
        }
    }

    fun heart(p: Pen, x: Float, y: Float, s: Float, colour: Int = 0xE84D6B) = p.at(x, y, s) {
        named("قلب") {
            val pts = List(48) { i -> val t = 2f * PI.toFloat() * i / 48; val sx = 16f * sin(t).let { it * it * it }; val sy = 13f * cos(t) - 5f * cos(2 * t) - 2f * cos(3 * t) - cos(4 * t); Pt(sx * 3f, -sy * 3f - 50f) }
            shape(pts, fill = colour, smooth = false)
            ellipse(-20f, -70f, 7f, 4f, fill = 0xFFFFFF, colour = 0xFFFFFF, rot = -0.6f, wobble = 0f, n = 10)
        }
    }

    fun apple(p: Pen, x: Float, y: Float, s: Float, colour: Int = 0xE0453A) = p.at(x, y, s) {
        named("تفاحة") {
            val pts = List(40) { i -> val a = 2f * PI.toFloat() * i / 40; val dent = 1f - 0.14f * (cos(a + PI.toFloat() / 2f).let { if (it > 0f) it * it * it * it else 0f }); Pt(34f * cos(a) * dent, -34f + 32f * sin(a) * dent) }
            shape(pts, fill = colour, smooth = false)
            line(listOf(Pt(0f, -64f), Pt(3f, -80f)), wobble = 0f)
            shape(listOf(Pt(4f, -74f), Pt(20f, -84f), Pt(28f, -76f), Pt(14f, -70f)), fill = 0x5FAE4A)
            ellipse(-14f, -46f, 6f, 9f, fill = 0xFFFFFF, colour = 0xFFFFFF, rot = 0.4f, wobble = 0f, n = 10)
        }
    }

    fun fence(p: Pen, x: Float, y: Float, s: Float, posts: Int = 5) = p.at(x, y, s) {
        named("سياج") {
            val wood = 0xD9B07A
            val gap = 34f
            val x0 = -gap * (posts - 1) / 2f
            for (i in 0 until posts) {
                val px = x0 + i * gap
                shape(listOf(Pt(px - 8f, 0f), Pt(px - 8f, -54f), Pt(px, -62f), Pt(px + 8f, -54f), Pt(px + 8f, 0f)), fill = wood, smooth = false, wobble = 0.2f)
                if (i < posts - 1) for (ry in listOf(-40f, -18f)) {
                    shape(rect(px + 6f, ry - 5f, px + gap - 6f, ry + 5f), fill = Palettes.shade(wood, 0.9f), smooth = false, wobble = 0f, occlude = true)
                }
            }
        }
    }

    fun rainbow(p: Pen, cx: Float, base: Float, r: Float) {
        p.named("قوس قزح") {
            val cols = listOf(0xE85C5C, 0xF29A4A, 0xF5D33B, 0x6CC46A, 0x4FA3D9, 0x8E6BC6)
            val band = r * 0.06f
            val outer = r; val inner = r - band * cols.size
            fun arc(rr: Float) = List(41) { i -> val a = PI.toFloat() * i / 40; Pt(cx - rr * cos(a), base - rr * sin(a)) }
            val annulus = listOf(Pt(cx - outer, base + 200f)) + arc(outer) + listOf(Pt(cx + outer, base + 200f), Pt(cx + inner, base + 200f)) + arc(inner).reversed() + listOf(Pt(cx - inner, base + 200f))
            p.occludeBy(Pen.resample(annulus, true, 4f))
            p.line(listOf(Pt(cx - outer, base + 200f)) + arc(outer) + listOf(Pt(cx + outer, base + 200f)), colour = cols[0], wobble = 0f, smooth = false)
            for (k in 1..cols.size) p.line(listOf(Pt(cx - (outer - band * k), base + 200f)) + arc(outer - band * k) + listOf(Pt(cx + (outer - band * k), base + 200f)), colour = Palettes.shade(cols[k - 1], 0.95f), wobble = 0f, smooth = false)
            for ((k, c) in cols.withIndex()) {
                val rr = outer - band * (k + 0.5f)
                p.fills.add(FillSeed(c, listOf(Pt(cx, base - rr), Pt(cx - rr * 0.7f, base - rr * 0.71f), Pt(cx + rr * 0.7f, base - rr * 0.71f)), Float.MAX_VALUE, p.group, spread = true))
            }
        }
    }

    fun pyramid(p: Pen, x: Float, y: Float, s: Float, pal: Palette) = p.at(x, y, s) {
        named("هرم") {
            shape(listOf(Pt(-90f, 0f), Pt(0f, -90f), Pt(90f, 0f)), fill = pal.sand, colour = pal.sandShade, smooth = false)
            line(listOf(Pt(0f, -90f), Pt(22f, 0f)), colour = pal.sandShade, wobble = 0f, smooth = false)
            seed(pal.sandShade, 6000f, Pt(50f, -12f))
        }
    }

    fun cactus(p: Pen, x: Float, y: Float, s: Float) = p.at(x, y, s) {
        named("صبار") {
            val g = 0x5E9E4A
            shape(listOf(Pt(-36f, -58f), Pt(-36f, -86f), Pt(-26f, -94f), Pt(-16f, -86f), Pt(-16f, -50f), Pt(-8f, -50f), Pt(-8f, -40f), Pt(-28f, -40f)), fill = g)
            shape(listOf(Pt(10f, -70f), Pt(26f, -70f), Pt(26f, -104f), Pt(34f, -110f), Pt(42f, -104f), Pt(42f, -60f), Pt(10f, -60f)), fill = g)
            shape(listOf(Pt(-14f, 0f), Pt(-14f, -118f), Pt(0f, -132f), Pt(14f, -118f), Pt(14f, 0f)), fill = g)
        }
    }

    fun planet(p: Pen, x: Float, y: Float, r: Float, colour: Int, ring: Boolean) {
        p.named("كوكب") {
            if (ring) p.ellipse(x, y, r * 1.9f, r * 0.5f, fill = 0xE8D3A2, colour = 0xB59A6A, rot = -0.25f, wobble = 0f)
            p.ellipse(x, y, r, r, fill = colour, colour = Palettes.shade(colour, 0.7f), wobble = 0f)
            p.line(List(12) { i -> val t = i / 11f; Pt(x - r * 0.9f + 1.8f * r * t, y + r * 0.25f + 5f * sin(t * 6f)) }, colour = Palettes.shade(colour, 0.8f), wobble = 0f, structural = false)
        }
    }

    fun star(p: Pen, x: Float, y: Float, r: Float, colour: Int = 0xF5D33B) = p.at(x, y, 1f) {
        named("نجمة") {
            val pts = List(10) { i -> val a = -PI.toFloat() / 2f + PI.toFloat() / 5f * i; val rr = if (i % 2 == 0) r else r * 0.45f; Pt(rr * cos(a), -r + rr * sin(a)) }
            shape(pts, fill = colour, colour = Palettes.shade(colour, 0.7f), smooth = false)
        }
    }
}
