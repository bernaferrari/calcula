package com.bernaferrari.calculator.ui.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bernaferrari.calculator.domain.input.CalcState
import com.bernaferrari.calculator.domain.input.Calculator
import com.bernaferrari.calculator.domain.input.Editor
import com.bernaferrari.calculator.domain.input.ExpressionEditor
import com.bernaferrari.calculator.domain.input.Key
import com.bernaferrari.calculator.domain.math.CalcEngine
import com.bernaferrari.calculator.domain.math.NumberFormatter
import com.bernaferrari.calculator.domain.math.UserFunction
import com.bernaferrari.calculator.domain.math.UserFunctions
import com.bernaferrari.calculator.domain.model.AngleUnit
import com.bernaferrari.calculator.domain.model.FlickHints
import com.bernaferrari.calculator.ui.calculator.DisplayFormatter
import com.bernaferrari.calculator.ui.calculator.FunctionLayer
import com.bernaferrari.calculator.ui.calculator.Haptics
import com.bernaferrari.calculator.ui.calculator.LocalReduceMotion
import com.bernaferrari.calculator.ui.calculator.LayerSwitch
import com.bernaferrari.calculator.ui.calculator.MainKeypad
import com.bernaferrari.calculator.ui.theme.GoogleSansFlex
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import com.bernaferrari.calculator.resources.*

/**
 * A name and a body in x, with a live try-out (`tip(10) = 1.8`) so a typo shows before saving.
 * The name is letters, so it gets the system keyboard; the body is math, so it gets ours, with
 * the `%` key turned into x and every function a flick away, just like the calculator.
 */
@Composable
internal fun FunctionEditor(
    functions: List<UserFunction>,
    formatter: DisplayFormatter,
    haptics: Haptics,
    hints: FlickHints,
    onSave: (UserFunction) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var name by remember { mutableStateOf("") }
    var body by remember { mutableStateOf(Editor()) }
    var naming by remember { mutableStateOf(true) }
    var layer by remember { mutableStateOf(FunctionLayer.Off) }
    val focus = LocalFocusManager.current
    val nameFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { nameFocus.requestFocus() }
    val text = body.text
    val validName = UserFunctions.isValidName(name, taken = functions.map { it.name })
    val shownName = name.ifEmpty { "f" }
    val draft = UserFunction(shownName, text)
    // Parsing the draft on every cursor blink is wasted work; it only changes with the text itself.
    val trial = remember(shownName, text, functions) {
        if (text.isEmpty()) null else runCatching {
            CalcEngine.evaluateOrNull(UserFunctions.expand("$shownName(10)", functions + draft), functions = functions)
        }.getOrNull()
    }
    val validBody = remember(shownName, text, functions) {
        text.isNotBlank() && runCatching { com.bernaferrari.calculator.domain.math.Plot.compile(UserFunctions.expand("$shownName(x)", functions + draft), functions = functions) != null }.getOrDefault(false)
    }
    val scheme = MaterialTheme.colorScheme
    val editBody = {
        naming = false
        focus.clearFocus()
    }
    Column(modifier) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = scheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.lowercase().filter { c -> c in 'a'..'z' }.take(8) },
                        singleLine = true,
                        label = { Text(stringResource(Res.string.function_name)) },
                        isError = name.isNotEmpty() && !validName,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            keyboardType = KeyboardType.Ascii,
                            autoCorrectEnabled = false,
                            imeAction = ImeAction.Next,
                        ),
                        keyboardActions = KeyboardActions(onNext = { editBody() }),
                        modifier = Modifier
                            .weight(0.42f)
                            .focusRequester(nameFocus)
                            .onFocusChanged { if (it.isFocused) naming = true },
                    )
                    Text("(x) =", style = TextStyle(fontFamily = GoogleSansFlex, fontSize = 20.sp), modifier = Modifier.padding(horizontal = 8.dp))
                    BodyField(body, formatter, active = !naming, onTap = { raw ->
                        editBody()
                        if (raw != null) body = ExpressionEditor.moveCursor(body, raw, functions)
                    }, modifier = Modifier.weight(0.58f))
                }
                Text(
                    when {
                        name.isNotEmpty() && !validName -> stringResource(Res.string.function_name_rule)
                        trial != null -> "$shownName(10) = " + formatter.number(NumberFormatter.format(trial))
                        else -> " "
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (name.isNotEmpty() && !validName) scheme.error else scheme.onSurfaceVariant,
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (!naming) LayerSwitch(layer) { next -> haptics.tap(); layer = next }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onCancel) { Text(stringResource(Res.string.function_cancel)) }
                    TextButton(onClick = { onSave(UserFunction(name, text)) }, enabled = validName && validBody) {
                        Text(stringResource(Res.string.function_save))
                    }
                }
            }
        }
        // While the name has the system keyboard, ours steps aside.
        AnimatedVisibility(!naming,
            enter = if (LocalReduceMotion.current) fadeIn() else fadeIn() + expandVertically(),
            exit = if (LocalReduceMotion.current) fadeOut() else fadeOut() + shrinkVertically(),
            modifier = Modifier.weight(1f),
        ) {
            val press: (Key) -> Unit = { key ->
                when (key) {
                    Key.CLEAR -> body = Editor()
                    // `=` finishes the function, like Save.
                    Key.EQUALS -> if (validName && validBody) onSave(UserFunction(name, text)) else haptics.reject()
                    else -> body = Calculator.press(CalcState(editor = body, angleUnit = AngleUnit.RADIANS, functions = functions), key).first.editor
                }
            }
            MainKeypad(
                decimal = formatter.decimal,
                haptics = haptics,
                functionLayer = layer != FunctionLayer.Off,
                onKey = press,
                onFunctionKey = { key ->
                    press(key)
                    if (layer == FunctionLayer.Once) layer = FunctionLayer.Off
                },
                onClearAll = { body = Editor() },
                hints = hints,
                variable = true,
                inert = setOf(Key.UNDO, Key.REDO, Key.VARIABLE_Y),
                onInsertText = {
                    body = ExpressionEditor.insertRaw(body, it)
                    if (layer == FunctionLayer.Once) layer = FunctionLayer.Off
                },
                bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                modifier = Modifier.fillMaxSize().padding(top = 12.dp),
            )
        }
    }
}

/** The body as the calculator shows math, with a cursor, in a box that reads like a text field. */
@Composable
internal fun BodyField(editor: Editor, formatter: DisplayFormatter, active: Boolean, onTap: (Int?) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val plain = remember(editor.text, formatter) { formatter.format(editor.text, 0, null) }
    val caret = if (editor.text.isEmpty()) 0 else plain.rawToDisplay[editor.cursor.coerceIn(0, editor.text.length)]
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val currentPlain by rememberUpdatedState(plain)
    // pointerInput(Unit) below never restarts, so the tap must reach today's callback, not the
    // first composition's — that one still held the empty body, and a tap wiped everything typed.
    val currentOnTap by rememberUpdatedState(onTap)
    val blink = remember { Animatable(1f) }
    LaunchedEffect(active, editor.text, caret) {
        blink.snapTo(1f)
        while (active) {
            delay(550)
            blink.animateTo(0f, tween(150))
            delay(350)
            blink.animateTo(1f, tween(150))
        }
    }
    val border by animateColorAsState(if (active) scheme.primary else scheme.outline, label = "border")
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .padding(top = 8.dp)
            .height(56.dp)
            .clip(RoundedCornerShape(4.dp))
            .border(if (active) 2.dp else 1.dp, border, RoundedCornerShape(4.dp))
            .pointerInput(Unit) {
                detectTapGestures { position ->
                    val l = layout
                    val map = currentPlain.displayToRaw
                    if (l == null || map.isEmpty()) return@detectTapGestures currentOnTap(null)
                    // The text starts 16dp in; taps past its end land at the end.
                    val offset = l.getOffsetForPosition(position.copy(x = position.x - 16.dp.toPx()))
                    currentOnTap(map[offset.coerceIn(0, map.lastIndex)])
                }
            }
            .padding(horizontal = 16.dp),
    ) {
        Text(
            if (editor.text.isEmpty()) AnnotatedString("x×0.18")
            else formatter.format(editor.text, 0, DisplayFormatter.Colors(scheme.primary, scheme.onSurfaceVariant, scheme.outline)).text,
            style = TextStyle(fontFamily = GoogleSansFlex, fontSize = 20.sp),
            color = if (editor.text.isEmpty()) scheme.outline else scheme.onSurface,
            maxLines = 1,
            onTextLayout = { layout = it },
            modifier = Modifier.drawWithContent {
                drawContent()
                val l = layout ?: return@drawWithContent
                if (!active) return@drawWithContent
                val rect = l.getCursorRect(caret.coerceIn(0, l.layoutInput.text.length))
                val w = 2.dp.toPx()
                drawRect(
                    scheme.primary.copy(alpha = blink.value),
                    topLeft = Offset(rect.left - w / 2, rect.top + rect.height * 0.12f),
                    size = Size(w, rect.height * 0.76f),
                )
            },
        )
    }
}
