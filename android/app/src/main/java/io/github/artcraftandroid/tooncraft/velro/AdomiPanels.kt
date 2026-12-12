package io.github.artcraftandroid.tooncraft.velro

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun hhmm(t: Long) = SimpleDateFormat("HH:mm", Locale.ROOT).format(Date(t))

@Composable
fun PanelFrame(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("رجوع") }
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(horizontal = 6.dp))
            actions()
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
    }
}

@Composable
private fun Ltr(content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr,
        content = content,
    )
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit, ltr: Boolean = false, secret: Boolean = false, lines: Int = 1, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) },
        singleLine = lines == 1, minLines = lines, maxLines = if (lines == 1) 1 else lines + 6,
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else KeyboardType.Text),
        textStyle = LocalTextStyle.current.copy(textDirection = if (ltr) TextDirection.Ltr else TextDirection.Content),
        modifier = modifier.fillMaxWidth(),
    )
}

// ───────────────────────── إعدادات النموذج ─────────────────────────

@Composable
fun ModelSettingsPanel(onBack: () -> Unit) {
    var provider by remember { mutableStateOf(AdomiPrefs.providerId) }
    var url by remember(provider) { mutableStateOf(AdomiPrefs.baseUrl(provider)) }
    var model by remember(provider) { mutableStateOf(AdomiPrefs.model(provider)) }
    var vision by remember(provider) { mutableStateOf(AdomiPrefs.visionModel(provider)) }
    var key by remember(provider) { mutableStateOf("") }
    var temp by remember { mutableStateOf(AdomiPrefs.temperature) }
    var online by remember { mutableStateOf(AdomiPrefs.allowOnlineImages) }
    var status by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var models by remember(provider) { mutableStateOf<List<String>>(emptyList()) }
    var filter by remember(provider) { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val saved = AdomiPrefs.key(provider).isNotBlank()

    fun save() {
        AdomiPrefs.providerId = provider
        AdomiPrefs.save(provider, url, model, vision, key.ifBlank { null })
        AdomiPrefs.temperature = temp
        AdomiPrefs.allowOnlineImages = online
        key = ""
    }

    PanelFrame("إعدادات النموذج و API", onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("المزوّد", style = MaterialTheme.typography.titleSmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Providers.presets.forEach { p ->
                    FilterChip(selected = provider == p.id, onClick = { provider = p.id }, label = { Text(p.name) })
                }
            }
            Ltr {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Field("Base URL", url, { url = it }, ltr = true)
                    io.github.artcraftandroid.tooncraft.velro.ai.ProviderUrl.normalize(url).let { n ->
                        if (url.isNotBlank() && n.error != null) Text(n.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        else if (n.url != null && n.url != url.trim()) Text("سيُستعمل: ${n.url}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                    Field("Model", model, { model = it }, ltr = true)
                    Field("Vision model (للصور)", vision, { vision = it }, ltr = true)
                    Field(if (saved) "API Key (محفوظ — اكتب مفتاحاً جديداً لاستبداله)" else "API Key", key, { key = it }, ltr = true, secret = true)
                }
            }
            OutlinedButton(enabled = !testing, onClick = {
                testing = true; status = "جارٍ جلب النماذج…"
                scope.launch {
                    status = try {
                        val k = key.ifBlank { AdomiPrefs.key(provider) }
                        val r = io.github.artcraftandroid.tooncraft.velro.ai.ModelCatalog.fetch(url, k)
                        models = r.models
                        if (r.baseUrl != url.trim()) url = r.baseUrl
                        "وُجد ${r.models.size} نموذجاً. اختر واحداً من القائمة."
                    } catch (e: Throwable) {
                        val p = io.github.artcraftandroid.tooncraft.velro.ai.ModelCatalog.classify(e)
                        ErrorCenter.record("إعدادات النموذج", "فشل جلب النماذج", Severity.WARNING, e.message ?: p.ar, e)
                        "تعذر جلب النماذج: ${e.message ?: p.ar}. تستطيع كتابة اسم النموذج يدوياً."
                    }
                    testing = false
                }
            }) { Text("جلب النماذج") }
            if (models.isNotEmpty()) {
                Field("بحث في النماذج", filter, { filter = it }, ltr = true)
                val shown = models.filter { filter.isBlank() || it.contains(filter.trim(), true) }.take(60)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    shown.forEach { m ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(m, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { model = m }) { Text(if (model == m) "✔ للمحادثة" else "للمحادثة") }
                            TextButton(onClick = { vision = m }) { Text(if (vision == m) "✔ للصور" else "للصور") }
                        }
                    }
                }
            }
            Text("حرارة الإبداع: ${"%.1f".format(Locale.ROOT, temp)}", style = MaterialTheme.typography.bodyMedium)
            Slider(value = temp, onValueChange = { temp = it }, valueRange = 0f..1.2f)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("السماح بإرسال الصور للخدمة الخارجية", style = MaterialTheme.typography.bodyLarge)
                    Text("إذا عُطّل أسألك قبل كل مرة", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = online, onCheckedChange = { online = it })
            }
            var lineSize by remember { mutableStateOf(AdomiPrefs.lineSize) }
            Text("حجم خط رسم أدومي: ${lineSize.toInt()} بكسل", style = MaterialTheme.typography.bodyMedium)
            Slider(value = lineSize, onValueChange = { lineSize = kotlin.math.round(it); AdomiPrefs.lineSize = lineSize }, valueRange = 2f..20f, steps = 17)
            var arabicStudio by remember { mutableStateOf(AdomiPrefs.studioArabic) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("ترجمة واجهة الاستوديو إلى العربية", style = MaterialTheme.typography.bodyLarge)
                    Text("يُطبَّق بعد إعادة فتح التطبيق", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = arabicStudio, onCheckedChange = { arabicStudio = it; AdomiPrefs.studioArabic = it })
            }
            var cardAlways by remember { mutableStateOf(AdomiPrefs.drawCard) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("اعرض بطاقة خيارات الرسم دائماً", style = MaterialTheme.typography.bodyLarge)
                    Text("معطّل: أدومي يفهم الخيارات من جملتك (فريم باي فريم، كاريكاتير...)، والبطاقة تظهر فقط إذا كتبت «خيارات» أو «بطاقة»", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = cardAlways, onCheckedChange = { cardAlways = it; AdomiPrefs.drawCard = it })
            }
            var pace by remember { mutableStateOf(AdomiPrefs.drawPace) }
            Text("سرعة رسم أدومي: " + when { pace <= 0.6f -> "سريع"; pace <= 1.3f -> "طبيعي"; pace <= 2.2f -> "هادئ"; else -> "بطيء جداً" } + " (×${"%.1f".format(pace)} من الوقت)", style = MaterialTheme.typography.bodyMedium)
            Slider(value = pace, onValueChange = { pace = (kotlin.math.round(it * 4f) / 4f); AdomiPrefs.drawPace = pace }, valueRange = 0.5f..3f, steps = 9)
            Row(androidx.compose.ui.Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { save(); status = "تم الحفظ." }) { Text("حفظ") }
                OutlinedButton(enabled = !testing, onClick = {
                    val n = io.github.artcraftandroid.tooncraft.velro.ai.ProviderUrl.normalize(url)
                    if (n.url != null) url = n.url
                    save(); testing = true; status = "جارٍ اختبار الاتصال…"
                    scope.launch {
                        status = try {
                            val r = AdomiClient.chat(AdomiPrefs.providerId, listOf(AiMessage("user", "قل كلمة واحدة: تم")), false, maxTokens = 16)
                            "الاتصال يعمل. ردّ النموذج: ${r.take(60)}"
                        } catch (e: Throwable) {
                            ErrorCenter.record("إعدادات النموذج", "فشل اختبار الاتصال", Severity.WARNING, e.message ?: "فشل", e)
                            "فشل الاتصال: ${e.message}"
                        }
                        testing = false
                    }
                }) { Text("اختبار الاتصال") }
                OutlinedButton(enabled = !testing, onClick = {
                    save(); testing = true; status = "أفحص قدرات النموذج (قد يأخذ دقيقة)…"
                    scope.launch {
                        val pid = AdomiPrefs.providerId
                        val checks = io.github.artcraftandroid.tooncraft.velro.ai.Capabilities.run(AdomiPrefs.visionModel(pid).isNotBlank()) { sys, user, img ->
                            AdomiClient.chat(pid, listOf(AiMessage("system", sys), AiMessage("user", user, listOfNotNull(img))), useVision = img != null, maxTokens = 600, temperature = 0.2f)
                        }
                        status = checks.joinToString("\n") { (if (it.ok) "✔ " else "✘ ") + it.name + ": " + it.note }
                        ErrorCenter.op("فحص قدرات النموذج: " + checks.joinToString("، ") { it.name + "=" + (if (it.ok) "نجح" else "فشل") })
                        testing = false
                    }
                }) { Text("اختبار القدرات") }
            }
            status?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            Text(
                "المفتاح يُشفَّر بمخزن مفاتيح أندرويد على جهازك فقط، ولا يظهر في سجل الأخطاء ولا في أي تقرير." + (if (saved) " المحفوظ الآن: ${io.github.artcraftandroid.tooncraft.velro.ai.SecretStore.mask(AdomiPrefs.key(provider))}" else ""),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ───────────────────────── الذاكرة ─────────────────────────

@Composable
fun MemoryPanel(onBack: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var note by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<AdomiMemory.Item?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    PanelFrame("ذاكرة أدومي", onBack, actions = { TextButton(onClick = { confirmClear = true }, enabled = AdomiMemory.items.isNotEmpty()) { Text("مسح الكل") } }) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("أضف معلومة يتذكرها أدومي", text, { text = it }, modifier = Modifier.weight(1f))
                Button(onClick = { note = AdomiMemory.add(text); if (note == null) text = "" }) { Text("حفظ") }
            }
            note?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Text("تقدر تكتب بالمحادثة: «تذكّر: أحب الألوان الدافئة». لا أحفظ كلمات المرور أو المفاتيح.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (AdomiMemory.items.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("الذاكرة فارغة", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AdomiMemory.items.toList(), key = { it.id }) { item ->
                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(item.text, Modifier.weight(1f))
                            TextButton(onClick = { editing = item }) { Text("تعديل") }
                            TextButton(onClick = { AdomiMemory.remove(item.id) }) { Text("حذف") }
                        }
                    }
                }
            }
        }
    }
    editing?.let { item ->
        var v by remember(item.id) { mutableStateOf(item.text) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("تعديل المعلومة") },
            text = { Field("النص", v, { v = it }, lines = 3) },
            confirmButton = { TextButton(onClick = { note = AdomiMemory.edit(item.id, v); editing = null }) { Text("حفظ") } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("إلغاء") } },
        )
    }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("مسح كل الذاكرة؟") },
        text = { Text("سيُحذف كل ما يتذكره أدومي عنك. لا يمكن التراجع.") },
        confirmButton = { TextButton(onClick = { AdomiMemory.clear(); confirmClear = false }) { Text("مسح") } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("إلغاء") } },
    )
}

// ───────────────────────── الشخصية ─────────────────────────

@Composable
fun PersonaPanel(onBack: () -> Unit) {
    var text by remember { mutableStateOf(AdomiPrefs.persona) }
    var saved by remember { mutableStateOf(false) }
    PanelFrame("شخصية أدومي", onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("هذه تعليمات النظام التي يتبعها أدومي. تعديلها يُطبَّق فوراً بلا إعادة بناء التطبيق.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Field("التعليمات", text, { text = it; saved = false }, lines = 12)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { AdomiPrefs.persona = text; saved = true }) { Text("حفظ") }
                OutlinedButton(onClick = { text = AdomiPersona.DEFAULT; AdomiPrefs.persona = text; saved = true }) { Text("استعادة الافتراضي") }
            }
            if (saved) Text("تم الحفظ.", color = MaterialTheme.colorScheme.primary)
        }
    }
}

// ───────────────────────── سجل المحادثات ─────────────────────────

@Composable
fun HistoryPanel(onBack: () -> Unit, onOpen: () -> Unit) {
    PanelFrame("سجل المحادثات", onBack) {
        val list = AdomiEngine.conversations
        if (list.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("لا محادثات بعد", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        else LazyColumn(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.id }) { c ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (c.id == AdomiEngine.activeId) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth().clickable { AdomiEngine.select(c.id); onOpen() },
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(c.title, maxLines = 1, style = MaterialTheme.typography.titleSmall)
                            Text("${c.messages.size} رسالة · ${hhmm(c.updated)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { AdomiEngine.delete(c.id) }) { Text("حذف") }
                    }
                }
            }
        }
    }
}

// ───────────────────────── المهام ─────────────────────────

@Composable
fun TasksPanel(onBack: () -> Unit) {
    val tasks by TaskCenter.tasks.collectAsState()
    PanelFrame("مهام أدومي", onBack, actions = { TextButton(onClick = { TaskCenter.clearFinished() }) { Text("مسح المنتهية") } }) {
        if (tasks.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("لا مهام", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        else LazyColumn(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(tasks, key = { it.id }) { t ->
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(t.title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                            Text(t.state.ar, color = if (t.state == TaskState.FAILED || t.state == TaskState.INTERRUPTED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                        }
                        if (t.active) {
                            if (t.progress > 0f) LinearProgressIndicator(progress = { t.progress }, modifier = Modifier.fillMaxWidth())
                            else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        if (t.detail.isNotBlank()) Text(t.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("بدأت ${hhmm(t.startedAt)} · آخر تحديث ${hhmm(t.updatedAt)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (t.active) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (t.kind == "draw") {
                                if (t.state == TaskState.PAUSED) OutlinedButton(onClick = { TaskCenter.resume(t.id) }) { Text("استئناف") }
                                else OutlinedButton(onClick = { TaskCenter.pause(t.id) }) { Text("إيقاف مؤقت") }
                            }
                            OutlinedButton(onClick = { TaskCenter.cancel(t.id) }) { Text("إلغاء") }
                        }
                        if (!t.active && TaskCenter.canRetry(t.id)) OutlinedButton(onClick = { TaskCenter.retry(t.id) }) { Text("إعادة المحاولة") }
                    }
                }
            }
        }
    }
}

// ───────────────────────── مركز الأخطاء والتقارير ─────────────────────────

private fun copy(ctx: Context, text: String) {
    runCatching { ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("velro", text)) }
}

private fun share(ctx: Context, text: String) {
    runCatching {
        // عبر ورقة المشاركة الموحدة في ToonCraft: تستثني التطبيق نفسه من القائمة (ShareSheetTest)
        val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text); putExtra(Intent.EXTRA_TITLE, "مشاركة التقرير") }
        ctx.startActivity(io.github.artcraftandroid.tooncraft.canvas.ShareSheet.of(ctx, send).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

@Composable
fun ErrorCenterPanel(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    val save = { uri: Uri?, content: String ->
        if (uri != null) {
            info = try {
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray(Charsets.UTF_8)) }
                "تم حفظ التقرير."
            } catch (e: Exception) { "تعذر حفظ الملف: ${e.message}" }
        }
    }
    val txt = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { save(it, ErrorCenter.reportText()) }
    val json = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { save(it, ErrorCenter.reportJson()) }

    PanelFrame("مركز الأخطاء والتقارير", onBack, actions = { TextButton(onClick = { ErrorCenter.clear() }, enabled = ErrorCenter.entries.isNotEmpty()) { Text("مسح") } }) {
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { txt.launch("velro-errors.txt") }) { Text("تنزيل ملف الأخطاء") }
                OutlinedButton(onClick = { json.launch("velro-errors.json") }) { Text("تنزيل JSON") }
                OutlinedButton(onClick = { copy(ctx, ErrorCenter.reportText()); info = "نُسخ التقرير." }) { Text("نسخ الكل") }
                OutlinedButton(onClick = { share(ctx, ErrorCenter.reportText()) }) { Text("مشاركة") }
            }
            info?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            if (ErrorCenter.entries.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("لا أخطاء مسجّلة. كل شيء سليم.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ErrorCenter.entries.toList(), key = { it.id + it.time }) { e ->
                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().animateContentSize().clickable { open = if (open == e.id) null else e.id }) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("[${e.severity.ar}] ${e.type}", style = MaterialTheme.typography.titleSmall, color = if (e.severity >= Severity.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                            Text("${e.section} · ${ErrorCenter.format(e.time)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(e.message, style = MaterialTheme.typography.bodyMedium)
                            if (open == e.id) {
                                Spacer(Modifier.height(4.dp))
                                Ltr { Text(ErrorCenter.entryText(e), fontSize = 11.sp, style = MaterialTheme.typography.bodySmall) }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { copy(ctx, ErrorCenter.entryText(e)); info = "نُسخت التفاصيل." }) { Text("نسخ التفاصيل") }
                                    OutlinedButton(onClick = { share(ctx, ErrorCenter.entryText(e)) }) { Text("مشاركة") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
