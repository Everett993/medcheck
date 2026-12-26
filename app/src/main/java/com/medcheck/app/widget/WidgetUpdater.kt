package com.medcheck.app.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.app.PendingIntent
import android.app.AlarmManager
import android.os.Build
import android.os.SystemClock
import com.medcheck.app.R

/** 小组件 / 后台操作的统一入口：记录服药（可取消）、刷新。 */
object WidgetUpdater {

    /** 刷新所有桌面小组件（不阻塞调用方；如果当前没有拖动小组件实例，会静默忽略异常） */
    fun updateAll(context: Context) {
        val app = context.applicationContext
        try {
            val mgr = AppWidgetManager.getInstance(app)
            val cn = ComponentName(app, MedWidgetReceiver::class.java)
            val ids = mgr.getAppWidgetIds(cn)
            if (ids.isEmpty()) return
            val views = buildViews(app)
            for (id in ids) {
                mgr.updateAppWidget(id, views)
            }
            // ListView 数据源：通知工厂重新拉取最新数据（记录后行状态要立刻变）
            mgr.notifyAppWidgetViewDataChanged(ids, R.id.w_rows)
            // 两分钟后刷新，桌面视图自动刷新进度/摘要，不依赖应用进程常驻
            val nextMinute = SystemClock.elapsedRealtime() + TICK_MILLIS
            val tick = PendingIntent.getBroadcast(
                app, 3100,
                Intent(app, WidgetUpdaterReceiver::class.java).setAction(ACTION_WIDGET_TICK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val am = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            if (Build.VERSION.SDK_INT >= 23) {
                am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, nextMinute, tick)
            } else {
                am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, nextMinute, tick)
            }
        } catch (e: Exception) {
            // 没有小组件实例 / 桌面未就绪时静默忽略
        }
    }

    const val ACTION_WIDGET_TICK = "com.medcheck.app.widget.MINUTE_TICK"
    private const val TICK_MILLIS = 2 * 60_000L
}

/**
 * 小组件的分钟级自动刷新（每 2 分钟一次，只在存在小组件实例时调度，应用退到后台后仍可更新
 * 进行中/超时/待服状态与摘要；纯自启动广播，不申请开机权限）。
 */
class WidgetUpdaterReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        WidgetUpdater.updateAll(context)
    }
}
