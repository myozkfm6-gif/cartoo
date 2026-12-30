package io.github.artcraftandroid.tooncraft.velro.remote

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.artcraftandroid.tooncraft.velro.AdomiClient
import io.github.artcraftandroid.tooncraft.velro.AdomiEngine
import io.github.artcraftandroid.tooncraft.velro.AdomiPrefs
import io.github.artcraftandroid.tooncraft.velro.AdomiTools
import io.github.artcraftandroid.tooncraft.velro.AiMessage
import io.github.artcraftandroid.tooncraft.velro.ErrorCenter
import io.github.artcraftandroid.tooncraft.velro.Severity
import io.github.artcraftandroid.tooncraft.velro.ai.SecretStore
import io.github.artcraftandroid.tooncraft.velro.tools.ToolCommands
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.random.Random

/**
 * التحكم عن بعد عبر بوت تيليغرام (إعادة كتابة لفكرة موزاييك).
 *
 * الأمان:
 * - رمز البوت مشفر بـ Android Keystore ولا يظهر في السجلات (يُستبدل بـ *** في أي رسالة خطأ).
 * - لا يُقبل إلا محادثة واحدة مقترنة بإرسال «/start رمز_الاقتران» الظاهر داخل التطبيق.
 * - من بعيد تُنفَّذ أوامر الاستوديو غير الحساسة فقط؛ أوامر الهاتف والأوامر الحساسة تُرفض وتُطلب من داخل التطبيق.
 * - يعمل ما دام التطبيق مفتوحاً أو في الخلفية ولم يُغلقه النظام (لا خدمة دائمة تستهلك البطارية).
 */
object TelegramBridge {
    private lateinit var sp: SharedPreferences
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var offset = 0L
    private val history = ArrayDeque<AiMessage>()

    var status by mutableStateOf("متوقف"); private set
    var running by mutableStateOf(false); private set

    fun init(c: Context) {
        if (::sp.isInitialized) return
        sp = c.applicationContext.getSharedPreferences("velro_telegram", Context.MODE_PRIVATE)
        if (enabled && hasToken) start()
    }

    var enabled: Boolean
        get() = sp.getBoolean("enabled", false)
        set(v) { sp.edit().putBoolean("enabled", v).apply(); if (v) start() else stop() }

    val hasToken get() = !sp.getString("token", null).isNullOrBlank()
    val pairedChat get() = sp.getLong("chat", 0L)
    val maskedToken get() = if (hasToken) SecretStore.mask(token()) else ""

    /** رمز الاقتران الظاهر للمستخدم؛ يتغير عند كل إعادة ضبط. */
    val pairCode: String get() = sp.getString("code", null) ?: newCode()

    private fun newCode(): String = Random.nextInt(100000, 999999).toString().also { sp.edit().putString("code", it).apply() }

    private fun token(): String = sp.getString("token", null)?.let { runCatching { SecretStore.decrypt(it) }.getOrDefault("") } ?: ""

    fun setToken(t: String) {
        val clean = t.trim()
        if (!Regex("^\\d{5,}:[A-Za-z0-9_-]{30,}$").matches(clean)) throw IllegalArgumentException("رمز البوت غير صحيح. انسخه كما يعطيه BotFather.")
        sp.edit().putString("token", SecretStore.encrypt(clean)).putLong("chat", 0L).apply()
        newCode(); offset = 0
        if (enabled) { stop(); start() }
    }

    /** عنوان خادم Bot API (الافتراضي الرسمي؛ يمكن وضع خادم بديل إن كان محجوباً). */
    var apiBase: String
        get() = sp.getString("api", null)?.takeIf { it.startsWith("https://") } ?: "https://api.telegram.org"
        set(v) { sp.edit().putString("api", v.trim().ifBlank { "https://api.telegram.org" }).apply(); if (enabled) { stop(); start() } }

    fun unpair() { sp.edit().putLong("chat", 0L).apply(); newCode() }

    fun forget() { stop(); sp.edit().clear().apply(); status = "متوقف" }

    private fun hide(s: String?): String { val t = token(); return (s ?: "").let { if (t.isNotBlank()) it.replace(t, "***") else it } }

    fun start() {
        if (job?.isActive == true || !hasToken) return
        running = true
        job = scope.launch {
            var backoff = 2_000L
            var reported = false
            status = if (pairedChat == 0L) "بانتظار الاقتران" else "متصل"
            while (isActive) {
                try {
                    val r = call("getUpdates", mapOf("timeout" to "25", "offset" to offset.toString(), "allowed_updates" to "[\"message\"]"), readTimeout = 35_000)
                    val arr = r.optJSONArray("result")
                    if (arr != null) for (i in 0 until arr.length()) {
                        val u = arr.getJSONObject(i)
                        offset = u.optLong("update_id") + 1
                        u.optJSONObject("message")?.let { handle(it) }
                    }
                    backoff = 2_000L
                    if (reported) ErrorCenter.op("تيليغرام: عاد الاتصال")
                    reported = false
                    status = if (pairedChat == 0L) "بانتظار الاقتران" else "متصل"
                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (e: Throwable) {
                    status = "تعذر الوصول لخادم تيليغرام، إعادة المحاولة…"
                    // يُسجَّل الانقطاع مرة واحدة فقط حتى يعود الاتصال، لا مع كل محاولة
                    if (backoff >= 16_000L && !reported) { reported = true; ErrorCenter.record("تيليغرام", "فشل الاتصال ببوت تيليغرام", Severity.WARNING, hide(e.message ?: e.javaClass.simpleName) + "\nإذا كان تيليغرام محجوباً في شبكتك، ضع عنوان خادم Bot API بديل في إعدادات تيليغرام.", null) }
                    delay(backoff); backoff = (backoff * 2).coerceAtMost(60_000L)
                }
            }
        }
    }

    fun stop() { job?.cancel(); job = null; running = false; status = "متوقف" }

    private suspend fun handle(m: JSONObject) {
        val chat = m.optJSONObject("chat")?.optLong("id") ?: return
        val text = m.optString("text", "").trim()
        if (text.isEmpty()) return
        if (pairedChat == 0L) {
            if (text == "/start $pairCode") {
                sp.edit().putLong("chat", chat).apply()
                send(chat, "تم الاقتران مع استوديو ڤيلرو ✔. اكتب لأدومي أي شيء.")
                ErrorCenter.op("تيليغرام: اقتران محادثة جديدة")
            } else send(chat, "أرسل «/start رمز_الاقتران» الظاهر في التطبيق: أدومي ← صلاحيات أدومي ← تيليغرام.")
            return
        }
        if (chat != pairedChat) return // تجاهل أي غريب بصمت
        if (text == "/stop") { send(chat, "أوقفت التحكم عن بعد. فعّله من التطبيق مرة أخرى."); enabled = false; return }
        if (text == "/state") { send(chat, studioState().ifBlank { "الاستوديو غير مفتوح." }); return }
        ErrorCenter.op("تيليغرام: رسالة جديدة")
        reply(chat, text)
    }

    private suspend fun studioState(): String = AdomiEngine.studio?.let { runCatching { AdomiTools.describe(it.vm) }.getOrDefault("") } ?: ""

    private suspend fun reply(chat: Long, text: String) {
        try {
            val sys = AdomiEngine.systemPrompt() + ToolCommands.prompt() + studioState() +
                "\n\n(الرسالة وصلت عبر تيليغرام: أوامر الهاتف والأوامر الحساسة لا تُنفَّذ من بعيد.)"
            history.addLast(AiMessage("user", text)); while (history.size > 12) history.removeFirst()
            val full = AdomiClient.chat(AdomiPrefs.providerId, listOf(AiMessage("system", sys)) + history, useVision = false)
            val parsed = ToolCommands.parse(full)
            history.addLast(AiMessage("assistant", parsed.text.ifBlank { full })); while (history.size > 12) history.removeFirst()
            val allowed = parsed.calls.filter { !ToolCommands.isDevice(it.name) && ToolCommands.spec(it.name)?.sensitive != true }
            val refused = parsed.calls - allowed.toSet()
            val out = StringBuilder(parsed.text)
            if (allowed.isNotEmpty()) {
                val link = AdomiEngine.studio
                if (link == null) out.append("\n\nالاستوديو غير مفتوح، فلم أنفّذ الأوامر.")
                else {
                    val res = AdomiTools.run(link.vm, allowed, confirmed = false) {}
                    out.append("\n\n"); res.forEach { out.append(if (it.ok) "✔ " else "✘ ").append(it.note).append('\n') }
                }
            }
            if (refused.isNotEmpty()) out.append("\n⚠ لم أنفّذ ${refused.size} أمراً حساساً أو خاصاً بالهاتف من بعيد. نفّذه من داخل التطبيق.")
            send(chat, out.toString().trim().ifBlank { "…" })
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Throwable) {
            ErrorCenter.record("تيليغرام", "فشل رد أدومي عبر تيليغرام", Severity.ERROR, hide(e.message ?: "فشل"), null)
            runCatching { send(chat, "تعذر الرد: ${hide(e.message)}") }
        }
    }

    private fun send(chat: Long, text: String) {
        // حد تيليغرام 4096 حرفاً لكل رسالة
        text.chunked(4000).forEach { call("sendMessage", mapOf("chat_id" to chat.toString(), "text" to it)) }
    }

    /** اختبار الرمز: يعيد اسم البوت. */
    suspend fun test(): String = withContext(Dispatchers.IO) {
        val r = call("getMe", emptyMap())
        "@" + (r.optJSONObject("result")?.optString("username") ?: "?")
    }

    private fun call(method: String, params: Map<String, String>, readTimeout: Int = 20_000): JSONObject {
        val t = token()
        if (t.isBlank()) throw IllegalStateException("لم يُحفظ رمز البوت")
        val body = params.entries.joinToString("&") { it.key + "=" + URLEncoder.encode(it.value, "UTF-8") }
        val conn = URL("${apiBase.trimEnd('/')}/bot$t/$method").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"; conn.doOutput = true
            conn.connectTimeout = 15_000; conn.readTimeout = readTimeout
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            conn.outputStream.use { it.write(body.toByteArray()) }
            val code = conn.responseCode
            val txt = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            val json = runCatching { JSONObject(txt) }.getOrElse { JSONObject() }
            if (code !in 200..299 || !json.optBoolean("ok")) {
                val d = json.optString("description").ifBlank { "HTTP $code" }
                throw IllegalStateException(when (code) { 401, 404 -> "رمز البوت مرفوض من تيليغرام"; 409 -> "البوت مستخدم في مكان آخر (webhook أو جهاز آخر)"; else -> hide(d) })
            }
            return json
        } finally { conn.disconnect() }
    }
}
