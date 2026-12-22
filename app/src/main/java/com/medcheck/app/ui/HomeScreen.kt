package com.medcheck.app.ui

// v2.8 药盒抽屉：暖米纸感全站重设计（保留全部业务逻辑）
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
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.medcheck.app.ui.DoneTone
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** 药盒抽屉：首页主角与小组件同一套顺序——进行中 > 下一个要到点的 > 超时未打卡 > 已完成（最后一个） */
private fun focusState(states: List<SlotDayState>): SlotDayState? {
    val ordered = states.sortedBy { it.slot.startMin }
    return ordered.firstOrNull { it.isDue }
        ?: ordered.firstOrNull { it.isUpcoming }
        ?: ordered.firstOrNull { it.isOverdue }
        ?: ordered.lastOrNull()
}

/** 以毫米:ss 显示到目标时刻的剩余时间 */
private fun fmtRemain(targetEpochMillis: Long): String {
    val diff = (targetEpochMillis - System.currentTimeMillis()).coerceAtLeast(0L)
    val totalSec = diff / 1000L
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    return if (h > 0) "${h}时${m}分" else "${m}分钟"
}

/** 已经过去多久：x时y分 / y分钟 */
private fun fmtElapsed(elapsedMillis: Long): String {
    val totalMin = (elapsedMillis.coerceAtLeast(0L)) / 60_000L
    val h = totalMin / 60
    val m = totalMin % 60
    return if (h > 0) "${h}时${m}分" else "${m}分钟"
}

/**
 * 已完成卡片的绿色档位：按当天所有已完成时段的打卡时间排序，
 * 越早打卡越浅、最近打卡最深（总数 ≤1 时直接用最深一档）。
 */
private fun doneToneOf(states: List<SlotDayState>, st: SlotDayState): DoneTone {
    val order = states.filter { it.isDone }.sortedBy { it.checkIn?.doneAt ?: 0L }.map { it.slot.id }
    val total = order.size
    val rank = order.indexOf(st.slot.id).coerceAtLeast(0)
    val idx = if (total <= 1) PaperColors.DoneTones.lastIndex
    else (rank.toFloat() * PaperColors.DoneTones.lastIndex / (total - 1)).roundToInt()
    return PaperColors.DoneTones[idx]
}

/** 返回当前时段的状态短标签与颜色 */
private data class FocusInfo(val label: String, val fg: Color, val bg: Color, val urgent: Boolean)

private fun focusInfo(state: SlotDayState): FocusInfo = when {
    state.isDone -> FocusInfo("已完成", PaperColors.Pine, PaperColors.PineSoft, false)
    state.isDue -> FocusInfo("进行中", PaperColors.WarmText, PaperColors.Apricot, true)
    state.isOverdue -> FocusInfo("超时未打卡", PaperColors.OverdueText, Color(0xFFFFC9BF), true)
    else -> FocusInfo("还未到时间", PaperColors.Sub, Color(0xFFF1E7D8), false)
}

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
            containerColor = PaperColors.Card,
            titleContentColor = PaperColors.Ink,
            textContentColor = PaperColors.Sub,
            shape = RoundedCornerShape(24.dp),
            title = { Text("发现新版本 v${info.versionName}", fontWeight = FontWeight.ExtraBold) },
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
                    }) { Text("下载安装", color = PaperColors.Orange, fontWeight = FontWeight.Bold) }
                }
            },
            dismissButton = {
                if (!autoUpdating) {
                    TextButton(onClick = { pendingUpdate = null }) { Text("暂不", color = PaperColors.Sub) }
                }
            }
        )
    }

    Scaffold(
        containerColor = PaperColors.Paper,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("药记", fontWeight = FontWeight.ExtraBold, color = PaperColors.Ink)
                        Spacer(Modifier.width(8.dp))
                        Text("按时吃药 · 好好生活", fontSize = 12.sp, color = PaperColors.Sub)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = PaperColors.Paper
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = PaperColors.Card,
                tonalElevation = 0.dp
            ) {
                val tabs = listOf(
                    Triple("今天", AppIcons.Home, 0),
                    Triple("药品", AppIcons.Pill, 1),
                    Triple("历史", AppIcons.History, 2),
                    Triple("设置", AppIcons.Settings, 3)
                )
                tabs.forEach { (label, icon, i) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(icon, contentDescription = label, modifier = Modifier.size(23.dp)) },
                        label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = PaperColors.WarmText,
                            selectedTextColor = PaperColors.WarmText,
                            indicatorColor = PaperColors.OrangeSoft,
                            unselectedIconColor = Color(0xFF8A7868),
                            unselectedTextColor = Color(0xFF8A7868)
                        )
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

// ===================== 今天：药盒抽屉 =====================

@Composable
private fun TodayTab(data: AppData, nowMillis: Long) {
    val context = LocalContext.current
    // 依赖 nowMillis 使其每分钟重新计算；按开始时间升序，卡片与计数的先后都以此为准
    val states = remember(data, nowMillis / 60_000) { TimeLogic.todayStates(data).sortedBy { it.slot.startMin } }
    val focus = remember(states) { focusState(states) }
    val date = TimeLogic.today()
    val weekNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "${date.monthValue}月${date.dayOfMonth}日 · ${weekNames[date.dayOfWeek.value - 1]}",
                    fontSize = 13.sp,
                    color = PaperColors.Sub
                )
                if (states.isNotEmpty()) {
                    Text(
                        "今天第 ${states.indexOf(focus).coerceAtLeast(0) + 1} / ${states.size} 顿",
                        fontSize = 12.sp,
                        color = PaperColors.Sub
                    )
                }
            }
        }
        item { Spacer(Modifier.height(6.dp)) }

        if (focus == null) {
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = PaperColors.Card),
                    elevation = CardDefaults.cardElevation(0.dp)
                ) {
                    Column(Modifier.fillMaxWidth().padding(24.dp)) {
                        Text("还没有设置时段", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = PaperColors.Ink)
                        Spacer(Modifier.height(6.dp))
                        Text("去「药品」页添加每天的吃药/打针时段，到点药记会提醒你。", fontSize = 14.sp, color = PaperColors.Sub)
                    }
                }
            }
        } else {
            val info = focusInfo(focus)
            val med = focus.slot.defaultMedId?.let { id -> data.medicines.firstOrNull { it.id == id } }
            val startEpoch = TimeLogic.startOf(date, focus.slot)


            // —— 首屏主角：当前时段状态 + 极端尺度时间 ——
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(8.dp).clip(CircleShape)
                            .background(if (focus.isDone) PaperColors.Pine else if (focus.isOverdue) Color(0xFFB3261E) else PaperColors.Orange)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when {
                            focus.isDone -> "${focus.slot.name} · 已完成打卡"
                            focus.isDue -> "${focus.slot.name} · 现在该${if (med?.kind == MedKind.INJECTION) "打针" else "吃药"}了"
                            focus.isOverdue -> "${focus.slot.name} · 已超时还没打卡"
                            else -> "下一顿 · ${focus.slot.name}"
                        },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = when {
                            focus.isDone -> PaperColors.Pine
                            focus.isOverdue -> PaperColors.OverdueText
                            else -> PaperColors.WarmText
                        }
                    )
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        TimeLogic.fmtMin(focus.slot.startMin),
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 78.sp,
                        lineHeight = 78.sp,
                        fontWeight = FontWeight.Light,
                        letterSpacing = (-2).sp,
                        color = PaperColors.Ink
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "– ${TimeLogic.fmtMin(focus.slot.endMin)}",
                        fontSize = 19.sp,
                        color = PaperColors.Sub,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                }
                Text(
                    when {
                        focus.isDone -> "今天第 ${states.indexOf(focus) + 1} 顿已服 · 共 ${states.size} 顿"
                        focus.isDue -> "今天第 ${states.indexOf(focus) + 1} 顿 · 共 ${states.size} 顿 · 还剩 ${fmtRemain(TimeLogic.endOf(date, focus.slot))}"
                        focus.isOverdue -> "已超过结束时间 ${fmtElapsed(nowMillis - TimeLogic.endOf(date, focus.slot))} · 共 ${states.size} 顿"
                        else -> "还有 ${fmtRemain(startEpoch)} 到点 · 今天第 ${states.indexOf(focus) + 1} 顿 / 共 ${states.size} 顿"
                    },
                    fontSize = 12.sp,
                    color = PaperColors.Sub
                )
                Spacer(Modifier.height(16.dp))
            }

            // —— 药盒抽屉（不限个数）——
            // 排序：展开的是现在该打卡（进行中）的时段；没有进行中的就展开下一个最近要到点的待服时段，
            // 全天都过点还没打就展开最早超时的那一顿。点任意一张收起耳可以临时把它换到展开位（再点一次还原）。
            // 已打卡的按打卡先后从早到晚叠在最上面（最早最浅、最近最深）；其余未打卡的按开始时间
            // 叠在展开卡下方，未到时间的显示彩色耳。每个时段都是一张真实卡片，多了就在页内上下滑。
            item {
                val doneList = states.filter { it.isDone }.sortedBy { it.checkIn?.doneAt ?: 0L }
                val undone = states.filter { !it.isDone } // states 已按开始时间升序
                var picked by remember(data.slots.map { it.id }) { mutableStateOf<String?>(null) }
                // 展开位与小组件第一条一致：进行中 > 下一个要到点的待服 > 最早超时
                val defaultFront = undone.firstOrNull { it.isDue }
                    ?: undone.firstOrNull { it.isUpcoming }
                    ?: undone.firstOrNull()
                val front = undone.firstOrNull { it.slot.id == picked } ?: defaultFront
                val later = undone.filter { it !== front }
                fun pickEar(st: SlotDayState) {
                    picked = if (picked == st.slot.id) null else st.slot.id
                }
                val doneGroups = groupEars(doneList, states) { st -> earToneOf(st, states) }
                // 下面这些先画，等于垫在最底层：最下面、最远的待服耳朵；最后画 front，压在它们上面
                val laterGroups = groupEars(later.reversed(), states) { st -> earToneOf(st, states) }
                Box(Modifier.fillMaxWidth()) {
                    Column {
                        doneGroups.forEachIndexed { gi, g ->
                            EarStack(g, ::pickEar)
                            if (gi != doneGroups.lastIndex) Spacer(Modifier.height(24.dp))
                        }
                        Column(
                            modifier = Modifier.fillMaxWidth().offset(y = if (doneGroups.isNotEmpty()) (-24).dp else 0.dp),
                            verticalArrangement = Arrangement.spacedBy((-24).dp)
                        ) {
                            laterGroups.forEach { EarStack(it, ::pickEar) }
                            val gap = if (laterGroups.isNotEmpty()) 24 else 0
                            Box(Modifier.padding(top = gap.dp)) {
                                if (front != null) {
                                    ExpandedCard(
                                        state = front,
                                        data = data,
                                        nowMillis = nowMillis,
                                        index = states.indexOf(front) + 1,
                                        total = states.size
                                    )
                                } else if (doneList.isEmpty()) {
                                    CompletedAllCard(states.size)
                                }
                            }
                        }
                    }
                }
            }

            // —— 手写批注 ——
            item {
                Text(
                    when {
                        focus.isDone -> "这一顿记好了，下一顿药记替你守着。"
                        focus.isDue -> "吃完记得点一下，药记替你记着。"
                        focus.isOverdue -> "别着急，补打卡时拍张照或说一句就行。"
                        else -> "到点前先准备好药，药记会准时叫你。"
                    },
                    fontFamily = FontFamily.Cursive,
                    fontSize = 17.sp,
                    color = PaperColors.Hand,
                    modifier = Modifier.padding(start = 6.dp, top = 2.dp).offset(y = (-12).dp)
                )
            }
        }
    }
}

/**
 * 收起状态的标签耳：一行显示时段名 + 右侧状态（已服时间 / 待服时间）。
 * 后面叠在展开卡下方，圆角只做上两角，压住下面那张卡。
 */
/** 折叠耳的配色：已完成走绿色渐变（最早浅、最近深），进行中杏黄，超时珊瑚，待服按位置轮换四色。 */
private fun earToneOf(st: SlotDayState, states: List<SlotDayState>): DoneTone = when {
    st.isDone -> doneToneOf(states, st)
    st.isDue -> DoneTone(Color(0xFFFFD9A8), PaperColors.Ink, PaperColors.WarmText)
    st.isOverdue -> DoneTone(Color(0xFFFFD3CB), PaperColors.OverdueText, PaperColors.OverdueText)
    else -> DoneTone(PaperColors.Ears[states.indexOf(st) % PaperColors.Ears.size], PaperColors.Ink, PaperColors.Ink.copy(alpha = 0.86f))
}

/** 折叠耳右侧的状态短句 */
private fun earSubOf(st: SlotDayState): String = when {
    st.isDone -> "已服 ${TimeLogic.fmtTime(st.checkIn?.doneAt ?: 0L)}"
    st.isOverdue -> "超时未打卡"
    else -> "${TimeLogic.fmtMin(st.slot.startMin)} 待服"
}

/** 把相邻的同色折叠耳归成一组（组内负间距叠放，组间 24dp）。 */
private fun groupEars(list: List<SlotDayState>, all: List<SlotDayState>, toneOf: (SlotDayState) -> DoneTone): List<EarGroup> {
    val out = mutableListOf<EarGroup>()
    val cur = mutableListOf<SlotDayState>()
    var key: String? = null
    for (st in list) {
        val stub = toneOf(st)
        val k = "${stub.bg.value}-${stub.fg.value}-${st.isDone}-${st.isDue}-${st.isOverdue}"
        if (key != null && k != key) { out += EarGroup(toneOf(cur.first()), cur.toList()); cur.clear() }
        cur += st; key = k
    }
    if (cur.isNotEmpty()) out += EarGroup(toneOf(cur.first()), cur.toList())
    return out
}

/** 一组同色叠放的收起耳：组内每张耳下一层上移 24dp，与组间 24dp 间距配合，不露纸色缝隙。 */
@Composable
private fun EarStack(group: EarGroup, onPick: (SlotDayState) -> Unit) {
    group.items.forEachIndexed { i, st ->
        val top = i == 0
        Box(
            Modifier.fillMaxWidth()
                .offset(y = if (top) 0.dp else (-24).dp)
                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .background(group.tone.bg)
                .clickable { onPick(st) }
                .padding(start = 20.dp, end = 20.dp, top = 11.dp, bottom = 40.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(st.slot.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = group.tone.fg, modifier = Modifier.weight(1f))
                if (st.isDone) {
                    Icon(AppIcons.Check, null, tint = group.tone.sub, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                } else {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(group.tone.sub.copy(alpha = 0.6f)))
                    Spacer(Modifier.width(6.dp))
                }
                Text(earSubOf(st), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = group.tone.sub)
            }
        }
    }
}

/** 同色相邻的折叠耳叠放一组，组间留 24dp。 */
private data class EarGroup(val tone: DoneTone, val items: List<SlotDayState>)

@Composable
private fun CollapsedEar(state: SlotDayState, bg: Color, fg: Color, sub: Color, done: Boolean, onClick: () -> Unit = {}) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 20.dp, top = 11.dp, bottom = 40.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(state.slot.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = fg, modifier = Modifier.weight(1f))
            if (done) {
                Icon(AppIcons.Check, null, tint = sub, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("已服 ${TimeLogic.fmtTime(state.checkIn?.doneAt ?: 0L)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = sub)
            } else {
                Box(Modifier.size(7.dp).clip(CircleShape).background(fg.copy(alpha = 0.55f)))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (state.isOverdue) "超时未打卡" else "${TimeLogic.fmtMin(state.slot.startMin)} 待服",
                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = sub
                )
            }
        }
    }
}

/** 全部时段都打完卡时的收尾卡。 */
@Composable
private fun CompletedAllCard(total: Int) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(PaperColors.Card)
            .padding(22.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Check, null, tint = PaperColors.Pine, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text("今天 $total 顿都记好了", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = PaperColors.Pine)
        }
    }
}

/**
 * 展开卡：当前正在打卡 / 下一个要打卡的时段。
 * 时段数量不限，卡片按「已打卡折叠 → 当前展开 → 未到时间折叠」的顺序在页内滚动。
 */
@Composable
private fun ExpandedCard(state: SlotDayState, data: AppData, nowMillis: Long, index: Int, total: Int) {
    val context = LocalContext.current
    val info = focusInfo(state)
    val med = state.slot.defaultMedId?.let { id -> data.medicines.firstOrNull { it.id == id } }
    val isInjection = med?.kind == MedKind.INJECTION
    val date = TimeLogic.today()
    val rec = state.checkIn
    var showDialog by remember(state.slot.id, state.isOverdue) { mutableStateOf(false) }
    val needEvidence = data.strongBinding || state.isOverdue
    val overdueLate = state.isOverdue

    Box(
        Modifier
            .fillMaxWidth()
            .shadow(18.dp, RoundedCornerShape(24.dp), ambientColor = Color(0x24945C1C), spotColor = Color(0x24945C1C))
            .clip(RoundedCornerShape(24.dp))
            .background(PaperColors.Card)
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 18.dp)
    ) {
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(state.slot.name, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = PaperColors.Ink)
                Box(Modifier.clip(RoundedCornerShape(50)).background(info.bg).padding(horizontal = 10.dp, vertical = 5.dp)) {
                    Text(info.label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = info.fg)
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(if (isInjection) PaperColors.PineSoft else PaperColors.OrangeSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (isInjection) AppIcons.Drop else AppIcons.Pill,
                        contentDescription = if (isInjection) "注射" else "药片",
                        tint = if (isInjection) PaperColors.Pine else PaperColors.Orange,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        when {
                            rec != null -> rec.medName.ifBlank { state.slot.name }
                            med != null -> med.name
                            else -> state.slot.name
                        },
                        fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink
                    )
                    Text(
                        when {
                            rec != null -> "已服 " + TimeLogic.fmtTime(rec.doneAt) + " · " + rec.medDose.ifBlank { "1 次" } + evidenceLabel(rec.evidenceKind)
                            med != null -> med.dose.ifBlank { "按医嘱服用" } + (if (med.note.isNotBlank()) " · ${med.note}" else "")
                            else -> "到点再选药 · 请在「药品」页绑定"
                        },
                        fontSize = 13.sp, color = PaperColors.Sub
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.History, null, tint = PaperColors.Sub, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(7.dp))
                Text(
                    "服药时间 ${TimeLogic.fmtMin(state.slot.startMin)} – ${TimeLogic.fmtMin(state.slot.endMin)}",
                    fontSize = 13.sp, color = PaperColors.Sub
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                when {
                    state.isDue -> "今天第 $index 顿 · 共 $total 顿 · 还剩 ${fmtRemain(TimeLogic.endOf(date, state.slot))}"
                    state.isOverdue -> "已超过结束时间 ${fmtElapsed(nowMillis - TimeLogic.endOf(date, state.slot))} · 共 $total 顿"
                    else -> "还有 ${fmtRemain(TimeLogic.startOf(date, state.slot))} 到点 · 今天第 $index 顿 / 共 $total 顿"
                },
                fontSize = 12.sp, color = PaperColors.Sub
            )
            Spacer(Modifier.height(16.dp))

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (overdueLate) Color(0xFFB3261E) else PaperColors.Orange)
                    .clickable {
                        if (needEvidence) {
                            showDialog = true
                        } else {
                            val record = MedRepository.checkIn(context, state.date, state.slot, med)
                            afterChange(context)
                            NotificationHelper.showDoneReceipt(context, record)
                            android.widget.Toast.makeText(context, "已记录 · ${state.slot.name}", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (overdueLate) "超时补打卡 · 需拍照或语音" else if (needEvidence) "现在打卡 · 需拍照或语音" else "现在打卡",
                        fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, letterSpacing = 1.sp
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(
                        Modifier.size(26.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(AppIcons.ArrowRight, null, tint = Color.White, modifier = Modifier.size(15.dp))
                    }
                }
            }
            Spacer(Modifier.height(11.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Camera, null, tint = PaperColors.Sub, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (data.strongBinding) "强绑定已开启 · 打卡需拍照或语音确认"
                    else if (overdueLate) "超时补打卡 · 请拍照或语音留个凭证"
                    else "轻点即可打卡 · 可随时拍照/语音留凭证",
                    fontSize = 12.sp, color = PaperColors.Sub
                )
            }
            if (showDialog) {
                CheckInConfirmDialog(
                    slotName = state.slot.name,
                    retainDays = data.evidenceDays,
                    requireEvidence = needEvidence,
                    late = state.isOverdue,
                    onDone = { kind, file, note ->
                        showDialog = false
                        val record = MedRepository.checkIn(
                            context, state.date, state.slot, med,
                            note = note,
                            evidenceKind = kind.name, evidenceFile = file
                        )
                        afterChange(context)
                        NotificationHelper.showDoneReceipt(context, record)
                        val how = when (kind) {
                            EvidenceKind.PHOTO -> "拍照确认"
                            EvidenceKind.VOICE -> "语音确认"
                            else -> ""
                        }
                        android.widget.Toast.makeText(
                            context,
                            "已记录" + (if (record.late) "（补打卡）" else "") + (if (how.isNotEmpty()) " · $how" else ""),
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    },
                    onDismiss = { showDialog = false }
                )
            }
        }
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
        containerColor = PaperColors.Card,
        titleContentColor = PaperColors.Ink,
        textContentColor = PaperColors.Sub,
        shape = RoundedCornerShape(24.dp),
        title = { Text("编辑「${slot.name}」", fontWeight = FontWeight.ExtraBold) },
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
                OutlinedButton(onClick = { showMedPicker = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Text(
                        "吃什么药：" + (boundMed?.name ?: "未选（到点再选）"),
                        color = if (boundMed != null) PaperColors.Orange else PaperColors.Sub
                    )
                }
                if (boundMed != null) {
                    Text(
                        "剂量：${boundMed.dose.ifBlank { "未填写（可到\"药品\"页补充）" }} · " +
                            (if (boundMed.kind == MedKind.INJECTION) "注射" else "药片"),
                        style = MaterialTheme.typography.bodySmall,
                        color = PaperColors.Sub
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(nameEdit.trim().ifBlank { slot.name }, startMin, endMin, medIdEdit)
                onDismiss()
            }) { Text("保存", color = PaperColors.Orange, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = PaperColors.Sub) }
        }
    )

    if (showMedPicker) {
        AlertDialog(
            onDismissRequest = { showMedPicker = false },
            containerColor = PaperColors.Card,
            titleContentColor = PaperColors.Ink,
            textContentColor = PaperColors.Sub,
            shape = RoundedCornerShape(24.dp),
            title = { Text("给「${nameEdit.ifBlank { slot.name }}」选药品", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        showMedPicker = false
                        medIdEdit = null
                    }) { Text("不绑定（到点再选）", color = PaperColors.Sub) }
                    medicines.forEach { med ->
                        OutlinedButton(
                            onClick = {
                                showMedPicker = false
                                medIdEdit = med.id
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(med.name + if (med.dose.isNotBlank()) " · ${med.dose}" else "", color = PaperColors.Ink)
                        }
                    }
                    if (medicines.isEmpty()) {
                        Text("还没有药品，请先到「药品」页面添加。", color = PaperColors.Sub)
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showMedPicker = false }) { Text("关闭", color = PaperColors.Sub) } }
        )
    }
}

// ===================== 药品 =====================

@Composable
private fun MedicinesTab(data: AppData) {
    val context = LocalContext.current
    var showAdd by remember { mutableStateOf(false) }
    var pendingDeleteName by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<MedicineEditRequest?>(null) }
    var editingSlot by remember { mutableStateOf<DoseSlot?>(null) }
    var addingSlot by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("时段与用药", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = PaperColors.Ink)
            }
        }
        item { Text("每天几点吃药/打针，在这里添加和编辑", fontSize = 13.sp, color = PaperColors.Sub) }

        // 药品页只保留一种暖砂标签色，不再四色轮换，避免花哨；颜色语义留给首页和状态。
        items(data.slots.size) { index ->
            val slot = data.slots[index]
            val earColor = Color(0xFFF3E7D6)
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = PaperColors.Card),
                elevation = CardDefaults.cardElevation(0.dp)
            ) {
                Column(Modifier.fillMaxWidth()) {
                    // 彩色标签耳
                    Box(Modifier.fillMaxWidth().background(earColor).padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text(slot.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(58.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFFFF3E6)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                TimeLogic.fmtMin(slot.startMin),
                                fontSize = 14.sp,
                                color = PaperColors.Ink,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            val medName = slot.defaultMedId?.let { id -> data.medicines.firstOrNull { it.id == id }?.name } ?: "到点再选药"
                            Text(medName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
                            Text(
                                TimeLogic.fmtMin(slot.startMin) + " – " + TimeLogic.fmtMin(slot.endMin),
                                fontSize = 13.sp,
                                color = PaperColors.Sub
                            )
                        }
                        TextButton(onClick = { editingSlot = slot }) { Text("编辑", color = PaperColors.Orange, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
        item {
            OutlinedButton(
                onClick = { addingSlot = true },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.5.dp, PaperColors.Orange.copy(alpha = 0.5f))
            ) { Text("＋ 添加时段", color = PaperColors.Orange, fontWeight = FontWeight.Bold) }
        }

        item {
            Spacer(Modifier.height(8.dp))
            Text("药品列表", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = PaperColors.Ink)
        }
        item {
            Button(
                onClick = { showAdd = true },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PaperColors.Orange, contentColor = Color.White)
            ) { Text("＋ 添加药品", fontWeight = FontWeight.Bold) }
        }
        items(data.medicines, key = { it.id }) { med ->
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = PaperColors.Card),
                elevation = CardDefaults.cardElevation(0.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(
                            if (med.kind == MedKind.INJECTION) PaperColors.PineSoft else PaperColors.OrangeSoft
                        ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (med.kind == MedKind.INJECTION) AppIcons.Drop else AppIcons.Pill,
                            contentDescription = if (med.kind == MedKind.INJECTION) "注射" else "药片",
                            tint = if (med.kind == MedKind.INJECTION) PaperColors.Pine else PaperColors.Orange,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(med.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
                            Spacer(Modifier.width(8.dp))
                            Box(
                                Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFF1E7D8)).padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(if (med.kind == MedKind.INJECTION) "注射" else "药片", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PaperColors.Sub)
                            }
                        }
                        if (med.dose.isNotBlank()) Text(med.dose, fontSize = 13.sp, color = PaperColors.Sub)
                        if (med.note.isNotBlank()) Text(med.note, fontSize = 13.sp, color = PaperColors.Sub)
                    }
                    TextButton(onClick = { editing = MedicineEditRequest(med) }) { Text("编辑", color = PaperColors.Orange, fontWeight = FontWeight.Bold) }
                    TextButton(onClick = { pendingDeleteName = med.name }) { Text("删除", color = Color(0xFFB3261E)) }
                }
            }
        }
        if (data.medicines.isEmpty()) {
            item {
                Text(
                    "还没有药品。先添加药品，再在上方时段里选择每个时段吃哪种。",
                    color = PaperColors.Sub
                )
            }
        }
    }

    // 一步添加：点「添加药品」直接弹出表单（名称 / 药片或注射 / 剂量 / 备注），保存即完成
    if (showAdd) {
        MedicineDialog(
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

    pendingDeleteName?.let { name ->
        AlertDialog(
            onDismissRequest = { pendingDeleteName = null },
            containerColor = PaperColors.Card,
            titleContentColor = PaperColors.Ink,
            textContentColor = PaperColors.Sub,
            shape = RoundedCornerShape(24.dp),
            title = { Text("删除药品？", fontWeight = FontWeight.ExtraBold) },
            text = { Text("确定删除「$name」吗？\n历史打卡记录会保留。") },
            confirmButton = {
                TextButton(onClick = {
                    data.medicines.firstOrNull { it.name == name }?.let { MedRepository.deleteMedicine(context, it.id) }
                    pendingDeleteName = null
                }) { Text("删除", color = Color(0xFFB3261E), fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteName = null }) { Text("取消", color = PaperColors.Sub) } }
        )
    }
}

private data class MedicineEditRequest(val med: com.medcheck.app.data.Medicine)

/** 添加药品前先查重：输入名字后列出已有近似药品供直接选用，没有匹配才进自定义表单。 */
@Composable
private fun MedicineDialog(
    initial: com.medcheck.app.data.Medicine?,
    onDismiss: () -> Unit,
    onConfirm: (String, MedKind, String, String) -> Unit,
    existing: List<Medicine> = emptyList()
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var kind by remember { mutableStateOf(initial?.kind ?: MedKind.PILL) }
    var dose by remember { mutableStateOf(initial?.dose ?: "") }
    var note by remember { mutableStateOf(initial?.note ?: "") }

    // 输入名字时提示是否已存在（只在添加时提醒，不阻断保存）
    val dup = existing.firstOrNull { it.name.trim() == name.trim() && it.id != initial?.id }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PaperColors.Card,
        titleContentColor = PaperColors.Ink,
        textContentColor = PaperColors.Sub,
        shape = RoundedCornerShape(24.dp),
        title = { Text(if (initial == null) "添加药品" else "编辑药品", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("名称（如：二甲双胍）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (dup != null) {
                    Text(
                        "已有同名药品「${dup.name}」" + (if (dup.dose.isNotBlank()) " · ${dup.dose}" else "") + "，仍可保存为新药品",
                        fontSize = 12.sp, color = PaperColors.WarmText
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = kind == MedKind.PILL, onClick = { kind = MedKind.PILL }, label = { Text("药片") })
                    FilterChip(selected = kind == MedKind.INJECTION, onClick = { kind = MedKind.INJECTION }, label = { Text("注射") })
                }
                OutlinedTextField(
                    value = dose,
                    onValueChange = { dose = it },
                    label = { Text("剂量（如：1 片 / 10 单位）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注（可空）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank()) onConfirm(name.trim(), kind, dose.trim(), note.trim()) }) {
                Text("保存", color = PaperColors.Orange, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消", color = PaperColors.Sub) } }
    )
}

// ===================== 历史 =====================

@Composable
private fun HistoryTab(data: AppData) {
    val context = LocalContext.current
    val records = data.records.sortedByDescending { it.doneAt }
    var viewPhoto by remember { mutableStateOf<String?>(null) }
    var playingVoice by remember { mutableStateOf<String?>(null) }
    var player by remember { mutableStateOf<android.media.MediaPlayer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            player?.release()
            player = null
        }
    }
    fun playVoice(fileName: String) {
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
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Text("历史记录", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = PaperColors.Ink) }
        item {
            Text(
                "带照片/语音图标的记录可以点开回放，佐证仅保留 ${data.evidenceDays} 天，到期自动删除，打卡记录永久保留。",
                fontSize = 13.sp, color = PaperColors.Sub
            )
        }
        if (records.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = PaperColors.Card), elevation = CardDefaults.cardElevation(0.dp)) {
                    Text("还没有记录，今天记得按时打卡。", color = PaperColors.Sub, modifier = Modifier.padding(20.dp))
                }
            }
        }
        items(records, key = { it.id }) { r ->
            val hasPhoto = r.evidenceKind == EvidenceKind.PHOTO.name && r.evidenceFile.isNotBlank() &&
                EvidenceStore.file(context, r.evidenceFile).exists()
            val hasVoice = r.evidenceKind == EvidenceKind.VOICE.name && r.evidenceFile.isNotBlank() &&
                EvidenceStore.file(context, r.evidenceFile).exists()
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = PaperColors.Card),
                elevation = CardDefaults.cardElevation(0.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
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
                    } else {
                        Box(
                            Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(if (r.late) Color(0xFFFFE3E0) else PaperColors.PineSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (r.medKind == MedKind.INJECTION) AppIcons.Drop else AppIcons.Pill,
                                contentDescription = null,
                                tint = if (r.late) Color(0xFFB3261E) else PaperColors.Pine,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${r.slotName} · ${r.medName}",
                            fontWeight = FontWeight.Bold, color = PaperColors.Ink, fontSize = 16.sp
                        )
                        if (r.medDose.isNotBlank()) Text(r.medDose, fontSize = 13.sp, color = PaperColors.Sub)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (r.late) {
                                Box(Modifier.clip(RoundedCornerShape(50)).background(PaperColors.Coral).padding(horizontal = 8.dp, vertical = 2.dp)) {
                                    Text("补打卡" + if (r.note.isNotBlank()) " · ${r.note}" else "", fontSize = 12.sp, color = PaperColors.Ink, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            if (hasVoice) {
                                Text(
                                    if (playingVoice == r.evidenceFile) "停止回放" else "回放录音",
                                    fontSize = 13.sp, color = PaperColors.Orange, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(start = 6.dp).clickable { playVoice(r.evidenceFile) }
                                )
                            }
                        }
                    }
                    Text(
                        "${r.date}\n${TimeLogic.fmtTime(r.doneAt)}",
                        fontSize = 12.sp, color = PaperColors.Sub, textAlign = TextAlign.End
                    )
                }
            }
        }
    }

    viewPhoto?.let { fileName ->
        val bmp = remember(fileName) {
            runCatching {
                android.graphics.BitmapFactory.decodeFile(EvidenceStore.file(context, fileName).absolutePath)
            }.getOrNull()
        }
        AlertDialog(
            onDismissRequest = { viewPhoto = null },
            containerColor = PaperColors.Card,
            titleContentColor = PaperColors.Ink,
            shape = RoundedCornerShape(24.dp),
            confirmButton = {
                TextButton(onClick = { viewPhoto = null }) { Text("关闭", color = PaperColors.Orange, fontWeight = FontWeight.Bold) }
            },
            title = { Text("当时的照片", fontWeight = FontWeight.ExtraBold) },
            text = {
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "打卡照片大图",
                        modifier = Modifier.fillMaxWidth(),
                        contentScale = ContentScale.FillWidth
                    )
                } else {
                    Text("照片已过期删除（保留 ${data.evidenceDays} 天）", color = PaperColors.Sub)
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
    var micPermTick by remember { mutableStateOf(0) }
    var fsGranted by remember { mutableStateOf(false) }
    var exactGranted by remember { mutableStateOf(true) }
    var miuiOk by remember { mutableStateOf(false) }
    DisposableEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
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
    val lockScreenUsable = data.fullScreenCheckIn && fsGranted && exactGranted

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text("权限与提醒设置", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = PaperColors.Ink) }

        // ===== 权限体检卡 =====
        item {
            val okColor = PaperColors.Pine
            val badColor = Color(0xFFB3261E)
            val isMiui = remember {
                Build.MANUFACTURER.contains("xiaomi", ignoreCase = true) ||
                    Build.MANUFACTURER.contains("redmi", ignoreCase = true)
            }
            SettingCard(title = "权限体检", done = lockScreenUsable && miuiOk, earColor = PaperColors.Mint) {
                if (lockScreenUsable) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Check, null, tint = okColor, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("一切就绪：到点时会亮屏并直接弹出全屏打卡界面", color = okColor, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                } else {
                    Text(
                        "锁屏全屏打卡目前还" + if (!data.fullScreenCheckIn) "被开关关闭了" else "用不了",
                        color = badColor, fontWeight = FontWeight.Bold
                    )
                    Text(
                        "按下面列表把没打勾的权限补上，回到本页会自动刷新状态。",
                        fontSize = 13.sp, color = PaperColors.Sub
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
                        SmallAction("开全屏弹出") { openFullScreenSettings(context) }
                    }
                    if (!exactGranted) {
                        SmallAction("开准点提醒") { openExactAlarmSettings(context) }
                    }
                    if (!miuiOk) {
                        SmallAction("开 MIUI 权限") { openAppDetailsSettings(context) }
                    }
                    if (!hasNotifPermission && Build.VERSION.SDK_INT >= 33) {
                        SmallAction("开通知权限") {
                            (context as? ComponentActivity)?.requestPermissions(
                                arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1
                            )
                        }
                    }
                }
                if (isMiui && !miuiOk) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "小米手机请点\"开 MIUI 权限\"，在应用详情里把这三项都设为\"允许\"：\n1. 锁屏显示\n2. 后台弹出界面\n3. 显示悬浮窗\n\n再把\"省电策略\"选\"无限制\"、打开\"自启动\"。",
                        fontSize = 13.sp, color = PaperColors.Sub
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                SwitchSetting(
                    title = "语音播报",
                    desc = "到点时用语音报一次\"该吃药了/该打针了\"，每个时段每天只报一次",
                    checked = data.voiceAnnouncement,
                    onChange = { v ->
                        MedRepository.updateSettings(context) { it.copy(voiceAnnouncement = v) }
                    }
                )
                if (data.voiceAnnouncement) {
                    Text("播报音色：", fontSize = 13.sp, color = PaperColors.Sub)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        listOf("female" to "女声", "male" to "男声").forEach { (g, label) ->
                            val selected = data.voiceGender == g
                            TextButton(onClick = {
                                MedRepository.updateSettings(context) { it.copy(voiceGender = g) }
                            }) {
                                Text(
                                    label,
                                    color = if (selected) PaperColors.Orange else PaperColors.Sub,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                        Spacer(Modifier.width(4.dp))
                        Text("（取决于手机自带的语音引擎，若引擎无男声会用默认声）", fontSize = 12.sp, color = PaperColors.Sub)
                    }
                    var voiceDraft by remember(data.voiceCustomText) { mutableStateOf(data.voiceCustomText) }
                    // 进入设置页时显示上次试听结果，避免「点了没反应」
                    var voiceMsg by remember {
                        mutableStateOf(if (VoiceAnnouncer.lastMessage.isNotEmpty()) VoiceAnnouncer.lastMessage else "")
                    }
                    var voiceOk by remember { mutableStateOf(VoiceAnnouncer.lastOk) }
                    val savedText = data.voiceCustomText
                    Text("自定义播报词（留空用默认）：", fontSize = 13.sp, color = PaperColors.Sub)
                    OutlinedTextField(
                        value = voiceDraft,
                        onValueChange = { voiceDraft = it; if (voiceMsg.isNotEmpty()) voiceMsg = "" },
                        placeholder = { Text("例：{时段}时间到了，记得吃{药}") },
                        supportingText = { Text("可用 {时段} 代替时段名（如早餐药），{药} 代替药品名") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            val trimmed = voiceDraft.trim()
                            val wasDemo = VoiceAnnouncer.lastMessage.startsWith("正在试听")
                            MedRepository.updateSettings(context) { it.copy(voiceCustomText = trimmed) }
                            if (wasDemo) { VoiceAnnouncer.lastMessage = ""; voiceMsg = "" }
                            voiceOk = true
                            voiceMsg = if (trimmed.isEmpty()) "已保存：恢复默认播报词" else "已保存播报词，到点就按这句播报"
                        }, shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = PaperColors.Orange, contentColor = Color.White)) { Text("保存播报词", fontWeight = FontWeight.Bold) }
                        OutlinedButton(onClick = {
                            val trimmed = voiceDraft.trim()
                            MedRepository.updateSettings(context) { it.copy(voiceCustomText = trimmed) }
                            VoicePlayer.stop(); VoiceAnnouncer.stop()
                            val say = VoiceAnnouncer.previewText(MedRepository.load(context), trimmed)
                            voiceOk = true
                            voiceMsg = "正在准备试听：$say"
                            VoiceAnnouncer.speak(context, data.voiceGender, say) { ok, reason ->
                                // 播报词本身作为最新数据保存（草稿尚未改动时也一并保存）
                                voiceOk = ok
                                voiceMsg = if (ok) "正在试听：$say" else reason
                            }
                        }, shape = RoundedCornerShape(14.dp)) { Text("试听", color = PaperColors.Orange, fontWeight = FontWeight.Bold) }
                    }
                    // 保存/试听反馈：成功用松绿，失败用深红，老人一眼能看清
                    if (voiceMsg.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(voiceMsg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (voiceOk) PaperColors.Pine else Color(0xFFB3261E))
                    } else if (voiceDraft.trim() != savedText.trim()) {
                        Spacer(Modifier.height(6.dp))
                        Text("修改还没保存，点「保存播报词」后到点才会生效", fontSize = 12.sp, color = PaperColors.WarmText)
                    }
                    Spacer(Modifier.height(8.dp))
                    // ===== 自定义录音播报 =====
                    var recState by remember { mutableStateOf("idle") }
                    var recSecs by remember { mutableStateOf(0) }
                    var recErr by remember { mutableStateOf("") }
                    var recMsg by remember { mutableStateOf("") }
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
                            recState = "rec"; recErr = ""; recMsg = ""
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
                        if (save && ok && f != null && recSecs >= 1 && VoiceAudioStore.exists(context, f)) {
                            VoiceAudioStore.delete(context, data.voiceCustomAudio)
                            MedRepository.updateSettings(context) { it.copy(voiceCustomAudio = f) }
                            recMsg = "录音已保存：到点会优先播放这段录音"
                        } else {
                            if (f != null) VoiceAudioStore.delete(context, f)
                            if (save) { recState = "err"; recErr = "录音太短，请再说一遍再点完成" }
                        }
                    }
                    Text("自定义录音播报（可选）：", fontSize = 13.sp, color = PaperColors.Sub)
                    if (!hasMicPerm) {
                        OutlinedButton(onClick = { requestMic.launch(android.Manifest.permission.RECORD_AUDIO) }, shape = RoundedCornerShape(14.dp)) {
                            Text("录音需要麦克风权限，点此授权", color = PaperColors.Orange, fontWeight = FontWeight.Bold)
                        }
                    } else if (recState == "rec") {
                        Button(onClick = { stopAnnRec(save = true) }, shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB3261E), contentColor = Color.White)) {
                            Text("录音中 ${recSecs}秒… 点这里完成")
                        }
                        TextButton(onClick = { stopAnnRec(save = false) }) { Text("取消", color = PaperColors.Sub) }
                    } else {
                        val hasCustom = VoiceAudioStore.exists(context, data.voiceCustomAudio)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Button(onClick = { startAnnRec() }, shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = PaperColors.Orange, contentColor = Color.White)) {
                                Text(if (hasCustom) "重新录一段" else "录一段播报", fontWeight = FontWeight.Bold)
                            }
                            if (hasCustom) {
                                OutlinedButton(onClick = {
                                    VoiceAnnouncer.stop()
                                    VoicePlayer.playOnce(context, data.voiceCustomAudio) { ok, reason ->
                                        recMsg = if (ok) "正在试听录音…" else reason
                                    }
                                }, shape = RoundedCornerShape(14.dp)) { Text("试听录音", color = PaperColors.Orange) }
                                TextButton(onClick = {
                                    VoicePlayer.stop()
                                    VoiceAudioStore.delete(context, data.voiceCustomAudio)
                                    MedRepository.updateSettings(context) { it.copy(voiceCustomAudio = "") }
                                    recMsg = "已清除录音，改用上面的合成语音"
                                }) { Text("清除", color = PaperColors.Sub) }
                            }
                        }
                        if (recMsg.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text(recMsg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = PaperColors.Pine)
                        }
                        Text(
                            if (hasCustom) "已设置录音播报：到点时优先播放您录的这段语音，不再用合成声音。"
                            else "录一段真人语音（如\"妈妈，该吃药啦\"），到点会优先播放录音；没录则用上面的合成语音。",
                            fontSize = 13.sp, color = PaperColors.Sub
                        )
                    }
                    if (recState == "err") Text(recErr, color = Color(0xFFB3261E), fontSize = 13.sp)
                }
                SwitchSetting(
                    title = "强绑定打卡（拍照或语音确认）",
                    desc = "开启后打卡必须先拍照或说一句，确认真的吃药，防止吃完忘打卡或忘记吃没吃",
                    checked = data.strongBinding,
                    onChange = { v ->
                        MedRepository.updateSettings(context) { it.copy(strongBinding = v) }
                    }
                )
                if (data.strongBinding) {
                    Text("佐证照片/录音保留：", fontSize = 13.sp, color = PaperColors.Sub)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        listOf(1, 3, 7).forEach { days ->
                            val selected = data.evidenceDays == days
                            TextButton(onClick = {
                                MedRepository.updateSettings(context) { it.copy(evidenceDays = days) }
                            }) {
                                Text(
                                    if (days == 1) "1 天" else if (days == 3) "3 天" else "7 天",
                                    color = if (selected) PaperColors.Orange else PaperColors.Sub,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                        Spacer(Modifier.width(4.dp))
                        Text("（到期自动删除，打卡记录永久保留）", fontSize = 12.sp, color = PaperColors.Sub)
                    }
                }
            }
        }

        item { Text("桌面小组件", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = PaperColors.Ink) }
        item {
            SettingCard(title = "添加到桌面", done = false, earColor = PaperColors.Apricot) {
                Text(
                    "把打卡小组件放到桌面，不用打开 App 就能看到今天的吃药/打针进度，点击即可打卡。\n\n方法：长按桌面空白处 → 添加小组件 → 找到\"药记\"。",
                    fontSize = 13.sp, color = PaperColors.Sub
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = { pinWidget(context) }, shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = PaperColors.Orange, contentColor = Color.White)) {
                    Text("一键添加到桌面", fontWeight = FontWeight.Bold)
                }
            }
        }

        item { Text("应用更新", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = PaperColors.Ink) }
        item {
            val ctx = LocalContext.current
            var updateStatus by remember { mutableStateOf("当前版本 v" + SelfUpdater.currentVersionName(ctx)) }
            var updating by remember { mutableStateOf(false) }
            var dlProgress by remember { mutableStateOf<Float?>(null) }
            val scope = rememberCoroutineScope()
            SettingCard(title = "自动更新", done = false, earColor = PaperColors.Lilac) {
                Text(
                    "新版本会自动检查，点按钮即可下载并安装，不用再找下载链接。下载时实时显示进度和速度。首次安装需在系统设置里允许\"药记\"安装应用（只弹一次）。",
                    fontSize = 13.sp, color = PaperColors.Sub
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        updating = true
                        scope.launch {
                            SelfUpdater.checkAndInstall(ctx, { msg ->
                                updateStatus = msg
                                if (msg.contains("✓") || msg.contains("失败") || msg.contains("安装")) updating = false
                            }) { p ->
                                dlProgress = p.percent / 100f
                            }
                            dlProgress = null
                        }
                    },
                    enabled = !updating,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PaperColors.Orange, contentColor = Color.White)
                ) { Text(if (updating) "请稍候…" else "检查并安装更新", fontWeight = FontWeight.Bold) }
                Spacer(Modifier.height(6.dp))
                dlProgress?.let { p ->
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { p },
                        modifier = Modifier.fillMaxWidth(),
                        color = PaperColors.Orange
                    )
                    Spacer(Modifier.height(6.dp))
                }
                Text(updateStatus, fontSize = 13.sp, color = PaperColors.Sub)
            }
        }

        item { Text("家人提醒", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = PaperColors.Ink) }
        item {
            SettingCard(title = "到点未打卡自动提醒家人", done = data.familyPushEnabled && data.familyPushToken.isNotBlank(), earColor = PaperColors.Coral) {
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
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = PaperColors.Orange, contentColor = Color.White)
                ) { Text("保存令牌设置", fontWeight = FontWeight.Bold) }
                Text(
                    "说明：先微信关注\"PushPlus 推送加\"公众号，进入\"一对一推送\"复制你的 token 填到上面。",
                    fontSize = 13.sp, color = PaperColors.Sub
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("到点后多少分钟没打卡就提醒：", fontSize = 13.sp, color = PaperColors.Sub)
                    Spacer(Modifier.width(8.dp))
                    Text("${familyMinutes}", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        if (familyMinutes > 5) { familyMinutes -= 5; saveFamilySettings(context, familyToken, familyMinutes); afterChange(context) }
                    }) { Text("－", color = PaperColors.Orange, fontSize = 20.sp) }
                    TextButton(onClick = {
                        if (familyMinutes < 120) { familyMinutes += 5; saveFamilySettings(context, familyToken, familyMinutes); afterChange(context) }
                    }) { Text("＋", color = PaperColors.Orange, fontSize = 20.sp) }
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
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp)
            ) { Text("发一条测试通知", color = PaperColors.Orange, fontWeight = FontWeight.Bold) }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

/** 暖纸风格设置卡：顶部彩色标签耳 + 纸白卡身 */
@Composable
private fun SettingCard(title: String, done: Boolean, earColor: Color, content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = PaperColors.Card),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().background(earColor).padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
                    if (done) {
                        Spacer(Modifier.width(6.dp))
                        Icon(AppIcons.Check, null, tint = PaperColors.Pine, modifier = Modifier.size(14.dp))
                    }
                }
            }
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun SwitchSetting(title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(PaperColors.Card).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = PaperColors.Ink)
            Text(desc, fontSize = 13.sp, color = PaperColors.Sub)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = androidx.compose.material3.SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = PaperColors.Orange,
                uncheckedThumbColor = Color(0xFFB7A593),
                uncheckedTrackColor = Color(0xFFEFE3D2)
            )
        )
    }
}

/**
 * 时间选择：iOS 风格上下滚动的滚轮（24 小时制）。
 * 小时 0–23、分钟 00/10/20/30/40/50（十分钟一档），滚动停在哪就选哪个，不用记常用时间。
 */
@Composable
private fun TimeButton(label: String, minOfDay: Int, modifier: Modifier = Modifier, onPicked: (Int) -> Unit) {
    var showSheet by remember { mutableStateOf(false) }
    OutlinedButton(modifier = modifier, onClick = { showSheet = true }, shape = RoundedCornerShape(14.dp)) {
        Text("${label} " + TimeLogic.fmtMin(minOfDay), color = PaperColors.Ink)
    }
    if (showSheet) {
        AlertDialog(
            onDismissRequest = { showSheet = false },
            containerColor = PaperColors.Card,
            titleContentColor = PaperColors.Ink,
            textContentColor = PaperColors.Sub,
            shape = RoundedCornerShape(24.dp),
            title = { Text("选${label}时间", fontWeight = FontWeight.ExtraBold) },
            text = {
                TimeWheelPicker(
                    initialMin = minOfDay,
                    onChanged = { onPicked(it) }
                )
            },
            confirmButton = {
                TextButton(onClick = { showSheet = false }) {
                    Text("完成", color = PaperColors.Orange, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSheet = false }) { Text("取消", color = PaperColors.Sub) }
            }
        )
    }
}

/** 上下滚动的双列时间滚轮：左边小时（00–23），右边分钟（00/10/…/50）。 */
@Composable
private fun TimeWheelPicker(initialMin: Int, onChanged: (Int) -> Unit) {
    val hours = remember { (0..23).toList() }
    val minutes = remember { listOf(0, 10, 20, 30, 40, 50) }
    // 分钟取最近的十分钟档
    val initMinuteIdx = remember(initialMin) {
        val m = initialMin % 60
        minutes.indices.minByOrNull { kotlin.math.abs(minutes[it] - m) } ?: 0
    }
    val hourState = rememberLazyListState(initialFirstVisibleItemIndex = initialMin / 60)
    val minuteState = rememberLazyListState(initialFirstVisibleItemIndex = initMinuteIdx)
    var hour by remember { mutableStateOf(initialMin / 60) }
    var minuteIdx by remember { mutableStateOf(initMinuteIdx) }

    // 滚轮停稳后回调（snap 到中间那一行）
    LaunchedEffect(hourState) {
        snapshotFlow { hourState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (!scrolling) {
                    val h = hourState.firstVisibleItemIndex.coerceIn(0, 23)
                    if (h != hour) { hour = h; onChanged(h * 60 + minutes[minuteIdx]) }
                }
            }
    }
    LaunchedEffect(minuteState) {
        snapshotFlow { minuteState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (!scrolling) {
                    val i = minuteState.firstVisibleItemIndex.coerceIn(0, minutes.lastIndex)
                    if (i != minuteIdx) { minuteIdx = i; onChanged(hour * 60 + minutes[i]) }
                }
            }
    }

    Row(
        modifier = Modifier.fillMaxWidth().height(212.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WheelColumn(
            items = hours.map { "%02d".format(it) },
            state = hourState,
            modifier = Modifier.weight(1f)
        )
        Text(":", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
        WheelColumn(
            items = minutes.map { "%02d".format(it) },
            state = minuteState,
            modifier = Modifier.weight(1f)
        )
    }
}

/** 单列滚轮：固定行高 44dp，上下留白 2 行，中间高亮选中行。 */
@Composable
private fun WheelColumn(items: List<String>, state: androidx.compose.foundation.lazy.LazyListState, modifier: Modifier = Modifier) {
    val itemHeight = 44.dp
    val visibleRows = 5
    Box(modifier = modifier.height(itemHeight * visibleRows)) {
        // 选中行的高亮底
        Box(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(itemHeight)
                .clip(RoundedCornerShape(12.dp))
                .background(PaperColors.OrangeSoft)
        )
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = itemHeight * 2),
            flingBehavior = rememberSnapFlingBehavior(lazyListState = state)
        ) {
            items(items.size) { i ->
                val selected = state.firstVisibleItemIndex == i
                Box(
                    Modifier.fillMaxWidth().height(itemHeight),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        items[i],
                        fontSize = if (selected) 26.sp else 20.sp,
                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                        color = if (selected) PaperColors.Ink else PaperColors.Sub.copy(alpha = 0.65f)
                    )
                }
            }
        }
    }
}

/** 暖纸风小行动按钮 */
@Composable
private fun SmallAction(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        colors = ButtonDefaults.buttonColors(containerColor = PaperColors.Orange, contentColor = Color.White)
    ) { Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
}

/** 保存家人提醒的令牌与容忍分钟数 */
private fun saveFamilySettings(context: Context, token: String, minutes: Int) {
    MedRepository.updateSettings(context) {
        it.copy(familyPushToken = token, familyUncheckinMinutes = minutes)
    }
}

/** 佐证方式的短标签（历史/打卡记录上显示） */
private fun evidenceLabel(kind: String): String = when (kind) {
    EvidenceKind.PHOTO.name -> " · 已拍照"
    EvidenceKind.VOICE.name -> " · 已语音"
    else -> ""
}

/** 一键把小组件固定到桌面 */
private fun pinWidget(context: Context) {
    val app = context.applicationContext
    val mgr = AppWidgetManager.getInstance(app)
    val cn = ComponentName(app, MedWidgetReceiver::class.java)
    if (Build.VERSION.SDK_INT >= 26) {
        mgr.requestPinAppWidget(cn, null, null)
    } else {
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
        val overlay = if (Build.VERSION.SDK_INT >= 23) Settings.canDrawOverlays(context) else true
        listOf(lockScreen, backgroundStart, overlay).count { it } >= 2
    }.getOrDefault(true)
}

/** 权限体检卡里的单行状态 */
@Composable
private fun PermissionRow(name: String, granted: Boolean, why: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        if (granted) {
            Icon(AppIcons.Check, null, tint = PaperColors.Pine, modifier = Modifier.size(18.dp))
        } else {
            Icon(AppIcons.Cross, null, tint = Color(0xFFB3261E), modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(8.dp))
        Column {
            Text(name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = PaperColors.Ink)
            Text(why, fontSize = 12.sp, color = PaperColors.Sub)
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

/** 跳到本应用的系统"应用详情"页 */
private fun openAppDetailsSettings(context: Context) {
    val app = context.applicationContext
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + app.packageName))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { app.startActivity(intent) }
        .onFailure {
            runCatching {
                app.startActivity(Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
}
