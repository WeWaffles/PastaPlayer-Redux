package com.rigatoni534.pastaplayer

import com.rigatoni534.pastaplayer.integrations.DiscordCovers
import com.rigatoni534.pastaplayer.integrations.DiscordSong
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

class DiscordCoversTest {
    private val asked = ArrayList<String>()
    private var albums = listOf<JSONObject>()
    private var songs = listOf<JSONObject>()
    private var artists = listOf<JSONObject>()
    private var shelf = listOf<JSONObject>()
    private var offline = false
    private val covers = DiscordCovers(get = { url ->
        asked += url
        if (offline) throw IOException("offline")
        JSONObject().put("results", JSONArray(when {
            "/lookup?id=7&" in url -> shelf
            "entity=musicArtist" in url -> artists
            "entity=album" in url -> albums
            else -> songs
        })).toString()
    })

    private fun result(artist: String, album: String, title: String? = null) = JSONObject().put("artistName", artist).put("collectionName", album)
        .put("artworkUrl100", "https://art.example/$album/100x100bb.jpg".replace(" ", "_")).apply { if (title != null) put("trackName", title) }

    private fun song(title: String, artist: String, album: String) = DiscordSong(title, artist, album, 0, 1000)

    @Test fun findsTheAlbumAndRemembersItForItsOtherSongs() {
        albums = listOf(result("Penne Lane", "Basil II"), result("Basil", "Something"), result("Penne Lane", "Basil (Deluxe Edition)"))
        assertEquals("https://art.example/Basil_(Deluxe_Edition)/512x512bb.jpg", covers.find(song("Butter", "Penne Lane", "Basil")))
        covers.find(song("Sage", "Penne Lane", "Basil"))
        assertEquals(1, asked.size)
    }

    @Test fun looksThroughTheArtistsAlbumsWhenTheSearchLeavesItOut() {
        albums = listOf(result("Penne Lane", "Basil II"))
        artists = listOf(JSONObject().put("artistName", "Penne Lane Tribute").put("artistId", 3), JSONObject().put("artistName", "Penne Lane").put("artistId", 7))
        // The list starts with the artist.
        shelf = listOf(JSONObject().put("artistName", "Penne Lane"), result("Penne Lane", "Oregano"), result("Penne Lane", "Basil"))
        // By its title it would have been another album's cover.
        songs = listOf(result("Penne Lane", "Greatest Hits", "Butter"))
        assertEquals("https://art.example/Basil/512x512bb.jpg", covers.find(song("Butter", "Penne Lane", "Basil")))
        // The next album is found without asking for all of them again.
        assertEquals("https://art.example/Oregano/512x512bb.jpg", covers.find(song("Pizza", "Penne Lane", "Oregano")))
        assertEquals(1, asked.count { "/lookup?" in it })
    }

    @Test fun neverSomeoneElsesCover() {
        albums = listOf(result("The Cover Band", "Basil"), result("Fairground", "Air"))
        songs = listOf(result("The Cover Band", "Hits", "Butter"))
        assertNull(covers.find(song("Butter", "Penne Lane", "Basil")))
        assertNull(covers.find(song("Song", "Air", "Air")))
        // And it doesn't keep asking.
        val before = asked.size
        covers.find(song("Butter", "Penne Lane", "Basil"))
        assertEquals(before, asked.size)
    }

    @Test fun singlesGoByTheSong() {
        songs = listOf(result("Penne Lane & Farfalle", "Butter - Single", "Butter (feat. Farfalle)"))
        assertEquals("https://art.example/Butter_-_Single/512x512bb.jpg", covers.find(song("Butter ft. Farfalle", "Penne Lane", "")))
    }

    @Test fun accentsAndSignsDoNotMatter() {
        albums = listOf(result("Beyoncé", "Don’t & Do"))
        assertEquals("https://art.example/Don’t_&_Do/512x512bb.jpg", covers.find(song("x", "beyonce", "Dont and Do")))
    }

    @Test fun triesAgainOnceThereIsInternet() {
        offline = true
        albums = listOf(result("Penne Lane", "Basil"))
        val s = song("Butter", "Penne Lane", "Basil")
        assertNull(covers.find(s))
        offline = false
        assertEquals("https://art.example/Basil/512x512bb.jpg", covers.find(s))
    }

    @Test fun nobodyToLookFor() {
        assertNull(covers.find(song("Track 1", "", "Unknown")))
        assertEquals(0, asked.size)
    }

    @Test fun uploadsLocalCoverAndDeduplicatesByBytes() {
        val uploaded = ArrayList<Pair<Int, String>>()
        val saved = HashMap<String, String>()
        val pngBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3)
        val uploader = DiscordCovers(
            get = { error("Should not search online when local art exists") },
            upload = { bytes, ext ->
                uploaded += bytes.size to ext
                "https://files.catbox.moe/abc123.$ext"
            },
            readLocal = { pngBytes },
            onSaved = { hash, url -> saved[hash] = url },
        )
        assertEquals("https://files.catbox.moe/abc123.png", uploader.find(song("Butter", "Penne Lane", "Basil")))
        assertEquals("https://files.catbox.moe/abc123.png", uploader.find(song("Sage", "Penne Lane", "Basil")))
        assertEquals(listOf(pngBytes.size to "png"), uploaded)
        assertEquals(1, saved.size)

        // A fresh instance with saved URLs skips uploading again.
        val reloaded = DiscordCovers(
            upload = { _, _ -> error("Should reuse saved upload") },
            readLocal = { pngBytes },
            saved = saved,
        )
        assertEquals("https://files.catbox.moe/abc123.png", reloaded.find(song("Butter", "Penne Lane", "Basil")))
    }

    @Test fun retriesUploadAfterFailureAndIgnoresBadUrls() {
        val bytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        var response: () -> String = { throw IOException("offline") }
        val uploader = DiscordCovers(
            get = { JSONObject().put("results", JSONArray()).toString() },
            upload = { _, _ -> response() },
            readLocal = { bytes },
        )
        val s = song("Track 1", "", "Album")
        assertNull(uploader.find(s))

        response = { "http://not-https.example/a.jpg" }
        assertNull(uploader.find(s))

        response = { "https://files.catbox.moe/" + "x".repeat(260) }
        assertNull(uploader.find(s))

        response = { "https://files.catbox.moe/good.jpg" }
        assertEquals("https://files.catbox.moe/good.jpg", uploader.find(s))
    }

    @Test fun detectsImageFormats() {
        assertEquals("png" to "image/png", DiscordCovers.imageType(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)))
        assertEquals("webp" to "image/webp", DiscordCovers.imageType("RIFF1234WEBP".toByteArray(Charsets.US_ASCII)))
        assertEquals("gif" to "image/gif", DiscordCovers.imageType("GIF89a".toByteArray(Charsets.US_ASCII)))
        assertEquals("jpg" to "image/jpeg", DiscordCovers.imageType(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())))
    }
}
