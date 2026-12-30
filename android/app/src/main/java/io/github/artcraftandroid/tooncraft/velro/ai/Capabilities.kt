package io.github.artcraftandroid.tooncraft.velro.ai

import io.github.artcraftandroid.tooncraft.velro.draw.PlanText
import io.github.artcraftandroid.tooncraft.velro.tools.ToolCommands

/**
 * فحص قدرات النموذج المختار قبل الاعتماد عليه: محادثة، صيغة خطة الرسم، أوامر الاستوديو، الرؤية.
 * يستقبل دالة الإرسال من الخارج لتبقى الفحوص قابلة للاختبار بلا شبكة.
 */
object Capabilities {
    data class Check(val name: String, val ok: Boolean, val note: String)

    /** [ask] يرسل (نظام، مستخدم، صورة اختيارية بصيغة data URI) ويعيد الرد. */
    suspend fun run(hasVision: Boolean, ask: suspend (String, String, String?) -> String): List<Check> {
        val out = ArrayList<Check>()
        suspend fun probe(name: String, block: suspend () -> Check) {
            out += runCatching { block() }.getOrElse { e ->
                if (e is kotlinx.coroutines.CancellationException) throw e
                Check(name, false, e.message ?: e.javaClass.simpleName)
            }
        }
        probe("المحادثة") {
            val r = ask("Reply with exactly one word.", "Say: ready", null)
            Check("المحادثة", r.isNotBlank(), if (r.isBlank()) "رد فارغ" else "يرد")
        }
        probe("خطة الرسم") {
            val r = ask(
                "Reply ONLY with stroke lines, no other text:\nS <#RRGGBB> <thin|normal|thick> x,y x,y x,y ...\nCanvas 1000 wide x 1000 tall, integers.",
                "Draw a circle centred at 500,500 with radius 200 as one closed stroke of 16 points.", null,
            )
            val p = PlanText.parse(r)
            val n = p.strokes.sumOf { it.points.size }
            evaluatePlan(p.strokes.size, n)
        }
        probe("أوامر الاستوديو") {
            val r = ask(ToolCommands.prompt(), "اختر الفرشاة واجعل اللون أحمر #FF0000", null)
            val parsed = ToolCommands.parse(r)
            val good = parsed.calls.count { ToolCommands.validate(it) == null }
            Check("أوامر الاستوديو", good > 0, if (good > 0) "أعاد $good أمراً صالحاً" else "لم يستخدم صيغة الأوامر؛ الدردشة تعمل لكن التحكم بالاستوديو ضعيف")
        }
        if (hasVision) probe("الرؤية") {
            val r = ask("Answer with one English colour word.", "What colour is this image?", RED_PIXEL)
            val ok = r.contains("red", true) || r.contains("أحمر")
            Check("الرؤية", ok, if (ok) "يقرأ الصور" else "لم يتعرف على صورة اختبار حمراء: «${r.take(40)}»")
        } else out += Check("الرؤية", false, "لم يُحدَّد نموذج رؤية؛ تحليل الصور سيستخدم النموذج العادي إن دعمه")
        return out
    }

    fun evaluatePlan(strokes: Int, points: Int): Check = when {
        strokes == 0 -> Check("خطة الرسم", false, "لم يُرجع ضربات بالصيغة المطلوبة: الرسم سيفشل مع هذا النموذج، اختر نموذجاً أقوى")
        points < 6 -> Check("خطة الرسم", false, "ضربات قليلة النقاط ($points): الرسم سيكون ضعيفاً")
        else -> Check("خطة الرسم", true, "$strokes ضربة، $points نقطة: مناسب للرسم")
    }

    /** صورة 8×8 حمراء (PNG). */
    private const val RED_PIXEL = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAgAAAAICAIAAABLbSncAAAAEklEQVR4nGP4z8CAFWEXHbQSACj/P8Fu7N9hAAAAAElFTkSuQmCC"
}
