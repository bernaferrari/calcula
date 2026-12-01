package com.bernaferrari.calculator.ui.graph

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bernaferrari.calculator.AppGraph
import com.bernaferrari.calculator.data.GraphDocument
import com.bernaferrari.calculator.data.GraphStore
import com.bernaferrari.calculator.data.SavedGraph
import kotlin.time.Clock
import com.bernaferrari.calculator.data.StoredParameter
import com.bernaferrari.calculator.domain.input.CalcState
import com.bernaferrari.calculator.domain.input.Calculator
import com.bernaferrari.calculator.domain.input.Editor
import com.bernaferrari.calculator.domain.input.ExpressionEditor
import com.bernaferrari.calculator.domain.input.Key
import com.bernaferrari.calculator.domain.library.Constant
import com.bernaferrari.calculator.domain.math.Curve
import com.bernaferrari.calculator.domain.math.UserFunction
import com.bernaferrari.calculator.domain.repository.PreferencesRepository
import com.bernaferrari.calculator.domain.model.AngleUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.round

/** One function being graphed: its text and where the cursor is. */
data class GraphFunction(val editor: Editor) {
    val text: String get() = editor.text
    /** Typed as an equation, so the row shows it whole instead of after `y =`. */
    val isEquation: Boolean get() = '=' in text || 'y' in text
}

/** The visible window: its centre in graph units and how many units fit across. */
data class Viewport(val centerX: Double = 0.0, val centerY: Double = 0.0, val span: Double = DEFAULT_SPAN) {
    companion object {
        const val DEFAULT_SPAN = 4 * kotlin.math.PI
    }
}

/** A slider: its value and the range it moves over. */
data class Parameter(val value: Double = 1.0, val min: Double = -10.0, val max: Double = 10.0)

data class GraphState(
    val functions: List<GraphFunction> = listOf(GraphFunction(Editor("sin(x)"))),
    val active: Int = 0,
    val viewport: Viewport = Viewport(),
    /** Every slider ever made, so a letter deleted and typed again comes back where it was. */
    val parameters: Map<Char, Parameter> = emptyMap(),
    internal val compiled: CompiledGraph = CompiledGraph.EMPTY,
    /** The person's own functions, part of the language the curves are read in. */
    val userFunctions: List<UserFunction> = emptyList(),
) {
    val activeFunction: GraphFunction get() = functions[active.coerceIn(0, functions.lastIndex)]
    val canAdd: Boolean get() = functions.size < MAX_FUNCTIONS && functions.none { it.text.isBlank() }
    val canPickExample: Boolean get() = canAdd || functions.any { it.text.isBlank() }

    // Compiled once per logical state, lazily, so copies sharing inputs share the work.
    private val resolved: CompiledGraph by lazy(LazyThreadSafetyMode.PUBLICATION) {
        compiled.takeIf { it.matches(functions, parameters, userFunctions) }
            ?: CompiledGraph.compile(functions, parameters, userFunctions)
    }

    /** The parameters the functions use right now, each with a slider. */
    val used: List<Char> get() = resolved.used

    /** The letter the keypad hands out next, or null once all four are in use. */
    val nextParameter: Char? get() = PARAMETERS.firstOrNull { it !in used }

    fun parameter(name: Char): Parameter = parameters[name] ?: Parameter()

    /** Each function compiled with the sliders' current values; null while blank or incomplete. */
    val curves: List<Curve?> get() = resolved.curves

    /** A copy whose compiled curves are settled, for keeping and handing to other threads. */
    internal fun withCompiled(): GraphState =
        if (compiled.matches(functions, parameters, userFunctions)) this
        else copy(compiled = CompiledGraph.compile(functions, parameters, userFunctions))

    // The compilation is a cache of what the rest already decides: equality is logical state.
    override fun equals(other: Any?): Boolean = other is GraphState &&
        functions == other.functions && active == other.active && viewport == other.viewport &&
        parameters == other.parameters && userFunctions == other.userFunctions

    override fun hashCode(): Int {
        var result = functions.hashCode()
        result = 31 * result + active
        result = 31 * result + viewport.hashCode()
        result = 31 * result + parameters.hashCode()
        result = 31 * result + userFunctions.hashCode()
        return result
    }

    /** Mid-equation (`x² + y²` with no `=` yet, or nothing after it): unfinished rather than wrong. */
    fun pending(index: Int): Boolean {
        val text = functions[index].text
        return curves[index] == null && (('y' in text && '=' !in text) || text.split('=').any { it.isBlank() })
    }
}

/** The curves of one graph, compiled once and immutable: safe to share between snapshots. */
class CompiledGraph internal constructor(
    private val texts: List<String>,
    private val parameters: Map<Char, Parameter>,
    private val userFunctions: List<UserFunction>,
    /** The slider parameters in use, in alphabetical order. */
    val used: List<Char>,
    /** Each function compiled with the sliders' current values; null while blank or incomplete. */
    val curves: List<Curve?>,
) {
    internal fun matches(functions: List<GraphFunction>, parameters: Map<Char, Parameter>, userFunctions: List<UserFunction>): Boolean =
        functions.map { it.text } == texts && parameters == this.parameters && userFunctions == this.userFunctions

    companion object {
        val EMPTY = CompiledGraph(emptyList(), emptyMap(), emptyList(), emptyList(), emptyList())

        fun compile(functions: List<GraphFunction>, parameters: Map<Char, Parameter>, userFunctions: List<UserFunction> = emptyList()): CompiledGraph {
            val texts = functions.map { it.text }
            val used = texts.flatMap { Curve.parameters(it, userFunctions) }.distinct().sorted()
            val values = used.associateWith { parameters[it]?.value ?: 1.0 }
            val curves = texts.map { if (it.isBlank()) null else Curve.compile(it, AngleUnit.RADIANS, values, userFunctions) }
            return CompiledGraph(texts, parameters, userFunctions, used, curves)
        }
    }
}

/** How many unpinned graphs recent keeps; pinned ones don't count. */
const val RECENT_LIMIT = 30

/** One per curve color; past six the plot turns to spaghetti. */
const val MAX_FUNCTIONS = 6
const val PARAMETERS = "abcd"

/**
 * Up to three functions of x or equations in x and y, typed with the calculator's own keys,
 * over a window you pan and pinch, with a slider for every parameter. Graphs work in radians,
 * as graphs everywhere do. Everything is kept between launches.
 */
@OptIn(FlowPreview::class)
class GraphViewModel(
    private val store: GraphStore,
    private val preferences: PreferencesRepository? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val persistenceScope: CoroutineScope = AppGraph.persistenceScope,
) : ViewModel() {
    private val _state = MutableStateFlow((store.load()?.toState() ?: GraphState()).withCompiled())
    val state: StateFlow<GraphState> = _state

    private val _recent = MutableStateFlow(store.loadRecent())

    /** Every graph made here, newest first, the current one included once you move on from it. */
    val recent: StateFlow<List<SavedGraph>> = _recent

    /** The recent graphs worth showing: everything but the one on screen now. */
    fun visibleRecent(): List<SavedGraph> = visibleRecent(_recent.value, _state.value)

    // Disk writes are serialized and off the main thread; test dispatchers keep them synchronous.
    private val persistMutex = Mutex()

    private suspend fun saveDocument(document: GraphDocument) = persistMutex.withLock {
        withContext(ioDispatcher) { store.save(document) }
    }

    private fun persist(block: suspend () -> Unit) =
        persistenceScope.launch(start = CoroutineStart.UNDISPATCHED) { block() }

    init {
        // Pans and slider drags change the state every frame; the disk only needs where they stop.
        _state.drop(1).debounce(400).onEach { saveDocument(it.toDocument()) }.launchIn(viewModelScope)
        if (preferences != null) {
            viewModelScope.launch {
                preferences.getUserPreferences().map { it.functions }.distinctUntilChanged().collect { fns ->
                    _state.update { it.copy(userFunctions = fns).withCompiled() }
                }
            }
        }
    }

    public override fun onCleared() {
        val document = _state.value.toDocument()
        persist { saveDocument(document) }
        keep(_state.value)
    }

    /** Puts the current graph in recent and starts a blank one. */
    fun onNewGraph() {
        keep(_state.value)
        _state.value = GraphState(functions = listOf(GraphFunction(Editor())), userFunctions = _state.value.userFunctions).withCompiled()
    }

    /** Brings a recent graph back; the one on screen goes to recent first, so nothing is lost. */
    fun onRestore(id: Long) {
        val saved = _recent.value.firstOrNull { it.id == id } ?: return
        keep(_state.value)
        _state.value = saved.document.toState(userFunctions = _state.value.userFunctions).withCompiled()
        keep(_state.value)
    }

    fun onTogglePin(id: Long) = editRecent { list -> list.map { if (it.id == id) it.copy(pinned = !it.pinned) else it } }

    fun onDelete(id: Long) = editRecent { list -> list.filterNot { it.id == id } }

    /**
     * Files [graph] in recent: the same functions update their entry (keeping its pin) instead of
     * adding another. Empty graphs aren't kept.
     */
    private fun keep(graph: GraphState) {
        val key = graph.key()
        if (key.isEmpty()) return
        val now = Clock.System.now().toEpochMilliseconds()
        editRecent { list ->
            val existing = list.firstOrNull { it.key() == key }
            val entry = existing?.copy(document = graph.toDocument(), savedAt = now)
                ?: SavedGraph(id = (list.maxOfOrNull { it.id } ?: 0L) + 1, document = graph.toDocument(), savedAt = now)
            listOf(entry) + list.filterNot { it.id == entry.id }
        }
    }

    private fun editRecent(change: (List<SavedGraph>) -> List<SavedGraph>) {
        // Newest first; pinned graphs never roll off, the rest keep the latest [RECENT_LIMIT].
        val changed = change(_recent.value).sortedByDescending { it.savedAt }
        val unpinned = changed.filterNot { it.pinned }.take(RECENT_LIMIT).map { it.id }.toSet()
        _recent.value = changed.filter { it.pinned || it.id in unpinned }
        val graphs = _recent.value
        persist {
            persistMutex.withLock { withContext(ioDispatcher) { store.saveRecent(graphs) } }
        }
    }

    fun onKey(key: Key) {
        when (key) {
            // On the graph `=` is part of the language: y = …, x² + y² = 9.
            Key.EQUALS -> onKey(Key.EQUATION)
            Key.CLEAR -> editActive { _, _ -> Editor() }
            else -> editActive { editor, fns ->
                Calculator.press(CalcState(editor = editor, angleUnit = AngleUnit.RADIANS, functions = fns), key).first.editor
            }
        }
    }

    /** Drops a function call from the library at the cursor. */
    fun onInsertText(text: String) = editActive { editor, fns ->
        Calculator.insertText(CalcState(editor = editor, angleUnit = AngleUnit.RADIANS, functions = fns), text).editor
    }

    fun onInsertConstant(constant: Constant) = editActive { editor, fns ->
        val factor = when (constant.id) {
            "pi", "e", "sqrt2" -> constant.symbol
            else -> constant.value
        }
        ExpressionEditor.insertFactor(editor, factor, fns)
    }

    /** Types a parameter's letter where the cursor is, e.g. from its slider. */
    fun onInsertParameter(name: Char) = editActive { editor, _ -> ExpressionEditor.insertRaw(editor, name.toString()) }

    fun onCursorMoved(position: Int) = editActive { editor, fns -> ExpressionEditor.moveCursor(editor, position, fns) }

    fun onActivate(index: Int) = _state.update { it.copy(active = index.coerceIn(0, it.functions.lastIndex)) }

    fun onAdd() = _state.update {
        if (!it.canAdd) it else it.copy(functions = it.functions + GraphFunction(Editor()), active = it.functions.size).withCompiled()
    }

    fun onRemove(index: Int) {
        // Removing the last function ends this graph: keep it in recent first.
        if (_state.value.functions.size <= 1) keep(_state.value)
        removeAt(index)
    }

    private fun removeAt(index: Int) = _state.update {
        if (it.functions.size <= 1) {
            it.copy(functions = listOf(GraphFunction(Editor())), active = 0).withCompiled()
        } else {
            val functions = it.functions.filterIndexed { i, _ -> i != index }
            it.copy(functions = functions, active = (if (index < it.active) it.active - 1 else it.active).coerceIn(0, functions.lastIndex)).withCompiled()
        }
    }

    /** Fill a blank row or add a curve alongside the current graph. */
    fun onExample(text: String) = _state.update { state ->
        val example = GraphFunction(Editor(text))
        val blank = if (state.activeFunction.text.isBlank()) state.active
            else state.functions.indexOfFirst { it.text.isBlank() }
        when {
            blank >= 0 -> state.copy(
                functions = state.functions.mapIndexed { index, function -> if (index == blank) example else function },
                active = blank,
            )
            state.canAdd -> state.copy(functions = state.functions + example, active = state.functions.size)
            else -> state
        }.withCompiled()
    }

    fun onViewport(viewport: Viewport) {
        if (!viewport.centerX.isFinite() || !viewport.centerY.isFinite() || !viewport.span.isFinite() || viewport.span <= 0) return
        _state.update { it.copy(viewport = viewport) }
    }

    fun onResetView() = onViewport(Viewport())

    /**
     * Moves a slider. A finger's values snap to a step that suits the range, so they read cleanly;
     * playback glides between steps.
     */
    fun onParameter(name: Char, value: Double, snapped: Boolean = true) = _state.update { s ->
        if (!value.isFinite()) return@update s
        val p = s.parameter(name)
        s.copy(parameters = s.parameters + (name to p.copy(value = if (snapped) snap(value, p) else value.coerceIn(p.min, p.max)))).withCompiled()
    }

    /** Changes a slider's range; the value stays inside it. */
    fun onRange(name: Char, min: Double, max: Double) = _state.update { s ->
        if (!(min < max) || !min.isFinite() || !max.isFinite()) return@update s
        val p = Parameter(s.parameter(name).value, min, max)
        s.copy(parameters = s.parameters + (name to p.copy(value = snap(p.value, p)))).withCompiled()
    }

    private fun editActive(change: (Editor, List<UserFunction>) -> Editor) = _state.update { s ->
        s.copy(functions = s.functions.mapIndexed { i, f -> if (i == s.active) GraphFunction(change(f.editor, s.userFunctions)) else f }).withCompiled()
    }

    companion object {
        /** About a hundred steps across the range, rounded to 1, 2 or 5 times a power of ten. */
        fun stepFor(p: Parameter): Double {
            val rough = max(p.max - p.min, 1e-9) / 100
            val magnitude = 10.0.pow(floor(log10(rough)))
            val n = rough / magnitude
            return magnitude * when {
                n < 1.5 -> 1.0
                n < 3.5 -> 2.0
                n < 7.5 -> 5.0
                else -> 10.0
            }
        }

        fun snap(value: Double, p: Parameter): Double {
            val step = stepFor(p)
            val snapped = (round(value / step) * step).coerceIn(p.min, p.max)
            return if (0.0 in p.min..p.max && abs(snapped) < step / 2) 0.0 else snapped
        }
    }
}

/** [recent] without the graph on screen, which would only repeat what's already there. */
fun visibleRecent(recent: List<SavedGraph>, current: GraphState): List<SavedGraph> = recent.filter { it.key() != current.key() }

/** What makes two graphs the same graph: their non-blank functions, in order. */
private fun GraphState.key(): List<String> = functions.map { it.text }.filter { it.isNotBlank() }

private fun SavedGraph.key(): List<String> = document.functions.filter { it.isNotBlank() }

private fun GraphState.toDocument() = GraphDocument(
    functions = functions.map { it.text },
    active = active,
    centerX = viewport.centerX,
    centerY = viewport.centerY,
    span = viewport.span,
    parameters = parameters.map { (k, v) -> k.toString() to StoredParameter(v.value, v.min, v.max) }.toMap(),
)

internal fun GraphDocument.toState(userFunctions: List<UserFunction> = emptyList()): GraphState {
    val functions = functions.take(MAX_FUNCTIONS).map { GraphFunction(Editor(it)) }.ifEmpty { listOf(GraphFunction(Editor())) }
    return GraphState(
        functions = functions,
        active = active.coerceIn(0, functions.lastIndex),
        viewport = if (span > 0 && span.isFinite() && centerX.isFinite() && centerY.isFinite()) Viewport(centerX, centerY, span) else Viewport(),
        parameters = parameters.mapNotNull { (k, v) ->
            k.singleOrNull()?.takeIf { it in PARAMETERS }?.takeIf { v.value.isFinite() && v.min.isFinite() && v.max.isFinite() && v.min < v.max }?.let { it to Parameter(v.value.coerceIn(v.min, v.max), v.min, v.max) }
        }.toMap(),
        userFunctions = userFunctions,
    )
}
