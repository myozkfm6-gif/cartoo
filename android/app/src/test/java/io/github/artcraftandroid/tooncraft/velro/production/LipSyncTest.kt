package io.github.artcraftandroid.tooncraft.velro.production

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class LipSyncTest {
    /** نصف ثانية صمت، ثانية كلام بموجة ترتفع وتنخفض، ثم نصف ثانية صمت. */
    private fun speech(rate: Int = 8000): FloatArray {
        val n = rate * 2
        return FloatArray(n) { i ->
            val t = i.toFloat() / rate
            if (t < 0.5f || t >= 1.5f) 0f else (sin(2 * PI * 220 * t) * (0.2 + 0.8 * sin(PI * (t - 0.5)))).toFloat()
        }
    }

    @Test fun envelope_has_one_value_per_frame() {
        val env = LipSync.envelope(speech(), 8000, 24)
        assertEquals(48, env.size)
        assertTrue(env[0] < 0.01f && env[24] > 0.1f)
    }

    @Test fun silence_is_closed_and_loud_speech_opens_wide() {
        val m = LipSync.mouths(LipSync.envelope(speech(), 8000, 24))
        assertEquals(Mouth.REST, m[2])
        assertEquals(Mouth.REST, m.last())
        assertTrue(m.subList(12, 36).contains(Mouth.WIDE))
    }

    @Test fun shapes_do_not_flicker_for_a_single_frame() {
        val env = FloatArray(30) { if (it % 2 == 0) 1f else 0.5f }
        val m = LipSync.mouths(env, hold = 2)
        val changes = m.zipWithNext().count { (a, b) -> a != b }
        assertTrue("changes $changes", changes <= 3)
    }

    @Test fun keys_start_at_frame_one_and_mark_only_changes() {
        val k = LipSync.keys(listOf(Mouth.REST, Mouth.REST, Mouth.WIDE, Mouth.WIDE, Mouth.REST))
        assertEquals(listOf(1 to Mouth.REST, 3 to Mouth.WIDE, 5 to Mouth.REST), k.map { it.frame to it.mouth })
        assertTrue(LipSync.sheet(k, 24, 5).contains("3\t0.08\tO"))
    }
}
