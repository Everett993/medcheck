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
 * æ¡é¢å°ç»ä»¶ï¼ç´æ¥æ¾ç¤ºä»å¤©æ¯ä¸ªæ¶æ®µçç¶æï¼ç¹ä¸ä¸å°±è½æå¡ / æ¤éï¼ä¸ç¨æå¼ Appã
 * æ¯æ¬¡å·æ°ï¼å°ç¹ãæå¡ãè®¾ç½®åæ´ï¼é½ä» [MedRepository] éæ°è¯»åå½åæ°æ®å¹¶æ¸²æã
 */
class MedWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = MedRepository.load(context)
        // provideContent ç lambda ä¼å¨æ°æ®ååæ¶éæ°ç»åï¼è¿éç¨ remember ä¿è¯åªè¯»ä¸æ¬¡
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
            .padding(12.dp)
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "è¯è®°",
                style = TextStyle(color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            )
            Spacer(GlanceModifier.width(8.dp))
            val done = states.count { it.isDone }
            Text(
                text = "ä»æ¥ $done/${states.size}",
                style = TextStyle(color = muted, fontSize = 12.sp)
            )
        }
        Spacer(GlanceModifier.height(6.dp))
        if (states.isEmpty()) {
            Text(text = "è¿æ²¡æè®¾ç½®æ¶æ®µï¼æå¼ App æ·»å ", style = TextStyle(color = muted, fontSize = 12.sp))
        } else {
            states.take(4).forEach { state ->
                SlotRow(state, medNames)
                Spacer(GlanceModifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun SlotRow(state: com.medcheck.app.data.SlotDayState, medNames: Map<String, String>) {
    val rec = state.checkIn
    val medText = rec?.medName ?: state.slot.defaultMedId?.let { medNames[it] } ?: "æªç»å®è¯å"
    val fg = ColorProvider(android.graphics.Color.WHITE)
    val muted = ColorProvider(android.graphics.Color.parseColor("#B3FFFFFF"))
    val green = ColorProvider(android.graphics.Color.parseColor("#7CE0B9"))
    val amber = ColorProvider(android.graphics.Color.parseColor("#FFD54F"))

    val click = if (state.isDone) {
        actionRunCallback<UndoCallback>(actionParametersOf(ActionParameters.Key<String>(SLOT_ID_KEY) to state.slot.id))
    } else {
        actionRunCallback<CheckInCallback>(actionParametersOf(ActionParameters.Key<String>(SLOT_ID_KEY) to state.slot.id))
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
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .clickable(click),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = state.slot.name,
                    style = TextStyle(color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                )
                Spacer(GlanceModifier.width(6.dp))
                Text(
                    text = TimeLogic.fmtMin(state.slot.startMin) + "â" + TimeLogic.fmtMin(state.slot.endMin),
                    style = TextStyle(color = muted, fontSize = 11.sp)
                )
            }
            Text(text = medText, style = TextStyle(color = muted, fontSize = 12.sp))
        }
        Text(
            text = when {
                state.isDone -> "â " + (rec?.let { TimeLogic.fmtTime(it.doneAt) } ?: "")
                state.isOverdue -> "è¡¥æå¡"
                else -> "æå¡"
            },
            style = TextStyle(
                color = when {
                    state.isDone -> green
                    state.isOverdue -> ColorProvider(android.graphics.Color.parseColor("#FF8A80"))
                    else -> fg
                },
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        )
    }
}

private val SLOT_ID_KEY = ActionParameters.Key<String>("slot_id")

class CheckInCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val slotId = parameters[SLOT_ID_KEY] ?: return
        WidgetUpdater.checkIn(context, slotId)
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
}
