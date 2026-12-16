package com.medcheck.app

import android.app.Application
import com.medcheck.app.data.MedRepository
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
        WidgetUpdater.updateAll(this)
    }
}
