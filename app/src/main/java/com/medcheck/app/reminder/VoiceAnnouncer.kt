package com.medcheck.app.reminder

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import com.medcheck.app.data.AppData
import java.util.Locale

/**
 * 语音播报（到点时用 TTS 读一句"该吃药了/该打针了"）。
 * 每个时段每天只在提醒第一次弹出时播报一次，不重复打扰。
 * 支持选择男声/女声（取决于手机 TTS 引擎提供的声音，缺失时回退默认），
 * 以及自定义播报词（可用 {药} {时段} 占位）。
 *
 * 只维护一个引擎实例：初始化是异步的，未就绪时先把要播的句子挂起，
 * 等 onInit 回调成功后再设置中文音色并播放。
 * 若默认引擎初始化失败（部分手机默认引擎为空 / Android 11+ 未声明 TTS_SERVICE 查询），
 * 会自动依次尝试系统里其它已安装的引擎，而不是直接报"初始化失败"。
 */
object VoiceAnnouncer {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ready = false
    private var initializing = false
    /** 记下当前 TTS 用的音色，切了设置后要重建引擎才生效 */
    private var appliedGender: String = "female"
    /** 当前引擎名；null 表示系统默认引擎 */
    private var currentEngine: String? = null
    /** 已经试过、失败过的引擎名，避免死循环重试 */
    private var failedEngines = mutableSetOf<String>()
    private var pending: Pending? = null

    /** 最近一次试听/播报是否成功，以及给界面显示的原因（设置页重进后也能看到上次结果） */
    @Volatile var lastOk: Boolean = false
    @Volatile var lastMessage: String = ""

    private data class Pending(val text: String, val onResult: ((Boolean, String) -> Unit)?)

    /** 确保存在一个与 gender 匹配的引擎实例；正在初始化或已就绪时复用。 */
    private fun ensureTts(context: Context, gender: String) {
        if (tts != null && appliedGender == gender && (ready || initializing)) return
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        tts = null
        ready = false
        appliedGender = gender
        failedEngines = mutableSetOf()
        createEngine(context.applicationContext, gender, null)
    }

    /** 用指定引擎（null=系统默认）创建实例。 */
    private fun createEngine(app: Context, gender: String, engineName: String?) {
        runCatching { tts?.shutdown() }
        tts = null
        ready = false
        initializing = true
        currentEngine = engineName
        val created = if (engineName == null) {
            TextToSpeech(app) { status -> onInit(app, gender, engineName, status) }
        } else {
            TextToSpeech(app, { status -> onInit(app, gender, engineName, status) }, engineName)
        }
        tts = created
    }

    private fun onInit(app: Context, gender: String, engineName: String?, status: Int) {
        // 个别引擎的回调不在主线程，统一切回主线程
        mainHandler.post {
            if (engineName != currentEngine) return@post // 已经换过引擎，丢弃旧回调
            initializing = false
            if (status == TextToSpeech.SUCCESS && applyVoice(tts, gender)) {
                ready = true
                val p = pending
                pending = null
                if (p != null) speakNow(tts, p.text, p.onResult)
                return@post
            }
            // 失败：换一个没试过的引擎重试；都没有了才报错
            val reason = if (status == TextToSpeech.SUCCESS) "中文语音包缺失" else "引擎不可用"
            val failedName = engineName ?: runCatching { tts?.defaultEngine }.getOrNull()
            if (!failedName.isNullOrBlank()) failedEngines += failedName
            // getEngines() 是实例方法：默认引擎实例起不来时，用它列出系统里其它已安装的引擎依次重试
            val next = runCatching {
                tts?.getEngines()?.map { info -> info.name }
                    ?.filterNot { it in failedEngines }
                    ?.firstOrNull()
            }.getOrNull()
            if (next != null) {
                createEngine(app, gender, next)
                return@post
            }
            val p = pending
            pending = null
            lastOk = false
            lastMessage = if (reason == "中文语音包缺失")
                "手机的语音引擎不支持中文，请到系统设置里安装中文语音包"
            else
                "语音播报初始化失败（$reason），请检查系统的「文字转语音」引擎是否已启用"
            p?.onResult?.invoke(false, lastMessage)
        }
    }

    /** 按设置选声音：中文 + 指定性别；该引擎没有对应声音时保持默认。返回中文是否可用。 */
    private fun applyVoice(t: TextToSpeech?, gender: String): Boolean {
        if (t == null) return false
        return runCatching {
            var langOk = false
            for (l in listOf(Locale.CHINA, Locale.SIMPLIFIED_CHINESE, Locale.CHINESE)) {
                val r = t.setLanguage(l)
                if (r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED) {
                    langOk = true
                    break
                }
            }
            if (!langOk) return@runCatching false
            if (android.os.Build.VERSION.SDK_INT >= 21) {
                val wantFemale = gender != "male"
                val voices = runCatching { t.voices }.getOrNull().orEmpty()
                val candidates = voices.filter { it.locale.language == "zh" && !it.isNetworkConnectionRequired }
                if (candidates.isNotEmpty()) {
                    val female = candidates.filter { it.name.contains("female", true) }
                    val male = candidates.filter { it.name.contains("male", true) && !it.name.contains("female", true) }
                    val pick = if (wantFemale) {
                        female.firstOrNull() ?: candidates.firstOrNull()
                    } else {
                        male.firstOrNull() ?: candidates.firstOrNull()
                    }
                    if (pick != null) runCatching { t.setVoice(pick) }
                }
            }
            true
        }.getOrDefault(false)
    }

    /** 拼播报词：自定义词支持 {药} {时段} 占位；留空用默认 */
    fun buildAnnouncement(data: AppData, isInjection: Boolean, slotName: String, medName: String?): String {
        val custom = data.voiceCustomText.trim()
        if (custom.isNotEmpty()) {
            return custom
                .replace("{药}", medName ?: "")
                .replace("{时段}", slotName)
        }
        return (if (isInjection) "该用药了，" else "该服药了，") + slotName
    }

    /**
     * 把设置页正在编辑的草稿拼成一句可试听的示范词：
     * {时段} 用第一个启用时段的名称，{药} 优先用该时段绑定的药，其次第一瓶药，最后用"您的药"兜底。
     */
    fun previewText(data: AppData, draft: String): String {
        val slot = data.slots.firstOrNull { it.enabled } ?: data.slots.firstOrNull()
        val slotName = slot?.name ?: "用药"
        val byId = data.medicines.associateBy { it.id }
        val boundNames = slot?.doses?.mapNotNull { byId[it.medId]?.name }.orEmpty()
        val medName = boundNames.takeIf { it.isNotEmpty() }?.joinToString("、")
            ?: data.medicines.firstOrNull()?.name ?: "您的药"
        val raw = draft.trim()
        if (raw.isEmpty()) {
            val injection = boundNames.isNotEmpty() && slot?.doses?.any { byId[it.medId]?.kind == com.medcheck.app.data.MedKind.INJECTION } == true
            return (if (injection) "该用药了，" else "该服药了，") + slotName
        }
        return raw.replace("{药}", medName).replace("{时段}", slotName)
    }

    /** 播放一句话（如果还没准备好，等初始化完成后再播） */
    fun speak(context: Context, text: String) {
        val gender = runCatching { com.medcheck.app.data.MedRepository.load(context).voiceGender }.getOrDefault("female")
        speak(context, gender, text)
    }

    /**
     * 播放一句话。[onResult] 在主线程回调：成功开始播放为 (true, 提示语)，
     * 失败为 (false, 给用户看的原因)，方便设置页试听给出明确反馈。
     */
    fun speak(context: Context, gender: String, text: String, onResult: ((Boolean, String) -> Unit)? = null) {
        if (text.isBlank()) {
            lastOk = false
            lastMessage = "播报内容为空"
            onResult?.invoke(false, lastMessage)
            return
        }
        val app = context.applicationContext
        mainHandler.post {
            ensureTts(app, gender)
            val t = tts
            if (t == null) {
                lastOk = false
                lastMessage = "语音播报初始化失败，请检查系统的「文字转语音」引擎是否已启用"
                onResult?.invoke(false, lastMessage)
                return@post
            }
            if (ready) {
                speakNow(t, text, onResult)
            } else {
                // 初始化还没完成：挂起，等 onInit 回调里接着播
                pending = Pending(text, onResult)
            }
        }
    }

    /** 立即停止 TTS 播报（切换试听来源时用） */
    fun stop() {
        pending = null
        runCatching { tts?.stop() }
    }

    private fun speakNow(t: TextToSpeech?, text: String, onResult: ((Boolean, String) -> Unit)?) {
        if (t == null) {
            lastOk = false
            lastMessage = "语音引擎不可用"
            onResult?.invoke(false, lastMessage)
            return
        }
        val r = runCatching {
            t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "medcheck_" + System.currentTimeMillis())
        }.getOrDefault(TextToSpeech.ERROR)
        if (r == TextToSpeech.SUCCESS) {
            lastOk = true
            lastMessage = "正在试听：$text"
            onResult?.invoke(true, lastMessage)
        } else {
            lastOk = false
            lastMessage = "语音播放失败，请检查媒体音量或系统的「文字转语音」设置"
            onResult?.invoke(false, lastMessage)
        }
    }
}
