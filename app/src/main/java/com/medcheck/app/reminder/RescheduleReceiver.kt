package com.medcheck.app.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.medcheck.app.data.MedRepository
import com.medcheck.app.data.TimeLogic
import com.medcheck.app.widget.WidgetUpdater

/** 每天 0:05 触发：重新安排所有闹钟（跨天）并刷新通知/小组件。 */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        AlarmScheduler.rescheduleAll(app)
        NotificationHelper.refreshActiveNotifications(app)
        if (TimeLogic.dueStates(MedRepository.load(app)).isNotEmpty()) {
            AlarmScheduler.scheduleMinuteTick(app)
        }
        WidgetUpdater.updateAll(app)
    }
}
