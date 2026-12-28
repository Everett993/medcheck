package com.medcheck.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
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
import kotlin.math.round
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
    val tactile = rememberTactileEnabled()
    val density = LocalDensity.current
    val pitch = with(density) { 61.dp.roundToPx() }
    val strip = rememberDateReel(stripDays.indexOf(today), stripDays.size) {}
    val latestOnPick by rememberUpdatedState(onPick)
    strip.pitch = pitch
    strip.reducedMotion = reducedMotion
    strip.motionScale = if (data.motionSwitches) motionScale else 0.5f
    strip.onSelect = { i -> if (i in stripDays.indices) {
        // Publish the settled selection only; the lilac lens follows the live dragged position between stops.
        latestOnPick(stripDays[i])
    } }
    strip.onTick = { tactileTick(view, tactile) }
    // The spring, or a system accessibility tap, ends on the exact calendar day selected by `strip`.
    val textMeasurer = rememberTextMeasurer()
    val scale = if (data.motionSwitches) motionScale else 0.5f
    val weekNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    val days = remember(stripDays, data, today) { stripDays.map { it to CalendarLogic.mark(data, it, today) } }
    Box(
        Modifier.fillMaxWidth().height(79.dp)
            .pointerInput(strip, reducedMotion, scale) {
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
                        strip.snapTo(base, change.position.x - pressX, scale.coerceAtLeast(1f))
                        change.consume()
                    }
                    if (captured) {
                        // Holding a tile steady before lifting releases with zero flick, so it settles nearest without a jump.
                        val still = android.os.SystemClock.uptimeMillis() - lastMoveAt > 70
                        if (strip.position.floatValue != round(strip.position.floatValue)) tactileTick(view, tactile)
                        strip.release(if (still) 0f else strip.velocity)
                    } else {
                        // A stationary tap on any visible adjacent tile rolls there; drags never reach this branch.
                        val steps = ((down.position.x - size.width / 2f) / strip.pitch).roundToInt()
                        val target = (strip.selected + steps).coerceIn(0, stripDays.lastIndex)
                        tactileTick(view, tactile)
                        if (target != strip.selected) strip.glide(target, reducedMotion, scale)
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
                    strip.glide(next, reducedMotion, scale)
                    true
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val tileW = 47.dp.toPx()
            val tileH = 47.dp.toPx()
            val pitchPx = pitch.toFloat()
            val middle = size.width / 2f
            val center = size.height / 2f
            val corner = 12.5.dp.toPx()
            days.forEachIndexed { i, (date, mark) ->
                // The lens follows the live dragged position instead of waiting for release.
                val offset = i - strip.position.floatValue
                val distance = abs(offset)
                if (distance > 7.01f) return@forEachIndexed
                val selected = distance < .5f
                val x = middle + offset * pitchPx
                // Same rolling geometry as the previous reel; only the tile surface and type are restored to the mockup.
                val tilt = distance.coerceAtMost(3f) / 3f
                val narrow = 1f - tilt * (.115f * scale)
                val lift = (1f - tilt) * (3.dp.toPx() * scale)
                val shade = (1f - distance * .025f).coerceIn(.90f, 1f)
                val tileTop = center - tileH / 2f + lift
                withTransform({ translate(left = x, top = tileTop) }) {
                    val left = -tileW * narrow / 2f
                    val w = tileW * narrow
                    val radius = CornerRadius(corner, corner)
                    if (selected) {
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                listOf(HomeSkin.ReelSelectedTop.copy(alpha = shade), HomeSkin.ReelSelectedBottom.copy(alpha = shade)),
                                startY = 0f, endY = tileH
                            ),
                            topLeft = Offset(left, 0f), size = Size(w, tileH), cornerRadius = radius
                        )
                        // A very small soft highlight gives the lens volume; it never moves with scroll.
                        drawRoundRect(
                            brush = Brush.verticalGradient(listOf(Color(0x24FFFFFF), Color.Transparent), startY = 1.dp.toPx(), endY = tileH * .58f),
                            topLeft = Offset(left + 2.dp.toPx(), 1.2.dp.toPx()), size = Size((w - 4.dp.toPx()).coerceAtLeast(0f), tileH * .55f), cornerRadius = CornerRadius(corner - 1.dp.toPx(), corner - 1.dp.toPx())
                        )
                    } else {
                        drawRoundRect(
                            color = HomeSkin.ReelTile.copy(alpha = if (date == stripDays[stripDays.indexOf(today) + minOf(strip.selected + 1, stripDays.size - strip.selected - 1)]) shade else .38f * shade),
                            topLeft = Offset(left, 0f), size = Size(w, tileH), cornerRadius = radius
                        )
                        if (date == stripDays[(stripDays.indexOf(today) + 1).coerceAtMost(stripDays.lastIndex)]) {
                            drawRoundRect(
                                color = HomeSkin.ReelTile.copy(alpha = shade),
                                topLeft = Offset(left, 0f), size = Size(w, tileH), cornerRadius = radius
                            )
                        }
                    }
                    val dayLabel = weekNames[date.dayOfWeek.value - 1]
                    val weekday = textMeasurer.measure(dayLabel, TextStyle(
                        fontSize = 9.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, letterSpacing = .1.sp,
                        color = if (selected) HomeSkin.ReelInk else HomeSkin.ReelWeekday,
                        lineHeight = 13.sp
                    ))
                    val number = textMeasurer.measure("${date.dayOfMonth}", TextStyle(
                        fontSize = 17.sp, fontWeight = FontWeight.Bold,
                        color = if (selected) HomeSkin.ReelInk else HomeSkin.ReelNumber,
                        lineHeight = 21.sp, letterSpacing = (-0.25).sp
                    ))
                    // Center the two lines as a group so the larger lens and quiet neighbours share a baseline rhythm.
                    val groupHeight = weekday.size.height + number.size.height + 1.5.dp.toPx()
                    val top = (tileH - groupHeight) / 2f + .6.dp.toPx()
                    drawText(weekday, topLeft = Offset(-weekday.size.width / 2f, top))
                    val numberTop = top + weekday.size.height + 1.5.dp.toPx()
                    drawText(number, topLeft = Offset(-number.size.width / 2f, numberTop))
                    val markY = numberTop + number.size.height + 4.dp.toPx()
                    if (selected) {
                        // Small pigment dot embedded in the selected lens; other marks use the quiet record colours.
                        drawRoundRect(
                            color = Color(0xFF9980E0),
                            topLeft = Offset(-1.4.dp.toPx(), markY - 1.dp.toPx()), size = Size(2.8.dp.toPx(), 2.8.dp.toPx()),
                            cornerRadius = CornerRadius(1.4.dp.toPx(), 1.4.dp.toPx())
                        )
                    } else {
                        val markColor = when (mark) {
                            DayMark.FULL -> Color(0xFF9282E3)
                            DayMark.INCOMPLETE -> Color(0xFFB8B4C2)
                            DayMark.NONE -> Color(0xFFC4C1CC)
                        }
                        drawCircle(color = markColor.copy(alpha = (.38f + .62f * shade)), radius = 1.7.dp.toPx(), center = Offset(0f, markY + .4.dp.toPx()))
                    }
                }
            }
        }
    }
}
