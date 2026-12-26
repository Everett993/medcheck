package com.medcheck.app.data

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

/** 纯 JVM 时间/药单规则测试，不触发 Android 闹钟、通知或存储。 */
class DosePlanTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private fun at(date: String, hour: Int, minute: Int = 0): Clock =
        Clock.fixed(Instant.parse("${date}T%02d:%02d:00+08:00".format(hour, minute)), zone)

    private val meds = listOf(
        Medicine("a", "二甲双胍", MedKind.PILL, "500mg"),
        Medicine("b", "甘精胰岛素", MedKind.INJECTION, "10 单位"),
        Medicine("c", "维生素 D", MedKind.PILL, "1 粒", "随餐")
    )
    private val night = DoseSlot("night", "夜间用药", 22 * 60 + 30, 60, prescription = listOf(PrescriptionItem("a", "1 片"), PrescriptionItem("b", "8 单位")))
    private val dayData = AppData(slots = listOf(night), medicines = meds, records = emptyList())

    @Test fun crossMidnightKeepsOneDoseOnStartDate() {
        assertEquals(150, night.durationMinutes)
        assertTrue(night.endsNextDay)
        assertEquals("22:30–次日 01:00", TimeLogic.timeRange(night))
        val before = at("2026-12-25", 23, 10)
        val startStates = TimeLogic.todayStates(dayData, before)
        assertEquals(1, startStates.size)
        assertTrue(startStates[0].isDue && !startStates[0].isOverdue)
        assertEquals("2026-12-25", startStates[0].date)
        val after = at("2026-12-26", 0, 30)
        val lastNight = TimeLogic.statesOn(dayData, "2026-12-25", 30, after)
        assertTrue(lastNight.single().isDue)
        // 次日凌晨只归属昨夜这一条；次日 22:30 的新计划尚未开始。
        val due = TimeLogic.dueStates(dayData, after)
        assertEquals(listOf("night" to "2026-12-25"), due.map { it.slot.id to it.date })
        val nextToday = TimeLogic.todayStates(dayData, after).single()
        assertTrue(nextToday.isUpcoming && nextToday.date == "2026-12-26")
        assertTrue(TimeLogic.dueStates(dayData, after).single().checkIn == null)
        val end = at("2026-12-26", 1, 0)
        assertTrue(TimeLogic.dueStates(dayData, end).single().isOverdue)
        assertTrue(TimeLogic.dueStates(dayData.copy(keepReminderAfterWindow = false), end).isEmpty())
    }

    @Test fun midnightEndpointIsOnNextDayAndStaysAssignedToStart() {
        val late = DoseSlot("late", "午夜用药", 23 * 60, 0, prescription = listOf(PrescriptionItem("a", "1 片")))
        assertEquals(60, late.durationMinutes)
        assertEquals(true, late.endsNextDay)
        assertTrue(late.endsNextDay)
        assertEquals("23:00–次日 00:00", TimeLogic.timeRange(late))
        val now = at("2026-12-26", 0, 0)
        val states = TimeLogic.todayStates(dayData.copy(slots = listOf(late)), now)
        assertTrue(states.single().isUpcoming && states.single().date == "2026-12-26")
        // 恰好到午夜就是逾期：保留超时提醒时，昨夜那次仍可由用户主动补记；关闭后即离开提醒列表。
        val previous = TimeLogic.dueStates(dayData.copy(slots = listOf(late), keepReminderAfterWindow = true), now)
        assertEquals("2026-12-25", previous.single().date)
        assertTrue(previous.single().isOverdue && !previous.single().isDue)
        assertTrue(TimeLogic.dueStates(dayData.copy(slots = listOf(late), keepReminderAfterWindow = false), now).isEmpty())
    }

    private fun done(id: String, day: String, slot: String) = CheckIn(id, day, slot, "已记录", null, "", "", MedKind.PILL, 1L)

    @Test fun lateEveningOverdueDoseRemainsActionable() {
        val slot = DoseSlot("evening", "晚间用药", 17 * 60, 19 * 60, prescription = listOf(PrescriptionItem("a", "1 片")))
        val data = AppData(slots = listOf(slot), medicines = meds, records = listOf(done("prev", "2026-12-24", "evening")))
        val now = at("2026-12-25", 23, 30)
        val st = TimeLogic.todayStates(data, now).single()
        assertTrue(st.isOverdue && !st.isDue && !st.isDone)
        assertEquals(4 * 60 + 30, ((now.millis() - st.closesAt) / 60_000).toInt())
        assertEquals(1, TimeLogic.dueStates(data, now).size)
        assertNull(st.checkIn)
    }

    @Test fun yesterdayOrdinaryDosesDoNotLeakIntoTodayReminders() {
        val morning = DoseSlot("morning", "晨起用药", 7 * 60, 8 * 60)
        val yesterday = "2026-12-25" // 2026-12-26 09:00 的昨天；夜间时段从昨夜 22:30 开始
        val data = dayData.copy(slots = listOf(morning, night), records = emptyList())
        // 昨天早间普通时段没有记录，不能在今天上午继续作为逾期提醒；昨夜仍未记录的跨午夜时段仍归属昨天。
        val still = TimeLogic.dueStates(data, at("2026-12-26", 9))
        assertEquals(listOf("night" to yesterday, "morning" to "2026-12-26"), still.map { it.slot.id to it.date })
        assertTrue(still.all { it.isOverdue })
        assertTrue(still.none { it.date == yesterday && it.slot.id == "morning" })
        // 昨日正常时段仍应保留在昨日页面，能回到当时日期补记。
        assertEquals(1, TimeLogic.statesOn(data, yesterday, 0, at("2026-12-26", 9)).count { it.isOverdue && it.slot.id == "morning" })
        // 昨夜跨天时段已有真实记录时就不能再出现在提醒列表里。
        val doneNight = data.copy(records = listOf(done("ok", yesterday, "night")))
        assertEquals(listOf("morning" to "2026-12-26"), TimeLogic.dueStates(doneNight, at("2026-12-26", 9)).map { it.slot.id to it.date })
    }

    @Test fun freeDateWithClockStatesAndFutureNeverClaimsDone() {
        val morning = DoseSlot("morning", "晨起用药", 7 * 60, 8 * 60)
        val data = dayData.copy(slots = listOf(morning, night), medicines = meds, records = listOf(done("prev-morning", "2026-12-24", "morning"), done("prev-night", "2026-12-24", "night")))
        val now = at("2026-12-25", 8, 0)
        val states = TimeLogic.statesOn(data, "2026-12-25", 480, now)
        assertTrue(states.first().isOverdue)
        assertTrue(states.last().isUpcoming)
        // 今天只有早上一条真实到期；夜间 22:30 的计划必须保持未来状态，不进提醒列表。
        assertEquals(listOf("morning"), TimeLogic.dueStates(data, now).map { it.slot.id })
        // 过时的提醒只保留未服用的：昨日两条已有记录，不能混入今天的提醒列表。
        assertTrue(TimeLogic.dueStates(data, now).all { !it.isDone && it.date == "2026-12-25" })
        // 明日没有记录时，仅真正到点的 today 入选。
        assertTrue(TimeLogic.dueStates(data, now).none { it.date == "2026-12-26" })
        assertTrue(TimeLogic.statesOn(data, "2026-12-24", 0, now).all { it.isDone } && TimeLogic.statesOn(data, "2026-12-24", 0, now).all { !it.isOverdue })
        // 今天的时间窗即使已经过去，也不自动产生任何记录。
        assertTrue(TimeLogic.statesOn(data, "2026-12-25", 0, now).none { it.isDone })
    }

    @Test fun snapshotIsPerMedicineAndCancelOnlyRemovesItsRecord() {
        val rec = CheckIn("id", "2026-12-25", "night", "夜间用药", "a", "旧名", "旧量", MedKind.PILL, 1234L, medicines = listOf(RecordedMedicine("a", "二甲双胍", "1 片"), RecordedMedicine("b", "甘精胰岛素", "8 单位", MedKind.INJECTION)))
        assertEquals(listOf("a", "b"), rec.recordedMedicines.map { it.medId })
        assertEquals(listOf("1 片", "8 单位"), rec.recordedMedicines.map { it.dose })
        val old = CheckIn("old", "2026-12-25", "s", "晚间用药", null, "旧版药名", "1 片", MedKind.PILL, 10L)
        assertEquals(listOf("旧版药名"), old.recordedMedicines.map { it.name })
        assertEquals(MedKind.PILL, old.medKind)
    }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test fun jsonBackwardCompatibilityAndEmptyPrescription() {
        val legacy = """{"slots":[{"id":"old","name":"旧时段","startMin":1380,"endMin":60,"defaultMedId":"a"},{"id":"empty","name":"未选","startMin":480,"endMin":540}],"medicines":[],"records":[{"id":"oldrec","date":"2026-12-25","slotId":"old","slotName":"旧时段","medId":"a","medName":"旧药","medDose":"1片","medKind":"PILL","doneAt":1234}],"futureFlag":true}"""
        val data = json.decodeFromString(AppData.serializer(), legacy)
        assertEquals(listOf(PrescriptionItem("a")), data.slots[0].doses)
        assertTrue(data.slots[1].doses.isEmpty())
        assertEquals("旧药", data.records.single().recordedMedicines.single().name)
        // 新记录的完整快照保留，旧单药字段只读兼容。
        val rec = CheckIn("n", "2026-12-25", "old", "旧时段", null, "", "", MedKind.PILL, 20L, medicines = listOf(RecordedMedicine("a", "药A", "半片"), RecordedMedicine("b", "药B", "2粒")))
        val decoded = json.decodeFromString(CheckIn.serializer(), json.encodeToString(CheckIn.serializer(), rec))
        assertEquals(listOf("药A", "药B"), decoded.recordedMedicines.map { it.name })
        // 完整 AppData 往返不会丢掉每种药的独立用量。
        val app = AppData(slots = listOf(night), medicines = meds, records = listOf(decoded))
        val roundTrip = json.decodeFromString(AppData.serializer(), json.encodeToString(AppData.serializer(), app))
        assertEquals(app, roundTrip)
    }

    @Test fun validationDoesNotRequireNameOrPrescriptionButDoseIsRequiredForEachMedicine() {
        assertNotNull(TimeLogic.validateSlot("", 60, 120, emptyList(), meds, emptyList(), null))
        assertNull(TimeLogic.validateSlot("自定义时段", 60, 120, emptyList(), meds, emptyList(), null))
        assertEquals("请填写时段名称", TimeLogic.validateSlot("   ", 60, 120, emptyList(), meds, emptyList(), null))
        val items = listOf(PrescriptionItem("a", "1 片"), PrescriptionItem("b", "8 单位"))
        assertNull(TimeLogic.validateSlot("跨天", 22 * 60 + 30, 60, items, meds, emptyList(), null))
        assertEquals("请填写「二甲双胍」的用量", TimeLogic.validateSlot("跨天", 60, 120, listOf(PrescriptionItem("a", " ")), meds, emptyList(), null))
        assertTrue(TimeLogic.validateSlot("同药重复", 60, 120, listOf(PrescriptionItem("a", "1片"), PrescriptionItem("a", "2片")), meds, emptyList(), null)!!.contains("不能重复"))
        assertEquals("开始和结束时间不能相同", TimeLogic.validateSlot("x", 60, 60, emptyList(), meds, emptyList(), null))
        assertEquals("已有同名时段，请换一个名称", TimeLogic.validateSlot("晨间", 60, 120, emptyList(), meds, listOf(DoseSlot("x", "晨间", 60, 120)), null))
        assertNull(TimeLogic.validateSlot("晨间", 60, 120, emptyList(), meds, listOf(DoseSlot("x", "晨间", 60, 120)), "x"))
    }

    @Test fun calendarDotRules() {
        val dates = listOf("2026-12-23", "2026-12-24", "2026-12-25", "2026-12-26")
        val slots = listOf(DoseSlot("a", "早", 7 * 60, 8 * 60), DoseSlot("b", "晚", 18 * 60, 19 * 60))
        val rec: (String, String, String) -> CheckIn = ::done
        var data = AppData(slots = slots, records = listOf(rec("a1", "2026-12-23", "a"), rec("b1", "2026-12-23", "b"), rec("a2", "2026-12-24", "a"), rec("a3", "2026-12-25", "a")))
        assertEquals(DayMark.FULL, CalendarLogic.mark(data, LocalDate.parse("2026-12-23"), LocalDate.parse("2026-12-25")))
        assertEquals(DayMark.INCOMPLETE, CalendarLogic.mark(data, LocalDate.parse("2026-12-24"), LocalDate.parse("2026-12-25")))
        assertEquals(DayMark.INCOMPLETE, CalendarLogic.mark(data, LocalDate.parse("2026-12-25"), LocalDate.parse("2026-12-25")))
        assertEquals(DayMark.NONE, CalendarLogic.mark(data, LocalDate.parse("2026-12-26"), LocalDate.parse("2026-12-25")))
        // 即使字节里人为塞入未来记录，也不对未来日期画已完成圆点。
        data = data.copy(records = data.records + rec("future", "2026-12-26", "a") + rec("future2", "2026-12-26", "b"))
        assertEquals(DayMark.NONE, CalendarLogic.mark(data, LocalDate.parse("2026-12-26"), LocalDate.parse("2026-12-25")))
        // 早完成晚未完成仍然橙色；取消记录不再算完成。
        data = AppData(slots = slots, records = listOf(rec("morning", "2026-12-25", "a"), rec("evening", "2026-12-25", "b")))
        assertEquals(DayMark.FULL, CalendarLogic.mark(data, LocalDate.parse("2026-12-25"), LocalDate.parse("2026-12-25")))
        assertEquals(DayMark.INCOMPLETE, CalendarLogic.mark(data.copy(records = data.records.drop(1)), LocalDate.parse("2026-12-25"), LocalDate.parse("2026-12-25")))
        // 停用的时段不要求完成，也不使空的过去日期出现圆点。
        assertEquals(DayMark.NONE, CalendarLogic.mark(AppData(slots = slots.map { it.copy(enabled = false) }, records = data.records), LocalDate.parse("2026-12-25"), LocalDate.parse("2026-12-25")))
        assertEquals(DayMark.FULL, CalendarLogic.mark(AppData(slots = listOf(slots[0]), records = listOf(rec("morning", "2026-12-25", "a"))), LocalDate.parse("2026-12-25"), LocalDate.parse("2026-12-25")))
        assertEquals(DayMark.NONE, CalendarLogic.mark(AppData(slots = emptyList()), LocalDate.parse("2026-12-25"), LocalDate.parse("2026-12-25")))
    }

    @Test fun doneTimeAndCrossMidnightDateLabels() {
        val done = Instant.parse("2026-12-26T00:35:00+08:00").toEpochMilli()
        val rec = CheckIn("id", "2026-12-25", "night", "夜间用药", null, "二甲双胍", "1 片", MedKind.PILL, done)
        assertEquals("次日 00:35", TimeLogic.fmtDoneTime(rec, zone))
        assertEquals("00:35", TimeLogic.fmtTime(done, zone))
    }
}
