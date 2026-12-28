package com.medcheck.app.ui

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medcheck.app.data.AppData
import com.medcheck.app.data.MedRepository
import com.medcheck.app.reminder.VoiceAnnouncer
import com.medcheck.app.reminder.VoiceAudioStore
import com.medcheck.app.reminder.VoicePlayer
import com.medcheck.app.update.SelfUpdater
import kotlinx.coroutines.launch

/**
 * 设置 Tab（v2.85 淡紫奶油风，对齐《设置》参考稿与 UI 规范）：
 *  - 大标题「药记」+ 底部悬浮胶囊导航；
 *  - 提醒与权限：就绪/缺失状态 + 缺失项引导 + 5 个开关 + 音色分段 + 播报词 + 试听 + 自定义录音播报入口（二级抽屉）；
 *  - 照片保留：1 / 3 / 7 天分段胶囊；
 *  - 桌面与更新：小组件说明 + 4 格示意图 + 更新状态 + 检查更新。
 */
@Composable
fun SettingsTab(data: AppData) {
    val context = currentComposeContext()

    // —— 权限状态：每次回到页面自动重查 ——
    var hasNotifPermission by remember { mutableStateOf(true) }
    var fsGranted by remember { mutableStateOf(false) }
    var exactGranted by remember { mutableStateOf(true) }
    var miuiOk by remember { mutableStateOf(false) }
    var ttsOk by remember { mutableStateOf<Boolean?>(null) }
    var showMiuiSheet by remember { mutableStateOf(false) }
    var showVoiceSheet by remember { mutableStateOf(false) }

    fun refreshPermissions() {
        hasNotifPermission = if (Build.VERSION.SDK_INT >= 33) {
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        } else true
        fsGranted = checkFullScreenGranted(context)
        exactGranted = checkExactAlarmGranted(context)
        miuiOk = miuiSpecialPermissionsGranted(context)
    }

    DisposableEffect(Unit) {
        val lifecycle = (context as? androidx.lifecycle.LifecycleOwner)?.lifecycle
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) refreshPermissions()
        }
        lifecycle?.addObserver(obs)
        refreshPermissions()
        onDispose { lifecycle?.removeObserver(obs) }
    }
    LaunchedEffect(Unit) {
        runCatching {
            var engine: android.speech.tts.TextToSpeech? = null
            engine = android.speech.tts.TextToSpeech(context) { code ->
                ttsOk = code == android.speech.tts.TextToSpeech.SUCCESS
                runCatching { engine?.shutdown() }
            }
        }
    }

    val isMiui = remember {
        Build.MANUFACTURER.contains("xiaomi", true) || Build.MANUFACTURER.contains("redmi", true)
    }
    val permItems: List<Pair<String, Boolean>> = buildList {
        add("通知权限" to hasNotifPermission)
        add("准点提醒（闹钟和提醒·闹钟）" to exactGranted)
        add("锁屏全屏弹出（闹钟和提醒·全屏）" to fsGranted)
        if (isMiui && !miuiOk) add("小米后台权限（锁屏显示/后台弹出）" to miuiOk)
    }
    val missingCount = permItems.count { !it.second }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 页面大标题
        item {
            Text(
                "药记",
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                color = PaperColors.Ink,
                modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 8.dp)
            )
        }

        // ===== 卡一：提醒与权限 =====
        item {
            SettingsSurfaceCard {
                Text("提醒与权限", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
                Spacer(Modifier.height(8.dp))
                // 权限就绪 / 待开启状态行
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(if (missingCount == 0) PaperColors.Green else PaperColors.Error),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (missingCount == 0) AppIcons.Check else AppIcons.Cross,
                            contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (missingCount == 0) "提醒权限已就绪" else "有 $missingCount 项权限待开启",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (missingCount == 0) PaperColors.Pine else PaperColors.Error
                    )
                }
                if (missingCount > 0) {
                    Spacer(Modifier.height(8.dp))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFFFFF6EC))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        permItems.filter { !it.second }.forEach { (name, _) ->
                            Row(
                                Modifier.fillMaxWidth().height(48.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier.size(22.dp).clip(CircleShape).background(Color(0xFFFFE4D8)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(AppIcons.Cross, null, tint = PaperColors.CoralText, modifier = Modifier.size(13.dp))
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(name, fontSize = 14.sp, color = PaperColors.Ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "去开启",
                                    fontSize = 14.sp, fontWeight = FontWeight.Bold, color = PaperColors.CoralDeep,
                                    modifier = Modifier
                                        .clip(PillShape)
                                        .background(Color(0xFFFFE9DF))
                                        .clickable {
                                            when {
                                                name.startsWith("通知") -> openAppNotificationSettings(context)
                                                name.startsWith("准点") -> openExactAlarmSettings(context)
                                                name.startsWith("锁屏") -> openFullScreenSettings(context)
                                                else -> showMiuiSheet = true
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))

                SettingSwitchRow("持续提醒", data.keepReminderAfterWindow) { v ->
                    MedRepository.updateSettings(context) { it.copy(keepReminderAfterWindow = v) }
                    afterChange(context)
                }
                SettingSwitchRow("震动", data.vibrate) { v ->
                    MedRepository.updateSettings(context) { it.copy(vibrate = v) }
                    com.medcheck.app.reminder.NotificationHelper.ensureChannels(context)
                }
                SettingSwitchRow("响铃", data.sound) { v ->
                    MedRepository.updateSettings(context) { it.copy(sound = v) }
                    com.medcheck.app.reminder.NotificationHelper.ensureChannels(context)
                }
                SettingSwitchRow("锁屏全屏提醒", data.fullScreenCheckIn) { v ->
                    MedRepository.updateSettings(context) { it.copy(fullScreenCheckIn = v) }
                    afterChange(context)
                }
                SettingSwitchRow("语音播报", data.voiceAnnouncement) { v ->
                    MedRepository.updateSettings(context) { it.copy(voiceAnnouncement = v) }
                }

                // —— 语音播报展开区 ——
                if (data.voiceAnnouncement) {
                    if (!fsGranted && data.fullScreenCheckIn) {
                        TipRow("锁屏全屏弹出权限还没开，锁屏时可能弹不出来", action = "去开启") { openFullScreenSettings(context) }
                    }
                    if (!exactGranted) {
                        TipRow("准点提醒（闹钟和提醒）权限还没开", action = "去开启") { openExactAlarmSettings(context) }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("音色", fontSize = 16.sp, color = PaperColors.Ink, modifier = Modifier.width(72.dp))
                        SegmentedPills(
                            options = listOf("female" to "女声", "male" to "男声"),
                            selected = data.voiceGender,
                            onSelect = { g ->
                                MedRepository.updateSettings(context) { it.copy(voiceGender = g) }
                            },
                            selectedBg = Color(0xFFEFF8F2),
                            selectedFg = PaperColors.Pine,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (ttsOk == false) {
                        TipRow("系统语音引擎不可用，播报可能不响", action = "去设置") { openTtsSettings(context) }
                    }
                    VoiceDraftRow(data)
                    // 自定义录音播报入口
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { showVoiceSheet = true }
                            .padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("自定义录音播报", fontSize = 16.sp, color = PaperColors.Ink, modifier = Modifier.weight(1f))
                        val hasCustom = VoiceAudioStore.exists(context, data.voiceCustomAudio)
                        Text(
                            if (hasCustom) "已设置" else "未设置",
                            fontSize = 14.sp, color = PaperColors.Tertiary, fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.width(2.dp))
                        Icon(AppIcons.ChevronRight, null, tint = Color(0xFFB9BBC8), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // ===== 界面手感：默认普通清晰；放大触感仍遵循系统减少动态效果 =====
        item {
            SettingsSurfaceCard(color = Color(0xFFF0F8F4), elevation = 0.dp) {
                Text("界面手感", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
                Spacer(Modifier.height(4.dp))
                Text("普通模式，清晰阅读，不放大卡片。", fontSize = 14.sp, color = PaperColors.Sub)
                SettingSwitchRow("齿轮滚动手感", data.motionSwitches) { v ->
                    MedRepository.updateSettings(context) { it.copy(motionSwitches = v) }
                }
                Spacer(Modifier.height(10.dp))
                Text("卡片触感", fontSize = 16.sp, color = PaperColors.Ink)
                Spacer(Modifier.height(8.dp))
                SegmentedPills(
                    options = listOf(1f to "普通", 1.35f to "明显", 1.7f to "放大"),
                    selected = when { data.motionScale >= 1.6f -> 1.7f; data.motionScale >= 1.25f -> 1.35f; else -> 1f },
                    onSelect = { scale -> MedRepository.updateSettings(context) { it.copy(motionScale = scale) } },
                    selectedBg = PaperColors.Pine,
                    selectedFg = Color.White,
                    track = Color(0xFFE0EDE7),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Text(if (data.motionSwitches) "绿色表示已开启。滑动时按档位调整日期滚轮的透视与深度，松手回弹；时间流卡片保持平稳。实际震感取决于系统触感设置和减少动态效果。" else "已关闭日期滚轮的倾斜和松手回弹，时间流卡片保持平稳。", fontSize = 13.sp, color = Color(0xFF3A624F), lineHeight = 20.sp)
            }
        }

        // ===== 卡二：照片保留 =====
        item {
            SettingsSurfaceCard {
                Text("照片保留", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("照片保留", fontSize = 16.sp, color = PaperColors.Ink, modifier = Modifier.weight(1f))
                    SegmentedPills(
                        options = listOf(1 to "1天", 3 to "3天", 7 to "7天"),
                        selected = data.evidenceDays,
                        onSelect = { days ->
                            MedRepository.updateSettings(context) { it.copy(evidenceDays = days) }
                        },
                        selectedBg = Color(0xFFFFE680),
                        selectedFg = Color(0xFF6B4500),
                        track = Color(0xFFECECF2),
                        modifier = Modifier.width(176.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text("仅保存照片，到期自动清理", fontSize = 14.sp, color = PaperColors.Tertiary)
            }
        }

        // ===== 卡三：桌面与更新 =====
        item {
            SettingsSurfaceCard {
                Text("桌面与更新", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("桌面小组件", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = PaperColors.Ink)
                        Spacer(Modifier.height(6.dp))
                        Text("长按桌面空白处 ›", fontSize = 14.sp, color = PaperColors.Sub)
                        Text("小组件 › 药记", fontSize = 14.sp, color = PaperColors.Sub)
                    }
                    WidgetGridBadge()
                }
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(PaperColors.Divider))
                Spacer(Modifier.height(12.dp))
                UpdateRow()
            }
        }
    }

    if (showVoiceSheet) {
        VoiceAnnounceSheet(
            data = data,
            onDismiss = { showVoiceSheet = false }
        )
    }

    if (showMiuiSheet) {
        AlertDialogCompat(
            title = "小米手机的三步设置",
            body = "在应用详情里把「锁屏显示」「后台弹出界面」「显示悬浮窗」都设为允许，省电策略选「无限制」，再打开「自启动」。",
            confirmText = "去应用详情",
            onConfirm = {
                showMiuiSheet = false
                openAppDetailsSettings(context)
            },
            dismissText = "知道了",
            onDismiss = { showMiuiSheet = false },
            onDismissRequest = { showMiuiSheet = false }
        )
    }
}

/** 设置页通用的白色大圆角卡。 */
@Composable
private fun SettingsSurfaceCard(color: Color = Color(0xFFFCFBFE), elevation: androidx.compose.ui.unit.Dp = 12.dp, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .softCard(shape = RoundedCornerShape(28.dp), color = color, elevation = elevation)
            .padding(horizontal = 20.dp, vertical = 18.dp)
    ) { content() }
}

/** 设置页开关行：左侧标题，右侧薄荷绿开关，行间细分割线。 */
@Composable
private fun SettingSwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = PaperColors.Ink, modifier = Modifier.weight(1f))
        AppSwitch(checked = checked, onChange = onChange)
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(PaperColors.Divider))
}

@Composable
private fun TipRow(text: String, action: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(PaperColors.WarningBg.copy(alpha = 0.6f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(AppIcons.Cross, null, tint = PaperColors.WarningText, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, fontSize = 13.sp, color = PaperColors.WarningText, modifier = Modifier.weight(1f))
        Text(action, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PaperColors.WarningText, modifier = Modifier.clickable(onClick = onClick).padding(6.dp))
    }
}

/** 播报词一行：输入框 + 试听小胶囊。 */
@Composable
private fun VoiceDraftRow(data: AppData) {
    val context = currentComposeContext()
    var voiceDraft by remember(data.voiceCustomText) { mutableStateOf(data.voiceCustomText) }
    var msg by remember { mutableStateOf("") }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("播报词", fontSize = 16.sp, color = PaperColors.Ink, modifier = Modifier.width(64.dp))
        Box(Modifier.weight(1f)) {
            AppTextField(
                value = voiceDraft,
                onValueChange = { voiceDraft = it; msg = "" },
                placeholder = "该吃{药}了",
                singleLine = true,
                textSize = 16,
                bold = false,
                container = Color(0xFFF8F6FC),
                borderColor = Color(0xFFE2E0EF),
                modifier = Modifier
            )
        }
        Spacer(Modifier.width(8.dp))
        OutlinePillButton(
            text = "试听",
            onClick = {
                val trimmed = voiceDraft.trim()
                MedRepository.updateSettings(context) { it.copy(voiceCustomText = trimmed) }
                VoicePlayer.stop()
                VoiceAnnouncer.stop()
                val say = VoiceAnnouncer.previewText(MedRepository.load(context), trimmed)
                VoiceAnnouncer.speak(context, data.voiceGender, say) { _, reason ->
                    msg = if (reason.isBlank()) "" else reason
                }
            },
            height = 38.dp,
            fontSize = 14,
            border = Color(0xFFE2E0EF),
            contentPaddingHorizontal = 14.dp
        )
    }
    if (msg.isNotBlank()) {
        Text(msg, fontSize = 12.sp, color = PaperColors.Error, modifier = Modifier.padding(start = 64.dp, bottom = 4.dp))
    }
}

/** 桌面小组件的四格示意图。 */
@Composable
private fun WidgetGridBadge() {
    Box(
        Modifier
            .size(74.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFFF4F3F8))
            .border(1.dp, Color(0xFFE6E4EF), RoundedCornerShape(20.dp)),
        contentAlignment = Alignment.Center
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).border(1.5.dp, Color(0xFFB9BDD0), RoundedCornerShape(7.dp)))
                Box(Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).border(1.5.dp, Color(0xFFB9BDD0), RoundedCornerShape(7.dp)))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).border(1.5.dp, Color(0xFFB9BDD0), RoundedCornerShape(7.dp)))
                Box(Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(Color(0xFFFDFCFF)))
            }
        }
    }
}

/** 应用更新行：状态文字 + 「检查更新」小胶囊。 */
@Composable
private fun UpdateRow() {
    val context = currentComposeContext()
    var status by remember { mutableStateOf("已是最新 v" + SelfUpdater.currentVersionName(context)) }
    var updating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("应用更新", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = PaperColors.Ink, modifier = Modifier.weight(1f))
            Text(
                if (updating) "检查中…" else status,
                fontSize = 14.sp,
                color = PaperColors.Sub,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 8.dp)
            )
            OutlinePillButton(
                text = "检查更新",
                onClick = {
                    if (updating) return@OutlinePillButton
                    updating = true
                    status = "检查中…"
                    scope.launch {
                        SelfUpdater.checkAndInstall(context, { msg ->
                            status = msg.replace("✓", "").trim().removeSuffix("…")
                            if (msg.contains("✓") || msg.contains("失败") || msg.contains("请先") || msg.contains("下载完成")) updating = false
                        }) { }
                        updating = false
                    }
                },
                height = 38.dp,
                fontSize = 14,
                border = Color(0xFFE2E0EF),
                contentPaddingHorizontal = 16.dp,
                enabled = !updating
            )
        }
    }
}

/** 「自定义录音播报」二级底部抽屉：录音 / 试听 / 清除；未授权时引导授权。 */
@Composable
private fun VoiceAnnounceSheet(data: AppData, onDismiss: () -> Unit) {
    val context = currentComposeContext()
    var recState by remember { mutableStateOf("idle") }
    var recSecs by remember { mutableStateOf(0) }
    var recMsg by remember { mutableStateOf("") }
    var recErr by remember { mutableStateOf("") }
    var audioRecorder by remember { mutableStateOf<android.media.MediaRecorder?>(null) }
    var recFile by remember { mutableStateOf<String?>(null) }
    var permTick by remember { mutableStateOf(0) }
    val hasMicPerm = context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
    val requestMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permTick++ }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { audioRecorder?.stop() }
            runCatching { audioRecorder?.release() }
        }
    }
    LaunchedEffect(recState) {
        if (recState == "rec") {
            recSecs = 0
            while (recState == "rec") {
                kotlinx.coroutines.delay(1000)
                recSecs++
            }
        }
    }
    fun startRec() {
        val name = com.medcheck.app.reminder.EvidenceStore.newFileName("m4a")
        try {
            val r = if (Build.VERSION.SDK_INT >= 31) android.media.MediaRecorder(context) else @Suppress("DEPRECATION") android.media.MediaRecorder()
            r.setAudioSource(android.media.MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(android.media.MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AAC)
            r.setAudioSamplingRate(44100)
            r.setAudioEncodingBitRate(96000)
            r.setOutputFile(VoiceAudioStore.file(context, name).absolutePath)
            r.prepare(); r.start()
            audioRecorder = r
            recFile = name
            recState = "rec"
            recErr = ""
            recMsg = ""
        } catch (e: Exception) {
            recState = "err"
            recErr = "录音启动失败：${e.message ?: "未知错误"}"
        }
    }
    fun stopRec(save: Boolean) {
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
            if (save) {
                recState = "err"
                recErr = "录音太短，请再说一遍再点完成"
            }
        }
    }

    AppBottomSheet(onDismiss = onDismiss) {
        SheetTitle("自定义录音播报")
        Text(
            "录一段真人语音（如「妈妈，该吃药啦」），到点会优先播放录音；没录就用合成语音。",
            fontSize = 14.sp, color = PaperColors.Sub, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp)
        )
        val hasCustom = VoiceAudioStore.exists(context, data.voiceCustomAudio)
        when {
            !hasMicPerm -> {
                FilledPillButton(
                    text = "允许使用麦克风并开始录音",
                    onClick = { requestMic.launch(android.Manifest.permission.RECORD_AUDIO) },
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    bg = PaperColors.Action,
                    fontSize = 17
                )
            }
            recState == "rec" -> {
                Box(
                    Modifier
                        .fillMaxWidth().height(56.dp).clip(PillShape)
                        .background(PaperColors.Danger)
                        .clickable { stopRec(true) },
                    contentAlignment = Alignment.Center
                ) { Text("录音中 ${recSecs}秒… 点这里完成", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White) }
                Spacer(Modifier.height(10.dp))
                OutlinePillButton("取消录音", { stopRec(false) }, Modifier.fillMaxWidth(), height = 48.dp, fontSize = 16, border = Color(0xFFD8DCE8), bg = Color.White)
            }
            else -> {
                FilledPillButton(
                    text = if (hasCustom) "重新录一段" else "录一段播报",
                    onClick = { startRec() },
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    bg = PaperColors.Action,
                    fontSize = 17
                )
                if (hasCustom) {
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinePillButton(
                            "试听录音", {
                                VoiceAnnouncer.stop()
                                VoicePlayer.playOnce(context, data.voiceCustomAudio) { ok, reason ->
                                    recMsg = if (ok) "正在试听录音…" else reason
                                }
                            },
                            Modifier.weight(1f), height = 48.dp, fontSize = 16, border = Color(0xFFD8DCE8), bg = Color.White
                        )
                        OutlinePillButton(
                            "清除录音", {
                                VoicePlayer.stop()
                                VoiceAudioStore.delete(context, data.voiceCustomAudio)
                                MedRepository.updateSettings(context) { it.copy(voiceCustomAudio = "") }
                                recMsg = "已清除录音，改用合成语音"
                            },
                            Modifier.weight(1f), height = 48.dp, fontSize = 16, border = Color(0xFFE5DDE4), fg = PaperColors.CoralDeep, bg = Color.White
                        )
                    }
                }
            }
        }
        if (recMsg.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(recMsg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PaperColors.Pine, textAlign = TextAlign.Center)
        }
        if (recState == "err") {
            Spacer(Modifier.height(10.dp))
            Text(recErr, fontSize = 14.sp, color = PaperColors.Error, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(8.dp))
        OutlinePillButton("关闭", onDismiss, Modifier.fillMaxWidth(), height = 48.dp, fontSize = 16, border = Color(0xFFD8DCE8), bg = Color.White)
    }
}

/** 统一的居中弹窗（替代 Material AlertDialog，保证圆角/内边距一致）。 */
@Composable
fun AlertDialogCompat(
    title: String,
    body: String,
    confirmText: String,
    onConfirm: () -> Unit,
    dismissText: String? = "取消",
    onDismiss: (() -> Unit)? = null,
    onDismissRequest: () -> Unit,
    danger: Boolean = false,
    extraContent: (@Composable () -> Unit)? = null
) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismissRequest) {
        Column(
            Modifier
                .fillMaxWidth()
                .softCard(shape = RoundedCornerShape(28.dp), color = Color(0xFFFDFCFF), elevation = 16.dp)
                .padding(horizontal = 22.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink, textAlign = TextAlign.Center)
            if (body.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(body, fontSize = 15.sp, color = PaperColors.Sub, textAlign = TextAlign.Center, lineHeight = 22.sp)
            }
            if (extraContent != null) {
                Spacer(Modifier.height(12.dp))
                extraContent()
            }
            Spacer(Modifier.height(18.dp))
            if (dismissText != null && onDismiss != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier.weight(1f).height(50.dp).clip(PillShape)
                            .background(Color(0xFFFDFDFF))
                            .border(1.5.dp, Color(0xFFD8DCE8), PillShape)
                            .clickable { onDismiss() },
                        contentAlignment = Alignment.Center
                    ) { Text(dismissText, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink) }
                    Box(
                        Modifier.weight(1f).height(50.dp).clip(PillShape)
                            .background(if (danger) PaperColors.Danger else PaperColors.Action)
                            .clickable { onConfirm() },
                        contentAlignment = Alignment.Center
                    ) { Text(confirmText, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White) }
                }
            } else {
                FilledPillButton(
                    text = confirmText,
                    onClick = onConfirm,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    bg = if (danger) PaperColors.Danger else PaperColors.Action,
                    fontSize = 17
                )
            }
        }
    }
}
