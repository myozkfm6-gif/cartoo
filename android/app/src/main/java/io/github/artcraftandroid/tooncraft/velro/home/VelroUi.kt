package io.github.artcraftandroid.tooncraft.velro.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.artcraftandroid.tooncraft.velro.GlyphIcon
import io.github.artcraftandroid.tooncraft.velro.LocalHaptics
import io.github.artcraftandroid.tooncraft.velro.LocalReduceMotion
import io.github.artcraftandroid.tooncraft.velro.LocalVelroPalette
import io.github.artcraftandroid.tooncraft.velro.VelroColors

/**
 * بطاقة حية: تنكمش بنابض عند الضغط، تموج، اهتزاز خفيف (قابل للتعطيل)، وأيقونتها تدور 360° مع كل لمسة.
 * تقليل الحركة في النظام يقصّر الحركة ولا يلغيها.
 */
@Composable
fun ActionCard(
    title: String,
    subtitle: String,
    icon: (DrawScope, Color, Float) -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = VelroColors.Orange,
    onClick: () -> Unit,
) {
    val reduce = LocalReduceMotion.current
    val haptics = LocalHaptics.current
    val view = LocalView.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    var turns by remember { mutableIntStateOf(0) }
    val press by animateFloatAsState(if (pressed) 0.95f else 1f, if (reduce) tween(80) else spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "press")
    val spin by animateFloatAsState(turns * 360f, if (reduce) tween(240) else spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow), label = "spin")
    val p = LocalVelroPalette.current
    Surface(
        modifier.scale(press).clickable(source, ripple()) {
            if (haptics) view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
            turns++
            onClick()
        },
        shape = RoundedCornerShape(22.dp),
        color = p.surface,
        border = BorderStroke(1.dp, p.border.copy(alpha = 0.7f)),
        shadowElevation = 4.dp,
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(44.dp).rotate(spin)
                    .then(Modifier.padding(0.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(44.dp)) { drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.35f), accent.copy(alpha = 0.08f)))) }
                GlyphIcon(accent, 24, icon)
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = p.text)
                if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = p.muted, maxLines = 2)
            }
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(top = 6.dp, bottom = 2.dp), style = MaterialTheme.typography.titleSmall, color = LocalVelroPalette.current.muted, fontWeight = FontWeight.SemiBold)
}

/**
 * أدومي: شخصية صغيرة مرسومة بالكود تتنفس وترمش، وتتكلم (فمها يتحرك وتهتز رأسها) عندما يكون مشغولاً.
 */
@Composable
fun AdomiAvatar(size: Dp = 64.dp, talking: Boolean = false) {
    val reduce = LocalReduceMotion.current
    val t = rememberInfiniteTransition(label = "adomi")
    val breathe by t.animateFloat(0f, 1f, infiniteRepeatable(tween(if (reduce) 4200 else 2400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breathe")
    val blink by t.animateFloat(1f, 1f, infiniteRepeatable(keyframes {
        durationMillis = 4200
        1f at 0; 1f at 3800; 0.1f at 3900; 1f at 4050
    }), label = "blink")
    val talk by t.animateFloat(0f, 1f, infiniteRepeatable(tween(if (reduce) 360 else 180), RepeatMode.Reverse), label = "talk")
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(talking) { tick++ }
    val p = LocalVelroPalette.current
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        val bob = (breathe - 0.5f) * s * 0.04f + if (talking) (talk - 0.5f) * s * 0.03f else 0f
        val c = Offset(s / 2f, s * 0.54f + bob)
        // توهج خلفي
        drawCircle(Brush.radialGradient(listOf(VelroColors.Orange.copy(alpha = 0.32f), Color.Transparent), c, s * 0.55f), s * 0.55f, c)
        // الرأس
        drawCircle(Brush.linearGradient(listOf(VelroColors.OrangeLight, VelroColors.Orange), Offset(c.x, c.y - s * 0.3f), Offset(c.x, c.y + s * 0.3f)), s * 0.32f, c)
        // خصلة شعر
        val hair = Path().apply {
            moveTo(c.x - s * 0.06f, c.y - s * 0.3f)
            cubicTo(c.x - s * 0.02f, c.y - s * 0.46f, c.x + s * 0.16f, c.y - s * 0.44f, c.x + s * 0.12f, c.y - s * 0.3f)
        }
        drawPath(hair, VelroColors.Orange, style = Stroke(s * 0.05f, cap = StrokeCap.Round))
        // العينان
        val eyeH = s * 0.075f * blink.coerceAtLeast(0.1f)
        for (dx in listOf(-0.11f, 0.11f)) {
            drawOval(p.background, Offset(c.x + dx * s - s * 0.035f, c.y - s * 0.06f - eyeH / 2), Size(s * 0.07f, eyeH))
        }
        // الخدان
        for (dx in listOf(-0.19f, 0.19f)) drawCircle(Color(0x55FF6F61), s * 0.035f, Offset(c.x + dx * s, c.y + s * 0.05f))
        // الفم: ابتسامة، ويفتح ويغلق عند الكلام
        val open = if (talking) 0.02f + talk * 0.06f else 0f
        if (open > 0.01f) drawOval(p.background, Offset(c.x - s * 0.06f, c.y + s * 0.07f), Size(s * 0.12f, s * open + s * 0.02f))
        else drawArc(p.background, 20f, 140f, false, Offset(c.x - s * 0.08f, c.y + s * 0.02f), Size(s * 0.16f, s * 0.1f), style = Stroke(s * 0.03f, cap = StrokeCap.Round))
    }
}
