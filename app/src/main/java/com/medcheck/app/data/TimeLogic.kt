package com.medcheck.app.data

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** 纯时间逻辑：状态只由真实到期时刻与记录决定，时间流逝本身绝不写入任何服药记录。 */
object TimeLogic {
    fun today(clock: Clock = Clock.systemDefaultZone()): LocalDate = LocalDate.now(clock)
    fun dateStr(date: LocalDate): String = date.toString()
    fun isToday(date: String): Boolean = date == dateStr(today())
    fun todayMin(): Int = minuteOfDay()
    fun fmtMin(min: Int): String = "%02d:%02d".format(Math.floorMod(min,1440) / 60, Math.floorMod(min,1440) % 60)
    fun minuteOfDay(clock: Clock = Clock.systemDefaultZone()): Int {
        val now = LocalTime.now(clock)
        return now.hour * 60 + now.minute
    }
    fun secondOfDay(clock: Clock = Clock.systemDefaultZone()): Int {
        val now = LocalTime.now(clock)
        return now.hour * 3600 + now.minute * 60 + now.second
    }
    fun startOf(date: LocalDate, slot: DoseSlot, zone: ZoneId = ZoneId.systemDefault()): Long =
        date.atTime(LocalTime.of(slot.startMin / 60, slot.startMin % 60)).atZone(zone).toInstant().toEpochMilli()
    /** 用日历分钟数推进，跨午夜仍是同一规则的同一次用药。 */
    fun endOf(date: LocalDate, slot: DoseSlot, zone: ZoneId = ZoneId.systemDefault()): Long =
        date.atTime(LocalTime.of(slot.startMin / 60, slot.startMin % 60)).atZone(zone)
            .plusMinutes(slot.durationMinutes.toLong()).toInstant().toEpochMilli()
    fun slotsForDay(data: AppData, date: LocalDate, clock: Clock = Clock.systemDefaultZone()): List<DoseSlot> =
        data.slots.filter { it.enabled }.sortedBy { it.startMin }

    fun todayStates(data: AppData, clock: Clock = Clock.systemDefaultZone()): List<SlotDayState> =
        statesOn(data, dateStr(today(clock)), minuteOfDay(clock), clock)

    /** 某个“归属日期”的所有启用时段。时段 23:00–01:00 归属开始的日期，次日 01:00 前仍是同一次进行中。 */
    fun statesOn(
        data: AppData, date: String, nowMin: Int, clock: Clock = Clock.systemDefaultZone()
    ): List<SlotDayState> {
        val day = LocalDate.parse(date)
        val zone = clock.zone
        val now = clock.millis()
        return data.slots.filter { it.enabled }.sortedBy { it.startMin }.map { slot ->
            val opens = startOf(day, slot, zone)
            val closes = endOf(day, slot, zone)
            val rec = data.records.filter { it.date == date && it.slotId == slot.id }.minByOrNull { it.doneAt }
            SlotDayState(date, slot, rec, day == today(clock), nowMin, opens, closes, now)
        }
    }

    /** 只返回真实到点的：跨午夜延续昨夜记录，不把明晚尚未开始的计划当逾时。 */
    fun dueStates(data: AppData, clock: Clock = Clock.systemDefaultZone()): List<SlotDayState> {
        val now = clock.millis()
        val today = today(clock)
        // 只为仍在提醒窗口内/待补记的跨午夜时段保留昨日归属日期；昨天普通的早、晚时段不能在今天继续冒出来。
        val carry = statesOn(data, dateStr(today.minusDays(1)), minuteOfDay(clock), clock)
            .filter { it.slot.endsNextDay && it.opensAt <= now }
        return (carry + statesOn(data, dateStr(today), minuteOfDay(clock), clock))
            .filter { !it.isDone && it.slot.enabled && it.opensAt <= now && (now < it.closesAt || data.keepReminderAfterWindow) }
    }
    fun primaryDue(data: AppData, clock: Clock = Clock.systemDefaultZone()): SlotDayState? {
        val due = dueStates(data, clock)
        return due.filter { it.isDue }.minByOrNull { it.opensAt } ?: due.minByOrNull { it.opensAt }
    }
    fun todayProgress(data: AppData, clock: Clock = Clock.systemDefaultZone()): Pair<Int, Int> {
        val states = todayStates(data, clock)
        return states.count { it.isDone } to states.size
    }
    fun nextUpcoming(data: AppData, clock: Clock = Clock.systemDefaultZone()): SlotDayState? {
        val now = clock.millis()
        val today = today(clock)
        return (statesOn(data, dateStr(today), minuteOfDay(clock), clock) +
            statesOn(data, dateStr(today.plusDays(1)), minuteOfDay(clock), clock))
            .filter { !it.isDone && it.opensAt > now }.minByOrNull { it.opensAt }
    }
    fun fmtTime(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val t = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalTime()
        return "%02d:%02d".format(t.hour, t.minute)
    }
    fun fmtDate(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val d = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()
        return "%d月%d日".format(d.monthValue, d.dayOfMonth)
    }
    /** 跨午夜完成的记录明确显示“次日”，避免误以为填错了日期。 */
    fun fmtDoneTime(record: CheckIn, zone: ZoneId = ZoneId.systemDefault()): String {
        val localDate = Instant.ofEpochMilli(record.doneAt).atZone(zone).toLocalDate()
        return (if (localDate.isAfter(LocalDate.parse(record.date))) "次日 " else "") + fmtTime(record.doneAt, zone)
    }
    fun timeRange(slot: DoseSlot): String =
        fmtMin(slot.startMin) + "–" + (if (slot.endsNextDay) "次日 " else "") + fmtMin(slot.endMin)
    fun isWithinWindow(date: LocalDate, slot: DoseSlot, clock: Clock = Clock.systemDefaultZone()): Boolean {
        val now = clock.millis()
        return now >= startOf(date, slot, clock.zone) && now < endOf(date, slot, clock.zone)
    }

    /** 统一的名称/时间/药单/用量校验，UI 与存储使用同一规则。空药单保留“未选择药品”的兼容状态。 */
    fun validateSlot(name: String, startMin: Int, endMin: Int, expected: List<PrescriptionItem>, medicines: List<Medicine>, existing: List<DoseSlot>, originalId: String?): String? {
        val trimName = name.trim()
        if (trimName.isEmpty()) return "请填写时段名称"
        if (existing.any { it.id != originalId && it.name.trim() == trimName }) return "已有同名时段，请换一个名称"
        if (startMin !in 0..1439 || endMin !in 0..1439) return "时间设置无效，请重新选择"
        if (startMin == endMin) return "开始和结束时间不能相同"
        if (expected.size > 20) return "一个时段最多添加 20 种药品"
        if (expected.map { it.medId }.distinct().size != expected.size) return "同一时段内药品不能重复"
        val byId = medicines.associateBy { it.id }
        for (item in expected) {
            val med = byId[item.medId] ?: return "有一种药品已不在药品列表中，请移除后重选"
            if (item.dose.isBlank()) return "请填写「${med.name}」的用量"
        }
        return null
    }
}

/** 日历圆点仅描述“已结束归属日期/今天”的完成情况；未来日期不显示圆点。 */
enum class DayMark { FULL, INCOMPLETE, NONE }

object CalendarLogic {
    fun mark(data: AppData, date: LocalDate, today: LocalDate): DayMark {
        if (date.isAfter(today)) return DayMark.NONE
        val ds = date.toString()
        val slots = data.slots.filter { it.enabled }.sortedBy { it.startMin }
        if (slots.isEmpty()) return DayMark.NONE
        val doneIds = data.records.asSequence().filter { it.date == ds }.map { it.slotId }.toSet()
        return if (slots.all { it.id in doneIds }) DayMark.FULL else DayMark.INCOMPLETE
    }
}
