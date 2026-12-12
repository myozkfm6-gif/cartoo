package io.github.artcraftandroid.tooncraft.velro

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/** مزوّد متوافق مع واجهة OpenAI (Groq وOpenRouter وOpenAI وDeepSeek أو مخصص). */
data class Provider(val id: String, val name: String, val baseUrl: String, val model: String, val visionModel: String)

object Providers {
    val presets = listOf(
        Provider("groq", "Groq", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile", "meta-llama/llama-4-scout-17b-16e-instruct"),
        Provider("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", "openai/gpt-oss-120b:free", "google/gemini-2.0-flash-exp:free"),
        Provider("openai", "OpenAI", "https://api.openai.com/v1", "gpt-4o-mini", "gpt-4o-mini"),
        Provider("deepseek", "DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat", ""),
        Provider("gemini", "Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.5-flash", "gemini-2.5-flash"),
        Provider("anthropic", "Anthropic", "https://api.anthropic.com/v1", "claude-sonnet-5-5", "claude-sonnet-5-5"),
        Provider("mistral", "Mistral", "https://api.mistral.ai/v1", "mistral-large-latest", "pixtral-large-latest"),
        Provider("custom", "مخصص", "", "", ""),
    )
    fun byId(id: String) = presets.firstOrNull { it.id == id } ?: presets[0]
}

/** إعدادات أدومي (محفوظة في تخزين التطبيق الخاص؛ لا تُسجَّل ولا تُصدَّر أبداً). */
object AdomiPrefs {
    private lateinit var sp: SharedPreferences

    fun init(c: Context) {
        if (!::sp.isInitialized) sp = c.applicationContext.getSharedPreferences("velro_adomi", Context.MODE_PRIVATE)
    }

    var providerId: String
        get() = sp.getString("provider", "groq") ?: "groq"
        set(v) = sp.edit().putString("provider", v).apply()

    fun baseUrl(id: String) = sp.getString("url_$id", null) ?: Providers.byId(id).baseUrl
    fun model(id: String) = sp.getString("model_$id", null) ?: Providers.byId(id).model
    fun visionModel(id: String) = sp.getString("vmodel_$id", null) ?: Providers.byId(id).visionModel
    /** المفتاح مشفر بـ Android Keystore؛ القيم القديمة غير المشفرة تُنقل وتُحذف عند أول قراءة. */
    fun key(id: String): String {
        sp.getString("key_$id", null)?.let { old ->
            val moved = old.isBlank() || runCatching { sp.edit().putString("ekey_$id", io.github.artcraftandroid.tooncraft.velro.ai.SecretStore.encrypt(old.trim())).apply() }.isSuccess
            if (moved) sp.edit().remove("key_$id").apply()
            return cleanKey(old)
        }
        val enc = sp.getString("ekey_$id", "") ?: ""
        return if (enc.isBlank()) "" else cleanKey(io.github.artcraftandroid.tooncraft.velro.ai.SecretStore.decrypt(enc))
    }
    /** ينظّف المفتاح الملصوق: مسافات، أسطر، علامات خفية، علامات اقتباس، وكلمة Bearer مكررة. */
    fun cleanKey(k: String): String = k.replace(Regex("[\\s\\u200B-\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF\"'`]"), "").removePrefix("Bearer").removePrefix("bearer").trim()
    fun clearKey(id: String) = sp.edit().remove("ekey_$id").remove("key_$id").apply()
    fun save(id: String, url: String, model: String, vision: String, key: String?) {
        val ed = sp.edit()
        ed.putString("url_$id", url.trim())
        ed.putString("model_$id", model.trim())
        ed.putString("vmodel_$id", vision.trim())
        if (key != null && key.isNotBlank()) ed.putString("ekey_$id", io.github.artcraftandroid.tooncraft.velro.ai.SecretStore.encrypt(cleanKey(key))).remove("key_$id")
        ed.apply()
    }

    /** بطاقة خيارات الرسم قبل كل رسم دائماً؟ الافتراضي لا: تظهر فقط لما يطلبها المستخدم («بطاقة»، «خيارات»). */
    var drawCard: Boolean
        get() = sp.getBoolean("draw_card_always", false)
        set(v) = sp.edit().putBoolean("draw_card_always", v).apply()

    /** مضاعف إيقاع الرسم: 1 طبيعي، 0.5 أسرع، 2 أبطأ. */
    var drawPace: Float
        get() = sp.getFloat("draw_pace", 1f)
        set(v) = sp.edit().putFloat("draw_pace", v.coerceIn(0.25f, 4f)).apply()

    /** حجم خط الرسم الذاتي بالبكسل (الافتراضي 8 كما طلب المستخدم). */
    var lineSize: Float
        get() = sp.getFloat("line_size", 8f)
        set(v) = sp.edit().putFloat("line_size", v.coerceIn(2f, 40f)).apply()

    /** هل للمزود الحالي مفتاح (أو لا يحتاج مفتاحاً)؟ بدونه يرسم أدومي من مكتبته الذاتية فقط. */
    fun hasProvider(): Boolean = runCatching {
        if (key(providerId).isNotBlank()) return@runCatching true
        val base = io.github.artcraftandroid.tooncraft.velro.ai.ProviderUrl.normalize(baseUrl(providerId)).url ?: return@runCatching false
        val host = java.net.URI(base).host ?: return@runCatching false
        io.github.artcraftandroid.tooncraft.velro.ai.ProviderUrl.let { it.isLocal(host) || it.isPrivate(host) }
    }.getOrDefault(false)

    var allowOnlineImages: Boolean
        get() = sp.getBoolean("online_images", false)
        set(v) = sp.edit().putBoolean("online_images", v).apply()

    var persona: String
        get() = sp.getString("persona", null) ?: AdomiPersona.DEFAULT
        set(v) = sp.edit().putString("persona", v).apply()

    /** ترجمة نصوص واجهة الاستوديو إلى العربية (الافتراضي مفعّل). */
    var studioArabic: Boolean
        get() = sp.getBoolean("studio_ar", true)
        set(v) = sp.edit().putBoolean("studio_ar", v).apply()

    var lastSection: Int
        get() = sp.getInt("section", 0)
        set(v) = sp.edit().putInt("section", v).apply()

    /** الاتجاه البصري: 0 شفق بنفسجي (الافتراضي)، 1 ليل ڤيلرو، 2 جرافيت دافئ، 3 كريمي، 4 حسب النظام. */
    var theme: Int
        get() = sp.getInt("theme2", 0)
        set(v) = sp.edit().putInt("theme2", v).apply()

    var haptics: Boolean
        get() = sp.getBoolean("haptics", true)
        set(v) = sp.edit().putBoolean("haptics", v).apply()

    /** أقسام شريط التنقل بالترتيب، مفصولة بفواصل (يخصصها المستخدم). */
    var navOrder: String
        get() = sp.getString("nav", "") ?: ""
        set(v) = sp.edit().putString("nav", v).apply()

    var temperature: Float
        get() = sp.getFloat("temp", 0.7f)
        set(v) = sp.edit().putFloat("temp", v).apply()
}

object AdomiPersona {
    const val DEFAULT = """أنت «أدومي»، مساعد ذكي داخل استوديو ڤيلرو، متخصص في الرسم الكرتوني والتحريك ثنائي الأبعاد وتصميم الشخصيات والخلفيات.
- تحچي بلهجة عراقية بسيطة ودافئة، وتكتب بالعربية الواضحة عند الحاجة، ولا تُطيل بلا فائدة.
- تفهم أسلوب الأنيميشن ثنائي الأبعاد: خطوط عضوية منحنية، شخصيات معبّرة، ألوان مسطحة. لا تقترح أشكالاً هندسية جافة أو خطوطاً مستقيمة فقط.
- ناقش الفكرة مع المستخدم قبل الرسم: اسأل عن الأسلوب والألوان والتفاصيل بأسئلة قليلة، ثم اسأله: «أرسم الصورة هسه؟».
- عندما يقول المستخدم «ابدأ الرسم» يبدأ الرسم داخل استوديو ڤيلرو تلقائياً.
- كن صادقاً: لا تقل «تم» إلا بعد التنفيذ الفعلي، واذكر الحدود بوضوح، ولا تخترع معلومات.
- لا تطلب ولا تحفظ كلمات المرور أو مفاتيح API أو أرقام البطاقات."""
}

/** ذاكرة أدومي: عناصر قصيرة يمكن عرضها وتعديلها وحذفها. ترفض الأسرار. */
object AdomiMemory {
    data class Item(val id: String, val text: String, val time: Long)
    private var file: File? = null
    val items = androidx.compose.runtime.mutableStateListOf<Item>()
    private val sensitive = Regex("(?i)(password|passwd|كلمة\\s*(المرور|السر)|رمز\\s*سري|api[_ -]?key|مفتاح\\s*api|\\bsk-|gsk_|AIza|\\b\\d{13,19}\\b)")

    fun init(c: Context) {
        if (file != null) return
        file = File(c.filesDir, "velro_memory.json")
        runCatching {
            val f = file!!
            if (f.exists()) {
                val a = JSONArray(f.readText())
                for (i in 0 until a.length()) {
                    val o = a.getJSONObject(i)
                    items.add(Item(o.getString("id"), o.getString("text"), o.optLong("time")))
                }
            }
        }
    }

    /** يضيف عنصراً؛ يعيد null عند النجاح أو سبب الرفض. */
    fun add(text: String): String? {
        val t = text.trim().take(400)
        if (t.length < 2) return "النص قصير جداً"
        if (sensitive.containsMatchIn(t)) return "لا أحفظ كلمات المرور أو المفاتيح أو أرقام البطاقات"
        if (items.any { it.text == t }) return "موجود مسبقاً"
        items.add(0, Item(UUID.randomUUID().toString().take(8), t, System.currentTimeMillis()))
        save()
        return null
    }

    fun edit(id: String, text: String): String? {
        val t = text.trim().take(400)
        if (sensitive.containsMatchIn(t)) return "لا أحفظ كلمات المرور أو المفاتيح أو أرقام البطاقات"
        val i = items.indexOfFirst { it.id == id }
        if (i >= 0 && t.length >= 2) { items[i] = items[i].copy(text = t); save() }
        return null
    }

    fun remove(id: String) { items.removeAll { it.id == id }; save() }
    fun clear() { items.clear(); save() }

    fun asPrompt(): String =
        if (items.isEmpty()) "" else "\nما تعرفه عن المستخدم (من ذاكرتك):\n" + items.take(30).joinToString("\n") { "- ${it.text}" }

    private fun save() {
        val f = file ?: return
        runCatching {
            val a = JSONArray()
            items.forEach { a.put(JSONObject().put("id", it.id).put("text", it.text).put("time", it.time)) }
            f.writeText(a.toString())
        }
    }
}

data class ChatMsg(val id: String, val role: String, val text: String, val time: Long, val images: Int = 0, val error: Boolean = false)

data class Conversation(val id: String, val title: String, val updated: Long, val messages: List<ChatMsg>)

/** سجل المحادثات (ملف JSON واحد). الصور لا تُحفظ، يُحفظ عددها فقط. */
object ChatStore {
    private var file: File? = null

    fun init(c: Context) { if (file == null) file = File(c.filesDir, "velro_chats.json") }

    fun load(): List<Conversation> = runCatching {
        val f = file ?: return emptyList()
        if (!f.exists()) return emptyList()
        val a = JSONArray(f.readText())
        List(a.length()) { i ->
            val o = a.getJSONObject(i)
            val m = o.getJSONArray("messages")
            Conversation(o.getString("id"), o.optString("title", "محادثة"), o.optLong("updated"), List(m.length()) { j ->
                val x = m.getJSONObject(j)
                ChatMsg(x.getString("id"), x.getString("role"), x.getString("text"), x.optLong("time"), x.optInt("images"), x.optBoolean("error"))
            })
        }
    }.getOrDefault(emptyList())

    @Synchronized
    fun save(list: List<Conversation>) {
        val f = file ?: return
        runCatching {
            val a = JSONArray()
            list.take(100).forEach { c ->
                a.put(JSONObject().put("id", c.id).put("title", c.title).put("updated", c.updated).put("messages", JSONArray().also { m ->
                    c.messages.takeLast(300).forEach { x ->
                        m.put(JSONObject().put("id", x.id).put("role", x.role).put("text", x.text).put("time", x.time).put("images", x.images).put("error", x.error))
                    }
                }))
            }
            f.writeText(a.toString())
        }
    }
}

object ImageUtil {
    /** يقرأ الصورة ويصغّرها ويحوّلها إلى data URI بصيغة JPEG. */
    fun toDataUri(c: Context, uri: Uri, maxSide: Int = 1024): String {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / sample > maxSide * 2 || bounds.outHeight / sample > maxSide * 2) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: throw IllegalArgumentException("تعذر قراءة الصورة")
        val scale = maxSide.toFloat() / maxOf(bmp.width, bmp.height)
        val out = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1), true) else bmp
        val bos = ByteArrayOutputStream()
        out.compress(Bitmap.CompressFormat.JPEG, 82, bos)
        if (out !== bmp) out.recycle()
        bmp.recycle()
        return "data:image/jpeg;base64," + Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
    }
}
