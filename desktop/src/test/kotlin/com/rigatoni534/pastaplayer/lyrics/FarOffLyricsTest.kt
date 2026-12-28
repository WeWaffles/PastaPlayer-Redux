package com.rigatoni534.pastaplayer.lyrics

import com.rigatoni534.pastaplayer.playback.SoundFile
import com.rigatoni534.pastaplayer.songsFolder
import java.io.File
import java.nio.file.Files
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertTrue

/** Lyrics that are seconds off, on a real song (one of the Pasta Collection, whose words are timed). */
class FarOffLyricsTest {
    private val file = File(songsFolder, "boiling-point.mp3")
    private val right = Files.newByteChannel(file.toPath()).use(LyricsTags::read)!!

    @Test fun findsWordsThatAreSecondsAway() {
        var ear: VoiceEar? = null
        var n = 0L
        var rate = 1
        SoundFile(file).use { s ->
            s.startSound()
            rate = s.rate
            val e = VoiceEar(rate).also { ear = it }
            while (s.read()) {
                e.hear(s.left, s.right, s.count)
                n += s.count
            }
        }
        val ms = n * 1000 / rate
        val song = ear!!.finish()
        val lines = right.lines.filter { !it.isBreak && it.words.isNotEmpty() && '(' !in it.text }
        for ((name, wrong) in listOf<Pair<String, (Double) -> Double>>(
            "right" to { _ -> 0.0 }, "late" to { _ -> 3000.0 }, "early" to { _ -> -3000.0 }, "off and back" to { at -> sin(at * PI * 2) * 3000 },
        )) {
            val stamped = lines.map { it.copy(startMs = (it.startMs + wrong(it.startMs.toDouble() / ms)).toLong().coerceAtLeast(0), words = emptyList(), endMs = null) }
            val sync = CarbonaraSync(stamped, CarbonaraSync.listen(stamped, song, { stamped.getOrNull(it + 1)?.startMs ?: ms })) { stamped.getOrNull(it + 1)?.startMs ?: ms }
            val off = lines.flatMapIndexed { i, l -> sync.words(i).zip(l.words) { a, b -> abs(a.startMs - b.startMs) } }
            assertTrue(off.average() < 150, "$name: ${off.average()} ms off")
        }
    }
}
