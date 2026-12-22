package com.medcheck.app.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import com.medcheck.app.R

/** 小组件 / 后台操作的统一入口：打卡（不可撤销）、刷新。 */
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
            // ListView 数据源：通知工厂重新拉取最新数据（打卡后行状态要立刻变）
            mgr.notifyAppWidgetViewDataChanged(ids, R.id.w_rows)
        } catch (e: Exception) {
            // 没有小组件实例 / 桌面未就绪时静默忽略
        }
    }
}
