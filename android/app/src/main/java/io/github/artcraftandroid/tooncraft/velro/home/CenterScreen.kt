package io.github.artcraftandroid.tooncraft.velro.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.artcraftandroid.tooncraft.canvas.CanvasViewModel
import io.github.artcraftandroid.tooncraft.velro.AdomiPrefs
import io.github.artcraftandroid.tooncraft.velro.ErrorCenter
import io.github.artcraftandroid.tooncraft.velro.ErrorCenterPanel
import io.github.artcraftandroid.tooncraft.velro.Glyphs
import io.github.artcraftandroid.tooncraft.velro.LocalVelroPalette
import io.github.artcraftandroid.tooncraft.velro.ModelSettingsPanel
import io.github.artcraftandroid.tooncraft.velro.PanelFrame
import io.github.artcraftandroid.tooncraft.velro.TasksPanel
import io.github.artcraftandroid.tooncraft.velro.VelroColors
import io.github.artcraftandroid.tooncraft.velro.VelroNav
import io.github.artcraftandroid.tooncraft.velro.VelroPalettes
import io.github.artcraftandroid.tooncraft.velro.device.PermissionsPanel
import kotlinx.coroutines.delay

object CenterTabs {
    /** 0 القائمة، 1 الأخطاء، 2 المهام، 3 الأداء، 4 المظهر والتنقل، 5 النموذج، 6 الصلاحيات */
    var tab by mutableIntStateOf(0)
}

/** المركز: المهام، الأخطاء، الأداء، المظهر وتخصيص التنقل، النموذج، والصلاحيات. */
@Composable
fun CenterScreen(vm: CanvasViewModel, modifier: Modifier = Modifier) {
    val back = { CenterTabs.tab = 0 }
    BackHandler(enabled = CenterTabs.tab != 0) { back() }
    Box(modifier) {
        when (CenterTabs.tab) {
            1 -> ErrorCenterPanel(back)
            2 -> TasksPanel(back)
            3 -> PerformancePanel(back)
            4 -> AppearancePanel(back)
            5 -> ModelSettingsPanel(back)
            6 -> PermissionsPanel(back)
            else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("المركز", style = MaterialTheme.typography.headlineSmall, color = LocalVelroPalette.current.text)
                ActionCard("مركز الأخطاء", "${ErrorCenter.entries.size} سجل · نسخ وتنزيل TXT وJSON", Glyphs::grid, accent = LocalVelroPalette.current.error) { CenterTabs.tab = 1 }
                ActionCard("المهام", "إيقاف واستئناف وإلغاء وإعادة محاولة", Glyphs::dots) { CenterTabs.tab = 2 }
                ActionCard("الأداء والذاكرة", "استهلاك الذاكرة والمعالج الآن", Glyphs::spark, accent = VelroColors.Teal) { CenterTabs.tab = 3 }
                ActionCard("المظهر والتنقل", "الألوان، الاهتزاز، ترتيب الأقسام", Glyphs::home) { CenterTabs.tab = 4 }
                ActionCard("النموذج و API", "المزود، جلب النماذج، اختبار الاتصال", Glyphs::chat) { CenterTabs.tab = 5 }
                ActionCard("صلاحيات أدومي", "الاتصال، الرسائل، التحكم بالشاشة…", Glyphs::plus) { CenterTabs.tab = 6 }
            }
        }
    }
}

@Composable
private fun PerformancePanel(onBack: () -> Unit) {
    var text by remember { mutableStateOf(ErrorCenter.performance()) }
    var cpu by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        var lastCpu = android.os.Process.getElapsedCpuTime()
        var lastWall = android.os.SystemClock.elapsedRealtime()
        while (true) {
            delay(1500)
            text = ErrorCenter.performance()
            val c = android.os.Process.getElapsedCpuTime(); val w = android.os.SystemClock.elapsedRealtime()
            val cores = Runtime.getRuntime().availableProcessors()
            cpu = "استهلاك المعالج من التطبيق: ${"%.0f".format(100.0 * (c - lastCpu) / ((w - lastWall).coerceAtLeast(1) * cores))}% من كل الأنوية"
            lastCpu = c; lastWall = w
        }
    }
    PanelFrame("الأداء والذاكرة", onBack) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(text, style = MaterialTheme.typography.bodyLarge)
            Text(cpu, style = MaterialTheme.typography.bodyLarge)
            Text("يتحدث كل ثانية ونصف. الأرقام تُضاف أيضاً لكل تقرير أخطاء.", style = MaterialTheme.typography.bodySmall, color = LocalVelroPalette.current.muted)
            OutlinedButton(onClick = { System.gc(); text = ErrorCenter.performance() }) { Text("تحرير الذاكرة غير المستعملة") }
        }
    }
}

@Composable
private fun AppearancePanel(onBack: () -> Unit) {
    var haptics by remember { mutableStateOf(AdomiPrefs.haptics) }
    PanelFrame("المظهر والتنقل", onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("الاتجاه البصري", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (VelroPalettes.all.map { it.name } + "حسب النظام").forEachIndexed { i, name ->
                    FilterChip(selected = VelroPalettes.choice == i, onClick = { VelroPalettes.choose(i) }, label = { Text(name) })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("اهتزاز خفيف عند اللمس", style = MaterialTheme.typography.bodyLarge)
                    Text("يُطبق فوراً على الأزرار والشريط", style = MaterialTheme.typography.bodySmall, color = LocalVelroPalette.current.muted)
                }
                Switch(checked = haptics, onCheckedChange = { haptics = it; AdomiPrefs.haptics = it })
            }
            Text("شريط التنقل", style = MaterialTheme.typography.titleSmall)
            Text("رتّب الأقسام أو أخفِ ما لا تحتاجه. أدومي والاستوديو يبقيان دائماً.", style = MaterialTheme.typography.bodySmall, color = LocalVelroPalette.current.muted)
            val order = VelroNav.order
            VelroNav.entries.forEach { e ->
                val shown = e.id in order
                val pos = order.indexOf(e.id)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(e.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    OutlinedButton(enabled = shown && pos > 0, onClick = {
                        val l = order.toMutableList(); l.removeAt(pos); l.add(pos - 1, e.id); VelroNav.changeOrder(l)
                    }) { Text("▲") }
                    OutlinedButton(enabled = shown && pos < order.size - 1, onClick = {
                        val l = order.toMutableList(); l.removeAt(pos); l.add(pos + 1, e.id); VelroNav.changeOrder(l)
                    }) { Text("▼") }
                    Switch(
                        checked = shown,
                        enabled = e.id != VelroNav.ADOMI && e.id != VelroNav.STUDIO && e.id != VelroNav.CENTER,
                        onCheckedChange = { on -> VelroNav.changeOrder(if (on) order + e.id else order - e.id) },
                    )
                }
            }
        }
    }
}
