package io.github.artcraftandroid.tooncraft.velro.ai

import java.net.URI

/**
 * تنظيف عنوان خدمة النموذج كما يكتبه المستخدم أو يلصقه من الهاتف.
 *
 * سبب خطأ «عنوان الخدمة غير صالح» سابقاً: العنوان كان يُستعمل كما هو، فمسافة أو علامة اتجاه
 * مخفية (RLM/LRM من لوحة المفاتيح العربية) أو نقص «https://» أو لصق العنوان الكامل
 * «.../chat/completions» كانت تكسر بناء الرابط. هنا يُنظف كل ذلك قبل الاستعمال، ولا يعتمد على أندرويد.
 */
object ProviderUrl {
    /** النتيجة: عنوان أساسي نظيف بلا «/» أخيرة، أو سبب عربي واضح. */
    data class Result(val url: String?, val error: String?) {
        val ok get() = url != null
    }

    private val invisible = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF\\u00A0\\s]")
    private val endpoints = listOf("/chat/completions", "/completions", "/models", "/messages", "/responses", "/embeddings")

    fun normalize(raw: String): Result {
        var u = raw.replace(invisible, "").trim().trim('"', '\'', '<', '>')
        if (u.isEmpty()) return Result(null, "لم يُكتب عنوان الخدمة.")
        u = u.replace('\\', '/')
        if (u.startsWith("//")) u = "https:$u"
        if (!Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://").containsMatchIn(u)) {
            u = (if (isLocal(u.substringBefore('/').substringBefore(':'))) "http://" else "https://") + u
        }
        val scheme = u.substringBefore("://").lowercase()
        if (scheme != "http" && scheme != "https") return Result(null, "العنوان يجب أن يبدأ بـ https:// (وصل: $scheme://).")
        u = scheme + "://" + u.substringAfter("://")
        u = u.substringBefore('?').substringBefore('#')
        while (u.endsWith("/")) u = u.dropLast(1)
        var changed = true
        while (changed) {
            changed = false
            for (e in endpoints) if (u.lowercase().endsWith(e)) { u = u.dropLast(e.length); changed = true }
            while (u.endsWith("/")) u = u.dropLast(1)
        }
        val uri = try { URI(u) } catch (e: Exception) { return Result(null, "العنوان يحتوي رموزاً غير مسموحة.") }
        val host = uri.host
        if (host.isNullOrBlank()) return Result(null, "لم أجد اسم الخادم في العنوان. مثال صحيح: https://api.groq.com/openai/v1")
        if (!host.contains('.') && !isLocal(host)) return Result(null, "اسم الخادم «$host» ناقص. مثال صحيح: https://api.openai.com/v1")
        if (scheme == "http" && !isLocal(host) && !isPrivate(host)) return Result(null, "أندرويد يمنع http غير المشفر لهذا الخادم. استعمل https://")
        return Result(u, null)
    }

    /** العناوين التي تُجرَّب لجلب النماذج: كما هو، ثم مع /v1 إن لم يكن فيه إصدار. */
    fun candidates(base: String): List<String> {
        val hasVersion = Regex("/v\\d+(beta|alpha)?\\d*$|/openai$|/api$", RegexOption.IGNORE_CASE).containsMatchIn(base)
        return if (hasVersion) listOf(base) else listOf(base, "$base/v1")
    }

    fun isLocal(host: String) = host.equals("localhost", true) || host == "127.0.0.1" || host == "10.0.2.2" || host == "[::1]"

    fun isPrivate(host: String): Boolean {
        val p = host.split('.').mapNotNull { it.toIntOrNull() }
        if (p.size != 4) return false
        return p[0] == 10 || (p[0] == 192 && p[1] == 168) || (p[0] == 172 && p[1] in 16..31)
    }
}
