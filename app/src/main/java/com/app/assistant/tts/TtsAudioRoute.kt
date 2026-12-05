package com.app.assistant.tts

import android.content.Context
import android.media.AudioManager

/**
 * Маршрут звука для озвучки: медиа-устройство, а не «телефонный разговор».
 *
 * Проблема (2026-12-05): живой ответ звучал из динамика телефона, а «Переозвучить» —
 * из Bluetooth-колонки. Причина не в атрибутах потока (они уже USAGE_MEDIA), а в
 * РЕЖИМЕ аудио: пока приложение слушает микрофон, распознавание речи держит
 * `AudioManager.MODE_IN_COMMUNICATION`, и Android направляет воспроизведение в
 * «разговорное» устройство (динамик/наушник), игнорируя A2DP-колонку. Переозвучка
 * звучала правильно именно потому, что в этот момент микрофон уже не слушал.
 *
 * Поэтому на время воспроизведения режим временно возвращается в MODE_NORMAL, а
 * разговорный маршрут (SCO) отключается. После озвучки режим восстанавливается —
 * распознаванию он нужен обратно.
 */
object TtsAudioRoute {

    /** @return сохранённый режим, если его меняли, иначе null. */
    fun enter(context: Context): Int? {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (audioManager.mode == AudioManager.MODE_NORMAL && !audioManager.isBluetoothScoOn) return null
        val saved = audioManager.mode
        runCatching { if (audioManager.isBluetoothScoOn) audioManager.stopBluetoothSco() }
        runCatching { audioManager.mode = AudioManager.MODE_NORMAL }
        return saved
    }

    fun exit(context: Context, saved: Int?) {
        if (saved == null) return
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        runCatching { audioManager.mode = saved }
    }
}
