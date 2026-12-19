package com.medcheck.app.reminder

import android.content.Context
import android.speech.tts.TextToSpeech
import com.medcheck.app.data.AppData
import java.util.Locale

/**
 * 语音播报（到点时用 TTS 读一句"该吃药了/该打针了"）。
 * 每个时段每天只在提醒第一次弹出时播报一次，不重复打扰。
 * 支持选择男声/女声（取决于手机 TTS 引擎提供的声音，缺失时回退默认），
 * 以及自定义播报词（可用 {药} {时段} 占位）。
 * 采用全局单例 + 应用上下文，避免重复初始化。
 */
object VoiceAnnouncer {
    private var tts: TextToSpeech? = null
    private var ready = false
    /** 记下当前 TTS 用的音色，切了设置后要重建引擎才生效 */
    private var appliedGender: String = "female"

    private fun getTts(context: Context, gender: String): TextToSpeech? {
        if (tts == null || appliedGender != gender) {
            runCatching { tts?.shutdown() }
            ready = false
            appliedGender = gender
            tts = TextToSpeech(context.applicationContext) { status ->
                ready = status == TextToSpeech.SUCCESS
                if (ready) {
                    applyVoice(tts, gender)
                }
            }
        }
        return tts
    }

    /** 按设置选声音：中文 + 指定性别；该引擎没有对应声音时保持默认 */
    private fun applyVoice(t: TextToSpeech?, gender: String) {
        if (t == null) return
        runCatching {
            t.language = Locale.CHINESE
            if (android.os.Build.VERSION.SDK_INT >= 21) {
                val wantFemale = gender != "male"
                val voices = t.voices ?: return@runCatching
                val candidates = voices.filter { it.locale.language == "zh" && !it.isNetworkConnectionRequired }
                val pick = candidates.firstOrNull { wantFemale == (it.name.contains("female", true) || (!it.name.contains("male", true))) }
                    ?: candidates.firstOrNull()
                if (pick != null) {
                    val ok = t.setVoice(pick)
                    if (ok < 0) t.voice = pick
                }
            }
        }
    }

    /** 拼播报词：自定义词支持 {药} {时段} 占位；留空用默认 */
    fun buildAnnouncement(data: AppData, isInjection: Boolean, slotName: String, medName: String?): String {
        val custom = data.voiceCustomText.trim()
        if (custom.isNotEmpty()) {
            return custom
                .replace("{药}", medName ?: "")
                .replace("{时段}", slotName)
        }
        return (if (isInjection) "该打针了，" else "该吃药了，") + slotName
    }

    /** 播放一句话（如果还没准备好，等初始化完成后再播） */
    fun speak(context: Context, text: String) {
        val gender = runCatching { com.medcheck.app.data.MedRepository.load(context).voiceGender }.getOrDefault("female")
        speak(context, gender, text)
    }

    fun speak(context: Context, gender: String, text: String) {
        // 有用户自录的播报音频时优先放录音（由调用方先判断），这里保持 TTS 逻辑
        val t = getTts(context, gender) ?: return
        if (ready) {
            speakNow(t, text)
        } else {
            // TTS 初始化是异步的，初始化完成后回调里再播
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ready = true
                    applyVoice(tts, gender)
                    speakNow(tts, text)
                }
            }
        }
    }

    /** 立即停止 TTS 播报（切换试听来源时用） */
    fun stop() {
        runCatching { tts?.stop() }
    }

    private fun speakNow(tts: TextToSpeech?, text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "medcheck_tts")
    }
}
