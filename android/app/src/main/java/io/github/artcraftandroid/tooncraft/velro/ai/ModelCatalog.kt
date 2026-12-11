package io.github.artcraftandroid.tooncraft.velro.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** سبب فشل الاتصال بالمزود، ليُشرح للمستخدم بدقة بدل رسالة عامة. */
enum class ProviderProblem(val ar: String) {
    URL("عنوان الخدمة غير صالح"),
    NETWORK("لا يوجد اتصال بالإنترنت أو تعذر الوصول للخادم"),
    DNS("اسم الخادم غير موجود (تحقق من كتابة العنوان)"),
    TLS("فشل الاتصال الآمن (شهادة الخادم أو تاريخ الجهاز)"),
    TIMEOUT("انتهت مهلة الاتصال"),
    AUTH("المفتاح مرفوض أو بلا صلاحية"),
    NOT_FOUND("المسار غير موجود على الخادم (قد ينقصه /v1)"),
    RATE("تجاوزت حد الاستخدام أو الخدمة مشغولة"),
    SERVER("الخادم يعاني من مشكلة مؤقتة"),
    FORMAT("الخادم رد بصيغة غير متوقعة (ليس واجهة متوافقة مع OpenAI؟)"),
    OTHER("فشل غير معروف"),
}

class ProviderError(val problem: ProviderProblem, detail: String = "") :
    Exception(problem.ar + if (detail.isBlank()) "" else " — $detail")

data class ModelList(val baseUrl: String, val models: List<String>)

/** جلب قائمة النماذج من المزود (GET /models) مع اكتشاف /v1 الناقص وتصنيف الأخطاء. */
object ModelCatalog {
    /** يقرأ رد /models بصيغ OpenAI وAnthropic وGoogle المتوافقة. لا يعتمد على أندرويد. */
    fun parse(body: String): List<String> {
        val o = try { JSONObject(body) } catch (e: Exception) { throw ProviderError(ProviderProblem.FORMAT) }
        val arr = o.optJSONArray("data") ?: o.optJSONArray("models") ?: throw ProviderError(ProviderProblem.FORMAT)
        val out = LinkedHashSet<String>()
        for (i in 0 until arr.length()) {
            val m = arr.opt(i)
            val id = when (m) {
                is JSONObject -> m.optString("id").ifBlank { m.optString("name").removePrefix("models/") }
                is String -> m
                else -> ""
            }
            if (id.isNotBlank() && chatCapable(id)) out.add(id.trim())
        }
        return out.sortedBy { it.lowercase() }
    }

    /** يستبعد ما لا يعمل مع /chat/completions: نماذج الدُفعات والتضمين والصوت وتوليد الصور والإشراف. */
    fun chatCapable(id: String): Boolean {
        val l = id.lowercase()
        if (l.endsWith(":batch")) return false
        return listOf("embed", "whisper", "tts", "dall-e", "moderation", "rerank", "transcribe", "imagen", "-audio-", "text-to-speech", "stable-diffusion", "flux").none { it in l }
    }

    fun classify(code: Int): ProviderProblem = when (code) {
        401, 403 -> ProviderProblem.AUTH
        404, 405 -> ProviderProblem.NOT_FOUND
        429 -> ProviderProblem.RATE
        in 500..599 -> ProviderProblem.SERVER
        else -> ProviderProblem.OTHER
    }

    fun classify(e: Throwable): ProviderProblem = when (e) {
        is ProviderError -> e.problem
        is UnknownHostException -> ProviderProblem.DNS
        is SocketTimeoutException -> ProviderProblem.TIMEOUT
        is SSLException -> ProviderProblem.TLS
        is ConnectException -> ProviderProblem.NETWORK
        is IOException -> ProviderProblem.NETWORK
        else -> ProviderProblem.OTHER
    }

    suspend fun fetch(rawUrl: String, key: String): ModelList = withContext(Dispatchers.IO) {
        val n = ProviderUrl.normalize(rawUrl)
        val base = n.url ?: throw ProviderError(ProviderProblem.URL, n.error ?: "")
        var last: ProviderError? = null
        for (b in ProviderUrl.candidates(base)) {
            try {
                return@withContext ModelList(b, get("$b/models", key))
            } catch (e: ProviderError) {
                last = e
                if (e.problem != ProviderProblem.NOT_FOUND && e.problem != ProviderProblem.FORMAT) throw e
            }
        }
        throw last ?: ProviderError(ProviderProblem.OTHER)
    }

    private fun get(url: String, key: String): List<String> {
        val conn = try { URL(url).openConnection() as HttpURLConnection } catch (e: Exception) { throw ProviderError(ProviderProblem.URL) }
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.setRequestProperty("Accept", "application/json")
            if (key.isNotBlank()) {
                conn.setRequestProperty("Authorization", "Bearer $key")
                if (url.contains("anthropic.com")) { conn.setRequestProperty("x-api-key", key); conn.setRequestProperty("anthropic-version", "2023-06-01") }
                if (url.contains("googleapis.com")) conn.setRequestProperty("x-goog-api-key", key)
            }
            val code = try { conn.responseCode } catch (e: Exception) { throw ProviderError(classify(e)) }
            if (code !in 200..299) throw ProviderError(classify(code), "رمز $code")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val list = parse(body)
            if (list.isEmpty()) throw ProviderError(ProviderProblem.FORMAT, "القائمة فارغة")
            return list
        } finally {
            runCatching { conn.disconnect() }
        }
    }
}
