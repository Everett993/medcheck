package com.medcheck.app.ui

import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import com.medcheck.app.data.MedRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToInt

/** System "remove animations" wins over app preferences. */
@Composable
internal fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f) == 0f
    }
}

@Composable
internal fun rememberTactileEnabled(): Boolean {
    val context = LocalContext.current
    val data by MedRepository.data.collectAsState()
    return remember(context, data.vibrate) { tactileEnabled(context, data.vibrate) }
}

private fun tactileEnabled(context: android.content.Context, vibrationEnabled: Boolean): Boolean {
    if (!vibrationEnabled) return false
    val motion = runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f)
    if (motion == 0f) return false
    return runCatching {
        Settings.System.getInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) != 0
    }.getOrDefault(true)
}

/** Fine mechanical tick; no IGNORE_GLOBAL_SETTING, so system touch-feedback off stays silent. */
internal fun tactileTick(view: View, enabled: Boolean) {
    if (!enabled) return
    val tick = if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CLOCK_TICK else HapticFeedbackConstants.KEYBOARD_TAP
    view.performHapticFeedback(tick)
}

/** Snapshot of the visible timeline midpoint, shared by card transforms without reading layout during composition. */
@Composable
internal fun rememberWheelDepth(state: LazyListState): WheelDepth {
    val depth = remember(state) { WheelDepth() }
    LaunchedEffect(state) {
        snapshotFlow {
            val layout = state.layoutInfo
            val visible = layout.visibleItemsInfo
            val top = (visible.minOfOrNull { it.offset } ?: layout.viewportStartOffset).coerceAtLeast(layout.viewportStartOffset)
            val bottom = (visible.maxOfOrNull { it.offset + it.size } ?: layout.viewportEndOffset).coerceAtMost(layout.viewportEndOffset)
            Triple((layout.viewportStartOffset + layout.viewportEndOffset) / 2f, (top + bottom) / 2f, (bottom - top).coerceAtLeast(1).toFloat())
        }.distinctUntilChanged().collect { (center, middle, height) ->
            depth.focal = center
            depth.viewport = height
            depth.focalItem = middle
        }
    }
    return depth
}

internal class WheelDepth {
    var focal = 1f
    var focalItem = 1f
    var viewport = 1f
}

/** Cards farther from the viewport midpoint sit deeper and slightly smaller, like a rolling watch wheel. */
internal fun Modifier.lens(
    state: LazyListState, index: Int, depth: WheelDepth, enabled: Boolean, motionScale: Float, pressed: () -> Boolean,
): Modifier = if (!enabled) this else graphicsLayer {
    val visible = state.layoutInfo.visibleItemsInfo
    val card = visible.firstOrNull { it.index == index }
    val offsetPx = card?.let { it.offset + it.size / 2f - depth.focal } ?: (depth.focalItem - depth.focal)
    val distance = (offsetPx / depth.viewport.coerceAtLeast(1f)).coerceIn(-1f, 1f)
    val moving = state.isScrollInProgress
    val depthScale = if (moving) (1f - abs(distance) * .072f).coerceAtLeast(.915f)
        else (1f - abs(distance) * .045f).coerceAtLeast(.94f)
    val target = 1f + ((if (pressed()) 1.018f else depthScale) - 1f) * motionScale
    alpha = if (moving) (1f - abs(distance) * .07f).coerceAtLeast(.92f) else 1f
    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, .45f)
    scaleX = target
    scaleY = target
    translationY = distance * -5f * motionScale * density
    rotationX = distance * 1.35f * motionScale
    cameraDistance = 14f * density
}

/** A light damped veil only while the timeline is actually moving; no blur or per-frame bitmap allocation. */
internal fun Modifier.timelineLens(state: LazyListState, enabled: Boolean): Modifier =
    if (!enabled) this else graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        if (state.isScrollInProgress) drawRect(
            brush = Brush.verticalGradient(colorStops = arrayOf(
                0f to Color.Black.copy(alpha = .065f), .22f to Color.Transparent,
                .78f to Color.Transparent, 1f to Color.Black.copy(alpha = .045f)
            )),
            blendMode = BlendMode.DstIn
        )
    }

/**
 * One fixed-pitch date reel. Finger position is applied synchronously to a mutable float; release and tap use
 * the same underdamped spring. Selected date is confirmed only when the reel reaches its stop.
 */
internal class DateReel(initial: Int, val count: Int) {
    val position = mutableFloatStateOf(initial.toFloat())
    var pitch: Int = 1
    var dragging = false
    var velocity: Float = 0f
    var lastStep: Int = initial
    var job: Job? = null
    var scope: CoroutineScope? = null
    var onSelect: (Int) -> Unit = {}
    var onTick: () -> Unit = {}
    val selected: Int get() = round(position.floatValue).toInt().coerceIn(0, count - 1)

    fun stop() {
        job?.cancel()
        job = null
        velocity = 0f
    }

    /** Same input frame -> same draw frame. Negative dragPx (finger left) reveals later dates on the right. */
    fun snapTo(base: Float, dragPx: Float) {
        val last = (count - 1).toFloat()
        val raw = base - dragPx / pitch
        position.floatValue = if (raw in 0f..last) raw else {
            val edge = if (raw < 0f) 0f else last
            val over = raw - edge
            edge + over / (1f + abs(over) * .58f) // elastic edge: pulling past the ends meets progressive resistance
        }.coerceIn(0f, last)
        val nearest = selected
        if (nearest != lastStep) {
            lastStep = nearest
            onTick()
        }
    }

    /** Momentum: a deliberate flick advances one tile; once free travel passes half a tile the nearer stop wins. */
    fun release(dragVelocityPxPerSec: Float) {
        if (!dragging) return
        dragging = false
        val positionalVelocity = -dragVelocityPxPerSec
        val step = if (abs(positionalVelocity) > 260f) if (positionalVelocity > 0f) 1 else -1 else 0
        val target = (round(position.floatValue).toInt() + step).coerceIn(0, count - 1)
        settle(target, positionalVelocity.coerceIn(-4200f, 4200f), reduced = false)
    }

    fun glide(target: Int, reduced: Boolean) = settle(target.coerceIn(0, count - 1), 0f, reduced)

    private fun settle(target: Int, initialVelocity: Float, reduced: Boolean) {
        stop()
        val from = position.floatValue
        if (reduced || abs(from - target) < .002f) {
            position.floatValue = target.toFloat()
            lastStep = target
            onSelect(target)
            return
        }
        val newJob = scope?.launch {
            Animatable(0f, visibilityThreshold = 1e-6f).animateTo(
                target - from,
                spring(dampingRatio = .84f, stiffness = 560f, visibilityThreshold = .0006f),
                initialVelocity = initialVelocity / pitch
            ) { position.floatValue = from + value }
            if (job === coroutineContext[Job]) {
                position.floatValue = target.toFloat()
                lastStep = target
                velocity = 0f
                onSelect(target)
            }
        } ?: return
        job = newJob
    }
}

@Composable
internal fun rememberDateReel(initial: Int, count: Int, onSelect: (Int) -> Unit): DateReel {
    val scope = rememberCoroutineScope()
    val reel = remember { DateReel(initial.coerceIn(0, count - 1), count) }
    reel.scope = scope
    val latest by rememberUpdatedState(onSelect)
    reel.onSelect = { latest(it) }
    DisposableEffect(reel) { onDispose { reel.stop() } }
    return reel
}
