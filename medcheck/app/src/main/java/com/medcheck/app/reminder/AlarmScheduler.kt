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
 * è´è´£æâæ¶æ®µå¼å§æ¶å»âæ³¨åæç³»ç»é¹éï¼å¹¶å¨æå¡/æ¤é/æ¹è®¾ç½®åéæ°å®æã
 * æ¯ä¸ªæ¶æ®µæ¯åéæå¤è§¦åä¸æ¬¡ï¼ç± AlarmReceiver æ§å¶ï¼ï¼å°ç¹ä¸æ²¡æå¡å°±ä¸ç´æéï¼ç´å°æå¡ã
 */
object AlarmScheduler {
    private const val REQUEST_CODE_BASE = 1000
    private const val PERIODIC_REQUEST_CODE = 9000

    fun rescheduleAll(context: Context) {
        val app = context.applicationContext
        val data = MedRepository.load(app)
        val am = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val today = TimeLogic.today()

        // æ¸é¤æ§é¹éï¼ä»å¤©ãæå¤©ï¼
        data.slots.filter { it.enabled }.forEach { slot ->
            cancelSlot(am, app, slot.id, today.toString())
            cancelSlot(am, app, slot.id, today.plusDays(1).toString())
        }

        // ä¸ºæ¯ä¸ªå¯ç¨æ¶æ®µå®æâä»å¤©ä¸ä¸ä¸ªå°æªè¿å»çå¼å§æ¶å»âåâæå¤©åä¸æ¶å»â
        data.slots.filter { it.enabled }.forEach { slot ->
            val now = System.currentTimeMillis()
            val startToday = TimeLogic.startOf(today, slot)
            if (startToday > now) {
                scheduleSlot(am, app, slot, today)
            }
            scheduleSlot(am, app, slot, today.plusDays(1))
        }

        // æ¯å¤© 0:05 éæ°å®æä¸æ¬¡ï¼è·¨å¤© + é²æ­¢è¢«ç³»ç»æ¸æï¼
        schedulePeriodic(am, app)
    }

    private fun scheduleSlot(am: AlarmManager, context: Context, slot: com.medcheck.app.data.DoseSlot, date: LocalDate) {
        val triggerAt = TimeLogic.startOf(date, slot)
        val pi = slotPendingIntent(context, slot.id, date.toString())
        val data = MedRepository.load(context)
        if (data.useAlarmClock && canExact(am)) {
            // ç¨é¹éæ¨¡å¼ï¼æ´ä¸å®¹æè¢«ååå»¶è¿ï¼ä½å¯è½äº§çé¹éï¼éå¨/å£°é³ç±ç³»ç»é¹éæ§å¶ï¼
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
        // æ¯å¤© 0:05 å·¦å³è§¦åï¼åæ¶ç¨ setInexactRepeating ååº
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

    /** æ¯åéæéç¨çé¹éï¼å½ææªæå¡æ¶æ®µæ¶å¯ç¨ï¼ */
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
