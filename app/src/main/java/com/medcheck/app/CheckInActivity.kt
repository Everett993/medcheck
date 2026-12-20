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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medcheck.app.data.EvidenceKind
import com.medcheck.app.data.MedKind
import com.medcheck.app.data.MedRepository
import com.medcheck.app.data.TimeLogic
import com.medcheck.app.reminder.AlarmScheduler
import com.medcheck.app.reminder.NotificationHelper
import com.medcheck.app.ui.CheckInConfirmDialog
import com.medcheck.app.widget.WidgetUpdater
import kotlinx.coroutines.delay

/**
 * 锁屏全屏打卡界面：到点提醒时，手机锁屏也会直接全屏弹出这个界面，
 * 不解锁就能点「打卡」或「稍后再说」。
 *
 * 通过 full-screen intent 触发（见 NotificationHelper.showDueNotification），
 * 仅当手机处于锁屏状态时系统才会真正全屏弹出；解锁状态则降级为普通通知。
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
    var showEvidenceDialog by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    // 是否补打卡：该时段已过结束时间（当天）仍未打卡
    val isLate = slot != null && TimeLogic.isToday(day) && TimeLogic.todayMin() >= slot.endMin
    // 打卡成功的全屏反馈：非空时显示大 ✓ 提示，1.2 秒后自动关闭，让用户明确知道记上了
    var doneMsg by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }

    LaunchedEffect(doneMsg) {
        if (doneMsg != null) {
            delay(1200)
            onClose()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE61F3B33)),
        contentAlignment = Alignment.Center
    ) {
        if (doneMsg != null) {
            // ===== 成功反馈页 =====
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = "✓", fontSize = 72.sp, color = Color(0xFF7CE0B9), fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))
                Text(
                    text = doneMsg ?: "",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "记录已保存，可以放心锁屏了",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xCCFFFFFF)
                )
            }
        } else {
            // ===== 打卡操作页 =====
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
            Text(
                text = if (isInjection) "💉" else "💊",
                fontSize = 52.sp
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = if (isInjection) "该打针了" else "该吃药了",
                style = MaterialTheme.typography.headlineLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            if (slot != null) {
                Text(
                    text = slot.name + "  " + TimeLogic.fmtMin(slot.startMin) + "–" + TimeLogic.fmtMin(slot.endMin),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color(0xCCFFFFFF)
                )
            }
            if (med != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = med.name + if (med.dose.isNotBlank()) " · " + med.dose else "",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color(0xCCFFFFFF)
                )
            }
            Spacer(Modifier.height(40.dp))

            Button(
                onClick = {
                    if (slot != null) {
                        // 强绑定 或 补打卡：都要先拍照/语音确认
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
                    .height(64.dp),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF7CE0B9),
                    contentColor = Color(0xFF00382C)
                )
            ) {
                Text(
                    if (isLate) "补打卡（需拍照/语音）" else "现在打卡 ✓",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                )
            }
            Spacer(Modifier.height(16.dp))
            OutlinedButton(
                onClick = onClose,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xEEFFFFFF))
            ) {
                Text(
                    "稍后再说",
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 18.sp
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
                    // 拍照/语音确认也给出明确的成功反馈（同非强绑定路径）
                    doneMsg = (if (isInjection) "打针已记录" else "吃药已记录") +
                        (med?.let { " · " + it.name } ?: "") +
                        (if (kind == EvidenceKind.PHOTO) "（拍照 ✓）" else if (kind == EvidenceKind.VOICE) "（语音 ✓）" else "")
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
