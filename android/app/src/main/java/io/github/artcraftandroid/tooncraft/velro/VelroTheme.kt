package io.github.artcraftandroid.tooncraft.velro

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/** ألوان واجهة ڤيلرو (ألوان لوحة الرسم نفسها يختارها المستخدم في المحرك). */
data class VelroPalette(
    val name: String,
    val dark: Boolean,
    val background: Color,
    val surface: Color,
    val elevated: Color,
    val primary: Color,
    val primarySoft: Color,
    val accent: Color,
    val text: Color,
    val muted: Color,
    val border: Color,
    val error: Color,
    val success: Color,
    /** لون الكتابة فوق اللون الأساسي (الأزرار). */
    val onPrimary: Color = if (dark) Color(0xFF2A1708) else Color.White,
)

/**
 * الاتجاهات البصرية (يختار المستخدم واحداً من الإعدادات):
 * 0 «شفق بنفسجي» الافتراضي: داكن فاخر بالبنفسجي العميق والنيلي ولمسات أزرق سماوي متوهجة،
 * 1 «ليل ڤيلرو» البرتقالي، 2 «جرافيت دافئ»، 3 «كريمي» فاتح للنهار، 4 حسب النظام.
 */
object VelroPalettes {
    val Aurora = VelroPalette(
        "شفق بنفسجي", true,
        background = Color(0xFF120F26), surface = Color(0xFF1D1940), elevated = Color(0xFF29245A),
        primary = Color(0xFF8E72FF), primarySoft = Color(0xFFB8A6FF), accent = Color(0xFF5CC8FF),
        text = Color(0xFFEEEBFF), muted = Color(0xFFAAA4D6), border = Color(0xFF3F3878),
        error = Color(0xFFFF7A8A), success = Color(0xFF6EE7B7), onPrimary = Color.White,
    )
    val Night = VelroPalette(
        "ليل ڤيلرو", true,
        background = Color(0xFF1B2028), surface = Color(0xFF262D36), elevated = Color(0xFF303945),
        primary = Color(0xFFF28B45), primarySoft = Color(0xFFE9A36F), accent = Color(0xFF79BDB5),
        text = Color(0xFFF3EDE4), muted = Color(0xFFB9B2AA), border = Color(0xFF46505C),
        error = Color(0xFFE47C78), success = Color(0xFF83B99A),
    )
    val Graphite = VelroPalette(
        "جرافيت دافئ", true,
        background = Color(0xFF22252B), surface = Color(0xFF34373D), elevated = Color(0xFF3E4148),
        primary = Color(0xFFF28B45), primarySoft = Color(0xFFE9A36F), accent = Color(0xFFD4B9A5),
        text = Color(0xFFF0E8DC), muted = Color(0xFFB7AAA0), border = Color(0xFF777B83),
        error = Color(0xFFFF8A7A), success = Color(0xFF8FC79F),
    )
    val Cream = VelroPalette(
        "كريمي", false,
        background = Color(0xFFF7F1E8), surface = Color(0xFFFFFBF5), elevated = Color(0xFFFFFFFF),
        primary = Color(0xFFD9692A), primarySoft = Color(0xFFE9A36F), accent = Color(0xFF3F8A82),
        text = Color(0xFF2A241E), muted = Color(0xFF6B5F55), border = Color(0xFFD8CBBB),
        error = Color(0xFFB3261E), success = Color(0xFF2E7D4F),
    )
    val all = listOf(Aurora, Night, Graphite, Cream)

    /** 0..3 اختيار ثابت، 4 = حسب النظام (الشفق في الوضع الليلي والكريمي في النهاري). */
    var choice by mutableIntStateOf(-1)

    /** الاتجاه المعروض الآن (تقرؤه الرسوم والتوهجات). */
    var active by androidx.compose.runtime.mutableStateOf(Aurora)
        private set

    fun current(systemDark: Boolean): VelroPalette {
        if (choice < 0) choice = AdomiPrefs.theme
        val p = if (choice in all.indices) all[choice] else if (systemDark) Aurora else Cream
        if (active != p) active = p
        return p
    }

    fun choose(i: Int) { choice = i; AdomiPrefs.theme = i }
}

/** ألوان الرسوم (الأيقونات والتوهج): تتبع الاتجاه البصري المختار. */
object VelroColors {
    /** اللون الأساسي للاتجاه الحالي (البنفسجي في «الشفق»، البرتقالي في «ليل ڤيلرو»). */
    val Orange: Color get() = VelroPalettes.active.primary
    val OrangeLight: Color get() = VelroPalettes.active.primarySoft
    /** لون التمييز (الأزرق السماوي في «الشفق»). */
    val Teal: Color get() = VelroPalettes.active.accent
}

val LocalVelroPalette = compositionLocalOf { VelroPalettes.Night }

/** هل يطلب النظام تقليل الحركة (مقياس الرسوم المتحركة = 0). الحركات تقصر عندها ولا تختفي. */
val LocalReduceMotion = compositionLocalOf { false }

/** تفعيل الاهتزاز الخفيف عند اللمس (يمكن تعطيله من الإعدادات). */
val LocalHaptics = compositionLocalOf { true }

@Composable
fun VelroTheme(content: @Composable () -> Unit) {
    val p = VelroPalettes.current(isSystemInDarkTheme())
    val context = LocalContext.current
    val reduce = remember(context) {
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
    val onPrimary = p.onPrimary
    val scheme = if (p.dark) darkColorScheme(
        primary = p.primary, onPrimary = onPrimary,
        primaryContainer = p.primary.copy(alpha = 0.28f).compositeOver(p.surface), onPrimaryContainer = p.text,
        secondary = p.accent, onSecondary = p.background,
        tertiary = p.primarySoft, onTertiary = p.background,
        background = p.background, onBackground = p.text,
        surface = p.background, onSurface = p.text,
        surfaceVariant = p.surface, onSurfaceVariant = p.muted,
        surfaceContainer = p.surface, surfaceContainerHigh = p.elevated, surfaceContainerHighest = p.elevated,
        surfaceContainerLow = p.surface, surfaceContainerLowest = p.background,
        outline = p.border, outlineVariant = p.border.copy(alpha = 0.6f),
        error = p.error,
    ) else lightColorScheme(
        primary = p.primary, onPrimary = onPrimary,
        primaryContainer = p.primarySoft, onPrimaryContainer = p.text,
        secondary = p.accent, onSecondary = Color.White,
        tertiary = p.primarySoft, onTertiary = p.text,
        background = p.background, onBackground = p.text,
        surface = p.background, onSurface = p.text,
        surfaceVariant = p.surface, onSurfaceVariant = p.muted,
        surfaceContainer = p.surface, surfaceContainerHigh = p.elevated, surfaceContainerHighest = p.elevated,
        surfaceContainerLow = p.surface, surfaceContainerLowest = p.background,
        outline = p.border, outlineVariant = p.border.copy(alpha = 0.6f),
        error = p.error,
    )
    CompositionLocalProvider(LocalReduceMotion provides reduce, LocalVelroPalette provides p, LocalHaptics provides AdomiPrefs.haptics) {
        MaterialTheme(colorScheme = scheme, typography = Typography(), content = content)
    }
}

private fun Color.compositeOver(bg: Color): Color {
    val a = alpha
    return Color(red * a + bg.red * (1 - a), green * a + bg.green * (1 - a), blue * a + bg.blue * (1 - a), 1f)
}
