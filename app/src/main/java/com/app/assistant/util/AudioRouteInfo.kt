package com.app.assistant.util

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioTrack

/**
 * Куда реально идёт звук прямо сейчас.
 *
 * Нужно, чтобы не гадать «слышит ли колонка»: у AudioTrack есть routedDevice (API 24+),
 * то есть устройство, на которое платформа маршрутизирует ЭТОТ поток, и
 * playbackHeadPosition — сколько сэмплов уже реально проиграно.
 */
object AudioRouteInfo {

    fun name(type: Int): String = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "speaker"
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "earpiece"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "bluetooth-a2dp"
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "bluetooth-sco"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "wired"
        AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> "usb"
        else -> "type$type"
    }

    /** Устройство, на которое маршрутизирован конкретный поток. */
    fun trackedRoute(track: AudioTrack?): String =
        runCatching { name(track?.routedDevice?.type ?: AudioDeviceInfo.TYPE_UNKNOWN) }
            .getOrDefault("unknown")

    /** Активное выходное устройство системы (для TTS, у которого нет своего трека). */
    fun systemRoute(context: Context): String = runCatching {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val a2dp = outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
        val sco = outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
        when {
            sco != null && am.isBluetoothScoOn -> "bluetooth-sco"
            a2dp != null -> "bluetooth-a2dp"
            else -> "speaker"
        }
    }.getOrDefault("unknown")

    /** Сколько сэмплов потока уже проиграно (растёт, пока звук идёт). */
    fun playedSamples(track: AudioTrack?): Long =
        runCatching { track?.playbackHeadPosition?.toLong() ?: 0L }.getOrDefault(0L)
}
