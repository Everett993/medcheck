package com.medcheck.app.reminder

import android.content.Context
import androidx.core.content.FileProvider
import android.net.Uri
import java.io.File

/**
 * 打卡佐证文件（照片 / 录音）的存取与自动清理。
 *
 * 所有佐证文件都保存在 App 私有目录 filesDir/evidence 下，
 * 不会出现在手机相册、也不会占用相册空间。
 * 打卡记录本身（几点、哪个时段、佐证方式）永远保留，
 * 只有照片/录音这个“文件本体”会在 [evidenceDays] 天后被自动删除，
 * 避免手机里堆积大量照片和录音。
 */
object EvidenceStore {

    private const val DIR = "evidence"

    fun dir(context: Context): File {
        val d = File(context.filesDir, DIR)
        if (!d.exists()) d.mkdirs()
        return d
    }

    /** 生成一个新的文件名（按时间戳，天然有序） */
    fun newFileName(ext: String): String =
        System.currentTimeMillis().toString() + "_" + (Math.random() * 1_000_000).toInt() + "." + ext

    /** 把一个已有的文件（如拍照/录音产生的）移动到私有佐证目录，返回文件名（不含路径）；失败返回 null */
    fun moveInto(context: Context, src: File, name: String): String? {
        return try {
            val target = File(dir(context), name)
            if (src.renameTo(target)) {
                name
            } else {
                src.copyTo(target, overwrite = true)
                src.delete()
                name
            }
        } catch (e: Exception) {
            null
        }
    }

    /** 删除指定佐证文件（按文件名） */
    fun delete(context: Context, fileName: String) {
        runCatching {
            val f = File(dir(context), fileName)
            if (f.exists()) f.delete()
        }
    }

    /**
     * 清理超过 keepDays 天的佐证文件。
     * 返回删除的文件数量。
     */
    fun cleanup(context: Context, keepDays: Int): Int {
        return runCatching {
            val cutoff = System.currentTimeMillis() - keepDays * 24L * 3600 * 1000
            var deleted = 0
            dir(context).listFiles()?.forEach { f ->
                if (f.isFile && f.lastModified() < cutoff) {
                    if (f.delete()) deleted++
                }
            }
            deleted
        }.getOrDefault(0)
    }

    /** 为某个佐证文件生成可供相机写入的 content Uri（通过 FileProvider） */
    fun contentUriFor(context: Context, fileName: String): Uri? {
        val f = File(dir(context), fileName)
        return runCatching {
            FileProvider.getUriForFile(
                context,
                context.packageName + ".fileprovider",
                f
            )
        }.getOrNull()
    }

    /** 根据文件名取到实际 File */
    fun file(context: Context, fileName: String): File = File(dir(context), fileName)
}
