package com.app.assistant.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EchoFilterTest {

    @Test
    fun `фрагмент собственного ответа считается эхом даже с ошибкой распознавания`() {
        assertTrue(
            EchoFilter.isEcho(
                recognized = "Секунду уточняє",
                spoken = "Секунду, уточняю.",
                elapsedMs = 1_000,
            ),
        )
    }

    @Test
    fun `фрагмент ответа, услышанный колонкой, тоже эхо`() {
        // Числа распознавание может передать иначе — сравнение идёт по словам,
        // которых достаточно для порога.
        assertTrue(
            EchoFilter.isEcho(
                recognized = "просроченных задач три",
                spoken = "Капитан, сейчас 6 декабря 2026 года. Просроченных задач три.",
                elapsedMs = 4_000,
            ),
        )
    }

    @Test
    fun `новый вопрос человека не считается эхом`() {
        assertFalse(
            EchoFilter.isEcho(
                recognized = "поставь задачу на завтра",
                spoken = "Капитан, сейчас 6 декабря 2026 года. Просроченных задач три.",
                elapsedMs = 1_000,
            ),
        )
    }

    @Test
    fun `после окна эхо больше не отбрасывается`() {
        assertFalse(
            EchoFilter.isEcho(
                recognized = "секунду уточняю",
                spoken = "Секунду, уточняю.",
                elapsedMs = 20_000,
            ),
        )
    }

    @Test
    fun `короткий ответ человека не фильтруется`() {
        assertFalse(EchoFilter.isEcho("да", "да, слушаю", elapsedMs = 500))
    }

    @Test
    fun `однословный обрывок озвучки считается эхом`() {
        // Из «Назовите, что найти» колонка донесла до микрофона «Basion».
        assertTrue(
            EchoFilter.isEcho(
                recognized = "Basion",
                spoken = "Назовите, что найти.",
                elapsedMs = 2_000,
            ),
        )
    }

    @Test
    fun `короткий осмысленный вопрос сразу после речи не фильтруется`() {
        assertFalse(EchoFilter.isEcho("что", "Назовите, что найти.", elapsedMs = 1_000))
    }

    @Test
    fun `однословное эхо вне короткого окна не фильтруется`() {
        assertFalse(
            EchoFilter.isEcho(
                recognized = "Basion",
                spoken = "Назовите, что найти.",
                elapsedMs = 30_000,
            ),
        )
    }
}
