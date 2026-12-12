package io.github.artcraftandroid.tooncraft.velro

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

class AiException(message: String, val code: Int = 0) : Exception(message)

/** رسالة للنموذج: [images] عناوين data URI للصور المرفقة. */
data class AiMessage(val role: String, val text: String, val images: List<String> = emptyList())

/** عميل بسيط لواجهة /chat/completions المتوافقة مع OpenAI، مع بث SSE. لا يسجّل المفاتيح. */
object AdomiClient {
    /** يرسل المحادثة ويعيد الرد الكامل، ويستدعي [onDelta] مع كل جزء. قابل للإلغاء. */
    suspend fun chat(
        providerId: String,
        messages: List<AiMessage>,
        useVision: Boolean,
        maxTokens: Int = 1200,
        temperature: Float = AdomiPrefs.temperature,
        onDelta: (String) -> Unit = {},
    ): String {
        // طلب واحد في الوقت نفسه: الرصيد عند المزود يُحجز لكل طلب جارٍ، فطلبان متوازيان
        // (محادثة ورسم) قد يرفضهما معاً «تتجاوز رصيدك مع الطلبات الجارية»
        return inFlight.withLock { chatQueued(providerId, messages, useVision, maxTokens, temperature, onDelta) }
    }

    private val inFlight = kotlinx.coroutines.sync.Mutex()

    /** هل الخطأ نفاد رصيد (لا يُعاد الطلب تلقائياً بعده مرات متتالية)؟ */
    fun isCredits(e: Throwable): Boolean = e is AiException && e.code == 402

    /**
     * أقصى طول يقبله الطلب بعد رد «رصيد لا يكفي»: ما يقدر عليه الرصيد ناقص هامش، بشرط أن يبقى
     * طولاً مفيداً (300 على الأقل). وإلا null: لا تُعاد المحاولة بطول أقصر فأقصر يستنزف الرصيد.
     */
    fun affordable(message: String, asked: Int): Int? {
        val afford = Regex("afford (\\d+)").find(message)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        val next = (afford - 30).coerceAtMost(asked - 1)
        return next.takeIf { it >= 300 }
    }

    private suspend fun chatQueued(
        providerId: String,
        messages: List<AiMessage>,
        useVision: Boolean,
        maxTokens: Int,
        temperature: Float,
        onDelta: (String) -> Unit,
    ): String {
        var msgs = messages
        var tokens = maxTokens
        var vision = useVision
        var attempt = 0
        var creditRetried = false
        while (true) {
            var got = false
            try {
                return chatOnce(providerId, msgs, vision, tokens, temperature) { got = true; onDelta(it) }
            } catch (e: AiException) {
                if (got || attempt >= 2) throw if (e.message.orEmpty().startsWith("NET: ")) AiException(e.message!!.removePrefix("NET: "), e.code) else e
                val m = e.message.orEmpty()
                when {
                    // رصيد غير كافٍ: محاولة واحدة فقط بطول يقدر عليه الرصيد إن كان مفيداً، ثم رسالة واضحة
                    e.code == 402 -> {
                        val next = if (creditRetried) null else affordable(m, tokens)
                        if (next == null) throw AiException("رصيد حسابك عند المزوّد لا يكفي لهذا الطلب. أضف رصيداً أو اختر نموذجاً أرخص أو مجانياً، ثم اضغط «إعادة المحاولة». محادثتك محفوظة كما هي.", 402)
                        ErrorCenter.op("رصيد قليل: أعدت الطلب مرة واحدة بطول $next بدل $tokens")
                        tokens = next
                        creditRetried = true
                    }
                    // النموذج لا يقرأ الصور: يُعاد الطلب بلا صور مع ملاحظة بدل إفشال المحادثة
                    m.contains("image input", true) || m.contains("does not support image", true) || m.contains("vision", true) && e.code in 400..404 -> {
                        if (msgs.none { it.images.isNotEmpty() }) throw e
                        msgs = msgs.map { if (it.images.isEmpty()) it else it.copy(images = emptyList(), text = it.text + "\n[أرفق المستخدم صورة لكن النموذج الحالي لا يقرأ الصور. أخبره بلطف أن يختار نموذج رؤية من الإعدادات.]") }
                        vision = false
                        ErrorCenter.op("النموذج لا يقرأ الصور: أعدت الطلب بلا صور")
                    }
                    e.code in 500..599 || e.code == 0 && m.startsWith("NET:") -> { kotlinx.coroutines.delay(1500L * (attempt + 1)) }
                    else -> throw e
                }
                attempt++
            }
        }
    }

    private suspend fun chatOnce(
        providerId: String,
        messages: List<AiMessage>,
        useVision: Boolean,
        maxTokens: Int,
        temperature: Float,
        onDelta: (String) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        val norm = io.github.artcraftandroid.tooncraft.velro.ai.ProviderUrl.normalize(AdomiPrefs.baseUrl(providerId))
        val base = norm.url ?: throw AiException("عنوان الخدمة غير صالح: ${norm.error}")
        val key = AdomiPrefs.key(providerId)
        val model = if (useVision && AdomiPrefs.visionModel(providerId).isNotBlank()) AdomiPrefs.visionModel(providerId) else AdomiPrefs.model(providerId)
        if (model.isBlank()) throw AiException("لم يُحدَّد اسم النموذج. افتح إعدادات النموذج وأدخله.")
        val isLocalHost = io.github.artcraftandroid.tooncraft.velro.ai.ProviderUrl.let { u -> java.net.URI(base).host.let { u.isLocal(it) || u.isPrivate(it) } }
        if (key.isBlank() && !isLocalHost) throw AiException("لم يُدخَل مفتاح API لهذا المزوّد. افتح إعدادات النموذج وأدخله.")

        val body = JSONObject().apply {
            put("model", model)
            put("stream", true)
            put("temperature", temperature.toDouble())
            put("max_tokens", maxTokens)
            put("messages", JSONArray().also { arr ->
                for (m in messages) {
                    val o = JSONObject().put("role", m.role)
                    if (m.images.isEmpty()) o.put("content", m.text)
                    else o.put("content", JSONArray().also { c ->
                        c.put(JSONObject().put("type", "text").put("text", m.text.ifBlank { "حلّل هذه الصورة." }))
                        m.images.forEach { u -> c.put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", u))) }
                    })
                    arr.put(o)
                }
            })
        }

        val conn = try { URL("$base/chat/completions").openConnection() as HttpURLConnection }
        catch (e: Exception) { throw AiException("عنوان الخدمة غير صالح: $base") }
        val job = currentCoroutineContext()[Job]
        val handle = job?.invokeOnCompletion { runCatching { conn.disconnect() } }
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 20_000
            conn.readTimeout = 90_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Accept", "text/event-stream")
            if (key.isNotBlank()) conn.setRequestProperty("Authorization", "Bearer $key")
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val err = runCatching { conn.errorStream?.bufferedReader()?.readText().orEmpty() }.getOrDefault("")
                throw AiException(explain(code, err), code)
            }
            val sb = StringBuilder()
            val raw = StringBuilder()
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { r ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = r.readLine() ?: break
                    if (!line.startsWith("data:")) { if (raw.length < 200_000) raw.append(line).append('\n'); continue }
                    val data = line.removePrefix("data:").trim()
                    if (data == "[DONE]") break
                    if (data.isEmpty()) continue
                    val piece = runCatching {
                        val ch = JSONObject(data).optJSONArray("choices")?.optJSONObject(0)
                        ch?.optJSONObject("delta")?.optString("content", "") ?: ""
                    }.getOrDefault("")
                    if (piece.isNotEmpty() && piece != "null") { sb.append(piece); onDelta(piece) }
                }
            }
            if (sb.isEmpty() && raw.isNotBlank()) {
                // بعض الخدمات تتجاهل البث وترسل رداً واحداً كاملاً
                runCatching {
                    JSONObject(raw.toString()).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content", "").orEmpty()
                }.getOrDefault("").takeIf { it.isNotBlank() && it != "null" }?.let { sb.append(it); onDelta(it) }
            }
            if (sb.isEmpty()) throw AiException("وصل رد فارغ من النموذج. جرّب نموذجاً آخر أو أعد المحاولة.")
            sb.toString()
        } catch (e: UnknownHostException) {
            throw AiException("لا يوجد اتصال بالإنترنت أو عنوان الخدمة غير صحيح.")
        } catch (e: SocketTimeoutException) {
            throw AiException("انتهت مهلة الاتصال بالخدمة. أعد المحاولة.")
        } catch (e: java.io.IOException) {
            // انقطاع مؤقت (تبديل الشبكة، شاشة مقفلة…): يُعاد الطلب تلقائياً في chat()
            if (!currentCoroutineContext().isActive) throw e
            throw AiException("NET: انقطع الاتصال بالخدمة (${e.message ?: e.javaClass.simpleName}). تحقق من الإنترنت وأعد المحاولة.")
        } finally {
            handle?.dispose()
            runCatching { conn.disconnect() }
        }
    }

    private fun explain(code: Int, body: String): String {
        val detail = runCatching { JSONObject(body).optJSONObject("error")?.optString("message").orEmpty() }.getOrDefault("")
        val base = when (code) {
            402 -> "رصيد حسابك عند المزوّد لا يكفي لهذا الطلب."
            400 -> "الطلب غير صالح (قد لا يدعم هذا النموذج الصور أو الحجم المطلوب)."
            401, 403 -> "المفتاح غير صحيح أو لا يملك صلاحية. تحقق من مفتاح API."
            404 -> "النموذج أو العنوان غير موجود. تحقق من اسم النموذج وعنوان الخدمة."
            413 -> "الطلب كبير جداً. جرّب صورة أصغر أو محادثة أقصر."
            429 -> "تجاوزت حد الاستخدام أو أن الخدمة مشغولة. انتظر قليلاً ثم أعد المحاولة."
            in 500..599 -> "الخدمة نفسها تعاني من مشكلة مؤقتة. أعد المحاولة بعد قليل."
            else -> "فشل الطلب (رمز $code)."
        }
        return if (detail.isNotBlank()) "$base\n(${Redact.clean(detail).take(220)})" else base
    }
}
