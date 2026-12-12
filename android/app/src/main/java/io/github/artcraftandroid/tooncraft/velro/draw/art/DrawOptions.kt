package io.github.artcraftandroid.tooncraft.velro.draw.art

/**
 * خيارات بطاقة «قبل الرسم» في محادثة أدومي. كل خيار هنا يغيّر الرسم فعلاً؛ ما لا يدعمه المحرك أو المكتبة
 * لا يُعرض على أنه يعمل (انظر [Motion.BONES] و [StyleMode.note]).
 */
enum class StyleMode(val ar: String, val lineScale: Float, val note: String) {
    AUTO("تلقائي", 1f, "أسلوب أدومي الافتراضي: خط أسود وألوان مسطحة"),
    CLASSIC_TV("تلفزيوني كلاسيكي", 1f, "خط أسود موحّد السماكة وألوان مسطحة بلا تدرج"),
    MODERN("حديث", 0.8f, "خط أرفع بنحو الخُمس"),
    ANIME("أنمي 2D", 0.7f, "خط رفيع وتفاصيل كاملة"),
    COMEDY("كوميدي", 1.1f, "شخصيات أكبر وخط أعرض قليلاً"),
    CARICATURE("كاريكاتير", 1.2f, "شخصيات مكبّرة وخط عريض"),
    CINEMATIC_BG("خلفية سينمائية", 0.6f, "الخلفية وحدها بلا شخصيات، بخط رفيع وغيوم وزهور إضافية"),
    SIMPLE("بسيط", 1.25f, "بلا خطوط زخرفية (عشب ولمعات وتفاصيل صغيرة)، خط عريض"),
    DETAILED("مفصّل", 0.75f, "عناصر إضافية في الخلفية وخط رفيع"),
}

/** أغلب شخصيات المكتبة أمامية؛ «معكوس» يقلبها كالمرآة (الذيل واليد الممسكة والشعر الجانبي). */
enum class Facing(val ar: String) { AUTO("تلقائي"), RIGHT("كما في المكتبة"), LEFT("معكوس كالمرآة") }

/** طريقة الرسم: مكتبة أدومي (مخطط، لا تحتاج إنترنت)، أو مخطط حر من النموذج (يحتاج مزوداً). */
enum class DrawMethod(val ar: String, val note: String) {
    AUTO("تلقائي", "المكتبة إن فهمت الطلب، وإلا النموذج"),
    PLANNED("مخطط (المكتبة)", "أدومي يؤلف المشهد من مكتبته، بلا إنترنت"),
    FREE("حر (النموذج)", "النموذج يخطط الرسم جزءاً جزءاً؛ يحتاج مزوداً"),
}

/** صورة ثابتة أو تحريك إطاراً بإطار. التحريك بالعظام لا يُنشأ تلقائياً (يحتاج رسم العظام يدوياً). */
enum class Motion(val ar: String, val available: Boolean, val note: String) {
    STILL("صورة ثابتة", true, ""),
    BOUNCE("قفزة (إطار بإطار)", true, "الشخصيات تقفز فوق خلفية ثابتة: 6 إطارات، 8 في الثانية"),
    BREATH("تنفس (إطار بإطار)", true, "حركة صعود ونزول خفيفة: 4 إطارات، 6 في الثانية"),
    BONES("بالعظام", false, "غير متاح تلقائياً: ارسم العظام بأداة العظام، ثم اطلب من أدومي «فيزياء الشعر»"),
}

enum class CanvasSize(val w: Int, val h: Int, val ar: String) {
    HD(1920, 1080, "1920×1080 أفقي"),
    SD(1280, 720, "1280×720 أفقي (أخف)"),
    SQUARE(1080, 1080, "1080×1080 مربع"),
    VERTICAL(1080, 1920, "1080×1920 عمودي"),
}

data class DrawOptions(
    val character: String? = null,
    val backdrop: Backdrop? = null,
    val paper: Int? = null,
    val time: TimeOfDay? = null,
    val mood: Mood? = null,
    val facing: Facing = Facing.AUTO,
    val style: StyleMode = StyleMode.AUTO,
    val method: DrawMethod = DrawMethod.AUTO,
    val motion: Motion = Motion.STILL,
    val size: CanvasSize = CanvasSize.HD,
    /** يحفظ المشروع المفتوح ويرسم في مشروع جديد بالمقاس المختار. */
    val newProject: Boolean = false,
) {
    /** يطبق الخيارات على مشهد فهمه أدومي من النص. ما تُرك «تلقائياً» يبقى كما فُهم. */
    fun apply(spec: SceneSpec): SceneSpec {
        val chars = Composer.characterKinds
        var items = spec.items
        if (character != null) {
            val i = items.indexOfFirst { it.kind in chars }
            items = if (i >= 0) items.toMutableList().also { it[i] = it[i].copy(kind = character) } else listOf(ItemSpec(character)) + items
        }
        if (style == StyleMode.CINEMATIC_BG) items = items.filter { it.kind !in chars }
        items = items.map { s ->
            if (s.kind !in chars) s else s.copy(
                mood = mood ?: s.mood,
                big = s.big || style == StyleMode.CARICATURE || style == StyleMode.COMEDY,
                // الشخصيات في المكتبة مرسومة متجهة لليمين؛ العكس يقلبها
                mirror = when (facing) { Facing.AUTO -> s.mirror; Facing.RIGHT -> false; Facing.LEFT -> true },
            )
        }
        val outdoors = (backdrop ?: spec.backdrop) !in setOf(Backdrop.PLAIN, Backdrop.ROOM, Backdrop.SPACE, Backdrop.UNDERWATER)
        if ((style == StyleMode.DETAILED || style == StyleMode.CINEMATIC_BG) && outdoors) {
            if (items.none { it.kind == "cloud" }) items = items + ItemSpec("cloud", 2)
            if (items.none { it.kind == "flower" }) items = items + ItemSpec("flower", 3)
            if (style == StyleMode.DETAILED && items.none { it.kind == "bush" }) items = items + ItemSpec("bush", 1)
        }
        return spec.copy(
            backdrop = backdrop ?: if (paper != null) Backdrop.PLAIN else spec.backdrop,
            time = time ?: spec.time,
            items = items,
            paper = paper ?: spec.paper,
            dropDecor = style == StyleMode.SIMPLE,
        )
    }

    /** وصف قصير للخيارات غير التلقائية (لرسالة أدومي). */
    fun summary(): String = buildList {
        character?.let { add(Composer.arabic[it] ?: it) }
        backdrop?.let { add(Composer.backdropArabic[it] ?: it.name) }
        if (paper != null) add("خلفية بلون #" + Integer.toHexString(paper).padStart(6, '0'))
        time?.let { add(Composer.timeArabic[it] ?: it.name) }
        mood?.let { add(moodArabic[it] ?: it.name) }
        if (facing != Facing.AUTO) add("الاتجاه: " + facing.ar)
        if (style != StyleMode.AUTO) add("أسلوب " + style.ar)
        if (method != DrawMethod.AUTO) add(method.ar)
        if (motion != Motion.STILL) add(motion.ar)
        val canvas = this@DrawOptions.size
        if (canvas != CanvasSize.HD || newProject) add((if (newProject) "مشروع جديد " else "") + canvas.ar)
    }.joinToString("، ")

    companion object {
        val moodArabic = mapOf(Mood.HAPPY to "سعيد", Mood.CALM to "هادئ", Mood.SAD to "حزين", Mood.SURPRISED to "متفاجئ", Mood.ANGRY to "غاضب")
        /** ألوان جاهزة لخلفية سادة. */
        val papers = listOf(0xFFFFFF, 0xF3E9DC, 0xDCEBF7, 0xE6F2DC, 0xF7DCE6, 0x2B2D42)
    }
}
