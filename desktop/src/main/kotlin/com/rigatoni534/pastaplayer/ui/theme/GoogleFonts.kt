package com.rigatoni534.pastaplayer.ui.theme

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import com.rigatoni534.pastaplayer.PcFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap

/** The phone's own font, so the app looks the same whatever the computer uses. */
val SystemFontFamily: FontFamily? = FontFamily(
    Font("fonts/Roboto-Regular.ttf", FontWeight.Normal),
    Font("fonts/Roboto-Medium.ttf", FontWeight.Medium),
    Font("fonts/Roboto-Bold.ttf", FontWeight.Bold),
)

/** The font the app comes with, as a file: every cut of it shares that one, instead of holding all of it itself. */
private val flexFile by lazy {
    val whole = SystemFontFamily!!.javaClass.classLoader.getResource("fonts/google_sans_flex.ttf")!!.openConnection()
    File(PcFiles.cache, "fonts/google_sans_flex.ttf").also { f ->
        if (f.length() == whole.contentLengthLong) return@also
        f.parentFile.mkdirs()
        val part = File(f.path + ".part")
        whole.getInputStream().use { from -> part.outputStream().use(from::copyTo) }
        Files.move(part.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}

/** One cut of it. */
internal fun flexFont(weight: FontWeight, style: FontStyle, cut: FontVariation.Settings): Font = Font(flexFile, weight, style, cut)

private val ready = ConcurrentHashMap<String, FontFamily>()

/** The family from Google Fonts, kept once it's been downloaded ([SystemFontFamily] until then). */
@Composable
fun rememberGoogleFont(name: String): FontFamily {
    val family by produceState(ready[name] ?: SystemFontFamily!!, name) {
        value = ready[name] ?: withContext(Dispatchers.IO) {
            runCatching { fetch(name) }.onFailure { Log.i("GoogleFonts", "Couldn't get $name", it) }.getOrNull()
        }?.also { ready[name] = it } ?: SystemFontFamily!!
    }
    return family
}

private fun fetch(name: String): FontFamily {
    val dir = File(PcFiles.cache, "fonts/${name.filter(Char::isLetterOrDigit)}")
    if (dir.listFiles().orEmpty().none { it.extension == "ttf" }) {
        val family = URLEncoder.encode(name, "UTF-8")
        val css = runCatching { get("https://fonts.googleapis.com/css2?family=$family:wght@400;500;600;700") }
            .getOrElse { get("https://fonts.googleapis.com/css2?family=$family") }.decodeToString()
        dir.mkdirs()
        // One block per weight, each with its file's address.
        for (block in css.split("@font-face").drop(1)) {
            val weight = Regex("font-weight:\\s*(\\d+)").find(block)?.groupValues?.get(1) ?: "400"
            val url = Regex("url\\((https://fonts\\.gstatic\\.com/[^)]+\\.ttf)\\)").find(block)?.groupValues?.get(1) ?: continue
            val part = File(dir, "$weight.part").apply { writeBytes(get(url)) }
            part.renameTo(File(dir, "$weight.ttf"))
        }
    }
    val files = dir.listFiles().orEmpty().filter { it.extension == "ttf" }
    check(files.isNotEmpty()) { "No such font" }
    return FontFamily(files.map { Font(it, FontWeight(it.nameWithoutExtension.toInt())) })
}

private fun get(url: String): ByteArray {
    val conn = URI(url).toURL().openConnection() as HttpURLConnection
    conn.connectTimeout = 10_000
    conn.readTimeout = 20_000
    try {
        check(conn.responseCode == 200) { "$url returned ${conn.responseCode}" }
        return conn.inputStream.use { it.readBytes() }
    } finally {
        conn.disconnect()
    }
}
