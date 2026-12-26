package com.medcheck.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medcheck.app.data.AppData
import com.medcheck.app.data.CalendarLogic
import com.medcheck.app.data.DayMark
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun DateReelStrip(
    today: LocalDate,
    pickedDate: LocalDate,
    stripDays: List<LocalDate>,
    data: AppData,
    reducedMotion: Boolean,
    motionScale: Float,
    onPick: (LocalDate) -> Unit,
) {
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val tactile = rememberTactileEnabled()
    val density = LocalDensity.current
    val pitch = with(density) { 58.dp.roundToPx() }
    val strip = rememberDateReel(stripDays.indexOf(today), stripDays.size) {}
    val latestOnPick by rememberUpdatedState(onPick)
    strip.pitch = pitch
    strip.onSelect = { i -> if (i in stripDays.indices) {
        // Publish the settled selection only; the lilac lens already follows `strip.selected` continuously.
        latestOnPick(stripDays[i])
    } }
    strip.onTick = { tactileTick(view, tactile) }
    val days = remember(stripDays, data, today) { stripDays.map { it to CalendarLogic.mark(data, it, today) } }
    val textMeasurer = rememberTextMeasurer()
    val scale = if (data.motionSwitches) motionScale else 0.5f
    val weekNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    Box(
        Modifier.fillMaxWidth().height(72.dp)
            .pointerInput(strip, reducedMotion) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var stamp = down.uptimeMillis
                    var captured = false
                    var base = strip.position.floatValue
                    var pressX = down.position.x
                    var lastMoveAt = down.uptimeMillis
                    // horizontalDrag itself waits for touch slop. A vertical timeline swipe never touches the reel.
                    horizontalDrag(down.id) { change ->
                        if (!captured) {
                            captured = true
                            base = strip.position.floatValue
                            pressX = down.position.x
                            strip.stop()
                            strip.dragging = true
                            strip.velocity = 0f
                            strip.lastStep = strip.selected
                        }
                        val now = change.uptimeMillis
                        val ms = (now - stamp).coerceIn(1, 50)
                        val drag = change.positionChange()
                        strip.velocity = .55f * strip.velocity + .45f * drag.x / ms * 1000f
                        stamp = now
                        lastMoveAt = now
                        strip.snapTo(base, change.position.x - pressX)
                        change.consume()
                    }
                    if (captured) {
                        // Holding a tile steady before lifting releases with zero flick, so it settles nearest without a jump.
                        val still = android.os.SystemClock.uptimeMillis() - lastMoveAt > 70
                        strip.release(if (still) 0f else strip.velocity)
                    } else {
                        // A stationary tap on any visible adjacent tile rolls there; drags never reach this branch.
                        val steps = ((down.position.x - size.width / 2f) / strip.pitch).roundToInt()
                        val target = (strip.selected + steps).coerceIn(0, stripDays.lastIndex)
                        tactileTick(view, tactile)
                        if (target != strip.selected) strip.glide(target, reducedMotion)
                    }
                }
            }
            .semantics(mergeDescendants = true) {
                role = Role.Tab
                contentDescription = "日期滚轮，当前为${pickedDate.monthValue}月${pickedDate.dayOfMonth}日，共${stripDays.size}天"
                stateDescription = "星期${weekNames[pickedDate.dayOfWeek.value - 1]}，${if (pickedDate == today) "今天" else "$pickedDate"}。左右滑动选日期，点按两侧相邻日期也可切换"
                selected = pickedDate == today
                onClick(label = "选相邻日期") {
                    val next = (strip.selected + 1).takeIf { it < stripDays.size } ?: return@onClick false
                    strip.glide(next, reducedMotion)
                    true
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val tileW = 52.dp.toPx()
            val tileH = 58.dp.toPx()
            val gap = pitch - tileW
            val pitchPx = tileW + gap
            val middle = size.width / 2f
            val center = size.height / 2f
            days.forEachIndexed { i, (date, mark) ->
                val offset = i - strip.position.floatValue
                val distance = abs(offset)
                if (distance > 6.8f) return@forEachIndexed
                // Exactly one tile carries the active lilac treatment, following the finger until it settles.
                val selected = strip.selected == i
                val x = middle + offset * pitchPx
                // Perspective: cards recede toward both edges, with a subtle vertical roll and depth shadow.
                val tilt = (distance.coerceAtMost(3f) / 3f)
                val narrow = 1f - tilt * (.115f * scale)
                val lift = (1f - tilt) * (3.dp.toPx() * scale)
                val shade = (1f - distance * .13f).coerceIn(.50f, 1f)
                val tileTop = center - tileH / 2f + lift
                val corner = 15.dp.toPx()
                // Draw the teardrop surface with a composed Canvas matrix, then details in the same space.
                withTransform({ translate(left = x, top = tileTop) }) {
                    val left = -tileW * narrow / 2f
                    val right = tileW * narrow / 2f
                    val w = right - left
                    if (selected) {
                        // Two offset layers read as one frosted lilac slab, not a flat tab.
                        drawRoundRect(color = Color(0xFF5B36A8).copy(alpha = .18f), topLeft = Offset(left, 5.dp.toPx()), size = androidx.compose.ui.geometry.Size(w, tileH), cornerRadius = androidx.compose.ui.geometry.CornerRadius(corner))
                        drawRoundRect(color = Color(0x409C8BF2), topLeft = Offset(left - 1.dp.toPx(), 2.dp.toPx()), size = androidx.compose.ui.geometry.Size(w + 2.dp.toPx(), tileH), cornerRadius = androidx.compose.ui.geometry.CornerRadius(corner))
                        drawRoundRect(brush = Brush.verticalGradient(listOf(Color(0xFFA696F4), Color(0xFF9A8AF0), Color(0xFF8A78E7))), topLeft = Offset(left, 0f), size = androidx.compose.ui.geometry.Size(w, tileH), cornerRadius = androidx.compose.ui.geometry.CornerRadius(corner))
                        drawRoundRect(brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = .38f), Color.Transparent), startY = 0f, endY = tileH * .58f), topLeft = Offset(left + 1.dp.toPx(), 1.dp.toPx()), size = androidx.compose.ui.geometry.Size(w - 2.dp.toPx(), tileH * .57f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(corner))
                        drawRoundRect(color = Color.White.copy(alpha = .58f), topLeft = Offset(left, 0f), size = androidx.compose.ui.geometry.Size(w, tileH), cornerRadius = androidx.compose.ui.geometry.CornerRadius(corner), style = androidx.compose.ui.graphics.drawscope.Stroke(width = .8.dp.toPx()))
                    } else {
                        // Soft drop shadow that shortens as the tile sits nearer the middle.
                        drawRoundRect(color = Color(0xFF2C2A48).copy(alpha = (.085f * (1f - tilt)).coerceIn(.015f, .085f)), topLeft = Offset(left, 3.dp.toPx()), size = androidx.compose.ui.geometry.Size(w, tileH), cornerRadius = androidx.compose.ui.geometry.CornerRadius(corner))
                        drawRoundRect(brush = Brush.verticalGradient(listOf(Color(0xFFF2F1F8), Color(0xFFE9E7F2))), topLeft = Offset(left, 0f), size = androidx.compose.ui.geometry.Size(w, tileH), cornerRadius = androidx.compose.ui.geometry.CornerRadius(corner))
                        drawRoundRect(color = Color.White.copy(alpha = .8f), topLeft = Offset(left + 1.dp.toPx(), 1.dp.toPx()), size = androidx.compose.ui.geometry.Size(w - 2.dp.toPx(), 1.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()))
                        drawRoundRect(color = Color(0xFFDAD7E7).copy(alpha = .75f), topLeft = Offset(left, 0f), size = androidx.compose.ui.geometry.Size(w, tileH), cornerRadius = androidx.compose.ui.geometry.CornerRadius(corner), style = androidx.compose.ui.graphics.drawscope.Stroke(width = .7.dp.toPx()))
                    }
                    val textColor = (if (selected) Color.White else Color(0xFF464257)).copy(alpha = shade)
                    val result = textMeasurer.measure("${date.dayOfMonth}", TextStyle(fontSize = if (selected) 21.sp else 20.sp, fontWeight = FontWeight.Bold, color = textColor, letterSpacing = (-0.2).sp))
                    drawText(result, topLeft = Offset(-result.size.width / 2f, center - result.size.height / 2f - 2.dp.toPx()))
                    if (mark != DayMark.NONE) {
                        val dot = when (mark) { DayMark.FULL -> Color(0xFF1A9A62); DayMark.INCOMPLETE -> Color(0xFFE97652); DayMark.NONE -> Color.Transparent }
                        drawCircle(color = (if (selected) Color.White else dot).copy(alpha = shade), radius = 2.7.dp.toPx(), center = Offset(0f, tileH - 9.dp.toPx()))
                    }
                }
            }
        }
    }
}
