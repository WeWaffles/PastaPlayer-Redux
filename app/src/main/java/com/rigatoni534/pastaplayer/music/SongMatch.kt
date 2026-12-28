package com.rigatoni534.pastaplayer.music

import kotlin.math.abs

/**
 * What a song is on any device. Ids don't travel (the phone uses MediaStore's, the PC a hash of the
 * file's path), so a song is known by its title, artist and length, with the album to break ties.
 */
data class SongKey(val title: String, val artist: String, val album: String, val durationMs: Long) {
    internal val name: String get() = plain(title) + "\n" + plain(artist)

    /** The same recording, as far as its tags can tell. Two devices measure a length a little differently. */
    fun matches(other: SongKey): Boolean = close(other) && name == other.name

    private fun close(other: SongKey) = durationMs <= 0 || other.durationMs <= 0 || abs(durationMs - other.durationMs) <= Slack

    companion object {
        private const val Slack = 3_000L
        private val spaces = Regex("\\s+")
        private fun plain(s: String) = s.trim().replace(spaces, " ").lowercase()

        /** Picks the best of [found] (all with this name) for [key], or null when none is as long. */
        internal fun <T> best(key: SongKey, found: List<Pair<SongKey, T>>): T? = found
            .filter { (k, _) -> k.close(key) }
            .minWithOrNull(compareBy({ (k, _) -> plain(k.album) != plain(key.album) }, { (k, _) -> abs(k.durationMs - key.durationMs) }))
            ?.second
    }
}

val Song.key: SongKey get() = SongKey(title, artist, album, durationMs)

/** Finds this device's copy of songs known by their [SongKey]. */
class SongFinder<T>(all: List<T>, key: (T) -> SongKey) {
    private val byName = all.map { key(it) to it }.groupBy { it.first.name }

    fun find(key: SongKey): T? = byName[key.name]?.let { SongKey.best(key, it) }
}
