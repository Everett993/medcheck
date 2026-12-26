package com.medcheck.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medcheck.app.data.AppData
import com.medcheck.app.data.DoseSlot
import com.medcheck.app.data.MedKind
import com.medcheck.app.data.Medicine
import com.medcheck.app.data.MedRepository
import com.medcheck.app.data.TimeLogic

/**
 * 时段与用药：时段卡只展示时间、时段名、每种药的名称与本次用量，以及编辑/删除。
 * 药量变化时卡片自动增高，不使用固定高度或单行省略。药品库用于维护可选药品。
 */
@Composable
fun MedicinesTab(data: AppData) {
    val context = currentComposeContext()
    var showAdd by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Medicine?>(null) }
    var pendingDelete by remember { mutableStateOf<Medicine?>(null) }
    var editingSlot by remember { mutableStateOf<DoseSlot?>(null) }
    var addingSlot by remember { mutableStateOf(false) }
    var pendingDeleteSlot by remember { mutableStateOf<DoseSlot?>(null) }
    var libraryError by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            PageHeading(title = "时段与用药", subtitle = "每个时段的用药和用量", modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 6.dp))
        }

        items(data.slots, key = { "slot_${it.id}" }) { slot ->
            val index = data.slots.indexOf(slot)
            SlotPlanCard(
                slot = slot,
                medicines = data.medicines,
                gradient = PaperColors.SlotGradients[Math.floorMod(index, PaperColors.SlotGradients.size)],
                onEdit = { libraryError = null; editingSlot = slot },
                onDelete = { pendingDeleteSlot = slot }
            )
        }
        if (data.slots.isEmpty()) {
            item {
                Text("还没有时段。点击下方「添加时段」，安排什么时候用什么药。", fontSize = 16.sp, color = PaperColors.Sub, lineHeight = 23.sp, modifier = Modifier.fillMaxWidth().softCard(shape = RoundedCornerShape(22.dp), elevation = 4.dp).padding(18.dp))
            }
        }

        item {
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp).height(62.dp).clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFFF7F6FC)).dashedBorder(Color(0xFFBFB9E0), 22.dp, 1.4.dp)
                    .clickable(role = Role.Button) { addingSlot = true },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
            ) {
                Icon(AppIcons.Plus, null, tint = PaperColors.Sub, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("添加时段", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = PaperColors.Sub)
            }
        }

        item {
            Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 2.dp).padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("药品列表", fontSize = 23.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink, modifier = Modifier.weight(1f).semantics { heading() })
                Row(
                    Modifier.clip(PillShape).background(Color(0xFFF3F2F8)).border(1.dp, Color(0xFFE2E0EC), PillShape)
                        .clickable(role = Role.Button) { showAdd = true }.padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(AppIcons.Plus, null, tint = PaperColors.Sub, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("添加药品", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = PaperColors.Ink)
                }
            }
        }
        if (libraryError != null) {
            item {
                Text(libraryError ?: "", fontSize = 14.sp, color = PaperColors.Error, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PaperColors.CoralLight).padding(10.dp))
            }
        }
        items(data.medicines, key = { "med_${it.id}" }) { med ->
            val idx = data.medicines.indexOf(med)
            MedicineCard(
                med = med,
                gradient = if (med.kind == MedKind.INJECTION) PaperColors.PillGradients[2] else PaperColors.PillGradients[idx % 2],
                onEdit = { editing = med }, onDelete = { pendingDelete = med }
            )
        }
        if (data.medicines.isEmpty()) {
            item {
                Column(Modifier.fillMaxWidth().softCard(shape = RoundedCornerShape(24.dp), color = Color(0xFFF9F8FC), elevation = 6.dp).padding(horizontal = 22.dp, vertical = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("还没有添加药品", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
                    Spacer(Modifier.height(4.dp))
                    Text("先添加药品，再到时段里选择要用的药、分别填写用量。", fontSize = 14.sp, color = PaperColors.Sub)
                }
            }
        }
    }

    if (showAdd) {
        MedicineFormSheet(initial = null, existing = data.medicines, onDismiss = { showAdd = false }, onConfirm = { name, kind, dose, note ->
            runCatching { MedRepository.addMedicine(context, name, kind, dose, note) }.onSuccess {
                showAdd = false
                afterChange(context)
            }.onFailure { libraryError = it.message ?: "保存失败，请重试" }
        })
    }
    editing?.let { med ->
        MedicineFormSheet(initial = med, existing = data.medicines, onDismiss = { editing = null }, onConfirm = { name, kind, dose, note ->
            runCatching { MedRepository.updateMedicine(context, med.copy(name = name, kind = kind, dose = dose, note = note)); afterChange(context) }.onSuccess { editing = null }.onFailure { libraryError = it.message ?: "保存失败，请重试" }
        })
    }

    editingSlot?.let { slot ->
        SlotEditSheet(slot = slot, isNew = false, medicines = data.medicines, existing = data.slots, onDismiss = { editingSlot = null }, onSave = { edited ->
            runCatching {
                MedRepository.updateSlot(context, edited)
                afterChange(context)
            }.exceptionOrNull()?.let { it.message ?: "保存失败，请重试" }
        })
    }
    if (addingSlot) {
        val newSlot = remember { DoseSlot(id = "s_" + java.util.UUID.randomUUID().toString().take(8), name = "", startMin = 12 * 60, endMin = 14 * 60) }
        SlotEditSheet(slot = newSlot, isNew = true, medicines = data.medicines, existing = data.slots, onDismiss = { addingSlot = false }, onSave = { created ->
            val finalSlot = created.copy(id = newSlot.id)
            runCatching {
                MedRepository.addSlot(context, finalSlot)
                afterChange(context)
            }.exceptionOrNull()?.let { it.message ?: "保存失败，请重试" }
        })
    }

    pendingDelete?.let { med ->
        AlertDialogCompat(
            title = "删除「${med.name}」？",
            body = "会从各时段的用药中移除它；已经保存的历史服药记录不受影响。",
            confirmText = "删除", danger = true, dismissText = "取消",
            onConfirm = {
                runCatching { MedRepository.deleteMedicine(context, med.id); afterChange(context) }.onFailure { libraryError = it.message ?: "删除失败，请重试" }
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }, onDismissRequest = { pendingDelete = null }
        )
    }
    pendingDeleteSlot?.let { slot ->
        AlertDialogCompat(
            title = "删除「${slot.name}」时段？",
            body = "删除后不再安排或提醒这个时段；已经保存的历史服药记录会保留。",
            confirmText = "删除", danger = true, dismissText = "取消",
            onConfirm = {
                runCatching { MedRepository.deleteSlot(context, slot.id); afterChange(context) }.onFailure { libraryError = it.message ?: "删除失败，请重试" }
                pendingDeleteSlot = null
            },
            onDismiss = { pendingDeleteSlot = null }, onDismissRequest = { pendingDeleteSlot = null }
        )
    }
}

/** 时段计划卡：顶部时段名和时间范围，每种药独占一行；用量较长自然换行，卡片随内容增高。 */
@Composable
private fun SlotPlanCard(
    slot: DoseSlot,
    medicines: List<Medicine>,
    gradient: List<Color>,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val shape = RoundedCornerShape(26.dp)
    val byId = medicines.associateBy { it.id }
    Column(
        Modifier.fillMaxWidth().softCard(shape = shape, color = gradient[0], elevation = 8.dp)
            .background(Brush.linearGradient(gradient)).padding(start = 18.dp, end = 10.dp, top = 16.dp, bottom = 16.dp)
            .semantics { contentDescription = "用药时段 ${slot.name}" }
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(slot.name, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink, modifier = Modifier.semantics { heading() })
                Spacer(Modifier.height(3.dp))
                Text(TimeLogic.timeRange(slot), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = PaperColors.Ink.copy(alpha = 0.82f))
                if (slot.endsNextDay) Text("跨天时段，从开始当天算起", fontSize = 12.sp, color = PaperColors.Ink.copy(alpha = 0.65f))
            }
            RoundIconButton(icon = AppIcons.Edit, contentDescription = "编辑${slot.name}", onClick = onEdit, bg = Color.White.copy(alpha = 0.62f), tint = PaperColors.Ink, size = 42.dp, iconSize = 20.dp)
            Spacer(Modifier.width(2.dp))
            RoundIconButton(icon = AppIcons.Trash, contentDescription = "删除${slot.name}", onClick = onDelete, bg = Color.White.copy(alpha = 0.62f), tint = PaperColors.Ink, size = 42.dp, iconSize = 20.dp)
        }
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            val items = slot.doses
            if (items.isEmpty()) {
                Text("未选择药品", fontSize = 16.sp, color = PaperColors.Ink.copy(alpha = 0.68f), fontWeight = FontWeight.Medium)
            } else {
                items.forEach { item ->
                    val med = byId[item.medId]
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.52f)).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (med?.kind == MedKind.INJECTION) AppIcons.Syringe else AppIcons.Pill, null, tint = PaperColors.Ink.copy(alpha = 0.76f), modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(med?.name ?: "药品已移除", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(10.dp))
                        Text(item.dose.ifBlank { med?.dose.orEmpty() }.ifBlank { "用量未填写" }, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = PaperColors.Ink.copy(alpha = 0.82f))
                    }
                }
            }
        }
    }
}

/** 药品库卡片：仅用于默认参考用量，时段中每种药可填写不同的实际用量。 */
@Composable
private fun MedicineCard(med: Medicine, gradient: List<Color>, onEdit: () -> Unit, onDelete: () -> Unit) {
    val injection = med.kind == MedKind.INJECTION
    Row(
        Modifier.fillMaxWidth().softCard(shape = RoundedCornerShape(26.dp), color = Color(0xFFFCFBFE), elevation = 10.dp)
            .padding(start = 14.dp, end = 10.dp, top = 16.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(70.dp).clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(gradient)), contentAlignment = Alignment.Center) {
            Icon(if (injection) AppIcons.Syringe else AppIcons.Pill, contentDescription = if (injection) "注射" else "药片", tint = Color.White, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(med.name, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (med.dose.isNotBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Text(med.dose, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = PaperColors.Ink.copy(alpha = 0.86f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(PillShape).background(Color(0xFFE9E1FB)).padding(horizontal = 12.dp, vertical = 4.dp)) {
                    Text(if (injection) "注射" else "药片", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF6A4BC9))
                }
                if (med.note.isNotBlank()) {
                    Spacer(Modifier.width(10.dp))
                    Text(med.note, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = PaperColors.Sub, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.width(4.dp))
        RoundIconButton(icon = AppIcons.Edit, contentDescription = "编辑${med.name}", onClick = onEdit, bg = Color(0xFFF5F5F9), tint = PaperColors.Ink.copy(alpha = 0.78f), size = 42.dp, iconSize = 20.dp)
        Spacer(Modifier.width(2.dp))
        RoundIconButton(icon = AppIcons.Trash, contentDescription = "删除${med.name}", onClick = onDelete, bg = Color(0xFFF5F5F9), tint = PaperColors.Ink.copy(alpha = 0.78f), size = 42.dp, iconSize = 20.dp)
    }
}

/** 添加 / 编辑药品表单（底部抽屉）。 */
@Composable
private fun MedicineFormSheet(initial: Medicine?, existing: List<Medicine>, onDismiss: () -> Unit, onConfirm: (String, MedKind, String, String) -> Unit) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var kind by remember { mutableStateOf(initial?.kind ?: MedKind.PILL) }
    var dose by remember { mutableStateOf(initial?.dose ?: "") }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    val dup = existing.firstOrNull { it.name.trim() == name.trim() && it.id != initial?.id }
    var warn by remember { mutableStateOf("") }

    AppBottomSheet(onDismiss = onDismiss) {
        SheetTitle(if (initial == null) "添加药品" else "编辑药品")
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AppTextField(value = name, onValueChange = { name = it; warn = "" }, placeholder = "药品名称（如：二甲双胍）", modifier = Modifier.fillMaxWidth(), isError = warn.isNotBlank())
            if (warn.isNotBlank()) Text(warn, fontSize = 14.sp, color = PaperColors.Error, fontWeight = FontWeight.SemiBold)
            if (dup != null) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PaperColors.WarningBg).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("已有同名药品「${dup.name}」，仍可保存为新药品", fontSize = 13.sp, color = PaperColors.WarningText, fontWeight = FontWeight.Medium)
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("类型", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = PaperColors.Sub, modifier = Modifier.width(56.dp))
                SegmentedPills(options = listOf(MedKind.PILL to "药片", MedKind.INJECTION to "注射"), selected = kind, onSelect = { kind = it }, selectedBg = Color(0xFFE5DDFB), selectedFg = Color(0xFF4B3C78), modifier = Modifier.weight(1f))
            }
            AppTextField(value = dose, onValueChange = { dose = it }, placeholder = "参考用量（如：1 片 / 10 单位）", modifier = Modifier.fillMaxWidth())
            AppTextField(value = note, onValueChange = { note = it }, placeholder = "备注（可空，如：餐后服用）", modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1f).height(52.dp).clip(PillShape).background(PaperColors.SheetAction).clickable {
                if (name.isNotBlank()) onConfirm(name.trim(), kind, dose.trim(), note.trim()) else warn = "请先填写药品名称"
            }, contentAlignment = Alignment.Center) { Text("保存", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White) }
            Box(Modifier.weight(1f).height(52.dp).clip(PillShape).background(Color(0xFFFAF9FE)).border(1.5.dp, Color(0xFFB9B6CF), PillShape).clickable { onDismiss() }, contentAlignment = Alignment.Center) {
                Text("取消", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
            }
        }
    }
}
