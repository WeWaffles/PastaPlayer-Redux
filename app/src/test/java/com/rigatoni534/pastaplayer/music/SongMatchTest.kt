package com.rigatoni534.pastaplayer.music

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SongMatchTest {
    private val finder = SongFinder(
        listOf(
            SongKey("Twirl", "Rigatoni", "Al Dente", 180_000),
            SongKey("Twirl", "Rigatoni", "Live", 181_000),
            SongKey("Twirl", "Rigatoni", "Remixes", 300_000),
            SongKey("Simmer", "Rigatoni", "Al Dente", 0),
        ),
    ) { it }

    private fun find(title: String, album: String, ms: Long, artist: String = "Rigatoni") = finder.find(SongKey(title, artist, album, ms))?.album

    @Test fun findsTheSameSong() {
        assertEquals("Al Dente", find(" twirl", "Al Dente", 181_000, "RIGATONI"))
        assertEquals("Live", find("Twirl", "Live", 180_000))
        assertEquals("Remixes", find("Twirl", "Something else", 301_000))
        // No album to go by: the closest length.
        assertEquals("Live", find("Twirl", "", 182_000))
        // A length nobody knows doesn't stand in the way.
        assertEquals("Al Dente", find("Simmer", "Al Dente", 200_000))
    }

    @Test fun leavesOthersAlone() {
        assertNull(find("Twirl", "Al Dente", 240_000))
        assertNull(find("Twirl", "Al Dente", 180_000, artist = "Penne"))
        assertFalse(SongKey("a b", "c", "", 0).matches(SongKey("a", "b c", "", 0)))
        assertTrue(SongKey("a", "b", "x", 1000).matches(SongKey("A", "B", "y", 3000)))
    }
}
