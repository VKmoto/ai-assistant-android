package com.app.assistant.tts

import android.content.Context
import com.app.assistant.repository.SettingsRepository

class TtsEngineSelector(
    private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val okHttpClient: okhttp3.OkHttpClient = com.app.assistant.viewmodel.MainViewModelFactory.okHttpClient,
    private val onSpeakingStateChanged: (isSpeaking: Boolean) -> Unit
) : TtsManager {

    private var nativeTtsManager: NativeTtsManager? = null
    private var offlineTtsManager: OfflineTtsManager? = null
    private var apiTtsManager: ApiTtsManager? = null

    private fun getNativeTtsManager(): NativeTtsManager {
        return nativeTtsManager ?: NativeTtsManager(context, settingsRepository, onSpeakingStateChanged).also { nativeTtsManager = it }
    }

    private fun getOfflineTtsManager(): OfflineTtsManager {
        // Общий экземпляр с экраном настроек: второй native-движок на ту же модель
        // ломал инициализацию основного (см. OfflineTtsHolder).
        val engine = OfflineTtsHolder.get(context, settingsRepository, onSpeakingStateChanged)
        offlineTtsManager = engine
        return engine
    }

    private fun getApiTtsManager(): ApiTtsManager {
        return apiTtsManager ?: ApiTtsManager(
            context,
            settingsRepository,
            okHttpClient,
            onSpeakingStateChanged,
            // Edge — бесплатный неофициальный endpoint и отвечает 429 на частые запросы.
            // Тогда фразу озвучивает системный движок: лучше другой голос, чем тишина.
            onSynthesisFallback = { text -> getNativeTtsManager().speak(text, TtsManager.QUEUE_ADD) },
        ).also { apiTtsManager = it }
    }

    override fun speak(text: String, queueMode: Int, voiceIdOverride: String?) {
        val mode = settingsRepository.getTtsMode()

        // Одна точка нормализации для всех движков: символы, которые синтезатор читает
        // словами («кавычка», «слеш», «звёздочка»), превращаем в паузы или убираем ДО
        // выбора режима. Иначе каждая ветка ниже ведёт себя по-своему: Edge чистит
        // кавычки, а Piper/Google/Native не чистят ничего.
        // У Piper (sherpa, VITS) нет SSML: паузы он делает по пунктуации, поэтому
        // для офлайна тире/скобки/многоточие становятся точками (сильнее пауза).
        // Нормализатор не должен ронять озвучку: если на конкретной прошивке regex
        // поведёт себя иначе, читаем исходный текст, но говорим.
        // Голос выбираем по ОРИГИНАЛЬНОМУ тексту: префикс «[Имя]» — единственный признак
        // агента, а нормализатор ниже превращает скобки в паузу (запятую). Раньше
        // порядок был обратный, и голос агента терялся: приветствие звучало женским
        // (override), а ответ — дефолтным мужским (2026-12-05).
        val engineForVoice = when (mode) {
            TtsMode.OFFLINE -> TtsEngine.PIPER
            TtsMode.API -> if (
                com.app.assistant.config.SpeechConfig.ACTIVE_TTS_PROVIDER ==
                com.app.assistant.config.TtsApiProvider.GOOGLE_TTS
            ) {
                TtsEngine.GOOGLE
            } else {
                TtsEngine.EDGE
            }
            else -> TtsEngine.NATIVE
        }
        // Голос — ОДИН на диалог, по переключателю агента в чате (владелец 2026-12-06).
        // Раньше он ещё разбирался из префикса «[Имя]» в тексте, и выходило дублирование:
        // первая фраза с префиксом звучала голосом Масяни, а следующие (без префикса) —
        // мужским дефолтом. Теперь префикс на голос не влияет.
        val resolvedVoice = voiceIdOverride
            ?: runCatching {
                settingsRepository.voiceIdForAgentName(
                    settingsRepository.getSelectedAgent(),
                    engineForVoice,
                )
            }.getOrNull()

        val speakable = runCatching {
            com.app.assistant.util.SpeechTextNormalizer.normalize(
                text,
                strongPauses = mode == TtsMode.OFFLINE,
            )
        }.getOrElse {
            com.app.assistant.util.TtsTrace.add("selector", "normalize failed: ${it.message}")
            text
        }
        if (speakable.isEmpty()) {
            com.app.assistant.util.TtsTrace.add(
                "selector",
                "skip: nothing to speak after normalization (len=${text.length})",
            )
            if (queueMode == TtsManager.QUEUE_FLUSH) {
                nativeTtsManager?.stop()
                offlineTtsManager?.stop()
                apiTtsManager?.stop()
            }
            return
        }

        if (queueMode == TtsManager.QUEUE_FLUSH) {
            nativeTtsManager?.stop()
            offlineTtsManager?.stop()
            apiTtsManager?.stop()
        }

        com.app.assistant.util.TtsTrace.add(
            "selector",
            "speak mode=$mode len=${text.length}->${speakable.length} voice=${resolvedVoice ?: "default"}",
        )
        when (mode) {
            TtsMode.OFFLINE -> {
                // Не полагаемся только на «файл модели есть»: native-движок может не
                // подняться (битая распаковка, нехватка памяти, конфликт движков), и
                // тогда человек слышит тишину, хотя ответ пришёл. Проверяем готовность
                // синхронно и падаем на облачный/системный голос — лучше чужой голос,
                // чем молчание.
                val offline = getOfflineTtsManager()
                val voiceId = resolvedVoice ?: settingsRepository.getDefaultVoice(TtsEngine.PIPER)
                val ready = isOfflineModelInstalled() &&
                    (offline.ensureVoiceReady(voiceId) || offline.ensureAnyReady())
                com.app.assistant.util.TtsTrace.add("selector", "mode=OFFLINE voice=$voiceId ready=$ready len=${text.length}")
                if (ready) {
                    offline.speak(speakable, queueMode, voiceId)
                } else {
                    android.util.Log.w("TtsEngineSelector", "Offline voice unavailable, falling back to API/Native")
                    getApiTtsManager().speak(speakable, queueMode, voiceId)
                }
            }
            TtsMode.API -> {
                getApiTtsManager().speak(speakable, queueMode, resolvedVoice)
            }
            else -> {
                getNativeTtsManager().speak(speakable, queueMode, resolvedVoice)
            }
        }
    }

    override fun stop() {
        nativeTtsManager?.stop()
        offlineTtsManager?.stop()
        apiTtsManager?.stop()
    }

    override fun isSpeaking(): Boolean {
        val mode = settingsRepository.getTtsMode()
        return when (mode) {
            TtsMode.OFFLINE -> {
                if (isOfflineModelInstalled()) {
                    offlineTtsManager?.isSpeaking() ?: false
                } else {
                    nativeTtsManager?.isSpeaking() ?: false
                }
            }
            TtsMode.API -> {
                apiTtsManager?.isSpeaking() ?: false
            }
            else -> {
                nativeTtsManager?.isSpeaking() ?: false
            }
        }
    }

    override fun shutdown() {
        nativeTtsManager?.shutdown()
        offlineTtsManager?.shutdown()
        apiTtsManager?.shutdown()
    }

    private val ttsModelManager = TtsModelManager(context)

    /**
     * Офлайн-режим возможен, если скачан ХОТЯ БЫ ОДИН голос: конкретный голос агента
     * выбирается уже внутри OfflineTtsManager, а без модели он откатывается на любой
     * установленный. Отсутствие «голоса по умолчанию» не должно выключать режим.
     */
    private fun isOfflineModelInstalled(): Boolean = ttsModelManager.isAnyModelDownloaded()
}
