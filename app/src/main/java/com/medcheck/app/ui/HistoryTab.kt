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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medcheck.app.data.AppData
import com.medcheck.app.data.CheckIn
import com.medcheck.app.data.TimeLogic
import java.time.YearMonth

/**
 * 历史 Tab（v2.85 淡紫奶油风，对齐《历史页》参考稿）：
 *  - 大标题「用药历史」+ 说明；
 *  - 月历白卡：左右圆形箭头切月、周一行、日期网格（每格 ≥44dp）、日期下方状态小圆点、选中日深绿圆；
 *  - 选中日摘要胶囊：白底浮起小胶囊「12月22日 · 周二 · 已打卡 3/4」；
 *  - 纯文字记录卡：左侧浅灰椭圆时间胶囊 + 竖细线 + 时段名 / 药名 / 剂量 + 右侧「正常打卡」浅绿 / 「补打卡」浅橙胶囊；补打卡备注显示在标签下方。
 *  - 完全不含照片缩略图、录音/语音回放入口。
 */
@Composable
fun HistoryTab(data: AppData) {
    var month by remember { mutableStateOf(YearMonth.now()) }
    var pickedDay by remember { mutableStateOf(TimeLogic.today()) }

    val dayStates = remember(data, pickedDay) {
        TimeLogic.statesOn(data, TimeLogic.dateStr(pickedDay), 24 * 60 - 1)
            .sortedBy { it.slot.startMin }
    }
    val dayRecords = remember(data, pickedDay) {
        data.records.filter { it.date == TimeLogic.dateStr(pickedDay) }.sortedBy { it.doneAt }
    }
    val weekNames = listOf("一", "二", "三", "四", "五", "六", "日")

    // 日期状态圆点：全部完成→深绿；有补打卡→珊瑚橙；其他有记录→明黄；无记录→浅灰
    val dayDots = remember(data, month) {
        val totalSlots = data.slots.count { it.enabled }
        val byDay = data.records.groupBy { it.date }
        (1..month.lengthOfMonth()).map { month.atDay(it) }.associate { d ->
            val ds = TimeLogic.dateStr(d)
            val recs = byDay[ds].orEmpty()
            val color: Color? = when {
                recs.isEmpty() -> null
                totalSlots > 0 && recs.size >= totalSlots -> Color(0xFF1E9A63)
                recs.any { it.late } -> Color(0xFFE8735A)
                recs.size >= 2 -> Color(0xFF1E9A63)
                else -> Color(0xFFF0C44B)
            }
            d to color
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            PageHeading(
                title = "用药历史",
                subtitle = "按日期回看每天吃了什么药",
                modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp)
            )
        }

        // ===== 月历白卡 =====
        item {
            Column(
                Modifier
                    .fillMaxWidth()
                    .softCard(shape = RoundedCornerShape(28.dp), color = Color(0xFFFCFBFE), elevation = 12.dp)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                // 月份行
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    RoundIconButton(
                        AppIcons.ChevronLeft, "上个月", { month = month.minusMonths(1) },
                        tint = PaperColors.Ink, bg = Color(0xFFF4F3F9), size = 38.dp
                    )
                    Text(
                        "${month.monthValue}月 ${month.year}",
                        fontSize = 21.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink
                    )
                    RoundIconButton(
                        AppIcons.ChevronRight, "下个月", { month = month.plusMonths(1) },
                        tint = PaperColors.Ink, bg = Color(0xFFF4F3F9), size = 38.dp
                    )
                }
                // 星期行
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    weekNames.forEach { w ->
                        Text(
                            w, fontSize = 14.sp, color = PaperColors.Tertiary, fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center, modifier = Modifier.weight(1f)
                        )
                    }
                }
                // 日期网格
                val leading = month.atDay(1).dayOfWeek.value - 1
                val cellCnt = leading + month.lengthOfMonth()
                val rowCnt = (cellCnt + 6) / 7
                repeat(rowCnt) { r ->
                    Row(Modifier.fillMaxWidth()) {
                        repeat(7) { c ->
                            val idx = r * 7 + c - leading
                            if (idx < 1 || idx > month.lengthOfMonth()) {
                                Box(Modifier.weight(1f).height(50.dp))
                            } else {
                                val d = month.atDay(idx)
                                val sel = d == pickedDay
                                val dot = dayDots[d]
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 2.dp, vertical = 2.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable { pickedDay = d }
                                        .padding(vertical = 3.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(if (sel) Color(0xFF1D7F5B) else Color.Transparent),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            "$idx",
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (sel) Color.White else PaperColors.Ink
                                        )
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Box(
                                        Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    dot != null -> dot
                                                    else -> Color(0xFFC9CBD6)
                                                }
                                            )
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }

        // ===== 选中日摘要胶囊 =====
        item {
            val wk = weekNames[pickedDay.dayOfWeek.value - 1]
            val summary = if (dayStates.isEmpty()) {
                "${pickedDay.monthValue}月${pickedDay.dayOfMonth}日 · 周$wk"
            } else {
                "${pickedDay.monthValue}月${pickedDay.dayOfMonth}日 · 周$wk · 已打卡 ${dayRecords.size} / ${dayStates.size}"
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                Text(
                    summary,
                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = PaperColors.Ink,
                    modifier = Modifier
                        .softCard(shape = PillShape, color = Color(0xFFF9F8FC), elevation = 6.dp)
                        .padding(horizontal = 18.dp, vertical = 9.dp)
                )
            }
        }

        // ===== 记录卡 / 空态 =====
        if (dayRecords.isEmpty() && dayStates.isEmpty()) {
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .softCard(shape = RoundedCornerShape(24.dp), color = Color(0xFFF9F8FC), elevation = 6.dp)
                        .padding(horizontal = 22.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("这一天没有记录", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
                    Spacer(Modifier.height(6.dp))
                    Text("可以在「今天」页或「药品」页添加时段后再打卡", fontSize = 14.sp, color = PaperColors.Sub)
                }
            }
        } else if (dayRecords.isEmpty()) {
            items(dayStates, key = { it.slot.id }) { st ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .softCard(shape = PillShape, color = Color(0xFFF6F6FA), elevation = 6.dp)
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        st.slot.name,
                        fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink, modifier = Modifier.weight(1f)
                    )
                    Text("当天未打卡", fontSize = 14.sp, color = PaperColors.Tertiary)
                }
            }
        } else {
            items(dayRecords, key = { it.id }) { r ->
                HistoryRecordCard(r, data)
            }
        }
    }
}

/**
 * 一条纯文字记录卡：
 * 左 = 浅灰椭圆时间胶囊 «08:05»；中 = 细竖线 + 时段名（小）/ 药名（大粗）/ 剂量（小）；右 = 正常打卡(浅绿) / 补打卡(浅橙) 胶囊 + 补打卡备注。
 */
@Composable
private fun HistoryRecordCard(r: CheckIn, data: AppData) {
    Row(
        Modifier
            .fillMaxWidth()
            .softCard(shape = RoundedCornerShape(26.dp), color = Color(0xFFFCFBFE), elevation = 10.dp)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 时间椭圆
        Box(
            Modifier
                .clip(PillShape)
                .background(Color(0xFFF1F0F6))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                TimeLogic.fmtTime(r.doneAt),
                fontSize = 17.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink
            )
        }
        Spacer(Modifier.width(12.dp))
        // 细竖线
        Box(Modifier.width(1.dp).height(52.dp).background(Color(0xFFE2E2EC)))
        Spacer(Modifier.width(12.dp))
        // 中间三行
        Column(Modifier.weight(1f)) {
            Text(
                r.slotName,
                fontSize = 13.sp, color = PaperColors.Tertiary, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                r.medName.ifBlank { r.slotName },
                fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (r.medDose.isNotBlank()) {
                Text(
                    r.medDose,
                    fontSize = 14.sp, color = PaperColors.Sub, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        // 右侧状态标签 + 备注
        Column(horizontalAlignment = Alignment.End) {
            Box(
                Modifier
                    .clip(PillShape)
                    .background(if (r.late) Color(0xFFFFD6C7) else Color(0xFFD8F2E5))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    if (r.late) "补打卡" else "正常打卡",
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    color = if (r.late) Color(0xFFBF4B28) else Color(0xFF1C7A55)
                )
            }
            if (r.late && r.note.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    r.note,
                    fontSize = 13.sp, color = PaperColors.Sub, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            } else if (r.late) {
                Spacer(Modifier.height(4.dp))
                Text("超时补记", fontSize = 12.sp, color = PaperColors.Tertiary)
            }
        }
    }
}
