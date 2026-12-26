package com.medcheck.app.reminder

import android.content.Context
import com.medcheck.app.data.MedRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * "到点未记录时提醒家人"——通过 PushPlus(推送加) 把消息推到家人微信。
 * 用户需关注 PushPlus 公众号获取自己的 token，填入设置即可。
 *
 * 只推一次（每个时段每天一次），不重复打扰。
 */
object FamilyPusher {
    private const val PUSHPLUS_API = "https://www.pushplus.plus/send"
    private const val PREFS = "medcheck_family_push"
    private const val KEY_DONE = "done"

    private val scope = CoroutineScope(Dispatchers.IO)

    /** 到点后超过设定分钟数仍未记录时调用。若已推过或未开启，则静默跳过。 */
    fun pushUncheckin(context: Context, slotId: String, date: String, slotName: String, timeText: String, medText: String) {
        val app = context.applicationContext
        val data = MedRepository.load(app)
        if (!data.familyPushEnabled) return
        val token = data.familyPushToken.trim()
        if (token.isEmpty()) return
        if (wasPushed(app, slotId, date)) return

        val title = "服药提醒：" + slotName
        val content = buildString {
            append("【").append(slotName).append("】").append(timeText).append(" 还没有服药记录。")
            if (medText.isNotBlank()) append("\n（").append(medText).append("）")
            append("\n请提醒家人尽快用药。")
        }

        scope.launch {
            try {
                doSend(token, title, content)
                markPushed(app, slotId, date)
            } catch (t: Throwable) {
                // 网络失败不重试，避免反复打扰；下次时段照常尝试
            }
        }
    }

    private fun doSend(token: String, title: String, content: String) {
        val body = "token=" + URLEncoder.encode(token, "UTF-8") +
            "&title=" + URLEncoder.encode(title, "UTF-8") +
            "&content=" + URLEncoder.encode(content, "UTF-8") +
            "&template=html"
        val conn = URL(PUSHPLUS_API).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            OutputStreamWriter(conn.outputStream, "UTF-8").use { it.write(body) }
            conn.inputStream.close()
        } finally {
            conn.disconnect()
        }
    }

    private fun wasPushed(context: Context, slotId: String, date: String): Boolean {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return sp.getBoolean(slotId + "#" + date, false)
    }

    private fun markPushed(context: Context, slotId: String, date: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(slotId + "#" + date, true).apply()
    }
}
