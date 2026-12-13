package io.github.artcraftandroid.tooncraft.velro

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class TaskState(val ar: String) {
    RUNNING("قيد التنفيذ"), PAUSED("متوقفة مؤقتاً"), DONE("اكتملت"), FAILED("فشلت"),
    CANCELLED("أُلغيت"), INTERRUPTED("انقطعت"),
}

data class VelroTask(
    val id: String,
    val kind: String,
    val title: String,
    val state: TaskState,
    val progress: Float,
    val startedAt: Long,
    val updatedAt: Long,
    val detail: String,
) {
    val active get() = state == TaskState.RUNNING || state == TaskState.PAUSED
}

/** يتحكم بمهمة جارية: إيقاف مؤقت وإلغاء تعاونيين. */
class TaskControl(val id: String) {
    @Volatile var paused = false
    @Volatile var cancelled = false
    /** سبب الإلغاء كما طلبه من ألغى (المستخدم من زر الإيقاف، أو النظام). */
    @Volatile var reason: String? = null

    /** تُستدعى بين الخطوات: تنتظر أثناء الإيقاف المؤقت وترمي عند الإلغاء. */
    suspend fun checkpoint() {
        while (paused && !cancelled) delay(150)
        if (cancelled) throw CancellationException("أُلغيت المهمة")
    }
}

/**
 * مركز المهام: مستقل عن الشاشات، فالمهمة تستمر عند التنقل بين الأقسام. حالتها تُحفظ، وأي مهمة كانت
 * جارية عند إغلاق التطبيق بشكل مفاجئ تُعرض لاحقاً "انقطعت" ولا تُعرض أبداً كأنها ما زالت تعمل.
 */
object TaskCenter {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _tasks = MutableStateFlow<List<VelroTask>>(emptyList())
    val tasks: StateFlow<List<VelroTask>> = _tasks
    private val controls = HashMap<String, TaskControl>()
    private val jobs = HashMap<String, Job>()
    private var file: File? = null
    private var app: Context? = null

    fun init(context: Context) {
        if (file != null) return
        app = context.applicationContext
        file = File(context.filesDir, "velro_tasks.json")
        val loaded = runCatching {
            val f = file!!
            if (!f.exists()) emptyList() else {
                val a = JSONArray(f.readText())
                List(a.length()) { read(a.getJSONObject(it)) }
            }
        }.getOrDefault(emptyList())
        _tasks.value = loaded.map {
            if (it.active) it.copy(state = TaskState.INTERRUPTED, detail = "أُغلق التطبيق قبل اكتمال المهمة", updatedAt = System.currentTimeMillis()) else it
        }
        persist()
    }

    /** ملخص قصير لحالة المهام (للتقارير). */
    fun summary(): String {
        val list = _tasks.value
        if (list.isEmpty()) return "لا مهام"
        return list.take(6).joinToString("; ") { "${it.title}=${it.state.ar}" }
    }

    /**
     * يشغّل [block] كمهمة في نطاق التطبيق (لا يرتبط بأي شاشة). يعيد رقم المهمة.
     * [block] يستدعي [TaskControl.checkpoint] دورياً ويبلّغ التقدم عبر [update].
     */
    private val again = HashMap<String, () -> Unit>()

    /** هل يمكن إعادة محاولة هذه المهمة (فشلت أو انقطعت في هذه الجلسة وتعرف طريقة إعادتها). */
    fun canRetry(id: String) = again.containsKey(id) && _tasks.value.any { it.id == id && (it.state == TaskState.FAILED || it.state == TaskState.INTERRUPTED || it.state == TaskState.CANCELLED) }

    fun retry(id: String): Boolean {
        if (!canRetry(id)) return false
        val f = again.remove(id) ?: return false
        ErrorCenter.op("إعادة محاولة مهمة $id")
        f()
        return true
    }

    fun launch(kind: String, title: String, retry: (() -> Unit)? = null, block: suspend (TaskControl) -> String?): String {
        val id = UUID.randomUUID().toString().take(8)
        val control = TaskControl(id)
        val now = System.currentTimeMillis()
        synchronized(this) {
            if (retry != null) again[id] = retry
            controls[id] = control
            _tasks.value = (listOf(VelroTask(id, kind, title, TaskState.RUNNING, 0f, now, now, "")) + _tasks.value).take(60)
        }
        persist()
        ErrorCenter.op("بدأت مهمة: $title")
        wakeService()
        jobs[id] = scope.launch {
            try {
                val note = block(control)
                finish(id, TaskState.DONE, note ?: "")
            } catch (e: CancellationException) {
                // ما الذي أوقفها فعلاً: المستخدم، أم انتهاء المهلة، أم توقف لم يطلبه أحد
                val last = _tasks.value.firstOrNull { it.id == id }
                val where = last?.let { " عند ${(it.progress * 100).toInt()}%" + (if (it.detail.isNotBlank()) " («${it.detail.take(60)}»)" else "") }.orEmpty()
                when {
                    control.cancelled -> finish(id, TaskState.CANCELLED, (control.reason ?: "أوقفها المستخدم") + where)
                    e is kotlinx.coroutines.TimeoutCancellationException -> {
                        finish(id, TaskState.FAILED, "انتهت المهلة$where")
                        ErrorCenter.record("المهام", "انتهت مهلة مهمة: $title", Severity.WARNING, "لم تكتمل المهمة في الوقت المحدد$where", e)
                    }
                    else -> {
                        finish(id, TaskState.INTERRUPTED, "توقفت دون طلب منك$where: ${e.message ?: "إلغاء من النظام"}")
                        ErrorCenter.record("المهام", "توقف غير متوقع: $title", Severity.WARNING, "توقفت المهمة دون أن تطلب ذلك$where. السبب التقني: ${e.message ?: e.javaClass.simpleName}", e)
                    }
                }
            } catch (e: Throwable) {
                finish(id, TaskState.FAILED, e.message ?: e.javaClass.simpleName)
                // لا يُسجَّل الخطأ مرتين: إن سجّله القسم نفسه يكفي
                if (!ErrorCenter.wasRecorded(e)) ErrorCenter.record("المهام", "فشل مهمة: $title", Severity.ERROR, e.message ?: "فشلت المهمة", e)
            }
        }
        return id
    }

    fun update(id: String, progress: Float? = null, detail: String? = null) {
        change(id) { it.copy(progress = progress ?: it.progress, detail = detail ?: it.detail, updatedAt = System.currentTimeMillis()) }
    }

    fun pause(id: String) {
        controls[id]?.paused = true
        change(id) { if (it.state == TaskState.RUNNING) it.copy(state = TaskState.PAUSED, updatedAt = System.currentTimeMillis()) else it }
    }

    fun resume(id: String) {
        controls[id]?.paused = false
        change(id) { if (it.state == TaskState.PAUSED) it.copy(state = TaskState.RUNNING, updatedAt = System.currentTimeMillis()) else it }
    }

    fun cancel(id: String, reason: String = "أوقفها المستخدم") {
        controls[id]?.let { it.cancelled = true; it.paused = false; it.reason = reason }
        ErrorCenter.op("إلغاء مهمة $id: $reason")
        jobs[id]?.cancel()
    }

    fun wasCancelledByUser(control: TaskControl) = control.cancelled

    fun cancelAll(reason: String = "أوقفها المستخدم (إيقاف الكل)") { _tasks.value.filter { it.active }.forEach { cancel(it.id, reason) } }

    fun clearFinished() {
        _tasks.value = _tasks.value.filter { it.active }
        persist()
    }

    val anyActive get() = _tasks.value.any { it.active }

    private fun finish(id: String, state: TaskState, detail: String) {
        synchronized(this) { controls.remove(id); jobs.remove(id) }
        change(id) { it.copy(state = state, progress = if (state == TaskState.DONE) 1f else it.progress, detail = detail, updatedAt = System.currentTimeMillis()) }
        ErrorCenter.op("انتهت المهمة (${state.ar})")
    }

    private fun change(id: String, f: (VelroTask) -> VelroTask) {
        synchronized(this) { _tasks.value = _tasks.value.map { if (it.id == id) f(it) else it } }
        persist()
        wakeService()
    }

    private fun wakeService() {
        val c = app ?: return
        runCatching {
            if (anyActive) ContextCompat.startForegroundService(c, Intent(c, TaskService::class.java))
        }.onFailure { ErrorCenter.record("المهام", "خدمة الخلفية", Severity.WARNING, "تعذر تشغيل خدمة الخلفية: ${it.message}", it) }
    }

    @Synchronized
    private fun persist() {
        val f = file ?: return
        runCatching {
            val a = JSONArray()
            _tasks.value.forEach { a.put(write(it)) }
            f.writeText(a.toString())
        }
    }

    private fun write(t: VelroTask) = JSONObject().apply {
        put("id", t.id); put("kind", t.kind); put("title", t.title); put("state", t.state.name)
        put("progress", t.progress.toDouble()); put("startedAt", t.startedAt); put("updatedAt", t.updatedAt); put("detail", t.detail)
    }

    private fun read(o: JSONObject) = VelroTask(
        o.optString("id"), o.optString("kind"), o.optString("title"),
        runCatching { TaskState.valueOf(o.optString("state")) }.getOrDefault(TaskState.INTERRUPTED),
        o.optDouble("progress", 0.0).toFloat(), o.optLong("startedAt"), o.optLong("updatedAt"), o.optString("detail"),
    )
}
