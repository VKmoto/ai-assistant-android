package com.app.assistant.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

class NativeTtsManager(
    private val context: Context,
    private val settingsRepository: com.app.assistant.repository.SettingsRepository,
    private val onSpeakingStateChanged: (isSpeaking: Boolean) -> Unit
) : TtsManager {
    private var textToSpeech: TextToSpeech? = null
    /** Голос текущего ответа (префикс «[Имя]» приходит только в первом предложении). */
    private var responseVoiceId: String? = null
    private var isInitialized = false
    /** Режим аудио до озвучки (см. TtsAudioRoute): вернём, когда договорим. */
    private var routeSaved: Int? = null

    // Track active/queued utterances to prevent premature transition to LISTENING state
    private val activeUtterances = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())

    // Buffer incoming speak requests while the platform TTS engine is initializing
    private val pendingUtterances = Collections.synchronizedList(mutableListOf<Pair<String, Int>>())

    init {
        textToSpeech = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isInitialized = true
                Log.d("NativeTtsManager", "Initialization Success")
                textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        onSpeakingStateChanged(true)
                    }

                    override fun onDone(utteranceId: String?) {
                        utteranceId?.let { activeUtterances.remove(it) }
                        if (activeUtterances.isEmpty()) {
                            TtsAudioRoute.exit(context, routeSaved)
                            routeSaved = null
                            onSpeakingStateChanged(false)
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        utteranceId?.let { activeUtterances.remove(it) }
                        if (activeUtterances.isEmpty()) {
                            TtsAudioRoute.exit(context, routeSaved)
                            routeSaved = null
                            onSpeakingStateChanged(false)
                        }
                    }

                    override fun onStop(utteranceId: String?, interrupted: Boolean) {
                        utteranceId?.let { activeUtterances.remove(it) }
                        if (activeUtterances.isEmpty()) {
                            TtsAudioRoute.exit(context, routeSaved)
                            routeSaved = null
                            onSpeakingStateChanged(false)
                        }
                    }
                })

                // Flush any buffered utterances now that the TTS service is bound
                synchronized(pendingUtterances) {
                    for (pair in pendingUtterances) {
                        speakInternal(pair.first, pair.second)
                    }
                    pendingUtterances.clear()
                }
            } else {
                Log.e("NativeTtsManager", "Initialization Failed")
                synchronized(pendingUtterances) {
                    pendingUtterances.clear()
                }
                onSpeakingStateChanged(false)
            }
        }
    }

    override fun speak(text: String, queueMode: Int, voiceIdOverride: String?) {
        if (queueMode == TtsManager.QUEUE_FLUSH) responseVoiceId = null
        val tts = textToSpeech
        // Системный синтез тоже умеет разные голоса: выбираем тот, что привязан к
        // агенту в настройках, иначе — голос движка по умолчанию.
        val wanted = voiceIdOverride ?: responseVoiceId
            ?: com.app.assistant.tts.VoiceResolver.agentName(text)?.let {
                settingsRepository.voiceIdForText(text, TtsEngine.NATIVE).also { id -> responseVoiceId = id }
            }
            ?: settingsRepository.getDefaultVoice(TtsEngine.NATIVE)
        if (wanted.isNotEmpty()) {
            tts?.voices?.firstOrNull { it.name == wanted }?.let { voice ->
                runCatching {
                    tts.voice = voice
                    tts.language = voice.locale
                }
            }
        }
        if (tts == null) {
            Log.w("NativeTtsManager", "TTS is null")
            return
        }

        if (!isInitialized) {
            Log.i("NativeTtsManager", "TTS not initialized yet. Queueing utterance: $text")
            synchronized(pendingUtterances) {
                if (queueMode == TtsManager.QUEUE_FLUSH) {
                    pendingUtterances.clear()
                }
                pendingUtterances.add(Pair(text, queueMode))
            }
            onSpeakingStateChanged(true)
            return
        }

        speakInternal(text, queueMode)
    }

    private fun speakInternal(text: String, queueMode: Int) {
        val tts = textToSpeech ?: return

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        // Озвучка — это МЕДИА, а не телефонный разговор: MODE_IN_COMMUNICATION включается
        // нашим же распознаванием речи, и звук уходил в «разговорный» маршрут — на
        // Bluetooth-колонке (A2DP) его не было слышно вовсе (жалоба 2026-12-05).
        val useVoiceCall = audioManager.mode == AudioManager.MODE_IN_CALL ||
            (audioManager.isBluetoothScoOn && audioManager.mode == AudioManager.MODE_IN_COMMUNICATION)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(if (useVoiceCall) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        tts.setAudioAttributes(audioAttributes)

        val mode = if (queueMode == TtsManager.QUEUE_ADD) {
            TextToSpeech.QUEUE_ADD
        } else {
            activeUtterances.clear()
            TextToSpeech.QUEUE_FLUSH
        }

        val utteranceId = "tts_utterance_id_${System.currentTimeMillis()}"
        activeUtterances.add(utteranceId)

        if (routeSaved == null) routeSaved = TtsAudioRoute.enter(context)
        val result = tts.speak(text, mode, null, utteranceId)
        if (result != TextToSpeech.SUCCESS) {
            activeUtterances.remove(utteranceId)
            if (activeUtterances.isEmpty()) {
                onSpeakingStateChanged(false)
            }
        }
    }

    override fun stop() {
        TtsAudioRoute.exit(context, routeSaved)
        routeSaved = null
        synchronized(pendingUtterances) {
            pendingUtterances.clear()
        }
        if (isInitialized) {
            activeUtterances.clear()
            val wasSpeaking = isSpeaking()
            textToSpeech?.stop()
            if (wasSpeaking) {
                onSpeakingStateChanged(false)
            }
        } else {
            onSpeakingStateChanged(false)
        }
    }

    override fun isSpeaking(): Boolean {
        return (isInitialized && (textToSpeech?.isSpeaking == true || activeUtterances.isNotEmpty())) ||
                pendingUtterances.isNotEmpty()
    }

    override fun shutdown() {
        synchronized(pendingUtterances) {
            pendingUtterances.clear()
        }
        activeUtterances.clear()
        textToSpeech?.let {
            it.stop()
            it.shutdown()
        }
        textToSpeech = null
        isInitialized = false
    }
}