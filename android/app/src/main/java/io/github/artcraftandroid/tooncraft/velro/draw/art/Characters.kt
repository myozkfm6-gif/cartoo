package io.github.artcraftandroid.tooncraft.velro.draw.art

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** تعبير الوجه. */
enum class Mood { HAPPY, CALM, SAD, SURPRISED, ANGRY }

/**
 * شخصيات كرتونية بنسب «تشيبي» محببة: رأس كبير (نحو نصف الطول)، عيون أنمي كبيرة بقزحية ملونة ولمعتين،
 * خدود وردية، وجسم مبسط. الأصل منتصف القدمين، والطول نحو 200 وحدة عند المقياس 1.
 * ترتيب الرسم من الخلف للأمام: الذيل ← الأرجل الخلفية ← الجسم ← الأذرع ← الأذنان الخلفيتان ← الرأس ← الوجه.
 */
object Characters {
    private const val INK = Pen.INK
    private const val WHITE = 0xFFFFFF
    private const val BLUSH = 0xF7A8B8
    private const val MOUTH = 0x9A3B3B
    private const val PINK = 0xF6B3C2

    /** عينا أنمي ونظرة وفم وخدود حول مركز الوجه ([cx],[cy])؛ [r] نصف عرض الوجه. */
    fun face(p: Pen, cx: Float, cy: Float, r: Float, mood: Mood, iris: Int = 0x5B3A29, gap: Float = 0.42f, mouthY: Float = 0.42f, mouth: Boolean = true) {
        val ex = r * gap; val ey = cy + r * 0.02f
        val ew = r * 0.2f; val eh = r * 0.27f
        for (side in listOf(-1f, 1f)) {
            val x = cx + side * ex
            when (mood) {
                Mood.HAPPY -> {
                    // عين مبتسمة مفتوحة: بياض، قزحية، بؤبؤ، لمعتان
                    eye(p, x, ey, ew, eh, iris)
                }
                Mood.SAD -> {
                    eye(p, x, ey + eh * 0.1f, ew, eh * 0.9f, iris)
                    p.line(listOf(Pt(x - side * ew * 1.1f, ey - eh * 1.45f), Pt(x + side * ew * 0.9f, ey - eh * 1.15f)), wobble = 0f, structural = false)
                    p.line(listOf(Pt(x + side * ew * 0.2f, ey + eh * 1.15f), Pt(x + side * ew * 0.35f, ey + eh * 1.7f)), colour = 0x7FC3EE, wobble = 0f, structural = false)
                }
                Mood.SURPRISED -> {
                    eye(p, x, ey, ew * 1.05f, eh * 1.12f, iris, small = true)
                    p.line(Pen.quad(Pt(x - ew, ey - eh * 1.6f), Pt(x, ey - eh * 2.1f), Pt(x + ew, ey - eh * 1.6f), 8), wobble = 0f, structural = false)
                }
                Mood.ANGRY -> {
                    eye(p, x, ey + eh * 0.15f, ew, eh * 0.8f, iris)
                    p.line(listOf(Pt(x - side * ew * 1.2f, ey - eh * 1.25f), Pt(x + side * ew * 0.9f, ey - eh * 0.75f)), wobble = 0f, structural = true)
                }
                Mood.CALM -> eye(p, x, ey, ew, eh * 0.95f, iris)
            }
            // خد وردي
            p.ellipse(x + side * ew * 0.6f, ey + eh * 1.25f, ew * 0.75f, eh * 0.32f, fill = BLUSH, colour = BLUSH, wobble = 0f, n = 14)
        }
        val my = cy + r * mouthY
        val mw = r * 0.16f
        if (mouth) when (mood) {
            Mood.HAPPY -> {
                val pts = listOf(Pt(cx - mw, my - mw * 0.25f)) + Pen.quad(Pt(cx - mw, my - mw * 0.25f), Pt(cx, my + mw * 1.6f), Pt(cx + mw, my - mw * 0.25f), 10).drop(1)
                p.shape(pts, fill = MOUTH, smooth = false, wobble = 0f)
                p.ellipse(cx, my + mw * 0.45f, mw * 0.45f, mw * 0.22f, fill = 0xE86A7A, colour = 0xE86A7A, wobble = 0f, n = 10)
            }
            Mood.CALM -> p.line(Pen.quad(Pt(cx - mw * 0.8f, my), Pt(cx, my + mw * 0.6f), Pt(cx + mw * 0.8f, my), 8), wobble = 0f, structural = false)
            Mood.SAD -> p.line(Pen.quad(Pt(cx - mw * 0.8f, my + mw * 0.4f), Pt(cx, my - mw * 0.3f), Pt(cx + mw * 0.8f, my + mw * 0.4f), 8), wobble = 0f, structural = false)
            Mood.SURPRISED -> p.ellipse(cx, my + mw * 0.2f, mw * 0.45f, mw * 0.6f, fill = MOUTH, wobble = 0f, n = 14)
            Mood.ANGRY -> p.line(listOf(Pt(cx - mw * 0.7f, my + mw * 0.2f), Pt(cx, my - mw * 0.05f), Pt(cx + mw * 0.7f, my + mw * 0.2f)), wobble = 0f, structural = false)
        }
    }

    private fun eye(p: Pen, x: Float, y: Float, ew: Float, eh: Float, iris: Int, small: Boolean = false) {
        p.ellipse(x, y, ew, eh, fill = WHITE, wobble = 0f, n = 20)
        val ir = if (small) 0.55f else 0.78f
        p.ellipse(x, y + eh * 0.12f, ew * ir, eh * ir * 0.92f, fill = iris, colour = INK, wobble = 0f, n = 18)
        p.ellipse(x, y + eh * 0.18f, ew * ir * 0.5f, eh * ir * 0.48f, fill = 0x1E1414, colour = 0x1E1414, wobble = 0f, n = 14)
        p.ellipse(x - ew * 0.3f, y - eh * 0.22f, ew * 0.26f, ew * 0.26f, fill = WHITE, colour = WHITE, wobble = 0f, n = 10)
        p.ellipse(x + ew * 0.28f, y + eh * 0.38f, ew * 0.13f, ew * 0.13f, fill = WHITE, colour = WHITE, wobble = 0f, n = 8)
    }

    private fun legs(p: Pen, fur: Int, spread: Float, y0: Float, len: Float, w: Float) {
        for (side in listOf(-1f, 1f)) {
            val x = side * spread
            p.shape(listOf(Pt(x - w, y0), Pt(x - w, -w * 0.6f), Pt(x - w * 0.2f, 0f), Pt(x + w * 1.1f, 0f), Pt(x + w, -w * 0.6f), Pt(x + w, y0)).map { Pt(it.x, it.y) }, fill = fur)
        }
    }

    // ─────────────── الحيوانات ───────────────

    fun cat(p: Pen, x: Float, y: Float, s: Float, fur: Int = 0xF2A65A, mood: Mood = Mood.HAPPY, flip: Boolean = false) = p.at(x, y, s, flip) {
        named("قطة") {
            val dark = Palettes.shade(fur, 0.8f); val light = Palettes.mix(fur, WHITE, 0.6f)
            // الذيل: شكل مغلق (منحنى خارجي ثم داخلي معكوس) حتى يتلون بالكامل، والجسم يحجب قاعدته
            val outer = Pen.bez(Pt(20f, -24f), Pt(100f, -28f), Pt(106f, -118f), Pt(64f, -138f), 16)
            val inner = Pen.bez(Pt(22f, -44f), Pt(84f, -44f), Pt(88f, -110f), Pt(60f, -126f), 16)
            shape(outer + inner.reversed(), fill = fur, wobble = 0.2f)
            ellipse(0f, -50f, 44f, 48f, fill = fur)                                                             // الجسم
            ellipse(0f, -42f, 24f, 30f, fill = light, wobble = 0.2f)                                             // البطن
            legs(this, fur, 20f, -20f, 20f, 11f)
            for (side in listOf(-1f, 1f)) {                                                                     // الأذنان
                shape(listOf(Pt(side * 56f, -150f), Pt(side * 62f, -206f), Pt(side * 18f, -178f)), fill = fur, smooth = false)
                shape(listOf(Pt(side * 52f, -160f), Pt(side * 57f, -194f), Pt(side * 30f, -176f)), fill = PINK, colour = Palettes.shade(PINK, 0.8f), smooth = false, wobble = 0f)
            }
            val head = ellipsePts(0f, -140f, 70f, 58f)
            shape(head, fill = fur)
            // خطوط الفراء على الجبهة
            for (dx in listOf(-10f, 0f, 10f)) line(listOf(Pt(dx, -196f), Pt(dx * 0.8f, -182f)), colour = dark, wobble = 0f, structural = false)
            face(this, 0f, -138f, 70f, mood, iris = 0x6AAF4A)
            shape(listOf(Pt(-6f, -122f), Pt(6f, -122f), Pt(0f, -115f)), fill = 0xF08A9C, smooth = false, wobble = 0f)   // الأنف
            for (side in listOf(-1f, 1f)) for (k in 0..1) line(listOf(Pt(side * 40f, -118f + k * 9f), Pt(side * 78f, -124f + k * 14f)), colour = dark, wobble = 0f, structural = false)
        }
    }

    fun dog(p: Pen, x: Float, y: Float, s: Float, fur: Int = 0xC98C58, mood: Mood = Mood.HAPPY, flip: Boolean = false) = p.at(x, y, s, flip) {
        named("كلب") {
            val dark = Palettes.shade(fur, 0.72f); val light = Palettes.mix(fur, WHITE, 0.55f)
            shape(listOf(Pt(30f, -52f), Pt(62f, -96f), Pt(76f, -92f), Pt(44f, -40f)), fill = fur)             // الذيل
            ellipse(0f, -50f, 46f, 46f, fill = fur)
            ellipse(0f, -44f, 26f, 28f, fill = light, wobble = 0.2f)
            legs(this, fur, 22f, -18f, 20f, 12f)
            shape(ellipsePts(0f, -140f, 68f, 60f), fill = fur)                                                    // الرأس
            ellipse(-26f, -160f, 16f, 12f, fill = dark, wobble = 0.3f)                                            // بقعة
            ellipse(0f, -112f, 32f, 22f, fill = light, wobble = 0.2f)                                             // الخطم
            face(this, 0f, -150f, 68f, mood, iris = 0x6B4226, mouthY = 0.62f)
            ellipse(0f, -124f, 11f, 8f, fill = 0x2E2620, wobble = 0f, n = 14)                                     // الأنف
            ellipse(-3f, -127f, 3f, 2f, fill = WHITE, colour = WHITE, wobble = 0f, n = 8)
            for (side in listOf(-1f, 1f)) shape(listOf(Pt(side * 50f, -186f), Pt(side * 82f, -178f), Pt(side * 92f, -128f), Pt(side * 74f, -112f), Pt(side * 58f, -142f)), fill = dark)  // أذنان متدليتان
        }
    }

    fun rabbit(p: Pen, x: Float, y: Float, s: Float, fur: Int = 0xF7F3EE, mood: Mood = Mood.HAPPY, flip: Boolean = false) = p.at(x, y, s, flip) {
        named("أرنب") {
            ellipse(40f, -38f, 16f, 15f, fill = WHITE, wobble = 0.4f)                                             // الذيل
            for (side in listOf(-1f, 1f)) {
                shape(ellipsePts(side * 24f, -236f, 16f, 52f, rot = side * 0.15f), fill = fur)
                shape(ellipsePts(side * 24f, -234f, 8f, 38f, rot = side * 0.15f), fill = PINK, colour = Palettes.shade(PINK, 0.8f), wobble = 0f)
            }
            ellipse(0f, -48f, 40f, 46f, fill = fur)
            legs(this, fur, 18f, -16f, 18f, 12f)
            shape(ellipsePts(0f, -140f, 62f, 56f), fill = fur)
            face(this, 0f, -138f, 62f, mood, iris = 0xC0485C)
            shape(listOf(Pt(-6f, -121f), Pt(6f, -121f), Pt(0f, -114f)), fill = 0xF08A9C, smooth = false, wobble = 0f)
            shape(listOf(Pt(-6f, -104f), Pt(6f, -104f), Pt(6f, -94f), Pt(-6f, -94f)), fill = WHITE, smooth = false, wobble = 0f)   // السنّان
            line(listOf(Pt(0f, -104f), Pt(0f, -94f)), wobble = 0f, structural = false)
        }
    }

    fun bear(p: Pen, x: Float, y: Float, s: Float, fur: Int = 0x9A6A44, mood: Mood = Mood.HAPPY, flip: Boolean = false) = p.at(x, y, s, flip) {
        named("دب") {
            val light = Palettes.mix(fur, 0xF6E3C8, 0.6f)
            ellipse(0f, -54f, 52f, 52f, fill = fur)
            ellipse(0f, -48f, 30f, 32f, fill = light, wobble = 0.2f)
            legs(this, fur, 24f, -18f, 22f, 14f)
            for (side in listOf(-1f, 1f)) { ellipse(side * 50f, -190f, 22f, 22f, fill = fur); ellipse(side * 50f, -190f, 11f, 11f, fill = light, wobble = 0f) }
            shape(ellipsePts(0f, -144f, 70f, 60f), fill = fur)
            ellipse(0f, -114f, 28f, 20f, fill = light, wobble = 0.2f)
            face(this, 0f, -152f, 70f, mood, iris = 0x3E2A1E, mouthY = 0.6f)
            ellipse(0f, -126f, 10f, 7f, fill = 0x2E2620, wobble = 0f, n = 14)
        }
    }

    fun bird(p: Pen, x: Float, y: Float, s: Float, feather: Int = 0x5BA8E0, mood: Mood = Mood.HAPPY, flip: Boolean = false) = p.at(x, y, s, flip) {
        named("طائر") {
            for (side in listOf(-1f, 1f)) { line(listOf(Pt(side * 10f, -24f), Pt(side * 10f, 0f)), colour = 0xE09A3A, wobble = 0f); line(listOf(Pt(side * 10f, 0f), Pt(side * 18f, 0f)), colour = 0xE09A3A, wobble = 0f) }
            shape(listOf(Pt(44f, -50f), Pt(82f, -62f), Pt(76f, -40f), Pt(84f, -30f), Pt(44f, -36f)), fill = Palettes.shade(feather, 0.85f))   // الذيل
            shape(ellipsePts(0f, -66f, 52f, 46f), fill = feather)
            ellipse(-6f, -52f, 30f, 26f, fill = Palettes.mix(feather, WHITE, 0.6f), wobble = 0.2f)
            shape(listOf(Pt(10f, -70f), Pt(40f, -86f), Pt(46f, -60f), Pt(18f, -54f)), fill = Palettes.shade(feather, 0.85f))        // الجناح
            face(this, -10f, -78f, 40f, mood, iris = 0x2E2620, gap = 0.5f, mouth = false)
            shape(listOf(Pt(-38f, -72f), Pt(-58f, -64f), Pt(-38f, -58f)), fill = 0xF2A93B, smooth = false, wobble = 0f)            // المنقار
            line(listOf(Pt(-2f, -112f), Pt(-6f, -126f)), wobble = 0f, structural = false); line(listOf(Pt(4f, -112f), Pt(8f, -124f)), wobble = 0f, structural = false)
        }
    }

    fun fish(p: Pen, x: Float, y: Float, s: Float, scale: Int = 0xF28B45, mood: Mood = Mood.HAPPY, flip: Boolean = false) = p.at(x, y, s, flip) {
        named("سمكة") {
            shape(listOf(Pt(50f, -60f), Pt(96f, -92f), Pt(88f, -60f), Pt(96f, -28f)), fill = Palettes.shade(scale, 0.85f))
            shape(listOf(Pt(-8f, -96f), Pt(16f, -118f), Pt(30f, -92f)), fill = Palettes.shade(scale, 0.85f))
            shape(ellipsePts(0f, -60f, 64f, 40f), fill = scale)
            for (k in 0..2) line(Pen.quad(Pt(6f + k * 14f, -84f), Pt(16f + k * 14f, -60f), Pt(6f + k * 14f, -36f), 8), colour = Palettes.shade(scale, 0.75f), wobble = 0f, structural = false)
            face(this, -28f, -64f, 36f, mood, iris = 0x2E5A8A, gap = 0.4f, mouthY = 0.75f)
        }
    }

    // ─────────────── البشر ───────────────

    fun person(p: Pen, x: Float, y: Float, s: Float, girl: Boolean, shirt: Int = 0x4FA3D9, hair: Int = 0x4A3226, skin: Int = 0xF6D3B3, mood: Mood = Mood.HAPPY, flip: Boolean = false) = p.at(x, y, s, flip) {
        named(if (girl) "بنت" else "ولد") {
            val pants = if (girl) shirt else 0x3E4E7A
            // الشعر الخلفي الطويل للبنت
            if (girl) {
                shape(listOf(Pt(-60f, -210f), Pt(-74f, -150f), Pt(-70f, -100f), Pt(-46f, -96f), Pt(46f, -96f), Pt(70f, -100f), Pt(74f, -150f), Pt(60f, -210f)), fill = hair)
                // بذور صريحة على جانبي الوجه: هي الأجزاء التي تبقى ظاهرة بعد أن يحجب الرأس الوسط
                seed(hair, 6000f, Pt(-66f, -130f), Pt(-64f, -112f), Pt(-68f, -150f))
                seed(hair, 6000f, Pt(66f, -130f), Pt(64f, -112f), Pt(68f, -150f))
            }
            // الساقان والحذاء
            for (side in listOf(-1f, 1f)) {
                shape(listOf(Pt(side * 18f - 9f, -50f), Pt(side * 18f - 9f, -12f), Pt(side * 18f + 9f, -12f), Pt(side * 18f + 9f, -50f)), fill = if (girl) skin else pants, smooth = false, wobble = 0.2f)
                shape(listOf(Pt(side * 18f - 12f, -14f), Pt(side * 18f - 12f, 0f), Pt(side * 18f + 14f, 0f), Pt(side * 18f + 12f, -14f)), fill = 0x7A4A32, wobble = 0.2f)
            }
            // الجسم: فستان أو قميص
            if (girl) shape(listOf(Pt(-24f, -104f), Pt(-46f, -44f), Pt(46f, -44f), Pt(24f, -104f)), fill = shirt)
            else {
                shape(listOf(Pt(-28f, -60f), Pt(-28f, -44f), Pt(28f, -44f), Pt(28f, -60f)), fill = pants, smooth = false)
                shape(listOf(Pt(-30f, -106f), Pt(-32f, -58f), Pt(32f, -58f), Pt(30f, -106f)), fill = shirt)
            }
            // الذراعان
            for (side in listOf(-1f, 1f)) {
                shape(listOf(Pt(side * 26f, -102f), Pt(side * 48f, -74f), Pt(side * 44f, -66f), Pt(side * 22f, -88f)), fill = shirt)
                ellipse(side * 48f, -66f, 8f, 8f, fill = skin, wobble = 0f, n = 12)
            }
            // الرقبة والرأس
            shape(listOf(Pt(-8f, -112f), Pt(-8f, -100f), Pt(8f, -100f), Pt(8f, -112f)), fill = skin, smooth = false, wobble = 0f)
            shape(ellipsePts(0f, -168f, 58f, 60f), fill = skin)
            // الغرة الأمامية (تحجب الجبهة)
            val bangs = listOf(Pt(-62f, -160f), Pt(-60f, -206f), Pt(-30f, -232f), Pt(10f, -236f), Pt(48f, -222f), Pt(64f, -184f), Pt(62f, -160f), Pt(48f, -178f), Pt(30f, -190f), Pt(18f, -176f), Pt(4f, -192f), Pt(-14f, -180f), Pt(-30f, -194f), Pt(-44f, -176f))
            shape(bangs, fill = hair)
            line(listOf(Pt(-20f, -226f), Pt(-8f, -206f)), colour = Palettes.mix(hair, WHITE, 0.4f), wobble = 0f, structural = false)
            if (girl) { ellipse(-52f, -200f, 12f, 9f, fill = 0xF25C7A, wobble = 0f, n = 12); ellipse(-40f, -206f, 10f, 8f, fill = 0xF25C7A, wobble = 0f, n = 12) }
            face(this, 0f, -158f, 58f, mood, iris = if (girl) 0x5B7FC4 else 0x6B4226)
        }
    }

    /**
     * أدومي كما في صورته المرجعية (ورقة الشخصية في docs/ADOMI_CHARACTER_AR.md):
     * ولد كرتوني برأس كبير مربع مستدير الزوايا، شعر أسود مجعد كخربشة حلقات فوق الرأس وعلى جانبيه،
     * بشرة سمراء فاتحة، عينان مغمضتان مبتسمتان كقوسين، حاجبان قوسيان، أنف دائري بلفة، ابتسامة واسعة
     * بفم وردي إلى يسار الوجه (زاوية ثلاثة أرباع)، قميص عنابي بكم قصير، ذراعان متقاطعتان،
     * بنطال أبيض، حذاء بني. الخطوط سوداء بسماكة واحدة والألوان مسطحة.
     */
    fun adomi(p: Pen, x: Float, y: Float, s: Float, mood: Mood = Mood.HAPPY, flip: Boolean = false) = p.at(x, y, s * 0.74f, flip) {
        named("أدومي") {
            val skin = ADOMI_SKIN; val shirt = ADOMI_SHIRT; val pants = ADOMI_PANTS; val shoes = ADOMI_SHOES
            // الحذاء
            shape(listOf(Pt(-50f, -4f), Pt(-48f, -22f), Pt(-20f, -24f), Pt(-12f, -8f), Pt(-20f, 0f), Pt(-46f, 2f)), fill = shoes)
            shape(listOf(Pt(8f, -6f), Pt(12f, -24f), Pt(40f, -26f), Pt(50f, -10f), Pt(42f, -2f), Pt(12f, 0f)), fill = shoes)
            // البنطال الأبيض: ساقان بينهما فراغ، الجسم مائل قليلاً
            shape(listOf(Pt(-36f, -150f), Pt(-46f, -22f), Pt(-18f, -22f), Pt(-6f, -112f), Pt(4f, -112f), Pt(14f, -24f), Pt(42f, -24f), Pt(40f, -150f)), fill = pants, smooth = false, wobble = 0.3f)
            line(listOf(Pt(2f, -118f), Pt(18f, -122f)), structural = false, wobble = 0f)
            // القميص العنابي بكم قصير
            shape(listOf(Pt(-26f, -266f), Pt(-50f, -254f), Pt(-62f, -214f), Pt(-48f, -206f), Pt(-40f, -146f), Pt(44f, -148f), Pt(44f, -206f), Pt(60f, -214f), Pt(50f, -254f), Pt(26f, -268f)), fill = shirt, wobble = 0.3f)
            // الذراع الخلفية (تمر من اليمين إلى اليسار) ثم الأمامية فوقها: ذراعان متقاطعتان على الصدر
            shape(listOf(Pt(58f, -210f), Pt(50f, -184f), Pt(-14f, -200f), Pt(-26f, -214f), Pt(-14f, -226f), Pt(4f, -222f)), fill = skin, wobble = 0.3f)
            for (k in 0..2) line(listOf(Pt(-20f + k * 7f, -224f), Pt(-24f + k * 7f, -232f)), wobble = 0f)
            shape(listOf(Pt(-60f, -210f), Pt(-52f, -184f), Pt(6f, -178f), Pt(34f, -194f), Pt(38f, -206f), Pt(24f, -212f), Pt(-6f, -204f)), fill = skin, wobble = 0.3f)
            for (k in 0..2) line(listOf(Pt(26f + k * 5f, -208f), Pt(32f + k * 5f, -216f)), wobble = 0f)
            // فتحة الرقبة
            shape(listOf(Pt(-18f, -270f), Pt(-12f, -256f), Pt(0f, -252f), Pt(12f, -256f), Pt(18f, -270f)), fill = skin, wobble = 0f)
            // الرأس: مربع كبير بزوايا مستديرة، مائل قليلاً
            val head = roundBox(-74f, -428f, 78f, -262f, 30f).map { rot(it, Pt(0f, -345f), -0.06f) }
            shape(head, fill = skin, smooth = false, wobble = 0.4f)
            // الشعر: حلقات مجعدة فوق الرأس وعلى جانبيه (خطوط فقط كما في الأصل، البشرة تظهر من بينها)
            hairCurls(this, -0.06f)
            // الحاجبان والعينان المغمضتان المبتسمتان
            val sad = mood == Mood.SAD; val angry = mood == Mood.ANGRY
            for ((cx, cy) in listOf(-34f to -352f, 30f to -360f)) {
                val tilt = if (angry) (if (cx < 0) 6f else -6f) else 0f
                line(Pen.quad(Pt(cx - 18f, cy - 22f + tilt), Pt(cx, cy - 40f - tilt), Pt(cx + 18f, cy - 26f - tilt), 8), wobble = 0.2f)
                when (mood) {
                    Mood.SURPRISED -> ellipse(cx, cy, 7f, 9f, fill = INK, wobble = 0f, n = 12)
                    Mood.SAD -> line(Pen.quad(Pt(cx - 12f, cy - 4f), Pt(cx, cy + 6f), Pt(cx + 12f, cy - 4f), 8), wobble = 0.2f)
                    else -> line(Pen.quad(Pt(cx - 13f, cy + 4f), Pt(cx, cy - 10f), Pt(cx + 13f, cy + 4f), 8), wobble = 0.2f)
                }
            }
            // الأنف الدائري بلفة صغيرة
            line(listOf(Pt(-44f, -330f), Pt(-56f, -320f), Pt(-54f, -304f), Pt(-38f, -300f), Pt(-24f, -308f), Pt(-28f, -320f), Pt(-38f, -322f), Pt(-40f, -312f)), wobble = 0.2f)
            // الفم: ابتسامة واسعة وردية إلى يسار الوجه
            if (sad) line(Pen.quad(Pt(-50f, -280f), Pt(-26f, -294f), Pt(-2f, -282f), 10), wobble = 0.2f)
            else if (mood == Mood.SURPRISED) ellipse(-28f, -284f, 12f, 14f, fill = ADOMI_MOUTH, wobble = 0.2f, n = 16)
            else {
                shape(listOf(Pt(-58f, -292f), Pt(-30f, -294f), Pt(4f, -300f), Pt(-6f, -282f), Pt(-30f, -272f), Pt(-50f, -278f)), fill = ADOMI_MOUTH, wobble = 0.2f)
                line(Pen.quad(Pt(-64f, -298f), Pt(-62f, -290f), Pt(-56f, -290f), 5), wobble = 0f, structural = false)
                line(Pen.quad(Pt(6f, -306f), Pt(8f, -298f), Pt(2f, -296f), 5), wobble = 0f, structural = false)
            }
        }
    }

    /** ألوان أدومي المعتمدة (من صورته المرجعية). */
    const val ADOMI_SKIN = 0xB8957A
    const val ADOMI_SHIRT = 0x7A3848
    const val ADOMI_PANTS = 0xEDEDED
    const val ADOMI_SHOES = 0x5A3A22
    const val ADOMI_MOUTH = 0xE49AA0
    const val ADOMI_HAIR = 0x111111

    private fun roundBox(x0: Float, y0: Float, x1: Float, y1: Float, r: Float): List<Pt> {
        val out = ArrayList<Pt>()
        fun arc(cx: Float, cy: Float, a0: Float, a1: Float) { for (i in 0..5) { val a = a0 + (a1 - a0) * i / 5; out.add(Pt(cx + r * cos(a), cy + r * sin(a))) } }
        val pi = PI.toFloat()
        arc(x0 + r, y0 + r, pi, 1.5f * pi)
        arc(x1 - r, y0 + r, 1.5f * pi, 2f * pi)
        arc(x1 - r * 0.8f, y1 - r, 0f, 0.5f * pi)
        arc(x0 + r * 1.2f, y1 - r, 0.5f * pi, pi)
        return out
    }

    private fun rot(p: Pt, c: Pt, a: Float): Pt { val dx = p.x - c.x; val dy = p.y - c.y; return Pt(c.x + dx * cos(a) - dy * sin(a), c.y + dx * sin(a) + dy * cos(a)) }

    /** خصلات أدومي: حلقات كبيرة متداخلة على حافة الرأس العليا ونازلة على الجانبين، بلا تعبئة. */
    private fun hairCurls(p: Pen, tilt: Float) {
        val pi = PI.toFloat()
        // مسار الشعر: من أسفل الجانب الأيسر صعوداً، عبر القمة، نزولاً على اليمين
        val path = listOf(Pt(-86f, -322f), Pt(-92f, -370f), Pt(-84f, -414f), Pt(-56f, -446f), Pt(-14f, -458f), Pt(30f, -458f), Pt(70f, -444f), Pt(94f, -410f), Pt(98f, -366f), Pt(92f, -326f))
        val along = Pen.resample(path, false, 17f)
        for ((i, c) in along.withIndex()) {
            for (row in 0..1) {
                if (row == 1 && (i % 2 == 0 || c.y > -350f)) continue
                val inward = if (row == 1) 20f else 0f
                val cx = c.x * (1f - inward / 120f) + (p.rnd.nextFloat() - 0.5f) * 6f
                val cy = c.y + inward + (p.rnd.nextFloat() - 0.5f) * 6f
                val r = 11f + p.rnd.nextFloat() * 7f
                val turns = 1.15f + p.rnd.nextFloat() * 0.5f
                val start = p.rnd.nextFloat() * 2f * pi
                val steps = 16
                val pts = List(steps + 1) { k ->
                    val t = start + 2f * pi * turns * k / steps
                    rot(Pt(cx + r * cos(t) + 4f * (t - start) / pi, cy + r * 0.8f * sin(t)), Pt(0f, -345f), tilt)
                }
                p.line(pts, colour = ADOMI_HAIR, wobble = 0.3f, structural = false)
            }
        }
        // خصلتان شاردتان كما في الصورة
        p.line(Pen.quad(Pt(-10f, -470f), Pt(40f, -500f), Pt(90f, -486f), 10).map { rot(it, Pt(0f, -345f), tilt) }, colour = ADOMI_HAIR, wobble = 0.3f, structural = false)
        p.line(Pen.quad(Pt(100f, -330f), Pt(118f, -320f), Pt(112f, -300f), 8).map { rot(it, Pt(0f, -345f), tilt) }, colour = ADOMI_HAIR, wobble = 0.3f, structural = false)
    }

    /** روبوت صغير ودود بلون ڤيلرو البرتقالي (كان شكل أدومي القديم، وبقي شخصية في المكتبة). */
    fun robot(p: Pen, x: Float, y: Float, s: Float, mood: Mood = Mood.HAPPY) = p.at(x, y, s) {
        named("روبوت") {
            val orange = 0xF28B45; val cream = 0xF0E8DC
            line(listOf(Pt(0f, -196f), Pt(0f, -222f)), wobble = 0f)
            ellipse(0f, -226f, 9f, 9f, fill = 0xFFE27A, wobble = 0f, n = 12)
            for (side in listOf(-1f, 1f)) shape(listOf(Pt(side * 30f, -14f), Pt(side * 30f, 0f), Pt(side * 10f, 0f), Pt(side * 10f, -14f)), fill = 0x34373D, smooth = false, wobble = 0f)
            shape(listOf(Pt(-42f, -96f), Pt(-46f, -26f), Pt(-30f, -12f), Pt(30f, -12f), Pt(46f, -26f), Pt(42f, -96f)), fill = orange)
            ellipse(0f, -56f, 18f, 18f, fill = cream, wobble = 0f)
            Props.heart(this, 0f, -45f, 0.28f)
            for (side in listOf(-1f, 1f)) shape(ellipsePts(side * 56f, -70f, 12f, 26f, rot = side * 0.3f), fill = orange)
            shape(ellipsePts(0f, -148f, 66f, 54f), fill = orange)
            shape(ellipsePts(0f, -146f, 52f, 38f), fill = 0x22252B, colour = 0x22252B)
            // عينان مضيئتان
            for (side in listOf(-1f, 1f)) {
                if (mood == Mood.HAPPY) line(Pen.quad(Pt(side * 22f - 10f, -146f), Pt(side * 22f, -160f), Pt(side * 22f + 10f, -146f), 8), colour = 0x7FE0F0, wobble = 0f)
                else ellipse(side * 22f, -150f, 8f, 11f, fill = 0x7FE0F0, colour = 0x7FE0F0, wobble = 0f, n = 12)
            }
            line(Pen.quad(Pt(-10f, -128f), Pt(0f, -120f), Pt(10f, -128f), 6), colour = 0x7FE0F0, wobble = 0f)
        }
    }

    /** أنواع الشخصيات المعروفة لمؤلف المشهد. */

    fun duck(p: Pen, x: Float, y: Float, s: Float, feather: Int = 0xF7D046, mood: Mood = Mood.HAPPY, flip: Boolean = false) = p.at(x, y, s, flip) {
        named("بطة") {
            val orange = 0xF29A3B
            for (side in listOf(-1f, 1f)) shape(listOf(Pt(side * 14f - 12f, 0f), Pt(side * 14f + 14f, 0f), Pt(side * 14f, -14f)), fill = orange, smooth = false, wobble = 0f)
            shape(listOf(Pt(40f, -60f), Pt(70f, -82f), Pt(66f, -52f)), fill = Palettes.shade(feather, 0.88f))                                   // الذيل
            shape(ellipsePts(6f, -46f, 58f, 38f), fill = feather)                                                                               // الجسم
            shape(listOf(Pt(10f, -56f), Pt(46f, -66f), Pt(40f, -38f), Pt(14f, -36f)), fill = Palettes.shade(feather, 0.88f))                   // الجناح
            shape(ellipsePts(-20f, -118f, 46f, 42f), fill = feather)                                                                            // الرأس
            face(this, -20f, -120f, 46f, mood, iris = 0x2E2620, gap = 0.46f, mouth = false)
            shape(listOf(Pt(-52f, -104f), Pt(-84f, -100f), Pt(-80f, -88f), Pt(-50f, -92f)), fill = orange, smooth = false, wobble = 0f)         // المنقار
            line(listOf(Pt(-24f, -160f), Pt(-18f, -172f)), wobble = 0f, structural = false)
        }
    }

    fun fox(p: Pen, x: Float, y: Float, s: Float, fur: Int = 0xE8782E, mood: Mood = Mood.HAPPY, flip: Boolean = false) = p.at(x, y, s, flip) {
        named("ثعلب") {
            val cream = 0xFBEBD6
            // الذيل الكثيف بطرف أبيض
            shape(listOf(Pt(26f, -34f), Pt(80f, -40f), Pt(118f, -84f), Pt(112f, -128f), Pt(90f, -110f), Pt(70f, -70f), Pt(30f, -58f)), fill = fur)
            shape(listOf(Pt(112f, -128f), Pt(124f, -112f), Pt(118f, -84f), Pt(104f, -98f), Pt(100f, -116f)), fill = cream, wobble = 0.2f)
            ellipse(0f, -50f, 40f, 46f, fill = fur)
            ellipse(0f, -44f, 22f, 30f, fill = cream, wobble = 0.2f)
            legs(this, Palettes.shade(fur, 0.6f), 18f, -18f, 18f, 11f)
            for (side in listOf(-1f, 1f)) {
                shape(listOf(Pt(side * 26f, -170f), Pt(side * 58f, -222f), Pt(side * 66f, -150f)), fill = fur, smooth = false)
                shape(listOf(Pt(side * 36f, -172f), Pt(side * 56f, -206f), Pt(side * 58f, -160f)), fill = 0x3A2A24, colour = 0x3A2A24, smooth = false, wobble = 0f)
            }
            shape(listOf(Pt(-70f, -150f), Pt(-60f, -186f), Pt(-20f, -200f), Pt(20f, -200f), Pt(60f, -186f), Pt(70f, -150f), Pt(36f, -104f), Pt(0f, -96f), Pt(-36f, -104f)), fill = fur)
            shape(listOf(Pt(-66f, -146f), Pt(-30f, -134f), Pt(0f, -100f), Pt(30f, -134f), Pt(66f, -146f), Pt(36f, -106f), Pt(0f, -98f), Pt(-36f, -106f)), fill = cream, wobble = 0.2f)
            face(this, 0f, -150f, 62f, mood, iris = 0xC27A1E, mouthY = 0.52f)
            ellipse(0f, -116f, 7f, 5f, fill = 0x2E2620, wobble = 0f, n = 12)
        }
    }

    fun lion(p: Pen, x: Float, y: Float, s: Float, fur: Int = 0xF2B84B, mood: Mood = Mood.HAPPY, flip: Boolean = false) = p.at(x, y, s, flip) {
        named("أسد") {
            val mane = 0xC0612B
            line(Pen.bez(Pt(30f, -30f), Pt(80f, -30f), Pt(90f, -70f), Pt(96f, -96f), 12), colour = INK, wobble = 0.2f)                       // الذيل
            ellipse(98f, -102f, 10f, 12f, fill = mane, wobble = 0.2f)
            ellipse(0f, -54f, 48f, 50f, fill = fur)
            ellipse(0f, -48f, 26f, 30f, fill = Palettes.mix(fur, 0xFFF4DC, 0.55f), wobble = 0.2f)
            legs(this, fur, 22f, -18f, 20f, 13f)
            // اللبدة: وردة من الفصوص حول الرأس
            val n = 12
            val maneOutline = ArrayList<Pt>()
            for (i in 0 until n * 6) {
                val a = 2f * PI.toFloat() * i / (n * 6)
                val bump = 1f + 0.12f * kotlin.math.abs(sin(a * n / 2f))
                maneOutline.add(Pt(96f * bump * cos(a), -146f + 90f * bump * sin(a)))
            }
            shape(maneOutline, fill = mane, wobble = 0.2f)
            for (side in listOf(-1f, 1f)) ellipse(side * 50f, -196f, 16f, 16f, fill = fur)
            shape(ellipsePts(0f, -146f, 64f, 58f), fill = fur)
            ellipse(0f, -116f, 26f, 18f, fill = Palettes.mix(fur, 0xFFF4DC, 0.55f), wobble = 0.2f)
            face(this, 0f, -152f, 64f, mood, iris = 0x8A5A1E, mouthY = 0.62f)
            shape(listOf(Pt(-9f, -128f), Pt(9f, -128f), Pt(0f, -118f)), fill = 0x7A4A32, smooth = false, wobble = 0f)
        }
    }

    fun sheep(p: Pen, x: Float, y: Float, s: Float, wool: Int = 0xFAF7F0, mood: Mood = Mood.HAPPY, flip: Boolean = false) = p.at(x, y, s, flip) {
        named("خروف") {
            val skin = 0x4A3E3A
            for (side in listOf(-1f, 1f)) shape(listOf(Pt(side * 24f - 6f, -40f), Pt(side * 24f - 6f, 0f), Pt(side * 24f + 6f, 0f), Pt(side * 24f + 6f, -40f)), fill = skin, smooth = false, wobble = 0.2f)
            // صوف متموج: دائرة بحافة من الفصوص
            val body = ArrayList<Pt>()
            for (i in 0 until 72) { val a = 2f * PI.toFloat() * i / 72; val r = 1f + 0.08f * cos(a * 9f); body.add(Pt(70f * r * cos(a), -66f + 44f * r * sin(a))) }
            shape(body, fill = wool, colour = Palettes.shade(wool, 0.55f), wobble = 0.1f)
            for (side in listOf(-1f, 1f)) shape(ellipsePts(side * 52f, -124f, 22f, 10f, rot = side * 0.4f), fill = skin)
            shape(ellipsePts(-40f + 40f, -118f, 40f, 44f), fill = skin)
            val tuft = ArrayList<Pt>()
            for (i in 0 until 36) { val a = PI.toFloat() + PI.toFloat() * i / 35; val r = 1f + 0.12f * cos(a * 7f); tuft.add(Pt(34f * r * cos(a), -146f + 20f * r * sin(a))) }
            shape(tuft, fill = wool, colour = Palettes.shade(wool, 0.55f), wobble = 0.1f)
            face(this, 0f, -112f, 40f, mood, iris = 0x3B2A20, gap = 0.48f, mouthY = 0.6f)
        }
    }

    fun penguin(p: Pen, x: Float, y: Float, s: Float, body: Int = 0x2F3A4C, mood: Mood = Mood.HAPPY, flip: Boolean = false) = p.at(x, y, s, flip) {
        named("بطريق") {
            val orange = 0xF29A3A
            for (side in listOf(-1f, 1f)) shape(listOf(Pt(side * 8f, -6f), Pt(side * 38f, -8f), Pt(side * 36f, 4f), Pt(side * 6f, 4f)), fill = orange, smooth = false, wobble = 0.1f)
            // جسم بيضاوي طويل يضم الرأس، وجناحان صغيران
            for (side in listOf(-1f, 1f)) shape(listOf(Pt(side * 52f, -120f), Pt(side * 78f, -80f), Pt(side * 70f, -52f), Pt(side * 50f, -70f)), fill = body)
            shape(ellipsePts(0f, -100f, 62f, 98f), fill = body)
            shape(ellipsePts(0f, -78f, 42f, 70f), fill = 0xFAF8F2)
            shape(ellipsePts(0f, -150f, 46f, 34f), fill = 0xFAF8F2)
            face(this, 0f, -152f, 48f, mood, iris = 0x2A2A36, mouth = false)
            shape(listOf(Pt(-12f, -134f), Pt(12f, -134f), Pt(0f, -118f)), fill = orange, smooth = false, wobble = 0f)
        }
    }

    fun frog(p: Pen, x: Float, y: Float, s: Float, skin: Int = 0x6CC24A, mood: Mood = Mood.HAPPY, flip: Boolean = false) = p.at(x, y, s, flip) {
        named("ضفدع") {
            val belly = Palettes.mix(skin, 0xFFF6D8, 0.6f)
            for (side in listOf(-1f, 1f)) ellipse(side * 44f, -14f, 30f, 14f, fill = skin)
            shape(ellipsePts(0f, -62f, 66f, 54f), fill = skin)
            ellipse(0f, -50f, 38f, 30f, fill = belly, wobble = 0.2f)
            // العينان البارزتان فوق الرأس
            for (side in listOf(-1f, 1f)) ellipse(side * 34f, -116f, 24f, 22f, fill = skin)
            for (side in listOf(-1f, 1f)) {
                ellipse(side * 34f, -116f, 15f, 15f, fill = 0xFAFAF7, wobble = 0f)
                ellipse(side * 34f, -114f, 8f, 9f, fill = 0x2A2A30, wobble = 0f, n = 12)
                ellipse(side * 31f, -118f, 3f, 3f, fill = 0xFFFFFF, colour = 0xFFFFFF, wobble = 0f, n = 8)
            }
            val sad = mood == Mood.SAD
            line(Pen.quad(Pt(-30f, -86f), Pt(0f, if (sad) -96f else -70f), Pt(30f, -86f), 10), wobble = 0f)
            for (side in listOf(-1f, 1f)) ellipse(side * 44f, -84f, 8f, 5f, fill = 0xF29BB5, colour = 0xF29BB5, wobble = 0f, n = 10)
        }
    }

    fun panda(p: Pen, x: Float, y: Float, s: Float, fur: Int = 0xFAF8F2, mood: Mood = Mood.HAPPY, flip: Boolean = false) = p.at(x, y, s, flip) {
        named("باندا") {
            val black = 0x2E2E36
            ellipse(0f, -54f, 52f, 52f, fill = fur)
            legs(this, black, 24f, -18f, 22f, 14f)
            for (side in listOf(-1f, 1f)) ellipse(side * 44f, -70f, 16f, 26f, fill = black, rot = side * 0.5f)
            for (side in listOf(-1f, 1f)) ellipse(side * 52f, -192f, 22f, 22f, fill = black)
            shape(ellipsePts(0f, -144f, 72f, 62f), fill = fur)
            // بقعتا العينين الداكنتان ثم العينان فوقهما
            for (side in listOf(-1f, 1f)) ellipse(side * 28f, -150f, 20f, 26f, fill = black, rot = side * -0.5f)
            face(this, 0f, -152f, 70f, mood, iris = 0x3E2A1E, mouthY = 0.6f)
            ellipse(0f, -126f, 10f, 7f, fill = 0x2E2620, wobble = 0f, n = 14)
        }
    }

    fun draw(p: Pen, kind: String, x: Float, y: Float, s: Float, colour: Int?, mood: Mood, flip: Boolean, hair: Int? = null) {
        when (kind) {
            "cat" -> cat(p, x, y, s, colour ?: 0xF2A65A, mood, flip)
            "dog" -> dog(p, x, y, s, colour ?: 0xC98C58, mood, flip)
            "rabbit" -> rabbit(p, x, y, s, colour ?: 0xF7F3EE, mood, flip)
            "bear" -> bear(p, x, y, s, colour ?: 0x9A6A44, mood, flip)
            "bird" -> bird(p, x, y, s, colour ?: 0x5BA8E0, mood, flip)
            // السمكات بلا لون مطلوب تتنوع ألوانها حسب موضعها
            "fish" -> fish(p, x, y, s, colour ?: listOf(0xF28B45, 0xF5C842, 0x5AA9E6, 0xE86A8E)[kotlin.math.abs((x / 37f).toInt()) % 4], mood, flip)
            "boy" -> person(p, x, y, s, false, colour ?: 0x4FA3D9, hair = hair ?: 0x4A3226, mood = mood, flip = flip)
            "girl" -> person(p, x, y, s, true, colour ?: 0xF28BA8, hair = hair ?: 0x4A3226, mood = mood, flip = flip)
            "adomi" -> adomi(p, x, y, s, mood, flip)
            "robot" -> robot(p, x, y, s, mood)
            "duck" -> duck(p, x, y, s, colour ?: 0xF7D046, mood, flip)
            "fox" -> fox(p, x, y, s, colour ?: 0xE8782E, mood, flip)
            "lion" -> lion(p, x, y, s, colour ?: 0xF2B84B, mood, flip)
            "sheep" -> sheep(p, x, y, s, colour ?: 0xFAF7F0, mood, flip)
            "penguin" -> penguin(p, x, y, s, colour ?: 0x2F3A4C, mood, flip)
            "frog" -> frog(p, x, y, s, colour ?: 0x6CC24A, mood, flip)
            "panda" -> panda(p, x, y, s, colour ?: 0xFAF8F2, mood, flip)
        }
    }

    @Suppress("unused") private fun arc(cx: Float, cy: Float, r: Float, a0: Float, a1: Float, n: Int = 10) =
        List(n + 1) { i -> val a = a0 + (a1 - a0) * i / n; Pt(cx + r * cos(a), cy + r * sin(a)) }
    @Suppress("unused") private val TAU = 2f * PI.toFloat() + 0f * sin(0f)
}
