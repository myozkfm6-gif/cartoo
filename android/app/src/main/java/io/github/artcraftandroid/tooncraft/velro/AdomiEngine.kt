package io.github.artcraftandroid.tooncraft.velro

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.artcraftandroid.tooncraft.canvas.CanvasViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** الصلة بين أدومي واستوديو الرسم: المحرك نفسه، وطريقة الانتقال إلى قسمه. */
class StudioLink(val vm: CanvasViewModel, val showStudio: () -> Unit)

/**
 * عقل قسم أدومي. يعيش في نطاق التطبيق لا الشاشة: الإجابة والرسم يستمران عند التنقل بين الأقسام،
 * والواجهة تقرأ حالته فقط.
 */
object AdomiEngine {
    private val main = Handler(Looper.getMainLooper())
    var conversations by mutableStateOf<List<Conversation>>(emptyList()); private set
    var activeId by mutableStateOf<String?>(null); private set
    var busy by mutableStateOf(false); private set
    var activeTask by mutableStateOf<String?>(null); private set
    var studio: StudioLink? = null
    private var ready = false

    val messages: List<ChatMsg> get() = conversations.firstOrNull { it.id == activeId }?.messages ?: emptyList()

    fun init(c: Context) {
        if (ready) return
        ready = true
        conversations = ChatStore.load().sortedByDescending { it.updated }
        activeId = conversations.firstOrNull()?.id
    }

    fun newConversation() { if (!busy) activeId = null }
    fun select(id: String) { if (!busy) activeId = id }
    fun delete(id: String) {
        if (busy && activeId == id) return
        conversations = conversations.filter { it.id != id }
        if (activeId == id) activeId = conversations.firstOrNull()?.id
        persist()
    }
    fun cancel() { activeTask?.let { TaskCenter.cancel(it) } }

    private val ioScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
    private fun persist() { val snap = conversations; ioScope.launch { ChatStore.save(snap) } }

    private fun mutate(f: (List<Conversation>) -> List<Conversation>) {
        if (Looper.myLooper() == Looper.getMainLooper()) conversations = f(conversations)
        else main.post { conversations = f(conversations) }
    }

    private fun addMsg(convId: String, m: ChatMsg) = mutate { list ->
        list.map { if (it.id == convId) it.copy(messages = it.messages + m, updated = System.currentTimeMillis()) else it }.sortedByDescending { it.updated }
    }

    private fun setText(convId: String, msgId: String, text: String, error: Boolean = false) = mutate { list ->
        list.map { c -> if (c.id != convId) c else c.copy(messages = c.messages.map { if (it.id == msgId) it.copy(text = text, error = error) else it }) }
    }

    private fun norm(s: String) = s.replace(Regex("[\\u064B-\\u0652\\u0640]"), "").replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ى', 'ي').replace('ة', 'ه').trim()

    private val startDraw = Regex("^(ابدا|ابدي|باشر)\\s*(ال)?رسم")
    private val directDraw = Regex("^(?:(?:افتح|روح|شغل|ادخل|دز)\\s+.{0,30}?\\s+)?و?(?:ارسم|ارسمي|ارسملي|ارسم لي)\\s+(.+)")

    fun send(ctx: Context, rawText: String, images: List<Uri>) {
        if (busy) return
        val text = rawText.trim()
        if (text.isEmpty() && images.isEmpty()) return
        var convId = activeId
        if (convId == null) {
            convId = UUID.randomUUID().toString()
            val title = text.take(32).ifBlank { "محادثة بصور" }
            conversations = listOf(Conversation(convId, title, System.currentTimeMillis(), emptyList())) + conversations
            activeId = convId
        }
        val cid = convId
        addMsg(cid, ChatMsg(UUID.randomUUID().toString(), "user", text, System.currentTimeMillis(), images.size))
        ErrorCenter.op("رسالة جديدة إلى أدومي")

        val n = norm(text)
        val memCmd = Regex("^(تذكر|تذكري)\\s*[:：،-]?\\s*(.+)").find(n)
        if (memCmd != null) {
            val original = text.replace(Regex("^\\S+\\s*[:：،-]?\\s*"), "")
            val err = AdomiMemory.add(original)
            addMsg(cid, ChatMsg(UUID.randomUUID().toString(), "assistant", if (err == null) "حفظتها بذاكرتي ✔" else "ما كدرت أحفظها: $err", System.currentTimeMillis(), 0, err != null))
            persist(); return
        }
        val wantsStart = startDraw.containsMatchIn(n)
        val direct = directDraw.find(n)
        val subject = if (wantsStart) null else direct?.groupValues?.get(1)?.trim()
        if (wantsStart || !subject.isNullOrBlank()) startDrawing(ctx, cid, subject, images)
        else startChat(ctx, cid, text, images)
    }

    private fun systemPrompt(): String = AdomiPrefs.persona + AdomiMemory.asPrompt()

    private fun history(cid: String, upTo: Int = 20): List<AiMessage> {
        val c = conversations.firstOrNull { it.id == cid } ?: return emptyList()
        return c.messages.filter { !it.error && it.text.isNotBlank() }.takeLast(upTo).map { AiMessage(it.role, it.text) }
    }

    private fun startChat(ctx: Context, cid: String, text: String, images: List<Uri>) {
        val replyId = UUID.randomUUID().toString()
        addMsg(cid, ChatMsg(replyId, "assistant", "", System.currentTimeMillis()))
        busy = true
        val app = ctx.applicationContext
        val taskId = TaskCenter.launch("chat", "إجابة أدومي") { control ->
            try {
                val pid = AdomiPrefs.providerId
                val encoded = images.map { ImageUtil.toDataUri(app, it) }
                val past = history(cid).dropLast(1) // آخر رسالة للمستخدم تُضاف بصورها أدناه
                val msgs = listOf(AiMessage("system", systemPrompt())) + past + AiMessage("user", text, encoded)
                val acc = StringBuilder()
                var pending = false
                val full = AdomiClient.chat(pid, msgs, useVision = encoded.isNotEmpty()) { piece ->
                    acc.append(piece)
                    if (!pending) { pending = true; main.postDelayed({ pending = false; setText(cid, replyId, acc.toString()) }, 60) }
                }
                control.checkpoint()
                withContext(Dispatchers.Main) { setText(cid, replyId, full) }
                null
            } catch (e: kotlinx.coroutines.CancellationException) {
                withContext(Dispatchers.Main + kotlinx.coroutines.NonCancellable) { setText(cid, replyId, messages.firstOrNull { it.id == replyId }?.text.orEmpty().ifBlank { "أوقفت الرد." }) }
                throw e
            } catch (e: Throwable) {
                val msg = if (e is AiException) e.message ?: "فشل الطلب" else "حدث خطأ غير متوقع: ${e.message ?: e.javaClass.simpleName}"
                ErrorCenter.record("أدومي", "فشل المحادثة", Severity.ERROR, msg, e)
                withContext(Dispatchers.Main) { setText(cid, replyId, msg, error = true) }
                throw e
            } finally {
                withContext(Dispatchers.Main + kotlinx.coroutines.NonCancellable) { busy = false; activeTask = null; persist() }
            }
        }
        activeTask = taskId
    }

    private val plannerPrompt = """You are a professional 2D cartoon animation artist. Reply with ONE JSON object only (no prose, no markdown fences) describing a drawing on a SQUARE canvas. Coordinates are normalised 0..1 (x to the right, y downward).
Style: hand-drawn 2D animation / cartoon, flowing organic curved outlines with a slightly imperfect hand-made feel, expressive and appealing character design, flat cartoon colours. NOT geometric primitives, NOT ruler-straight lines (use straight lines only where the subject truly is straight).
Rules:
- Use many points per stroke (14 to 40) so the curve is smooth. Close a shape by repeating its first point.
- Draw in this order: large background shapes, main outlines, then details (eyes, mouth, fur, leaves, windows).
- The main subject fills about 70% of the canvas and is centred.
- After the strokes, list "fills": ONE point strictly INSIDE each closed region, with its flat colour. Include the background by filling a point near a corner. A fill only works if its region is closed by strokes.
- Max 60 strokes and 40 fills.
Schema: {"title":"short name","strokes":[{"color":"#RRGGBB","w":"thin|normal|thick","pts":[[x,y],[x,y]]}],"fills":[{"color":"#RRGGBB","at":[x,y]}]}"""

    private fun startDrawing(ctx: Context, cid: String, subject: String?, images: List<Uri>) {
        val link = studio
        val stateId = UUID.randomUUID().toString()
        if (link == null) {
            addMsg(cid, ChatMsg(stateId, "assistant", "استوديو الرسم غير جاهز حالياً. أعد فتح التطبيق وحاول مرة ثانية.", System.currentTimeMillis(), 0, true))
            ErrorCenter.record("أدومي", "الرسم", Severity.ERROR, "محاولة رسم قبل جاهزية محرك الاستوديو")
            return
        }
        addMsg(cid, ChatMsg(stateId, "assistant", "أجهّز خطة الرسم…", System.currentTimeMillis()))
        busy = true
        val app = ctx.applicationContext
        val title = "رسم: ${subject ?: "حسب نقاشنا"}".take(48)
        val taskId = TaskCenter.launch("draw", title) { control ->
            try {
                val pid = AdomiPrefs.providerId
                val encoded = images.map { ImageUtil.toDataUri(app, it) }
                val userAsk = if (subject != null) "ارسم: $subject بأسلوب أنيميشن ثنائي الأبعاد." else "ارسم الآن حسب كل ما اتفقنا عليه في هذه المحادثة بأسلوب أنيميشن ثنائي الأبعاد."
                val ctxMsgs = if (subject == null) history(cid, 14).dropLast(1) else emptyList()
                val msgs = listOf(AiMessage("system", plannerPrompt + AdomiMemory.asPrompt())) + ctxMsgs + AiMessage("user", userAsk, encoded)
                TaskCenter.update(control.id, 0.05f, "طلب خطة الرسم من النموذج")
                val reply = AdomiClient.chat(pid, msgs, useVision = encoded.isNotEmpty(), maxTokens = 4000, temperature = 0.6f)
                control.checkpoint()
                val plan = DrawPlan.parse(reply)
                withContext(Dispatchers.Main) {
                    setText(cid, stateId, "الخطة جاهزة: «${plan.title}» (${plan.strokes.size} خط، ${plan.fills.size} تعبئة). فتحت استوديو الرسم وأبدأ الآن…")
                    link.showStudio()
                }
                DrawingBridge.run(link.vm, plan, control) { p, note ->
                    TaskCenter.update(control.id, 0.1f + 0.9f * p, note)
                }
                withContext(Dispatchers.Main) { setText(cid, stateId, "انتهى تنفيذ الرسم «${plan.title}» داخل الاستوديو. افتح قسم الاستوديو لتراجعه وتعدّل عليه بالفرش والطبقات.") }
                "رسم ${plan.title}"
            } catch (e: kotlinx.coroutines.CancellationException) {
                withContext(Dispatchers.Main + kotlinx.coroutines.NonCancellable) { setText(cid, stateId, "أوقفت الرسم. ما رُسم حتى الآن يبقى على اللوحة ويمكنك إكماله.") }
                throw e
            } catch (e: Throwable) {
                val msg = if (e is AiException) e.message ?: "فشل الرسم" else "تعذر إكمال الرسم: ${e.message ?: e.javaClass.simpleName}"
                ErrorCenter.record("الرسم", "فشل تنفيذ الرسم", Severity.ERROR, msg, e)
                withContext(Dispatchers.Main) { setText(cid, stateId, msg, error = true) }
                throw e
            } finally {
                withContext(Dispatchers.Main + kotlinx.coroutines.NonCancellable) { busy = false; activeTask = null; persist() }
            }
        }
        activeTask = taskId
    }
}
