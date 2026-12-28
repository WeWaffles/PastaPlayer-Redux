package com.rigatoni534.pastaplayer.update

import kotlin.test.Test
import kotlin.test.assertEquals

/** What's on a GitHub release, and which of it each app takes. */
class UpdateFileTest {
    private val files = listOf("PastaPlayer-TV-1.0.0.apk", "PastaPlayer-1.0.0.apk", "PastaPlayer-1.0.0.msi", "notes.txt")

    @Test fun phonesAndTvsTakeTheirOwn() {
        assertEquals(listOf("PastaPlayer-1.0.0.apk"), files.filter { Updater.isOurs(it, tv = false) })
        assertEquals(listOf("PastaPlayer-TV-1.0.0.apk"), files.filter { Updater.isOurs(it, tv = true) })
        assertEquals(true, Updater.isOurs("PastaPlayer-Experimental-v3.apk", tv = false))
    }
}
