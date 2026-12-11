package io.github.artcraftandroid.tooncraft.velro.device

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import io.github.artcraftandroid.tooncraft.velro.ErrorCenter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import rikka.shizuku.Shizuku

/**
 * التحكم المتقدم بالهاتف عبر Shizuku (مكتبة MIT): أوامر بصلاحية «adb shell» دون روت، تعمل فقط إذا ثبّت
 * المستخدم تطبيق Shizuku وشغّله وسمح لڤيلرو. كما في موزاييك: واي فاي، بلوتوث، إيقاف تطبيق، وأوامر shell
 * من قائمة مسموحة فقط. كل أمر يغيّر الجهاز حساس ويحتاج تأكيد المستخدم في المحادثة.
 */
object ShizukuBridge {
    private const val REQUEST = 4207
    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"

    enum class State(val ar: String) {
        NOT_INSTALLED("تطبيق Shizuku غير مثبت"),
        NOT_RUNNING("Shizuku مثبت لكنه لا يعمل؛ افتحه وشغّله"),
        NO_PERMISSION("Shizuku يعمل لكن ڤيلرو لم يُمنح الإذن"),
        READY("جاهز"),
    }

    fun installed(c: Context): Boolean = runCatching { c.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0); true }.getOrDefault(false)

    fun state(c: Context): State = when {
        !installed(c) -> State.NOT_INSTALLED
        !runCatching { Shizuku.pingBinder() }.getOrDefault(false) -> State.NOT_RUNNING
        runCatching { Shizuku.isPreV11() || Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED }.getOrDefault(true) -> State.NO_PERMISSION
        else -> State.READY
    }

    /** يطلب الإذن إن كان Shizuku يعمل، أو يفتح تطبيقه/صفحته. */
    fun request(c: Context): String = when (state(c)) {
        State.NO_PERMISSION -> { runCatching { Shizuku.requestPermission(REQUEST) }; "طلبت الإذن من Shizuku؛ وافق في النافذة الظاهرة." }
        State.NOT_RUNNING -> { c.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)?.let { c.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }; State.NOT_RUNNING.ar }
        State.NOT_INSTALLED -> {
            runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://shizuku.rikka.app/download/")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            State.NOT_INSTALLED.ar + "؛ فتحت صفحة تنزيله."
        }
        State.READY -> "Shizuku جاهز."
    }

    /** أوامر shell المسموحة: بداية الأمر يجب أن تطابق واحدة منها. لا أوامر حذف أو صلاحيات. */
    private val allowed = listOf(
        "svc wifi ", "svc bluetooth ", "svc data ", "cmd bluetooth_manager ", "cmd wifi ",
        "am force-stop ", "am start ", "input tap ", "input swipe ", "input text ", "input keyevent ",
        "settings get ", "settings put system ", "settings put secure location_mode ", "pm list packages", "dumpsys battery", "getprop ",
    )
    private val forbidden = Regex("[;&|`$><\\n]|\\brm\\b|\\breboot\\b|\\bpm (uninstall|clear|grant|revoke)\\b|\\bsu\\b")

    fun check(command: String): String? {
        val t = command.trim()
        if (forbidden.containsMatchIn(t)) return "الأمر يحتوي رموزاً أو عمليات ممنوعة"
        if (allowed.none { t.startsWith(it) || t == it.trim() }) return "الأمر غير مسموح. المسموح: " + allowed.joinToString("، ") { it.trim() }
        return null
    }

    /** ينفذ أمراً عبر Shizuku ويعيد مخرجاته (أو يرمي استثناء بسبب عربي). */
    suspend fun run(c: Context, command: String): String = withContext(Dispatchers.IO) {
        val st = state(c)
        if (st != State.READY) throw IllegalStateException(st.ar)
        check(command)?.let { throw IllegalArgumentException(it) }
        ErrorCenter.op("Shizuku: ${command.take(60)}")
        withTimeout(15_000) {
            // newProcess خاص في واجهة Shizuku 13؛ هذا هو الطريق المعروف الذي يستعمله المطورون
            val m = Shizuku::class.java.getDeclaredMethod("newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java)
            m.isAccessible = true
            val p = m.invoke(null, arrayOf("sh", "-c", command), null, null) as Process
            val out = p.inputStream.bufferedReader().readText()
            val err = p.errorStream.bufferedReader().readText()
            val code = p.waitFor()
            if (code != 0) throw IllegalStateException("فشل الأمر ($code): ${err.ifBlank { out }.take(300)}")
            out.ifBlank { "تم" }.take(2000)
        }
    }

    /** أوامر أدومي: shizuku.wifi / shizuku.bluetooth / shizuku.forcestop / shizuku.shell */
    suspend fun tool(c: Context, name: String, args: List<String>): DeviceTools.Result {
        val on = args.firstOrNull()?.lowercase() in setOf("on", "تشغيل", "شغل", "enable", "true", "1")
        val cmd = when (name) {
            "shizuku.wifi" -> "svc wifi " + if (on) "enable" else "disable"
            "shizuku.bluetooth" -> "svc bluetooth " + if (on) "enable" else "disable"
            "shizuku.forcestop" -> "am force-stop " + (args.firstOrNull() ?: "")
            else -> args.joinToString(" ")
        }
        return try {
            val out = run(c, cmd)
            DeviceTools.Result(true, when (name) {
                "shizuku.wifi" -> "الواي فاي ${if (on) "شُغّل" else "أُطفئ"}"
                "shizuku.bluetooth" -> "البلوتوث ${if (on) "شُغّل" else "أُطفئ"}"
                "shizuku.forcestop" -> "أوقفت ${args.firstOrNull()}"
                else -> "النتيجة: ${out.take(400)}"
            })
        } catch (e: Exception) {
            val why = (e.cause ?: e).message ?: e.javaClass.simpleName
            if (state(c) != State.READY) request(c)
            DeviceTools.Result(false, why)
        }
    }
}
