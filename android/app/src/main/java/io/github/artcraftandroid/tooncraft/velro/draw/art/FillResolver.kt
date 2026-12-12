package io.github.artcraftandroid.tooncraft.velro.draw.art

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** تعبئة مؤكدة: لون ونقطة داخل منطقة مغلقة فعلاً، ومساحتها. */
data class ResolvedFill(val colour: Int, val at: Pt, val area: Int, val group: String)

/**
 * يتحقق من التلوين قبل تنفيذه: يرسم الخطوط على شبكة نقطية بسماكة أقل قليلاً من الفرشاة الحقيقية
 * (فإن كانت المنطقة مغلقة هنا فهي مغلقة في المحرك)، ثم لكل بذرة يختار أول نقطة مرشحة:
 * - ليست على خط،
 * - ومنطقتها لم تُلوَّن بلون آخر قبلها،
 * - ومساحتها ضمن الحد المتوقع (وإلا فهناك تسرب من فجوة، فتُترك بدل أن يغرق اللون اللوحة).
 */
private val DIRS = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)

class FillResolver(private val width: Float, private val height: Float, private val res: Float = 1f, private val lineRadius: Float = 1.6f) {
    private val w = ceil(width * res).toInt() + 1
    private val h = ceil(height * res).toInt() + 1
    private val ink = BooleanArray(w * h)
    private val region = IntArray(w * h) { -1 }
    private val regionArea = ArrayList<Int>()
    private val stack = IntArray(w * h)

    fun draw(strokes: List<ArtStroke>) {
        for (s in strokes) {
            val p = s.points
            if (p.size == 1) stamp(p[0].x * res, p[0].y * res)
            for (i in 1 until p.size) segment(p[i - 1], p[i])
        }
    }

    private fun segment(a: Pt, b: Pt) {
        val ax = a.x * res; val ay = a.y * res; val bx = b.x * res; val by = b.y * res
        val l = kotlin.math.hypot(bx - ax, by - ay)
        val n = max(1, ceil(l / 0.5f).toInt())
        for (i in 0..n) { val t = i.toFloat() / n; stamp(ax + (bx - ax) * t, ay + (by - ay) * t) }
    }

    private fun stamp(x: Float, y: Float) {
        val r = lineRadius * res
        val x0 = max(0, floor(x - r).toInt()); val x1 = min(w - 1, ceil(x + r).toInt())
        val y0 = max(0, floor(y - r).toInt()); val y1 = min(h - 1, ceil(y + r).toInt())
        for (yy in y0..y1) for (xx in x0..x1) {
            val dx = xx - x; val dy = yy - y
            if (dx * dx + dy * dy <= r * r) ink[yy * w + xx] = true
        }
    }

    /** رقم المنطقة عند النقطة (يُحسب مرة واحدة لكل منطقة) أو -1 إن كانت على خط أو خارج اللوحة. */
    fun regionAt(p: Pt): Int {
        val x = (p.x * res).toInt(); val y = (p.y * res).toInt()
        if (x !in 0 until w || y !in 0 until h) return -1
        val i = y * w + x
        if (ink[i]) return -1
        if (region[i] >= 0) return region[i]
        val id = regionArea.size
        var area = 0
        val stack = this.stack
        var top = 0
        stack[top++] = i; region[i] = id
        while (top > 0) {
            val c = stack[--top]; area++
            val cx = c % w; val cy = c / w
            if (cx > 0) push(c - 1, id, stack, top).also { top = it }
            if (cx < w - 1) push(c + 1, id, stack, top).also { top = it }
            if (cy > 0) push(c - w, id, stack, top).also { top = it }
            if (cy < h - 1) push(c + w, id, stack, top).also { top = it }
        }
        regionArea.add(area)
        return id
    }

    private fun push(c: Int, id: Int, stack: IntArray, top: Int): Int {
        if (ink[c] || region[c] >= 0) return top
        region[c] = id; stack[top] = c
        return top + 1
    }

    /** مساحة المنطقة بوحدات الشبكة المربعة. */
    fun areaOf(id: Int): Float = regionArea[id] / (res * res)

    private val claimed = HashMap<Int, Int>()
    private val spreadRegions = HashSet<Int>()

    /**
     * بذرة عادية تلوّن أول منطقة صالحة فقط. بذرة «منتشرة» (سماء، أرض، حزام) تلوّن كل منطقة صالحة تصلها
     * نقاطها، لأن الأشياء الأمامية قد تقسم الحزام الواحد إلى أجزاء.
     */
    fun resolve(seeds: List<FillSeed>): Pair<List<ResolvedFill>, Int> {
        val out = ArrayList<ResolvedFill>()
        var skipped = 0
        for (s in seeds) {
            var done = false
            for (c in s.candidates) {
                val id = regionAt(c)
                if (id < 0) continue
                val a = areaOf(id)
                if (a > s.maxArea || a < s.minArea) continue
                val prev = claimed[id]
                if (prev != null) { if (prev == s.colour) { done = true; if (!s.spread) break }; continue }
                claimed[id] = s.colour
                if (s.spread) spreadRegions.add(id)
                out.add(ResolvedFill(s.colour, c, a.toInt(), s.group))
                done = true
                if (!s.spread) break
            }
            if (!done) skipped++
        }
        return out to skipped
    }

    /**
     * جيوب بقيت بلا لون (سماء محصورة بين شجرة وبيت مثلاً): كل جيب أكبر من [minArea] يأخذ لون منطقة الخلفية
     * المجاورة له عبر الخط الأطول تماساً. لا يلمس مناطق الأشياء نفسها.
     */
    fun pockets(minArea: Float = 30f, group: String = "إكمال الخلفية", seeds: List<FillSeed> = emptyList()): List<ResolvedFill> {
        // ترقيم كل المناطق
        for (i in ink.indices) if (!ink[i] && region[i] < 0) regionAt(Pt((i % w) / res + 0.01f, (i / w) / res + 0.01f))
        val out = ArrayList<ResolvedFill>()
        // جولات: جيب محاط بجيوب أخرى (داخل حلقات الشعر المتداخلة) يأخذ لونه بعد أن يتلوّن جاره في الجولة السابقة
        for (round in 0 until 5) {
            val before = out.size
            val votes = HashMap<Int, HashMap<Int, Int>>()
            val anyVotes = HashMap<Int, HashMap<Int, Int>>()   // جار ملوَّن من أي نوع (للجيوب الصغيرة بين المباني مثلاً)
            val firstCell = HashMap<Int, Int>()
            val probe = (lineRadius * 2f * res + 3f).toInt()
            for (y in 1 until h - 1) for (x in 1 until w - 1) {
                val i = y * w + x
                val r = region[i]
                if (r < 0 || claimed.containsKey(r)) continue
                if (areaOf(r) < minArea) continue
                if (!firstCell.containsKey(r) && !ink[i - 1] && !ink[i + 1] && !ink[i - w] && !ink[i + w]) firstCell[r] = i
                // خلية حدودية: نعبر الخط باتجاه الجار
                for ((dx, dy) in DIRS) {
                    if (!ink[i + dy * w + dx]) continue
                    var k = 2
                    while (k <= probe) {
                        val xx = x + dx * k; val yy = y + dy * k
                        if (xx !in 0 until w || yy !in 0 until h) break
                        val j = yy * w + xx
                        if (!ink[j]) {
                            val nr = region[j]
                            if (nr >= 0 && nr in spreadRegions) { val m = votes.getOrPut(r) { HashMap() }; val c = claimed[nr]!!; m[c] = (m[c] ?: 0) + 1 }
                            else if (nr >= 0 && nr != r) claimed[nr]?.let { c -> val m = anyVotes.getOrPut(r) { HashMap() }; m[c] = (m[c] ?: 0) + 1 }
                            break
                        }
                        k++
                    }
                }
            }
            // جزء من شكل قسمته خطوط فوقه (خد الثعلب بين العين وحافة القناع): يأخذ لون أعلى شكل يحتويه
            val shaped = seeds.filter { it.poly != null && !it.spread }.map { it to Pen.bounds(it.poly!!) }
            if (round == 0) for ((r, cell) in firstCell) {
                if (claimed.containsKey(r)) continue
                val pt = Pt((cell % w) / res, (cell / w) / res)
                val a = areaOf(r)
                val owner = shaped.lastOrNull { (s, b) -> pt.x in b.x0..b.x1 && pt.y in b.y0..b.y1 && a <= s.maxArea * 1.5f && Pen.inside(pt, s.poly!!) }?.first ?: continue
                claimed[r] = owner.colour
                votes.remove(r); anyVotes.remove(r)
                out.add(ResolvedFill(owner.colour, pt, a.toInt(), owner.group))
            }
            // منطقة بلا جار من الخلفية الممتدة: تأخذ لون جارها الملوَّن الغالب إن كانت صغيرة نسبياً
            val limit = w * h * 0.05f
            for ((r, m) in anyVotes) if (r !in votes && areaOf(r) < limit) votes[r] = m
            for ((r, m) in votes) {
                val cell = firstCell[r] ?: continue
                val colour = m.maxByOrNull { it.value }?.key ?: continue
                claimed[r] = colour
                out.add(ResolvedFill(colour, Pt((cell % w) / res, (cell / w) / res), areaOf(r).toInt(), group))
            }
            if (out.size == before) break
        }
        return out
    }

    /** لون كل خلية بعد التلوين (للمعاينة والاختبار): -1 خط، 0 بلا لون، وإلا اللون. */
    fun paint(fills: List<ResolvedFill>): IntArray {
        val byRegion = HashMap<Int, Int>()
        for (f in fills) byRegion[regionAt(f.at)] = f.colour
        return IntArray(w * h) { i -> if (ink[i]) -1 else region[i].let { r -> if (r >= 0) byRegion[r] ?: 0 else 0 } }
    }

    val gridW get() = w
    val gridH get() = h
}
