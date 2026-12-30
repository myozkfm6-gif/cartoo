package io.github.artcraftandroid.tooncraft.velro.device

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.core.content.ContextCompat
import io.github.artcraftandroid.tooncraft.velro.PanelFrame

/** صلاحيات أدومي: كل واحدة اختيارية، تُطلب فقط عندما يضغط المستخدم عليها، ويظهر حالها الفعلي. */
@Composable
fun PermissionsPanel(onBack: () -> Unit) {
    val c = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    // الحالة تتغير خارج التطبيق (إعدادات النظام): تُقرأ من جديد كل ثانية ما دامت اللوحة ظاهرة
    androidx.compose.runtime.LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1000); tick++ } }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    fun has(p: String) = ContextCompat.checkSelfPermission(c, p) == PackageManager.PERMISSION_GRANTED
    PanelFrame("صلاحيات أدومي", onBack) {
        @Suppress("UNUSED_EXPRESSION") tick
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("كلها اختيارية. بدونها يفتح أدومي تطبيق النظام لتكمل أنت الخطوة الأخيرة بنفسك.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Item("الاتصال المباشر", "يتصل بعد تأكيدك بدل فتح شاشة الاتصال فقط", has(Manifest.permission.CALL_PHONE)) { ask.launch(arrayOf(Manifest.permission.CALL_PHONE)) }
            Item("إرسال الرسائل", "يرسل الرسالة بعد تأكيدك بدل فتح تطبيق الرسائل", has(Manifest.permission.SEND_SMS)) { ask.launch(arrayOf(Manifest.permission.SEND_SMS)) }
            Item("جهات الاتصال", "للبحث عن رقم بالاسم: «اتصل بأحمد»", has(Manifest.permission.READ_CONTACTS)) { ask.launch(arrayOf(Manifest.permission.READ_CONTACTS)) }
            Item("الميكروفون", "للكلام مع أدومي بالصوت", has(Manifest.permission.RECORD_AUDIO)) { ask.launch(arrayOf(Manifest.permission.RECORD_AUDIO)) }
            Item("تعديل إعدادات النظام", "لتغيير سطوع الشاشة", Settings.System.canWrite(c)) {
                c.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + c.packageName)))
            }
            Item("التحكم بالشاشة (خدمة الوصول)", "قراءة الشاشة والضغط والكتابة في التطبيقات الأخرى عندما تطلب ذلك. لا يقرأ حقول كلمات المرور.", ScreenControl.enabled) {
                c.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            val shz = ShizukuBridge.state(c)
            Item("Shizuku (تحكم متقدم)", "واي فاي، بلوتوث، إيقاف تطبيقات، وأوامر مسموحة. الحالة: ${shz.ar}", shz == ShizukuBridge.State.READY) {
                android.widget.Toast.makeText(c, ShizukuBridge.request(c), android.widget.Toast.LENGTH_LONG).show()
            }
            Item("الظهور فوق التطبيقات", "لفقاعة أدومي العائمة فوق باقي التطبيقات", FloatingAdomi.canShow(c)) { FloatingAdomi.askPermission(c) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("أدومي العائم", style = MaterialTheme.typography.bodyLarge)
                    Text(if (FloatingAdomi.running) "الفقاعة ظاهرة الآن. اسحبها لأسفل الشاشة لإغلاقها." else "فقاعة تكلّم منها أدومي وأنت داخل أي تطبيق", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                androidx.compose.material3.Switch(checked = FloatingAdomi.running, onCheckedChange = { on ->
                    if (!on) FloatingAdomi.stop(c)
                    else if (!FloatingAdomi.canShow(c)) FloatingAdomi.askPermission(c)
                    else FloatingAdomi.start(c)?.let { android.widget.Toast.makeText(c, it, android.widget.Toast.LENGTH_LONG).show() }
                    tick++
                })
            }
            androidx.compose.material3.HorizontalDivider()
            TelegramSection()
        }
    }
}

@Composable
private fun Item(title: String, note: String, granted: Boolean, onAsk: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (granted) Text("✔ مفعّل", color = MaterialTheme.colorScheme.primary)
        else OutlinedButton(onClick = onAsk) { Text("تفعيل") }
    }
}

/** إعداد التحكم عن بعد عبر تيليغرام. الرمز يُحفظ مشفراً ولا يُعرض إلا مخفياً. */
@Composable
private fun TelegramSection() {
    val tg = io.github.artcraftandroid.tooncraft.velro.remote.TelegramBridge
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var token by remember { androidx.compose.runtime.mutableStateOf("") }
    var note by remember { androidx.compose.runtime.mutableStateOf("") }
    var on by remember { androidx.compose.runtime.mutableStateOf(tg.enabled) }
    var tick by remember { mutableIntStateOf(0) }
    @Suppress("UNUSED_EXPRESSION") tick
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("التحكم عن بعد عبر تيليغرام", style = MaterialTheme.typography.titleMedium)
        Text("أنشئ بوتاً من BotFather والصق رمزه هنا. من بعيد ينفّذ أدومي أوامر الاستوديو فقط؛ الاتصال والرسائل والتحكم بالشاشة لا تُنفَّذ إلا من داخل التطبيق. يعمل ما دام التطبيق مفتوحاً أو في الخلفية.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (tg.hasToken) Text("الرمز المحفوظ: ${tg.maskedToken}", style = MaterialTheme.typography.bodySmall)
        androidx.compose.material3.OutlinedTextField(token, { token = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(if (tg.hasToken) "رمز جديد (اختياري)" else "رمز البوت") },
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                note = runCatching { tg.setToken(token); token = ""; "حُفظ الرمز مشفراً" }.getOrElse { it.message ?: "رمز غير صالح" }; tick++
            }, enabled = token.isNotBlank()) { Text("حفظ") }
            OutlinedButton(onClick = { scope.launch { note = runCatching { "يعمل: " + tg.test() }.getOrElse { it.message ?: "فشل" } } }, enabled = tg.hasToken) { Text("اختبار") }
            if (tg.hasToken) OutlinedButton(onClick = { tg.forget(); on = false; note = "حُذف الرمز"; tick++ }) { Text("حذف") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("تفعيل الاستقبال", Modifier.weight(1f))
            androidx.compose.material3.Switch(on, { v -> on = v; tg.enabled = v }, enabled = tg.hasToken)
        }
        if (tg.hasToken) {
            Text("الحالة: ${tg.status}", style = MaterialTheme.typography.bodySmall)
            if (tg.pairedChat == 0L) Text("للاقتران أرسل إلى البوت:  /start ${tg.pairCode}", color = MaterialTheme.colorScheme.primary)
            else Row(verticalAlignment = Alignment.CenterVertically) {
                Text("مقترن بمحادثة واحدة ✔", Modifier.weight(1f))
                OutlinedButton(onClick = { tg.unpair(); tick++ }) { Text("فك الاقتران") }
            }
        }
        var api by remember { androidx.compose.runtime.mutableStateOf(if (tg.hasToken) tg.apiBase else "https://api.telegram.org") }
        androidx.compose.material3.OutlinedTextField(api, { api = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("عنوان خادم Bot API (اتركه كما هو إلا إذا كان محجوباً)") })
        if (api.trim() != tg.apiBase && api.trim().startsWith("https://")) OutlinedButton(onClick = { tg.apiBase = api; note = "حُفظ العنوان" }) { Text("حفظ العنوان") }
        if (note.isNotBlank()) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
    }
}
