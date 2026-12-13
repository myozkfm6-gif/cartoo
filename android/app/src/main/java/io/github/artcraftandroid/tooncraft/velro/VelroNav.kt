package io.github.artcraftandroid.tooncraft.velro

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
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

/**
 * أقسام ڤيلرو. الحالة هنا لا في الشاشات، فالتبديل لا يفقد شيئاً (المحادثة والمهام والرسم مستمرة).
 * الأرقام 0 و1 بقيت كما كانت لتوافق الإعداد المحفوظ في النسخ السابقة.
 */
object VelroNav {
    const val ADOMI = 0
    const val STUDIO = 1
    const val HOME = 2
    const val PRODUCTION = 3
    const val CENTER = 4

    data class Entry(val id: Int, val label: String, val icon: (DrawScope, Color, Float) -> Unit)

    val entries = listOf(
        Entry(HOME, "الرئيسية", Glyphs::home),
        Entry(ADOMI, "أدومي", Glyphs::chat),
        Entry(STUDIO, "الاستوديو", Glyphs::brush),
        Entry(PRODUCTION, "الإنتاج", Glyphs::film),
        Entry(CENTER, "المركز", Glyphs::grid),
    )

    var section by mutableIntStateOf(HOME)
        private set
    /** ترتيب الأقسام في الشريط (يخصصه المستخدم)؛ أدومي والاستوديو لا يُخفيان. */
    var order by mutableStateOf(entries.map { it.id })
        private set
    private var loaded = false

    fun load() {
        if (loaded) return
        loaded = true
        order = parseOrder(AdomiPrefs.navOrder)
        section = AdomiPrefs.lastSection.takeIf { it in order } ?: HOME
    }

    fun parseOrder(saved: String): List<Int> {
        val ids = saved.split(',').mapNotNull { it.trim().toIntOrNull() }.filter { id -> entries.any { it.id == id } }.distinct()
        val must = listOf(ADOMI, STUDIO, CENTER).filter { it !in ids }
        return (ids + must).ifEmpty { entries.map { it.id } }
    }

    fun changeOrder(ids: List<Int>) { order = parseOrder(ids.joinToString(",")); AdomiPrefs.navOrder = order.joinToString(",") }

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

    fun home(d: DrawScope, c: Color, s: Float) = with(d) {
        val st = Stroke(s * 0.08f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val p = Path().apply {
            moveTo(s * 0.14f, s * 0.48f); lineTo(s * 0.5f, s * 0.16f); lineTo(s * 0.86f, s * 0.48f)
            moveTo(s * 0.24f, s * 0.42f); lineTo(s * 0.24f, s * 0.84f); lineTo(s * 0.76f, s * 0.84f); lineTo(s * 0.76f, s * 0.42f)
        }
        drawPath(p, c, style = st)
        drawRoundRect(c, Offset(s * 0.42f, s * 0.58f), Size(s * 0.16f, s * 0.26f), androidx.compose.ui.geometry.CornerRadius(s * 0.05f))
    }

    fun film(d: DrawScope, c: Color, s: Float) = with(d) {
        val st = Stroke(s * 0.08f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(c, Offset(s * 0.14f, s * 0.22f), Size(s * 0.72f, s * 0.56f), androidx.compose.ui.geometry.CornerRadius(s * 0.1f), style = st)
        val tri = Path().apply { moveTo(s * 0.43f, s * 0.38f); lineTo(s * 0.64f, s * 0.5f); lineTo(s * 0.43f, s * 0.62f); close() }
        drawPath(tri, c)
    }

    fun grid(d: DrawScope, c: Color, s: Float) = with(d) {
        val r = androidx.compose.ui.geometry.CornerRadius(s * 0.06f)
        for (i in 0..1) for (j in 0..1) drawRoundRect(c, Offset(s * (0.16f + 0.38f * i), s * (0.16f + 0.38f * j)), Size(s * 0.3f, s * 0.3f), r, style = Stroke(s * 0.075f))
    }

    fun spark(d: DrawScope, c: Color, s: Float) = with(d) {
        val p = Path().apply {
            moveTo(s * 0.5f, s * 0.1f); quadraticTo(s * 0.56f, s * 0.44f, s * 0.9f, s * 0.5f); quadraticTo(s * 0.56f, s * 0.56f, s * 0.5f, s * 0.9f)
            quadraticTo(s * 0.44f, s * 0.56f, s * 0.1f, s * 0.5f); quadraticTo(s * 0.44f, s * 0.44f, s * 0.5f, s * 0.1f); close()
        }
        drawPath(p, c)
    }

    fun mic(d: DrawScope, c: Color, s: Float) = with(d) {
        val st = Stroke(s * 0.08f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(c, Offset(s * 0.38f, s * 0.12f), Size(s * 0.24f, s * 0.44f), androidx.compose.ui.geometry.CornerRadius(s * 0.12f))
        val p = Path().apply { moveTo(s * 0.26f, s * 0.44f); quadraticTo(s * 0.26f, s * 0.7f, s * 0.5f, s * 0.7f); quadraticTo(s * 0.74f, s * 0.7f, s * 0.74f, s * 0.44f) }
        drawPath(p, c, style = st)
        drawLine(c, Offset(s * 0.5f, s * 0.7f), Offset(s * 0.5f, s * 0.86f), s * 0.08f, StrokeCap.Round)
    }

    fun dots(d: DrawScope, c: Color, s: Float) = with(d) {
        for (i in 0..2) drawCircle(c, s * 0.075f, Offset(s * 0.5f, s * (0.24f + 0.26f * i)))
    }
}

@Composable
fun GlyphIcon(tint: Color, size: Int = 24, draw: (DrawScope, Color, Float) -> Unit) {
    Canvas(Modifier.size(size.dp)) { draw(this, tint, this.size.minDimension) }
}

/** شريط تنقل حيّ: مؤشر ينزلق بنابض، أيقونة تدور 360° عند الاختيار، توهج، وضغطة لها استجابة واهتزاز خفيف. */
@Composable
fun VelroNavBar(modifier: Modifier = Modifier) {
    val reduce = LocalReduceMotion.current
    val selected = VelroNav.section
    // يُرسم من اليسار لليمين بترتيب معكوس، فيظهر القسم الأول في اليمين (اتجاه العربية)
    val shown = VelroNav.order.mapNotNull { id -> VelroNav.entries.firstOrNull { it.id == id } }.reversed()
    val itemW = if (shown.size <= 3) 104.dp else 70.dp
    val index = shown.indexOfFirst { it.id == selected }.coerceAtLeast(0).toFloat()
    val x by animateFloatAsState(index, if (reduce) tween(90) else spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "indicator")
    CompositionLocalProviderLtr {
        Surface(modifier, shape = RoundedCornerShape(30.dp), color = MaterialTheme.colorScheme.surfaceVariant, shadowElevation = 10.dp,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Box(Modifier.padding(6.dp)) {
                Box(
                    Modifier.offset(x = itemW * x).width(itemW).height(56.dp)
                        .background(Brush.horizontalGradient(listOf(VelroColors.Orange, VelroColors.OrangeLight)), RoundedCornerShape(26.dp)),
                )
                Row {
                    shown.forEach { e -> NavItem(e.label, e.icon, selected == e.id, itemW) { VelroNav.select(e.id) } }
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
    val haptics = LocalHaptics.current
    val view = androidx.compose.ui.platform.LocalView.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    var turns by remember { mutableIntStateOf(0) }
    LaunchedEffect(selected) { if (selected) turns++ }
    // تقليل الحركة في النظام يقصّر الحركة ولا يلغيها
    val rotation by animateFloatAsState(turns * 360f, if (reduce) tween(220) else spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow), label = "spin")
    val press by animateFloatAsState(if (pressed) 0.88f else 1f, if (reduce) tween(80) else spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "press")
    val glow by animateFloatAsState(if (selected) 1f else 0f, label = "glow")
    val tint = if (selected) Color(0xFF2A1708) else MaterialTheme.colorScheme.onSurfaceVariant
    androidx.compose.foundation.layout.Column(
        Modifier.width(width).height(56.dp).scale(press)
            .drawBehind {
                if (glow > 0f) drawCircle(
                    Brush.radialGradient(listOf(VelroColors.Orange.copy(alpha = 0.35f * glow), Color.Transparent)),
                    radius = size.height * 0.9f,
                )
            }
            .clickable(interactionSource = source, indication = androidx.compose.material3.ripple(bounded = false, radius = 30.dp)) {
                if (haptics) view.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                onClick()
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        Box(Modifier.rotate(rotation)) { GlyphIcon(tint, 22, icon) }
        Text(label, color = tint, fontSize = 11.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 1)
    }
}

/**
 * الجذر: الاستوديو (المحرك) يبقى مركّباً دائماً فلا يُعاد تهيئته ولا تضيع لوحته؛ أدومي يغطيه عند اختياره.
 * داخل لوحة الرسم يظهر مقبض صغير في أعلى الوسط يفتح شريط التنقل.
 */
@Composable
fun VelroRoot(vm: CanvasViewModel, studio: @Composable () -> Unit) {
    val section = VelroNav.section
    val activity = androidx.activity.compose.LocalActivity.current
    LaunchedEffect(section) {
        // الاستوديو يتطلب adjustNothing (لوحة الرسم لا تتغير مع الكيبورد)؛ بقية الأقسام تحتاج adjustResize لحقول الكتابة
        activity?.window?.setSoftInputMode(
            if (section != VelroNav.STUDIO) android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            else android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING,
        )
    }
    val density = LocalDensity.current
    val imeUp = WindowInsets.ime.getBottom(density) > 0
    val reduce = LocalReduceMotion.current
    Box(Modifier.fillMaxSize()) {
        studio()
        // انتقال سينمائي: القسم الجديد يظهر بتلاشٍ وتكبير خفيف، والاستوديو تحته لا يُعاد تركيبه أبداً
        androidx.compose.animation.AnimatedContent(
            targetState = section,
            transitionSpec = {
                val d = if (reduce) 140 else 320
                (androidx.compose.animation.fadeIn(tween(d)) + androidx.compose.animation.scaleIn(tween(d), initialScale = 0.96f))
                    .togetherWith(androidx.compose.animation.fadeOut(tween(d / 2)))
            },
            label = "section",
        ) { target ->
            if (target != VelroNav.STUDIO) {
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) { val e = awaitPointerEvent(); e.changes.forEach { it.consume() } }
                            }
                        },
                ) {
                    val m = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = if (imeUp) 0.dp else 88.dp)
                    androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        when (target) {
                            VelroNav.ADOMI -> AdomiHost(m)
                            VelroNav.HOME -> io.github.artcraftandroid.tooncraft.velro.home.HomeScreen(vm, m)
                            VelroNav.PRODUCTION -> io.github.artcraftandroid.tooncraft.velro.production.ProductionHub(vm, m)
                            else -> io.github.artcraftandroid.tooncraft.velro.home.CenterScreen(vm, m)
                        }
                    }
                }
            }
        }
        val barVisible = section != VelroNav.STUDIO || vm.showingProjects
        if (barVisible && !imeUp) {
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.BottomCenter) {
                VelroNavBar(Modifier.padding(bottom = 12.dp))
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
