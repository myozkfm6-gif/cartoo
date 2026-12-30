package io.github.artcraftandroid.tooncraft.velro.draw.art

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/**
 * مكتبة رسم أدومي بلا مزود: كل مشهد يُؤلَّف ويُتحقق من تلوينه، ويُحفظ صورةً للمعاينة البشرية
 * (مجلد velro.art.out إن حُدد، وإلا build/art-previews).
 */
class ArtLibraryTest {
    private val out = File(System.getProperty("velro.art.out") ?: "build/art-previews").apply { mkdirs() }

    private fun render(c: Composition, name: String, w: Float = 1000f, h: Float = 562.5f) {
        val k = 1.6f
        val img = BufferedImage((w * k).toInt(), (h * k).toInt(), BufferedImage.TYPE_INT_RGB)
        val res = FillResolver(w, h)
        val all = c.groups.flatMap { it.strokes }
        res.draw(all)
        val paint = res.paint(c.fills)
        for (y in 0 until img.height) for (x in 0 until img.width) {
            val gx = (x / k).toInt().coerceAtMost(res.gridW - 1); val gy = (y / k).toInt().coerceAtMost(res.gridH - 1)
            val v = paint[gy * res.gridW + gx]
            img.setRGB(x, y, if (v > 0) v else 0xFFFFFF)
        }
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        // فرشاة 8 بكسل على لوحة 1920: 8/1.92 وحدة شبكة
        for (s in all) {
            g.color = Color(s.colour)
            g.stroke = BasicStroke(8f / 1.92f * k * (if (s.structural) 1f else 0.75f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            val path = Path2D.Float()
            s.points.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x * k, p.y * k) else path.lineTo(p.x * k, p.y * k) }
            g.draw(path)
        }
        g.dispose()
        ImageIO.write(img, "png", File(out, "$name.png"))
    }

    private val requests = listOf(
        "meadow_cat" to "ارسم قطة برتقالية فرحانة في حديقة فيها بيت وشجرة",
        "night_castle" to "قلعة فوق جبل بالليل",
        "sea_sunset" to "بحر وقت الغروب وقارب وسمكة",
        "city_night" to "مدينة بالليل وولد وبنت",
        "forest_bear" to "دب في غابة مع شجرتين وأرنب",
        "desert" to "صحراء فيها هرم وصبار",
        "snow" to "ثلج وشتاء مع صنوبر وكلب",
        "space" to "أدومي في الفضاء",
        "village_rainbow" to "قرية فيها بيتين وقوس قزح وسيارة حمراء",
        "mountains_sad_dog" to "كلب حزين بالجبال",
        "room_girl_night" to "بنت وقطة بغرفتها بالليل",
        "room_day" to "ولد في غرفة نوم وقت النهار",
        "forest_sunset_fox" to "غابة وقت الغروب فيها ثعلب وطائر",
        "farm_animals" to "قرية فيها خروف وبطة وأسد",
        "river_waterfall" to "نهر وشلال وبطتين وشجرة",
        "rain_city" to "مدينة ممطرة وبنت",
        "river_sunset_fox" to "شلال وقت الغروب وثعلب",
        "snowman_kids" to "رجل الثلج وولد وبنت",
        "mushroom_forest_rain" to "بنت ومظلة وفطر في الغابة",
        "underwater_fish" to "ثلاث سمكات تحت البحر",
        "lake_sunset_boat" to "بحيرة بين الجبال وقت الغروب وقارب",
        "lake_night_deer" to "بحيرة بالليل وأرنب",
        "penguins_snow" to "بطريقين بالثلج",
        "frog_lake_panda" to "ضفدع وباندا عند البحيرة",
        "kite_butterflies" to "بنت تطير طائرة ورقية وثلاث فراشات في الحديقة",
        "birthday_room" to "كيكة عيد ميلاد وقطة وكرة بالغرفة",
        "kids_ball_park" to "ولد وبنت يلعبون طوبة بالحديقة",
        "airplane_city" to "طيارة بيضاء فوق المدينة وقت الغروب",
        "generic_animal" to "ارسم حيوان لطيف بالغابة",
        "adomi_self" to "أدومي ارسم نفسك",
        "adomi_park_cat" to "أدومي زعلان بالحديقة مع قطة",
        "robot_space" to "روبوت في الفضاء",
        "blonde_girl_boy" to "بنت شعرها اشقر وولد بشعر احمر بالحديقة",
    )

    @Test fun every_scene_is_composed_with_closed_coloured_regions() {
        for ((name, req) in requests) {
            val spec = Composer.parse(req, seed = name.hashCode())
            val c = Composer.compose(spec)
            val strokes = c.groups.sumOf { it.strokes.size }
            assertTrue("$name: strokes $strokes", strokes in 20..900)
            assertTrue("$name: fills ${c.fills.size}", c.fills.size >= 8)
            render(c, name)
            println("$name: ${spec.backdrop} ${spec.time} ${spec.items.map { it.kind + "x" + it.count }} strokes=$strokes fills=${c.fills.size} skipped=${c.skippedFills}")
        }
    }

    @Test fun draw_yourself_draws_the_reference_adomi_on_a_plain_backdrop() {
        val spec = Composer.parse("أدومي ارسم نفسك")
        assertEquals(listOf("adomi"), spec.items.map { it.kind })
        assertEquals(Backdrop.PLAIN, spec.backdrop)
        val c = Composer.compose(spec)
        val colours = c.fills.map { it.colour }.toSet()
        for (k in listOf(Characters.ADOMI_SKIN, Characters.ADOMI_SHIRT, Characters.ADOMI_PANTS, Characters.ADOMI_SHOES)) assertTrue("colour ${Integer.toHexString(k)}", k in colours)
        assertEquals(listOf("adomi"), Composer.parse("ارسم روحك يا ادومي").items.map { it.kind })
    }

    @Test fun arabic_requests_are_understood() {
        val a = Composer.parse("ارسم بزونة بيضاء وجلبين بالحديقة بالليل")
        assertEquals(TimeOfDay.NIGHT, a.time)
        assertEquals(Backdrop.MEADOW, a.backdrop)
        assertEquals(0xFAFAF7, a.items.first { it.kind == "cat" }.colour)
        assertEquals(2, a.items.first { it.kind == "dog" }.count)
        val b = Composer.parse("قلعه فوق جبل")
        assertEquals(Backdrop.CASTLE, b.backdrop)
        val c = Composer.parse("a sad girl on the beach at sunset")
        assertEquals(Backdrop.SEA, c.backdrop); assertEquals(TimeOfDay.SUNSET, c.time); assertEquals(Mood.SAD, c.items.single().mood)
        assertTrue(Composer.understands("ارسم بيتا صغيرا وسط حديقه"))
    }

    @Test fun the_model_scene_lines_are_read() {
        val s = Composer.parseSpec("Sure!\nSCENE forest night\nITEM cat 2 #ffffff big happy\nITEM tree 3\nITEM dragon\n", "x", 1)!!
        assertEquals(Backdrop.FOREST, s.backdrop); assertEquals(TimeOfDay.NIGHT, s.time)
        assertEquals(listOf("cat", "tree"), s.items.map { it.kind })
        assertEquals(2, s.items[0].count); assertTrue(s.items[0].big)
    }

    @Test fun an_occluding_shape_cuts_the_lines_behind_it_exactly_at_its_edge() {
        val p = Pen(1000f, 562.5f, 1)
        p.line(listOf(Pt(0f, 100f), Pt(1000f, 100f)), wobble = 0f, smooth = false)
        p.ellipse(500f, 100f, 50f, 50f, wobble = 0f)
        val horizontal = p.strokes.first()
        val pieces = p.strokes.dropLast(1)
        assertEquals(2, pieces.size)
        assertTrue(horizontal.points.last().x in 445f..455f)
        assertTrue(pieces[1].points.first().x in 545f..555f)
    }

    @Test
    fun the_knowledge_base_answers_drawing_questions_without_a_provider() {
        assertEquals("face", ArtKnowledge.answer("كيف ارسم عيون انمي؟")?.id)
        assertEquals("background", ArtKnowledge.answer("علمني ارسم خلفية جبال")?.id)
        assertEquals("motion", ArtKnowledge.answer("شلون اسوي حركة مشي")?.id)
        assertEquals("perspective", ArtKnowledge.answer("شلون ارسم منظور شارع؟")?.id)
        assertEquals("camera", ArtKnowledge.answer("شنو أنواع اللقطات بالكاميرا؟")?.id)
        assertEquals("mood", ArtKnowledge.answer("شنو الالوان المناسبة لجو حزين؟")?.id)
        assertEquals("design", ArtKnowledge.answer("كيف اصمم شخصية جديدة؟")?.id)
        assertEquals(null, ArtKnowledge.answer("شلونك اليوم"))
        assertEquals("hair", ArtKnowledge.answer("كيف ارسم شعر طويل")?.id)
        assertEquals("lipsync", ArtKnowledge.answer("شلون اسوي مزامنة الشفاه مع الصوت")?.id)
        assertEquals("studio", ArtKnowledge.answer("كيف اضيف عظام للشخصية")?.id)
        assertEquals("clothes", ArtKnowledge.answer("طيات الفستان")?.id)
        assertEquals("composition", ArtKnowledge.answer("نصيحة بالتكوين")?.id)
        assertTrue(ArtKnowledge.forPlanner().contains("8 px"))
    }

    @Test
    fun the_scene_is_described_in_arabic_and_unknown_words_are_reported() {
        val s = Composer.parse("ارسم قطة وبيت بالحديقة بالليل")
        val d = Composer.describe(s)
        assertTrue(d, d.contains("قطة") && d.contains("بيت") && d.contains("ليل"))
        val unknown = Composer.unknownWords("ارسم قطة مع ديناصور")
        assertTrue(unknown.toString(), unknown == listOf("ديناصور"))
    }

    @Test
    fun the_forest_has_trees_even_when_none_were_asked_for() {
        val c = Composer.compose(Composer.parse("دب في غابة"))
        assertTrue(c.groups.any { it.name.contains("صنوبر") })
    }

    @Test
    fun the_requests_from_the_error_report_are_understood() {
        // تنوين النصب، والكلمات العامة التي فشلت من قبل مع المزود
        assertEquals(listOf("dog"), Composer.parse("ارسم كلبا كرتونيا مرحا").items.map { it.kind })
        assertEquals(listOf("car"), Composer.parse("سياره كرتونيه لطيفه").items.map { it.kind })
        val animal = Composer.parse("ارسم حيوان", seed = 3)
        assertEquals(1, animal.items.size)
        assertTrue(Composer.understands("ارسم حيوان"))
        assertTrue(Composer.understands("ارسم منظر طبيعي"))
        assertTrue(Composer.understands("ارسم الشمس"))
        assertTrue(Composer.parse("ارسم الشمس").items.isEmpty())
        assertEquals(Backdrop.MOUNTAINS, Composer.parse("ارسم منظر طبيعي").backdrop)
        assertEquals(Backdrop.CASTLE, Composer.parse("قلعه فوق جبل").backdrop)
        assertTrue(Composer.parse("ارسم شخصيه سعيده").items.single().kind in setOf("girl", "boy"))
        // «باندا» و«صحرا» لا تفسدهما إزالة الألف
        assertEquals(listOf("panda"), Composer.parse("باندا").items.map { it.kind })
        assertEquals(Backdrop.DESERT, Composer.parse("صحرا").backdrop)
        // الطائرة الورقية لا تُقرأ طائراً، والفراشات في السماء
        assertEquals(listOf("girl", "kite"), Composer.parse("بنت تطير طائرة ورقية").items.map { it.kind })
        assertEquals(listOf("bird"), Composer.parse("طائر").items.map { it.kind })
        assertEquals(listOf("airplane"), Composer.parse("ارسم طيارة فوق المدينة").items.map { it.kind })
        assertEquals(listOf("airplane"), Composer.parse("طائرة").items.map { it.kind })
        assertEquals(3, Composer.parse("ثلاث فراشات فوق الحديقة").items.single { it.kind == "butterfly" }.count)
    }

    @Test
    fun rivers_and_weather_are_understood_and_drawn() {
        val r = Composer.parse("ارسم نهر وشلال بالغابة")
        assertEquals(Backdrop.RIVER, r.backdrop)
        assertEquals(Weather.RAIN, Composer.parse("مدينة ممطرة").weather)
        assertEquals(Weather.SNOWFALL, Composer.parse("ثلج وكلب").weather)
        assertEquals(Weather.CLEAR, Composer.parse("غرفة ممطرة").weather)
        assertEquals(Weather.RAIN, Composer.parseSpec("SCENE river day\nWEATHER rain\nITEM duck 2", "x", 1)!!.weather)
        val c = Composer.compose(r)
        assertTrue(c.groups.any { it.name == "النهر" } && c.groups.any { it.name == "الشلال" })
        assertTrue(Composer.compose(Composer.parse("مدينة ممطرة")).groups.any { it.name == "المطر" })
        assertEquals(Backdrop.UNDERWATER, Composer.parse("سمكة تحت الماء").backdrop)
        val g = Composer.parse("بنت شعرها اشقر وفستان وردي وقطة حمراء")
        assertEquals(0xF2CF6B, g.items.first { it.kind == "girl" }.hair)
        assertEquals(0xE0453A, g.items.first { it.kind == "cat" }.colour)
        assertEquals(null, g.items.first { it.kind == "cat" }.hair)
        assertEquals(0xF2CF6B, Composer.parse("a blonde girl").items.single().hair)
        val sm = Composer.parse("ارسم رجل ثلج")
        assertEquals(Backdrop.SNOW, sm.backdrop); assertEquals(listOf("snowman"), sm.items.map { it.kind })
        assertEquals(Weather.RAIN, Composer.parse("بنت مع مظلة").weather)
    }
}
