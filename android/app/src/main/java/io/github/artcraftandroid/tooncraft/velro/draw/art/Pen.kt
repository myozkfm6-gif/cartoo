package io.github.artcraftandroid.tooncraft.velro.draw.art

import io.github.artcraftandroid.tooncraft.velro.draw.PPoint
import io.github.artcraftandroid.tooncraft.velro.draw.PStroke
import io.github.artcraftandroid.tooncraft.velro.draw.StrokeWeight
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** نقطة على شبكة الرسم (عرضها 1000، والارتفاع حسب نسبة اللوحة). */
data class Pt(val x: Float, val y: Float) {
    operator fun plus(o: Pt) = Pt(x + o.x, y + o.y)
    operator fun minus(o: Pt) = Pt(x - o.x, y - o.y)
    operator fun times(k: Float) = Pt(x * k, y * k)
    fun dist(o: Pt) = hypot(x - o.x, y - o.y)
}

/** ضربة في مكتبة الرسم: نقاط كثيفة، لون، وهل هي خط بنية (ضغط ثابت يسد المناطق) أم زخرفة (ضغط متناقص). */
data class ArtStroke(val points: List<Pt>, val colour: Int, val structural: Boolean, val group: String)

/** بذرة تلوين: اللون، ونقاط مرشحة داخل المنطقة بالترتيب، وأكبر مساحة مقبولة (لكشف التسرب). */
data class FillSeed(val colour: Int, val candidates: List<Pt>, val maxArea: Float, val group: String, val minArea: Float = 6f, val spread: Boolean = false, val poly: List<Pt>? = null)

/**
 * قلم مكتبة أدومي. كل شكل مغلق يُضاف بـ [occlude] يحجب ما رُسم قبله: الخطوط التي خلفه تُقص عند حافته
 * بالضبط (فتبقى المناطق مغلقة)، وبذور التلوين التي صارت تحته تُحذف. هكذا يُبنى المشهد من الخلف إلى
 * الأمام كما يرسم الرسام، ولا يقطع خط الخلفية جسم الشخصية.
 *
 * الإحداثيات تمر عبر تحويل حالي (إزاحة، مقياس، انعكاس) ليرسم كل عنصر في مكانه وحجمه.
 */
class Pen(val width: Float, val height: Float, seed: Int) {
    val rnd = Random(seed)
    val strokes = ArrayList<ArtStroke>()
    val fills = ArrayList<FillSeed>()
    var group = "رسم"
    /** مدى خطوط وبذور تلوين كل شخصية (للتحريك: الشخصيات على طبقات فوق خلفية ثابتة). */
    val actorStrokes = ArrayList<IntRange>()
    val actorFills = ArrayList<IntRange>()

    /** يرسم [block] ويسجل ما رسمه شخصيةً متحركة. */
    fun <T> actor(block: Pen.() -> T): T {
        val s0 = strokes.size; val f0 = fills.size
        try { return block() } finally {
            if (strokes.size > s0) actorStrokes.add(s0 until strokes.size)
            if (fills.size > f0) actorFills.add(f0 until fills.size)
        }
    }

    private data class Xf(val ox: Float, val oy: Float, val s: Float, val flip: Boolean)
    private var xf = Xf(0f, 0f, 1f, false)

    /** يرسم [block] بإحداثيات محلية: الأصل عند ([x],[y])، ومقياس [s]، ومعكوساً أفقياً إن [flip]. */
    fun <T> at(x: Float, y: Float, s: Float = 1f, flip: Boolean = false, block: Pen.() -> T): T {
        val old = xf
        val p = map(Pt(x, y))
        xf = Xf(p.x, p.y, old.s * s, old.flip xor flip)
        try { return block() } finally { xf = old }
    }

    fun <T> named(name: String, block: Pen.() -> T): T {
        val old = group; group = name
        try { return block() } finally { group = old }
    }

    val scale get() = xf.s
    fun map(p: Pt) = Pt(xf.ox + (if (xf.flip) -p.x else p.x) * xf.s, xf.oy + p.y * xf.s)

    // ── رسم ──

    /** خط مفتوح أو مغلق بنقاط محلية؛ [wobble] ارتجاف اليد بوحدات الشبكة. يعيد النقاط على الشبكة. */
    fun line(local: List<Pt>, colour: Int = INK, closed: Boolean = false, wobble: Float = 0.5f, structural: Boolean = true, occlude: Boolean = false, smooth: Boolean = true): List<Pt> {
        if (local.size < 2) return emptyList()
        var pts = local.map { map(it) }
        if (smooth && pts.size >= 3) pts = catmull(pts, closed)
        pts = resample(pts, closed, 3.5f)
        if (wobble > 0f) pts = jitter(pts, closed, wobble * min(1.6f, max(0.5f, xf.s)))
        if (closed && pts.isNotEmpty()) pts = pts + pts.first()
        if (occlude && closed) occludeBy(pts)
        strokes.add(ArtStroke(pts, colour, structural, group))
        return pts
    }

    /** شكل مغلق يحجب ما خلفه، مع تلوين اختياري. */
    fun shape(local: List<Pt>, fill: Int? = null, colour: Int = INK, wobble: Float = 0.5f, smooth: Boolean = true, occlude: Boolean = true): List<Pt> {
        val pts = line(local, colour, closed = true, wobble = wobble, occlude = occlude, smooth = smooth)
        if (fill != null && pts.size > 3) fillInside(fill, pts)
        return pts
    }

    fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, fill: Int? = null, colour: Int = INK, rot: Float = 0f, wobble: Float = 0.5f, occlude: Boolean = true, n: Int = 0): List<Pt> =
        shape(ellipsePts(cx, cy, rx, ry, rot, n), fill, colour, wobble, smooth = false, occlude = occlude)

    /** تلوين داخل مضلع على الشبكة: يختار نقاطاً داخلية بعيدة عن الحافة. */
    fun fillInside(colour: Int, poly: List<Pt>, extra: List<Pt> = emptyList()) {
        val area = abs(polyArea(poly))
        if (area < 8f) return
        val c = interiorPoints(poly)
        fills.add(FillSeed(colour, extra.map { map(it) } + c, area * 1.6f + 60f, group, poly = poly))
    }

    /** بذرة تلوين بنقاط محلية وحد مساحة محلي (يُحوَّلان حسب المقياس الحالي). */
    fun seed(colour: Int, maxArea: Float, vararg local: Pt) {
        fills.add(FillSeed(colour, local.map { map(it) }, maxArea * xf.s * xf.s, group))
    }

    /** تلوين منطقة كبيرة (سماء، أرض) من نقاط محلية مرشحة، بلا حد للمساحة. */
    fun fillAt(colour: Int, vararg local: Pt) {
        fills.add(FillSeed(colour, local.map { map(it) }, Float.MAX_VALUE, group, spread = true))
    }

    // ── الحجب ──

    /** يقص كل الضربات السابقة عند المضلع [poly] ويحذف بذور التلوين التي تحته. */
    fun occludeBy(poly: List<Pt>) {
        if (poly.size < 4) return
        val box = bounds(poly)
        val out = ArrayList<ArtStroke>(strokes.size)
        for (s in strokes) {
            val sb = bounds(s.points)
            if (!overlap(box, sb)) { out.add(s); continue }
            for (piece in clip(s.points, poly)) if (piece.size >= 2 && length(piece) > 1.5f) out.add(s.copy(points = piece))
        }
        strokes.clear(); strokes.addAll(out)
        // البذرة التي تعرف شكلها تبقى حتى لو حُجبت كل نقاطها: يلوّن بها محلل الجيوب ما يظهر من شكلها
        val keep = fills.map { f -> f.copy(candidates = f.candidates.filter { !inside(it, poly) }) }.filter { it.candidates.isNotEmpty() || it.poly != null }
        fills.clear(); fills.addAll(keep)
    }

    // ── هندسة ──

    fun ellipsePts(cx: Float, cy: Float, rx: Float, ry: Float, rot: Float = 0f, n: Int = 0): List<Pt> {
        val k = if (n > 0) n else (12 + (rx + ry) * scale / 4f).toInt().coerceIn(14, 90)
        val cr = cos(rot); val sr = sin(rot)
        return List(k) { i ->
            val a = 2f * PI.toFloat() * i / k
            val x = rx * cos(a); val y = ry * sin(a)
            Pt(cx + x * cr - y * sr, cy + x * sr + y * cr)
        }
    }

    private fun jitter(p: List<Pt>, closed: Boolean, amp: Float): List<Pt> {
        if (p.size < 3) return p
        val f1 = 1 + rnd.nextInt(3); val f2 = 3 + rnd.nextInt(4)
        val ph1 = rnd.nextFloat() * 6.28f; val ph2 = rnd.nextFloat() * 6.28f
        val n = if (closed) p.size else p.size - 1
        return p.mapIndexed { i, q ->
            val t = i.toFloat() / max(1, n)
            val prev = p[if (i == 0) (if (closed) p.size - 1 else 0) else i - 1]
            val next = p[if (i == p.size - 1) (if (closed) 0 else i) else i + 1]
            val dx = next.x - prev.x; val dy = next.y - prev.y
            val l = hypot(dx, dy).takeIf { it > 1e-4f } ?: return@mapIndexed q
            // نهايات الخط المفتوح ثابتة حتى تلتقي بما يُفترض أن تلتقي به
            val endFade = if (closed) 1f else min(1f, min(t, 1f - t) * 8f)
            val o = amp * endFade * (0.7f * sin(2f * PI.toFloat() * f1 * t + ph1) + 0.3f * sin(2f * PI.toFloat() * f2 * t + ph2))
            Pt(q.x - dy / l * o, q.y + dx / l * o)
        }
    }

    companion object {
        const val INK = 0x161616   // خط الشخصيات أسود افتراضياً (المتطلبات §5)

        fun bez(a: Pt, b: Pt, c: Pt, d: Pt, n: Int = 16): List<Pt> = List(n + 1) { i ->
            val t = i.toFloat() / n; val u = 1 - t
            Pt(u * u * u * a.x + 3 * u * u * t * b.x + 3 * u * t * t * c.x + t * t * t * d.x,
                u * u * u * a.y + 3 * u * u * t * b.y + 3 * u * t * t * c.y + t * t * t * d.y)
        }

        fun quad(a: Pt, b: Pt, c: Pt, n: Int = 12): List<Pt> = List(n + 1) { i ->
            val t = i.toFloat() / n; val u = 1 - t
            Pt(u * u * a.x + 2 * u * t * b.x + t * t * c.x, u * u * a.y + 2 * u * t * b.y + t * t * c.y)
        }

        fun catmull(p: List<Pt>, closed: Boolean, steps: Int = 6): List<Pt> {
            val n = p.size
            val out = ArrayList<Pt>(n * steps)
            val last = if (closed) n else n - 1
            for (i in 0 until last) {
                val p0 = p[if (closed) (i - 1 + n) % n else max(0, i - 1)]
                val p1 = p[i]; val p2 = p[(i + 1) % n]
                val p3 = p[if (closed) (i + 2) % n else min(n - 1, i + 2)]
                for (s in 0 until steps) {
                    val t = s.toFloat() / steps; val t2 = t * t; val t3 = t2 * t
                    out.add(Pt(
                        0.5f * (2 * p1.x + (-p0.x + p2.x) * t + (2 * p0.x - 5 * p1.x + 4 * p2.x - p3.x) * t2 + (-p0.x + 3 * p1.x - 3 * p2.x + p3.x) * t3),
                        0.5f * (2 * p1.y + (-p0.y + p2.y) * t + (2 * p0.y - 5 * p1.y + 4 * p2.y - p3.y) * t2 + (-p0.y + 3 * p1.y - 3 * p2.y + p3.y) * t3),
                    ))
                }
            }
            if (!closed) out.add(p.last())
            return out
        }

        fun resample(p: List<Pt>, closed: Boolean, step: Float): List<Pt> {
            if (p.size < 2) return p
            val src = if (closed) p + p.first() else p
            val out = arrayListOf(src[0])
            var carry = 0f
            for (i in 1 until src.size) {
                val a = src[i - 1]; val b = src[i]
                val l = a.dist(b)
                if (l < 1e-5f) continue
                var d = step - carry
                while (d <= l) {
                    val t = d / l
                    out.add(Pt(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t))
                    d += step
                }
                carry = l - (d - step)
            }
            if (closed) { if (out.size > 1 && out.last().dist(out[0]) < step * 0.5f) out.removeAt(out.size - 1) }
            else if (out.last().dist(src.last()) > 0.3f) out.add(src.last())
            return out
        }

        fun length(p: List<Pt>): Float { var l = 0f; for (i in 1 until p.size) l += p[i - 1].dist(p[i]); return l }

        fun polyArea(p: List<Pt>): Float {
            var a = 0f
            for (i in p.indices) { val q = p[i]; val r = p[(i + 1) % p.size]; a += q.x * r.y - r.x * q.y }
            return a / 2f
        }

        fun inside(pt: Pt, poly: List<Pt>): Boolean {
            var c = false
            var j = poly.size - 1
            for (i in poly.indices) {
                val a = poly[i]; val b = poly[j]
                if ((a.y > pt.y) != (b.y > pt.y) && pt.x < (b.x - a.x) * (pt.y - a.y) / (b.y - a.y) + a.x) c = !c
                j = i
            }
            return c
        }

        data class Box(val x0: Float, val y0: Float, val x1: Float, val y1: Float)
        fun bounds(p: List<Pt>): Box {
            var x0 = Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var y1 = -Float.MAX_VALUE
            for (q in p) { x0 = min(x0, q.x); y0 = min(y0, q.y); x1 = max(x1, q.x); y1 = max(y1, q.y) }
            return Box(x0, y0, x1, y1)
        }
        fun overlap(a: Box, b: Box) = a.x0 <= b.x1 && b.x0 <= a.x1 && a.y0 <= b.y1 && b.y0 <= a.y1

        /** نقاط داخلية مرشحة للتلوين: المركز ثم نقاط على شبكة داخلية مرتبة حسب البعد عن الحافة. */
        fun interiorPoints(poly: List<Pt>): List<Pt> {
            val b = bounds(poly)
            val cands = ArrayList<Pair<Pt, Float>>()
            val steps = 11
            for (i in 1 until steps) for (j in 1 until steps) {
                val p = Pt(b.x0 + (b.x1 - b.x0) * i / steps, b.y0 + (b.y1 - b.y0) * j / steps)
                if (inside(p, poly)) cands.add(p to edgeDist(p, poly))
            }
            val cx = poly.map { it.x }.average().toFloat(); val cy = poly.map { it.y }.average().toFloat()
            val c = Pt(cx, cy)
            if (inside(c, poly)) cands.add(c to edgeDist(c, poly) + 0.01f)
            // الأبعد عن الحافة أولاً، لكن مع تنويع المكان حتى لا تتجمع كل النقاط في جزء داخلي واحد
            val sorted = cands.sortedByDescending { it.second }
            val picked = ArrayList<Pt>()
            val minGap = max(b.x1 - b.x0, b.y1 - b.y0) / 6f
            for ((q, _) in sorted) if (picked.none { hypot(it.x - q.x, it.y - q.y) < minGap }) picked.add(q)
            for ((q, _) in sorted) if (picked.size < 24 && q !in picked) picked.add(q)
            return picked.take(24)
        }

        fun edgeDist(p: Pt, poly: List<Pt>): Float {
            var d = Float.MAX_VALUE
            for (i in poly.indices) d = min(d, segDist(p, poly[i], poly[(i + 1) % poly.size]))
            return d
        }

        fun segDist(p: Pt, a: Pt, b: Pt): Float {
            val dx = b.x - a.x; val dy = b.y - a.y
            val l2 = dx * dx + dy * dy
            val t = if (l2 < 1e-6f) 0f else (((p.x - a.x) * dx + (p.y - a.y) * dy) / l2).coerceIn(0f, 1f)
            return hypot(p.x - a.x - t * dx, p.y - a.y - t * dy)
        }

        /** يقص خطاً مضلعاً: يبقي ما خارج [poly] ويقطع عند نقطة التقاطع الدقيقة. */
        fun clip(line: List<Pt>, poly: List<Pt>): List<List<Pt>> {
            val pieces = ArrayList<List<Pt>>()
            var cur = ArrayList<Pt>()
            var prevIn = inside(line[0], poly)
            if (!prevIn) cur.add(line[0])
            for (i in 1 until line.size) {
                val a = line[i - 1]; val b = line[i]
                val bIn = inside(b, poly)
                if (bIn != prevIn) {
                    val x = crossing(a, b, poly) ?: if (bIn) a else b
                    if (bIn) { cur.add(x); pieces.add(cur); cur = ArrayList() }
                    else { cur = arrayListOf(x) }
                }
                if (!bIn) cur.add(b)
                prevIn = bIn
            }
            if (cur.size >= 2) pieces.add(cur)
            return pieces
        }

        private fun crossing(a: Pt, b: Pt, poly: List<Pt>): Pt? {
            var best: Pt? = null; var bt = Float.MAX_VALUE
            for (i in poly.indices) {
                val c = poly[i]; val d = poly[(i + 1) % poly.size]
                val r = Pt(b.x - a.x, b.y - a.y); val s = Pt(d.x - c.x, d.y - c.y)
                val den = r.x * s.y - r.y * s.x
                if (abs(den) < 1e-8f) continue
                val t = ((c.x - a.x) * s.y - (c.y - a.y) * s.x) / den
                val u = ((c.x - a.x) * r.y - (c.y - a.y) * r.x) / den
                if (t in -1e-4f..1.0001f && u in -1e-4f..1.0001f && t < bt) { bt = t; best = Pt(a.x + r.x * t, a.y + r.y * t) }
            }
            return best
        }

        fun angle(a: Pt, b: Pt) = atan2(b.y - a.y, b.x - a.x)
        fun sqrtf(v: Float) = sqrt(v)
    }
}

/** تحويل ضربات المكتبة إلى ضربات الخطة التي يفهمها جسر الرسم. */
fun ArtStroke.toPlan(): PStroke = PStroke(colour, StrokeWeight.THICK, points.map { PPoint(it.x, it.y, if (structural) 1f else -1f) })
