package io.github.artcraftandroid.tooncraft.velro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** نقص الرصيد: محاولة واحدة بطول مفيد، لا سلسلة طلبات تقصر حتى تستنزف الرصيد (1200 ← 594 ← 198 في التقرير). */
class CreditsTest {
    @Test fun one_useful_retry_then_stop() {
        val m = "رصيد حسابك لا يكفي\n(This request requires more credits, or fewer max_tokens. You requested up to 1200 tokens, but can only afford 624.)"
        assertEquals(594, AdomiClient.affordable(m, 1200))
        // ما يقدر عليه الرصيد أقل من طول مفيد: لا إعادة
        assertNull(AdomiClient.affordable("can only afford 228", 594))
        // بلا رقم (رصيد محجوز للطلبات الجارية): لا تخمين بطول أقصر
        assertNull(AdomiClient.affordable("This request would exceed your available credits given your current in-flight requests", 1200))
        assertEquals(true, AdomiClient.isCredits(AiException("x", 402)))
    }
}
