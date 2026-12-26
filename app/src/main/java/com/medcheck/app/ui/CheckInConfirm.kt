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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.medcheck.app.data.DoseSlot
import com.medcheck.app.data.EvidenceKind
import com.medcheck.app.data.MedRepository
import com.medcheck.app.reminder.EvidenceStore

/**
 * 服用确认页：先核对本次时段的完整药单，再由用户自己选择记录方式。
 * 普通确认只保存一次服药快照；拍照流程取消或返回时不会写入记录。
 * 两个按钮上下堆叠、全宽等高，避免窄屏时文字被挤成一列。
 */
@Composable
fun CheckInConfirmDialog(
    slotName: String,
    retainDays: Int,
    late: Boolean = false,
    onDone: (evidenceKind: EvidenceKind, evidenceFile: String, note: String) -> Unit,
    onDismiss: () -> Unit,
    onStartPhoto: (note: String) -> Unit = {},
    medicines: List<String> = emptyList()
) {
    var noteText by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth()
                .shadow(18.dp, RoundedCornerShape(28.dp), clip = false, ambientColor = PaperColors.ShadowMid, spotColor = PaperColors.ShadowMid)
                .clip(RoundedCornerShape(28.dp)).background(Color(0xFFFDFCFF))
                .padding(horizontal = 22.dp, vertical = 22.dp)
        ) {
            Text(if (late) "补记 · $slotName" else "确认本次用药", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
            Spacer(Modifier.height(8.dp))
            Text(if (late) "这个时段已经超时。实际服用后再点「吃完了」，会按现在的时间记为补记。" else "核对下面的药品和用量，实际服用后再点「吃完了」。", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = PaperColors.Sub, lineHeight = 22.sp)
            if (medicines.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFFF5F3FB)).padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    medicines.forEach { Text(it, fontSize = 16.sp, color = PaperColors.Ink, fontWeight = FontWeight.SemiBold) }
                }
            }
            Spacer(Modifier.height(12.dp))
            AppTextField(value = noteText, onValueChange = { noteText = it }, placeholder = if (late) "备注（可不填，如：刚才忘了）" else "备注（可不填）", singleLine = false, minLines = 1, maxLines = 2, textSize = 16, bold = false)
            Spacer(Modifier.height(16.dp))
            Box(
                Modifier.fillMaxWidth().height(60.dp).clip(PillShape).background(PaperColors.Action)
                    .clickable(role = Role.Button) { onDone(EvidenceKind.NONE, "", noteText.trim()) },
                contentAlignment = Alignment.Center
            ) {
                Text("吃完了", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().height(56.dp).clip(PillShape).background(Color.White)
                    .border(1.5.dp, Color(0xFFD6D4E4), PillShape)
                    .clickable(role = Role.Button) { onStartPhoto(noteText.trim()) }.padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(AppIcons.CameraFill, null, tint = PaperColors.Ink, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("拍照留证", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
            }
            Spacer(Modifier.height(10.dp))
            Text("拍照后也会保存「吃完了」这条记录。照片仅保留 $retainDays 天；现在取消不会记录。", fontSize = 13.sp, color = PaperColors.Sub, textAlign = TextAlign.Center, lineHeight = 19.sp, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("现在不服，先返回", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = PaperColors.Sub,
                    modifier = Modifier.clip(PillShape).clickable(role = Role.Button, onClick = onDismiss).padding(horizontal = 22.dp, vertical = 12.dp))
            }
        }
    }
}

/** 拍照留证的通用宿主。待确认的时段为快照，拍完保存整份药单，不改写其它记录。 */
class PhotoCheckInLauncher internal constructor(private val launchAction: (DoseSlot, String, String) -> Unit) {
    fun launch(slot: DoseSlot, date: String, note: String) = launchAction(slot, date, note)
}

@Composable
fun rememberPhotoCheckIn(onRecorded: (DoseSlot, String, String) -> Unit): PhotoCheckInLauncher {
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
            android.widget.Toast.makeText(context, "照片没有保存成功，请重新拍照或直接确认服用了", android.widget.Toast.LENGTH_LONG).show()
            return@rememberLauncherForActivityResult
        }
        val date = pending.date
        val note = pending.note
        pending.clear()
        runCatching {
            MedRepository.checkIn(context, date, slot, note = note, evidenceKind = EvidenceKind.PHOTO.name, evidenceFile = file)
        }.onSuccess {
            afterChange(context)
            onRecorded(slot, date, note)
        }.onFailure {
            android.widget.Toast.makeText(context, it.message ?: "记录保存失败，请重试", android.widget.Toast.LENGTH_LONG).show()
        }
    }
    return remember(launcher) {
        PhotoCheckInLauncher { slot, date, note ->
            pending.replace(slot, date, note)
            runCatching { launcher.launch(PhotoCaptureActivity.startIntent(context)) }
                .onFailure {
                    pending.clear()
                    android.widget.Toast.makeText(context, "打不开相机，请直接确认服用了", android.widget.Toast.LENGTH_LONG).show()
                }
        }
    }
}

private class PendingPhoto {
    var slot: DoseSlot? = null
    var date: String = ""
    var note: String = ""
    fun replace(slot: DoseSlot, date: String, note: String) {
        this.slot = slot; this.date = date; this.note = note
    }
    fun clear() { slot = null; date = ""; note = "" }
}
