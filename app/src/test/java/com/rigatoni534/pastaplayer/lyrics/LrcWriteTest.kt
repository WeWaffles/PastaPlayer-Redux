package com.rigatoni534.pastaplayer.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals

/** Lyrics that go to another device as text come out the same there. */
class LrcWriteTest {
    private fun same(text: String) {
        val lyrics = LrcParser.parse(text, LyricsSource.Embedded)!!
        assertEquals(lyrics, LrcParser.parse(LrcParser.write(lyrics), LyricsSource.Embedded))
    }

    @Test fun lines() = same("[00:12.34]First line\n[00:15.00]Second line\n[01:20.5]After a while\n")
    @Test fun breaks() = same("[00:12.34]First\n[00:14.00]\n[00:30.00]Second\n[00:32.10]\n[00:33.00]Third\n[00:40.00]\n")
    @Test fun words() = same("[00:01.00]<00:01.00>One <00:01.50>two <00:02.123>three\n[00:05.00]<00:05.00>Four\n")
    @Test fun duets() = same("[00:01.00]v1: You\n[00:03.00]v2: Me\n[00:05.00]v1: You again\n")
    @Test fun plain() = same("No times\n\nA verse later\nAnd its end")
    @Test fun long() = same("[72:01.00]Late\n[72:05.00]Later")
}
