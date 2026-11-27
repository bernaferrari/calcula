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
    js("{ if (navigator.share) { navigator.share({ text: text }).catch(() => {}); } else if (navigator.clipboard) { navigator.clipboard.writeText(text); } }")

@Composable
actual fun rememberTextSharer(): (text: String) -> Unit = remember { { text -> shareText(text) } }

/** Browsers have no share sheet for files everywhere, so the image downloads. */
@OptIn(ExperimentalEncodingApi::class)
@Composable
actual fun rememberImageSharer(): (png: ByteArray, fileName: String) -> Unit = remember {
    { png, fileName -> download("data:image/png;base64," + Base64.encode(png), fileName) }
}
