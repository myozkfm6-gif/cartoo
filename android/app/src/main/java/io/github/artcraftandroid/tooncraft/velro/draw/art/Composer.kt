package io.github.artcraftandroid.tooncraft.velro.draw.art

import kotlin.math.abs
import kotlin.math.max

/** عنصر مطلوب في المشهد. [where]: "sky" أو "ground" أو null (حسب النوع). */
data class ItemSpec(val kind: String, val count: Int = 1, val colour: Int? = null, val big: Boolean = false, val small: Boolean = false, val mood: Mood = Mood.HAPPY, val hair: Int? = null, val mirror: Boolean? = null, val pose: Pose? = null)

/** وصف المشهد: الخلفية، الوقت، والعناصر. */
data class SceneSpec(val backdrop: Backdrop, val time: TimeOfDay, val items: List<ItemSpec>, val title: String, val seed: Int, val weather: Weather = Weather.CLEAR, val paper: Int? = null, val dropDecor: Boolean = false, val phase: Float = 0f, val animated: Boolean = false, val study: String? = null, val studyColour: Int? = null)

/** مجموعة ضربات وتلوينات مسماة (ترسم معاً ويُبلغ عنها كخطوة). */
data class ArtGroup(val name: String, val strokes: List<ArtStroke>)

/** المشهد الجاهز للرسم: مجموعات الخطوط بالترتيب، ثم التلوينات المؤكدة. */
data class Composition(val title: String, val groups: List<ArtGroup>, val fills: List<ResolvedFill>, val skippedFills: Int, val spec: SceneSpec)

/**
 * مؤلف المشاهد: يفهم الطلب بالعربية (والعراقية) أو الإنجليزية بلا أي نموذج ذكاء، أو يقرأ وصف مشهد
 * مختصراً من النموذج إن وُجد، ثم يرتب العناصر بعمق ومنظور ويرسم الخلفية والأشياء والشخصيات.
 */
object Composer {

    // ─────────────── الفهم ───────────────

    fun norm(t: String): String = t.lowercase()
        .replace(Regex("[\\u064B-\\u0652\\u0640]"), "")
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ى', 'ي').replace('ة', 'ه')
        .replace(Regex("[^\\p{L}\\p{N}\\s#]"), " ")
        .replace(Regex("رجل\\s+(ال)?ثلج"), "سنومان").replace(Regex("تحت\\s+(ال)?(ماء|مي|مياه|بحر)"), "قاع").replace("snow man", "snowman")
        .replace(Regex("(طائره|طياره)\\s+(ورقيه|ورق|الورق)"), "طائرهورقيه")
        // «بطريقة» (أسلوب) ليست «بطريق» (البطريق)
        .replace(Regex("(^|\\s)(ب|و)?(طريقه|طريقة)(?=\\s|$)"), "$1اسلوب")
        .replace(Regex("(^|\\s)(ب|و|ال|بال|وال)?(طائره|طياره|طيارات|طائرات)(?=\\s|$)"), "$1airplane")

    /** يزيل أدوات التعريف والعطف والجر الملتصقة: «والقطه» ← «قطه». */
    private fun stem(w: String): List<String> {
        val out = linkedSetOf(w)
        for (pre in listOf("وال", "بال", "فال", "كال", "لل", "ال", "و", "ب", "ل", "ف")) if (w.startsWith(pre) && w.length - pre.length >= 2) out.add(w.removePrefix(pre))
        // تنوين النصب: «كلباً كرتونياً» ← «كلب كرتوني»
        for (x in out.toList()) if (x.endsWith("ا") && x.length >= 4 && !x.endsWith("اا")) out.add(x.dropLast(1))
        for (x in out.toList()) {
            for (suf in listOf("ات", "ين", "ون", "ه", "ها", "ان")) if (x.endsWith(suf) && x.length - suf.length >= 2) out.add(x.removeSuffix(suf))
            // التاء المربوطة قبل الضمير: «غرفتها» ← «غرفه»، «قطتي» ← «قطه»
            for (suf in listOf("تها", "تهم", "ته", "تي", "تك")) if (x.endsWith(suf) && x.length - suf.length >= 2) out.add(x.removeSuffix(suf) + "ه")
            // المثنى المؤنث: «شجرتين» ← «شجره»، «قطتان» ← «قطه»
            for (suf in listOf("تين", "تان")) if (x.endsWith(suf) && x.length - suf.length >= 2) { val b = x.removeSuffix(suf); out.add(b + "ه"); out.add(b) }
        }
        return out.toList()
    }

    val characterKinds: Set<String> get() = characters.keys
    private val characters = mapOf(
        "cat" to listOf("قط", "قطه", "قطط", "بزون", "بزونه", "بزازين", "هر", "هره", "cat", "kitten", "kitty"),
        "dog" to listOf("كلب", "جلب", "كلاب", "جراو", "جرو", "dog", "puppy"),
        "rabbit" to listOf("ارنب", "ارانب", "rabbit", "bunny"),
        "bear" to listOf("دب", "دبدوب", "دببه", "bear", "teddy"),
        "bird" to listOf("طير", "طائر", "عصفور", "عصافير", "طيور", "bird", "birds"),
        "fish" to listOf("سمك", "سمكه", "اسماك", "fish"),
        "duck" to listOf("بطه", "بط", "بطات", "وزه", "duck", "ducks", "duckling"),
        "fox" to listOf("ثعلب", "ثعالب", "fox", "foxes"),
        "lion" to listOf("اسد", "lion", "lions"),
        "sheep" to listOf("خروف", "خرفان", "غنم", "نعجه", "sheep", "lamb"),
        "penguin" to listOf("بطريق", "بطاريق", "penguin", "penguins"),
        "frog" to listOf("ضفدع", "ضفدعه", "ضفادع", "عكروك", "frog", "frogs"),
        "panda" to listOf("باندا", "بانده", "panda"),
        "boy" to listOf("ولد", "صبي", "طفل", "ولدين", "اطفال", "boy", "kid", "child"),
        "girl" to listOf("بنت", "بنيه", "طفله", "فتاه", "girl"),
        "adomi" to listOf("ادومي", "نفسك", "روحك", "حالك", "صورتك", "شكلك", "yourself", "adomi"),
        "robot" to listOf("روبوت", "رجل_الي", "robot", "android"),
    )
    private val props = mapOf(
        "house" to listOf("بيت", "بيوت", "منزل", "دار", "house", "home", "cottage"),
        "tree" to listOf("شجر", "شجره", "اشجار", "نخله", "tree", "trees"),
        "pine" to listOf("صنوبر", "pine"),
        "flower" to listOf("ورد", "ورده", "زهره", "زهور", "ورود", "flower", "flowers", "rose"),
        "car" to listOf("سياره", "سيارات", "سيارة", "car", "cars"),
        "castle" to listOf("قلعه", "قصر", "castle", "palace"),
        "boat" to listOf("قارب", "سفينه", "مركب", "boat", "ship", "sailboat"),
        "balloon" to listOf("منطاد", "بالون", "balloon"),
        "heart" to listOf("قلب", "heart"),
        "apple" to listOf("تفاحه", "تفاح", "apple"),
        "rock" to listOf("صخره", "حجر", "صخور", "rock", "stone"),
        "bush" to listOf("شجيره", "شجيرات", "bush"),
        "fence" to listOf("سياج", "سور", "fence"),
        "rainbow" to listOf("قوس", "قزح", "rainbow"),
        "cactus" to listOf("صبار", "cactus"),
        "pyramid" to listOf("هرم", "اهرام", "pyramid"),
        "star" to listOf("نجمه", "star"),
        "snowman" to listOf("سنومان", "snowman"),
        "mushroom" to listOf("فطر", "فطريات", "فطره", "عرهون", "mushroom", "mushrooms"),
        "umbrella" to listOf("مظله", "شمسيه", "umbrella"),
        "butterfly" to listOf("فراشه", "فراشات", "فراشتين", "butterfly", "butterflies"),
        "kite" to listOf("kite", "طائرهورقيه"),
        "ball" to listOf("كره", "كرات", "طوبه", "ball", "football"),
        "cake" to listOf("كيكه", "كعكه", "كيك", "تورته", "cake", "birthday"),
        "airplane" to listOf("airplane", "plane", "aeroplane", "jet"),
        "cloud" to listOf("غيمه", "غيوم", "سحاب", "سحابه", "cloud", "clouds"),
    )
    /** طلبات الدراسة: تُرسم على ورقة بيضاء بخطوات البناء بدل مشهد كامل. */
    private val studyWords = linkedMapOf(
        "study_walk" to listOf("دوره_مشي", "walkcycle", "walk_cycle"),
        "study_run" to listOf("دوره_ركض", "runcycle", "run_cycle"),
        "study_sheet" to listOf("ورقه_شخصيه", "modelsheet", "model_sheet", "وضعيات", "poses", "turnaround"),
        "study_expressions" to listOf("تعابير", "تعبيرات", "انفعالات", "expressions", "expression"),
        "study_mouths" to listOf("فم", "افواه", "شفايف", "شفاه", "مخارج", "mouth", "mouths", "lips", "lipsync", "visemes"),
        "study_eye" to listOf("عين", "عيون", "عينين", "عيني", "eye", "eyes"),
        "study_nose" to listOf("انف", "خشم", "nose", "noses"),
        "study_hand" to listOf("يد", "ايد", "كف", "اصابع", "ايدين", "يدين", "hand", "hands"),
        "study_head" to listOf("راس", "رأس", "جمجمه", "لوميس", "head", "loomis", "skull"),
        "study_face" to listOf("وجه", "وجوه", "ملامح", "face", "faces"),
        "study_perspective" to listOf("منظور", "تلاشي", "perspective", "vanishing"),
        "study_shapes" to listOf("اشكال", "اشكال_اساسيه", "shapes"),
        "study_circle" to listOf("دائره", "دايره", "circle"),
        "study_square" to listOf("مربع", "square"),
        "study_triangle" to listOf("مثلث", "triangle"),
        "study_line" to listOf("خط", "منحني", "line", "curve"),
    )

    /** نوع الدراسة المطلوب من النص (أو null). */
    fun studyOf(text: String): String? {
        val t = norm(text).replace(Regex("دوره\\s+(ال)?مشي|دورات\\s+(ال)?مشي"), "دوره_مشي").replace(Regex("دوره\\s+(ال)?ركض"), "دوره_ركض")
            .replace(Regex("walk\\s+cycle"), "walkcycle").replace(Regex("run\\s+cycle"), "runcycle").replace(Regex("model\\s+sheet"), "modelsheet")
            .replace(Regex("ورقه\\s+(ال)?شخصيه"), "ورقه_شخصيه").replace(Regex("اشكال\\s+(ال)?اساسيه"), "اشكال_اساسيه")
        val toks = t.split(Regex("\\s+")).filter { it.isNotBlank() }.map { stem(it) }
        return studyWords.entries.firstOrNull { (_, l) -> toks.any { v -> v.any { it in l } } }?.key
    }

    private val backdrops = mapOf(
        Backdrop.RIVER to listOf("نهر", "انهار", "شلال", "شلالات", "جدول", "ساقيه", "river", "waterfall", "stream", "creek"),
        Backdrop.UNDERWATER to listOf("تحت الماء", "تحت_الماء", "قاع", "قاع البحر", "مرجان", "شعاب", "underwater", "seabed", "coral", "reef"),
        Backdrop.LAKE to listOf("بحيره", "بحيرات", "lake", "pond", "بركه"),
        Backdrop.SEA to listOf("بحر", "شاطئ", "شاطي", "محيط", "sea", "beach", "ocean"),
        Backdrop.CITY to listOf("مدينه", "مدن", "شارع", "عماره", "عمارات", "city", "street", "town"),
        Backdrop.FOREST to listOf("غابه", "غابات", "forest", "woods", "jungle"),
        Backdrop.MOUNTAINS to listOf("جبل", "جبال", "mountain", "mountains"),
        Backdrop.ROOM to listOf("غرفه", "غرف", "غرفتي", "room", "bedroom", "indoors"),
        Backdrop.VILLAGE to listOf("قريه", "ريف", "مزرعه", "village", "farm", "countryside"),
        Backdrop.DESERT to listOf("صحراء", "صحرا", "رمل", "كثبان", "desert", "dunes"),
        Backdrop.SNOW to listOf("ثلج", "ثلوج", "شتاء", "شتا", "snow", "winter"),
        Backdrop.SPACE to listOf("فضاء", "فضا", "كواكب", "كوكب", "space", "planet", "galaxy"),
        Backdrop.MEADOW to listOf("حديقه", "حدائق", "مرج", "حقل", "عشب", "garden", "meadow", "park", "field", "grass"),
        Backdrop.CASTLE to listOf(),
    )
    /** كلمات عامة بلا نوع محدد: يختار أدومي حيواناً أو شخصية، أو منظراً طبيعياً. */
    private val generics = mapOf(
        "animal" to listOf("حيوان", "حيوانات", "حيوانه", "حيوانا", "animal", "animals", "pet"),
        "person" to listOf("شخصيه", "شخص", "انسان", "بطل", "بطله", "person", "character", "hero"),
        "sky" to listOf("شمس", "مشمس", "مشمسه", "سماء", "سما", "sun", "sunny", "sky"),
        "scenery" to listOf("منظر", "مناظر", "طبيعه", "طبيعي", "خلفيه", "landscape", "scenery", "nature", "background"),
    )
    private val times = mapOf(
        TimeOfDay.NIGHT to listOf("ليل", "ليلي", "ليليه", "مساء", "قمر", "نجوم", "night", "moon", "stars", "evening"),
        TimeOfDay.SUNSET to listOf("غروب", "شروق", "مغرب", "عصر", "sunset", "sunrise", "dusk", "dawn"),
    )
    private val weathers = mapOf(
        Weather.RAIN to listOf("مطر", "ممطر", "ممطره", "امطار", "تمطر", "مطري", "rain", "rainy", "raining", "storm"),
        Weather.SNOWFALL to listOf("يتساقط", "تساقط", "ثلجي", "snowing", "snowfall", "snowflakes"),
    )
    private val moods = mapOf(
        Mood.SAD to listOf("حزين", "حزينه", "زعلان", "زعلانه", "يبكي", "sad", "crying"),
        Mood.SURPRISED to listOf("متفاجئ", "مندهش", "مصدوم", "surprised", "shocked"),
        Mood.ANGRY to listOf("غاضب", "غضبان", "معصب", "زعلان", "angry", "mad"),
        Mood.CALM to listOf("هادئ", "هادي", "نايم", "calm", "sleepy"),
        Mood.HAPPY to listOf("سعيد", "فرحان", "فرحانه", "مرح", "مرحه", "يضحك", "مبتسم", "happy", "smiling", "cheerful", "cute", "لطيف", "لطيفه"),
    )
    /** أفعال الوضعيات: «أدومي ياكل»، «ولد نايم»، «يرقص». */
    val poses = linkedMapOf(
        Pose.SLEEP to listOf("نايم", "نائم", "ينام", "نوم", "نايمه", "نائمه", "تنام", "sleep", "sleeping", "asleep"),
        Pose.EAT to listOf("ياكل", "يأكل", "ياكله", "تاكل", "اكل", "ياكلون", "طعام", "اكله", "يتغدى", "يتعشى", "يفطر", "eat", "eating", "lunch", "dinner"),
        Pose.READ to listOf("يقرا", "يقرأ", "تقرا", "قراءه", "يدرس", "read", "reading", "book", "كتاب"),
        Pose.SIT to listOf("قاعد", "قاعده", "جالس", "جالسه", "يجلس", "تجلس", "كرسي", "sit", "sitting", "seated", "chair"),
        Pose.DANCE to listOf("يرقص", "ترقص", "رقص", "رقصه", "يرقصون", "dance", "dancing"),
        Pose.RUN to listOf("يركض", "تركض", "ركض", "يركظ", "ركظ", "يجري", "run", "running"),
        Pose.WALK to listOf("يمشي", "تمشي", "مشي", "يتمشى", "يتمشا", "walk", "walking"),
        Pose.JUMP to listOf("يقفز", "تقفز", "قفز", "يطفر", "jump", "jumping"),
        Pose.THINK to listOf("يفكر", "تفكر", "تفكير", "يفكر", "think", "thinking", "wondering"),
        Pose.LAUGH to listOf("يضحك", "تضحك", "ضحك", "ضحكه", "يكركر", "laugh", "laughing"),
        Pose.SING to listOf("يغني", "تغني", "غناء", "اغنيه", "يغنى", "sing", "singing"),
        Pose.DRAW to listOf("يرسم", "ترسم", "رسام", "يلون", "painting", "drawing", "artist"),
        Pose.WAVE to listOf("يلوح", "تلوح", "يسلم", "تسلم", "يأشر", "يؤشر", "wave", "waving", "hello", "greeting"),
        Pose.SAD to listOf("يبكي", "تبكي", "بكاء", "cry", "crying"),
        Pose.ANGRY to listOf("معصب", "معصبه", "يعصب", "زعلان"),
        Pose.SURPRISED to listOf("مصدوم", "مندهش", "انصدم"),
    )
    private val numbers = mapOf("اثنين" to 2, "اثنان" to 2, "ثنين" to 2, "زوج" to 2, "two" to 2, "ثلاث" to 3, "ثلاثه" to 3, "three" to 3, "اربع" to 4, "اربعه" to 4, "four" to 4, "خمس" to 5, "خمسه" to 5, "five" to 5, "كثير" to 4, "مجموعه" to 3, "many" to 4)

    /** هل يعرف المؤلف شيئاً في الطلب؟ (شخصية، شيء، أو خلفية) */
    fun understands(text: String): Boolean = parse(text).let { it.study != null || it.items.isNotEmpty() || it.backdrop != Backdrop.MEADOW || mentionsBackdrop(text) || words(text).any { w -> generics.values.any { w in it } } }

    private fun mentionsBackdrop(text: String): Boolean = words(text).any { w -> backdrops.values.any { l -> l.contains(w) } }

    private fun words(text: String): List<String> = norm(text).split(Regex("\\s+")).filter { it.isNotBlank() }.flatMap { stem(it) }

    fun parse(text: String, seed: Int = text.hashCode()): SceneSpec {
        val toks = norm(text).split(Regex("\\s+")).filter { it.isNotBlank() }
        fun match(map: Map<String, List<String>>, w: String) = map.entries.firstOrNull { (_, l) -> stem(w).any { it in l } }?.key
        var backdrop: Backdrop? = null
        var time = TimeOfDay.DAY
        var weather = Weather.CLEAR
        var mood = Mood.HAPPY
        var pose: Pose? = null
        val items = LinkedHashMap<String, ItemSpec>()
        var pendingCount = 1
        var pendingColour: Int? = null
        var lastKind: String? = null
        var big = false; var small = false
        var hairWindow = 0; var pendingHair: Int? = null
        for (raw in toks) {
            val variants = stem(raw)
            variants.firstNotNullOfOrNull { numbers[it] ?: it.toIntOrNull()?.takeIf { n -> n in 2..6 } }?.let { pendingCount = it; continue }
            backdrops.entries.firstOrNull { (_, l) -> variants.any { it in l } }?.let { if (backdrop == null || backdrop == Backdrop.MEADOW) backdrop = it.key }
            times.entries.firstOrNull { (_, l) -> variants.any { it in l } }?.let { time = it.key }
            weathers.entries.firstOrNull { (_, l) -> variants.any { it in l } }?.let { weather = it.key }
            moods.entries.firstOrNull { (_, l) -> variants.any { it in l } }?.let { mood = it.key }
            if (pose == null || pose == Pose.SIT) poses.entries.firstOrNull { (_, l) -> variants.any { it in l } }?.let { pose = it.key }
            if (variants.any { it in setOf("كبير", "كبيره", "ضخم", "عملاق", "big", "huge", "giant") }) big = true
            if (variants.any { it in setOf("صغير", "صغيره", "صغار", "small", "little", "tiny") }) small = true
            val colour = variants.firstNotNullOfOrNull { Palettes.named[it] }
            // «شعرها أشقر» / «بشعر أحمر»: اللون التالي للشعر لا للملابس
            if (variants.any { it in setOf("شعر", "شعرها", "شعره", "hair", "haired") }) { hairWindow = 3; continue }
            val blonde = variants.any { it in setOf("اشقر", "شقرا", "شقراء", "blonde", "blond") }
            if (hairWindow > 0) hairWindow--
            if ((hairWindow > 0 || blonde) && colour != null) {
                hairWindow = 0
                val lk = lastKind
                if (lk != null) items[lk] = items[lk]!!.copy(hair = colour) else pendingHair = colour
                continue
            }
            // كلمة عامة: «حيوان» أو «شخصية»: أدومي يختار نوعاً مناسباً بنفسه (ثابت لنفس الطلب)
            val generic = variants.firstNotNullOfOrNull { v -> generics.entries.firstOrNull { v in it.value }?.key }
            val direct = match(characters, raw) ?: match(props, raw)
            val kind = direct ?: generic?.let { g ->
                val pool = when (g) {
                    "animal" -> listOf("cat", "dog", "rabbit", "bear", "fox", "duck", "panda", "penguin", "lion", "sheep")
                    "person" -> listOf("girl", "boy")
                    else -> emptyList()
                }.filter { it !in items }
                pool.getOrNull(Math.floorMod(seed, pool.size.coerceAtLeast(1)))
            }
            if (generic == "scenery" && backdrop == null) backdrop = Backdrop.MOUNTAINS
            if (kind != null) {
                // «قطتين» = اثنتان
                val dual = direct != null && (raw.endsWith("ين") || raw.endsWith("ان")) && kind !in setOf("boy", "snowman") && pendingCount == 1 && raw.length > 4
                val count = if (dual) 2 else pendingCount
                val prev = items[kind]
                items[kind] = ItemSpec(kind, max(count, prev?.count ?: 1), pendingColour ?: prev?.colour, big || prev?.big == true, small || prev?.small == true, hair = pendingHair ?: prev?.hair)
                pendingHair = null
                lastKind = kind; pendingCount = 1; pendingColour = null; big = false; small = false
            } else if (colour != null) {
                // اللون بعد الاسم (قطة برتقالية) أو قبله (برتقالي قطة)
                val lk = lastKind
                if (lk != null && items[lk]?.colour == null) items[lk] = items[lk]!!.copy(colour = colour) else pendingColour = colour
            } else if (big || small) {
                val lk = lastKind
                if (lk != null) { items[lk] = items[lk]!!.copy(big = items[lk]!!.big || big, small = items[lk]!!.small || small); big = false; small = false }
            }
        }
        // القلعة فوق جبل تحتاج خلفية الجبال
        if ("castle" in items && (backdrop == null || backdrop == Backdrop.MOUNTAINS)) backdrop = Backdrop.CASTLE
        if ("fish" in items && backdrop == null) backdrop = Backdrop.SEA
        if ("boat" in items && backdrop == null) backdrop = Backdrop.SEA
        if (("cactus" in items || "pyramid" in items) && backdrop == null) backdrop = Backdrop.DESERT
        if (("snowman" in items || "penguin" in items) && backdrop == null) backdrop = Backdrop.SNOW
        if ("frog" in items && backdrop == null) backdrop = Backdrop.LAKE
        if ("mushroom" in items && backdrop == null) backdrop = Backdrop.FOREST
        if ("umbrella" in items && weather == Weather.CLEAR) weather = Weather.RAIN
        if ("star" in items && time == TimeOfDay.DAY && backdrop != Backdrop.SPACE) time = TimeOfDay.NIGHT
        // فعل بلا شخصية («ارسم نايم») ← أدومي هو من يفعله
        if (pose != null && items.keys.none { it in characters }) items["adomi"] = ItemSpec("adomi")
        val withMood = items.values.map { if (it.kind in characters) it.copy(mood = mood, pose = pose) else it }
        // «ارسم نفسك»: أدومي وحده على خلفية بسيطة كما في صورته المرجعية
        val bd = backdrop ?: if (items.keys == setOf("adomi") && pose == null) Backdrop.PLAIN
            else if (pose in setOf(Pose.SLEEP, Pose.EAT, Pose.READ, Pose.SIT, Pose.DRAW, Pose.SING) && items.keys.any { it in characters }) Backdrop.ROOM else Backdrop.MEADOW
        // الشتاء يتساقط فيه الثلج، والمطر لا يكون في الفضاء ولا داخل الغرفة
        if (bd == Backdrop.SNOW && weather == Weather.CLEAR) weather = Weather.SNOWFALL
        if (bd == Backdrop.SPACE || bd == Backdrop.ROOM || bd == Backdrop.UNDERWATER) weather = Weather.CLEAR
        // «ارسم العين» / «دورة مشي» / «ورقة تعابير»: دراسة على ورقة بيضاء. الدراسات التي موضوعها أدومي تقبل وجوده في الطلب،
        // وغيرها لا تُختار إلا حين لا يوجد في الطلب شخصية ولا شيء («قطة بعيون زرق» تبقى قطة).
        val study = studyOf(text)
        val adomiStudy = study in setOf("study_walk", "study_run", "study_sheet", "study_expressions")
        if (study != null && (items.isEmpty() || (adomiStudy && items.keys.all { it == "adomi" }) || study == "study_sheet" || (backdrop == null && items.keys.all { it == "adomi" } && pose == null))) {
            val colour = toks.firstNotNullOfOrNull { w -> stem(w).firstNotNullOfOrNull { Palettes.named[it] } }
            return SceneSpec(Backdrop.PLAIN, TimeOfDay.DAY, emptyList(), text.trim().take(40), seed, paper = 0xFFFFFF, study = study, studyColour = colour)
        }
        return SceneSpec(bd, time, withMood, text.trim().take(40), seed, weather)
    }

    /**
     * وصف مشهد من النموذج (اختياري)، أسطر بسيطة لا يصعب على النماذج الصغيرة:
     * SCENE <meadow|mountains|forest|sea|city|village|desert|snow|space|castle|plain|room> <day|sunset|night>
     * ITEM <kind> [count] [#RRGGBB|colour name] [big|small] [happy|sad|surprised|angry|calm]
     */
    fun parseSpec(reply: String, fallbackTitle: String, seed: Int): SceneSpec? {
        var bd: Backdrop? = null; var time = TimeOfDay.DAY; var weather = Weather.CLEAR
        val items = ArrayList<ItemSpec>()
        val known = characters.keys + props.keys
        for (line0 in reply.lines()) {
            val parts = line0.trim().trimStart('-', '*', ' ').split(Regex("\\s+"))
            when (parts.firstOrNull()?.uppercase()) {
                "SCENE" -> {
                    bd = parts.getOrNull(1)?.let { n -> Backdrop.entries.firstOrNull { it.name.equals(n, true) } } ?: bd
                    time = parts.getOrNull(2)?.let { n -> TimeOfDay.entries.firstOrNull { it.name.equals(n, true) } } ?: time
                }
                "WEATHER" -> weather = parts.getOrNull(1)?.let { n -> when (n.lowercase()) { "rain" -> Weather.RAIN; "snow", "snowfall" -> Weather.SNOWFALL; else -> Weather.CLEAR } } ?: weather
                "ITEM" -> {
                    val kind = parts.getOrNull(1)?.lowercase() ?: continue
                    if (kind !in known) continue
                    var count = 1; var colour: Int? = null; var big = false; var small = false; var mood = Mood.HAPPY
                    for (a in parts.drop(2)) {
                        val l = a.lowercase()
                        when {
                            l.toIntOrNull() != null -> count = l.toInt().coerceIn(1, 6)
                            l.startsWith("#") && l.length == 7 -> colour = l.drop(1).toIntOrNull(16)
                            Palettes.named.containsKey(norm(l).trim()) -> colour = Palettes.named[norm(l).trim()]
                            l == "big" -> big = true
                            l == "small" -> small = true
                            else -> Mood.entries.firstOrNull { it.name.equals(l, true) }?.let { mood = it }
                        }
                    }
                    items.add(ItemSpec(kind, count, colour, big, small, mood))
                }
            }
        }
        if (bd == null && items.isEmpty()) return null
        val b = bd ?: Backdrop.MEADOW
        if (b == Backdrop.SNOW && weather == Weather.CLEAR) weather = Weather.SNOWFALL
        if (b == Backdrop.SPACE || b == Backdrop.ROOM || b == Backdrop.UNDERWATER) weather = Weather.CLEAR
        return SceneSpec(b, time, items, fallbackTitle.take(40), seed, weather)
    }

    /** تعليمات للنموذج لكتابة وصف المشهد. */
    fun specPrompt(): String = """You choose the composition of a 2D anime-style picture. A drawing engine draws everything; you only pick from its library.
Reply ONLY with lines, no other text:
SCENE <meadow|mountains|forest|sea|city|village|desert|snow|space|castle|plain|room|river|underwater|lake> <day|sunset|night>
WEATHER <clear|rain|snow>   (optional)
ITEM <kind> [count 1-6] [colour #RRGGBB] [big|small] [happy|sad|surprised|angry|calm]
Kinds: ${(characters.keys + props.keys).joinToString(" ")}
Rules: one SCENE line; 1 to 6 ITEM lines; the main character first; match the user's request (characters, colours, mood, time of day)."""

    // ─────────────── الرسم ───────────────

    fun compose(spec: SceneSpec, width: Float = 1000f, height: Float = 562.5f): Composition = finish(spec, draw(spec, width, height))

    /** المقدمة (الشخصيات) والخلفية منفصلتان: الخلفية كاملة بلا شخصيات، والشخصيات بتلوين محسوب على خطوطها وحدها. */
    data class Layered(val background: Composition, val actors: Composition)

    fun composeLayered(spec: SceneSpec, width: Float = 1000f, height: Float = 562.5f): Layered {
        val human = spec.items.any { it.kind in setOf("girl", "boy", "adomi", "robot") }
        val bgSpec = spec.copy(items = spec.items.filter { it.kind !in characters.keys && !(human && it.kind == "umbrella") })
        val bg = compose(bgSpec, width, height)
        val full = draw(spec, width, height)
        val idx = full.actorStrokes.flatMap { it.toList() }.toSet()
        val seeds = full.actorFills.flatMap { r -> r.map { full.fills[it] } }
        val strokes = full.strokes.filterIndexed { i, _ -> i in idx }
        val res = FillResolver(width, height)
        res.draw(strokes)
        val (fills, skipped) = res.resolve(seeds)
        val pockets = res.pockets(minArea = 6f, seeds = seeds)
        return Layered(bg, Composition(spec.title, groupsOf(strokes), fills + pockets, skipped, spec))
    }

    private fun finish(spec: SceneSpec, pen: Pen): Composition {
        val res = FillResolver(pen.width, pen.height)
        // خطوط الإرشاد الزرقاء في الدراسات لا تحبس التلوين
        res.draw(if (spec.study != null) pen.strokes.filter { it.colour != Studies.GUIDE } else pen.strokes)
        val (fills, skipped) = res.resolve(pen.fills)
        val pockets = res.pockets(minArea = 6f, seeds = pen.fills)
        return Composition(spec.title, groupsOf(pen.strokes), fills + pockets, skipped, spec)
    }

    private fun groupsOf(strokes: List<ArtStroke>): List<ArtGroup> {
        val groups = ArrayList<ArtGroup>()
        for (s in strokes) {
            val last = groups.lastOrNull()
            if (last != null && last.name == s.group) groups[groups.size - 1] = last.copy(strokes = last.strokes + s) else groups.add(ArtGroup(s.group, listOf(s)))
        }
        return groups
    }

    private var phase = 0f
    private var animated = false

    private fun draw(spec: SceneSpec, width: Float, height: Float): Pen {
        phase = spec.phase; animated = spec.animated
        val pen = Pen(width, height, spec.seed)
        spec.study?.let { Studies.draw(pen, it, width, height, spec.studyColour); return pen }
        // قوس قزح يُرسم مع السماء قبل الجبال
        val castle = spec.items.firstOrNull { it.kind == "castle" }
        val stage = Backgrounds.draw(pen, spec.backdrop, spec.time,
            if (castle != null && spec.backdrop == Backdrop.CASTLE) { p, pk, pal -> Props.castle(p, pk.x, pk.y + 4f, if (castle.big) 0.75f else 0.6f, pal) } else null, spec.weather, spec.paper)
        val sky = spec.items.filter { it.kind in setOf("rainbow", "cloud", "star", "balloon", "butterfly", "kite", "airplane") }
        val ground = spec.items.filter { it !in sky }.toMutableList()
        // الغابة بلا أشجار ليست غابة: نضيف صفاً من الأشجار في العمق إن لم يطلبها المستخدم
        if (spec.backdrop == Backdrop.FOREST) {
            if (ground.none { it.kind == "pine" }) ground.add(ItemSpec("pine", 3))
            if (ground.none { it.kind == "tree" }) ground.add(ItemSpec("tree", 2))
        }
        if (spec.backdrop == Backdrop.SNOW && ground.none { it.kind == "pine" }) ground.add(ItemSpec("pine", 2))
        for (it in sky) drawSkyItem(pen, stage, it)
        // الطقس قبل الشخصيات والأشياء: تحجبه أجسامها فلا تقع قطرة على وجه
        if (spec.weather != Weather.CLEAR) pen.named(if (spec.weather == Weather.RAIN) "المطر" else "الثلج المتساقط") { Backgrounds.weather(pen, spec.weather, width, height) }
        layout(pen, stage, ground)
        // الأسلوب البسيط: بلا خطوط زخرفية (لا تغلق مناطق التلوين، فحذفها لا يكسر التلوين)
        if (spec.dropDecor) {
            val keep = pen.strokes.withIndex().filter { it.value.structural }.map { it.index }
            val remap = HashMap<Int, Int>(); keep.forEachIndexed { k, i -> remap[i] = k }
            val ranges = pen.actorStrokes.map { r -> r.mapNotNull { remap[it] } }.filter { it.isNotEmpty() }.map { it.first()..it.last() }
            val kept = keep.map { pen.strokes[it] }
            pen.strokes.clear(); pen.strokes.addAll(kept)
            pen.actorStrokes.clear(); pen.actorStrokes.addAll(ranges)
        }
        inkOutlines(pen)
        return pen
    }

    /**
     * الخطوط الخارجية بالأسود (أسلوب الكرتون التلفزيوني): كل خط بنية ملوّن يصير أسود، إلا «الفواصل الخفية»
     * التي لونها لون التلوين نفسه (حدود طبقات السماء، توهج الشمس، الخدود، لمعات العين). الخطوط الزخرفية
     * (العشب، تموج الماء، المطر) تبقى بألوانها.
     */
    fun inkOutlines(pen: Pen) {
        val fillColours = pen.fills.map { it.colour }.toHashSet()
        for (i in pen.strokes.indices) {
            val s = pen.strokes[i]
            if (s.structural && s.colour != Pen.INK && s.colour !in fillColours) pen.strokes[i] = s.copy(colour = Pen.INK)
        }
    }

    private fun drawSkyItem(p: Pen, st: Stage, it: ItemSpec) {
        val w = st.w
        repeat(it.count) { k ->
            val x = w * (0.2f + 0.6f * ((k + 0.5f) / it.count)) + (p.rnd.nextFloat() - 0.5f) * 60f
            when (it.kind) {
                // قوس قزح خلف كل شيء: يُرسم ويحجبه ما يأتي بعده
                "rainbow" -> Props.rainbow(p, w * 0.5f, st.horizon + 40f, w * 0.42f)
                "cloud" -> Backgrounds.cloud(p, x, 70f + p.rnd.nextFloat() * st.horizon * 0.3f, 150f, 66f, st.pal.cloud, st.pal.cloudShade)
                "star" -> Props.star(p, x, 40f + p.rnd.nextFloat() * st.horizon * 0.4f + 30f, if (it.big) 34f else 22f, it.colour ?: 0xF5D33B)
                "balloon" -> Props.balloon(p, x, st.horizon * (0.55f + 0.25f * p.rnd.nextFloat()), if (it.big) 0.9f else 0.6f, it.colour ?: 0xE0453A)
                // الفراشات على الجانبين فوق العشب، لا خلف رأس الشخصية في الوسط
                "butterfly" -> Props.butterfly(p, w * (if (k % 2 == 0) 0.08f + 0.27f * p.rnd.nextFloat() else 0.65f + 0.27f * p.rnd.nextFloat()), st.horizon * (0.55f + 0.35f * p.rnd.nextFloat()), if (it.big) 1.2f else 0.8f, it.colour ?: listOf(0xF29BB5, 0xF7A541, 0x8FB8F0, 0xB99BE6)[k % 4])
                "airplane" -> Props.airplane(p, x, 62f + 30f * p.rnd.nextFloat(), if (it.big) 1.1f else 0.75f, it.colour ?: 0xF2F2F2)
                "kite" -> Props.kite(p, x, st.horizon * (0.25f + 0.2f * p.rnd.nextFloat()), if (it.big) 1.3f else 0.9f, it.colour ?: 0xE0453A)
            }
        }
    }

    private data class Placed(val spec: ItemSpec, val x: Float, val base: Float, val scale: Float, val flip: Boolean, val halfW: Float)

    /** يوزع العناصر: الشخصيات في المقدمة، المباني والأشجار في الوسط، ولا تتراكب قدر الإمكان. */
    private fun layout(p: Pen, st: Stage, items: List<ItemSpec>) {
        val w = st.w
        val chars = items.filter { it.kind in characters.keys }
        val others = items.filter { it.kind !in characters.keys }
        val placed = ArrayList<Placed>()
        val taken = ArrayList<Pair<Float, Float>>()   // مدى أفقي مشغول في المقدمة
        fun free(x: Float, hw: Float) = taken.none { (a, b) -> x + hw > a && x - hw < b }

        // القلعة على القمة
        others.filter { it.kind == "castle" }.forEach { c ->
            val pk = st.peak
            if (pk != null && st.kind == Backdrop.CASTLE) Unit   // رُسمت مع الجبال على القمة
            else if (pk != null) placed.add(Placed(c, pk.x, pk.y + 6f, if (c.big) 0.75f else 0.55f, false, 60f))
            else placed.add(Placed(c, w * 0.5f, st.baseAt(w * 0.5f, 0.05f), if (c.big) 0.9f else 0.7f, false, 70f))
        }
        // الأشياء الوسطى: بيوت، أشجار، سيارات... موزعة على الجانبين وفي العمق
        // المظلة تحملها أول شخصية بشرية إن وُجدت، وإلا تُرسم وحدها
        val holder = chars.firstOrNull { it.kind in setOf("girl", "boy", "adomi", "robot") }
        val umbrella = others.firstOrNull { it.kind == "umbrella" }?.takeIf { holder != null }
        val mids = others.filter { it.kind != "castle" && it !== umbrella }.flatMap { s -> List(s.count) { s } }
        val slots = listOf(0.14f, 0.86f, 0.3f, 0.7f, 0.06f, 0.94f, 0.42f, 0.58f)
        for ((i, s) in mids.withIndex()) {
            val tx = w * slots[i % slots.size] + (p.rnd.nextFloat() - 0.5f) * 30f
            val depth = when (s.kind) { "house", "castle", "pine", "tree" -> 0.08f + 0.18f * p.rnd.nextFloat(); "boat" -> 0f; else -> 0.35f + 0.45f * p.rnd.nextFloat() }
            val base = if (s.kind == "boat" && st.kind == Backdrop.SEA) st.horizon + 50f + 30f * p.rnd.nextFloat()
                else if (s.kind == "boat" && st.kind == Backdrop.LAKE) st.horizon + 70f + 30f * p.rnd.nextFloat() else if (st.floating) st.h * (0.35f + 0.4f * p.rnd.nextFloat()) else st.baseAt(tx, depth)
            var sc = st.scaleAt(base) * when (s.kind) { "house" -> 0.95f; "tree", "pine" -> 1.05f; "car" -> 0.75f; "flower" -> 1.6f; "boat" -> 0.7f; "rock" -> 0.8f; "fence" -> 0.9f; "heart", "apple" -> 0.9f; "ball" -> 0.8f; "cake" -> 0.9f; "pyramid" -> 2.2f; "cactus" -> 0.9f; "bush" -> 0.9f; else -> 1f }
            if (s.big) sc *= 1.35f
            if (s.small) sc *= 0.7f
            placed.add(Placed(s, tx, base, sc, i % 2 == 1, 70f * sc))
        }
        // الشخصيات في المقدمة متباعدة
        val actors = chars.flatMap { s -> List(s.count) { s } }
        val n = actors.size
        for ((i, s) in actors.withIndex()) {
            val tx0 = if (n == 1) w * 0.5f else w * (0.28f + 0.44f * i / (n - 1).coerceAtLeast(1))
            val depth = if (st.floating) 0f else 0.55f + 0.25f * ((i % 2).toFloat())
            val base = if (s.kind == "fish" && st.kind == Backdrop.UNDERWATER) st.h * (0.32f + 0.3f * ((i * 0.37f) % 1f)) + 40f
            else if (s.kind == "fish" && st.kind == Backdrop.SEA) st.horizon + (st.h * 0.78f - st.horizon) * (0.55f + 0.3f * (i % 2)) + 20f
            else if (s.kind == "bird" && i > 0) st.horizon * (0.5f + 0.3f * p.rnd.nextFloat())
            else if (st.floating) st.h * 0.85f
            else st.baseAt(tx0, depth)
            val sizeK = when (s.kind) { "adomi" -> 0.85f; "bird" -> 0.7f; "fish" -> 0.7f; "duck" -> 0.8f; "frog" -> 0.75f; "boy", "girl" -> 1.1f; else -> 1f }
            var sc = (if (st.floating || st.kind == Backdrop.UNDERWATER) 1.05f else st.scaleAt(base) * 1.05f) * sizeK * (if (n > 2) 0.8f else 1f)
            if (s.big) sc *= 1.25f
            if (s.small) sc *= 0.7f
            // صورة أدومي الذاتية: يملأ ارتفاع اللوحة تقريباً
            val tall = AdomiRig.heightOf(s.pose ?: Pose.STAND)
            if (s.kind == "adomi" && n == 1 && st.kind == Backdrop.PLAIN) sc = (base - 20f) / tall * (if (s.small) 0.7f else 1f)
            // أدومي بوضعية فيها سرير أو طاولة أو حامل رسم: أعرض، فلا يخرج من اللوحة
            if (s.kind == "adomi" && s.pose in setOf(Pose.SLEEP, Pose.EAT, Pose.DRAW)) sc = minOf(sc, w * (if (n == 1) 0.78f else 0.45f) / (600f * 0.74f), (base - 20f) / tall)
            var tx = tx0
            val hw = 75f * sc
            var tries = 0
            while (!free(tx, hw) && tries < 8) { tx += if (tx < w / 2f) hw else -hw; tries++ }
            taken.add(tx - hw to tx + hw)
            placed.add(Placed(s, tx, base, sc, s.mirror ?: (n > 1 && tx > w / 2f), hw))
        }
        // من الخلف للأمام: الأعلى قاعدةً أولاً
        for (pl in placed.sortedBy { it.base }) p.actor0(pl.spec.kind in characters.keys) {
            if (umbrella != null && pl.spec === holder) {
                // يد الشخصية تمسك العصا والقبة فوق الرأس؛ تُرسم قبل الشخصية فلا تمر العصا فوق وجهها
                val hx = pl.x + (if (pl.flip) -44f else 44f) * pl.scale
                val su = pl.scale * 1.4f
                Props.umbrella(p, hx, pl.base - 68f * pl.scale + 20f * su, su, umbrella.colour ?: 0x4F8FE0)
            }
            drawItem(p, st, pl)
        }
    }

    private inline fun Pen.actor0(isActor: Boolean, crossinline block: () -> Unit) { if (isActor) actor { block() } else block() }

    private fun drawItem(p: Pen, st: Stage, pl: Placed) {
        val s = pl.spec; val x = pl.x; val y = pl.base; val sc = pl.scale
        val pal = st.pal
        when (s.kind) {
            "house" -> Props.house(p, x, y, sc, pal, wall = s.colour?.let { Palettes.mix(it, 0xFFFFFF, 0.55f) } ?: pal.wall, roof = s.colour ?: pal.roof)
            "tree" -> Props.tree(p, x, y, sc, pal, leaf = s.colour ?: pal.leaf)
            "pine" -> Props.pine(p, x, y, sc, pal, snow = st.kind == Backdrop.SNOW)
            "flower" -> Props.flower(p, x, y, 9f * sc, s.colour ?: listOf(0xE86A5A, 0xF29BB5, 0xF7D046, 0xB99BE6)[abs(x.toInt()) % 4])
            "car" -> Props.car(p, x, y, sc, s.colour ?: 0xE0453A, pl.flip)
            "castle" -> Props.castle(p, x, y, sc, pal)
            "boat" -> Props.boat(p, x, y, sc, s.colour ?: 0xD9534A)
            "heart" -> Props.heart(p, x, y, sc, s.colour ?: 0xE84D6B)
            "apple" -> Props.apple(p, x, y, sc, s.colour ?: 0xE0453A)
            "ball" -> Props.ball(p, x, y, sc, s.colour ?: 0xE0453A)
            "cake" -> Props.cake(p, x, y, sc, s.colour ?: 0xF29BB5)
            "rock" -> Props.rock(p, x, y, sc)
            "snowman" -> Props.snowman(p, x, y, sc, s.colour ?: 0xE0453A)
            "mushroom" -> Props.mushroom(p, x, y, sc * 0.8f, s.colour ?: 0xE0453A)
            "umbrella" -> Props.umbrella(p, x, y, sc, s.colour ?: 0x4F8FE0)
            "bush" -> Props.bush(p, x, y, sc, pal)
            "fence" -> Props.fence(p, x, y, sc)
            "cactus" -> Props.cactus(p, x, y, sc)
            "pyramid" -> Props.pyramid(p, x, y, sc, pal)
            else -> Characters.draw(p, s.kind, x, y, sc, s.colour, s.mood, pl.flip, s.hair, s.pose, phase, animated)
        }
    }

    /** أسماء عربية للعناصر (لرسائل أدومي). */
    val arabic = mapOf(
        "cat" to "قطة", "dog" to "كلب", "rabbit" to "أرنب", "bear" to "دب", "bird" to "طائر", "fish" to "سمكة", "boy" to "ولد", "girl" to "بنت", "adomi" to "أدومي", "robot" to "روبوت",
        "house" to "بيت", "tree" to "شجرة", "pine" to "صنوبرة", "flower" to "زهرة", "car" to "سيارة", "castle" to "قلعة", "boat" to "قارب", "balloon" to "منطاد",
        "heart" to "قلب", "apple" to "تفاحة", "rock" to "صخرة", "bush" to "شجيرة", "fence" to "سياج", "rainbow" to "قوس قزح", "cactus" to "صبار", "pyramid" to "هرم",
        "star" to "نجمة", "cloud" to "غيمة", "snowman" to "رجل ثلج", "mushroom" to "فطر", "umbrella" to "مظلة", "butterfly" to "فراشة", "kite" to "طائرة ورقية", "airplane" to "طائرة", "ball" to "كرة", "cake" to "كعكة", "duck" to "بطة", "fox" to "ثعلب", "lion" to "أسد", "sheep" to "خروف", "penguin" to "بطريق", "frog" to "ضفدع", "panda" to "باندا",
    )
    val backdropArabic = mapOf(
        Backdrop.MEADOW to "حديقة ومرج", Backdrop.MOUNTAINS to "جبال", Backdrop.FOREST to "غابة", Backdrop.SEA to "بحر وشاطئ", Backdrop.CITY to "مدينة",
        Backdrop.VILLAGE to "قرية", Backdrop.DESERT to "صحراء", Backdrop.SNOW to "ثلج وشتاء", Backdrop.SPACE to "فضاء", Backdrop.CASTLE to "قلعة فوق جبل", Backdrop.PLAIN to "خلفية بسيطة", Backdrop.ROOM to "غرفة", Backdrop.RIVER to "نهر وشلال", Backdrop.UNDERWATER to "تحت الماء", Backdrop.LAKE to "بحيرة بين الجبال",
    )
    val timeArabic = mapOf(TimeOfDay.DAY to "نهار", TimeOfDay.SUNSET to "غروب", TimeOfDay.NIGHT to "ليل")

    /** وصف عربي قصير للمشهد: «قطة وبيت — حديقة ومرج، نهار». */
    fun describe(spec: SceneSpec): String {
        spec.study?.let { return (Studies.arabic[it] ?: it) + " — ورقة بيضاء" }
        val things = spec.items.joinToString(" و") { (if (it.count > 1) "${it.count} " else "") + (arabic[it.kind] ?: it.kind) + (it.pose?.let { p -> " (${p.ar})" } ?: "") }
        val where = (backdropArabic[spec.backdrop] ?: "") + "، " + (timeArabic[spec.time] ?: "") + when (spec.weather) { Weather.RAIN -> "، مطر"; Weather.SNOWFALL -> "، ثلج يتساقط"; else -> "" }
        return if (things.isBlank()) where else "$things — $where"
    }

    /** ما يعرف أدومي رسمه بلا مزود: يُعرض حين يُطلب شيء لا تعرفه المكتبة، بدل رسم حديقة عشوائية. */
    fun capabilities(): String {
        val chars = characters.keys.mapNotNull { arabic[it] }.joinToString("، ")
        val things = props.keys.mapNotNull { arabic[it] }.joinToString("، ")
        val places = backdropArabic.values.joinToString("، ")
        val acts = Pose.entries.filter { it != Pose.STAND }.joinToString("، ") { it.ar }
        val studies = Studies.arabic.values.joinToString("، ")
        return "أعرف أرسم بدون مزود:\n• الشخصيات: $chars\n• الأشياء: $things\n• الأماكن: $places\n• أفعال أدومي: $acts\n• الدراسات على ورقة بيضاء: $studies"
    }

    /** كلمات الطلب التي لم يتعرف عليها المؤلف (لإخبار المستخدم بصدق بما لم يُرسم). */
    fun unknownWords(text: String): List<String> {
        val skip = setOf("ارسم", "ارسمي", "ارسملي", "لي", "في", "مع", "على", "فوق", "تحت", "جنب", "من", "الى", "عند", "يكون", "يكون", "وحده", "واحد", "كرتوني", "كرتونيه", "كرتون", "لطيف", "لطيفه", "حلو", "حلوه", "جميل", "جميله", "مرح", "مرحه", "صوره", "رسمه", "مشهد", "خلفيه", "انمي", "اسلوب", "بأسلوب", "draw", "a", "an", "the", "with", "in", "on", "and", "of", "cute", "cartoon", "anime", "style", "scene",
            "بين", "بال", "ويا", "وياه", "فريم", "فريمات", "باي", "frame", "by", "متحرك", "متحركه", "تحريك", "حركه", "انيميشن", "انميشن", "كاريكاتير", "مضحك", "مضحكه", "بسيط", "مفصل", "سينمائي",
            "للكلام", "كلام", "بنقطتين", "نقطتين", "اساسيه", "الاساسيه", "اسلوب", "بالليل", "ينزل", "يتساقط", "ويتنفس", "يتنفس", "خطوات", "بخطوات", "دراسه", "شخصيه", "دوره", "ورقه", "طريقه", "مخارج", "ادم", "وقت", "ساعه", "يوم").map { norm(it).trim() }.toSet()
        val toks = norm(text).split(Regex("\\s+")).filter { it.length > 2 && it !in skip }
        return toks.filter { t -> !understands(t) && Palettes.named.keys.none { it in stem(t) } && numbers.keys.none { it in stem(t) } && stem(t).none { it in skip } }
            .filter { t -> listOf(times.values, moods.values, weathers.values).flatten().flatten().none { it in stem(t) } && stem(t).none { it in setOf("كبير", "كبيره", "صغير", "صغيره", "ضخم", "عملاق", "big", "small") } }
            .distinct().take(6)
    }
}
