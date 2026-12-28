package com.medcheck.app.ui

import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.medcheck.app.data.MedRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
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
    return remember(context, data.vibrate) {
        runCatching { tactileEnabled(context, data.vibrate) }.getOrDefault(false)
    }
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

/** Cards farther from the viewport midpoint sit deeper and slightly smaller, like a rolling watch wheel. */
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
    var motionScale: Float = 1f
    var reducedMotion: Boolean = false
    val selected: Int get() = round(position.floatValue).toInt().coerceIn(0, count - 1)

    fun stop() {
        job?.cancel()
        job = null
        velocity = 0f
    }

    /** Same input frame -> same draw frame. Negative dragPx (finger left) reveals later dates on the right. */
    fun snapTo(base: Float, dragPx: Float, gain: Float = 1f) {
        val last = (count - 1).toFloat()
        val raw = base - dragPx / pitch * gain.coerceIn(1f, 1.7f)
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
        val activeVelocity = if (reducedMotion) 0f else positionalVelocity.coerceIn(-4200f, 4200f) * motionScale
        settle(target, activeVelocity, reducedMotion)
    }

    fun glide(target: Int, reduced: Boolean = reducedMotion, scale: Float = motionScale) =
        settle(target.coerceIn(0, count - 1), 0f, reduced, scale)

    private fun settle(target: Int, initialVelocity: Float, reduced: Boolean, scale: Float = motionScale) {
        stop()
        val from = position.floatValue
        val safeScale = scale.coerceIn(.5f, 1.7f)
        val damping = (.855f - (safeScale - 1f) * .043f).coerceIn(.79f, .855f)
        val stiffness = 560f * (1f - 4.5f * (safeScale - 1f)).coerceAtLeast(440f)
        if (reduced || abs(from - target) < .002f) {
            position.floatValue = target.toFloat()
            lastStep = target
            onSelect(target)
            return
        }
        val newJob = scope?.launch {
            Animatable(0f, visibilityThreshold = 1e-6f).animateTo(
                target - from,
                spring(dampingRatio = damping, stiffness = stiffness, visibilityThreshold = .0006f),
                initialVelocity = initialVelocity.coerceIn(-4200f, 4200f) / pitch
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
