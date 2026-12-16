package com.medcheck.app.ui

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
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
    // æ¯åéå·æ°ä¸æ¬¡âå½åæ¶é´âï¼è®©æ¶æ®µç¶æï¼è¿è¡ä¸­ / è¶æ¶ï¼èªå¨åå
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            nowMillis = System.currentTimeMillis()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TopAppBar(title = { Text("è¯è®°") }) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = {}, label = { Text("ä»å¤©") })
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = {}, label = { Text("è¯å") })
                NavigationBarItem(selected = tab == 2, onClick = { tab = 2 }, icon = {}, label = { Text("åå²") })
                NavigationBarItem(selected = tab == 3, onClick = { tab = 3 }, icon = {}, label = { Text("è®¾ç½®") })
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

// ===================== ä»å¤© =====================

@Composable
private fun TodayTab(data: AppData, nowMillis: Long) {
    val context = LocalContext.current
    // ä¾èµ nowMillis ä½¿å¶æ¯åééæ°è®¡ç®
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
                        Text("ä»æ¥è¿åº¦", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "$progress / ${states.size}",
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    // åå½¢è¿åº¦ç¯ï¼iOS é£æ ¼ç®æ´ï¼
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
                        "æ­£å¨è¿è¡ï¼${primary.slot.name}ï¼å°ç¹è®°å¾æå¡"
                    primary != null ->
                        "å·²è¶è¿ ${primary.slot.name} çæ¶é´è¿æ²¡æå¡"
                    next != null ->
                        "ä¸ä¸æ¬¡ï¼${next.slot.name} ${TimeLogic.fmtMin(next.slot.startMin)}"
                    states.isNotEmpty() && progress == states.size ->
                        "ä»å¤©å¨é¨å®æï¼çæ£ï¼"
                    else -> "ä»å¤©æ²¡æå®æ"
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
                    "è¿æ²¡æè®¾ç½®æ¶æ®µï¼å»ãè®¾ç½®ãéæ·»å ã",
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

/** æå¡åçç»ä¸å·æ°ï¼éç¥ãé¹éãå°ç»ä»¶ãåå­æ°æ®ä¸èµ·æ´æ°ã */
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
                // åè§å¾æ ï¼æç±»åæ¾ç¤ºè¯/éï¼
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
                        if (med?.kind == MedKind.INJECTION) "ð" else "ð",
                        fontSize = 22.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(slot.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        TimeLogic.fmtMin(slot.startMin) + " â " + TimeLogic.fmtMin(slot.endMin),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        when {
                            state.isDone && rec != null ->
                                "â å·²æå¡ ${TimeLogic.fmtTime(rec.doneAt)} Â· ${rec.medName}" +
                                    if (rec.medDose.isBlank()) "" else " Â· ${rec.medDose}"
                            state.isOverdue -> "å·²è¿æ¶æ®µï¼ä»æªæå¡ï¼ä¼ç»§ç»­æéï¼"
                            state.isDue -> "ç°å¨è¯¥" + if (med?.kind == MedKind.INJECTION) "æé" else "åè¯" + "äº"
                            else -> "è¿æ²¡å°æ¶é´"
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
                ) { Text("æ¤éæ¬æ¬¡æå¡", modifier = Modifier.padding(vertical = 4.dp)) }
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
                        if (state.isOverdue) "è¶æ¶ï¼ç°å¨æå¡" else if (state.isDue) "ç°å¨æå¡" else "æå¡",
                        modifier = Modifier.padding(vertical = 6.dp),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

// ===================== è¯å =====================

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
        item { Text("è¯ååè¡¨", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        item {
            Button(
                onClick = { showAdd = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) { Text("ï¼ æ·»å è¯å") }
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
                    // è¯ååè§å¾æ 
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (med.kind == MedKind.INJECTION) "ð" else "ð",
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
                                if (med.kind == MedKind.INJECTION) "é" else "è¯",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (med.dose.isNotBlank()) Text(med.dose, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (med.note.isNotBlank()) Text(med.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { editing = MedicineEditRequest(med) }) { Text("ç¼è¾") }
                    TextButton(onClick = { MedRepository.deleteMedicine(context, med.id) }) {
                        Text("å é¤", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
        if (data.medicines.isEmpty()) {
            item {
                Text(
                    "è¿æ²¡æè¯åãåå¨ãè®¾ç½® â æ¶æ®µä¸ç¨è¯ãééå¥½æ¶æ®µï¼ååæ¥æ·»å æ¯ä¸ªæ¶æ®µè¦åçè¯ã",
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
        title = { Text(if (initial == null) "æ·»å è¯å" else "ç¼è¾è¯å") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("åç§°ï¼å¦ï¼äºç²åèï¼") },
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = kind == MedKind.PILL, onClick = { kind = MedKind.PILL }, label = { Text("è¯ç") })
                    FilterChip(selected = kind == MedKind.INJECTION, onClick = { kind = MedKind.INJECTION }, label = { Text("æ³¨å°") })
                }
                OutlinedTextField(
                    value = dose,
                    onValueChange = { dose = it },
                    label = { Text("åéï¼å¦ï¼1 ç / 10 åä½ï¼") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("å¤æ³¨ï¼å¯ç©ºï¼") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank()) onConfirm(name.trim(), kind, dose.trim(), note.trim()) }) {
                Text("ä¿å­")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("åæ¶") } }
    )
}

// ===================== åå² =====================

@Composable
private fun HistoryTab(data: AppData) {
    val records = data.records.sortedByDescending { it.doneAt }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { Text("åå²è®°å½", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        if (records.isEmpty()) {
            item { Text("è¿æ²¡æè®°å½ã", color = MaterialTheme.colorScheme.onSurfaceVariant) }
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
                        Text("${r.slotName} Â· ${r.medName}", fontWeight = FontWeight.Medium)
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

// ===================== è®¾ç½® =====================

@Composable
private fun SettingsTab(data: AppData) {
    val context = LocalContext.current

    var hasNotifPermission by remember { mutableStateOf(true) }
    var hasExactAlarm by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        hasNotifPermission = if (Build.VERSION.SDK_INT >= 33) {
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        } else true
        val am = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
        hasExactAlarm = if (Build.VERSION.SDK_INT >= 31) am.canScheduleExactAlarms() else true
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Text("æéä¸æéè®¾ç½®", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }

        item {
            SettingCard(title = "éç¥æé", done = hasNotifPermission) {
                if (hasNotifPermission) {
                    Text("å·²å¼å¯ â", color = MaterialTheme.colorScheme.primary)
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
                    }) { Text("æäºéç¥æé") }
                }
            }
        }

        item {
            SettingCard(title = "ç²¾ç¡®é¹éæé", done = hasExactAlarm) {
                if (hasExactAlarm) {
                    Text("å·²å¼å¯ â", color = MaterialTheme.colorScheme.primary)
                } else {
                    Button(onClick = {
                        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                            setData(android.net.Uri.parse("package:${context.packageName}"))
                        }
                        context.startActivity(intent)
                    }) { Text("å»å¼å¯") }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SwitchSetting(
                    title = "è¿äºæ¶æ®µä»æç»­æé",
                    desc = "å°æ¶é´åè¿æ²¡æå¡å°±ä¸ç´æ¾ç¤ºéç¥ï¼ç´å°æå¡",
                    checked = data.keepReminderAfterWindow,
                    onChange = { v ->
                        MedRepository.updateSettings(context) { it.copy(keepReminderAfterWindow = v) }
                        afterChange(context)
                    }
                )
                SwitchSetting(
                    title = "éå¨æé",
                    desc = "å°ç¹æ¶éå¨ä¸ä¸",
                    checked = data.vibrate,
                    onChange = { v ->
                        MedRepository.updateSettings(context) { it.copy(vibrate = v) }
                        NotificationHelper.ensureChannels(context)
                    }
                )
                SwitchSetting(
                    title = "åé",
                    desc = "é»è®¤å³é­ï¼å¼å¯åå°ç¹ä¼æå£°é³",
                    checked = data.sound,
                    onChange = { v ->
                        MedRepository.updateSettings(context) { it.copy(sound = v) }
                        NotificationHelper.ensureChannels(context)
                    }
                )
                SwitchSetting(
                    title = "ä½¿ç¨é¹éçº§å«æé",
                    desc = "æ´ä¸å®¹æè¢«ç³»ç»å»¶è¿ï¼ä½å¯è½è§¦åç³»ç»é¹ééå£°",
                    checked = data.useAlarmClock,
                    onChange = { v ->
                        MedRepository.updateSettings(context) { it.copy(useAlarmClock = v) }
                        afterChange(context)
                    }
                )
            }
        }

        item { Text("æ¶æ®µä¸ç¨è¯", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        items(data.slots, key = { it.id }) { slot ->
            SlotSettingRow(slot, data)
        }
        item {
            OutlinedButton(onClick = {
                val newSlot = DoseSlot(
                    id = "s_" + System.currentTimeMillis(),
                    name = "æ°æ¶æ®µ",
                    startMin = 12 * 60,
                    endMin = 14 * 60
                )
                MedRepository.addSlot(context, newSlot)
                afterChange(context)
            }, shape = RoundedCornerShape(14.dp)) { Text("ï¼ æ·»å æ¶æ®µ") }
        }

        item {
            OutlinedButton(
                onClick = {
                    NotificationHelper.ensureChannels(context)
                    val rec = CheckIn(
                        id = "test",
                        date = TimeLogic.dateStr(TimeLogic.today()),
                        slotId = "test",
                        slotName = "æµè¯éç¥",
                        medId = null,
                        medName = "æµè¯è¯å",
                        medDose = "1 ç",
                        medKind = MedKind.PILL,
                        doneAt = System.currentTimeMillis()
                    )
                    NotificationHelper.showDoneReceipt(context, rec)
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) { Text("åä¸æ¡æµè¯éç¥") }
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
    val medName = slot.defaultMedId?.let { id -> data.medicines.firstOrNull { it.id == id }?.name } ?: "æªç»å®è¯å"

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
                        TimeLogic.fmtMin(slot.startMin) + " â " + TimeLogic.fmtMin(slot.endMin) + " Â· " + medName,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                TextButton(onClick = { showEdit = !showEdit }) { Text("ç¼è¾") }
            }
            if (showEdit) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nameEdit,
                        onValueChange = { nameEdit = it },
                        label = { Text("æ¶æ®µåç§°") },
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TimeButton("å¼å§", slot.startMin) { newMin ->
                            MedRepository.updateSlot(context, slot.copy(startMin = newMin))
                            afterChange(context)
                        }
                        TimeButton("ç»æ", slot.endMin) { newMin ->
                            MedRepository.updateSlot(context, slot.copy(endMin = newMin))
                            afterChange(context)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            MedRepository.updateSlot(context, slot.copy(name = nameEdit.trim().ifBlank { slot.name }))
                            showEdit = false
                            afterChange(context)
                        }) { Text("ä¿å­åç§°") }
                        OutlinedButton(onClick = { showMedPicker = true }) { Text("ç»å®è¯å") }
                        OutlinedButton(onClick = {
                            MedRepository.deleteSlot(context, slot.id)
                            afterChange(context)
                        }) { Text("å é¤æ¶æ®µ") }
                    }
                }
            }
        }
    }

    if (showMedPicker) {
        AlertDialog(
            onDismissRequest = { showMedPicker = false },
            title = { Text("ç»ã${slot.name}ãç»å®è¯å") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        MedRepository.updateSlot(context, slot.copy(defaultMedId = null))
                        showMedPicker = false
                        afterChange(context)
                    }) { Text("ä¸ç»å®ï¼å°ç¹åéï¼") }
                    data.medicines.forEach { med ->
                        OutlinedButton(
                            onClick = {
                                MedRepository.updateSlot(context, slot.copy(defaultMedId = med.id))
                                showMedPicker = false
                                afterChange(context)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(med.name + if (med.dose.isNotBlank()) " Â· ${med.dose}" else "")
                        }
                    }
                    if (data.medicines.isEmpty()) {
                        Text("è¿æ²¡æè¯åï¼è¯·å°ãè¯åãé¡µé¢æ·»å ã", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showMedPicker = false }) { Text("å³é­") } }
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
