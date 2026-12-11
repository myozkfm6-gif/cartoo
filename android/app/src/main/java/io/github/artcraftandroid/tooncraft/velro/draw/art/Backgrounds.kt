package io.github.artcraftandroid.tooncraft.velro.draw.art

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** نوع الخلفية. */
enum class Backdrop { MEADOW, MOUNTAINS, FOREST, SEA, CITY, VILLAGE, DESERT, SNOW, SPACE, CASTLE, PLAIN }

/**
 * ما تعرفه بقية المكتبة عن الخلفية المرسومة: خط الأرض الأمامي (لتقف عليه الشخصيات والأشياء)، والأفق،
 * ومكان الشمس، وقمة الجبل (للقلعة).
 */
class Stage(
    val w: Float, val h: Float, val pal: Palette, val time: TimeOfDay, val kind: Backdrop,
    val horizon: Float,
    val groundLine: (Float) -> Float,
    val peak: Pt? = null,
    val floating: Boolean = false,
) {
    /** عمق 0 (عند خط الأرض) إلى 1 (أسفل اللوحة) → الإحداثي الرأسي لقاعدة عنصر عند [x]. */
    fun baseAt(x: Float, depth: Float): Float {
        val g = groundLine(x)
        return g + (h - 8f - g) * depth.coerceIn(0f, 1f)
    }

    /** مقياس العنصر حسب بعده: البعيد أصغر. */
    fun scaleAt(y: Float): Float = if (floating) 1f else (0.45f + 0.75f * ((y - horizon) / max(1f, h - horizon)).coerceIn(0f, 1f))
}

/**
 * خلفيات بأسلوب الأنمي، كلها خطوط حقيقية ومناطق مغلقة قابلة للتلوين:
 * - السماء أحزمة متدرجة حدودها خطوط بلون الحزام نفسه (لا خطوط سوداء في البعيد).
 * - طبقات عمق: جبال بعيدة زرقاء فاتحة، جبال وسطى، تلال، أرض أمامية؛ كل طبقة تحجب ما خلفها.
 * - غيوم ركامية بظل سفلي، شمس بهالة أو قمر ونجوم، وتفاصيل أمامية (عشب، زهور، حصى).
 */
object Backgrounds {

    fun draw(p: Pen, kind: Backdrop, time: TimeOfDay): Stage {
        val pal = Palettes.of(if (kind == Backdrop.SPACE) TimeOfDay.NIGHT else time)
        val w = p.width; val h = p.height
        return when (kind) {
            Backdrop.SPACE -> space(p, pal, w, h)
            Backdrop.PLAIN -> plain(p, pal, w, h, time)
            else -> landscape(p, kind, pal, time, w, h)
        }
    }

    // ─────────────── المشهد الطبيعي العام ───────────────

    private fun landscape(p: Pen, kind: Backdrop, pal: Palette, time: TimeOfDay, w: Float, h: Float): Stage {
        val hz = when (kind) {
            Backdrop.SEA -> h * 0.52f
            Backdrop.CITY -> h * 0.62f
            Backdrop.MOUNTAINS, Backdrop.CASTLE, Backdrop.SNOW -> h * 0.6f
            else -> h * 0.56f
        }
        p.named("السماء") { sky(p, pal, w, hz - 40f) }
        p.named("السماء") { celestial(p, pal, time, w, hz) }
        p.named("الغيوم") { clouds(p, pal, w, hz, if (time == TimeOfDay.NIGHT) 2 else 4, if (time == TimeOfDay.SUNSET) w * 0.28f else w * 0.79f) }

        var peak: Pt? = null
        val ground: (Float) -> Float
        when (kind) {
            Backdrop.SEA -> {
                p.named("الجبال البعيدة") { farIsland(p, pal, w, hz) }
                ground = sea(p, pal, time, w, h, hz)
            }
            Backdrop.CITY -> {
                p.named("المدينة") { city(p, pal, time, w, hz) }
                ground = street(p, pal, w, h, hz)
            }
            Backdrop.DESERT -> {
                ground = p.named("الكثبان") { dunes(p, pal, w, h, hz) }
            }
            else -> {
                val tall = kind == Backdrop.MOUNTAINS || kind == Backdrop.CASTLE || kind == Backdrop.SNOW
                p.named("الجبال البعيدة") {
                    val r = ridge(p, w, hz, if (tall) 210f else 120f, 7, 0.55f)
                    strip(p, r, pal.farMountain, pal.farMountainLine, h)
                    if (tall || time != TimeOfDay.DAY) snowCaps(p, r, pal.snow, pal.farMountainLine, hz - (if (tall) 120f else 80f))
                }
                p.named("الجبال الوسطى") {
                    val r = ridge(p, w, hz + 10f, if (tall) 150f else 70f, 5, 0.45f)
                    strip(p, r, pal.midMountain, pal.midMountainLine, h)
                    if (kind == Backdrop.SNOW) snowCaps(p, r, pal.snow, pal.midMountainLine, hz - 60f)
                    if (kind == Backdrop.CASTLE) peak = r.minByOrNull { if (it.x in 300f..700f) it.y else Float.MAX_VALUE }
                }
                if (kind == Backdrop.FOREST || kind == Backdrop.VILLAGE || kind == Backdrop.MEADOW) p.named("الغابة البعيدة") {
                    treeLine(p, pal, w, h, hz + 18f, if (kind == Backdrop.FOREST) 34f else 22f)
                }
                p.named("التلال") {
                    val r = rolling(w, hz + 40f, 18f, p.rnd.nextFloat() * 6f)
                    strip(p, r, pal.hillFar, pal.hillLine, h)
                }
                val snow = kind == Backdrop.SNOW
                val gY = hz + 85f
                val groundRidge = rolling(w, gY, 14f, p.rnd.nextFloat() * 6f)
                p.named("الأرض") {
                    strip(p, groundRidge, if (snow) 0xF2F6FB else pal.ground, if (snow) 0xC6D3E6 else pal.groundLine, h)
                    if (kind == Backdrop.MEADOW || kind == Backdrop.VILLAGE) path(p, pal, w, h, groundRidge)
                }
                ground = interp(groundRidge)
                if (!snow) p.named("العشب والزهور") { meadowDetails(p, pal, w, h, ground) }
                else p.named("الثلج") { snowDetails(p, w, h, ground) }
            }
        }
        return Stage(w, h, pal, time, kind, hz, ground, peak)
    }

    // ─────────────── السماء ───────────────

    private fun sky(p: Pen, pal: Palette, w: Float, bottom: Float) {
        val n = pal.sky.size
        // الأحزمة تزداد سماكة نحو الأعلى كما في السماء الحقيقية
        val ys = List(n - 1) { i -> val t = (i + 1f) / n; bottom * (0.18f + 0.82f * (t * t * 0.4f + t * 0.6f)) }
        val ph = p.rnd.nextFloat() * 6f
        for ((i, y) in ys.withIndex()) {
            val pts = List(14) { k -> val x = -20f + (w + 40f) * k / 13f; Pt(x, y + 6f * sin(x / 160f + ph + i)) }
            p.line(pts, colour = pal.sky[i + 1], wobble = 0.3f)
        }
        val tops = listOf(0f) + ys
        for (i in 0 until n) {
            val y0 = tops[i]; val y1 = if (i < n - 1) ys[i] else bottom + 60f
            val mid = (y0 + y1) / 2f
            p.fillAt(pal.sky[i], *Array(9) { k -> Pt(60f + (w - 120f) * k / 8f, mid) })
        }
    }

    private fun celestial(p: Pen, pal: Palette, time: TimeOfDay, w: Float, hz: Float) {
        when (time) {
            TimeOfDay.DAY -> {
                val c = Pt(w * 0.8f, hz * 0.28f)
                p.ellipse(c.x, c.y, 58f, 58f, fill = pal.sunGlow, colour = pal.sunGlow, wobble = 0f)
                p.ellipse(c.x, c.y, 40f, 40f, fill = pal.sun, colour = Palettes.shade(pal.sun, 0.93f), wobble = 0.2f)
            }
            TimeOfDay.SUNSET -> {
                val c = Pt(w * 0.28f, hz - 30f)
                p.ellipse(c.x, c.y, 92f, 92f, fill = pal.sunGlow, colour = pal.sunGlow, wobble = 0f)
                p.ellipse(c.x, c.y, 64f, 64f, fill = pal.sun, colour = Palettes.shade(pal.sun, 0.95f), wobble = 0.2f)
            }
            TimeOfDay.NIGHT -> {
                stars(p, pal, w, hz - 60f, 34)
                val c = Pt(w * 0.78f, hz * 0.26f)
                p.ellipse(c.x, c.y, 64f, 64f, fill = Palettes.mix(pal.sky[1], pal.sun, 0.35f), colour = Palettes.mix(pal.sky[1], pal.sun, 0.45f), wobble = 0f)
                p.ellipse(c.x, c.y, 42f, 42f, fill = pal.sun, colour = Palettes.shade(pal.sun, 0.9f), wobble = 0.2f)
                // فوهات القمر
                p.ellipse(c.x - 12f, c.y - 8f, 9f, 7f, fill = Palettes.shade(pal.sun, 0.9f), colour = Palettes.shade(pal.sun, 0.86f), wobble = 0.1f)
                p.ellipse(c.x + 13f, c.y + 12f, 6f, 5f, fill = Palettes.shade(pal.sun, 0.9f), colour = Palettes.shade(pal.sun, 0.86f), wobble = 0.1f)
            }
        }
    }

    fun stars(p: Pen, pal: Palette, w: Float, maxY: Float, n: Int) {
        repeat(n) {
            val x = 20f + p.rnd.nextFloat() * (w - 40f)
            val y = 14f + p.rnd.nextFloat() * (maxY - 14f)
            val r = 3.5f + p.rnd.nextFloat() * 4.5f
            if (r > 6.5f) sparkle(p, x, y, r * 1.4f, pal.star)
            else p.ellipse(x, y, r, r, fill = pal.star, colour = pal.star, wobble = 0f, n = 10)
        }
    }

    /** نجمة لامعة بأربعة رؤوس. */
    fun sparkle(p: Pen, x: Float, y: Float, r: Float, colour: Int) {
        val pts = List(8) { i -> val a = PI.toFloat() / 4f * i - PI.toFloat() / 2f; val rr = if (i % 2 == 0) r else r * 0.32f; Pt(x + rr * cos(a), y + rr * sin(a)) }
        p.shape(pts, fill = colour, colour = colour, wobble = 0f, smooth = false)
    }

    // ─────────────── الغيوم ───────────────

    private fun clouds(p: Pen, pal: Palette, w: Float, hz: Float, n: Int, sunX: Float) {
        // الغيوم لا تغطي الشمس أو القمر: نوزعها على المساحة الخالية فقط
        val slots = (0 until n).map { i -> (i + 0.5f) / n }.shuffled(p.rnd)
        for (t in slots) {
            val cw = 110f + p.rnd.nextFloat() * 120f
            var x = 40f + t * (w - 80f) + (p.rnd.nextFloat() - 0.5f) * 60f
            val keep = cw / 2f + 80f
            if (abs(x - sunX) < keep) x = if (sunX + keep + cw / 2f < w + 40f && x >= sunX) sunX + keep else sunX - keep
            if (x < -cw / 3f || x > w + cw / 3f) continue
            val y = 50f + p.rnd.nextFloat() * (hz * 0.42f)
            cloud(p, x, y, cw, cw * (0.42f + p.rnd.nextFloat() * 0.12f), pal.cloud, pal.cloudShade)
        }
    }

    /** غيمة ركامية: حافة متموجة (اتحاد دوائر)، قاعدة شبه مسطحة، وظل سفلي بخط داخلي. */
    fun cloud(p: Pen, cx: Float, cy: Float, cw: Float, ch: Float, fill: Int, shadeCol: Int) {
        val k = 5 + p.rnd.nextInt(3)
        val circles = List(k) { i ->
            val t = i.toFloat() / (k - 1)
            val bump = sin(PI.toFloat() * t)
            Triple(cx - cw / 2f + cw * t, cy - ch * 0.25f * bump, ch * (0.3f + 0.42f * bump) * (0.85f + 0.3f * p.rnd.nextFloat()))
        }
        val bottom = cy + ch * 0.28f
        val outline = List(72) { i ->
            val a = 2f * PI.toFloat() * i / 72
            val dx = cos(a); val dy = sin(a)
            var r = 0f
            for ((x, y, rr) in circles) {
                val ox = cx - x; val oy = cy - y
                val b = ox * dx + oy * dy
                val c = ox * ox + oy * oy - rr * rr
                val disc = b * b - c
                if (disc >= 0f) r = max(r, -b + kotlin.math.sqrt(disc))
            }
            if (r <= 0f) r = ch * 0.2f
            Pt(cx + dx * r, min(cy + dy * r, bottom))
        }
        p.shape(outline, fill = null, colour = shadeCol, wobble = 0f, smooth = false)
        // خط الظل: منحنى يقطع الغيمة من اليسار إلى اليمين قرب الأسفل، طرفاه على الحافة بالضبط
        val sy = cy + ch * 0.06f
        val left = outline.filter { abs(it.y - sy) < 7f && it.x < cx }.minByOrNull { it.x }
        val right = outline.filter { abs(it.y - sy) < 7f && it.x > cx }.maxByOrNull { it.x }
        if (left != null && right != null) {
            p.line(Pen.bez(left, Pt(left.x + cw * 0.25f, sy + ch * 0.12f), Pt(right.x - cw * 0.25f, sy - ch * 0.02f), right, 18), colour = shadeCol, wobble = 0f, smooth = false)
            p.seed(shadeCol, cw * ch, Pt(cx, (sy + bottom) / 2f + 2f), Pt(cx - cw * 0.2f, bottom - 5f), Pt(cx + cw * 0.2f, bottom - 5f))
            p.seed(fill, cw * ch * 1.2f, Pt(cx, cy - ch * 0.25f), Pt(cx - cw * 0.2f, cy - ch * 0.1f), Pt(cx + cw * 0.2f, cy - ch * 0.1f))
        } else p.seed(fill, cw * ch * 1.3f, Pt(cx, cy))
    }

    // ─────────────── طبقات العمق ───────────────

    /** خط قمم جبلية متعرجة من خارج اليسار إلى خارج اليمين. */
    fun ridge(p: Pen, w: Float, base: Float, amp: Float, peaks: Int, sharp: Float): List<Pt> {
        val n = 64
        val hs = List(peaks) { Triple(-60f + (w + 120f) * (it + p.rnd.nextFloat() * 0.6f + 0.2f) / peaks, amp * (0.55f + 0.45f * p.rnd.nextFloat()), (w / peaks) * (0.45f + 0.3f * p.rnd.nextFloat())) }
        return List(n + 1) { i ->
            val x = -25f + (w + 50f) * i / n
            var y = 0f
            for ((px, ph, pw) in hs) {
                val d = abs(x - px) / pw
                if (d < 1f) y = max(y, ph * (1f - d).let { it * (sharp + (1 - sharp) * it) })
            }
            Pt(x, base - y - 4f * sin(x / 23f))
        }
    }

    /** خط تلال ناعم متموج. */
    fun rolling(w: Float, base: Float, amp: Float, phase: Float): List<Pt> = List(33) { i ->
        val x = -25f + (w + 50f) * i / 32
        Pt(x, base - amp * (0.6f * sin(x / 170f + phase) + 0.4f * sin(x / 71f + phase * 2f)))
    }

    fun interp(r: List<Pt>): (Float) -> Float = { x ->
        val i = r.indexOfFirst { it.x >= x }
        when {
            i <= 0 -> r.first().y
            else -> { val a = r[i - 1]; val b = r[i]; a.y + (b.y - a.y) * ((x - a.x) / (b.x - a.x).coerceAtLeast(1e-3f)) }
        }
    }

    /** طبقة عمق: يحجب ما خلفها حتى أسفل اللوحة، ويرسم حافتها العليا ويلونها. */
    fun strip(p: Pen, ridge: List<Pt>, fill: Int, line: Int, h: Float) {
        val poly = ridge + listOf(Pt(ridge.last().x, h + 40f), Pt(ridge.first().x, h + 40f))
        p.occludeBy(Pen.resample(poly, true, 4f))
        p.line(ridge, colour = line, wobble = 0.4f, smooth = true)
        p.fillAt(fill, *ridge.flatMap { listOf(Pt(it.x, it.y + 12f), Pt(it.x, it.y + 26f)) }.filter { it.x in 10f..(p.width - 10f) }.toTypedArray())
    }

    private fun snowCaps(p: Pen, r: List<Pt>, snow: Int, line: Int, above: Float) {
        // لكل قمة أعلى من الحد: خط ثلج متعرج يصل جانبيها
        var i = 1
        while (i < r.size - 1) {
            if (r[i].y < above && r[i].y <= r[i - 1].y && r[i].y <= r[i + 1].y) {
                var a = i; var b = i
                while (a > 0 && r[a].y < r[i].y + 38f) a--
                while (b < r.size - 1 && r[b].y < r[i].y + 38f) b++
                val L = r[a]; val R = r[b]
                if (R.x - L.x > 20f) {
                    val zig = ArrayList<Pt>()
                    val k = 6
                    for (j in 0..k) {
                        val t = j.toFloat() / k
                        val x = L.x + (R.x - L.x) * t
                        val y = L.y + (R.y - L.y) * t + (if (j % 2 == 1) 9f else 0f)
                        zig.add(Pt(x, y))
                    }
                    p.line(zig, colour = line, wobble = 0f, smooth = false)
                    p.fills.add(FillSeed(snow, listOf(Pt(r[i].x, r[i].y + 9f), Pt(r[i].x, r[i].y + 14f)), (R.x - L.x) * 50f, p.group))
                }
                i = b
            }
            i++
        }
    }

    private fun treeLine(p: Pen, pal: Palette, w: Float, h: Float, base: Float, size: Float) {
        val pts = ArrayList<Pt>()
        var x = -30f
        while (x < w + 30f) {
            val r = size * (0.6f + 0.6f * p.rnd.nextFloat())
            for (k in 0..6) { val a = PI.toFloat() * k / 6; pts.add(Pt(x + r - r * cos(a), base - r * 0.9f * sin(a) + 6f * sin(x / 37f))) }
            x += r * 2f * 0.92f
        }
        strip(p, pts, pal.leafShade, Palettes.shade(pal.leafShade, 0.85f), h)
    }

    private fun path(p: Pen, pal: Palette, w: Float, h: Float, ground: List<Pt>) {
        val g = interp(ground)
        val tipX = w * (0.42f + p.rnd.nextFloat() * 0.16f)
        val tip = Pt(tipX, g(tipX) + 1f)
        val left = Pen.bez(tip, Pt(tipX - 20f, tip.y + 60f), Pt(w * 0.2f, h - 80f), Pt(w * 0.12f, h + 30f), 20)
        val right = Pen.bez(tip, Pt(tipX + 14f, tip.y + 60f), Pt(w * 0.62f, h - 70f), Pt(w * 0.55f, h + 30f), 20)
        val poly = left + right.reversed()
        p.occludeBy(Pen.resample(poly, true, 4f))
        p.line(left, colour = Palettes.shade(pal.path, 0.75f), wobble = 0.3f, smooth = false)
        p.line(right, colour = Palettes.shade(pal.path, 0.75f), wobble = 0.3f, smooth = false)
        p.fills.add(FillSeed(pal.path, listOf(Pt(w * 0.36f, h - 20f), Pt(w * 0.4f, h - 60f), Pt(tipX, tip.y + 30f)), Float.MAX_VALUE, p.group))
    }

    private fun meadowDetails(p: Pen, pal: Palette, w: Float, h: Float, ground: (Float) -> Float) {
        // خصل عشب (زخرفة) وزهور صغيرة ملونة وحصى
        repeat(26) {
            val x = 15f + p.rnd.nextFloat() * (w - 30f)
            val g = ground(x)
            val y = g + 18f + p.rnd.nextFloat() * (h - g - 26f)
            val s = 0.6f + 0.8f * (y - g) / (h - g)
            grass(p, x, y, 10f * s, pal.grassDark)
        }
        val flowerCols = listOf(0xF6F1E7, 0xF7D046, 0xF29BB5, 0xE86A5A, 0xB99BE6)
        repeat(9) {
            val x = 20f + p.rnd.nextFloat() * (w - 40f)
            val g = ground(x)
            val y = g + 25f + p.rnd.nextFloat() * (h - g - 35f)
            val s = 0.55f + 0.7f * (y - g) / (h - g)
            Props.flower(p, x, y, 7f * s, flowerCols[p.rnd.nextInt(flowerCols.size)], small = true)
        }
    }

    private fun snowDetails(p: Pen, w: Float, h: Float, ground: (Float) -> Float) {
        repeat(10) {
            val x = 20f + p.rnd.nextFloat() * (w - 40f)
            val g = ground(x)
            val y = g + 20f + p.rnd.nextFloat() * (h - g - 30f)
            val len = 30f + 40f * p.rnd.nextFloat()
            p.line(listOf(Pt(x, y), Pt(x + len * 0.5f, y - 3f), Pt(x + len, y)), colour = 0xC6D3E6, wobble = 0.2f, structural = false)
        }
    }

    fun grass(p: Pen, x: Float, y: Float, s: Float, col: Int) {
        p.line(listOf(Pt(x - s * 0.6f, y - s * 1.1f), Pt(x - s * 0.15f, y - s * 0.3f), Pt(x, y)), colour = col, wobble = 0f, structural = false)
        p.line(listOf(Pt(x + s * 0.1f, y - s * 1.5f), Pt(x + s * 0.05f, y - s * 0.5f), Pt(x, y)), colour = col, wobble = 0f, structural = false)
        p.line(listOf(Pt(x + s * 0.7f, y - s * 1.0f), Pt(x + s * 0.25f, y - s * 0.3f), Pt(x, y)), colour = col, wobble = 0f, structural = false)
    }

    // ─────────────── البحر ───────────────

    private fun farIsland(p: Pen, pal: Palette, w: Float, hz: Float) {
        val x0 = w * (0.05f + p.rnd.nextFloat() * 0.25f)
        val pts = List(16) { i -> val t = i / 15f; Pt(x0 + 260f * t, hz - 55f * sin(PI.toFloat() * t).let { it * (0.7f + 0.3f * sin(t * 9f)) }) }
        val poly = pts + listOf(Pt(x0 + 260f, hz + 2f), Pt(x0, hz + 2f))
        p.occludeBy(Pen.resample(poly, true, 4f))
        p.line(pts, colour = pal.farMountainLine, wobble = 0.3f)
        p.fills.add(FillSeed(pal.farMountain, listOf(Pt(x0 + 130f, hz - 20f), Pt(x0 + 100f, hz - 10f)), 260f * 60f, p.group))
    }

    private fun sea(p: Pen, pal: Palette, time: TimeOfDay, w: Float, h: Float, hz: Float): (Float) -> Float {
        // الماء: من الأفق إلى خط الشاطئ
        val horizonLine = listOf(Pt(-25f, hz), Pt(w + 25f, hz))
        p.occludeBy(listOf(Pt(-25f, hz), Pt(w + 25f, hz), Pt(w + 25f, h + 40f), Pt(-25f, h + 40f)))
        p.line(horizonLine, colour = pal.waterLine, wobble = 0f, smooth = false)
        p.fillAt(pal.water, Pt(w * 0.1f, hz + 12f), Pt(w * 0.5f, hz + 12f), Pt(w * 0.9f, hz + 12f))
        // موجات وانعكاس الشمس (زخرفة لا تغلق مناطق)
        repeat(16) {
            val y = hz + 12f + p.rnd.nextFloat() * (h * 0.22f)
            val x = p.rnd.nextFloat() * w
            val len = 14f + 30f * (y - hz) / h * 3f
            p.line(listOf(Pt(x, y), Pt(x + len / 2f, y - 2.5f), Pt(x + len, y)), colour = pal.waterLight, wobble = 0f, structural = false)
        }
        val sunX = if (time == TimeOfDay.SUNSET) w * 0.28f else w * 0.78f
        if (time != TimeOfDay.DAY) repeat(6) { i ->
            val y = hz + 10f + i * 11f; val len = 70f - i * 8f
            p.line(listOf(Pt(sunX - len / 2f, y), Pt(sunX + len / 2f, y)), colour = pal.sunGlow, wobble = 0.2f, structural = false)
        }
        // الشاطئ
        val shore = List(25) { i -> val x = -25f + (w + 50f) * i / 24; Pt(x, h * 0.78f - 22f * sin(x / 140f) - 10f * sin(x / 53f)) }
        p.occludeBy(Pen.resample(shore + listOf(Pt(w + 25f, h + 40f), Pt(-25f, h + 40f)), true, 4f))
        p.line(shore, colour = pal.sandShade, wobble = 0.3f)
        // زبد الموج على الشاطئ
        val foam = shore.map { Pt(it.x, it.y - 9f) }
        p.line(foam, colour = 0xF4FAFC, wobble = 0.6f, structural = false)
        p.fillAt(pal.sand, Pt(w * 0.15f, h - 20f), Pt(w * 0.5f, h - 20f), Pt(w * 0.85f, h - 20f))
        return interp(shore.map { Pt(it.x, it.y + 6f) })
    }

    // ─────────────── المدينة ───────────────

    private fun city(p: Pen, pal: Palette, time: TimeOfDay, w: Float, hz: Float) {
        for (layer in 0..1) {
            var x = -20f + layer * 25f
            val tint = pal.city[layer * 2]
            val line = Palettes.shade(tint, 0.85f)
            while (x < w + 10f) {
                val bw = 50f + p.rnd.nextFloat() * 70f
                val bh = (if (layer == 0) 120f else 80f) + p.rnd.nextFloat() * (if (layer == 0) 170f else 120f)
                val top = hz - bh
                p.shape(listOf(Pt(x, hz + 30f), Pt(x, top), Pt(x + bw, top), Pt(x + bw, hz + 30f)), fill = tint, colour = line, wobble = 0f, smooth = false)
                if (layer == 1) {
                    val cols = ((bw - 12f) / 16f).toInt().coerceAtLeast(1)
                    val rows = ((bh - 20f) / 22f).toInt().coerceAtMost(8)
                    for (r in 0 until rows) for (c in 0 until cols) {
                        val lit = time == TimeOfDay.NIGHT && p.rnd.nextFloat() < 0.55f
                        val wx = x + 9f + c * 16f; val wy = top + 12f + r * 22f
                        p.shape(listOf(Pt(wx, wy), Pt(wx + 8f, wy), Pt(wx + 8f, wy + 12f), Pt(wx, wy + 12f)),
                            fill = if (lit) pal.window else Palettes.shade(tint, 0.8f), colour = line, wobble = 0f, smooth = false)
                    }
                }
                x += bw + (if (layer == 0) -10f else 6f) + p.rnd.nextFloat() * 10f
            }
        }
    }

    private fun street(p: Pen, pal: Palette, w: Float, h: Float, hz: Float): (Float) -> Float {
        val sidewalk = hz + 30f
        p.occludeBy(listOf(Pt(-25f, sidewalk), Pt(w + 25f, sidewalk), Pt(w + 25f, h + 40f), Pt(-25f, h + 40f)))
        p.line(listOf(Pt(-25f, sidewalk), Pt(w + 25f, sidewalk)), colour = Pen.INK, wobble = 0.3f)
        val road = sidewalk + (h - sidewalk) * 0.45f
        p.line(listOf(Pt(-25f, road), Pt(w + 25f, road)), colour = Pen.INK, wobble = 0.3f)
        p.fillAt(Palettes.mix(pal.path, 0x9A9AA6, 0.5f), Pt(w * 0.2f, sidewalk + 15f), Pt(w * 0.7f, sidewalk + 15f))
        p.fillAt(Palettes.shade(0x6E7280, pal.skinShade), Pt(w * 0.2f, h - 15f), Pt(w * 0.7f, h - 15f))
        var x = 30f
        while (x < w) { p.line(listOf(Pt(x, (road + h) / 2f + 10f), Pt(x + 50f, (road + h) / 2f + 10f)), colour = 0xF2E6B0, wobble = 0f, structural = false); x += 110f }
        return { sidewalk + 4f }
    }

    // ─────────────── الصحراء ───────────────

    private fun dunes(p: Pen, pal: Palette, w: Float, h: Float, hz: Float): (Float) -> Float {
        if (p.rnd.nextBoolean()) Props.pyramid(p, w * 0.68f, hz + 6f, 1f, pal)
        var last: List<Pt> = emptyList()
        for (k in 0..2) {
            val base = hz + 8f + k * 46f
            val r = rolling(w, base, 22f - k * 4f, p.rnd.nextFloat() * 6f)
            strip(p, r, Palettes.mix(pal.sand, pal.sandShade, 0.5f - k * 0.25f), pal.sandShade, h)
            last = r
        }
        return interp(last)
    }

    // ─────────────── الفضاء وخلفية بسيطة ───────────────

    private fun space(p: Pen, pal: Palette, w: Float, h: Float): Stage {
        p.named("الفضاء") {
            val tones = listOf(0x0B1026, 0x141A3C, 0x1E2452)
            val ys = listOf(h * 0.33f, h * 0.68f)
            for ((i, y) in ys.withIndex()) p.line(List(12) { k -> val x = -20f + (w + 40f) * k / 11; Pt(x, y + 18f * sin(x / 120f + i * 2f)) }, colour = tones[i + 1], wobble = 0.2f)
            p.fillAt(tones[0], Pt(w / 2f, 20f), Pt(80f, 20f)); p.fillAt(tones[1], Pt(w / 2f, h / 2f), Pt(80f, h / 2f)); p.fillAt(tones[2], Pt(w / 2f, h - 15f), Pt(80f, h - 15f))
            stars(p, pal, w, h - 20f, 60)
            Props.planet(p, w * 0.2f, h * 0.3f, 52f, 0xE59A5C, ring = true)
            Props.planet(p, w * 0.86f, h * 0.7f, 34f, 0x7FB6E8, ring = false)
        }
        return Stage(w, h, pal, TimeOfDay.NIGHT, Backdrop.SPACE, h * 0.5f, { h * 0.62f }, floating = true)
    }

    private fun plain(p: Pen, pal: Palette, w: Float, h: Float, time: TimeOfDay): Stage {
        p.named("الخلفية") {
            val floor = h * 0.72f
            p.line(listOf(Pt(-25f, floor), Pt(w + 25f, floor)), colour = Palettes.shade(pal.sky[3], 0.85f), wobble = 0.3f)
            p.fillAt(Palettes.mix(pal.sky[4], 0xFFFFFF, 0.4f), Pt(w / 2f, 30f), Pt(60f, 30f))
            p.fillAt(Palettes.mix(pal.ground, 0xFFFFFF, 0.35f), Pt(w / 2f, h - 15f), Pt(60f, h - 15f))
        }
        return Stage(w, h, pal, time, Backdrop.PLAIN, h * 0.72f, { h * 0.72f })
    }
}
