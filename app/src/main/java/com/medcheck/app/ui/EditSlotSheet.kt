package com.medcheck.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medcheck.app.data.DoseSlot
import com.medcheck.app.data.MedKind
import com.medcheck.app.data.Medicine
import kotlinx.coroutines.flow.distinctUntilChanged

/** 把「一天中的分钟数」规整到 10 分钟档（时段开始/结束统一用）。 */
private fun roundTo10(minOfDay: Int): Int {
    val clamped = minOfDay.coerceIn(0, 23 * 60 + 50)
    return ((clamped + 5) / 10) * 10
}

/**
 * 编辑时段底部抽屉（v2.85 参考稿样式）：
 *  - 时段名输入框；开始/结束两个时间胶囊（选中描边淡紫）；
 *  - 内嵌双列滚轮（小时 + 十分钟档），选中行淡紫长胶囊；
 *  - 「吃什么药」行 → 打开「选择药品」底部抽屉；
 *  - 底部「保存」（深紫）与「取消」（白底描边）。
 */
@Composable
fun SlotEditSheet(
    slot: DoseSlot,
    isNew: Boolean,
    medicines: List<Medicine>,
    onSave: (name: String, startMin: Int, endMin: Int, medId: String?) -> Unit,
    onDismiss: () -> Unit
) {
    var nameEdit by remember(slot.id) { mutableStateOf(if (isNew) "" else slot.name) }
    var startMin by remember(slot.id) { mutableStateOf(roundTo10(slot.startMin)) }
    var endMin by remember(slot.id) { mutableStateOf(roundTo10(slot.endMin)) }
    var activeField by remember(slot.id) { mutableStateOf(0) } // 0=开始 1=结束
    var medIdEdit by remember(slot.id) { mutableStateOf(slot.defaultMedId) }
    var showPicker by remember { mutableStateOf(false) }
    val boundMed = medIdEdit?.let { id -> medicines.firstOrNull { it.id == id } }

    AppBottomSheet(onDismiss = onDismiss) {
        SheetTitle(if (isNew) "编辑时段" else "编辑时段")
        AppTextField(
            value = nameEdit,
            onValueChange = { nameEdit = it },
            placeholder = "时段名称（如：早餐药）",
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(14.dp))

        // 开始 / 结束 两个胶囊
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TimePill(
                minOfDay = startMin,
                active = activeField == 0,
                onClick = { activeField = 0 },
                modifier = Modifier.weight(1f)
            )
            TimePill(
                minOfDay = endMin,
                active = activeField == 1,
                onClick = { activeField = 1 },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(14.dp))

        // 滚轮卡
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFFF4F3FB))
                .padding(vertical = 6.dp)
        ) {
            WheelTimePicker(
                initialMin = if (activeField == 0) startMin else endMin,
                key = "${slot.id}-$activeField",
                onChanged = { v ->
                    if (activeField == 0) startMin = v else endMin = v
                }
            )
        }
        Spacer(Modifier.height(14.dp))

        // 吃什么药
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("吃什么药", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
            Spacer(Modifier.width(14.dp))
            Row(
                Modifier
                    .weight(1f)
                    .height(56.dp)
                    .clip(PillShape)
                    .background(Color(0xFFFAF9FF))
                    .border(1.dp, Color(0xFFE4E2F2), PillShape)
                    .clickable { showPicker = true }
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = boundMed?.let { m ->
                        m.name + if (m.dose.isNotBlank()) " · ${m.dose}" else ""
                    } ?: "到点再选药",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (boundMed != null) PaperColors.Ink else PaperColors.Sub,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                Icon(AppIcons.ChevronRight, null, tint = PaperColors.Ink, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.height(20.dp))

        // 保存 / 取消
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier
                    .weight(1f)
                    .height(52.dp)
                    .clip(PillShape)
                    .background(PaperColors.SheetAction)
                    .clickable {
                        if (nameEdit.isNotBlank()) {
                            onSave(nameEdit.trim(), startMin, endMin, medIdEdit)
                            onDismiss()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("保存", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Box(
                Modifier
                    .weight(1f)
                    .height(52.dp)
                    .clip(PillShape)
                    .background(Color(0xFFFAF9FE))
                    .border(1.5.dp, Color(0xFFB9B6CF), PillShape)
                    .clickable { onDismiss() },
                contentAlignment = Alignment.Center
            ) {
                Text("取消", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
            }
        }
    }

    if (showPicker) {
        MedicinePickerSheet(
            medicines = medicines,
            currentMedId = medIdEdit,
            onPick = { id ->
                medIdEdit = id
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }
}

/** 时间胶囊：选中淡紫底 + 白描边，未选白底淡紫细边。 */
@Composable
private fun TimePill(minOfDay: Int, active: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(58.dp)
            .clip(PillShape)
            .background(if (active) Color(0xFFE4DDFB) else Color(0xFFFBFAFF))
            .border(1.dp, if (active) Color(0xFFD0C4F8) else Color(0xFFE2E1F0), PillShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = com.medcheck.app.data.TimeLogic.fmtMin(minOfDay),
            fontSize = 27.sp,
            fontWeight = FontWeight.Bold,
            color = PaperColors.Ink
        )
    }
}

/**
 * 淡紫风双列时间滚轮：小时列（00–23）+ 分钟列（00/10/…/50）。
 * 选中行由一条横跨两列的淡紫长胶囊衬托；选中行 27sp Bold，其余 21sp Medium 灰紫。
 */
@Composable
fun WheelTimePicker(
    initialMin: Int,
    key: String,
    onChanged: (Int) -> Unit
) {
    val hours = remember { (0..23).toList() }
    val minutes = remember { listOf(0, 10, 20, 30, 40, 50) }
    val initHour = initialMin / 60
    val initMinuteIdx = remember(key) {
        val m = initialMin % 60
        minutes.indices.minByOrNull { kotlin.math.abs(minutes[it] - m) } ?: 0
    }
    val hourState = remember(key) { LazyListState(initHour, 0) }
    val minuteState = remember(key) { LazyListState(initMinuteIdx, 0) }
    var hour by remember(key) { mutableStateOf(initHour) }
    var minuteIdx by remember(key) { mutableStateOf(initMinuteIdx) }

    LaunchedEffect(hourState, key) {
        snapshotFlow { hourState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (!scrolling) {
                    val h = hourState.firstVisibleItemIndex.coerceIn(0, 23)
                    if (h != hour) {
                        hour = h
                        onChanged(h * 60 + minutes[minuteIdx])
                    }
                }
            }
    }
    LaunchedEffect(minuteState, key) {
        snapshotFlow { minuteState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (!scrolling) {
                    val i = minuteState.firstVisibleItemIndex.coerceIn(0, minutes.lastIndex)
                    if (i != minuteIdx) {
                        minuteIdx = i
                        onChanged(hour * 60 + minutes[i])
                    }
                }
            }
    }

    val rowHeight = 50.dp
    Box(Modifier.fillMaxWidth().height(rowHeight * 5)) {
        // 选中长胶囊（横跨两列）
        Box(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .height(rowHeight - 6.dp)
                .clip(PillShape)
                .background(Color(0xFFE4DDFB))
        )
        // 中间竖向分隔线
        Box(
            Modifier
                .align(Alignment.Center)
                .width(1.dp)
                .height(rowHeight * 3 + 14.dp)
                .background(Color(0xFFD4D3E6))
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            WheelColumn(hours.map { "%02d".format(it) }, hourState, stateIndex = hour, selectedIsMax = false, modifier = Modifier.weight(1f), rowHeight = rowHeight, selectedIdx = hour)
            WheelColumn(minutes.map { "%02d".format(it) }, minuteState, stateIndex = minuteIdx, selectedIsMax = false, modifier = Modifier.weight(1f), rowHeight = rowHeight, selectedIdx = minuteIdx)
        }
    }
    // 让外部知道当前键盘值变化后主动回调一次初始值由调用方持有
}

@Composable
private fun WheelColumn(
    items: List<String>,
    state: LazyListState,
    stateIndex: Int,
    selectedIsMax: Boolean,
    modifier: Modifier = Modifier,
    rowHeight: androidx.compose.ui.unit.Dp,
    selectedIdx: Int
) {
    LazyColumn(
        state = state,
        modifier = modifier.height(rowHeight * 5),
        contentPadding = PaddingValues(vertical = rowHeight * 2),
        flingBehavior = rememberSnapFlingBehavior(lazyListState = state),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        items(count = items.size) { i ->
            val text = items[i]
            // 以 state.firstVisibleItemIndex 作为选中判定（列表静止时即选中行）
            val selected = state.firstVisibleItemIndex == i && !state.isScrollInProgress
            Box(Modifier.fillMaxWidth().height(rowHeight), contentAlignment = Alignment.Center) {
                Text(
                    text,
                    fontSize = if (selected) 27.sp else 21.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) PaperColors.Ink else Color(0xFF9D9AB3),
                    modifier = if (selected) Modifier else Modifier.alpha(0.85f)
                )
            }
        }
    }
}

/**
 * 「选择药品」底部抽屉（v2.85 参考稿）：
 * 顶部「不绑定（到点再选）」+ 全部药品列表（圆角渐变药片图标 / 类型小标签 / 药名 + 剂量 / 右侧圆形单选）。
 */
@Composable
fun MedicinePickerSheet(
    medicines: List<Medicine>,
    currentMedId: String?,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    AppBottomSheet(onDismiss = onDismiss) {
        SheetTitle("选择药品")
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // 不绑定
            MedicineOptionRow(
                selected = currentMedId == null,
                title = "不绑定（到点再选）",
                subtitle = "",
                kindLabel = "",
                gradient = PaperColors.PillGradients[2],
                injection = false,
                muted = true,
                onClick = { onPick(null) }
            )
            medicines.forEachIndexed { idx, med ->
                val injection = med.kind == MedKind.INJECTION
                MedicineOptionRow(
                    selected = currentMedId == med.id,
                    title = med.name,
                    subtitle = med.dose.ifBlank { "" },
                    kindLabel = if (injection) "注射" else "药片",
                    gradient = if (injection) PaperColors.PillGradients[2] else PaperColors.PillGradients[idx % 2],
                    injection = injection,
                    muted = false,
                    onClick = { onPick(med.id) }
                )
            }
            if (medicines.isEmpty()) {
                Text(
                    "还没有药品，先到「药品」页添加。",
                    fontSize = 14.sp, color = PaperColors.Sub, modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(PillShape)
                .background(Color(0xFFFDFDFF))
                .border(1.5.dp, Color(0xFFCFCFE2), PillShape)
                .clickable { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            Text("取消", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
        }
    }
}

@Composable
private fun MedicineOptionRow(
    selected: Boolean,
    title: String,
    subtitle: String,
    kindLabel: String,
    gradient: List<Color>,
    injection: Boolean,
    muted: Boolean,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFFF6F6FB))
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(58.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(if (muted) listOf(Color(0xFFD6D1FC), Color(0xFFC3BBFA)) else gradient)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (injection) AppIcons.Syringe else AppIcons.Pill,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(34.dp)
            )
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (kindLabel.isNotEmpty()) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFECECF1))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(kindLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PaperColors.Sub)
                    }
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = PaperColors.Ink,
                    maxLines = 1,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = PaperColors.Ink.copy(alpha = 0.85f))
            }
        }
        // 单选圆圈 / 绿勾
        if (selected) {
            Box(
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(PaperColors.Green),
                contentAlignment = Alignment.Center
            ) {
                Icon(AppIcons.Check, "已选择", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        } else {
            Box(
                Modifier
                    .size(30.dp)
                    .border(1.5.dp, Color(0xFFBFC1CE), CircleShape)
            )
        }
    }
}
