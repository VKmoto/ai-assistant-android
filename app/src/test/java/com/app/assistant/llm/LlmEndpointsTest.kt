package com.app.assistant.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LlmEndpointsTest {

    @Test
    fun `основной домен получает запасной`() {
        assertEquals(
            "https://voice.aikeybot.ru/v1/chat/completions",
            LlmEndpoints.fallbackFor("https://voice.letit.bond/v1/chat/completions"),
        )
    }

    @Test
    fun `модели тоже`() {
        assertEquals(
            "https://voice.aikeybot.ru/v1/models",
            LlmEndpoints.fallbackFor("https://voice.letit.bond/v1/models"),
        )
    }

    @Test
    fun `незнакомый адрес не подменяется`() {
        assertNull(LlmEndpoints.fallbackFor("https://api.openai.com/v1/chat/completions"))
    }
}
