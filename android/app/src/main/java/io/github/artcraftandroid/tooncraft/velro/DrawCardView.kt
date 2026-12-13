package io.github.artcraftandroid.tooncraft.velro

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.artcraftandroid.tooncraft.velro.draw.art.Backdrop
import io.github.artcraftandroid.tooncraft.velro.draw.art.CanvasSize
import io.github.artcraftandroid.tooncraft.velro.draw.art.Composer
import io.github.artcraftandroid.tooncraft.velro.draw.art.DrawMethod
import io.github.artcraftandroid.tooncraft.velro.draw.art.DrawOptions
import io.github.artcraftandroid.tooncraft.velro.draw.art.Facing
import io.github.artcraftandroid.tooncraft.velro.draw.art.Mood
import io.github.artcraftandroid.tooncraft.velro.draw.art.Motion
import io.github.artcraftandroid.tooncraft.velro.draw.art.StyleMode
import io.github.artcraftandroid.tooncraft.velro.draw.art.TimeOfDay

private val charIcon = mapOf(
    "adomi" to "🧑‍🦱", "girl" to "👧", "boy" to "👦", "cat" to "🐱", "dog" to "🐶", "rabbit" to "🐰", "bear" to "🐻", "bird" to "🐦",
    "fish" to "🐟", "duck" to "🦆", "fox" to "🦊", "lion" to "🦁", "sheep" to "🐑", "penguin" to "🐧", "frog" to "🐸", "panda" to "🐼", "robot" to "🤖",
)
private val backIcon = mapOf(
    Backdrop.MEADOW to "🌼", Backdrop.MOUNTAINS to "⛰️", Backdrop.FOREST to "🌲", Backdrop.SEA to "🏖️", Backdrop.CITY to "🏙️", Backdrop.VILLAGE to "🏡",
    Backdrop.DESERT to "🏜️", Backdrop.SNOW to "❄️", Backdrop.SPACE to "🪐", Backdrop.CASTLE to "🏰", Backdrop.PLAIN to "⬜", Backdrop.ROOM to "🛋️",
    Backdrop.RIVER to "🏞️", Backdrop.UNDERWATER to "🐠", Backdrop.LAKE to "🛶",
)
private val moodIcon = mapOf(Mood.HAPPY to "😊", Mood.CALM to "😌", Mood.SAD to "😢", Mood.SURPRISED to "😮", Mood.ANGRY to "😠")
private val timeIcon = mapOf(TimeOfDay.DAY to "☀️", TimeOfDay.SUNSET to "🌇", TimeOfDay.NIGHT to "🌙")

/** بطاقة «قبل الرسم»: اختيارات بالبطاقات والأيقونات، علامة ✓ على المختار، و«تلقائي» لكل خيار. */
@Composable
fun DrawCardView(card: AdomiEngine.DrawCard, busy: Boolean, studioOpen: Boolean, onStart: (DrawOptions) -> Unit, onCancel: () -> Unit) {
    var o by remember(card) { mutableStateOf(DrawOptions()) }
    val online = AdomiPrefs.hasProvider()
    Surface(
        shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text("خيارات الرسم", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Text("فهمت: ${card.understood}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Column(Modifier.heightIn(max = 330.dp).verticalScroll(rememberScrollState()).padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OptionRow("الشخصية", listOf(null to "تلقائي") + Composer.characterKinds.map { it to ((charIcon[it] ?: "") + " " + (Composer.arabic[it] ?: it)) }, o.character) { o = o.copy(character = it) }
                OptionRow("الخلفية", listOf(null to "تلقائي") + Backdrop.entries.map { it to ((backIcon[it] ?: "") + " " + (Composer.backdropArabic[it] ?: it.name)) }, o.backdrop) { o = o.copy(backdrop = it) }
                OptionRow("ثابت أم متحرك", Motion.entries.map { it to it.ar }, o.motion, disabled = Motion.entries.filter { !it.available }.toSet()) { o = o.copy(motion = it ?: Motion.STILL) }
                Note(if (o.motion == Motion.STILL) Motion.BONES.note else o.motion.note)
                OptionRow("الأسلوب", StyleMode.entries.map { it to it.ar }, o.style) { o = o.copy(style = it ?: StyleMode.AUTO) }
                if (o.style != StyleMode.AUTO) Note(o.style.note)
                ColourRow(o.paper) { o = o.copy(paper = it) }
                OptionRow("الوقت", listOf(null to "تلقائي") + TimeOfDay.entries.map { it to ((timeIcon[it] ?: "") + " " + (Composer.timeArabic[it] ?: it.name)) }, o.time) { o = o.copy(time = it) }
                OptionRow("التعبير", listOf(null to "تلقائي") + Mood.entries.map { it to ((moodIcon[it] ?: "") + " " + (DrawOptions.moodArabic[it] ?: it.name)) }, o.mood) { o = o.copy(mood = it) }
                OptionRow("الاتجاه", Facing.entries.map { it to it.ar }, o.facing) { o = o.copy(facing = it ?: Facing.AUTO) }
                OptionRow("طريقة الرسم", DrawMethod.entries.map { it to it.ar }, o.method, disabled = if (online) emptySet() else setOf(DrawMethod.FREE)) { o = o.copy(method = it ?: DrawMethod.AUTO) }
                if (!online) Note("«حر (النموذج)» يحتاج مزوداً من إعدادات النموذج.")
                OptionRow("المقاس", CanvasSize.entries.map { it to it.ar }, o.size) { o = o.copy(size = it ?: CanvasSize.HD) }
                if (studioOpen) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { o = o.copy(newProject = !o.newProject) }) {
                    Checkbox(checked = o.newProject, onCheckedChange = { o = o.copy(newProject = it) })
                    Text("مشروع جديد بهذا المقاس (يُحفظ المفتوح أولاً)", style = MaterialTheme.typography.bodySmall)
                } else Note("ستُفتح لوحة جديدة بهذا المقاس.")
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { onStart(o) }, enabled = !busy, modifier = Modifier.weight(1f).semantics { contentDescription = "ابدأ الرسم" }) { Text("ابدأ الرسم ✏️") }
                TextButton(onClick = onCancel) { Text("إلغاء") }
            }
            if (busy) Note("أدومي مشغول بمهمة أخرى؛ انتظر انتهاءها أو أوقفها.")
        }
    }
}

@Composable
private fun Note(t: String) {
    if (t.isNotBlank()) Text(t, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun <T> OptionRow(title: String, options: List<Pair<T?, String>>, selected: T?, disabled: Set<T> = emptySet(), pick: (T?) -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((value, label) in options) {
                val on = value == selected
                val off = value != null && value in disabled
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.alpha(if (off) 0.4f else 1f).clip(RoundedCornerShape(14.dp)).clickable(enabled = !off) { pick(value) },
                ) {
                    Text((if (on) "✓ " else "") + label, Modifier.padding(horizontal = 11.dp, vertical = 7.dp), fontSize = 13.sp, maxLines = 1,
                        color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
private fun ColourRow(selected: Int?, pick: (Int?) -> Unit) {
    Column {
        Text("لون الخلفية (سادة)", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = RoundedCornerShape(14.dp), color = if (selected == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { pick(null) },
            ) { Text((if (selected == null) "✓ " else "") + "تلقائي", Modifier.padding(horizontal = 11.dp, vertical = 7.dp), fontSize = 13.sp, color = if (selected == null) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface) }
            for (c in DrawOptions.papers) {
                val on = selected == c
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(Color(0xFF000000 or c.toLong()))
                        .border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .clickable { pick(c) }.semantics { contentDescription = "لون #" + Integer.toHexString(c).padStart(6, '0') },
                    contentAlignment = Alignment.Center,
                ) { if (on) Text("✓", color = if (c == 0x2B2D42) Color.White else Color.Black, fontSize = 14.sp) }
            }
        }
    }
}
