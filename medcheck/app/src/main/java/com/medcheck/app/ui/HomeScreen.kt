package com.medcheck.app.ui

// fix-乱码: 新增注释以失效 Gradle 构建缓存，强制 UTF-8 重新编译中文界面文案

import android.app.TimePickerDialog
import android.content.Context
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medcheck.app.data.AppData
import com.medcheck.app.data.CheckIn
import com.medcheck.app.data.DoseSlot
import com.medcheck.app.data.MedKind
import com.medcheck.app.data.MedRepository
import com.medcheck.app.data.SlotDayState
import com.medcheck.app.data.TimeLogic
import com.medcheck.app.reminder.AlarmScheduler
import com.medcheck.app.reminder.NotificationHelper
import com.medcheck.app.widget.WidgetUpdater
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen() {
    val context = LocalContext.current
    val data by MedRepository.data.collectAsState()
    var tab by remember { mutableStateOf(0) }
    // 每分钟刷新一次“当前时间”，让时段状态（进行中 / 超时）自动变化
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            nowMillis = System.currentTimeMillis()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TopAppBar(title = { Text("药记") }) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = {}, label = { Text("今天") })
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = {}, label = { Text("药品") })
                NavigationBarItem(selected = tab == 2, onClick = { tab = 2 }, icon = {}, label = { Text("历史") })
                NavigationBarItem(selected = tab == 3, onClick = { tab = 3 }, icon = {}, label = { Text("设置") })
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (tab) {
                0 -> TodayTab(data, nowMillis)
                1 -> MedicinesTab(data)
                2 -> HistoryTab(data)
                3 -> SettingsTab(data)
            }
        }
    }
}

// ===================== 今天 =====================

@Composable
private fun TodayTab(data: AppData, nowMillis: Long) {
    val context = LocalContext.current
    // 依赖 nowMillis 使其每分钟重新计算
    val states = remember(data, nowMillis / 60_000) { TimeLogic.todayStates(data) }
    val progress = states.count { it.isDone }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(26.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("今日进度", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "$progress / ${states.size}",
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    // 圆形进度环（iOS 风格简洁）
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(32.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (states.isEmpty()) "0%" else "${(progress * 100 / states.size)}%",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                val next = TimeLogic.nextUpcoming(data)
                val primary = TimeLogic.primaryDue(data)
                val statusText = when {
                    primary != null && primary.isDue ->
                        "正在进行：${primary.slot.name}，到点记得打卡"
                    primary != null ->
                        "已超过 ${primary.slot.name} 的时间还没打卡"
                    next != null ->
                        "下一次：${next.slot.name} ${TimeLogic.fmtMin(next.slot.startMin)}"
                    states.isNotEmpty() && progress == states.size ->
                        "今天全部完成，真棒！"
                    else -> "今天没有安排"
                }
                val statusColor = if (primary != null && primary.isDue || primary != null) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                }
                Text(
                    statusText,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = statusColor
                )
            }
        }
        items(states, key = { it.slot.id }) { state ->
            SlotCard(state, data)
        }
        if (states.isEmpty()) {
            item {
                Text(
                    "还没有设置时段，去「设置」里添加。",
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

/** 打卡后的统一刷新：通知、闹钟、小组件、内存数据一起更新。 */
private fun afterChange(context: Context) {
    NotificationHelper.refreshActiveNotifications(context)
    AlarmScheduler.rescheduleAll(context)
    if (TimeLogic.dueStates(MedRepository.load(context)).isNotEmpty()) {
        AlarmScheduler.scheduleMinuteTick(context)
    } else {
        AlarmScheduler.cancelMinuteTick(context)
    }
    WidgetUpdater.updateAll(context)
}

@Composable
private fun SlotCard(state: SlotDayState, data: AppData) {
    val context = LocalContext.current
    val slot = state.slot
    val med = slot.defaultMedId?.let { id -> data.medicines.firstOrNull { it.id == id } }
    val rec = state.checkIn

    val container = when {
        state.isDone -> MaterialTheme.colorScheme.surfaceVariant
        state.isOverdue -> MaterialTheme.colorScheme.errorContainer
        state.isDue -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val statusColor = when {
        state.isOverdue -> MaterialTheme.colorScheme.onErrorContainer
        state.isDone -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurface
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = container),
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 圆角图标（按类型显示药/针）
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            when {
                                state.isDone -> MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                state.isOverdue -> MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
                                else -> MaterialTheme.colorScheme.primaryContainer
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (med?.kind == MedKind.INJECTION) "💉" else "💊",
                        fontSize = 22.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(slot.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        TimeLogic.fmtMin(slot.startMin) + " – " + TimeLogic.fmtMin(slot.endMin),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        when {
                            state.isDone && rec != null ->
                                "✓ 已打卡 ${TimeLogic.fmtTime(rec.doneAt)} · ${rec.medName}" +
                                    if (rec.medDose.isBlank()) "" else " · ${rec.medDose}"
                            state.isOverdue -> "已过时段，仍未打卡（会继续提醒）"
                            state.isDue -> "现在该" + if (med?.kind == MedKind.INJECTION) "打针" else "吃药" + "了"
                            else -> "还没到时间"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = statusColor
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            if (state.isDone) {
                OutlinedButton(
                    onClick = {
                        MedRepository.undoCheckIn(context, state.date, slot.id)
                        afterChange(context)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("撤销本次打卡", modifier = Modifier.padding(vertical = 4.dp)) }
            } else {
                Button(
                    onClick = {
                        val record = MedRepository.checkIn(context, state.date, slot, med)
                        afterChange(context)
                        NotificationHelper.showDoneReceipt(context, record)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text(
                        if (state.isOverdue) "超时，现在打卡" else if (state.isDue) "现在打卡" else "打卡",
                        modifier = Modifier.padding(vertical = 6.dp),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

// ===================== 药品 =====================

@Composable
private fun MedicinesTab(data: AppData) {
    val context = LocalContext.current
    var showAdd by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<MedicineEditRequest?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text("药品列表", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        item {
            Button(
                onClick = { showAdd = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) { Text("＋ 添加药品") }
        }
        items(data.medicines, key = { it.id }) { med ->
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 药品圆角图标
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (med.kind == MedKind.INJECTION) "💉" else "💊",
                            fontSize = 22.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(med.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (med.kind == MedKind.INJECTION) "针" else "药",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (med.dose.isNotBlank()) Text(med.dose, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (med.note.isNotBlank()) Text(med.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { editing = MedicineEditRequest(med) }) { Text("编辑") }
                    TextButton(onClick = { MedRepository.deleteMedicine(context, med.id) }) {
                        Text("删除", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
        if (data.medicines.isEmpty()) {
            item {
                Text(
                    "还没有药品。先在「设置 → 时段与用药」里配好时段，再回来添加每个时段要吃的药。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showAdd) {
        MedicineDialog(
            initial = null,
            onDismiss = { showAdd = false },
            onConfirm = { name, kind, dose, note ->
                MedRepository.addMedicine(context, name, kind, dose, note)
                showAdd = false
                WidgetUpdater.updateAll(context)
            }
        )
    }
    editing?.let { req ->
        MedicineDialog(
            initial = req.med,
            onDismiss = { editing = null },
            onConfirm = { name, kind, dose, note ->
                MedRepository.updateMedicine(context, req.med.copy(name = name, kind = kind, dose = dose, note = note))
                editing = null
                WidgetUpdater.updateAll(context)
            }
        )
    }
}

private data class MedicineEditRequest(val med: com.medcheck.app.data.Medicine)

@Composable
private fun MedicineDialog(
    initial: com.medcheck.app.data.Medicine?,
    onDismiss: () -> Unit,
    onConfirm: (String, MedKind, String, String) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var kind by remember { mutableStateOf(initial?.kind ?: MedKind.PILL) }
    var dose by remember { mutableStateOf(initial?.dose ?: "") }
    var note by remember { mutableStateOf(initial?.note ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "添加药品" else "编辑药品") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("名称（如：二甲双胍）") },
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = kind == MedKind.PILL, onClick = { kind = MedKind.PILL }, label = { Text("药片") })
                    FilterChip(selected = kind == MedKind.INJECTION, onClick = { kind = MedKind.INJECTION }, label = { Text("注射") })
                }
                OutlinedTextField(
                    value = dose,
                    onValueChange = { dose = it },
                    label = { Text("剂量（如：1 片 / 10 单位）") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注（可空）") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank()) onConfirm(name.trim(), kind, dose.trim(), note.trim()) }) {
                Text("保存")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

// ===================== 历史 =====================

@Composable
private fun HistoryTab(data: AppData) {
    val records = data.records.sortedByDescending { it.doneAt }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { Text("历史记录", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        if (records.isEmpty()) {
            item { Text("还没有记录。", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(records, key = { it.id }) { r ->
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${r.slotName} · ${r.medName}", fontWeight = FontWeight.Medium)
                        if (r.medDose.isNotBlank()) Text(r.medDose, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        "${r.date} ${TimeLogic.fmtTime(r.doneAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

// ===================== 设置 =====================

@Composable
private fun SettingsTab(data: AppData) {
    val context = LocalContext.current

    var hasNotifPermission by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        hasNotifPermission = if (Build.VERSION.SDK_INT >= 33) {
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        } else true
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Text("权限与提醒设置", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }

        item {
            SettingCard(title = "通知权限", done = hasNotifPermission) {
                if (hasNotifPermission) {
                    Text("已开启 ✓", color = MaterialTheme.colorScheme.primary)
                } else {
                    Button(onClick = {
                        if (Build.VERSION.SDK_INT >= 33) {
                            (context as? ComponentActivity)?.requestPermissions(
                                arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1
                            )
                        }
                        hasNotifPermission = if (Build.VERSION.SDK_INT >= 33) {
                            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                                android.content.pm.PackageManager.PERMISSION_GRANTED
                        } else true
                    }) { Text("授予通知权限") }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SwitchSetting(
                    title = "过了时段仍持续提醒",
                    desc = "到时间后还没打卡就一直显示通知，直到打卡",
                    checked = data.keepReminderAfterWindow,
                    onChange = { v ->
                        MedRepository.updateSettings(context) { it.copy(keepReminderAfterWindow = v) }
                        afterChange(context)
                    }
                )
                SwitchSetting(
                    title = "震动提醒",
                    desc = "到点时震动一下",
                    checked = data.vibrate,
                    onChange = { v ->
                        MedRepository.updateSettings(context) { it.copy(vibrate = v) }
                        NotificationHelper.ensureChannels(context)
                    }
                )
                SwitchSetting(
                    title = "响铃",
                    desc = "默认关闭，开启后到点会有声音",
                    checked = data.sound,
                    onChange = { v ->
                        MedRepository.updateSettings(context) { it.copy(sound = v) }
                        NotificationHelper.ensureChannels(context)
                    }
                )
                SwitchSetting(
                    title = "锁屏全屏打卡",
                    desc = "锁屏时到点直接弹出打卡界面，不解锁就能点；Android 14+ 需授予\"闹钟和提醒\"权限",
                    checked = data.fullScreenCheckIn,
                    onChange = { v ->
                        MedRepository.updateSettings(context) { it.copy(fullScreenCheckIn = v) }
                        afterChange(context)
                    }
                )
            }
        }

        item { Text("时段与用药", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        items(data.slots, key = { it.id }) { slot ->
            SlotSettingRow(slot, data)
        }
        item {
            OutlinedButton(onClick = {
                val newSlot = DoseSlot(
                    id = "s_" + System.currentTimeMillis(),
                    name = "新时段",
                    startMin = 12 * 60,
                    endMin = 14 * 60
                )
                MedRepository.addSlot(context, newSlot)
                afterChange(context)
            }, shape = RoundedCornerShape(14.dp)) { Text("＋ 添加时段") }
        }

        item {
            OutlinedButton(
                onClick = {
                    NotificationHelper.ensureChannels(context)
                    val rec = CheckIn(
                        id = "test",
                        date = TimeLogic.dateStr(TimeLogic.today()),
                        slotId = "test",
                        slotName = "测试通知",
                        medId = null,
                        medName = "测试药品",
                        medDose = "1 片",
                        medKind = MedKind.PILL,
                        doneAt = System.currentTimeMillis()
                    )
                    NotificationHelper.showDoneReceipt(context, rec)
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) { Text("发一条测试通知") }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun SettingCard(title: String, done: Boolean, content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun SwitchSetting(title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SlotSettingRow(slot: DoseSlot, data: AppData) {
    val context = LocalContext.current
    var showMedPicker by remember { mutableStateOf(false) }
    var showEdit by remember { mutableStateOf(false) }
    var nameEdit by remember(slot.id) { mutableStateOf(slot.name) }
    val medName = slot.defaultMedId?.let { id -> data.medicines.firstOrNull { it.id == id }?.name } ?: "未绑定药品"

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(slot.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        TimeLogic.fmtMin(slot.startMin) + " – " + TimeLogic.fmtMin(slot.endMin) + " · " + medName,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                TextButton(onClick = { showEdit = !showEdit }) { Text("编辑") }
            }
            if (showEdit) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nameEdit,
                        onValueChange = { nameEdit = it },
                        label = { Text("时段名称") },
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TimeButton("开始", slot.startMin) { newMin ->
                            MedRepository.updateSlot(context, slot.copy(startMin = newMin))
                            afterChange(context)
                        }
                        TimeButton("结束", slot.endMin) { newMin ->
                            MedRepository.updateSlot(context, slot.copy(endMin = newMin))
                            afterChange(context)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            MedRepository.updateSlot(context, slot.copy(name = nameEdit.trim().ifBlank { slot.name }))
                            showEdit = false
                            afterChange(context)
                        }) { Text("保存名称") }
                        OutlinedButton(onClick = { showMedPicker = true }) { Text("绑定药品") }
                        OutlinedButton(onClick = {
                            MedRepository.deleteSlot(context, slot.id)
                            afterChange(context)
                        }) { Text("删除时段") }
                    }
                }
            }
        }
    }

    if (showMedPicker) {
        AlertDialog(
            onDismissRequest = { showMedPicker = false },
            title = { Text("给「${slot.name}」绑定药品") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        MedRepository.updateSlot(context, slot.copy(defaultMedId = null))
                        showMedPicker = false
                        afterChange(context)
                    }) { Text("不绑定（到点再选）") }
                    data.medicines.forEach { med ->
                        OutlinedButton(
                            onClick = {
                                MedRepository.updateSlot(context, slot.copy(defaultMedId = med.id))
                                showMedPicker = false
                                afterChange(context)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(med.name + if (med.dose.isNotBlank()) " · ${med.dose}" else "")
                        }
                    }
                    if (data.medicines.isEmpty()) {
                        Text("还没有药品，请到「药品」页面添加。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showMedPicker = false }) { Text("关闭") } }
        )
    }
}

@Composable
private fun TimeButton(label: String, minOfDay: Int, onPicked: (Int) -> Unit) {
    val context = LocalContext.current
    OutlinedButton(onClick = {
        TimePickerDialog(
            context,
            { _, hour, minute -> onPicked(hour * 60 + minute) },
            minOfDay / 60, minOfDay % 60, true
        ).show()
    }) { Text("$label " + TimeLogic.fmtMin(minOfDay)) }
}
