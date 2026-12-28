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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.Role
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
    LaunchedEffect(today) {
        month = YearMonth.from(today)
        pickedDay = today
    }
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
        contentPadding = PaddingValues(start = 26.dp, end = 27.dp, top = 0.dp, bottom = 117.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        item {
            Text("用药历史", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF34303C), letterSpacing = (-0.25).sp, lineHeight = 35.sp, modifier = Modifier.padding(start = 1.dp, top = 1.dp))
        }

        // ===== 紧凑月历：日期均匀成列，数字 17sp，圆点 6dp，行间距宽松易点 =====
        item {
            Column(Modifier.fillMaxWidth().padding(top = 7.dp).homeTint(Color(0xFFFAF9FB), Color(0xFFF5F4F6), outline = Color(0xFFF8F7F9), shape = RoundedCornerShape(23.dp)).padding(horizontal = 6.dp, vertical = 6.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    RoundIconButton(AppIcons.ChevronLeft, "上个月", { month = month.minusMonths(1) }, tint = Color(0xFF625D68), bg = Color(0xFFF0EFF3), size = 34.dp)
                    Spacer(Modifier.width(2.dp))
                    Text("${month.year}年${month.monthValue}月", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color(0xFF252229), letterSpacing = (-0.35).sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).semantics { contentDescription = "日历月份：${month.year}年${month.monthValue}月" })
                    RoundIconButton(AppIcons.ChevronRight, "下个月", { month = month.plusMonths(1) }, tint = Color(0xFF625D68), bg = Color(0xFFF0EFF3), size = 34.dp)
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth()) {
                    weekNames.forEach { w ->
                        Text(w, fontSize = 13.sp, color = Color(0xFFA19CA6), fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    }
                }
                if (month != YearMonth.from(today) || pickedDay != today) {
                    Row(Modifier.fillMaxWidth().padding(top = 1.dp), horizontalArrangement = Arrangement.Center) {
                        Text("回到今天", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF6C548D),
                            modifier = Modifier.clip(PillShape).background(Color(0xFFECE8F6)).clickable(role = Role.Button) {
                                month = YearMonth.from(today)
                                pickedDay = today
                            }.padding(horizontal = 10.dp, vertical = 4.dp).semantics { contentDescription = "日历回到今天，选择今天" })
                    }
                }
                val leading = month.atDay(1).dayOfWeek.value - 1
                val cellCnt = leading + month.lengthOfMonth()
                val rowCnt = (cellCnt + 6) / 7
                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    repeat(rowCnt) { r ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            repeat(7) { c ->
                                val idx = r * 7 + c - leading
                                if (idx < 1 || idx > month.lengthOfMonth()) {
                                    Box(Modifier.weight(1f).height(38.dp))
                                } else {
                                    val d = month.atDay(idx)
                                    val sel = d == pickedDay
                                    val isToday = d == today
                                    val mark = dayDots[d] ?: DayMark.NONE
                                    val filled = if (isToday) Color(0xFF8569DB) else Color(0xFFE9F4EE)
                                    val inkColor = when {
                                        isToday -> Color.White
                                        d.isAfter(today) -> Color(0xFFAFA8B2)
                                        mark == DayMark.FULL -> Color(0xFF3F8F73)
                                        mark == DayMark.INCOMPLETE -> Color(0xFFB77C58)
                                        else -> Color(0xFF736E79)
                                    }
                                    val dotColor = when (mark) { DayMark.FULL -> Color(0xFF77BDA1); DayMark.INCOMPLETE -> Color(0xFFE1A482); DayMark.NONE -> Color.Transparent }
                                    val dateLabel = "${d.monthValue}月${d.dayOfMonth}日"
                                    val markLabel = when (mark) { DayMark.FULL -> "全部完成"; DayMark.INCOMPLETE -> if (isToday) "今天还有未完成" else "有未完成"; DayMark.NONE -> if (d.isAfter(today)) "未来日期" else "没有用药安排" }
                                    Column(
                                        modifier = Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(12.dp)).background(if (sel) Color(0xFFF1EEF9) else Color.Transparent)
                                            .clickable(role = Role.Button) { pickedDay = d }
                                            .semantics(mergeDescendants = true) { contentDescription = "$dateLabel，$markLabel" + if (sel) "，已选中" else ""; if (sel) selected = true }
                                            .padding(top = 2.dp, bottom = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Box(
                                            Modifier.size(27.dp).clip(CircleShape).background(filled),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("$idx", fontSize = 14.sp, fontWeight = if (isToday || sel) FontWeight.Bold else FontWeight.Medium, color = inkColor)
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        // 未来不画点；无安排也不画灰点，保留占位高度保持所有行对齐。
                                        Box(Modifier.size(4.dp).clip(CircleShape).background(dotColor))
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(3.dp))
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Box(Modifier.size(5.dp).clip(CircleShape).background(Color(0xFF77BDA1)))
                    Spacer(Modifier.width(5.dp)); Text("全部完成", fontSize = 11.sp, color = Color(0xFF96909B))
                    Spacer(Modifier.width(14.dp))
                    Box(Modifier.size(5.dp).clip(CircleShape).background(Color(0xFFE1A482)))
                    Spacer(Modifier.width(5.dp)); Text("有未完成", fontSize = 11.sp, color = Color(0xFF96909B))
                    Spacer(Modifier.width(14.dp)); Text("未来不显示圆点", fontSize = 11.sp, color = Color(0xFF96909B))
                }
            }
        }

        item {
            val wk = weekNames[pickedDay.dayOfWeek.value - 1]
            val summary = "${pickedDay.monthValue}月${pickedDay.dayOfMonth}日 · 周$wk" + if (dayStates.isEmpty()) "" else " · 已服用 $doneCount/${dayStates.size}"
            Row(Modifier.fillMaxWidth().padding(top = 3.dp, bottom = 0.dp), verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("${pickedDay.monthValue}月${pickedDay.dayOfMonth}日 · 周$wk", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF322C3B), letterSpacing = (-0.35).sp, lineHeight = 29.sp)
                    if (dayStates.isNotEmpty()) Text("已服用 $doneCount/${dayStates.size}", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF938B9B), modifier = Modifier.semantics { contentDescription = "当日服药汇总：$summary" })
                }
            }
        }

        if (dayStates.isEmpty() && orphanRecords.isEmpty()) {
            item {
                Column(Modifier.fillMaxWidth().homeTint(Color(0xFFF8F6FA), Color(0xFFF2F0F5), outline = Color(0xFFF1EFF3), shape = RoundedCornerShape(20.dp)).padding(horizontal = 20.dp, vertical = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (isFuture) "这一天还没有用药安排" else "这一天没有用药记录", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color(0xFF47404C))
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
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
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
private fun HorizontalDottedLine(color: Color, modifier: Modifier = Modifier) {
    val step = with(LocalDensity.current) { 4.dp.toPx() }
    Box(modifier.fillMaxWidth().height(1.dp).drawBehind {
        drawLine(color, Offset.Zero, Offset(size.width, 0f), strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(step * 0.47f, step)))
    })
}

@Composable
private fun DayDoseHistoryCard(st: SlotDayState, isFuture: Boolean, data: AppData) {
    val rec = st.checkIn
    val shape = RoundedCornerShape(24.dp)
    val background = when { rec != null -> Color(0xFFE4F4EC); isFuture -> Color(0xFFF2F0F4); st.isOverdue -> Color(0xFFFFF0E9); else -> Color(0xFFF8F6FB) }
    Column(Modifier.fillMaxWidth().clip(shape).background(background, shape)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(st.slot.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = HomeSkin.Title, lineHeight = 23.sp)
                Spacer(Modifier.height(1.dp))
                Text(TimeLogic.timeRange(st.slot), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF8E8594), lineHeight = 17.sp)
            }
            Spacer(Modifier.width(8.dp))
            when {
                rec != null -> Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.clip(PillShape).background(if (rec.late) Color(0xFFFAEAE2) else Color(0xFFE1F2E8)).padding(horizontal = 8.dp, vertical = 4.dp)) {
                        Text(if (rec.late) "超时补记" else "已按时服用", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (rec.late) Color(0xFFAB6547) else Color(0xFF3C8268))
                    }
                    Spacer(Modifier.width(7.dp))
                    Text(TimeLogic.fmtDoneTime(rec), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = HomeSkin.Title)
                    }
                }
                isFuture -> Text("已安排", fontSize = 14.sp, color = PaperColors.Sub, fontWeight = FontWeight.Medium)
                st.isOverdue -> Text("没有服药记录", fontSize = 14.sp, color = Color(0xFF9C3D27), fontWeight = FontWeight.SemiBold)
                else -> Text("待到点", fontSize = 14.sp, color = PaperColors.Sub, fontWeight = FontWeight.Medium)
            }
        }
        HorizontalDottedLine(color = when { rec != null -> Color(0xFFBFDED1); st.isOverdue -> Color(0xFFF2D5C7); else -> Color(0xFFD6D1DF) }, modifier = Modifier.padding(horizontal = 15.dp, vertical = 4.dp))
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp)) {
        val recorded = rec?.recordedMedicines?.filter { it.name.isNotBlank() || it.dose.isNotBlank() }.orEmpty()
        if (rec != null) {
            if (recorded.isEmpty() || recorded.all { it.name.isBlank() && it.dose.isBlank() }) {
                Text("未选择药品", fontSize = 15.sp, color = PaperColors.Sub)
            } else recorded.forEach { item ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
                    Text(item.name.ifBlank { "未填写药名" }, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF37313E), lineHeight = 22.sp, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Text(item.dose.ifBlank { "未填写用量" }, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color(0xFF766E81), lineHeight = 22.sp, textAlign = TextAlign.End)
                }
            }
            if (rec.note.isNotBlank()) {
                Spacer(Modifier.height(5.dp))
                Text("备注：${rec.note}", fontSize = 12.sp, color = Color(0xFF887F90), lineHeight = 18.sp)
            }
        } else {
            val byId = data.medicines.associateBy { it.id }
        val planned = st.slot.doses.mapNotNull { item -> byId[item.medId]?.let { m -> m.name + " · " + item.dose.ifBlank { m.dose }.ifBlank { "按医嘱用量" } } }
        if (planned.isEmpty()) Text("未选择药品", fontSize = 15.sp, color = PaperColors.Sub)
        else planned.forEach { line -> Text(line, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color(0xFF4A4352), lineHeight = 22.sp) }
        if (!isFuture && st.isOverdue) {
            Spacer(Modifier.height(5.dp))
            Text("如果后来服用了，可以回到首页当时日期补记；这里不会自动记为已服用。", fontSize = 11.sp, color = Color(0xFF978294), lineHeight = 17.sp)
        }
        }
        }
    }
}
