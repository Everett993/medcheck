package com.medcheck.app.widget

import android.content.Context
import com.medcheck.app.data.MedRepository
import com.medcheck.app.data.TimeLogic
import com.medcheck.app.fullScreenCheckInIntent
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
        // 强绑定打卡：小组件一键打卡也要先做拍照/语音确认，不能直接记
        if (data.strongBinding) {
            val existing = MedRepository.findRecord(app, date, slotId)
            if (existing == null) {
                val medId = slot.defaultMedId
                val intent = fullScreenCheckInIntent(app, slotId, date, medId)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                app.startActivity(intent)
            }
            return
        }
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
