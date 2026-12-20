package com.medcheck.app.widget

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.medcheck.app.R
import com.medcheck.app.data.MedRepository
import com.medcheck.app.data.SlotDayState
import com.medcheck.app.data.TimeLogic

/**
 * 小组件列表的数据源：把今天所有时段渲染成可滚动的行。
 * 桌面进程会跨进程绑定这个 Service，数据读取失败时兜底空列表。
 */
class MedWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        MedRowFactory(applicationContext)
}

/** 一行数据：时段 + 药品名 + 状态文本。 */
internal data class MedRow(
    val slotId: String,
    val title: String,
    val sub: String,
    val status: String,
    val done: Boolean
)

internal fun buildRow(state: SlotDayState, medNames: Map<String, String>): MedRow {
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
    return MedRow(
        slotId = state.slot.id,
        title = state.slot.name + "  " +
            TimeLogic.fmtMin(state.slot.startMin) + "–" + TimeLogic.fmtMin(state.slot.endMin),
        sub = medText,
        status = status,
        done = state.isDone
    )
}

internal fun todayRows(context: Context): Pair<List<MedRow>, Int> {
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
    return states.map { buildRow(it, medNames) } to states.count { it.isDone }
}

/** 逐行渲染；桌面滚动到哪行就渲染哪行，时段再多也装得下。 */
class MedRowFactory(private val context: Context) : RemoteViewsService.RemoteViewsFactory {

    private var rows: List<MedRow> = emptyList()
    private var doneCount: Int = 0

    override fun onCreate() {}
    override fun onDestroy() {}

    override fun onDataSetChanged() {
        val (r, done) = todayRows(context)
        rows = r
        doneCount = done
    }

    override fun hasStableIds(): Boolean = true
    override fun getItemId(position: Int): Long = rows[position].slotId.hashCode().toLong()
    override fun getViewTypeCount(): Int = 1
    override fun getCount(): Int = rows.size

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewAt(position: Int): RemoteViews {
        val row = rows[position]
        val views = RemoteViews(context.packageName, R.layout.widget_row)
        views.setTextViewText(R.id.w_row_title, row.title)
        views.setTextViewText(R.id.w_row_sub, row.sub)
        views.setTextViewText(R.id.w_row_status, row.status)
        views.setInt(
            R.id.w_row_box, "setBackgroundResource",
            if (row.done) R.drawable.widget_row_bg_done else R.drawable.widget_row_bg
        )
        views.setTextColor(
            R.id.w_row_status,
            if (row.status.startsWith("✓") || row.status.startsWith("🕐")) 0xFF7CE0B9.toInt()
            else if (row.status == "补打卡") 0xFFFF8A80.toInt()
            else 0xFFFFFFFF.toInt()
        )
        // 点这一行 → 拍照打卡中转页（直接调相机，拍完自动记录退出）
        val intent = Intent(context, WidgetPhotoActivity::class.java).apply {
            action = WidgetPhotoActivity.ACTION_WIDGET_PHOTO
            putExtra(WidgetPhotoActivity.EXTRA_SLOT_ID, row.slotId)
            putExtra(WidgetPhotoActivity.EXTRA_DATE, TimeLogic.dateStr(TimeLogic.today()))
        }
        views.setOnClickFillInIntent(R.id.w_row_box, intent)
        return views
    }
}
