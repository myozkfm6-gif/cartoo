package io.github.artcraftandroid.tooncraft.velro

import io.github.artcraftandroid.tooncraft.canvas.CanvasViewModel
import io.github.artcraftandroid.tooncraft.core.Tool
import io.github.artcraftandroid.tooncraft.velro.draw.DrawPlanner
import io.github.artcraftandroid.tooncraft.velro.draw.Outline
import io.github.artcraftandroid.tooncraft.velro.draw.PartPlan
import io.github.artcraftandroid.tooncraft.velro.draw.PlanFailure
import io.github.artcraftandroid.tooncraft.velro.draw.PlanModel
import io.github.artcraftandroid.tooncraft.velro.draw.StrokeShaper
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
                    setBrushPx(ps.weight.px * scale)
                    val ink = shaper.shape(ps.points, ps.weight)
                    if (ink.size < 2) { refused++; continue }
                    val out = stroke(ink)
                    if (out.ok) drawn++ else refused++
                    report(base + 0.7f / n * (k + 1) / plan.strokes.size, "رسم «${part.name}»: ضربة ${k + 1} من ${plan.strokes.size}")
                    delay(16)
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
                for ((k, f) in fills.withIndex()) {
                    control.checkpoint()
                    setColour(f.colour)
                    val (x, y) = shaper.toCanvas(f.x, f.y)
                    if (tap(x.coerceIn(0f, w - 1), y.coerceIn(0f, h - 1)).ok) filled++ else missed++
                    report(0.85f + 0.13f * (k + 1) / fills.size, "تلوين ${k + 1} من ${fills.size}")
                    delay(30)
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
}
