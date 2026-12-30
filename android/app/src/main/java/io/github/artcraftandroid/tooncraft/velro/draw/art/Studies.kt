package io.github.artcraftandroid.tooncraft.velro.draw.art

import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * لوحات دراسة كما تعلّمها كتب الرسم: الشكل يُبنى على خطوات من خطوط إرشادية زرقاء فاتحة إلى الحبر ثم الألوان.
 * - العين والوجه والرأس: بناء Loomis (كرة، خط منتصف، خطوط الحاجب والأنف والذقن) — Drawing the Head and Hands ص 25–40.
 * - العيون والتعابير: Drawing Cartoons and Comics for Dummies ص 91–106.
 * - اليد الكرتونية بأربعة أصابع من شكل القفاز: Fun with a Pencil (Loomis)، ودليل Dummies للأيدي.
 * - أشكال الفم لمزامنة الكلام: مخارج الحروف الأساسية المستعملة في التحريك (Drawn to Life، فصل الحوار).
 * - المنظور بنقطتي تلاشٍ: Perspective Made Easy (Norling) ومثله في Dummies ص 229–240.
 * - دورة المشي إطاراً بإطار: The Animator's Survival Kit بمبادئه العامة كما لخصها دليل أدومي ص 22.
 *
 * الأرقام والمعاني بكلمات المكتبة، ولا نص منقول من الكتب.
 */
object Studies {
    private const val INK = Pen.INK
    const val GUIDE = 0x8FB8E0
    private const val SKIN = 0xF6D3B3

    val kinds = listOf("study_eye", "study_face", "study_head", "study_hand", "study_expressions", "study_mouths", "study_nose", "study_walk", "study_run",
        "study_perspective", "study_shapes", "study_circle", "study_square", "study_triangle", "study_line", "study_sheet")

    val arabic = mapOf(
        "study_eye" to "دراسة العين بخطوات", "study_face" to "دراسة الوجه بخطوات", "study_head" to "بناء الرأس (طريقة لوميس)", "study_hand" to "دراسة اليد الكرتونية",
        "study_expressions" to "ورقة تعابير أدومي", "study_mouths" to "أشكال الفم لمزامنة الكلام", "study_nose" to "أنواع الأنوف الكرتونية",
        "study_walk" to "دورة مشي أدومي إطاراً بإطار", "study_run" to "دورة ركض أدومي إطاراً بإطار", "study_perspective" to "منظور بنقطتي تلاشٍ",
        "study_shapes" to "الأشكال الأساسية", "study_circle" to "دائرة", "study_square" to "مربع", "study_triangle" to "مثلث", "study_line" to "خط", "study_sheet" to "ورقة شخصية أدومي (وضعيات)",
    )

    fun draw(p: Pen, kind: String, w: Float, h: Float, colour: Int?) {
        val c = Pt(w / 2f, h / 2f)
        val u = min(w, h * 1.78f) / 1000f
        when (kind) {
            "study_eye" -> p.named("العين") { for (step in 0..2) eye(p, w * (0.2f + 0.3f * step), c.y, 120f * u, step, colour ?: 0x6B4226) }
            "study_face", "study_head" -> p.named(if (kind == "study_face") "الوجه" else "الرأس") { for (step in 0..2) face(p, w * (0.2f + 0.3f * step), c.y + 10f * u, 110f * u, step, kind == "study_head") }
            "study_hand" -> p.named("اليد") { for (step in 0..2) hand(p, w * (0.2f + 0.3f * step), c.y + 20f * u, 1.25f * u, step) }
            "study_expressions" -> p.named("التعابير") {
                val list = listOf(
                    Triple(AdomiRig.Eyes.HAPPY, AdomiRig.Mouth.SMILE, AdomiRig.Brows.NORMAL), Triple(AdomiRig.Eyes.LAUGH, AdomiRig.Mouth.GRIN, AdomiRig.Brows.RAISED),
                    Triple(AdomiRig.Eyes.SAD, AdomiRig.Mouth.FROWN, AdomiRig.Brows.SAD), Triple(AdomiRig.Eyes.ANGRY, AdomiRig.Mouth.GRIT, AdomiRig.Brows.ANGRY),
                    Triple(AdomiRig.Eyes.WIDE, AdomiRig.Mouth.O, AdomiRig.Brows.RAISED), Triple(AdomiRig.Eyes.SLEEP, AdomiRig.Mouth.O, AdomiRig.Brows.NORMAL),
                    Triple(AdomiRig.Eyes.UP, AdomiRig.Mouth.FLAT, AdomiRig.Brows.RAISED), Triple(AdomiRig.Eyes.HAPPY, AdomiRig.Mouth.CHEW, AdomiRig.Brows.NORMAL),
                )
                for ((i, e) in list.withIndex()) {
                    val x = w * (0.14f + 0.24f * (i % 4)); val y = h * (if (i < 4) 0.3f else 0.76f)
                    AdomiRig.portrait(p, x, y, 0.62f * u, e.first, e.second, e.third, flushed = e.third == AdomiRig.Brows.ANGRY, tears = e.first == AdomiRig.Eyes.SAD)
                }
            }
            "study_mouths" -> p.named("مخارج الفم") { for (i in 0 until 8) mouth(p, w * (0.14f + 0.24f * (i % 4)), h * (if (i < 4) 0.3f else 0.74f), 1.1f * u, i) }
            "study_nose" -> p.named("الأنوف") { for (i in 0 until 4) nose(p, w * (0.14f + 0.24f * i), c.y, 1.3f * u, i) }
            "study_walk", "study_run" -> p.named(if (kind == "study_walk") "دورة المشي" else "دورة الركض") {
                val n = 8
                p.line(listOf(Pt(20f, h * 0.86f), Pt(w - 20f, h * 0.86f)), colour = GUIDE, wobble = 0f, structural = false)
                for (k in 0 until n) {
                    p.at(w * (0.07f + 0.123f * k), h * 0.86f, 0.4f * min(1f, h / 562f)) {
                        named("إطار ${k + 1}") { AdomiRig.render(this, AdomiRig.frame(if (kind == "study_walk") Pose.WALK else Pose.RUN, k / n.toFloat()).copy(extras = emptyList())) }
                    }
                }
            }
            "study_sheet" -> p.named("ورقة الشخصية") {
                val poses = listOf(Pose.STAND, Pose.WAVE, Pose.THINK, Pose.LAUGH, Pose.SAD)
                for ((k, ps) in poses.withIndex()) AdomiRig.draw(p, w * (0.12f + 0.19f * k), h * 0.95f, 0.62f * min(1f, h / 562f), ps)
            }
            "study_perspective" -> p.named("المنظور") { perspective(p, w, h, colour) }
            "study_shapes" -> p.named("الأشكال") {
                val cols = listOf(0xE0453A, 0xF5C842, 0x4F8FE0, 0x6CC24A, 0xB99BE6)
                circle(p, w * 0.12f, c.y, 70f * u, cols[0]); square(p, w * 0.31f, c.y, 70f * u, cols[1]); triangle(p, w * 0.5f, c.y, 80f * u, cols[2])
                Props.star(p, w * 0.69f, c.y, 80f * u, cols[3]); Props.heart(p, w * 0.88f, c.y + 60f * u, 1.6f * u, cols[4])
            }
            "study_circle" -> p.named("دائرة") { circle(p, c.x, c.y, 190f * u, colour ?: 0xE0453A) }
            "study_square" -> p.named("مربع") { square(p, c.x, c.y, 180f * u, colour ?: 0x4F8FE0) }
            "study_triangle" -> p.named("مثلث") { triangle(p, c.x, c.y + 20f * u, 220f * u, colour ?: 0xF5C842) }
            "study_line" -> p.named("خط") {
                p.line(Pen.bez(Pt(w * 0.12f, c.y + 60f), Pt(w * 0.35f, c.y - 160f), Pt(w * 0.62f, c.y + 180f), Pt(w * 0.88f, c.y - 40f), 40), colour = colour ?: INK, wobble = 0.4f)
            }
        }
    }

    // ─────────────── العين ───────────────

    /** عين أنمي على ثلاث خطوات: 0 خطوط إرشادية، 1 حبر بلا ألوان، 2 كاملة بالألوان واللمعات. */
    private fun eye(p: Pen, cx: Float, cy: Float, r: Float, step: Int, iris: Int) {
        val a = r; val b = r * 0.62f
        if (step == 0 || step == 1) {
            p.line(listOf(Pt(cx - a * 1.2f, cy), Pt(cx + a * 1.2f, cy)), colour = GUIDE, wobble = 0f, structural = false)
            p.line(listOf(Pt(cx, cy - b * 1.6f), Pt(cx, cy + b * 1.4f)), colour = GUIDE, wobble = 0f, structural = false)
            p.line(Pen.resample(p.ellipsePts(cx, cy + b * 0.08f, b * 0.86f, b * 0.86f), true, 3f), colour = GUIDE, closed = true, wobble = 0f, structural = false)
        }
        val upper = Pen.bez(Pt(cx - a, cy + b * 0.15f), Pt(cx - a * 0.55f, cy - b * 1.25f), Pt(cx + a * 0.6f, cy - b * 1.2f), Pt(cx + a, cy - b * 0.05f), 18)
        val lower = Pen.bez(Pt(cx + a, cy - b * 0.05f), Pt(cx + a * 0.55f, cy + b * 1.05f), Pt(cx - a * 0.5f, cy + b * 1.05f), Pt(cx - a, cy + b * 0.15f), 18)
        if (step == 0) { p.line(upper + lower.drop(1), colour = GUIDE, wobble = 0.2f, structural = false); return }
        val almond = upper + lower.drop(1).dropLast(1)
        p.shape(almond, fill = if (step == 2) 0xFFFFFF else null, smooth = false, wobble = 0.2f)
        val ir = b * 0.86f
        p.shape(p.ellipsePts(cx, cy + b * 0.08f, ir * 0.82f, ir, 0f, 28), fill = if (step == 2) iris else null, smooth = false, wobble = 0f)
        p.shape(p.ellipsePts(cx, cy + b * 0.16f, ir * 0.4f, ir * 0.48f, 0f, 20), fill = if (step == 2) 0x1E1414 else null, smooth = false, wobble = 0f)
        if (step == 2) {
            p.ellipse(cx - ir * 0.35f, cy - ir * 0.3f, ir * 0.24f, ir * 0.24f, fill = 0xFFFFFF, colour = 0xFFFFFF, wobble = 0f, n = 14)
            p.ellipse(cx + ir * 0.3f, cy + ir * 0.4f, ir * 0.11f, ir * 0.11f, fill = 0xFFFFFF, colour = 0xFFFFFF, wobble = 0f, n = 10)
        }
        // الجفن العلوي سميك، الرموش عند الطرف الخارجي، والحاجب
        p.line(upper.map { Pt(it.x, it.y - 3f) }, wobble = 0f)
        for (k in 0..2) { val q = upper[upper.size - 1 - k * 2]; p.line(listOf(q, q + Pt(14f + 4f * k, -10f - 6f * k)), wobble = 0f) }
        p.line(Pen.quad(Pt(cx - a * 0.95f, cy - b * 1.7f), Pt(cx, cy - b * 2.3f), Pt(cx + a * 0.95f, cy - b * 1.75f), 14), wobble = 0.2f)
    }

    // ─────────────── الوجه والرأس ───────────────

    private fun face(p: Pen, cx: Float, cy: Float, r: Float, step: Int, loomis: Boolean) {
        // كرة الرأس وخطوطها (لوميس): منتصف عمودي، خط الحاجب في منتصف الكرة، الأنف عند حافتها، والذقن بمسافة مماثلة
        val brow = cy; val noseY = cy + r * 0.55f; val chin = cy + r * 1.15f
        if (step <= 1) {
            p.line(Pen.resample(p.ellipsePts(cx, cy - r * 0.1f, r, r), true, 3f), colour = GUIDE, closed = true, wobble = 0f, structural = false)
            p.line(listOf(Pt(cx, cy - r * 1.2f), Pt(cx, chin + r * 0.1f)), colour = GUIDE, wobble = 0f, structural = false)
            for (y in listOf(brow, noseY, chin)) p.line(listOf(Pt(cx - r * 1.05f, y), Pt(cx + r * 1.05f, y)), colour = GUIDE, wobble = 0f, structural = false)
            if (loomis) p.line(Pen.resample(p.ellipsePts(cx + r * 0.55f, cy - r * 0.05f, r * 0.35f, r * 0.62f), true, 3f), colour = GUIDE, closed = true, wobble = 0f, structural = false)
            if (step == 0) return
        }
        val outline = Pen.bez(Pt(cx - r * 0.98f, cy - r * 0.2f), Pt(cx - r, cy + r * 0.85f), Pt(cx - r * 0.45f, chin), Pt(cx, chin), 14) +
            Pen.bez(Pt(cx, chin), Pt(cx + r * 0.45f, chin), Pt(cx + r, cy + r * 0.85f), Pt(cx + r * 0.98f, cy - r * 0.2f), 14).drop(1) +
            Pen.bez(Pt(cx + r * 0.98f, cy - r * 0.2f), Pt(cx + r * 0.95f, cy - r * 1.25f), Pt(cx - r * 0.95f, cy - r * 1.25f), Pt(cx - r * 0.98f, cy - r * 0.2f), 18).drop(1).dropLast(1)
        // الأذنان بين خط الحاجب والأنف
        for (side in listOf(-1f, 1f)) p.shape(p.ellipsePts(cx + side * r * 1.0f, (brow + noseY) / 2f, r * 0.16f, r * 0.3f, 0f, 14), fill = if (step == 2) SKIN else null, smooth = false, wobble = 0.2f)
        p.shape(outline, fill = if (step == 2) SKIN else null, smooth = false, wobble = 0.3f)
        // الشعر: قبعة فوق خط الشعر
        val hair = Pen.bez(Pt(cx - r * 1.02f, cy - r * 0.15f), Pt(cx - r * 1.2f, cy - r * 1.5f), Pt(cx + r * 1.2f, cy - r * 1.5f), Pt(cx + r * 1.02f, cy - r * 0.15f), 20) +
            listOf(Pt(cx + r * 0.8f, cy - r * 0.55f), Pt(cx + r * 0.3f, cy - r * 0.4f), Pt(cx - r * 0.1f, cy - r * 0.62f), Pt(cx - r * 0.5f, cy - r * 0.42f), Pt(cx - r * 0.85f, cy - r * 0.6f))
        p.shape(hair, fill = if (step == 2) 0x4A3226 else null, smooth = true, wobble = 0.3f)
        if (step == 2) Characters.face(p, cx, brow + r * 0.18f, r * 0.95f, Mood.HAPPY)
        else {
            for (side in listOf(-1f, 1f)) p.shape(p.ellipsePts(cx + side * r * 0.4f, brow + r * 0.2f, r * 0.17f, r * 0.24f, 0f, 16), smooth = false, wobble = 0f)
            p.line(Pen.quad(Pt(cx - r * 0.25f, cy + r * 0.78f), Pt(cx, cy + r * 0.92f), Pt(cx + r * 0.25f, cy + r * 0.78f), 10), wobble = 0f, structural = false)
        }
        p.line(listOf(Pt(cx - r * 0.06f, noseY - r * 0.1f), Pt(cx + r * 0.06f, noseY)), wobble = 0f, structural = false)
    }

    // ─────────────── اليد ───────────────

    /** يد كرتونية بأربعة أصابع: من القفاز (كف وإبهام) إلى الأصابع ثم التلوين. */
    private fun hand(p: Pen, cx: Float, cy: Float, s: Float, step: Int) = p.at(cx, cy, s) {
        if (step == 0) {
            line(Pen.resample(ellipsePts(0f, 20f, 62f, 70f), true, 3f), colour = GUIDE, closed = true, wobble = 0f, structural = false)
            line(Pen.resample(ellipsePts(-74f, 30f, 22f, 44f, -0.6f), true, 3f), colour = GUIDE, closed = true, wobble = 0f, structural = false)
            line(listOf(Pt(-60f, -40f), Pt(-50f, -150f), Pt(60f, -150f), Pt(64f, -40f)), colour = GUIDE, wobble = 0f, structural = false)
            return@at
        }
        val fill = if (step == 2) SKIN else null
        // الأصابع الأربعة (أطوالها مختلفة، الوسطى الأطول)، ثم الكف والإبهام فوقها
        val lens = listOf(100f, 122f, 116f, 92f)
        for (i in 0..3) {
            val x = -45f + 30f * i
            shape(AdomiRig.capsule(listOf(Pt(x, 0f), Pt(x + (i - 1.5f) * 4f, -lens[i])), 30f, 28f), fill = fill, smooth = false, wobble = 0.3f)
        }
        shape(ellipsePts(0f, 20f, 64f, 66f, 0f, 30), fill = fill, smooth = false, wobble = 0.3f)
        shape(AdomiRig.capsule(listOf(Pt(-40f, 40f), Pt(-82f, 10f), Pt(-96f, -30f)), 32f, 28f), fill = fill, smooth = false, wobble = 0.3f)
        line(Pen.quad(Pt(-30f, 40f), Pt(0f, 60f), Pt(36f, 30f), 10), wobble = 0f, structural = false)
        if (step == 2) for (i in 0..3) { val x = -45f + 30f * i; val top = -lens[i] + 18f; line(Pen.quad(Pt(x - 7f, top), Pt(x, top - 6f), Pt(x + 7f, top), 6), colour = 0xE8B8A0, wobble = 0f, structural = false) }
    }

    // ─────────────── الفم والأنف ───────────────

    /** أشكال الفم الأساسية لمزامنة الكلام: سكون، م/ب/پ، آ، إي، أو، و، ف/ڤ، ل/ث. */
    private fun mouth(p: Pen, cx: Float, cy: Float, s: Float, i: Int) = p.at(cx, cy, s) {
        val lip = 0xC75A6A; val dark = 0x5A1E28; val tongue = 0xE86A7A
        line(Pen.resample(ellipsePts(0f, 0f, 90f, 70f), true, 4f), colour = GUIDE, closed = true, wobble = 0f, structural = false)
        when (i) {
            0 -> line(Pen.quad(Pt(-50f, 0f), Pt(0f, 10f), Pt(50f, 0f), 12), wobble = 0.2f)
            1 -> { shape(Pen.quad(Pt(-48f, 0f), Pt(0f, -22f), Pt(48f, 0f), 12) + Pen.quad(Pt(48f, 0f), Pt(0f, 22f), Pt(-48f, 0f), 12).drop(1).dropLast(1), fill = lip, smooth = false, wobble = 0.2f); line(listOf(Pt(-46f, 0f), Pt(46f, 0f)), wobble = 0f) }
            2 -> { shape(Pen.quad(Pt(-56f, -10f), Pt(0f, -30f), Pt(56f, -10f), 12) + Pen.quad(Pt(56f, -10f), Pt(0f, 70f), Pt(-56f, -10f), 14).drop(1).dropLast(1), fill = dark, smooth = false, wobble = 0.2f)
                shape(Pen.quad(Pt(-30f, 22f), Pt(0f, 6f), Pt(30f, 22f), 8) + Pen.quad(Pt(30f, 22f), Pt(0f, 40f), Pt(-30f, 22f), 8).drop(1).dropLast(1), fill = tongue, smooth = false, wobble = 0f) }
            3 -> { shape(Pen.quad(Pt(-64f, -6f), Pt(0f, -20f), Pt(64f, -6f), 12) + Pen.quad(Pt(64f, -6f), Pt(0f, 30f), Pt(-64f, -6f), 12).drop(1).dropLast(1), fill = dark, smooth = false, wobble = 0.2f)
                shape(listOf(Pt(-52f, -8f), Pt(52f, -8f), Pt(44f, 4f), Pt(-44f, 4f)), fill = 0xFFFFFF, smooth = false, wobble = 0f) }
            4 -> { shape(ellipsePts(0f, 6f, 30f, 40f, 0f, 22), fill = dark, smooth = false, wobble = 0.2f); shape(ellipsePts(0f, 26f, 16f, 10f, 0f, 12), fill = tongue, smooth = false, wobble = 0f) }
            5 -> shape(ellipsePts(0f, 4f, 16f, 18f, 0f, 16), fill = dark, smooth = false, wobble = 0.2f)
            6 -> { shape(Pen.quad(Pt(-48f, -4f), Pt(0f, -18f), Pt(48f, -4f), 12) + Pen.quad(Pt(48f, -4f), Pt(0f, 18f), Pt(-48f, -4f), 12).drop(1).dropLast(1), fill = dark, smooth = false, wobble = 0.2f)
                shape(listOf(Pt(-40f, -6f), Pt(40f, -6f), Pt(36f, 4f), Pt(-36f, 4f)), fill = 0xFFFFFF, smooth = false, wobble = 0f)
                line(Pen.quad(Pt(-44f, 8f), Pt(0f, 20f), Pt(44f, 8f), 10), colour = lip, wobble = 0f) }
            else -> { shape(Pen.quad(Pt(-50f, -6f), Pt(0f, -24f), Pt(50f, -6f), 12) + Pen.quad(Pt(50f, -6f), Pt(0f, 40f), Pt(-50f, -6f), 12).drop(1).dropLast(1), fill = dark, smooth = false, wobble = 0.2f)
                shape(Pen.quad(Pt(-16f, -6f), Pt(0f, -26f), Pt(16f, -6f), 8) + Pen.quad(Pt(16f, -6f), Pt(0f, 2f), Pt(-16f, -6f), 6).drop(1).dropLast(1), fill = tongue, smooth = false, wobble = 0f) }
        }
    }

    private fun nose(p: Pen, cx: Float, cy: Float, s: Float, i: Int) = p.at(cx, cy, s) {
        line(Pen.resample(ellipsePts(0f, 0f, 80f, 80f), true, 4f), colour = GUIDE, closed = true, wobble = 0f, structural = false)
        when (i) {
            0 -> shape(ellipsePts(0f, 0f, 24f, 20f, 0f, 20), fill = 0xF2B9A0, smooth = false, wobble = 0.2f)
            1 -> line(List(26) { k -> val t = k / 25f; val a = -0.6f + 5.2f * t; val r = 30f - 12f * t; Pt(r * cos(a) * 1.1f - 8f * t, r * sin(a)) }, wobble = 0.2f)
            2 -> line(listOf(Pt(0f, -50f), Pt(24f, 18f), Pt(-4f, 22f)), wobble = 0.2f, smooth = false)
            else -> line(Pen.bez(Pt(-6f, -50f), Pt(-10f, 0f), Pt(40f, 30f), Pt(-14f, 26f), 16), wobble = 0.2f)
        }
    }

    // ─────────────── الأشكال والمنظور ───────────────

    private fun circle(p: Pen, cx: Float, cy: Float, r: Float, colour: Int) = p.ellipse(cx, cy, r, r, fill = colour, wobble = 0.3f, n = 48)
    private fun square(p: Pen, cx: Float, cy: Float, r: Float, colour: Int) = p.shape(listOf(Pt(cx - r, cy - r), Pt(cx + r, cy - r), Pt(cx + r, cy + r), Pt(cx - r, cy + r)), fill = colour, smooth = false, wobble = 0.3f)
    private fun triangle(p: Pen, cx: Float, cy: Float, r: Float, colour: Int) = p.shape(listOf(Pt(cx, cy - r), Pt(cx + r * 1.05f, cy + r * 0.75f), Pt(cx - r * 1.05f, cy + r * 0.75f)), fill = colour, smooth = false, wobble = 0.3f)

    /** صندوقان بمنظور نقطتي تلاشٍ: خط الأفق، النقطتان، خطوط الإسقاط بالأزرق، ثم الأوجه بثلاث درجات للضوء. */
    private fun perspective(p: Pen, w: Float, h: Float, colour: Int?) {
        val hz = h * 0.38f
        val vl = Pt(w * 0.02f, hz); val vr = Pt(w * 0.98f, hz)
        p.line(listOf(Pt(0f, hz), Pt(w, hz)), colour = GUIDE, wobble = 0f, structural = false)
        val base = colour ?: 0xE0A060
        // صندوق تحت الأفق (يظهر سطحه العلوي) وصندوق أصغر بعيد
        for ((x0, top, bottom) in listOf(Triple(w * 0.4f, h * 0.52f, h * 0.9f), Triple(w * 0.76f, h * 0.48f, h * 0.68f))) {
            val nearTop = Pt(x0, top); val nearBot = Pt(x0, bottom)
            fun toward(a: Pt, vp: Pt, k: Float) = a + (vp - a) * k
            val lt = toward(nearTop, vl, 0.28f); val lb = toward(nearBot, vl, 0.28f)
            val rt = toward(nearTop, vr, 0.22f); val rb = toward(nearBot, vr, 0.22f)
            // خطوط الإسقاط: كل حافة يسارية تذهب إلى النقطة اليسرى، وكل يمينية إلى اليمنى
            for (q in listOf(lt, lb)) p.line(listOf(q, vl), colour = GUIDE, wobble = 0f, structural = false, smooth = false)
            for (q in listOf(rt, rb)) p.line(listOf(q, vr), colour = GUIDE, wobble = 0f, structural = false, smooth = false)
            // السطح العلوي: تقاطع الخطين من lt نحو vr ومن rt نحو vl
            val back = intersect(lt, vr, rt, vl) ?: Pt(x0, top - 20f)
            val face = top > hz
            p.shape(listOf(nearTop, lt, lb, nearBot), fill = Palettes.shade(base, 0.85f), smooth = false, wobble = 0.1f)
            p.shape(listOf(nearTop, nearBot, rb, rt), fill = base, smooth = false, wobble = 0.1f)
            if (face) p.shape(listOf(nearTop, lt, back, rt), fill = Palettes.mix(base, 0xFFFFFF, 0.35f), smooth = false, wobble = 0.1f)
            else {
                val backB = intersect(lb, vr, rb, vl) ?: Pt(x0, bottom + 20f)
                p.line(listOf(lb, backB, rb), colour = GUIDE, wobble = 0f, structural = false, smooth = false)
            }
        }
        p.ellipse(vl.x, hz, 6f, 6f, fill = 0xE0453A, colour = 0xE0453A, wobble = 0f, n = 10)
        p.ellipse(vr.x, hz, 6f, 6f, fill = 0xE0453A, colour = 0xE0453A, wobble = 0f, n = 10)
    }

    private fun intersect(a: Pt, b: Pt, c: Pt, d: Pt): Pt? {
        val r = b - a; val s = d - c
        val den = r.x * s.y - r.y * s.x
        if (kotlin.math.abs(den) < 1e-4f) return null
        val t = ((c.x - a.x) * s.y - (c.y - a.y) * s.x) / den
        return a + r * t
    }
}
