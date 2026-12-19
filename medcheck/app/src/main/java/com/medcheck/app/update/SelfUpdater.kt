package com.medcheck.app.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL

/**
 * 应用内自动更新：
 * 1. 启动时 / 设置页手动检查 GitHub 最新 Release（公开 API，无需登录）
 * 2. 比对 APK 文件名里的版本号（yaoji-v1.8-debug.apk → 1.8）
 * 3. 下载到私有缓存目录（先直连，失败自动换国内加速镜像）
 * 4. 弹出系统安装界面（Android 要求用户点一次"允许安装"）
 */
object SelfUpdater {

    private const val API = "https://api.github.com/repos/Everett993/medcheck/releases/latest"
    private const val PROXY = "https://gh-proxy.com/"

    data class UpdateInfo(val versionName: String, val url: String, val sizeBytes: Long)

    /** 当前安装的版本名 */
    fun currentVersionName(context: Context): String = try {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, 0)
        }
        info.versionName ?: ""
    } catch (e: Exception) {
        ""
    }

    /** 查询最新版本；有更新返回 UpdateInfo，已是最新/查询失败返回 null */
    suspend fun fetchLatest(currentVersion: String): UpdateInfo? = withContext(Dispatchers.IO) {
        try {
            val conn = URL(API).openConnection() as HttpURLConnection
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("User-Agent", "yaoji-app")
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            if (conn.responseCode != 200) return@withContext null
            val body = conn.inputStream.bufferedReader().readText()
            val json = JSONObject(body)
            val assets = json.getJSONArray("assets")
            var url = ""
            var size = 0L
            var latest = ""
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                val u = a.optString("browser_download_url")
                // 从文件名取版本：yaoji-v1.8-debug.apk → 1.8
                val m = Regex("yaoji-v([0-9.]+)-debug\\.apk").find(u)
                if (u.endsWith(".apk") && m != null) {
                    url = u
                    size = a.optLong("size")
                    latest = m.groupValues[1]
                    break
                }
            }
            if (url.isEmpty() || latest.isEmpty()) return@withContext null
            val info = UpdateInfo(versionName = latest, url = url, sizeBytes = size)
            if (isNewer(latest, currentVersion)) info else null
        } catch (e: Exception) {
            null
        }
    }

    /** 版本号比较：1.10 > 1.9 > 1.8 */
    fun isNewer(latest: String, current: String): Boolean {
        fun parts(v: String) = v.split(".").map { seg ->
            seg.filter { it.isDigit() }.toIntOrNull() ?: 0
        }
        val l = parts(latest)
        val c = parts(current)
        for (i in 0 until maxOf(l.size, c.size)) {
            val a = l.getOrElse(i) { 0 }
            val b = c.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    /** 下载进度回调数据 */
    data class DownloadProgress(
        val downloadedBytes: Long = 0,
        val totalBytes: Long = 0,
        val bytesPerSec: Long = 0,
        /** 直连=GitHub 直连，加速=gh-proxy 镜像 */
        val source: String = ""
    ) {
        val percent: Int get() = if (totalBytes > 0) (downloadedBytes * 100 / totalBytes).toInt() else 0
        val downloadedMB: String get() = String.format("%.1f", downloadedBytes / 1024.0 / 1024.0)
        val totalMB: String get() = if (totalBytes > 0) String.format("%.1f", totalBytes / 1024.0 / 1024.0) else "?"
        val speedMB: String get() = String.format("%.2f", bytesPerSec / 1024.0 / 1024.0)
        /** 预计剩余秒数；速度为 0 时返回 -1 */
        val etaSec: Long get() = if (bytesPerSec > 0 && totalBytes > downloadedBytes) (totalBytes - downloadedBytes) / bytesPerSec else -1
    }

    /** 并发分段下载一个 URL 到文件。返回实际写入字节数；失败抛异常。
     *  6 段并发 + 单线程直连兜底；每段失败自动重试 2 次（指数退避）。
     *  onBytes 从下载线程调用（非挂起），进度上报用 trySend 投递到 Channel，不阻塞下载。 */
    private suspend fun downloadParallel(
        url: String,
        out: File,
        totalHint: Long,
        onBytes: (Long) -> Unit
    ): Long = withContext(Dispatchers.IO) {
        // 先探：支持 Range 且拿到总大小才用多线程，否则退化成单线程
        val probe = URL(url).openConnection() as HttpURLConnection
        probe.connectTimeout = 12_000
        probe.readTimeout = 20_000
        probe.instanceFollowRedirects = true
        probe.setRequestProperty("Range", "bytes=0-0")
        val acceptsRange = probe.responseCode == 206
        // 206 响应带 Content-Range: bytes 0-0/12655490，直接取总大小最可靠
        val contentRange = probe.getHeaderField("Content-Range") // 形如 bytes 0-0/12655490
        val total: Long = contentRange?.substringAfterLast("/")?.toLongOrNull()
            ?: probe.contentLengthLong.takeIf { it > 0 }
            ?: totalHint
        val canParallel = acceptsRange && total > 4_000_000L // 小文件没必要分段
        try {
            if (!canParallel) {
                downloadSingle(url, out, null, totalHint, onBytes)
                out.length()
            } else {
                val SEGMENTS = 6
                val segSize = total / SEGMENTS
                val tmpDir = File(out.parentFile, out.name + ".parts").apply { mkdirs() }
                try {
                    // 6 段并发，每段独立重试；任何一段最终失败抛异常
                    coroutineScope {
                        val jobs = (0 until SEGMENTS).map { seg ->
                            launch {
                                val start = seg * segSize
                                val end = if (seg == SEGMENTS - 1) total - 1 else (seg + 1) * segSize - 1
                                val partFile = File(tmpDir, "part$seg")
                                var attempt = 0
                                while (true) {
                                    try {
                                        val expected = end - start + 1
                                        if (partFile.exists() && partFile.length() == expected) break // 断点续传：段已完整
                                        downloadSingle(url, partFile, start to end, expected, onBytes)
                                        break
                                    } catch (e: Exception) {
                                        attempt++
                                        if (attempt >= 3) throw e
                                        delay(800L * attempt)
                                    }
                                }
                            }
                        }
                        jobs.joinAll()
                    }
                    // 校验所有段齐全再拼接
                    var written = 0L
                    RandomAccessFile(out, "rw").use { raf ->
                        raf.setLength(0)
                        for (seg in 0 until SEGMENTS) {
                            val partFile = File(tmpDir, "part$seg")
                            val start = seg * segSize
                            val buf = ByteArray(64 * 1024)
                            FileInputStream(partFile).use { fin ->
                                raf.seek(start)
                                while (true) {
                                    val n = fin.read(buf)
                                    if (n < 0) break
                                    raf.write(buf, 0, n)
                                }
                            }
                            written += partFile.length()
                        }
                    }
                    if (out.length() != total) throw java.io.IOException("拼接后大小不符：${out.length()} != $total")
                    written
                } finally {
                    tmpDir.deleteRecursively()
                }
            }
        } finally {
            probe.disconnect()
        }
    }

    /** 单线程下载（整个文件或某个区间）。range 为 null 时下载整文件。 */
    private fun downloadSingle(
        url: String,
        out: File,
        range: Pair<Long, Long>?,
        expected: Long,
        onBytes: (Long) -> Unit
    ) {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 45_000
        conn.instanceFollowRedirects = true
        if (range != null) conn.setRequestProperty("Range", "bytes=${range.first}-${range.second}")
        val code = conn.responseCode
        if (code !in 200..299) { conn.disconnect(); throw java.io.IOException("HTTP $code") }
        var got = 0L
        conn.inputStream.use { input ->
            RandomAccessFile(out, "rw").use { raf ->
                raf.setLength(0)
                if (range != null && code != 206) {
                    throw java.io.IOException("服务器不支持断点") // 防止整文件被当成区间重复下载
                }
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    raf.write(buf, 0, n)
                    got += n
                    onBytes(got)
                }
            }
        }
        conn.disconnect()
        if (expected > 0 && got != expected) throw java.io.IOException("长度不符: $got != $expected")
    }

    /** 下载最新 APK 到私有缓存；多线程分段并发（快 2-3 倍），失败自动换加速镜像。
     *  onProgress 每 0.3 秒回调一次进度（已下载 MB / 总 MB / 速度 / 来源 / 百分比）。 */
    suspend fun downloadApk(
        context: Context,
        info: UpdateInfo,
        onProgress: (suspend (DownloadProgress) -> Unit)? = null
    ): File? = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val out = File(dir, "update.apk")
        out.delete()
        val candidates = listOf("GitHub直连" to info.url, "加速镜像" to (PROXY + info.url))
        for ((label, u) in candidates) {
            val progressCh = kotlinx.coroutines.channels.Channel<Long>(capacity = 64)
            try {
                val downloaded = java.util.concurrent.atomic.AtomicLong(0)
                // 进度通过 Channel 汇聚，由并行协程消费（可挂起调用 onProgress）
                val reporter = launch {
                    var lastReport = 0L
                    var lastTime = System.currentTimeMillis()
                    var lastBytes = 0L
                    var speed = 0L
                    val startedAt = lastTime
                    for (cur in progressCh) {
                        val now = System.currentTimeMillis()
                        if (now - lastReport >= 300) {
                            val dt = now - lastTime
                            if (dt >= 1000) {
                                speed = (cur - lastBytes) * 1000 / dt
                                lastBytes = cur
                                lastTime = now
                            } else if (speed == 0L && cur > 0) {
                                speed = cur * 1000 / (now - startedAt).coerceAtLeast(1)
                            }
                            onProgress?.invoke(DownloadProgress(cur, info.sizeBytes, speed, label))
                            lastReport = now
                        }
                    }
                }
                downloadParallel(u, out, info.sizeBytes) { delta ->
                    val cur = downloaded.addAndGet(delta)
                    progressCh.trySend(cur)
                }
                // 下载完成：关掉 channel 让 reporter 消费完退出
                progressCh.close()
                reporter.join()
                onProgress?.invoke(DownloadProgress(out.length(), out.length(), 0L, label))
                if (out.length() > 1_000_000L) {
                    return@withContext out
                }
            } catch (e: Exception) {
                // 换下一个源重试；关 channel 确保 reporter 不悬挂（重复 close 无害）
                progressCh.close()
            }
        }
        null
    }

    /** 是否已授予"安装未知应用"权限 */
    fun hasInstallPermission(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 26) context.packageManager.canRequestPackageInstalls() else true

    /** 跳到系统"允许安装未知应用"开关页 */
    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /** 弹出系统安装界面 */
    fun installApk(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /**
     * 一条龙：检查 → 下载（带进度回调）→ 弹安装。
     * onResult 在主线程回调提示文字（成功/失败/进度说明）。
     */
    suspend fun checkAndInstall(
        context: Context,
        onResult: (String) -> Unit,
        onProgress: (suspend (DownloadProgress) -> Unit)? = null
    ) {
        val current = currentVersionName(context)
        onResult("正在检查更新…")
        val info = fetchLatest(current)
        if (info == null) {
            onResult("已是最新版本 ✓")
            return
        }
        onResult("发现新版本 v${info.versionName}，正在下载…")
        val file = downloadApk(context, info) { p ->
            onProgress?.invoke(p)
            val eta = if (p.etaSec > 0) "，约剩 ${p.etaSec} 秒" else ""
            onResult("正在下载 v${info.versionName}：${p.downloadedMB}/${p.totalMB}MB（${p.percent}%）· ${p.speedMB}MB/s · ${p.source}${eta}")
        }
        if (file == null) {
            onResult("下载失败，请检查网络后重试")
            return
        }
        onResult("下载完成 v${info.versionName}（${file.length() / 1024 / 1024}MB）")
        if (!hasInstallPermission(context)) {
            openInstallPermissionSettings(context)
            onResult("请先在系统设置里允许\"药记\"安装应用，然后回到设置页再点一次\"安装更新\"")
            return
        }
        installApk(context, file)
    }
}
