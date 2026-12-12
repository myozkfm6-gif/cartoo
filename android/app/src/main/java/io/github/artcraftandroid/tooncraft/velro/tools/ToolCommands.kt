package io.github.artcraftandroid.tooncraft.velro.tools

import io.github.artcraftandroid.tooncraft.velro.draw.PlanText

/**
 * سجل أوامر أدومي للاستوديو: الاسم، المعاملات، الوصف، وهل هو حساس (يحتاج تأكيد المستخدم).
 * النموذج يكتب في آخر رده أسطراً «CMD <name> <args>»، فتُقرأ هنا وتُفحص قبل التنفيذ. لا يعتمد على أندرويد.
 */
data class ToolSpec(val name: String, val args: String, val ar: String, val sensitive: Boolean = false)

data class ToolCall(val name: String, val args: List<String>, val raw: String)

data class ParsedReply(val text: String, val calls: List<ToolCall>, val rejected: List<String>)

object ToolCommands {
    val tools = listOf(
        ToolSpec("tool", "brush|eraser|fill|smudge|pipette|selection|pointer|text|path", "اختيار أداة"),
        ToolSpec("colour", "#RRGGBB", "تغيير اللون"),
        ToolSpec("size", "<pixels 0.5..500>", "حجم الفرشاة بالبكسل"),
        ToolSpec("layer.add", "<name>", "طبقة رسم جديدة فوق المحددة"),
        ToolSpec("layer.select", "<number from 1>", "تحديد طبقة"),
        ToolSpec("layer.hide", "<number from 1>", "إخفاء طبقة"),
        ToolSpec("layer.show", "<number from 1>", "إظهار طبقة"),
        ToolSpec("layer.rename", "<number from 1> <name>", "إعادة تسمية طبقة"),
        ToolSpec("layer.opacity", "<0..100>", "شفافية الطبقة المحددة"),
        ToolSpec("layer.clear", "<number from 1>", "مسح محتوى طبقة", sensitive = true),
        ToolSpec("layer.delete", "<number from 1>", "حذف طبقة", sensitive = true),
        ToolSpec("line", "x1,y1 x2,y2 [thin|normal|thick]", "رسم خط (شبكة 1000)"),
        ToolSpec("circle", "cx,cy r [thin|normal|thick]", "رسم دائرة (شبكة 1000)"),
        ToolSpec("ellipse", "cx,cy rx ry [thin|normal|thick]", "رسم شكل بيضوي"),
        ToolSpec("rect", "x1,y1 x2,y2 [thin|normal|thick]", "رسم مستطيل"),
        ToolSpec("stroke", "[thin|normal|thick] x,y x,y ...", "ضربة حرة بنقاط"),
        ToolSpec("fill", "x,y [#RRGGBB]", "تلوين منطقة مغلقة"),
        ToolSpec("undo", "[count 1..20]", "تراجع"),
        ToolSpec("redo", "[count 1..20]", "إعادة"),
        ToolSpec("frame", "<number from 1>", "الذهاب إلى إطار"),
        ToolSpec("frame.next", "", "الإطار التالي"),
        ToolSpec("frame.prev", "", "الإطار السابق"),
        ToolSpec("drawing.duplicate", "", "نسخ رسم الإطار الحالي إلى إطار جديد"),
        ToolSpec("drawing.delete", "", "حذف رسم الإطار الحالي", sensitive = true),
        ToolSpec("play", "", "تشغيل/إيقاف الحركة"),
        ToolSpec("fps", "<1..60>", "سرعة الإطارات"),
        ToolSpec("onion", "on|off", "قشرة البصل"),
        ToolSpec("fit", "", "ملاءمة اللوحة للشاشة"),
        ToolSpec("save", "", "حفظ المشروع"),
        ToolSpec("spring", "hair|cloth|tail", "فيزياء الشعر والملابس على العظمة المحددة (مفاتيح دوران لكل إطار)"),
        // ── الهاتف (من موزاييك) ──
        ToolSpec("phone.call", "<number or contact name>", "اتصال هاتفي", sensitive = true),
        ToolSpec("sms", "<number or contact name> | <message>", "رسالة نصية", sensitive = true),
        ToolSpec("email", "<address> | <subject> | <body>", "بريد إلكتروني", sensitive = true),
        ToolSpec("contact.search", "<name>", "بحث في جهات الاتصال"),
        ToolSpec("alarm", "<HH:MM> [label]", "ضبط منبّه"),
        ToolSpec("timer", "<seconds> [label]", "ضبط مؤقّت"),
        ToolSpec("volume", "<0..100>", "مستوى صوت الوسائط"),
        ToolSpec("brightness", "<0..100>", "سطوع الشاشة"),
        ToolSpec("app.open", "<app name>", "فتح تطبيق"),
        ToolSpec("url.open", "<https://...>", "فتح رابط"),
        ToolSpec("screen.read", "", "قراءة الشاشة الحالية (خدمة الوصول)"),
        ToolSpec("screen.click", "<visible text>", "الضغط على عنصر بنصه", sensitive = true),
        ToolSpec("screen.type", "<text>", "كتابة نص في الحقل الظاهر", sensitive = true),
        ToolSpec("screen.scroll", "up|down", "تمرير الشاشة"),
        ToolSpec("screen.back", "", "زر الرجوع"),
        ToolSpec("screen.home", "", "الشاشة الرئيسية"),
        ToolSpec("speak", "<text>", "نطق نص بصوت"),
        // ── تحكم متقدم عبر Shizuku (اختياري) ──
        ToolSpec("shizuku.wifi", "on|off", "تشغيل/إطفاء الواي فاي (Shizuku)", sensitive = true),
        ToolSpec("shizuku.bluetooth", "on|off", "تشغيل/إطفاء البلوتوث (Shizuku)", sensitive = true),
        ToolSpec("shizuku.forcestop", "<package.name>", "إيقاف تطبيق بالقوة (Shizuku)", sensitive = true),
        ToolSpec("shizuku.shell", "<allowed shell command>", "أمر shell من قائمة مسموحة (Shizuku)", sensitive = true),
    )

    /** أوامر الهاتف لا تحتاج لوحة رسم. */
    fun isDevice(name: String) = name.substringBefore('.') in setOf("phone", "sms", "email", "contact", "alarm", "timer", "volume", "brightness", "app", "url", "screen", "speak", "shizuku")

    /** المعاملات النصية الحرة مفصولة بـ « | ». */
    fun fields(c: ToolCall): List<String> = c.args.joinToString(" ").split('|').map { it.trim() }
    private val byName = tools.associateBy { it.name }

    fun spec(name: String) = byName[name]

    /** وصف الأوامر للنموذج. */
    fun prompt(): String = buildString {
        append("\n\nSTUDIO COMMANDS: you control the real drawing studio. When the user asks you to change or draw something in the studio, first write one short Arabic sentence, then put each command on its own line at the END of your reply, exactly like:\nCMD <name> <args>\n")
        append("Coordinates use a grid 1000 wide (y down). Available commands:\n")
        tools.forEach { append("CMD ${it.name} ${it.args}".trimEnd()).append(if (it.sensitive) "   (asks the user to confirm)" else "").append('\n') }
        append("Use at most 30 commands. Never invent other commands. For a full picture, tell the user to write «ارسم ...» instead. Do not use commands when the user only chats.")
    }

    fun parse(reply: String): ParsedReply {
        val text = StringBuilder()
        val calls = ArrayList<ToolCall>()
        val rejected = ArrayList<String>()
        val noThink = reply.replace(Regex("(?s)<think>.*?(</think>|$)"), "").replace(Regex("</?think>"), "")
        for (line in noThink.lines()) {
            if (line.trim().startsWith("```")) continue
            val t = PlanText.clean(line).trim().removePrefix("-").removePrefix("•").trim().removePrefix("`").removeSuffix("`").trim()
            if (!t.startsWith("CMD ", ignoreCase = true) && !t.equals("CMD", true)) { text.append(line).append('\n'); continue }
            val parts = t.substring(3).trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (parts.isEmpty()) continue
            val name = parts[0].lowercase().replace('_', '.').let { if (it == "color") "colour" else it }
            if (byName[name] == null) { rejected.add(t); continue }
            if (calls.size >= 30) { rejected.add(t); continue }
            calls.add(ToolCall(name, parts.drop(1), t))
        }
        return ParsedReply(text.toString().trim(), calls, rejected)
    }

    /** يفحص المعاملات؛ يعيد سبب الرفض بالعربية أو null. */
    fun validate(c: ToolCall): String? {
        fun num(i: Int) = c.args.getOrNull(i)?.toFloatOrNull()
        fun int(i: Int) = c.args.getOrNull(i)?.toIntOrNull()
        fun pt(i: Int) = c.args.getOrNull(i)?.let { PlanText.points(it).firstOrNull() }
        return when (c.name) {
            "tool" -> if (toolName(c.args.getOrNull(0)) == null) "أداة غير معروفة" else null
            "colour" -> if (PlanText.colour(c.args.getOrNull(0)) == null) "لون غير صالح" else null
            "size" -> num(0).let { if (it == null || it !in 0.5f..500f) "الحجم يجب أن يكون بين 0.5 و500" else null }
            "layer.add" -> null
            "layer.select", "layer.hide", "layer.show", "layer.clear", "layer.delete" -> int(0).let { if (it == null || it < 1) "رقم طبقة غير صالح" else null }
            "layer.rename" -> if ((int(0) ?: 0) < 1 || c.args.size < 2) "اكتب رقم الطبقة ثم الاسم" else null
            "layer.opacity" -> num(0).let { if (it == null || it !in 0f..100f) "الشفافية بين 0 و100" else null }
            "line", "rect" -> if (pt(0) == null || pt(1) == null) "نقطتان مطلوبتان" else null
            "circle" -> if (pt(0) == null || (num(1) ?: 0f) <= 0f) "المركز ونصف القطر مطلوبان" else null
            "ellipse" -> if (pt(0) == null || (num(1) ?: 0f) <= 0f || (num(2) ?: 0f) <= 0f) "المركز ونصفا القطرين مطلوبة" else null
            "stroke" -> if (PlanText.points(c.args.joinToString(" ")).size < 2) "نقطتان على الأقل" else null
            "fill" -> if (pt(0) == null) "نقطة التلوين مطلوبة" else null
            "undo", "redo" -> int(0).let { if (c.args.isNotEmpty() && (it == null || it !in 1..20)) "العدد بين 1 و20" else null }
            "frame" -> int(0).let { if (it == null || it < 1) "رقم إطار غير صالح" else null }
            "fps" -> int(0).let { if (it == null || it !in 1..60) "السرعة بين 1 و60" else null }
            "phone.call", "contact.search", "app.open", "screen.click", "screen.type", "speak" -> if (c.args.isEmpty()) "المعامل مطلوب" else null
            "shizuku.wifi", "shizuku.bluetooth" -> if (c.args.firstOrNull()?.lowercase() !in setOf("on", "off")) "اكتب on أو off" else null
            "shizuku.forcestop" -> if (c.args.firstOrNull()?.matches(Regex("[A-Za-z][\\w.]+")) != true) "اسم حزمة غير صالح" else null
            "shizuku.shell" -> if (c.args.isEmpty()) "الأمر مطلوب" else null
            "sms" -> fields(c).let { if (it.size < 2 || it[0].isBlank() || it[1].isBlank()) "اكتب الرقم ثم | ثم الرسالة" else null }
            "email" -> fields(c).let { if (it.isEmpty() || !it[0].contains('@')) "عنوان بريد غير صالح" else null }
            "alarm" -> Regex("^(\\d{1,2})[:.](\\d{2})$").find(c.args.getOrNull(0) ?: "").let { m ->
                if (m == null || m.groupValues[1].toInt() > 23 || m.groupValues[2].toInt() > 59) "الوقت بصيغة HH:MM" else null }
            "timer" -> int(0).let { if (it == null || it !in 1..86_400) "الثواني بين 1 و86400" else null }
            "volume", "brightness" -> int(0).let { if (it == null || it !in 0..100) "المستوى بين 0 و100" else null }
            "url.open" -> c.args.getOrNull(0).let { if (it == null || !Regex("^https?://[^\\s]+\\.[^\\s]+").containsMatchIn(it)) "رابط غير صالح (يبدأ بـ https://)" else null }
            "screen.scroll" -> if (c.args.getOrNull(0)?.lowercase() !in setOf("up", "down")) "up أو down" else null
            "onion" -> if (c.args.getOrNull(0)?.lowercase() !in setOf("on", "off")) "on أو off" else null
            "spring" -> if (springPreset(c.args.getOrNull(0)) == null) "hair أو cloth أو tail" else null
            else -> null
        }
    }

    /** (الصلابة، التخميد، الجاذبية) لكل نوع؛ نفس قيم لوحة الفيزياء. */
    fun springPreset(t: String?): Triple<Float, Float, Float>? = when (t?.lowercase()) {
        "hair", "شعر" -> Triple(0.18f, 0.15f, 0.6f)
        "cloth", "قماش" -> Triple(0.3f, 0.3f, 1.2f)
        "tail", "ذيل" -> Triple(0.12f, 0.08f, 0.2f)
        else -> null
    }

    fun toolName(t: String?): String? = when (t?.lowercase()) {
        "brush", "pen", "pencil", "فرشاة", "قلم" -> "BRUSH"
        "eraser", "ممحاة" -> "ERASER"
        "fill", "bucket", "تعبئة", "دلو" -> "FILL"
        "smudge", "تنعيم" -> "SMUDGE"
        "pipette", "eyedropper", "قطارة" -> "PIPETTE"
        "selection", "select", "تحديد" -> "SELECTION"
        "pointer", "move", "مؤشر" -> "POINTER"
        "text", "نص" -> "TEXT"
        "path", "مسار" -> "PATH"
        else -> null
    }
}
