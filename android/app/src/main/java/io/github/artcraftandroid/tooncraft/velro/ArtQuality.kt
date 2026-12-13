package io.github.artcraftandroid.tooncraft.velro

/**
 * تقييم الرسم بعد التنفيذ: لا يُقاس النجاح بعدد الخطوط. كل بند من 0 إلى 1:
 * الخطوط المقبولة فعلاً من المحرك، والتلوينات التي وقعت داخل مناطق مغلقة (لا تسرب)، والفصل بين طبقة
 * الخطوط وطبقة الألوان (قابلية التعديل)، واكتمال الأجزاء (لا جزء بلا خطوط).
 * المحرك نفسه يرفض أي ضربة أو نقرة لا ترسم شيئاً، فالأرقام هنا نتائج فعلية لا إرسال أوامر.
 */
data class ArtQuality(
    val lines: Float,
    val colours: Float,
    val layers: Float,
    val complete: Float,
    val notes: List<String>,
) {
    val score: Int get() = (100f * (0.35f * lines + 0.35f * colours + 0.1f * layers + 0.2f * complete)).toInt().coerceIn(0, 100)

    /** سطر عربي قصير للمحادثة. */
    fun summary(): String = "تقييم الرسم $score/100" + if (notes.isEmpty()) " ✔" else ": " + notes.joinToString("، ")

    companion object {
        fun of(r: DrawReport, plannedFills: Int, layerCount: Int): ArtQuality {
            val tried = (r.strokesDrawn + r.strokesRefused).coerceAtLeast(1)
            val lines = r.strokesDrawn.toFloat() / tried
            val fillsTried = (r.fillsDone + r.fillsMissed).coerceAtLeast(1)
            val colours = if (plannedFills == 0 && r.fillsDone == 0) 1f else r.fillsDone.toFloat() / fillsTried
            val layers = if (layerCount >= 2) 1f else 0.5f
            val complete = if (r.partsSkipped.isEmpty()) 1f else (1f - r.partsSkipped.size / (r.parts + r.partsSkipped.size).coerceAtLeast(1).toFloat())
            val notes = buildList {
                if (r.strokesRefused > 0) add("رفض المحرك ${r.strokesRefused} خطاً")
                if (r.fillsMissed > 0) add("${r.fillsMissed} تلويناً لم يقع في منطقة مغلقة")
                if (r.partsSkipped.isNotEmpty()) add("أجزاء ناقصة: ${r.partsSkipped.joinToString("، ")}")
                if (layerCount < 2) add("الخطوط والألوان ليست في طبقتين")
            }
            return ArtQuality(lines, colours, layers, complete, notes)
        }
    }
}
