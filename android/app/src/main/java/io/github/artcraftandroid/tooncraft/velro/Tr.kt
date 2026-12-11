package io.github.artcraftandroid.tooncraft.velro

import android.content.res.AssetManager

/**
 * ترجمة نصوص واجهة الاستوديو عند الرسم فقط (لا تُترجم أي بيانات أو معرّفات تقرؤها الشيفرة).
 * القاموس في assets/ar_strings.tsv (إنجليزي ⟶ عربي، مفصولان بـ Tab). ما ليس فيه يبقى كما هو.
 */
object Tr {
    @Volatile private var map: Map<String, String> = emptyMap()
    @Volatile var enabled = true
    private val numbered = Regex("^(.+?) (\\d+)$")
    private val cache = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun load(assets: AssetManager) {
        if (map.isNotEmpty()) return
        runCatching {
            val m = HashMap<String, String>(1024)
            assets.open("ar_strings.tsv").bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (line in lines) {
                    val i = line.indexOf('\t')
                    if (i > 0) m[line.substring(0, i)] = line.substring(i + 1).trim()
                }
            }
            map = m
        }.onFailure { ErrorCenter.record("الاستوديو", "قاموس الترجمة", Severity.WARNING, "تعذر تحميل قاموس العربية: ${it.message}", it) }
    }

    fun t(s: String): String {
        if (!enabled || s.isEmpty() || map.isEmpty()) return s
        map[s]?.let { return it }
        val hit = cache[s]
        if (hit != null) return hit
        var out = s
        val n = numbered.find(s)
        if (n != null) map[n.groupValues[1]]?.let { out = "$it ${n.groupValues[2]}" }
        else if (s.endsWith("…") || s.endsWith("...")) map[s.trimEnd('…', '.')]?.let { out = "$it…" }
        if (cache.size < 4000) cache[s] = out
        return out
    }
}
