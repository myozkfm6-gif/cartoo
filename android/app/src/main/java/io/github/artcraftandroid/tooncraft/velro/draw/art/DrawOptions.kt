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

/**
 * صورة ثابتة أو تحريك إطاراً بإطار. الحركات التي لها [pose] يُعاد فيها رسم أدومي بوضعية جديدة في كل إطار
 * (طبقتا الشخصيات تُمسحان في نسخة الإطار وتُرسمان من جديد)؛ الشخصيات الأخرى تتحرك بإزاحة [shift] فوق
 * الخلفية الثابتة. التحريك بالعظام لا يُنشأ تلقائياً (يحتاج رسم العظام يدوياً).
 */
enum class Motion(val ar: String, val available: Boolean, val note: String, val pose: Pose? = null, val frames: Int = 6, val fps: Int = 8, val shift: List<Pair<Float, Float>> = emptyList()) {
    STILL("صورة ثابتة", true, ""),
    BOUNCE("قفزة (إطار بإطار)", true, "الشخصيات تقفز فوق خلفية ثابتة: 6 إطارات، 8 في الثانية", null, 6, 8,
        listOf(0f to 0f, 0f to -10f, 0f to -24f, 0f to -30f, 0f to -24f, 0f to -10f)),
    BREATH("تنفس (إطار بإطار)", true, "حركة صعود ونزول خفيفة: 4 إطارات، 6 في الثانية", null, 4, 6, listOf(0f to 0f, 0f to -4f, 0f to -7f, 0f to -4f)),
    WAVE("تلويح باليد", true, "أدومي يلوّح بيده: 6 إطارات", Pose.WAVE, 6, 8, listOf(0f to 0f, 0f to -3f, 0f to 0f, 0f to -3f, 0f to 0f, 0f to -3f)),
    WALK("مشي", true, "دورة مشي كاملة: 8 إطارات، 10 في الثانية", Pose.WALK, 8, 10, List(8) { k -> -6f * k to (if (k % 2 == 0) 0f else -5f) }),
    RUN("ركض", true, "دورة ركض: 8 إطارات، 12 في الثانية", Pose.RUN, 8, 12, List(8) { k -> -14f * k to (if (k % 2 == 0) 0f else -10f) }),
    DANCE("رقص", true, "رقصة: 8 إطارات، 8 في الثانية", Pose.DANCE, 8, 8, List(8) { k -> (if (k % 4 < 2) 10f else -10f) to (if (k % 2 == 0) 0f else -12f) }),
    JUMP("قفزة أدومي", true, "انحناء ثم قفزة ثم هبوط: 8 إطارات، 10 في الثانية", Pose.JUMP, 8, 10, listOf(0f to 0f, 0f to 8f, 0f to -20f, 0f to -40f, 0f to -46f, 0f to -30f, 0f to 0f, 0f to 6f)),
    SLEEP("نوم وتنفس", true, "تنفس هادئ وحروف Z تصعد: 6 إطارات، 4 في الثانية", Pose.SLEEP, 6, 4, listOf(0f to 0f, 0f to -2f, 0f to -4f, 0f to -4f, 0f to -2f, 0f to 0f)),
    EAT("أكل", true, "اليد من الصحن إلى الفم والمضغ: 8 إطارات، 6 في الثانية", Pose.EAT, 8, 6, List(8) { k -> 0f to (if (k % 2 == 0) 0f else -3f) }),
    LAUGH("ضحك", true, "اهتزاز من الضحك: 6 إطارات، 10 في الثانية", Pose.LAUGH, 6, 10, List(6) { k -> (if (k % 2 == 0) 4f else -4f) to (if (k % 2 == 0) 0f else -4f) }),
    CRY("بكاء", true, "دموع تنزل وغيمة مطر: 6 إطارات، 6 في الثانية", Pose.SAD, 6, 6, List(6) { k -> 0f to (if (k % 2 == 0) 0f else 2f) }),
    SING("غناء", true, "تمايل مع النوتات: 6 إطارات، 6 في الثانية", Pose.SING, 6, 6, List(6) { k -> (if (k < 3) 6f else -6f) to 0f }),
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
        // حركة لها وضعية (رقص، أكل، نوم...): أدومي يأخذها؛ وإن لم يكن في المشهد شخصية فأدومي هو البطل
        motion.pose?.let { ps ->
            if (items.none { it.kind in chars }) items = listOf(ItemSpec("adomi")) + items
            items = items.map { if (it.kind == "adomi") it.copy(pose = ps) else it }
        }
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
        private fun has(n: String, vararg w: String) = w.any { k -> if (k.contains(' ')) n.contains(k) else Regex("(^|\\s)(و|ب|ال|بال)?" + Regex.escape(k) + "(\\s|$)").containsMatchIn(n) }

        /** يريد المستخدم البطاقة («بطاقة»، «خيارات»، «خليني أختار»)؟ */
        fun wantsCard(text: String?): Boolean { val n = Composer.norm(text ?: ""); return has(n, "بطاقه", "البطاقه", "خيارات", "اختيارات", "options", "خليني اختار", "اخليني اختار") }

        /** يريد تحريكاً؟ («فريم باي فريم»، «تحريك»، «متحرك»، «انيميشن»، «حركه») */
        fun wantsAnimation(text: String?): Boolean { val n = Composer.norm(text ?: ""); return has(n, "فريم", "فريمات", "frame", "frames", "انيميشن", "انميشن", "انمي متحرك", "تحريك", "متحرك", "متحركه", "حركه", "حرك", "animate", "animation", "animated", "gif", "كارتون متحرك") }

        /**
         * الخيارات كما فهمها أدومي من الجملة نفسها بلا بطاقة: الحركة (فريم باي فريم مع الفعل)، الأسلوب، الاتجاه،
         * المقاس، ومشروع جديد. ما لم يُذكر يبقى تلقائياً.
         */
        fun fromText(text: String?): DrawOptions {
            val n = Composer.norm(text ?: "")
            if (n.isBlank()) return DrawOptions()
            val pose = Composer.parse(n, 1).items.firstOrNull { it.pose != null }?.pose
            val motion = if (!wantsAnimation(n) && !has(n, "يتنفس", "تنفس")) Motion.STILL else when {
                pose != null -> Motion.entries.firstOrNull { it.pose == pose } ?: Motion.BOUNCE
                has(n, "يتنفس", "تنفس", "breath", "breathing") -> Motion.BREATH
                has(n, "يلوح", "تلويح", "wave") -> Motion.WAVE
                else -> Motion.BOUNCE
            }
            val style = when {
                has(n, "كاريكاتير", "كاريكاتوري", "caricature") -> StyleMode.CARICATURE
                has(n, "مضحك", "مضحكه", "كوميدي", "funny", "comedy") -> StyleMode.COMEDY
                has(n, "انمي", "انيمي", "anime") -> StyleMode.ANIME
                has(n, "بسيط", "بسيطه", "simple") -> StyleMode.SIMPLE
                has(n, "مفصل", "مفصله", "تفاصيل", "detailed") -> StyleMode.DETAILED
                has(n, "سينمائي", "سينمائيه", "cinematic") -> StyleMode.CINEMATIC_BG
                has(n, "كلاسيكي", "تلفزيوني", "فاميلي", "family guy") -> StyleMode.CLASSIC_TV
                has(n, "حديث", "modern") -> StyleMode.MODERN
                else -> StyleMode.AUTO
            }
            val facing = if (has(n, "معكوس", "مقلوب", "مرايه", "mirrored", "mirror")) Facing.LEFT else Facing.AUTO
            val size = when {
                has(n, "عمودي", "طولي", "ستوري", "vertical", "story") -> CanvasSize.VERTICAL
                has(n, "مقاس مربع", "لوحه مربعه", "ابعاد مربعه", "حجم مربع", "square canvas", "square format") -> CanvasSize.SQUARE
                has(n, "خفيف", "صغير الحجم") -> CanvasSize.SD
                else -> CanvasSize.HD
            }
            val fresh = has(n, "مشروع جديد", "لوحه جديده", "new project") || size != CanvasSize.HD
            return DrawOptions(facing = facing, style = style, motion = motion, size = size, newProject = fresh)
        }

        val moodArabic = mapOf(Mood.HAPPY to "سعيد", Mood.CALM to "هادئ", Mood.SAD to "حزين", Mood.SURPRISED to "متفاجئ", Mood.ANGRY to "غاضب")
        /** ألوان جاهزة لخلفية سادة. */
        val papers = listOf(0xFFFFFF, 0xF3E9DC, 0xDCEBF7, 0xE6F2DC, 0xF7DCE6, 0x2B2D42)
    }
}
