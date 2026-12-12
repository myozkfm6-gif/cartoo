package io.github.artcraftandroid.tooncraft.velro.draw

/** ما يحتاجه المخطط من النموذج: رد نصي على تعليمات ورسائل. (يُنفَّذ بعميل المزوّد، وبنموذج وهمي في الاختبارات.) */
fun interface PlanModel {
    suspend fun complete(system: String, user: String, maxTokens: Int): String
}

/** مخطط الرسم كما اتُّفق عليه: عنوان وألوان وأجزاء بالترتيب. */
data class Outline(val title: String, val palette: List<Int>, val parts: List<PPart>)

/** ضربات جزء واحد بعد التحقق. */
data class PartPlan(val part: PPart, val strokes: List<PStroke>, val attempts: Int, val problems: List<String>)

class PlanFailure(message: String) : Exception(message)

/**
 * يبني خطة الرسم على خطوات صغيرة بدل رد واحد عملاق:
 * 1. المخطط: عنوان، ألوان، وأجزاء (3–8) بالترتيب ومكان كل جزء.
 * 2. لكل جزء طلب مستقل لضرباته فقط (حتى 14 ضربة) مع ما رُسم قبله، فالرد قصير ولا ينقطع.
 * 3. التعبئات في النهاية، نقطة داخل كل منطقة مغلقة.
 * كل خطوة تُفحص؛ الرد الفارغ أو غير المفهوم يُعاد طلبه مرة أو مرتين مع شرح الخطأ للنموذج، ثم يُتجاوز
 * الجزء ويُذكر ذلك بدل إفشال الرسم كله.
 */
class DrawPlanner(
    private val model: PlanModel,
    /** ارتفاع الشبكة (عرضها 1000): حسب نسبة أبعاد اللوحة. */
    private val gridHeight: Float = PlanText.GRID,
    private val log: (String) -> Unit = {},
    private val retries: Int = 2,
) {
    private val gridText get() = "1000 wide × ${gridHeight.toInt()} tall (x to the right, y downward, integers)"

    private val style = """Style: hand-drawn 2D TV cartoon. Organic, flowing, slightly imperfect pen lines; expressive appealing shapes; a slightly larger head for characters; clear eyes; flat colours. Never clip-art, never ruler-straight geometry unless the thing really is straight (a table edge, a wall)."""

    fun outlineSystem(context: String) = """You are Adomi, a professional 2D cartoon artist planning a drawing that will be drawn stroke by stroke with a real pen on a canvas $gridText.
$style
Reply ONLY with these lines, no other text, no markdown:
TITLE <short title>
PALETTE #RRGGBB #RRGGBB ... (4 to 8 flat colours that suit the subject)
PART <part name> | <background|lines|details> | <what it is, and its box as x1,y1 x2,y2>
Give 3 to 8 PART lines in drawing order: background first (if any), then big shapes, then smaller parts, details last. The main subject fills about 70% of the canvas, centred unless asked otherwise.$context"""

    fun partSystem() = """You are Adomi, a professional 2D cartoon artist drawing with a real pen on a canvas $gridText.
$style
Reply ONLY with stroke lines, no other text, no markdown:
S <#RRGGBB> <thin|normal|thick> x,y x,y x,y ...
Rules: 2 to 14 strokes for this part only. Each stroke has 8 to 40 points along a smooth hand-drawn curve (points 5 to 40 units apart). End a closed shape on its first point so it can be filled. Outlines thick or normal and dark; inner details thin. Stay inside the part's box. Integer coordinates."""

    fun fillSystem() = """You colour a 2D cartoon line drawing on a canvas $gridText with flat fills.
Reply ONLY with fill lines, no other text:
F <#RRGGBB> x,y
One point clearly INSIDE each closed region (not on a line), 2 to 30 lines. Use the palette. A point outside every shape colours the background."""

    /** الخطوة 1: المخطط. لا يفشل: عند تعذر فهمه يعود بجزء واحد هو الطلب كاملاً. */
    suspend fun outline(request: String, context: String = "", checkpoint: suspend () -> Unit = {}): Outline {
        var lastProblem = ""
        for (attempt in 0..retries) {
            checkpoint()
            val ask = if (attempt == 0) "Plan this drawing: $request" else
                "Plan this drawing: $request\nYour previous reply could not be read ($lastProblem). Reply only with TITLE, PALETTE and PART lines."
            val reply = model.complete(outlineSystem(context), ask, 700)
            val p = PlanText.parse(reply, gridHeight)
            if (p.parts.isNotEmpty()) {
                log("المخطط: ${p.parts.size} أجزاء (محاولة ${attempt + 1})")
                return Outline(p.title ?: request.take(40), p.palette, p.parts.take(8))
            }
            lastProblem = if (reply.isBlank()) "empty reply" else "no PART lines found"
            log("المخطط غير مفهوم (محاولة ${attempt + 1}): $lastProblem")
        }
        return Outline(request.take(40), emptyList(), listOf(PPart(request.take(50), PartLayer.LINES, "the whole drawing, centred")))
    }

    /** الخطوة 2: ضربات جزء واحد. */
    suspend fun part(outline: Outline, part: PPart, done: List<PartPlan>, checkpoint: suspend () -> Unit = {}): PartPlan {
        val drawn = if (done.isEmpty()) "nothing yet" else done.joinToString("; ") { "${it.part.name} (${box(it.strokes)})" }
        val palette = if (outline.palette.isEmpty()) "" else "\nPalette: " + outline.palette.joinToString(" ") { hex(it) }
        val base = "Drawing: ${outline.title}.$palette\nAlready drawn: $drawn.\nNow draw ONLY this part: ${part.name} — ${part.note}"
        val problems = ArrayList<String>()
        for (attempt in 0..retries) {
            checkpoint()
            val ask = if (attempt == 0) base else "$base\nYour previous reply had no usable stroke lines (${problems.lastOrNull() ?: "unreadable"}). Reply only with S lines."
            val reply = model.complete(partSystem(), ask, 1600)
            val p = PlanText.parse(reply, gridHeight)
            val strokes = p.strokes.filter { it.points.size >= 2 }.take(20)
            if (strokes.isNotEmpty()) {
                log("الجزء «${part.name}»: ${strokes.size} ضربة (محاولة ${attempt + 1})")
                return PartPlan(part, strokes, attempt + 1, problems + p.problems)
            }
            problems.add(if (reply.isBlank()) "empty reply" else p.problems.firstOrNull() ?: "no S lines")
            log("الجزء «${part.name}» بلا ضربات صالحة (محاولة ${attempt + 1})")
        }
        return PartPlan(part, emptyList(), retries + 1, problems)
    }

    /** الخطوة 3: التعبئات. فشلها لا يُفشل الرسم (الخطوط تبقى). */
    suspend fun fills(outline: Outline, parts: List<PartPlan>, checkpoint: suspend () -> Unit = {}): List<PFill> {
        val palette = if (outline.palette.isEmpty()) "" else "Palette: " + outline.palette.joinToString(" ") { hex(it) } + "\n"
        val regions = parts.filter { it.strokes.isNotEmpty() }.joinToString("\n") { "- ${it.part.name}: ${it.part.note} (drawn in ${box(it.strokes)})" }
        for (attempt in 0..1) {
            checkpoint()
            val reply = model.complete(fillSystem(), "Drawing: ${outline.title}\n${palette}Parts:\n$regions\nGive the fills.", 700)
            val f = PlanText.parse(reply, gridHeight).fills
            if (f.isNotEmpty()) { log("التعبئة: ${f.size} منطقة"); return f }
        }
        log("لم تصل تعبئات صالحة؛ تبقى الخطوط بلا ألوان")
        return emptyList()
    }

    companion object {
        fun hex(c: Int) = "#" + (c and 0xFFFFFF).toString(16).padStart(6, '0').uppercase()

        /** الصندوق المحيط بضربات «x1,y1 x2,y2». */
        fun box(strokes: List<PStroke>): String {
            val pts = strokes.flatMap { it.points }
            if (pts.isEmpty()) return "nothing"
            return "${pts.minOf { it.x }.toInt()},${pts.minOf { it.y }.toInt()} ${pts.maxOf { it.x }.toInt()},${pts.maxOf { it.y }.toInt()}"
        }
    }
}
