package com.medcheck.app.widget

import android.content.Context
import com.medcheck.app.data.MedRepository
import com.medcheck.app.data.TimeLogic
import com.medcheck.app.fullScreenCheckInIntent
import com.medcheck.app.reminder.AlarmScheduler
import com.medcheck.app.reminder.NotificationHelper

/** 小组件 / 后台操作的统一入口：打卡（不可撤销）、刷新。 */
object WidgetUpdater {

    /** 刷新所有桌面小组件（不阻塞调用方；如果当前没有拖动小组件实例，会静默忽略异常） */
    fun updateAll(context: Context) {
        val app = context.applicationContext
        try {
            val mgr = android.appwidget.AppWidgetManager.getInstance(app)
            val ids = mgr.getAppWidgetIds(
                android.content.ComponentName(app, MedWidgetReceiver::class.java)
            )
            if (ids.isEmpty()) return
            val data = try {
                MedRepository.load(app)
            } catch (e: Exception) {
                MedRepository.empty()
            }
            val medNames = data.medicines.associate { it.id to it.name }
            val states = try {
                TimeLogic.todayStates(data)
            } catch (e: Exception) {
                emptyList()
            }
            val views = com.medcheck.app.widget.buildViews(app, states, medNames)
            mgr.updateAppWidget(android.content.ComponentName(app, MedWidgetReceiver::class.java), views)
        } catch (e: Exception) {
            // 没有小组件实例 / 桌面未就绪时静默忽略
        }
    }

    fun checkIn(context: Context, slotId: String) {
        val app = context.applicationContext
        val data = MedRepository.load(app)
        val slot = data.slots.firstOrNull { it.id == slotId } ?: return
        val date = TimeLogic.dateStr(TimeLogic.today())
        val existing = MedRepository.findRecord(app, date, slotId)
        if (existing != null) return // 已打卡：不可重复、不可撤销
        // 强绑定 或 已超时（补打卡）：小组件一键也要先做拍照/语音确认，不能直接记
        val isOverdue = TimeLogic.todayMin() >= slot.endMin
        if (data.strongBinding || isOverdue) {
            val medId = slot.defaultMedId
            val intent = fullScreenCheckInIntent(app, slotId, date, medId)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            app.startActivity(intent)
            return
        }
        val med = slot.defaultMedId?.let { id -> data.medicines.firstOrNull { it.id == id } }
        MedRepository.checkIn(app, date, slot, med)
        afterChange(app)
    }

    private fun afterChange(context: Context) {
        NotificationHelper.refreshActiveNotifications(context)
        val due = TimeLogic.dueStates(MedRepository.load(context))
        if (due.isNotEmpty()) AlarmScheduler.scheduleMinuteTick(context) else AlarmScheduler.cancelMinuteTick(context)
        updateAll(context)
    }
}
