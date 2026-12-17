package com.medcheck.app.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.medcheck.app.fullScreenCheckInIntent
import com.medcheck.app.data.MedRepository
import com.medcheck.app.data.TimeLogic
import com.medcheck.app.widget.WidgetUpdater

/**
 * 处理通知上的「打卡」「撤销」按钮，以及小组件传来的打卡广播。
 * 注意：这里不启动 Activity，全部在后台完成——锁屏状态点通知按钮也能生效（能否在锁屏上点，取决于系统是否允许）。
 */
class ActionReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_WIDGET_CHECK_IN = "com.medcheck.app.ACTION_WIDGET_CHECK_IN"
        const val EXTRA_SLOT_ID = "slot_id"
        const val EXTRA_DATE = "date"
        const val EXTRA_MED_ID = "med_id"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val slotId = intent.getStringExtra(EXTRA_SLOT_ID) ?: return
        val date = intent.getStringExtra(EXTRA_DATE) ?: TimeLogic.dateStr(TimeLogic.today())
        val data = MedRepository.load(app)
        val slot = data.slots.firstOrNull { it.id == slotId } ?: return

        when (intent.action) {
            NotificationHelper.ACTION_CHECK_IN,
            ACTION_WIDGET_CHECK_IN -> {
                // 如果开启了"强绑定打卡"，通知/小组件的一键打卡需要先做拍照或语音确认：
                // 跳到打卡确认界面（该时段已打过卡则不会重复跳）。
                if (data.strongBinding) {
                    val existing = MedRepository.findRecord(app, date, slotId)
                    if (existing == null) {
                        val medId0 = intent.getStringExtra(EXTRA_MED_ID) ?: slot.defaultMedId
                        app.startActivity(fullScreenCheckInIntent(app, slotId, date, medId0))
                    }
                    return
                }
                // 如果通知里带了具体药品，用通知里的；否则用时段默认绑定
                val medId = intent.getStringExtra(EXTRA_MED_ID) ?: slot.defaultMedId
                val med = medId?.let { id -> data.medicines.firstOrNull { it.id == id } }
                val record = MedRepository.checkIn(app, date, slot, med)
                NotificationHelper.refreshActiveNotifications(app)
                NotificationHelper.showDoneReceipt(app, record)
                // 还有未打卡的时段就继续按分钟提醒
                if (TimeLogic.dueStates(MedRepository.load(app)).isNotEmpty()) {
                    AlarmScheduler.scheduleMinuteTick(app)
                } else {
                    AlarmScheduler.cancelMinuteTick(app)
                }
                WidgetUpdater.updateAll(app)
            }

            NotificationHelper.ACTION_UNDO -> {
                MedRepository.undoCheckIn(app, date, slotId)
                NotificationHelper.refreshActiveNotifications(app)
                AlarmScheduler.scheduleMinuteTick(app)
                WidgetUpdater.updateAll(app)
            }
        }
    }
}
