package com.bernaferrari.calculator

import androidx.lifecycle.ViewModelStore
import com.bernaferrari.calculator.data.*
import com.bernaferrari.calculator.domain.input.*
import com.bernaferrari.calculator.domain.math.*
import com.bernaferrari.calculator.domain.model.*
import com.bernaferrari.calculator.ui.graph.GraphViewModel
import com.bernaferrari.calculator.ui.graph.Parameter
import com.bernaferrari.calculator.ui.graph.Viewport
import com.bernaferrari.calculator.ui.graph.label
import com.bernaferrari.calculator.ui.graph.toState
import kotlin.test.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class GraphEditingRegressionTest {
    private val models = ViewModelStore()
    @BeforeTest fun setup() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @AfterTest fun cleanup() = runTest { models.clearAndAwait(); Dispatchers.resetMain() }

    private fun graphVm(functions: List<UserFunction>, initial: String = ""): GraphViewModel {
        val store = object : GraphStore {
            override fun load() = if (initial.isEmpty()) null else GraphDocument(functions = listOf(initial), active = 0)
            override fun save(document: GraphDocument) {}
        }
        val prefs = StoredPreferencesRepository(MemoryStringStore(), UnconfinedTestDispatcher())
        runBlocking { prefs.update { it.copy(functions = functions) } }
        val vm = GraphViewModel(store, prefs, ioDispatcher = UnconfinedTestDispatcher(), persistenceScope = CoroutineScope(UnconfinedTestDispatcher()))
        models.put("graph-${System.nanoTime()}", vm)
        return vm
    }

    @Test fun graphDeleteRemovesWholeCustomFunctionCall() = runTest {
        val vm = graphVm(listOf(UserFunction("tip", "x×0.18")), "tip(")
        vm.state.first { it.userFunctions.isNotEmpty() }
        // Deleting right after `tip(` must eat the whole call, not just one letter.
        vm.onKey(Key.DELETE)
        assertEquals("", vm.state.value.activeFunction.text)
    }

    @Test fun graphCursorSnapsOutOfCustomFunctionName() = runTest {
        val vm = graphVm(listOf(UserFunction("tip", "x×0.18")), "tip(5)")
        vm.state.first { it.userFunctions.isNotEmpty() }
        // ti|p( is inside the name: the cursor snaps past it rather than splitting the call.
        vm.onCursorMoved(2)
        val cursor = vm.state.value.activeFunction.editor.cursor
        assertTrue(cursor == 0 || cursor >= 4, "cursor landed inside the name at $cursor")
    }

    @Test fun keyPointsDegenerateRanges() {
        val f = Plot.compile("x")!!
        assertTrue(KeyPoints.of(f, Double.NaN, 10.0).isEmpty())
        assertTrue(KeyPoints.of(f, 10.0, 10.0).isEmpty())
        assertTrue(KeyPoints.of(f, 10.0, 5.0).isEmpty())
    }

    @Test fun keyPointsExactZeroBisection() {
        val f = Plot.compile("x-2") ?: Plot.compile("x−2")!!
        val points = KeyPoints.of(f, 0.0, 10.0)
        assertTrue(points.any { kotlin.math.abs(it.x - 2.0) < 1e-6 }, "root at 2 missing: $points")
    }

    @Test fun graphStoreSanitizesNonFinite() {
        val store = MemoryStringStore()
        val graphs = StoredGraphStore(store)
        val document = GraphDocument(
            functions = listOf("x"),
            centerX = Double.NaN,
            centerY = Double.POSITIVE_INFINITY,
            span = Double.NaN,
            parameters = mapOf("a" to StoredParameter(value = Double.NaN, min = Double.NEGATIVE_INFINITY, max = Double.POSITIVE_INFINITY)),
        )
        graphs.save(document)
        val loaded = graphs.load()
        assertNotNull(loaded)
        assertEquals(0.0, loaded.centerX)
        assertEquals(0.0, loaded.centerY)
        assertEquals(0.0, loaded.span)
        assertEquals(StoredParameter(1.0, -10.0, 10.0), loaded.parameters["a"])
    }

    @Test fun graphRecentRecoversValidEntries() {
        val store = MemoryStringStore()
        store.put("graph_recent", """[{"id":1,"document":{"functions":["x"],"active":0,"centerX":0.0,"centerY":0.0,"span":0.0,"parameters":{}},"savedAt":5,"pinned":true},{"broken":true}]""")
        val loaded = StoredGraphStore(store).loadRecent()
        assertEquals(1, loaded.size)
        assertEquals(1L, loaded.first().id)
        assertTrue(loaded.first().pinned)
    }

    @Test fun graphDocumentSanitizesViewportAndParameters() {
        val doc = GraphDocument(
            centerX = Double.NaN, centerY = Double.POSITIVE_INFINITY, span = -3.0,
            parameters = mapOf(
                "a" to StoredParameter(value = 5.0, min = 10.0, max = -10.0), // inverted: dropped
                "b" to StoredParameter(value = Double.NaN, min = -10.0, max = 10.0), // NaN: dropped
                "c" to StoredParameter(value = 99.0, min = -10.0, max = 10.0), // out of range: clamped
            ),
        )
        val state = doc.toState()
        val default = Viewport()
        assertEquals(default.span, state.viewport.span)
        assertFalse('a' in state.parameters)
        assertFalse('b' in state.parameters)
        assertEquals(10.0, state.parameters['c']?.value)
    }

    @Test fun graphViewModelIgnoresNonFiniteInput() = runTest {
        val store = object : GraphStore {
            override fun load() = null
            override fun save(document: GraphDocument) {}
        }
        val vm = GraphViewModel(store, ioDispatcher = UnconfinedTestDispatcher(), persistenceScope = CoroutineScope(UnconfinedTestDispatcher()))
        models.put("gvm", vm)
        val viewport = vm.state.value.viewport
        vm.onViewport(viewport.copy(centerX = Double.NaN))
        assertEquals(viewport, vm.state.value.viewport)
        vm.onViewport(viewport.copy(span = 0.0))
        assertEquals(viewport, vm.state.value.viewport)
        val before = vm.state.value.parameters
        vm.onParameter('a', Double.NaN, snapped = false)
        assertEquals(before, vm.state.value.parameters)
    }

    @Test fun labelAvoidsNegativeZero() {
        assertEquals("0.00", label(-0.00001, 2))
        assertEquals("—", label(Double.NaN, 2))
        assertEquals("−1.50", label(-1.5, 2))
    }

    @Test fun exactRecognitionIgnoresLargeNumbers() {
        assertNull(Exact.recognize(10_000_000.5))
        assertEquals("π/2", Exact.recognize(Math.PI / 2))
    }

    @Test fun removingEarlierGraphKeepsLastFunctionSelected() {
        val store = object : GraphStore {
            override fun load() = GraphDocument(functions = listOf("x", "x²", "x³"), active = 2)
            override fun save(document: GraphDocument) {}
        }
        val vm = GraphViewModel(store, ioDispatcher = UnconfinedTestDispatcher(), persistenceScope = CoroutineScope(UnconfinedTestDispatcher()))
        models.put("graph", vm)
        vm.onRemove(0)
        assertEquals("x³", vm.state.value.activeFunction.text)
    }

    @Test fun graphCopiesReuseCompilationAndEditsInvalidateIt() {
        // Compilation sharing flows through withCompiled: copies keep it by exact reference.
        val graph = com.bernaferrari.calculator.ui.graph.GraphState().withCompiled()
        val curves = graph.curves
        assertSame(curves, graph.copy(viewport = graph.viewport.copy(centerX = 10.0)).curves)
        val edited = graph.copy(functions = listOf(com.bernaferrari.calculator.ui.graph.GraphFunction(Editor("x²"))))
        assertNotSame(curves, edited.curves)
        assertEquals(4.0, (edited.curves.single() as Curve.Explicit).plot.at(2.0))
    }

    @Test fun nearMissIsNotAnIntersection() {
        assertTrue(KeyPoints.intersections(Plot.compile("(x−0.1)²+0.000001")!!, Plot.compile("0")!!, -2.0, 2.0).isEmpty())
    }

    @Test fun sliderSnapStaysInsideRange() {
        val p = Parameter(value = 0.001, min = 0.001, max = 100.0)
        assertTrue(GraphViewModel.snap(p.value, p) >= p.min)
    }

    @Test fun tangentialIntersectionsAreFound() {
        val f = Plot.compile("(x−0.1)²")!!
        val g = Plot.compile("0")!!
        assertTrue(KeyPoints.intersections(f, g, -2.0, 2.0).any { kotlin.math.abs(it.x - 0.1) < 1e-6 })
    }
}
