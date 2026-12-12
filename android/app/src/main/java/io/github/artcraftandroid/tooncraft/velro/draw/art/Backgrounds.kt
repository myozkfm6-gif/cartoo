package io.github.artcraftandroid.tooncraft.velro.draw.art

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** نوع الخلفية. */
enum class Backdrop { MEADOW, MOUNTAINS, FOREST, SEA, CITY, VILLAGE, DESERT, SNOW, SPACE, CASTLE, PLAIN, ROOM, RIVER, UNDERWATER, LAKE }

/** الطقس: صافٍ، أو مطر، أو ثلج يتساقط (يُرسم فوق كل شيء). */
enum class Weather { CLEAR, RAIN, SNOWFALL }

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

    /** [onPeak]: يُرسم على قمة الجبال الوسطى قبل التلال (القلعة)، فتحجب التلال قاعدته. */
    fun draw(p: Pen, kind: Backdrop, time: TimeOfDay, onPeak: ((Pen, Pt, Palette) -> Unit)? = null, weather: Weather = Weather.CLEAR, paper: Int? = null): Stage {
        val base = Palettes.of(if (kind == Backdrop.SPACE) TimeOfDay.NIGHT else time)
        val pal = if (weather == Weather.RAIN) overcast(base) else base
        val w = p.width; val h = p.height
        return when (kind) {
            Backdrop.SPACE -> space(p, pal, w, h)
            Backdrop.PLAIN -> plain(p, pal, w, h, time, paper)
            Backdrop.ROOM -> room(p, pal, w, h, time)
            Backdrop.UNDERWATER -> underwater(p, pal, w, h, time)
            else -> landscape(p, kind, pal, time, w, h, onPeak, weather)
        }
    }

    /** سماء غائمة للمطر: ألوان السماء والغيوم تميل إلى الرمادي. */
    fun overcast(pal: Palette): Palette = pal.copy(
        sky = pal.sky.map { Palettes.mix(it, 0x8E9AAA, 0.55f) },
        cloud = Palettes.mix(pal.cloud, 0xB9C2CE, 0.6f), cloudShade = Palettes.mix(pal.cloudShade, 0x8893A2, 0.6f),
    )

    // ─────────────── المشهد الطبيعي العام ───────────────

    private fun landscape(p: Pen, kind: Backdrop, pal: Palette, time: TimeOfDay, w: Float, h: Float, onPeak: ((Pen, Pt, Palette) -> Unit)? = null, weather: Weather = Weather.CLEAR): Stage {
        val hz = when (kind) {
            Backdrop.SEA -> h * 0.52f
            Backdrop.CITY -> h * 0.62f
            Backdrop.MOUNTAINS, Backdrop.CASTLE, Backdrop.SNOW, Backdrop.RIVER -> h * 0.6f
            Backdrop.LAKE -> h * 0.5f
            else -> h * 0.56f
        }
        p.named("السماء") { sky(p, pal, w, hz - 40f) }
        val rain = weather == Weather.RAIN
        // في المطر تختفي الشمس خلف الغيوم ويكثر السحاب
        if (!rain) p.named("السماء") { celestial(p, pal, time, w, hz) }
        p.named("الغيوم") { clouds(p, pal, w, hz, if (rain) 6 else if (time == TimeOfDay.NIGHT) 2 else 4, if (rain) -1000f else if (time == TimeOfDay.SUNSET) w * 0.28f else w * 0.79f) }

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
                val tall = kind == Backdrop.MOUNTAINS || kind == Backdrop.CASTLE || kind == Backdrop.SNOW || kind == Backdrop.LAKE
                p.named("الجبال البعيدة") {
                    val r = ridge(p, w, hz, if (tall) 210f else 120f, 7, 0.55f)
                    strip(p, r, pal.farMountain, pal.farMountainLine, h)
                    if (tall || time != TimeOfDay.DAY) snowCaps(p, r, pal.snow, pal.farMountainLine, hz - (if (tall) 120f else 80f))
                }
                var midRidge: List<Pt> = emptyList()
                p.named("الجبال الوسطى") {
                    val r = ridge(p, w, hz + 10f, if (tall) 150f else 70f, 5, 0.45f)
                    strip(p, r, pal.midMountain, pal.midMountainLine, h)
                    midRidge = r
                    if (kind == Backdrop.SNOW) snowCaps(p, r, pal.snow, pal.midMountainLine, hz - 60f)
                    if (kind == Backdrop.CASTLE) {
                        // قمة حقيقية (أعلى من جاريها) قرب الوسط، لا نقطة على منحدر عند حد المجال
                        val tops = (1 until r.size - 1).map { r[it] }.filterIndexed { k, q -> r[k].y >= q.y && r[k + 2].y >= q.y && q.x in 220f..780f }
                        peak = tops.minByOrNull { it.y + abs(it.x - w / 2f) * 0.15f } ?: Pt(w / 2f, interp(r)(w / 2f))
                    }
                }
                val pk = peak
                if (onPeak != null && pk != null) p.named("قلعة") {
                    // قاعدة صخرية بلون الجبل تحت القلعة، تنزل خلف التلال فلا تُرى نهايتها
                    val base = listOf(Pt(pk.x - 70f, pk.y + 2f), Pt(pk.x + 70f, pk.y + 2f), Pt(pk.x + 96f, pk.y + 50f), Pt(pk.x + 150f, pk.y + 230f), Pt(pk.x - 150f, pk.y + 230f), Pt(pk.x - 96f, pk.y + 50f))
                    p.shape(base, fill = Palettes.shade(pal.midMountain, 0.95f), colour = pal.midMountainLine, wobble = 0.3f)
                    p.line(listOf(Pt(pk.x - 40f, pk.y + 26f), Pt(pk.x - 18f, pk.y + 40f), Pt(pk.x - 30f, pk.y + 62f)), colour = pal.midMountainLine, wobble = 0.2f, structural = false)
                    p.line(listOf(Pt(pk.x + 46f, pk.y + 30f), Pt(pk.x + 30f, pk.y + 54f)), colour = pal.midMountainLine, wobble = 0.2f, structural = false)
                    onPeak(p, pk, pal)
                }
                if (kind == Backdrop.FOREST || kind == Backdrop.VILLAGE || kind == Backdrop.MEADOW || kind == Backdrop.RIVER || kind == Backdrop.LAKE) p.named("الغابة البعيدة") {
                    treeLine(p, pal, w, h, hz + 18f, if (kind == Backdrop.FOREST) 34f else 22f)
                }
                if (kind == Backdrop.LAKE) p.named("البحيرة") {
                    // سطح بحيرة هادئ يعكس ألوان الجبال: شريط ماء، وخطوط انعكاس أفقية قصيرة
                    val shore = List(17) { i -> val x = -25f + (w + 50f) * i / 16; Pt(x, hz + 26f + 3f * sin(x / 90f)) }
                    strip(p, shore, pal.water, pal.waterLine, h)
                    repeat(18) {
                        val y = hz + 40f + p.rnd.nextFloat() * 70f
                        val x = p.rnd.nextFloat() * w
                        val len = 30f + 60f * p.rnd.nextFloat()
                        val col = if (it % 3 == 0) pal.waterLight else Palettes.mix(pal.farMountain, pal.water, 0.5f)
                        p.line(listOf(Pt(x, y), Pt(x + len, y)), colour = col, wobble = 0f, smooth = false, structural = false)
                    }
                }
                if (kind != Backdrop.LAKE) p.named("التلال") {
                    val r = rolling(w, hz + 40f, 18f, p.rnd.nextFloat() * 6f)
                    if (kind == Backdrop.SNOW) strip(p, r, 0xE4ECF6, 0xB4C4DA, h) else strip(p, r, pal.hillFar, pal.hillLine, h)
                }
                val snow = kind == Backdrop.SNOW
                val gY = if (kind == Backdrop.LAKE) hz + 140f else hz + 85f
                val groundRidge = rolling(w, gY, 14f, p.rnd.nextFloat() * 6f)
                // الشلال ينزل من أعلى قمة وسطى قرب منتصف اللوحة
                val riverX = midRidge.filter { it.x in (w * 0.3f)..(w * 0.62f) }.minByOrNull { it.y }?.x ?: (w * 0.45f)
                var riverPoly: List<Pt> = emptyList()
                if (kind == Backdrop.RIVER && midRidge.isNotEmpty()) p.named("الشلال") { waterfall(p, pal, riverX, interp(midRidge)(riverX), gY) }
                p.named("الأرض") {
                    strip(p, groundRidge, if (snow) 0xF2F6FB else pal.ground, if (snow) 0xC6D3E6 else pal.groundLine, h)
                    if (kind == Backdrop.MEADOW || kind == Backdrop.VILLAGE) path(p, pal, w, h, groundRidge)
                }
                if (kind == Backdrop.RIVER) riverPoly = p.named("النهر") { river(p, pal, w, h, groundRidge, riverX) }
                ground = interp(groundRidge)
                if (!snow) p.named("العشب والزهور") { meadowDetails(p, pal, w, h, ground) { pt -> riverPoly.isNotEmpty() && Pen.inside(pt, riverPoly) } }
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
        val placedClouds = ArrayList<Pair<Float, Float>>()
        for (t in slots) {
            val cw = 110f + p.rnd.nextFloat() * 120f
            var x = 40f + t * (w - 80f) + (p.rnd.nextFloat() - 0.5f) * 60f
            val keep = cw / 2f + 80f
            if (abs(x - sunX) < keep) x = if (sunX + keep + cw / 2f < w + 40f && x >= sunX) sunX + keep else sunX - keep
            if (x < -cw / 3f || x > w + cw / 3f) continue
            // لا تتراكب غيمتان تراكباً كبيراً
            if (placedClouds.any { (ox, ow) -> abs(ox - x) < (ow + cw) * 0.38f }) continue
            placedClouds.add(x to cw)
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
        val drawn = p.shape(outline, fill = null, colour = shadeCol, wobble = 0f, smooth = false)
        // خط الظل: منحنى يقطع الغيمة من اليسار إلى اليمين قرب الأسفل، طرفاه على الحافة بالضبط
        val sy = cy + ch * 0.06f
        val left = outline.filter { abs(it.y - sy) < 7f && it.x < cx }.minByOrNull { it.x }
        val right = outline.filter { abs(it.y - sy) < 7f && it.x > cx }.maxByOrNull { it.x }
        if (left != null && right != null) {
            p.line(Pen.bez(left, Pt(left.x + cw * 0.25f, sy + ch * 0.12f), Pt(right.x - cw * 0.25f, sy - ch * 0.02f), right, 18), colour = shadeCol, wobble = 0f, smooth = false)
            p.seed(shadeCol, cw * ch, Pt(cx, (sy + bottom) / 2f + 2f), Pt(cx - cw * 0.2f, bottom - 5f), Pt(cx + cw * 0.2f, bottom - 5f))
            p.seed(fill, cw * ch * 1.6f, Pt(cx, cy - ch * 0.25f), Pt(cx - cw * 0.2f, cy - ch * 0.1f), Pt(cx + cw * 0.2f, cy - ch * 0.1f), Pt(cx - cw * 0.3f, cy), Pt(cx + cw * 0.3f, cy))
        } else p.seed(fill, cw * ch * 1.3f, Pt(cx, cy))
        // ما يبقى بلا لون داخل الغيمة (أو تاج الشجرة) يأخذ لونها لا لون الجبل خلفها
        p.fills[p.fills.size - 1] = p.fills.last().copy(poly = drawn)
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

    private fun meadowDetails(p: Pen, pal: Palette, w: Float, h: Float, ground: (Float) -> Float, avoid: (Pt) -> Boolean = { false }) {
        // خصل عشب (زخرفة) وزهور صغيرة ملونة وحصى
        repeat(26) {
            val x = 15f + p.rnd.nextFloat() * (w - 30f)
            val g = ground(x)
            val y = g + 18f + p.rnd.nextFloat() * (h - g - 26f)
            if (avoid(Pt(x, y)) || avoid(Pt(x - 12f, y)) || avoid(Pt(x + 12f, y))) return@repeat
            val s = 0.6f + 0.8f * (y - g) / (h - g)
            grass(p, x, y, 10f * s, pal.grassDark)
        }
        val flowerCols = listOf(0xF6F1E7, 0xF7D046, 0xF29BB5, 0xE86A5A, 0xB99BE6)
        repeat(9) {
            val x = 20f + p.rnd.nextFloat() * (w - 40f)
            val g = ground(x)
            val y = g + 25f + p.rnd.nextFloat() * (h - g - 35f)
            if (avoid(Pt(x, y)) || avoid(Pt(x - 12f, y)) || avoid(Pt(x + 12f, y))) return@repeat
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

    // ─────────────── النهر والشلال ───────────────

    /** شلال ينزل من الجبال الوسطى إلى الأرض: شريط ماء بخطوط بيضاء، تحجب الأرضُ أسفله. */
    private fun waterfall(p: Pen, pal: Palette, x: Float, ridgeY: Float, groundY: Float) {
        val top = ridgeY + 30f
        val hw = 28f
        val left = Pen.bez(Pt(x - hw * 0.7f, top), Pt(x - hw, top + 30f), Pt(x - hw * 1.15f, groundY - 40f), Pt(x - hw * 1.3f, groundY + 30f), 14)
        val right = Pen.bez(Pt(x + hw * 1.3f, groundY + 30f), Pt(x + hw * 1.15f, groundY - 40f), Pt(x + hw, top + 30f), Pt(x + hw * 0.7f, top), 14)
        val poly = left + right
        p.occludeBy(Pen.resample(poly, true, 4f))
        p.line(poly, colour = pal.waterLine, closed = true, wobble = 0.2f)
        p.fills.add(FillSeed(pal.waterLight, listOf(Pt(x - 6f, top + 22f), Pt(x + 6f, top + 40f), Pt(x, (top + groundY) / 2f)), Float.MAX_VALUE, p.group))
        // خطوط الماء الساقط (زخرفة)
        for (k in -1..1) {
            val sx = x + k * hw * 0.5f
            p.line(listOf(Pt(sx, top + 14f), Pt(sx + k * 3f, (top + groundY) / 2f), Pt(sx + k * 5f, groundY - 6f)), colour = 0xF4FAFC, wobble = 0f, structural = false)
        }
    }

    /** نهر يبدأ ضيقاً عند الأفق ويتسع نحو المقدمة بمنظور، فيه تموجات وضوء. */
    private fun river(p: Pen, pal: Palette, w: Float, h: Float, ground: List<Pt>, x: Float): List<Pt> {
        val g = interp(ground)
        val top = g(x) + 1f
        val left = Pen.bez(Pt(x - 26f, top), Pt(x - 70f, top + 60f), Pt(w * 0.2f, h - 120f), Pt(w * 0.08f, h + 30f), 22)
        val right = Pen.bez(Pt(x + 26f, top), Pt(x + 50f, top + 60f), Pt(w * 0.62f, h - 110f), Pt(w * 0.56f, h + 30f), 22)
        val poly = left + right.reversed()
        p.occludeBy(Pen.resample(poly, true, 4f))
        p.line(left, colour = pal.waterLine, wobble = 0.3f, smooth = false)
        p.line(right, colour = pal.waterLine, wobble = 0.3f, smooth = false)
        p.fills.add(FillSeed(pal.water, listOf(Pt(w * 0.34f, h - 24f), Pt(w * 0.3f, h - 70f), Pt(x, top + 30f), Pt(x - 10f, top + 60f)), Float.MAX_VALUE, p.group))
        // زبد عند مصب الشلال، وتموجات على سطح الماء
        p.ellipse(x, top + 6f, 34f, 9f, fill = 0xF4FAFC, colour = pal.waterLine, wobble = 0.3f)
        repeat(12) {
            val t = 0.15f + 0.8f * p.rnd.nextFloat()
            val y = top + (h - top) * t
            val l = interp(left.sortedBy { it.y }.map { Pt(it.y, it.x) })(y)
            val r = interp(right.sortedBy { it.y }.map { Pt(it.y, it.x) })(y)
            if (r - l < 40f) return@repeat
            val cx = l + 18f + (r - l - 36f) * p.rnd.nextFloat()
            val len = 12f + 30f * t
            p.line(listOf(Pt(cx - len / 2f, y), Pt(cx, y - 2.5f), Pt(cx + len / 2f, y)), colour = pal.waterLight, wobble = 0f, structural = false)
        }
        return poly
    }

    // ─────────────── الطقس ───────────────

    /** مطر أو ثلج يتساقط فوق المشهد كله (زخرفة لا تغلق مناطق). */
    fun weather(p: Pen, kind: Weather, w: Float, h: Float) {
        when (kind) {
            Weather.CLEAR -> Unit
            Weather.RAIN -> repeat(70) {
                val x = p.rnd.nextFloat() * (w + 60f) - 30f
                val y = p.rnd.nextFloat() * (h - 30f)
                val len = 14f + 14f * p.rnd.nextFloat()
                p.line(listOf(Pt(x, y), Pt(x - len * 0.28f, y + len)), colour = 0x9CC3E6, wobble = 0f, smooth = false, structural = false)
            }
            Weather.SNOWFALL -> repeat(55) {
                val x = 10f + p.rnd.nextFloat() * (w - 20f)
                val y = 10f + p.rnd.nextFloat() * (h - 20f)
                val r = 1.5f + 2.5f * p.rnd.nextFloat()
                p.line(Pen.resample(p.ellipsePts(x, y, r, r), true, 1.2f), colour = 0xFFFFFF, closed = true, wobble = 0f, structural = false)
            }
        }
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

    private fun plain(p: Pen, pal: Palette, w: Float, h: Float, time: TimeOfDay, paper: Int? = null): Stage {
        p.named("الخلفية") {
            val floor = h * 0.72f
            val wall = paper ?: Palettes.mix(pal.sky[4], 0xFFFFFF, 0.4f)
            val ground = paper?.let { Palettes.shade(it, 0.86f) } ?: Palettes.mix(pal.ground, 0xFFFFFF, 0.35f)
            p.line(listOf(Pt(-25f, floor), Pt(w + 25f, floor)), colour = paper?.let { Palettes.shade(it, 0.7f) } ?: Palettes.shade(pal.sky[3], 0.85f), wobble = 0.3f)
            p.fillAt(wall, Pt(w / 2f, 30f), Pt(60f, 30f))
            p.fillAt(ground, Pt(w / 2f, h - 15f), Pt(60f, h - 15f))
        }
        return Stage(w, h, pal, time, Backdrop.PLAIN, h * 0.72f, { h * 0.72f })
    }

    // ─────────────── غرفة من الداخل ───────────────

    /**
     * غرفة أنمي: جدار دافئ، أرضية خشبية بمنظور نقطة واحدة، نافذة تطل على السماء (حسب الوقت) بستارتين،
     * رف كتب، سرير، وسجادة. الضوء من النافذة: الجدار أفتح قربها.
     */
    private fun room(p: Pen, pal: Palette, w: Float, h: Float, time: TimeOfDay): Stage {
        val floor = h * 0.66f
        val wallCol = when (time) { TimeOfDay.DAY -> 0xF3E6CF; TimeOfDay.SUNSET -> 0xEFCFB4; TimeOfDay.NIGHT -> 0x5E6488 }
        val wallLine = Palettes.shade(wallCol, 0.78f)
        val floorCol = when (time) { TimeOfDay.NIGHT -> 0x6A5248; else -> 0xC99A6B }
        val floorLine = Palettes.shade(floorCol, 0.72f)
        p.named("الجدار والأرضية") {
            // خط الأرضية ولوح القاعدة
            p.line(listOf(Pt(-25f, floor), Pt(w + 25f, floor)), colour = Pen.INK, wobble = 0.2f, smooth = false)
            p.line(listOf(Pt(-25f, floor - 14f), Pt(w + 25f, floor - 14f)), colour = wallLine, wobble = 0.2f, smooth = false)
            // ألواح الأرضية تتجه إلى نقطة تلاشٍ في وسط الجدار
            val vx = w * 0.5f; val vy = h * 0.3f
            for (k in -7..7) {
                val bx = w * 0.5f + k * w * 0.16f
                val t = (floor - vy) / (h + 20f - vy)
                val top = Pt(vx + (bx - vx) * t, floor)
                p.line(listOf(top, Pt(bx, h + 20f)), colour = floorLine, wobble = 0.1f, smooth = false)
            }
            p.fillAt(wallCol, Pt(w * 0.08f, 40f), Pt(w * 0.92f, 40f), Pt(w * 0.5f, floor - 40f), Pt(w * 0.08f, floor - 40f), Pt(w * 0.92f, floor - 40f))
            p.fillAt(Palettes.shade(wallCol, 0.9f), *Array(12) { i -> Pt(20f + i * (w - 40f) / 11f, floor - 7f) })
            p.fillAt(floorCol, *Array(45) { i -> Pt(15f + (i % 15) * (w - 30f) / 14f, floor + 12f + (i / 15) * (h - floor - 24f) * 0.5f) })
        }
        p.named("النافذة") {
            val x0 = w * 0.3f; val x1 = w * 0.62f; val y0 = h * 0.12f; val y1 = h * 0.5f
            val skyCol = pal.sky[2]
            p.shape(listOf(Pt(x0 - 12f, y0 - 12f), Pt(x1 + 12f, y0 - 12f), Pt(x1 + 12f, y1 + 16f), Pt(x0 - 12f, y1 + 16f)), fill = Palettes.mix(pal.wood, 0xFFFFFF, 0.25f), wobble = 0f, smooth = false)
            val mx = (x0 + x1) / 2f; val my = (y0 + y1) / 2f
            for ((a, b) in listOf(x0 to mx - 4f, mx + 4f to x1)) for ((c, d) in listOf(y0 to my - 4f, my + 4f to y1)) {
                p.shape(listOf(Pt(a, c), Pt(b, c), Pt(b, d), Pt(a, d)), fill = skyCol, wobble = 0f, smooth = false)
            }
            // ما يُرى من النافذة: قمر أو شمس صغيرة وغيمة
            if (time == TimeOfDay.NIGHT) p.ellipse(x1 - 50f, y0 + 40f, 16f, 16f, fill = pal.sun, colour = Palettes.shade(pal.sun, 0.85f), wobble = 0f)
            else cloud(p, x0 + 70f, y0 + 50f, 70f, 30f, pal.cloud, pal.cloudShade)
            // الستارتان بطيات
            val curtain = if (time == TimeOfDay.NIGHT) 0x8E6FB0 else 0xE58C8C
            for (side in listOf(-1f, 1f)) {
                val ex = if (side < 0) x0 - 30f else x1 + 30f
                val ix = if (side < 0) x0 + 26f else x1 - 26f
                val pts = listOf(Pt(ex, y0 - 30f), Pt(ix, y0 - 30f), Pt(ix - side * 10f, y0 + 60f), Pt(ix + side * 8f, (y0 + y1) / 2f + 20f), Pt(ex + side * 4f, y1 + 34f), Pt(ex - side * 18f, y1 + 42f), Pt(ex - side * 12f, (y0 + y1) / 2f))
                p.shape(pts, fill = curtain, colour = Palettes.shade(curtain, 0.7f), wobble = 0.2f)
                for (f in 1..2) p.line(listOf(Pt(ex + (ix - ex) * f / 3f, y0 - 24f), Pt(ex + (ix - ex) * f / 3f - side * 6f, y1 + 50f)), colour = Palettes.shade(curtain, 0.75f), wobble = 0.2f, structural = false)
            }
            p.line(listOf(Pt(x0 - 50f, y0 - 32f), Pt(x1 + 50f, y0 - 32f)), colour = Pen.INK, wobble = 0f, smooth = false)
        }
        p.named("رف الكتب") {
            val sx = w * 0.06f; val sy = h * 0.2f; val sw = w * 0.17f
            p.shape(listOf(Pt(sx, sy), Pt(sx + sw, sy), Pt(sx + sw, sy + 12f), Pt(sx, sy + 12f)), fill = pal.wood, wobble = 0f, smooth = false)
            var bx = sx + 6f
            val books = listOf(0xD9534A, 0x4F97DE, 0xF2C14E, 0x6BBF59, 0x9B6FD0, 0xF28B45)
            var k = 0
            while (bx < sx + sw - 14f) {
                val bw = 12f + p.rnd.nextFloat() * 8f; val bh = 38f + p.rnd.nextFloat() * 20f
                p.shape(listOf(Pt(bx, sy), Pt(bx, sy - bh), Pt(bx + bw, sy - bh), Pt(bx + bw, sy)), fill = books[k++ % books.size], wobble = 0f, smooth = false)
                bx += bw + 2f
            }
            // صورة معلقة بإطار
            p.shape(listOf(Pt(sx + 20f, sy + 60f), Pt(sx + sw - 20f, sy + 60f), Pt(sx + sw - 20f, sy + 140f), Pt(sx + 20f, sy + 140f)), fill = Palettes.mix(pal.wood, 0xFFFFFF, 0.1f), wobble = 0f, smooth = false)
            p.shape(listOf(Pt(sx + 30f, sy + 70f), Pt(sx + sw - 30f, sy + 70f), Pt(sx + sw - 30f, sy + 130f), Pt(sx + 30f, sy + 130f)), fill = 0xBFE0F5, wobble = 0f, smooth = false)
            p.shape(listOf(Pt(sx + 30f, sy + 130f), Pt(sx + 60f, sy + 95f), Pt(sx + 80f, sy + 115f), Pt(sx + 100f, sy + 90f), Pt(sx + sw - 30f, sy + 130f)), fill = 0x7DBB5C, wobble = 0f, smooth = false)
        }
        p.named("السرير") {
            val bx0 = w * 0.72f; val bx1 = w + 30f; val by = floor + 70f
            val sheet = if (time == TimeOfDay.NIGHT) 0x8FA3D6 else 0x9ED3F0
            p.shape(listOf(Pt(bx0, floor - 120f), Pt(bx0 + 22f, floor - 120f), Pt(bx0 + 22f, by + 8f), Pt(bx0, by + 8f)), fill = pal.wood, wobble = 0f, smooth = false)
            p.shape(listOf(Pt(bx0 + 20f, floor - 30f), Pt(bx1, floor - 30f), Pt(bx1, by), Pt(bx0 + 20f, by)), fill = 0xF7F3EA, wobble = 0.2f, smooth = false)
            p.shape(listOf(Pt(bx0 + 30f, floor - 56f), Pt(bx0 + 120f, floor - 60f), Pt(bx0 + 126f, floor - 28f), Pt(bx0 + 28f, floor - 26f)), fill = 0xFFFFFF, wobble = 0.3f)
            p.shape(listOf(Pt(bx0 + 140f, floor - 34f), Pt(bx1, floor - 40f), Pt(bx1, by + 4f), Pt(bx0 + 150f, by + 4f), Pt(bx0 + 136f, floor + 10f)), fill = sheet, wobble = 0.3f)
        }
        p.named("السجادة") {
            p.ellipse(w * 0.42f, floor + (h - floor) * 0.62f, w * 0.26f, (h - floor) * 0.22f, fill = if (time == TimeOfDay.NIGHT) 0x7E5A8E else 0xE6A2A2, wobble = 0.2f, n = 40)
            p.ellipse(w * 0.42f, floor + (h - floor) * 0.62f, w * 0.2f, (h - floor) * 0.15f, fill = if (time == TimeOfDay.NIGHT) 0x96729F else 0xF2C7B4, wobble = 0.2f, n = 40)
        }
        return Stage(w, h, pal, time, Backdrop.ROOM, floor, { floor + 30f })
    }

    // ─────────────── تحت الماء ───────────────

    /** قاع البحر: أحزمة ماء تغمق نحو العمق، أشعة ضوء من السطح، رمل وأعشاب بحرية ومرجان وفقاعات. */
    private fun underwater(p: Pen, pal: Palette, w: Float, h: Float, time: TimeOfDay): Stage {
        val night = time == TimeOfDay.NIGHT
        val water = if (night) listOf(0x2B5D8C, 0x224E7A, 0x1B4068, 0x153356, 0x102844) else listOf(0x9BE3F4, 0x6FCBEA, 0x49B0DC, 0x3292C6, 0x2777AE)
        val wp = pal.copy(sky = water)
        val floor = h * 0.8f
        p.named("الماء") { sky(p, wp, w, floor - 40f) }
        // أشعة ضوء مائلة من السطح (أشكال مغلقة بلون أفتح)
        p.named("أشعة الضوء") {
            for (k in 0..2) {
                val x0 = w * (0.18f + 0.3f * k) + (p.rnd.nextFloat() - 0.5f) * 40f
                val ray = listOf(Pt(x0, -10f), Pt(x0 + 46f, -10f), Pt(x0 + 190f, floor + 30f), Pt(x0 + 100f, floor + 30f))
                p.shape(ray, fill = null, colour = Palettes.mix(water[1], 0xFFFFFF, 0.25f), wobble = 0f, smooth = false)
                p.fills.add(FillSeed(Palettes.mix(water[1], 0xFFFFFF, 0.3f), Pen.interiorPoints(ray), Float.MAX_VALUE, p.group, spread = true))
            }
        }
        // الرمل
        val sand = rolling(w, floor, 10f, p.rnd.nextFloat() * 6f)
        p.named("الرمل") {
            strip(p, sand, if (night) 0x8A7E62 else 0xEED9A4, if (night) 0x6A604A else 0xC9AE72, h)
            repeat(8) {
                val x = 20f + p.rnd.nextFloat() * (w - 40f); val y = interp(sand)(x) + 20f + p.rnd.nextFloat() * (h - floor - 30f)
                p.line(listOf(Pt(x, y), Pt(x + 10f, y - 3f), Pt(x + 22f, y)), colour = if (night) 0x6A604A else 0xC9AE72, wobble = 0f, structural = false)
            }
        }
        val g = interp(sand)
        // مرجان: أصابع بيضاوية متداخلة
        p.named("مرجان") {
            for ((k, cx) in listOf(w * 0.24f, w * 0.8f).withIndex()) {
                val base = g(cx) + 6f
                val col = if (k == 0) (if (night) 0xB0607A else 0xF2829E) else (if (night) 0xB07A50 else 0xF4A259)
                val line = Palettes.shade(col, 0.72f)
                for ((dx, rot, len) in listOf(Triple(-30f, -0.45f, 52f), Triple(30f, 0.45f, 50f), Triple(-12f, -0.12f, 70f), Triple(14f, 0.15f, 62f))) {
                    p.ellipse(cx + dx, base - len, 15f, len, fill = col, colour = line, rot = rot, wobble = 0.2f)
                }
            }
        }
        // أعشاب بحرية متموجة
        p.named("أعشاب بحرية") {
            for (k in 0 until 7) {
                val x = w * (0.04f + 0.92f * k / 6f) + (p.rnd.nextFloat() - 0.5f) * 30f
                if (x in (w * 0.38f)..(w * 0.62f)) continue
                val tall = 120f + 100f * p.rnd.nextFloat()
                val base = g(x) + 10f
                val left = List(11) { i -> val t = i / 10f; Pt(x - 16f * (1f - t * 0.8f) + 16f * sin(t * 6f + k), base - tall * t) }
                val right = List(11) { i -> val t = 1f - i / 10f; Pt(x + 16f * (1f - t * 0.8f) + 16f * sin(t * 6f + k), base - tall * t) }
                p.shape(left + right, fill = if (night) 0x2F6B4E else 0x3FA65A, colour = if (night) 0x1F4A36 else 0x2B7A40, wobble = 0.2f)
            }
        }
        // فقاعات (زخرفة)
        p.named("فقاعات") {
            repeat(16) {
                val x = 30f + p.rnd.nextFloat() * (w - 60f); val y = 30f + p.rnd.nextFloat() * (floor - 120f)
                val r = 4f + 7f * p.rnd.nextFloat()
                p.line(Pen.resample(p.ellipsePts(x, y, r, r), true, 2f), colour = 0xE8F8FF, closed = true, wobble = 0f, structural = false)
            }
        }
        return Stage(w, h, wp, time, Backdrop.UNDERWATER, floor - 40f, { x -> g(x) + 8f })
    }
}
