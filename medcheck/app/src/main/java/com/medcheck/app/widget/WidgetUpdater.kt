package com.medcheck.app.widget

import android.content.Context
import com.medcheck.app.data.MedRepository
import com.medcheck.app.data.TimeLogic
import com.medcheck.app.reminder.AlarmScheduler
import com.medcheck.app.reminder.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.glance.appwidget.updateAll

/** 小组件 / 后台操作的统一入口：打卡、撤销、刷新。 */
object WidgetUpdater {

    private val scope = CoroutineScope(Dispatchers.Main.immediate)

    /** 刷新所有桌面小组件（不阻塞调用方；如果当前没有拖动小组件实例，会静默忽略异常） */
    fun updateAll(context: Context) {
        val app = context.applicationContext
        scope.launch {
            runCatching { MedWidget().updateAll(app) }
        }
    }

    fun checkIn(context: Context, slotId: String) {
        val app = context.applicationContext
        val data = MedRepository.load(app)
        val slot = data.slots.firstOrNull { it.id == slotId } ?: return
        val date = TimeLogic.dateStr(TimeLogic.today())
        val med = slot.defaultMedId?.let { id -> data.medicines.firstOrNull { it.id == id } }
        MedRepository.checkIn(app, date, slot, med)
        afterChange(app)
    }

    fun undo(context: Context, slotId: String) {
        val app = context.applicationContext
        val date = TimeLogic.dateStr(TimeLogic.today())
        MedRepository.undoCheckIn(app, date, slotId)
        afterChange(app)
    }

    private fun afterChange(context: Context) {
        NotificationHelper.refreshActiveNotifications(context)
        val due = TimeLogic.dueStates(MedRepository.load(context))
        if (due.isNotEmpty()) AlarmScheduler.scheduleMinuteTick(context) else AlarmScheduler.cancelMinuteTick(context)
        updateAll(context)
    }
}
