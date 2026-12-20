package com.medcheck.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.medcheck.app.R

/**
 * 桌面大卡片：显示今天全部时段（可上下滚动），点某一行直接拍照打卡，不用打开 App。
 *
 * 采用原生 RemoteViews + ListView（RemoteViewsService）实现：
 * - Glance 在部分国产系统桌面（MIUI 等）会出现「载入窗口小部件时出现问题」，已弃用；
 * - ListView 让小组件能显示所有时段并上下滑动（之前 LinearLayout 只能放 4 行）。
 * 每行的点击通过 setPendingIntentTemplate + setOnClickFillInIntent 派发到
 * [WidgetPhotoActivity]（拍照打卡）或补打卡流程。
 */
class MedWidgetReceiver : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            appWidgetManager.updateAppWidget(id, buildViews(context))
        }
    }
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

    // 行点击模板：fill-in intent 由 MedRowFactory.getViewAt 提供（带 slot_id/date）
    val fillIn = Intent(context, WidgetPhotoActivity::class.java).apply {
        action = WidgetPhotoActivity.ACTION_WIDGET_PHOTO
    }
    val template = PendingIntent.getActivity(
        context,
        2001,
        fillIn,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
    )
    views.setPendingIntentTemplate(R.id.w_rows, template)
    views.setEmptyView(R.id.w_rows, R.id.w_empty)
    return views
}
