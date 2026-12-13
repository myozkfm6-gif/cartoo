package io.github.artcraftandroid.tooncraft.velro.draw.art

import android.content.Context
import org.json.JSONObject
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * قاعدة المعرفة الفنية القابلة للبحث (بديل خفيف عن RAG يعمل بلا إنترنت وبلا نموذج):
 * مداخل مكتوبة بكلماتنا من دليل أدومي والكتب المرجعية، لكل مدخل مصدره وصفحاته
 * (assets/knowledge/art_kb.json). لا يُحمَّل نص أي كتاب؛ الملف كله نحو 80 كيلوبايت.
 *
 * البحث: تطبيع عربي (همزات، تاء مربوطة، تشكيل) + نزع «ال/و/ب» + أوزان TF-IDF،
 * والعنوان والوسوم أثقل من النص. يُستعمل:
 *  - بلا مزود: يجيب أدومي أسئلة الرسم من أقرب مدخل مع ذكر المصدر.
 *  - مع أي مزود: [contextFor] يضيف أقرب 2-3 مداخل فقط إلى تعليمات النموذج (استرجاع جزئي).
 * هذا ليس تدريباً لأوزان النموذج؛ هو معرفة خارجية تُسترجع عند الحاجة.
 */
object KnowledgeBase {

    data class Source(val book: String, val pages: String)
    data class Entry(val id: String, val title: String, val tags: List<String>, val body: String, val sources: List<Source>) {
        fun citation(): String = sources.joinToString("؛ ") { "${it.book}، ${it.pages}" }
    }
    data class Hit(val entry: Entry, val score: Double)

    @Volatile var entries: List<Entry> = emptyList(); private set
    private var index: List<Map<String, Double>> = emptyList()
    private var idf: Map<String, Double> = emptyMap()

    val loaded get() = entries.isNotEmpty()

    /** يحمّل الملف من أصول التطبيق مرة واحدة (يُستدعى عند بدء التطبيق، خارج الخيط الرئيسي). */
    fun load(c: Context) {
        if (loaded) return
        runCatching { c.assets.open("knowledge/art_kb.json").bufferedReader().use { load(it.readText()) } }
    }

    fun load(json: String) {
        val a = JSONObject(json).getJSONArray("entries")
        val list = ArrayList<Entry>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            val tags = o.getJSONArray("tags").let { t -> List(t.length()) { t.getString(it) } }
            val src = o.getJSONArray("sources").let { s -> List(s.length()) { s.getJSONObject(it).let { x -> Source(x.getString("book"), x.getString("pages")) } } }
            list.add(Entry(o.getString("id"), o.getString("title"), tags, o.getString("body"), src))
        }
        // مواضيع ArtKnowledge المدمجة تبقى قابلة للبحث أيضاً
        for (t in ArtKnowledge.topics) if (list.none { it.id == t.id }) list.add(Entry(t.id, t.title, t.keys, t.body, listOf(Source("معرفة فنية عامة في مكتبة أدومي", "—"))))
        build(list)
    }

    private fun build(list: List<Entry>) {
        val docs = list.map { e ->
            val m = HashMap<String, Double>()
            fun add(text: String, w: Double) { for (t in tokens(text)) m[t] = (m[t] ?: 0.0) + w }
            add(e.title, 3.0); add(e.tags.joinToString(" "), 3.0); add(e.body, 1.0)
            m
        }
        val df = HashMap<String, Int>()
        docs.forEach { d -> d.keys.forEach { df[it] = (df[it] ?: 0) + 1 } }
        val n = docs.size.toDouble()
        idf = df.mapValues { ln(1.0 + n / it.value) }
        index = docs.map { d ->
            val v = d.mapValues { (k, tf) -> (1.0 + ln(tf)) * (idf[k] ?: 0.0) }
            val norm = sqrt(v.values.sumOf { it * it }).coerceAtLeast(1e-9)
            v.mapValues { it.value / norm }
        }
        entries = list
    }

    /** أقرب [k] مداخل للسؤال مع درجة التشابه (0..1). */
    fun search(query: String, k: Int = 3, minScore: Double = 0.06): List<Hit> {
        if (!loaded) return emptyList()
        val q = HashMap<String, Double>()
        for (t in tokens(query)) q[t] = (q[t] ?: 0.0) + 1.0
        val qv = q.mapValues { (t, tf) -> (1.0 + ln(tf)) * (idf[t] ?: 0.0) }
        val qn = sqrt(qv.values.sumOf { it * it }).takeIf { it > 0 } ?: return emptyList()
        return index.mapIndexed { i, d -> Hit(entries[i], qv.entries.sumOf { (t, w) -> w * (d[t] ?: 0.0) } / qn) }
            .filter { it.score >= minScore }.sortedByDescending { it.score }.take(k)
    }

    /** نص قصير يُضاف لتعليمات أي نموذج: أقرب المداخل مع مصادرها (لا يتجاوز [maxChars]). */
    fun contextFor(query: String, k: Int = 3, maxChars: Int = 1800): String {
        val hits = search(query, k)
        if (hits.isEmpty()) return ""
        val sb = StringBuilder("\n\nمعرفة فنية مسترجعة لهذا الطلب (من قاعدة معرفة أدومي، اذكر المصدر إن نقلت منها):")
        for (h in hits) {
            val chunk = "\n• ${h.entry.title}: ${h.entry.body} [المصدر: ${h.entry.citation()}]"
            if (sb.length + chunk.length > maxChars) { sb.append(chunk.take((maxChars - sb.length).coerceAtLeast(0))); break }
            sb.append(chunk)
        }
        return sb.toString()
    }

    /** جواب بلا مزود: أقرب مدخل مع مصدره. */
    fun answer(question: String): Entry? {
        val hit = search(question, 1, minScore = 0.12).firstOrNull() ?: return null
        // لا نجيب إلا إذا غطّى المدخل نصف كلمات السؤال على الأقل، حتى لا تجرّ كلمة عابرة (مثل «اليوم») جواباً لا علاقة له.
        val q = tokens(question).toSet()
        val i = entries.indexOf(hit.entry)
        val covered = q.count { (index[i][it] ?: 0.0) > 0.0 }
        return if (q.isNotEmpty() && covered * 2 >= q.size) hit.entry else null
    }

    // ── التطبيع ──

    private val stop = setOf("في", "من", "على", "الى", "عن", "مع", "او", "ثم", "هل", "ما", "شلون", "كيف", "شنو", "اريد", "ارسم", "علمني", "يعني", "هذا", "هذه", "ان", "لا", "كل", "the", "a", "an", "of", "to", "and", "in", "how", "what", "is")

    fun tokens(text: String): List<String> {
        val out = ArrayList<String>()
        for (w0 in Composer.norm(text).split(Regex("\\s+"))) {
            if (w0.length < 2 || w0 in stop) continue
            var w = w0
            for (pre in listOf("وال", "بال", "فال", "كال", "لل", "ال")) if (w.startsWith(pre) && w.length - pre.length >= 2) { w = w.removePrefix(pre); break }
            if (w.length >= 4 && (w.startsWith("و") || w.startsWith("ب"))) w = w.drop(1)
            for (suf in listOf("ات", "ين", "ون", "ها", "هم", "يه", "ه", "ي")) if (w.endsWith(suf) && w.length - suf.length >= 3) { w = w.removeSuffix(suf); break }
            if (w !in stop && w.length >= 2) out.add(w)
        }
        return out
    }
}
