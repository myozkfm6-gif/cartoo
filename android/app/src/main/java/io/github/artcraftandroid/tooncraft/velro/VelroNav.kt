package io.github.artcraftandroid.tooncraft.velro

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.artcraftandroid.tooncraft.canvas.CanvasViewModel
import kotlinx.coroutines.delay

/** قسمان رئيسيان: 0 = أدومي، 1 = استوديو الرسم. الحالة هنا لا في الشاشات، فالتبديل لا يفقد شيئاً. */
object VelroNav {
    const val ADOMI = 0
    const val STUDIO = 1
    var section by mutableIntStateOf(ADOMI)
        private set
    private var loaded = false

    fun load() { if (!loaded) { loaded = true; section = AdomiPrefs.lastSection.coerceIn(0, 1) } }
    fun select(s: Int) { section = s; AdomiPrefs.lastSection = s }
}

/** رموز مرسومة بالكود (بلا اعتماد على حزم أيقونات). */
object Glyphs {
    fun chat(d: DrawScope, c: Color, s: Float) = with(d) {
        val w = s * 0.78f; val h = s * 0.58f; val l = (s - w) / 2f; val t = s * 0.14f
        val p = Path().apply {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(l, t, l + w, t + h, androidx.compose.ui.geometry.CornerRadius(s * 0.16f)))
            moveTo(l + w * 0.22f, t + h); lineTo(l + w * 0.12f, t + h + s * 0.18f); lineTo(l + w * 0.46f, t + h); close()
        }
        drawPath(p, c, style = Stroke(s * 0.075f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        for (i in 0..2) drawCircle(c, s * 0.04f, Offset(l + w * (0.28f + 0.22f * i), t + h / 2f))
    }

    fun brush(d: DrawScope, c: Color, s: Float) = with(d) {
        val stroke = Stroke(s * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(c, Offset(s * 0.78f, s * 0.14f), Offset(s * 0.38f, s * 0.58f), s * 0.13f, StrokeCap.Round)
        val tip = Path().apply {
            moveTo(s * 0.40f, s * 0.58f)
            cubicTo(s * 0.18f, s * 0.56f, s * 0.22f, s * 0.78f, s * 0.12f, s * 0.86f)
            cubicTo(s * 0.34f, s * 0.92f, s * 0.54f, s * 0.84f, s * 0.52f, s * 0.64f)
            close()
        }
        drawPath(tip, c, style = stroke)
    }

    fun send(d: DrawScope, c: Color, s: Float) = with(d) {
        // سهم إرسال يتجه لليسار (اتجاه الكتابة العربية)
        val p = Path().apply { moveTo(s * 0.12f, s * 0.5f); lineTo(s * 0.88f, s * 0.14f); lineTo(s * 0.66f, s * 0.5f); lineTo(s * 0.88f, s * 0.86f); close() }
        drawPath(p, c)
    }

    fun stop(d: DrawScope, c: Color, s: Float) = with(d) {
        drawRoundRect(c, Offset(s * 0.22f, s * 0.22f), Size(s * 0.56f, s * 0.56f), androidx.compose.ui.geometry.CornerRadius(s * 0.1f))
    }

    fun plus(d: DrawScope, c: Color, s: Float) = with(d) {
        drawLine(c, Offset(s * 0.5f, s * 0.2f), Offset(s * 0.5f, s * 0.8f), s * 0.09f, StrokeCap.Round)
        drawLine(c, Offset(s * 0.2f, s * 0.5f), Offset(s * 0.8f, s * 0.5f), s * 0.09f, StrokeCap.Round)
    }

    fun dots(d: DrawScope, c: Color, s: Float) = with(d) {
        for (i in 0..2) drawCircle(c, s * 0.075f, Offset(s * 0.5f, s * (0.24f + 0.26f * i)))
    }
}

@Composable
fun GlyphIcon(tint: Color, size: Int = 24, draw: (DrawScope, Color, Float) -> Unit) {
    Canvas(Modifier.size(size.dp)) { draw(this, tint, this.size.minDimension) }
}

/** شريط تنقل حيّ بين القسمين: مؤشر ينزلق بنابض، أيقونة تدور 360°، توهج، وضغطة لها استجابة. */
@Composable
fun VelroNavBar(modifier: Modifier = Modifier) {
    val reduce = LocalReduceMotion.current
    val selected = VelroNav.section
    // الشريط نفسه يُرسم بترتيب ثابت من اليسار لليمين: الاستوديو ثم أدومي (أدومي هو الأول عربياً أي في اليمين)
    val itemW = 132.dp
    val index = if (selected == VelroNav.ADOMI) 1f else 0f
    val x by animateFloatAsState(index, if (reduce) snap() else spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "indicator")
    CompositionLocalProviderLtr {
        Surface(modifier, shape = RoundedCornerShape(30.dp), color = MaterialTheme.colorScheme.surfaceVariant, shadowElevation = 10.dp,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Box(Modifier.padding(6.dp)) {
                Box(
                    Modifier.offset(x = itemW * x).width(itemW).height(52.dp)
                        .background(Brush.horizontalGradient(listOf(VelroColors.Orange, VelroColors.OrangeLight)), RoundedCornerShape(26.dp)),
                )
                Row {
                    NavItem("الاستوديو", Glyphs::brush, selected == VelroNav.STUDIO, itemW) { VelroNav.select(VelroNav.STUDIO) }
                    NavItem("أدومي", Glyphs::chat, selected == VelroNav.ADOMI, itemW) { VelroNav.select(VelroNav.ADOMI) }
                }
            }
        }
    }
}

@Composable
private fun CompositionLocalProviderLtr(content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, content = content)
}

@Composable
private fun NavItem(label: String, icon: (DrawScope, Color, Float) -> Unit, selected: Boolean, width: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val reduce = LocalReduceMotion.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    var turns by remember { mutableIntStateOf(0) }
    LaunchedEffect(selected) { if (selected) turns++ }
    val rotation by animateFloatAsState(if (reduce) 0f else turns * 360f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow), label = "spin")
    val press by animateFloatAsState(if (pressed) 0.9f else 1f, if (reduce) snap() else spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "press")
    val glow by animateFloatAsState(if (selected) 1f else 0f, label = "glow")
    val tint = if (selected) Color(0xFF2A1708) else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.width(width).height(52.dp).scale(press)
            .drawBehind {
                if (glow > 0f) drawCircle(
                    Brush.radialGradient(listOf(VelroColors.Orange.copy(alpha = 0.35f * glow), Color.Transparent)),
                    radius = size.height * 0.9f,
                )
            }
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        Box(Modifier.rotate(rotation)) { GlyphIcon(tint, 24, icon) }
        Box(Modifier.width(8.dp))
        Text(label, color = tint, fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
    }
}

/**
 * الجذر: الاستوديو (المحرك) يبقى مركّباً دائماً فلا يُعاد تهيئته ولا تضيع لوحته؛ أدومي يغطيه عند اختياره.
 * داخل لوحة الرسم يظهر مقبض صغير في أعلى الوسط يفتح شريط التنقل.
 */
@Composable
fun VelroRoot(vm: CanvasViewModel, studio: @Composable () -> Unit) {
    val section = VelroNav.section
    val activity = LocalContext.current as? android.app.Activity
    LaunchedEffect(section) {
        // الاستوديو يتطلب adjustNothing (لوحة الرسم لا تتغير مع الكيبورد)؛ أدومي يحتاج adjustResize لحقل الكتابة
        activity?.window?.setSoftInputMode(
            if (section == VelroNav.ADOMI) android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            else android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING,
        )
    }
    val density = LocalDensity.current
    val imeUp = WindowInsets.ime.getBottom(density) > 0
    Box(Modifier.fillMaxSize()) {
        studio()
        if (section == VelroNav.ADOMI) {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) { val e = awaitPointerEvent(); e.changes.forEach { it.consume() } }
                        }
                    },
            ) {
                AdomiHost(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = if (imeUp) 0.dp else 84.dp))
            }
        }
        val barVisible = section == VelroNav.ADOMI || vm.showingProjects
        if (barVisible && !imeUp) {
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.BottomCenter) {
                VelroNavBar(Modifier.padding(bottom = 14.dp))
            }
        } else if (section == VelroNav.STUDIO && !vm.showingProjects) {
            StudioHandle()
        }
    }
}

/** مقبض صغير داخل لوحة الرسم: يفتح شريط التنقل لثوانٍ ثم يختفي. */
@Composable
private fun StudioHandle() {
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(open) { if (open) { delay(4500); open = false } }
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.TopCenter) {
        if (open) {
            VelroNavBar(Modifier.padding(top = 10.dp))
        } else {
            Box(
                Modifier.padding(top = 2.dp).width(54.dp).height(16.dp).alpha(0.75f)
                    .background(VelroColors.Orange, RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp))
                    .clickable { open = true },
            )
        }
    }
}
