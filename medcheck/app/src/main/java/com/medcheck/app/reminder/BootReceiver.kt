package com.medcheck.app.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.medcheck.app.data.MedRepository
import com.medcheck.app.data.TimeLogic
import com.medcheck.app.widget.WidgetUpdater

/** 开机 / 更新后恢复闹钟；如果当前有未打卡时段，立刻刷新通知。 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.QUICKBOOT_POWERON" -> {
                AlarmScheduler.rescheduleAll(app)
                NotificationHelper.refreshActiveNotifications(app)
                if (TimeLogic.dueStates(MedRepository.load(app)).isNotEmpty()) {
                    AlarmScheduler.scheduleMinuteTick(app)
                }
                WidgetUpdater.updateAll(app)
            }
        }
    }
}
