package com.medcheck.app

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medcheck.app.data.EvidenceKind
import com.medcheck.app.data.MedKind
import com.medcheck.app.data.MedRepository
import com.medcheck.app.data.TimeLogic
import com.medcheck.app.reminder.AlarmScheduler
import com.medcheck.app.reminder.NotificationHelper
import com.medcheck.app.ui.AppIcons
import com.medcheck.app.ui.CheckInConfirmDialog
import com.medcheck.app.ui.PaperColors
import com.medcheck.app.ui.PillShape
import com.medcheck.app.ui.rememberPhotoCheckIn
import com.medcheck.app.widget.WidgetUpdater
import kotlinx.coroutines.delay

/**
 * 锁屏全屏打卡界面（v2.85 淡紫奶油风）：到点提醒时手机锁屏也会直接全屏弹出，
 * 不解锁就能点「拍照打卡」「普通打卡」或「稍后再说」。
 *
 * 主按钮 = 深墨蓝「拍照打卡」（可选、不强制）；次按钮 = 白底描边「普通打卡 · 仅记录时间」直接记录。
 */
class CheckInActivity : ComponentActivity() {

    companion object {
        const val EXTRA_SLOT_ID = "extra_slot_id"
        const val EXTRA_DATE = "extra_date"
        const val EXTRA_MED_ID = "extra_med_id"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 锁屏全屏提醒：仅在真的存在锁屏时要求盖在锁屏之上（showWhenLocked）；
        // 桌面/解锁状态下从通知误触进来时不占用 keyguard occlusion，避免部分 ROM 上覆盖在
        // 其它应用之上却没真正获得输入焦点。
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
        val locked = km?.isKeyguardLocked == true
        if (locked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else if (locked) {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            MedCheckTheme {
                LockCheckInScreen(
                    slotId = intent.getStringExtra(EXTRA_SLOT_ID),
                    date = intent.getStringExtra(EXTRA_DATE),
                    medId = intent.getStringExtra(EXTRA_MED_ID),
                    onClose = { finish() }
                )
            }
        }
    }
}

@Composable
private fun LockCheckInScreen(
    slotId: String?,
    date: String?,
    medId: String?,
    onClose: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val data = MedRepository.load(context)
    val slot = data.slots.firstOrNull { it.id == slotId }
    val day = date ?: TimeLogic.dateStr(TimeLogic.today())
    val med = medId?.let { id -> data.medicines.firstOrNull { it.id == id } }
        ?: slot?.defaultMedId?.let { id -> data.medicines.firstOrNull { it.id == id } }

    val isInjection = med?.kind == MedKind.INJECTION
    var showPhotoDialog by remember { mutableStateOf(false) }
    val isLate = slot != null && TimeLogic.isToday(day) && TimeLogic.todayMin() >= slot.endMin
    var doneMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(doneMsg) {
        if (doneMsg != null) {
            delay(1200)
            onClose()
        }
    }

    val photoLauncher = rememberPhotoCheckIn { _, _ ->
        val nowMed = med ?: slot?.defaultMedId?.let { id -> data.medicines.firstOrNull { it.id == id } }
        doneMsg = (if (isInjection) "打针已记录" else "吃药已记录") +
            (nowMed?.let { " · " + it.name } ?: "") + "（拍照打卡）"
    }

    // 淡紫白背景：顶部淡紫 → 中段粉白 → 底部淡紫蓝（与主界面同一套底色）
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFFF0EEFA), Color(0xFFF7F6FC), Color(0xFFEDEBFB))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        if (doneMsg != null) {
            // ===== 成功反馈页：绿色圆勾 + 文案 =====
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 32.dp)) {
                Box(
                    Modifier
                        .size(104.dp)
                        .shadow(18.dp, CircleShape, clip = false, ambientColor = Color(0x442BB673), spotColor = Color(0x442BB673))
                        .clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(Color(0xFF3CCB8C), Color(0xFF1FA463)))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(AppIcons.Check, contentDescription = "已完成", tint = Color.White, modifier = Modifier.size(54.dp))
                }
                Spacer(Modifier.height(24.dp))
                Text(
                    text = doneMsg ?: "",
                    style = MaterialTheme.typography.headlineMedium,
                    color = PaperColors.Ink,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "记录已保存，可以放心锁屏了",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = PaperColors.Sub
                )
            }
        } else {
            // ===== 打卡操作页：白色大圆角卡 =====
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .shadow(20.dp, RoundedCornerShape(32.dp), clip = false, ambientColor = Color(0x1F5B4B9A), spotColor = Color(0x1F5B4B9A))
                    .clip(RoundedCornerShape(32.dp))
                    .background(Color(0xFFFDFCFF))
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // 顶部：时段小胶囊
                Row(
                    Modifier
                        .clip(PillShape)
                        .background(if (isLate) Color(0xFFFFD9CC) else Color(0xFFEDE8FB))
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        AppIcons.Pill, null,
                        tint = if (isLate) Color(0xFFB4402B) else Color(0xFF6A4BC9),
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        slot?.name ?: "本次用药",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isLate) Color(0xFF9B3A24) else Color(0xFF4F3693)
                    )
                }
                Spacer(Modifier.height(18.dp))

                // 药品 / 注射徽标（渐变圆角方块）
                Box(
                    Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            if (isInjection) Brush.linearGradient(listOf(Color(0xFFCFC3FC), Color(0xFFB4A2F5)))
                            else Brush.linearGradient(listOf(Color(0xFFFFE675), Color(0xFFFDD24F)))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (isInjection) AppIcons.Syringe else AppIcons.Pill,
                        contentDescription = if (isInjection) "注射" else "药片",
                        tint = Color.White,
                        modifier = Modifier.size(36.dp)
                    )
                }
                Spacer(Modifier.height(14.dp))

                Text(
                    text = if (isInjection) "该打针了" else "该吃药了",
                    style = MaterialTheme.typography.headlineLarge,
                    color = PaperColors.Ink,
                    fontWeight = FontWeight.Bold
                )
                if (slot != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = TimeLogic.fmtMin(slot.startMin) + " – " + TimeLogic.fmtMin(slot.endMin),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF5F6678)
                    )
                }
                if (med != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = med.name + if (med.dose.isNotBlank()) " · " + med.dose else "",
                        fontSize = 18.sp,
                        color = PaperColors.Ink,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.height(24.dp))

                // 主行动（大按钮）：深墨蓝「拍照打卡」——先弹确认框（可留备注），再进自定义拍照页
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(80.dp)
                        .clip(PillShape)
                        .background(PaperColors.Action)
                        .clickable(enabled = slot != null) { showPhotoDialog = true }
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(AppIcons.CameraFill, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (isLate) "拍照补打卡" else "拍照打卡",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 21.sp
                        )
                        Text(
                            if (isLate) "补打卡留张照片 · 可选" else "可选 · 留存照片方便核对",
                            color = Color.White.copy(alpha = 0.82f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Icon(AppIcons.ArrowRight, contentDescription = null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.height(12.dp))
                // 次要入口：普通打卡，只记时间，直接完成
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .clip(PillShape)
                        .background(Color(0xFFFAF9FE))
                        .border(1.5.dp, Color(0xFF1E2230).copy(alpha = 0.72f), PillShape)
                        .clickable {
                            if (slot != null) {
                                val record = MedRepository.checkIn(context, day, slot, med)
                                afterLockCheckIn(context)
                                NotificationHelper.showDoneReceipt(context, record)
                                doneMsg = (if (isInjection) "打针已记录" else "吃药已记录") +
                                    (med?.let { " · " + it.name } ?: "") + "（普通打卡）"
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.History, contentDescription = null, tint = PaperColors.Ink, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.size(7.dp))
                        Text(
                            if (isLate) "普通补打卡 · 仅记录时间" else "普通打卡 · 仅记录时间",
                            fontSize = 17.sp, color = PaperColors.Ink, fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "稍后再说",
                    fontSize = 16.sp, color = PaperColors.Sub, fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(PillShape)
                        .clickable(onClick = onClose)
                        .padding(horizontal = 22.dp, vertical = 12.dp)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "超时补打卡也可以直接记录时间 · 照片仅保留 ${data.evidenceDays} 天",
                    fontSize = 12.sp,
                    color = PaperColors.Tertiary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }

    if (showPhotoDialog && slot != null) {
        CheckInConfirmDialog(
            slotName = slot.name,
            retainDays = data.evidenceDays,
            late = isLate,
            onStartPhoto = { note ->
                showPhotoDialog = false
                photoLauncher.launch(slot, day, note, med?.kind ?: MedKind.PILL)
            },
            onDone = { kind, _, note ->
                showPhotoDialog = false
                if (kind == EvidenceKind.NONE) {
                    val record = MedRepository.checkIn(context, day, slot, med, note = note)
                    afterLockCheckIn(context)
                    NotificationHelper.showDoneReceipt(context, record)
                    doneMsg = (if (isInjection) "打针已记录" else "吃药已记录") +
                        (med?.let { " · " + it.name } ?: "")
                }
            },
            onDismiss = { showPhotoDialog = false }
        )
    }
}

/** 打卡后的统一刷新：通知、闹钟、小组件一起更新。 */
private fun afterLockCheckIn(context: Context) {
    NotificationHelper.refreshActiveNotifications(context)
    AlarmScheduler.rescheduleAll(context)
    if (TimeLogic.dueStates(MedRepository.load(context)).isNotEmpty()) {
        AlarmScheduler.scheduleMinuteTick(context)
    } else {
        AlarmScheduler.cancelMinuteTick(context)
    }
    WidgetUpdater.updateAll(context)
}

/** 供 NotificationHelper 构造 full-screen intent 使用。 */
fun fullScreenCheckInIntent(context: Context, slotId: String, date: String, medId: String?): Intent =
    Intent(context, CheckInActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        putExtra(CheckInActivity.EXTRA_SLOT_ID, slotId)
        putExtra(CheckInActivity.EXTRA_DATE, date)
        putExtra(CheckInActivity.EXTRA_MED_ID, medId)
    }
