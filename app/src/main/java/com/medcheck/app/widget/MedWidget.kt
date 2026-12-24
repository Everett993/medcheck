package com.medcheck.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import com.medcheck.app.MainActivity
import com.medcheck.app.R

/**
 * 桌面大卡片：显示今天全部时段（可上下滑动），点击任意位置打开 App。
 * v2.85 时间流小组件：淡紫奶油底 + 白色圆角卡，按时间排今天各时段，和 App 主界面同款视觉。
 *
 * 重要：ListView 类型的小组件必须在 RemoteViews 上调用 setRemoteAdapter 绑定
 * RemoteViewsService，否则列表永远是空的（会一直显示“还没有设置时段”）。
 */
class MedWidgetReceiver : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            appWidgetManager.updateAppWidget(id, buildViews(context))
        }
        appWidgetManager.notifyAppWidgetViewDataChanged(appWidgetIds, R.id.w_rows)
    }
}

/** 打开 App 主界面的 PendingIntent（小组件点击统一入口）。 */
private fun openAppPendingIntent(context: Context): PendingIntent {
    val intent = Intent(context, MainActivity::class.java).apply {
        action = Intent.ACTION_MAIN
        addCategory(Intent.CATEGORY_LAUNCHER)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
    return PendingIntent.getActivity(
        context,
        2000,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

/** 渲染整张卡片。 */
internal fun buildViews(context: Context): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget_card)
    val (rows, done) = try {
        todayRows(context)
    } catch (e: Exception) {
        emptyList<MedRow>() to 0
    }
    views.setTextViewText(R.id.w_title, "药记")
    views.setTextViewText(R.id.w_summary, if (rows.isEmpty()) "" else "今日 $done/${rows.size}")

    val openApp = openAppPendingIntent(context)

    // 绑定列表数据源：桌面会跨进程绑定 MedWidgetService 并调用 getViewAt 渲染每一行。
    // 必须带上独一无二的 data URI，否则系统可能把不同 widget 的数据源 Intent 当成同一个。
    val serviceIntent = Intent(context, MedWidgetService::class.java).apply {
        data = Uri.parse("medcheck://widget/$context.${R.id.w_rows}")
    }
    views.setRemoteAdapter(R.id.w_rows, serviceIntent)
    views.setEmptyView(R.id.w_rows, R.id.w_empty)

    // 点击任意一行 / 空态 / 顶栏：统一打开 App。
    // 行内的点击由 MedRowFactory 的 fill-in Intent 与这里的模板合并后派发。
    views.setPendingIntentTemplate(R.id.w_rows, openApp)
    views.setOnClickPendingIntent(R.id.w_empty, openApp)
    views.setOnClickPendingIntent(R.id.w_header, openApp)
    views.setOnClickPendingIntent(R.id.w_card_root, openApp)
    return views
}
