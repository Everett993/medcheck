package com.medcheck.app.data

import kotlinx.serialization.Serializable

/** 药品类别：药片 / 注射 */
@Serializable
enum class MedKind { PILL, INJECTION }

/**
 * 一个服药时段，例如“早餐药” 07:00–09:00。
 * startMin / endMin 为一天中的分钟数（0–1439）。
 */
@Serializable
data class DoseSlot(
    val id: String,
    val name: String,
    val startMin: Int,
    val endMin: Int,
    /** 默认绑定的药品 id；null 表示到点再选 */
    val defaultMedId: String? = null,
    /** 是否启用该时段 */
    val enabled: Boolean = true
)

/** 自定义药品 */
@Serializable
data class Medicine(
    val id: String,
    val name: String,
    val kind: MedKind = MedKind.PILL,
    /** 剂量/说明，例如“1 片”“10 单位（短效）” */
    val dose: String = "",
    val note: String = ""
)

/** 打卡方式：PHOTO=拍照打卡 / NONE=普通打卡；VOICE 为旧版数据兼容保留 */
enum class EvidenceKind { NONE, PHOTO, VOICE }

/** 一条打卡记录 */
@Serializable
data class CheckIn(
    val id: String,
    val date: String,        // yyyy-MM-dd
    val slotId: String,
    val slotName: String,
    val medId: String?,
    val medName: String,
    val medDose: String,
    val medKind: MedKind,
    val doneAt: Long,        // epoch millis
    val note: String = "",
    /** 补打卡：时段已过后才打的卡（需要佐证 + 可写备注） */
    val late: Boolean = false,
    /** 佐证方式：PHOTO=拍照 / VOICE=语音 / NONE=无 */
    val evidenceKind: String = EvidenceKind.NONE.name,
    /** 佐证文件相对路径（app 私有目录 filesDir/evidence/ 下），到期自动删除 */
    val evidenceFile: String = "",
    /** 佐证采集时间（epoch millis） */
    val evidenceAt: Long = 0
)

/** 统计 / 汇总视图 */
data class SlotDayState(
    val date: String,
    val slot: DoseSlot,
    val checkIn: CheckIn?,
    val isToday: Boolean,
    val nowMin: Int
) {
    val isDone: Boolean get() = checkIn != null
    /** 时段尚未开始 */
    val isUpcoming: Boolean get() = !isDone && nowMin < slot.startMin
    /** 时段进行中（到点了，应该吃） */
    val isDue: Boolean get() = !isDone && nowMin in slot.startMin until slot.endMin
    /** 已过时段但还没打卡（仍会一直提醒，直到打卡） */
    val isOverdue: Boolean get() = !isDone && nowMin >= slot.endMin
}
