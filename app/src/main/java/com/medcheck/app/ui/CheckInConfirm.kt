package com.medcheck.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.medcheck.app.data.AppData
import com.medcheck.app.data.DoseSlot
import com.medcheck.app.data.EvidenceKind
import com.medcheck.app.data.MedKind
import com.medcheck.app.data.Medicine
import com.medcheck.app.reminder.EvidenceStore

/**
 * 打卡确认弹窗（v2.85 淡紫奶油风，遵循《UI 设计规范》居中弹窗模板）：
 *  - 白色大圆角弹窗（28dp）+ 柔投影；
 *  - 标题「记下「时段」」/ 补打卡「补打卡 · 「时段」」；说明正文；超时补打卡显示备注输入框；
 *  - 主按钮「拍照打卡」深墨蓝、占约 2/3 宽；次按钮「普通打卡 · 只记时间」白底描边、占 1/3；高度 56dp / 52dp；
 *  - 小字说明照片只保留 N 天；底部「取消」文字按钮；
 *  - 完全没有录音/麦克风/语音确认入口。
 */
@Composable
fun CheckInConfirmDialog(
    slotName: String,
    retainDays: Int,
    /** true=补打卡（超时后），界面措辞与提示不同，并显示补打卡备注输入框 */
    late: Boolean = false,
    onDone: (evidenceKind: EvidenceKind, evidenceFile: String, note: String) -> Unit,
    onDismiss: () -> Unit,
    /** 点击「拍照打卡」后：由调用方保存当前备注并启动拍照页；拍完由调用方回调 onDone */
    onStartPhoto: (note: String) -> Unit = {}
) {
    var noteText by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .shadow(18.dp, RoundedCornerShape(28.dp), clip = false, ambientColor = PaperColors.ShadowMid, spotColor = PaperColors.ShadowMid)
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFFFDFCFF))
                .padding(horizontal = 22.dp, vertical = 22.dp)
        ) {
            Text(
                if (late) "补打卡 · 「$slotName」" else "记下「$slotName」",
                fontSize = 21.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            Text(
                if (late) "这个时段已超时，本次记为补打卡。可直接记下时间，也可拍照留存。"
                else "已经服药了吗？直接记下时间，或拍张照片留存。",
                fontSize = 15.sp, fontWeight = FontWeight.Medium, color = PaperColors.Sub, lineHeight = 22.sp
            )

            if (late) {
                Spacer(Modifier.height(14.dp))
                AppTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    placeholder = "补打卡备注（可不填，如：刚才忘了）",
                    singleLine = false,
                    minLines = 1,
                    maxLines = 2,
                    textSize = 16,
                    bold = false
                )
            }
            Spacer(Modifier.height(18.dp))

            // 双按钮：主（深墨蓝，weight 2）/ 次（白底描边，weight 1）
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                // —— 主按钮：拍照打卡 ——
                Column(
                    modifier = Modifier
                        .weight(2f)
                        .height(60.dp)
                        .clip(PillShape)
                        .background(PaperColors.Action)
                        .clickable(role = Role.Button) { onStartPhoto(noteText.trim()) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.CameraFill, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("拍照打卡", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Text("可选 · 留存照片方便核对", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.84f))
                }
                // —— 次按钮：普通打卡 ——
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(60.dp)
                        .clip(PillShape)
                        .background(Color.White)
                        .border(1.5.dp, PaperColors.Action, PillShape)
                        .clickable(role = Role.Button) { onDone(EvidenceKind.NONE, "", noteText.trim()) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("普通打卡", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
                    Text("仅记录时间", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color(0xFF55586C))
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "照片只保留 $retainDays 天，到期自动删除，打卡记录永久保留。",
                fontSize = 12.sp, color = PaperColors.Tertiary,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    "取消",
                    fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = PaperColors.Sub,
                    modifier = Modifier
                        .clip(PillShape)
                        .clickable(role = Role.Button, onClick = onDismiss)
                        .padding(horizontal = 26.dp, vertical = 12.dp)
                )
            }
        }
    }
}

/**
 * 拍照打卡的通用宿主（首页 / 锁屏打卡页共用）：
 *  - 记住「哪个时段、补打卡备注」，打开 PhotoCaptureActivity；
 *  - 拍照页返回文件名后写入 PHOTO 记录、刷新通知/闹钟/小组件并回调结果；
 *  - 清理拍照页里没有用上的临时文件；用户取消拍照不会写任何记录。
 */
class PhotoCheckInLauncher internal constructor(
    private val launchAction: (DoseSlot, String, String, MedKind) -> Unit
) {
    fun launch(slot: DoseSlot, date: String, note: String, medKind: MedKind = MedKind.PILL) =
        launchAction(slot, date, note, medKind)
}

@Composable
fun rememberPhotoCheckIn(
    onRecorded: (slot: DoseSlot, note: String) -> Unit
): PhotoCheckInLauncher {
    val context = androidx.compose.ui.platform.LocalContext.current
    val pending = remember { PendingPhoto() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val file = result.data?.getStringExtra(PhotoCaptureActivity.EXTRA_EVIDENCE_FILE)
        val slot = pending.slot
        if (result.resultCode != android.app.Activity.RESULT_OK || file.isNullOrBlank() || slot == null) {
            pending.clear()
            return@rememberLauncherForActivityResult
        }
        val exists = runCatching { EvidenceStore.file(context, file).length() > 0 }.getOrDefault(false)
        if (!exists) {
            pending.clear()
            android.widget.Toast.makeText(context, "照片没有保存成功，请重新拍照或用普通打卡", android.widget.Toast.LENGTH_LONG).show()
            return@rememberLauncherForActivityResult
        }
        val date = pending.date
        val note = pending.note
        val med = pending.med
        pending.clear()
        com.medcheck.app.data.MedRepository.checkIn(
            context, date, slot, med,
            note = note,
            evidenceKind = EvidenceKind.PHOTO.name,
            evidenceFile = file
        )
        onRecorded(slot, note)
    }
    return remember(launcher) {
        PhotoCheckInLauncher { slot, date, note, _ ->
            val appData = com.medcheck.app.data.MedRepository.load(context)
            val med = appData.medicines.firstOrNull { it.id == slot.defaultMedId }
            pending.replace(slot, date, note, med)
            runCatching { launcher.launch(PhotoCaptureActivity.startIntent(context)) }
                .onFailure {
                    pending.clear()
                    android.widget.Toast.makeText(context, "打不开相机，请用普通打卡", android.widget.Toast.LENGTH_LONG).show()
                }
        }
    }
}

/** 拍照页往返之间暂存的时段/日期/备注。用普通对象保存在 remember 中，不受重组影响。 */
private class PendingPhoto {
    var slot: DoseSlot? = null
    var date: String = ""
    var note: String = ""
    var med: Medicine? = null

    fun replace(slot: DoseSlot, date: String, note: String, med: Medicine?) {
        this.slot = slot
        this.date = date
        this.note = note
        this.med = med
    }

    fun clear() {
        slot = null
        date = ""
        note = ""
        med = null
    }
}
