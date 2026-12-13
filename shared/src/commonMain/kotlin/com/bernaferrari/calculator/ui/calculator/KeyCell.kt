package com.bernaferrari.calculator.ui.calculator
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type

import com.bernaferrari.calculator.domain.model.FlickHints
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import com.bernaferrari.calculator.ui.theme.GoogleSansFlex
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.disabled
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min

enum class Swipe { Up, Down }

/** How far the key's face (label and hints) sits in from its top and bottom edges. */
private val FaceInset = 7.dp

/** A secondary function reachable by flicking a key up or down. */
data class Hint(
    val label: String,
    val description: String = label,
    val enabled: Boolean = true,
    val action: () -> Unit,
)


/**
 * One keypad key: a single label on a softly rounded tile that morphs toward a pill under the finger.
 * Keys with flick shortcuts show two tiny dots (above and below the label); drag up or down and a
 * single pill shows the chosen function. Hold still to see both directions.
 */
@Composable
fun KeyCell(
    container: Color,
    content: Color,
    description: String,
    haptics: Haptics,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    up: Hint? = null,
    down: Hint? = null,
    hints: FlickHints = FlickHints.DOTS,
    pressHaptic: Boolean = true,
    restRadius: androidx.compose.ui.unit.Dp = com.bernaferrari.calculator.ui.theme.KeyRadius,
    onPressedChange: (Boolean) -> Unit = {},
    onLongClick: (() -> Unit)? = null,
    primaryEnabled: Boolean = true,
    highlighted: Boolean = false,
    label: @Composable () -> Unit,
) {
    val interactive = primaryEnabled || onLongClick != null || up?.enabled == true || down?.enabled == true
    val currentPrimaryEnabled by rememberUpdatedState(primaryEnabled)
    val currentPressHaptic by rememberUpdatedState(pressHaptic)
    var focused by remember { mutableStateOf(false) }
    val highlightColor = MaterialTheme.colorScheme.tertiary
    val reduceMotion by rememberUpdatedState(LocalReduceMotion.current)
    val pressed = remember { Animatable(0f) }
    val drag = remember { Animatable(0f) }
    var selection by remember { mutableStateOf<Swipe?>(null) }
    // Holding a key (without flicking) reveals both of its functions so nothing is a guess.
    var revealed by remember { mutableStateOf(false) }
    var keyHeight by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)
    val currentUp by rememberUpdatedState(up)
    val currentOnPressedChange by rememberUpdatedState(onPressedChange)
    val currentDown by rememberUpdatedState(down)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            // The key under the finger draws above its neighbours so enlarged hints are never cut off.
            .onSizeChanged {
                keyHeight = it.height.toFloat()
            }
            .zIndex(if (pressed.value > 0f || drag.value != 0f) 1f else 0f)
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { event ->
                if (!interactive || event.type != KeyEventType.KeyDown ||
                    event.isCtrlPressed || event.isMetaPressed || event.isAltPressed) return@onKeyEvent false
                if (event.isShiftPressed) {
                    val hint = when (event.key) {
                        Key.DirectionUp -> currentUp
                        Key.DirectionDown -> currentDown
                        else -> null
                    }
                    if (hint?.enabled != true) return@onKeyEvent false
                    hint.action()
                } else {
                    if (!primaryEnabled) return@onKeyEvent false
                    if (event.key != Key.Enter && event.key != Key.NumPadEnter &&
                        event.key != Key.DirectionCenter && event.key != Key.Spacebar) return@onKeyEvent false
                    currentOnClick()
                }
                true
            }
            .focusable(enabled = interactive)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = description
                if (!interactive) {
                    disabled()
                    return@semantics
                }
                if (primaryEnabled) onClick { currentOnClick(); true }
                if (onLongClick != null) onLongClick { currentOnLongClick?.invoke(); true }
                val actions = listOfNotNull(
                    up?.takeIf { it.enabled }?.let { CustomAccessibilityAction(it.description) { it.action(); true } },
                    down?.takeIf { it.enabled }?.let { CustomAccessibilityAction(it.description) { it.action(); true } },
                )
                if (actions.isNotEmpty()) customActions = actions
            }
            .pointerInput(interactive) {
                if (!interactive) return@pointerInput
                awaitEachGesture {
                    val first = awaitFirstDown()
                    // A quarter of the key, but never so little that a sloppy tap becomes a swipe.
                    val threshold = maxOf(26.dp.toPx(), size.height * 0.26f)
                    val velocity = VelocityTracker().apply { addPosition(first.uptimeMillis, first.position) }
                    if (currentPressHaptic) haptics.tap()
                    currentOnPressedChange(true)
                    val grow = scope.launch {
                        pressed.animateTo(1f, if (reduceMotion) snap() else spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium))
                    }
                    var longPressed = false
                    var moved = false
                    val longPress = currentOnLongClick?.let { action ->
                        scope.launch {
                            delay(viewConfiguration.longPressTimeoutMillis)
                            if (!moved) {
                                longPressed = true
                                action()
                            }
                        }
                    }
                    var current: Swipe? = null
                    var last = first.position
                    var cancelled = false
                    val reveal = if (currentUp != null || currentDown != null) {
                        scope.launch {
                            delay(320)
                            if (current == null) {
                                revealed = true
                                haptics.tick()
                            }
                        }
                    } else {
                        null
                    }
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == first.id }
                        if (change == null) {
                            cancelled = true
                            break
                        }
                        velocity.addPosition(change.uptimeMillis, change.position)
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        last = change.position
                        val dy = last.y - first.position.y
                        if ((last - first.position).getDistance() > viewConfiguration.touchSlop) {
                            moved = true
                            longPress?.cancel()
                        }
                        // Hysteresis: once a function is picked, it takes a clear move back to let go of it.
                        val keep = threshold * 0.6f
                        val next = when {
                            current == Swipe.Up && dy < -keep -> Swipe.Up
                            current == Swipe.Down && dy > keep -> Swipe.Down
                            dy < -threshold && currentUp != null -> Swipe.Up
                            dy > threshold && currentDown != null -> Swipe.Down
                            else -> null
                        }
                        if (next != current) {
                            current = next
                            selection = next
                            // Heading for a function that can't act yet (1/x with nothing typed) says no
                            // the way a wrong entry does: the error buzz, while its bubble shakes.
                            val hint = if (next == Swipe.Up) currentUp else if (next == Swipe.Down) currentDown else null
                            if (hint != null) { if (hint.enabled) haptics.tick() else haptics.reject() }
                        }
                        scope.launch { drag.snapTo(dy) }
                        change.consume()
                    }
                    // A quick flick counts even if it ended before reaching the threshold.
                    if (current == null && !cancelled && !longPressed) {
                        val vy = velocity.calculateVelocity().y
                        val dy = last.y - first.position.y
                        val minimum = 10.dp.toPx()
                        val fast = 900.dp.toPx()
                        if (vy < -fast && dy < -minimum && currentUp != null) current = Swipe.Up
                        if (vy > fast && dy > minimum && currentDown != null) current = Swipe.Down
                    }
                    longPress?.cancel()
                    reveal?.cancel()
                    grow.cancel()
                    val wasRevealed = revealed
                    revealed = false
                    selection = null
                    currentOnPressedChange(false)
                    scope.launch {
                        if (pressed.value < 0.5f) pressed.snapTo(0.5f)
                        pressed.animateTo(0f, if (reduceMotion) snap() else tween(durationMillis = 260))
                    }
                    scope.launch { drag.animateTo(0f, if (reduceMotion) snap() else spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)) }
                    // Sliding off the key without picking a function cancels, like a real button.
                    val margin = 12.dp.toPx()
                    val inside = last.x in -margin..size.width + margin && last.y in -margin..size.height + margin
                    when {
                        cancelled || longPressed -> Unit
                        // A function that would do nothing here is shown dimmed and picks nothing.
                        current == Swipe.Up -> currentUp?.takeIf { it.enabled }?.action?.invoke()
                        current == Swipe.Down -> currentDown?.takeIf { it.enabled }?.action?.invoke()
                        // Revealed the options but chose neither: that's a cancel, not the digit.
                        wasRevealed -> Unit
                        inside && currentPrimaryEnabled -> currentOnClick()
                    }
                }
            }
            .drawBehind {
                // Expressive shape morph: a softly rounded rectangle at rest, a pill under the finger.
                val p = pressed.value.coerceIn(0f, 1.2f)
                val rest = restRadius.toPx()
                val radius = if (reduceMotion) rest else lerp(rest, min(size.width, size.height) / 2f, p.coerceAtMost(1f))
                val tint = if (selection != null) 0.16f else 0.1f * p.coerceAtMost(1f)
                drawRoundRect(androidx.compose.ui.graphics.lerp(container, content, tint), cornerRadius = CornerRadius(radius, radius))
                if (focused || highlighted) {
                    val inset = 2.dp.toPx()
                    drawRoundRect(
                        color = if (focused) content else highlightColor,
                        topLeft = Offset(inset, inset),
                        size = Size((size.width - 2 * inset).coerceAtLeast(0f), (size.height - 2 * inset).coerceAtLeast(0f)),
                        cornerRadius = CornerRadius((radius - inset).coerceAtLeast(0f)),
                        style = Stroke(inset),
                    )
                }
            },
    ) {
        val pull = with(density) { 10.dp.toPx() }
        // Hints sit a fixed distance from the key's top and bottom edges, so every key in the grid
        // reads the same no matter how tall the rows end up.
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .matchParentSize()
                .padding(vertical = FaceInset)
                .graphicsLayer {
                    val s = if (reduceMotion) 1f else 1f - 0.06f * pressed.value.coerceIn(0f, 1f)
                    scaleX = s
                    scaleY = s
                    // The face follows the finger a little, like a rubber key.
                    translationY = if (reduceMotion) 0f else (drag.value * 0.3f).coerceIn(-pull, pull)
                },
        ) {
            val mainAlpha by animateFloatAsState(if (selection != null) 0.3f else 1f, label = "main")
            Box(Modifier.graphicsLayer { alpha = mainAlpha }) { label() }
        }
        // Like the dots, the names belong to the key, not the face: they stay put while the face
        // follows the finger.
        Box(Modifier.matchParentSize().padding(vertical = FaceInset)) {
            if (selection == null && !revealed && (hints == FlickHints.LABELS || hints == FlickHints.HALF)) {
                val compact = with(density) { keyHeight.toDp() } < 60.dp
                val small = TextStyle(
                    fontSize = if (compact) 12.sp else 14.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = GoogleSansFlex,
                )
                up?.let { hint ->
                    Text(
                        hint.label,
                        style = small,
                        maxLines = 1,
                        color = if (hint.enabled) content else content.copy(alpha = 0.55f),
                        modifier = Modifier.align(Alignment.TopCenter).offset(y = (-5).dp),
                    )
                }
                if (hints == FlickHints.LABELS) down?.let { hint ->
                    Text(
                        hint.label,
                        style = small,
                        maxLines = 1,
                        color = if (hint.enabled) content else content.copy(alpha = 0.55f),
                        modifier = Modifier.align(Alignment.BottomCenter).offset(y = 5.dp),
                    )
                }
            }
        }
        if (hints == FlickHints.DOTS || hints == FlickHints.HALF) {
            // The dots belong to the key, not the face: they stay put while the face follows the
            // finger, so they never slide past the key's edge. Their gap from the edge grows with
            // the key, 9% of its height, 4 to 8dp: clear of the label on the graph's short keys,
            // not crowded into the corner on tall ones.
            val edge = with(density) { (keyHeight * 0.09f).toDp() }.coerceIn(4.dp, 8.dp)
            Box(Modifier.matchParentSize()) {
                if (hints == FlickHints.DOTS && up != null) FlickDot(selection == Swipe.Up, up.enabled, content, Modifier.align(Alignment.TopCenter).offset(y = edge))
                if (down != null) FlickDot(selection == Swipe.Down, down.enabled, content, Modifier.align(Alignment.BottomCenter).offset(y = -edge))
            }
        }

        // Holding previews both directions. Once the finger picks a direction,
        // only that function belongs on screen, even if the hold timer fired first.
        val paired = revealed && selection == null && up != null && down != null
        if (up != null && selection != Swipe.Down) {
            FunctionOption(up, Swipe.Up, selection == Swipe.Up, revealed, paired)
        }
        if (down != null && selection != Swipe.Up) {
            FunctionOption(down, Swipe.Down, selection == Swipe.Down, revealed, paired)
        }
    }
}

@Composable
private fun FunctionOption(hint: Hint, direction: Swipe, selected: Boolean, revealed: Boolean, paired: Boolean) {
    val visible = remember { MutableTransitionState(false) }
    visible.targetState = selected || revealed
    if (!visible.currentState && !visible.targetState) return

    val density = LocalDensity.current
    val gap = with(density) { 6.dp.roundToPx() }
    val room = with(density) { 10.dp.roundToPx() }
    val position = remember(direction, gap, room, paired) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
                val left = anchorBounds.center.x - popupContentSize.width / 2
                val above = anchorBounds.top - gap - popupContentSize.height + room
                val below = anchorBounds.bottom + gap - room
                val maxTop = (windowSize.height - popupContentSize.height).coerceAtLeast(0)
                // If both pills need the same side at a screen edge, put the
                // opposite direction one row farther away, keeping them distinct.
                val extra = if (paired) popupContentSize.height else 0
                val top = when (direction) {
                    Swipe.Up -> if (above >= 0) above else below + extra
                    Swipe.Down -> if (below <= maxTop) below else above - extra
                }
                return IntOffset(left.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
                    top.coerceIn(0, maxTop))
            }
        }
    }
    val reduceMotion = LocalReduceMotion.current
    Popup(popupPositionProvider = position) {
        AnimatedVisibility(
            visibleState = visible,
            enter = if (reduceMotion) fadeIn(tween(90)) else fadeIn(tween(90)) + scaleIn(spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium), initialScale = 0.7f),
            exit = if (reduceMotion) fadeOut(tween(120)) else fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.9f),
        ) {
            // Leave space for the shadow, selection scale and disabled-key shake.
            OptionPill(hint.label, selected, hint.enabled, Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
        }
    }
}

@Composable
private fun OptionPill(label: String, selected: Boolean, enabled: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    // A function with nothing to act on never lights up: it stays a quiet, faded pill, and shakes
    // its head when the finger reaches it.
    val reduceMotion = LocalReduceMotion.current
    val refused = selected && !enabled
    val shake = remember { Animatable(0f) }
    LaunchedEffect(refused, reduceMotion) {
        if (reduceMotion) shake.snapTo(0f)
        else if (refused) shake.animateTo(0f, spring(dampingRatio = 0.2f, stiffness = 900f), initialVelocity = -1600f)
    }
    @Suppress("NAME_SHADOWING") val selected = selected && enabled
    val scale by animateFloatAsState(if (selected && !reduceMotion) 1.12f else 1f, if (reduceMotion) snap() else spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium), label = "pill")
    // Waiting options read like tooltips (dark on a light theme, light on a dark one), so they stand
    // out from the pale keys they float over; the one the finger is heading to takes the accent.
    val container by androidx.compose.animation.animateColorAsState(if (selected) colors.primary else colors.onSurface, label = "pillColor")
    val content by androidx.compose.animation.animateColorAsState(if (selected) colors.onPrimary else colors.surface, label = "pillContent")
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = shake.value
                shadowElevation = 6.dp.toPx()
                shape = RoundedCornerShape(26.dp)
                clip = true
            }
            .background(container)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .widthIn(min = 84.dp, max = 240.dp)
            .heightIn(min = 52.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            label,
            style = TextStyle(fontFamily = GoogleSansFlex, fontSize = 22.sp, fontWeight = FontWeight.Medium),
            color = if (enabled) content else content.copy(alpha = 0.6f),
            maxLines = 1,
        )
    }
}

/** A hint that the key hides a function in that direction; it swells when that function is picked. */
@Composable
private fun FlickDot(selected: Boolean, enabled: Boolean, color: Color, modifier: Modifier, restAlpha: Float = 0.55f, disabledAlpha: Float = 0.2f) {
    val size by animateFloatAsState(
        if (selected) 7f else 3.5f,
        if (LocalReduceMotion.current) snap() else spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "dot",
    )
    Box(
        modifier
            .size(size.dp)
            // A flick that would do nothing right now (1/x with nothing typed) barely shows its dot.
            .background(color.copy(alpha = if (!enabled) disabledAlpha else if (selected) 1f else restAlpha), androidx.compose.foundation.shape.CircleShape),
    )
}
