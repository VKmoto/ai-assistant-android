package com.app.assistant.util

/**
 * Текст, который можно произносить: без символов, которые синтезатор читает словами.
 *
 * Зачем это нужно. Агент (например, Док) отвечает медицинским текстом, где много кавычек,
 * слешей, скобок и markdown. Синтезатор не «понимает» их как паузу: Edge/Google/Piper/
 * Native читают «кавычка», «слеш», «звёздочка» дословно, а markdown-звёздочки вообще
 * проговаривают. Нормализация — обязанность клиента: промышленные ассистенты делают то же
 * (text normalization до синтеза, SSML — только для пауз `<break>`), а из наших четырёх
 * движков SSML есть лишь у части.
 *
 * Правила намеренно делят символы на три класса:
 *   1. УДАЛИТЬ — кавычки, markdown, техно-символы, эмодзи: паузы они не дают, а словами
 *      читаются.
 *   2. ПАУЗА (запятая) — слеши, скобки, тире, многоточие: пробел склеил бы соседние слова
 *      («120/80» → «12080»), а запятая даёт паузу у любого движка и сама не произносится.
 *   3. НЕ ТРОГАТЬ — `. , ! ? : ;`, дефис внутри слова и цифры: это и есть нормальная
 *      пунктуация и «кое-кто», «3.5».
 *
 * Объект чистый (без Android), поэтому проверяется обычным JUnit-тестом.
 */
object SpeechTextNormalizer {

    /** Ссылки в озвучке — «ссылка», а не посимвольное чтение URL. */
    private val URL = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

    /** Маркеры списков в начале строки: «- », «* », «• », «1. ». */
    private val LIST_MARKER = Regex("""(?m)^[ \t]*(?:[-*•·]|\d+[.)])[ \t]+""")

    /** Кавычки всех видов: ёлочки, лапки, английские, одиночные. */
    private val QUOTES = Regex("""[«»„“”"„'‚’‘‛`´]""")

    /** Градусы в медицинском контексте: t°, т° → «температура». */
    private val TEMPERATURE = Regex("""(?i)\b[tт]\s*°""")

    /** Слеш/дробь между буквами или цифрами — «на»: мг/кг, 120/80. */
    private val RATIO = Regex("""(\p{L}|\p{N})\s*[/⁄]\s*(\p{L}|\p{N})""")

    /**
     * Символы, которые дают паузу, а не слово.
     *
     * Обратный слеш сюда не входит сознательно: в Java/Kotlin `\\` внутри класса
     * символов ломает разбор («Unclosed character class»), поэтому он заменяется
     * отдельным `replace` ниже.
     */
    private val PAUSE_CHARS = Regex("""[/⁄()\[\]{}—–…]""")

    /** После всех замен остаётся только мусор: эмодзи, пиктограммы, прочие знаки. */
    private val JUNK = Regex("""[^\p{L}\p{N}\s.,!?:;\-]""")

    /**
     * Точка вплотную к следующему слову («врачу.Что»): для синтезатора это не граница
     * предложения, и паузы не будет. Перед цифрой не трогаем — «3.5» это число.
     */
    private val GLUED_SENTENCE = Regex("""([.!?,;:])(?=\p{L})""")

    /** Схлопывание повторов и пробелов перед пунктуацией. */
    private val REPEATED = Regex("""([,.;:!?])(?:\s*\1)+""")
    private val SPACE_BEFORE_PUNCT = Regex("""\s+([,.;:!?])""")
    private val SPACES = Regex("""\s+""")
    // Запятая сразу после точки/!/?/; — мусор («. ,»). После двоеточия её НЕ трогаем:
    // это осмысленная запятая («путь C:, Windows»), иначе теряется пауза.
    private val SPACE_AFTER_OPEN = Regex("""(^|[.!?;])\s*,""")

    /**
     * @param strongPauses для Piper/sherpa: тире, скобки и многоточие превращаются в
     *   ТОЧКУ, а не в запятую. Piper — VITS без SSML, паузу он делает по пунктуации,
     *   и на запятой она короче, чем нужно для смысловой паузы (жалоба 2026-12-05).
     */
    fun normalize(input: String, strongPauses: Boolean = false): String {
        if (input.isBlank()) return ""
        var text = input

        text = URL.replace(text, "ссылка")
        text = LIST_MARKER.replace(text, "")
        text = TEMPERATURE.replace(text, "температура")
        text = QUOTES.replace(text, "")

        // Слеш как «на» — до общей замены на паузу, иначе «мг/кг» станет «мг, кг».
        text = RATIO.replace(text) { m ->
            "${m.groupValues[1]} на ${m.groupValues[2]}"
        }

        // Слова вместо символов: так понятнее на слух и не зависит от движка.
        text = text.replace("%", " процент")
        text = text.replace("№", " номер")
        text = text.replace("&", " и ")
        text = text.replace("+", " плюс ")
        text = text.replace("=", " равно ")

        val pauseMark = if (strongPauses) ". " else ", "
        text = text.replace("\\", pauseMark)
        text = PAUSE_CHARS.replace(text, pauseMark)
        text = JUNK.replace(text, "")

        text = GLUED_SENTENCE.replace(text, "$1 ")
        text = REPEATED.replace(text, "$1")
        text = SPACE_AFTER_OPEN.replace(text, "$1 ")
        text = SPACE_BEFORE_PUNCT.replace(text, "$1")
        text = SPACES.replace(text, " ")
        return text.trim().trimStart(',', ' ', '.', ';', ':')
    }
}
