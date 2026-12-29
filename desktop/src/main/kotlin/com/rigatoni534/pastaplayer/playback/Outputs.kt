package com.rigatoni534.pastaplayer.playback

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rigatoni534.pastaplayer.PcFiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.Mixer
import javax.sound.sampled.SourceDataLine

/** What the sound can come out of, and picking one. Bluetooth devices the PC is connected to are among them. */
object Outputs {
    var all by mutableStateOf<List<Output>>(emptyList())
        private set
    /** The one that was picked, or null for whichever the PC itself uses. */
    var chosen by mutableStateOf<String?>(null)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watching = false

    private val line = DataLine.Info(SourceDataLine::class.java, AudioFormat(PcSound.Rate.toFloat(), 16, 2, true, false))

    /** The outputs, as Java knows them. Slow. */
    internal fun mixers(): List<Mixer.Info> = AudioSystem.getMixerInfo().filter { m ->
        runCatching { AudioSystem.getMixer(m).isLineSupported(line) }.getOrDefault(false)
    }

    internal fun mixer(name: String): Mixer.Info? = mixers().firstOrNull { it.name == name }

    fun watch(@Suppress("UNUSED_PARAMETER") context: Context) {
        if (watching) return
        watching = true
        scope.launch {
            while (true) {
                // Windows' "Primary Sound Driver" (and Linux's "default") is whatever's picked there: that's what null is.
                val found = withContext(Dispatchers.IO) { runCatching { mixers() }.getOrDefault(emptyList()) }
                    .map { it.name }.distinct().filterNot { it.startsWith("Primary Sound") || it.startsWith("default") }
                all = found.map { Output(it, it, kindOf(it)) }
                if (chosen != null && chosen !in found) choose(null)
                delay(5_000)
            }
        }
    }

    private fun kindOf(name: String): Output.Kind {
        val n = name.lowercase()
        return when {
            "bluetooth" in n || "airpods" in n || "buds" in n -> Output.Kind.Bluetooth
            "headphone" in n || "headset" in n || "earphone" in n -> Output.Kind.Headphones
            "hdmi" in n || "display" in n || "monitor" in n || "nvidia" in n -> Output.Kind.Screen
            else -> Output.Kind.Speaker
        }
    }

    fun choose(id: String?) {
        chosen = id
        PlaybackService.player.output(id)
    }

    val moreLabel = "Bluetooth and sound settings"

    /** Connecting something new is up to the system. */
    fun more(@Suppress("UNUSED_PARAMETER") context: Context) {
        when {
            PcFiles.windows -> runCatching { ProcessBuilder("explorer.exe", "ms-settings:bluetooth").start() }
            PcFiles.mac -> runCatching { ProcessBuilder("open", "x-apple.systempreferences:com.apple.Sound-Settings.extension").start() }
        }
    }
}
