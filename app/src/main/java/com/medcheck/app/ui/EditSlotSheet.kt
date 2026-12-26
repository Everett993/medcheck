package com.medcheck.app.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medcheck.app.data.DoseSlot
import com.medcheck.app.data.MedKind
import com.medcheck.app.data.Medicine
import com.medcheck.app.data.PrescriptionItem
import com.medcheck.app.data.TimeLogic
import kotlinx.coroutines.flow.distinctUntilChanged

/** 滚轮以 10 分钟为一档，取最近的档位；不改变原始自定义时间的值。 */
private fun roundTo10(minOfDay: Int): Int {
    val clamped = minOfDay.coerceIn(0, 23 * 60 + 50)
    return ((clamped + 5) / 10) * 10
}

/**
 * 编辑时段底部抽屉。
 * 名称可不填（自动以开始时间生成不重名的时段名）；开始与结束时间是两个独立时间点，
 * 结束早于开始时归属同一次跨天用药。药品采用多选，每种药在此单独填写用量。
 * [onSave] 返回 null 表示已成功保存；返回文字表示校验/存储失败，抽屉保留并就地显示原因。
 */
@Composable
fun SlotEditSheet(
    slot: DoseSlot,
    isNew: Boolean,
    medicines: List<Medicine>,
    existing: List<DoseSlot>,
    onSave: (DoseSlot) -> String?,
    onDismiss: () -> Unit
) {
    var nameEdit by remember(slot.id, isNew) { mutableStateOf(if (isNew) "" else slot.name) }
    var startMin by remember(slot.id, isNew) { mutableStateOf(roundTo10(slot.startMin)) }
    var endMin by remember(slot.id, isNew) { mutableStateOf(roundTo10(slot.endMin)) }
    var activeField by remember(slot.id, isNew) { mutableStateOf(0) }
    val draft = remember(slot.id, isNew) {
        mutableStateListOf<PrescriptionItem>().also { list ->
            list.addAll(
                if (slot.prescription.isNotEmpty()) slot.prescription
                else slot.doses.map { item -> item.copy(dose = item.dose.ifBlank { medicines.firstOrNull { it.id == item.medId }?.dose.orEmpty() }) }
            )
        }
    }
    var picking by remember(slot.id, isNew) { mutableStateOf(false) }
    var pickedIds by remember(slot.id, isNew) { mutableStateOf(emptySet<String>()) }
    var error by remember(slot.id, isNew) { mutableStateOf<String?>(null) }
    var invalidDoseIds by remember(slot.id, isNew) { mutableStateOf(emptySet<String>()) }
    val byId = medicines.associateBy { it.id }

    fun automaticName(): String {
        val base = "用药时段 " + TimeLogic.fmtMin(startMin)
        if (existing.none { it.id != slot.id && it.name == base }) return base
        return (2..1000).asSequence().map { "$base ($it)" }.first { candidate -> existing.none { it.id != slot.id && it.name == candidate } }
    }

    AppBottomSheet(onDismiss = onDismiss) {
        BackHandler(enabled = picking) { picking = false }
        if (picking) {
            SheetTitle("选择药品")
            Text("可同时选择多种不同的药；用量在下一步逐个填写。", fontSize = 14.sp, color = PaperColors.Sub, lineHeight = 20.sp, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
            if (medicines.isEmpty()) {
                Text("还没有药品，请先关闭这个窗口，在页面下方「药品列表」添加药品。", fontSize = 16.sp, color = PaperColors.Sub, modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp))
            }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                medicines.forEachIndexed { idx, med ->
                    val checked = med.id in pickedIds
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                            .background(if (checked) Color(0xFFF0EBFF) else Color(0xFFF6F6FB))
                            .border(1.dp, if (checked) PaperColors.LavenderDeep else Color.Transparent, RoundedCornerShape(20.dp))
                            .semantics { selected = checked; stateDescription = if (checked) "已选择" else "未选择" }
                            .clickable(role = Role.Checkbox) {
                                pickedIds = if (checked) pickedIds - med.id else pickedIds + med.id
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MedGlyphBadge(
                            injection = med.kind == MedKind.INJECTION, size = 46.dp,
                            gradient = if (med.kind == MedKind.INJECTION) PaperColors.PillGradients[2] else PaperColors.PillGradients[idx % PaperColors.PillGradients.size]
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(med.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
                            Text("药品库参考用量：" + med.dose.ifBlank { "未填写" }, fontSize = 13.sp, color = PaperColors.Sub)
                        }
                        Box(
                            Modifier.size(30.dp).clip(CircleShape).background(if (checked) PaperColors.Green else Color.Transparent)
                                .border(1.5.dp, if (checked) PaperColors.Green else Color(0xFFBFC1CE), CircleShape),
                            contentAlignment = Alignment.Center
                        ) { if (checked) Icon(AppIcons.Check, "已选择", tint = Color.White, modifier = Modifier.size(18.dp)) }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            FilledPillButton(
                text = "确定（已选 ${pickedIds.size} 种）", modifier = Modifier.fillMaxWidth(), height = 54.dp,
                onClick = {
                    val next = pickedIds.map { id ->
                        draft.firstOrNull { it.medId == id } ?: PrescriptionItem(id, byId[id]?.dose.orEmpty())
                    }
                    draft.clear(); draft.addAll(next)
                    error = null; invalidDoseIds = emptySet()
                    picking = false
                }
            )
            Spacer(Modifier.height(8.dp))
            OutlinePillButton(text = "返回编辑时段", onClick = { picking = false }, modifier = Modifier.fillMaxWidth(), height = 50.dp)
            return@AppBottomSheet
        }

        SheetTitle(if (isNew) "添加时段" else "编辑时段")
        Column(Modifier.fillMaxWidth()) {
            Text("时段名称（可不填）", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PaperColors.Sub)
            Spacer(Modifier.height(6.dp))
            AppTextField(
                value = nameEdit, onValueChange = { nameEdit = it; error = null }, placeholder = "例如：睡前用药、晨起空腹",
                modifier = Modifier.fillMaxWidth(), isError = error?.contains("时段") == true || error?.contains("名称") == true
            )
            Spacer(Modifier.height(4.dp))
            Text("留空会自动命名为「${automaticName()}」，也可以自己起名。", fontSize = 13.sp, color = PaperColors.Sub, lineHeight = 18.sp)
        }
        Spacer(Modifier.height(16.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TimePill(label = "开始", minOfDay = startMin, active = activeField == 0, nextDay = false, onClick = { activeField = 0 }, modifier = Modifier.weight(1f))
            TimePill(label = "结束", minOfDay = endMin, active = activeField == 1, nextDay = endMin < startMin && startMin != endMin, onClick = { activeField = 1 }, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(6.dp))
        val duration = Math.floorMod(endMin - startMin, 1440).let { if (it == 0) 0 else it }
        Text(
            when {
                endMin == startMin -> "开始和结束不能是同一时间；跨过午夜请让结束时间早于开始时间。"
                endMin < startMin -> "跨天用药：从今天 ${TimeLogic.fmtMin(startMin)} 到次日 ${TimeLogic.fmtMin(endMin)}，归属开始当天。"
                else -> "当天 ${TimeLogic.fmtMin(startMin)}–${TimeLogic.fmtMin(endMin)}，共 $duration 分钟。"
            },
            fontSize = 13.sp, color = if (endMin == startMin) PaperColors.CoralText else PaperColors.Sub, lineHeight = 19.sp
        )
        Spacer(Modifier.height(8.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0xFFF4F3FB)).padding(vertical = 4.dp)) {
            WheelTimePicker(initialMin = if (activeField == 0) startMin else endMin, key = "${slot.id}-$isNew-$activeField", onChanged = { v ->
                if (activeField == 0) {
                    if (v != startMin) error = null
                    startMin = v
                } else {
                    if (v != endMin) error = null
                    endMin = v
                }
            })
        }
        Spacer(Modifier.height(16.dp))

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("本次用药", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
                Text("可添加多种药，每种单独设置用量", fontSize = 13.sp, color = PaperColors.Sub)
            }
            Spacer(Modifier.width(8.dp))
            OutlinePillButton(text = "选择药品", onClick = { pickedIds = draft.map { it.medId }.toSet(); picking = true }, height = 46.dp, border = PaperColors.LavenderDeep, fg = PaperColors.Ink)
        }
        Spacer(Modifier.height(10.dp))
        if (draft.isEmpty()) {
            Text("未选择药品 · 可以先保存时段，之后回来添加", fontSize = 15.sp, color = PaperColors.Sub, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFFF6F6FB)).padding(horizontal = 14.dp, vertical = 14.dp))
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                draft.forEachIndexed { index, item ->
                    val med = byId[item.medId]
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFFF6F6FB)).padding(start = 13.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (med?.kind == MedKind.INJECTION) AppIcons.Syringe else AppIcons.Pill, null, tint = PaperColors.Pine, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(7.dp))
                            Text(med?.name ?: "已移除的药品", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink, modifier = Modifier.weight(1f))
                            RoundIconButton(icon = AppIcons.Trash, contentDescription = "移除${med?.name ?: "这个药品"}", onClick = { draft.removeAt(index); invalidDoseIds = invalidDoseIds - item.medId; error = null }, bg = Color.Transparent, tint = PaperColors.Sub, size = 36.dp, iconSize = 18.dp)
                        }
                        Spacer(Modifier.height(4.dp))
                        AppTextField(
                            value = item.dose, onValueChange = { newValue ->
                                draft[index] = item.copy(dose = newValue)
                                invalidDoseIds = invalidDoseIds - item.medId
                                if (error != null) error = null
                            },
                            placeholder = "填写本次用量（必填，如：1 片 / 10 单位）",
                            modifier = Modifier.fillMaxWidth().padding(end = 7.dp), container = Color.White, borderColor = Color(0xFFE0DDF0),
                            textSize = 16, bold = false, isError = item.medId in invalidDoseIds
                        )
                        if (item.medId in invalidDoseIds) {
                            Text("请填写「${med?.name.orEmpty()}」的用量", color = PaperColors.Error, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp, start = 2.dp))
                        }
                    }
                }
            }
        }

        if (error != null) {
            Spacer(Modifier.height(12.dp))
            Text(error ?: "", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = PaperColors.Error, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PaperColors.CoralLight).padding(horizontal = 12.dp, vertical = 9.dp), lineHeight = 21.sp)
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilledPillButton(
                text = "保存", modifier = Modifier.weight(1f), bg = PaperColors.SheetAction, height = 54.dp,
                onClick = {
                    val candidate = slot.copy(
                        name = nameEdit.trim().ifBlank { automaticName() },
                        startMin = startMin, endMin = endMin,
                        prescription = draft.map { it.copy(medId = it.medId.trim(), dose = it.dose.trim()) }
                    )
                    val blankIds = draft.filter { it.dose.isBlank() }.map { it.medId }.toSet()
                    if (blankIds.isNotEmpty()) {
                        invalidDoseIds = blankIds
                        val missingName = draft.firstOrNull { it.dose.isBlank() }?.let { byId[it.medId]?.name ?: "药品" }
                        error = "请填写「${missingName.orEmpty()}」的用量"
                        return@FilledPillButton
                    }
                    val saveError = runCatching { onSave(candidate) }.getOrElse { it.message ?: "保存失败，请重试" }
                    if (saveError == null) onDismiss() else error = saveError
                }
            )
            OutlinePillButton(text = "取消", onClick = onDismiss, modifier = Modifier.weight(1f), height = 54.dp, border = Color(0xFFB9B6CF), fontSize = 18)
        }
    }
}

/** 时间胶囊：显示它是开始还是结束；跨天时在结束时间旁明确指出“次日”。 */
@Composable
private fun TimePill(label: String, minOfDay: Int, active: Boolean, nextDay: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.height(72.dp).clip(RoundedCornerShape(18.dp))
            .background(if (active) Color(0xFFE4DDFB) else Color(0xFFFBFAFF))
            .border(if (active) 2.dp else 1.dp, if (active) PaperColors.LavenderDeep else Color(0xFFE2E1F0), RoundedCornerShape(18.dp))
            .semantics { stateDescription = "$label ${TimeLogic.fmtMin(minOfDay)}" + if (nextDay) "，次日" else ""; selected = active }
            .clickable(role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Text(if (nextDay) "$label · 次日" else label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = PaperColors.Sub)
        Text(TimeLogic.fmtMin(minOfDay), fontSize = 27.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
    }
}

/**
 * 淡紫风双列时间滚轮：小时列（00–23）+ 分钟列（00/10/…/50）。
 * 关键：滚轮静止（包括初次组合、手指拖拽未抛）时以可见项为准更新值；
 * 不依赖仅滚动结束事件，因此慢慢拖到某一档也能保存到该时间。
 */
@Composable
fun WheelTimePicker(initialMin: Int, key: String, onChanged: (Int) -> Unit) {
    val hours = remember { (0..23).toList() }
    val minutes = remember { listOf(0, 10, 20, 30, 40, 50) }
    val initHour = initialMin / 60
    val initMinuteIdx = remember(key) {
        val m = initialMin % 60
        minutes.indices.minByOrNull { kotlin.math.abs(minutes[it] - m) } ?: 0
    }
    // 上下各放两行留白作为哨兵：滚到 00 或最后一档时，选中项仍处于正中央。
    // 不用 contentPadding 充当占位，因为滚动时它会吃掉偏移，使 firstVisibleItemIndex 与视觉选中项错位。
    // 列表第 0、1 项是上方哨兵，逻辑小时 i 位于列表下标 i + 2；五行的中央是下标 firstVisibleItemIndex + 2。
    // 因此应让 firstVisibleItemIndex 等于逻辑值本身，而不是再加 2。这样边界 00 和 23 仍能正中对齐。
    val hourState = remember(key) { LazyListState(initHour, 0) }
    val minuteState = remember(key) { LazyListState(initMinuteIdx, 0) }
    var hour by remember(key) { mutableStateOf(initHour) }
    var minuteIdx by remember(key) { mutableStateOf(initMinuteIdx) }
    LaunchedEffect(hourState, minuteState, key) {
        snapshotFlow {
            (hourState.firstVisibleItemIndex.coerceIn(0, 23)) to
                (minuteState.firstVisibleItemIndex.coerceIn(0, minutes.lastIndex))
        }.distinctUntilChanged().collect { (h, m) ->
            if (h != hour || m != minuteIdx) {
                hour = h; minuteIdx = m
                onChanged(h * 60 + minutes[m])
            }
        }
    }
    val rowHeight = 48.dp
    Box(Modifier.fillMaxWidth().height(rowHeight * 5)) {
        Box(Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 10.dp).height(rowHeight - 6.dp).clip(PillShape).background(Color(0xFFE4DDFB)))
        Box(Modifier.align(Alignment.Center).width(1.dp).height(rowHeight * 3 + 14.dp).background(Color(0xFFD4D3E6)))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            WheelColumn(hours.map { "%02d".format(it) }, hourState, Modifier.weight(1f), rowHeight, hour)
            WheelColumn(minutes.map { "%02d".format(it) }, minuteState, Modifier.weight(1f), rowHeight, minuteIdx)
        }
    }
}

@Composable
private fun WheelColumn(items: List<String>, state: LazyListState, modifier: Modifier = Modifier, rowHeight: androidx.compose.ui.unit.Dp, selectedIdx: Int) {
    LazyColumn(state = state, modifier = modifier.height(rowHeight * 5), flingBehavior = rememberSnapFlingBehavior(lazyListState = state), horizontalAlignment = Alignment.CenterHorizontally) {
        items(count = items.size + 4) { index ->
            val i = index - 2
            val selected = i == selectedIdx
            Box(Modifier.fillMaxWidth().height(rowHeight), contentAlignment = Alignment.Center) {
                if (i in items.indices) {
                    Text(items[i], fontSize = if (selected) 27.sp else 21.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = if (selected) PaperColors.Ink else Color(0xFF9D9AB3), modifier = if (selected) Modifier else Modifier.alpha(0.85f))
                }
            }
        }
    }
}
