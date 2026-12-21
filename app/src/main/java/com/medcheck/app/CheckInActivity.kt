package com.medcheck.app

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.medcheck.app.widget.WidgetUpdater
import kotlinx.coroutines.delay

/**
 * 锁屏全屏打卡界面：到点提醒时，手机锁屏也会直接全屏弹出这个界面，
 * 不解锁就能点「打卡」或「稍后再说」。
 *
 * 通过 full-screen intent 触发（见 NotificationHelper.showDueNotification），
 * 仅当手机处于锁屏状态时系统才会真正全屏弹出；解锁状态则降级为普通通知。
 * v2.8：暖米纸感「药盒抽屉」风格，与主界面一致。
 */
class CheckInActivity : ComponentActivity() {

    companion object {
        const val EXTRA_SLOT_ID = "extra_slot_id"
        const val EXTRA_DATE = "extra_date"
        const val EXTRA_MED_ID = "extra_med_id"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 允许在锁屏上方显示并点亮屏幕
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }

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
    var showEvidenceDialog by remember { mutableStateOf(false) }
    // 是否补打卡：该时段已过结束时间（当天）仍未打卡
    val isLate = slot != null && TimeLogic.isToday(day) && TimeLogic.todayMin() >= slot.endMin
    // 打卡成功的全屏反馈：非空时显示大号反馈，1.2 秒后自动关闭
    var doneMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(doneMsg) {
        if (doneMsg != null) {
            delay(1200)
            onClose()
        }
    }

    // 暖米纸底 + 顶部柔和暖光
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFFFFF6E9), PaperColors.Paper, Color(0xFFF3E7D5))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        if (doneMsg != null) {
            // ===== 成功反馈页 =====
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 32.dp)) {
                Box(
                    Modifier.size(92.dp).background(PaperColors.Pine, RoundedCornerShape(30.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(AppIcons.Check, contentDescription = "已完成", tint = PaperColors.PineLight, modifier = Modifier.size(48.dp))
                }
                Spacer(Modifier.height(22.dp))
                Text(
                    text = doneMsg ?: "",
                    style = MaterialTheme.typography.headlineMedium,
                    color = PaperColors.Ink,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "记录已保存，可以放心锁屏了",
                    fontSize = 15.sp,
                    color = PaperColors.Sub
                )
            }
        } else {
            // ===== 打卡操作页：暖纸大卡 =====
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .background(PaperColors.Card, RoundedCornerShape(30.dp))
                    .padding(horizontal = 22.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // 彩色标签耳：时段名
                Box(
                    Modifier
                        .background(PaperColors.Apricot, RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        slot?.name ?: "本次用药",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = PaperColors.ChipText
                    )
                }
                Spacer(Modifier.height(14.dp))

                // 药品 / 针图标
                Box(
                    Modifier
                        .size(64.dp)
                        .background(if (isInjection) PaperColors.PineSoft else PaperColors.OrangeSoft, RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (isInjection) AppIcons.Drop else AppIcons.Pill,
                        contentDescription = if (isInjection) "注射" else "药片",
                        tint = if (isInjection) PaperColors.Pine else PaperColors.Orange,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(Modifier.height(14.dp))

                Text(
                    text = if (isInjection) "该打针了" else "该吃药了",
                    style = MaterialTheme.typography.headlineLarge,
                    color = PaperColors.Ink,
                    fontWeight = FontWeight.ExtraBold
                )
                if (slot != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = TimeLogic.fmtMin(slot.startMin) + " – " + TimeLogic.fmtMin(slot.endMin),
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Thin,
                        color = PaperColors.Sub,
                        letterSpacing = 1.sp
                    )
                }
                if (med != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = med.name + if (med.dose.isNotBlank()) " · " + med.dose else "",
                        fontSize = 17.sp,
                        color = PaperColors.Ink,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.height(26.dp))

                // 主行动：陶土橙药丸胶囊
                Button(
                    onClick = {
                        if (slot != null) {
                            if (data.strongBinding || isLate) {
                                showEvidenceDialog = true
                            } else {
                                MedRepository.checkIn(context, day, slot, med)
                                afterLockCheckIn(context)
                                doneMsg = (if (isInjection) "打针已记录" else "吃药已记录") +
                                    (med?.let { " · " + it.name } ?: "")
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isLate) Color(0xFFB3261E) else PaperColors.Orange,
                        contentColor = Color.White
                    )
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (isLate) "补打卡 · 需拍照或语音" else "现在打卡",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 19.sp,
                            letterSpacing = 1.sp
                        )
                        Spacer(Modifier.size(8.dp))
                        Icon(AppIcons.ArrowRight, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onClose,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(50)
                ) {
                    Text("稍后再说", fontSize = 17.sp, color = PaperColors.Sub, fontWeight = FontWeight.SemiBold)
                }
                if (data.strongBinding) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "强绑定已开启 · 打卡需拍照或语音确认",
                        fontSize = 12.sp,
                        color = PaperColors.Sub,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }

    if (showEvidenceDialog) {
        CheckInConfirmDialog(
            slotName = slot?.name ?: "本次用药",
            retainDays = data.evidenceDays,
            requireEvidence = data.strongBinding || isLate,
            late = isLate,
            onDone = { kind, file, note ->
                showEvidenceDialog = false
                if (slot != null) {
                    val record = MedRepository.checkIn(
                        context, day, slot, med,
                        note = note,
                        evidenceKind = kind.name, evidenceFile = file
                    )
                    afterLockCheckIn(context)
                    NotificationHelper.showDoneReceipt(context, record)
                    doneMsg = (if (isInjection) "打针已记录" else "吃药已记录") +
                        (med?.let { " · " + it.name } ?: "") +
                        (if (kind == EvidenceKind.PHOTO) "（拍照确认）" else if (kind == EvidenceKind.VOICE) "（语音确认）" else "")
                }
            },
            onDismiss = { showEvidenceDialog = false }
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
