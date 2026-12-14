package com.bernaferrari.calculator.ui.calculator

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/** Fit during measurement so the first frame has the final height and baseline. */
@Composable
fun FitText(text: String, style: TextStyle, maxSize: TextUnit, minSize: TextUnit, modifier: Modifier = Modifier, wrapAtMinimum: Boolean = false) {
    BasicText(
        text = text,
        style = style,
        modifier = modifier,
        maxLines = if (wrapAtMinimum) Int.MAX_VALUE else 1,
        softWrap = wrapAtMinimum,
        autoSize = if (wrapAtMinimum) PreferSingleLine(minSize, maxSize)
        else TextAutoSize.StepBased(minFontSize = minSize, maxFontSize = maxSize, stepSize = 1.sp),
    )
}

// StepBased accepts multiple lines when wrapping is enabled. Keep one line until
// even the smallest readable size needs to wrap.
private data class PreferSingleLine(val minSize: TextUnit, val maxSize: TextUnit) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        var low = minSize.value.toInt()
        var high = maxSize.value.toInt()
        while (low < high) {
            val mid = (low + high + 1) / 2
            val layout = performLayout(constraints, text, mid.sp)
            if (layout.lineCount == 1 && !layout.hasVisualOverflow) low = mid else high = mid - 1
        }
        return low.sp
    }
}
