package com.medcheck.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material3.OutlinedTextField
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
    /** true=必须拍照/语音才能打卡（强绑定或补打卡）；false=弹窗仅作可选确认 */
    requireEvidence: Boolean = true,
    /** true=补打卡（超时后），界面措辞与提示不同，并显示备注输入框 */
    late: Boolean = false,
    onDone: (evidenceKind: EvidenceKind, evidenceFile: String, note: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    var recording by remember { mutableStateOf(false) }   // 用户已进入录音流程（点了开始）
    var startOk by remember { mutableStateOf(false) }     // 录音器真正启动成功
    var elapsedSecs by remember { mutableStateOf(0) }     // 真实秒数
    var maxAmp by remember { mutableStateOf(0) }          // 录音期间最大振幅：诊断"没采到声音"
    // 操作反馈（错误/提示），如"太短了，请按住说一句话"
    var message by remember { mutableStateOf("") }
    // 授权回调后递增，强制刷新权限状态
    var audioTick by remember { mutableStateOf(0) }

    // 录音器（在私有目录直接写文件）
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordFile by remember { mutableStateOf<String?>(null) }

    // 补打卡备注（为什么现在才打：忘了 / 特殊情况等）
    var noteText by remember { mutableStateOf("") }

    // 完成打卡：非强绑定的普通打卡没有佐证文件，直接 NONE
    fun finish(kind: EvidenceKind, file: String) {
        onDone(kind, file, noteText.trim())
    }

    // 拍照：用系统相机 App（无需相机权限），结果直接写到私有佐证目录
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = recordFile
        if (ok && f != null) {
            finish(EvidenceKind.PHOTO, f)
        }
    }

    // 请求录音权限（授权后立即刷新界面）
    val requestAudio = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        audioTick++
    }

    fun startRecord() {
        if (recorder != null) return
        // 启动前二次检查麦克风权限：MIUI"仅本次"授权过期或被撤销时，
        // MediaRecorder.start() 可能看似成功却不写入任何数据，导致后续静默失败。
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            recording = false
            startOk = false
            message = "未获得麦克风权限，请先点击\"语音确认需要麦克风权限，点此授权\""
            Toast.makeText(context, "未获得麦克风权限，请先授权后再录音", Toast.LENGTH_LONG).show()
            return
        }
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
            startOk = true
            elapsedSecs = 0
            maxAmp = 0
            message = ""
        } catch (e: Exception) {
            runCatching { recorder?.release() }
            recorder = null
            recordFile = null
            startOk = false
            recording = false // 启动失败必须退出"录音中"，按钮绝不能卡住
            val why = e.message ?: "未知错误"
            message = "录音启动失败：$why"
            Toast.makeText(context, "录音启动失败：$why", Toast.LENGTH_LONG).show()
        }
    }

    fun stopRecord() {
        val r = recorder
        val f = recordFile
        recorder = null
        recordFile = null
        startOk = false
        if (r == null || f == null) {
            message = "录音没有启动成功，请再点一次开始"
            return
        }
        val stopOk = try {
            r.stop()
            true
        } catch (e: Exception) {
            false // 太短 / 没采到有效音频，stop() 会抛异常
        }
        runCatching { r.release() }
        val fLen = try { f?.let { EvidenceStore.file(context, it).length() } ?: 0L } catch (e: Exception) { 0L }

        // 最短录音保护：少于 1 秒直接判定太短，避免 stop() 因无有效音频抛异常。
        if (elapsedSecs < 1) {
            EvidenceStore.delete(context, f)
            message = "录音太短，请再说一遍（说话后再点完成）"
            Toast.makeText(context, "录音太短，请再说一遍", Toast.LENGTH_LONG).show()
            return
        }

        // 文件大小是唯一可信标准：AAC 128kbps 每秒约 16KB，2KB 阈值很安全。
        // 有些机型 stop() 抛异常但其实写入了有效音频 —— 只要文件够大就接受。
        // 注意：maxAmplitude 在部分机型（尤其 MIUI，AAC 编码）上始终返回 0，
        // 不能作为"没录到声音"的证据，只作为辅助提示。
        if (fLen > 2048L) {
            finish(EvidenceKind.VOICE, f)
        } else {
            EvidenceStore.delete(context, f)
            val ampHint = if (maxAmp > 1000) "" else "（部分麦克风无法返回振幅，此项仅供参考）"
            message = "没有录到有效声音（文件只有 ${fLen}B，$ampHint）。请重试。"
            Toast.makeText(context, "没有录到有效声音，请重试", Toast.LENGTH_LONG).show()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
        }
    }

    // 每秒刷新时长 + 采样最大振幅（诊断麦克风是否真的在收音）
    LaunchedEffect(startOk) {
        if (startOk) {
            while (recorder != null) {
                delay(1000)
                elapsedSecs++
                val r = recorder
                if (r != null) {
                    val a = try { r.maxAmplitude } catch (e: Exception) { 0 }
                    if (a > maxAmp) maxAmp = a
                }
            }
        }
    }

    val hasAudioPermission = audioTick >= 0 && // 依赖 audioTick：授权后立即重组刷新
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    // 录音中也允许取消：丢弃半截录音，绝不卡住用户
    fun cancelRecording() {
        if (recording) {
            recording = false
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
            recorder = null
            recordFile?.let { EvidenceStore.delete(context, it) }
            recordFile = null
            startOk = false
        }
    }

    AlertDialog(
        onDismissRequest = { cancelRecording(); onDismiss() },
        containerColor = PaperColors.Card,
        titleContentColor = PaperColors.Ink,
        textContentColor = PaperColors.Ink,
        shape = RoundedCornerShape(24.dp),
        title = { Text(if (late) "补打卡 · 「$slotName」" else "确认「$slotName」已服用", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (late)
                        "这个时段已超时，本次记为补打卡。请拍照或语音确认（忘了拍/说也可以补写备注说明原因）："
                    else if (requireEvidence)
                        "吃药时先做下面任一件事作为确认，做完才算打卡："
                    else
                        "确认已经服药？也可以先拍照/语音留个凭证：",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (message.isNotBlank()) {
                    Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                if (late) {
                    // 补打卡原因备注：忘了 / 有特殊情况耽误了 等
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("补打卡备注（为什么现在才打，可不填）") },
                        placeholder = { Text("例如：刚才忘了 / 外出不方便 / 药找不到…") },
                        minLines = 1,
                        maxLines = 3,
                        singleLine = false
                    )
                }

                if (!requireEvidence) {
                    // 非强绑定的普通按时打卡：允许不经佐证直接确认
                    Button(
                        onClick = { finish(EvidenceKind.NONE, "") },
                        modifier = Modifier.fillMaxWidth().height(72.dp),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Text("直接打卡", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                    }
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
                        Text("拍照确认", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                        Text("拍一下正在吃的药（或药盒）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f))
                    }
                }

                // 语音佐证（点一下开始 → 说话 → 再点一下结束；不再用"按住"，避免手势不可靠）
                if (!hasAudioPermission) {
                    OutlinedButton(
                        onClick = { requestAudio.launch(Manifest.permission.RECORD_AUDIO) },
                        modifier = Modifier.fillMaxWidth().height(60.dp),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Text("语音确认需要麦克风权限，点此授权", textAlign = TextAlign.Center, color = PaperColors.Orange, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = {
                            if (!recording) {
                                recording = true
                                startRecord()
                            } else if (startOk) {
                                recording = false
                                stopRecord()
                            } else {
                                // start() 还没成功就点了结束（或启动失败）：当作取消，不能静默
                                recording = false
                                message = "录音没有就绪，请重新点击开始"
                                runCatching { recorder?.stop() }
                                runCatching { recorder?.release() }
                                recorder = null
                                recordFile?.let { EvidenceStore.delete(context, it) }
                                recordFile = null
                                startOk = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(72.dp),
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (recording) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        )
                    ) {
                        Text(
                            if (recording) "录音中 ${elapsedSecs}秒 — 说过话后，再点一下完成打卡"
                            else "语音确认：点一下开始说话",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                }
                Text(
                    (if (late) "补打卡凭证" else "照片 / 录音") + "只保留 $retainDays 天，到期自动删除；打卡记录永久保留。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = { cancelRecording(); onDismiss() }) { Text(if (recording) "取消录音" else "取消打卡") }
        }
    )
}
