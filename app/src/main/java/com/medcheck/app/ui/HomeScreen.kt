package com.medcheck.app.ui

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import kotlin.math.abs
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medcheck.app.data.AppData
import com.medcheck.app.data.CalendarLogic
import com.medcheck.app.data.CheckIn
import com.medcheck.app.data.DayMark
import com.medcheck.app.data.DoseSlot
import com.medcheck.app.data.EvidenceKind
import com.medcheck.app.data.MedKind
import com.medcheck.app.data.MedRepository
import com.medcheck.app.data.Medicine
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

/** 焦点：正在服用的时段 > 最早的超时未服时段 > 最近待服时段 > 当天最后一条已完成。 */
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

/** 已完成薄荷绿的 5 档：0 最浅 … 4 最深。 */
private val DoneMintTones = listOf(
    Color(0xFFDBF5E8), Color(0xFFC6EFDC), Color(0xFFB3E9CF), Color(0xFFA1E2C1), Color(0xFF8FDAB5)
)

private fun doneToneIndex(states: List<SlotDayState>, st: SlotDayState): Int {
    val order = states.filter { it.isDone }.sortedBy { it.checkIn?.doneAt ?: 0L }.map { it.date + "|" + it.slot.id }
    val total = order.size
    val rank = order.indexOf(st.date + "|" + st.slot.id).coerceAtLeast(0)
    return if (total <= 1) 4 else (rank.toFloat() * 4f / (total - 1)).roundToInt()
}

private fun stateKey(st: SlotDayState): String = st.date + "|" + st.slot.id

/** 当前计划：每种药和它在这个时段的用量，允许同药库药在不同时段使用不同用量。 */
private data class DisplayDose(val name: String, val dose: String, val note: String = "", val injection: Boolean = false)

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
        DisplayDose(it.name.ifBlank { "未填写药名" }, it.dose.ifBlank { "未填写用量" }, "", it.kind == MedKind.INJECTION)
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

    // 启动时静默检查新版本（发现新版才弹窗）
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

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFF0EEFA), Color(0xFFF7F6FC), Color(0xFFF1EFFA), Color(0xFFEAE8FA))))) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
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

@Composable
private fun FloatingBottomNav(tab: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    data class NavItem(val label: String, val idle: ImageVector, val active: ImageVector)
    val items = listOf(NavItem("今天", AppIcons.Calendar, AppIcons.HomeFill), NavItem("药品", AppIcons.BagOutline, AppIcons.BagFill), NavItem("历史", AppIcons.History, AppIcons.HistoryFill), NavItem("设置", AppIcons.Settings, AppIcons.SettingsFill))
    Box(modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth().height(74.dp).shadow(18.dp, PillShape, clip = false, ambientColor = Color(0x1F1E2230), spotColor = Color(0x1F1E2230)).clip(PillShape).background(Color(0xFFFDFCFF)).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            items.forEachIndexed { i, item ->
                val selected = tab == i
                Box(Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Tab) { onSelect(i) }, contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Box(Modifier.width(64.dp).height(40.dp).clip(PillShape).background(if (selected) Color(0xFFE9E3FA) else Color.Transparent), contentAlignment = Alignment.Center) {
                            Icon(if (selected) item.active else item.idle, contentDescription = item.label, tint = if (selected) Color(0xFF6F4EDB) else Color(0xFFA4A7B8), modifier = Modifier.size(26.dp))
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(item.label, fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = if (selected) Color(0xFF2E2358) else Color(0xFF8E91A6))
                    }
                }
            }
        }
    }
}

// ===================== 今天：7 天日期条 + 时间流 + 可收起粉彩卡片 =====================

@Composable
private fun TodayTab(data: AppData, nowMillis: Long) {
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    val clock = Clock.fixed(Instant.ofEpochMilli(nowMillis), zone)
    val today = TimeLogic.today(clock)
    val todayStr = TimeLogic.dateStr(today)
    // 15 天日期滚轮：今天居中，往前可翻 7 天。默认今天；滚动松手后才切换右侧对应日期的内容。
    val stripDays = remember(today) { (-7..7).map { today.plusDays(it.toLong()) } }
    var pickedDate by remember(today) { mutableStateOf(today) }
    val reducedMotion = rememberReduceMotion()
    val tactile = rememberTactileEnabled()
    val view = LocalView.current
    val motionScale = data.motionScale.coerceIn(1f, 1.7f)
    val isToday = pickedDate == today
    val dateStr = TimeLogic.dateStr(pickedDate)

    val dateStates = remember(data, dateStr, nowMillis) {
        TimeLogic.statesOn(data, dateStr, TimeLogic.minuteOfDay(clock), clock).sortedBy { it.opensAt }
    }
    // 跨午夜时段归属于开始日期。次日打开首页时，昨夜尚未记录的跨天时段继续留在今天：到点后是“正在服用”，
    // 超过结束时间仍是可补记的逾期卡，直到次日结束才交给日期条里的昨天，不会在凌晨突然消失。
    val carryStates = if (isToday) {
        val yesterdayStr = TimeLogic.dateStr(today.minusDays(1))
        remember(data, todayStr, nowMillis) {
            TimeLogic.statesOn(data, yesterdayStr, TimeLogic.minuteOfDay(clock), clock)
                .filter { it.slot.endsNextDay && it.opensAt <= nowMillis && !it.isDone }
        }
    } else emptyList()
    val states = remember(dateStates, carryStates, nowMillis) { (carryStates + dateStates).sortedBy { it.opensAt } }
    val focusedKey = focusState(states)?.let(::stateKey)
    val weekNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    // 默认全部展开。按归属日期+时段记录哪些卡片已收起；正在服用的卡片（due）不可收起，即时显示完整详情与操作。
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

    fun photoViaLauncher(st: SlotDayState, note: String) {
        photoLauncher.launch(st.slot, st.date, note)
    }

    fun directNormal(st: SlotDayState, note: String) {
        runCatching { MedRepository.checkIn(context, st.date, st.slot, note = note) }.onSuccess { record ->
            afterChange(context)
            reportRecorded(record, false)
            collapsed = collapsed - stateKey(st)
            dialogSlot = null
        }.onFailure { android.widget.Toast.makeText(context, it.message ?: "记录保存失败，请重试", android.widget.Toast.LENGTH_LONG).show() }
    }

    val countDone = dateStates.count { it.isDone }
    val totalToday = dateStates.size

    val timelineState = rememberLazyListState()
    val depth = rememberWheelDepth(timelineState)
    // Each time a new card crosses the middle of the wheel, give one fine tick like the date reel.
    LaunchedEffect(timelineState, tactile, data.motionSwitches, reducedMotion) {
        var previous = -1
        snapshotFlow {
            val layout = timelineState.layoutInfo
            val center = (layout.viewportStartOffset + layout.viewportEndOffset) / 2f
            val nearest = layout.visibleItemsInfo.filter { it.size > 120 }.minByOrNull { abs(it.offset + it.size / 2f - center) }?.index ?: previous
            timelineState.isScrollInProgress to nearest
        }.distinctUntilChanged().collect { (scrolling, nearest) ->
            if (scrolling && data.motionSwitches && !reducedMotion && previous >= 0 && nearest != previous) tactileTick(view, tactile)
            previous = nearest
        }
    }
    LazyColumn(
        state = timelineState,
        modifier = Modifier.fillMaxSize().timelineLens(timelineState, !reducedMotion),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 148.dp),
        verticalArrangement = Arrangement.spacedBy(15.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (isToday) "今日用药" else "${pickedDate.monthValue}月${pickedDate.dayOfMonth}日用药",
                    fontSize = 30.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink,
                    modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (dateStates.isNotEmpty()) {
                    val finished = countDone == totalToday
                    Row(Modifier.clip(PillShape).background(Color(0xFFECEBF3)).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("$countDone/$totalToday", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = if (finished) PaperColors.Pine else Color(0xFF2F8F6B))
                        Spacer(Modifier.width(5.dp))
                        Text("已完成", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color(0xFF5E6274))
                    }
                }
            }
        }

        // Horizontal date reel: drag to follow the finger, release to spring to a stop, or tap an adjacent tile.
        item { DateReelStrip(today, pickedDate, stripDays, data, reducedMotion, motionScale, onPick = { pickedDate = it }) }

        if (states.isEmpty()) {
            item {
                Column(Modifier.fillMaxWidth().softCard(shape = RoundedCornerShape(26.dp), color = Color(0xFFFCFBFE), elevation = 10.dp).padding(horizontal = 24.dp, vertical = 28.dp)) {
                    Text("这一天还没有用药安排", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
                    Spacer(Modifier.height(6.dp))
                    Text("去「药品」页添加时段、选择药品和用量，到点药记会提醒你。", fontSize = 15.sp, color = PaperColors.Sub, lineHeight = 22.sp)
                }
            }
        } else {
            if (collapsibleKeys.isNotEmpty()) {
                item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("用药安排", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PaperColors.Sub)
                        Spacer(Modifier.weight(1f))
                        Row(
                            Modifier.clip(PillShape).clickable(role = Role.Button, onClick = { toggleAll() }).padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (allCollapsed) "全部展开" else "全部收起", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = PaperColors.VioletDeep)
                            Spacer(Modifier.width(3.dp))
                            Icon(AppIcons.ChevronDown, null, tint = PaperColors.VioletDeep, modifier = Modifier.size(18.dp).rotate(if (allCollapsed) 180f else 0f))
                        }
                    }
                }
            }
            itemsIndexed(states, key = { _, s -> stateKey(s) }) { i, st ->
                val key = stateKey(st)
                var lift by remember(key) { mutableStateOf(false) }
                val depthModifier = Modifier.fillMaxWidth().lens(timelineState, i, depth, data.motionSwitches && !reducedMotion, motionScale, { lift }).graphicsLayer {
                    val focusDepth = (1f - abs((1 - (i - timelineState.firstVisibleItemIndex)) * .13f)).coerceIn(.9f, 1f)
                    val pressedScale = if (lift) .989f else 1f
                    scaleX = pressedScale * if (data.motionSwitches && !reducedMotion) focusDepth else 1f
                    scaleY = pressedScale * if (data.motionSwitches && !reducedMotion) focusDepth else 1f
                    translationY = if (lift) 2f * density else 0f
                }.pointerInput(key, st.isDue) { if (st.isDue) awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    try { lift = true; while (true) { val ev = awaitPointerEvent(); if (ev.changes.none { it.id == down.id && it.pressed }) break } } finally { lift = false }
                } }
                val active = st.isDue && !st.isDone
                val expanded = active || key !in collapsed
                val isFocus = focusedKey == key
                val isCarry = isToday && st.date != todayStr
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    // 左：开始时间 + 状态节点 + 竖线
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(52.dp).padding(top = 10.dp, bottom = 10.dp)) {
                        Text(TimeLogic.fmtMin(st.slot.startMin), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (st.isDone || st.isDue) PaperColors.Ink else Color(0xFF4F5366), maxLines = 1)
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.size(9.dp).clip(CircleShape).background(when { st.isDone -> Color(0xFFC7C3D9); st.isOverdue -> Color(0xFFE8735A); st.isDue -> Color(0xFF6A4CE8); else -> Color(0xFFD4D3E2) }))
                        Spacer(Modifier.height(4.dp))
                        Box(Modifier.width(2.dp).fillMaxHeight().background(if (i == states.lastIndex) Color.Transparent else Color(0xFFE2E0EE)))
                    }
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.weight(1f)) {
                        val onToggle = { toggleCard(key) }
                        val datePrefix = if (isCarry) "昨日 · " else ""
                        // The timeline object is the same reel, including the expansion and depth transforms.
                        androidx.compose.animation.AnimatedContent(
                            targetState = expanded, transitionSpec = { fadeIn(tween(165)) togetherWith fadeOut(tween(115)) },
                            label = "card height", modifier = depthModifier
                        ) { showFull ->
                        when {
                            st.isDone -> {
                                if (showFull) DoneTimelineCard(st, DoneMintTones[doneToneIndex(states, st)], isCarry, data.evidenceDays, onPhoto = { viewPhoto = it }, onToggle = onToggle, onCancel = { pendingCancel = st.checkIn }) else CollapsedSummaryCard(
                                    names = recordedDoses(st.checkIn!!).joinToString("、") { it.name }.ifBlank { "未选择药品" },
                                    time = "已服用 " + TimeLogic.fmtDoneTime(st.checkIn!!) + if (st.checkIn!!.late) " · 超时补记" else "",
                                    bg = DoneMintTones[doneToneIndex(states, st)], onToggle = onToggle
                                )
                            }
                            active -> FocusActionCard(st, data, nowMillis, datePrefix = datePrefix, onPhotoAction = { photoViaLauncher(st, "") }, onNormalAction = { dialogSlot = st })
                            st.isOverdue -> {
                                if (showFull) MissedDoseCard(st, data, nowMillis, prominent = isFocus, datePrefix = datePrefix, onToggle = onToggle, onRecord = { dialogSlot = st }) else CollapsedSummaryCard(
                                    names = plannedDoses(st.slot, data.medicines).joinToString("、") { it.name }.ifBlank { "未选择药品" },
                                    time = TimeLogic.timeRange(st.slot), bg = if (isFocus) Color(0xFFFFD9CC) else Color(0xFFFFE7DD), onToggle = onToggle
                                )
                            }
                            else -> {
                                if (showFull) UpcomingPlanCard(st, data, nowMillis, highlighted = isFocus, datePrefix = datePrefix, onToggle = onToggle) else CollapsedSummaryCard(
                                    names = plannedDoses(st.slot, data.medicines).joinToString("、") { it.name }.ifBlank { "未选择药品" },
                                    time = TimeLogic.timeRange(st.slot), bg = if (isFocus) Color(0xFFE9E4FB) else Color(0xFFF0EFF6), onToggle = onToggle
                                )
                            }
                        }
                        }
                    }
                }
            }
            if (isToday && totalToday > 0 && countDone == totalToday && states.all { it.isDone }) {
                item { CompletedAllCard(totalToday) }
            }
        }
        item { Spacer(Modifier.height(6.dp)) }
    }

    // 确认服用/补记：展示本次完整药单和各自用量，只有用户点确认或拍照保存才写入。
    dialogSlot?.let { st ->
        CheckInConfirmDialog(
            slotName = st.slot.name, retainDays = data.evidenceDays, late = st.isOverdue,
            medicines = plannedLines(st.slot, data.medicines),
            onDone = { kind, _, note -> if (kind == EvidenceKind.NONE) directNormal(st, note) },
            onDismiss = { dialogSlot = null },
            onStartPhoto = { note -> dialogSlot = null; photoViaLauncher(st, note) }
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
            onDismiss = { pendingCancel = null }, onDismissRequest = { pendingCancel = null }
        )
    }

    viewPhoto?.let { fileName ->
        val bmp = remember(fileName) { runCatching { android.graphics.BitmapFactory.decodeFile(EvidenceStore.file(context, fileName).absolutePath) }.getOrNull() }
        androidx.compose.ui.window.Dialog(onDismissRequest = { viewPhoto = null }) {
            Column(Modifier.fillMaxWidth().softCard(shape = RoundedCornerShape(28.dp), color = Color(0xFFFDFCFF), elevation = 16.dp).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("服药记录照片", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                if (bmp != null) Image(bitmap = bmp.asImageBitmap(), contentDescription = "服药记录照片大图", modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)), contentScale = ContentScale.FillWidth)
                else Text("照片已过期删除（仅保留 ${data.evidenceDays} 天）", fontSize = 15.sp, color = PaperColors.Sub)
                Spacer(Modifier.height(14.dp))
                FilledPillButton("关闭", { viewPhoto = null }, Modifier.fillMaxWidth(), bg = Color(0xFFF4F3F9), fg = PaperColors.Ink, height = 48.dp, fontSize = 17)
            }
        }
    }
}

/** 小号“展开 / 收起”文字按钮，44dp 高度方便点击；不抢卡片内容的重点。 */
@Composable
private fun CollapseToggle(expanded: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, tint: Color = PaperColors.Sub) {
    Row(
        modifier = modifier.clip(PillShape).clickable(role = Role.Button, onClick = onToggle).padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(if (expanded) "收起" else "展开", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = tint)
        Spacer(Modifier.width(2.dp))
        Icon(AppIcons.ChevronDown, null, tint = tint, modifier = Modifier.size(18.dp).rotate(if (expanded) 180f else 0f))
    }
}

/** 收起状态只保留药名和时间（浅背景暗示状态），不显示剂量、备注、照片或任何记录按钮。 */
@Composable
private fun CollapsedSummaryCard(names: String, time: String, bg: Color, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().softCard(shape = RoundedCornerShape(26.dp), color = bg, elevation = 6.dp).padding(start = 18.dp, end = 10.dp, top = 13.dp, bottom = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(names, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink, lineHeight = 26.sp)
            Spacer(Modifier.height(3.dp))
            Text(time, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = PaperColors.Sub)
        }
        Spacer(Modifier.width(6.dp))
        CollapseToggle(expanded = false, onToggle = onToggle, tint = PaperColors.Ink.copy(alpha = 0.72f))
    }
}

/** 每种药独占一行；不截断药名或用量，卡片高度随药数与换行自然增长。 */
@Composable
private fun DoseRows(rows: List<DisplayDose>, nameColor: Color = PaperColors.Ink, doseColor: Color = Color(0xFF484E60), noteColor: Color = Color(0xFF5B6670)) {
    if (rows.isEmpty()) {
        Text("未选择药品", fontSize = 18.sp, fontWeight = FontWeight.Medium, color = doseColor)
        return
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Box(Modifier.padding(top = 8.dp).size(6.dp).clip(CircleShape).background(if (row.injection) Color(0xFF6A4CE8) else Color(0xFF2F8F6B)))
                Spacer(Modifier.width(9.dp))
                Text(row.name, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = nameColor, lineHeight = 25.sp, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(10.dp))
                Text(row.dose, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = doseColor, lineHeight = 24.sp, textAlign = TextAlign.End, modifier = Modifier.widthIn(max = 136.dp))
            }
        }
        val notes = rows.filter { it.note.isNotBlank() }.map { "${it.name}：${it.note}" }
        if (notes.isNotEmpty()) {
            Spacer(Modifier.height(2.dp))
            Text(notes.joinToString("；"), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = noteColor, lineHeight = 19.sp)
        }
    }
}

/** 正在服用的重点卡：柠檬黄大圆角；两条全宽等高的胶囊按钮上下排列，窄屏也不会挤压或缩成细条。 */
@Composable
private fun FocusActionCard(st: SlotDayState, data: AppData, nowMillis: Long, datePrefix: String, onPhotoAction: () -> Unit, onNormalAction: () -> Unit) {
    val rows = plannedDoses(st.slot, data.medicines)
    val isInjection = rows.any { it.injection }
    Box(
        Modifier.softCard(shape = RoundedCornerShape(28.dp), color = Color.Transparent, elevation = 18.dp)
            .background(Brush.verticalGradient(listOf(Color(0xFFFFEE9E), Color(0xFFFFE47C))))
            .border(1.dp, Color(0xA6FFFFFF), RoundedCornerShape(28.dp))
            .padding(start = 18.dp, end = 16.dp, top = 16.dp, bottom = 18.dp)
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Row(Modifier.padding(top = 4.dp).clip(PillShape).background(Color(0xFFFCE18B)).padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Sun, null, tint = Color(0xFF3B2C05), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(datePrefix + "正在服用", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFF3B2C05))
                }
                Spacer(Modifier.weight(1f))
                MedicineStillLife(injection = isInjection, size = 102.dp)
            }
            Spacer(Modifier.height(2.dp))
            Text(st.slot.name, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink, lineHeight = 35.sp)
            Spacer(Modifier.height(10.dp))
            DoseRows(rows, nameColor = PaperColors.Ink, doseColor = Color(0xFF3D3520), noteColor = Color(0xFF5B4B1E))
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(TimeLogic.timeRange(st.slot), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF2B2A3C), modifier = Modifier.clip(PillShape).background(Color(0x66FFF3B8)).padding(horizontal = 12.dp, vertical = 5.dp))
                Spacer(Modifier.width(8.dp))
                Text("还剩 ${fmtRemain(nowMillis, st.closesAt)} 结束", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF4A3B0C), modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(16.dp))
            // 主操作（可选拍照留证）：全宽、64dp 高，图标和文字保持在同一条水平线上。
            Row(
                Modifier.fillMaxWidth().height(64.dp).clip(PillShape).background(PaperColors.Action).clickable(role = Role.Button, onClickLabel = "拍照留证", onClick = onPhotoAction).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
            ) {
                Icon(AppIcons.CameraFill, null, tint = Color.White, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("拍照留证", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                    Text("可选 · 留存照片方便核对", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.86f), maxLines = 1)
                }
            }
            Spacer(Modifier.height(10.dp))
            // 次操作：确认吃完药了（打开核对完整药单的弹窗，不自动写入）。
            Row(
                Modifier.fillMaxWidth().height(62.dp).clip(PillShape).background(Color.White.copy(alpha = 0.74f)).border(1.5.dp, PaperColors.Ink.copy(alpha = 0.72f), PillShape).clickable(role = Role.Button, onClick = onNormalAction).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
            ) {
                Icon(AppIcons.Check, null, tint = PaperColors.Ink, modifier = Modifier.size(21.dp))
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("吃完药了", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink, maxLines = 1)
                    Text("核对本次药品后记录", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF4E4E5E), maxLines = 1)
                }
            }
            Spacer(Modifier.height(9.dp))
            Text("只有点按并确认后才记录；照片保留 ${data.evidenceDays} 天，不拍照也能记录。", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF5B4B1E), textAlign = TextAlign.Center, lineHeight = 18.sp, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** 超时未记录的时段：珊瑚粉彩卡，展开后列出完整药单、用量和“补记服用”入口，可收起。 */
@Composable
private fun MissedDoseCard(st: SlotDayState, data: AppData, nowMillis: Long, prominent: Boolean, datePrefix: String, onToggle: () -> Unit, onRecord: () -> Unit) {
    val rows = plannedDoses(st.slot, data.medicines)
    val shape = RoundedCornerShape(26.dp)
    val top = if (prominent) Color(0xFFFFE1D6) else Color(0xFFFFEDE5)
    val bottom = if (prominent) Color(0xFFFFD2C2) else Color(0xFFFFE3D8)
    Column(
        Modifier.fillMaxWidth().softCard(shape = shape, color = top, elevation = if (prominent) 12.dp else 7.dp)
            .background(Brush.verticalGradient(listOf(top, bottom))).padding(start = 18.dp, end = 14.dp, top = 15.dp, bottom = 15.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Row(Modifier.clip(PillShape).background(Color(0x66FFFFFF)).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.History, null, tint = Color(0xFF9B3A24), modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(datePrefix + "需要服药 · 尚未记录", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF9B3A24))
                }
                Spacer(Modifier.height(8.dp))
                Text(st.slot.name, fontSize = if (prominent) 24.sp else 21.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink, lineHeight = 30.sp)
            }
            CollapseToggle(expanded = true, onToggle = onToggle, tint = PaperColors.Ink.copy(alpha = 0.72f))
        }
        Spacer(Modifier.height(8.dp))
        DoseRows(rows, nameColor = PaperColors.Ink, doseColor = Color(0xFF4A3C3A), noteColor = Color(0xFF6B4D48))
        Spacer(Modifier.height(11.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(TimeLogic.timeRange(st.slot), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF5B3B33), modifier = Modifier.clip(PillShape).background(Color(0x55FFFFFF)).padding(horizontal = 11.dp, vertical = 5.dp))
            Spacer(Modifier.width(8.dp))
            Text("已超过建议时间 ${fmtElapsed(nowMillis - st.closesAt)}", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF8E3D2D), modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(13.dp))
        Row(
            Modifier.fillMaxWidth().height(56.dp).clip(PillShape).background(PaperColors.Action).clickable(role = Role.Button, onClick = onRecord).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
        ) {
            Icon(AppIcons.Plus, null, tint = Color.White, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(7.dp))
            Text("补记服用", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
        }
        Spacer(Modifier.height(7.dp))
        Text("已经服用了？打开后可记录实际服药情况并添加备注；不会自动记录。", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF70473D), textAlign = TextAlign.Center, lineHeight = 18.sp, modifier = Modifier.fillMaxWidth())
    }
}

/** 未来/待到点的时段：灰紫弱化底，列出全部药名+各自用量，无记录按钮，可收起。 */
@Composable
private fun UpcomingPlanCard(st: SlotDayState, data: AppData, nowMillis: Long, highlighted: Boolean, datePrefix: String, onToggle: () -> Unit) {
    val rows = plannedDoses(st.slot, data.medicines)
    val top = if (highlighted) Color(0xFFEDE8FA) else Color(0xFFF0F0F6)
    val bottom = if (highlighted) Color(0xFFE7E1F7) else Color(0xFFECECF4)
    Column(
        Modifier.fillMaxWidth().softCard(shape = RoundedCornerShape(26.dp), color = top, elevation = if (highlighted) 8.dp else 4.dp)
            .background(Brush.verticalGradient(listOf(top, bottom))).padding(start = 18.dp, end = 12.dp, top = 13.dp, bottom = 15.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Row(Modifier.clip(PillShape).background(Color(0x88FFFFFF)).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.History, null, tint = Color(0xFF6E7086), modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(if (highlighted) "下一时段 · 待到点" else "待到点", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF55586C))
                }
                Spacer(Modifier.height(8.dp))
                Text(datePrefix + st.slot.name, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Color(0xFF34384C), lineHeight = 28.sp)
            }
            CollapseToggle(expanded = true, onToggle = onToggle, tint = Color(0xFF55586C))
        }
        Spacer(Modifier.height(9.dp))
        DoseRows(rows, nameColor = Color(0xFF303447), doseColor = Color(0xFF4D5268), noteColor = Color(0xFF63677E))
        Spacer(Modifier.height(11.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(TimeLogic.timeRange(st.slot), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF4F5366), modifier = Modifier.clip(PillShape).background(Color(0x66FFFFFF)).padding(horizontal = 11.dp, vertical = 5.dp))
            Spacer(Modifier.width(8.dp))
            if (st.isToday) Text("还有 ${fmtRemain(nowMillis, st.opensAt)} 到点 · 到点会提醒", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF625F80), modifier = Modifier.weight(1f))
            else Text("已安排 · 到点会提醒", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF625F80), modifier = Modifier.weight(1f))
        }
    }
}

/** 已服用卡：薄荷绿底；顶部显示时段与真实服用/补记时间；展开可见完整药单、备注、照片和右下角低调“取消”。 */
@Composable
private fun DoneTimelineCard(st: SlotDayState, mint: Color, isCarry: Boolean, evidenceDays: Int, onPhoto: (String) -> Unit, onToggle: () -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val rec = st.checkIn ?: return
    val rows = recordedDoses(rec)
    val hasPhoto = rec.evidenceKind == EvidenceKind.PHOTO.name && rec.evidenceFile.isNotBlank()
    val bmp = if (hasPhoto) remember(rec.evidenceFile) { runCatching { android.graphics.BitmapFactory.decodeFile(EvidenceStore.file(context, rec.evidenceFile).absolutePath) }.getOrNull() } else null
    Column(Modifier.fillMaxWidth().softCard(shape = RoundedCornerShape(26.dp), color = mint, elevation = 10.dp).padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(26.dp).clip(CircleShape).background(PaperColors.Green), contentAlignment = Alignment.Center) { Icon(AppIcons.Check, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text((if (isCarry) "昨日 · " else "") + rec.slotName, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink, lineHeight = 26.sp)
                Text("已服用 ${TimeLogic.fmtDoneTime(rec)}" + if (rec.late) " · 超时补记" else "", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF285746))
            }
            CollapseToggle(expanded = true, onToggle = onToggle, tint = Color(0xFF285746))
        }
        Spacer(Modifier.height(10.dp))
        DoseRows(rows, nameColor = PaperColors.Ink, doseColor = Color(0xFF294C40), noteColor = Color(0xFF3F6255))
        if (rec.note.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text("备注：${rec.note}", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color(0xFF294C40), lineHeight = 21.sp)
        }
        if (hasPhoto) {
            Spacer(Modifier.height(10.dp))
            if (bmp != null) {
                Row(
                    Modifier.clip(RoundedCornerShape(16.dp)).clickable { onPhoto(rec.evidenceFile) }.padding(end = 8.dp).semantics { contentDescription = "服药记录照片，点击查看大图" }, verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(bitmap = bmp.asImageBitmap(), contentDescription = "服药记录照片", modifier = Modifier.size(72.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
                    Spacer(Modifier.width(10.dp))
                    Text("查看服药记录照片", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF285746))
                }
            } else {
                Text("照片已随保留期清理（仅保留 $evidenceDays 天）", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF3F6255))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Text(
                "取消", color = Color(0xFF2B5949).copy(alpha = 0.82f), fontSize = 14.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(PillShape).clickable(role = Role.Button, onClickLabel = "取消这条服药记录", onClick = onCancel).semantics { contentDescription = "取消这条服药记录" }.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun CompletedAllCard(total: Int) {
    Row(Modifier.fillMaxWidth().softCard(shape = RoundedCornerShape(24.dp), color = Color(0xFFE4F6EE), elevation = 6.dp).padding(horizontal = 18.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(PaperColors.GreenDeep), contentAlignment = Alignment.Center) { Icon(AppIcons.Check, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
        Spacer(Modifier.width(10.dp))
        Text("今天 $total 次用药都记好了，好好休息", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PaperColors.Pine)
    }
}
