package com.medcheck.app.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.medcheck.app.CheckInActivity
import com.medcheck.app.R
import com.medcheck.app.fullScreenCheckInIntent
import com.medcheck.app.data.CheckIn
import com.medcheck.app.data.MedKind
import com.medcheck.app.data.MedRepository
import com.medcheck.app.data.Medicine
import com.medcheck.app.data.PrescriptionItem
import com.medcheck.app.data.SlotDayState
import com.medcheck.app.data.TimeLogic

/**
 * 通知只负责提醒和打开确认页。任何通知按钮、锁屏页面打开动作都不会直接写入服药记录。
 * 回执由用户在确认页明确选择“吃完了”或拍照保存后触发。
 */
object NotificationHelper {
    const val CHANNEL_REMIND = "medcheck_remind"
    const val CHANNEL_DONE = "medcheck_done"
    private const val OVERDUE_VIBRATE_MS = 5 * 60_000L
    const val ACTION_CHECK_IN = "com.medcheck.app.ACTION_CHECK_IN"
    const val ACTION_OPEN_CHECK_IN = "com.medcheck.app.ACTION_OPEN_CHECK_IN"
    const val EXTRA_SLOT_ID = "extra_slot_id"
    const val EXTRA_DATE = "extra_date"
    const val EXTRA_MED_ID = "extra_med_id"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val data = MedRepository.load(context.applicationContext)
        val sp = context.getSharedPreferences("medcheck_channels", Context.MODE_PRIVATE)
        val newSig = "v2=" + data.vibrate + ",s=" + data.sound
        if (sp.getString("remind_sig", null) != newSig) {
            // 提醒文案和用途已调整，删除提醒渠道以使用新的说明；保留声音/震动设置。
            nm.deleteNotificationChannel(CHANNEL_REMIND)
            sp.edit().putString("remind_sig", newSig).apply()
        }
        val existing = nm.getNotificationChannel(CHANNEL_REMIND)
        if (existing == null) {
            val ch = NotificationChannel(CHANNEL_REMIND, context.getString(R.string.notif_channel_name), NotificationManager.IMPORTANCE_HIGH).apply {
                description = context.getString(R.string.notif_channel_desc)
                enableVibration(data.vibrate)
                if (data.vibrate) vibrationPattern = longArrayOf(0, 300)
                if (data.sound) setSound(android.provider.Settings.System.DEFAULT_NOTIFICATION_URI, android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setBypassDnd(false)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(ch)
        }
        if (nm.getNotificationChannel(CHANNEL_DONE) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL_DONE, context.getString(R.string.notif_channel_done_name), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.notif_channel_done_desc)
                enableVibration(false)
                setSound(null, null)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            })
        }
    }

    fun notificationIdFor(slotId: String, date: String): Int = ("rem_" + slotId + "#" + date).hashCode()

    fun refreshActiveNotifications(context: Context): Boolean {
        ensureChannels(context)
        val app = context.applicationContext
        val data = MedRepository.load(app)
        val due = TimeLogic.dueStates(data)
        val nm = NotificationManagerCompat.from(app)
        val dueIds = due.map { notificationIdFor(it.slot.id, it.date) }.toSet()
        activeNotificationIds(app).filterNot { it in dueIds }.forEach { nm.cancel(it) }
        due.forEach { showDueNotification(app, it) }
        saveActiveIds(app, dueIds)
        return due.isNotEmpty()
    }

    private fun doseLines(slot: com.medcheck.app.data.DoseSlot, medicines: List<Medicine>, recorded: List<com.medcheck.app.data.RecordedMedicine>? = null): String {
        if (recorded != null && recorded.isNotEmpty()) return recorded.joinToString("\n") { it.name + if (it.dose.isNotBlank()) " · " + it.dose else "" }
        val byId = medicines.associateBy { it.id }
        val names = slot.doses.mapNotNull { item -> byId[item.medId]?.let { m -> m.name + if (item.dose.ifBlank { m.dose }.isNotBlank()) " · " + item.dose.ifBlank { m.dose } else "" } }
        return names.joinToString("\n").ifBlank { "未选择药品" }
    }

    private fun showDueNotification(context: Context, state: SlotDayState) {
        val app = context.applicationContext
        val slot = state.slot
        val data = MedRepository.load(app)
        val byId = data.medicines.associateBy { it.id }
        val title = app.getString(R.string.notif_dose_title, slot.name)
        val overdueMin = maxOf(0, ((state.nowMillis - state.closesAt) / 60_000L).toInt())
        val overdue = if (state.isOverdue) {
            val h = overdueMin / 60
            val m = overdueMin % 60
            if (h > 0) app.getString(R.string.overdue_hour, h, m) else app.getString(R.string.overdue_min, m)
        } else null
        val lines = doseLines(slot, data.medicines)
        val text = TimeLogic.timeRange(slot) + "\n" + lines + if (overdue != null) "\n" + overdue else ""
        val openPi = openConfirmPendingIntent(app, slot.id, state.date)
        val builder = NotificationCompat.Builder(app, CHANNEL_REMIND)
            .setSmallIcon(R.drawable.ic_widget_pill)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(false)
            .setOngoing(true)
            .setContentIntent(openPi)
            .addAction(0, app.getString(R.string.notif_checkin), openPi)
        if (data.fullScreenCheckIn) {
            builder.setFullScreenIntent(fullScreenPendingIntent(app, slot.id, state.date), true)
        }
        val nm = NotificationManagerCompat.from(app)
        val id = notificationIdFor(slot.id, state.date)
        val escalate = state.isOverdue && shouldEscalateVibrate(app, slot.id, state.date)
        if (escalate) {
            builder.setOnlyAlertOnce(false)
            nm.cancel(id)
            nm.notify(id, builder.build())
            saveEscalationTime(app, slot.id, state.date, System.currentTimeMillis())
        } else {
            if (!state.isOverdue && data.voiceAnnouncement && !isFreshDuplicate(app, slot.id, state.date)) {
                // 新增闹钟和分钟复查可能在同一分钟相遇。只在第一次到点时播报，避免重复播报。
                if (VoiceAudioStore.exists(app, data.voiceCustomAudio)) VoicePlayer.playOnce(app, data.voiceCustomAudio)
                else {
                    val isInjection = slot.doses.any { byId[it.medId]?.kind == MedKind.INJECTION }
                    val names = slot.doses.mapNotNull { byId[it.medId]?.name }
                    VoiceAnnouncer.speak(app, data.voiceGender, VoiceAnnouncer.buildAnnouncement(data, isInjection, slot.name, names.joinToString("、").ifBlank { null }))
                }
            }
            builder.setOnlyAlertOnce(true)
            nm.notify(id, builder.build())
        }
    }

    private fun isFreshDuplicate(context: Context, slotId: String, date: String): Boolean {
        val sp = context.getSharedPreferences("medcheck_voice_once", Context.MODE_PRIVATE)
        val key = slotId + "#" + date
        val now = System.currentTimeMillis()
        if (now - sp.getLong(key, 0L) < 60_000L * 2) return true
        sp.edit().putLong(key, now).apply()
        return false
    }

    private fun shouldEscalateVibrate(context: Context, slotId: String, date: String): Boolean {
        val sp = context.getSharedPreferences("medcheck_vibe", Context.MODE_PRIVATE)
        return System.currentTimeMillis() - sp.getLong(slotId + "#" + date, 0L) >= OVERDUE_VIBRATE_MS
    }

    private fun saveEscalationTime(context: Context, slotId: String, date: String, t: Long) {
        context.getSharedPreferences("medcheck_vibe", Context.MODE_PRIVATE).edit().putLong(slotId + "#" + date, t).apply()
    }

    /** 只由用户明确完成的记录调用。 */
    fun showDoneReceipt(context: Context, record: CheckIn) {
        ensureChannels(context)
        val app = context.applicationContext
        val title = app.getString(R.string.notif_done_title, record.slotName)
        val lateTag = if (record.late) "超时补记 · " else ""
        val text = lateTag + record.recordedMedicines.joinToString("、") { it.name + if (it.dose.isNotBlank()) " · " + it.dose else "" }.ifBlank { "未选择药品" }
        val open = openConfirmPendingIntent(app, record.slotId, record.date)
        val builder = NotificationCompat.Builder(app, CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_check)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setTimeoutAfter(60 * 60 * 1000L)
        NotificationManagerCompat.from(app).notify(notificationIdFor(record.slotId, record.date) + 1, builder.build())
    }

    fun cancelActiveNotifications(context: Context) {
        val app = context.applicationContext
        val nm = NotificationManagerCompat.from(app)
        activeNotificationIds(app).forEach { nm.cancel(it) }
        saveActiveIds(app, emptySet())
    }

    /** 通知的内容和动作都只打开这一归属日期的确认页，不使用旧 ACTION_CHECK_IN 写入。 */
    private fun openConfirmPendingIntent(context: Context, slotId: String, date: String): PendingIntent {
        val intent = Intent(context, CheckInActivity::class.java).apply {
            action = ACTION_OPEN_CHECK_IN
            data = Uri.Builder().scheme("medcheck").authority("confirm").appendPath(slotId).appendPath(date).build()
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(CheckInActivity.EXTRA_SLOT_ID, slotId)
            putExtra(CheckInActivity.EXTRA_DATE, date)
        }
        return PendingIntent.getActivity(context, ("open" + slotId + date).hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun fullScreenPendingIntent(context: Context, slotId: String, date: String): PendingIntent =
        PendingIntent.getActivity(context, ("fullscreen" + slotId + date).hashCode(), fullScreenCheckInIntent(context, slotId, date, null), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun activeNotificationIds(context: Context): Set<Int> =
        context.getSharedPreferences("medcheck_active", Context.MODE_PRIVATE).getString("ids", "").orEmpty().split(",").mapNotNull { it.toIntOrNull() }.toSet()

    private fun saveActiveIds(context: Context, ids: Set<Int>) {
        context.getSharedPreferences("medcheck_active", Context.MODE_PRIVATE).edit().putString("ids", ids.joinToString(",")).apply()
    }
}

fun MedRepository.recordFor(context: Context, slotId: String, date: String): CheckIn? =
    load(context).records.firstOrNull { it.slotId == slotId && it.date == date }
