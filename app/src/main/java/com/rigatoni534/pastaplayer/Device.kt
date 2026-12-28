package com.rigatoni534.pastaplayer

import android.os.Build
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** What the app is running on, for the few places that differ. The PC version has its own. */
object Device {
    const val isPc = false

    /** What to call it: "on your phone". */
    val name: String get() = if (isTv) "TV" else "phone"

    /** The TV app (:tv) is made from this same code. */
    val isTv = BuildConfig.APPLICATION_ID.endsWith(".tv")

    val system: String get() = "Android ${Build.VERSION.RELEASE}"
}

/** Settings about where music is found. Android looks everywhere by itself. */
@Suppress("UnusedReceiverParameter")
internal fun LazyListScope.musicPlaces() = Unit

/** How loud the app is. Phones have buttons for that. */
@Suppress("UNUSED_PARAMETER")
@Composable
internal fun VolumeBar(modifier: Modifier = Modifier, small: Boolean = false) = Unit
