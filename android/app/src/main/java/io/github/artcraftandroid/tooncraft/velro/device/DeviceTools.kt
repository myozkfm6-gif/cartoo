package io.github.artcraftandroid.tooncraft.velro.device

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import io.github.artcraftandroid.tooncraft.velro.tools.ToolCall
import io.github.artcraftandroid.tooncraft.velro.tools.ToolCommands
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * أوامر الهاتف التي كانت في موزاييك، مكتوبة من جديد بكوتلن داخل ڤيلرو. كل أمر يعيد نتيجته الفعلية:
 * عند غياب إذن لا يفشل بصمت بل يقول أي إذن ينقص، ويفتح شاشة النظام المناسبة حيث يُسمح بذلك.
 * الاتصال والرسائل والبريد حساسة: لا تصل هنا إلا بعد تأكيد المستخدم في المحادثة.
 */
object DeviceTools {
    data class Result(val ok: Boolean, val note: String)

    private fun has(c: Context, p: String) = ContextCompat.checkSelfPermission(c, p) == PackageManager.PERMISSION_GRANTED

    private fun start(c: Context, i: Intent): Boolean = try {
        c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (e: ActivityNotFoundException) { false } catch (e: SecurityException) { false }

    suspend fun run(c: Context, call: ToolCall): Result = withContext(Dispatchers.Main) {
        val a = call.args
        when (call.name) {
            "phone.call" -> {
                val number = resolveNumber(c, a.joinToString(" ")) ?: return@withContext Result(false, "لم أجد رقماً أو جهة اتصال بهذا الاسم${if (!has(c, Manifest.permission.READ_CONTACTS)) " (إذن جهات الاتصال غير ممنوح)" else ""}")
                val direct = has(c, Manifest.permission.CALL_PHONE)
                val ok = start(c, Intent(if (direct) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))))
                Result(ok, if (!ok) "لا يوجد تطبيق اتصال" else if (direct) "أتصل بـ $number" else "فتحت شاشة الاتصال على $number (اضغط اتصال؛ امنح إذن الاتصال ليتم مباشرة)")
            }
            "sms" -> {
                val f = ToolCommands.fields(call)
                val number = resolveNumber(c, f[0]) ?: return@withContext Result(false, "لم أجد رقماً لـ «${f[0]}»")
                val msg = f.drop(1).joinToString(" | ")
                if (has(c, Manifest.permission.SEND_SMS)) {
                    runCatching {
                        val sms = c.getSystemService(SmsManager::class.java)
                        sms.sendMultipartTextMessage(number, null, sms.divideMessage(msg), null, null)
                    }.fold({ Result(true, "أرسلت الرسالة إلى $number") }, { Result(false, "فشل الإرسال: ${it.message}") })
                } else {
                    val ok = start(c, Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number))).putExtra("sms_body", msg))
                    Result(ok, if (ok) "فتحت تطبيق الرسائل جاهزة إلى $number (اضغط إرسال)" else "لا يوجد تطبيق رسائل")
                }
            }
            "email" -> {
                val f = ToolCommands.fields(call)
                val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).putExtra(Intent.EXTRA_EMAIL, arrayOf(f[0]))
                    .putExtra(Intent.EXTRA_SUBJECT, f.getOrElse(1) { "" }).putExtra(Intent.EXTRA_TEXT, f.drop(2).joinToString(" | "))
                val ok = start(c, i)
                Result(ok, if (ok) "فتحت البريد جاهزاً إلى ${f[0]} (اضغط إرسال)" else "لا يوجد تطبيق بريد")
            }
            "contact.search" -> {
                if (!has(c, Manifest.permission.READ_CONTACTS)) return@withContext Result(false, "امنح إذن جهات الاتصال من «صلاحيات أدومي»")
                val found = withContext(Dispatchers.IO) { searchContacts(c, a.joinToString(" ")) }
                Result(found.isNotEmpty(), if (found.isEmpty()) "لا توجد نتائج" else found.joinToString("\n") { "${it.first}: ${it.second}" })
            }
            "alarm" -> {
                val (h, m) = a[0].split(':', '.').map { it.toInt() }
                val i = Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, h).putExtra(AlarmClock.EXTRA_MINUTES, m)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, a.drop(1).joinToString(" ").ifBlank { "أدومي" }).putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                val ok = start(c, i)
                Result(ok, if (ok) "ضبطت منبّهاً على ${"%02d:%02d".format(h, m)}" else "لا يوجد تطبيق ساعة يقبل المنبهات")
            }
            "timer" -> {
                val i = Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, a[0].toInt())
                    .putExtra(AlarmClock.EXTRA_MESSAGE, a.drop(1).joinToString(" ").ifBlank { "أدومي" }).putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                val ok = start(c, i)
                Result(ok, if (ok) "ضبطت مؤقتاً ${a[0]} ثانية" else "لا يوجد تطبيق ساعة يقبل المؤقت")
            }
            "volume" -> {
                val am = c.getSystemService(AudioManager::class.java)
                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                val v = (max * a[0].toInt() / 100f).toInt().coerceIn(0, max)
                runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, v, AudioManager.FLAG_SHOW_UI) }
                    .fold({ Result(am.getStreamVolume(AudioManager.STREAM_MUSIC) == v, "صوت الوسائط ${a[0]}%") }, { Result(false, "النظام منع تغيير الصوت (وضع عدم الإزعاج؟)") })
            }
            "brightness" -> {
                if (!Settings.System.canWrite(c)) {
                    start(c, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + c.packageName)))
                    return@withContext Result(false, "يحتاج إذن «تعديل إعدادات النظام»؛ فتحت لك شاشته، فعّله ثم أعد الطلب")
                }
                runCatching {
                    Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                    Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (a[0].toInt() * 255 / 100).coerceIn(1, 255))
                }.fold({ Result(true, "السطوع ${a[0]}%") }, { Result(false, "تعذر تغيير السطوع: ${it.message}") })
            }
            "app.open" -> {
                val name = a.joinToString(" ")
                val pkg = findApp(c, name) ?: return@withContext Result(false, "لم أجد تطبيقاً باسم «$name»")
                val i = c.packageManager.getLaunchIntentForPackage(pkg.second) ?: return@withContext Result(false, "التطبيق لا يُفتح من الخارج")
                Result(start(c, i), "فتحت ${pkg.first}")
            }
            "url.open" -> Result(start(c, Intent(Intent.ACTION_VIEW, Uri.parse(a[0]))), "فتحت الرابط")
            "speak" -> Speech.speak(c, a.joinToString(" ")).let { Result(it == null, it ?: "أنطق النص") }
            "shizuku.wifi", "shizuku.bluetooth", "shizuku.forcestop", "shizuku.shell" -> ShizukuBridge.tool(c, call.name, a)
            else -> if (call.name.startsWith("screen.")) ScreenControl.run(call) else Result(false, "أمر غير معروف")
        }
    }

    private fun resolveNumber(c: Context, who: String): String? {
        val digits = who.filter { it.isDigit() || it == '+' }
        if (digits.count { it.isDigit() } >= 3 && digits.length >= who.trim().length - 4) return digits
        if (!has(c, Manifest.permission.READ_CONTACTS)) return null
        return searchContacts(c, who).firstOrNull()?.second
    }

    fun searchContacts(c: Context, q: String): List<Pair<String, String>> {
        if (q.isBlank()) return emptyList()
        val out = ArrayList<Pair<String, String>>()
        c.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?", arrayOf("%${q.trim()}%"), null,
        )?.use { cur -> while (cur.moveToNext() && out.size < 10) out.add(cur.getString(0) to cur.getString(1)) }
        return out
    }

    /** أقرب تطبيق باسمه الظاهر (اسم، رمز التطبيق). */
    fun findApp(c: Context, name: String): Pair<String, String>? {
        val pm = c.packageManager
        val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launch, 0).map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
        val n = name.trim().lowercase()
        return apps.firstOrNull { it.first.lowercase() == n } ?: apps.firstOrNull { it.first.lowercase().contains(n) }
            ?: apps.firstOrNull { it.second.lowercase().contains(n.replace(" ", "")) }
    }
}
