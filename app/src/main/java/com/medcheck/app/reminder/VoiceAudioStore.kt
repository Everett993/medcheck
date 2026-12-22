package com.medcheck.app.reminder

import android.content.Context
import java.io.File

/**
 * 自定义录音播报的音频文件存取。
 * 与打卡佐证（照片/录音，定期删除）不同：这里的录音是用户特意录的播报词，
 * 永久保留，直到用户重新录制或清除。
 */
object VoiceAudioStore {
    private const val DIR = "voice"

    fun dir(context: Context): File {
        val d = File(context.filesDir, DIR)
        if (!d.exists()) d.mkdirs()
        return d
    }

    fun file(context: Context, fileName: String): File = File(dir(context), fileName)

    fun exists(context: Context, fileName: String?): Boolean =
        !fileName.isNullOrBlank() && file(context, fileName).let { it.exists() && it.length() > 0 }

    /** 删除旧的播报录音（换新录音/清除时调用） */
    fun delete(context: Context, fileName: String?) {
        if (fileName.isNullOrBlank()) return
        runCatching {
            val f = file(context, fileName)
            if (f.exists()) f.delete()
        }
    }

    /** 用 MediaPlayer 播放一段播报录音；返回播放器（调用方持有，用完 release），失败返回 null */
    fun play(context: Context, fileName: String): android.media.MediaPlayer? = runCatching {
        android.media.MediaPlayer().apply {
            setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_ALARM) // 播报和闹钟同通道，锁屏/勿扰更可靠
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            setDataSource(file(context, fileName).absolutePath)
            prepare()
            start()
        }
    }.getOrNull()
}

/**
 * 播报音频的全局单例播放器：到点播报 / 设置页试听共用。
 * 新播报会打断上一次的（QUEUE_FLUSH 语义），播完自动释放。
 */
object VoicePlayer {
    @Volatile private var current: android.media.MediaPlayer? = null

    /** 停掉正在播的（试听前/播新录音前调用） */
    fun stop() {
        runCatching { current?.stop() }
        runCatching { current?.release() }
        current = null
    }

    /**
     * 播放一段录音；播完自动释放。[onResult] 回调成功开始播放或失败原因，
     * 设置页「试听录音」据此给用户提示，不会出现点了没反应的情况。
     */
    fun playOnce(context: Context, fileName: String, onResult: ((Boolean, String) -> Unit)? = null) {
        stop()
        val f = VoiceAudioStore.file(context, fileName)
        if (!f.exists() || f.length() <= 0L) {
            onResult?.invoke(false, "录音文件不存在，请重新录一段")
            return
        }
        val p = VoiceAudioStore.play(context, fileName)
        current = p
        if (p == null) {
            onResult?.invoke(false, "录音播放失败，请检查媒体音量")
            return
        }
        onResult?.invoke(true, "")
        p.setOnCompletionListener { mp ->
            runCatching { mp.release() }
            if (current === mp) current = null
        }
        p.setOnErrorListener { mp, _, _ ->
            runCatching { mp.release() }
            if (current === mp) current = null
            true
        }
    }
}
