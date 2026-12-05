package com.app.assistant.llm

/**
 * Порядок моделей в выпадающем списке настроек.
 *
 * Владелец работает на neuraldeep (подписка, RU, без Tor), поэтому его модели должны
 * быть наверху списка: искать «qwen…» среди сотен чужих id — лишняя работа каждый раз.
 * Остальные модели сохраняют исходный порядок (stable partition): список провайдера
 * обычно уже осмысленно отсортирован, и перемешивать его целиком нельзя.
 */
object ModelOrdering {

    /** neuraldeep/* или модель без вендорного префикса (наш шлюз отдаёт её без него). */
    private fun isNeuraldeep(model: String, providerIsCustom: Boolean): Boolean {
        val id = model.trim().lowercase()
        if (id.startsWith("neuraldeep/")) return true
        // CUSTOM-провайдер в приложении — это наш шлюз, его id идут без вендора.
        return providerIsCustom && !id.contains("/")
    }

    fun neuraldeepFirst(models: List<String>, providerIsCustom: Boolean = false): List<String> {
        if (models.isEmpty()) return models
        val (nd, rest) = models.partition { isNeuraldeep(it, providerIsCustom) }
        return nd + rest
    }
}
