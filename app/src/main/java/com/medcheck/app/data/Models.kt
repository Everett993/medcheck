package com.medcheck.app.data

import kotlinx.serialization.Serializable

@Serializable
enum class MedKind { PILL, INJECTION }

/** 药单中的一种药；剂量是“这个时段”的用量，与药品库默认用量独立。 */
@Serializable
data class PrescriptionItem(val medId: String, val dose: String = "")

/** 记录保存当时的药品名、用量快照；后来改名、换药、取消记录不影响其它记录。 */
@Serializable
data class RecordedMedicine(
    val medId: String = "",
    val name: String = "",
    val dose: String = "",
    val kind: MedKind = MedKind.PILL
)

/** 时段归属开始日期；endMin < startMin 表示结束于次日（相同时间会被校验拒绝）。 */
@Serializable
data class DoseSlot(
    val id: String,
    val name: String,
    val startMin: Int,
    val endMin: Int,
    /** 旧版单药字段，只读兼容；新编辑一律写 prescription。 */
    val defaultMedId: String? = null,
    val enabled: Boolean = true,
    val prescription: List<PrescriptionItem> = emptyList()
) {
    val durationMinutes: Int
        get() {
            val raw = Math.floorMod(endMin - startMin, 1440)
            return if (raw == 0) 1440 else raw
        }
    val endsNextDay: Boolean get() = startMin + durationMinutes >= 1440
    val doses: List<PrescriptionItem>
        get() = prescription.ifEmpty {
            listOfNotNull(defaultMedId?.takeIf { it.isNotBlank() }?.let { PrescriptionItem(it) })
        }
    val planSignature: String
        get() = "$id|$name|$startMin|$endMin|$enabled|" + doses.joinToString(",") { "${it.medId}:${it.dose}" }
}

@Serializable
data class Medicine(
    val id: String,
    val name: String,
    val kind: MedKind = MedKind.PILL,
    val dose: String = "",
    val note: String = ""
)

@Serializable
data class CheckIn(
    val id: String,
    val date: String,
    val slotId: String,
    val slotName: String,
    val medId: String?,
    val medName: String,
    val medDose: String,
    val medKind: MedKind,
    val doneAt: Long,
    val note: String = "",
    val late: Boolean = false,
    val evidenceKind: String = EvidenceKind.NONE.name,
    val evidenceFile: String = "",
    val evidenceAt: Long = 0,
    /** 新记录的多药快照；旧记录为空时从上面的单药字段兼容。 */
    val medicines: List<RecordedMedicine> = emptyList()
) {
    val recordedMedicines: List<RecordedMedicine>
        get() = medicines.ifEmpty { listOf(RecordedMedicine(medId.orEmpty(), medName, medDose, medKind)) }
}

data class SlotDayState(
    val date: String,
    val slot: DoseSlot,
    val checkIn: CheckIn?,
    val isToday: Boolean,
    val nowMin: Int,
    val opensAt: Long = 0L,
    val closesAt: Long = 0L,
    val nowMillis: Long = 0L
) {
    val isDone: Boolean get() = checkIn != null
    val isUpcoming: Boolean get() = !isDone && nowMillis < opensAt
    val isDue: Boolean get() = !isDone && nowMillis >= opensAt && nowMillis < closesAt
    val isOverdue: Boolean get() = !isDone && nowMillis >= closesAt
}

enum class EvidenceKind { NONE, PHOTO, VOICE }
