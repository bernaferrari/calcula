@file:OptIn(ExperimentalWasmJsInterop::class)

package com.bernaferrari.calculator.platform

import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import com.bernaferrari.calculator.ui.calculator.Separators
import kotlinx.browser.localStorage
import kotlinx.coroutines.await

// Some locales, including Spanish and Italian, only group numbers from five digits.
private fun localeSeparators(): String = js(
    """{
        const parts = new Intl.NumberFormat().formatToParts(10000.1);
        const decimal = parts.find(part => part.type === 'decimal').value;
        const grouping = parts.find(part => part.type === 'group')?.value ?? ' ';
        return decimal + grouping;
    }""",
)

private fun jsFormatDate(millis: Double): String =
    js("new Date(millis).toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' })")

actual fun systemSeparators(): Separators {
    val separators = localeSeparators()
    return Separators(decimal = separators[0], grouping = separators[1])
}

// Use the browser's time zone database, including historical daylight-saving offsets.
// The normal history path only needs a Date, without allocating a formatter per row.
private fun browserEpochDay(millis: Double, zoneId: String?): Double = js("""
    {
        const date = new Date(millis);
        if (zoneId == null) return Math.floor((millis - date.getTimezoneOffset() * 60000) / 86400000);
        const parts = new Intl.DateTimeFormat("en-US", {
            timeZone: zoneId, year: "numeric", month: "numeric", day: "numeric"
        }).formatToParts(date);
        const number = type => Number(parts.find(part => part.type === type).value);
        date.setUTCFullYear(number("year"), number("month") - 1, number("day"));
        return Math.floor(date.getTime() / 86400000);
    }
""")

internal actual fun localEpochDay(instant: kotlin.time.Instant, zoneId: String?): Long =
    browserEpochDay(instant.toEpochMilliseconds().toDouble(), zoneId).toLong()

actual fun formatDate(epochMillis: Long): String = jsFormatDate(epochMillis.toDouble())

actual class KeyValueStore : StringStore {
    actual override fun get(key: String): String? = localStorage.getItem(key)

    actual override fun put(key: String, value: String?) {
        if (value == null) localStorage.removeItem(key) else localStorage.setItem(key, value)
    }
}

actual fun keyValueStore(): KeyValueStore = KeyValueStore()

@Composable
actual fun rememberKeySounds(): (KeySound) -> Unit = { }

@Composable
actual fun wallpaperColorScheme(dark: Boolean): ColorScheme? = null

actual val supportsDynamicColor: Boolean = false

@Composable
actual fun SystemBarsAppearance(darkTheme: Boolean) = Unit

actual val systemConfirmsCopy: Boolean = false

actual fun ImageBitmap.encodePng(): ByteArray =
    Image.makeFromBitmap(asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)?.bytes ?: ByteArray(0)

private fun download(url: String, name: String): Unit =
    js("{ const a = document.createElement('a'); a.href = url; a.download = name; document.body.appendChild(a); a.click(); a.remove(); }")

/** The browser's share sheet where there is one (phones), else the text goes to the clipboard. */
private fun shareText(text: String): Unit =
    js("{ if (navigator.share) { navigator.share({ text: text }).catch(() => {}); } else if (navigator.clipboard) { navigator.clipboard.writeText(text).catch(() => {}); } }")

@Composable
actual fun rememberTextSharer(): (text: String) -> Unit = remember { { text -> if (text.isNotBlank()) shareText(text) } }

/** Browsers have no share sheet for files everywhere, so the image downloads. */
@OptIn(ExperimentalEncodingApi::class)
@Composable
actual fun rememberImageSharer(): (png: ByteArray, fileName: String) -> Unit = remember {
    { png, fileName ->
        if (png.isEmpty()) return@remember
        download("data:image/png;base64," + Base64.encode(png), fileName)
    }
}

actual suspend fun androidx.compose.ui.platform.Clipboard.setPlainText(text: String) =
    setClipEntry(androidx.compose.ui.platform.ClipEntry.withPlainText(text))

// The browser's async clipboard is the only way to read back: CMP's wasm ClipEntry keeps no text.
private fun clipboardReadText(): JsAny? =
    js("(typeof navigator !== 'undefined' && navigator.clipboard && navigator.clipboard.readText) ? navigator.clipboard.readText() : null")

actual suspend fun androidx.compose.ui.platform.Clipboard.getPlainText(): String? {
    val promise = clipboardReadText()?.unsafeCast<kotlin.js.Promise<JsString>>() ?: return null
    return try {
        promise.await<JsString?>()?.toString()
    } catch (_: Throwable) {
        // Denied permission or nothing readable.
        null
    }
}
