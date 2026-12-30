package io.github.artcraftandroid.tooncraft.velro.production

import kotlin.math.sqrt

/**
 * مزامنة الفم شبه الآلية: من قوة الصوت في كل إطار يُختار شكل فم من أربعة، ثم يُنعَّم الجدول حتى لا
 * يرتجف الفم بين إطارين. الناتج جدول إطارات (X-sheet) يرسم عليه الفنان أو أدومي أشكال الفم، ويُعاين
 * داخل التطبيق مع الصوت. لا يعتمد على أندرويد (فك الصوت في [AudioDecoder]).
 */
enum class Mouth(val code: String, val ar: String) {
    REST("X", "مغلق"), SMALL("A", "مفتوح قليلاً"), MID("E", "مفتوح"), WIDE("O", "مفتوح واسعاً"),
}

data class MouthKey(val frame: Int, val mouth: Mouth)

object LipSync {
    /** قوة الصوت (RMS) لكل إطار من عينات أحادية بين -1 و1. */
    fun envelope(samples: FloatArray, sampleRate: Int, fps: Int): FloatArray {
        if (sampleRate <= 0 || fps <= 0 || samples.isEmpty()) return FloatArray(0)
        val per = sampleRate.toDouble() / fps
        val frames = (samples.size / per).toInt().coerceAtLeast(1)
        return FloatArray(frames) { f ->
            val a = (f * per).toInt()
            val b = ((f + 1) * per).toInt().coerceAtMost(samples.size)
            var sum = 0.0
            for (i in a until b) sum += samples[i] * samples[i]
            if (b > a) sqrt(sum / (b - a)).toFloat() else 0f
        }
    }

    /**
     * شكل الفم لكل إطار. العتبات نسبية إلى أعلى الصوت في المقطع (التسجيلات تختلف في ارتفاعها)، والصمت
     * تحت 8% منه. أقل مدة لكل شكل [hold] إطار، فلا يرتجف.
     */
    fun mouths(env: FloatArray, hold: Int = 2): List<Mouth> {
        if (env.isEmpty()) return emptyList()
        val sorted = env.sorted()
        val peak = sorted[((sorted.size - 1) * 0.95).toInt()].coerceAtLeast(1e-6f)
        val raw = env.map { v ->
            val r = v / peak
            when {
                r < 0.08f -> Mouth.REST
                r < 0.35f -> Mouth.SMALL
                r < 0.7f -> Mouth.MID
                else -> Mouth.WIDE
            }
        }
        // تنعيم: الشكل الجديد لا يبدأ إلا إذا استمر [hold] إطاراً أو كان صمتاً بعد كلام طويل
        val out = ArrayList<Mouth>(raw.size)
        var current = raw[0]
        var run = 0
        for (i in raw.indices) {
            val next = raw[i]
            if (next != current) {
                val lasts = (i until minOf(raw.size, i + hold)).all { raw[it] == next }
                if (lasts || (next == Mouth.REST && run >= hold * 3)) { current = next; run = 0 }
            }
            out.add(current); run++
        }
        return out
    }

    /** المفاتيح فقط (حيث يتغير الشكل)، بدءاً من الإطار 1 كما يعرضها الخط الزمني. */
    fun keys(mouths: List<Mouth>): List<MouthKey> =
        mouths.withIndex().filter { (i, m) -> i == 0 || mouths[i - 1] != m }.map { (i, m) -> MouthKey(i + 1, m) }

    fun sheet(keys: List<MouthKey>, fps: Int, frames: Int): String = buildString {
        appendLine("جدول مزامنة الفم — $fps إطار/ثانية، $frames إطاراً")
        appendLine("الإطار\tالثانية\tالشكل\tالوصف")
        keys.forEach { appendLine("${it.frame}\t${"%.2f".format((it.frame - 1).toFloat() / fps)}\t${it.mouth.code}\t${it.mouth.ar}") }
        appendLine()
        appendLine("الأشكال: X مغلق (صمت، م ب پ)، A مفتوح قليلاً (س ت ي)، E مفتوح (ا ع)، O واسع (و، أصوات عالية).")
    }
}
