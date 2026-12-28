package com.medcheck.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medcheck.app.data.AppData
import com.medcheck.app.data.CheckIn
import com.medcheck.app.data.EvidenceKind
import com.medcheck.app.data.MedKind
import com.medcheck.app.data.MedRepository
import com.medcheck.app.data.Medicine
import com.medcheck.app.data.DoseSlot
import com.medcheck.app.data.SlotDayState
import com.medcheck.app.data.TimeLogic
import com.medcheck.app.reminder.EvidenceStore
import com.medcheck.app.reminder.NotificationHelper
import com.medcheck.app.update.SelfUpdater
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

private fun focusState(states: List<SlotDayState>): SlotDayState? {
    val ordered = states.sortedBy { it.opensAt }
    val pending = ordered.filterNot { it.isDone }
    return pending.firstOrNull { it.isDue }
        ?: pending.filter { it.isOverdue }.minByOrNull { it.closesAt }
        ?: pending.minByOrNull { it.opensAt }
        ?: ordered.maxByOrNull { it.checkIn?.doneAt ?: 0L }
}

private fun fmtRemain(nowMillis: Long, targetEpochMillis: Long): String {
    val diff = (targetEpochMillis - nowMillis).coerceAtLeast(0L)
    val totalMin = diff / 60_000L
    val h = totalMin / 60
    val m = totalMin % 60
    return if (h > 0) "${h}小时${m}分" else "${m}分钟"
}

private fun fmtElapsed(elapsedMillis: Long): String {
    val totalMin = elapsedMillis.coerceAtLeast(0L) / 60_000L
    val h = totalMin / 60
    val m = totalMin % 60
    return if (h > 0) "${h}小时${m}分" else "${m}分钟"
}

/** Each completion earns a quieter pastel, but the surface remains a flat, still card. */
private val DoneMintTones = listOf(
    Color(0xFFD2EFE1), Color(0xFFD0EDDF), Color(0xFFCFEBDC), Color(0xFFCEEBDC), Color(0xFFCBE9DA)
)

private fun doneToneIndex(states: List<SlotDayState>, st: SlotDayState): Int {
    val order = states.filter { it.isDone }.sortedBy { it.checkIn?.doneAt ?: 0L }.map { it.date + "|" + it.slot.id }
    val rank = order.indexOf(st.date + "|" + st.slot.id).coerceAtLeast(0)
    return (2 + rank.coerceAtMost(1)).coerceAtMost(DoneMintTones.lastIndex)
}

private fun stateKey(st: SlotDayState): String = st.date + "|" + st.slot.id

internal data class DisplayDose(val name: String, val dose: String, val note: String = "", val injection: Boolean = false)

private fun plannedDoses(slot: DoseSlot, medicines: List<Medicine>): List<DisplayDose> {
    val byId = medicines.associateBy { it.id }
    return slot.doses.mapNotNull { item ->
        byId[item.medId]?.let { m ->
            DisplayDose(m.name, item.dose.ifBlank { m.dose }.ifBlank { "按医嘱用量" }, m.note, m.kind == MedKind.INJECTION)
        }
    }
}

private fun recordedDoses(rec: CheckIn): List<DisplayDose> =
    rec.recordedMedicines.filter { it.name.isNotBlank() || it.dose.isNotBlank() }.map {
        DisplayDose(it.name.ifBlank { "未填写药物" }, it.dose.ifBlank { "未填写用量" }, "", it.kind == MedKind.INJECTION)
    }

private fun plannedLines(slot: DoseSlot, medicines: List<Medicine>): List<String> =
    plannedDoses(slot, medicines).map { it.name + if (it.dose.isNotBlank()) " · ${it.dose}" else "" }

@Composable
fun HomeScreen() {
    val context = LocalContext.current
    val data by MedRepository.data.collectAsState()
    var tab by remember { mutableStateOf(0) }
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            nowMillis = System.currentTimeMillis()
        }
    }

    var pendingUpdate by remember { mutableStateOf<SelfUpdater.UpdateInfo?>(null) }
    var autoUpdating by remember { mutableStateOf(false) }
    var dlProgress by remember { mutableStateOf<Float?>(null) }
    var dlDetail by remember { mutableStateOf("") }
    val updateScope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        val info = SelfUpdater.fetchLatest(SelfUpdater.currentVersionName(context))
        if (info != null) pendingUpdate = info
    }
    pendingUpdate?.let { info ->
        if (autoUpdating) {
            NewVersionDialog(title = "发现新版本 v${info.versionName}", body = dlDetail.ifBlank { "正在连接下载源…" }, progress = dlProgress, busy = true, onConfirm = {}, onDismiss = null, onDismissRequest = {})
        } else {
            NewVersionDialog(
                title = "发现新版本 v${info.versionName}",
                body = "是否下载并安装更新？下载过程会实时显示进度，完成后弹出系统安装界面，点「安装」即可。",
                progress = null, busy = false,
                onConfirm = {
                    autoUpdating = true; dlProgress = 0f
                    updateScope.launch {
                        val file = SelfUpdater.downloadApk(context, info) { p ->
                            dlProgress = p.percent / 100f
                            val eta = if (p.etaSec > 0) "，约剩 ${p.etaSec} 秒" else ""
                            dlDetail = "已下载 ${p.downloadedMB}/${p.totalMB}MB（${p.percent}%）· ${p.speedMB}MB/s${eta}"
                        }
                        autoUpdating = false; dlProgress = null; pendingUpdate = null
                        if (file == null) return@launch
                        if (!SelfUpdater.hasInstallPermission(context)) SelfUpdater.openInstallPermissionSettings(context) else SelfUpdater.installApk(context, file)
                    }
                },
                onDismiss = { pendingUpdate = null }, onDismissRequest = { pendingUpdate = null }
            )
        }
    }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(HomeSky.PaperTop, HomeSky.PaperBottom)))) {
        // The showcase frame is outside the phone UI; paint the actual app surface to its edges.
        Column(Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it * dir / 8 }) togetherWith (fadeOut(tween(180)) + slideOutHorizontally(tween(220)) { -it * dir / 10 })
                }, label = "tab", modifier = Modifier.weight(1f)
            ) { t ->
                when (t) {
                    0 -> TodayTab(data, nowMillis)
                    1 -> MedicinesTab(data)
                    2 -> HistoryTab(data)
                    else -> SettingsTab(data)
                }
            }
        }
        FloatingBottomNav(tab = tab, onSelect = { tab = it }, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun NewVersionDialog(title: String, body: String, progress: Float?, busy: Boolean, onConfirm: () -> Unit, onDismiss: (() -> Unit)?, onDismissRequest: () -> Unit) {
    AlertDialogCompat(
        title = title, body = body, confirmText = if (busy) "下载中…" else "下载安装", onConfirm = onConfirm,
        dismissText = if (onDismiss != null) "暂不" else null, onDismiss = onDismiss, onDismissRequest = onDismissRequest,
        extraContent = if (progress != null) {
            {
                Box(Modifier.fillMaxWidth().height(10.dp).clip(PillShape).background(Color(0xFFECEAF6))) {
                    Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(10.dp).clip(PillShape).background(Brush.horizontalGradient(listOf(PaperColors.Lavender, PaperColors.Violet))))
                }
            }
        } else null
    )
}

/** Light floating dock, with its active marker moving directly under the selected tab. */
@Composable
private fun FloatingBottomNav(tab: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    data class NavItem(val label: String, val icon: ImageVector)

    val items = listOf(
        NavItem("首页", AppIcons.Home),
        NavItem("药品", AppIcons.Pill),
        NavItem("历史", AppIcons.History),
        NavItem("设置", AppIcons.Settings),
    )
    val activeLabel = Color(0xFF2B1F3A)
    val idleIcon = Color(0xFF98949F)
    val idleLabel = Color(0xFF817D87)
    val dockShape = RoundedCornerShape(20.dp)
    val dockViolet = Color(0xFF8569DB)
    Box(modifier.fillMaxWidth().padding(top = 129.dp).navigationBarsPadding().padding(bottom = 16.dp), contentAlignment = Alignment.TopCenter) {
        Box(
            Modifier.width(286.dp).height(66.dp)
                .shadow(8.dp, dockShape, clip = false, ambientColor = Color(0x214D416B), spotColor = Color(0x1A4D416B))
                .clip(dockShape)
                .background(
                    Brush.verticalGradient(
                        0f to Color(0xD9FFFFFF), .08f to Color(0xE6FFFFFF), .25f to Color(0xB3FFFFFF),
                        .50f to Color(0xA6F8F8FA), .71f to Color(0xB3ECEBF3), .82f to Color(0x99E9E5F5),
                        .92f to Color(0xE6F6F5F7), 1f to Color(0xD9FFFFFF),
                    )
                )
                .border(.75.dp, Color(0xCCFFFFFF), dockShape)
        ) {
            Row(Modifier.fillMaxSize().padding(horizontal = 11.dp), verticalAlignment = Alignment.Top) {
                items.forEachIndexed { i, item ->
                    val selected = tab == i
                    Box(
                        Modifier.weight(1f).fillMaxHeight().semantics { this.selected = selected }
                            .clickable(role = Role.Tab) { onSelect(i) },
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 10.dp)) {
                            Icon(
                                if (selected && i == 0) AppIcons.HomeFill else item.icon, null,
                                tint = if (selected) dockViolet else idleIcon,
                                modifier = Modifier.size(21.dp).then(
                                    if (i == 1) Modifier.graphicsLayer { rotationZ = -38f } else Modifier
                                ),
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                item.label, fontSize = 12.sp, lineHeight = 16.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) activeLabel else idleLabel,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TodayTab(data: AppData, nowMillis: Long) {
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    val clock = Clock.fixed(Instant.ofEpochMilli(nowMillis), zone)
    val today = TimeLogic.today(clock)
    val todayStr = TimeLogic.dateStr(today)
    // Existing 15-day date reel. Its drag, selection, tap, spring and tick implementation is untouched.
    val stripDays = remember(today) { (-7..7).map { today.plusDays(it.toLong()) } }
    var pickedDate by remember(today) { mutableStateOf(today) }
    val reducedMotion = rememberReduceMotion()
    val motionScale = data.motionScale.coerceIn(1f, 1.7f)
    val isToday = pickedDate == today
    val listedTitle = if (isToday) "今日用药" else "${pickedDate.monthValue}月${pickedDate.dayOfMonth}日用药"
    val dateStr = TimeLogic.dateStr(pickedDate)
    val nowMin = TimeLogic.minuteOfDay(clock)

    val dateStates = remember(data, dateStr, nowMillis) {
        TimeLogic.statesOn(data, dateStr, nowMin, clock).sortedBy { it.opensAt }
    }
    // A cross-midnight dose remains on the previous date while it is in its active window.
    val carryStates = if (isToday) {
        val yesterdayStr = TimeLogic.dateStr(today.minusDays(1))
        remember(data, todayStr, nowMillis) {
            TimeLogic.statesOn(data, yesterdayStr, nowMin, clock)
                .filter { it.slot.endsNextDay && it.opensAt <= nowMillis && !it.isDone }
        }
    } else emptyList()
    val states = remember(dateStates, carryStates) { (carryStates + dateStates).sortedBy { it.opensAt } }
    val focusedKey = focusState(states)?.let(::stateKey)

    var collapsed by remember { mutableStateOf(setOf<String>()) }
    val collapsibleKeys = states.filterNot { it.isDue && !it.isDone }.map { stateKey(it) }
    val allCollapsed = collapsibleKeys.isNotEmpty() && collapsibleKeys.all { it in collapsed }
    fun toggleCard(key: String) {
        collapsed = if (key in collapsed) collapsed - key else collapsed + key
    }
    fun toggleAll() {
        collapsed = if (allCollapsed) collapsed - collapsibleKeys.toSet() else collapsed + collapsibleKeys
    }

    var dialogSlot by remember { mutableStateOf<SlotDayState?>(null) }
    var viewPhoto by remember { mutableStateOf<String?>(null) }
    var pendingCancel by remember { mutableStateOf<CheckIn?>(null) }

    fun reportRecorded(record: CheckIn, viaPhoto: Boolean) {
        NotificationHelper.showDoneReceipt(context, record)
        android.widget.Toast.makeText(context, "已记录 · ${record.slotName}" + if (record.late) "（超时补记）" else if (viaPhoto) "（拍照留证）" else "", android.widget.Toast.LENGTH_SHORT).show()
    }
    val photoLauncher = rememberPhotoCheckIn { slot, date, _ ->
        collapsed = collapsed - (date + "|" + slot.id)
        MedRepository.findRecord(context, date, slot.id)?.let { reportRecorded(it, true) }
    }
    fun photoViaLauncher(st: SlotDayState, note: String) = photoLauncher.launch(st.slot, st.date, note)
    fun directNormal(st: SlotDayState, note: String) {
        runCatching { MedRepository.checkIn(context, st.date, st.slot, note = note) }.onSuccess { record ->
            afterChange(context)
            reportRecorded(record, false)
            collapsed = collapsed - stateKey(st)
            dialogSlot = null
        }.onFailure { android.widget.Toast.makeText(context, it.message ?: "记录保存失败，请重试", android.widget.Toast.LENGTH_LONG).show() }
    }

    val doneCount = dateStates.count { it.isDone }
    val totalScheduled = states.size
    val previousCollapsible = remember { mutableStateOf<Int?>(null) }
    val timelineState = rememberLazyListState()
    Column(Modifier.fillMaxSize()) {
        // Title and date stay above the scrolling timeline. All three share the full-width app surface.
        Row(Modifier.fillMaxWidth().padding(start = 36.dp, end = 46.dp, top = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(listedTitle, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = HomeSkin.Title, letterSpacing = (-0.6).sp, lineHeight = 27.sp, maxLines = 1)
            Spacer(Modifier.width(9.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("$doneCount/$totalScheduled", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2B2238), lineHeight = 22.sp)
                Spacer(Modifier.width(4.dp))
                Text("已完成", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF38333E), lineHeight = 18.sp)
            }
        }
        Box(Modifier.padding(top = 1.dp)) {
            DateReelStrip(today, pickedDate, stripDays, data, reducedMotion, motionScale, onPick = { pickedDate = it })
        }
        LazyColumn(
            state = timelineState,
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(start = 13.dp, end = 20.dp, top = 8.dp, bottom = 114.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
                if (states.isEmpty()) {
                    item {
                        Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().homeCard(elevate = 1.dp, top = Color.White, bottom = Color.White).padding(horizontal = 20.dp, vertical = 24.dp)) {
                            Text("这一天还没有用药安排", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = HomeSkin.Title)
                            Spacer(Modifier.height(6.dp))
                            Text("在「药品」页添加时段和药物，到点就会提醒你。", fontSize = 14.sp, color = HomeSkin.Sub, lineHeight = 22.sp)
                        }
                    }
                } else {
                    if (previousCollapsible.value == collapsibleKeys.size) {
                        item {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("用药安排", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = HomeSkin.Title, letterSpacing = .5.sp, modifier = Modifier.weight(1f))
                                Row(Modifier.clip(PillShape).clickable(role = Role.Button, onClick = { toggleAll() }).padding(horizontal = 5.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(if (allCollapsed) "全部展开" else "全部收起", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF27232C))
                                    Spacer(Modifier.width(2.dp))
                                    Box(Modifier.padding(start = 20.dp)) { Icon(if (allCollapsed) AppIcons.ChevronRight else AppIcons.ChevronDown, null, tint = Color(0xFF302D34), modifier = Modifier.size(15.dp)) }
                                }
                            }
                        }
                    }
                    itemsIndexed(states, key = { _, st -> stateKey(st) }) { _, st ->
                        val key = stateKey(st)
                        val active = st.isDue && !st.isDone
                        val expanded = active || key !in collapsed
                        val isFocus = focusedKey == key
                        val isCarry = isToday && st.date != todayStr
                        Row(Modifier.fillMaxWidth().padding(horizontal = 7.dp).height(IntrinsicSize.Max)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxHeight().width(33.dp).padding(top = if (active) 23.dp else if (st.isDone) 23.dp else 11.dp, bottom = 2.dp)) {
                                Text(TimeLogic.fmtMin(st.slot.startMin), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF242027), maxLines = 1, letterSpacing = (-.25).sp)
                                Spacer(Modifier.height(if (active) 17.dp else 12.dp))
                                Box(Modifier.size(3.dp).clip(CircleShape).background(Color(0x24AAA6B5)))
                                Spacer(Modifier.height(2.dp))
                                Box(Modifier.width(1.dp).fillMaxHeight().homeGuide())
                            }
                            Spacer(Modifier.width(5.dp))
                            Box(Modifier.weight(1f)) {
                                val datePrefix = if (isCarry) "昨日 · " else ""
                                when {
                                    st.isDone -> {
                                        val rec = st.checkIn!!
                                        val doses = recordedDoses(rec)
                                        val recordMint = if (doses.size == 1) DoneMintTones.getOrElse(doneToneIndex(states, st)) { DoneMintTones.first() } else DoneMintTones[doneToneIndex(states, st)]
                                        DoneTimelineCard(st, recordMint, isCarry, data.evidenceDays, expanded, doses, plannedRows = plannedDoses(st.slot, data.medicines), onPhoto = { viewPhoto = it }, onToggle = { toggleCard(key) }, onCancel = { pendingCancel = rec })
                                    }
                                    active -> FocusActionCard(st, data, nowMillis, datePrefix, onPhotoAction = { photoLauncher.launch(st.slot, st.date, "") }, onNormalAction = { dialogSlot = st })
                                    st.isOverdue -> if (expanded) MissedDoseCard(st, data, nowMillis, prominent = isFocus, datePrefix, onToggle = { toggleCard(key) }, onRecord = { dialogSlot = st }) else CollapsedSummaryCard(plannedDoses(st.slot, data.medicines), TimeLogic.timeRange(st.slot), TimeToneMissed, StatusTone.Overdue, datePrefix + "待补记", onToggle = { toggleCard(key) })
                                    else -> if (expanded) UpcomingPlanCard(st, data, nowMillis, highlighted = isFocus, datePrefix, onToggle = { toggleCard(key) }) else CollapsedSummaryCard(plannedDoses(st.slot, data.medicines), TimeLogic.timeRange(st.slot), TimeToneUpcoming, StatusTone.Upcoming, datePrefix + "待服用", onToggle = { toggleCard(key) })
                                }
                            }
                        }
                    }
                    if (isToday && totalScheduled > 0 && doneCount == totalScheduled && states.all { it.isDone }) {
                        item { Box(Modifier.fillMaxWidth().padding(start = 64.dp, end = 16.dp)) { CompletedAllCard(totalScheduled) } }
                    }
                }
            }
        }
        SideEffect { previousCollapsible.value = collapsibleKeys.size }

    dialogSlot?.let { st ->
        CheckInConfirmDialog(
            slotName = st.slot.name, retainDays = data.evidenceDays, late = st.isOverdue,
            medicines = plannedLines(st.slot, data.medicines),
            onDone = { kind, _, note -> if (kind == EvidenceKind.NONE) directNormal(st, note) },
            onDismiss = { dialogSlot = null },
            onStartPhoto = { note -> dialogSlot = null; photoViaLauncher(st, note) },
        )
    }

    pendingCancel?.let { rec ->
        AlertDialogCompat(
            title = "取消这条服药记录？",
            body = "会恢复为「${rec.slotName}」未记录的状态，可以稍后重新记录。若这张照片只属于本条记录，也会一并删除。",
            confirmText = "取消记录", danger = true, dismissText = "保留记录",
            onConfirm = {
                runCatching { MedRepository.cancelCheckIn(context, rec.id) }.onSuccess { ok ->
                    afterChange(context)
                    android.widget.Toast.makeText(context, if (ok) "已取消这条记录" else "这条记录已不存在", android.widget.Toast.LENGTH_SHORT).show()
                }.onFailure { android.widget.Toast.makeText(context, it.message ?: "取消失败，请重试", android.widget.Toast.LENGTH_LONG).show() }
                pendingCancel = null
            },
            onDismiss = { pendingCancel = null }, onDismissRequest = { pendingCancel = null },
        )
    }

    viewPhoto?.let { fileName ->
        val bmp = remember(fileName) { runCatching { android.graphics.BitmapFactory.decodeFile(EvidenceStore.file(context, fileName).absolutePath) }.getOrNull() }
        androidx.compose.ui.window.Dialog(onDismissRequest = { viewPhoto = null }) {
            Column(Modifier.fillMaxWidth().homeCard().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("服药记录照片", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = HomeSkin.Title, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                if (bmp != null) Image(bitmap = bmp.asImageBitmap(), contentDescription = "服药记录照片大图", modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)), contentScale = ContentScale.FillWidth)
                else Text("照片已过期删除（仅保留 ${data.evidenceDays} 天）", fontSize = 15.sp, color = HomeSkin.Sub)
                Spacer(Modifier.height(14.dp))
                FilledPillButton("关闭", { viewPhoto = null }, Modifier.fillMaxWidth(), bg = Color(0xFFF4F1FA), fg = HomeSkin.Title, height = 48.dp, fontSize = 17)
            }
        }
    }
}

private data class CollapsedSurface(val bg: Color, val outline: Color, val line: Color)
private val TimeToneActive = CollapsedSurface(Color(0xFFFBE996), Color(0xFFEFE0A3), Color(0xFFF8E39A))
private val TimeToneDone = CollapsedSurface(Color(0xFFF8F6FC), Color(0xFFD4E9DF), Color(0xFFC9E8D7))
private val TimeToneMissed = CollapsedSurface(Color(0xFFF7F3FA), Color(0xFFE6DBEC), Color(0xFFECE4F2))
private val TimeToneUpcoming = CollapsedSurface(Color(0xFFF3EFF7), Color(0xFFE7DFED), Color(0xFFECE7F2))

/** Compact rows serve both collapse and completed states without introducing a second visual language. */
@Composable
private fun CollapsedSummaryCard(
    doses: List<DisplayDose>,
    time: String,
    tone: CollapsedSurface,
    status: StatusTone,
    statusText: String,
    onToggle: () -> Unit,
) {
    val surface = tone.bg
    val edge = tone.outline
    Column(Modifier.fillMaxWidth().homeCard(bg = surface, outline = edge, elevate = 1.dp).padding(start = 15.dp, end = 11.dp, top = 10.dp, bottom = 13.dp)) {
        SlotHeadbar("", statusText, status, "", expanded = false, onToggle = onToggle)
        Text(doses.joinToString("、") { it.name }.ifBlank { "未选择药品" }, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = HomeSkin.Title, lineHeight = 23.sp)
        Spacer(Modifier.height(3.dp))
        Text(time, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = HomeSkin.Sub, lineHeight = 18.sp)
    }
}

/** One calm primary action. The dark pill is the only high-emphasis control in the timeline. */
@Composable
private fun PrimaryTimelineAction(text: String, leading: ImageVector?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(47.dp).clip(PillShape).background(Color(0xFF262238)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 17.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (leading != null) {
            Icon(leading, null, tint = Color.White, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
    }
}

/** Current dose: butter-yellow, with an ink primary action and an outlined secondary action. */
@Composable
private fun FocusActionCard(st: SlotDayState, data: AppData, nowMillis: Long, datePrefix: String, onPhotoAction: () -> Unit, onNormalAction: () -> Unit) {
    val rows = plannedDoses(st.slot, data.medicines)
    // The compact specimen layout is for one medicine with no optional note. Multi-med plans and notes
    // always keep their full rows, so no prescribed dose or note is ever collapsed into a summary.
    val single = rows.size == 1 && st.slot.doses.size == 1
    Column(Modifier.fillMaxWidth().homeTint(HomeSky.ActiveTop, HomeSky.ActiveBottom, elevate = 4.dp).padding(start = 14.dp, end = 14.dp, top = 9.dp, bottom = 7.dp)) {
        Row(Modifier.widthIn(max = 230.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${TimeLogic.fmtMin(st.slot.startMin)} · ${datePrefix}当前记录", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = HomeSky.ActiveSub, lineHeight = 17.sp)
        }
        Row(Modifier.widthIn(max = 230.dp).padding(top = 1.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("现在该吃药了 · 还剩${fmtRemain(nowMillis, st.closesAt)}", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = HomeSky.ActiveSub, lineHeight = 16.sp)
        }
        if (single) {
            val only = rows[0]
            Row(Modifier.fillMaxWidth().padding(top = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(only.name.ifBlank { st.slot.name }, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = HomeSky.ActiveInk, lineHeight = 24.sp)
                    Text(only.dose + " · " + st.slot.name, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = HomeSky.ActiveSub, lineHeight = 18.sp, modifier = Modifier.padding(top = 1.dp))
                }
                PastelCapsuleBadge(Modifier.offset(x = (15 * .62f).dp).size(width = 70.dp, height = 66.dp))
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(st.slot.name, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = HomeSky.ActiveInk, lineHeight = 26.sp)
                    HomeDoseList(rows, expanded = true, onToggle = {}, modifier = Modifier.fillMaxWidth().padding(top = 2.dp), tint = HomeSky.ActiveSub)
                }
                PastelCapsuleBadge(Modifier.size(width = 86.dp, height = 76.dp).offset(x = 7.dp))
            }
        }
        HomeActionTiles(
            // At 360dp wide the hint is slightly shorter than the full copy; the title remains explicit.
            "拍照记录", "可选 · 留存照片核对", AppIcons.CameraFill, Color(0xFF7353A1), Color(0xFFF8F1D8),
            "普通记录", "仅记录时间", AppIcons.Check, HomeSkin.Violet, onPhotoAction, onNormalAction,
            modifier = Modifier.padding(top = 2.dp, start = 3.dp),
        )
    }
}

/** A tiny, fully opaque pastel capsule on the active card. One dark capsule and one hairline capsule show which action is primary. */
@Composable
private fun PastelCapsuleBadge(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = minOf(size.height, size.width)
        val u = w / 47f
        // One small butter-gold and ivory capsule, tilted gently. It is decoration only, with no click handling.
        rotate(-27f, pivot = Offset(23.5f * u, 21.5f * u)) {
            drawRoundRect(
                brush = Brush.linearGradient(listOf(Color(0xFFFFED8A), Color(0xFFFAD05A)), start = Offset(28 * u, 10 * u), end = Offset(37 * u, 31 * u)),
                topLeft = Offset(5 * u, 13 * u), size = Size(38 * u, 16 * u), cornerRadius = CornerRadius(8 * u, 8 * u),
            )
            clipRect(left = 1 * u, top = 9 * u, right = 24.5f * u, bottom = 33 * u) {
                drawRoundRect(
                    brush = Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF1EADD)), start = Offset(10 * u, 13 * u), end = Offset(18 * u, 29 * u)),
                    topLeft = Offset(5 * u, 13 * u), size = Size(38 * u, 16 * u), cornerRadius = CornerRadius(8 * u, 8 * u),
                )
            }
            drawRoundRect(color = Color(0x66FFFFFF), topLeft = Offset(10 * u, 15.3f * u), size = Size(23 * u, 2.2f * u), cornerRadius = CornerRadius(1.1f * u, 1.1f * u))
        }
    }
}

/** Overdue plans use a warm, flat surface and a single action. */
@Composable
private fun MissedDoseCard(st: SlotDayState, data: AppData, nowMillis: Long, prominent: Boolean, datePrefix: String, onToggle: () -> Unit, onRecord: () -> Unit) {
    val rows = plannedDoses(st.slot, data.medicines)
    Column(Modifier.fillMaxWidth().homeTint(if (prominent) Color(0xFFFADCCF) else Color(0xFFF8E4DA), Color(0xFFF7E0D7), elevate = if (prominent) 2.dp else 1.dp).padding(start = 15.dp, end = 13.dp, top = 10.dp, bottom = 10.dp)) {
        SlotHeadbar(datePrefix, "需要服药 · 尚未记录", StatusTone.Overdue, "", expanded = true, onToggle = onToggle, modifier = Modifier.heightIn(min = 34.dp))
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(st.slot.name, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = HomeSky.ActiveInk, lineHeight = 25.sp, modifier = Modifier.weight(1f))
            Box(Modifier.height(38.dp).widthIn(min = 108.dp).clip(PillShape).background(Color(0xFF202631)).clickable(role = Role.Button, onClick = onRecord).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Plus, null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("补记服用", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
        if (rows.size == 1 && rows[0].note.isBlank()) {
            val only = rows[0]
            Text(only.dose + " · 请按时补记并核对药量", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = HomeSky.ActiveSub, lineHeight = 20.sp, modifier = Modifier.padding(top = 1.dp))
        } else {
            HomeDoseList(rows, expanded = true, onToggle = onToggle, modifier = Modifier.fillMaxWidth().padding(top = 2.dp), tint = HomeSky.ActiveSub)
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            HomeMetaInset(TimeLogic.timeRange(st.slot), Color(0x66FFFFFF), HomeSky.ActiveSub)
            HomeMetaInset("超过${fmtElapsed(nowMillis - st.closesAt)}", Color(0x33B78973), Color(0xFF7B4D3C))
        }
    }
}

/** Planned dose, shown in a compact neutral card before its start time. */
@Composable
private fun UpcomingPlanCard(st: SlotDayState, data: AppData, nowMillis: Long, highlighted: Boolean, datePrefix: String, onToggle: () -> Unit) {
    val rows = plannedDoses(st.slot, data.medicines)
    val single = rows.size == 1 && st.slot.doses.size == 1
    // Upcoming cards stay compact for an ordinary one-drug plan without a personal note. A multi-drug
    // plan or any note keeps the complete list and is allowed to grow naturally.
    val highlight = if (highlighted && st.isToday) "下一时段 · 还有${fmtRemain(nowMillis, st.opensAt)}" else if (highlighted) "下一时段 · 待到点" else if (st.isToday) "还有${fmtRemain(nowMillis, st.opensAt)}" else "待服用"
    val longTitle = single && (rows[0].name + rows[0].dose).length > 9
    val compact = single && rows[0].note.isBlank() && !highlight.startsWith("下一时段")
    Column(Modifier.fillMaxWidth().homeTint(HomeSky.PendingTop, HomeSky.PendingBottom, elevate = 2.dp).padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = if (longTitle) 6.dp else 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.clip(PillShape).background(Color(0xFFE0DEE5)).padding(horizontal = 9.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(datePrefix + TimeLogic.fmtMin(st.slot.startMin), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF47434D), lineHeight = 16.sp)
            }
            if (!compact) {
                Spacer(Modifier.width(7.dp))
                Text(if (highlighted) "下一时段 · 待到点" else "待服用", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color(0xFF67626C), lineHeight = 16.sp)
            }
            Spacer(Modifier.weight(1f))
            Box(Modifier.padding(start = 2.dp).height(24.dp).clip(PillShape).clickable(role = Role.Button, onClickLabel = "收起待服用时段", onClick = onToggle).padding(horizontal = 3.dp), contentAlignment = Alignment.Center) {
                Icon(AppIcons.ChevronDown, "收起待服用时段", tint = Color(0xFF605C66), modifier = Modifier.size(15.dp))
            }
        }
        if (compact) {
            val only = rows[0]
            Row(Modifier.fillMaxWidth().padding(top = 3.dp, end = 4.dp), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(only.name.ifBlank { "未选择药品" }, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color(0xFF26242A), lineHeight = 24.sp, maxLines = 1)
                        if (only.dose.isNotBlank()) {
                            Spacer(Modifier.width(4.dp))
                            Text(only.dose, fontSize = if (longTitle) 10.sp else 11.sp, fontWeight = FontWeight.Medium, color = Color(0xFF514B57), lineHeight = 15.sp, modifier = Modifier.clip(PillShape).background(Color(0x4DFFFFFF)).padding(horizontal = 3.dp, vertical = 1.dp))
                        }
                    }
                    if (!longTitle) Text(st.slot.name, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color(0xFF514B57), lineHeight = 17.sp)
                    Text(highlight, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color(0xFF625E68), lineHeight = 17.sp)
                }
            }
        } else {
            Text(st.slot.name, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color(0xFF26242A), lineHeight = 24.sp, modifier = Modifier.padding(top = 3.dp))
            if (single) {
                val only = rows[0]
                Text(only.dose, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF302C34), lineHeight = 20.sp, modifier = Modifier.padding(start = 2.dp, top = 1.dp))
                if (only.note.isNotBlank()) Text("备注：${only.note}", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF514B57), lineHeight = 18.sp, modifier = Modifier.fillMaxWidth().padding(start = 2.dp, top = 1.dp))
            } else {
                HomeDoseList(rows, expanded = true, onToggle = onToggle, modifier = Modifier.fillMaxWidth().padding(top = 2.dp), tint = Color(0xFF4D4852))
            }
        }
    }
}

/** Recorded dose: soft mint and a check stamp; the cancellation remains a quiet text action. */
@Composable
private fun DoneTimelineCard(
    st: SlotDayState,
    mint: Color,
    isCarry: Boolean,
    evidenceDays: Int,
    expanded: Boolean,
    rows: List<DisplayDose>,
    plannedRows: List<DisplayDose> = emptyList(),
    onPhoto: (String) -> Unit,
    onToggle: () -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val rec = st.checkIn ?: return
    val actualTime = TimeLogic.fmtDoneTime(rec)
    val hasPhoto = rec.evidenceKind == EvidenceKind.PHOTO.name && rec.evidenceFile.isNotBlank()
    val bmp = if (hasPhoto) remember(rec.evidenceFile) { runCatching { android.graphics.BitmapFactory.decodeFile(EvidenceStore.file(context, rec.evidenceFile).absolutePath) }.getOrNull() } else null
    // A recorded dose still has its full expanded view when a note or photo is kept; the ordinary
    // single-dose card uses a compact title. Multi-drug records always list every actual snapshot row.
    val single = rows.size == 1 && st.slot.doses.size == 1
    Column(Modifier.fillMaxWidth().homeTint(mint, Color(0xFFC6E8D6), elevate = 1.dp).padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = if (expanded) 1.dp else 9.dp)) {
        if (!expanded) {
            CollapsedDoneHeader(rows, actualTime, onToggle)
            return@Column
        }
        Row(Modifier.fillMaxWidth().padding(end = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            HomeRecordStamp(AppIcons.Check, actualTime + if (rec.late) " · 补记" else "", carry = isCarry)
            Spacer(Modifier.weight(1f))
            Row(Modifier.height(32.dp).clip(PillShape).clickable(role = Role.Button, onClickLabel = "收起已服用时段", onClick = onToggle).padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("收起", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF314F43))
                Icon(AppIcons.ChevronDown, null, tint = HomeSky.MintInk, modifier = Modifier.size(15.dp))
            }
        }
        if (single) {
            // One recorded medicine reads as the heading itself; the slot and exact time stay on the stamp.
            val only = rows[0]
            Row(Modifier.fillMaxWidth().padding(top = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(only.name, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = HomeSkin.Title, lineHeight = 23.sp)
                    if (only.dose.isNotBlank()) Text(only.dose + " · " + rec.slotName, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF2D3437), lineHeight = 18.sp, modifier = Modifier.padding(top = 1.dp))
                    if (rec.note.isNotBlank()) Text("备注：${rec.note}", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF204E3D), lineHeight = 17.sp, modifier = Modifier.padding(top = 4.dp))
                }
                MintDosePortrait(size = 84.dp, alpha = .62f, modifier = Modifier.padding(top = 2.dp))
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(rec.slotName, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = HomeSkin.Title, lineHeight = 27.sp, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(3.dp))
                MintDosePortrait(size = 68.dp, alpha = .68f, modifier = Modifier.padding(top = 1.dp, bottom = 1.dp))
            }
            HomeDoseList(rows, expanded = true, onToggle = onToggle, modifier = Modifier.fillMaxWidth().padding(top = 2.dp), tint = Color(0xFF30453D))
        }
        if (!single && rec.note.isNotBlank()) Text("备注：${rec.note}", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF204E3D), lineHeight = 17.sp, modifier = Modifier.fillMaxWidth().padding(top = 4.dp, end = 3.dp))
        if (hasPhoto) {
            Spacer(Modifier.height(5.dp))
            if (bmp != null) {
                Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable { onPhoto(rec.evidenceFile) }.padding(end = 10.dp).semantics { contentDescription = "服药记录照片，点击查看大图" }, verticalAlignment = Alignment.CenterVertically) {
                    Image(bitmap = bmp.asImageBitmap(), contentDescription = "服药记录照片", modifier = Modifier.size(52.dp).clip(RoundedCornerShape(11.dp)), contentScale = ContentScale.Crop)
                    Spacer(Modifier.width(9.dp))
                    Text("查看服药记录照片", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF204E3D))
                }
            } else Text("照片已随保留期清理（仅保留 $evidenceDays 天）", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF204E3D))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(TimeLogic.timeRange(st.slot), fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color(0xFF496257), lineHeight = 22.sp)
            Spacer(Modifier.weight(1f))
            // A 44dp touch target with the label visually inset from its hit area.
            Box(Modifier.height(40.dp).clip(PillShape).clickable(role = Role.Button, onClickLabel = "取消这条服药记录", onClick = onCancel).semantics { contentDescription = "取消这条服药记录" }.padding(horizontal = 6.dp, vertical = 10.dp)) {
                Text("取消记录", color = Color(0xFF262429), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, lineHeight = 17.sp)
            }
        }
    }
}

@Composable
private fun CollapsedDoneHeader(rows: List<DisplayDose>, actualTime: String, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        HomeRecordStamp(AppIcons.Check, "已服用 · $actualTime", Modifier.weight(1f))
        Box(Modifier.clip(PillShape).clickable(role = Role.Button, onClickLabel = "展开时段", onClick = onToggle).padding(horizontal = 9.dp, vertical = 8.dp)) {
            Icon(AppIcons.ChevronDown, "展开时段", tint = HomeSky.MintInk, modifier = Modifier.size(18.dp))
        }
    }
    Text(rows.joinToString("、") { it.name }.ifBlank { "未选择药品" }, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = HomeSkin.Title, lineHeight = 23.sp, modifier = Modifier.padding(start = 3.dp))
    Text(actualTime, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = HomeSky.MintInk, modifier = Modifier.padding(start = 3.dp))
}

@Composable
private fun CompletedAllCard(total: Int) {
    Row(Modifier.fillMaxWidth().clip(HomeCardShape).background(Color(0xFFCEEBDD)).border(.75.dp, Color(0x66FFFFFF), HomeCardShape).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(Color(0xFF218E50)), contentAlignment = Alignment.Center) { Icon(AppIcons.Check, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
        Spacer(Modifier.width(9.dp))
        Text("今天的 $total 次用药都记好了，好好休息", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF234A3D))
    }
}
