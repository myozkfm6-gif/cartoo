package io.github.artcraftandroid.tooncraft.velro.draw.art

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** وضعية الشخصية: ماذا تفعل في الصورة. كل وضعية لها شكل جسم وتعبير وأدوات (كرسي، سرير، ساندويش...). */
enum class Pose(val ar: String) {
    STAND("واقف وذراعاه متقاطعتان"), WAVE("يلوّح ويسلّم"), SIT("قاعد على كرسي"), SLEEP("نايم بالسرير"), EAT("ياكل"),
    DANCE("يرقص"), SAD("حزين"), RUN("يركض"), WALK("يمشي"), JUMP("يقفز"), READ("يقرأ كتاب"), THINK("يفكر"),
    LAUGH("يضحك"), ANGRY("معصّب"), SURPRISED("متفاجئ"), SING("يغني"), DRAW("يرسم"),
}

/**
 * هيكل أدومي القابل للتحريك. الجسم يُبنى من مفاصل (ورك، كتفان، مرفقان، يدان، ركبتان، كاحلان) تُحسب بحركية
 * عكسية بسيطة (عظمتان لكل طرف): نعطي مكان اليد أو القدم ويُحسب المرفق أو الركبة. هكذا ترسم الوضعية نفسها
 * بأي إطار من التحريك، وتبقى النسب ثابتة كما في الصورة المرجعية:
 * رأس عريض جداً (أعرض من طوله) مائل قليلاً، شعر حلقات كالخربشة، جسم نحيف مائل، ساقان طويلتان ببنطال أبيض.
 *
 * الإحداثيات المحلية: الأصل بين القدمين على الأرض، والأعلى سالب. الطول الكلي مع الشعر نحو 500 وحدة.
 * أساليب من الكتب: بناء الجسم من أشكال بسيطة ومفاصل (Loomis, Fun with a Pencil ص 20–40)،
 * خط فعل مائل يعطي الحياة للوضعية (Stanchfield, Drawn to Life، فصل Line of action)، والمبالغة في الوضعية
 * والتعبير للكوميديا (Drawing Cartoons for Dummies، فصل التعابير).
 */
object AdomiRig {
    private const val INK = Pen.INK
    private const val UPPER = 58f
    private const val FORE = 56f
    private const val THIGH = 80f
    private const val SHIN = 76f
    private val SKIN get() = Characters.ADOMI_SKIN
    private val SHIRT get() = Characters.ADOMI_SHIRT
    private val PANTS get() = Characters.ADOMI_PANTS
    private val SHOES get() = Characters.ADOMI_SHOES
    private val MOUTH get() = Characters.ADOMI_MOUTH

    enum class Eyes { HAPPY, OPEN, SLEEP, SAD, WIDE, LAUGH, ANGRY, UP, DOWN }
    enum class Mouth { SMILE, GRIN, FROWN, O, CHEW, OPEN, FLAT, SING, GRIT }
    enum class Brows { NORMAL, RAISED, SAD, ANGRY }
    enum class Extra { ZZZ, NOTES, TEARS, STEAM, QUESTION, SPEED, SPARKLE, WAVE_MARKS, SHOCK, RAIN_CLOUD, SHADOW, DUST, JOY_TEARS }
    enum class Prop { CHAIR, BED, TABLE, SANDWICH, BOOK, MIC, EASEL }

    /** وضعية في لحظة واحدة. اليدان والقدمان بإحداثيات محلية؛ [elbowL]... تثبّت المفصل يدوياً بدل الحساب. */
    data class Frame(
        val hip: Pt = Pt(4f, -160f),
        val lean: Float = 0.10f,
        val headTilt: Float = 0f,
        val handL: Pt, val handR: Pt,
        val bendL: Float = -1f, val bendR: Float = 1f,
        val elbowL: Pt? = null, val elbowR: Pt? = null,
        val footL: Pt = Pt(-34f, -14f), val footR: Pt = Pt(32f, -14f),
        val kneeL: Float = 1f, val kneeR: Float = 1f,
        val armLFront: Boolean = true, val armRFront: Boolean = true,
        val eyes: Eyes = Eyes.HAPPY, val mouth: Mouth = Mouth.SMILE, val brows: Brows = Brows.NORMAL,
        val fists: Boolean = false,
        val extras: List<Extra> = emptyList(),
        val props: List<Prop> = emptyList(),
        val phase: Float = 0f,
        /** دوران الجسم كله (النوم: مستلقٍ) حول [pivot]، ثم إزاحة. */
        val rotate: Float = 0f, val shift: Pt = Pt(0f, 0f),
        val flushed: Boolean = false,
    )

    // ─────────────── الوضعيات ───────────────

    private fun rotv(v: Pt, a: Float) = Pt(v.x * cos(a) - v.y * sin(a), v.x * sin(a) + v.y * cos(a))
    private fun shoulderL(hip: Pt, lean: Float) = hip + rotv(Pt(-48f, -122f), lean)
    private fun shoulderR(hip: Pt, lean: Float) = hip + rotv(Pt(50f, -124f), lean)
    private fun neck(hip: Pt, lean: Float) = hip + rotv(Pt(4f, -132f), lean)

    /** مركز الفم بالإحداثيات المحلية (لليد التي تأكل والميكروفون). */
    fun mouthAt(f: Frame): Pt { val n = neck(f.hip, f.lean); return n + rotv(Pt(-22f, -38f), f.lean + f.headTilt - 0.07f) }

    /** الوضعية [pose] عند الطور [t] من دورة التحريك (0 ≤ t < 1). الصورة الثابتة تأخذ t = 0. */
    fun frame(pose: Pose, t: Float = 0f, mood: Mood = Mood.HAPPY): Frame {
        val tau = 2f * PI.toFloat()
        val s = sin(tau * t); val c = cos(tau * t)
        val stand = Pt(4f, -160f)
        fun hang(hip: Pt, lean: Float, dxL: Float = -6f, dxR: Float = 8f) = shoulderL(hip, lean) + Pt(dxL, UPPER + FORE - 8f) to shoulderR(hip, lean) + Pt(dxR, UPPER + FORE - 8f)
        val f = when (pose) {
            Pose.STAND -> {
                // الذراعان متقاطعتان على الصدر كما في الصورة المرجعية: الساعدان أفقيان فوق بعض
                fun at(x: Float, y: Float) = stand + rotv(Pt(x, y), 0.10f)
                Frame(handL = at(42f, -86f), handR = at(-42f, -96f), elbowL = at(-62f, -66f), elbowR = at(64f, -74f))
            }
            Pose.WAVE -> {
                val lean = 0.04f
                val sr = shoulderR(stand, lean)
                Frame(lean = lean, headTilt = -0.06f, handL = hang(stand, lean).first, bendL = 1f, handR = sr + Pt(92f + 10f * s, -50f - 16f * s), bendR = 1f,
                    mouth = Mouth.GRIN, extras = listOf(Extra.WAVE_MARKS), phase = t)
            }
            Pose.SIT, Pose.READ, Pose.EAT -> {
                val hip = Pt(40f, -96f)
                val lean = 0.02f
                val base = Frame(hip = hip, lean = lean, footL = Pt(-44f, -14f), footR = Pt(-14f, -12f), kneeL = 1f, kneeR = 1f,
                    handL = Pt(-30f, -112f), handR = Pt(-4f, -108f), props = listOf(Prop.CHAIR))
                when (pose) {
                    Pose.READ -> base.copy(handL = Pt(-38f, -190f), handR = Pt(6f, -186f), bendL = -1f, bendR = 1f, eyes = Eyes.DOWN, mouth = Mouth.SMILE, headTilt = 0.12f,
                        props = listOf(Prop.CHAIR, Prop.BOOK))
                    Pose.EAT -> {
                        val m = mouthAt(base)
                        val k = (0.5f - 0.5f * c)          // 0 عند الصحن، 1 عند الفم
                        val plate = Pt(-70f, -150f)
                        val hand = Pt(plate.x + (m.x - 30f - plate.x) * k, plate.y + (m.y + 14f - plate.y) * k)
                        base.copy(handL = hand, bendL = 1f, handR = Pt(-24f, -150f), bendR = 1f, mouth = if (k > 0.6f) (if ((t * 6f).toInt() % 2 == 0) Mouth.OPEN else Mouth.CHEW) else Mouth.CHEW,
                            props = listOf(Prop.CHAIR, Prop.TABLE, Prop.SANDWICH), phase = k)
                    }
                    else -> base
                }
            }
            Pose.SLEEP -> {
                val breath = 3f * s
                Frame(hip = Pt(4f, -160f), lean = 0f, handL = Pt(-30f, -48f + breath), handR = Pt(34f, -50f + breath), bendL = 1f, bendR = -1f,
                    footL = Pt(-22f, -4f), footR = Pt(26f, -4f), eyes = Eyes.SLEEP, mouth = Mouth.O, brows = Brows.NORMAL,
                    extras = listOf(Extra.ZZZ), props = listOf(Prop.BED), phase = t, rotate = -PI.toFloat() / 2f + 0.16f)
            }
            Pose.DANCE -> {
                val lean = 0.2f * s
                val hip = Pt(4f + 10f * s, -160f + 8f * abs(c))
                val up = s >= 0f
                val sl = shoulderL(hip, lean); val sr = shoulderR(hip, lean)
                Frame(hip = hip, lean = lean, headTilt = -0.1f * s,
                    handL = if (up) sl + Pt(-70f, -40f) else sl + Pt(-30f, -100f), handR = if (up) sr + Pt(30f, -104f) else sr + Pt(74f, -30f), bendL = -1f, bendR = 1f,
                    footL = if (up) Pt(-30f, -14f) else Pt(-56f, -64f), footR = if (up) Pt(62f, -60f) else Pt(30f, -14f), kneeL = 1f, kneeR = -1f,
                    mouth = Mouth.GRIN, extras = listOf(Extra.NOTES), phase = t)
            }
            Pose.SAD -> {
                val hip = Pt(4f, -154f)
                val lean = -0.08f
                val (hl, hr) = hang(hip, lean, 4f, -2f)
                Frame(hip = hip, lean = lean, headTilt = 0.22f, handL = hl, handR = hr, bendL = 1f, bendR = -1f,
                    eyes = Eyes.SAD, mouth = Mouth.FROWN, brows = Brows.SAD, extras = listOf(Extra.TEARS, Extra.RAIN_CLOUD), phase = t)
            }
            Pose.RUN, Pose.WALK -> {
                val run = pose == Pose.RUN
                val lean = if (run) -0.26f else -0.06f
                val stride = if (run) 62f else 40f
                val lift = if (run) 40f else 18f
                val hip = Pt(4f, (if (run) -150f else -158f) - (if (run) 10f else 5f) * abs(s))
                val sl = shoulderL(hip, lean); val sr = shoulderR(hip, lean)
                fun foot(ph: Float): Pt { val x = -stride * sin(ph); val y = -14f - max(0f, cos(ph)) * lift; return Pt(hip.x + x, y) }
                val ph = tau * t
                Frame(hip = hip, lean = lean, headTilt = if (run) 0.1f else 0f,
                    handL = sl + Pt(stride * 0.6f * sin(ph), if (run) 70f else 100f), handR = sr + Pt(-stride * 0.6f * sin(ph), if (run) 70f else 100f), bendL = 1f, bendR = 1f,
                    footL = foot(ph), footR = foot(ph + PI.toFloat()), kneeL = 1f, kneeR = 1f, armLFront = sin(ph) < 0f, armRFront = sin(ph) >= 0f,
                    mouth = if (run) Mouth.OPEN else Mouth.SMILE, eyes = if (run) Eyes.OPEN else Eyes.HAPPY,
                    extras = if (run) listOf(Extra.SPEED, Extra.DUST) else emptyList(), phase = t)
            }
            Pose.JUMP -> {
                // 0 وقوف، 0.15 انحناء، 0.5 القمة، 0.85 هبوط
                val air = sin(PI.toFloat() * ((t - 0.15f) / 0.7f).coerceIn(0f, 1f))
                val crouch = if (t < 0.15f) t / 0.15f else if (t > 0.85f) (1f - t) / 0.15f else 0f
                val liftY = 120f * air
                val hip = Pt(4f, -160f + 34f * crouch - liftY)
                val sl = shoulderL(hip, 0.05f); val sr = shoulderR(hip, 0.05f)
                Frame(hip = hip, lean = 0.05f,
                    handL = if (air > 0.2f) sl + Pt(-92f, -50f) else sl + Pt(-10f, 90f), handR = if (air > 0.2f) sr + Pt(92f, -54f) else sr + Pt(12f, 90f), bendL = -1f, bendR = 1f,
                    footL = Pt(-30f, -14f - liftY + (if (air > 0.2f) 30f else 0f)), footR = Pt(32f, -14f - liftY + (if (air > 0.2f) 34f else 0f)), kneeL = 1f, kneeR = 1f,
                    mouth = if (air > 0.2f) Mouth.GRIN else Mouth.SMILE, eyes = Eyes.HAPPY, extras = listOf(Extra.SHADOW, Extra.SPARKLE), phase = air)
            }
            Pose.THINK -> {
                val m = mouthAt(Frame(handL = Pt(0f, 0f), handR = Pt(0f, 0f)))
                Frame(lean = 0.06f, headTilt = -0.08f, handL = m + Pt(-4f, 34f), bendL = 1f, handR = Pt(-10f, -206f), bendR = 1f, elbowL = Pt(-30f, -214f),
                    eyes = Eyes.UP, mouth = Mouth.FLAT, brows = Brows.RAISED, extras = listOf(Extra.QUESTION), phase = t)
            }
            Pose.LAUGH -> {
                val hip = Pt(4f, -160f + 4f * abs(s))
                Frame(hip = hip, lean = -0.12f + 0.05f * s, headTilt = -0.12f, handL = Pt(-30f, -186f), handR = Pt(30f, -180f), bendL = -1f, bendR = 1f,
                    eyes = Eyes.LAUGH, mouth = Mouth.GRIN, extras = listOf(Extra.JOY_TEARS, Extra.SHOCK), phase = t)
            }
            Pose.ANGRY -> {
                val (hl, hr) = hang(stand, 0.02f, -14f, 16f)
                Frame(lean = 0.02f, handL = hl + Pt(0f, -10f), handR = hr + Pt(0f, -10f), bendL = 1f, bendR = -1f, fists = true,
                    eyes = Eyes.ANGRY, mouth = Mouth.GRIT, brows = Brows.ANGRY, extras = listOf(Extra.STEAM), phase = t, flushed = true)
            }
            Pose.SURPRISED -> {
                val sl = shoulderL(stand, -0.04f); val sr = shoulderR(stand, -0.04f)
                Frame(lean = -0.04f, headTilt = 0.02f, handL = sl + Pt(-84f, -40f), handR = sr + Pt(84f, -44f), bendL = -1f, bendR = 1f,
                    eyes = Eyes.WIDE, mouth = Mouth.O, brows = Brows.RAISED, extras = listOf(Extra.SHOCK), phase = t)
            }
            Pose.SING -> {
                val base = Frame(lean = 0.08f + 0.06f * s, headTilt = -0.12f, handL = Pt(0f, 0f), handR = Pt(0f, 0f))
                val m = mouthAt(base)
                base.copy(handL = m + Pt(-6f, 46f), bendL = 1f, handR = shoulderR(base.hip, base.lean) + Pt(70f, -40f + 10f * s), bendR = 1f,
                    eyes = Eyes.HAPPY, mouth = Mouth.SING, extras = listOf(Extra.NOTES), props = listOf(Prop.MIC), phase = t)
            }
            Pose.DRAW -> Frame(lean = -0.06f, headTilt = 0.04f, handL = Pt(-92f + 8f * s, -230f + 10f * c), bendL = -1f, handR = Pt(30f, -190f), bendR = 1f,
                eyes = Eyes.OPEN, mouth = Mouth.SMILE, props = listOf(Prop.EASEL), phase = t)
        }
        // التعبير يتبع المزاج المطلوب في الوضعيات المحايدة
        val neutral = pose in setOf(Pose.STAND, Pose.WAVE, Pose.SIT, Pose.WALK, Pose.READ, Pose.DRAW)
        return if (!neutral) f else when (mood) {
            Mood.SAD -> f.copy(eyes = Eyes.SAD, mouth = Mouth.FROWN, brows = Brows.SAD)
            Mood.ANGRY -> f.copy(eyes = Eyes.ANGRY, mouth = Mouth.GRIT, brows = Brows.ANGRY, flushed = true)
            Mood.SURPRISED -> f.copy(eyes = Eyes.WIDE, mouth = Mouth.O, brows = Brows.RAISED)
            Mood.CALM -> f.copy(eyes = Eyes.HAPPY, mouth = Mouth.FLAT)
            Mood.HAPPY -> f
        }
    }

    // ─────────────── الرسم ───────────────

    /** يرسم أدومي بالوضعية [pose] في المكان ([x],[y]) (منتصف القدمين على الأرض) وبالمقياس [s]. */
    fun draw(p: Pen, x: Float, y: Float, s: Float, pose: Pose = Pose.STAND, mood: Mood = Mood.HAPPY, flip: Boolean = false, t: Float = 0f, still: Boolean = true) =
        p.at(x, y, s * 0.74f, flip) { named("أدومي - ${pose.ar}") { render(this, frame(pose, if (still) stillPhase(pose) else t, mood)) } }

    /** اللحظة الأوضح لكل وضعية في الصورة الثابتة (القفزة في القمة، الأكل واليد عند الفم...). */
    fun stillPhase(pose: Pose): Float = when (pose) { Pose.JUMP -> 0.5f; Pose.EAT -> 0.5f; Pose.WALK, Pose.RUN -> 0.25f; else -> 0f }

    /** ارتفاع أدومي بالوضعية مع العلامات (للتحجيم في المشهد)، بوحدات المكتبة عند المقياس 1. */
    fun heightOf(pose: Pose): Float = when (pose) { Pose.SAD -> 470f; Pose.JUMP -> 500f; Pose.SLEEP -> 300f; else -> 410f }

    /** رأس أدومي وحده بتعبير محدد (لورقة التعابير وورقة مخارج الفم)، مركزه ([x],[y]). */
    fun portrait(p: Pen, x: Float, y: Float, s: Float, eyes: Eyes, mouth: Mouth, brows: Brows = Brows.NORMAL, flushed: Boolean = false, tears: Boolean = false) =
        p.at(x, y, s, false) {
            named("أدومي - تعبير") {
                val f = Frame(handL = Pt(0f, 0f), handR = Pt(0f, 0f), eyes = eyes, mouth = mouth, brows = brows, flushed = flushed)
                val g = G(f)
                head(this, g, Pt(0f, 75f), -0.07f, f)
                if (tears) tears(this, g, Pt(0f, 75f), -0.07f, 0.3f)
            }
        }

    private class G(val f: Frame) {
        // دوران الجسم كله حول نقطة الورك (النوم)، ثم إزاحة ليستلقي على السرير
        private val pivot = Pt(0f, -150f)
        fun g(p: Pt): Pt = if (f.rotate == 0f) p + f.shift else pivot + rotv(p - pivot, f.rotate) + f.shift
        fun gs(l: List<Pt>) = l.map { g(it) }
    }

    fun render(p: Pen, f0: Frame) {
        // النوم: الجسم مستلقٍ؛ نزيحه ليكون فوق الفراش
        val f = if (f0.rotate != 0f) f0.copy(shift = Pt(10f, 150f - 132f)) else f0
        val g = G(f)
        val hip = f.hip; val lean = f.lean
        val sl = shoulderL(hip, lean); val sr = shoulderR(hip, lean); val nk = neck(hip, lean)
        val headA = lean + f.headTilt - 0.07f

        // الأدوات خلف الجسم
        if (Prop.BED in f.props) bed(p, true)
        if (Prop.CHAIR in f.props) chair(p, hip)
        if (Prop.EASEL in f.props) easel(p)
        if (Extra.SHADOW in f.extras) p.ellipse(4f, -4f, 70f - 30f * f.phase, 12f - 4f * f.phase, fill = 0x8C8C8C, colour = 0x8C8C8C, wobble = 0f, n = 20)
        if (Extra.RAIN_CLOUD in f.extras) rainCloud(p, nk + Pt(10f, -300f), f.phase)

        // الساقان والحذاء
        for (left in listOf(false, true)) {
            val h = hip + rotv(Pt(if (left) -22f else 26f, 0f), lean)
            val foot = if (left) f.footL else f.footR
            val knee = ik(h, foot, THIGH, SHIN, if (left) f.kneeL else f.kneeR)
            val cuff = foot + (knee - foot) * (8f / SHIN)
            p.shape(g.gs(capsule(listOf(h, knee, cuff), 50f, 40f, capEnd = false)), fill = PANTS, smooth = false, wobble = 0.3f)
            val dir = atan2(foot.y - knee.y, foot.x - knee.x)
            val toe = foot + rotv(Pt(-26f, 0f), dir - PI.toFloat() / 2f)
            p.shape(g.gs(shoe(foot, toe)), fill = SHOES, smooth = false, wobble = 0.3f)
        }
        // الأذرع الخلفية
        if (!f.armLFront) arm(p, g, sl, f.handL, f.elbowL, f.bendL, f)
        if (!f.armRFront) arm(p, g, sr, f.handR, f.elbowR, f.bendR, f)
        // الجسم: قميص عنابي، ثم فتحة الرقبة
        val torso = listOf(Pt(-40f, -136f), Pt(-56f, -118f), Pt(-56f, -60f), Pt(-50f, 8f), Pt(54f, 8f), Pt(58f, -60f), Pt(58f, -120f), Pt(42f, -138f)).map { hip + rotv(it, lean) }
        p.shape(g.gs(torso), fill = SHIRT, wobble = 0.3f)
        p.line(g.gs(listOf(Pt(-4f, -30f), Pt(14f, -26f)).map { hip + rotv(it, lean) }), structural = false, wobble = 0f)
        p.shape(g.gs(Pen.quad(nk + rotv(Pt(-22f, -4f), lean), nk + rotv(Pt(0f, 30f), lean), nk + rotv(Pt(24f, -6f), lean), 10)), fill = SKIN, smooth = false, wobble = 0f)
        // الأذرع الأمامية (الأيسر ثم الأيمن فوقه: الذراعان المتقاطعتان)
        if (f.armRFront && f.armLFront && f.elbowL != null && f.elbowR != null) {
            arm(p, g, sr, f.handR, f.elbowR, f.bendR, f); arm(p, g, sl, f.handL, f.elbowL, f.bendL, f)
        } else {
            if (f.armLFront) arm(p, g, sl, f.handL, f.elbowL, f.bendL, f)
            if (f.armRFront) arm(p, g, sr, f.handR, f.elbowR, f.bendR, f)
        }
        // الرأس. في النوم يبقى قائماً مائلاً على الوسادة والوجه للمشاهد (كما في الرسوم الكرتونية)، والجسم تحت البطانية
        val lying = f.rotate != 0f
        val hg = if (lying) G(f.copy(rotate = 0f, shift = Pt(0f, 0f))) else g
        val hn = if (lying) Pt(-150f, -146f) else nk
        val ha = if (lying) -0.34f else headA
        head(p, hg, hn, ha, f)
        // أدوات أمام الجسم
        if (Prop.BOOK in f.props) book(p, g, f.handL, f.handR)
        if (Prop.SANDWICH in f.props) sandwich(p, g, f.handL)
        if (Prop.MIC in f.props) mic(p, g, f.handL)
        if (Prop.TABLE in f.props) table(p)
        if (Prop.BED in f.props) bed(p, false, f.phase)
        // العلامات: تُرسم بإحداثيات الصورة (لا تدور مع الجسم)
        val top = hg.g(hn + rotv(Pt(0f, -190f), ha))
        val side = hg.g(hn + rotv(Pt(120f, -110f), ha))
        for (e in f.extras) when (e) {
            Extra.ZZZ -> zzz(p, top + Pt(250f, 70f), f.phase)
            Extra.NOTES -> notes(p, side + Pt(20f, -40f), f.phase)
            Extra.TEARS -> tears(p, hg, hn, ha, f.phase)
            Extra.JOY_TEARS -> joyTears(p, hg, hn, ha)
            Extra.STEAM -> steam(p, top, f.phase)
            Extra.QUESTION -> question(p, side + Pt(10f, -70f))
            Extra.SPEED -> speedLines(p, hip + Pt(90f, -100f))
            Extra.DUST -> dust(p, Pt(hip.x + 70f, -10f), f.phase)
            Extra.SPARKLE -> sparkles(p, top + Pt(0f, 20f))
            Extra.WAVE_MARKS -> waveMarks(p, f.handR)
            Extra.SHOCK -> shock(p, top)
            Extra.SHADOW, Extra.RAIN_CLOUD -> Unit
        }
    }

    // ─────────────── الأطراف ───────────────

    /** المرفق أو الركبة بين [a] و [t] لعظمتين طولاهما [l1] و [l2]؛ [bend] يختار جهة الانثناء. */
    fun ik(a: Pt, t: Pt, l1: Float, l2: Float, bend: Float): Pt {
        val d = (t - a)
        val dist = hypot(d.x, d.y).coerceIn(1f, l1 + l2 - 0.5f)
        val base = atan2(d.y, d.x)
        val cosA = ((l1 * l1 + dist * dist - l2 * l2) / (2f * l1 * dist)).coerceIn(-1f, 1f)
        val ang = base + (if (bend >= 0f) 1f else -1f) * acos(cosA)
        return Pt(a.x + l1 * cos(ang), a.y + l1 * sin(ang))
    }

    private fun arm(p: Pen, g: G, shoulder: Pt, hand: Pt, elbowFix: Pt?, bend: Float, f: Frame) {
        val elbow = elbowFix ?: ik(shoulder, hand, UPPER, FORE, bend)
        // اليد لا تبعد عن الكتف أكثر من طول الذراع
        val reach = hand - shoulder
        val len = hypot(reach.x, reach.y)
        val h = if (elbowFix == null && len > UPPER + FORE - 0.5f) shoulder + reach * ((UPPER + FORE - 0.5f) / len) else hand
        p.shape(g.gs(capsule(listOf(shoulder, elbow, h), 27f, 23f)), fill = SKIN, smooth = false, wobble = 0.3f)
        // الكم القصير على نصف العضد
        val sleeveEnd = shoulder + (elbow - shoulder) * 0.55f
        p.shape(g.gs(capsule(listOf(shoulder, sleeveEnd), 36f, 34f, capStart = true)), fill = SHIRT, smooth = false, wobble = 0.3f)
        // الكف: بيضاوي صغير وإبهام، أو قبضة
        val dir = atan2(h.y - elbow.y, h.x - elbow.x)
        val c = h + rotv(Pt(8f, 0f), dir)
        p.shape(g.gs(p.ellipsePts(c.x, c.y, 15f, if (f.fists) 14f else 12f, dir, 16)), fill = SKIN, smooth = false, wobble = 0.2f)
        if (f.fists) for (k in 0..2) { val q = c + rotv(Pt(6f, -8f + k * 7f), dir); p.line(g.gs(listOf(q, q + rotv(Pt(5f, 0f), dir))), structural = false, wobble = 0f) }
        else { val th = c + rotv(Pt(-2f, -12f), dir); p.line(g.gs(listOf(c + rotv(Pt(-6f, -8f), dir), th, th + rotv(Pt(8f, -2f), dir))), structural = false, wobble = 0f) }
    }

    private fun shoe(ankle: Pt, toe: Pt): List<Pt> {
        val d = toe - ankle
        val a = atan2(d.y, d.x)
        val c = ankle + d * 0.5f + rotv(Pt(0f, 6f), a)
        return List(18) { i ->
            val th = 2f * PI.toFloat() * i / 18
            val rx = 26f; val ry = if (sin(th) < 0f) 14f else 9f
            c + rotv(Pt(rx * cos(th), ry * sin(th)), a)
        }
    }

    /** محيط «كبسولة» على مسار نقاط بعرض يتدرج من [w0] إلى [w1] وطرفين مستديرين. */
    fun capsule(path: List<Pt>, w0: Float, w1: Float, capStart: Boolean = true, capEnd: Boolean = true): List<Pt> {
        val n = path.size
        if (n < 2) return emptyList()
        val left = ArrayList<Pt>(); val right = ArrayList<Pt>()
        fun dirAt(i: Int): Pt {
            val a = path[max(0, i - 1)]; val b = path[min(n - 1, i + 1)]
            val d = b - a; val l = hypot(d.x, d.y).coerceAtLeast(1e-3f)
            return Pt(d.x / l, d.y / l)
        }
        for (i in 0 until n) {
            val w = (w0 + (w1 - w0) * i / (n - 1)) / 2f
            var d = dirAt(i)
            if (i in 1 until n - 1) {
                val a = path[i] - path[i - 1]; val b = path[i + 1] - path[i]
                val la = hypot(a.x, a.y).coerceAtLeast(1e-3f); val lb = hypot(b.x, b.y).coerceAtLeast(1e-3f)
                val m = Pt(a.x / la + b.x / lb, a.y / la + b.y / lb); val lm = hypot(m.x, m.y)
                if (lm > 0.2f) d = Pt(m.x / lm, m.y / lm)
                // الزاوية الحادة عند المرفق: تمديد محدود
                val cosHalf = (d.x * a.x / la + d.y * a.y / la).coerceIn(0.5f, 1f)
                val k = w / cosHalf
                left.add(path[i] + Pt(-d.y, d.x) * k); right.add(path[i] + Pt(d.y, -d.x) * k); continue
            }
            left.add(path[i] + Pt(-d.y, d.x) * w); right.add(path[i] + Pt(d.y, -d.x) * w)
        }
        val out = ArrayList<Pt>()
        out.addAll(left)
        val end = path[n - 1]; val de = dirAt(n - 1); val ae = atan2(de.y, de.x)
        if (capEnd) for (k in 1..6) { val a = ae + PI.toFloat() / 2f - PI.toFloat() * k / 7f; out.add(end + Pt(cos(a), sin(a)) * (w1 / 2f)) }
        out.addAll(right.reversed())
        val st = path[0]; val ds = dirAt(0); val a0 = atan2(ds.y, ds.x)
        if (capStart) for (k in 1..6) { val a = a0 - PI.toFloat() / 2f - PI.toFloat() * k / 7f; out.add(st + Pt(cos(a), sin(a)) * (w0 / 2f)) }
        return out
    }

    // ─────────────── الرأس والوجه ───────────────

    private fun head(p: Pen, g: G, nk: Pt, a: Float, f: Frame) {
        fun h(x: Float, y: Float) = g.g(nk + rotv(Pt(x, y), a))
        fun hl(l: List<Pt>) = l.map { h(it.x, it.y) }
        // رأس عريض: أعرض من طوله، مربع بزوايا مستديرة، الجانب الأيسر أطول قليلاً
        val box = roundQuad(Pt(-108f, -142f), Pt(112f, -150f), Pt(106f, -10f), Pt(-100f, 0f), 30f)
        val skin = if (f.flushed) Palettes.mix(SKIN, 0xE0453A, 0.25f) else SKIN
        p.shape(hl(box), fill = skin, smooth = false, wobble = 0.4f)
        hair(p, ::h)
        // الحاجبان
        val browY = when (f.brows) { Brows.RAISED -> -12f; else -> 0f }
        for ((cx, cy, side) in listOf(Triple(-68f, -104f, -1f), Triple(12f, -112f, 1f))) {
            val y0 = cy + browY
            val pts = when (f.brows) {
                Brows.SAD -> listOf(Pt(cx - 16f, y0 + side * 6f), Pt(cx, y0 - 4f), Pt(cx + 16f, y0 - side * 6f))
                Brows.ANGRY -> listOf(Pt(cx - 16f, y0 - side * 8f), Pt(cx, y0), Pt(cx + 16f, y0 + side * 8f))
                else -> Pen.quad(Pt(cx - 16f, y0 + 4f), Pt(cx, y0 - 10f), Pt(cx + 16f, y0 + 2f), 8)
            }
            p.line(hl(pts), wobble = 0.15f, structural = false)
        }
        // العينان
        for ((cx, cy) in listOf(-62f to -74f, 8f to -82f)) when (f.eyes) {
            Eyes.HAPPY -> p.line(hl(Pen.quad(Pt(cx - 11f, cy + 4f), Pt(cx, cy - 10f), Pt(cx + 11f, cy + 4f), 8)), wobble = 0.15f, structural = false)
            Eyes.SLEEP -> p.line(hl(Pen.quad(Pt(cx - 11f, cy - 2f), Pt(cx, cy + 8f), Pt(cx + 11f, cy - 2f), 8)), wobble = 0.15f, structural = false)
            Eyes.LAUGH -> p.line(hl(listOf(Pt(cx - 10f, cy - 7f), Pt(cx + 6f, cy), Pt(cx - 10f, cy + 7f)).let { if (cx > -30f) it.map { q -> Pt(2 * cx - q.x, q.y) } else it }), wobble = 0f, structural = false)
            Eyes.OPEN, Eyes.UP, Eyes.DOWN, Eyes.SAD, Eyes.ANGRY -> {
                val dy = when (f.eyes) { Eyes.UP -> -5f; Eyes.DOWN -> 5f; else -> 0f }
                p.shape(hl(p.ellipsePts(cx, cy + dy, 6f, 8f, 0f, 12)), fill = INK, smooth = false, wobble = 0f)
                p.shape(hl(p.ellipsePts(cx - 2f, cy + dy - 3f, 1.8f, 1.8f, 0f, 6)), fill = 0xFFFFFF, colour = 0xFFFFFF, smooth = false, wobble = 0f)
            }
            Eyes.WIDE -> {
                p.shape(hl(p.ellipsePts(cx, cy, 13f, 15f, 0f, 16)), fill = 0xFFFFFF, smooth = false, wobble = 0f)
                p.shape(hl(p.ellipsePts(cx, cy + 2f, 5f, 6f, 0f, 10)), fill = INK, smooth = false, wobble = 0f)
            }
        }
        // الأنف: لفة دائرية إلى يسار الوجه
        val nose = List(22) { i -> val t = i / 21f; val ang = -0.6f + 5.2f * t; val r = 13f - 5f * t; Pt(-50f + r * cos(ang) * 1.1f - 4f * t, -52f + r * sin(ang)) }
        p.line(hl(nose), wobble = 0.15f, structural = false)
        // الفم
        val L = Pt(-66f, -32f); val R = Pt(40f, -50f)
        when (f.mouth) {
            Mouth.SMILE -> {
                val pts = Pen.quad(L, Pt(-34f, 8f), R, 14) + Pen.quad(R, Pt(-14f, -34f), L, 10).drop(1).dropLast(1)
                p.shape(hl(pts), fill = MOUTH, smooth = false, wobble = 0.15f)
                p.line(hl(Pen.quad(L + Pt(-6f, -6f), L + Pt(-6f, 2f), L + Pt(1f, 3f), 5)), wobble = 0f, structural = false)
                p.line(hl(Pen.quad(R + Pt(4f, -6f), R + Pt(6f, 2f), R + Pt(-1f, 3f), 5)), wobble = 0f, structural = false)
            }
            Mouth.GRIN, Mouth.SING -> {
                val open = if (f.mouth == Mouth.SING) 0.8f else 1f
                val pts = Pen.quad(L, Pt(-26f, 22f * open), R, 16) + Pen.quad(R, Pt(-12f, -44f), L, 10).drop(1).dropLast(1)
                p.shape(hl(pts), fill = 0x7A2A30, smooth = false, wobble = 0.15f)
                p.shape(hl(Pen.quad(Pt(-44f, -12f + 8f * open), Pt(-24f, 4f + 12f * open), Pt(0f, -14f + 6f * open), 10) + Pen.quad(Pt(0f, -14f + 6f * open), Pt(-20f, -18f), Pt(-44f, -12f + 8f * open), 8).drop(1).dropLast(1)),
                    fill = MOUTH, smooth = false, wobble = 0f)
                p.shape(hl(Pen.quad(L + Pt(6f, 0f), Pt(-14f, -34f), R + Pt(-6f, 0f), 10) + Pen.quad(R + Pt(-6f, 0f), Pt(-14f, -46f), L + Pt(6f, 0f), 8).drop(1).dropLast(1)), fill = 0xFFFFFF, smooth = false, wobble = 0f)
            }
            Mouth.FROWN -> p.line(hl(Pen.quad(Pt(-56f, -20f), Pt(-24f, -46f), Pt(14f, -28f), 12)), wobble = 0.15f)
            Mouth.O -> p.shape(hl(p.ellipsePts(-24f, -30f, 12f, 15f, 0f, 16)), fill = 0x7A2A30, smooth = false, wobble = 0.1f)
            Mouth.OPEN -> p.shape(hl(p.ellipsePts(-24f, -30f, 16f, 12f, 0f, 16)), fill = 0x7A2A30, smooth = false, wobble = 0.1f)
            Mouth.CHEW -> {
                p.line(hl(listOf(Pt(-50f, -32f), Pt(-38f, -26f), Pt(-26f, -34f), Pt(-14f, -26f), Pt(0f, -34f))), wobble = 0.1f)
                p.line(hl(Pen.quad(Pt(-84f, -40f), Pt(-92f, -28f), Pt(-82f, -16f), 6)), wobble = 0f, structural = false)
            }
            Mouth.FLAT -> p.line(hl(listOf(Pt(-46f, -30f), Pt(-4f, -36f))), wobble = 0.1f)
            Mouth.GRIT -> {
                val box2 = roundQuad(Pt(-58f, -44f), Pt(8f, -50f), Pt(10f, -22f), Pt(-56f, -18f), 6f)
                p.shape(hl(box2), fill = 0xFFFFFF, smooth = false, wobble = 0f)
                p.line(hl(listOf(Pt(-57f, -32f), Pt(9f, -36f))), wobble = 0f, structural = false)
                for (k in 1..4) { val x = -58f + 66f * k / 5f; p.line(hl(listOf(Pt(x, -47f + k * 0.8f), Pt(x + 1f, -20f - k))), wobble = 0f, structural = false) }
            }
        }
    }

    /** حلقات الشعر كالخربشة: كثيفة فوق الرأس، نازلة على الجانبين، والبشرة تظهر بينها (خطوط بلا تعبئة). */
    private fun hair(p: Pen, h: (Float, Float) -> Pt) {
        val r = kotlin.random.Random(4242)   // الشعر نفسه في كل إطار
        val pi = PI.toFloat()
        val anchors = ArrayList<Pt>()
        // حزمة فوق الرأس: ثلاثة صفوف
        for (row in 0..2) {
            val n = 12 - row
            for (i in 0 until n) {
                val x = -118f + 236f * (i + 0.5f + (r.nextFloat() - 0.5f) * 0.5f) / n
                val y = -150f - 34f * row + (r.nextFloat() - 0.5f) * 14f + 0.0006f * x * x * (row + 1)
                anchors.add(Pt(x, y + 18f))
            }
        }
        // الجانبان نازلان إلى ثلث الوجه
        for (side in listOf(-1f, 1f)) for (k in 0..3) anchors.add(Pt(side * (124f + r.nextFloat() * 14f) + (if (side > 0) 4f else 0f), -136f + 22f * k + (r.nextFloat() - 0.5f) * 8f))
        for (c in anchors) {
            val rr = 13f + r.nextFloat() * 13f
            val turns = 1.1f + r.nextFloat() * 1.1f
            val start = r.nextFloat() * 2f * pi
            val squash = 0.55f + r.nextFloat() * 0.45f
            val drift = (r.nextFloat() - 0.3f) * 16f
            val tilt = (r.nextFloat() - 0.5f) * 1.2f
            val wob = r.nextFloat() * 2f * pi
            val steps = 24
            val pts = List(steps + 1) { k ->
                val t = start + 2f * pi * turns * k / steps
                val rk = rr * (1f + 0.18f * sin(3f * t + wob))
                val q = Pt(rk * cos(t) + drift * (t - start) / pi, rk * squash * sin(t))
                val qq = Pt(q.x * cos(tilt) - q.y * sin(tilt), q.x * sin(tilt) + q.y * cos(tilt))
                h(c.x + qq.x, c.y + qq.y)
            }
            p.line(pts, colour = Characters.ADOMI_HAIR, wobble = 0.35f, structural = false)
        }
        // خصلتان شاردتان
        p.line(Pen.quad(Pt(-20f, -236f), Pt(40f, -268f), Pt(108f, -252f), 10).map { h(it.x, it.y) }, colour = Characters.ADOMI_HAIR, wobble = 0.3f, structural = false)
        p.line(Pen.quad(Pt(140f, -84f), Pt(156f, -70f), Pt(146f, -50f), 8).map { h(it.x, it.y) }, colour = Characters.ADOMI_HAIR, wobble = 0.3f, structural = false)
    }

    /** رباعي بزوايا مستديرة نصف قطرها [r] (الترتيب: أعلى يسار، أعلى يمين، أسفل يمين، أسفل يسار). */
    fun roundQuad(a: Pt, b: Pt, c: Pt, d: Pt, r: Float): List<Pt> {
        val cs = listOf(a, b, c, d)
        val out = ArrayList<Pt>()
        for (i in 0..3) {
            val prev = cs[(i + 3) % 4]; val cur = cs[i]; val next = cs[(i + 1) % 4]
            fun toward(from: Pt, to: Pt): Pt { val d0 = to - from; val l = hypot(d0.x, d0.y); return from + d0 * (min(r, l / 2f) / l) }
            out.addAll(Pen.quad(toward(cur, prev), cur, toward(cur, next), 6))
        }
        return out
    }

    // ─────────────── الأدوات ───────────────

    private fun chair(p: Pen, hip: Pt) {
        val wood = 0xA0673D
        val seatY = hip.y + 26f
        // كرسي جانبي: الظهر خلف ظهر أدومي، والمقعد بارز يميناً
        p.shape(listOf(Pt(104f, -280f), Pt(122f, -284f), Pt(124f, seatY), Pt(106f, seatY)), fill = wood, smooth = false, wobble = 0.2f)
        p.shape(listOf(Pt(70f, -250f), Pt(110f, -254f), Pt(110f, -236f), Pt(70f, -232f)), fill = wood, smooth = false, wobble = 0.2f)
        for (x in listOf(-20f, 116f)) p.shape(listOf(Pt(x - 7f, seatY), Pt(x + 7f, seatY), Pt(x + 7f, 0f), Pt(x - 7f, 0f)), fill = Palettes.shade(wood, 0.8f), smooth = false, wobble = 0.2f)
        p.shape(listOf(Pt(-34f, seatY - 14f), Pt(132f, seatY - 14f), Pt(132f, seatY + 4f), Pt(-34f, seatY + 4f)), fill = wood, smooth = false, wobble = 0.2f)
    }

    private fun table(p: Pen) {
        val wood = 0xC58B55
        p.shape(listOf(Pt(-160f, -148f), Pt(-40f, -148f), Pt(-40f, -132f), Pt(-160f, -132f)), fill = wood, smooth = false, wobble = 0.2f)
        p.shape(listOf(Pt(-108f, -132f), Pt(-92f, -132f), Pt(-92f, 0f), Pt(-108f, 0f)), fill = Palettes.shade(wood, 0.8f), smooth = false, wobble = 0.2f)
        p.shape(listOf(Pt(-140f, 0f), Pt(-60f, 0f), Pt(-70f, -10f), Pt(-130f, -10f)), fill = Palettes.shade(wood, 0.8f), smooth = false, wobble = 0.2f)
        // صحن وكوب
        p.ellipse(-100f, -152f, 36f, 8f, fill = 0xF4F4F4, wobble = 0.1f, n = 20)
        p.shape(listOf(Pt(-150f, -148f), Pt(-148f, -186f), Pt(-126f, -186f), Pt(-124f, -148f)), fill = 0x5BA8E0, smooth = false, wobble = 0.2f)
    }

    private fun sandwich(p: Pen, g: G, hand: Pt) {
        val c = hand + Pt(10f, -14f)
        p.shape(g.gs(listOf(c + Pt(-30f, 4f), c + Pt(-26f, -12f), c + Pt(26f, -14f), c + Pt(30f, 2f))), fill = 0xE9C27A, smooth = false, wobble = 0.2f)
        p.shape(g.gs(listOf(c + Pt(-32f, 4f), c + Pt(32f, 2f), c + Pt(28f, 10f), c + Pt(-28f, 12f))), fill = 0x6CC24A, smooth = false, wobble = 0.2f)
        p.shape(g.gs(listOf(c + Pt(-28f, 12f), c + Pt(28f, 10f), c + Pt(26f, 22f), c + Pt(-26f, 24f))), fill = 0xE9C27A, smooth = false, wobble = 0.2f)
    }

    private fun book(p: Pen, g: G, hl: Pt, hr: Pt) {
        val c = (hl + hr) * 0.5f + Pt(0f, -18f)
        p.shape(g.gs(listOf(c + Pt(-48f, -34f), c + Pt(0f, -26f), c + Pt(48f, -34f), c + Pt(48f, 30f), c + Pt(0f, 38f), c + Pt(-48f, 30f))), fill = 0x4F8FE0, smooth = false, wobble = 0.2f)
        p.line(g.gs(listOf(c + Pt(0f, -26f), c + Pt(0f, 38f))), wobble = 0f)
        p.shape(g.gs(listOf(c + Pt(-42f, -38f), c + Pt(0f, -30f), c + Pt(0f, -26f), c + Pt(-46f, -34f))), fill = 0xFFFFFF, smooth = false, wobble = 0f)
    }

    private fun mic(p: Pen, g: G, hand: Pt) {
        val top = hand + Pt(4f, -40f)
        p.shape(g.gs(capsule(listOf(hand + Pt(2f, 14f), top), 12f, 10f)), fill = 0x34373D, smooth = false, wobble = 0f)
        p.shape(g.gs(p.ellipsePts(top.x, top.y, 14f, 15f, 0f, 16)), fill = 0xBFC5CC, smooth = false, wobble = 0f)
    }

    private fun easel(p: Pen) {
        val wood = 0xA0673D
        p.line(listOf(Pt(-150f, 0f), Pt(-120f, -300f)), colour = INK, wobble = 0.2f)
        p.line(listOf(Pt(-60f, 0f), Pt(-94f, -300f)), colour = INK, wobble = 0.2f)
        p.shape(listOf(Pt(-188f, -320f), Pt(-40f, -320f), Pt(-40f, -170f), Pt(-188f, -170f)), fill = 0xFFFFFF, smooth = false, wobble = 0.2f)
        p.shape(listOf(Pt(-196f, -170f), Pt(-32f, -170f), Pt(-32f, -158f), Pt(-196f, -158f)), fill = wood, smooth = false, wobble = 0.2f)
        // ما على اللوحة: شمس وتلة
        p.ellipse(-150f, -284f, 16f, 16f, fill = 0xF5D33B, wobble = 0.1f, n = 14)
        p.shape(listOf(Pt(-188f, -190f), Pt(-150f, -236f), Pt(-110f, -214f), Pt(-70f, -246f), Pt(-40f, -206f), Pt(-40f, -170f), Pt(-188f, -170f)), fill = 0x86C463, smooth = false, wobble = 0.2f)
    }

    private fun bed(p: Pen, back: Boolean, phase: Float = 0f) {
        val wood = 0x8E5A3C
        if (back) {
            // اللوح الخلفي عند الرأس، الفراش، والوسادة
            p.shape(listOf(Pt(-320f, -10f), Pt(-320f, -230f), Pt(-296f, -244f), Pt(-272f, -230f), Pt(-272f, -10f)), fill = wood, smooth = false, wobble = 0.2f)
            p.shape(listOf(Pt(-280f, -130f), Pt(260f, -130f), Pt(260f, -60f), Pt(-280f, -60f)), fill = 0xF4F1EA, smooth = false, wobble = 0.2f)
            p.shape(listOf(Pt(-286f, -60f), Pt(270f, -60f), Pt(270f, -30f), Pt(-286f, -30f)), fill = wood, smooth = false, wobble = 0.2f)
            for (x in listOf(-280f, 256f)) p.shape(listOf(Pt(x, -30f), Pt(x + 14f, -30f), Pt(x + 14f, 0f), Pt(x, 0f)), fill = Palettes.shade(wood, 0.8f), smooth = false, wobble = 0.2f)
            p.shape(AdomiRig.roundQuad(Pt(-300f, -196f), Pt(-96f, -206f), Pt(-92f, -126f), Pt(-302f, -128f), 34f), fill = 0xFFFFFF, smooth = false, wobble = 0.2f)
        } else {
            // البطانية فوق الجسم من الصدر إلى القدمين، ترتفع وتنخفض مع التنفس
            val rise = 5f * sin(2f * PI.toFloat() * phase)
            p.shape(listOf(Pt(-110f, -150f - rise), Pt(-40f, -164f - rise), Pt(120f, -160f - rise * 0.6f), Pt(268f, -140f), Pt(272f, -64f), Pt(-116f, -64f)), fill = 0x5B8FD9, smooth = true, wobble = 0.2f)
            p.line(listOf(Pt(-96f, -140f - rise), Pt(-60f, -150f - rise)), structural = false, wobble = 0f)
            for (k in 0..2) p.line(listOf(Pt(-20f + k * 90f, -120f), Pt(30f + k * 90f, -112f)), colour = 0x3F6FB5, structural = false, wobble = 0.1f)
        }
    }

    // ─────────────── العلامات الكرتونية ───────────────

    private fun zzz(p: Pen, at: Pt, phase: Float) {
        for (k in 0..2) {
            val t = (phase + k / 3f) % 1f
            val sz = 12f + 10f * k
            val c = at + Pt(30f * k + 10f * t, -50f * k - 40f * t)
            p.line(listOf(c + Pt(-sz, -sz), c + Pt(sz, -sz), c + Pt(-sz, sz), c + Pt(sz, sz)), colour = 0x3F6FB5, wobble = 0f, smooth = false)
        }
    }

    private fun notes(p: Pen, at: Pt, phase: Float) {
        for (k in 0..1) {
            val c = at + Pt(40f * k, -30f * k + 10f * sin(2f * PI.toFloat() * (phase + k * 0.5f)))
            p.ellipse(c.x, c.y, 9f, 7f, fill = INK, rot = -0.4f, wobble = 0f, n = 12)
            p.line(listOf(c + Pt(8f, -3f), c + Pt(8f, -40f), c + Pt(22f, -30f)), wobble = 0f, smooth = false)
        }
    }

    private fun tears(p: Pen, g: G, nk: Pt, a: Float, phase: Float) {
        for ((cx, cy) in listOf(-62f to -64f, 8f to -72f)) {
            val start = g.g(nk + rotv(Pt(cx, cy), a))
            val c = start + Pt(0f, 16f + 40f * phase)
            p.shape(Pen.quad(c + Pt(0f, -14f), c + Pt(10f, 4f), c + Pt(0f, 8f), 6) + Pen.quad(c + Pt(0f, 8f), c + Pt(-10f, 4f), c + Pt(0f, -14f), 6).drop(1), fill = 0x7FC3EE, colour = 0x3A86BE, smooth = false, wobble = 0f)
        }
    }

    private fun joyTears(p: Pen, g: G, nk: Pt, a: Float) {
        for ((cx, side) in listOf(-80f to -1f, 26f to 1f)) {
            val c = g.g(nk + rotv(Pt(cx, -74f), a))
            p.line(listOf(c, c + Pt(side * 16f, -8f), c + Pt(side * 30f, 2f)), colour = 0x3A86BE, wobble = 0f)
        }
    }

    private fun steam(p: Pen, top: Pt, phase: Float) {
        for (side in listOf(-1f, 1f)) {
            val c = top + Pt(side * 120f, 30f - 16f * phase)
            p.shape(p.ellipsePts(c.x, c.y, 22f, 16f, 0f, 14) , fill = 0xF2F2F2, smooth = false, wobble = 0.3f)
            p.shape(p.ellipsePts(c.x + side * 22f, c.y - 22f, 16f, 12f, 0f, 12), fill = 0xF2F2F2, smooth = false, wobble = 0.3f)
        }
    }

    private fun question(p: Pen, at: Pt) {
        for ((k, r) in listOf(0 to 6f, 1 to 9f)) p.ellipse(at.x - 50f + k * 22f, at.y + 70f - k * 26f, r, r, fill = 0xFFFFFF, wobble = 0f, n = 12)
        p.line(Pen.quad(at + Pt(-14f, -20f), at + Pt(0f, -44f), at + Pt(16f, -22f), 8) + Pen.quad(at + Pt(16f, -22f), at + Pt(18f, -6f), at + Pt(0f, 4f), 6).drop(1), wobble = 0f)
        p.ellipse(at.x, at.y + 22f, 4f, 4f, fill = INK, wobble = 0f, n = 8)
    }

    private fun speedLines(p: Pen, at: Pt) { for (k in 0..3) p.line(listOf(at + Pt(0f, k * 34f), at + Pt(70f - k * 8f, k * 34f)), structural = false, wobble = 0f, smooth = false) }

    private fun dust(p: Pen, at: Pt, phase: Float) { for (k in 0..2) p.ellipse(at.x + 24f * k + 10f * phase, at.y - 8f * k, 12f + 4f * k, 9f + 3f * k, fill = 0xD9CBB5, wobble = 0.3f, n = 12) }

    private fun sparkles(p: Pen, at: Pt) {
        for ((dx, dy) in listOf(-150f to 40f, 150f to 10f)) {
            val c = at + Pt(dx, dy)
            p.shape(listOf(c + Pt(0f, -16f), c + Pt(4f, -4f), c + Pt(16f, 0f), c + Pt(4f, 4f), c + Pt(0f, 16f), c + Pt(-4f, 4f), c + Pt(-16f, 0f), c + Pt(-4f, -4f)), fill = 0xF5D33B, smooth = false, wobble = 0f)
        }
    }

    private fun waveMarks(p: Pen, hand: Pt) {
        for (k in 0..1) p.line(Pen.quad(hand + Pt(26f + 12f * k, -26f - 10f * k), hand + Pt(40f + 14f * k, -6f), hand + Pt(28f + 12f * k, 16f + 10f * k), 6), structural = false, wobble = 0f)
    }

    private fun shock(p: Pen, top: Pt) {
        for (k in -1..1) { val a = -PI.toFloat() / 2f + k * 0.5f; val c = top + Pt(cos(a) * 30f, sin(a) * 30f + 30f); p.line(listOf(c, c + Pt(cos(a) * 26f, sin(a) * 26f)), wobble = 0f) }
    }

    private fun rainCloud(p: Pen, at: Pt, phase: Float) {
        Backgrounds.cloud(p, at.x, at.y, 170f, 60f, 0x9AA3AE, 0x7D8794)
        for (k in 0..4) { val x = at.x - 60f + 30f * k; val y = at.y + 40f + ((phase * 40f + k * 13f) % 40f); p.line(listOf(Pt(x, y), Pt(x - 4f, y + 16f)), colour = 0x5BA8E0, structural = false, wobble = 0f, smooth = false) }
    }
}
