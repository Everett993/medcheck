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
 * v2.8 药盒抽屉：每行左边是彩色标签耳（时段名），中间是药品+时间，右边是状态。
 * 桌面进程会跨进程绑定这个 Service，数据读取失败时兜底空列表。
 */
class MedWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        MedRowFactory(applicationContext)
}

/** 一行数据：时段 + 药品名 + 时间 + 状态 + 视觉状态。 */
internal data class MedRow(
    val slotId: String,
    val ear: String,
    val med: String,
    val time: String,
    val status: String,
    val state: RowState
)

/** 行视觉状态：完成 / 进行中 / 超时 / 待服 */
internal enum class RowState { DONE, DUE, OVERDUE, WAIT }

internal fun buildRow(state: SlotDayState, medNames: Map<String, String>, index: Int): MedRow {
    val rec = state.checkIn
    val medText = rec?.medName
        ?: state.slot.defaultMedId?.let { medNames[it] }
        ?: "到点再选药"
    val dose = when {
        rec != null && rec.medDose.isNotBlank() -> rec.medDose
        else -> ""
    }
    val sub = if (dose.isNotBlank()) "$medText · $dose" else medText
    val time = TimeLogic.fmtMin(state.slot.startMin) + " – " + TimeLogic.fmtMin(state.slot.endMin)
    val rowState: RowState
    val status: String
    when {
        state.isDone -> {
            rowState = RowState.DONE
            status = (if (rec?.late == true) "补 " else "") + TimeLogic.fmtTime(rec?.doneAt ?: 0L)
        }
        state.isOverdue -> {
            rowState = RowState.OVERDUE
            status = "超时补打卡"
        }
        state.isDue -> {
            rowState = RowState.DUE
            status = "现在打卡"
        }
        else -> {
            rowState = RowState.WAIT
            status = "待服"
        }
    }
    return MedRow(
        slotId = state.slot.id,
        ear = state.slot.name,
        med = sub,
        time = time,
        status = status,
        state = rowState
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
    return states.mapIndexed { i, s -> buildRow(s, medNames, i) } to states.count { it.isDone }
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
        views.setTextViewText(R.id.w_row_title, row.ear)
        views.setTextViewText(R.id.w_row_sub, row.med)
        views.setTextViewText(R.id.w_row_time, row.time)
        views.setTextViewText(R.id.w_row_status, row.status)

        // 彩色标签耳：按行号循环 杏黄/珊瑚/薄荷/淡紫；已完成统一深松绿
        val earRes = when {
            row.state == RowState.DONE -> R.drawable.widget_ear_pine
            else -> {
                val idx = position % 4
                when (idx) {
                    0 -> R.drawable.widget_ear_apricot
                    1 -> R.drawable.widget_ear_coral
                    2 -> R.drawable.widget_ear_mint
                    else -> R.drawable.widget_ear_lilac
                }
            }
        }
        views.setInt(R.id.w_row_title, "setBackgroundResource", earRes)

        // 行背景：完成=深松绿实底；进行中=杏黄；超时=浅珊瑚；待服=暖纸白
        val bgRes = when (row.state) {
            RowState.DONE -> R.drawable.widget_row_bg_done
            RowState.DUE -> R.drawable.widget_row_bg_now
            RowState.OVERDUE -> R.drawable.widget_row_bg_overdue
            RowState.WAIT -> R.drawable.widget_row_bg
        }
        views.setInt(R.id.w_row_box, "setBackgroundResource", bgRes)

        // 文字颜色随状态变化（保证对比度）
        val titleColor = if (row.state == RowState.DONE) 0xFFF3FBF7.toInt() else 0xFF2A2018.toInt()
        val subColor = if (row.state == RowState.DONE) 0xFFF3FBF7.toInt() else 0xFF2A2018.toInt()
        val timeColor = if (row.state == RowState.DONE) 0xFFD5EDE3.toInt() else 0xFF6B5B4E.toInt()
        val statusColor = when (row.state) {
            RowState.DONE -> 0xFFF3FBF7.toInt()
            RowState.DUE -> 0xFF9A3412.toInt()
            RowState.OVERDUE -> 0xFF7A1F12.toInt()
            RowState.WAIT -> 0xFF8A7868.toInt()
        }
        views.setTextColor(R.id.w_row_title, titleColor)
        views.setTextColor(R.id.w_row_sub, subColor)
        views.setTextColor(R.id.w_row_time, timeColor)
        views.setTextColor(R.id.w_row_status, statusColor)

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
