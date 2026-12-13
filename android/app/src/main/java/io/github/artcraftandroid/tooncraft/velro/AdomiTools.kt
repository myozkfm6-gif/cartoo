package io.github.artcraftandroid.tooncraft.velro

import io.github.artcraftandroid.tooncraft.canvas.CanvasViewModel
import io.github.artcraftandroid.tooncraft.core.LayerAction
import io.github.artcraftandroid.tooncraft.core.Tool
import io.github.artcraftandroid.tooncraft.velro.draw.PPoint
import io.github.artcraftandroid.tooncraft.velro.draw.PlanText
import io.github.artcraftandroid.tooncraft.velro.draw.StrokeShaper
import io.github.artcraftandroid.tooncraft.velro.draw.StrokeWeight
import io.github.artcraftandroid.tooncraft.velro.tools.ToolCall
import io.github.artcraftandroid.tooncraft.velro.tools.ToolCommands
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** نتيجة تنفيذ أمر من أوامر أدومي، تُعرض للمستخدم وتُسجَّل. */
data class ToolResult(val call: ToolCall, val ok: Boolean, val note: String)

/**
 * ينفّذ أوامر أدومي («CMD ...») على المحرك عبر [StudioCommands]: يتحقق من كل أمر، يرفض الحساس منها
 * إلا بعد تأكيد المستخدم، ويعيد نتيجة كل أمر كما حدثت فعلاً في المحرك.
 */
object AdomiTools {
    /** حالة الاستوديو كنص قصير يُضاف لتعليمات أدومي، ليعرف الأداة واللون والطبقات قبل أن يأمر. */
    suspend fun describe(vm: CanvasViewModel): String = withContext(Dispatchers.Main) {
        if (vm.showingProjects || vm.opening) return@withContext "\nSTUDIO STATE: no canvas is open (drawing commands open a new 1920x1080 canvas)."
        val st = vm.session.agentState()
        val layers = st.layers.withIndex().joinToString("; ") { (i, l) ->
            "${i + 1}=${l.name}${if (l.selected) " (selected)" else ""}${if (!l.visible) " (hidden)" else ""}${if (l.locked) " (locked)" else ""}"
        }
        "\nSTUDIO STATE: canvas ${st.canvasWidth}x${st.canvasHeight}, tool ${st.tool.name.lowercase()}, colour #${Integer.toHexString(st.colour.toInt()).padStart(6, '0')}, brush ${"%.1f".format(st.brushSizePx)}px, frame ${st.frame + 1u}, playing ${st.playing}, layers (top first): $layers."
    }

    fun needsConfirm(calls: List<ToolCall>) = calls.filter { ToolCommands.spec(it.name)?.sensitive == true }

    suspend fun run(vm: CanvasViewModel, calls: List<ToolCall>, confirmed: Boolean, checkpoint: suspend () -> Unit): List<ToolResult> {
        val cmd = StudioCommands(vm)
        return cmd.exclusive {
            val out = ArrayList<ToolResult>()
            for (c in calls) {
                checkpoint()
                val bad = ToolCommands.validate(c)
                val r = when {
                    bad != null -> ToolResult(c, false, bad)
                    ToolCommands.spec(c.name)?.sensitive == true && !confirmed -> ToolResult(c, false, "يحتاج تأكيدك")
                    else -> runCatching { one(this, vm, c) }.getOrElse { ToolResult(c, false, it.message ?: it.javaClass.simpleName) }
                }
                ErrorCenter.op("أمر أدومي ${c.raw.take(60)} → ${if (r.ok) "نجح" else "فشل: ${r.note}"}")
                out.add(r)
            }
            if (out.any { it.ok && !ToolCommands.isDevice(it.call.name) }) save()
            out
        }
    }

    private suspend fun main(f: () -> Unit) = withContext(Dispatchers.Main) { f() }

    private suspend fun layerAt(cmd: StudioCommands, n: Int): UInt {
        var layers = cmd.state().layers
        // إطار بلا طبقات: تُنشأ الأولى بدل أمر لطبقة غير موجودة
        if (layers.isEmpty() && n == 1) { cmd.addLayer("طبقة أدومي"); layers = cmd.state().layers }
        return layers.getOrNull(n - 1)?.index ?: throw StudioException(
            if (layers.isEmpty()) "لا توجد طبقات في هذا الإطار بعد. قل «أضف طبقة» أولاً."
            else "لا توجد طبقة رقم $n؛ في هذا الإطار ${layers.size} ${if (layers.size == 1) "طبقة" else "طبقات"} فقط.")
    }

    private suspend fun one(cmd: StudioCommands, vm: CanvasViewModel, c: ToolCall): ToolResult {
        val s = vm.session
        fun ok(note: String) = ToolResult(c, true, note)
        fun no(note: String) = ToolResult(c, false, note)
        if (ToolCommands.isDevice(c.name)) {
            val r = io.github.artcraftandroid.tooncraft.velro.device.DeviceTools.run(vm.getApplication(), c)
            return ToolResult(c, r.ok, r.note)
        }
        val needsCanvas = c.name !in setOf("save")
        if (needsCanvas) cmd.ensureCanvas("أدومي") {}
        val a = c.args
        return when (c.name) {
            "tool" -> {
                val t = Tool.valueOf(ToolCommands.toolName(a[0])!!)
                cmd.useTool(t).let { ToolResult(c, it.ok, it.note) }
            }
            "colour" -> cmd.setColour(PlanText.colour(a[0])!!).let { ToolResult(c, it.ok, it.note) }
            "size" -> cmd.setBrushPx(a[0].toFloat()).let { ToolResult(c, it.ok, it.note) }
            "layer.add" -> { val i = cmd.addLayer(a.joinToString(" ").ifBlank { "طبقة أدومي" }); ok("طبقة جديدة رقم ${cmd.state().layers.indexOfFirst { it.index == i } + 1}") }
            "layer.select" -> cmd.selectLayer(layerAt(cmd, a[0].toInt())).let { ToolResult(c, it.ok, "تحديد الطبقة ${a[0]}") }
            "layer.hide", "layer.show" -> {
                val i = layerAt(cmd, a[0].toInt()); val show = c.name == "layer.show"
                main { s.setDrawingLayerVisible(i, show); vm.changed() }
                val now = cmd.state().layers.firstOrNull { it.index == i }?.visible
                if (now == show) ok(if (show) "أظهرت الطبقة ${a[0]}" else "أخفيت الطبقة ${a[0]}") else no("لم تتغير الطبقة")
            }
            "layer.rename" -> {
                val i = layerAt(cmd, a[0].toInt()); val name = a.drop(1).joinToString(" ").take(60)
                main { s.renameDrawingLayer(i, name); vm.changed() }
                ok("سمّيت الطبقة ${a[0]} «$name»")
            }
            "layer.opacity" -> { main { s.setDrawingLayerOpacity(a[0].toFloat() / 100f); vm.changed() }; ok("شفافية الطبقة ${a[0]}%") }
            "layer.clear", "layer.delete" -> {
                val i = layerAt(cmd, a[0].toInt())
                val done = withContext(Dispatchers.Main) { s.layerAction(i, if (c.name == "layer.clear") LayerAction.CLEAR else LayerAction.DELETE).also { vm.changed() } }
                if (done) ok(if (c.name == "layer.clear") "مسحت الطبقة ${a[0]} (يمكن التراجع)" else "حذفت الطبقة ${a[0]} (يمكن التراجع)") else no("رفض المحرك العملية")
            }
            "line", "rect", "circle", "ellipse", "stroke" -> { val why = cmd.ensureDrawable(); shape(cmd, c).let { r -> if (why != null) r.copy(note = r.note + " ($why)") else r } }
            "fill" -> {
                cmd.ensureDrawable()
                val p = PlanText.points(a[0]).first()
                a.getOrNull(1)?.let { PlanText.colour(it) }?.let { cmd.setColour(it) }
                cmd.useTool(Tool.FILL)
                val st = cmd.state(); val scale = st.canvasWidth.toFloat() / 1000f
                val r = cmd.tap(p.x * scale, p.y * scale)
                if (r.ok) ok("تلوين عند ${p.x.toInt()},${p.y.toInt()}") else no("لم يُلوَّن: ${StudioCommands.reasonAr(r.reason)} (المنطقة غير مغلقة؟)")
            }
            "undo", "redo" -> {
                val n = a.getOrNull(0)?.toInt() ?: 1
                var done = 0
                repeat(n) { if (withContext(Dispatchers.Main) { (if (c.name == "undo") s.undo() else s.redo()).also { vm.changed() } }) done++ }
                if (done > 0) ok("${if (c.name == "undo") "تراجع" else "إعادة"} $done خطوة") else no("لا شيء ل${if (c.name == "undo") "لتراجع" else "لإعادة"}")
            }
            "frame" -> { main { s.goToFrame((a[0].toInt() - 1).toUInt()); vm.changed() }; ok("الإطار ${cmd.state().frame + 1u}") }
            "frame.next" -> { main { s.nextFrame(); vm.changed() }; ok("الإطار ${cmd.state().frame + 1u}") }
            "frame.prev" -> { main { s.previousFrame(); vm.changed() }; ok("الإطار ${cmd.state().frame + 1u}") }
            "drawing.duplicate" -> { main { s.duplicateDrawing(); vm.changed() }; ok("نسخت رسم الإطار") }
            "drawing.delete" -> { main { s.deleteDrawing(); vm.changed() }; ok("حذفت رسم الإطار (يمكن التراجع)") }
            "play" -> { main { s.playPause(); vm.changed() }; ok(if (cmd.state().playing) "بدأ التشغيل" else "توقف التشغيل") }
            "fps" -> { main { s.setFps(a[0].toUInt()); vm.changed() }; ok("السرعة ${a[0]} إطار/ثانية") }
            "onion" -> { main { s.setOnionSkin(a[0].lowercase() == "on"); vm.changed() }; ok("قشرة البصل ${if (a[0].lowercase() == "on") "مفعلة" else "معطلة"}") }
            "fit" -> { main { s.fit(); vm.changed() }; ok("ملاءمة اللوحة") }
            "save" -> { cmd.save(); ok("حفظت المشروع") }
            "spring" -> {
                val (st, dm, gr) = ToolCommands.springPreset(a[0])!!
                val r = withContext(Dispatchers.Main) { s.agentSpringBones(st, dm, gr).also { vm.changed() } }
                if (r.ok) ok("فيزياء ${a[0]}: ${r.bones} عظمة × ${r.frames} إطار (خطوة تراجع واحدة)")
                else no(when (r.reason) {
                    "no_rig" -> "لا يوجد مؤثر عظام محدد"
                    "no_bone" -> "حدد العظمة الأولى في الخصلة بأداة العظام"
                    "too_short" -> "الطبقة إطار واحد؛ تحتاج حركة على عدة إطارات"
                    else -> "لم يتغير شيء"
                })
            }
            else -> no("أمر غير معروف")
        }
    }

    private fun weightOf(t: String?) = t?.let { StrokeWeight.parse(it) }

    private suspend fun shape(cmd: StudioCommands, c: ToolCall): ToolResult {
        val a = c.args
        val st = cmd.state()
        val scale = st.canvasWidth.toFloat() / 1000f
        val (pts, weight) = when (c.name) {
            "line" -> listOf(PlanText.points(a[0]).first(), PlanText.points(a[1]).first()) to weightOf(a.getOrNull(2))
            "rect" -> {
                val p = PlanText.points(a[0]).first(); val q = PlanText.points(a[1]).first()
                listOf(PPoint(p.x, p.y), PPoint(q.x, p.y), PPoint(q.x, q.y), PPoint(p.x, q.y), PPoint(p.x, p.y)) to weightOf(a.getOrNull(2))
            }
            "circle", "ellipse" -> {
                val ctr = PlanText.points(a[0]).first()
                val rx = a[1].toFloat(); val ry = if (c.name == "ellipse") a[2].toFloat() else rx
                (0..48).map { i -> val t = 2 * PI * i / 48; PPoint(ctr.x + rx * cos(t).toFloat(), ctr.y + ry * sin(t).toFloat()) } to
                    weightOf(a.getOrNull(if (c.name == "ellipse") 3 else 2))
            }
            else -> {
                val w = weightOf(a.firstOrNull())
                PlanText.points((if (w != null) a.drop(1) else a).joinToString(" ")) to w
            }
        }
        val tool = st.tool
        if (tool != Tool.BRUSH && tool != Tool.ERASER) cmd.useTool(Tool.BRUSH)
        // حجم الخط ثابت حسب إعداد أدومي (الافتراضي 8 بكسل)؛ السماكة المطلوبة تغيّر الضغط فقط
        cmd.setBrushPx(AdomiPrefs.lineSize)
        val w = weight ?: StrokeWeight.NORMAL
        val ink = StrokeShaper(scale, spacing = (2f * scale).coerceIn(1.5f, 4f)).let { sh ->
            // الأشكال الهندسية بضغط ثابت تقريباً (الأداة نفسها تحدد الشكل النهائي)
            if (c.name == "stroke") sh.shape(pts, w) else sh.shape(pts.map { it.copy(p = 0.8f) }, w)
        }
        val r = cmd.stroke(ink)
        return ToolResult(c, r.ok, if (r.ok) "رسمت ${c.name} (${r.pointsUsed} نقطة)" else "رُفض الرسم: ${StudioCommands.reasonAr(r.reason)}")
    }
}
