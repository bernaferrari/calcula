package com.bernaferrari.calculator.ui.calculator

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import kotlin.math.abs
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue

/**
 * The bar above the keys is a handle: drag it to make the keypad taller or shorter (the tape
 * gets the rest), keep pulling down past the smallest size and the keypad slides away into
 * history mode, and from history drag it back up to bring the keys home. Let go early and it
 * springs back; a tick marks each limit and the point of no return.
 */
@Composable
internal fun Modifier.keypadResize(
    rowHeight: Dp,
    limits: ClosedRange<Dp>,
    fullKeypad: Dp,
    historyOpen: Boolean,
    reveal: Animatable<Float, *>,
    onPulling: (Boolean) -> Unit,
    onRow: (Dp?) -> Unit,
    onTick: () -> Unit,
    onDone: (Dp) -> Unit,
    onHistory: (Boolean) -> Unit,
    defaultRow: Dp,
    onArmed: (Boolean) -> Unit,
    onProgress: (Float) -> Unit,
): Modifier {
    val reduceMotion by rememberUpdatedState(LocalReduceMotion.current)
    // The gesture outlives recompositions; it reads today's sizes, not the first frame's.
    val currentRow by rememberUpdatedState(rowHeight)
    val currentLimits by rememberUpdatedState(limits)
    val currentFull by rememberUpdatedState(fullKeypad)
    val currentHistory by rememberUpdatedState(historyOpen)
    val currentDone by rememberUpdatedState(onDone)
    val currentDefault by rememberUpdatedState(defaultRow)
    val currentPulling by rememberUpdatedState(onPulling)
    val currentOnRow by rememberUpdatedState(onRow)
    val currentTick by rememberUpdatedState(onTick)
    val currentOnHistory by rememberUpdatedState(onHistory)
    val currentArmed by rememberUpdatedState(onArmed)
    val currentProgress by rememberUpdatedState(onProgress)
    return keypadResizeGesture({ currentRow }, { currentLimits }, { currentFull }, { currentHistory }, reveal, { currentPulling(it) }, { currentOnRow(it) }, { currentTick() }, { currentDone(it) }, { currentOnHistory(it) }, reduceMotion = { reduceMotion }, defaultRow = { currentDefault }, onArmed = { currentArmed(it) }, onProgress = { currentProgress(it) })
}

private fun Modifier.keypadResizeGesture(
    rowHeight: () -> Dp,
    limits: () -> ClosedRange<Dp>,
    fullKeypad: () -> Dp,
    historyOpen: () -> Boolean,
    reveal: Animatable<Float, *>,
    onPulling: (Boolean) -> Unit,
    onRow: (Dp?) -> Unit,
    onTick: () -> Unit,
    onDone: (Dp) -> Unit,
    onHistory: (Boolean) -> Unit,
    reduceMotion: () -> Boolean,
    /** The size the keypad has by default: dragging past it catches there for a moment, with a tick. */
    defaultRow: () -> Dp,
    /** Whether letting go now would switch between keypad and history, so the pill can say so. */
    onArmed: (Boolean) -> Unit,
    /** How close the pull is to switching (0 to 1), for the pill's progress ring. */
    onProgress: (Float) -> Unit,
): Modifier = pointerInput(Unit) {
    var startRow = 0f
    var offset = 0f
    var fromHistory = false
    var past = false
    var atLimit = false
    var atHome = false
    var row = 0.dp
    var over = 0f
    val threshold = 72.dp.toPx()
    // A quick flick commits even when it's short: the speed says what the distance doesn't.
    val flick = 1200.dp.toPx()
    val tracker = VelocityTracker()
    coroutineScope {
        val start: () -> Unit = {
            startRow = rowHeight().toPx()
            offset = 0f
            fromHistory = historyOpen()
            past = false
            atLimit = false
            row = rowHeight()
            over = 0f
            tracker.resetTracking()
            onArmed(false)
            onPulling(true)
        }
        val drag: (PointerInputChange, Float) -> Unit = drag@{ change, dy ->
            change.consume()
            tracker.addPosition(change.uptimeMillis, change.position)
            offset += dy
            val full = fullKeypad().toPx()
            if (fromHistory) {
                // Up from history: the keys rise with the finger.
                val r = (-offset / full).coerceIn(0f, 1f)
                launch { reveal.snapTo(r) }
                onProgress((-offset / threshold).coerceIn(0f, 1f))
                val nowPast = -offset > threshold
                if (nowPast != past) { past = nowPast; onArmed(past); onTick() }
                return@drag
            }
            // The keypad's top follows the finger: five rows share the change.
            val range = limits()
            val wanted = startRow - offset / 5f
            val min = range.start.toPx()
            val max = range.endInclusive.toPx()
            // The default size is a soft detent: within a few px of it, the keys rest there.
            val home = defaultRow().toPx()
            val nearHome = abs(wanted - home) < 3.dp.toPx()
            if (nearHome && !atHome) onTick()
            atHome = nearHome
            val clamped = when {
                nearHome -> home
                wanted < min -> min
                // A little give beyond the tallest size, so the limit is felt rather than hit.
                wanted > max -> max + (wanted - max) * 0.15f
                else -> wanted
            }
            row = clamped.toDp()
            onRow(row)
            val limited = wanted <= min || wanted >= max
            if (limited && !atLimit) onTick()
            atLimit = limited
            // Past the smallest size, the pull starts sending the keypad away.
            over = ((min - wanted) * 5f).coerceAtLeast(0f)
            launch { reveal.snapTo(1f - (over / full).coerceIn(0f, 1f)) }
            onProgress((over / threshold).coerceIn(0f, 1f))
            val nowPast = over > threshold
            if (nowPast != past) { past = nowPast; onArmed(past); onTick() }
        }
        val end: () -> Unit = end@{
            onPulling(false)
            onArmed(false)
            val speed = tracker.calculateVelocity().y
            if (fromHistory) {
                val commit = past || (speed < -flick && -offset > 8.dp.toPx())
                if (commit) onHistory(false) else launch { reveal.animateTo(0f, if (reduceMotion()) snap() else spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow)) }
                return@end
            }
            if (past || (over > 0f && speed > flick)) {
                // A pull into history isn't a vote for tiny keys: they come back at the size they had.
                onRow(null)
                onHistory(true)
                return@end
            }
            val range = limits()
            val settled = row.coerceIn(range.start, range.endInclusive)
            onRow(settled)
            onDone(settled)
            launch { reveal.animateTo(1f, if (reduceMotion()) snap() else spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow)) }
        }
        val cancel: () -> Unit = {
            onPulling(false)
            onArmed(false)
            onRow(null)
            launch {
                val target = if (historyOpen()) 0f else 1f
                if (reduceMotion()) reveal.snapTo(target) else reveal.animateTo(target)
            }
        }
        detectVerticalDragGestures(
            onDragStart = { start() },
            onVerticalDrag = { change, dy -> drag(change, dy) },
            onDragEnd = { end() },
            onDragCancel = { cancel() },
        )
    }
}

/**
 * Two fingers anywhere: swipe down for history, up to bring the keypad back. Watched before the
 * keys and the tape see it, and taken from them once the fingers move, so nothing gets typed.
 */
@Composable
internal fun Modifier.twoFingerHistory(historyOpen: () -> Boolean, onHistory: (Boolean) -> Unit): Modifier {
    val currentHistoryOpen by rememberUpdatedState(historyOpen)
    val currentOnHistory by rememberUpdatedState(onHistory)
    return twoFingerHistoryGesture({ currentHistoryOpen() }) { currentOnHistory(it) }
}

private fun Modifier.twoFingerHistoryGesture(historyOpen: () -> Boolean, onHistory: (Boolean) -> Unit): Modifier = pointerInput(Unit) {
    val threshold = 48.dp.toPx()
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var travel = 0f
        var twoFingers = false
        var fired = false
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val pressed = event.changes.filter { it.pressed && it.previousPressed }
            if (event.changes.count { it.pressed } >= 2) twoFingers = true
            if (twoFingers && pressed.isNotEmpty()) {
                travel += pressed.sumOf { (it.position.y - it.previousPosition.y).toDouble() }.toFloat() / pressed.size
                if (abs(travel) > viewConfiguration.touchSlop) event.changes.forEach { it.consume() }
                if (!fired && travel > threshold && !historyOpen()) { fired = true; onHistory(true) }
                if (!fired && travel < -threshold && historyOpen()) { fired = true; onHistory(false) }
            }
        } while (event.changes.any { it.pressed })
    }
}
