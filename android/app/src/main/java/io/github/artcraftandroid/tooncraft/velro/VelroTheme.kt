package io.github.artcraftandroid.tooncraft.velro

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/** ألوان «الجرافيت الدافئ» لواجهة التطبيق فقط (ألوان لوحة الرسم يختارها المستخدم). */
object VelroColors {
    val Background = Color(0xFF22252B)
    val Surface = Color(0xFF34373D)
    val Orange = Color(0xFFF28B45)
    val OrangeLight = Color(0xFFE9A36F)
    val Warm = Color(0xFFD4B9A5)
    val Text = Color(0xFFF0E8DC)
    val TextSecondary = Color(0xFFB7AAA0)
    val Border = Color(0xFF777B83)

    val CreamBackground = Color(0xFFF7F1E8)
    val CreamSurface = Color(0xFFFFFBF5)
    val LightText = Color(0xFF2A241E)
    val LightTextSecondary = Color(0xFF6B5F55)
    val Error = Color(0xFFFF8A7A)
}

/** هل يطلب النظام تقليل الحركة (مقياس الرسوم المتحركة = 0). */
val LocalReduceMotion = compositionLocalOf { false }

@Composable
fun VelroTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val reduce = remember(context) {
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
    val scheme = if (dark) darkColorScheme(
        primary = VelroColors.Orange, onPrimary = Color(0xFF2A1708),
        primaryContainer = Color(0xFF6B4429), onPrimaryContainer = VelroColors.Text,
        secondary = VelroColors.Warm, onSecondary = Color(0xFF2A241E),
        background = VelroColors.Background, onBackground = VelroColors.Text,
        surface = VelroColors.Background, onSurface = VelroColors.Text,
        surfaceVariant = VelroColors.Surface, onSurfaceVariant = VelroColors.TextSecondary,
        outline = VelroColors.Border, outlineVariant = Color(0xFF4A4D54),
        error = VelroColors.Error,
    ) else lightColorScheme(
        primary = VelroColors.Orange, onPrimary = Color(0xFF2A1708),
        primaryContainer = VelroColors.OrangeLight, onPrimaryContainer = VelroColors.LightText,
        secondary = Color(0xFF8A6A52), onSecondary = Color.White,
        background = VelroColors.CreamBackground, onBackground = VelroColors.LightText,
        surface = VelroColors.CreamBackground, onSurface = VelroColors.LightText,
        surfaceVariant = VelroColors.CreamSurface, onSurfaceVariant = VelroColors.LightTextSecondary,
        outline = Color(0xFFB9A99A), outlineVariant = Color(0xFFE2D6C6),
        error = Color(0xFFB3261E),
    )
    CompositionLocalProvider(LocalReduceMotion provides reduce) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
