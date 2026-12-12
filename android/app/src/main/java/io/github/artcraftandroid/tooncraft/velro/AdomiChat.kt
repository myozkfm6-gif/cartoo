package io.github.artcraftandroid.tooncraft.velro

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val suggestionGroups = io.github.artcraftandroid.tooncraft.velro.draw.art.Suggestions.groups

/** مضيف قسم أدومي: محادثة + لوحات فرعية، كلها من اليمين لليسار. */
@Composable
fun AdomiHost(modifier: Modifier = Modifier) {
    var screen by rememberSaveable { mutableStateOf("chat") }
    androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        BackHandler(enabled = screen != "chat") { screen = "chat" }
        Box(modifier) {
            when (screen) {
                "history" -> HistoryPanel({ screen = "chat" }) { screen = "chat" }
                "memory" -> MemoryPanel { screen = "chat" }
                "persona" -> PersonaPanel { screen = "chat" }
                "model" -> ModelSettingsPanel { screen = "chat" }
                "tasks" -> TasksPanel { screen = "chat" }
                "errors" -> ErrorCenterPanel { screen = "chat" }
                "permissions" -> io.github.artcraftandroid.tooncraft.velro.device.PermissionsPanel { screen = "chat" }
                else -> ChatPanel { screen = it }
            }
        }
    }
}

@Composable
private fun ChatPanel(go: (String) -> Unit) {
    val ctx = LocalContext.current
    val reduce = LocalReduceMotion.current
    var input by rememberSaveable { mutableStateOf("") }
    val pending = remember { mutableStateListOf<Uri>() }
    var menu by remember { mutableStateOf(false) }
    var attach by remember { mutableStateOf(false) }
    var consent by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    val messages = AdomiEngine.messages
    val busy = AdomiEngine.busy
    val tasks by TaskCenter.tasks.collectAsState()
    val running = tasks.count { it.active }
    val list: LazyListState = rememberLazyListState()

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { pending.addAll(it.take(4 - pending.size)) }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { pending.addAll(it.take(4 - pending.size)) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) cameraUri?.let { if (pending.size < 4) pending.add(it) } }
    // الإدخال الصوتي: خدمة التعرف على الكلام في النظام (لا تحتاج صلاحية الميكروفون داخل التطبيق).
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val heard = r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!heard.isNullOrBlank()) input = if (input.isBlank()) heard else "$input $heard"
    }

    LaunchedEffect(messages.size, messages.lastOrNull()?.text?.length) {
        if (messages.isNotEmpty()) { if (reduce) list.scrollToItem(messages.size - 1) else list.animateScrollToItem(messages.size - 1) }
    }

    fun doSend() {
        AdomiEngine.send(ctx, input, pending.toList())
        input = ""; pending.clear()
    }
    fun trySend() {
        if (busy) return
        if (input.isBlank() && pending.isEmpty()) return
        if (pending.isNotEmpty() && !AdomiPrefs.allowOnlineImages) consent = true else doSend()
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("أدومي", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                Text(
                    if (running > 0) "مهام جارية: $running" else Providers.byId(AdomiPrefs.providerId).name + " · " + AdomiPrefs.model(AdomiPrefs.providerId).take(28),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                )
            }
            TextButton(onClick = { picker = true }, enabled = !busy, modifier = Modifier.semantics { contentDescription = "اختيار مشروع للتعديل" }) { Text("📂 مشروع") }
            TextButton(onClick = { AdomiEngine.newConversation() }, enabled = !busy) { Text("جديدة") }
            Box {
                TextButton(onClick = { menu = true }) { GlyphIcon(MaterialTheme.colorScheme.onSurface, 22, Glyphs::dots) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    listOf("history" to "سجل المحادثات", "memory" to "الذاكرة", "persona" to "الشخصية", "model" to "إعدادات النموذج و API", "tasks" to "المهام", "permissions" to "صلاحيات أدومي", "errors" to "مركز الأخطاء والتقارير").forEach { (k, v) ->
                        DropdownMenuItem(text = { Text(v) }, onClick = { menu = false; go(k) })
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (messages.isEmpty()) {
                EmptyState { s -> if (!busy) { input = ""; AdomiEngine.send(ctx, s, emptyList()) } }
            } else {
                LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(messages, key = { it.id }) { m -> Bubble(m, busy && m == messages.last()) }
                }
            }
        }

        // البطاقة تظهر فوق مكان الكتابة: نخفي لوحة المفاتيح حتى لا تغطي زر «ابدأ الرسم»
        val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
        val focus = androidx.compose.ui.platform.LocalFocusManager.current
        val shownCard = AdomiEngine.drawCard?.takeIf { it.cid == AdomiEngine.activeId }
        LaunchedEffect(shownCard) { if (shownCard != null) { keyboard?.hide(); focus.clearFocus() } }
        shownCard?.let { card ->
            DrawCardView(card, busy, studioOpen = AdomiEngine.studio?.vm?.let { !it.showingProjects } == true,
                onStart = { AdomiEngine.startCard(ctx, it) }, onCancel = { AdomiEngine.dismissCard() })
        }

        if (pending.isNotEmpty()) Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pending.toList().forEach { u ->
                Box { Thumb(u); Text("×", Modifier.align(Alignment.TopStart).background(Color(0xAA000000), CircleShape).clickable { pending.remove(u) }.padding(horizontal = 6.dp), color = Color.White, fontSize = 13.sp) }
            }
        }

        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box {
                RoundButton(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurface, Glyphs::plus) { attach = true }
                DropdownMenu(expanded = attach, onDismissRequest = { attach = false }) {
                    DropdownMenuItem(text = { Text("صورة من المعرض") }, onClick = { attach = false; gallery.launch("image/*") })
                    DropdownMenuItem(text = { Text("التقاط بالكاميرا") }, onClick = {
                        attach = false
                        val f = File(File(ctx.cacheDir, "export").apply { mkdirs() }, "camera_${System.currentTimeMillis()}.jpg")
                        val u = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
                        cameraUri = u; camera.launch(u)
                    })
                    DropdownMenuItem(text = { Text("ملف صورة") }, onClick = { attach = false; files.launch(arrayOf("image/*")) })
                }
            }
            OutlinedTextField(
                value = input, onValueChange = { input = it }, modifier = Modifier.weight(1f),
                placeholder = { Text("اكتب لأدومي…") }, maxLines = 5, shape = RoundedCornerShape(22.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
            )
            if (!busy && input.isBlank()) RoundButton(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurface, Glyphs::mic) {
                val i = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "ar-IQ")
                    .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "تكلّم مع أدومي…")
                runCatching { voice.launch(i) }.onFailure {
                    android.widget.Toast.makeText(ctx, "لا توجد خدمة تعرّف على الكلام في هذا الجهاز", android.widget.Toast.LENGTH_LONG).show()
                }
            }
            if (busy) RoundButton(MaterialTheme.colorScheme.error, Color.White, Glyphs::stop, "إيقاف") { AdomiEngine.cancel() }
            else RoundButton(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary, Glyphs::send, "إرسال") { trySend() }
        }
    }

    if (picker) {
        val projects = remember { AdomiEngine.savedProjects().sortedByDescending { it.modified } }
        AlertDialog(
            onDismissRequest = { picker = false },
            title = { Text("اختيار مشروع للتعديل") },
            text = {
                if (projects.isEmpty()) Text("لا توجد مشاريع محفوظة بعد. ارسم شيئاً أولاً أو أنشئ مشروعاً من الاستوديو.")
                else LazyColumn(Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(projects, key = { it.id }) { p ->
                        Surface(
                            shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth().clickable { picker = false; AdomiEngine.editProject(ctx, p) },
                        ) {
                            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                Text(p.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                Text(p.detail + " · " + java.text.SimpleDateFormat("yyyy/MM/dd HH:mm", java.util.Locale.US).format(java.util.Date(p.modified)),
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picker = false }) { Text("إغلاق") } },
        )
    }

    if (consent) AlertDialog(
        onDismissRequest = { consent = false },
        title = { Text("إرسال الصورة لخدمة خارجية؟") },
        text = { Text("لتحليل الصورة تُرسَل إلى مزوّد النموذج (${Providers.byId(AdomiPrefs.providerId).name}) عبر الإنترنت. لن أرسلها بدون موافقتك.") },
        confirmButton = { TextButton(onClick = { consent = false; doSend() }) { Text("إرسال هذه المرة") } },
        dismissButton = {
            Row {
                TextButton(onClick = { AdomiPrefs.allowOnlineImages = true; consent = false; doSend() }) { Text("السماح دائماً") }
                TextButton(onClick = { consent = false }) { Text("إلغاء") }
            }
        },
    )
}

@Composable
private fun RoundButton(bg: Color, fg: Color, glyph: (androidx.compose.ui.graphics.drawscope.DrawScope, Color, Float) -> Unit, label: String? = null, onClick: () -> Unit) {
    // الوصف يقرؤه قارئ الشاشة (وأداة اختبار المحاكي)
    Box(Modifier.size(48.dp).clip(CircleShape).background(bg).clickable(onClick = onClick)
        .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier), contentAlignment = Alignment.Center) { GlyphIcon(fg, 22, glyph) }
}

@Composable
private fun EmptyState(onPick: (String) -> Unit) {
    val reduce = LocalReduceMotion.current
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.Top) {
        Column(Modifier.padding(top = 18.dp, bottom = 14.dp)) {
            Text("أهلاً بيك!", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("شنو نرسم اليوم؟", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        }
        Text("اقتراحات (${'$'}{io.github.artcraftandroid.tooncraft.velro.draw.art.Suggestions.all.size}) — اضغط أي واحد", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
        var group by rememberSaveable { mutableStateOf(0) }
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 10.dp)) {
            items(suggestionGroups.size) { g ->
                val on = g == group
                Surface(
                    shape = RoundedCornerShape(50), color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.clickable { group = g },
                ) { Text(suggestionGroups[g].title, Modifier.padding(horizontal = 14.dp, vertical = 8.dp), color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge) }
            }
        }
        val list = suggestionGroups[group].items
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list.size, key = { i -> "${'$'}group/${'$'}i" }) { i ->
                var shown by remember { mutableStateOf(reduce) }
                LaunchedEffect(Unit) { if (!reduce) { kotlinx.coroutines.delay(50L * i); shown = true } }
                AnimatedVisibility(visible = shown, enter = fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 3 }) {
                    Surface(
                        shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().clickable { onPick(list[i]) },
                    ) { Text(list[i], Modifier.padding(horizontal = 16.dp, vertical = 14.dp), style = MaterialTheme.typography.bodyLarge) }
                }
            }
        }
    }
}

@Composable
private fun Bubble(m: ChatMsg, streaming: Boolean) {
    val user = m.role == "user"
    val bg = when { m.error -> MaterialTheme.colorScheme.error.copy(alpha = 0.18f); user -> MaterialTheme.colorScheme.primary; else -> MaterialTheme.colorScheme.surfaceVariant }
    val fg = when { m.error -> MaterialTheme.colorScheme.onSurface; user -> MaterialTheme.colorScheme.onPrimary; else -> MaterialTheme.colorScheme.onSurface }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (user) Arrangement.Start else Arrangement.End) {
        Surface(color = bg, shape = RoundedCornerShape(18.dp), modifier = Modifier.widthIn(max = 320.dp)) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (m.images > 0) Text("📎 ${m.images} صورة", fontSize = 12.sp, color = fg.copy(alpha = 0.8f))
                if (m.text.isBlank() && streaming) TypingDots(fg) else Text(m.text, color = fg, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun TypingDots(color: Color) {
    val reduce = LocalReduceMotion.current
    val t = rememberInfiniteTransition(label = "dots")
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(vertical = 6.dp)) {
        for (i in 0..2) {
            val a by t.animateFloat(0.25f, 1f, infiniteRepeatable(tween(600, delayMillis = i * 150), RepeatMode.Reverse), label = "d$i")
            Box(Modifier.size(8.dp).alpha(if (reduce) 0.7f else a).background(color, CircleShape))
        }
    }
}

@Composable
private fun Thumb(uri: Uri) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val o = BitmapFactory.Options().apply { inSampleSize = 8 }
                ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }?.asImageBitmap()
            }.getOrNull()
        }
    }
    val b = bmp
    if (b != null) Image(b, null, Modifier.size(58.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
    else Box(Modifier.size(58.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant))
}
