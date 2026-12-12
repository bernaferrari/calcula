package com.bernaferrari.calculator.platform

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import platform.Foundation.NSData
import platform.Foundation.create
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIImage
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController
import platform.CoreGraphics.CGRectMake
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.bernaferrari.calculator.ui.calculator.Separators
import platform.AudioToolbox.AudioServicesPlaySystemSound
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSDateFormatterMediumStyle
import platform.Foundation.NSDateFormatterNoStyle
import platform.Foundation.NSLocale
import platform.Foundation.NSNumberFormatter
import platform.Foundation.NSUserDefaults
import platform.Foundation.currentLocale
import platform.Foundation.dateWithTimeIntervalSince1970

actual fun systemSeparators(): Separators {
    val formatter = NSNumberFormatter().apply { locale = NSLocale.currentLocale }
    return Separators(
        decimal = formatter.decimalSeparator.firstOrNull() ?: '.',
        grouping = formatter.groupingSeparator.firstOrNull() ?: ',',
    )
}

internal actual fun localEpochDay(instant: kotlin.time.Instant, zoneId: String?): Long =
    instant.toLocalDateTime(zoneId?.let { TimeZone.of(it) } ?: TimeZone.currentSystemDefault()).date.toEpochDays()

actual fun formatDate(epochMillis: Long): String = NSDateFormatter().apply {
    dateStyle = NSDateFormatterMediumStyle
    timeStyle = NSDateFormatterNoStyle
}.stringFromDate(NSDate.dateWithTimeIntervalSince1970(epochMillis / 1000.0))

actual class KeyValueStore(private val defaults: NSUserDefaults) : StringStore {
    actual override fun get(key: String): String? = defaults.stringForKey(key)

    actual override fun put(key: String, value: String?) {
        if (value == null) defaults.removeObjectForKey(key) else defaults.setObject(value, key)
    }
}

/** Shared with the widget and Siri through the app group. */
const val APP_GROUP = "group.com.bernaferrari.calcula"

actual fun keyValueStore(): KeyValueStore = KeyValueStore(NSUserDefaults(suiteName = APP_GROUP))

@Composable
actual fun rememberKeySounds(): (KeySound) -> Unit = remember {
    { sound ->
        // The keyboard's own clicks: 1104 tap, 1155 delete, 1156 modifier (used for =).
        val id = when (sound) {
            KeySound.Tap -> 1104u
            KeySound.Delete -> 1155u
            KeySound.Equals, KeySound.Error -> 1156u
        }
        AudioServicesPlaySystemSound(id)
    }
}

@Composable
actual fun wallpaperColorScheme(dark: Boolean): ColorScheme? = null

actual val supportsDynamicColor: Boolean = false

@Composable
actual fun SystemBarsAppearance(darkTheme: Boolean) = Unit

actual val systemConfirmsCopy: Boolean = false

actual fun ImageBitmap.encodePng(): ByteArray =
    Image.makeFromBitmap(asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)?.bytes ?: ByteArray(0)

/** The topmost presented controller of the key window, where a share sheet can anchor. */
private fun topViewController(): platform.UIKit.UIViewController? {
    val scenes = UIApplication.sharedApplication.connectedScenes
    val windows = scenes.flatMap { scene ->
        ((scene as? UIWindowScene)?.windows ?: emptyList<Any?>()).mapNotNull { it as? platform.UIKit.UIWindow }
    }
    val sceneWindows = scenes.mapNotNull { scene ->
        (scene as? UIWindowScene)?.takeIf { scene.activationState == UISceneActivationStateForegroundActive }
    }.firstOrNull()?.windows?.mapNotNull { it as? platform.UIKit.UIWindow }
    val window = sceneWindows?.firstOrNull { it.isKeyWindow() }
        ?: sceneWindows?.firstOrNull()
        ?: windows.firstOrNull { it.isKeyWindow() }
        ?: windows.firstOrNull()
    var top = window?.rootViewController
    while (top?.presentedViewController != null) top = top.presentedViewController
    return top
}

@OptIn(ExperimentalForeignApi::class)
private fun presentShareSheet(items: List<Any>) {
    val top = topViewController() ?: return
    val sheet = UIActivityViewController(items, null)
    // iPad shows the sheet as a popover, which needs somewhere to point; arrowless at the center.
    sheet.popoverPresentationController?.let { popover ->
        popover.sourceView = top.view
        top.view.bounds.useContents {
            popover.sourceRect = CGRectMake(origin.x + size.width / 2, origin.y + size.height / 2, 0.0, 0.0)
        }
        popover.permittedArrowDirections = 0u
    }
    top.presentViewController(sheet, animated = true, completion = null)
}

@Composable
actual fun rememberTextSharer(): (text: String) -> Unit = remember {
    { text -> if (text.isNotBlank()) presentShareSheet(listOf(text)) }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
@Composable
actual fun rememberImageSharer(): (png: ByteArray, fileName: String) -> Unit = remember {
    { png, _ ->
        if (png.isEmpty()) return@remember
        val data = png.usePinned { NSData.create(bytes = it.addressOf(0), length = png.size.toULong()) }
        UIImage.imageWithData(data)?.let { image -> presentShareSheet(listOf(image)) }
    }
}

@OptIn(ExperimentalForeignApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
actual suspend fun androidx.compose.ui.platform.Clipboard.setPlainText(text: String) =
    setClipEntry(androidx.compose.ui.platform.ClipEntry.withPlainText(text))

@OptIn(ExperimentalForeignApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
actual suspend fun androidx.compose.ui.platform.Clipboard.getPlainText(): String? =
    getClipEntry()?.getPlainText()
