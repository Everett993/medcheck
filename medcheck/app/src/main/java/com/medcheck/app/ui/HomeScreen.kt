package com.medcheck.app.ui

// fix-乱码: 新增注释以失效 Gradle 构建缓存，强制 UTF-8 重新编译中文界面文案

import android.app.TimePickerDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medcheck.app.data.AppData
import com.medcheck.app.data.CheckIn
import com.medcheck.app.data.DoseSlot
import com.medcheck.app.data.EvidenceKind
import com.medcheck.app.data.MedKind
import com.medcheck.app.data.Medicine
import com.medcheck.app.data.MedRepository
import com.medcheck.app.data.SlotDayState
import com.medcheck.app.data.TimeLogic
import com.medcheck.app.reminder.AlarmScheduler
import com.medcheck.app.reminder.EvidenceStore
import com.medcheck.app.reminder.NotificationHelper
import com.medcheck.app.reminder.VoiceAnnouncer
import com.medcheck.app.reminder.VoiceAudioStore
import com.medcheck.app.reminder.VoicePlayer
import com.medcheck.app.update.SelfUpdater
import com.medcheck.app.widget.MedWidgetReceiver
import com.medcheck.app.widget.WidgetUpdater
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

    // 启动时自动检查新版本（静默，发现新版才弹窗询问）
    var pendingUpdate by remember { mutableStateOf<SelfUpdater.UpdateInfo?>(null) }
    var autoUpdating by remember { mutableStateOf(false) }
    // 下载进度（0f~1f）；null=没在下
    var dlProgress by remember { mutableStateOf<Float?>(null) }
    var dlDetail by remember { mutableStateOf("") }
    val updateScope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        val info = SelfUpdater.fetchLatest(SelfUpdater.currentVersionName(context))
        if (info != null) pendingUpdate = info
    }
    pendingUpdate?.let { info ->
        AlertDialog(
            onDismissRequest = { if (!autoUpdating) pendingUpdate = null },
            title = { Text("发现新版本 v${info.versionName}") },
            text = {
                Column {
                    if (autoUpdating) {
                        Text(
                            dlDetail.ifBlank { "正在连接下载源…" },
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(10.dp))
                        androidx.compose.ui.viewinterop.AndroidView(
                            factory = { ctx ->
                                android.widget.ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
                                    max = 100
                                }
                            },
                            update = { bar ->
                                bar.progress = ((dlProgress ?: 0f) * 100).toInt()
                            }
                        )
                    } else {
                        Text("是否下载并安装更新？下载过程中会实时显示进度、速度和剩余时间，下载完成后弹出系统安装界面，点\"安装\"即可。")
                    }
                }
            },
            confirmButton = {
                if (!autoUpdating) {
                    TextButton(onClick = {
                        autoUpdating = true
                        dlProgress = 0f
                        updateScope.launch {
                            val file = SelfUpdater.downloadApk(context, info) { p ->
                                dlProgress = p.percent / 100f
                                val eta = if (p.etaSec > 0) "，约剩 ${p.etaSec} 秒" else ""
                                dlDetail = "已下载 ${p.downloadedMB}/${p.totalMB}MB（${p.percent}%）· 速度 ${p.speedMB}MB/s · ${p.source}${eta}"
                            }
                            autoUpdating = false
                            dlProgress = null
                            pendingUpdate = null
                            if (file == null) return@launch
                            if (!SelfUpdater.hasInstallPermission(context)) {
                                SelfUpdater.openInstallPermissionSettings(context)
                            } else {
                                SelfUpdater.installApk(context, file)
                            }
                        }
                    }) { Text("下载安装") }
                }
            },
            dismissButton = {
                if (!autoUpdating) {
                    TextButton(onClick = { pendingUpdate = null }) { Text("暂不") }
                }
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("药记", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp
            ) {
                val tabs = listOf("今天" to "🏠", "药品" to "💊", "历史" to "🕓", "设置" to "⚙️")
                tabs.forEachIndexed { i, (label, emoji) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Text(emoji, fontSize = 22.sp) },
                        label = { Text(label) }
                    )
                }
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
            // 今日进度：橙色渐变大卡（参考国内健康类 App 的头部主卡）
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                shape = RoundedCornerShape(26.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.tertiary
                            )
                        ),
                        shape = RoundedCornerShape(26.dp)
                    )
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("今日进度", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.9f))
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "$progress / ${states.size}",
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    // 圆形进度
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(32.dp))
                            .background(Color.White.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (states.isEmpty()) "0%" else "${(progress * 100 / states.size)}%",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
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
                Text(
                    statusText,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.95f)
                )
            }
        }
        items(states, key = { it.slot.id }) { state ->
            SlotCard(state, data)
        }
        if (states.isEmpty()) {
            item {
                Text(
                    "还没有设置时段，去「药品」页添加。",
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
    var showEvidenceDialog by remember { mutableStateOf(false) }

    val container = when {
        state.isDone -> MaterialTheme.colorScheme.surfaceVariant
        state.isOverdue -> MaterialTheme.colorScheme.errorContainer
        state.isDue -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val statusColor = when {
        state.isOverdue -> MaterialTheme.colorScheme.onErrorContainer
        state.isDone -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurface
    }
    // 待打卡的时段卡片加一圈醒目橙色描边
    val cardBorder: BorderStroke? = if (state.isDue && !state.isDone) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
    } else null
    Card(
        colors = CardDefaults.cardColors(containerColor = container),
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = cardBorder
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
                                (if (rec.late) "🕐 补打卡 " else "✓ 已打卡 ") +
                                    TimeLogic.fmtTime(rec.doneAt) + " · " + rec.medName +
                                    (if (rec.medDose.isBlank()) "" else " · " + rec.medDose) +
                                    evidenceLabel(rec.evidenceKind) +
                                    (if (rec.note.isNotBlank()) "\n📝 " + rec.note else "")
                            state.isOverdue -> "已过时段，仍未打卡（会继续提醒）；补打卡需拍照或语音确认"
                            state.isDue -> "现在该" + if (med?.kind == MedKind.INJECTION) "打针" else "吃药" + "了"
                            else -> "还没到时间"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = statusColor
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            if (!state.isDone) {
                Button(
                    onClick = {
                        if (data.strongBinding || state.isOverdue) {
                            // 强绑定 或 补打卡（超时）：都要先拍照/语音确认
                            showEvidenceDialog = true
                        } else {
                            val record = MedRepository.checkIn(context, state.date, slot, med)
                            afterChange(context)
                            NotificationHelper.showDoneReceipt(context, record)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text(
                        if (state.isOverdue) "超时补打卡（需拍照/语音）" else if (state.isDue) "现在打卡" else "打卡",
                        modifier = Modifier.padding(vertical = 6.dp),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    if (showEvidenceDialog) {
        CheckInConfirmDialog(
            slotName = slot.name,
            retainDays = data.evidenceDays,
            requireEvidence = data.strongBinding || state.isOverdue,
            late = state.isOverdue,
            onDone = { kind, file, note ->
                showEvidenceDialog = false
                val record = MedRepository.checkIn(
                    context, state.date, slot, med,
                    note = note,
                    evidenceKind = kind.name, evidenceFile = file
                )
                afterChange(context)
                NotificationHelper.showDoneReceipt(context, record)
                // 立即给一条明确的成功反馈（不依赖通知）
                val how = when (kind) {
                    EvidenceKind.PHOTO -> "拍照确认"
                    EvidenceKind.VOICE -> "语音确认"
                    else -> ""
                }
                android.widget.Toast.makeText(
                    context,
                    "✓ 打卡成功" + (if (record.late) "（🕐 补打卡）" else "") + (if (how.isNotEmpty()) " · $how" else ""),
                    android.widget.Toast.LENGTH_LONG
                ).show()
            },
            onDismiss = { showEvidenceDialog = false }
        )
    }
}

// ===================== 时段编辑（卡片一键编辑：时间 + 药品） =====================

/** 一个弹窗改完一个时段：名称、几点吃（开始/结束）、吃什么药。保存一次生效。 */
@Composable
private fun SlotEditDialog(
    slot: DoseSlot,
    medicines: List<Medicine>,
    onSave: (String, Int, Int, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var nameEdit by remember(slot.id) { mutableStateOf(slot.name) }
    var startMin by remember(slot.id) { mutableStateOf(slot.startMin) }
    var endMin by remember(slot.id) { mutableStateOf(slot.endMin) }
    var medIdEdit by remember(slot.id) { mutableStateOf(slot.defaultMedId) }
    val boundMed = medIdEdit?.let { id -> medicines.firstOrNull { it.id == id } }
    var showMedPicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑「${slot.name}」") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = nameEdit,
                    onValueChange = { nameEdit = it },
                    label = { Text("时段名称（如：早餐药）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimeButton("开始", startMin, Modifier.weight(1f)) { startMin = it }
                    TimeButton("结束", endMin, Modifier.weight(1f)) { endMin = it }
                }
                // 吃什么药：已登记过的直接选（自动查重），没有的再"自定义新增"
                OutlinedButton(onClick = { showMedPicker = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "吃什么药：" + (boundMed?.name ?: "未选（到点再选）"),
                        color = if (boundMed != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (boundMed != null) {
                    Text(
                        "剂量：${boundMed.dose.ifBlank { "未填写（可到\"药品\"页补充）" }} · " +
                            (if (boundMed.kind == MedKind.INJECTION) "注射" else "药片"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(nameEdit.trim().ifBlank { slot.name }, startMin, endMin, medIdEdit)
                onDismiss()
            }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )

    if (showMedPicker) {
        AlertDialog(
            onDismissRequest = { showMedPicker = false },
            title = { Text("给「${nameEdit.ifBlank { slot.name }}」选药品") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        showMedPicker = false
                        medIdEdit = null
                    }) { Text("不绑定（到点再选）") }
                    medicines.forEach { med ->
                        OutlinedButton(
                            onClick = {
                                showMedPicker = false
                                medIdEdit = med.id
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(med.name + if (med.dose.isNotBlank()) " · ${med.dose}" else "")
                        }
                    }
                    if (medicines.isEmpty()) {
                        Text("还没有药品，请先到「药品」页面添加。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showMedPicker = false }) { Text("关闭") } }
        )
    }
}

// ===================== 药品 =====================

@Composable
private fun MedicinesTab(data: AppData) {
    val context = LocalContext.current
    var showAdd by remember { mutableStateOf(false) }
    // 查重通过后要新建的药品名 → 弹出完整表单（名称/类型/剂量/备注），点保存才真正入库
    var pendingNewMedName by remember { mutableStateOf<String?>(null) }
    // 删除确认用的药品名
    var pendingDeleteName by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<MedicineEditRequest?>(null) }
    var editingSlot by remember { mutableStateOf<DoseSlot?>(null) }
    var addingSlot by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ===================== 时段与用药 =====================
        item { Text("⏰ 时段与用药", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        item { Text("每天几点吃药/打针，在这里添加和编辑", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(data.slots, key = { "slot_" + it.id }) { slot ->
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 左侧时间徽章：时间一眼可见
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            TimeLogic.fmtMin(slot.startMin),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(slot.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        val medName = slot.defaultMedId?.let { id -> data.medicines.firstOrNull { it.id == id }?.name } ?: "到点再选药"
                        Text(
                            TimeLogic.fmtMin(slot.startMin) + " – " + TimeLogic.fmtMin(slot.endMin) + " · " + medName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { editingSlot = slot }) { Text("编辑") }
                }
            }
        }
        item {
            OutlinedButton(
                onClick = { addingSlot = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) { Text("＋ 添加时段") }
        }

        // ===================== 药品列表 =====================
        item {
            Spacer(Modifier.height(8.dp))
            Text("💊 药品列表", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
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
                            .background(
                                if (med.kind == MedKind.INJECTION) MaterialTheme.colorScheme.secondaryContainer
                                else MaterialTheme.colorScheme.primaryContainer
                            ),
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
                    TextButton(onClick = { pendingDeleteName = med.name }) {
                        Text("删除", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
        if (data.medicines.isEmpty()) {
            item {
                Text(
                    "还没有药品。先添加药品，再在上方时段里选择每个时段吃哪种。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    // 添加药品：输入名字后先查重，有同名/近名 → 弹选择，没有才进自定义表单
    if (showAdd) {
        NameCheckDialog(
            medicines = data.medicines,
            onDismiss = { showAdd = false },
            onUseExisting = { med ->
                showAdd = false
                android.widget.Toast.makeText(context, "已有「${med.name}」，直接选用了", android.widget.Toast.LENGTH_SHORT).show()
            },
            onCustom = { name ->
                showAdd = false
                pendingNewMedName = name
            }
        )
    }
    // 查重通过后的完整添加表单：填类型/剂量/备注，点「保存」才真正写入
    pendingNewMedName?.let { preset ->
        MedicineDialog(
            initial = null,
            presetName = preset,
            onDismiss = { pendingNewMedName = null },
            onConfirm = { name, kind, dose, note ->
                MedRepository.addMedicine(context, name, kind, dose, note)
                pendingNewMedName = null
                WidgetUpdater.updateAll(context)
                android.widget.Toast.makeText(context, "已保存「$name」", android.widget.Toast.LENGTH_SHORT).show()
            }
        )
    }
    // 编辑药品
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

    // 编辑时段：一个弹窗改完名称+时间+药品
    editingSlot?.let { slot ->
        SlotEditDialog(
            slot = slot,
            medicines = data.medicines,
            onSave = { name, startMin, endMin, medId ->
                MedRepository.updateSlot(context, slot.copy(name = name, startMin = startMin, endMin = endMin, defaultMedId = medId))
                afterChange(context)
            },
            onDismiss = { editingSlot = null }
        )
    }
    if (addingSlot) {
        SlotEditDialog(
            slot = DoseSlot(id = "s_" + System.currentTimeMillis(), name = "新时段", startMin = 12 * 60, endMin = 14 * 60),
            medicines = data.medicines,
            onSave = { name, startMin, endMin, medId ->
                MedRepository.addSlot(context, DoseSlot(id = "s_" + System.currentTimeMillis(), name = name, startMin = startMin, endMin = endMin, defaultMedId = medId))
                afterChange(context)
            },
            onDismiss = { addingSlot = false }
        )
    }

    // 删除药品需确认（防止误删已绑定的药）
    pendingDeleteName?.let { name ->
        AlertDialog(
            onDismissRequest = { pendingDeleteName = null },
            title = { Text("删除药品？") },
            text = { Text("确定删除「$name」吗？\n历史打卡记录会保留。") },
            confirmButton = {
                TextButton(onClick = {
                    data.medicines.firstOrNull { it.name == name }?.let { MedRepository.deleteMedicine(context, it.id) }
                    pendingDeleteName = null
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteName = null }) { Text("取消") } }
        )
    }
}

private data class MedicineEditRequest(val med: com.medcheck.app.data.Medicine)

/** 添加药品前先查重：输入名字后列出已有近似药品供直接选用，没有匹配才进自定义表单。 */
@Composable
private fun NameCheckDialog(
    medicines: List<Medicine>,
    onDismiss: () -> Unit,
    onUseExisting: (Medicine) -> Unit,
    onCustom: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    val matches = if (name.isBlank()) emptyList() else medicines.filter { it.name.contains(name.trim()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加药品") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("药品名称（如：二甲双胍）") },
                    singleLine = true
                )
                if (matches.isNotEmpty()) {
                    Text("已有以下药品，可以直接选用：", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    matches.take(3).forEach { med ->
                        OutlinedButton(
                            onClick = { onUseExisting(med) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(med.name + if (med.dose.isNotBlank()) " · ${med.dose}" else "") }
                    }
                }
                TextButton(onClick = { if (name.isNotBlank()) onCustom(name.trim()) }) {
                    Text(if (matches.isEmpty()) "没有匹配，自定义添加「${name.trim()}」" else "仍要自定义添加")
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
private fun MedicineDialog(
    initial: com.medcheck.app.data.Medicine?,
    presetName: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (String, MedKind, String, String) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: presetName ?: "") }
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
    val context = LocalContext.current
    val records = data.records.sortedByDescending { it.doneAt }
    // 正在查看大图的照片佐证文件名
    var viewPhoto by remember { mutableStateOf<String?>(null) }
    // 正在播放的录音文件名（同一时刻只播一条）
    var playingVoice by remember { mutableStateOf<String?>(null) }
    var player by remember { mutableStateOf<android.media.MediaPlayer?>(null) }

    // 离开页面或切换播放时释放播放器
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            player?.release()
            player = null
        }
    }
    fun playVoice(fileName: String) {
        // 再点一次=停止
        if (playingVoice == fileName) {
            player?.release(); player = null; playingVoice = null
            return
        }
        player?.release()
        player = runCatching {
            android.media.MediaPlayer().apply {
                setAudioAttributes(
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(EvidenceStore.file(context, fileName).absolutePath)
                setOnCompletionListener {
                    playingVoice = null
                    it.release()
                    player = null
                }
                prepare()
                start()
            }
        }.getOrNull()
        playingVoice = if (player != null) fileName else null
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { Text("历史记录", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        item { Text("带 📷/🎤 的记录可以点开查看当时的照片或回放录音（保留 " + data.evidenceDays + " 天，到期自动删除，记录本身永久保留）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (records.isEmpty()) {
            item { Text("还没有记录。", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(records, key = { it.id }) { r ->
            val hasPhoto = r.evidenceKind == EvidenceKind.PHOTO.name && r.evidenceFile.isNotBlank() &&
                EvidenceStore.file(context, r.evidenceFile).exists()
            val hasVoice = r.evidenceKind == EvidenceKind.VOICE.name && r.evidenceFile.isNotBlank() &&
                EvidenceStore.file(context, r.evidenceFile).exists()
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 照片佐证：直接显示缩略图，点击看大图
                    if (hasPhoto) {
                        val bmp = remember(r.evidenceFile) {
                            runCatching {
                                android.graphics.BitmapFactory.decodeFile(
                                    EvidenceStore.file(context, r.evidenceFile).absolutePath
                                )
                            }.getOrNull()
                        }
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "打卡照片",
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { viewPhoto = r.evidenceFile },
                                contentScale = ContentScale.Crop
                            )
                            Spacer(Modifier.width(12.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            (if (r.late) "🕐 " else "") + "${r.slotName} · ${r.medName}" + evidenceLabel(r.evidenceKind),
                            fontWeight = FontWeight.Medium
                        )
                        if (r.medDose.isNotBlank()) Text(r.medDose, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (r.late) Text(
                            "🕐 补打卡" + if (r.note.isNotBlank()) " · " + r.note else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        if (hasVoice) {
                            Text(
                                if (playingVoice == r.evidenceFile) "⏹ 停止回放" else "▶ 回放录音",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .clickable { playVoice(r.evidenceFile) }
                            )
                        }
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

    // 照片大图查看
    viewPhoto?.let { fileName ->
        val bmp = remember(fileName) {
            runCatching {
                android.graphics.BitmapFactory.decodeFile(EvidenceStore.file(context, fileName).absolutePath)
            }.getOrNull()
        }
        AlertDialog(
            onDismissRequest = { viewPhoto = null },
            confirmButton = {
                TextButton(onClick = { viewPhoto = null }) { Text("关闭") }
            },
            title = { Text("当时的照片") },
            text = {
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "打卡照片大图",
                        modifier = Modifier.fillMaxWidth(),
                        contentScale = ContentScale.FillWidth
                    )
                } else {
                    Text("照片已过期删除（保留 ${data.evidenceDays} 天）")
                }
            }
        )
    }
}

// ===================== 设置 =====================

@Composable
private fun SettingsTab(data: AppData) {
    val context = LocalContext.current

    var hasNotifPermission by remember { mutableStateOf(true) }
    var familyToken by remember { mutableStateOf(data.familyPushToken) }
    var familyMinutes by remember { mutableStateOf(data.familyUncheckinMinutes) }
    // 麦克风权限授权回调后递增，驱动设置页立即刷新
    var micPermTick by remember { mutableStateOf(0) }
    // 权限体检：每次进设置页 + 从系统设置回来时重新检查（ON_RESUME）
    var fsGranted by remember { mutableStateOf(false) }
    var exactGranted by remember { mutableStateOf(true) }
    var miuiOk by remember { mutableStateOf(false) }
    androidx.compose.runtime.DisposableEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                hasNotifPermission = if (Build.VERSION.SDK_INT >= 33) {
                    context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                        android.content.pm.PackageManager.PERMISSION_GRANTED
                } else true
                fsGranted = checkFullScreenGranted(context)
                exactGranted = checkExactAlarmGranted(context)
                miuiOk = miuiSpecialPermissionsGranted(context)
            }
        }
        val lifecycle = (context as? androidx.lifecycle.LifecycleOwner)?.lifecycle
        lifecycle?.addObserver(obs)
        onDispose { lifecycle?.removeObserver(obs) }
    }
    LaunchedEffect(Unit) {
        hasNotifPermission = if (Build.VERSION.SDK_INT >= 33) {
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        } else true
        fsGranted = checkFullScreenGranted(context)
        exactGranted = checkExactAlarmGranted(context)
        miuiOk = miuiSpecialPermissionsGranted(context)
    }
    // 全屏打卡能不能用的综合结论：开关开了 + 全屏意图权限有 + （Android12+ 准点闹钟权限有）
    val lockScreenUsable = data.fullScreenCheckIn && fsGranted && exactGranted

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Text("权限与提醒设置", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }

        // ===== 权限体检卡：唯一的权限入口。所有权限状态 + 一键开启按钮 + 小米专项说明都合并在这张卡里 =====
        item {
            val okColor = MaterialTheme.colorScheme.primary
            val badColor = MaterialTheme.colorScheme.error
            val isMiui = remember {
                Build.MANUFACTURER.contains("xiaomi", ignoreCase = true) ||
                    Build.MANUFACTURER.contains("redmi", ignoreCase = true)
            }
            SettingCard(title = "权限体检", done = lockScreenUsable && miuiOk) {
                if (lockScreenUsable) {
                    Text(
                        "✅ 一切就绪：到点时会亮屏并直接弹出全屏打卡界面，不解锁就能点打卡",
                        color = okColor, fontWeight = FontWeight.Bold
                    )
                } else {
                    Text(
                        "⚠️ 锁屏全屏打卡目前还" + if (!data.fullScreenCheckIn) "被开关关闭了" else "用不了",
                        color = badColor, fontWeight = FontWeight.Bold
                    )
                    Text(
                        "按下面列表把 ✗ 的权限补上，回到本页会自动刷新状态。",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(10.dp))
                PermissionRow("通知权限", hasNotifPermission, "Android 13+ 必需，否则到点没有任何通知")
                PermissionRow("锁屏全屏弹出（闹钟和提醒·全屏）", fsGranted, "锁屏时直接弹出打卡界面的关键权限")
                PermissionRow("准点提醒（闹钟和提醒·闹钟）", exactGranted, "没有它提醒可能晚几分钟到几十分钟")
                PermissionRow(
                    if (isMiui) "MIUI 锁屏显示/后台弹出/悬浮窗/自启动" else "锁屏显示/后台弹出（非小米已默认放行）",
                    miuiOk,
                    if (isMiui) "小米手机必须，否则锁屏什么都弹不出来" else "部分手机也需要在应用详情里放行"
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!fsGranted) {
                        Button(onClick = { openFullScreenSettings(context) }, shape = RoundedCornerShape(14.dp)) {
                            Text("开全屏弹出")
                        }
                    }
                    if (!exactGranted) {
                        Button(onClick = { openExactAlarmSettings(context) }, shape = RoundedCornerShape(14.dp)) {
                            Text("开准点提醒")
                        }
                    }
                    if (!miuiOk) {
                        Button(onClick = { openAppDetailsSettings(context) }, shape = RoundedCornerShape(14.dp)) {
                            Text("开 MIUI 权限")
                        }
                    }
                    if (!hasNotifPermission && Build.VERSION.SDK_INT >= 33) {
                        Button(onClick = {
                            (context as? ComponentActivity)?.requestPermissions(
                                arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1
                            )
                        }, shape = RoundedCornerShape(14.dp)) {
                            Text("开通知权限")
                        }
                    }
                }
                // 小米专项说明并入体检卡（不再单开一张卡）
                if (isMiui && !miuiOk) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "小米手机请点\"开 MIUI 权限\"，在应用详情里把这三项都设为\"允许\"：\n1️⃣ 锁屏显示\n2️⃣ 后台弹出界面\n3️⃣ 显示悬浮窗\n\n再把\"省电策略\"选\"无限制\"、打开\"自启动\"。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                    desc = "锁屏时到点直接弹出打卡界面，不解锁就能点",
                    checked = data.fullScreenCheckIn,
                    onChange = { v ->
                        MedRepository.updateSettings(context) { it.copy(fullScreenCheckIn = v) }
                        afterChange(context)
                    }
                )
                // Android 14+ / 12+ 的"闹钟和提醒"权限状态已在顶部「权限体检」卡里显示，
                // 这里不再重复弹提示，避免看不到整体状态。
                SwitchSetting(
                    title = "语音播报",
                    desc = "到点时用语音报一次\"该吃药了/该打针了\"，每个时段每天只报一次",
                    checked = data.voiceAnnouncement,
                    onChange = { v ->
                        MedRepository.updateSettings(context) { it.copy(voiceAnnouncement = v) }
                    }
                )
                if (data.voiceAnnouncement) {
                    Text("播报音色：", style = MaterialTheme.typography.bodySmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        listOf("female" to "女声", "male" to "男声").forEach { (g, label) ->
                            val selected = data.voiceGender == g
                            TextButton(onClick = {
                                MedRepository.updateSettings(context) { it.copy(voiceGender = g) }
                            }) {
                                Text(
                                    label,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                        Spacer(Modifier.width(4.dp))
                        Text("（取决于手机自带的语音引擎，若引擎无男声会用默认声）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    var voiceDraft by remember(data.voiceCustomText) { mutableStateOf(data.voiceCustomText) }
                    Text("自定义播报词（留空用默认）：", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = voiceDraft,
                        onValueChange = { voiceDraft = it },
                        placeholder = { Text("例：{时段}时间到了，记得吃{药}") },
                        supportingText = { Text("可用 {时段} 代替时段名（如早餐药），{药} 代替药品名") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            MedRepository.updateSettings(context) { it.copy(voiceCustomText = voiceDraft.trim()) }
                        }, shape = RoundedCornerShape(14.dp)) { Text("保存播报词") }
                        OutlinedButton(onClick = {
                            MedRepository.updateSettings(context) { it.copy(voiceCustomText = voiceDraft.trim()) }
                            VoicePlayer.stop(); VoiceAnnouncer.stop()
                            VoiceAnnouncer.speak(context, data.voiceGender, voiceDraft.ifBlank { "该吃药了，早餐药" })
                        }, shape = RoundedCornerShape(14.dp)) { Text("试听") }
                    }
                    Spacer(Modifier.height(8.dp))
                    // ===== 自定义录音播报：录一段真人语音，到点优先播放 =====
                    var recState by remember { mutableStateOf("idle") } // idle / rec / done / err
                    var recSecs by remember { mutableStateOf(0) }
                    var recErr by remember { mutableStateOf("") }
                    var audioRecorder by remember { mutableStateOf<android.media.MediaRecorder?>(null) }
                    var recFile by remember { mutableStateOf<String?>(null) }
                    val hasMicPerm = micPermTick >= 0 && context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    val requestMic = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { micPermTick++ }
                    androidx.compose.runtime.DisposableEffect(Unit) {
                        onDispose {
                            runCatching { audioRecorder?.stop() }
                            runCatching { audioRecorder?.release() }
                        }
                    }
                    LaunchedEffect(recState) {
                        if (recState == "rec") {
                            recSecs = 0
                            while (recState == "rec") { kotlinx.coroutines.delay(1000); recSecs++ }
                        }
                    }
                    fun startAnnRec() {
                        val name = EvidenceStore.newFileName("m4a")
                        try {
                            val r = if (Build.VERSION.SDK_INT >= 31) android.media.MediaRecorder(context) else @Suppress("DEPRECATION") android.media.MediaRecorder()
                            r.setAudioSource(android.media.MediaRecorder.AudioSource.MIC)
                            r.setOutputFormat(android.media.MediaRecorder.OutputFormat.MPEG_4)
                            r.setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AAC)
                            r.setAudioSamplingRate(44100)
                            r.setAudioEncodingBitRate(96000)
                            r.setOutputFile(VoiceAudioStore.file(context, name).absolutePath)
                            r.prepare(); r.start()
                            audioRecorder = r; recFile = name
                            recState = "rec"; recErr = ""
                        } catch (e: Exception) {
                            recState = "err"; recErr = "录音启动失败：${e.message ?: "未知错误"}"
                        }
                    }
                    fun stopAnnRec(save: Boolean) {
                        val f = recFile
                        recFile = null
                        val ok = try { audioRecorder?.stop(); true } catch (e: Exception) { false }
                        runCatching { audioRecorder?.release() }
                        audioRecorder = null
                        recState = "idle"
                        if (save && ok && f != null && recSecs >= 1) {
                            VoiceAudioStore.delete(context, data.voiceCustomAudio) // 换新删旧
                            MedRepository.updateSettings(context) { it.copy(voiceCustomAudio = f) }
                        } else {
                            if (f != null) VoiceAudioStore.delete(context, f)
                            if (save) { recState = "err"; recErr = "录音太短，请按住说一句话再松手" }
                        }
                    }
                    Text("自定义录音播报（可选）：", style = MaterialTheme.typography.bodySmall)
                    if (!hasMicPerm) {
                        OutlinedButton(onClick = { requestMic.launch(android.Manifest.permission.RECORD_AUDIO) }, shape = RoundedCornerShape(14.dp)) {
                            Text("🎤 录音需要麦克风权限，点此授权")
                        }
                    } else if (recState == "rec") {
                        Button(onClick = { stopAnnRec(save = true) }, shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                            Text("● 录音中 ${recSecs}秒… 松手点这里完成")
                        }
                        TextButton(onClick = { stopAnnRec(save = false) }) { Text("取消") }
                    } else {
                        val hasCustom = VoiceAudioStore.exists(context, data.voiceCustomAudio)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Button(onClick = { startAnnRec() }, shape = RoundedCornerShape(14.dp)) {
                                Text(if (hasCustom) "🎙 重新录一段" else "🎙 录一段播报")
                            }
                            if (hasCustom) {
                                OutlinedButton(onClick = {
                                    VoiceAnnouncer.stop()
                                    VoicePlayer.playOnce(context, data.voiceCustomAudio)
                                }, shape = RoundedCornerShape(14.dp)) { Text("试听录音") }
                                TextButton(onClick = {
                                    VoiceAudioStore.delete(context, data.voiceCustomAudio)
                                    MedRepository.updateSettings(context) { it.copy(voiceCustomAudio = "") }
                                }) { Text("清除") }
                            }
                        }
                        Text(
                            if (hasCustom) "已设置录音播报：到点时优先播放您录的这段语音，不再用合成声音。"
                            else "录一段真人语音（如\"妈妈，该吃药啦\"），到点会优先播放录音；没录则用上面的合成语音。",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (recState == "err") Text(recErr, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                SwitchSetting(
                    title = "强绑定打卡（拍照或语音确认）",
                    desc = "开启后打卡必须先拍照或按住说一句，确认真的吃药，防止吃完忘打卡或忘记吃没吃",
                    checked = data.strongBinding,
                    onChange = { v ->
                        MedRepository.updateSettings(context) { it.copy(strongBinding = v) }
                    }
                )
                if (data.strongBinding) {
                    Text("佐证照片/录音保留：", style = MaterialTheme.typography.bodySmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        listOf(1, 3, 7).forEach { days ->
                            val selected = data.evidenceDays == days
                            TextButton(onClick = {
                                MedRepository.updateSettings(context) { it.copy(evidenceDays = days) }
                            }) {
                                Text(
                                    if (days == 1) "1 天" else if (days == 3) "3 天" else "7 天",
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                        Spacer(Modifier.width(4.dp))
                        Text("（到期自动删除，打卡记录永久保留）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        item { Text("桌面小组件", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        item {
            SettingCard(title = "添加到桌面", done = false) {
                Text(
                    "把打卡小组件放到桌面，不用打开 App 就能看到今天的吃药/打针进度，点击即可打卡。\n\n" +
                        "方法：长按桌面空白处 → 添加小组件 → 找到\"药记\"。",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = { pinWidget(context) }, shape = RoundedCornerShape(14.dp)) {
                    Text("一键添加到桌面")
                }
            }
        }

        item { Text("应用更新", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        item {
            val context = LocalContext.current
            var updateStatus by remember { mutableStateOf("当前版本 v" + SelfUpdater.currentVersionName(context)) }
            var updating by remember { mutableStateOf(false) }
            // 下载进度条（0f~1f）；null=没在下
            var dlProgress by remember { mutableStateOf<Float?>(null) }
            // 有下载好的更新包待安装时（上一轮下载完但还没授权安装），按钮变为"安装更新"
            val scope = rememberCoroutineScope()
            SettingCard(title = "自动更新", done = false) {
                Text(
                    "新版本会自动检查，点按钮即可下载并安装，不用再找下载链接。下载时实时显示进度和速度。首次安装需在系统设置里允许\"药记\"安装应用（只弹一次）。",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        updating = true
                        scope.launch {
                            SelfUpdater.checkAndInstall(context, { msg ->
                                updateStatus = msg
                                if (msg.contains("✓") || msg.contains("失败") || msg.contains("安装")) updating = false
                            }) { p ->
                                dlProgress = p.percent / 100f
                            }
                            dlProgress = null
                        }
                    },
                    enabled = !updating,
                    shape = RoundedCornerShape(14.dp)
                ) { Text(if (updating) "请稍候…" else "检查并安装更新") }
                Spacer(Modifier.height(6.dp))
                // 实时进度条：下载中才显示
                dlProgress?.let { p ->
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { p },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                }
                Text(updateStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        item { Text("家人提醒", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        item {
            SettingCard(title = "到点未打卡自动提醒家人", done = data.familyPushEnabled && data.familyPushToken.isNotBlank()) {
                SwitchSetting(
                    title = "开启家人提醒",
                    desc = "到点后超过设定时间仍未打卡，自动在家人微信收到提醒",
                    checked = data.familyPushEnabled,
                    onChange = { v ->
                        MedRepository.updateSettings(context) { it.copy(familyPushEnabled = v) }
                        afterChange(context)
                    }
                )
                OutlinedTextField(
                    value = familyToken,
                    onValueChange = { familyToken = it },
                    label = { Text("PushPlus 令牌") },
                    placeholder = { Text("粘贴你的 token") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { saveFamilySettings(context, familyToken, familyMinutes); afterChange(context) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("保存令牌设置") }
                Text(
                    "说明：先微信关注\"PushPlus 推送加\"公众号，进入\"一对一推送\"复制你的 token 填到上面。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("到点后多少分钟没打卡就提醒：", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.width(8.dp))
                    Text("${familyMinutes}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        if (familyMinutes > 5) { familyMinutes -= 5; saveFamilySettings(context, familyToken, familyMinutes); afterChange(context) }
                    }) { Text("－") }
                    TextButton(onClick = {
                        if (familyMinutes < 120) { familyMinutes += 5; saveFamilySettings(context, familyToken, familyMinutes); afterChange(context) }
                    }) { Text("＋") }
                }
            }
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
private fun TimeButton(label: String, minOfDay: Int, modifier: Modifier = Modifier, onPicked: (Int) -> Unit) {
    val context = LocalContext.current
    OutlinedButton(modifier = modifier, onClick = {
        TimePickerDialog(
            context,
            { _, hour, minute -> onPicked(hour * 60 + minute) },
            minOfDay / 60, minOfDay % 60, true
        ).show()
    }) { Text("$label " + TimeLogic.fmtMin(minOfDay)) }
}

/** 保存家人提醒的令牌与容忍分钟数 */
private fun saveFamilySettings(context: Context, token: String, minutes: Int) {
    MedRepository.updateSettings(context) {
        it.copy(familyPushToken = token, familyUncheckinMinutes = minutes)
    }
}

/** 佐证方式的短标签（历史/打卡记录上显示） */
private fun evidenceLabel(kind: String): String = when (kind) {
    EvidenceKind.PHOTO.name -> " · 📷照片确认"
    EvidenceKind.VOICE.name -> " · 🎤语音确认"
    else -> ""
}

/** 一键把小组件固定到桌面（系统会弹出确认框；部分桌面不支持则无反应） */
private fun pinWidget(context: Context) {
    val app = context.applicationContext
    val mgr = AppWidgetManager.getInstance(app)
    val cn = ComponentName(app, MedWidgetReceiver::class.java)
    if (Build.VERSION.SDK_INT >= 26) {
        mgr.requestPinAppWidget(cn, null, null)
    } else {
        // 老版本不支持一键固定，提示手动添加（打开系统设置）
        val intent = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        app.startActivity(intent)
    }
}

/** Android 14+ 是否已授予"闹钟和提醒"（全屏弹出）权限 */
private fun checkFullScreenGranted(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= 33) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        return nm.canUseFullScreenIntent()
    }
    return true
}

/**
 * MIUI 特殊权限（锁屏显示/后台弹出界面/显示悬浮窗/自启动）是否已放行。
 * 非 MIUI 系统直接算"已开"。
 * AppOps 检查：锁屏显示=10020, 后台弹出界面=10021, 显示悬浮窗=10003（MIUI 私有 op 码）。
 * 自启动没有公开检测方式，只要其余任一项放行就视为已配置。
 */
private fun miuiSpecialPermissionsGranted(context: Context): Boolean {
    val isMiui = Build.MANUFACTURER.contains("xiaomi", true) || Build.MANUFACTURER.contains("redmi", true)
    if (!isMiui) return true
    return runCatching {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as android.app.AppOpsManager
        val uid = android.os.Process.myUid()
        val pkg = context.packageName
        val cls = android.app.AppOpsManager::class.java
        fun opAllowed(code: Int): Boolean {
            val m = cls.getMethod("checkOpNoThrow", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, String::class.java)
            val mode = m.invoke(appOps, code, uid, pkg) as Int
            return mode == android.app.AppOpsManager.MODE_ALLOWED || mode == android.app.AppOpsManager.MODE_DEFAULT
        }
        val lockScreen = runCatching { opAllowed(10020) }.getOrDefault(true)
        val backgroundStart = runCatching { opAllowed(10021) }.getOrDefault(true)
        val overlay = if (Build.VERSION.SDK_INT >= 23) android.provider.Settings.canDrawOverlays(context) else true
        // 三项里至少两项放行才算配置好（部分 ROM 缺某个 op 码时不误报）
        listOf(lockScreen, backgroundStart, overlay).count { it } >= 2
    }.getOrDefault(true)
}

/** 权限体检卡里的单行状态 */
@Composable
private fun PermissionRow(name: String, granted: Boolean, why: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (granted) "✓" else "✗",
            color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            modifier = Modifier.width(28.dp)
        )
        Column {
            Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(why, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** 跳到系统设置里的"闹钟和提醒"页 */
private fun openFullScreenSettings(context: Context) {
    val app = context.applicationContext
    val intent = if (Build.VERSION.SDK_INT >= 34) {
        Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + app.packageName))
    } else {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra("android.provider.extra.APP_PACKAGE", app.packageName)
    }
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    app.startActivity(intent)
}

/** Android 12+ 是否已授予"闹钟和提醒"（精确闹钟）权限 */
private fun checkExactAlarmGranted(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= 31) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
        return try { am.canScheduleExactAlarms() } catch (e: Exception) { false }
    }
    return true
}

/** 跳到系统设置里的"闹钟和提醒"（精确闹钟权限）页 */
private fun openExactAlarmSettings(context: Context) {
    val app = context.applicationContext
    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + app.packageName))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { app.startActivity(intent) }
}

/** 跳到本应用的系统"应用详情"页（MIUI 在这里开 锁屏显示/后台弹出/悬浮窗/自启动/省电策略） */
private fun openAppDetailsSettings(context: Context) {
    val app = context.applicationContext
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + app.packageName))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { app.startActivity(intent) }
        .onFailure {
            // 极少数 ROM 不支持时退回应用列表
            runCatching {
                app.startActivity(Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
}
