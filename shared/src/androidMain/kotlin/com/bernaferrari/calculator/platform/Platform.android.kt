package com.bernaferrari.calculator.platform

import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.media.AudioManager
import android.os.Build
import android.widget.Toast
import com.bernaferrari.calculator.resources.Res
import com.bernaferrari.calculator.resources.share_failed
import org.jetbrains.compose.resources.stringResource
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.bernaferrari.calculator.ui.calculator.Separators
import java.text.DateFormat
import java.text.DecimalFormatSymbols
import java.util.Date

/** Set once from the Application, before anything reads storage. */
object AndroidPlatform {
    @SuppressLint("StaticFieldLeak")
    internal lateinit var context: Context

    internal val isInitialized: Boolean get() = ::context.isInitialized

    fun init(context: Context) {
        this.context = context.applicationContext
    }
}

actual fun systemSeparators(): Separators {
    val symbols = DecimalFormatSymbols.getInstance()
    return Separators(symbols.decimalSeparator, symbols.groupingSeparator)
}

internal actual fun localEpochDay(instant: kotlin.time.Instant, zoneId: String?): Long =
    instant.toLocalDateTime(zoneId?.let { TimeZone.of(it) } ?: TimeZone.currentSystemDefault()).date.toEpochDays()

actual fun formatDate(epochMillis: Long): String = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(epochMillis))

actual class KeyValueStore(private val prefs: SharedPreferences) : StringStore {
    actual override fun get(key: String): String? = prefs.getString(key, null)

    actual override fun put(key: String, value: String?) {
        // Repository writes run off the UI thread. apply() cannot report disk failures.
        check(prefs.edit().putString(key, value).commit()) { "Preferences write failed" }
    }
}

actual fun keyValueStore(): KeyValueStore =
    KeyValueStore(AndroidPlatform.context.getSharedPreferences("calculator", Context.MODE_PRIVATE))

@Composable
actual fun rememberKeySounds(): (KeySound) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        val audio = context.getSystemService(AudioManager::class.java)
        val play: (KeySound) -> Unit = { sound ->
            val effect = when (sound) {
                KeySound.Tap -> AudioManager.FX_KEYPRESS_STANDARD
                KeySound.Delete -> AudioManager.FX_KEYPRESS_DELETE
                KeySound.Equals -> AudioManager.FX_KEYPRESS_RETURN
                KeySound.Error -> AudioManager.FX_KEYPRESS_INVALID
            }
            audio?.playSoundEffect(effect, 0.6f)
        }
        play
    }
}

@Composable
actual fun wallpaperColorScheme(dark: Boolean): ColorScheme? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val context = LocalContext.current
    return if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
}

actual val supportsDynamicColor: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
actual fun SystemBarsAppearance(darkTheme: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !darkTheme
            isAppearanceLightNavigationBars = !darkTheme
        }
    }
}

actual val systemConfirmsCopy: Boolean = Build.VERSION.SDK_INT >= 33

actual fun ImageBitmap.encodePng(): ByteArray =
    ByteArrayOutputStream().also { asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

private inline fun Context.shareOrNotify(failure: String, share: () -> Unit) {
    try {
        share()
    } catch (_: Exception) {
        // A missing handler or a failed cache write must not look like a successful share.
        Toast.makeText(this, failure, Toast.LENGTH_SHORT).show()
    }
}

@Composable
actual fun rememberTextSharer(): (text: String) -> Unit {
    val context = LocalContext.current
    val failure = stringResource(Res.string.share_failed)
    return remember(context, failure) {
        share@{ text ->
            if (text.isBlank()) return@share
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.shareOrNotify(failure) { context.startActivity(Intent.createChooser(send, null)) }
        }
    }
}

@Composable
actual fun rememberImageSharer(): (png: ByteArray, fileName: String) -> Unit {
    val context = LocalContext.current
    val failure = stringResource(Res.string.share_failed)
    return remember(context, failure) {
        share@{ png, fileName ->
            if (png.isEmpty()) return@share
            context.shareOrNotify(failure) {
                // A file in the cache, handed over through the app's FileProvider for the receiver to read.
                val dir = File(context.cacheDir, "shared").apply { mkdirs() }
                val file = File(dir, fileName).apply { writeBytes(png) }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    // Lets the share sheet show a preview of the image.
                    clipData = ClipData.newRawUri(null, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            }
        }
    }
}

actual suspend fun androidx.compose.ui.platform.Clipboard.setPlainText(text: String) =
    setClipEntry(androidx.compose.ui.platform.ClipEntry(ClipData.newPlainText("", text)))

actual suspend fun androidx.compose.ui.platform.Clipboard.getPlainText(): String? {
    val clip = getClipEntry()?.clipData ?: return null
    if (clip.itemCount <= 0) return null
    val item = clip.getItemAt(0)
    return item.text?.toString()
        ?: if (AndroidPlatform.isInitialized) item.coerceToText(AndroidPlatform.context)?.toString() else null
}
