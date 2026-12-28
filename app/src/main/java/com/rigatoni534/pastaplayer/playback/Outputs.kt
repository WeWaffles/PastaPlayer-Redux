package com.rigatoni534.pastaplayer.playback

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRouter2
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer

/** What the sound can come out of, and picking one. The PC version has its own. */
object Outputs {
    /** What's connected. Compose state. */
    var all by mutableStateOf<List<Output>>(emptyList())
        private set
    /** The one that was picked, or null to leave it to the phone. */
    var chosen by mutableStateOf<String?>(null)
        private set

    private var manager: AudioManager? = null
    private var devices = emptyMap<String, AudioDeviceInfo>()

    private val watcher = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) = read()
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) = read()
    }

    /** Starts keeping [all] up to date. */
    fun watch(context: Context) {
        if (manager != null) return
        manager = context.applicationContext.getSystemService(AudioManager::class.java)?.also {
            it.registerAudioDeviceCallback(watcher, Handler(Looper.getMainLooper()))
        }
        read()
    }

    private fun read() {
        val found = LinkedHashMap<String, AudioDeviceInfo>()
        val list = ArrayList<Output>()
        for (device in manager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty()) {
            val kind = kindOf(device.type) ?: continue
            val name = when (device.type) {
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "This phone"
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Headphones"
                else -> device.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Another output"
            }
            val id = "${device.type}:$name"
            if (found.put(id, device) == null) list += Output(id, name, kind)
        }
        devices = found
        all = list
        // Gone: back to whatever the phone picks.
        if (chosen != null && chosen !in found) choose(null) else apply()
    }

    private fun kindOf(type: Int): Output.Kind? = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_LINE_ANALOG, AudioDeviceInfo.TYPE_LINE_DIGITAL,
        AudioDeviceInfo.TYPE_DOCK, AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_ACCESSORY,
        -> Output.Kind.Speaker
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET -> Output.Kind.Headphones
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_HEARING_AID, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER -> Output.Kind.Bluetooth
        AudioDeviceInfo.TYPE_HDMI, AudioDeviceInfo.TYPE_HDMI_ARC, AudioDeviceInfo.TYPE_HDMI_EARC -> Output.Kind.Screen
        // The earpiece, phone calls and the like.
        else -> null
    }

    fun choose(id: String?) {
        chosen = id
        apply()
    }

    /** Puts the choice into the player (a new one, too: the service calls this when it starts). */
    @OptIn(UnstableApi::class)
    fun apply() {
        (LivePlayer.now as? ExoPlayer)?.setPreferredAudioDevice(chosen?.let(devices::get))
    }

    const val moreLabel = "More Bluetooth devices"

    /** Bluetooth devices that aren't connected yet: Android has a list of its own for those. */
    fun more(context: Context) {
        if (Build.VERSION.SDK_INT >= 34 && runCatching { MediaRouter2.getInstance(context).showSystemOutputSwitcher() }.getOrDefault(false)) return
        try {
            context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
        }
    }
}
