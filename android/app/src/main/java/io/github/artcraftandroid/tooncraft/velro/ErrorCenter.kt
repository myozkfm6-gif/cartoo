package io.github.artcraftandroid.tooncraft.velro

import android.content.Context
import android.os.Build
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.UUID

/** يحجب المفاتيح وكلمات السر من أي نص قبل حفظه أو تصديره. */
object Redact {
    private val patterns = listOf(
        Regex("(?i)bearer\\s+[A-Za-z0-9._\\-]{8,}"),
        Regex("\\b(sk|gsk|rk|pk|xai|hf|ghp|github_pat)[-_][A-Za-z0-9_\\-]{12,}"),
        Regex("\\bAIza[0-9A-Za-z_\\-]{20,}"),
        Regex("\\bAQ\\.[A-Za-z0-9_\\-]{12,}"),
        Regex("(?i)(api[_-]?key|token|secret|password|passwd|authorization)\\s*[:=]\\s*[\"']?[^\\s\"',}]{4,}"),
        Regex("\\b\\d{13,19}\\b"),
    )

    fun clean(text: String): String {
        var out = text
        for (p in patterns) out = p.replace(out, "[محجوب]")
        return out
    }
}

enum class Severity(val ar: String) { INFO("معلومة"), WARNING("تحذير"), ERROR("خطأ"), CRITICAL("حرج") }

data class ErrorEntry(
    val id: String,
    val time: Long,
    val section: String,
    val type: String,
    val severity: Severity,
    val message: String,
    val details: String,
    val recentOps: List<String>,
    val taskState: String,
)

/** مركز الأخطاء والتقارير: يحفظ الأخطاء محلياً ويبني تقريراً بلا أي أسرار. */
object ErrorCenter {
    private const val MAX = 120
    private const val OPS = 30
    private var file: File? = null
    private var appVersion = ""
    val entries = mutableStateListOf<ErrorEntry>()
    private val ops = ArrayDeque<String>()
    private val stamp get() = SimpleDateFormat("HH:mm:ss", Locale.ROOT)

    fun init(context: Context) {
        if (file != null) return
        file = File(context.filesDir, "velro_errors.json")
        appContext = context.applicationContext
        appVersion = runCatching {
            val i = context.packageManager.getPackageInfo(context.packageName, 0)
            "${i.versionName} (${i.longVersionCode})"
        }.getOrDefault("?")
        load()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                record("التطبيق", "انهيار غير متوقع", Severity.CRITICAL, "توقف التطبيق بسبب خطأ غير معالج", error, persistNow = true)
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** يسجّل عملية حديثة (تظهر في التقرير كسياق للخطأ). */
    @Synchronized
    fun op(text: String) {
        ops.addLast("${stamp.format(Date())} ${Redact.clean(text)}")
        while (ops.size > OPS) ops.removeFirst()
    }

    @Synchronized
    fun record(
        section: String,
        type: String,
        severity: Severity,
        message: String,
        error: Throwable? = null,
        persistNow: Boolean = false,
    ) {
        if (error != null) recorded.add(error)
        val details = buildString {
            if (error != null) {
                // السطر الأول من تتبع المكدس هو النوع والرسالة نفسها: لا يُكرر
                append(error.javaClass.simpleName.ifBlank { error.javaClass.name }).append(": ").append(error.message ?: "").append('\n')
                append(error.stackTraceToString().lineSequence().drop(1).take(40).joinToString("\n"))
            }
        }
        val entry = ErrorEntry(
            id = nextId(),
            time = System.currentTimeMillis(),
            section = section,
            type = type,
            severity = severity,
            message = Redact.clean(message),
            details = Redact.clean(details),
            recentOps = ops.toList(),
            taskState = Redact.clean(TaskCenter.summary()),
        )
        val add = { entries.add(0, entry); while (entries.size > MAX) entries.removeAt(entries.lastIndex) }
        if (persistNow || android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) add()
        else android.os.Handler(android.os.Looper.getMainLooper()).post { add() }
        save(entry, persistNow)
    }

    private val recorded = java.util.Collections.newSetFromMap(java.util.WeakHashMap<Throwable, Boolean>())

    @Synchronized
    fun wasRecorded(e: Throwable) = e in recorded

    private var counter = 0

    /** رقم فريد مقروء: VE-يوم-تسلسل-عشوائي، مثل VE-20261211-0007-3fa2. */
    private fun nextId(): String {
        counter++
        return "VE-" + SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(Date()) + "-" + counter.toString().padStart(4, '0') + "-" + UUID.randomUUID().toString().take(4)
    }

    /** الذاكرة والأداء الآن (للتقارير ومركز الأداء). */
    fun performance(): String {
        val rt = Runtime.getRuntime()
        val used = (rt.totalMemory() - rt.freeMemory()) / 1_048_576
        val max = rt.maxMemory() / 1_048_576
        val native = android.os.Debug.getNativeHeapAllocatedSize() / 1_048_576
        val ctx = appContext
        val sys = ctx?.let {
            val am = it.getSystemService(android.app.ActivityManager::class.java)
            val mi = android.app.ActivityManager.MemoryInfo().also { m -> am.getMemoryInfo(m) }
            "ذاكرة الجهاز المتاحة ${mi.availMem / 1_048_576} من ${mi.totalMem / 1_048_576} م.ب${if (mi.lowMemory) " (منخفضة!)" else ""}"
        } ?: ""
        return "ذاكرة كوتلن $used/$max م.ب، ذاكرة المحرك الأصلية $native م.ب، المعالجات ${rt.availableProcessors()}. $sys"
    }

    private var appContext: Context? = null

    private val saved = ArrayList<ErrorEntry>()

    @Synchronized
    private fun save(entry: ErrorEntry, now: Boolean) {
        saved.add(0, entry)
        while (saved.size > MAX) saved.removeAt(saved.lastIndex)
        val f = file ?: return
        runCatching {
            val arr = JSONArray()
            saved.forEach { arr.put(toJson(it)) }
            f.writeText(arr.toString())
        }
    }

    private fun load() {
        val f = file ?: return
        runCatching {
            if (!f.exists()) return
            val arr = JSONArray(f.readText())
            for (i in 0 until arr.length()) {
                val e = fromJson(arr.getJSONObject(i))
                saved.add(e)
                entries.add(e)
            }
        }
    }

    @Synchronized
    fun clear() {
        saved.clear()
        entries.clear()
        file?.delete()
    }

    private fun toJson(e: ErrorEntry) = JSONObject().apply {
        put("id", e.id); put("time", e.time); put("section", e.section); put("type", e.type)
        put("severity", e.severity.name); put("message", e.message); put("details", e.details)
        put("recentOps", JSONArray(e.recentOps)); put("taskState", e.taskState)
    }

    private fun fromJson(o: JSONObject): ErrorEntry {
        val ops = o.optJSONArray("recentOps")
        return ErrorEntry(
            o.optString("id"), o.optLong("time"), o.optString("section"), o.optString("type"),
            runCatching { Severity.valueOf(o.optString("severity")) }.getOrDefault(Severity.ERROR),
            o.optString("message"), o.optString("details"),
            List(ops?.length() ?: 0) { ops!!.getString(it) }, o.optString("taskState"),
        )
    }

    fun format(time: Long): String = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date(time))

    fun entryText(e: ErrorEntry): String = buildString {
        appendLine("[${e.severity.ar}] ${e.type}  (رقم ${e.id})")
        appendLine("القسم: ${e.section}")
        appendLine("الوقت: ${format(e.time)}")
        appendLine("الوصف: ${e.message}")
        if (e.details.isNotBlank()) { appendLine("التفاصيل التقنية:"); appendLine(e.details) }
        if (e.recentOps.isNotEmpty()) { appendLine("آخر العمليات:"); e.recentOps.forEach { appendLine("  $it") } }
        if (e.taskState.isNotBlank()) appendLine("حالة المهام: ${e.taskState}")
    }

    /** تقرير كامل نصي (بلا مفاتيح أو كلمات سر). */
    fun reportText(): String = buildString {
        appendLine("تقرير أخطاء VELRO STUDIO / استوديو ڤيلرو")
        appendLine("إصدار التطبيق: $appVersion")
        appendLine("أندرويد: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("الجهاز: ${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine("وقت التقرير: ${format(System.currentTimeMillis())}")
        appendLine("حالة المهام: ${Redact.clean(TaskCenter.summary())}")
        appendLine("الأداء: ${performance()}")
        appendLine("ملاحظة: أسماء الدوال المختصرة (مثل dm.X) تُفك بملف mapping.txt المرفق مع نسخة البناء نفسها.")
        appendLine("عدد الأخطاء: ${entries.size}")
        appendLine("=".repeat(32))
        entries.forEach { appendLine(entryText(it)); appendLine("-".repeat(32)) }
    }

    /** نفس التقرير بصيغة JSON. */
    fun reportJson(): String = JSONObject().apply {
        put("app", "VELRO STUDIO")
        put("appVersion", appVersion)
        put("android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
        put("generatedAt", format(System.currentTimeMillis()))
        put("tasks", Redact.clean(TaskCenter.summary()))
        put("performance", performance())
        put("errors", JSONArray().also { a -> entries.forEach { a.put(toJson(it)) } })
    }.toString(2)
}
