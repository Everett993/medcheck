package com.medcheck.app.reminder

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * 语音播报（到点时用 TTS 读一句"该吃药了/该打针了"）。
 * 每个时段每天只在提醒第一次弹出时播报一次，不重复打扰。
 * 采用全局单例 + 应用上下文，避免重复初始化。
 */
object VoiceAnnouncer {
    private var tts: TextToSpeech? = null
    private var ready = false

    private fun getTts(context: Context): TextToSpeech? {
        if (tts == null) {
            ready = false
            tts = TextToSpeech(context.applicationContext) { status ->
                ready = status == TextToSpeech.SUCCESS
                if (ready) {
                    tts?.language = Locale.CHINESE
                }
            }
        }
        return tts
    }

    /** 播放一句话（如果还没准备好，等初始化完成后再播） */
    fun speak(context: Context, text: String) {
        val t = getTts(context) ?: return
        if (ready) {
            speakNow(t, text)
        } else {
            // TTS 初始化是异步的，初始化完成后回调里再播
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ready = true
                    tts?.language = Locale.CHINESE
                    speakNow(tts, text)
                }
            }
        }
    }

    private fun speakNow(tts: TextToSpeech?, text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "medcheck_tts")
    }
}
