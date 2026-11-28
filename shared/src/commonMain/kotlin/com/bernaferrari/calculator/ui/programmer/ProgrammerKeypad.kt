package com.bernaferrari.calculator.ui.programmer

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.bernaferrari.calculator.domain.model.FlickHints
import com.bernaferrari.calculator.domain.programmer.Base
import com.bernaferrari.calculator.domain.programmer.ProgKey
import com.bernaferrari.calculator.domain.programmer.WordSize
import com.bernaferrari.calculator.resources.*
import com.bernaferrari.calculator.ui.calculator.Haptics
import com.bernaferrari.calculator.ui.calculator.Hint
import com.bernaferrari.calculator.ui.calculator.KeyCell
import com.bernaferrari.calculator.ui.theme.GoogleSansFlex
import kotlin.math.abs
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * The value's bits, most significant first, sixteen to a row in groups of four, numbered at each
 * row's ends. Tap one to flip it.
 */
@Composable
internal fun BitGrid(value: Long, word: WordSize, modifier: Modifier = Modifier, onCollapse: () -> Unit, onFlip: (Int) -> Unit) {
    val collapseDescription = stringResource(Res.string.programmer_hide_bits)
    val colors = MaterialTheme.colorScheme
    val rows = (word.bits + 15) / 16
    // Rows above the highest set bit step back, so the bits in use stand out; the lowest row never does.
    val mask = if (word.bits == 64) -1L else (1L shl word.bits) - 1
    val topBit = 63 - (value and mask).countLeadingZeroBits()
    // Rows as close as the cells in a group: one board, not four strips.
    val gap = 2.dp
    Column(
        modifier
            .fillMaxWidth()
            // Each row: 16dp of bits and, under every group of four, the hex digit they spell.
            .height(26.dp * rows + gap * (rows - 1))
            .padding(horizontal = 8.dp),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        for (r in 0 until rows) {
            val high = word.bits - 1 - r * 16
            val count = minOf(16, word.bits - r * 16)
            val quiet = r < rows - 1 && high - count + 1 > topBit
            val rowAlpha by animateFloatAsState(if (quiet) 0.45f else 1f, label = "row")
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().weight(1f).graphicsLayer { alpha = rowAlpha }) {
                Text("$high", style = TextStyle(fontFamily = GoogleSansFlex, fontSize = 10.sp), color = colors.outline, modifier = Modifier.width(20.dp).padding(bottom = 10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f).fillMaxHeight()) {
                    for (g in 0 until 4) {
                        if (g * 4 >= count) { Spacer(Modifier.weight(1f)); continue }
                        val nibble = ((value ushr (high - g * 4 - 3)) and 0xF).toInt()
                        Column(Modifier.weight(1f).fillMaxHeight()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth().weight(1f)) {
                            for (i in 0 until 4) {
                                val index = g * 4 + i
                                if (index >= count) { Spacer(Modifier.weight(1f)); continue }
                                val bit = high - index
                                val on = (value ushr bit) and 1L == 1L
                                val description = stringResource(Res.string.programmer_bit_description, bit, if (on) 1 else 0)
                                val fill by animateColorAsState(if (on) colors.primary else colors.surfaceContainerHigh, label = "bit")
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(fill)
                                        .semantics { contentDescription = description }
                                        .combinedClickable(
                                            onClick = { onFlip(bit) },
                                            onLongClickLabel = collapseDescription,
                                            onLongClick = onCollapse,
                                        ),
                                ) {
                                    Text(if (on) "1" else "0", style = TextStyle(fontFamily = GoogleSansFlex, fontSize = 11.sp), color = if (on) colors.onPrimary else colors.onSurfaceVariant)
                                }
                            }
                        }
                        // The group's hex digit, so the board reads straight across to the hex number.
                        Text(
                            nibble.toString(16).uppercase(),
                            style = TextStyle(fontFamily = GoogleSansFlex, fontSize = 9.sp, lineHeight = 9.sp, textAlign = TextAlign.Center),
                            color = if (nibble != 0) colors.primary else colors.outline,
                            modifier = Modifier.fillMaxWidth().height(10.dp),
                        )
                        }
                    }
                }
                Text("${high - count + 1}", style = TextStyle(fontFamily = GoogleSansFlex, fontSize = 10.sp, textAlign = TextAlign.End), color = colors.outline, modifier = Modifier.width(20.dp).padding(bottom = 10.dp))
            }
        }
    }
}

/** The base you type in: one row, like the settings' choices. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BaseSelector(selected: Base, modifier: Modifier = Modifier, onSelect: (Base) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween), modifier = modifier.padding(horizontal = 4.dp)) {
        Base.entries.forEachIndexed { index, base ->
            ToggleButton(
                checked = base == selected,
                onCheckedChange = { if (it) onSelect(base) },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    Base.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = ToggleButtonDefaults.colors(
                    checkedContainerColor = MaterialTheme.colorScheme.primary,
                    checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                contentPadding = PaddingValues(horizontal = 4.dp),
                modifier = Modifier.weight(1f).height(40.dp),
            ) { Text(base.name, maxLines = 1, style = MaterialTheme.typography.labelLarge) }
        }
    }
}

@Composable
internal fun WordPicker(word: WordSize, signed: Boolean, onSigned: (Boolean) -> Unit, onPick: (WordSize) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) {
            Column(horizontalAlignment = Alignment.End) {
                Text(stringResource(Res.string.programmer_bits, word.bits))
                Text(
                    stringResource(if (signed) Res.string.programmer_signed else Res.string.programmer_unsigned),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.Rounded.ArrowDropDown, contentDescription = stringResource(Res.string.programmer_word_size), modifier = Modifier.size(20.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            WordSize.entries.forEach {
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.programmer_bits, it.bits)) },
                    trailingIcon = { if (it == word) Icon(Icons.Rounded.Check, contentDescription = null) },
                    onClick = { open = false; onPick(it) },
                )
            }
            HorizontalDivider()
            // How decimal reads the top bit: FFFF FFFF as −1, or as 4 294 967 295.
            listOf(true, false).forEach { s ->
                DropdownMenuItem(
                    text = { Text(stringResource(if (s) Res.string.programmer_signed else Res.string.programmer_unsigned)) },
                    trailingIcon = { if (s == signed) Icon(Icons.Rounded.Check, contentDescription = null) },
                    onClick = { open = false; if (s != signed) onSigned(s) },
                )
            }
        }
    }
}

internal enum class Tone { Digit, Hex, Function, Operator, Equals, Clear }

internal data class PKey(val key: ProgKey, val tone: Tone, val label: String = key.text, val weight: Float = 1f, val up: ProgKey? = null)

/**
 * Drag the row above the keypad to resize it, as on the calculator: the keys follow the finger, catch
 * for a moment at their default size, and give a little past the limits so the end is felt.
 */
@Composable
internal fun Modifier.keypadDrag(
    height: Dp,
    limits: ClosedRange<Dp>,
    home: Dp,
    onHeight: (Dp) -> Unit,
    onTick: () -> Unit,
    onDone: (Dp) -> Unit,
): Modifier {
    // The gesture outlives recompositions; it reads today's sizes, not the first frame's.
    val currentHeight by rememberUpdatedState(height)
    val currentLimits by rememberUpdatedState(limits)
    val currentHome by rememberUpdatedState(home)
    val currentDone by rememberUpdatedState(onDone)
    return pointerInput(Unit) {
        var start = 0f
        var offset = 0f
        var atHome = false
        var atLimit = false
        var current = 0.dp
        val settle = {
            val range = currentLimits
            val settled = current.coerceIn(range.start, range.endInclusive)
            onHeight(settled)
            settled
        }
        detectVerticalDragGestures(
            onDragStart = {
                start = currentHeight.toPx()
                offset = 0f
                current = currentHeight
                atHome = false
                atLimit = false
            },
            onVerticalDrag = { change, dy ->
                change.consume()
                offset += dy
                val wanted = start - offset
                val min = currentLimits.start.toPx()
                val max = currentLimits.endInclusive.toPx()
                val homePx = currentHome.toPx()
                val nearHome = abs(wanted - homePx) < 3.dp.toPx()
                if (nearHome && !atHome) onTick()
                atHome = nearHome
                val limited = wanted <= min || wanted >= max
                if (limited && !atLimit) onTick()
                atLimit = limited
                val shown = when {
                    nearHome -> homePx
                    wanted < min -> min + (wanted - min) * 0.15f
                    wanted > max -> max + (wanted - max) * 0.15f
                    else -> wanted
                }
                current = shown.toDp()
                onHeight(current)
            },
            onDragEnd = { currentDone(settle()) },
            onDragCancel = { settle() },
        )
    }
}

/**
 * Five columns: the hex digits down the left, the decimal pad in the middle, operators on the
 * right like the calculator's, and the bitwise operators along the top. Digits the base doesn't
 * have step back.
 */
@Composable
internal fun ProgrammerKeypad(base: Base, haptics: Haptics, onKey: (ProgKey) -> Unit, modifier: Modifier, reduceMotion: Boolean) {
    val rows = listOf(
        listOf(PKey(ProgKey.AND, Tone.Function), PKey(ProgKey.OR, Tone.Function), PKey(ProgKey.XOR, Tone.Function), PKey(ProgKey.NOT, Tone.Function), PKey(ProgKey.MOD, Tone.Function)),
        listOf(PKey(ProgKey.A, Tone.Hex), PKey(ProgKey.SHL, Tone.Function, up = ProgKey.ROL), PKey(ProgKey.SHR, Tone.Function, up = ProgKey.ROR), PKey(ProgKey.CLEAR, Tone.Clear, "AC"), PKey(ProgKey.DELETE, Tone.Function)),
        listOf(PKey(ProgKey.B, Tone.Hex), PKey(ProgKey.LPAREN, Tone.Function), PKey(ProgKey.RPAREN, Tone.Function), PKey(ProgKey.NEGATE, Tone.Function), PKey(ProgKey.DIVIDE, Tone.Operator)),
        listOf(PKey(ProgKey.C, Tone.Hex), PKey(ProgKey.D7, Tone.Digit), PKey(ProgKey.D8, Tone.Digit), PKey(ProgKey.D9, Tone.Digit), PKey(ProgKey.TIMES, Tone.Operator)),
        listOf(PKey(ProgKey.D, Tone.Hex), PKey(ProgKey.D4, Tone.Digit), PKey(ProgKey.D5, Tone.Digit), PKey(ProgKey.D6, Tone.Digit), PKey(ProgKey.MINUS, Tone.Operator)),
        listOf(PKey(ProgKey.E, Tone.Hex), PKey(ProgKey.D1, Tone.Digit), PKey(ProgKey.D2, Tone.Digit), PKey(ProgKey.D3, Tone.Digit), PKey(ProgKey.PLUS, Tone.Operator)),
        listOf(PKey(ProgKey.F, Tone.Hex), PKey(ProgKey.D0, Tone.Digit, weight = 2f), PKey(ProgKey.EQUALS, Tone.Equals, weight = 2f)),
    )
    val gap = 6.dp
    // A–F only mean something in hex: elsewhere their column folds away and the pad widens.
    val hex by animateFloatAsState(if (base == Base.HEX) 1f else 0f, if (reduceMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow), label = "hex")
    val rotateLeft = stringResource(Res.string.programmer_rotate_left)
    val rotateRight = stringResource(Res.string.programmer_rotate_right)
    Column(verticalArrangement = Arrangement.spacedBy(gap), modifier = modifier.padding(horizontal = gap * 2, vertical = gap)) {
        rows.forEachIndexed { r, row ->
            // The bitwise row is a little shorter: words, not digits.
            Row(modifier = Modifier.weight(if (r == 0) 0.75f else 1f)) {
                row.forEachIndexed cell@ { index, spec ->
                    if (spec.tone == Tone.Hex && hex < 0.001f) return@cell
                    // Stable identity keeps digits from inheriting a fading hex key's state.
                    key(spec.key) {
                        if (index > 0) {
                            val gapScale = if (index == 1 && row.first().tone == Tone.Hex) hex.coerceIn(0f, 1f) else 1f
                            Spacer(Modifier.width(gap * gapScale))
                        }
                        val digit = spec.key.digit
                        val enabled = digit == null || digit < base.radix
                        val shown = if (spec.tone == Tone.Hex) spec.copy(weight = spec.weight * hex) else spec
                        // Shifts flick up to rotate: ROL on <<, ROR on >>.
                        val up = spec.up?.let { key -> Hint(key.text, if (key == ProgKey.ROL) rotateLeft else rotateRight) { onKey(key) } }
                        ProgKeyCell(shown, enabled, haptics, onKey, up, if (spec.tone == Tone.Hex) hex else 1f)
                    }
                }
            }
        }
    }
}

@Composable
internal fun RowScope.ProgKeyCell(spec: PKey, enabled: Boolean, haptics: Haptics, onKey: (ProgKey) -> Unit, up: Hint? = null, fade: Float = 1f) {
    val colors = MaterialTheme.colorScheme
    val container = when (spec.tone) {
        Tone.Digit -> colors.surfaceContainerHigh
        Tone.Hex -> colors.surfaceContainer
        Tone.Operator -> colors.secondaryContainer
        Tone.Equals -> colors.primary
        Tone.Function, Tone.Clear -> colors.surfaceContainerHighest
    }
    val content = when (spec.tone) {
        Tone.Digit, Tone.Hex -> colors.onSurface
        Tone.Operator -> colors.onSecondaryContainer
        Tone.Equals -> colors.onPrimary
        Tone.Clear -> colors.tertiary
        Tone.Function -> colors.onSurfaceVariant
    }
    val alpha by animateFloatAsState(if (enabled) 1f else 0.3f, label = "enabled")
    // Words (AND, mod, AC) are set smaller than digits and symbols.
    val words = spec.label.count { it.isLetter() } >= 2
    KeyCell(
        container = container,
        content = content,
        description = spec.label,
        haptics = haptics,
        onClick = { if (enabled) onKey(spec.key) },
        onLongClick = if (spec.key == ProgKey.DELETE) ({ haptics.heavy(); onKey(ProgKey.CLEAR) }) else null,
        up = up,
        hints = FlickHints.LABELS,
        modifier = Modifier.weight(spec.weight).fillMaxHeight()
            .then(if (spec.tone == Tone.Hex) Modifier.clipToBounds() else Modifier)
            .graphicsLayer { this.alpha = alpha * fade },
    ) {
        if (spec.key == ProgKey.DELETE) {
            Icon(Icons.AutoMirrored.Outlined.Backspace, contentDescription = null, tint = content, modifier = Modifier.size(24.dp))
        } else {
            Text(
                spec.label,
                style = TextStyle(fontFamily = GoogleSansFlex, fontSize = if (words) 16.sp else 26.sp, fontWeight = if (words) FontWeight.Medium else FontWeight.Normal),
                color = content,
            )
        }
    }
}

/** What a key on a hardware keyboard means here, or null when it means nothing. */
internal fun keyboardKey(event: KeyEvent): ProgKey? {
    when (event.key) {
        Key.Enter, Key.NumPadEnter -> return ProgKey.EQUALS
        Key.Backspace -> return ProgKey.DELETE
        Key.Escape, Key.Delete -> return ProgKey.CLEAR
        // By key as well as by character, for keyboards and browsers that don't send the character.
        Key.NumPadAdd -> return ProgKey.PLUS
        Key.NumPadSubtract -> return ProgKey.MINUS
        Key.NumPadMultiply -> return ProgKey.TIMES
        Key.NumPadDivide -> return ProgKey.DIVIDE
        Key.Equals -> return if (event.isShiftPressed) ProgKey.PLUS else ProgKey.EQUALS
        Key.Minus -> return ProgKey.MINUS
        Key.Slash -> return ProgKey.DIVIDE
        Key.Eight -> if (event.isShiftPressed) return ProgKey.TIMES
        Key.Nine -> if (event.isShiftPressed) return ProgKey.LPAREN
        Key.Zero -> if (event.isShiftPressed) return ProgKey.RPAREN
        Key.Five -> if (event.isShiftPressed) return ProgKey.MOD
    }
    val c = event.utf16CodePoint.takeIf { it > 0 }?.toChar() ?: return null
    c.digitToIntOrNull(16)?.let { d -> return ProgKey.entries.first { it.digit == d } }
    return when (c) {
        '+' -> ProgKey.PLUS
        '-' -> ProgKey.MINUS
        '*' -> ProgKey.TIMES
        '/' -> ProgKey.DIVIDE
        '%' -> ProgKey.MOD
        '(' -> ProgKey.LPAREN
        ')' -> ProgKey.RPAREN
        '&' -> ProgKey.AND
        '|' -> ProgKey.OR
        '^' -> ProgKey.XOR
        '~' -> ProgKey.NOT
        '<' -> ProgKey.SHL
        '>' -> ProgKey.SHR
        '=' -> ProgKey.EQUALS
        else -> null
    }
}
