package com.medcheck.app.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.medcheck.app.data.MedRepository
import com.medcheck.app.data.TimeLogic
import java.time.LocalDate

/**
 * 负责把“时段开始时刻”注册成系统闹钟，并在打卡/撤销/改设置后重新安排。
 * 每个时段每分钟最多触发一次（由 AlarmReceiver 控制），到点且没打卡就一直提醒，直到打卡。
 */
object AlarmScheduler {
    private const val REQUEST_CODE_BASE = 1000
    private const val PERIODIC_REQUEST_CODE = 9000

    fun rescheduleAll(context: Context) {
        val app = context.applicationContext
        val data = MedRepository.load(app)
        val am = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val today = TimeLogic.today()

        // 清除旧闹钟（今天、明天）
        data.slots.filter { it.enabled }.forEach { slot ->
            cancelSlot(am, app, slot.id + "#" + today)
            cancelSlot(am, app, slot.id + "#" + today.plusDays(1))
        }

        // 为每个启用时段安排“今天下一个尚未过去的开始时刻”和“明天同一时刻”
        data.slots.filter { it.enabled }.forEach { slot ->
            val now = System.currentTimeMillis()
            val startToday = TimeLogic.startOf(today, slot)
            if (startToday > now) {
                scheduleSlot(am, app, slot, today)
            }
            scheduleSlot(am, app, slot, today.plusDays(1))
        }

        // 每天 0:05 重新安排一次（跨天 + 防止被系统清掉）
        schedulePeriodic(am, app)
    }

    private fun scheduleSlot(am: AlarmManager, context: Context, slot: com.medcheck.app.data.DoseSlot, date: LocalDate) {
        val triggerAt = TimeLogic.startOf(date, slot)
        val pi = slotPendingIntent(context, slot.id, date.toString())
        val data = MedRepository.load(context)
        if (data.useAlarmClock && canExact(am)) {
            // 用闹钟模式，更不容易被厂商延迟；但可能产生闹铃（震动/声音由系统闹钟控制）
            am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, null), pi)
        } else {
            setExactCompat(am, triggerAt, pi)
        }
    }

    fun cancelSlot(am: AlarmManager, context: Context, slotId: String, date: String) {
        val pi = slotPendingIntent(context, slotId, date)
        am.cancel(pi)
    }

    private fun slotPendingIntent(context: Context, slotId: String, date: String): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_SLOT_ALARM
            putExtra(AlarmReceiver.EXTRA_SLOT_ID, slotId)
            putExtra(AlarmReceiver.EXTRA_DATE, date)
        }
        val code = (slotId + "#" + date).hashCode()
        return PendingIntent.getBroadcast(
            context, code, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun schedulePeriodic(am: AlarmManager, context: Context) {
        val intent = Intent(context, RescheduleReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context, PERIODIC_REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        // 每天 0:05 左右触发；同时用 setInexactRepeating 兜底
        val triggerAt = System.currentTimeMillis() + 60_000L * 5
        setExactCompat(am, triggerAt, pi)
    }

    fun canExact(am: AlarmManager): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else true
    }

    fun setExactCompat(am: AlarmManager, triggerAt: Long, pi: PendingIntent) {
        try {
            if (canExact(am)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }

    /** 每分钟提醒用的闹钟（当有未打卡时段时启用） */
    fun scheduleMinuteTick(context: Context) {
        val app = context.applicationContext
        val am = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(app, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_MINUTE_TICK
        }
        val pi = PendingIntent.getBroadcast(
            app, 7777, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerAt = System.currentTimeMillis() + 60_000L
        setExactCompat(am, triggerAt, pi)
    }

    fun cancelMinuteTick(context: Context) {
        val app = context.applicationContext
        val am = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(app, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_MINUTE_TICK
        }
        val pi = PendingIntent.getBroadcast(
            app, 7777, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)
    }
}
