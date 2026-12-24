package com.medcheck.app.ui

// v2.85「淡紫奶油 · 粉彩卡片」：全局外壳（悬浮胶囊底栏 + 页面切换动画）+ 今天 Tab 时间流 + 更新弹窗
// 其它三个 Tab 已拆分到 SettingsTab.kt / HistoryTab.kt / MedicinesTab.kt

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medcheck.app.data.AppData
import com.medcheck.app.data.EvidenceKind
import com.medcheck.app.data.MedKind
import com.medcheck.app.data.MedRepository
import com.medcheck.app.data.Medicine
import com.medcheck.app.data.SlotDayState
import com.medcheck.app.data.TimeLogic
import com.medcheck.app.reminder.EvidenceStore
import com.medcheck.app.reminder.NotificationHelper
import com.medcheck.app.update.SelfUpdater
import com.medcheck.app.widget.WidgetUpdater
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.YearMonth
import kotlin.math.roundToInt

/** 首页焦点：进行中 > 最近待服 > 超时未打卡 > 最后一个已完成 */
private fun focusState(states: List<SlotDayState>): SlotDayState? {
    val ordered = states.sortedBy { it.slot.startMin }
    return ordered.firstOrNull { it.isDue }
        ?: ordered.firstOrNull { it.isUpcoming }
        ?: ordered.firstOrNull { it.isOverdue }
        ?: ordered.lastOrNull()
}

/** 距离目标时刻还有多久（x分钟 / x时y分） */
private fun fmtRemain(targetEpochMillis: Long): String {
    val diff = (targetEpochMillis - System.currentTimeMillis()).coerceAtLeast(0L)
    val totalSec = diff / 1000L
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    return if (h > 0) "${h}小时${m}分" else "${m}分钟"
}

/** 已经过去多久 */
private fun fmtElapsed(elapsedMillis: Long): String {
    val totalMin = (elapsedMillis.coerceAtLeast(0L)) / 60_000L
    val h = totalMin / 60
    val m = totalMin % 60
    return if (h > 0) "${h}小时${m}分" else "${m}分钟"
}

/** 已打卡卡片绿色档位：按打卡先后越深越浓（同天共 1 顿用最深档）。 */
private fun doneToneIndex(states: List<SlotDayState>, st: SlotDayState): Int {
    val order = states.filter { it.isDone }.sortedBy { it.checkIn?.doneAt ?: 0L }.map { it.slot.id }
    val total = order.size
    val rank = order.indexOf(st.slot.id).coerceAtLeast(0)
    return if (total <= 1) 4 else (rank.toFloat() * 4f / (total - 1)).roundToInt()
}

/** 已完成薄荷绿的 5 档：0 最浅 … 4 最深。 */
private val DoneMintTones = listOf(
    Color(0xFFDBF5E8),
    Color(0xFFC6EFDC),
    Color(0xFFB3E9CF),
    Color(0xFFA1E2C1),
    Color(0xFF8FDAB5),
)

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
            NewVersionDialog(
                title = "发现新版本 v${info.versionName}",
                body = dlDetail.ifBlank { "正在连接下载源…" },
                progress = dlProgress,
                busy = true,
                onConfirm = {},
                onDismiss = null,
                onDismissRequest = {}
            )
        } else {
            NewVersionDialog(
                title = "发现新版本 v${info.versionName}",
                body = "是否下载并安装更新？下载过程会实时显示进度，完成后弹出系统安装界面，点「安装」即可。",
                progress = null,
                busy = false,
                onConfirm = {
                    autoUpdating = true
                    dlProgress = 0f
                    updateScope.launch {
                        val file = SelfUpdater.downloadApk(context, info) { p ->
                            dlProgress = p.percent / 100f
                            val eta = if (p.etaSec > 0) "，约剩 ${p.etaSec} 秒" else ""
                            dlDetail = "已下载 ${p.downloadedMB}/${p.totalMB}MB（${p.percent}%）· ${p.speedMB}MB/s${eta}"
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
                },
                onDismiss = { pendingUpdate = null },
                onDismissRequest = { pendingUpdate = null }
            )
        }
    }

    // 淡紫奶油底：顶部淡紫白渐变 → 中段粉白 → 底部淡紫蓝
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFFF0EEFA), Color(0xFFF7F6FC), Color(0xFFF1EFFA), Color(0xFFEAE8FA))
                )
            )
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val forward = targetState > initialState
                    val dir = if (forward) 1 else -1
                    (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it * dir / 8 }) togetherWith
                        (fadeOut(tween(180)) + slideOutHorizontally(tween(220)) { -it * dir / 10 })
                },
                label = "tab",
                modifier = Modifier.weight(1f)
            ) { t ->
                when (t) {
                    0 -> TodayTab(data, nowMillis)
                    1 -> MedicinesTab(data)
                    2 -> HistoryTab(data)
                    else -> SettingsTab(data)
                }
            }
        }

        // ===== 悬浮胶囊底部导航 =====
        FloatingBottomNav(
            tab = tab,
            onSelect = { tab = it },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

/** 新版更新弹窗（带可选进度条）。 */
@Composable
private fun NewVersionDialog(
    title: String,
    body: String,
    progress: Float?,
    busy: Boolean,
    onConfirm: () -> Unit,
    onDismiss: (() -> Unit)?,
    onDismissRequest: () -> Unit
) {
    AlertDialogCompat(
        title = title,
        body = body,
        confirmText = if (busy) "下载中…" else "下载安装",
        onConfirm = onConfirm,
        dismissText = if (onDismiss != null) "暂不" else null,
        onDismiss = onDismiss,
        onDismissRequest = onDismissRequest,
        extraContent = if (progress != null) {
            {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(PillShape)
                        .background(Color(0xFFECEAF6))
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                            .height(10.dp)
                            .clip(PillShape)
                            .background(Brush.horizontalGradient(listOf(PaperColors.Lavender, PaperColors.Violet)))
                    )
                }
            }
        } else null
    )
}

/** 底部悬浮胶囊导航：白底 + 柔投影；选中项：浅紫底圆形/胶囊 + 实心紫色图标 + 深紫文字。 */
@Composable
private fun FloatingBottomNav(
    tab: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    // 每项：未选中图标 / 选中图标 / 标签
    data class NavItem(val label: String, val idle: ImageVector, val active: ImageVector)
    val items = listOf(
        NavItem("今天", AppIcons.Calendar, AppIcons.HomeFill),
        NavItem("药品", AppIcons.BagOutline, AppIcons.BagFill),
        NavItem("历史", AppIcons.History, AppIcons.HistoryFill),
        NavItem("设置", AppIcons.Settings, AppIcons.SettingsFill),
    )
    Box(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(74.dp)
                .shadow(18.dp, PillShape, clip = false, ambientColor = Color(0x1F1E2230), spotColor = Color(0x1F1E2230))
                .clip(PillShape)
                .background(Color(0xFFFDFCFF))
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { i, item ->
                val selected = tab == i
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(role = Role.Tab) { onSelect(i) },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Box(
                            Modifier
                                .width(64.dp)
                                .height(40.dp)
                                .clip(PillShape)
                                .background(if (selected) Color(0xFFE9E3FA) else Color.Transparent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (selected) item.active else item.idle,
                                contentDescription = item.label,
                                tint = if (selected) Color(0xFF6F4EDB) else Color(0xFFA4A7B8),
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            item.label,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color(0xFF2E2358) else Color(0xFF8E91A6)
                        )
                    }
                }
            }
        }
    }
}

// ===================== 今天：时间流（5 天轻日历 + 竖直时间轴 + 粉彩卡片） =====================

@Composable
private fun TodayTab(data: AppData, nowMillis: Long) {
    val context = LocalContext.current
    val today = TimeLogic.today()

    // 5 天轻日历：前两天 / 今天 / 后两天
    val stripDays = remember(today) { (0L..4L).map { today.plusDays(it - 2) } }
    var pickedDate by remember(today) { mutableStateOf(today) }
    val isToday = pickedDate == today
    val dateStr = TimeLogic.dateStr(pickedDate)
    val nowMin = when {
        isToday -> TimeLogic.todayMin()
        pickedDate.isBefore(today) -> 24 * 60 - 1
        else -> 0
    }
    val states = remember(data, dateStr, nowMin, nowMillis / 60_000) {
        TimeLogic.statesOn(data, dateStr, nowMin).sortedBy { it.slot.startMin }
    }
    val focus = remember(states) { focusState(states) }
    val weekNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    var dialogSlot by remember { mutableStateOf<SlotDayState?>(null) }
    var viewPhoto by remember { mutableStateOf<String?>(null) }
    val photoLauncher = rememberPhotoCheckIn { _, _ ->
        afterChange(context)
        android.widget.Toast.makeText(context, "已记录 · 拍照打卡", android.widget.Toast.LENGTH_LONG).show()
    }

    fun medOf(st: SlotDayState): Medicine? =
        st.slot.defaultMedId?.let { id -> data.medicines.firstOrNull { it.id == id } }

    fun directCheckIn(st: SlotDayState) {
        val record = MedRepository.checkIn(context, st.date, st.slot, medOf(st))
        afterChange(context)
        NotificationHelper.showDoneReceipt(context, record)
        android.widget.Toast.makeText(
            context,
            "已记录 · ${st.slot.name}" + (if (record.late) "（补打卡）" else ""),
            android.widget.Toast.LENGTH_SHORT
        ).show()
    }

    // 焦点卡两个动作：准时直接执行（拍照直进相机 / 普通直接记录）；超时先弹补打卡/备注弹窗
    val onPhotoAction: (SlotDayState) -> Unit = { st ->
        if (st.isOverdue) dialogSlot = st
        else photoLauncher.launch(st.slot, st.date, "", medOf(st)?.kind ?: MedKind.PILL)
    }
    val onNormalAction: (SlotDayState) -> Unit = { st ->
        if (st.isOverdue) dialogSlot = st else directCheckIn(st)
    }

    val listState = rememberLazyListState()
    // 打开/切换日期时定位到焦点卡；每分钟刷新不重新定位
    LaunchedEffect(pickedDate, states.size) {
        val idx = states.indexOfFirst { it === focus }
        if (idx >= 0) listState.scrollToItem(2 + idx)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 126.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // —— 标题行：大标题 + 完成进度胶囊 ——
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 4.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (isToday) "今日用药" else "${pickedDate.monthValue}月${pickedDate.dayOfMonth}日用药",
                    fontSize = 30.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink,
                    modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (states.isNotEmpty()) {
                    val doneCnt = states.count { it.isDone }
                    val finished = doneCnt == states.size
                    Row(
                        Modifier
                            .clip(PillShape)
                            .background(Color(0xFFECEBF3))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "$doneCnt/${states.size}",
                            fontSize = 17.sp, fontWeight = FontWeight.Bold,
                            color = if (finished) PaperColors.Pine else Color(0xFF2F8F6B)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text("已完成", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color(0xFF5E6274))
                    }
                }
            }
        }

        // —— 5 天轻日历 ——
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 4.dp)
            ) {
                stripDays.forEach { d ->
                    val sel = d == pickedDate
                    val past = d.isBefore(today)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                if (sel) Brush.verticalGradient(listOf(Color(0xFFA893F5), Color(0xFF8B7BEF)))
                                else androidx.compose.ui.graphics.SolidColor(Color(0xE8EEEDF3))
                            )
                            .clickable { pickedDate = d }
                            .padding(vertical = 9.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            if (d == today) "今天" else weekNames[d.dayOfWeek.value - 1],
                            fontSize = 12.sp,
                            fontWeight = if (sel) FontWeight.Medium else FontWeight.Medium,
                            color = if (sel) Color.White.copy(alpha = 0.95f) else Color(0xFF5A5E70)
                        )
                        Text(
                            "${d.dayOfMonth}",
                            fontSize = 20.sp, fontWeight = FontWeight.Bold,
                            color = if (sel) Color.White else PaperColors.Ink
                        )
                        Spacer(Modifier.height(3.dp))
                        val doneOn = remember(data, d) {
                            val ds = TimeLogic.dateStr(d)
                            statesOnDay(data, ds).let { list ->
                                val total = list.size
                                val done = list.count { it.isDone }
                                when {
                                    total == 0 -> "none"
                                    done == total -> "full"
                                    done > 0 -> "part"
                                    else -> "none"
                                }
                            }
                        }
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        sel -> Color.White
                                        doneOn == "full" -> Color(0xFF2BB673)
                                        doneOn == "part" -> Color(0xFF2BB673)
                                        past -> Color(0xFFC9CAD6)
                                        else -> Color(0xFFC9CAD6)
                                    }
                                )
                        )
                    }
                }
            }
        }

        if (states.isEmpty()) {
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .softCard(shape = RoundedCornerShape(26.dp), color = Color(0xFFFCFBFE), elevation = 10.dp)
                        .padding(horizontal = 24.dp, vertical = 28.dp)
                ) {
                    Text("还没有设置时段", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
                    Spacer(Modifier.height(6.dp))
                    Text("去「药品」页添加每天的吃药/打针时段，到点药记会提醒你。", fontSize = 15.sp, color = PaperColors.Sub)
                }
            }
        } else {
            itemsIndexed(states, key = { _, s -> s.slot.id }) { i, st ->
                val isFocus = st === focus
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    // 左：时间轴列（时间 + 节点 + 竖线）
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(52.dp).padding(top = 10.dp, bottom = 10.dp)
                    ) {
                        Text(
                            TimeLogic.fmtMin(st.slot.startMin),
                            fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            color = if (st.isDone || st.isDue)

                                PaperColors.Ink else Color(0xFF4F5366),
                            maxLines = 1
                        )
                        Spacer(Modifier.height(8.dp))
                        Box(
                            Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        st.isDone -> Color(0xFFC7C3D9)
                                        st.isOverdue -> Color(0xFFE8735A)
                                        st.isDue -> Color(0xFF6A4CE8)
                                        else -> Color(0xFFD4D3E2)
                                    }
                                )
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            Modifier
                                .width(2.dp)
                                .fillMaxHeight()
                                .background(if (i == states.lastIndex) Color.Transparent else Color(0xFFE2E0EE))
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.weight(1f)) {
                        val med = medOf(st)
                        when {
                            st.isDone -> DoneTimelineCard(
                                st = st, mint = DoneMintTones[doneToneIndex(states, st)],
                                isFocus = isFocus, evidenceDays = data.evidenceDays,
                                onPhoto = { viewPhoto = it }
                            )
                            isToday && (st.isDue || st.isOverdue) && isFocus -> FocusActionCard(
                                st = st, med = med, data = data, nowMillis = nowMillis,
                                onPhotoAction = onPhotoAction, onNormalAction = onNormalAction
                            )
                            isToday && st.isDue -> DueNowCard(st, med) { directCheckIn(st) }
                            isToday && st.isOverdue -> OverdueNowCard(st, med) { dialogSlot = st }
                            !isToday && st.isOverdue -> MissedDayCard(st, med)
                            else -> UpcomingTimelineCard(st, med, isFocus, isToday)
                        }
                    }
                }
            }
            // 今天全部打完卡的收尾卡
            if (isToday && states.all { it.isDone }) {
                item { CompletedAllCard(states.size) }
            }
        }
        item { Spacer(Modifier.height(6.dp)) }
    }

    // 超时补打卡弹窗 / 拍照确认弹窗
    dialogSlot?.let { st ->
        CheckInConfirmDialog(
            slotName = st.slot.name,
            retainDays = data.evidenceDays,
            late = st.isOverdue,
            onDone = { kind, _, note ->
                dialogSlot = null
                val record = MedRepository.checkIn(
                    context, st.date, st.slot, medOf(st),
                    note = note,
                    evidenceKind = if (kind == EvidenceKind.PHOTO) EvidenceKind.PHOTO.name else EvidenceKind.NONE.name,
                    evidenceFile = ""
                )
                afterChange(context)
                NotificationHelper.showDoneReceipt(context, record)
                android.widget.Toast.makeText(
                    context,
                    "已记录 · ${st.slot.name}" + (if (record.late) "（补打卡）" else "") + " · 普通打卡",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            },
            onDismiss = { dialogSlot = null },
            onStartPhoto = { note ->
                dialogSlot = null
                photoLauncher.launch(st.slot, st.date, note, medOf(st)?.kind ?: MedKind.PILL)
            }
        )
    }

    // 查看大图（仅首页已打卡卡/前两天历史卡可点）
    viewPhoto?.let { fileName ->
        val bmp = remember(fileName) {
            runCatching {
                android.graphics.BitmapFactory.decodeFile(EvidenceStore.file(context, fileName).absolutePath)
            }.getOrNull()
        }
        androidx.compose.ui.window.Dialog(onDismissRequest = { viewPhoto = null }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .softCard(shape = RoundedCornerShape(28.dp), color = Color(0xFFFDFCFF), elevation = 16.dp)
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("当时的照片", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                if (bmp != null) {
                    androidx.compose.foundation.Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "打卡照片大图",
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)),
                        contentScale = ContentScale.FillWidth
                    )
                } else {
                    Text("照片已过期删除（保留 ${data.evidenceDays} 天）", fontSize = 15.sp, color = PaperColors.Sub)
                }
                Spacer(Modifier.height(14.dp))
                FilledPillButton("关闭", { viewPhoto = null }, Modifier.fillMaxWidth(), bg = Color(0xFFF4F3F9), fg = PaperColors.Ink, height = 48.dp, fontSize = 17)
            }
        }
    }
}

/** 某一天的启用时段状态（用于日历小圆点）。 */
private fun statesOnDay(data: AppData, d: String): List<SlotDayState> =
    TimeLogic.statesOn(data, d, 24 * 60 - 1)

/**
 * 焦点行动卡（v2.85 参考稿核心）：
 *  - 浅柠檬黄大圆角卡（超时用浅珊瑚底），柔投影；
 *  - 顶部左侧：小胶囊徽标（时钟/太阳图标 + 「HH:MM 当前打卡」或「已超时 X」）；右侧 3D 药片插画；
 *  - 药品名 / 时段名 28sp 加粗 + 剂量·备注；
 *  - 底部双按钮：深墨蓝主按钮「拍照打卡」占约 2/3 宽（weight 2），白底描边「普通打卡」占 1/3（weight 1）；副文小字在按钮下。
 */
@Composable
private fun FocusActionCard(
    st: SlotDayState,
    med: Medicine?,
    data: AppData,
    nowMillis: Long,
    onPhotoAction: (SlotDayState) -> Unit,
    onNormalAction: (SlotDayState) -> Unit
) {
    val overdue = st.isOverdue
    val isInjection = med?.kind == MedKind.INJECTION
    val bgTop = if (overdue) Color(0xFFFFD9CC) else Color(0xFFFFEE9E)
    val bgBottom = if (overdue) Color(0xFFFFCDBF) else Color(0xFFFFE47C)
    val chipBg = if (overdue) Color(0xFFFFC4B4) else Color(0xFFFCE18B)
    val chipFg = if (overdue) Color(0xFF9A2E1C) else Color(0xFF3B2C05)

    val title = med?.name ?: st.slot.name
    val doseLine: String = when {
        med != null -> buildString {
            append(med.dose.ifBlank { if (isInjection) "按医嘱注射" else "按医嘱服用" })
            if (med.note.isNotBlank()) append(" · ${med.note}")
            if (med.name != st.slot.name) append(" · ${st.slot.name}")
        }
        else -> "到点再选药 · ${st.slot.name}"
    }
    val timeRange = TimeLogic.fmtMin(st.slot.startMin) + " – " + TimeLogic.fmtMin(st.slot.endMin)

    Box(
        Modifier
            .fillMaxWidth()
            .shadow(16.dp, RoundedCornerShape(28.dp), clip = false, ambientColor = if (overdue) Color(0x33D5674E) else Color(0x2EEFCB47), spotColor = if (overdue) Color(0x33D5674E) else Color(0x30EFCB47))
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
            .padding(start = 18.dp, end = 16.dp, top = 16.dp, bottom = 16.dp)
    ) {
        Column {
            // 顶部行：状态小胶囊 + 3D 药品插画
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Row(
                    Modifier
                        .padding(top = 4.dp)
                        .clip(PillShape)
                        .background(chipBg)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (overdue) AppIcons.History else AppIcons.Sun,
                        null, tint = chipFg, modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = buildString {
                            append(st.slot.name)
                            append(" ")
                            if (overdue) {
                                append(TimeLogic.fmtMin(st.slot.startMin))
                                append(" 超时未打卡")
                            } else {
                                append(TimeLogic.fmtMin(st.slot.startMin))
                                append(" 当前打卡")
                            }
                        },
                        fontSize = 15.sp, fontWeight = FontWeight.Bold, color = chipFg, maxLines = 1
                    )
                }
                Spacer(Modifier.weight(1f))
                PillsIllustration(injection = isInjection, size = 86.dp)
            }
            Spacer(Modifier.height(4.dp))
            // 药品名（如果绑定药与时段名不同，先显示药名，时段名已在胶囊中）
            Text(
                title,
                fontSize = 29.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                doseLine,
                fontSize = 18.sp, fontWeight = FontWeight.Medium, color = Color(0xFF2B2A3C),
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    timeRange,
                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF2B2A3C),
                    modifier = Modifier
                        .clip(PillShape)
                        .background(if (overdue) Color(0x55FFE3D8) else Color(0x66FFF3B8))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (overdue) "已超时 ${fmtElapsed(nowMillis - TimeLogic.endOf(TimeLogic.today(), st.slot))}，补上记录今天就完整了"
                    else "还剩 ${fmtRemain(TimeLogic.endOf(TimeLogic.today(), st.slot))} 结束",
                    fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF4A3B0C)
                )
            }
            Spacer(Modifier.height(16.dp))

            // 双按钮：主（深墨蓝，weight 2）/ 次（描边白底，weight 1）
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // —— 主按钮：拍照打卡 ——
                Box(
                    Modifier
                        .weight(2f)
                        .height(74.dp)
                        .clip(PillShape)
                        .background(PaperColors.Action)
                        .clickable(role = Role.Button) { onPhotoAction(st) },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(AppIcons.CameraFill, null, tint = Color.White, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(7.dp))
                            Text(if (overdue) "拍照补打卡" else "拍照打卡", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            if (overdue) "补打卡留张照片 · 可选" else "可选 · 留存照片方便核对",
                            fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.86f), maxLines = 1
                        )
                    }
                }
                // —— 次按钮：普通打卡 ——
                Box(
                    Modifier
                        .weight(1f)
                        .height(74.dp)
                        .clip(PillShape)
                        .background(Color.White.copy(alpha = 0.72f))
                        .border(1.5.dp, PaperColors.Action, PillShape)
                        .clickable(role = Role.Button) { onNormalAction(st) },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (overdue) "普通补打卡" else "普通打卡", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink, maxLines = 1)
                        Spacer(Modifier.height(3.dp))
                        Text("仅记录时间", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF4E4E5E), maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(9.dp))
            Text(
                "照片可选留存 ${data.evidenceDays} 天，不拍照也能直接打卡",
                fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF5B4B1E),
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * 3D 药片 / 针筒插画（矢量渐变绘制的 3D 胶囊，含黄色高光与投影）。
 * 不依赖位图资源，用于首页焦点卡右上角。
 */
@Composable
private fun PillsIllustration(injection: Boolean, size: androidx.compose.ui.unit.Dp) {
    if (injection) {
        Box(
            Modifier
                .size(size)
                .shadow(10.dp, CircleShape, clip = false, ambientColor = Color(0x223D2F8A), spotColor = Color(0x223D2F8A))
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Color(0xFFE5DEFF), Color(0xFFC7B6FA)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(AppIcons.Syringe, null, tint = Color(0xFF5B3FBF), modifier = Modifier.size(size * 0.56f))
        }
    } else {
        // 斜放胶囊：白色下半段 + 柠檬黄上半段 + 高光
        Box(
            Modifier
                .size(size)
                .rotate(38f),
            contentAlignment = Alignment.Center
        ) {
            // 胶囊整体阴影
            Box(
                Modifier
                    .width(size * 0.94f)
                    .height(size * 0.48f)
                    .shadow(8.dp, PillShape, clip = true, ambientColor = Color(0x55C99A00), spotColor = Color(0x55C99A00))
                    .clip(PillShape)
                    .background(
                        Brush.linearGradient(
                            0f to Color(0xFFF7C948),
                            0.48f to Color(0xFFFFD75E),
                            0.52f to Color(0xFFF6F3EE),
                            1f to Color(0xFFDCD8D0)
                        )
                    )
            )
            // 顶部高光条
            Box(
                Modifier
                    .width(size * 0.62f)
                    .height(size * 0.07f)
                    .clip(PillShape)
                    .background(Color.White.copy(alpha = 0.55f))
            )
        }
        // 立体光斑
        Box(
            Modifier
                .size(size * 0.3f)
                .rotate(38f)
        )
    }
}

/** 进行中但非焦点的紧凑卡（简版：链接到打卡提示）。 */
@Composable
private fun DueNowCard(st: SlotDayState, med: Medicine?, onCheck: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .softCard(shape = RoundedCornerShape(26.dp), color = Color(0xFFFFF0A0), elevation = 10.dp)
            .clickable(onClick = onCheck)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                st.slot.name + " · 进行中",
                fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF4A3A08)
            )
            Spacer(Modifier.height(3.dp))
            Text(med?.name ?: st.slot.name, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
            Spacer(Modifier.height(2.dp))
            Text(
                "现在该吃了 · 点这里直接记录时间",
                fontSize = 13.sp, color = Color(0xFF5C4A14), fontWeight = FontWeight.Medium
            )
        }
        Box(
            Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(PaperColors.Action),
            contentAlignment = Alignment.Center
        ) {
            Icon(AppIcons.Check, "现在打卡", tint = Color.White, modifier = Modifier.size(22.dp))
        }
    }
}

/** 超时未打卡的紧凑卡：浅珊瑚底，点「补打卡」打开补打卡弹窗（可留备注，拍照或普通）。 */
@Composable
private fun OverdueNowCard(st: SlotDayState, med: Medicine?, onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .softCard(shape = RoundedCornerShape(26.dp), color = Color(0xFFFFE0D4), elevation = 8.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(st.slot.name, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
            Spacer(Modifier.height(3.dp))
            Text(
                "已超时未打卡 · " + (med?.name ?: "到点再选药"),
                fontSize = 13.sp, color = Color(0xFF9B3A24), fontWeight = FontWeight.Medium
            )
        }
        Box(
            Modifier
                .clip(PillShape)
                .background(PaperColors.Action)
                .clickable(onClick = onOpen)
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            Text("补打卡", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}

/** 查看过去某天：当天没打上卡。 */
@Composable
private fun MissedDayCard(st: SlotDayState, med: Medicine?) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(PaperColors.Muted)
            .padding(horizontal = 18.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "${st.slot.name}  " + TimeLogic.fmtMin(st.slot.startMin) + " – " + TimeLogic.fmtMin(st.slot.endMin),
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF6B6F84)
            )
            Spacer(Modifier.height(4.dp))
            Text(med?.name ?: "到点再选药", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4A4F63))
        }
        Text("未打卡", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF878A9E))
    }
}

/** 还没到时间的时段：灰紫弱化底，只显示时间胶囊 + 药品、剂量，不放任何按钮。 */
@Composable
private fun UpcomingTimelineCard(st: SlotDayState, med: Medicine?, isFocus: Boolean, isToday: Boolean) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFFF0F0F6), Color(0xFFECECF4))))
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .clip(PillShape)
                    .background(Color(0xFFE4E4EE))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(AppIcons.History, null, tint = Color(0xFF6E7086), modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    TimeLogic.fmtMin(st.slot.startMin) + " – " + TimeLogic.fmtMin(st.slot.endMin),
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF55586C)
                )
            }
            Spacer(Modifier.weight(1f))
            Text(st.slot.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF6E7086), maxLines = 1)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                med?.name ?: "到点再选药",
                fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color(0xFF3A3E52),
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
            )
            if (med != null && med.dose.isNotBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(med.dose, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color(0xFF5D6177), maxLines = 1)
            }
        }
        if (isFocus && isToday) {
            Spacer(Modifier.height(6.dp))
            Text(
                "还有 ${fmtRemain(TimeLogic.startOf(TimeLogic.today(), st.slot))} 到点 · 到点会准时提醒",
                fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF6F6A8E)
            )
        }
    }
}

/**
 * 已打卡卡（v2.85 参考稿）：薄荷绿底大圆角；
 * 顶部左侧绿色圆勾 + 「HH:MM 已打卡」浅绿胶囊；
 * 中间大号药名 + 剂量·备注；
 * 右侧 88dp 圆角照片缩略图（有照片时，可点开看大图；无照片显示「未拍照 · 仅记录时间」小字）；
 * 底部右侧打卡时间（若有照片，时间显示在缩略图下方右侧）。
 */
@Composable
private fun DoneTimelineCard(
    st: SlotDayState,
    mint: Color,
    isFocus: Boolean,
    evidenceDays: Int,
    onPhoto: (String) -> Unit
) {
    val context = LocalContext.current
    val rec = st.checkIn ?: return
    val hasPhoto = rec.evidenceKind == EvidenceKind.PHOTO.name && rec.evidenceFile.isNotBlank()
    val bmp = if (hasPhoto) {
        remember(rec.evidenceFile) {
            runCatching {
                android.graphics.BitmapFactory.decodeFile(EvidenceStore.file(context, rec.evidenceFile).absolutePath)
            }.getOrNull()
        }
    } else null
    val shape = RoundedCornerShape(26.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .softCard(shape = shape, color = mint, elevation = 10.dp)
            .padding(start = 16.dp, end = 14.dp, top = 14.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Column(Modifier.weight(1f)) {
            // 顶部：绿色勾 + 时段 + 已打卡时间胶囊
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(PaperColors.Green),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(AppIcons.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(8.dp))
                Row(
                    Modifier
                        .weight(1f, fill = false)
                        .clip(PillShape)
                        .background(Color.White.copy(alpha = 0.42f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${rec.slotName} 已打卡${TimeLogic.fmtTime(rec.doneAt)}" + (if (rec.late) " · 补" else ""),
                        fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D3B2E),
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                rec.medName.ifBlank { st.slot.name },
                fontSize = 23.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                rec.medDose.ifBlank { if (rec.late) "补打卡记录" else "已按时服药" } + (if (rec.late && rec.note.isNotBlank()) " · 备注：${rec.note}" else ""),
                fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color(0xFF3F554C),
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(10.dp))
            // 底部行：药名剂量 · 补打卡小胶囊
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!hasPhoto) {
                    Text("未拍照 · 仅记录时间", fontSize = 12.sp, color = Color(0xFF4C6B5F), fontWeight = FontWeight.Medium)
                } else if (bmp == null) {
                    Text("照片已随保留期清理（$evidenceDays 天）", fontSize = 12.sp, color = Color(0xFF4C6B5F), fontWeight = FontWeight.Medium)
                } else {
                    Text("已拍照留存 · 点右侧查看", fontSize = 12.sp, color = Color(0xFF4C6B5F), fontWeight = FontWeight.Medium)
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        // 右侧：照片缩略图（可点开看大图）；无照片时显示大号打卡时间
        Column(horizontalAlignment = Alignment.End) {
            if (bmp != null) {
                Box(
                    Modifier
                        .size(84.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onPhoto(rec.evidenceFile) }
                        .semantics { contentDescription = "打卡照片" }
                ) {
                    androidx.compose.foundation.Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    TimeLogic.fmtTime(rec.doneAt),
                    fontSize = 21.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink
                )
            } else {
                Text(
                    TimeLogic.fmtTime(rec.doneAt),
                    fontSize = 21.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink,
                    modifier = Modifier.padding(top = 22.dp)
                )
            }
        }
    }
}

/** 今天全部打完卡后的收尾卡：薄荷绿安心提示。 */
@Composable
private fun CompletedAllCard(total: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .softCard(shape = RoundedCornerShape(24.dp), color = Color(0xFFE4F6EE), elevation = 6.dp)
            .padding(horizontal = 18.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(30.dp).clip(CircleShape).background(PaperColors.GreenDeep),
            contentAlignment = Alignment.Center
        ) {
            Icon(AppIcons.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text("今天 $total 顿都记好了，安心休息", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PaperColors.Pine)
    }
}
