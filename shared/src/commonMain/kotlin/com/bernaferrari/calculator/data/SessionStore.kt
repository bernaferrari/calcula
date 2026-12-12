package com.bernaferrari.calculator.data

import com.bernaferrari.calculator.platform.StringStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Retain failed writes for this session, including deletions. Never replace unreadable data. */
internal class SessionStore(
    private val disk: StringStore,
    private val report: (Throwable) -> Unit,
) : StringStore {
    // Browser DOM exceptions arrive as JsException, a Throwable outside Kotlin Exception.
    private data class Local(val value: String?, val unreadable: Boolean)
    private val fallback = MutableStateFlow(emptyMap<String, Local>())

    override fun get(key: String): String? {
        fallback.value[key]?.let { return it.value }
        return try {
            disk.get(key)
        } catch (failure: Throwable) {
            if (failure is CancellationException || failure is Error) throw failure
            fallback.update { it + (key to Local(null, unreadable = true)) }
            report(failure)
            null
        }
    }

    override fun put(key: String, value: String?) {
        if (fallback.value[key]?.unreadable == true) {
            fallback.update { it + (key to Local(value, unreadable = true)) }
            return
        }
        try {
            disk.put(key, value)
            if (key in fallback.value) fallback.update { it - key }
        } catch (failure: Throwable) {
            if (failure is CancellationException || failure is Error) throw failure
            fallback.update { it + (key to Local(value, unreadable = false)) }
            report(failure)
        }
    }
}
