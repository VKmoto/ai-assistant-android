package com.app.assistant.util

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Нормализатор озвучки: символы, которые синтезатор читает словами, не должны до него
 * доходить. Тесты — на реальных фразах из ответов агента-медика (Док): кавычки, слеши,
 * скобки, markdown, дозировки, эмодзи.
 */
class SpeechTextNormalizerTest {

    @Test
    fun `кавычки-ёлочки не читаются`() {
        assertEquals(
            "Принимать утром, натощак.",
            SpeechTextNormalizer.normalize("Принимать «утром», натощак."),
        )
    }

    @Test
    fun `markdown снимается`() {
        assertEquals(
            "Важно: давление 120 на 80 мм рт. ст.",
            SpeechTextNormalizer.normalize("**Важно**: давление 120/80 мм рт. ст."),
        )
    }

    @Test
    fun `дозировка со слешем читается как на`() {
        assertEquals(
            "Доза 5 мг на кг массы тела.",
            SpeechTextNormalizer.normalize("Доза 5 мг/кг массы тела."),
        )
    }

    @Test
    fun `скобки и тире дают паузу, а не слова`() {
        assertEquals(
            "Побочные эффекты, тошнота, головокружение, редки.",
            SpeechTextNormalizer.normalize("Побочные эффекты (тошнота, головокружение) — редки."),
        )
    }

    @Test
    fun `температура и проценты словами`() {
        assertEquals(
            "температура 38.5, это 50 процент нормы.",
            SpeechTextNormalizer.normalize("t° 38.5 — это 50% нормы."),
        )
    }

    @Test
    fun `маркеры списка не озвучиваются`() {
        assertEquals(
            "Первое. Второе.",
            SpeechTextNormalizer.normalize("- Первое.\n- Второе."),
        )
    }

    @Test
    fun `ссылка заменяется словом`() {
        assertEquals(
            "Подробнее: ссылка",
            SpeechTextNormalizer.normalize("Подробнее: https://example.com/a/b?c=1"),
        )
    }

    @Test
    fun `эмодзи и мусор удаляются`() {
        assertEquals(
            "Готово.",
            SpeechTextNormalizer.normalize("Готово ✅🎉."),
        )
    }

    @Test
    fun `нормальная пунктуация и дефис не трогаются`() {
        assertEquals(
            "Спросил кое-кого: всё ли в порядке? Да, всё хорошо.",
            SpeechTextNormalizer.normalize("Спросил кое-кого: всё ли в порядке? Да, всё хорошо."),
        )
    }

    @Test
    fun `точка вплотную к слову получает пробел`() {
        // LLM пишет «врачу.Что» без пробела: для синтезатора это не граница
        // предложения, и паузы не было (2026-12-05).
        assertEquals(
            "который можно показать врачу. Что у меня есть",
            SpeechTextNormalizer.normalize("который можно показать врачу.Что у меня есть"),
        )
    }

    @Test
    fun `число с точкой не разрезается`() {
        assertEquals("t 3.5 и всё", SpeechTextNormalizer.normalize("t 3.5 и всё"))
    }

    @Test
    fun `piper profile - тире и скобки становятся точкой`() {
        // У Piper нет SSML: пауза задаётся пунктуацией, и точка даёт более длинную
        // паузу, чем запятая.
        assertEquals(
            "Побочные эффекты. тошнота. редки.",
            SpeechTextNormalizer.normalize("Побочные эффекты (тошнота) — редки.", strongPauses = true),
        )
    }

    @Test
    fun `обратный слеш не ломает нормализацию`() {
        // Регрессия: `\\` внутри класса символов в Java давал PatternSyntaxException
        // и валил весь объект при инициализации — тест был красным целиком.
        assertEquals(
            "путь C:, Windows, папка",
            SpeechTextNormalizer.normalize("путь C:\\Windows\\папка"),
        )
    }

    @Test
    fun `пустая строка остаётся пустой`() {
        assertEquals("", SpeechTextNormalizer.normalize("   \n  "))
        assertEquals("", SpeechTextNormalizer.normalize("«»—…"))
    }
}
