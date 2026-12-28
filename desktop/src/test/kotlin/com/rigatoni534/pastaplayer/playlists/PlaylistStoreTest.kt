package com.rigatoni534.pastaplayer.playlists

import android.content.Context
import com.rigatoni534.pastaplayer.music.SongKey
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaylistStoreTest {
    private fun store(name: String = UUID.randomUUID().toString()) = PlaylistStore(Context.app, "$name.db")
    private fun song(n: Int) = SongKey("Song $n", "Someone", "1979", n * 1000L)

    @Test fun keepsPlaylists() {
        val file = UUID.randomUUID().toString()
        val a = store(file)
        val p = a.create("Dinner", listOf(song(2), song(1), song(2)), now = 10)
        a.change(p.id, now = 20) { it.copy(name = "42", songs = it.songs + song(3)) }
        assertEquals(listOf(Playlist(p.id, "42", listOf(song(2), song(1), song(3)), 20)), store(file).all())
        // A clock that went back still makes a newer copy, and no change is no change.
        a.change(p.id, now = 5) { it.copy(name = "Dinner") }
        a.change(p.id, now = 99) { it }
        assertEquals(21, a.all().single().changed)
    }

    @Test fun mergesBothWays() {
        val a = store()
        val b = store()
        val dinner = a.create("Dinner", listOf(song(1)), now = 10)
        val lunch = b.create("Lunch", listOf(song(2)), now = 10)
        assertTrue(b.merge(a.all()))
        assertTrue(a.merge(b.all()))
        assertEquals(setOf(dinner, lunch), a.all().toSet())
        assertEquals(a.all().toSet(), b.all().toSet())
        // Again changes nothing.
        assertFalse(a.merge(b.all()))
        assertFalse(b.merge(a.all()))
        // The later change wins, whoever asks first.
        a.change(dinner.id, now = 20) { it.copy(name = "Early") }
        b.change(dinner.id, now = 30) { it.copy(name = "Late") }
        assertFalse(b.merge(a.all()))
        a.merge(b.all())
        assertEquals("Late", a.all().first { it.id == dinner.id }.name)
    }

    @Test fun deletionsTravel() {
        val a = store()
        val b = store()
        val p = a.create("Dinner", listOf(song(1)), now = 10)
        b.merge(a.all())
        a.change(p.id, now = 20) { it.copy(songs = emptyList(), deleted = true) }
        assertFalse(a.merge(b.all()))
        assertTrue(b.merge(a.all()))
        assertTrue(b.all().single().deleted)
        // Gone is gone: it can't be changed any more.
        b.change(p.id, now = 30) { it.copy(name = "Back") }
        assertEquals("Dinner", b.all().single().name)
    }
}
