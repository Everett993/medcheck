package com.medcheck.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import com.medcheck.app.reminder.EvidenceStore
import java.util.UUID

/**
 * 应用数据：时段、药品、打卡记录、设置。
 * 全部以 JSON 形式保存在 SharedPreferences 中（体积小、同步简单、可被小组件/通知直接读取）。
 * 未来要做多设备同步，只需要把 [AppData] 同步到服务器即可（见 README 的扩展说明）。
 */
@Serializable
data class AppData(
    val slots: List<DoseSlot> = defaultSlots(),
    val medicines: List<Medicine> = emptyList(),
    val records: List<CheckIn> = emptyList(),
    val keepReminderAfterWindow: Boolean = true,
    val vibrate: Boolean = true,
    val sound: Boolean = true,
    val useAlarmClock: Boolean = false,
    val reminderAtStart: Boolean = true,
    /** 锁屏时是否全屏弹出打卡界面（Android 14+ 需授予"闹钟和提醒"特殊权限） */
    val fullScreenCheckIn: Boolean = true,
    /** 到点时用语音播报一次（"该吃药了/该打针了"），每个时段每天只播报一次 */
    val voiceAnnouncement: Boolean = true,
    /** 播报音色：female=女声 / male=男声（取决于手机 TTS 引擎提供的声音，缺失时自动回退默认） */
    val voiceGender: String = "female",
    /** 自定义播报词；留空则用默认"该吃药了/该打针了，+时段名"（可用 {药} {时段} 占位） */
    val voiceCustomText: String = "",
    /** 自定义录音播报（家人自己录一段音频的文件名，存于 filesDir/voice/）；留空用 TTS 播报 */
    val voiceCustomAudio: String = "",
    /** 是否开启"到点未打卡自动提醒家人"（微信推送） */
    val familyPushEnabled: Boolean = false,
    /** 家人提醒用的推送令牌（PushPlus 微信推送） */
    val familyPushToken: String = "",
    /** 到点后超过多少分钟仍未打卡，就提醒家人（默认 30 分钟） */
    val familyUncheckinMinutes: Int = 30,
    /** 强绑定打卡：开启后，打卡必须先做一件事——拍照或语音（确认真的吃药） */
    val strongBinding: Boolean = false,
    /** 佐证文件（照片/录音）保留天数，到期自动删除（默认 3 天） */
    val evidenceDays: Int = 3
) {
    companion object {
        fun defaultSlots(): List<DoseSlot> = listOf(
            DoseSlot("s1", "早餐药", 7 * 60, 9 * 60),
            DoseSlot("s2", "午餐药", 11 * 60, 13 * 60),
            DoseSlot("s3", "晚餐药", 17 * 60, 19 * 60),
            DoseSlot("s4", "睡前针", 21 * 60, 23 * 60)
        )
    }
}

private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/**
 * 对 [AppData] 的便捷操作。
 * 这个仓库是“同步读取 + 同步写入”的，方便在 receiver / Glance 小组件里直接调用。
 */
object MedRepository {
    private const val PREFS = "medcheck_prefs"
    private const val KEY_DATA = "app_data"

    private val lock = Any()
    private val _data = MutableStateFlow(AppData())
    val data: StateFlow<AppData> = _data.asStateFlow()

    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            val sp = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val raw = sp.getString(KEY_DATA, null)
            val loaded = if (raw.isNullOrBlank()) AppData() else runCatching { json.decodeFromString(AppData.serializer(), raw) }.getOrDefault(AppData())
            _data.value = loaded
            initialized = true
            // 启动时顺带清理过期的佐证文件（照片/录音）
            EvidenceStore.cleanup(context, loaded.evidenceDays)
        }
    }

    fun load(context: Context): AppData {
        init(context)
        return _data.value
    }

    /** 小组件兜底用：读不出数据时返回一份空白默认数据，避免整个组件渲染失败 */
    fun empty(): AppData = AppData()

    private fun save(context: Context, data: AppData) {
        synchronized(lock) {
            _data.value = data
            val sp = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            // 记录只保留最近 400 条，避免无限增长
            val trimmed = data.copy(records = data.records.takeLast(400))
            sp.edit().putString(KEY_DATA, json.encodeToString(AppData.serializer(), trimmed)).apply()
            _data.value = trimmed
        }
    }

    // ---------- 药品 ----------
    fun addMedicine(context: Context, name: String, kind: MedKind, dose: String, note: String = ""): Medicine {
        val med = Medicine(
            id = "m_" + UUID.randomUUID().toString().take(8),
            name = name.trim(),
            kind = kind,
            dose = dose.trim(),
            note = note.trim()
        )
        val d = load(context)
        save(context, d.copy(medicines = d.medicines + med))
        return med
    }

    fun updateMedicine(context: Context, med: Medicine) {
        val d = load(context)
        save(context, d.copy(medicines = d.medicines.map { if (it.id == med.id) med else it }))
    }

    fun deleteMedicine(context: Context, id: String) {
        val d = load(context)
        save(
            context,
            d.copy(
                medicines = d.medicines.filterNot { it.id == id },
                slots = d.slots.map { if (it.defaultMedId == id) it.copy(defaultMedId = null) else it }
            )
        )
    }

    // ---------- 时段 ----------
    fun updateSlot(context: Context, slot: DoseSlot) {
        val d = load(context)
        save(context, d.copy(slots = d.slots.map { if (it.id == slot.id) slot else it }))
    }

    fun addSlot(context: Context, slot: DoseSlot) {
        val d = load(context)
        save(context, d.copy(slots = d.slots + slot))
    }

    fun deleteSlot(context: Context, id: String) {
        val d = load(context)
        save(context, d.copy(slots = d.slots.filterNot { it.id == id }))
    }

    // ---------- 打卡 ----------
    /** 返回写入的记录；如果该时段这天已经打过卡，返回已存在的记录（不重复写）。 */
    fun checkIn(
        context: Context,
        date: String,
        slot: DoseSlot,
        med: Medicine?,
        note: String = "",
        evidenceKind: String = EvidenceKind.NONE.name,
        evidenceFile: String = ""
    ): CheckIn {
        val d = load(context)
        val existing = d.records.firstOrNull { it.date == date && it.slotId == slot.id }
        if (existing != null) return existing
        val record = CheckIn(
            id = "c_" + UUID.randomUUID().toString().take(8),
            date = date,
            slotId = slot.id,
            slotName = slot.name,
            medId = med?.id,
            medName = med?.name ?: slot.name,
            medDose = med?.dose ?: "",
            medKind = med?.kind ?: MedKind.PILL,
            doneAt = System.currentTimeMillis(),
            note = note,
            evidenceKind = evidenceKind,
            evidenceFile = evidenceFile,
            evidenceAt = if (evidenceKind == EvidenceKind.NONE.name) 0 else System.currentTimeMillis()
        )
        save(context, d.copy(records = d.records + record))
        EvidenceStore.cleanup(context, d.evidenceDays)
        return record
    }

    fun undoCheckIn(context: Context, date: String, slotId: String) {
        val d = load(context)
        val rec = d.records.firstOrNull { it.date == date && it.slotId == slotId }
        if (rec != null && rec.evidenceFile.isNotBlank()) {
            EvidenceStore.delete(context, rec.evidenceFile)
        }
        save(context, d.copy(records = d.records.filterNot { it.date == date && it.slotId == slotId }))
    }

    fun findRecord(context: Context, date: String, slotId: String): CheckIn? {
        return load(context).records.firstOrNull { it.date == date && it.slotId == slotId }
    }

    fun lastRecord(context: Context): CheckIn? = load(context).records.maxByOrNull { it.doneAt }

    // ---------- 设置 ----------
    fun updateSettings(context: Context, transform: (AppData) -> AppData) {
        save(context, transform(load(context)))
    }

    /** 清空所有打卡记录（保留药品和时段设置），并删除所有佐证文件 */
    fun clearRecords(context: Context) {
        val d = load(context)
        d.records.forEach { if (it.evidenceFile.isNotBlank()) EvidenceStore.delete(context, it.evidenceFile) }
        save(context, d.copy(records = emptyList()))
    }

    /** 导出全部数据为 JSON 字符串（备份/迁移用） */
    fun exportJson(context: Context): String {
        return json.encodeToString(AppData.serializer(), load(context))
    }

    fun importJson(context: Context, raw: String): Boolean {
        return runCatching {
            val parsed = json.decodeFromString(AppData.serializer(), raw)
            save(context, parsed)
            true
        }.getOrDefault(false)
    }
}
