package com.bernaferrari.calculator.ui.calculator

import com.bernaferrari.calculator.domain.input.Key
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Main-thread key ordering for both algebraic and RPN calculations. */
internal class EvaluationQueue(
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val press: (Key) -> Unit,
) {
    private val pending = ArrayDeque<Key>()
    private var active: Job? = null
    private var draining = false

    fun submit(key: Key) {
        if (key == Key.CLEAR) cancel()
        pending.addLast(key)
        drain()
    }

    private fun drain() {
        if (draining) return
        draining = true
        try {
            while (active == null && pending.isNotEmpty()) press(pending.removeFirst())
        } finally {
            draining = false
        }
    }

    fun <T> start(compute: suspend () -> T, apply: (T) -> Unit) {
        // Install before starting, even on immediate dispatchers. Applying a result can
        // synchronously enqueue another calculation, which must retain its own job.
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val result = withContext(dispatcher) { compute() }
                active = null
                apply(result)
                drain()
            } finally {
                if (active === coroutineContext[Job]) active = null
            }
        }
        active = job
        job.start()
    }

    fun cancel() {
        val job = active ?: return
        active = null
        pending.clear()
        job.cancel()
    }

    suspend fun awaitIdle() {
        // Draining queued keys can start a second evaluation before the first join returns.
        while (true) (active ?: return).join()
    }
}
