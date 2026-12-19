package com.medcheck.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.defaultWeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.medcheck.app.data.MedRepository
import com.medcheck.app.data.TimeLogic

/**
 * 桌面大卡片：直接显示今天每个时段的状态，点卡片上的「打卡」大按钮就能打卡 / 撤销，不用打开 App。
 * 每次刷新（到点、打卡、设置变更）都从 [MedRepository] 重新读取当前数据并渲染。
 */
class MedWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // MIUI/折叠屏（如小米 MIX Flip）上桌面进程可能先于应用进程拉起 receiver，
        // 数据读取一旦抛异常整个小组件就显示"载入出现问题"，这里兜底成空数据渲染
        val data = try {
            MedRepository.load(context)
        } catch (e: Exception) {
            com.medcheck.app.data.MedRepository.empty()
        }
        provideContent {
            val states = remember { TimeLogic.todayStates(data) }
            WidgetContent(states, data.medicines.associate { it.id to it.name })
        }
    }
}

@Composable
private fun WidgetContent(states: List<com.medcheck.app.data.SlotDayState>, medNames: Map<String, String>) {
    val fg = ColorProvider(android.graphics.Color.WHITE)
    val muted = ColorProvider(android.graphics.Color.parseColor("#B3FFFFFF"))
    val bg = ColorProvider(android.graphics.Color.parseColor("#CC1F3B33"))

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(bg)
            .cornerRadius(20.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "药记",
                style = TextStyle(color = fg, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            )
            Spacer(GlanceModifier.width(8.dp))
            val done = states.count { it.isDone }
            Text(
                text = "今日 $done/${states.size}",
                style = TextStyle(color = muted, fontSize = 13.sp)
            )
        }
        Spacer(GlanceModifier.height(8.dp))
        if (states.isEmpty()) {
            Text(text = "还没有设置时段，打开 App 添加", style = TextStyle(color = muted, fontSize = 13.sp))
        } else {
            states.take(4).forEach { state ->
                SlotRow(state, medNames)
                if (state != states.take(4).last()) Spacer(GlanceModifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun SlotRow(state: com.medcheck.app.data.SlotDayState, medNames: Map<String, String>) {
    val rec = state.checkIn
    val medText = rec?.medName ?: state.slot.defaultMedId?.let { medNames[it] } ?: "未绑定药品"
    val fg = ColorProvider(android.graphics.Color.WHITE)
    val muted = ColorProvider(android.graphics.Color.parseColor("#B3FFFFFF"))
    val green = ColorProvider(android.graphics.Color.parseColor("#7CE0B9"))
    val amber = ColorProvider(android.graphics.Color.parseColor("#FFD54F"))

    val click = if (state.isDone) {
        actionRunCallback<UndoCallback>(actionParametersOf(SLOT_ID_KEY to state.slot.id))
    } else {
        actionRunCallback<CheckInCallback>(actionParametersOf(SLOT_ID_KEY to state.slot.id))
    }

    val bgColor = when {
        state.isDone -> ColorProvider(android.graphics.Color.parseColor("#33FFFFFF"))
        state.isOverdue -> ColorProvider(android.graphics.Color.parseColor("#3DFF8A80"))
        else -> ColorProvider(android.graphics.Color.parseColor("#33FFFFFF"))
    }
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .background(bgColor)
            .cornerRadius(14.dp)
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .clickable(click),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = state.slot.name,
                    style = TextStyle(color = fg, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                )
                Spacer(GlanceModifier.width(6.dp))
                Text(
                    text = TimeLogic.fmtMin(state.slot.startMin) + "–" + TimeLogic.fmtMin(state.slot.endMin),
                    style = TextStyle(color = muted, fontSize = 12.sp)
                )
            }
            Text(text = medText, style = TextStyle(color = muted, fontSize = 13.sp))
        }
        Text(
            text = when {
                state.isDone -> "✓ " + (rec?.let { TimeLogic.fmtTime(it.doneAt) } ?: "")
                state.isOverdue -> "补打卡"
                else -> "打卡 ▸"
            },
            style = TextStyle(
                color = when {
                    state.isDone -> green
                    state.isOverdue -> ColorProvider(android.graphics.Color.parseColor("#FF8A80"))
                    else -> fg
                },
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            ),
            modifier = GlanceModifier.padding(start = 8.dp)
        )
    }
}

private val SLOT_ID_KEY = ActionParameters.Key<String>("slot_id")

class CheckInCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val slotId = parameters[SLOT_ID_KEY] ?: return
        // 点大卡片打卡：更新卡片状态后，如需拍照/语音确认会自动跳到确认界面
        WidgetUpdater.checkIn(context, slotId)
        WidgetUpdater.updateAll(context)
    }
}

class UndoCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val slotId = parameters[SLOT_ID_KEY] ?: return
        WidgetUpdater.undo(context, slotId)
    }
}

class MedWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MedWidget()

    // MIUI 有时只发 APPWIDGET_UPDATE 而不触发 Glance 的组合流程，
    // 收到任何更新广播都主动刷新一次，保证小组件能载入内容
    override fun onUpdate(context: Context, appWidgetManager: android.appwidget.AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WidgetUpdater.updateAll(context)
    }
}
