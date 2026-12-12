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
    /** أوامر حساسة تنتظر تأكيد المستخدم (محادثة، أوامر). */
    private var pendingCmds: Pair<String, List<io.github.artcraftandroid.tooncraft.velro.tools.ToolCall>>? = null

    val messages: List<ChatMsg> get() = conversations.firstOrNull { it.id == activeId }?.messages ?: emptyList()

    /** طلب رسم ينتظر خيارات البطاقة في المحادثة. */
    data class DrawCard(val cid: String, val subject: String?, val images: List<Uri>, val understood: String)
    var drawCard by mutableStateOf<DrawCard?>(null); private set

    /**
     * يرسم مباشرة بما فهمه من الجملة (الحركة فريم باي فريم، الأسلوب، الاتجاه، المقاس)، ويعرض البطاقة فقط
     * لما يطلبها المستخدم («بطاقة»، «خيارات») أو إن فعّلها دائماً من الإعدادات.
     */
    private fun requestDraw(ctx: Context, cid: String, subject: String?, images: List<Uri>) {
        val Opt = io.github.artcraftandroid.tooncraft.velro.draw.art.DrawOptions
        if (studio == null || !(AdomiPrefs.drawCard || Opt.wantsCard(subject))) { startDrawing(ctx, cid, subject, images, opts = Opt.fromText(subject)); return }
        val Art = io.github.artcraftandroid.tooncraft.velro.draw.art.Composer
        val understood = if (subject != null && Art.understands(subject)) Art.describe(Art.parse(subject)) else subject ?: "ما اتفقنا عليه"
        drawCard = DrawCard(cid, subject, images, understood)
        addMsg(cid, ChatMsg(UUID.randomUUID().toString(), "assistant", "فهمت: «$understood». اختر من البطاقة تحت الشخصية والخلفية والتعبير والأسلوب والتحريك، أو اتركها «تلقائي»، ثم اضغط «ابدأ الرسم».", System.currentTimeMillis()))
        persist()
    }

    fun startCard(ctx: Context, opts: io.github.artcraftandroid.tooncraft.velro.draw.art.DrawOptions) {
        val c = drawCard ?: return
        if (busy) return
        drawCard = null
        startDrawing(ctx, c.cid, c.subject, c.images, null, opts)
    }

    /** مشاريع المستخدم المحفوظة (المستوى الأعلى من مكتبة المشاريع) لزر «اختيار مشروع للتعديل». */
    fun savedProjects(): List<io.github.artcraftandroid.tooncraft.core.LibraryItem> = studio?.vm?.library?.let { lib ->
        runCatching { lib.view().items.filter { it.kind == io.github.artcraftandroid.tooncraft.core.ItemKind.PROJECT } }.getOrDefault(emptyList())
    } ?: emptyList()

    /**
     * يفتح مشروعاً محفوظاً ليعدّله أدومي: نسخة احتياطية من ملفه أولاً، ثم يحفظ المفتوح ويفتح المختار.
     * أدومي بعدها يرسم على طبقات جديدة فقط ولا يلمس طبقات المستخدم، وكل خطوة قابلة للتراجع.
     */
    fun editProject(ctx: Context, item: io.github.artcraftandroid.tooncraft.core.LibraryItem) {
        val link = studio ?: return
        if (busy) return
        val cid = activeId ?: UUID.randomUUID().toString().also { id ->
            conversations = listOf(Conversation(id, "تعديل: ${item.name}".take(32), System.currentTimeMillis(), emptyList())) + conversations
            activeId = id
        }
        val msgId = UUID.randomUUID().toString()
        addMsg(cid, ChatMsg(msgId, "assistant", "أجهّز «${item.name}» للتعديل…", System.currentTimeMillis()))
        busy = true
        val app = ctx.applicationContext
        activeTask = TaskCenter.launch("project", "فتح مشروع للتعديل") { control ->
            try {
                val vm = link.vm
                val path = withContext(Dispatchers.Main) {
                    (vm.library.tap(item.id) as? io.github.artcraftandroid.tooncraft.core.TapOutcome.OpenProject)?.path
                } ?: throw StudioException("تعذر الوصول إلى ملف المشروع «${item.name}».")
                // نسخة احتياطية قبل أي تعديل
                val src = java.io.File(path)
                val dir = java.io.File(app.filesDir, "velro-backups").apply { mkdirs() }
                val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US).format(java.util.Date())
                val dst = java.io.File(dir, "${src.nameWithoutExtension}-$stamp" + (if (src.extension.isNotEmpty()) ".${src.extension}" else ""))
                withContext(Dispatchers.IO) { if (src.isDirectory) src.copyRecursively(dst, overwrite = true) else src.copyTo(dst, overwrite = true) }
                ErrorCenter.op("نسخة احتياطية قبل التعديل: ${dst.name}")
                // قديمة لا تتراكم: نُبقي آخر 10 نسخ
                dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(10)?.forEach { it.deleteRecursively() }
                StudioCommands(vm).exclusive {
                    if (!vm.showingProjects) {
                        withContext(Dispatchers.Main) { vm.toProjects() }
                        var waited = 0
                        while (waited < 60_000 && (!vm.showingProjects || vm.leaving)) { kotlinx.coroutines.delay(200); waited += 200; control.checkpoint() }
                        if (!vm.showingProjects) throw StudioException("تعذر حفظ المشروع المفتوح قبل فتح «${item.name}».")
                    }
                    withContext(Dispatchers.Main) { vm.message = null; vm.open(path) }
                    var waited = 0
                    while (waited < 60_000 && (vm.showingProjects || vm.opening) && vm.message == null) { kotlinx.coroutines.delay(200); waited += 200; control.checkpoint() }
                    kotlinx.coroutines.delay(300)
                    if (vm.showingProjects) throw StudioException("تعذر فتح «${item.name}». ${vm.message ?: ""}".trim())
                }
                withContext(Dispatchers.Main) {
                    link.showStudio()
                    setText(cid, msgId, "فتحت «${item.name}» للتعديل ✔ (${item.detail}).\nأخذت نسخة احتياطية أولاً: ${dst.name}.\nاكتب الآن الجزء الذي تريد تعديله أو إضافته، مثل «ارسم قطة» أو «غير اللون للأحمر» أو «أضف طبقة». أرسم على طبقات جديدة ولا ألمس طبقاتك، وتستطيع التراجع عن كل خطوة.")
                }
                "فتح ${item.name}"
            } catch (e: Throwable) {
                if (e !is kotlinx.coroutines.CancellationException) {
                    val msg = e.message ?: "تعذر فتح المشروع"
                    ErrorCenter.record("المشاريع", "فشل فتح مشروع للتعديل", Severity.ERROR, msg, e)
                    withContext(Dispatchers.Main) { setText(cid, msgId, msg, error = true) }
                }
                throw e
            } finally {
                withContext(Dispatchers.Main + kotlinx.coroutines.NonCancellable) { busy = false; activeTask = null; persist() }
            }
        }
    }

    fun dismissCard() {
        val c = drawCard ?: return
        drawCard = null
        addMsg(c.cid, ChatMsg(UUID.randomUUID().toString(), "assistant", "تمام، ألغيت طلب الرسم.", System.currentTimeMillis()))
        persist()
    }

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
    private val animateDraw = Regex("^(حرك|حركلي|حرك لي|سوي|سويلي|سوي لي|اعمل|اعملي|animate|draw)\\s+(.+)")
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
        pendingCmds?.let { (pc, calls) ->
            pendingCmds = null
            if (pc == cid && Regex("^(نعم|اي|ايه|أكد|اكد|موافق|تمام|نفذ|yes|ok)(\\s|$|[!.،,])").containsMatchIn(n)) { runTools(cid, calls, confirmed = true, intro = "نفّذت بعد تأكيدك:"); return }
            if (pc == cid) addMsg(cid, ChatMsg(UUID.randomUUID().toString(), "assistant", "تمام، ألغيت الأوامر الحساسة ولم أنفذها.", System.currentTimeMillis()))
        }
        val wantsStart = startDraw.containsMatchIn(n)
        // البطاقة معروضة و«ابدأ الرسم» مكتوبة: نبدأ بالخيارات التلقائية
        if (wantsStart && drawCard?.cid == cid) { startCard(ctx, io.github.artcraftandroid.tooncraft.velro.draw.art.DrawOptions()); return }
        drawCard?.let { if (it.cid == cid) drawCard = null }
        val direct = directDraw.find(n)
        // «حرك ادومي يرقص» / «سوي ادومي ياكل فريم باي فريم»: يُعد طلب رسم إذا فهمه أدومي أو طلب فيه تحريك
        val animate = if (direct == null) animateDraw.find(n)?.let { m ->
            val rest = m.groupValues[2].trim()
            val moving = m.groupValues[1].startsWith("حرك") || m.groupValues[1] == "animate"
            rest.takeIf { io.github.artcraftandroid.tooncraft.velro.draw.art.DrawOptions.wantsAnimation(it) || io.github.artcraftandroid.tooncraft.velro.draw.art.Composer.understands(it) }
                ?.let { if (moving && !io.github.artcraftandroid.tooncraft.velro.draw.art.DrawOptions.wantsAnimation(it)) "$it متحرك" else it }
        } else null
        val subject = if (wantsStart) null else direct?.groupValues?.get(1)?.trim() ?: animate
        if (wantsStart || !subject.isNullOrBlank()) requestDraw(ctx, cid, subject, images)
        else startChat(ctx, cid, text, images)
    }

    internal fun systemPrompt(): String {
        val chars = io.github.artcraftandroid.tooncraft.velro.production.ProductionStore.characters
        val bible = if (chars.isEmpty()) "" else "\n\nشخصيات المستخدم المحفوظة (الذاكرة البصرية): " + chars.take(12).joinToString("; ") { it.name + (if (it.role.isNotBlank()) " (${it.role})" else "") }
        return AdomiPrefs.persona + AdomiMemory.asPrompt() + bible
    }

    private fun history(cid: String, upTo: Int = 20): List<AiMessage> {
        val c = conversations.firstOrNull { it.id == cid } ?: return emptyList()
        return c.messages.filter { !it.error && it.text.isNotBlank() }.takeLast(upTo).map { AiMessage(it.role, it.text) }
    }

    /** ردود قصيرة بلا مزود على التحية والشكر والسؤال عن أدومي. */
    internal fun smallTalk(n: String): String? {
        val w = n.split(Regex("\\s+")).filter { it.isNotBlank() }.toSet()
        fun has(vararg k: String) = k.any { it in w || n.contains(it) && it.contains(' ') }
        return when {
            has("شكرا", "مشكور", "تسلم", "يسلمو", "thanks", "thank") -> "العفو! 🧡 إذا تريد رسمة ثانية اكتب «ارسم» واللي ببالك."
            has("شلونك", "شلونج", "كيفك", "اخبارك", "how are you") -> "آني زين الحمد لله، وجاهز أرسم وياك! 🎨 شنو نرسم اليوم؟ مثلاً: ارسم قطة بحديقة وقت الغروب."
            has("منو انت", "من انت", "شنو انت", "who are you") || (has("منو", "من") && has("انت")) -> "آني أدومي، مساعدك داخل استوديو ڤيلرو. أرسم مشاهد أنمي كاملة حتى بدون إنترنت، وأشرح قواعد الرسم والتحريك، وأتحكم بأدوات الاستوديو لما تربطني بمزود."
            has("سلام", "السلام", "هلا", "هلو", "مرحبا", "اهلا", "hi", "hello", "hey", "صباح", "مساء") -> "هلا بيك! 👋 آني أدومي. أكدر أرسملك مشهد كامل، اكتب مثلاً: ارسم بنت ومظلة بالمطر، أو اسألني: كيف ارسم شعر؟"
            else -> null
        }
    }

    private fun startChat(ctx: Context, cid: String, text: String, images: List<Uri>) {
        val replyId = UUID.randomUUID().toString()
        android.util.Log.i("VELRO", "chat: provider=${AdomiPrefs.hasProvider()} studio=${studio != null} chars=${text.length}")
        // بلا مزود: أدومي يجيب من معرفته الفنية، أو يرسم من مكتبته، بدل رسالة خطأ
        if (!AdomiPrefs.hasProvider()) {
            val Art = io.github.artcraftandroid.tooncraft.velro.draw.art.Composer
            val kb = io.github.artcraftandroid.tooncraft.velro.draw.art.KnowledgeBase.answer(text)
            val topic = kb?.let { io.github.artcraftandroid.tooncraft.velro.draw.art.ArtKnowledge.Topic(it.id, it.title, it.tags, it.body + "\n\n📚 المصدر: " + it.citation()) }
                ?: io.github.artcraftandroid.tooncraft.velro.draw.art.ArtKnowledge.answer(text)
            // سؤال عن الرسم ← معرفة؛ وصف مشهد بلا سؤال ← رسم
            val asks = Regex("(^|\\s)(كيف|شلون|شنو|ليش|لماذا|علمني|اشرح|نصيحه|نصائح|طريقه|how|what|why|tips|explain)(\\s|$)|[؟?]").containsMatchIn(Art.norm(text) + (if (text.contains('؟') || text.contains('?')) " ?" else ""))
            if ((topic == null || !asks) && images.isEmpty() && Art.understands(text)) { requestDraw(ctx, cid, text, images); return }
            // أوامر الاستوديو المفهومة بلا مزود: تراجع، لون، حجم، أداة، طبقات، تشغيل، حفظ...
            val offline = if (asks) emptyList() else io.github.artcraftandroid.tooncraft.velro.tools.OfflineCommands.parse(text)
            if (offline.isNotEmpty() && studio != null) {
                val sensitive = AdomiTools.needsConfirm(offline)
                val now = offline - sensitive.toSet()
                if (sensitive.isNotEmpty()) {
                    pendingCmds = cid to sensitive
                    addMsg(cid, ChatMsg(UUID.randomUUID().toString(), "assistant", "⚠ هذا أمر يحتاج تأكيدك: ${sensitive.joinToString("، ") { io.github.artcraftandroid.tooncraft.velro.tools.ToolCommands.spec(it.name)?.ar + " " + it.args.joinToString(" ") }}. اكتب «نعم» للتنفيذ أو أي شيء آخر للإلغاء.", System.currentTimeMillis()))
                }
                if (now.isNotEmpty()) runTools(cid, now, false, "تمام، نفذت بدون مزود:")
                persist(); return
            }
            val small = smallTalk(Art.norm(text))
            val reply = if (small != null && topic == null) small
            else if (topic != null) "📘 ${topic.title}\n\n${topic.body}\n\n(أجبتك من معرفتي الفنية بدون مزود. للمحادثة الحرة أضف مزوداً من إعدادات النموذج.)"
            else "ما مربوط بمزود ذكاء حالياً، بس أكدر أساعدك:\n• اكتب «ارسم» وبعدها اللي تريده، مثل: ارسم قطة برتقالية بحديقة وقت الغروب، أو ارسم قلعة فوق جبل بالليل.\n• أتحكم بالاستوديو حتى بدون مزود: «تراجع»، «غير اللون للأحمر»، «حجم الفرشاة 12»، «الممحاة»، «أضف طبقة»، «اخفي الطبقة 2»، «شغل الحركة»، «احفظ».\n• اسألني عن الرسم: الوجه، الشعر، الجسم، الملابس، الحيوانات، الألوان والإضاءة، الخلفيات، التكوين، الحركة، مزامنة الفم، الخطوط، وطريقة استعمال أدوات الاستوديو.\n• للمحادثة الحرة افتح إعدادات النموذج وأضف مزوداً ومفتاحه."
            addMsg(cid, ChatMsg(replyId, "assistant", reply, System.currentTimeMillis()))
            persist(); return
        }
        addMsg(cid, ChatMsg(replyId, "assistant", "", System.currentTimeMillis()))
        busy = true
        val app = ctx.applicationContext
        val taskId = TaskCenter.launch("chat", "إجابة أدومي", retry = { if (!busy) startChat(ctx, cid, text, images) }) { control ->
            try {
                val pid = AdomiPrefs.providerId
                val encoded = images.map { ImageUtil.toDataUri(app, it) }
                val past = history(cid).dropLast(1) // آخر رسالة للمستخدم تُضاف بصورها أدناه
                val studioState = studio?.let { runCatching { AdomiTools.describe(it.vm) }.getOrDefault("") } ?: ""
                val art = io.github.artcraftandroid.tooncraft.velro.draw.art.KnowledgeBase.contextFor(text).ifBlank { io.github.artcraftandroid.tooncraft.velro.draw.art.ArtKnowledge.answer(text)?.let { "\n\nمعرفة فنية ذات صلة (${it.title}):\n${it.body}" } ?: "" }
                val msgs = listOf(AiMessage("system", systemPrompt() + art + io.github.artcraftandroid.tooncraft.velro.tools.ToolCommands.prompt() + studioState)) + past + AiMessage("user", text, encoded)
                val acc = StringBuilder()
                var pending = false
                val full = AdomiClient.chat(pid, msgs, useVision = encoded.isNotEmpty()) { piece ->
                    acc.append(piece)
                    if (!pending) { pending = true; main.postDelayed({ pending = false; setText(cid, replyId, acc.toString()) }, 60) }
                }
                control.checkpoint()
                val parsed = io.github.artcraftandroid.tooncraft.velro.tools.ToolCommands.parse(full)
                withContext(Dispatchers.Main) { setText(cid, replyId, parsed.text.ifBlank { if (parsed.calls.isEmpty()) full else "أنفّذ…" }) }
                if (parsed.calls.isNotEmpty()) {
                    val link = studio ?: throw AiException("استوديو الرسم غير جاهز لتنفيذ الأوامر.")
                    val sensitive = AdomiTools.needsConfirm(parsed.calls)
                    val results = AdomiTools.run(link.vm, parsed.calls - sensitive.toSet(), confirmed = false) { control.checkpoint() }
                    val report = buildString {
                        append(parsed.text)
                        if (results.isNotEmpty()) { append("\n\n"); results.forEach { append(if (it.ok) "✔ " else "✘ ").append(it.note).append('\n') } }
                        if (parsed.rejected.isNotEmpty()) append("\nأهملت ${parsed.rejected.size} أمراً غير معروف.")
                        if (sensitive.isNotEmpty()) append("\n⚠ أوامر تحتاج تأكيدك: ${sensitive.joinToString("، ") { io.github.artcraftandroid.tooncraft.velro.tools.ToolCommands.spec(it.name)?.ar + " " + it.args.joinToString(" ") }}. اكتب «نعم» لتنفيذها أو أي شيء آخر لإلغائها.")
                    }.trim()
                    withContext(Dispatchers.Main) {
                        if (sensitive.isNotEmpty()) pendingCmds = cid to sensitive
                        setText(cid, replyId, report, error = results.isNotEmpty() && results.none { it.ok } && sensitive.isEmpty())
                    }
                }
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

    private fun runTools(cid: String, calls: List<io.github.artcraftandroid.tooncraft.velro.tools.ToolCall>, confirmed: Boolean, intro: String) {
        val link = studio ?: return
        val id = UUID.randomUUID().toString()
        addMsg(cid, ChatMsg(id, "assistant", "أنفّذ…", System.currentTimeMillis()))
        busy = true
        activeTask = TaskCenter.launch("tools", "أوامر أدومي") { control ->
            try {
                val results = AdomiTools.run(link.vm, calls, confirmed) { control.checkpoint() }
                withContext(Dispatchers.Main) { setText(cid, id, intro + "\n" + results.joinToString("\n") { (if (it.ok) "✔ " else "✘ ") + it.note }) }
                null
            } catch (e: Throwable) {
                if (e !is kotlinx.coroutines.CancellationException) {
                    ErrorCenter.record("أدومي", "فشل تنفيذ الأوامر", Severity.ERROR, e.message ?: "فشل", e)
                    withContext(Dispatchers.Main) { setText(cid, id, "تعذر التنفيذ: ${e.message}", error = true) }
                }
                throw e
            } finally {
                withContext(Dispatchers.Main + kotlinx.coroutines.NonCancellable) { busy = false; activeTask = null; persist() }
            }
        }
    }

    private fun startDrawing(ctx: Context, cid: String, subject: String?, images: List<Uri>, fixed: io.github.artcraftandroid.tooncraft.velro.draw.art.SceneSpec? = null, opts: io.github.artcraftandroid.tooncraft.velro.draw.art.DrawOptions = io.github.artcraftandroid.tooncraft.velro.draw.art.DrawOptions()) {
        val link = studio
        val stateId = UUID.randomUUID().toString()
        android.util.Log.i("VELRO", "draw request: studio=${link != null}")
        if (link == null) {
            addMsg(cid, ChatMsg(stateId, "assistant", "استوديو الرسم غير جاهز حالياً. أعد فتح التطبيق وحاول مرة ثانية.", System.currentTimeMillis(), 0, true))
            ErrorCenter.record("أدومي", "الرسم", Severity.ERROR, "محاولة رسم قبل جاهزية محرك الاستوديو")
            return
        }
        addMsg(cid, ChatMsg(stateId, "assistant", "أجهّز خطة الرسم…", System.currentTimeMillis()))
        busy = true
        val app = ctx.applicationContext
        val title = "رسم: ${subject ?: "حسب نقاشنا"}".take(48)
        // المشهد المختار يُحفظ: إعادة المحاولة بعد إلغاء أو فشل تكمل الرسم نفسه من آخر خطوة ناجحة
        var chosen: io.github.artcraftandroid.tooncraft.velro.draw.art.SceneSpec? = fixed
        val taskId = TaskCenter.launch("draw", title, retry = { if (!busy) startDrawing(ctx, cid, subject, images, chosen, opts) }) { control ->
            try {
                val pid = AdomiPrefs.providerId
                val online = AdomiPrefs.hasProvider()
                val Art = io.github.artcraftandroid.tooncraft.velro.draw.art.Composer
                val userText = subject ?: history(cid, 10).filter { it.role == "user" }.takeLast(4).joinToString(" ") { it.text }
                // كل طلب يُرسم بترتيب مختلف قليلاً (أماكن العناصر، والحيوان المختار لكلمة «حيوان»)، فإعادة الطلب تعطي رسماً جديداً
                val variety = userText.hashCode() * 31 + (System.currentTimeMillis() / 1000L).toInt()
                // 1) مكتبة أدومي الذاتية أولاً: سريعة، لا تحتاج إنترنت، ولا تنكسر خطتها
                val free = opts.method == io.github.artcraftandroid.tooncraft.velro.draw.art.DrawMethod.FREE && online
                // الخيارات المحددة في البطاقة (شخصية، خلفية، لون) تكفي لرسم من المكتبة حتى لو لم تُفهم الجملة
                val chosenInCard = opts.character != null || opts.backdrop != null || opts.paper != null
                var spec: io.github.artcraftandroid.tooncraft.velro.draw.art.SceneSpec? = fixed
                    ?: if (!free && images.isEmpty() && (Art.understands(userText) || opts.method == io.github.artcraftandroid.tooncraft.velro.draw.art.DrawMethod.PLANNED || chosenInCard)) Art.parse(userText, variety) else null
                var request = subject ?: ""
                if (spec == null && online) {
                    val encoded = images.map { ImageUtil.toDataUri(app, it) }
                    if (subject == null || encoded.isNotEmpty()) {
                        TaskCenter.update(control.id, 0.02f, if (encoded.isNotEmpty()) "أدومي يقرأ الصور" else "أدومي يلخص ما اتفقنا عليه")
                        val ask = if (subject != null) "Describe precisely, in English, what should be drawn for: $subject. Use the attached images as reference (shapes, colours, pose, details). 120 words max, plain text." else "From our conversation above, describe precisely, in English, the drawing we agreed on: subject, pose, shapes, colours, background, details. 120 words max, plain text."
                        val ctxMsgs = if (subject == null) history(cid, 14).dropLast(1) else emptyList()
                        val msgs = listOf(AiMessage("system", "You turn requests into a precise drawing brief for a 2D cartoon artist." + AdomiMemory.asPrompt())) + ctxMsgs + AiMessage("user", ask, encoded)
                        request = AdomiClient.chat(pid, msgs, useVision = encoded.isNotEmpty(), maxTokens = 400, temperature = 0.4f)
                            .let { io.github.artcraftandroid.tooncraft.velro.draw.PlanText.clean(it) }.trim().take(900)
                        if (request.isBlank()) request = subject ?: "a cute cartoon character"
                    }
                    control.checkpoint()
                    // 2) النموذج يختار من مكتبة أدومي (رد قصير من أسطر بسيطة لا ينكسر مثل JSON)، فقط للمحادثة أو الصور.
                    // موضوع صريح لا تعرفه المكتبة («العين»، «ديناصور»): لا نستبدله بحديقة وقطة؛ النموذج يرسمه جزءاً جزءاً
                    TaskCenter.update(control.id, 0.04f, "أدومي يختار عناصر المشهد")
                    val explicitUnknown = subject != null && images.isEmpty() && opts.method != io.github.artcraftandroid.tooncraft.velro.draw.art.DrawMethod.PLANNED
                    if (!free && !explicitUnknown) spec = runCatching {
                        val reply = AdomiClient.chat(pid, listOf(AiMessage("system", Art.specPrompt() + "\n\n" + io.github.artcraftandroid.tooncraft.velro.draw.art.ArtKnowledge.forPlanner()), AiMessage("user", request)), useVision = false, maxTokens = 220, temperature = 0.3f)
                        Art.parseSpec(reply, subject ?: request, request.hashCode())
                    }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; ErrorCenter.op("تعذر اختيار المشهد من النموذج: ${it.message}") }.getOrNull()
                        ?: Art.parse(request).takeIf { Art.understands(request) }
                }
                control.checkpoint()
                if (spec == null && !online) {
                    // بلا مزود وما فهمت الموضوع: لا أرسم حديقة عشوائية بدله، أقول بصراحة ما أعرفه
                    if (!Art.understands(userText) && !chosenInCard) {
                        withContext(Dispatchers.Main) { setText(cid, stateId, "ما أعرف أرسم «${(subject ?: userText).take(40)}» بدون مزود ذكاء بعد، وما أريد أرسم شي ثاني بداله.\n" + io.github.artcraftandroid.tooncraft.velro.draw.art.Composer.capabilities() + "\nأو اربطني بمزود من إعدادات النموذج حتى أرسم أي موضوع جزءاً جزءاً.") }
                        return@launch "طلب غير معروف"
                    }
                    spec = Art.parse(userText, variety)
                }
                if (fixed == null) spec = spec?.let { opts.apply(it) }
                withContext(Dispatchers.Main) {
                    setText(cid, stateId, if (spec != null) "أرسم «${Art.describe(spec!!)}» بالاستوديو الآن…" else "أخطط للرسم جزءاً جزءاً وأرسمه في الاستوديو الآن…")
                    link.showStudio()
                }
                val lineSize = (AdomiPrefs.lineSize * opts.style.lineScale).coerceIn(1.5f, 40f)
                val canvas = opts.size.w to opts.size.h
                if (spec != null) {
                    chosen = spec
                    val animate = opts.motion.available && opts.motion != io.github.artcraftandroid.tooncraft.velro.draw.art.Motion.STILL
                    val r = if (animate) DrawingBridge.runAnimated(link.vm, spec!!, lineSize, opts.motion, control, canvas, opts.newProject) { p, note -> TaskCenter.update(control.id, 0.05f + 0.95f * p, note) }
                        else DrawingBridge.runArt(link.vm, spec!!, lineSize, control, canvas, opts.newProject) { p, note -> TaskCenter.update(control.id, 0.05f + 0.95f * p, note) }
                    val unknown = Art.unknownWords(userText)
                    val extra = buildString {
                        if (r.strokesRefused > 0) append("\nرفض المحرك ${r.strokesRefused} خطاً.")
                        if (r.fillsMissed > 0) append("\n${r.fillsMissed} تلويناً لم يكتمل.")
                        if (unknown.isNotEmpty() && !online) append("\nكلمات ما أعرف أرسمها بعد بدون مزود: ${unknown.joinToString("، ")}. أضف مزوداً من الإعدادات أو اختر من: قطة، كلب، أرنب، دب، طائر، سمكة، بطة، ثعلب، أسد، خروف، بطريق، ضفدع، باندا، ولد، بنت، بيت، شجرة، سيارة، قلعة، قارب، منطاد، قوس قزح، رجل ثلج، فطر، مظلة، وخلفيات: حديقة، جبال، غابة، بحر، نهر وشلال، بحيرة بين الجبال، تحت الماء، مدينة، قرية، صحراء، ثلج، فضاء، غرفة، ومطر أو ثلج يتساقط.")
                    }
                    withContext(Dispatchers.Main) {
                        val how = if (r.frames > 1) "${r.frames} إطارات (الخلفية ثابتة والشخصيات تتحرك على طبقتين فوقها). اضغط تشغيل في الاستوديو لترى الحركة" else "طبقتين (خطوط وألوان)"
                        val chosenTxt = opts.summary().let { if (it.isBlank()) "" else "\nالخيارات: $it." }
                        val skippedTxt = if (opts.motion == io.github.artcraftandroid.tooncraft.velro.draw.art.Motion.BONES) "\n${opts.motion.note}" else ""
                        setText(cid, stateId, "انتهى رسم «${r.title}»: ${r.strokesDrawn} خطاً بحجم ${"%.1f".format(lineSize)} و${r.fillsDone} تلويناً على $how.$chosenTxt$skippedTxt$extra\n${DrawingBridge.lastQuality?.summary().orEmpty()}\nكل خط خطوة تراجع مستقلة، وتستطيع التعديل بالفرش والطبقات.")
                    }
                    return@launch "رسم ${r.title}"
                }
                // 3) طلب حر لا تغطيه المكتبة: المخطط القديم جزءاً جزءاً، ومكتبة أدومي احتياط إن فشل
                val model = io.github.artcraftandroid.tooncraft.velro.draw.PlanModel { system, user, max ->
                    AdomiClient.chat(pid, listOf(AiMessage("system", system + "\n" + io.github.artcraftandroid.tooncraft.velro.draw.art.ArtKnowledge.forPlanner()), AiMessage("user", user)), useVision = false, maxTokens = max, temperature = 0.5f)
                }
                val chars = io.github.artcraftandroid.tooncraft.velro.production.ProductionStore.mentioned((subject ?: "") + " " + request + " " + history(cid, 6).joinToString(" ") { it.text })
                if (chars.isNotEmpty()) ErrorCenter.op("الذاكرة البصرية: ${chars.joinToString { it.name }}")
                val memory = (AdomiMemory.asPrompt().take(1500) + chars.joinToString("") { "\n" + it.brief() }).take(3500)
                val r = try {
                    DrawingBridge.run(link.vm, model, request, if (memory.isBlank()) "" else "\nKnown facts about the user and their characters:$memory", control) { p, note ->
                        TaskCenter.update(control.id, 0.05f + 0.95f * p, note)
                    }
                } catch (e: io.github.artcraftandroid.tooncraft.velro.draw.PlanFailure) {
                    ErrorCenter.op("فشل المخطط الحر، أرسم من المكتبة الذاتية: ${e.message}")
                    val fb = Art.parse("$userText $request", variety)
                    withContext(Dispatchers.Main) { setText(cid, stateId, "النموذج ما رجّع خطة صالحة، فأرسم «${Art.describe(fb)}» من مكتبتي الذاتية…") }
                    val rr = DrawingBridge.runArt(link.vm, fb, lineSize, control) { p, note -> TaskCenter.update(control.id, 0.05f + 0.95f * p, note) }
                    withContext(Dispatchers.Main) { setText(cid, stateId, "النموذج ما رجّع خطة صالحة (${e.message})، فرسمت «${rr.title}» من مكتبتي الذاتية: ${rr.strokesDrawn} خطاً و${rr.fillsDone} تلويناً.") }
                    return@launch "رسم ${rr.title}"
                }
                val extra = buildString {
                    if (r.partsSkipped.isNotEmpty()) append("\nتجاوزت أجزاء لم يُرجع النموذج لها خطوطاً صالحة: ${r.partsSkipped.joinToString("، ")}.")
                    if (r.strokesRefused > 0) append("\nرفض المحرك ${r.strokesRefused} ضربة.")
                    if (r.fillsMissed > 0) append("\n${r.fillsMissed} تعبئة لم تجد منطقة مغلقة.")
                }
                withContext(Dispatchers.Main) {
                    setText(cid, stateId, "انتهى رسم «${r.title}»: ${r.strokesDrawn} ضربة و${r.fillsDone} تعبئة على طبقتين (خطوط وألوان).$extra\nكل ضربة خطوة تراجع مستقلة، وتستطيع التعديل بالفرش والطبقات.")
                }
                "رسم ${r.title}"
            } catch (e: kotlinx.coroutines.CancellationException) {
                val byUser = TaskCenter.wasCancelledByUser(control)
                withContext(Dispatchers.Main + kotlinx.coroutines.NonCancellable) {
                    setText(cid, stateId, if (byUser) "أوقفت الرسم بطلبك. ما رُسم يبقى على اللوحة، واضغط «إعادة المحاولة» في المهام لأكمل من حيث توقفت."
                        else "توقف الرسم دون طلب منك (${e.message ?: "إلغاء من النظام"}). ما رُسم يبقى، واضغط «إعادة المحاولة» في المهام لأكمل من حيث توقفت.", error = !byUser)
                }
                throw e
            } catch (e: Throwable) {
                val msg = if (e is AiException || e is StudioException || e is io.github.artcraftandroid.tooncraft.velro.draw.PlanFailure) e.message ?: "فشل الرسم" else "تعذر إكمال الرسم: ${e.message ?: e.javaClass.simpleName}"
                ErrorCenter.record("الرسم", "فشل تنفيذ الرسم", Severity.ERROR, msg, e)
                android.util.Log.w("VELRO", "art failed: ${e.javaClass.simpleName}: " + Redact.clean(msg).take(300))
                withContext(Dispatchers.Main) { setText(cid, stateId, msg, error = true) }
                throw e
            } finally {
                withContext(Dispatchers.Main + kotlinx.coroutines.NonCancellable) { busy = false; activeTask = null; persist() }
            }
        }
        activeTask = taskId
    }
}
