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
    fun `половина ответа, услышанная колонкой, тоже эхо`() {
        assertTrue(
            EchoFilter.isEcho(
                recognized = "сейчас шесть декабря две тысячи двадцать шесть",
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
    fun `слишком короткая реплика не фильтруется`() {
        assertFalse(EchoFilter.isEcho("да", "да, слушаю", elapsedMs = 500))
    }
}
