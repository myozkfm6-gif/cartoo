package io.github.artcraftandroid.tooncraft.velro

import io.github.artcraftandroid.tooncraft.canvas.CanvasViewModel
import io.github.artcraftandroid.tooncraft.core.Tool
import io.github.artcraftandroid.tooncraft.velro.draw.DrawPlanner
import io.github.artcraftandroid.tooncraft.velro.draw.Outline
import io.github.artcraftandroid.tooncraft.velro.draw.PartPlan
import io.github.artcraftandroid.tooncraft.velro.draw.PlanFailure
import io.github.artcraftandroid.tooncraft.velro.draw.PlanModel
import io.github.artcraftandroid.tooncraft.velro.draw.StrokeShaper
import io.github.artcraftandroid.tooncraft.velro.draw.art.Composer
import io.github.artcraftandroid.tooncraft.velro.draw.art.Composition
import io.github.artcraftandroid.tooncraft.velro.draw.art.Motion
import io.github.artcraftandroid.tooncraft.velro.draw.art.SceneSpec
import io.github.artcraftandroid.tooncraft.velro.draw.art.toPlan
import kotlinx.coroutines.delay

/** ملخص ما رُسم فعلاً على اللوحة (لا ما خُطط فقط). */
data class DrawReport(
    val title: String,
    val parts: Int,
    val partsSkipped: List<String>,
    val strokesDrawn: Int,
    val strokesRefused: Int,
    val fillsDone: Int,
    val fillsMissed: Int,
    val frames: Int = 1,
)

/**
 * ينفّذ طلب رسم من أدومي على محرك ToonCraft:
 * 1. يطلب من [DrawPlanner] المخطط ثم ضربات كل جزء على حدة (ردود قصيرة لا تنقطع).
 * 2. يرسم كل جزء فور وصوله بأوامر [StudioCommands] (بكسلات اللوحة، ضغط قلم طبيعي)، فيرى المستخدم
 *    التقدم ولا يضيع ما رُسم إن فشل جزء لاحق.
 * 3. الخطوط على طبقة «خطوط» وهي مرجع التلوين، والألوان على طبقة «ألوان» تحتها، فتبقى الخطوط نظيفة
 *    ويمكن تعديل كل منهما وحده.
 * كل ضربة خطوة تراجع واحدة في المحرك، فالتراجع العادي يعمل على رسم أدومي.
 */
object DrawingBridge {
    /**
     * إيقاع الرسم: نصف سرعة النسخ السابقة (طلب المستخدم: «قلله 50% خليه طبيعي»). الخط الأطول يأخذ وقتاً
     * أطول كما تتحرك يد الرسام، والتلوين ينتظر قليلاً بين النقرات. [AdomiPrefs.drawPace] يضاعف أو يقلل.
     */
    internal fun strokePause(points: Int): Long = ((10L + points / 5L).coerceAtMost(60L) * AdomiPrefs.drawPace).toLong()
    internal fun fillPause(): Long = (28L * AdomiPrefs.drawPace).toLong()
    suspend fun run(
        vm: CanvasViewModel,
        model: PlanModel,
        request: String,
        context: String,
        control: TaskControl,
        report: (Float, String) -> Unit,
    ): DrawReport {
        val cmd = StudioCommands(vm)
        return cmd.exclusive {
            report(0.02f, "تجهيز لوحة الرسم")
            ensureCanvas(request) { control.checkpoint() }
            var st = state()
            if (st.playing) throw StudioException("التشغيل يعمل في الاستوديو. أوقفه ثم أعد الطلب.")
            val w = st.canvasWidth.toFloat()
            val h = st.canvasHeight.toFloat()
            if (w < 16f || h < 16f) throw StudioException("أبعاد اللوحة غير صالحة (${w.toInt()}×${h.toInt()}).")
            val gridH = 1000f * h / w
            val scale = w / 1000f
            val shaper = StrokeShaper(scale, spacing = (2.0f * scale).coerceIn(1.5f, 4f))
            val planner = DrawPlanner(model, gridH, log = { ErrorCenter.op("الخطة: $it") })

            report(0.05f, "أدومي يخطط للرسم")
            val outline: Outline = planner.outline(request, context) { control.checkpoint() }
            report(0.1f, "المخطط: «${outline.title}» — ${outline.parts.size} أجزاء")

            // الطبقات: ألوان تحت، خطوط فوق ومرجع للتلوين
            val colours = addLayer("ألوان - ${outline.title}".take(40))
            val lines = addLayer("خطوط - ${outline.title}".take(40))
            setFillReference(lines, true)
            useTool(Tool.BRUSH).also { if (!it.ok) throw StudioException("تعذر اختيار الفرشاة.") }

            val done = ArrayList<PartPlan>()
            val skipped = ArrayList<String>()
            var drawn = 0
            var refused = 0
            val n = outline.parts.size
            for ((i, part) in outline.parts.withIndex()) {
                control.checkpoint()
                val base = 0.1f + 0.7f * i / n
                report(base, "تخطيط الجزء ${i + 1} من $n: ${part.name}")
                val plan = planner.part(outline, part, done) { control.checkpoint() }
                if (plan.strokes.isEmpty()) { skipped.add(part.name); continue }
                selectLayer(lines)
                useTool(Tool.BRUSH)
                for ((k, ps) in plan.strokes.withIndex()) {
                    control.checkpoint()
                    setColour(ps.colour)
                    setBrushPx(if (ps.weight == io.github.artcraftandroid.tooncraft.velro.draw.StrokeWeight.THIN) AdomiPrefs.lineSize * 0.6f else AdomiPrefs.lineSize)
                    val ink = shaper.shape(ps.points, ps.weight)
                    if (ink.size < 2) { refused++; continue }
                    val out = stroke(ink)
                    if (out.ok) drawn++ else refused++
                    report(base + 0.7f / n * (k + 1) / plan.strokes.size, "رسم «${part.name}»: ضربة ${k + 1} من ${plan.strokes.size}")
                    delay(strokePause(ink.size))
                }
                done.add(plan)
            }
            if (drawn == 0) throw PlanFailure("لم تُرسم أي ضربة: ${if (refused > 0) "رفض المحرك $refused ضربة" else "النموذج لم يُرجع ضربات صالحة لأي جزء"}. جرّب نموذجاً آخر أو أعد المحاولة.")

            control.checkpoint()
            report(0.82f, "اختيار الألوان")
            val fills = planner.fills(outline, done) { control.checkpoint() }
            var filled = 0
            var missed = 0
            if (fills.isNotEmpty()) {
                selectLayer(colours)
                useTool(Tool.FILL)
                val retryAt = ArrayList<Pair<Float, Float>>()
                for ((k, f) in fills.withIndex()) {
                    control.checkpoint()
                    setColour(f.colour)
                    val (x, y) = shaper.toCanvas(f.x, f.y)
                    if (tap(x.coerceIn(0f, w - 1), y.coerceIn(0f, h - 1)).ok) filled++ else { missed++; retryAt.add(x to y) }
                    report(0.85f + 0.13f * (k + 1) / fills.size, "تلوين ${k + 1} من ${fills.size}")
                    delay(fillPause())
                }
                // مراجعة قبل إعلان الاكتمال: كل تلوين لم يقع يُعاد مرة واحدة بإزاحة صغيرة (نقرة على حافة خط تُرفض)
                if (retryAt.isNotEmpty()) {
                    report(0.98f, "أراجع ${retryAt.size} تلويناً لم يكتمل")
                    for ((x, y) in retryAt) {
                        control.checkpoint()
                        val fixed = listOf(3f to 0f, -3f to 0f, 0f to 3f, 0f to -3f).any { (dx, dy) -> tap((x + dx * scale).coerceIn(0f, w - 1), (y + dy * scale).coerceIn(0f, h - 1)).ok }
                        if (fixed) { filled++; missed-- }
                    }
                }
                useTool(Tool.BRUSH)
                selectLayer(lines)
            }
            save()
            st = state()
            ErrorCenter.op("انتهى الرسم: $drawn ضربة، $filled تعبئة، خطوات التراجع ${st.undoSteps}")
            report(1f, "انتهى")
            DrawReport(outline.title, outline.parts.size, skipped, drawn, refused, filled, missed)
        }
    }

    /**
     * يرسم مشهداً من مكتبة أدومي الفنية (بلا أي نموذج ذكاء): يؤلف المشهد بقياس اللوحة الحقيقي، يرسم
     * الخطوط مجموعةً مجموعة (خلفية، ثم الأشياء، ثم الشخصيات) بحجم خط ثابت، ثم يلوّن المناطق التي
     * تحقق المؤلف مسبقاً من أنها مغلقة. الخطوط على طبقة «خطوط» وهي مرجع التلوين، والألوان تحتها.
     */
    /** تقدم آخر رسم من المكتبة (للاستئناف بعد إلغاء أو انقطاع). */
    data class ArtResume(val key: String, val lines: UInt, val colours: UInt, var strokes: Int, var fills: Int)

    @Volatile var resume: ArtResume? = null
    @Volatile var lastQuality: ArtQuality? = null

    /**
     * تحريك إطاراً بإطار: الخلفية على طبقتين (خطوط وألوان) والشخصيات على طبقتين فوقها، ثم نسخ الإطار
     * وتحريك طبقتي الشخصيات في كل نسخة. كل شيء عبر واجهات المحرك الحقيقية.
     */
    suspend fun runAnimated(
        vm: CanvasViewModel,
        spec: SceneSpec,
        lineSize: Float,
        motion: Motion,
        control: TaskControl,
        canvas: Pair<Int, Int> = 1920 to 1080,
        fresh: Boolean = false,
        report: (Float, String) -> Unit,
    ): DrawReport {
        val cmd = StudioCommands(vm)
        return cmd.exclusive {
            report(0.02f, "تجهيز لوحة الرسم")
            ensureCanvas(spec.title, canvas.first.toUInt(), canvas.second.toUInt(), fresh = fresh) { control.checkpoint() }
            val st0 = state()
            if (st0.playing) throw StudioException("التشغيل يعمل في الاستوديو. أوقفه ثم أعد الطلب.")
            val w = st0.canvasWidth.toFloat(); val h = st0.canvasHeight.toFloat()
            if (w < 16f || h < 16f) throw StudioException("أبعاد اللوحة غير صالحة (${w.toInt()}×${h.toInt()}).")
            val scale = w / 1000f
            report(0.04f, "أدومي يؤلف المشهد ويفصل الشخصيات عن الخلفية")
            // حركة بوضعية وأدومي في المشهد: يُعاد رسم الشخصيات بوضعية جديدة في كل إطار (لا إزاحة فقط)
            val posed = motion.pose != null && spec.items.any { it.kind == "adomi" }
            val gridH = 1000f * h / w
            val layered = Composer.composeLayered(if (posed) spec.copy(phase = 0f, animated = true) else spec, 1000f, gridH)
            if (layered.actors.groups.isEmpty()) throw StudioException("لا توجد شخصية في المشهد لتحريكها. اختر شخصية أو «صورة ثابتة».")
            control.checkpoint()
            val shaper = StrokeShaper(scale, spacing = (2.0f * scale).coerceIn(1.5f, 4f))
            val name = Composer.describe(spec).take(24)
            val bgColours = addLayer("خلفية ألوان - $name".take(40))
            val bgLines = addLayer("خلفية خطوط - $name".take(40))
            val fgColours = addLayer("شخصيات ألوان - $name".take(40))
            val fgLines = addLayer("شخصيات خطوط - $name".take(40))
            val frameCount = if (motion.frames > 0) motion.frames else 6
            val total = (layered.background.groups.sumOf { it.strokes.size } + layered.actors.groups.sumOf { it.strokes.size } * (if (posed) frameCount else 1)).coerceAtLeast(1)
            var drawn = 0; var refused = 0; var filled = 0; var missed = 0
            suspend fun lines(comp: Composition, layer: UInt) {
                selectLayer(layer)
                useTool(Tool.BRUSH).also { if (!it.ok) throw StudioException("تعذر اختيار الفرشاة.") }
                setBrushPx(lineSize)
                var last = Int.MIN_VALUE
                for (g in comp.groups) for (s in g.strokes) {
                    control.checkpoint()
                    if (s.colour != last) { setColour(s.colour); last = s.colour }
                    val plan = s.toPlan()
                    val ink = shaper.shape(plan.points, plan.weight)
                    if (ink.size < 2) { refused++; continue }
                    if (stroke(ink).ok) drawn++ else refused++
                    if ((drawn + refused) % 4 == 0) report(0.05f + 0.6f * (drawn + refused) / total, "أرسم «${g.name}»: ${drawn + refused} من $total خطاً")
                    delay(strokePause(ink.size))
                }
            }
            suspend fun colours(comp: Composition, ref: UInt, layer: UInt, from: Float) {
                if (comp.fills.isEmpty()) return
                setFillReference(ref, true)
                selectLayer(layer)
                useTool(Tool.FILL)
                for ((k, f) in comp.fills.withIndex()) {
                    control.checkpoint()
                    setColour(f.colour)
                    val (x, y) = shaper.toCanvas(f.at.x, f.at.y)
                    val ok = tap(x.coerceIn(0f, w - 1), y.coerceIn(0f, h - 1)).ok ||
                        listOf(3f to 0f, -3f to 0f, 0f to 3f, 0f to -3f).any { (dx, dy) -> tap((x + dx * scale).coerceIn(0f, w - 1), (y + dy * scale).coerceIn(0f, h - 1)).ok }
                    if (ok) filled++ else missed++
                    if (k % 3 == 0) report(from + 0.08f * (k + 1) / comp.fills.size, "ألوّن «${f.group}»: ${k + 1} من ${comp.fills.size}")
                    delay(fillPause())
                }
            }
            lines(layered.background, bgLines)
            lines(layered.actors, fgLines)
            if (drawn == 0) throw StudioException("رفض المحرك كل الخطوط ($refused). أعد فتح الاستوديو وحاول مرة ثانية.")
            colours(layered.background, bgLines, bgColours, 0.66f)
            colours(layered.actors, fgLines, fgColours, 0.75f)
            useTool(Tool.BRUSH)
            val fps = motion.fps
            var frames = 1
            if (posed) {
                // إطار بإطار حقيقي: نسخة من الرسمة، نمسح طبقتي الشخصيات فيها، ونرسم الوضعية التالية
                for (k in 1 until frameCount) {
                    control.checkpoint()
                    report(0.5f + 0.48f * k / frameCount, "أرسم الإطار ${k + 1} من $frameCount")
                    if (!duplicateHeld(1).ok) break
                    clearLayer(fgLines); clearLayer(fgColours)
                    val next = Composer.composeLayered(spec.copy(phase = k / frameCount.toFloat(), animated = true), 1000f, gridH).actors
                    lines(next, fgLines)
                    colours(next, fgLines, fgColours, 0.5f + 0.48f * k / frameCount)
                    useTool(Tool.BRUSH)
                    // المشي والركض: الشخصية تتقدم أيضاً (الإزاحة تُورث للنسخة التالية، فنضيف الفرق فقط)
                    if ((motion == Motion.WALK || motion == Motion.RUN) && k < motion.shift.size) {
                        val dx = (motion.shift[k].first - motion.shift[k - 1].first) * scale
                        moveLayer(fgLines, dx, 0f); moveLayer(fgColours, dx, 0f)
                    }
                    frames++
                }
            } else {
                // الإطارات: إزاحات بوحدات الشبكة (سالب = لأعلى/لليسار) للشخصيات فوق الخلفية الثابتة
                val offsets = motion.shift.ifEmpty { listOf(0f to 0f, 0f to -4f, 0f to -7f, 0f to -4f) }
                for (k in 1 until offsets.size) {
                    control.checkpoint()
                    report(0.85f + 0.13f * k / offsets.size, "أصنع الإطار ${k + 1} من ${offsets.size}")
                    if (!duplicateHeld(1).ok) break
                    val dx = (offsets[k].first - offsets[k - 1].first) * scale
                    val dy = (offsets[k].second - offsets[k - 1].second) * scale
                    val a = moveLayer(fgLines, dx, dy).ok
                    val b = moveLayer(fgColours, dx, dy).ok
                    if (!a || !b) ErrorCenter.op("تعذر تحريك طبقات الشخصيات في الإطار ${k + 1}")
                    frames++
                }
            }
            setFps(fps)
            goToFirstFrame()
            selectLayer(fgLines)
            save()
            val st = state()
            ErrorCenter.op("انتهى التحريك: $frames إطاراً، $drawn خطاً، $filled تلويناً")
            android.util.Log.i("VELRO", "anim done: frames=$frames strokes=$drawn refused=$refused fills=$filled missed=$missed layers=${st.layers.size}")
            report(1f, "انتهى")
            DrawReport("$name (تحريك $frames إطارات)", layered.background.groups.size + layered.actors.groups.size, emptyList(), drawn, refused, filled,
                missed + layered.background.skippedFills + layered.actors.skippedFills, frames = frames).also { lastQuality = ArtQuality.of(it, layered.background.fills.size + layered.actors.fills.size, st.layers.size) }
        }
    }

    suspend fun runArt(
        vm: CanvasViewModel,
        spec: SceneSpec,
        lineSize: Float,
        control: TaskControl,
        canvas: Pair<Int, Int> = 1920 to 1080,
        fresh: Boolean = false,
        report: (Float, String) -> Unit,
    ): DrawReport {
        val cmd = StudioCommands(vm)
        return cmd.exclusive {
            report(0.02f, "تجهيز لوحة الرسم")
            android.util.Log.i("VELRO", "art start: ${spec.title}")
            ensureCanvas(spec.title, canvas.first.toUInt(), canvas.second.toUInt(), fresh = fresh) { control.checkpoint() }
            var st = state()
            if (st.playing) throw StudioException("التشغيل يعمل في الاستوديو. أوقفه ثم أعد الطلب.")
            val w = st.canvasWidth.toFloat()
            val h = st.canvasHeight.toFloat()
            if (w < 16f || h < 16f) throw StudioException("أبعاد اللوحة غير صالحة (${w.toInt()}×${h.toInt()}).")
            val scale = w / 1000f
            report(0.04f, "أدومي يؤلف المشهد")
            val comp: Composition = Composer.compose(spec, 1000f, 1000f * h / w)
            control.checkpoint()
            val shaper = StrokeShaper(scale, spacing = (2.0f * scale).coerceIn(1.5f, 4f))
            val name = Composer.describe(comp.spec).take(30)
            // استئناف رسم أُلغي أو انقطع: نفس المشهد ونفس الطبقتين ما زالتا موجودتين ← نكمل من آخر خطوة ناجحة
            val key = "${spec.title}#${spec.seed}#${spec.backdrop}"
            val back = resume?.takeIf { r -> r.key == key && st.layers.any { it.index == r.lines && it.name.startsWith("خطوط") } && st.layers.any { it.index == r.colours && it.name.startsWith("ألوان") } }
            val colours = back?.colours ?: addLayer("ألوان - $name".take(40))
            val lines = back?.lines ?: addLayer("خطوط - $name".take(40))
            val progress = back ?: ArtResume(key, lines, colours, 0, 0)
            resume = progress
            if (back != null) { report(0.05f, "أكمل الرسم من الخط ${back.strokes + 1}"); ErrorCenter.op("استئناف الرسم من الخط ${back.strokes + 1} والتلوين ${back.fills + 1}") }
            setFillReference(lines, true)
            selectLayer(lines)
            useTool(Tool.BRUSH).also { if (!it.ok) throw StudioException("تعذر اختيار الفرشاة.") }
            setBrushPx(lineSize)
            val total = comp.groups.sumOf { it.strokes.size }.coerceAtLeast(1)
            android.util.Log.i("VELRO", "art strokes: total=$total fills=${comp.fills.size} canvas=${w.toInt()}x${h.toInt()}")
            var drawn = progress.strokes
            var refused = 0
            var lastColour = Int.MIN_VALUE
            var index = 0
            for (g in comp.groups) {
                for (s in g.strokes) {
                    // ما رُسم قبل الإلغاء لا يُعاد
                    if (index++ < progress.strokes) continue
                    control.checkpoint()
                    if (s.colour != lastColour) { setColour(s.colour); lastColour = s.colour }
                    val plan = s.toPlan()
                    val ink = shaper.shape(plan.points, plan.weight)
                    if (ink.size < 2) { refused++; continue }
                    if (stroke(ink).ok) drawn++ else refused++
                    progress.strokes = index
                    if ((drawn + refused) % 100 == 0) android.util.Log.i("VELRO", "art progress: ${drawn + refused}/$total")
                    if ((drawn + refused) % 4 == 0) report(0.05f + 0.7f * (drawn + refused) / total, "أرسم «${g.name}»: ${drawn + refused} من $total خطاً")
                    delay(strokePause(ink.size))
                }
            }
            if (drawn == 0) throw StudioException("رفض المحرك كل الخطوط ($refused). أعد فتح الاستوديو وحاول مرة ثانية.")
            var filled = 0
            var missed = 0
            if (comp.fills.isNotEmpty()) {
                selectLayer(colours)
                useTool(Tool.FILL)
                val retryAt = ArrayList<Pair<Float, Float>>()
                for ((k, f) in comp.fills.withIndex()) {
                    if (k < progress.fills) continue
                    control.checkpoint()
                    setColour(f.colour)
                    val (x, y) = shaper.toCanvas(f.at.x, f.at.y)
                    if (tap(x.coerceIn(0f, w - 1), y.coerceIn(0f, h - 1)).ok) filled++ else { missed++; retryAt.add(x to y) }
                    progress.fills = k + 1
                    if (k % 3 == 0) report(0.76f + 0.22f * (k + 1) / comp.fills.size, "ألوّن «${f.group}»: ${k + 1} من ${comp.fills.size}")
                    delay(fillPause())
                }
                // مراجعة قبل إعلان الاكتمال: كل تلوين لم يقع يُعاد مرة واحدة بإزاحة صغيرة (نقرة على حافة خط تُرفض)
                if (retryAt.isNotEmpty()) {
                    report(0.98f, "أراجع ${retryAt.size} تلويناً لم يكتمل")
                    for ((x, y) in retryAt) {
                        control.checkpoint()
                        val fixed = listOf(3f to 0f, -3f to 0f, 0f to 3f, 0f to -3f).any { (dx, dy) -> tap((x + dx * scale).coerceIn(0f, w - 1), (y + dy * scale).coerceIn(0f, h - 1)).ok }
                        if (fixed) { filled++; missed-- }
                    }
                }
                useTool(Tool.BRUSH)
                selectLayer(lines)
            }
            resume = null
            save()
            st = state()
            ErrorCenter.op("انتهى الرسم الذاتي: $drawn خطاً، $filled تلويناً، خطوات التراجع ${st.undoSteps}")
            // سطر واحد في سجل النظام (بلا أي بيانات شخصية) يقرؤه اختبار المحاكي
            android.util.Log.i("VELRO", "art done: strokes=$drawn refused=$refused fills=$filled missed=$missed layers=${st.layers.size}")
            report(1f, "انتهى")
            DrawReport(name, comp.groups.size, emptyList(), drawn, refused, filled, missed + comp.skippedFills).also { lastQuality = ArtQuality.of(it, comp.fills.size, st.layers.size) }
        }
    }
}
