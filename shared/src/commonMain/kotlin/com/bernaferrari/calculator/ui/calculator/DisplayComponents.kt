package com.bernaferrari.calculator.ui.calculator

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bernaferrari.calculator.domain.math.CalcError
import com.bernaferrari.calculator.domain.model.AngleUnit
import com.bernaferrari.calculator.ui.theme.GoogleSansFlex
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import com.bernaferrari.calculator.resources.*

internal val LocalOpenMemory = staticCompositionLocalOf<() -> Unit> { {} }

@Composable
internal fun MemoryChip(memory: String?, formatter: DisplayFormatter, onRecall: () -> Unit) {
    val onOpen = LocalOpenMemory.current
    AnimatedVisibility(memory != null, enter = if (LocalReduceMotion.current) fadeIn() else scaleIn(spring(dampingRatio = 0.5f)) + fadeIn(), exit = if (LocalReduceMotion.current) fadeOut() else scaleOut() + fadeOut()) {
        val shown = memory ?: return@AnimatedVisibility
        val description = stringResource(Res.string.memory_recall_description)
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(end = 8.dp)
                .widthIn(max = 160.dp)
                .clip(RoundedCornerShape(50))
                .combinedClickable(onClick = onRecall, onLongClick = onOpen)
                .semantics { contentDescription = description },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text("M", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(6.dp))
                Text(formatter.number(shown), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * Reverse Polish: the stack, X big at the bottom like any result and Y, Z, T stacked above it,
 * smaller, with their names. X shows the number as it's typed, cursor and all.
 */
@Composable
internal fun RpnEntry(
    state: CalculatorUiState,
    formatter: DisplayFormatter,
    maxFontSize: TextUnit,
    onRecallMemory: () -> Unit,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.End,
        modifier = modifier
            .fillMaxWidth()
            // Grow the stack upward while X stays next to the keypad.
            .animateContentSize(com.bernaferrari.calculator.ui.motionSpec(spring()), alignment = Alignment.BottomEnd)
            .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 12.dp),
    ) {
        val above = state.stack.drop(1).take(3)
        above.indices.reversed().forEach { i ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(36.dp).copyOnHold { onCopy(above[i]) }) {
                Text("yzt"[i].toString(), style = MaterialTheme.typography.titleMedium, color = colors.outline)
                FitText(
                    formatter.number(above[i]),
                    style = TextStyle(fontFamily = GoogleSansFlex, fontWeight = FontWeight.Normal, color = colors.onSurfaceVariant, textAlign = TextAlign.End),
                    maxSize = 28.sp,
                    minSize = 14.sp,
                    modifier = Modifier.weight(1f).padding(start = 16.dp),
                )
            }
        }
        val x = state.stack.firstOrNull()
        if (x == null) {
            Text("0", style = entryStyle(maxFontSize, GoogleSansFlex), color = colors.onSurfaceVariant.copy(alpha = 0.45f), modifier = Modifier.fillMaxWidth())
        } else {
            val formatted = remember(x, formatter) { formatter.format(x, 0, null, breakable = true) }
            ExpressionText(
                text = formatted.text,
                cursor = if (state.entering) formatted.text.length else null,
                maxFontSize = maxFontSize,
                color = colors.onSurface,
                onTap = {},
                selection = null,
                onSelect = {},
                onAnchor = {},
                onCopy = { onCopy(x) },
            )
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            MemoryChip(state.memory, formatter, onRecallMemory)
            val error = state.error
            if (error != null) Text(
                stringResource(error.message()),
                style = MaterialTheme.typography.titleLarge,
                color = colors.error,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
internal fun AngleChip(unit: AngleUnit, onToggle: () -> Unit) {
    val description = stringResource(Res.string.angle_toggle_description)
    Surface(
        onClick = onToggle,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.semantics { contentDescription = description },
    ) {
        val reduceMotion = LocalReduceMotion.current
        AnimatedContent(unit, transitionSpec = { if (reduceMotion) fadeIn() togetherWith fadeOut() else (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut()) }, label = "angle") {
            Text(
                stringResource(if (it == AngleUnit.DEGREES) Res.string.angle_degrees else Res.string.angle_radians),
                style = MaterialTheme.typography.labelLarge,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

internal fun CalcError.message(): StringResource = when (this) {
    CalcError.DIVIDE_BY_ZERO -> Res.string.error_divide_by_zero
    CalcError.DOMAIN -> Res.string.error_domain
    CalcError.SYNTAX -> Res.string.error_syntax
    CalcError.OVERFLOW -> Res.string.error_overflow
    CalcError.TIME_LIMIT -> Res.string.error_time_limit
    CalcError.PRECISION_LIMIT -> Res.string.error_precision_limit
}
