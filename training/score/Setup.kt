package com.rigatoni534.pastaplayer.lyrics
import java.io.*
import java.util.concurrent.ExecutorService
fun bench(songs: List<Song>, pool: ExecutorService): (Hearing, Lyrics, Long, String) -> Performance? =
    { h, ly, ms, _ -> CarbonaraSync.listen(ly.lines, h, { ly.endOf(it, ms) }) }
private val dir = System.getProperty("keep")?.let { File(it).apply { mkdirs() } }
private val kn = VoiceMap::class.java.declaredFields.filter { it.type == FloatArray::class.java }.onEach { it.isAccessible = true }
fun keptHearing(f: File): Pair<Hearing, Long>? {
    val k = File(dir ?: return null, f.nameWithoutExtension.hashCode().toUInt().toString(16)).takeIf { it.exists() } ?: return null
    return ObjectInputStream(BufferedInputStream(FileInputStream(k), 1 shl 20)).use { i ->
        val ms = i.readLong()
        fun map() = VoiceMap(i.readInt(), i.readObject() as FloatArray, i.readObject() as FloatArray, i.readObject() as FloatArray)
        Hearing(map(), if (i.readBoolean()) map() else null) to ms
    }
}
fun keepHearing(f: File, h: Pair<Hearing, Long>) {
    val k = File(dir ?: return, f.nameWithoutExtension.hashCode().toUInt().toString(16))
    ObjectOutputStream(BufferedOutputStream(FileOutputStream(k), 1 shl 20)).use { o ->
        o.writeLong(h.second)
        fun map(m: VoiceMap) { o.writeInt(m.size); kn.forEach { o.writeObject(it.get(m)) } }
        map(h.first.voice); o.writeBoolean(h.first.wide != null); h.first.wide?.let(::map)
    }
}
