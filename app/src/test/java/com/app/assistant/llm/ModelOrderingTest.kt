package com.app.assistant.llm

import org.junit.Assert.assertEquals
import org.junit.Test

class ModelOrderingTest {

    @Test
    fun `neuraldeep модели идут первыми, остальные сохраняют порядок`() {
        val input = listOf(
            "openai/gpt-oss-120b",
            "neuraldeep/qwen4-35b-a3b",
            "google/gemma-4-31b",
            "neuraldeep/qwen3.8-27b",
        )
        assertEquals(
            listOf(
                "neuraldeep/qwen4-35b-a3b",
                "neuraldeep/qwen3.8-27b",
                "openai/gpt-oss-120b",
                "google/gemma-4-31b",
            ),
            ModelOrdering.neuraldeepFirst(input),
        )
    }

    @Test
    fun `шлюз отдаёт id без вендора - для CUSTOM они тоже neuraldeep`() {
        val input = listOf("openrouter/qwen/qwen3.8-27b", "qwen4-35b-a3b", "gpt-oss-120b")
        assertEquals(
            listOf("qwen4-35b-a3b", "gpt-oss-120b", "openrouter/qwen/qwen3.8-27b"),
            ModelOrdering.neuraldeepFirst(input, providerIsCustom = true),
        )
    }

    @Test
    fun `без neuraldeep порядок не меняется`() {
        val input = listOf("a/b", "c/d")
        assertEquals(input, ModelOrdering.neuraldeepFirst(input))
        assertEquals(emptyList<String>(), ModelOrdering.neuraldeepFirst(emptyList()))
    }
}
