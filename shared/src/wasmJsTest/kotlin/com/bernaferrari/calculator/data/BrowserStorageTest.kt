@file:OptIn(ExperimentalWasmJsInterop::class)

package com.bernaferrari.calculator.data

import com.bernaferrari.calculator.platform.StringStore
import kotlin.test.Test
import kotlin.test.assertEquals

private fun quotaExceeded(): Unit = js("""{ throw new DOMException("Storage full", "QuotaExceededError"); }""")

class BrowserStorageTest {
    @Test fun browserQuotaExceptionKeepsSessionUsable() {
        var warned = false
        val store = SessionStore(object : StringStore {
            override fun get(key: String): String? = null
            override fun put(key: String, value: String?) = quotaExceeded()
        }) { warned = true }
        store.put("history", "latest")
        assertEquals("latest", store.get("history"))
        assertEquals(true, warned)
    }
}
