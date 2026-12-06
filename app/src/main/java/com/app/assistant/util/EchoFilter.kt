package com.app.assistant.util

/**
 * Эхо собственной озвучки в распознанной речи.
 *
 * Колонка играет громко, микрофон её слышит, и распознанный текст приходит как новый
 * вопрос: Док и Масяня «отвечали сами себе» (2026-12-05/06). Сравнивать с последним
 * ответом в чате бесполезно — эхо приходит с ошибками распознавания и раньше, чем ответ
 * сохранится. Поэтому сравниваем с тем, что реально произнесли, по пересечению слов.
 *
 * Чистая функция: тестируется без Android, чтобы регрессия ловилась в CI.
 */
object EchoFilter {

    /** Доля слов распознанного текста, найденных в произнесённом. */
    const val OVERLAP_THRESHOLD = 0.5f

    /** Дольше этого после речи человек уже говорит сам, а не слушает колонку. */
    const val WINDOW_MS = 12_000L

    fun words(text: String): List<String> =
        text.lowercase()
            .replace(Regex("[^а-яa-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .split(" ")
            .filter { it.length >= 3 }

    fun isEcho(
        recognized: String,
        spoken: String,
        elapsedMs: Long,
        windowMs: Long = WINDOW_MS,
    ): Boolean {
        if (elapsedMs > windowMs) return false
        val said = words(recognized)
        if (said.size < 2) return false
        val source = words(spoken)
        if (source.isEmpty()) return false
        val overlap = said.count { source.contains(it) }
        return overlap.toFloat() / said.size >= OVERLAP_THRESHOLD
    }
}
