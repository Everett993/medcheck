package com.medcheck.app.widget

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.medcheck.app.R
import com.medcheck.app.data.MedRepository
import com.medcheck.app.data.SlotDayState
import com.medcheck.app.data.TimeLogic
import java.time.Clock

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
    val state: RowState,
    /** 已完成行的绿色档位（0 最浅 … 4 最深），与 App 首页同一套渐变；非完成行为 -1 */
    val doneTone: Int = -1
)

/** 行视觉状态：完成 / 进行中 / 超时 / 待服 */
internal enum class RowState { DONE, DUE, OVERDUE, WAIT }

internal fun buildRow(state: SlotDayState, medNames: Map<String, String>, index: Int, doneTone: Int = -1): MedRow {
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
        state = rowState,
        doneTone = if (rowState == RowState.DONE) doneTone else -1
    )
}

/**
 * 首页药盒抽屉与桌面小组件共用这一套顺序（纯函数，便于单元测试）。
 *
 * 顺序：正在进行的时段（最早开始在前）→ 接下来的时段，最早到点的在前 → 其余还没到时间的时段 →
 * 超时未打卡的时段（最早在前）→ 已打卡的时段（按打卡先后，越晚越深，压在折叠耳上面）。
 * 每一个启用的时段都有一行，不设上限。
 */
internal fun orderTodayStates(states: List<SlotDayState>): List<SlotDayState> {
    val undone = states.filter { !it.isDone }.sortedBy { it.slot.startMin }
    val done = states.filter { it.isDone }.sortedBy { it.checkIn?.doneAt ?: 0L }
    val due = undone.filter { it.isDue }
    val upcoming = undone.filter { it.isUpcoming }
    val overdue = undone.filter { it.isOverdue }
    return due + upcoming + overdue + done
}

/**
 * 小组件的行列表：今天所有启用的时段各一行，顺序与首页一致；每行带一个状态，
 * 已完成时段按打卡先后映射到首页同一套 5 档绿色（同 doneToneOf）。
 */
internal fun todayRows(context: Context, clock: Clock = Clock.systemDefaultZone()):
    Pair<List<MedRow>, Int> {
    val data = try {
        MedRepository.load(context)
    } catch (e: Exception) {
        MedRepository.empty()
    }
    val medNames = data.medicines.associate { it.id to it.name }
    val states = try {
        TimeLogic.todayStates(data, clock)
    } catch (e: Exception) {
        emptyList()
    }
    val doneOrder = states.filter { it.isDone }.sortedBy { it.checkIn?.doneAt ?: 0L }
    val toneOf: Map<String, Int> = doneOrder.mapIndexed { rank, s ->
        val total = doneOrder.size
        val tone: Int = if (total <= 1) 4 else kotlin.math.round(rank.toFloat() * 4f / (total - 1)).toInt()

        s.slot.id to tone
    }.toMap()
    val rows = orderTodayStates(states).mapIndexed { i, s -> buildRow(s, medNames, i, toneOf[s.slot.id] ?: -1) }
    return rows to states.count { it.isDone }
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

        // 已完成：与 App 首页完全一致的绿色渐变（DoneTones 同 5 档），行底色和标签耳都用这一档
        val doneTone = if (row.state == RowState.DONE) WidgetTones.of(row.doneTone) else null
        val rowBg = doneTone?.bg ?: when (row.state) {
            RowState.DUE -> 0xFFFFD9A8.toInt()      // 进行中：杏黄
            RowState.OVERDUE -> 0xFFFFD3CB.toInt()  // 超时：浅珊瑚
            else -> 0xFFFFFDF8.toInt()              // 待服：暖纸白
        }
        views.setInt(R.id.w_row_box, "setBackgroundResource", 0)
        views.setInt(R.id.w_row_box, "setBackgroundColor", rowBg)

        // 标签耳：已完成也用同一档绿色（略作区分：耳上不再用四色循环）
        val earColor = doneTone?.bg ?: when (row.state) {
            RowState.DUE -> 0xFFFFD9A8.toInt()
            RowState.OVERDUE -> 0xFFFFD3CB.toInt()
            else -> 0xFFFFF2E2.toInt()
        }
        views.setInt(R.id.w_row_title, "setBackgroundResource", 0)
        views.setInt(R.id.w_row_title, "setBackgroundColor", earColor)

        // 文字颜色：浅绿底配深字、深绿底配浅字（和 App 里同样的规则）
        val titleColor = doneTone?.fg ?: 0xFF2A2018.toInt()
        val subColor = doneTone?.fg ?: 0xFF2A2018.toInt()
        val timeColor = doneTone?.sub ?: 0xFF6B5B4E.toInt()
        val statusColor = doneTone?.fg ?: when (row.state) {
            RowState.DUE -> 0xFF9A3412.toInt()
            RowState.OVERDUE -> 0xFF7A1F12.toInt()
            else -> 0xFF8A7868.toInt()
        }
        views.setTextColor(R.id.w_row_title, titleColor)
        views.setTextColor(R.id.w_row_sub, subColor)
        views.setTextColor(R.id.w_row_time, timeColor)
        views.setTextColor(R.id.w_row_status, statusColor)

        // 点这一行 → 打开 App 主界面（fill-in Intent 与 MedWidget.kt 里 setPendingIntentTemplate 的模板合并）
        val intent = Intent(context, com.medcheck.app.MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        views.setOnClickFillInIntent(R.id.w_row_box, intent)
        return views
    }
}

/**
 * 小部件用的绿色渐变档位，数值与 App 内 PaperColors.DoneTones 完全一致
 * （小部件跑在桌面进程，拿不到 Compose 的 Color，这里用 ARGB 整数镜像一份）。
 */
internal object WidgetTones {
    /** index 0 最浅 … 4 最深；返回 (行底色, 主文字色, 次文字色) */
    private val TONES = listOf(
        Triple(0xFFD6EEE4.toInt(), 0xFF123F36.toInt(), 0xFF2A5C52.toInt()),
        Triple(0xFFA8DCC8.toInt(), 0xFF0E3F35.toInt(), 0xFF1F5A4D.toInt()),
        Triple(0xFF6DC2A6.toInt(), 0xFF0B322B.toInt(), 0xFF0E4239.toInt()),
        Triple(0xFF2F9C80.toInt(), 0xFFFFFBF3.toInt(), 0xFFD5EDE3.toInt()),
        Triple(0xFF0F5B4F.toInt(), 0xFFF3FBF7.toInt(), 0xFFD5EDE3.toInt())
    )

    data class Tone(val bg: Int, val fg: Int, val sub: Int)

    fun of(index: Int): Tone {
        val t = TONES[index.coerceIn(0, TONES.lastIndex)]
        return Tone(t.first, t.second, t.third)
    }
}
