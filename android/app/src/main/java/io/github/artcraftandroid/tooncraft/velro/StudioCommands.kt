package io.github.artcraftandroid.tooncraft.velro

import io.github.artcraftandroid.tooncraft.canvas.CanvasViewModel
import io.github.artcraftandroid.tooncraft.core.AgentOutcome
import io.github.artcraftandroid.tooncraft.core.AgentPoint
import io.github.artcraftandroid.tooncraft.core.AgentState
import io.github.artcraftandroid.tooncraft.core.ProjectConfig
import io.github.artcraftandroid.tooncraft.core.Tool
import io.github.artcraftandroid.tooncraft.velro.draw.InkPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** نتيجة أمر واحد على المحرك، تُسجَّل كما هي. */
data class CommandResult(val ok: Boolean, val note: String)

class StudioException(message: String) : Exception(message)

/**
 * طبقة الأوامر الوحيدة التي يلمس بها أدومي محرك ToonCraft.
 *
 * كل أمر: يتحقق من مدخلاته ومن حالة المحرك (لوحة مفتوحة، لا تشغيل، طبقة غير مقفلة)، ثم ينفّذ عبر
 * واجهات المحرك الحقيقية (agent_* في crates/core/src/agent_api.rs) بإحداثيات اللوحة مباشرة لا الشاشة،
 * ثم يتحقق من النتيجة (خطوات التراجع ورقم مراجعة الصورة) ويسجلها في سجل العمليات.
 * [lock] يمنع عمليتين لأدومي على اللوحة نفسها في وقت واحد.
 */
class StudioCommands(private val vm: CanvasViewModel) {
    private val s get() = vm.session

    suspend fun <T> exclusive(block: suspend StudioCommands.() -> T): T {
        // المهام على اللوحة تُنفَّذ بالتتابع: المهمة الجديدة تنتظر دورها (ويمكن إلغاؤها وهي تنتظر) بدل أن تفشل.
        if (lock.isLocked) io.github.artcraftandroid.tooncraft.velro.ErrorCenter.op("مهمة تنتظر انتهاء عملية أخرى على اللوحة")
        return lock.withLock { block() }
    }

    private suspend fun <T> main(f: () -> T): T = withContext(Dispatchers.Main) { f() }

    suspend fun state(): AgentState = main { s.agentState() }

    /** يفتح لوحة إن لم تكن مفتوحة. [w]×[h] بكسل. */
    suspend fun ensureCanvas(title: String, w: UInt = 1920u, h: UInt = 1080u, fps: UInt = 24u, fresh: Boolean = false, checkpoint: suspend () -> Unit) {
        if (fresh && !vm.showingProjects && !vm.opening) {
            // مشروع جديد بالمقاس المختار: يُحفظ المفتوح أولاً ثم يُغلق
            log("حفظ المشروع المفتوح وإنشاء مشروع جديد ${w}×${h}")
            main { vm.toProjects() }
            var waited = 0
            while (waited < 60_000 && (!vm.showingProjects || vm.leaving)) { delay(200); waited += 200; checkpoint() }
            if (!vm.showingProjects) throw StudioException("تعذر حفظ المشروع المفتوح والانتقال لمشروع جديد.")
        }
        if (!vm.showingProjects && !vm.opening) return
        if (vm.showingProjects && !vm.opening) {
            main { vm.create(ProjectConfig("VELRO - ${title.take(40)}", w, h, fps, false)) }
        }
        var waited = 0
        while (waited < 30_000 && (vm.showingProjects || vm.opening)) { delay(200); waited += 200; checkpoint() }
        if (vm.showingProjects) throw StudioException("تعذر فتح لوحة الرسم. ${vm.message ?: ""}".trim())
        delay(300)
        log("فتح لوحة جديدة ${w}×${h}")
    }

    suspend fun useTool(tool: Tool): CommandResult {
        val now = main { s.toolState().tool }
        if (now != tool) main { s.tapTool(tool) }
        val after = main { s.toolState().tool }
        return result(after == tool, "الأداة: ${tool.name}")
    }

    suspend fun setColour(rgb: Int): CommandResult {
        val c = (rgb and 0xFFFFFF).toUInt()
        main { s.setColour(c) }
        val got = main { s.agentState().colour }
        return result(got == c, "اللون #${Integer.toHexString(rgb and 0xFFFFFF).padStart(6, '0')}")
    }

    suspend fun setBrushPx(px: Float): CommandResult {
        if (!px.isFinite() || px <= 0f || px > 2000f) return result(false, "حجم الفرشاة غير صالح: $px")
        val got = main { s.agentSetBrushPx(px) }
        return CommandResult(true, "حجم الفرشاة ${"%.1f".format(got)} بكسل (المطلوب ${"%.1f".format(px)})").also { log(it.note) }
    }

    /** طبقة جديدة فوق المحددة، وتصبح هي المحددة. */
    suspend fun addLayer(name: String): UInt {
        val i = main { s.agentAddLayer(name) } ?: throw StudioException("تعذر إضافة طبقة «$name» في هذا الإطار.")
        log("طبقة جديدة «$name» رقم $i")
        return i
    }

    /**
     * قبل أي رسم أو تلوين: طبقة محددة موجودة ومرئية وغير مقفلة، وإلا تُجهَّز واحدة. لا يفك قفل طبقة
     * قفلها المستخدم ولا يرسم على طبقة مخفية: يضيف طبقة جديدة له بدلاً منها. يعيد سبب التغيير إن وُجد.
     */
    suspend fun ensureDrawable(): String? {
        val st = state()
        val sel = st.layers.firstOrNull { it.selected }
        return when {
            st.layers.isEmpty() -> { addLayer("طبقة أدومي"); "لا توجد طبقة في هذا الإطار، فأنشأت «طبقة أدومي»" }
            sel == null -> { selectLayer(st.layers.last().index); "لا طبقة محددة، فحددت الطبقة العليا" }
            sel.locked || !sel.visible -> {
                val why = if (sel.locked) "مقفلة" else "مخفية"
                addLayer("طبقة أدومي")
                "الطبقة «${sel.name}» $why، فرسمت على طبقة جديدة «طبقة أدومي» ولم ألمس طبقتك"
            }
            else -> null
        }?.also { log(it) }
    }

    suspend fun selectLayer(index: UInt): CommandResult = result(main { s.agentSelectLayer(index) }, "تحديد الطبقة $index")

    suspend fun setFillReference(index: UInt, on: Boolean): CommandResult =
        result(main { s.agentSetFillReference(index, on) }, if (on) "الطبقة $index مرجع للتلوين" else "إلغاء مرجع التلوين")

    /** ضربة واحدة بالأداة الحالية، بكسلات اللوحة: خطوة تراجع واحدة. */
    suspend fun stroke(points: List<InkPoint>): AgentOutcome {
        val pts = points.map { AgentPoint(it.x, it.y, it.pressure) }
        val out = main { s.agentStroke(pts).also { vm.changed() } }
        if (!out.ok) log("ضربة رُفضت: ${reasonAr(out.reason)}")
        return out
    }

    suspend fun tap(x: Float, y: Float): AgentOutcome {
        val out = main { s.agentTap(x, y).also { vm.changed() } }
        if (!out.ok) log("نقرة رُفضت عند ${x.toInt()},${y.toInt()}: ${reasonAr(out.reason)}")
        return out
    }

    suspend fun undo(): CommandResult {
        val before = main { s.agentState().undoSteps }
        main { s.undo(); vm.changed() }
        val after = main { s.agentState().undoSteps }
        return result(after < before, "تراجع")
    }

    suspend fun save() { main { vm.save(); vm.changed() } }

    /** إطار بإطار: رسم الإطار الحالي يبقى [hold] إطاراً ونسخة منه بعده، والإطار الحالي ينتقل للنسخة. */
    suspend fun duplicateHeld(hold: Int): CommandResult =
        result(main { s.agentDuplicateDrawingHeld(hold.coerceIn(1, 240).toUInt()).also { vm.changed() } }, "نسخة الإطار ${main { s.agentState().frame }}")

    /** يحرك طبقة الرسم [index] في الإطار الحالي بالبكسل (خطوة تراجع واحدة). */
    suspend fun moveLayer(index: UInt, dx: Float, dy: Float): CommandResult =
        result(main { s.agentMoveLayer(index, dx, dy).also { vm.changed() } }, "تحريك الطبقة $index بمقدار ${dx.toInt()},${dy.toInt()}")

    /** يمسح طبقة الرسم [index] في الإطار الحالي فقط (لإعادة رسم وضعية جديدة على نسخة الإطار). */
    suspend fun clearLayer(index: UInt): CommandResult =
        result(main { s.agentClearLayer(index).also { vm.changed() } }, "مسح الطبقة $index في الإطار الحالي")

    suspend fun setFps(fps: Int) { main { s.setFps(fps.coerceIn(1, 60).toUInt()); vm.changed() } }
    suspend fun goToFirstFrame() { main { s.goToFrame(0u); vm.changed() } }

    private fun result(ok: Boolean, note: String) = CommandResult(ok, note).also { log((if (ok) "✔ " else "✘ ") + note) }

    private fun log(t: String) = ErrorCenter.op("الاستوديو: $t")

    companion object {
        private val lock = Mutex()
        val busy: Boolean get() = lock.isLocked

        fun reasonAr(r: String) = when (r) {
            "no_points" -> "لا نقاط"
            "too_many_points" -> "نقاط كثيرة جداً"
            "not_finite" -> "إحداثيات غير صالحة"
            "outside" -> "خارج اللوحة"
            "playing" -> "التشغيل يعمل"
            "no_tool" -> "لا أداة في اليد"
            "refused" -> "رفض المحرك (طبقة مقفلة أو مخفية؟)"
            "unchanged" -> "لم تتغير الصورة"
            else -> r
        }
    }
}
