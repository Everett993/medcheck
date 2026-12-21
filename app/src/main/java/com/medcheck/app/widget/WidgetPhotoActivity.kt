package com.medcheck.app.widget

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.sp
import com.medcheck.app.MedCheckTheme
import com.medcheck.app.data.EvidenceKind
import com.medcheck.app.data.MedRepository
import com.medcheck.app.data.TimeLogic
import com.medcheck.app.reminder.AlarmScheduler
import com.medcheck.app.reminder.EvidenceStore
import com.medcheck.app.reminder.NotificationHelper
import kotlinx.coroutines.delay

/**
 * 小组件「拍照打卡」中转页：
 * 点小组件某一行 → 这个透明页直接拉起系统相机 → 拍完照自动写入打卡记录 → 立刻退出。
 * 全程不显示 App 主界面；只有失败/取消时才给出提示。
 */
class WidgetPhotoActivity : ComponentActivity() {

    companion object {
        const val ACTION_WIDGET_PHOTO = "com.medcheck.app.ACTION_WIDGET_PHOTO"
        const val EXTRA_SLOT_ID = "slot_id"
        const val EXTRA_DATE = "date"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MedCheckTheme {
                Surface(color = com.medcheck.app.ui.PaperColors.Paper, modifier = Modifier.fillMaxSize()) {
                    WidgetPhotoScreen(
                        slotId = intent.getStringExtra(EXTRA_SLOT_ID),
                        date = intent.getStringExtra(EXTRA_DATE),
                        onClose = { finish() }
                    )
                }
            }
        }
    }
}

@Composable
private fun WidgetPhotoScreen(
    slotId: String?,
    date: String?,
    onClose: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var message by remember { mutableStateOf("正在打开相机…") }
    var closing by remember { mutableStateOf(false) }

    // 相机返回：ok=true 说明照片已写入我们给的 Uri，直接打卡 + 退出
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) {
            val done = performPhotoCheckIn(context, slotId, date)
            message = if (done) "✓ 已记录" else "这个时段今天已经打过卡了"
            WidgetUpdater.updateAll(context)
            closing = true
        } else {
            message = "没有拍照，已取消"
        }
    }

    LaunchedEffect(slotId) {
        when {
            slotId == null -> {
                Toast.makeText(context, "打卡数据异常，请从 App 内打卡", Toast.LENGTH_SHORT).show()
                onClose()
            }
            else -> {
                val data = MedRepository.load(context)
                val slot = data.slots.firstOrNull { it.id == slotId }
                if (slot == null) {
                    Toast.makeText(context, "时段不存在，请从 App 内打卡", Toast.LENGTH_SHORT).show()
                    onClose()
                } else {
                    val existing = MedRepository.findRecord(context, date ?: TimeLogic.dateStr(TimeLogic.today()), slotId)
                    if (existing != null) {
                        Toast.makeText(context, "该时段已打过卡", Toast.LENGTH_SHORT).show()
                        onClose()
                    } else {
                        val name = EvidenceStore.newFileName("jpg")
                        val uri = EvidenceStore.contentUriFor(context, name)
                        if (uri == null) {
                            Toast.makeText(context, "存储异常，请从 App 内打卡", Toast.LENGTH_SHORT).show()
                            onClose()
                        } else {
                            delay(150) // 等透明页完成绘制再拉相机，避免闪黑屏
                            takePicture.launch(uri)
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(closing) {
        if (closing) {
            delay(if (message.startsWith("✓")) 800 else 0)
            onClose()
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(message, color = com.medcheck.app.ui.PaperColors.Ink, fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
    }
}

/** 拍完照后的统一落账：写记录（自动按时间判定是否补打卡）+ 刷新通知/闹钟/小组件。返回是否真的记上了。 */
internal fun performPhotoCheckIn(context: Context, slotId: String?, date: String?): Boolean {
    if (slotId == null) return false
    val day = date ?: TimeLogic.dateStr(TimeLogic.today())
    val data = MedRepository.load(context)
    val slot = data.slots.firstOrNull { it.id == slotId } ?: return false
    val existing = MedRepository.findRecord(context, day, slotId)
    if (existing != null) return false
    val med = slot.defaultMedId?.let { id -> data.medicines.firstOrNull { it.id == id } }
    val record = MedRepository.checkIn(
        context, day, slot, med,
        evidenceKind = EvidenceKind.PHOTO.name
    )
    NotificationHelper.refreshActiveNotifications(context)
    NotificationHelper.showDoneReceipt(context, record)
    if (TimeLogic.dueStates(MedRepository.load(context)).isNotEmpty()) {
        AlarmScheduler.scheduleMinuteTick(context)
    } else {
        AlarmScheduler.cancelMinuteTick(context)
    }
    WidgetUpdater.updateAll(context)
    return true
}
