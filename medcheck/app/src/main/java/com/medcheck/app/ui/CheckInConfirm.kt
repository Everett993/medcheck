package com.medcheck.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medcheck.app.data.EvidenceKind
import com.medcheck.app.reminder.EvidenceStore
import kotlinx.coroutines.delay

/**
 * 打卡佐证弹窗：开启“强绑定打卡”后，打卡必须先做一件事——拍照 或 语音说一句，
 * 做完才真正完成打卡。目的是把“吃药”和“打卡”强绑定，防止吃完忘了打卡、或忘记到底吃没吃。
 *
 * 拍照 / 录音都保存在 App 私有目录，不会进相册，且只会保留设置的 N 天，到期自动删除，
 * 打卡记录本身（几点、哪个时段）永久保留。
 */
@Composable
fun CheckInConfirmDialog(
    slotName: String,
    retainDays: Int,
    onDone: (evidenceKind: EvidenceKind, evidenceFile: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    var recording by remember { mutableStateOf(false) }
    var recordedSecs by remember { mutableStateOf(0) }
    // 操作反馈（错误/提示），如"太短了，请按住说一句话"
    var message by remember { mutableStateOf("") }
    // 授权回调后递增，强制刷新权限状态
    var audioTick by remember { mutableStateOf(0) }

    // 录音器（在私有目录直接写文件）
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordFile by remember { mutableStateOf<String?>(null) }

    // 拍照：用系统相机 App（无需相机权限），结果直接写到私有佐证目录
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = recordFile
        if (ok && f != null) {
            onDone(EvidenceKind.PHOTO, f)
        }
    }

    // 请求录音权限（授权后立即刷新界面）
    val requestAudio = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        audioTick++
    }

    fun startRecord() {
        if (recording) return
        val file = EvidenceStore.newFileName("m4a")
        try {
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioSamplingRate(44100)
            r.setAudioEncodingBitRate(128000)
            r.setOutputFile(EvidenceStore.file(context, file).absolutePath)
            r.prepare()
            r.start()
            recorder = r
            recordFile = file
            message = ""
        } catch (e: Exception) {
            // 启动失败要给明确反馈，不能静默
            message = "录音启动失败：${e.message ?: "未知错误"}，请重试"
            runCatching { recorder?.release() }
            recorder = null
            recordFile = null
        }
    }

    fun stopRecord() {
        val f = recordFile
        recordFile = null
        val stopOk = try {
            recorder?.stop()
            true
        } catch (e: Exception) {
            false // 太短 / 没采到有效音频，stop() 会抛异常
        }
        runCatching { recorder?.release() }
        recorder = null
        if (!stopOk || recordedSecs < 1) {
            // 录音太短或无效：丢弃文件，不打卡，给出提示
            if (f != null) EvidenceStore.delete(context, f)
            message = "录音太短了，请按住按钮说一句话再松手"
        } else if (f != null) {
            onDone(EvidenceKind.VOICE, f)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
        }
    }

    // 每 0.5s 刷新录音时长显示
    LaunchedEffect(recording) {
        if (recording) {
            recordedSecs = 0
            while (recording) {
                delay(500)
                recordedSecs++
            }
        }
    }

    val hasAudioPermission = audioTick >= 0 && // 依赖 audioTick：授权后立即重组刷新
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    AlertDialog(
        onDismissRequest = { if (!recording) onDismiss() },
        title = { Text("确认「$slotName」已服用") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "吃药时先做下面任一件事作为确认，做完才算打卡：",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (message.isNotBlank()) {
                    Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                // 拍照佐证（用系统相机，无需相机权限）
                Button(
                    onClick = {
                        val name = EvidenceStore.newFileName("jpg")
                        recordFile = name
                        EvidenceStore.contentUriFor(context, name)?.let { uri ->
                            takePicture.launch(uri)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(72.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("📷  拍照确认", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text("拍一下正在吃的药（或药盒）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f))
                    }
                }

                // 语音佐证（按住说话）
                if (!hasAudioPermission) {
                    OutlinedButton(
                        onClick = { requestAudio.launch(Manifest.permission.RECORD_AUDIO) },
                        modifier = Modifier.fillMaxWidth().height(60.dp),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Text("🎤 语音确认需要麦克风权限，点此授权", textAlign = TextAlign.Center)
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(72.dp)
                            .background(
                                if (recording) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.secondary,
                                RoundedCornerShape(18.dp)
                            )
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = {
                                        if (!recording) {
                                            recording = true
                                            startRecord() // 同步启动，确保松手前录音器已就绪
                                            // 等待手指抬起（或取消），结束录音
                                            tryAwaitRelease()
                                            if (recording) {
                                                recording = false
                                                stopRecord()
                                            }
                                        }
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (recording) "● 录音中… ${recordedSecs}秒，松手完成"
                            else "🎤  按住说话确认（松手即打卡）",
                            color = MaterialTheme.colorScheme.onSecondary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
                Text(
                    "照片 / 录音只保留 $retainDays 天，到期自动删除；打卡记录永久保留。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = { if (!recording) onDismiss() }) { Text("取消打卡") }
        }
    )
}
