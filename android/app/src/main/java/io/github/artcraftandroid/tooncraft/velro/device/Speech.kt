package io.github.artcraftandroid.tooncraft.velro.device

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/** نطق ردود أدومي بمحرك النطق في الجهاز (بدون خدمة خارجية). */
object Speech : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var queued: String? = null

    /** يعيد null عند النجاح أو سبب الفشل. */
    fun speak(c: Context, text: String): String? {
        val t = text.trim().take(3900)
        if (t.isEmpty()) return "لا يوجد نص"
        val engine = tts ?: TextToSpeech(c.applicationContext, this).also { tts = it }
        if (!ready) { queued = t; return null }
        engine.speak(t, TextToSpeech.QUEUE_FLUSH, null, "adomi")
        return null
    }

    fun stop() { tts?.stop() }

    override fun onInit(status: Int) {
        val e = tts ?: return
        ready = status == TextToSpeech.SUCCESS
        if (!ready) return
        val ar = Locale.forLanguageTag("ar")
        if (e.isLanguageAvailable(ar) >= TextToSpeech.LANG_AVAILABLE) e.language = ar
        queued?.let { e.speak(it, TextToSpeech.QUEUE_FLUSH, null, "adomi") }
        queued = null
    }
}
