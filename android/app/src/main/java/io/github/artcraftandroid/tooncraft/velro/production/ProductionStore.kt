package io.github.artcraftandroid.tooncraft.velro.production

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * ملف الشخصية (Character Bible): الذاكرة البصرية التي يرجع لها أدومي كلما رسم الشخصية، لتبقى ثابتة
 * بين المشاهد: الوجه والشعر والملابس والألوان والنِسب والتعابير، وصور مرجعية للاتجاهات.
 */
data class Character(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String,
    val role: String = "",
    val look: String = "",
    val face: String = "",
    val hair: String = "",
    val clothes: String = "",
    val colours: List<String> = emptyList(),
    val proportions: String = "",
    val expressions: String = "",
    val notes: String = "",
    /** صور مرجعية منسوخة داخل التطبيق: أمام، جانب، خلف (مسارات ملفات). */
    val front: String = "",
    val side: String = "",
    val back: String = "",
    val updated: Long = System.currentTimeMillis(),
) {
    /** وصف يُعطى للنموذج قبل رسم الشخصية. */
    fun brief(): String = buildString {
        append("CHARACTER «$name»")
        if (role.isNotBlank()) append(" ($role)")
        append(": ")
        listOf("look" to look, "face" to face, "hair" to hair, "clothes" to clothes, "proportions" to proportions, "expressions" to expressions, "notes" to notes)
            .filter { it.second.isNotBlank() }.forEach { append(it.first).append(": ").append(it.second.trim()).append(". ") }
        if (colours.isNotEmpty()) append("exact colours: ").append(colours.joinToString(" ")).append(". ")
        append("Keep this design identical every time.")
    }
}

data class Scene(
    val id: String = UUID.randomUUID().toString().take(8),
    val title: String,
    val description: String = "",
    val characters: List<String> = emptyList(),
    val seconds: Float = 3f,
    val status: String = "فكرة",
    val project: String = "",
)

data class Episode(
    val id: String = UUID.randomUUID().toString().take(8),
    val title: String,
    val summary: String = "",
    val scenes: List<Scene> = emptyList(),
    val updated: Long = System.currentTimeMillis(),
)

/** حركة محفوظة لإعادة الاستعمال: سلسلة أوامر أدومي («CMD ...») تُنفَّذ كما هي على المشروع المفتوح. */
data class Motion(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String,
    val description: String = "",
    val commands: String,
)

object ProductionStore {
    val characters = mutableStateListOf<Character>()
    val episodes = mutableStateListOf<Episode>()
    val motions = mutableStateListOf<Motion>()
    private var dir: File? = null

    val refsDir: File? get() = dir?.let { File(it, "refs").apply { mkdirs() } }

    fun init(c: Context) {
        if (dir != null) return
        dir = File(c.filesDir, "velro_production").apply { mkdirs() }
        runCatching { read("characters.json")?.let { a -> for (i in 0 until a.length()) characters.add(character(a.getJSONObject(i))) } }
        runCatching { read("episodes.json")?.let { a -> for (i in 0 until a.length()) episodes.add(episode(a.getJSONObject(i))) } }
        runCatching { read("motions.json")?.let { a -> for (i in 0 until a.length()) motions.add(motion(a.getJSONObject(i))) } }
        if (motions.isEmpty()) motions.addAll(Defaults.motions)
        // ورقة أدومي المرجعية ثابتة في المكتبة دائماً (يمكن تعديلها، ولا تُحذف تلقائياً)
        if (characters.none { it.id == ADOMI.id }) { characters.add(0, ADOMI); runCatching { saveCharacters() } }
    }

    /** ورقة شخصية أدومي كما في صورته المرجعية (docs/ADOMI_CHARACTER_AR.md). */
    val ADOMI = Character(
        id = "adomi", name = "أدومي", role = "مساعد الاستوديو وبطله",
        look = "ولد كرتوني بأسلوب تلفزيوني مسطح، رأس كبير جداً مربع بزوايا مستديرة (نحو خُمسَي الطول)، جسم صغير، يقف مائلاً قليلاً",
        face = "عينان مغمضتان مبتسمتان على شكل قوسين، حاجبان قوسيان رفيعان، أنف دائري بلفة صغيرة، ابتسامة واسعة بفم وردي إلى يسار الوجه (زاوية ثلاثة أرباع)",
        hair = "أسود مجعد على شكل حلقات خربشة متداخلة فوق الرأس ونازلة على الجانبين، خطوط بلا تعبئة",
        clothes = "قميص عنابي بكم قصير وفتحة رقبة دائرية، بنطال أبيض، حذاء بني",
        colours = listOf("#B8957A بشرة", "#7A3848 قميص", "#EDEDED بنطال", "#5A3A22 حذاء", "#E49AA0 فم", "#111111 شعر وخطوط"),
        proportions = "الرأس أعرض من الجذع بنحو مرة ونصف، الذراعان متقاطعتان على الصدر في الوضع الأساسي، الساقان نحيفتان",
        expressions = "فرح (الأساسي)، حزين، متفاجئ، غاضب، هادئ — مع ثبات شكل الرأس والشعر والألوان",
        notes = "الخطوط سوداء بسماكة واحدة، الألوان مسطحة بلا تدرج، الخلفية الافتراضية في صورته حمراء. أمر «ارسم نفسك» يرسمه من مكتبة الرسم بلا مزود.",
    )

    private fun read(name: String): JSONArray? {
        val f = File(dir ?: return null, name)
        return if (f.exists()) JSONArray(f.readText()) else null
    }

    /** يكتب الملف كاملاً عبر ملف مؤقت ثم إعادة تسمية، فلا يتلف عند انقطاع مفاجئ. */
    private fun write(name: String, a: JSONArray) {
        val d = dir ?: return
        val tmp = File(d, "$name.tmp")
        tmp.writeText(a.toString())
        if (!tmp.renameTo(File(d, name))) { File(d, name).writeText(a.toString()); tmp.delete() }
    }

    fun saveCharacters() = write("characters.json", JSONArray().also { a -> characters.forEach { a.put(json(it)) } })
    fun saveEpisodes() = write("episodes.json", JSONArray().also { a -> episodes.forEach { a.put(json(it)) } })
    fun saveMotions() = write("motions.json", JSONArray().also { a -> motions.forEach { a.put(json(it)) } })

    fun upsert(c: Character) {
        val i = characters.indexOfFirst { it.id == c.id }
        if (i >= 0) characters[i] = c.copy(updated = System.currentTimeMillis()) else characters.add(0, c)
        saveCharacters()
    }

    fun upsert(e: Episode) {
        val i = episodes.indexOfFirst { it.id == e.id }
        if (i >= 0) episodes[i] = e.copy(updated = System.currentTimeMillis()) else episodes.add(0, e)
        saveEpisodes()
    }

    fun upsert(m: Motion) {
        val i = motions.indexOfFirst { it.id == m.id }
        if (i >= 0) motions[i] = m else motions.add(0, m)
        saveMotions()
    }

    /** الشخصيات المذكورة بالاسم في نص (لإعطاء أدومي ملفاتها قبل الرسم). */
    fun mentioned(text: String): List<Character> {
        val t = text.lowercase()
        return characters.filter { it.name.isNotBlank() && t.contains(it.name.lowercase()) }
    }

    // ── JSON ──
    private fun JSONObject.s(k: String) = optString(k, "")
    private fun list(a: JSONArray?) = List(a?.length() ?: 0) { a!!.optString(it) }

    fun json(c: Character) = JSONObject().apply {
        put("id", c.id); put("name", c.name); put("role", c.role); put("look", c.look); put("face", c.face); put("hair", c.hair)
        put("clothes", c.clothes); put("colours", JSONArray(c.colours)); put("proportions", c.proportions); put("expressions", c.expressions)
        put("notes", c.notes); put("front", c.front); put("side", c.side); put("back", c.back); put("updated", c.updated)
    }

    fun character(o: JSONObject) = Character(
        o.s("id"), o.s("name"), o.s("role"), o.s("look"), o.s("face"), o.s("hair"), o.s("clothes"), list(o.optJSONArray("colours")),
        o.s("proportions"), o.s("expressions"), o.s("notes"), o.s("front"), o.s("side"), o.s("back"), o.optLong("updated"),
    )

    private fun json(s: Scene) = JSONObject().apply {
        put("id", s.id); put("title", s.title); put("description", s.description); put("characters", JSONArray(s.characters))
        put("seconds", s.seconds.toDouble()); put("status", s.status); put("project", s.project)
    }

    private fun scene(o: JSONObject) = Scene(o.s("id"), o.s("title"), o.s("description"), list(o.optJSONArray("characters")), o.optDouble("seconds", 3.0).toFloat(), o.s("status").ifBlank { "فكرة" }, o.s("project"))

    private fun json(e: Episode) = JSONObject().apply {
        put("id", e.id); put("title", e.title); put("summary", e.summary); put("updated", e.updated)
        put("scenes", JSONArray().also { a -> e.scenes.forEach { a.put(json(it)) } })
    }

    private fun episode(o: JSONObject): Episode {
        val a = o.optJSONArray("scenes")
        return Episode(o.s("id"), o.s("title"), o.s("summary"), List(a?.length() ?: 0) { scene(a!!.getJSONObject(it)) }, o.optLong("updated"))
    }

    private fun json(m: Motion) = JSONObject().apply { put("id", m.id); put("name", m.name); put("description", m.description); put("commands", m.commands) }
    private fun motion(o: JSONObject) = Motion(o.s("id"), o.s("name"), o.s("description"), o.s("commands"))
}

/** حركات جاهزة في البنك من أول تشغيل (أوامر حقيقية على المحرك، يعدّلها المستخدم أو يحذفها). */
object Defaults {
    val motions = listOf(
        Motion("m-hold", "تثبيت 4 إطارات", "ينسخ رسم الإطار الحالي إلى 4 إطارات تالية (توقف/تمسك).",
            "CMD drawing.duplicate\nCMD drawing.duplicate\nCMD drawing.duplicate\nCMD drawing.duplicate"),
        Motion("m-blink", "تجهيز رمشة", "3 إطارات جديدة بطبقات للعين: مفتوحة، نصف، مغلقة.",
            "CMD drawing.duplicate\nCMD layer.add عين نصف مغلقة\nCMD drawing.duplicate\nCMD layer.add عين مغلقة"),
        Motion("m-onion", "وضع التحريك", "يفعّل قشرة البصل ويضبط السرعة 12 إطاراً/ثانية للرسم إطاراً إطاراً.",
            "CMD onion on\nCMD fps 12"),
        Motion("m-play", "معاينة الحركة", "يشغّل الحركة من الإطار الأول.", "CMD frame 1\nCMD play"),
    )
}
