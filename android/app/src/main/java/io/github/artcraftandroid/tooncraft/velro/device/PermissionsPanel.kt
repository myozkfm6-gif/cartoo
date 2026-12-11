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
