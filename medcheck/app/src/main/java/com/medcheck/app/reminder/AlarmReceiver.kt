package com.medcheck.app.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.medcheck.app.MainActivity
import com.medcheck.app.data.MedRepository
import com.medcheck.app.data.TimeLogic
import com.medcheck.app.widget.WidgetUpdater
import java.time.LocalDate

/**
 * 处理两类闹钟：
 * - ACTION_SLOT_ALARM：某个时段到点（开始时刻）
 * - ACTION_MINUTE_TICK：提醒仍然需要时，每分钟复查一次（确保跨过结束时间后仍提醒、被系统清理后能恢复）
 */
class AlarmReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_SLOT_ALARM = "com.medcheck.app.ACTION_SLOT_ALARM"
        const val ACTION_MINUTE_TICK = "com.medcheck.app.ACTION_MINUTE_TICK"
        const val ACTION_FAMILY_CHECK = "com.medcheck.app.ACTION_FAMILY_CHECK"
        const val EXTRA_SLOT_ID = "slot_id"
        const val EXTRA_DATE = "date"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.action) {
            ACTION_FAMILY_CHECK -> {
                // 到点 + 容忍分钟：仍未打卡则提醒家人
                val slotId = intent.getStringExtra(EXTRA_SLOT_ID) ?: return
                val date = intent.getStringExtra(EXTRA_DATE) ?: return
                val data = MedRepository.load(app)
                val slot = data.slots.firstOrNull { it.id == slotId } ?: return
                if (data.familyPushEnabled && data.familyPushToken.isNotBlank()) {
                    if (MedRepository.findRecord(app, date, slotId) == null) {
                        val med = slot.defaultMedId?.let { id -> data.medicines.firstOrNull { it.id == id } }
                        val medText = if (med != null) med.name + (if (med.dose.isNotBlank()) " " + med.dose else "") else ""
                        FamilyPusher.pushUncheckin(
                            app, slotId, date, slot.name,
                            TimeLogic.fmtMin(slot.startMin), medText
                        )
                    }
                }
            }

            ACTION_SLOT_ALARM -> {
                val active = NotificationHelper.refreshActiveNotifications(app)
                WidgetUpdater.updateAll(app)
                if (active) {
                    // 有未打卡的，安排每分钟复查；否则停掉
                    AlarmScheduler.scheduleMinuteTick(app)
                }
                // 为该时段重新安排“明天同一时刻”（今天这条已触发）
                val slotId = intent.getStringExtra(EXTRA_SLOT_ID) ?: return
                val today = TimeLogic.today()
                val data = MedRepository.load(app)
                val slot = data.slots.firstOrNull { it.id == slotId } ?: return
                AlarmScheduler.rescheduleAll(app)
            }

            ACTION_MINUTE_TICK -> {
                val active = NotificationHelper.refreshActiveNotifications(app)
                WidgetUpdater.updateAll(app)
                if (active) {
                    AlarmScheduler.scheduleMinuteTick(app)
                } else {
                    AlarmScheduler.cancelMinuteTick(app)
                }
            }
        }
    }
}
