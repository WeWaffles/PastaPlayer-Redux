package com.rigatoni534.pastaplayer.playback

import androidx.media3.common.Player

/**
 * The player itself, while there is one: for what goes on with the app's screens closed, when
 * [PlayerController] isn't connected. Main thread only.
 */
object LivePlayer {
    var now: Player? = null
}
