package com.medcheck.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.medcheck.app.R
import com.medcheck.app.data.MedRepository
import com.medcheck.app.data.SlotDayState
import com.medcheck.app.data.TimeLogic

/**
 * 桌面大卡片：直接显示今天每个时段的状态，点卡片上的「打卡」就能打卡，不用打开 App。
 *
 * 采用原生 RemoteViews 实现（不再使用 Glance）：
 * Glance 在部分国产系统桌面（MIUI 等）上会出现「载入窗口小部件时出现问题」，
 * 原生 RemoteViews 是所有桌面都支持的最稳妥方案。
 * 打卡不可撤销；超时后点「补打卡」同样进确认流程（拍照/语音）。
 */
class MedWidgetReceiver : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        // 桌面进程可能先于应用进程拉起 receiver，数据读取失败时兜底成空数据
        val data = try {
            MedRepository.load(context)
        } catch (e: Exception) {
            MedRepository.empty()
        }
        val medNames = data.medicines.associate { it.id to it.name }
        val states = try {
            TimeLogic.todayStates(data)
        } catch (e: Exception) {
            emptyList()
        }
        for (id in appWidgetIds) {
            appWidgetManager.updateAppWidget(id, buildViews(context, states, medNames))
        }
    }
}

/** 渲染一张卡片（今天前 4 个时段）。 */
internal fun buildViews(context: Context, states: List<SlotDayState>, medNames: Map<String, String>): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget_card)
    val done = states.count { it.isDone }
    views.setTextViewText(R.id.w_title, "药记")
    views.setTextViewText(
        R.id.w_summary,
        if (states.isEmpty()) "" else "今日 $done/${states.size}"
    )

    // 清空旧的行，再按状态填充（最多 4 行）
    views.removeAllViews(R.id.w_rows)
    if (states.isEmpty()) {
        views.addView(
            R.id.w_rows,
            rowViews(context, "还没有设置时段", "打开 App 添加", "", R.id.w_row_box, false, "")
        )
        return views
    }
    for (state in states.take(4)) {
        val rec = state.checkIn
        val medText = rec?.medName
            ?: state.slot.defaultMedId?.let { medNames[it] }
            ?: "未绑定药品"
        val status = when {
            state.isDone ->
                (if (rec?.late == true) "🕐 " else "✓ ") +
                    TimeLogic.fmtTime(rec?.doneAt ?: 0L)
            state.isOverdue -> "补打卡"
            else -> "打卡 ▸"
        }
        val rowId = android.view.View.generateViewId()
        views.addView(
            R.id.w_rows,
            rowViews(
                context,
                state.slot.name + "  " + TimeLogic.fmtMin(state.slot.startMin) + "–" + TimeLogic.fmtMin(state.slot.endMin),
                medText,
                status,
                rowId,
                state.isDone,
                state.slot.id
            )
        )
    }
    return views
}

/** 一行：圆角底 + 左侧时段名/药名 + 右侧状态。整行可点。 */
private fun rowViews(
    context: Context,
    title: String,
    sub: String,
    status: String,
    rowId: Int,
    done: Boolean,
    slotId: String
): RemoteViews {
    val row = RemoteViews(context.packageName, R.layout.widget_row)
    row.setTextViewText(R.id.w_row_title, title)
    row.setTextViewText(R.id.w_row_sub, sub)
    row.setTextViewText(R.id.w_row_status, status)
    row.setInt(
        R.id.w_row_box, "setBackgroundResource",
        if (done) R.drawable.widget_row_bg_done else R.drawable.widget_row_bg
    )
    row.setTextColor(
        R.id.w_row_status,
        if (status.startsWith("✓") || status.startsWith("🕐")) 0xFF7CE0B9.toInt()
        else if (status == "补打卡") 0xFFFF8A80.toInt()
        else 0xFFFFFFFF.toInt()
    )
    if (slotId.isNotEmpty()) {
        val intent = Intent(context, com.medcheck.app.reminder.ActionReceiver::class.java).apply {
            action = com.medcheck.app.reminder.ActionReceiver.ACTION_WIDGET_CHECK_IN
            putExtra(com.medcheck.app.reminder.ActionReceiver.EXTRA_SLOT_ID, slotId)
            putExtra(com.medcheck.app.reminder.ActionReceiver.EXTRA_DATE, TimeLogic.dateStr(TimeLogic.today()))
        }
        val pi = PendingIntent.getBroadcast(
            context,
            slotId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        row.setOnClickPendingIntent(R.id.w_row_box, pi)
    }
    return row
}
