package com.medcheck.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import com.medcheck.app.reminder.EvidenceStore
import java.time.LocalDate
import java.util.UUID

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
    val fullScreenCheckIn: Boolean = true,
    val voiceAnnouncement: Boolean = true,
    val voiceGender: String = "female",
    val voiceCustomText: String = "",
    val voiceCustomAudio: String = "",
    val familyPushEnabled: Boolean = false,
    val familyPushToken: String = "",
    val familyUncheckinMinutes: Int = 30,
    val strongBinding: Boolean = false,
    val evidenceDays: Int = 3,
    val motionSwitches: Boolean = true,
    val motionScale: Float = 1f
) {
    companion object {
        /** 只用于首次安装的空白模板；已有安装保留用户自己的时段，不悄悄重命名。 */
        fun defaultSlots(): List<DoseSlot> = listOf(
            DoseSlot("s1", "早间用药", 7 * 60, 9 * 60),
            DoseSlot("s2", "午间用药", 11 * 60, 13 * 60),
            DoseSlot("s3", "晚间用药", 17 * 60, 19 * 60),
            DoseSlot("s4", "睡前用药", 21 * 60, 23 * 60)
        )
    }
}

private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/** 同步读写用锁保护。修改、记录、取消全部落盘到同一份 JSON，旧数据缺省字段会自动按默认值读取。 */
object MedRepository {
    private const val PREFS = "medcheck_prefs"
    private const val KEY_DATA = "app_data"
    private const val MAX_RECORDS = 400
    private val lock = Any()
    private val _data = MutableStateFlow(AppData())
    val data: StateFlow<AppData> = _data.asStateFlow()
    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            val sp = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val raw = sp.getString(KEY_DATA, null)
            val loaded = if (raw.isNullOrBlank()) AppData() else runCatching {
                json.decodeFromString(AppData.serializer(), raw)
            }.getOrDefault(AppData())
            _data.value = loaded
            initialized = true
            EvidenceStore.cleanup(context, loaded.evidenceDays)
        }
    }

    fun load(context: Context): AppData {
        init(context)
        return _data.value
    }

    fun empty(): AppData = AppData()

    private fun save(context: Context, data: AppData) {
        synchronized(lock) {
            val sp = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            // 按落盘时间保留最新记录，避免写入较早 date 的补记把别的记录挤掉。
            val trimmed = data.copy(records = data.records.sortedBy { it.doneAt }.takeLast(MAX_RECORDS))
            val ok = sp.edit().putString(KEY_DATA, json.encodeToString(AppData.serializer(), trimmed)).commit()
            if (!ok) throw IllegalStateException("记录保存失败，请重试")
            _data.value = trimmed
        }
    }

    // ---------- 药品库 ----------
    fun addMedicine(context: Context, name: String, kind: MedKind, dose: String, note: String = ""): Medicine {
        val med = Medicine("m_" + UUID.randomUUID().toString().take(8), name.trim(), kind, dose.trim(), note.trim())
        synchronized(lock) {
            val d = load(context)
            save(context, d.copy(medicines = d.medicines + med))
        }
        return med
    }

    fun updateMedicine(context: Context, med: Medicine) {
        synchronized(lock) {
            val d = load(context)
            save(context, d.copy(medicines = d.medicines.map { if (it.id == med.id) med else it }))
        }
    }

    /** 删除药品库项目只解除时段里的引用，不改历史快照。 */
    fun deleteMedicine(context: Context, id: String) {
        synchronized(lock) {
            val d = load(context)
            val slots = d.slots.map { s ->
                if (s.doses.none { it.medId == id }) s else {
                    val remaining = s.prescription.filterNot { it.medId == id }
                    s.copy(
                        prescription = remaining,
                        defaultMedId = if (s.defaultMedId == id) remaining.firstOrNull()?.medId else s.defaultMedId
                    )
                }
            }
            save(context, d.copy(medicines = d.medicines.filterNot { it.id == id }, slots = slots))
        }
    }

    // ---------- 时段 + 多药药单 ----------
    private fun checkedSlot(d: AppData, slot: DoseSlot, originalId: String?): DoseSlot {
        val normalized = slot.copy(
            name = slot.name.trim(),
            prescription = slot.prescription.map { it.copy(medId = it.medId.trim(), dose = it.dose.trim()) },
            defaultMedId = slot.prescription.firstOrNull()?.medId
        )
        TimeLogic.validateSlot(normalized.name, normalized.startMin, normalized.endMin, normalized.doses, d.medicines, d.slots, originalId)?.let { error(it) }
        return normalized
    }

    fun updateSlot(context: Context, slot: DoseSlot) {
        synchronized(lock) {
            val d = load(context)
            val checked = checkedSlot(d, slot, slot.id)
            save(context, d.copy(slots = d.slots.map { if (it.id == slot.id) checked else it }))
        }
    }

    fun addSlot(context: Context, slot: DoseSlot) {
        synchronized(lock) {
            val d = load(context)
            val checked = checkedSlot(d, slot, null)
            save(context, d.copy(slots = d.slots + checked))
        }
    }

    fun deleteSlot(context: Context, id: String) {
        synchronized(lock) {
            val d = load(context)
            save(context, d.copy(slots = d.slots.filterNot { it.id == id }))
        }
    }

    // ---------- 服药记录 ----------
    /** 新记录快照整份药单；相同归属日同时段已有记录时返回原记录，绝不重复、也不自动写入。 */
    fun checkIn(
        context: Context,
        date: String,
        slot: DoseSlot,
        note: String = "",
        evidenceKind: String = EvidenceKind.NONE.name,
        evidenceFile: String = ""
    ): CheckIn {
        synchronized(lock) {
            val d = load(context)
            val existing = d.records.firstOrNull { it.date == date && it.slotId == slot.id }
            if (existing != null) return existing
            val now = System.currentTimeMillis()
            val isLate = now >= TimeLogic.endOf(LocalDate.parse(date), slot)
            val medById = d.medicines.associateBy { it.id }
            val snapshot = slot.doses.mapNotNull { item ->
                medById[item.medId]?.let { RecordedMedicine(it.id, it.name, item.dose.ifBlank { it.dose }, it.kind) }
            }
            val record = CheckIn(
                id = "c_" + UUID.randomUUID().toString().take(8),
                late = isLate,
                date = date,
                slotId = slot.id,
                slotName = slot.name,
                medId = snapshot.firstOrNull()?.medId,
                medName = snapshot.joinToString("、") { it.name },
                medDose = snapshot.joinToString("、") { it.dose },
                medKind = if (snapshot.any { it.kind == MedKind.INJECTION }) MedKind.INJECTION else MedKind.PILL,
                doneAt = now,
                note = note.trim(),
                evidenceKind = evidenceKind,
                evidenceFile = evidenceFile,
                evidenceAt = if (evidenceKind == EvidenceKind.NONE.name) 0 else now,
                medicines = snapshot
            )
            save(context, d.copy(records = d.records + record))
            EvidenceStore.cleanup(context, d.evidenceDays)
            return record
        }
    }

    /** 取消某次误记录的服药，恢复未服状态；仅删除此记录独占的照片。 */
    fun cancelCheckIn(context: Context, recordId: String): Boolean {
        synchronized(lock) {
            val d = load(context)
            val rec = d.records.firstOrNull { it.id == recordId } ?: return false
            val remaining = d.records.filterNot { it.id == recordId }
            save(context, d.copy(records = remaining))
            // 落盘成功后再删除独占照片，避免存储失败时留下“记录还在、照片已删”的状态。
            if (rec.evidenceFile.isNotBlank() && remaining.none { it.evidenceFile == rec.evidenceFile } && rec.evidenceKind == EvidenceKind.PHOTO.name) {
                EvidenceStore.delete(context, rec.evidenceFile)
            }
            return true
        }
    }

    fun findRecord(context: Context, date: String, slotId: String): CheckIn? =
        load(context).records.firstOrNull { it.date == date && it.slotId == slotId }

    fun lastRecord(context: Context): CheckIn? = load(context).records.maxByOrNull { it.doneAt }

    // ---------- 设置 / 备份 ----------
    fun updateSettings(context: Context, transform: (AppData) -> AppData) {
        synchronized(lock) {
            val d = transform(load(context))
            val before = load(context).evidenceDays
            save(context, d)
            if (d.evidenceDays != before) EvidenceStore.cleanup(context, d.evidenceDays)
        }
    }

    fun clearRecords(context: Context) {
        synchronized(lock) {
            val d = load(context)
            d.records.forEach { if (it.evidenceFile.isNotBlank()) EvidenceStore.delete(context, it.evidenceFile) }
            save(context, d.copy(records = emptyList()))
        }
    }

    fun exportJson(context: Context): String = json.encodeToString(AppData.serializer(), load(context))

    fun importJson(context: Context, raw: String): Boolean = runCatching {
        val parsed = json.decodeFromString(AppData.serializer(), raw)
        synchronized(lock) { save(context, parsed) }
        true
    }.getOrDefault(false)
}
