package com.medcheck.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Surface
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import com.medcheck.app.MedCheckTheme
import com.medcheck.app.reminder.EvidenceStore
import java.io.File
import java.util.concurrent.Executors

/**
 * 自定义 CameraX 拍照页（拍照留证专用）。
 *
 * 界面（取景状态）：顶部叠字「请对准药品拍摄」、左上角「取消」、右上角切换前后摄（有补光灯时还可开/关补光）、
 * 拍完后顶部文字与控制按钮全部收起，画面只显示所拍照片，底部保留「重拍 / 使用照片」、
 * 底部大快门。拍完后停留在本页展示刚拍的照片，可「重拍」或「使用照片」。
 *
 * 结果：把选中照片的文件名（[EXTRA_EVIDENCE_FILE]）通过 result 返回给调用方；
 * 取消或返回时返回 RESULT_CANCELED，未确认使用的临时照片会被清理。
 *
 * 本页不属于锁屏全屏提醒页，以普通界面启动（不 showWhenLocked），锁屏场景下解锁后进入拍照。
 */
class PhotoCaptureActivity : ComponentActivity() {

    companion object {
        const val EXTRA_EVIDENCE_FILE = "extra_evidence_file"

        fun startIntent(context: Context): Intent = Intent(context, PhotoCaptureActivity::class.java)
    }

    /** 拍照页状态放在 ViewModel：旋转屏幕时相机与已拍照片都不会丢。 */
    class CaptureViewModel : ViewModel() {
        var capturedFile: String? = null
        var busy by mutableStateOf(false)
        var cameraReady by mutableStateOf(false)
        var cameraError by mutableStateOf<String?>(null)
        var lensFacing by mutableStateOf(CameraSelector.LENS_FACING_BACK)
        var hasFlash by mutableStateOf(false)
        var flashOn by mutableStateOf(false)

        /** 本次进入拍照页产生、尚未确认使用的照片；离开时统一清理。 */
        val tempFiles = mutableListOf<String>()

        fun newTempFile(context: Context): Pair<String, File> {
            val name = EvidenceStore.newFileName("jpg")
            EvidenceStore.dir(context).mkdirs()
            val file = EvidenceStore.file(context, name)
            tempFiles += name
            return name to file
        }
    }

    private val vm: CaptureViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(false)
        }
        setContent {
            MedCheckTheme {
                PhotoCaptureScreen(
                    vm = vm,
                    onCancel = {
                        discardUnused(null)
                        setResult(RESULT_CANCELED)
                        finish()
                    },
                    onConfirm = { fileName ->
                        discardUnused(fileName)
                        setResult(RESULT_OK, Intent().putExtra(EXTRA_EVIDENCE_FILE, fileName))
                        finish()
                    }
                )
            }
        }
    }

    /** 删除除 [keep] 以外本次产生的所有临时照片。 */
    private fun discardUnused(keep: String?) {
        val ctx = applicationContext
        vm.tempFiles.toList().forEach { name ->
            if (name != keep) runCatching { EvidenceStore.delete(ctx, name) }
        }
        vm.tempFiles.clear()
        if (vm.capturedFile != keep) vm.capturedFile = null
    }

    override fun onDestroy() {
        super.onDestroy()
        // 兜底：无论从哪个路径离开，都不留下没被使用的临时照片
        if (isFinishing) discardUnused(null)
    }
}

private val DARK_OVERLAY = Color(0x99000000)

@Composable
private fun PhotoCaptureScreen(
    vm: PhotoCaptureActivity.CaptureViewModel,
    onCancel: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { cameraExecutor.shutdown() } }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    var hasCameraPermission by remember { mutableStateOf(hasCameraAccess(context)) }
    var askedOnce by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted || hasCameraAccess(context) }

    // 第一次进入自动弹系统授权；拒绝后显示页内提示 + 重新授权 / 去设置
    LaunchedEffect(Unit) {
        if (!hasCameraPermission && !askedOnce) {
            askedOnce = true
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // 相机对象：ProcessCameraProvider 为全局单例，绑定了哪些用例由本页生命周期决定
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var capture by remember { mutableStateOf<ImageCapture?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    // 每次重试/重新打开相机时递增，触发重新绑定
    var bindAttempt by remember { mutableStateOf(0) }

    // 从系统设置授权后回到本页：重新检查权限，已授权则直接拉起预览（相机出错后也会重试）
    // 另外：从后台回来（例如锁屏通知被点击、或去系统设置授权返回）后，若取景态还没绑定好则重试一次；
    // 首次进入（resumeCount == 0）不在这里重复绑定，交给下面的 LaunchedEffect。
    val lifecycle = lifecycleOwner.lifecycle
    DisposableEffect(lifecycle) {
        var resumeCount = 0
        val observer = object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onResume(owner: androidx.lifecycle.LifecycleOwner) {
                val now = hasCameraAccess(context)
                if (now != hasCameraPermission) hasCameraPermission = now
                if (vm.cameraError != null) {
                    // 先清错误，保证下一次重新绑定真正发生（cameraError 变化也会触发绑定效果）
                    vm.cameraError = null
                }
                if (resumeCount > 0 && now && vm.capturedFile == null && !vm.cameraReady) {
                    bindAttempt++
                }
                resumeCount++
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }


    // 1. 获取 ProcessCameraProvider
    LaunchedEffect(hasCameraPermission) {
        if (!hasCameraPermission || cameraProvider != null) return@LaunchedEffect
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            runCatching { future.get() }.onSuccess { cameraProvider = it }
                .onFailure { vm.cameraError = "相机初始化失败，请重试" }
        }, ContextCompat.getMainExecutor(context))
    }

    // 屏幕旋转变化时同步给 ImageCapture，保证照片方向正确
    DisposableEffect(lifecycleOwner) {
        val displayListener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) {}
            override fun onDisplayRemoved(displayId: Int) {}
            override fun onDisplayChanged(displayId: Int) {
                previewView?.display?.let { d -> capture?.targetRotation = d.rotation }
            }
        }
        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        dm?.registerDisplayListener(displayListener, null)
        onDispose { dm?.unregisterDisplayListener(displayListener) }
    }

    // 2. 绑定 Preview + ImageCapture 到生命周期（换摄像头 / 重新打开时重绑）
    LaunchedEffect(cameraProvider, vm.lensFacing, hasCameraPermission, bindAttempt) {
        val provider = cameraProvider ?: return@LaunchedEffect
        val pv = previewView ?: return@LaunchedEffect
        if (!hasCameraPermission || vm.capturedFile != null) return@LaunchedEffect
        vm.cameraReady = false
        vm.cameraError = null
        runCatching {
            val rot = pv.display?.rotation ?: Surface.ROTATION_0
            val p = Preview.Builder().setTargetRotation(rot).build()
            val ic = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .setJpegQuality(92)
                .setTargetRotation(rot)
                .build()
            p.surfaceProvider = pv.surfaceProvider
            provider.unbindAll()
            val c = provider.bindToLifecycle(lifecycleOwner, pickSelector(provider, vm.lensFacing), p, ic)
            capture = ic
            camera = c
            vm.cameraReady = true
            updateFlashInfo(vm, c)
        }.onFailure {
            vm.cameraReady = false
            vm.cameraError = "相机打开失败，请重试"
            runCatching { provider.unbindAll() }
            capture = null
            camera = null
        }
    }

    // 离开页面时解绑本页用例、关闭补光灯，避免占用相机
    DisposableEffect(Unit) {
        onDispose {
            runCatching { camera?.cameraControl?.enableTorch(false) }
            runCatching { cameraProvider?.unbindAll() }
        }
    }

    // 补光灯开关（仅带补光灯的机型显示该按钮）
    LaunchedEffect(vm.flashOn, vm.lensFacing) {
        val c = camera ?: return@LaunchedEffect
        updateFlashInfo(vm, c)
        if (vm.hasFlash) runCatching { c.cameraControl.enableTorch(vm.flashOn) }
    }

    /** 点快门：拍照写入私有佐证目录，保存成功后停在确认态。 */
    fun takePhoto() {
        val ic = capture ?: return
        if (vm.busy || vm.cameraReady.not() || vm.capturedFile != null) return
        val (name, file) = vm.newTempFile(context)
        vm.busy = true
        vm.cameraError = null
        val options = ImageCapture.OutputFileOptions.Builder(file).build()
        ic.takePicture(
            options,
            cameraExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    // 在后台线程判断文件是否真的写入，避免空白照片直接用于留证
                    val len = runCatching { file.length() }.getOrDefault(0L)
                    mainHandler.post {
                        vm.busy = false
                        if (len > 0) {
                            vm.capturedFile = name
                        } else {
                            runCatching { file.delete() }
                            vm.cameraError = "拍照失败，请再试一次"
                        }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    runCatching { file.delete() }
                    mainHandler.post {
                        vm.busy = false
                        vm.cameraError = "拍照失败，请再试一次"
                    }
                }
            }
        )
    }

    // 重拍：丢弃上一张，回到实时预览
    fun retake() {
        vm.capturedFile?.let { EvidenceStore.delete(context, it) }
        vm.capturedFile = null
        vm.cameraError = null
        bindAttempt++
    }

    val captured = vm.capturedFile

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF15120F))
    ) {
        if (hasCameraPermission) {
            // 实时预览：始终挂在树上，拍后展示照片覆盖在它上面
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }.also { previewView = it }
                }
            )
        }

        // 拍后：展示刚拍的照片，供用户确认 / 重拍
        if (captured != null) {
            val bmp = remember(captured) {
                runCatching {
                    val f = EvidenceStore.file(context, captured)
                    val size = bitmapSizeOf(f)
                    var opts: android.graphics.BitmapFactory.Options? = null
                    if (size != null && maxOf(size.first, size.second) > 2400) {
                        // 预览按最长边约 1600px 采样，避免超大原图直接解码占内存
                        val sample = Integer.highestOneBit(maxOf(size.first, size.second) / 1600).coerceAtLeast(1)
                        opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
                    }
                    android.graphics.BitmapFactory.decodeFile(f.absolutePath, opts)
                }.getOrNull()
            }
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "刚拍的照片",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Text(
                        "照片预览失败，可以重拍",
                        color = Color.White,
                        fontSize = 17.sp,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }
        }

        // —— 顶部：渐变遮罩 + 取消 / 切换 / 补光 + 居中叠字（仅取景时显示；拍完后整条遮罩去掉，只显示照片）——
        if (captured == null) Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0xD9000000), DARK_OVERLAY, Color.Transparent)))
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                CaptureTopButton(
                    text = "取消",
                    icon = AppIcons.Cross,
                    contentDescription = "取消拍照",
                    onClick = onCancel
                )
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (vm.hasFlash) {
                            CaptureTopButton(
                                text = if (vm.flashOn) "补光开" else "补光",
                                icon = if (vm.flashOn) AppIcons.Flash else AppIcons.FlashOff,
                                contentDescription = if (vm.flashOn) "关闭补光灯" else "打开补光灯",
                                active = vm.flashOn,
                                onClick = { vm.flashOn = !vm.flashOn }
                            )
                        }
                        CaptureTopButton(
                            text = "切换",
                            icon = AppIcons.SwitchCamera,
                            contentDescription = "切换前后摄像头",
                            onClick = {
                                vm.lensFacing = if (vm.lensFacing == CameraSelector.LENS_FACING_BACK) {
                                    CameraSelector.LENS_FACING_FRONT
                                } else {
                                    CameraSelector.LENS_FACING_BACK
                                }
                            }
                        )
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xB3241C16))
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "请对准药品拍摄",
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(8.dp))
        }

        // —— 中间：无权限 / 出错 / 打开中 ——
        when {
            !hasCameraPermission -> {
                CameraMessageCard(
                    title = "需要相机权限才能拍照留证",
                    detail = "照片只保存在本机，供您自己回看，不会上传，也不会进相册。",
                    action = "允许使用相机",
                    onAction = {
                        // 系统不再弹授权框（永久拒绝）或其实已授权：直接去系统设置页开启
                        val activity = context as? android.app.Activity
                        val canAsk = activity != null && (
                            !hasCameraAccess(context) &&
                                ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
                            )
                        if (canAsk) {
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        } else {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                        .setData(Uri.fromParts("package", context.packageName, null))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                    },
                    secondaryText = "去系统设置开启",
                    onSecondary = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                    .setData(Uri.fromParts("package", context.packageName, null))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                )
            }
            captured == null && vm.cameraError != null -> {
                CameraMessageCard(
                    title = vm.cameraError ?: "相机暂不可用",
                    detail = "也可以返回后直接确认服用了，拍照不是必须的。",
                    action = "重新打开相机",
                    onAction = { bindAttempt++ }
                )
            }
            captured == null && !vm.cameraReady -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("正在打开相机…", color = Color.White.copy(alpha = 0.92f), fontSize = 17.sp)
                }
            }
        }

        // —— 底部：大快门 / 重拍 + 使用照片 ——
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000), Color(0xE6000000))))
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 34.dp, bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (captured == null) {
                CaptureShutter(
                    enabled = hasCameraPermission && vm.cameraReady && !vm.busy,
                    busy = vm.busy,
                    onClick = { takePhoto() }
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    if (vm.busy) "正在保存照片…" else "点一下拍照",
                    color = Color.White.copy(alpha = 0.95f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { retake() },
                        modifier = Modifier.weight(1f).height(60.dp),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.85f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                    ) {
                        Icon(AppIcons.Refresh, null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("重拍", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                    Button(
                        onClick = { onConfirm(captured) },
                        modifier = Modifier.weight(1f).height(60.dp),
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF6A4CE8),
                            contentColor = Color.White
                        )
                    ) {
                        Icon(AppIcons.Check, null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("使用照片", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                }
            }
        }
    }
}

/** 只读图片头拿宽高，不解码像素。 */
private fun bitmapSizeOf(file: File): Pair<Int, Int>? = runCatching {
    val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    android.graphics.BitmapFactory.decodeFile(file.absolutePath, o)
    if (o.outWidth > 0 && o.outHeight > 0) o.outWidth to o.outHeight else null
}.getOrNull()

private fun hasCameraAccess(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

private fun updateFlashInfo(vm: PhotoCaptureActivity.CaptureViewModel, camera: Camera) {
    vm.hasFlash = camera.cameraInfo.hasFlashUnit()
    if (!vm.hasFlash) vm.flashOn = false
}

/** 选镜头：目标镜头不存在时（如模拟器/平板无前摄）回退到另一颗。 */
private fun pickSelector(provider: ProcessCameraProvider, lensFacing: Int): CameraSelector {
    val primary = if (lensFacing == CameraSelector.LENS_FACING_FRONT) CameraSelector.DEFAULT_FRONT_CAMERA
    else CameraSelector.DEFAULT_BACK_CAMERA
    if (provider.hasCamera(primary)) return primary
    val other = if (lensFacing == CameraSelector.LENS_FACING_FRONT) CameraSelector.DEFAULT_BACK_CAMERA
    else CameraSelector.DEFAULT_FRONT_CAMERA
    return if (provider.hasCamera(other)) other else primary
}

/** 顶部按钮（取消 / 切换 / 补光）：圆形图标 + 小字，触控区 ≥56dp。 */
@Composable
private fun CaptureTopButton(
    text: String,
    icon: ImageVector,
    contentDescription: String,
    active: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .semantics { this.contentDescription = contentDescription },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(if (active) Color(0xFFFFD9A8) else Color(0x99000000))
                .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (active) Color(0xFF2A2018) else Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** 底部大快门：大圆环 + 白色内芯；保存中显示进度态。 */
@Composable
private fun CaptureShutter(enabled: Boolean, busy: Boolean, onClick: () -> Unit) {
    val alpha = if (enabled) 1f else 0.45f
    Box(
        modifier = Modifier
            .size(84.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "拍照" },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(84.dp)
                .border(5.dp, Color.White.copy(alpha = alpha * 0.9f), CircleShape)
        )
        Box(
            Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = alpha))
        )
        if (busy) {
            Text("保存中", color = Color(0xFF2A2018), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** 无权限 / 相机出错时居中的说明卡。 */
@Composable
private fun CameraMessageCard(
    title: String,
    detail: String,
    action: String,
    onAction: () -> Unit,
    secondaryText: String? = null,
    onSecondary: (() -> Unit)? = null
) {
    Box(Modifier.fillMaxSize().padding(horizontal = 26.dp), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(12.dp, RoundedCornerShape(24.dp))
                .clip(RoundedCornerShape(24.dp))
                .background(PaperColors.Card)
                .padding(horizontal = 22.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(AppIcons.Camera, null, tint = PaperColors.Violet, modifier = Modifier.size(38.dp))
            Spacer(Modifier.height(10.dp))
            Text(title, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = PaperColors.Ink, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(detail, fontSize = 14.sp, color = PaperColors.Sub, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onAction,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = PaperColors.Action, contentColor = Color.White)
            ) {
                Text(action, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
            }
            if (secondaryText != null && onSecondary != null) {
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onSecondary,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(50)
                ) {
                    Text(secondaryText, fontSize = 15.sp, color = PaperColors.Sub, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("拍照是可选留证，返回后可以直接确认服用了。", fontSize = 12.sp, color = PaperColors.Sub, textAlign = TextAlign.Center)
        }
    }
}
