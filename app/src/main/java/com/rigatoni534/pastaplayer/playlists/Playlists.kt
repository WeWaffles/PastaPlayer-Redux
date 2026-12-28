package com.rigatoni534.pastaplayer.playlists

import com.rigatoni534.pastaplayer.sync.Sync
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rigatoni534.pastaplayer.music.SongKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** A playlist. Its songs are kept by what they are, so ones this device doesn't have keep their place. */
data class Playlist(
    /** Made once, and the same on every device. */
    val id: String,
    val name: String,
    /** In order, each once. */
    val songs: List<SongKey>,
    /** When it last changed, in milliseconds since 1970. */
    val changed: Long,
    /** Deleted ones are remembered, without their songs, so other devices delete them too. */
    val deleted: Boolean = false,
) {
    operator fun contains(song: SongKey) = songs.any { it.matches(song) }

    /** Which of two copies of the same playlist to keep: every device has to pick the same one. */
    fun newerThan(other: Playlist): Boolean =
        if (changed != other.changed) changed > other.changed
        else if (deleted != other.deleted) deleted
        else (name + songs).compareTo(other.name + other.songs) > 0
}

/** The playlists' database. Slow: use it away from the main thread. */
class PlaylistStore(context: Context, file: String = "playlists.db") {
    private class Db(context: Context, file: String) : SQLiteOpenHelper(context, file, null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE playlists (id TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL, changed INTEGER NOT NULL, deleted INTEGER NOT NULL)")
            db.execSQL(
                "CREATE TABLE songs (playlist TEXT NOT NULL, place INTEGER NOT NULL, title TEXT NOT NULL, artist TEXT NOT NULL, " +
                    "album TEXT NOT NULL, duration INTEGER NOT NULL, PRIMARY KEY (playlist, place))",
            )
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }

    private val db = Db(context.applicationContext, file)

    /** Every playlist, the deleted ones too. */
    @Synchronized
    fun all(): List<Playlist> {
        val d = db.writableDatabase
        val songs = HashMap<String, MutableList<SongKey>>()
        d.rawQuery("SELECT playlist, title, artist, album, duration FROM songs ORDER BY playlist, place", null).use { c ->
            while (c.moveToNext()) songs.getOrPut(c.getString(0)) { ArrayList() } += SongKey(c.getString(1), c.getString(2), c.getString(3), c.getLong(4))
        }
        return d.rawQuery("SELECT id, name, changed, deleted FROM playlists", null).use { c ->
            buildList {
                while (c.moveToNext()) add(Playlist(c.getString(0), c.getString(1), songs[c.getString(0)].orEmpty(), c.getLong(2), c.getInt(3) != 0))
            }
        }
    }

    fun create(name: String, songs: List<SongKey>, now: Long = System.currentTimeMillis()): Playlist =
        Playlist(UUID.randomUUID().toString(), name, songs.distinct(), now).also { write(listOf(it)) }

    /** Changes a playlist with [how], if it's still there and that makes a difference. */
    @Synchronized
    fun change(id: String, now: Long = System.currentTimeMillis(), how: (Playlist) -> Playlist) {
        val old = all().firstOrNull { it.id == id && !it.deleted } ?: return
        val new = how(old)
        // Always later than the copy it replaces, even if a clock is off.
        if (new != old) write(listOf(new.copy(changed = maxOf(now, old.changed + 1))))
    }

    /** Takes in another device's playlists: the newer copy of each wins. Says whether anything changed here. */
    @Synchronized
    fun merge(theirs: List<Playlist>): Boolean {
        val mine = all().associateBy { it.id }
        val news = theirs.filter { p -> mine[p.id]?.let { p != it && p.newerThan(it) } ?: true }
        write(news)
        return news.isNotEmpty()
    }

    @Synchronized
    private fun write(playlists: List<Playlist>) {
        if (playlists.isEmpty()) return
        val d = db.writableDatabase
        // All or nothing: a playlist is never left half written.
        d.beginTransaction()
        try {
            for (p in playlists) {
                d.delete("songs", "playlist = ?", arrayOf(p.id))
                d.delete("playlists", "id = ?", arrayOf(p.id))
                d.insert("playlists", null, ContentValues().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("changed", p.changed)
                    put("deleted", if (p.deleted) 1 else 0)
                })
                p.songs.forEachIndexed { i, s ->
                    d.insert("songs", null, ContentValues().apply {
                        put("playlist", p.id)
                        put("place", i)
                        put("title", s.title)
                        put("artist", s.artist)
                        put("album", s.album)
                        put("duration", s.durationMs)
                    })
                }
            }
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
    }
}

/** This device's playlists, for the screens: what's in them now, and everything that can be done to them. */
object Playlists {
    /** A to Z; null until they've been read. Compose state. */
    var all by mutableStateOf<List<Playlist>?>(null)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    // One at a time, in the order they were asked for.
    private val line = Dispatchers.IO.limitedParallelism(1)
    @Volatile private var store: PlaylistStore? = null

    fun store(context: Context): PlaylistStore = store ?: synchronized(this) { store ?: PlaylistStore(context).also { store = it } }

    fun get(id: String): Playlist? = all?.firstOrNull { it.id == id }

    /** Reads them (again, after a sync). */
    fun load(context: Context) = edit(context, tell = false) { }

    private fun edit(context: Context, tell: Boolean = true, how: (PlaylistStore) -> Unit): Job {
        val app = context.applicationContext
        return scope.launch {
            all = withContext(line) {
                val s = store(app)
                how(s)
                s.all().filter { !it.deleted }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
            }
            if (tell) Sync.nudge()
        }
    }

    fun create(context: Context, name: String, songs: List<SongKey> = emptyList()) = edit(context) { it.create(name, songs) }

    fun rename(context: Context, id: String, name: String) = edit(context) { s -> s.change(id) { it.copy(name = name) } }

    fun add(context: Context, id: String, song: SongKey) = edit(context) { s -> s.change(id) { if (song in it) it else it.copy(songs = it.songs + song) } }

    fun remove(context: Context, id: String, song: SongKey) = edit(context) { s ->
        s.change(id) { p ->
            // The very one, if it's there; otherwise the song as another device knows it.
            p.copy(songs = if (song in p.songs) p.songs - song else p.songs.filterNot { it.matches(song) })
        }
    }

    /** Puts the songs in this [order]. Any that aren't in it (just added, say) go last. */
    fun reorder(context: Context, id: String, order: List<SongKey>) = edit(context) { s ->
        val places = order.withIndex().associate { (i, k) -> k to i }
        s.change(id) { p -> p.copy(songs = p.songs.sortedBy { places[it] ?: Int.MAX_VALUE }) }
    }

    fun delete(context: Context, id: String) = edit(context) { s -> s.change(id) { it.copy(songs = emptyList(), deleted = true) } }
}
