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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.medcheck.app.widget.WidgetUpdater
import kotlinx.coroutines.launch

/**
 * 药品 Tab（v2.85 淡紫奶油风，对齐《药品页》参考稿）：
 *  - 页面大标题「时段与用药」+ 说明「先设时段，再绑定要吃的药」（不再放右上角设置入口）；
 *  - 时段卡：左边「时段小胶囊 + 大号开始时间 + 时间段」，右边「绑定药品 · 剂量」或「到点再选药」胶囊，最右圆形铅笔按钮 → 打开「编辑时段」底部抽屉；
 *  - 虚线圆角「＋ 添加时段」；
 *  - 「药品列表」小节 + 右侧「＋ 添加药品」胶囊；
 *  - 药品卡：左侧圆角渐变药片/针筒徽标，中间药名 + 剂量 + 类型小标签 + 备注，右侧圆形编辑 / 删除按钮。
 */
@Composable
fun MedicinesTab(data: AppData) {
    val context = currentComposeContext()
    var showAdd by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Medicine?>(null) }
    var pendingDelete by remember { mutableStateOf<Medicine?>(null) }
    var editingSlot by remember { mutableStateOf<DoseSlot?>(null) }
    var addingSlot by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            PageHeading(
                title = "时段与用药",
                subtitle = "先设时段，再绑定要吃的药",
                modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 6.dp)
            )
        }

        // ===== 时段卡列表 =====
        items(data.slots.size, key = { data.slots[it].id }) { index ->
            val slot = data.slots[index]
            SlotGradientCard(
                slot = slot,
                med = slot.defaultMedId?.let { id -> data.medicines.firstOrNull { it.id == id } },
                gradient = PaperColors.SlotGradients[index % 3],
                onEdit = { editingSlot = slot }
            )
        }

        // ===== ＋ 添加时段（虚线胶囊） =====
        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .height(62.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFFF7F6FC))
                    .dashedBorder(Color(0xFFBFB9E0), 22.dp, 1.4.dp)
                    .clickable { addingSlot = true },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(AppIcons.Plus, null, tint = PaperColors.Sub, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("添加时段", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = PaperColors.Sub)
            }
        }

        // ===== 药品列表 小节头 =====
        item {
            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 2.dp).padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("药品列表", fontSize = 23.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink, modifier = Modifier.weight(1f))
                Row(
                    Modifier
                        .clip(PillShape)
                        .background(Color(0xFFF3F2F8))
                        .border(1.dp, Color(0xFFE2E0EC), PillShape)
                        .clickable { showAdd = true }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(AppIcons.Plus, null, tint = PaperColors.Sub, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("添加药品", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = PaperColors.Ink)
                }
            }
        }

        // ===== 药品卡列表 =====
        items(data.medicines.size, key = { data.medicines[it].id }) { idx ->
            val med = data.medicines[idx]
            MedicineCard(
                med = med,
                gradient = if (med.kind == MedKind.INJECTION) PaperColors.PillGradients[2]
                else PaperColors.PillGradients[idx % 2],
                onEdit = { editing = med },
                onDelete = { pendingDelete = med }
            )
        }

        if (data.medicines.isEmpty()) {
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .softCard(shape = RoundedCornerShape(24.dp), color = Color(0xFFF9F8FC), elevation = 6.dp)
                        .padding(horizontal = 22.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("还没有添加药品", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
                    Spacer(Modifier.height(4.dp))
                    Text("点右上「＋ 添加药品」，再到时段里绑定要吃的药。", fontSize = 14.sp, color = PaperColors.Sub)
                }
            }
        }
    }

    // —— 添加药品表单 ——
    if (showAdd) {
        MedicineFormSheet(
            initial = null,
            existing = data.medicines,
            onDismiss = { showAdd = false },
            onConfirm = { name, kind, dose, note ->
                MedRepository.addMedicine(context, name, kind, dose, note)
                showAdd = false
                WidgetUpdater.updateAll(context)
                android.widget.Toast.makeText(context, "已保存「$name」", android.widget.Toast.LENGTH_SHORT).show()
            }
        )
    }
    editing?.let { med ->
        MedicineFormSheet(
            initial = med,
            existing = data.medicines,
            onDismiss = { editing = null },
            onConfirm = { name, kind, dose, note ->
                MedRepository.updateMedicine(context, med.copy(name = name, kind = kind, dose = dose, note = note))
                editing = null
                WidgetUpdater.updateAll(context)
            }
        )
    }

    // —— 编辑时段底部抽屉 ——
    editingSlot?.let { slot ->
        SlotEditSheet(
            slot = slot,
            isNew = false,
            medicines = data.medicines,
            onSave = { name, startMin, endMin, medId ->
                MedRepository.updateSlot(context, slot.copy(name = name, startMin = startMin, endMin = endMin, defaultMedId = medId))
                afterChange(context)
            },
            onDismiss = { editingSlot = null }
        )
    }
    if (addingSlot) {
        val newSlot = remember { DoseSlot(id = "s_" + System.currentTimeMillis(), name = "", startMin = 12 * 60, endMin = 14 * 60) }
        SlotEditSheet(
            slot = newSlot,
            isNew = true,
            medicines = data.medicines,
            onSave = { name, startMin, endMin, medId ->
                MedRepository.addSlot(context, newSlot.copy(name = name, startMin = startMin, endMin = endMin, defaultMedId = medId))
                afterChange(context)
            },
            onDismiss = { addingSlot = false }
        )
    }

    // —— 删除确认 ——
    pendingDelete?.let { med ->
        AlertDialogCompat(
            title = "删除「${med.name}」？",
            body = "删除后，历史打卡记录仍会保留。",
            confirmText = "删除",
            danger = true,
            dismissText = "取消",
            onConfirm = {
                MedRepository.deleteMedicine(context, med.id)
                WidgetUpdater.updateAll(context)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
            onDismissRequest = { pendingDelete = null }
        )
    }
}

/** 粉彩渐变时段卡（薄荷 / 柠檬黄 / 薰衣草紫）。 */
@Composable
private fun SlotGradientCard(
    slot: DoseSlot,
    med: Medicine?,
    gradient: List<Color>,
    onEdit: () -> Unit
) {
    val shape = RoundedCornerShape(26.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .softCard(shape = shape, color = gradient[0], elevation = 12.dp)
            .background(Brush.linearGradient(gradient))
            .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 左：时段小胶囊 + 大号开始时间 + 时间段
        Column(Modifier.width(112.dp)) {
            Row(
                Modifier
                    .clip(PillShape)
                    .background(Color.White.copy(alpha = 0.55f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    if (med?.kind == MedKind.INJECTION) AppIcons.Syringe else AppIcons.Pill,
                    null,
                    tint = when {
                        med?.kind == MedKind.INJECTION -> Color(0xFF7A5CE0)
                        else -> Color(0xFF2F8F6B)
                    },
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(slot.name, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = PaperColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(2.dp))
            Text(
                TimeLogic.fmtMin(slot.startMin),
                fontSize = 31.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink, letterSpacing = (-0.5).sp
            )
        }
        Spacer(Modifier.width(10.dp))
        // 中：绑定药品 或「到点再选药」胶囊 + 时间段
        Column(Modifier.weight(1f)) {
            if (med != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        med.name,
                        fontSize = 19.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (med.dose.isNotBlank()) {
                        Text(
                            " · ${med.dose}",
                            fontSize = 15.sp, fontWeight = FontWeight.Medium, color = PaperColors.Ink.copy(alpha = 0.82f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    TimeLogic.fmtMin(slot.startMin) + " – " + TimeLogic.fmtMin(slot.endMin),
                    fontSize = 14.sp, fontWeight = FontWeight.Medium, color = PaperColors.Ink.copy(alpha = 0.6f)
                )
            } else {
                Row(
                    Modifier
                        .clip(PillShape)
                        .background(Color.White.copy(alpha = 0.5f))
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(AppIcons.Pill, null, tint = Color(0xFF5E5E8E), modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("到点再选药", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Color(0xFF4D4D7C))
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    TimeLogic.fmtMin(slot.startMin) + " – " + TimeLogic.fmtMin(slot.endMin),
                    fontSize = 14.sp, fontWeight = FontWeight.Medium, color = PaperColors.Ink.copy(alpha = 0.55f)
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        // 右：圆形编辑按钮
        RoundIconButton(
            icon = AppIcons.Edit,
            contentDescription = "编辑${slot.name}",
            onClick = onEdit,
            bg = Color.White.copy(alpha = 0.62f),
            tint = PaperColors.Ink.copy(alpha = 0.78f),
            size = 42.dp,
            iconSize = 20.dp
        )
    }
}

/** 药品卡（白底大圆角）：渐变药片/针筒徽标 + 药名·剂量 + 类型标签 + 备注 + 圆形编辑/删除。 */
@Composable
private fun MedicineCard(
    med: Medicine,
    gradient: List<Color>,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val injection = med.kind == MedKind.INJECTION
    Row(
        Modifier
            .fillMaxWidth()
            .softCard(shape = RoundedCornerShape(26.dp), color = Color(0xFFFCFBFE), elevation = 10.dp)
            .padding(start = 14.dp, end = 10.dp, top = 16.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(70.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Brush.linearGradient(gradient)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (injection) AppIcons.Syringe else AppIcons.Pill,
                contentDescription = if (injection) "注射" else "药片",
                tint = Color.White,
                modifier = Modifier.size(40.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    med.name,
                    fontSize = 19.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (med.dose.isNotBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        med.dose,
                        fontSize = 15.sp, fontWeight = FontWeight.Medium, color = PaperColors.Ink.copy(alpha = 0.86f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .clip(PillShape)
                        .background(Color(0xFFE9E1FB))
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text(if (injection) "注射" else "药片", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF6A4BC9))
                }
                if (med.note.isNotBlank()) {
                    Spacer(Modifier.width(10.dp))
                    Text(
                        med.note,
                        fontSize = 14.sp, fontWeight = FontWeight.Medium, color = PaperColors.Sub,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        Spacer(Modifier.width(4.dp))
        RoundIconButton(
            icon = AppIcons.Edit, contentDescription = "编辑${med.name}", onClick = onEdit,
            bg = Color(0xFFF5F5F9), tint = PaperColors.Ink.copy(alpha = 0.78f), size = 42.dp, iconSize = 20.dp
        )
        Spacer(Modifier.width(2.dp))
        RoundIconButton(
            icon = AppIcons.Trash, contentDescription = "删除${med.name}", onClick = onDelete,
            bg = Color(0xFFF5F5F9), tint = PaperColors.Ink.copy(alpha = 0.78f), size = 42.dp, iconSize = 20.dp
        )
    }
}

/** 添加 / 编辑药品表单（底部抽屉）。 */
@Composable
private fun MedicineFormSheet(
    initial: Medicine?,
    existing: List<Medicine>,
    onDismiss: () -> Unit,
    onConfirm: (String, MedKind, String, String) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var kind by remember { mutableStateOf(initial?.kind ?: MedKind.PILL) }
    var dose by remember { mutableStateOf(initial?.dose ?: "") }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    val dup = existing.firstOrNull { it.name.trim() == name.trim() && it.id != initial?.id }
    var warn by remember { mutableStateOf("") }
    val ctx = currentComposeContext()

    AppBottomSheet(onDismiss = onDismiss) {
        SheetTitle(if (initial == null) "添加药品" else "编辑药品")
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AppTextField(value = name, onValueChange = { name = it }, placeholder = "药品名称（如：二甲双胍）", modifier = Modifier.fillMaxWidth())
            if (dup != null) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PaperColors.WarningBg).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "已有同名药品「${dup.name}」，仍可保存为新药品",
                        fontSize = 13.sp, color = PaperColors.WarningText, fontWeight = FontWeight.Medium
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("类型", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = PaperColors.Sub, modifier = Modifier.width(56.dp))
                SegmentedPills(
                    options = listOf(MedKind.PILL to "药片", MedKind.INJECTION to "注射"),
                    selected = kind,
                    onSelect = { kind = it },
                    selectedBg = Color(0xFFE5DDFB),
                    selectedFg = Color(0xFF4B3C78),
                    modifier = Modifier.weight(1f)
                )
            }
            AppTextField(value = dose, onValueChange = { dose = it }, placeholder = "剂量（如：1 片 / 10 单位）", modifier = Modifier.fillMaxWidth())
            AppTextField(value = note, onValueChange = { note = it }, placeholder = "备注（可空，如：餐后服用）", modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier
                    .weight(1f).height(52.dp).clip(PillShape).background(PaperColors.SheetAction)
                    .clickable {
                        if (name.isNotBlank()) onConfirm(name.trim(), kind, dose.trim(), note.trim())
                        else {
                            warn = "请先填写药品名称"
                            android.widget.Toast.makeText(ctx, "请先填写药品名称", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                contentAlignment = Alignment.Center
            ) { Text("保存", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White) }
            Box(
                Modifier
                    .weight(1f).height(52.dp).clip(PillShape).background(Color(0xFFFAF9FE))
                    .border(1.5.dp, Color(0xFFB9B6CF), PillShape)
                    .clickable { onDismiss() },
                contentAlignment = Alignment.Center
            ) { Text("取消", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink) }
        }
        if (warn.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(warn, fontSize = 13.sp, color = PaperColors.Error)
        }
    }
}
