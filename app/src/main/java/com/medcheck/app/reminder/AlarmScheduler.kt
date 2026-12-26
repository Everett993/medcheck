package com.medcheck.app.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.medcheck.app.data.MedRepository
import com.medcheck.app.data.TimeLogic
import java.time.LocalDate

/**
 * 负责把“时段开始时刻”注册成系统闹钟，并在记录服药/改设置后重新安排。
 * 每个时段每分钟最多触发一次（由 AlarmReceiver 控制），到点且没有记录就一直提醒，直到用户记录服药。
 * 使用非精确调度（setAndAllowWhileIdle），不申请 SCHEDULE_EXACT_ALARM 权限，
 * 纯靠通知栏提醒，避免 MIUI 闹钟权限的麻烦。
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
            cancelSlot(am, app, slot.id, today.toString())
            cancelSlot(am, app, slot.id, today.plusDays(1).toString())
            cancelFamilyCheck(am, app, slot.id, today.toString())
            cancelFamilyCheck(am, app, slot.id, today.plusDays(1).toString())
        }

        // 为每个启用时段安排“今天下一个尚未过去的开始时刻”和“明天同一时刻”
        data.slots.filter { it.enabled }.forEach { slot ->
            val now = System.currentTimeMillis()
            val startToday = TimeLogic.startOf(today, slot)
            if (startToday > now && data.reminderAtStart) scheduleSlot(am, app, slot, today)
            scheduleSlot(am, app, slot, today.plusDays(1))
        }

        // 到点未记录 → 提醒家人（按设定容忍分钟数，在开始时刻之后触发）
        if (data.familyPushEnabled && data.familyPushToken.isNotBlank()) {
            data.slots.filter { it.enabled }.forEach { slot ->
                val now = System.currentTimeMillis()
                val checkToday = TimeLogic.startOf(today, slot) + data.familyUncheckinMinutes.toLong() * 60_000L
                val checkEndToday = TimeLogic.endOf(today, slot) + data.familyUncheckinMinutes.toLong() * 60_000L
                if (checkToday > now && checkEndToday > now) {
                    scheduleFamilyCheck(am, app, slot, today, data.familyUncheckinMinutes)
                }
                scheduleFamilyCheck(am, app, slot, today.plusDays(1), data.familyUncheckinMinutes)
            }
        }

        // 每天 0:05 重新安排一次（跨天 + 防止被系统清掉）
        schedulePeriodic(am, app)
    }

    private fun scheduleSlot(am: AlarmManager, context: Context, slot: com.medcheck.app.data.DoseSlot, date: LocalDate) {
        val triggerAt = TimeLogic.startOf(date, slot)
        val pi = slotPendingIntent(context, slot.id, date.toString())
        schedule(am, triggerAt, pi)
    }

    /** 到点 + 容忍分钟后的“家人未记录提醒”闹钟 */
    private fun scheduleFamilyCheck(am: AlarmManager, context: Context, slot: com.medcheck.app.data.DoseSlot, date: LocalDate, graceMin: Int) {
        val triggerAt = TimeLogic.startOf(date, slot) + graceMin.toLong() * 60_000L
        val pi = familyCheckPendingIntent(context, slot.id, date.toString())
        schedule(am, triggerAt, pi)
    }

    /**
     * 统一安排闹钟：能用精确闹钟就用精确闹钟（到点准时触发，不被休眠延迟），
     * 用户没授予"闹钟和提醒"权限则退回非精确闹钟（会被系统延迟，但总比没有强）。
     */
    private fun schedule(am: AlarmManager, triggerAt: Long, pi: PendingIntent) {
        val exact = canUseExactAlarm(am)
        if (exact) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }

    /** 是否可用精确闹钟：Android 12+ 需在系统设置授予"闹钟和提醒"权限；低版本默认可用 */
    private fun canUseExactAlarm(am: AlarmManager): Boolean {
        return if (android.os.Build.VERSION.SDK_INT >= 31) {
            try {
                am.canScheduleExactAlarms()
            } catch (e: Exception) {
                false
            }
        } else true
    }

    fun cancelFamilyCheck(am: AlarmManager, context: Context, slotId: String, date: String) {
        val pi = familyCheckPendingIntent(context, slotId, date)
        am.cancel(pi)
    }

    private fun familyCheckPendingIntent(context: Context, slotId: String, date: String): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_FAMILY_CHECK
            putExtra(AlarmReceiver.EXTRA_SLOT_ID, slotId)
            putExtra(AlarmReceiver.EXTRA_DATE, date)
        }
        val code = ("family" + slotId + "#" + date).hashCode()
        return PendingIntent.getBroadcast(
            context, code, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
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
        // 每天 0:05 左右触发；用非精确闹钟，不依赖精确闹钟权限
        val triggerAt = System.currentTimeMillis() + 60_000L * 5
        schedule(am, triggerAt, pi)
    }

    /** 每分钟提醒用的闹钟（当有未记录时段时启用） */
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
        schedule(am, triggerAt, pi)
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
