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

    /**
     * Короткое окно для однословного эха: A2DP-колонка «догуливает» хвост, и от него
     * распознаётся обрывок вроде «Basion.» (из «Назовите, что найти»), 2026-12-06.
     */
    const val SHORT_WINDOW_MS = 8_000L

    /**
     * Совсем короткое окно для однословного обрывка: сразу после речи одиночное слово
     * почти всегда — остаток озвучки (STT искажает его до неузнаваемого: «Назовите,
     * что найти» → «Basion»), а не осмысленный вопрос человека.
     */
    const val SHORT_ECHO_MS = 2_500L

    fun isEcho(
        recognized: String,
        spoken: String,
        elapsedMs: Long,
        windowMs: Long = WINDOW_MS,
    ): Boolean {
        if (elapsedMs > windowMs) return false
        val said = words(recognized)
        if (said.isEmpty()) return false
        // Одно слово фильтруем только в коротком окне и только если оно длинное и
        // реально звучало: иначе можно съесть настоящий короткий ответ («да», «нет»).
        if (said.size == 1) {
            val word = said.first()
            // Искажённый обрывок озвучки: одно слово средней длины сразу после речи.
            if (elapsedMs <= SHORT_ECHO_MS && word.length in 4..10) return true
            // Или слово, которое действительно звучало (без искажений).
            return elapsedMs <= SHORT_WINDOW_MS &&
                word.length >= 5 &&
                words(spoken).contains(word)
        }
        val source = words(spoken)
        if (source.isEmpty()) return false
        val overlap = said.count { source.contains(it) }
        return overlap.toFloat() / said.size >= OVERLAP_THRESHOLD
    }
}
