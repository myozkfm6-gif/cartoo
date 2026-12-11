package io.github.artcraftandroid.tooncraft.velro

import io.github.artcraftandroid.tooncraft.canvas.CanvasViewModel
import io.github.artcraftandroid.tooncraft.core.Phase
import io.github.artcraftandroid.tooncraft.core.PointerKind
import io.github.artcraftandroid.tooncraft.core.PointerSample
import io.github.artcraftandroid.tooncraft.core.ProjectConfig
import io.github.artcraftandroid.tooncraft.core.Tool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

data class PlanStroke(val color: Int, val width: String, val pts: List<Pair<Float, Float>>)
data class PlanFill(val color: Int, val at: Pair<Float, Float>)
data class DrawPlan(val title: String, val strokes: List<PlanStroke>, val fills: List<PlanFill>) {
    companion object {
        /** يقرأ خطة الرسم من رد النموذج؛ يرمي [AiException] إذا لم تكن صالحة. */
        fun parse(reply: String): DrawPlan {
            val start = reply.indexOf('{')
            val end = reply.lastIndexOf('}')
            if (start < 0 || end <= start) throw AiException("لم يُرجع النموذج خطة رسم مفهومة. أعد المحاولة أو جرّب نموذجاً أقوى.")
            val o = try { JSONObject(reply.substring(start, end + 1)) } catch (e: Exception) {
                throw AiException("خطة الرسم التي أرجعها النموذج غير صالحة (JSON مكسور). أعد المحاولة.")
            }
            fun num(a: org.json.JSONArray, i: Int) = a.optDouble(i, 0.0).toFloat().coerceIn(0f, 1f)
            fun colour(s: String?): Int = runCatching { s!!.trim().removePrefix("#").toInt(16) and 0xFFFFFF }.getOrDefault(0x000000)
            val strokes = ArrayList<PlanStroke>()
            val sa = o.optJSONArray("strokes")
            if (sa != null) for (i in 0 until minOf(sa.length(), 80)) {
                val s = sa.optJSONObject(i) ?: continue
                val p = s.optJSONArray("pts") ?: continue
                val pts = ArrayList<Pair<Float, Float>>()
                for (j in 0 until minOf(p.length(), 500)) {
                    val xy = p.optJSONArray(j) ?: continue
                    if (xy.length() >= 2) pts.add(num(xy, 0) to num(xy, 1))
                }
                if (pts.size >= 2) strokes.add(PlanStroke(colour(s.optString("color")), s.optString("w", "normal"), pts))
            }
            val fills = ArrayList<PlanFill>()
            val fa = o.optJSONArray("fills")
            if (fa != null) for (i in 0 until minOf(fa.length(), 60)) {
                val f = fa.optJSONObject(i) ?: continue
                val at = f.optJSONArray("at") ?: continue
                if (at.length() >= 2) fills.add(PlanFill(colour(f.optString("color")), num(at, 0) to num(at, 1)))
            }
            if (strokes.isEmpty()) throw AiException("خطة الرسم لا تحتوي أي خط. أعد المحاولة.")
            return DrawPlan(o.optString("title", "رسم").take(40), strokes, fills)
        }
    }
}

/**
 * ينفّذ خطة الرسم داخل محرك ToonCraft نفسه: يُدخل أحداث قلم حقيقية في جلسة المحرك (نفس مسار لمس
 * المستخدم)، فتظهر الضربات بفرشاة المحرك وتدخل في التراجع والطبقات وحفظ المشروع كأي رسم يدوي.
 */
object DrawingBridge {
    private const val POINTER = 7_001UL

    suspend fun run(vm: CanvasViewModel, plan: DrawPlan, control: TaskControl, report: (Float, String) -> Unit) {
        val s = vm.session
        if (vm.showingProjects) {
            report(0.02f, "إنشاء لوحة جديدة")
            withContext(Dispatchers.Main) { vm.create(ProjectConfig("VELRO - ${plan.title}", 2048u, 2048u, 12u, false)) }
            var waited = 0
            while (waited < 20_000 && (vm.showingProjects || vm.opening)) { delay(200); waited += 200; control.checkpoint() }
            if (vm.showingProjects) throw AiException("تعذر فتح اللوحة الجديدة داخل الاستوديو. ${vm.message ?: ""}".trim())
        }
        delay(900)
        withContext(Dispatchers.Main) { s.fit() }
        delay(400)
        ErrorCenter.op("رسم: ${plan.strokes.size} خط و ${plan.fills.size} تعبئة")

        val total = plan.strokes.size + plan.fills.size
        var done = 0
        withContext(Dispatchers.Main) { if (s.toolState().tool != Tool.BRUSH) s.tapTool(Tool.BRUSH) }
        for (stroke in plan.strokes) {
            control.checkpoint()
            withContext(Dispatchers.Main) {
                s.setColour(stroke.color.toUInt())
                s.setBrushSize(when (stroke.width) { "thin" -> 0.16f; "thick" -> 0.42f; else -> 0.28f })
            }
            drawStroke(vm, stroke.pts, control)
            done++
            report(done.toFloat() / total, "رسم الخط $done من ${plan.strokes.size}")
        }
        if (plan.fills.isNotEmpty()) {
            withContext(Dispatchers.Main) { if (s.toolState().tool != Tool.FILL) s.tapTool(Tool.FILL) }
            for (fill in plan.fills) {
                control.checkpoint()
                withContext(Dispatchers.Main) { s.setColour(fill.color.toUInt()) }
                tap(vm, fill.at)
                done++
                report(done.toFloat() / total, "تلوين ${done - plan.strokes.size} من ${plan.fills.size}")
                delay(120)
            }
            withContext(Dispatchers.Main) { if (s.toolState().tool != Tool.BRUSH) s.tapTool(Tool.BRUSH) }
        }
        withContext(Dispatchers.Main) { vm.save(); vm.changed() }
    }

    /** نقطة على اللوحة (0..1) إلى إحداثيات الشاشة عبر خريطة العرض الحالية للمحرك. */
    private suspend fun toScreen(vm: CanvasViewModel, p: Pair<Float, Float>): Pair<Float, Float> = withContext(Dispatchers.Main) {
        val size = vm.session.canvasSize()
        val m = vm.session.viewMap()
        val x = p.first * size.width.toFloat()
        val y = p.second * size.height.toFloat()
        (m[0] * x + m[2] * y + m[4]) to (m[1] * x + m[3] * y + m[5])
    }

    private suspend fun tap(vm: CanvasViewModel, at: Pair<Float, Float>) {
        val (x, y) = toScreen(vm, at)
        withContext(Dispatchers.Main) {
            vm.session.pointerNow(POINTER, Phase.DOWN, PointerKind.PEN, x, y, 0.5f, 0f, 0f, 0f, 0f)
            vm.session.pointerNow(POINTER, Phase.UP, PointerKind.PEN, x, y, 0.5f, 0f, 0f, 0f, 0f)
            vm.changed()
        }
    }

    /** يعيد أخذ العينات بنعومة (Catmull-Rom) ثم يرسل الضربة على دفعات صغيرة ليبقى الرسم سلساً. */
    private suspend fun drawStroke(vm: CanvasViewModel, pts: List<Pair<Float, Float>>, control: TaskControl) {
        val screen = pts.map { toScreen(vm, it) }
        val dense = smooth(screen)
        if (dense.size < 2) return
        val first = dense.first()
        withContext(Dispatchers.Main) {
            vm.session.pointerNow(POINTER, Phase.DOWN, PointerKind.PEN, first.first, first.second, 0.35f, 0f, 0f, 0f, 0f)
        }
        val n = dense.size
        var i = 1
        while (i < n) {
            control.checkpoint()
            val batch = ArrayList<PointerSample>(4)
            var k = 0
            while (k < 4 && i < n) {
                val t = i.toFloat() / (n - 1)
                val pressure = 0.30f + 0.55f * sin(PI * t).toFloat().coerceAtLeast(0f)
                batch.add(PointerSample(dense[i].first, dense[i].second, pressure, 0f, 0f, 0f, 0f))
                i++; k++
            }
            withContext(Dispatchers.Main) { vm.session.pointerMoves(POINTER, PointerKind.PEN, batch) }
            delay(14)
        }
        val last = dense.last()
        withContext(Dispatchers.Main) {
            vm.session.pointerNow(POINTER, Phase.UP, PointerKind.PEN, last.first, last.second, 0.3f, 0f, 0f, 0f, 0f)
            vm.changed()
        }
        delay(40)
    }

    private fun smooth(p: List<Pair<Float, Float>>): List<Pair<Float, Float>> {
        if (p.size < 3) return p
        val out = ArrayList<Pair<Float, Float>>()
        for (i in 0 until p.size - 1) {
            val p0 = p[max(i - 1, 0)]; val p1 = p[i]; val p2 = p[i + 1]; val p3 = p[minOf(i + 2, p.size - 1)]
            val dist = hypot(p2.first - p1.first, p2.second - p1.second)
            val steps = (dist / 6f).toInt().coerceIn(1, 40)
            for (s in 0 until steps) {
                val t = s.toFloat() / steps
                val t2 = t * t; val t3 = t2 * t
                fun cr(a: Float, b: Float, c: Float, d: Float) =
                    0.5f * ((2 * b) + (-a + c) * t + (2 * a - 5 * b + 4 * c - d) * t2 + (-a + 3 * b - 3 * c + d) * t3)
                out.add(cr(p0.first, p1.first, p2.first, p3.first) to cr(p0.second, p1.second, p2.second, p3.second))
            }
        }
        out.add(p.last())
        return out
    }
}
