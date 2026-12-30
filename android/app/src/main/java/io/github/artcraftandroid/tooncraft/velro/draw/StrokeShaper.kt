package io.github.artcraftandroid.tooncraft.velro.draw

import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** نقطة جاهزة للمحرك: بكسلات اللوحة وضغط القلم 0..1. */
data class InkPoint(val x: Float, val y: Float, val pressure: Float)

/**
 * يحوّل نقاط الخطة (شبكة 1000) إلى ضربة قلم طبيعية بكسلات اللوحة: منحنى ناعم يمر بكل النقاط
 * (Catmull-Rom مركزي)، عينات متقاربة بانتظام، وضغط يبدأ خفيفاً ويشتد ثم يخف في النهاية كما تفعل يد
 * الرسام. لا يعتمد على أندرويد.
 */
class StrokeShaper(
    /** بكسلات اللوحة لكل وحدة شبكة، وإزاحة الشبكة على اللوحة. */
    private val scale: Float,
    private val offsetX: Float = 0f,
    private val offsetY: Float = 0f,
    /** المسافة بين عينتين بالبكسل. */
    private val spacing: Float = 2.5f,
) {
    fun toCanvas(x: Float, y: Float): Pair<Float, Float> = (offsetX + x * scale) to (offsetY + y * scale)

    fun shape(points: List<PPoint>, weight: StrokeWeight): List<InkPoint> {
        if (points.isEmpty()) return emptyList()
        val c = dedupe(points.map { val (x, y) = toCanvas(it.x, it.y); Triple(x, y, it.p) })
        if (c.size == 1) {
            val (x, y, _) = c[0]
            return listOf(InkPoint(x, y, base(weight)))
        }
        val closed = c.size > 3 && hypot(c.first().first - c.last().first, c.first().second - c.last().second) < spacing * 2
        val dense = spline(c, closed)
        val total = length(dense)
        var run = 0f
        return dense.mapIndexed { i, (x, y, given) ->
            if (i > 0) run += hypot(x - dense[i - 1].first, y - dense[i - 1].second)
            val t = if (total > 0f) run / total else 0f
            val p = if (given >= 0f) given else base(weight) * taper(t, closed, total)
            InkPoint(x, y, p.coerceIn(0.05f, 1f))
        }
    }

    private fun base(weight: StrokeWeight) = when (weight) {
        StrokeWeight.THIN -> 0.55f
        StrokeWeight.NORMAL -> 0.75f
        StrokeWeight.THICK -> 0.92f
    }

    /** ضغط على طول الضربة: دخول وخروج ناعمان (أقصر في الضربات القصيرة)، وثابت في الأشكال المغلقة. */
    private fun taper(t: Float, closed: Boolean, total: Float): Float {
        if (closed) return 0.9f + 0.1f * sin(PI.toFloat() * t)
        val ends = if (total < 60f) 0.35f else 0.18f
        val rise = min(1f, t / ends)
        val fall = min(1f, (1f - t) / ends)
        val e = min(rise, fall)
        return 0.3f + 0.7f * (e * e * (3f - 2f * e))
    }

    private fun dedupe(p: List<Triple<Float, Float, Float>>): List<Triple<Float, Float, Float>> {
        val out = ArrayList<Triple<Float, Float, Float>>(p.size)
        for (q in p) {
            val last = out.lastOrNull()
            if (last == null || hypot(q.first - last.first, q.second - last.second) > 0.3f) out.add(q)
        }
        return out
    }

    private fun length(p: List<Triple<Float, Float, Float>>): Float {
        var l = 0f
        for (i in 1 until p.size) l += hypot(p[i].first - p[i - 1].first, p[i].second - p[i - 1].second)
        return l
    }

    private fun spline(p: List<Triple<Float, Float, Float>>, closed: Boolean): List<Triple<Float, Float, Float>> {
        val n = p.size
        fun at(i: Int) = if (closed) p[((i % (n - 1)) + (n - 1)) % (n - 1)] else p[max(0, min(n - 1, i))]
        val out = ArrayList<Triple<Float, Float, Float>>()
        for (i in 0 until n - 1) {
            val p0 = at(i - 1); val p1 = p[i]; val p2 = p[i + 1]; val p3 = at(i + 2)
            val seg = hypot(p2.first - p1.first, p2.second - p1.second)
            val steps = (seg / spacing).toInt().coerceIn(1, 400)
            for (s in 0 until steps) {
                val t = s.toFloat() / steps
                val t2 = t * t; val t3 = t2 * t
                fun cr(a: Float, b: Float, c: Float, d: Float) =
                    0.5f * ((2 * b) + (-a + c) * t + (2 * a - 5 * b + 4 * c - d) * t2 + (-a + 3 * b - 3 * c + d) * t3)
                val pr = if (p1.third >= 0f && p2.third >= 0f) p1.third + (p2.third - p1.third) * t else -1f
                out.add(Triple(cr(p0.first, p1.first, p2.first, p3.first), cr(p0.second, p1.second, p2.second, p3.second), pr))
            }
        }
        out.add(p.last())
        return out
    }
}
