package com.rigatoni534.pastaplayer

import org.junit.Assert.assertEquals
import org.junit.Test
import java.awt.Point
import java.awt.Rectangle

class MiniPlayerTest {
    // A 1920 by 1080 screen with a taskbar of 40.
    private val room = Rectangle(0, 0, 1920, 1040)

    @Test
    fun `it sits over the icon, on the taskbar`() = assertEquals(Point(1300, 640), besides(Point(1500, 1060), room, 400, 400))

    @Test
    fun `it stays on the screen next to the corner`() = assertEquals(Point(1520, 640), besides(Point(1900, 1060), room, 400, 400))

    @Test
    fun `it hangs from a taskbar at the top, on another screen`() =
        assertEquals(Point(-400, 40), besides(Point(-10, 20), Rectangle(-1920, 40, 1920, 1040), 400, 400))
}
