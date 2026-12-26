package com.medcheck.app

import android.app.Application
import com.medcheck.app.data.MedRepository
import com.medcheck.app.data.TimeLogic
import com.medcheck.app.reminder.AlarmScheduler
import com.medcheck.app.reminder.NotificationHelper
import com.medcheck.app.widget.WidgetUpdater

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        MedRepository.init(this)
        NotificationHelper.ensureChannels(this)
        AlarmScheduler.rescheduleAll(this)
        NotificationHelper.refreshActiveNotifications(this)
        // 应用被系统清理后重新打开时，恢复目前进行中/待补记的分钟复查；没有需提醒时段则不保留自刷新。
        if (TimeLogic.dueStates(MedRepository.load(this)).isNotEmpty()) {
            AlarmScheduler.scheduleMinuteTick(this)
        } else {
            AlarmScheduler.cancelMinuteTick(this)
        }
        WidgetUpdater.updateAll(this)
    }
}
