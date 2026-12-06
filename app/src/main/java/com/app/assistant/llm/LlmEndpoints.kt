package com.app.assistant.llm

/**
 * Запасные адреса сервера.
 *
 * Владелец работает через VPN, и маршрут к основному домену иногда рвётся: у bb и
 * Telegram связь при этом жива, потому что у них другие пути (Cloudflare-туннель,
 * свои дата-центры). У Ассистента тоже будет вторая точка входа: отдельный домен на
 * втором VPS, который проксирует тот же шлюз через внутренний SSH-туннель
 * (2026-12-06). При сетевой ошибке запрос повторяется туда.
 */
object LlmEndpoints {

    /** Основной домен → запасной. */
    private val FALLBACKS = mapOf(
        "voice.letit.bond" to "voice.aikeybot.ru",
    )

    /** Адрес-запасной для этого URL, либо null, если запасного нет. */
    fun fallbackFor(url: String): String? {
        val host = FALLBACKS.entries.firstOrNull { url.contains(it.key) } ?: return null
        return url.replace(host.key, host.value)
    }
}
