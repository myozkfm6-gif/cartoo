package io.github.artcraftandroid.tooncraft.velro.tools

import io.github.artcraftandroid.tooncraft.velro.draw.art.Composer
import io.github.artcraftandroid.tooncraft.velro.draw.art.Palettes

/**
 * أوامر الاستوديو بلا مزود: يفهم الطلبات القصيرة الشائعة بالعربية والعراقية والإنجليزية ويحوّلها إلى
 * أوامر [ToolCall] نفسها التي يكتبها النموذج، فتمر بنفس الفحص والتأكيد والتنفيذ.
 * أمثلة: «تراجع»، «تراجع 3»، «غير اللون للاحمر»، «حجم الفرشاة 12»، «كبر الفرشاة»، «الممحاة»،
 * «اضف طبقة»، «احذف الطبقة 2»، «اخفي الطبقة 1»، «شغل الحركة»، «السرعة 12»، «احفظ».
 */
object OfflineCommands {

    private val digits = mapOf('٠' to '0', '١' to '1', '٢' to '2', '٣' to '3', '٤' to '4', '٥' to '5', '٦' to '6', '٧' to '7', '٨' to '8', '٩' to '9')
    private val wordNumbers = mapOf("وحده" to 1, "واحد" to 1, "اول" to 1, "الاولى" to 1, "الاولي" to 1, "ثنين" to 2, "اثنين" to 2, "خطوتين" to 2, "الثانيه" to 2, "ثانيه" to 2, "ثلاث" to 3, "ثلاثه" to 3, "الثالثه" to 3, "اربع" to 4, "اربعه" to 4, "خمس" to 5, "خمسه" to 5)

    private fun call(name: String, vararg args: String) = ToolCall(name, args.toList(), (listOf("CMD", name) + args).joinToString(" "))

    /** الأوامر المفهومة من النص (فارغة إن لم يكن أمراً للاستوديو). */
    fun parse(text: String): List<ToolCall> {
        val n = Composer.norm(text.map { digits[it] ?: it }.joinToString(""))
        val w = n.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (w.isEmpty() || w.size > 12) return emptyList()
        val set = w.toSet()
        fun has(vararg k: String) = k.any { key -> if (key.contains(' ')) n.contains(key) else w.any { it == key || it == "ال$key" || it == "و$key" || it == "بال$key" || it == "لل$key" } }
        val number = w.firstNotNullOfOrNull { it.toIntOrNull() } ?: w.firstNotNullOfOrNull { wordNumbers[it] }
        val out = ArrayList<ToolCall>()

        // التراجع والإعادة
        if (has("تراجع", "تراجعي", "رجع", "ارجع", "undo")) out.add(if (number != null && number in 1..20) call("undo", "$number") else call("undo"))
        else if (has("اعاده", "اعد", "redo")) out.add(if (number != null && number in 1..20) call("redo", "$number") else call("redo"))

        // الطبقات
        val layerWord = has("طبقه", "طبقات", "layer")
        if (layerWord) {
            when {
                has("اضف", "ضيف", "زيد", "جديده", "سوي", "add", "new") -> out.add(call("layer.add", *w.dropWhile { it != "باسم" && it != "اسمها" }.drop(1).ifEmpty { listOf("طبقة أدومي") }.toTypedArray()))
                has("احذف", "امسح الطبقه", "شيل", "delete", "remove") && number != null -> out.add(call(if (has("امسح الطبقه") && !has("احذف", "شيل")) "layer.clear" else "layer.delete", "$number"))
                has("اخفي", "اخف", "خفي", "hide") && number != null -> out.add(call("layer.hide", "$number"))
                has("اظهر", "ظهر", "بين", "show") && number != null -> out.add(call("layer.show", "$number"))
                has("اختار", "حدد", "روح", "select") && number != null -> out.add(call("layer.select", "$number"))
                has("شفافيه", "opacity") && number != null -> out.add(call("layer.opacity", "${number.coerceIn(0, 100)}"))
            }
        }

        // الأداة
        val tool = when {
            has("ممحاه", "مساحه", "eraser") -> "eraser"
            has("دلو", "تعبئه", "bucket") -> "fill"
            has("تنعيم", "اصبع", "smudge") -> "smudge"
            has("قطاره", "pipette", "eyedropper") -> "pipette"
            has("فرشاه", "قلم", "brush", "pen") && !has("حجم", "كبر", "صغر", "سماكه", "size") -> "brush"
            else -> null
        }
        if (tool != null && !layerWord) out.add(call("tool", tool))

        // اللون
        if (!layerWord && (has("لون", "اللون", "colour", "color", "غير", "خلي", "بدل") || w.size <= 2)) {
            val c = w.firstNotNullOfOrNull { word -> Palettes.named[word] ?: Palettes.named[word.removePrefix("لل")] ?: Palettes.named[word.removePrefix("ل")] ?: Palettes.named[word.removePrefix("بال")] ?: Palettes.named[word.removePrefix("ال")] }
                ?: Regex("#[0-9a-f]{6}").find(n)?.value?.drop(1)?.toInt(16)
            if (c != null) out.add(call("colour", "#%06X".format(if (c == Palettes.named["اسود"]) 0x1E1E24 else c)))
        }

        // الحجم
        if (has("حجم", "سماكه", "عرض الخط", "size") && number != null) out.add(call("size", "${number.coerceIn(1, 500)}"))
        else if (has("كبر", "كبري", "عرض", "bigger", "thicker")) out.add(call("size", "24"))
        else if (has("صغر", "صغري", "smaller", "thinner")) out.add(call("size", "4"))

        // الحركة والإطارات
        if (has("شغل", "تشغيل", "وقف الحركه", "play") && has("حركه", "انميشن", "الحركه", "play", "تشغيل")) out.add(call("play"))
        if (has("سرعه", "fps") && number != null && number in 1..60) out.add(call("fps", "$number"))
        if (has("قشره البصل", "onion")) out.add(call("onion", if (has("طفي", "اطفي", "الغي", "off", "سكر") ) "off" else "on"))
        if (has("الاطار التالي", "اطار جديد", "next frame")) out.add(call("frame.next"))
        else if (has("الاطار السابق", "previous frame")) out.add(call("frame.prev"))
        else if (has("اطار", "الاطار", "frame") && number != null && !has("سرعه")) out.add(call("frame", "$number"))
        if (has("انسخ الاطار", "كرر الاطار", "duplicate")) out.add(call("drawing.duplicate"))

        // عام
        if (has("احفظ", "حفظ", "save")) out.add(call("save"))
        if (has("ملاءمه", "وسط اللوحه", "fit")) out.add(call("fit"))

        return out.distinctBy { it.name }.filter { ToolCommands.validate(it) == null }
    }
}
