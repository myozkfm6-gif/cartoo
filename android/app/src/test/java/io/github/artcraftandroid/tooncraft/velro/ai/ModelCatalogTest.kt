package io.github.artcraftandroid.tooncraft.velro.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ModelCatalogTest {
    @Test fun reads_openai_style_lists() {
        val body = """{"object":"list","data":[{"id":"gpt-4o-mini","object":"model"},{"id":"Llama-3.3-70b"},{"id":"gpt-4o-mini"}]}"""
        assertEquals(listOf("gpt-4o-mini", "Llama-3.3-70b"), ModelCatalog.parse(body))
    }

    @Test fun reads_google_style_lists() {
        val body = """{"models":[{"name":"models/gemini-2.5-flash"},{"name":"models/gemini-2.5-pro"}]}"""
        assertEquals(listOf("gemini-2.5-flash", "gemini-2.5-pro"), ModelCatalog.parse(body))
    }

    @Test fun html_or_odd_replies_are_a_format_problem() {
        val e = assertThrows(ProviderError::class.java) { ModelCatalog.parse("<html>Not Found</html>") }
        assertEquals(ProviderProblem.FORMAT, e.problem)
        assertEquals(ProviderProblem.FORMAT, assertThrows(ProviderError::class.java) { ModelCatalog.parse("{\"ok\":true}") }.problem)
    }

    @Test fun http_codes_are_explained() {
        assertEquals(ProviderProblem.AUTH, ModelCatalog.classify(401))
        assertEquals(ProviderProblem.NOT_FOUND, ModelCatalog.classify(404))
        assertEquals(ProviderProblem.RATE, ModelCatalog.classify(429))
        assertEquals(ProviderProblem.SERVER, ModelCatalog.classify(503))
        assertEquals(ProviderProblem.DNS, ModelCatalog.classify(java.net.UnknownHostException("x")))
        assertEquals(ProviderProblem.TIMEOUT, ModelCatalog.classify(java.net.SocketTimeoutException("x")))
    }

    @Test fun batch_and_non_chat_models_are_left_out() {
        val body = """{"data":[{"id":"deepseek/deepseek-v4.1-flash-1017:batch"},{"id":"deepseek/deepseek-chat"},{"id":"text-embedding-3-small"},{"id":"whisper-large-v3"},{"id":"meta-llama/llama-3.3-70b-instruct:free"}]}"""
        assertEquals(listOf("deepseek/deepseek-chat", "meta-llama/llama-3.3-70b-instruct:free"), ModelCatalog.parse(body))
    }
}
