package com.medcheck.app.data

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** 与时间相关的纯逻辑（无 Android 依赖，便于单元测试）。 */
object TimeLogic {

    fun today(clock: Clock = Clock.systemDefaultZone()): LocalDate = LocalDate.now(clock)

    fun dateStr(date: LocalDate): String = date.toString()

    /** date 字符串（yyyy-MM-dd）是否是今天 */
    fun isToday(date: String): Boolean = date == dateStr(today())

    /** 当前分钟数（0~1439），无参便捷形式 */
    fun todayMin(): Int = minuteOfDay()

    fun fmtMin(min: Int): String = "%02d:%02d".format(min / 60, min % 60)

    /** 当前一天的分钟数，但超过 23:59 时封顶（用于判断最后一个时段是否还在进行） */
    fun minuteOfDay(clock: Clock = Clock.systemDefaultZone()): Int {
        val now = LocalTime.now(clock)
        return now.hour * 60 + now.minute
    }

    fun secondOfDay(clock: Clock = Clock.systemDefaultZone()): Int {
        val now = LocalTime.now(clock)
        return now.hour * 3600 + now.minute * 60 + now.second
    }

    /** 某个时段在指定日期的“开始时刻” */
    fun startOf(date: LocalDate, slot: DoseSlot, zone: ZoneId = ZoneId.systemDefault()): Long {
        return date.atTime(LocalTime.of(slot.startMin / 60, slot.startMin % 60))
            .atZone(zone).toInstant().toEpochMilli()
    }

    /** 某个时段在指定日期的“结束时刻” */
    fun endOf(date: LocalDate, slot: DoseSlot, zone: ZoneId = ZoneId.systemDefault()): Long {
        return date.atTime(LocalTime.of(slot.endMin / 60, slot.endMin % 60))
            .atZone(zone).toInstant().toEpochMilli()
    }

    /** 给定日期所有已启用时段，按开始时间排序 */
    fun slotsForDay(data: AppData, date: LocalDate, clock: Clock = Clock.systemDefaultZone()): List<DoseSlot> {
        val now = minuteOfDay(clock)
        return data.slots
            .filter { it.enabled }
            .sortedBy { it.startMin }
            .sortedWith(compareBy<DoseSlot> { it.startMin })
            .map { it }
    }

    /** 今天各时段的状态（用于主界面 / 小组件） */
    fun todayStates(data: AppData, clock: Clock = Clock.systemDefaultZone()): List<SlotDayState> {
        val date = today(clock)
        val ds = dateStr(date)
        return statesOn(data, ds, minuteOfDay(clock))
    }

    /** 指定日期各时段的状态；nowMin 用于判断该日时段是否进行中/超时 */
    fun statesOn(data: AppData, date: String, nowMin: Int): List<SlotDayState> {
        return data.slots
            .filter { it.enabled }
            .sortedBy { it.startMin }
            .map { slot ->
                // 同一时段的记录按时间升序取最早一条（正常每天只有一条）
                val rec = data.records.filter { it.date == date && it.slotId == slot.id }
                    .minByOrNull { it.doneAt }
                SlotDayState(date = date, slot = slot, checkIn = rec, isToday = date == dateStr(today()), nowMin = nowMin)
            }
    }

    /** 当前需要提醒的时段（正在进行中，或已过时段但今天还没打卡） */
    fun dueStates(data: AppData, clock: Clock = Clock.systemDefaultZone()): List<SlotDayState> {
        val keep = data.keepReminderAfterWindow
        return todayStates(data, clock).filter { s ->
            s.isDue || (keep && s.isOverdue)
        }
    }

    /** 当前“应该显示在主通知上”的那个时段：优先进行中的，其次已过时段的（按时间顺序最早的一条） */
    fun primaryDue(data: AppData, clock: Clock = Clock.systemDefaultZone()): SlotDayState? {
        val due = dueStates(data, clock)
        return due.firstOrNull { it.isDue } ?: due.firstOrNull()
    }

    /** 今日完成进度：done / total */
    fun todayProgress(data: AppData, clock: Clock = Clock.systemDefaultZone()): Pair<Int, Int> {
        val states = todayStates(data, clock)
        return states.count { it.isDone } to states.size
    }

    /** 下一个要开始的时段（没有进行中的提醒时用于显示“下次时间”） */
    fun nextUpcoming(data: AppData, clock: Clock = Clock.systemDefaultZone()): SlotDayState? {
        return todayStates(data, clock).firstOrNull { it.isUpcoming }
    }

    /** 把 epoch 毫秒格式化为 HH:mm */
    fun fmtTime(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val t = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalTime()
        return "%02d:%02d".format(t.hour, t.minute)
    }

    fun fmtDate(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val d = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()
        return "%d月%d日".format(d.monthValue, d.dayOfMonth)
    }

    /** 某日期某时刻是否落在时段区间内 */
    fun isWithinWindow(date: LocalDate, slot: DoseSlot, clock: Clock = Clock.systemDefaultZone()): Boolean {
        val now = LocalDateTime.now(clock)
        val start = date.atTime(LocalTime.of(slot.startMin / 60, slot.startMin % 60))
        val end = date.atTime(LocalTime.of(slot.endMin / 60, slot.endMin % 60))
        return !now.isBefore(start) && now.isBefore(end)
    }
}
