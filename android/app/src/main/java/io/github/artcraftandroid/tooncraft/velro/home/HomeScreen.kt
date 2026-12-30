package io.github.artcraftandroid.tooncraft.velro.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.artcraftandroid.tooncraft.canvas.CanvasViewModel
import io.github.artcraftandroid.tooncraft.velro.AdomiEngine
import io.github.artcraftandroid.tooncraft.velro.ErrorCenter
import io.github.artcraftandroid.tooncraft.velro.Glyphs
import io.github.artcraftandroid.tooncraft.velro.LocalVelroPalette
import io.github.artcraftandroid.tooncraft.velro.Severity
import io.github.artcraftandroid.tooncraft.velro.TaskCenter
import io.github.artcraftandroid.tooncraft.velro.VelroColors
import io.github.artcraftandroid.tooncraft.velro.VelroNav
import io.github.artcraftandroid.tooncraft.velro.production.ProductionStore
import io.github.artcraftandroid.tooncraft.velro.production.ProductionTabs

/** الرئيسية: أدومي، اختصارات العمل، المهام الجارية، الشخصيات والحلقات، وتنبيه الأخطاء الحديثة. */
@Composable
fun HomeScreen(vm: CanvasViewModel, modifier: Modifier = Modifier) {
    val p = LocalVelroPalette.current
    val tasks by TaskCenter.tasks.collectAsState()
    val running = tasks.filter { it.active }
    val dayErrors = ErrorCenter.entries.count { it.time > System.currentTimeMillis() - 86_400_000 && it.severity >= Severity.ERROR }
    LazyColumn(modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AdomiAvatar(72.dp, talking = AdomiEngine.busy)
                Column(Modifier.weight(1f)) {
                    Text("استوديو ڤيلرو", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = p.text)
                    Text(if (AdomiEngine.busy) "أدومي يشتغل الآن…" else "هلا بيك! شنو نرسم اليوم؟", style = MaterialTheme.typography.bodyMedium, color = p.muted)
                }
            }
        }
        item {
            ActionCard("ارسم مع أدومي", "اكتب «ارسم …» أو ناقش الفكرة أولاً", Glyphs::chat) { VelroNav.select(VelroNav.ADOMI) }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ActionCard("الاستوديو", if (vm.showingProjects) "المشاريع" else "اللوحة المفتوحة", Glyphs::brush, Modifier.weight(1f)) { VelroNav.select(VelroNav.STUDIO) }
                ActionCard("الإنتاج", "شخصيات وحلقات", Glyphs::film, Modifier.weight(1f), accent = VelroColors.Teal) {
                    ProductionTabs.tab = 0; VelroNav.select(VelroNav.PRODUCTION)
                }
            }
        }
        if (running.isNotEmpty()) {
            item { SectionTitle("مهام تعمل الآن") }
            items(running, key = { it.id }) { t ->
                Column(Modifier.fillMaxWidth()) {
                    Text(t.title, color = p.text, style = MaterialTheme.typography.bodyLarge)
                    if (t.detail.isNotBlank()) Text(t.detail, color = p.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    Spacer(Modifier.height(4.dp))
                    if (t.progress > 0f) LinearProgressIndicator(progress = { t.progress }, modifier = Modifier.fillMaxWidth())
                    else LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        }
        item { SectionTitle("الشخصيات (${ProductionStore.characters.size})") }
        if (ProductionStore.characters.isEmpty()) item {
            ActionCard("أنشئ أول شخصية", "ملف ثابت لوجهها وشعرها وملابسها وألوانها، يرجع له أدومي كلما رسمها", Glyphs::plus) {
                ProductionTabs.tab = 0; VelroNav.select(VelroNav.PRODUCTION)
            }
        } else items(ProductionStore.characters.take(4), key = { "c" + it.id }) { c ->
            ActionCard(c.name, listOf(c.role, c.look).filter { it.isNotBlank() }.joinToString(" · "), Glyphs::spark) {
                ProductionTabs.tab = 0; ProductionTabs.openCharacter = c.id; VelroNav.select(VelroNav.PRODUCTION)
            }
        }
        item { SectionTitle("الحلقات (${ProductionStore.episodes.size})") }
        items(ProductionStore.episodes.take(3), key = { "e" + it.id }) { e ->
            ActionCard(e.title, "${e.scenes.size} مشهد · ${"%.0f".format(e.scenes.sumOf { it.seconds.toDouble() })} ثانية", Glyphs::film, accent = VelroColors.Teal) {
                ProductionTabs.tab = 1; ProductionTabs.openEpisode = e.id; VelroNav.select(VelroNav.PRODUCTION)
            }
        }
        if (dayErrors > 0) item {
            ActionCard("$dayErrors خطأ خلال آخر يوم", "افتح مركز الأخطاء لترى التفاصيل وتنزل التقرير", Glyphs::grid, accent = p.error) {
                CenterTabs.tab = 1; VelroNav.select(VelroNav.CENTER)
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}
