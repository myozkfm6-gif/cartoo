package io.github.artcraftandroid.tooncraft.velro.draw.art

/** وقت المشهد: يغيّر لوحة الألوان كلها كما في خلفيات الأنمي. */
enum class TimeOfDay { DAY, SUNSET, NIGHT }

/**
 * لوحات ألوان مستوحاة من خلفيات الأنمي: سماء متدرجة بأحزمة، منظور جوي (البعيد أفتح وأزرق وأقل تشبعاً)،
 * وظلال باردة مع أضواء دافئة. القيم مختارة يدوياً لتتناسق.
 */
data class Palette(
    val sky: List<Int>,          // من الأعلى إلى الأفق
    val cloud: Int, val cloudShade: Int,
    val farMountain: Int, val farMountainLine: Int, val snow: Int,
    val midMountain: Int, val midMountainLine: Int,
    val hillFar: Int, val hillNear: Int, val hillLine: Int,
    val ground: Int, val groundLine: Int, val grassDark: Int,
    val path: Int, val water: Int, val waterLight: Int, val waterLine: Int,
    val sand: Int, val sandShade: Int,
    val wood: Int, val roof: Int, val wall: Int, val window: Int,
    val leaf: Int, val leafShade: Int, val trunk: Int,
    val sun: Int, val sunGlow: Int, val star: Int,
    val city: List<Int>,
    val skinShade: Float,
)

object Palettes {
    val day = Palette(
        sky = listOf(0x4F97DE, 0x6FB0EA, 0x93C7F1, 0xB9DCF6, 0xDCEFFA),
        cloud = 0xFFFFFF, cloudShade = 0xCFDDEE,
        farMountain = 0x9DB3D3, farMountainLine = 0x8AA2C6, snow = 0xF4F8FC,
        midMountain = 0x7C9DB8, midMountainLine = 0x6A8AA6,
        hillFar = 0x9CCB78, hillNear = 0x7DBB5C, hillLine = 0x5E9A47,
        ground = 0x86C463, groundLine = 0x4F8A3C, grassDark = 0x4E8C3A,
        path = 0xE8D3A2, water = 0x4FA3D9, waterLight = 0x8CCBEF, waterLine = 0x3A86BE,
        sand = 0xF0D79C, sandShade = 0xD9B979,
        wood = 0xA8703F, roof = 0xD9534A, wall = 0xF6E7C8, window = 0x9ED3F0,
        leaf = 0x5FAE4A, leafShade = 0x438C38, trunk = 0x8A5A34,
        sun = 0xFFE27A, sunGlow = 0xFFF2B8, star = 0xFFF3B0,
        city = listOf(0xA9B9D6, 0x8FA3C6, 0xC4CFE3, 0x7F94BA),
        skinShade = 1f,
    )

    val sunset = Palette(
        sky = listOf(0x3E3D7C, 0x6F55A0, 0xC2678A, 0xF0936B, 0xFAC98A),
        cloud = 0xF8C4A4, cloudShade = 0xC77F8F,
        farMountain = 0x8C6C9E, farMountainLine = 0x795B8C, snow = 0xF6D2C8,
        midMountain = 0x6B5682, midMountainLine = 0x584570,
        hillFar = 0x7F7E6A, hillNear = 0x5E6B4E, hillLine = 0x46523A,
        ground = 0x6E7A4E, groundLine = 0x434C31, grassDark = 0x48532F,
        path = 0xD9A97E, water = 0xC9789B, waterLight = 0xF4B48C, waterLine = 0x9B5C82,
        sand = 0xE8AE7E, sandShade = 0xC98B66,
        wood = 0x8A5634, roof = 0xB0433F, wall = 0xF0C9A6, window = 0xFFD27A,
        leaf = 0x5E7448, leafShade = 0x46573A, trunk = 0x6E4630,
        sun = 0xFFB25E, sunGlow = 0xFFD9A0, star = 0xFFE7B8,
        city = listOf(0x6E5A8E, 0x5C4B7A, 0x84709E, 0x4E3F6A),
        skinShade = 0.93f,
    )

    val night = Palette(
        sky = listOf(0x0E1633, 0x16224A, 0x203261, 0x2D4478, 0x3E5A8E),
        cloud = 0x4A5E8E, cloudShade = 0x34466F,
        farMountain = 0x2C3A64, farMountainLine = 0x24305A, snow = 0xB9C6E2,
        midMountain = 0x222E52, midMountainLine = 0x1A2444,
        hillFar = 0x23404D, hillNear = 0x1D3640, hillLine = 0x142830,
        ground = 0x1F3B3A, groundLine = 0x112423, grassDark = 0x13292A,
        path = 0x5B5A72, water = 0x1E3A6B, waterLight = 0x4C6FA8, waterLine = 0x15294F,
        sand = 0x6A6584, sandShade = 0x4F4A68,
        wood = 0x4E3A35, roof = 0x5C3045, wall = 0x5E6382, window = 0xFFD27A,
        leaf = 0x24474A, leafShade = 0x18363A, trunk = 0x3A2B2B,
        sun = 0xF7F0C9, sunGlow = 0xFFF8DC, star = 0xFFF6C8,
        city = listOf(0x26315A, 0x1E284C, 0x303C6A, 0x18203E),
        skinShade = 0.8f,
    )

    fun of(t: TimeOfDay) = when (t) { TimeOfDay.DAY -> day; TimeOfDay.SUNSET -> sunset; TimeOfDay.NIGHT -> night }

    /** يغمق/يفتح لوناً بنسبة (أقل من 1 يغمق). */
    fun shade(c: Int, f: Float): Int {
        fun ch(v: Int) = (v * f).toInt().coerceIn(0, 255)
        return (ch(c shr 16 and 255) shl 16) or (ch(c shr 8 and 255) shl 8) or ch(c and 255)
    }

    /** مزج لونين ([t] من 0 لـ 1). */
    fun mix(a: Int, b: Int, t: Float): Int {
        fun ch(s: Int) = ((a shr s and 255) * (1 - t) + (b shr s and 255) * t).toInt().coerceIn(0, 255)
        return (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    /** ألوان بالاسم (عربي/إنجليزي، بعد التطبيع) لتلوين الشخصيات والأشياء حسب الطلب. */
    val named: Map<String, Int> = mapOf(
        "احمر" to 0xE0453A, "red" to 0xE0453A, "حمرا" to 0xE0453A, "حمراء" to 0xE0453A,
        "ازرق" to 0x3D7BD9, "blue" to 0x3D7BD9, "زرقا" to 0x3D7BD9, "زرقاء" to 0x3D7BD9,
        "اخضر" to 0x4CAF50, "green" to 0x4CAF50, "خضرا" to 0x4CAF50, "خضراء" to 0x4CAF50,
        "اصفر" to 0xF5D33B, "yellow" to 0xF5D33B, "صفرا" to 0xF5D33B, "صفراء" to 0xF5D33B,
        "برتقالي" to 0xF28B45, "orange" to 0xF28B45, "برتقاليه" to 0xF28B45,
        "بني" to 0x9A6A44, "brown" to 0x9A6A44, "بنيه" to 0x9A6A44,
        "وردي" to 0xF4A6C0, "pink" to 0xF4A6C0, "ورديه" to 0xF4A6C0,
        "بنفسجي" to 0x8E5BC6, "purple" to 0x8E5BC6, "بنفسجيه" to 0x8E5BC6,
        "ابيض" to 0xFAFAF7, "white" to 0xFAFAF7, "بيضا" to 0xFAFAF7, "بيضاء" to 0xFAFAF7,
        "اسود" to 0x3A3A44, "black" to 0x3A3A44, "سودا" to 0x3A3A44, "سوداء" to 0x3A3A44,
        "رمادي" to 0x9A9AA6, "grey" to 0x9A9AA6, "gray" to 0x9A9AA6, "رماديه" to 0x9A9AA6,
        "اشقر" to 0xF2CF6B, "شقرا" to 0xF2CF6B, "شقراء" to 0xF2CF6B, "blonde" to 0xF2CF6B, "blond" to 0xF2CF6B,
        "ذهبي" to 0xE8B83A, "gold" to 0xE8B83A, "فضي" to 0xC8CCD6, "silver" to 0xC8CCD6,
    )
}
