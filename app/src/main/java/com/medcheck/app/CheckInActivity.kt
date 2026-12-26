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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import java.time.LocalDate

/**
 * 用药提醒确认页（入口包括通知、锁屏全屏提醒、小组件）：只读展示并等待用户确认。
 * 打开页面、稍后再说、返回或取消拍照都不会写记录；已记录时段只显示已有结果，不重复写入。
 * 保存成功后由用户主动关闭；无自动计时、无倒计时自动确认。
 */
class CheckInActivity : ComponentActivity() {
    companion object {
        const val EXTRA_SLOT_ID = "extra_slot_id"
        const val EXTRA_DATE = "extra_date"
        const val EXTRA_MED_ID = "extra_med_id"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
        val locked = km?.isKeyguardLocked == true
        if (locked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else if (locked) {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        setContent { MedCheckTheme { LockCheckInScreen(intent.getStringExtra(EXTRA_SLOT_ID), intent.getStringExtra(EXTRA_DATE)) { finish() } } }
    }
}

@Composable
private fun LockCheckInScreen(slotId: String?, date: String?, onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    // 每次进入只读取一次：确认页展示的是进入时的计划，保存时也写这份快照，避免重组的随机点击。
    val data = remember(slotId, date) { MedRepository.load(context) }
    val slot = data.slots.firstOrNull { it.id == slotId && it.enabled }
    val day = date ?: TimeLogic.dateStr(TimeLogic.today())
    val validDay = runCatching { LocalDate.parse(day) }.getOrNull()
    val existing = remember(slotId, date, data.records) { data.records.firstOrNull { it.slotId == slotId && it.date == day } }
    val now = System.currentTimeMillis()
    val isLate = validDay != null && slot != null && now >= TimeLogic.endOf(validDay, slot)
    val isActive = validDay != null && slot != null && now >= TimeLogic.startOf(validDay, slot)
    val byId = data.medicines.associateBy { it.id }
    val medicines = slot?.doses?.mapNotNull { item -> byId[item.medId]?.let { m -> m.name to item.dose.ifBlank { m.dose } } }.orEmpty()
    val lines = medicines.map { (name, dose) -> name + if (dose.isNotBlank()) " · $dose" else "" }
    val isInjection = slot?.doses?.any { byId[it.medId]?.kind == MedKind.INJECTION } == true
    var showPhotoDialog by remember { mutableStateOf(false) }
    var doneMsg by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val photoLauncher = rememberPhotoCheckIn { recordedSlot, recordedDate, _ ->
        NotificationHelper.showDoneReceipt(context, MedRepository.findRecord(context, recordedDate, recordedSlot.id) ?: return@rememberPhotoCheckIn)
        doneMsg = if (isInjection) "已记录本次用药" else "已记录本次服药"
    }

    fun recordOnce(note: String) {
        val current = slot ?: return
        if (!isActive) {
            error = "还没有到这个时段的开始时间，请稍后再记录"
            return
        }
        runCatching {
            val record = MedRepository.checkIn(context, day, current, note = note)
            // checkIn 在同一归属日同时段已有记录时返回原记录，不会重复写入，也不会用新照片覆盖旧快照。
            afterLockCheckIn(context)
            NotificationHelper.showDoneReceipt(context, record)
            doneMsg = if (isInjection) "已记录本次用药" else "已记录本次服药"
            error = null
        }.onFailure { error = it.message ?: "记录保存失败，请重试" }
    }

    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFF0EEFA), Color(0xFFF7F6FC), Color(0xFFEDEBFB)))),
        contentAlignment = Alignment.Center
    ) {
        if (doneMsg != null) {
            Column(Modifier.padding(horizontal = 32.dp).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(104.dp).shadow(18.dp, CircleShape, clip = false, ambientColor = Color(0x442BB673), spotColor = Color(0x442BB673))
                        .clip(CircleShape).background(Brush.verticalGradient(listOf(Color(0xFF3CCB8C), Color(0xFF1FA463)))),
                    contentAlignment = Alignment.Center
                ) { Icon(AppIcons.Check, contentDescription = "已保存", tint = Color.White, modifier = Modifier.size(54.dp)) }
                Spacer(Modifier.height(24.dp))
                Text(doneMsg ?: "", style = MaterialTheme.typography.headlineMedium, color = PaperColors.Ink, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                Text("记录已保存。如果点错了，可以回到首页取消这条记录。", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = PaperColors.Sub, textAlign = TextAlign.Center)
                Spacer(Modifier.height(22.dp))
                TextButton("好的", onClose)
            }
        } else Column(
            Modifier.fillMaxWidth().padding(horizontal = 22.dp).verticalScroll(rememberScrollState())
                .shadow(20.dp, RoundedCornerShape(32.dp), clip = false, ambientColor = Color(0x1F5B4B9A), spotColor = Color(0x1F5B4B9A))
                .clip(RoundedCornerShape(32.dp)).background(Color(0xFFFDFCFF)).padding(horizontal = 22.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.clip(PillShape).background(if (isLate) Color(0xFFFFD9CC) else Color(0xFFEDE8FB)).padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Pill, null, tint = if (isLate) Color(0xFFB4402B) else Color(0xFF6A4BC9), modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text(slot?.name ?: "本次用药", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (isLate) Color(0xFF9B3A24) else Color(0xFF4F3693))
            }
            Spacer(Modifier.height(16.dp))
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(if (isInjection) Brush.linearGradient(listOf(Color(0xFFCFC3FC), Color(0xFFB4A2F5))) else Brush.linearGradient(listOf(Color(0xFFFFE675), Color(0xFFFDD24F)))), contentAlignment = Alignment.Center) {
                Icon(if (isInjection) AppIcons.Syringe else AppIcons.Pill, null, tint = Color.White, modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.height(12.dp))
            Text(if (doneMsg == null && existing != null) "这条已经记录过了" else if (isLate) "这次需要补记" else "需要服药", style = MaterialTheme.typography.headlineLarge, color = PaperColors.Ink, fontWeight = FontWeight.Bold)
            if (slot != null) {
                Spacer(Modifier.height(4.dp))
                Text(TimeLogic.timeRange(slot), fontSize = 19.sp, fontWeight = FontWeight.Medium, color = Color(0xFF5F6678))
            }
            if (existing != null) {
                Spacer(Modifier.height(8.dp))
                Text("已服用 " + TimeLogic.fmtDoneTime(existing) + "。如要纠正，请回首页取消记录。", fontSize = 15.sp, color = PaperColors.Sub, textAlign = TextAlign.Center)
                Spacer(Modifier.height(14.dp))
                TextButton("返回", onClose)
            } else if (slot == null || validDay == null) {
                Spacer(Modifier.height(12.dp))
                Text("这个时段已不存在或已被删除，本次不会记录。", fontSize = 16.sp, color = PaperColors.Sub, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                TextButton("返回", onClose)
            } else {
                Spacer(Modifier.height(12.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFFF5F3FB)).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    lines.forEach { Text(it, fontSize = 18.sp, color = PaperColors.Ink, fontWeight = FontWeight.SemiBold) }
                    if (lines.isEmpty()) Text("未选择药品", fontSize = 17.sp, color = PaperColors.Sub)
                }
                if (!isActive) {
                    Spacer(Modifier.height(12.dp))
                    Text("还没到开始时间，现在不需要记录。", fontSize = 15.sp, color = PaperColors.Sub)
                }
                Spacer(Modifier.height(18.dp))
                Box(Modifier.fillMaxWidth().height(60.dp).clip(PillShape).background(if (isActive) PaperColors.Action else Color(0xFFD9D9E3)).clickable(enabled = isActive, role = androidx.compose.ui.semantics.Role.Button) { recordOnce("") }, contentAlignment = Alignment.Center) {
                    Text("吃完了", fontSize = 19.sp, color = Color.White, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth().height(56.dp).clip(PillShape).background(Color.White).border(1.5.dp, Color(0xFFD6D4E4), PillShape).clickable(enabled = isActive, role = androidx.compose.ui.semantics.Role.Button) { showPhotoDialog = true }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Icon(AppIcons.CameraFill, null, tint = PaperColors.Ink, modifier = Modifier.size(21.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("拍照留证", fontSize = 18.sp, color = PaperColors.Ink, fontWeight = FontWeight.Bold)
                }
                if (error != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(error ?: "", color = Color(0xFFB4402B), fontSize = 15.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(6.dp))
                TextButton("稍后再说", onClose)
                Text("只有你点了「吃完了」或拍照保存才会记录。照片保留 ${data.evidenceDays} 天。", fontSize = 12.sp, color = PaperColors.Sub, textAlign = TextAlign.Center)
            }
        }
    }

    if (showPhotoDialog && slot != null) {
        CheckInConfirmDialog(
            slotName = slot.name,
            retainDays = data.evidenceDays,
            late = isLate,
            medicines = lines,
            onStartPhoto = { note ->
                showPhotoDialog = false
                photoLauncher.launch(slot, day, note)
            },
            onDone = { kind, _, note -> if (kind == EvidenceKind.NONE) { showPhotoDialog = false; recordOnce(note) } },
            onDismiss = { showPhotoDialog = false }
        )
    }
}

@Composable
private fun TextButton(label: String, onClick: () -> Unit) {
    Box(Modifier.clip(PillShape).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp), contentAlignment = Alignment.Center) {
        Text(label, fontSize = 17.sp, color = PaperColors.Sub, fontWeight = FontWeight.SemiBold)
    }
}

private fun afterLockCheckIn(context: Context) {
    NotificationHelper.refreshActiveNotifications(context)
    AlarmScheduler.rescheduleAll(context)
    if (TimeLogic.dueStates(MedRepository.load(context)).isNotEmpty()) AlarmScheduler.scheduleMinuteTick(context) else AlarmScheduler.cancelMinuteTick(context)
    WidgetUpdater.updateAll(context)
}

fun fullScreenCheckInIntent(context: Context, slotId: String, date: String, medId: String?): Intent =
    Intent(context, CheckInActivity::class.java).apply {
        action = NotificationHelper.ACTION_OPEN_CHECK_IN
        data = android.net.Uri.Builder().scheme("medcheck").authority("fullscreen").appendPath(slotId).appendPath(date).build()
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        putExtra(CheckInActivity.EXTRA_SLOT_ID, slotId)
        putExtra(CheckInActivity.EXTRA_DATE, date)
    }
