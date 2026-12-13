package io.github.artcraftandroid.tooncraft.velro.draw

/*
 * قراءة ردود النموذج لخطط الرسم.
 *
 * لماذا صيغة الأسطر بدل JSON واحد كبير: الرد الطويل ينقطع عند حد الرموز (max_tokens) أو يأتي مع كلام
 * أو «تفكير» أو علامات ``` حوله، فينكسر JSON كله وتضيع الخطة. هنا كل سطر مستقل: سطر مقطوع في
 * النهاية يُهمل وحده والباقي يُرسم. ويُقبل JSON القديم أيضاً (حتى لو كان مقطوعاً) كخطة احتياطية.
 *
 * الإحداثيات في الردود على شبكة 1000 عرضاً (y للأسفل). لا تعتمد هذه الملفات على أندرويد، فتُختبر
 * باختبارات JVM عادية.
 */

/** نقطة على شبكة الخطة (x من 0 إلى 1000، y من 0 إلى ارتفاع الشبكة)، و[p] ضغط القلم إن ذُكر (وإلا سالب). */
data class PPoint(val x: Float, val y: Float, val p: Float = -1f)

enum class StrokeWeight(val token: String, val px: Float) {
    THIN("thin", 2.6f), NORMAL("normal", 4.6f), THICK("thick", 7.5f);

    companion object {
        fun parse(t: String): StrokeWeight? = when (t.lowercase()) {
            "thin", "fine", "رفيع", "خفيف" -> THIN
            "normal", "medium", "عادي", "متوسط" -> NORMAL
            "thick", "bold", "heavy", "سميك", "عريض" -> THICK
            else -> null
        }
    }
}

data class PStroke(val colour: Int, val weight: StrokeWeight, val points: List<PPoint>)
data class PFill(val colour: Int, val x: Float, val y: Float)

enum class PartLayer { BACKGROUND, LINES, DETAILS;
    companion object {
        fun parse(t: String): PartLayer = when (t.trim().lowercase()) {
            "background", "bg", "خلفية", "الخلفية" -> BACKGROUND
            "details", "detail", "تفاصيل" -> DETAILS
            else -> LINES
        }
    }
}

data class PPart(val name: String, val layer: PartLayer, val note: String)

/** ما فُهم من رد واحد، و[problems] ما أُهمل ولماذا (للسجل ولرسالة الإصلاح). */
data class Parsed(
    val title: String?,
    val palette: List<Int>,
    val parts: List<PPart>,
    val strokes: List<PStroke>,
    val fills: List<PFill>,
    val problems: List<String>,
)

object PlanText {
    const val GRID = 1000f
    const val MAX_STROKES = 80
    const val MAX_POINTS = 400
    const val MAX_FILLS = 60

    private val namedColours = mapOf(
        "black" to 0x1A1A1A, "white" to 0xFFFFFF, "red" to 0xE0453A, "green" to 0x4CAF50, "blue" to 0x3D7BD9,
        "yellow" to 0xF5D33B, "orange" to 0xF28B45, "brown" to 0x8B5A2B, "pink" to 0xF4A6C0, "purple" to 0x8E5BC6,
        "grey" to 0x8A8A8A, "gray" to 0x8A8A8A, "skin" to 0xF2C9A0, "sky" to 0x9FD3F2,
        "أسود" to 0x1A1A1A, "اسود" to 0x1A1A1A, "أبيض" to 0xFFFFFF, "ابيض" to 0xFFFFFF, "أحمر" to 0xE0453A,
        "احمر" to 0xE0453A, "أخضر" to 0x4CAF50, "اخضر" to 0x4CAF50, "أزرق" to 0x3D7BD9, "ازرق" to 0x3D7BD9,
        "أصفر" to 0xF5D33B, "اصفر" to 0xF5D33B, "برتقالي" to 0xF28B45, "بني" to 0x8B5A2B, "وردي" to 0xF4A6C0,
    )

    /** يزيل ما حول الخطة: كتل التفكير، علامات الشيفرة، الأرقام العربية الهندية، الفواصل العربية. */
    fun clean(raw: String): String {
        var s = raw
        // كتل التفكير المغلقة تُحذف كلها؛ وسم مفتوح بلا إغلاق يُحذف وحده (الخطة قد تكون بعده)
        s = Regex("(?is)<think(?:ing)?>.*?</think(?:ing)?>").replace(s, "\n")
        s = Regex("(?i)</?think(?:ing)?>").replace(s, "\n")
        s = Regex("(?m)^\\s*```[a-zA-Z]*\\s*$").replace(s, "")
        s = s.replace("```", "")
        val sb = StringBuilder(s.length)
        for (c in s) {
            sb.append(
                when (c) {
                    in '٠'..'٩' -> '0' + (c - '٠')
                    in '۰'..'۹' -> '0' + (c - '۰')
                    '،' -> ','
                    '٫' -> '.'
                    '؛' -> ';'
                    '−', '–' -> '-'
                    else -> c
                },
            )
        }
        return sb.toString()
    }

    fun colour(token: String?): Int? {
        if (token == null) return null
        val t = token.trim().trim(',', ';', '"', '\'').lowercase()
        namedColours[t]?.let { return it }
        val hex = t.removePrefix("#").removePrefix("0x")
        if (!hex.all { it in '0'..'9' || it in 'a'..'f' }) return null
        return when (hex.length) {
            6 -> hex.toIntOrNull(16)
            3 -> hex.map { "$it$it" }.joinToString("").toIntOrNull(16)
            8 -> hex.substring(0, 6).toIntOrNull(16)
            else -> null
        }
    }

    // الضغط الثالث يُقبل فقط إن كان كسراً (0.6 أو .6 أو 1) ولم يتبعه رقم آخر بفاصلة (أي ليس بداية نقطة تالية)
    private val pointRe = Regex("\\(?\\s*(-?\\d+(?:\\.\\d+)?)\\s*[,;:]\\s*(-?\\d+(?:\\.\\d+)?)(?:\\s*[,;:]\\s*(0?\\.\\d+|1(?:\\.0+)?)(?!\\s*[,;:]\\s*\\d|\\d))?\\s*\\)?")

    /** نقاط «x,y» أو «x,y,p» أو «(x,y)» من نص؛ رقم مقطوع في آخر النص يُهمل. */
    fun points(text: String, gridHeight: Float = GRID): List<PPoint> {
        val out = ArrayList<PPoint>()
        for (m in pointRe.findAll(text)) {
            if (out.size >= MAX_POINTS) break
            val x = m.groupValues[1].toFloatOrNull() ?: continue
            val y = m.groupValues[2].toFloatOrNull() ?: continue
            val p = m.groupValues[3].toFloatOrNull() ?: -1f
            out.add(PPoint(x, y, p))
        }
        return normalise(out, gridHeight)
    }

    /** إحداثيات من 0 إلى 1 (نماذج تتجاهل الشبكة) تُكبّر إلى الشبكة، والكل يُحصر قرب حدودها. */
    private fun normalise(pts: List<PPoint>, gridHeight: Float): List<PPoint> {
        if (pts.isEmpty()) return pts
        val unit = pts.all { it.x in -0.05f..1.05f && it.y in -0.05f..1.05f }
        return pts.map {
            val x = if (unit) it.x * GRID else it.x
            val y = if (unit) it.y * gridHeight else it.y
            PPoint(x.coerceIn(-50f, GRID + 50f), y.coerceIn(-50f, gridHeight + 50f), it.p)
        }
    }

    private val bullet = Regex("^\\s*(?:[-*•]|\\d+[.)])\\s*")

    /** يقرأ رداً كاملاً: أسطر الصيغة أولاً، وإن لم يوجد منها شيء فـ JSON (ولو مقطوعاً). */
    fun parse(raw: String, gridHeight: Float = GRID): Parsed {
        val text = clean(raw)
        var title: String? = null
        val palette = ArrayList<Int>()
        val parts = ArrayList<PPart>()
        val strokes = ArrayList<PStroke>()
        val fills = ArrayList<PFill>()
        val problems = ArrayList<String>()
        var defaultWeight = StrokeWeight.NORMAL
        var lineNo = 0
        for (rawLine in text.lines()) {
            lineNo++
            val line = bullet.replace(rawLine, "").trim()
            if (line.isEmpty()) continue
            val head = line.substringBefore(' ').trim(':').uppercase()
            val rest = line.substringAfter(' ', "").trim()
            when (head) {
                "TITLE", "العنوان" -> title = rest.trim('"').take(60).ifBlank { null }
                "PALETTE", "الألوان" -> rest.split(Regex("[\\s,]+")).mapNotNullTo(palette) { colour(it) }
                "PART", "جزء" -> {
                    val f = rest.split('|').map { it.trim() }
                    val name = f.getOrNull(0).orEmpty().take(50)
                    if (name.isBlank()) problems.add("سطر $lineNo: جزء بلا اسم") else
                        parts.add(PPart(name, PartLayer.parse(f.getOrNull(1).orEmpty()), f.drop(2).joinToString(" | ").take(200)))
                }
                "S", "STROKE", "خط" -> {
                    if (strokes.size >= MAX_STROKES) continue
                    val tokens = rest.split(Regex("\\s+"), limit = 3)
                    val c = colour(tokens.getOrNull(0))
                    var weight = tokens.getOrNull(1)?.let { StrokeWeight.parse(it) }
                    val ptsText = when {
                        c == null -> rest
                        weight == null -> rest.substringAfter(' ', "")
                        else -> tokens.getOrNull(2).orEmpty()
                    }
                    if (weight == null) weight = defaultWeight
                    val pts = points(ptsText, gridHeight)
                    if (pts.size < 2) problems.add("سطر $lineNo: خط بأقل من نقطتين") else
                        strokes.add(PStroke(c ?: 0x1A1A1A, weight, pts))
                }
                "F", "FILL", "تعبئة" -> {
                    if (fills.size >= MAX_FILLS) continue
                    val c = colour(rest.substringBefore(' '))
                    val p = points(if (c == null) rest else rest.substringAfter(' ', ""), gridHeight).firstOrNull()
                    if (c == null || p == null) problems.add("سطر $lineNo: تعبئة ناقصة") else fills.add(PFill(c, p.x, p.y))
                }
                "WEIGHT" -> StrokeWeight.parse(rest)?.let { defaultWeight = it }
            }
        }
        if (strokes.isEmpty() && fills.isEmpty() && parts.isEmpty() && text.contains('{')) {
            val j = fromJson(text, gridHeight)
            return Parsed(title ?: j.title, palette, parts, j.strokes, j.fills, problems + j.problems)
        }
        return Parsed(title, palette, parts, strokes, fills, problems)
    }

    /**
     * الخطة بصيغة JSON القديمة ({"strokes":[{"color","w","pts"}],"fills":[{"color","at"}]})، تُقرأ
     * بلا محلل JSON صارم: كل "pts" تُقرأ نقاطها حتى إغلاق قوسها أو نهاية النص، فالرد المقطوع يعطي ما
     * وصل منه.
     */
    fun fromJson(text: String, gridHeight: Float = GRID): Parsed {
        val strokes = ArrayList<PStroke>()
        val fills = ArrayList<PFill>()
        val problems = ArrayList<String>()
        val title = Regex("\"title\"\\s*:\\s*\"([^\"]{1,60})\"").find(text)?.groupValues?.get(1)
        val colourRe = Regex("\"(?:color|colour|c)\"\\s*:\\s*\"([^\"]+)\"")
        val weightRe = Regex("\"(?:w|width|weight)\"\\s*:\\s*\"?([a-zA-Z]+)\"?")
        val ptsRe = Regex("\"(?:pts|points|path)\"\\s*:\\s*\\[")
        for (m in ptsRe.findAll(text)) {
            if (strokes.size >= MAX_STROKES) break
            val start = m.range.last + 1
            val body = bracketBody(text, start)
            val before = text.substring(maxOf(0, m.range.first - 200), m.range.first)
            val c = colourRe.findAll(before).lastOrNull()?.groupValues?.get(1)?.let { colour(it) } ?: 0x1A1A1A
            val w = weightRe.findAll(before).lastOrNull()?.groupValues?.get(1)?.let { StrokeWeight.parse(it) } ?: StrokeWeight.NORMAL
            val pts = points(body.replace("],[", " ").replace("] , [", " ").replace("[", " ").replace("]", " "), gridHeight)
            if (pts.size >= 2) strokes.add(PStroke(c, w, pts)) else problems.add("JSON: خط بأقل من نقطتين")
        }
        val atRe = Regex("\"(?:at|point|p)\"\\s*:\\s*\\[\\s*(-?\\d+(?:\\.\\d+)?)\\s*,\\s*(-?\\d+(?:\\.\\d+)?)\\s*]")
        for (m in atRe.findAll(text)) {
            if (fills.size >= MAX_FILLS) break
            val before = text.substring(maxOf(0, m.range.first - 120), m.range.first)
            val c = colourRe.findAll(before).lastOrNull()?.groupValues?.get(1)?.let { colour(it) } ?: continue
            val p = points("${m.groupValues[1]},${m.groupValues[2]}", gridHeight).firstOrNull() ?: continue
            fills.add(PFill(c, p.x, p.y))
        }
        return Parsed(title, emptyList(), emptyList(), strokes, fills, problems)
    }

    /** النص من [start] حتى القوس المغلق المقابل، أو حتى نهاية النص إن انقطع. */
    private fun bracketBody(text: String, start: Int): String {
        var depth = 1
        var i = start
        while (i < text.length) {
            when (text[i]) {
                '[' -> depth++
                ']' -> { depth--; if (depth == 0) return text.substring(start, i) }
                '}' -> if (depth <= 2) return text.substring(start, i)
            }
            i++
        }
        return text.substring(start)
    }
}
