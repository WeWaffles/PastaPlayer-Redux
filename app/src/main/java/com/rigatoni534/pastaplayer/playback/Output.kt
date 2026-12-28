package com.rigatoni534.pastaplayer.playback

import androidx.annotation.DrawableRes
import com.rigatoni534.pastaplayer.R

/** Somewhere sound can come out of. */
data class Output(val id: String, val name: String, val kind: Kind) {
    enum class Kind(@param:DrawableRes val icon: Int) {
        Speaker(R.drawable.ms_speaker),
        Headphones(R.drawable.ms_headphones),
        Bluetooth(R.drawable.ms_bluetooth),
        Screen(R.drawable.ms_tv),
    }
}
