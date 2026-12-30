package io.github.artcraftandroid.tooncraft.velro.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ProviderUrlTest {
    private fun ok(raw: String) = ProviderUrl.normalize(raw).also { assertNull("$raw → ${it.error}", it.error) }.url

    @Test fun clean_urls_stay_as_they_are() {
        assertEquals("https://api.groq.com/openai/v1", ok("https://api.groq.com/openai/v1"))
        assertEquals("https://api.groq.com/openai/v1", ok("https://api.groq.com/openai/v1/"))
    }

    @Test fun pasted_endpoints_spaces_and_hidden_marks_are_removed() {
        assertEquals("https://api.openai.com/v1", ok("  https://api.openai.com/v1/chat/completions  "))
        assertEquals("https://api.openai.com/v1", ok("‏https://api.openai.com/v1/models‎"))
        assertEquals("https://openrouter.ai/api/v1", ok("openrouter.ai/api/v1"))
        assertEquals("https://api.deepseek.com/v1", ok("HTTPS://api.deepseek.com/v1?x=1"))
        assertEquals("https://api.x.ai/v1", ok("\"https://api.x.ai/v1\""))
    }

    @Test fun local_servers_use_http() {
        assertEquals("http://localhost:11434/v1", ok("localhost:11434/v1"))
        assertEquals("http://192.168.1.5:8080/v1", ok("http://192.168.1.5:8080/v1"))
    }

    @Test fun bad_urls_say_why_in_arabic() {
        assertNotNull(ProviderUrl.normalize("").error)
        assertNotNull(ProviderUrl.normalize("ftp://a.com").error)
        assertNotNull(ProviderUrl.normalize("https://groq").error)
        assertNotNull(ProviderUrl.normalize("http://api.openai.com/v1").error)
        assertNotNull(ProviderUrl.normalize("https://bad|host.com").error)
    }

    @Test fun candidates_add_v1_only_when_missing() {
        assertEquals(listOf("https://a.com/v1"), ProviderUrl.candidates("https://a.com/v1"))
        assertEquals(listOf("https://a.com", "https://a.com/v1"), ProviderUrl.candidates("https://a.com"))
        assertEquals(listOf("https://generativelanguage.googleapis.com/v1beta/openai"), ProviderUrl.candidates("https://generativelanguage.googleapis.com/v1beta/openai"))
    }
}
