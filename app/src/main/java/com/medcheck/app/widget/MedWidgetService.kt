package com.medcheck.app.widget

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.medcheck.app.R
import com.medcheck.app.data.MedRepository
import com.medcheck.app.data.SlotDayState
import com.medcheck.app.data.Medicine
import com.medcheck.app.data.TimeLogic
import java.time.Clock

/**
 * 小组件列表的数据源：把今天所有时段渲染成可滚动的行。
 * v2.85 时间流小组件：每行是时段名与时间、药品、状态（按时间从早到晚排，与首页时间轴一致）。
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
    val doneTone: Int = -1,
    /** v2.85：当前「进行中」或「下一顿」重点高亮 */
    val highlight: Boolean = false
)

/** 行视觉状态：完成 / 进行中 / 超时 / 待服 */
internal enum class RowState { DONE, DUE, OVERDUE, WAIT }

internal fun buildRow(state: SlotDayState, medNames: Map<String, Medicine>, index: Int, doneTone: Int = -1, highlight: Boolean = false): MedRow {
    val rec = state.checkIn
    val medText = if (rec != null) {
        rec.recordedMedicines.joinToString("\n") { it.name + if (it.dose.isNotBlank()) " · " + it.dose else "" }.ifBlank { "未选择药品" }
    } else {
        val planned = state.slot.doses.mapNotNull { item -> medNames[item.medId]?.let { m -> m.name + if (item.dose.ifBlank { m.dose }.isNotBlank()) " · " + item.dose.ifBlank { m.dose } else "" } }
        planned.joinToString("\n").ifBlank { "未选择药品" }
    }
    val time = TimeLogic.timeRange(state.slot)
    val rowState: RowState
    val status: String
    when {
        state.isDone -> {
            rowState = RowState.DONE
            status = "已服用 " + TimeLogic.fmtDoneTime(rec!!)
        }
        state.isOverdue -> {
            rowState = RowState.OVERDUE
            status = "需要用药"
        }
        state.isDue -> {
            rowState = RowState.DUE
            status = "需要服药"
        }
        else -> {
            rowState = RowState.WAIT
            status = if (state.isToday) "待服" else "已安排"
        }
    }
    return MedRow(
        slotId = state.slot.id,
        ear = state.slot.name,
        med = medText,
        time = time,
        status = status,
        state = rowState,
        doneTone = if (rowState == RowState.DONE) doneTone else -1,
        highlight = highlight
    )
}

/**
 * v2.85 时间流：小组件按用药时间从早到晚排（与首页时间轴一致）。
 * 每一个启用的时段都有一行，不设上限。
 */
internal fun orderTodayStates(states: List<SlotDayState>): List<SlotDayState> =
    states.sortedBy { it.slot.startMin }

/**
 * 小组件的行列表：今天所有启用的时段各一行，按用药时间从早到晚（与首页时间轴一致）；每行带一个状态，
 * 已完成时段按记录时间先后映射到首页同一套 5 档绿色（同 doneToneOf）。
 */
internal fun todayRows(context: Context, clock: Clock = Clock.systemDefaultZone()):
    Pair<List<MedRow>, Int> {
    val data = try {
        MedRepository.load(context)
    } catch (e: Exception) {
        MedRepository.empty()
    }
    val medNames = data.medicines.associateBy { it.id }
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
    val ordered = orderTodayStates(states)
    // 当前「进行中」优先高亮；没有进行中时，高亮最早到来的「下一顿」
    val focusId = ordered.firstOrNull { it.isDue || it.isOverdue }?.slot?.id
        ?: ordered.firstOrNull { it.isUpcoming }?.slot?.id
    val rows = ordered.mapIndexed { i, s ->
        buildRow(s, medNames, i, toneOf[s.slot.id] ?: -1, highlight = s.slot.id == focusId)
    }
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

        // 已完成：与 App 首页一致的薄荷绿 5 档（DoneMintTones / WidgetTones 同值）
        val doneTone = if (row.state == RowState.DONE) WidgetTones.of(row.doneTone) else null
        val rowBg = doneTone?.bg ?: when {
            row.state == RowState.DUE -> 0xFFFFE97F.toInt()      // 到点焦点：柠檬黄
            row.highlight -> 0xFFEFEBF9.toInt()                  // 下一顿：淡紫灰
            row.state == RowState.OVERDUE -> 0xFFFFD3C5.toInt()  // 超时：浅珊瑚
            else -> 0xFFFDFCFF.toInt()                           // 待服：白
        }
        views.setInt(R.id.w_row_box, "setBackgroundResource", 0)
        views.setInt(R.id.w_row_box, "setBackgroundColor", rowBg)

        // 时段名色块：已完成同薄荷档；焦点黄 / 超时浅珊瑚 / 待服淡紫
        val earColor = doneTone?.bg ?: when {
            row.state == RowState.DUE -> 0xFFFFD84D.toInt()
            row.highlight -> 0xFFE4DDF8.toInt()
            row.state == RowState.OVERDUE -> 0xFFFFD3C5.toInt()
            else -> 0xFFEDEBF4.toInt()
        }
        views.setInt(R.id.w_row_title, "setBackgroundResource", 0)
        views.setInt(R.id.w_row_title, "setBackgroundColor", earColor)

        // 文字颜色：薄荷底配深绿字，深薄荷底配白字；其余深墨蓝主字 + 灰紫次字
        val titleColor = doneTone?.fg ?: 0xFF1E2230.toInt()
        val subColor = doneTone?.fg ?: 0xFF1E2230.toInt()
        val timeColor = doneTone?.sub ?: 0xFF5F6678.toInt()
        val statusColor = doneTone?.fg ?: when (row.state) {
            RowState.DUE -> 0xFFC2412D.toInt()
            RowState.OVERDUE -> 0xFFC2412D.toInt()
            else -> 0xFF17704F.toInt()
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
        Triple(0xFFDBF5E8.toInt(), 0xFF123F36.toInt(), 0xFF2A5C52.toInt()),
        Triple(0xFFC6EFDC.toInt(), 0xFF0E3F35.toInt(), 0xFF1F5A4D.toInt()),
        Triple(0xFFB3E9CF.toInt(), 0xFF0B322B.toInt(), 0xFF0E4239.toInt()),
        Triple(0xFFA1E2C1.toInt(), 0xFF0B322B.toInt(), 0xFF0E4239.toInt()),
        Triple(0xFF8FDAB5.toInt(), 0xFF0B322B.toInt(), 0xFF0E4239.toInt())
    )

    data class Tone(val bg: Int, val fg: Int, val sub: Int)

    fun of(index: Int): Tone {
        val t = TONES[index.coerceIn(0, TONES.lastIndex)]
        return Tone(t.first, t.second, t.third)
    }
}
