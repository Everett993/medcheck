package com.medcheck.app.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.medcheck.app.MainActivity
import com.medcheck.app.R
import com.medcheck.app.fullScreenCheckInIntent
import com.medcheck.app.data.CheckIn
import com.medcheck.app.data.DoseSlot
import com.medcheck.app.data.MedRepository
import com.medcheck.app.data.Medicine
import com.medcheck.app.data.SlotDayState
import com.medcheck.app.data.TimeLogic

/**
 * 通知栏提醒：
 * - 常驻提醒通知（每个未打卡时段一条），点击通知上的「打卡」按钮即可记录，不需要打开 App。
 * - 打卡成功 / 撤销后发一条“回执通知”，也带「撤销」按钮。
 */
object NotificationHelper {
    const val CHANNEL_REMIND = "medcheck_remind"
    const val CHANNEL_DONE = "medcheck_done"

    /** 已过时段仍未打卡时，每隔这么久升级一次震动提醒（毫秒） */
    private const val OVERDUE_VIBRATE_MS = 5 * 60_000L

    const val ACTION_CHECK_IN = "com.medcheck.app.ACTION_CHECK_IN"
    const val ACTION_UNDO = "com.medcheck.app.ACTION_UNDO"
    const val EXTRA_SLOT_ID = "extra_slot_id"
    const val EXTRA_DATE = "extra_date"
    const val EXTRA_MED_ID = "extra_med_id"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val data = MedRepository.load(context.applicationContext)
        // 渠道的声音/震动在创建后就固定了，改设置必须删掉重建才生效。
        // 记录上次创建时的开关状态，变了就重建渠道。
        val sp = context.getSharedPreferences("medcheck_channels", Context.MODE_PRIVATE)
        val lastSig = sp.getString("remind_sig", null)
        val newSig = "v=" + data.vibrate + ",s=" + data.sound
        val needRebuild = lastSig != null && lastSig != newSig

        if (needRebuild) {
            nm.deleteNotificationChannel(CHANNEL_REMIND)
        }

        // 提醒通道：高优先级 + 声音默认开启 + 震动按开关；锁屏上也会显示。
        val ch = NotificationChannel(
            CHANNEL_REMIND,
            context.getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notif_channel_desc)
            enableVibration(data.vibrate)
            if (data.vibrate) vibrationPattern = longArrayOf(0, 300)
            // 响铃：默认开启（改用系统默认提醒音），用户可在系统里改
            if (data.sound) {
                setSound(
                    android.provider.Settings.System.DEFAULT_NOTIFICATION_URI,
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
            } else {
                setSound(null, null)
            }
            setBypassDnd(false)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(ch)
        sp.edit().putString("remind_sig", newSig).apply()

        if (nm.getNotificationChannel(CHANNEL_DONE) == null) {
            val ch2 = NotificationChannel(
                CHANNEL_DONE,
                context.getString(R.string.notif_channel_done_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_channel_done_desc)
                enableVibration(false)
                setSound(null, null)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(ch2)
        }
    }

    fun notificationIdFor(slotId: String, date: String): Int {
        return ("rem_" + slotId + "#" + date).hashCode()
    }

    /** 根据当前数据刷新所有提醒通知：需要提醒的显示，不需要的取消。返回是否有提醒处于激活状态。 */
    fun refreshActiveNotifications(context: Context): Boolean {
        ensureChannels(context)
        val app = context.applicationContext
        val data = MedRepository.load(app)
        val due = TimeLogic.dueStates(data)
        val nm = NotificationManagerCompat.from(app)

        val dueIds = due.map { notificationIdFor(it.slot.id, it.date) }.toSet()
        // 取消所有不再需要提醒的通知
        val active = activeNotificationIds(app)
        active.filterNot { it in dueIds }.forEach { nm.cancel(it) }

        due.forEach { state ->
            showDueNotification(app, state)
        }
        saveActiveIds(app, dueIds)
        return due.isNotEmpty()
    }

    private fun showDueNotification(context: Context, state: SlotDayState) {
        val app = context.applicationContext
        val slot = state.slot
        val data = MedRepository.load(app)
        val med = slot.defaultMedId?.let { id -> data.medicines.firstOrNull { it.id == id } }

        val title = app.getString(R.string.notif_dose_title, slot.name)
        val overdueMin = maxOf(0, state.nowMin - slot.endMin)
        val overdue = if (state.isOverdue) {
            val h = overdueMin / 60
            val m = overdueMin % 60
            if (h > 0) app.getString(R.string.overdue_hour, h, m) else app.getString(R.string.overdue_min, m)
        } else null

        val texts = buildList {
            if (med != null) {
                add(
                    if (overdue != null) {
                        app.getString(R.string.notif_dose_text_plain, med.name, med.dose.ifBlank { med.kindLabel() }) + " · " + overdue
                    } else {
                        app.getString(R.string.notif_dose_text, med.name, med.dose.ifBlank { med.kindLabel() }, slot.name)
                    }
                )
            } else {
                add(slot.name + " · " + TimeLogic.fmtMin(slot.startMin) + "–" + TimeLogic.fmtMin(slot.endMin))
            }
        }

        val checkInPi = actionPendingIntent(app, ACTION_CHECK_IN, slot.id, state.date, med?.id)
        val contentPi = PendingIntent.getActivity(
            app, slot.id.hashCode(), Intent(app, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(app, CHANNEL_REMIND)
            .setSmallIcon(R.drawable.ic_widget_pill)
            .setContentTitle(title)
            .setContentText(texts.joinToString("\n"))
            .setStyle(NotificationCompat.BigTextStyle().bigText(texts.joinToString("\n")))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(false)
            .setOngoing(true)
            .setContentIntent(contentPi)
            .addAction(0, app.getString(R.string.notif_checkin), checkInPi)

        // 锁屏全屏打卡：手机锁屏时到点直接弹出打卡界面，不解锁就能点（解锁状态则由系统降级为普通通知）
        if (data.fullScreenCheckIn) {
            builder.setFullScreenIntent(fullScreenPendingIntent(app, slot.id, state.date, med?.id), true)
            // MIUI 部分机型需要通知带 CATEGORY_CALL 之外的高优先级类别才肯弹全屏；保持 CATEGORY_REMINDER + 高优先级即可
        }

        val nm = NotificationManagerCompat.from(app)
        val id = notificationIdFor(slot.id, state.date)

        // 已过时段（state.isOverdue）仍未打卡 → 每隔 OVERDUE_VIBRATE_MS 升级一次震动提醒。
        // 具体做法：取消旧通知再重发，并关闭 onlyAlertOnce，让通知能再次震动/提示。
        val escalateVibrate = state.isOverdue && shouldEscalateVibrate(app, slot.id, state.date)
        if (escalateVibrate) {
            builder.setOnlyAlertOnce(false)
            nm.cancel(id)
            nm.notify(id, builder.build())
            saveEscalationTime(app, slot.id, state.date, System.currentTimeMillis())
        } else {
            // 第一次弹出：若开启语音播报，播报一次"该吃药了/该打针了"。
            // 优先播放用户自己录的播报音频；没有录音时才用 TTS（支持自定义词与音色）。
            if (data.voiceAnnouncement) {
                if (VoiceAudioStore.exists(app, data.voiceCustomAudio)) {
                    VoicePlayer.playOnce(app, data.voiceCustomAudio)
                } else {
                    val isInjection = med?.kind == com.medcheck.app.data.MedKind.INJECTION
                    val say = VoiceAnnouncer.buildAnnouncement(data, isInjection, slot.name, med?.name)
                    VoiceAnnouncer.speak(app, data.voiceGender, say)
                }
            }
            builder.setOnlyAlertOnce(true)
            nm.notify(id, builder.build())
        }
    }

    private fun shouldEscalateVibrate(context: Context, slotId: String, date: String): Boolean {
        val sp = context.getSharedPreferences("medcheck_vibe", Context.MODE_PRIVATE)
        val last = sp.getLong(slotId + "#" + date, 0L)
        return System.currentTimeMillis() - last >= OVERDUE_VIBRATE_MS
    }

    private fun saveEscalationTime(context: Context, slotId: String, date: String, t: Long) {
        context.getSharedPreferences("medcheck_vibe", Context.MODE_PRIVATE)
            .edit().putLong(slotId + "#" + date, t).apply()
    }

    /** 打卡成功后的回执通知（带“撤销”） */
    fun showDoneReceipt(context: Context, record: CheckIn) {
        ensureChannels(context)
        val app = context.applicationContext
        val undoPi = actionPendingIntent(app, ACTION_UNDO, record.slotId, record.date, record.medId)
        val title = app.getString(R.string.notif_done_title, record.slotName)
        val text = app.getString(R.string.notif_done_text, record.medName + (if (record.medDose.isNotBlank()) " · " + record.medDose else ""))
        val builder = NotificationCompat.Builder(app, CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_check)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setTimeoutAfter(60 * 60 * 1000L)
            .addAction(0, app.getString(R.string.notif_undo), undoPi)
        NotificationManagerCompat.from(app).notify(notificationIdFor(record.slotId, record.date) + 1, builder.build())
    }

    fun cancelActiveNotifications(context: Context) {
        val app = context.applicationContext
        val nm = NotificationManagerCompat.from(app)
        activeNotificationIds(app).forEach { nm.cancel(it) }
        saveActiveIds(app, emptySet())
    }

    private fun actionPendingIntent(context: Context, action: String, slotId: String, date: String, medId: String?): PendingIntent {
        val intent = Intent(context, ActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_SLOT_ID, slotId)
            putExtra(EXTRA_DATE, date)
            putExtra(EXTRA_MED_ID, medId)
        }
        val code = (action + slotId + date).hashCode()
        return PendingIntent.getBroadcast(
            context, code, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun fullScreenPendingIntent(context: Context, slotId: String, date: String, medId: String?): PendingIntent {
        val intent = fullScreenCheckInIntent(context, slotId, date, medId)
        val code = ("fullscreen" + slotId + date).hashCode()
        return PendingIntent.getActivity(
            context, code, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun activeNotificationIds(context: Context): Set<Int> {
        val sp = context.getSharedPreferences("medcheck_active", Context.MODE_PRIVATE)
        val raw = sp.getString("ids", "") ?: ""
        if (raw.isBlank()) return emptySet()
        return raw.split(",").mapNotNull { it.toIntOrNull() }.toSet()
    }

    private fun saveActiveIds(context: Context, ids: Set<Int>) {
        val sp = context.getSharedPreferences("medcheck_active", Context.MODE_PRIVATE)
        sp.edit().putString("ids", ids.joinToString(",")).apply()
    }

    private fun Medicine.kindLabel(): String =
        if (kind == com.medcheck.app.data.MedKind.INJECTION) "注射" else "药片"
}

/** 供小组件/ActionReceiver 共用：查找某时段当天的记录 */
fun MedRepository.recordFor(context: Context, slotId: String, date: String): CheckIn? =
    load(context).records.firstOrNull { it.slotId == slotId && it.date == date }
