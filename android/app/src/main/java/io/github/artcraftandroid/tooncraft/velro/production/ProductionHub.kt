package io.github.artcraftandroid.tooncraft.velro.production

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.artcraftandroid.tooncraft.canvas.CanvasViewModel
import io.github.artcraftandroid.tooncraft.velro.AdomiTools
import io.github.artcraftandroid.tooncraft.velro.ErrorCenter
import io.github.artcraftandroid.tooncraft.velro.Glyphs
import io.github.artcraftandroid.tooncraft.velro.LocalVelroPalette
import io.github.artcraftandroid.tooncraft.velro.PanelFrame
import io.github.artcraftandroid.tooncraft.velro.Severity
import io.github.artcraftandroid.tooncraft.velro.TaskCenter
import io.github.artcraftandroid.tooncraft.velro.VelroColors
import io.github.artcraftandroid.tooncraft.velro.VelroNav
import io.github.artcraftandroid.tooncraft.velro.home.ActionCard
import io.github.artcraftandroid.tooncraft.velro.home.SectionTitle
import io.github.artcraftandroid.tooncraft.velro.tools.ToolCommands
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

object ProductionTabs {
    /** 0 الشخصيات، 1 الحلقات، 2 بنك الحركات، 3 الصوت والفم، 4 الفيزياء، 5 التصدير */
    var tab by mutableIntStateOf(0)
    var openCharacter by mutableStateOf<String?>(null)
    var openEpisode by mutableStateOf<String?>(null)
}

@Composable
fun ProductionHub(vm: CanvasViewModel, modifier: Modifier = Modifier) {
    val tabs = listOf("الشخصيات", "الحلقات", "بنك الحركات", "الصوت والفم", "الشعر والملابس", "التصدير")
    Column(modifier) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tabs.forEachIndexed { i, t -> FilterChip(selected = ProductionTabs.tab == i, onClick = { ProductionTabs.tab = i }, label = { Text(t) }) }
        }
        Box(Modifier.weight(1f)) {
            when (ProductionTabs.tab) {
                0 -> Characters()
                1 -> Episodes()
                2 -> MotionBank(vm)
                3 -> LipSyncPanel(vm)
                4 -> SpringPanel(vm)
                else -> ExportCenter(vm)
            }
        }
    }
}

@Composable
private fun Field(label: String, value: String, lines: Int = 1, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, label = { Text(label) }, minLines = lines, maxLines = lines + 4, singleLine = lines == 1, modifier = Modifier.fillMaxWidth())
}

// ───────────── الشخصيات (الذاكرة البصرية) ─────────────

@Composable
private fun Characters() {
    val open = ProductionTabs.openCharacter
    if (open != null) {
        val c = ProductionStore.characters.firstOrNull { it.id == open } ?: Character(id = open, name = "")
        CharacterEditor(c) { ProductionTabs.openCharacter = null }
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("ملف كل شخصية يحفظ شكلها الثابت. عندما تذكر اسمها لأدومي (مثلاً «ارسم سارة تركض») يرجع له قبل الرسم.", style = MaterialTheme.typography.bodySmall, color = LocalVelroPalette.current.muted)
        ActionCard("شخصية جديدة", "الاسم والوجه والشعر والملابس والألوان وصور الاتجاهات", Glyphs::plus) {
            ProductionTabs.openCharacter = java.util.UUID.randomUUID().toString().take(8)
        }
        ProductionStore.characters.forEach { c ->
            ActionCard(c.name, listOf(c.role, c.look).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "اضغط للتعديل" }, Glyphs::spark) { ProductionTabs.openCharacter = c.id }
        }
    }
}

@Composable
private fun CharacterEditor(start: Character, onBack: () -> Unit) {
    var c by remember(start.id) { mutableStateOf(start) }
    var confirmDelete by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    var slot by remember { mutableStateOf("front") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            // الصورة تُنسخ داخل التطبيق (لا تبقى رابطاً قد يُحذف)، ولا تُرسل لأي خدمة
            val dir = ProductionStore.refsDir ?: return@rememberLauncherForActivityResult
            val f = File(dir, "${c.id}_$slot.jpg")
            runCatching { ctx.contentResolver.openInputStream(uri)?.use { i -> f.outputStream().use { i.copyTo(it) } } }
                .onFailure { ErrorCenter.record("الإنتاج", "تعذر حفظ صورة مرجعية", Severity.WARNING, it.message ?: "", it) }
            c = when (slot) { "side" -> c.copy(side = f.path); "back" -> c.copy(back = f.path); else -> c.copy(front = f.path) }
        }
    }
    BackHandler { onBack() }
    PanelFrame(if (start.name.isBlank()) "شخصية جديدة" else start.name, onBack, actions = {
        TextButton(enabled = c.name.isNotBlank(), onClick = { ProductionStore.upsert(c); onBack() }) { Text("حفظ") }
    }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Field("الاسم", c.name) { c = c.copy(name = it) }
            Field("الدور (بطل، صديق…)", c.role) { c = c.copy(role = it) }
            Field("الشكل العام والعمر", c.look, 2) { c = c.copy(look = it) }
            Field("الوجه والعينان", c.face, 2) { c = c.copy(face = it) }
            Field("الشعر", c.hair, 2) { c = c.copy(hair = it) }
            Field("الملابس", c.clothes, 2) { c = c.copy(clothes = it) }
            Field("الألوان الدقيقة (مثل #F2C9A0 #3B2A20)", c.colours.joinToString(" ")) { t -> c = c.copy(colours = t.split(Regex("[\\s,،]+")).filter { it.isNotBlank() }) }
            Field("النِسب (رأس كبير، طول 4 رؤوس…)", c.proportions) { c = c.copy(proportions = it) }
            Field("التعابير المعتادة", c.expressions, 2) { c = c.copy(expressions = it) }
            Field("ملاحظات", c.notes, 2) { c = c.copy(notes = it) }
            SectionTitle("صور مرجعية للاتجاهات (تبقى على جهازك)")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("front" to "أمام", "side" to "جانب", "back" to "خلف").forEach { (k, label) ->
                    val path = when (k) { "side" -> c.side; "back" -> c.back; else -> c.front }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        val bmp = remember(path) { if (path.isBlank()) null else runCatching { android.graphics.BitmapFactory.decodeFile(path, android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }) }.getOrNull() }
                        if (bmp != null) Image(bmp.asImageBitmap(), label, Modifier.size(90.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                        OutlinedButton(onClick = { slot = k; pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text(label) }
                    }
                }
            }
            if (c.name.isNotBlank()) {
                SectionTitle("ما سيقرؤه أدومي قبل رسمها")
                Text(c.brief(), style = MaterialTheme.typography.bodySmall, color = LocalVelroPalette.current.muted)
            }
            if (ProductionStore.characters.any { it.id == c.id }) OutlinedButton(onClick = { confirmDelete = true }) { Text("حذف الشخصية") }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("حذف ${c.name}؟") },
        text = { Text("يُحذف ملف الشخصية وصورها المرجعية. الرسومات في المشاريع لا تتأثر.") },
        confirmButton = { TextButton(onClick = {
            listOf(c.front, c.side, c.back).filter { it.isNotBlank() }.forEach { File(it).delete() }
            ProductionStore.characters.removeAll { it.id == c.id }; ProductionStore.saveCharacters(); confirmDelete = false; onBack()
        }) { Text("حذف") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("إلغاء") } },
    )
}

// ───────────── الحلقات والمشاهد ─────────────

@Composable
private fun Episodes() {
    val open = ProductionTabs.openEpisode
    if (open != null) {
        val e = ProductionStore.episodes.firstOrNull { it.id == open } ?: Episode(id = open, title = "")
        EpisodeEditor(e) { ProductionTabs.openEpisode = null }
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ActionCard("حلقة جديدة", "قسّمها إلى مشاهد بمدة وحالة وشخصيات", Glyphs::plus, accent = VelroColors.Teal) {
            ProductionTabs.openEpisode = java.util.UUID.randomUUID().toString().take(8)
        }
        ProductionStore.episodes.forEach { e ->
            val done = e.scenes.count { it.status == "منتهي" }
            ActionCard(e.title, "${e.scenes.size} مشهد · منتهي $done · ${"%.0f".format(e.scenes.sumOf { it.seconds.toDouble() })} ثانية", Glyphs::film, accent = VelroColors.Teal) {
                ProductionTabs.openEpisode = e.id
            }
        }
    }
}

private val statuses = listOf("فكرة", "ستوري بورد", "رسم", "تحريك", "صوت", "منتهي")

@Composable
private fun EpisodeEditor(start: Episode, onBack: () -> Unit) {
    var e by remember(start.id) { mutableStateOf(start) }
    BackHandler { onBack() }
    PanelFrame(if (start.title.isBlank()) "حلقة جديدة" else start.title, onBack, actions = {
        TextButton(enabled = e.title.isNotBlank(), onClick = { ProductionStore.upsert(e); onBack() }) { Text("حفظ") }
    }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Field("عنوان الحلقة", e.title) { e = e.copy(title = it) }
            Field("ملخص", e.summary, 3) { e = e.copy(summary = it) }
            val total = e.scenes.sumOf { it.seconds.toDouble() }
            SectionTitle("المشاهد (${e.scenes.size}) — المدة ${"%.1f".format(total)} ثانية")
            e.scenes.forEachIndexed { i, s ->
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Field("المشهد ${i + 1}", s.title) { t -> e = e.copy(scenes = e.scenes.toMutableList().also { it[i] = s.copy(title = t) }) }
                    Field("ماذا يحدث", s.description, 2) { t -> e = e.copy(scenes = e.scenes.toMutableList().also { it[i] = s.copy(description = t) }) }
                    OutlinedTextField(
                        if (s.seconds == 0f) "" else s.seconds.toString(),
                        { t -> t.toFloatOrNull()?.let { v -> e = e.copy(scenes = e.scenes.toMutableList().also { it[i] = s.copy(seconds = v.coerceIn(0.1f, 600f)) }) } },
                        label = { Text("المدة بالثواني") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        statuses.forEach { st -> FilterChip(s.status == st, { e = e.copy(scenes = e.scenes.toMutableList().also { it[i] = s.copy(status = st) }) }, { Text(st) }) }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ProductionStore.characters.forEach { c ->
                            val on = c.id in s.characters
                            FilterChip(on, { e = e.copy(scenes = e.scenes.toMutableList().also { it[i] = s.copy(characters = if (on) s.characters - c.id else s.characters + c.id) }) }, { Text(c.name) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(enabled = i > 0, onClick = { e = e.copy(scenes = e.scenes.toMutableList().also { val x = it.removeAt(i); it.add(i - 1, x) }) }) { Text("▲ أعلى") }
                        TextButton(enabled = i < e.scenes.size - 1, onClick = { e = e.copy(scenes = e.scenes.toMutableList().also { val x = it.removeAt(i); it.add(i + 1, x) }) }) { Text("▼ أسفل") }
                        TextButton(onClick = { e = e.copy(scenes = e.scenes.toMutableList().also { it.removeAt(i) }) }) { Text("حذف") }
                    }
                }
            }
            Button(onClick = { e = e.copy(scenes = e.scenes + Scene(title = "مشهد ${e.scenes.size + 1}")) }) { Text("إضافة مشهد") }
            if (ProductionStore.episodes.any { it.id == e.id }) OutlinedButton(onClick = {
                ProductionStore.episodes.removeAll { it.id == e.id }; ProductionStore.saveEpisodes(); onBack()
            }) { Text("حذف الحلقة") }
        }
    }
}

// ───────────── بنك الحركات ─────────────

@Composable
private fun MotionBank(vm: CanvasViewModel) {
    var editing by remember { mutableStateOf<Motion?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    editing?.let { m ->
        var name by remember(m.id) { mutableStateOf(m.name) }
        var desc by remember(m.id) { mutableStateOf(m.description) }
        var cmds by remember(m.id) { mutableStateOf(m.commands) }
        val parsed = ToolCommands.parse(cmds)
        val bad = parsed.calls.mapNotNull { c -> ToolCommands.validate(c)?.let { "${c.raw}: $it" } } + parsed.rejected.map { "$it: أمر غير معروف" }
        BackHandler { editing = null }
        PanelFrame(if (m.name.isBlank()) "حركة جديدة" else m.name, { editing = null }, actions = {
            TextButton(enabled = name.isNotBlank() && parsed.calls.isNotEmpty() && bad.isEmpty(), onClick = { ProductionStore.upsert(m.copy(name = name, description = desc, commands = cmds)); editing = null }) { Text("حفظ") }
        }) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("الاسم", name) { name = it }
                Field("الوصف", desc, 2) { desc = it }
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                    Field("الأوامر (سطر لكل أمر: CMD ...)", cmds, 6) { cmds = it }
                }
                if (bad.isNotEmpty()) bad.forEach { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                else Text("${parsed.calls.size} أمر صالح.", color = LocalVelroPalette.current.success)
                Text("الأوامر المتاحة:\n" + ToolCommands.tools.filter { !ToolCommands.isDevice(it.name) }.joinToString("\n") { "CMD ${it.name} ${it.args} — ${it.ar}" },
                    style = MaterialTheme.typography.bodySmall, color = LocalVelroPalette.current.muted)
            }
        }
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("كل حركة سلسلة أوامر حقيقية على المشروع المفتوح، تُعاد بلمسة واحدة. الأوامر الحساسة (حذف/مسح) لا تُقبل هنا.", style = MaterialTheme.typography.bodySmall, color = LocalVelroPalette.current.muted)
        note?.let { Text(it, color = LocalVelroPalette.current.text) }
        ActionCard("حركة جديدة", "اكتب أوامرها أو انسخها من رد أدومي", Glyphs::plus) { editing = Motion(name = "", commands = "") }
        ProductionStore.motions.forEach { m ->
            Column {
                ActionCard(m.name, m.description, Glyphs::spark) {
                    val calls = ToolCommands.parse(m.commands).calls.filter { ToolCommands.spec(it.name)?.sensitive != true && !ToolCommands.isDevice(it.name) }
                    note = "أطبّق «${m.name}»…"
                    TaskCenter.launch("motion", "حركة: ${m.name}") { control ->
                        val r = AdomiTools.run(vm, calls, confirmed = false) { control.checkpoint() }
                        val ok = r.count { it.ok }
                        withContext(Dispatchers.Main) { note = "«${m.name}»: نجح $ok من ${r.size}" + r.filter { !it.ok }.joinToString("") { "\n✘ ${it.note}" } }
                        "نجح $ok من ${r.size}"
                    }
                    scope.launch { }
                }
                Row { TextButton(onClick = { editing = m }) { Text("تعديل") }; TextButton(onClick = { ProductionStore.motions.remove(m); ProductionStore.saveMotions() }) { Text("حذف") } }
            }
        }
    }
}

// ───────────── الصوت ومزامنة الفم ─────────────

@Composable
private fun LipSyncPanel(vm: CanvasViewModel) {
    val ctx = LocalContext.current
    var uri by remember { mutableStateOf<Uri?>(null) }
    var fps by remember { mutableIntStateOf(runCatching { vm.session.timeline().fps.toInt() }.getOrDefault(24).coerceIn(1, 60)) }
    var mouths by remember { mutableStateOf<List<Mouth>>(emptyList()) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var playFrame by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) { uri = u; mouths = emptyList(); status = null } }
    val player = remember { mutableStateOf<android.media.MediaPlayer?>(null) }
    DisposableEffect(Unit) { onDispose { player.value?.release() } }
    LaunchedEffect(playing) {
        while (playing) {
            val p = player.value ?: break
            if (!p.isPlaying) { playing = false; break }
            playFrame = (p.currentPosition / 1000f * fps).toInt()
            kotlinx.coroutines.delay(1000L / fps)
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("اختر تسجيل الحوار، فيقيس ڤيلرو قوة الصوت في كل إطار ويقترح شكل الفم له (X مغلق، A، E، O). الناتج جدول إطارات تعدّله وترسم عليه، مع معاينة مباشرة بالصوت.", style = MaterialTheme.typography.bodySmall, color = LocalVelroPalette.current.muted)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { pick.launch(arrayOf("audio/*")) }) { Text(if (uri == null) "اختيار ملف صوت" else "ملف آخر") }
            Text("$fps إطار/ث")
        }
        Slider(fps.toFloat(), { fps = it.toInt().coerceIn(6, 60) }, valueRange = 6f..60f)
        uri?.let { u ->
            Button(enabled = !busy, onClick = {
                busy = true; status = "أحلل الصوت…"
                scope.launch {
                    try {
                        val pcm = withContext(Dispatchers.IO) { AudioDecoder.decode(ctx, u) }
                        val env = LipSync.envelope(pcm.samples, pcm.rate, fps)
                        mouths = LipSync.mouths(env)
                        status = "المدة ${"%.1f".format(pcm.seconds)} ثانية، ${mouths.size} إطاراً، ${LipSync.keys(mouths).size} تغيير شكل."
                        ErrorCenter.op("مزامنة الفم: ${mouths.size} إطار")
                    } catch (e: Throwable) {
                        status = "تعذر تحليل الصوت: ${e.message}"
                        ErrorCenter.record("الإنتاج", "فشل تحليل الصوت لمزامنة الفم", Severity.WARNING, e.message ?: "", e)
                    }
                    busy = false
                }
            }) { Text("تحليل ومزامنة") }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        status?.let { Text(it) }
        if (mouths.isNotEmpty()) {
            val pal = LocalVelroPalette.current
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val m = mouths.getOrElse(playFrame) { Mouth.REST }
                Canvas(Modifier.size(90.dp)) {
                    drawCircle(VelroColors.OrangeLight)
                    val s = size.minDimension
                    val h = when (m) { Mouth.REST -> 0.03f; Mouth.SMALL -> 0.1f; Mouth.MID -> 0.2f; Mouth.WIDE -> 0.3f }
                    val w = if (m == Mouth.WIDE) 0.26f else 0.36f
                    drawOval(pal.background, Offset(s * (0.5f - w / 2), s * (0.62f - h / 2)), Size(s * w, s * h))
                    for (dx in listOf(-0.15f, 0.15f)) drawCircle(pal.background, s * 0.05f, Offset(s * (0.5f + dx), s * 0.38f))
                }
                Column {
                    Text("الإطار ${playFrame + 1}: ${m.code} (${m.ar})")
                    OutlinedButton(onClick = {
                        if (playing) { player.value?.pause(); playing = false } else {
                            player.value?.release()
                            player.value = android.media.MediaPlayer.create(ctx, uri)?.also { it.start() }
                            playing = player.value != null
                        }
                    }) { Text(if (playing) "إيقاف" else "معاينة مع الصوت") }
                }
            }
            val sheet = LipSync.sheet(LipSync.keys(mouths), fps, mouths.size)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { copy(ctx, sheet) }) { Text("نسخ الجدول") }
                OutlinedButton(onClick = { shareText(ctx, sheet, "lipsync.txt") }) { Text("تنزيل / مشاركة") }
                OutlinedButton(onClick = {
                    // طبقات أشكال الفم الأربعة جاهزة في المشروع المفتوح، ليرسم عليها الفنان أو أدومي
                    TaskCenter.launch("lipsync", "طبقات الفم") { control ->
                        val calls = Mouth.entries.reversed().map { ToolCommands.parse("CMD layer.add فم ${it.code} - ${it.ar}").calls.single() }
                        val r = AdomiTools.run(vm, calls, false) { control.checkpoint() }
                        "طبقات الفم: ${r.count { it.ok }} من 4"
                    }
                    VelroNav.select(VelroNav.STUDIO)
                }) { Text("طبقات الفم في المشروع") }
            }
            Text(sheet, style = MaterialTheme.typography.bodySmall, color = pal.muted, maxLines = 40)
        }
    }
}

// ───────────── الشعر والملابس (العظام النابضية) ─────────────

@Composable
private fun SpringPanel(vm: CanvasViewModel) {
    var stiffness by remember { mutableFloatStateOf(0.25f) }
    var damping by remember { mutableFloatStateOf(0.2f) }
    var gravity by remember { mutableFloatStateOf(0.5f) }
    var status by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("يجعل خصلة الشعر أو طرف الثوب أو الذيل يتأخر عن حركة الجسم ويتمايل ثم يستقر. في الاستوديو: اختر مؤثر العظام ثم العظمة الأولى في الخصلة، ثم اضغط «تطبيق». تُكتب النتيجة مفاتيح دوران حقيقية لكل إطار، خطوة تراجع واحدة.", style = MaterialTheme.typography.bodySmall, color = LocalVelroPalette.current.muted)
        Text("الصلابة ${"%.2f".format(stiffness)} (أقل = تمايل أكثر)")
        Slider(stiffness, { stiffness = it }, valueRange = 0.02f..1f)
        Text("التخميد ${"%.2f".format(damping)} (أكثر = يستقر أسرع)")
        Slider(damping, { damping = it }, valueRange = 0f..1f)
        Text("الجاذبية ${"%.1f".format(gravity)}")
        Slider(gravity, { gravity = it }, valueRange = 0f..5f)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Triple("شعر طويل", 0.18f to 0.15f, 0.6f), Triple("قماش", 0.3f to 0.3f, 1.2f), Triple("ذيل", 0.12f to 0.08f, 0.2f)).forEach { (n, sd, g) ->
                FilterChip(false, { stiffness = sd.first; damping = sd.second; gravity = g }, { Text(n) })
            }
        }
        Button(onClick = {
            if (vm.showingProjects) { status = "افتح مشروعاً فيه عظام أولاً."; return@Button }
            val r = vm.session.agentSpringBones(stiffness, damping, gravity)
            vm.changed()
            status = if (r.ok) "تم: ${r.bones} عظمة × ${r.frames} إطار. شغّل الحركة لترى النتيجة، والتراجع يعيدها." else when (r.reason) {
                "no_rig" -> "لا يوجد مؤثر عظام محدد. في الاستوديو اختر الطبقة ثم مؤثر العظام."
                "no_bone" -> "حدد العظمة الأولى في الخصلة بأداة العظام."
                "too_short" -> "الطبقة إطار واحد؛ الفيزياء تحتاج حركة على عدة إطارات."
                else -> "لم يتغير شيء (المفاتيح مطابقة)."
            }
            ErrorCenter.op("فيزياء العظام: ${status}")
        }) { Text("تطبيق على العظمة المحددة") }
        status?.let { Text(it) }
        OutlinedButton(onClick = { VelroNav.select(VelroNav.STUDIO) }) { Text("الذهاب للاستوديو") }
    }
}

// ───────────── مركز التصدير ─────────────

@Composable
private fun ExportCenter(vm: CanvasViewModel) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ActionCard("تصدير المشروع المفتوح", "فيديو، صور، GIF، PSD… بمحرك ToonCraft الأصلي", Glyphs::film) {
            if (!vm.showingProjects) { VelroNav.select(VelroNav.STUDIO); vm.openExport() }
        }
        ActionCard("مشاركة ملفات المشاريع", "من شاشة المشاريع: اختر المشاريع ثم «تصدير»", Glyphs::grid) {
            VelroNav.select(VelroNav.STUDIO)
            if (!vm.showingProjects) vm.toProjects()
        }
        ActionCard("خطة الإنتاج (نص)", "كل الحلقات والمشاهد والشخصيات في ملف واحد", Glyphs::dots, accent = VelroColors.Teal) {
            shareText(ctx, productionText(), "velro-production.txt")
        }
        ActionCard("ملفات الشخصيات (JSON)", "للنسخ الاحتياطي أو النقل لجهاز آخر", Glyphs::spark) {
            val a = org.json.JSONArray().also { arr -> ProductionStore.characters.forEach { arr.put(ProductionStore.json(it)) } }
            shareText(ctx, a.toString(2), "velro-characters.json")
        }
        if (vm.showingProjects) Text("لا يوجد مشروع مفتوح الآن: تصدير الفيديو يحتاج فتح مشروع من الاستوديو.", color = LocalVelroPalette.current.muted, style = MaterialTheme.typography.bodySmall)
    }
}

private fun productionText(): String = buildString {
    appendLine("خطة إنتاج — استوديو ڤيلرو")
    ProductionStore.episodes.forEach { e ->
        appendLine("\n■ ${e.title} (${e.scenes.size} مشهد، ${"%.1f".format(e.scenes.sumOf { it.seconds.toDouble() })} ث)")
        if (e.summary.isNotBlank()) appendLine(e.summary)
        e.scenes.forEachIndexed { i, s ->
            val who = s.characters.mapNotNull { id -> ProductionStore.characters.firstOrNull { it.id == id }?.name }
            appendLine("  ${i + 1}. ${s.title} — ${s.seconds} ث — ${s.status}${if (who.isEmpty()) "" else " — " + who.joinToString("، ")}")
            if (s.description.isNotBlank()) appendLine("     ${s.description}")
        }
    }
    appendLine("\nالشخصيات:")
    ProductionStore.characters.forEach { appendLine("- " + it.brief()) }
}

private fun copy(ctx: android.content.Context, text: String) {
    val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
    cm.setPrimaryClip(android.content.ClipData.newPlainText("VELRO", text))
}

/** يكتب النص في ملف مؤقت ويفتح قائمة المشاركة (حفظ في الملفات، إرسال…). */
private fun shareText(ctx: android.content.Context, text: String, name: String) {
    runCatching {
        val dir = File(ctx.cacheDir, "shared").apply { mkdirs() }
        val f = File(dir, name).apply { writeText(text) }
        val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val send = Intent(Intent.ACTION_SEND).setType(if (name.endsWith(".json")) "application/json" else "text/plain")
            .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(io.github.artcraftandroid.tooncraft.canvas.ShareSheet.of(ctx, send).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { ErrorCenter.record("الإنتاج", "تعذرت المشاركة", Severity.WARNING, it.message ?: "", it) }
}
