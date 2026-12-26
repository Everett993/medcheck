package com.medcheck.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medcheck.app.data.AppData
import com.medcheck.app.data.CalendarLogic
import com.medcheck.app.data.CheckIn
import com.medcheck.app.data.DayMark
import com.medcheck.app.data.SlotDayState
import com.medcheck.app.data.TimeLogic
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.delay

/**
 * 用药历史：紧凑月历 + 当天服药快照。日历圆点严格按“全部完成/有未完成/未来无点”显示，
 * 今天使用实际当前时间，不把还没服药的时段误报为已完成；可一键“回到今天”。
 */
@Composable
fun HistoryTab(data: AppData) {
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            nowMillis = System.currentTimeMillis()
        }
    }
    val zone = ZoneId.systemDefault()
    val clock = remember(nowMillis) { java.time.Clock.fixed(Instant.ofEpochMilli(nowMillis), zone) }
    val today = TimeLogic.today(clock)
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    var pickedDay by remember { mutableStateOf(today) }
    val isFuture = pickedDay.isAfter(today)
    val dayStates = remember(data, pickedDay, today, nowMillis / 60_000) {
        TimeLogic.statesOn(data, pickedDay.toString(), TimeLogic.minuteOfDay(clock), clock).sortedBy { it.opensAt }
    }
    val doneCount = dayStates.count { it.isDone }
    val orphanRecords = remember(data, pickedDay, dayStates) {
        val covered = dayStates.map { it.slot.id }.toSet()
        data.records.filter { it.date == pickedDay.toString() && it.slotId !in covered }.sortedBy { it.doneAt }
    }
    val weekNames = listOf("一", "二", "三", "四", "五", "六", "日")
    val dayDots = remember(data, month, today, today.toEpochDay()) {
        (1..month.lengthOfMonth()).map { month.atDay(it) }.associateWith { d -> CalendarLogic.mark(data, d, today) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            PageHeading(title = "用药历史", subtitle = "每一天的服药情况，都记在这里", modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp))
        }

        // ===== 紧凑月历：日期均匀成列，数字 17sp，圆点 6dp，行间距宽松易点 =====
        item {
            Column(Modifier.fillMaxWidth().softCard(shape = RoundedCornerShape(26.dp), color = Color(0xFFFCFBFE), elevation = 10.dp).padding(horizontal = 14.dp, vertical = 14.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    RoundIconButton(AppIcons.ChevronLeft, "上个月", { month = month.minusMonths(1) }, tint = PaperColors.Ink, bg = Color(0xFFF4F3F9), size = 38.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("${month.year}年${month.monthValue}月", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    if (month != YearMonth.from(today) || pickedDay != today) {
                        Text(
                            "回到今天", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PaperColors.VioletDeep,
                            modifier = Modifier.clip(PillShape).background(Color(0xFFF0ECFC)).clickable(role = Role.Button) {
                                month = YearMonth.from(today)
                                pickedDay = today
                            }.padding(horizontal = 12.dp, vertical = 9.dp).semantics { contentDescription = "日历回到今天" }
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    RoundIconButton(AppIcons.ChevronRight, "下个月", { month = month.plusMonths(1) }, tint = PaperColors.Ink, bg = Color(0xFFF4F3F9), size = 38.dp)
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth()) {
                    weekNames.forEach { w ->
                        Text(w, fontSize = 13.sp, color = PaperColors.Tertiary, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(7.dp))
                val leading = month.atDay(1).dayOfWeek.value - 1
                val cellCnt = leading + month.lengthOfMonth()
                val rowCnt = (cellCnt + 6) / 7
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(rowCnt) { r ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            repeat(7) { c ->
                                val idx = r * 7 + c - leading
                                if (idx < 1 || idx > month.lengthOfMonth()) {
                                    Box(Modifier.weight(1f).height(54.dp))
                                } else {
                                    val d = month.atDay(idx)
                                    val sel = d == pickedDay
                                    val isToday = d == today
                                    val mark = dayDots[d] ?: DayMark.NONE
                                    val dotColor = when (mark) { DayMark.FULL -> Color(0xFF1E9A63); DayMark.INCOMPLETE -> Color(0xFFE8735A); DayMark.NONE -> Color.Transparent }
                                    val dateLabel = "${d.monthValue}月${d.dayOfMonth}日"
                                    val markLabel = when (mark) { DayMark.FULL -> "全部完成"; DayMark.INCOMPLETE -> if (isToday) "今天还有未完成" else "有未完成"; DayMark.NONE -> if (d.isAfter(today)) "未来日期" else "没有用药安排" }
                                    Column(
                                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (sel) Color(0xFFF0ECFC) else Color.Transparent)
                                            .clickable(role = Role.Button) { pickedDay = d }
                                            .semantics(mergeDescendants = true) { contentDescription = "$dateLabel，$markLabel" + if (sel) "，已选中" else ""; if (sel) selected = true }
                                            .padding(vertical = 3.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Box(
                                            Modifier.size(34.dp).clip(CircleShape).background(if (sel) Color(0xFF1D7F5B) else Color.Transparent),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("$idx", fontSize = 17.sp, fontWeight = if (isToday || sel) FontWeight.Bold else FontWeight.SemiBold, color = if (sel) Color.White else PaperColors.Ink)
                                        }
                                        Spacer(Modifier.height(3.dp))
                                        // 未来不画点；无安排也不画灰点，保留占位高度保持所有行对齐。
                                        Box(Modifier.size(6.dp).clip(CircleShape).background(dotColor))
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFF7F6FB)).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFF1E9A63)))
                    Spacer(Modifier.width(5.dp)); Text("全部完成", fontSize = 12.sp, color = PaperColors.Sub)
                    Spacer(Modifier.width(14.dp))
                    Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFFE8735A)))
                    Spacer(Modifier.width(5.dp)); Text("有未完成", fontSize = 12.sp, color = PaperColors.Sub)
                    Spacer(Modifier.width(14.dp)); Text("未来不显示圆点", fontSize = 12.sp, color = PaperColors.Sub)
                }
            }
        }

        item {
            val wk = weekNames[pickedDay.dayOfWeek.value - 1]
            val summary = "${pickedDay.monthValue}月${pickedDay.dayOfMonth}日 · 周$wk" + if (dayStates.isEmpty()) "" else " · 已服用 $doneCount/${dayStates.size}"
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                Text(summary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = PaperColors.Ink, modifier = Modifier.softCard(shape = PillShape, color = Color(0xFFF9F8FC), elevation = 6.dp).padding(horizontal = 18.dp, vertical = 9.dp))
            }
        }

        if (dayStates.isEmpty() && orphanRecords.isEmpty()) {
            item {
                Column(Modifier.fillMaxWidth().softCard(shape = RoundedCornerShape(24.dp), color = Color(0xFFF9F8FC), elevation = 4.dp).padding(horizontal = 22.dp, vertical = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (isFuture) "这一天还没有用药安排" else "这一天没有用药记录", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
                    Spacer(Modifier.height(6.dp))
                    Text(if (isFuture) "未来日期不显示完成圆点，到了当天会按计划提醒。" else "可以在「药品」页添加时段和药品后再安排服药。", fontSize = 14.sp, color = PaperColors.Sub, textAlign = TextAlign.Center, lineHeight = 21.sp)
                }
            }
        } else {
            items(dayStates, key = { it.date + "|" + it.slot.id }) { st ->
                DayDoseHistoryCard(st, isFuture, data)
            }
            // 删除时段/药品后仍保留其已完成的快照记录，不依赖当前计划是否还存在。
            items(orphanRecords, key = { "snapshot_" + it.id }) { rec ->
                RemovedSlotRecordCard(rec)
            }
        }
    }
}

@Composable
private fun RemovedSlotRecordCard(rec: CheckIn) {
    Column(Modifier.fillMaxWidth().softCard(shape = RoundedCornerShape(24.dp), color = Color(0xFFE9F7F0), elevation = 6.dp).padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(rec.slotName.ifBlank { "已删除的时段" }, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
                Text("已删除的时段 · 历史记录", fontSize = 12.sp, color = PaperColors.Sub)
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Box(Modifier.clip(PillShape).background(if (rec.late) Color(0xFFFFDDD0) else Color(0xFFD1EDE0)).padding(horizontal = 10.dp, vertical = 5.dp)) {
                    Text(if (rec.late) "超时补记" else "已按时服用", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (rec.late) Color(0xFF9C3D27) else Color(0xFF176246))
                }
                Spacer(Modifier.height(4.dp))
                Text(TimeLogic.fmtDoneTime(rec), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
            }
        }
        Spacer(Modifier.height(10.dp))
        val recorded = rec.recordedMedicines.filter { it.name.isNotBlank() || it.dose.isNotBlank() }
        if (recorded.isEmpty()) Text("未选择药品", fontSize = 15.sp, color = PaperColors.Sub)
        else recorded.forEach { item ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                Text(item.name.ifBlank { "未填写药名" }, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = PaperColors.Ink, lineHeight = 23.sp, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Text(item.dose.ifBlank { "未填写用量" }, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color(0xFF355448), lineHeight = 23.sp, textAlign = TextAlign.End)
            }
        }
        if (rec.note.isNotBlank()) {
            Spacer(Modifier.height(7.dp))
            Text("备注：${rec.note}", fontSize = 14.sp, color = PaperColors.Sub, lineHeight = 21.sp)
        }
    }
}

@Composable
private fun DayDoseHistoryCard(st: SlotDayState, isFuture: Boolean, data: AppData) {
    val rec = st.checkIn
    val shape = RoundedCornerShape(24.dp)
    val background = when { rec != null -> Color(0xFFE9F7F0); isFuture -> Color(0xFFF5F4FA); st.isOverdue -> Color(0xFFFFF1EA); else -> Color(0xFFFDFCFF) }
    Column(Modifier.fillMaxWidth().softCard(shape = shape, color = background, elevation = 6.dp).padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(st.slot.name, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
                Spacer(Modifier.height(3.dp))
                Text(TimeLogic.timeRange(st.slot), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = PaperColors.Sub)
            }
            Spacer(Modifier.width(8.dp))
            when {
                rec != null -> Column(horizontalAlignment = Alignment.End) {
                    Box(Modifier.clip(PillShape).background(if (rec.late) Color(0xFFFFDDD0) else Color(0xFFD1EDE0)).padding(horizontal = 10.dp, vertical = 5.dp)) {
                        Text(if (rec.late) "超时补记" else "已按时服用", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (rec.late) Color(0xFF9C3D27) else Color(0xFF176246))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(TimeLogic.fmtDoneTime(rec), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
                }
                isFuture -> Text("已安排", fontSize = 14.sp, color = PaperColors.Sub, fontWeight = FontWeight.Medium)
                st.isOverdue -> Text("没有服药记录", fontSize = 14.sp, color = Color(0xFF9C3D27), fontWeight = FontWeight.SemiBold)
                else -> Text("待到点", fontSize = 14.sp, color = PaperColors.Sub, fontWeight = FontWeight.Medium)
            }
        }
        Spacer(Modifier.height(11.dp))
        val recorded = rec?.recordedMedicines?.filter { it.name.isNotBlank() || it.dose.isNotBlank() }.orEmpty()
        if (rec != null) {
            if (recorded.isEmpty() || recorded.all { it.name.isBlank() && it.dose.isBlank() }) {
                Text("未选择药品", fontSize = 15.sp, color = PaperColors.Sub)
            } else recorded.forEach { item ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                    Text(item.name.ifBlank { "未填写药名" }, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = PaperColors.Ink, lineHeight = 23.sp, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Text(item.dose.ifBlank { "未填写用量" }, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color(0xFF355448), lineHeight = 23.sp, textAlign = TextAlign.End)
                }
            }
            if (rec.note.isNotBlank()) {
                Spacer(Modifier.height(7.dp))
                Text("备注：${rec.note}", fontSize = 14.sp, color = PaperColors.Sub, lineHeight = 21.sp)
            }
        } else {
            val byId = data.medicines.associateBy { it.id }
        val planned = st.slot.doses.mapNotNull { item -> byId[item.medId]?.let { m -> m.name + " · " + item.dose.ifBlank { m.dose }.ifBlank { "按医嘱用量" } } }
        if (planned.isEmpty()) Text("未选择药品", fontSize = 15.sp, color = PaperColors.Sub)
        else planned.forEach { line -> Text(line, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = PaperColors.Ink, lineHeight = 25.sp) }
        if (!isFuture && st.isOverdue) {
            Spacer(Modifier.height(8.dp))
            Text("如果后来服用了，可以回到首页当时日期补记；这里不会自动记为已服用。", fontSize = 12.sp, color = PaperColors.Sub, lineHeight = 18.sp)
        }
        }
    }
}

