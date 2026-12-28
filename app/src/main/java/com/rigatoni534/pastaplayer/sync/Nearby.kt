package com.rigatoni534.pastaplayer.sync

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.provider.Settings
import android.util.Log

/** Another device with PastaPlayer's sync on, on this network. */
data class Found(val id: String, val name: String, val kind: String, val address: String)

/**
 * Finds other devices, and lets them find this one, with the phone's own mDNS. The PC version has
 * its own. Only touched from the main thread, except for what the phone calls back.
 */
object Nearby {
    /** From Android 17 on, talking to other devices on the network has to be allowed. */
    const val permission = Manifest.permission.ACCESS_LOCAL_NETWORK
    fun allowed(context: Context) = Build.VERSION.SDK_INT < 37 || context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    /** What this device is called, until the user says otherwise. */
    fun name(context: Context): String =
        Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)?.takeIf { it.isNotBlank() } ?: Build.MODEL

    fun kind(context: Context) = if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)) "tv" else "phone"

    private const val Type = "_pastaplayer._tcp"
    private var manager: NsdManager? = null
    private var telling: NsdManager.RegistrationListener? = null
    private var looking: Looking? = null

    fun start(context: Context, id: String, name: String, kind: String, port: Int, found: (Found) -> Unit) {
        stop()
        val nsd = context.applicationContext.getSystemService(NsdManager::class.java) ?: return
        manager = nsd
        val info = NsdServiceInfo().apply {
            // Not the device's own name: Android 14 won't announce two things by one name, whatever they are, and
            // Google TV already goes by it. That name's in "name".
            serviceName = "PastaPlayer ${id.take(8)}"
            serviceType = Type
            setPort(port)
            setAttribute("id", id)
            setAttribute("name", name.take(60))
            setAttribute("kind", kind)
        }
        telling = Telling().also { l -> runCatching { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, l) }.onFailure { telling = null } }
        looking = Looking(nsd, found).also { l -> runCatching { nsd.discoverServices(Type, NsdManager.PROTOCOL_DNS_SD, l) }.onFailure { looking = null } }
    }

    fun stop() {
        val nsd = manager ?: return
        telling?.let { runCatching { nsd.unregisterService(it) } }
        looking?.let {
            it.stopped = true
            runCatching { nsd.stopServiceDiscovery(it) }
        }
        telling = null
        looking = null
        manager = null
    }

    private class Telling : NsdManager.RegistrationListener {
        override fun onServiceRegistered(info: NsdServiceInfo) = Unit
        override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
        override fun onUnregistrationFailed(info: NsdServiceInfo, error: Int) = Unit
        override fun onRegistrationFailed(info: NsdServiceInfo, error: Int) { Log.w("Nearby", "Others can't find this device ($error)") }
    }

    private class Looking(private val nsd: NsdManager, private val found: (Found) -> Unit) : NsdManager.DiscoveryListener {
        @Volatile var stopped = false
        // Older phones can only look into one at a time.
        private val waiting = ArrayDeque<NsdServiceInfo>()
        private var busy = false

        override fun onDiscoveryStarted(type: String) = Unit
        override fun onDiscoveryStopped(type: String) = Unit
        override fun onStopDiscoveryFailed(type: String, error: Int) = Unit
        override fun onStartDiscoveryFailed(type: String, error: Int) { Log.w("Nearby", "Can't look for others ($error)") }
        override fun onServiceLost(info: NsdServiceInfo) = Unit

        override fun onServiceFound(info: NsdServiceInfo) {
            synchronized(waiting) { waiting.addLast(info) }
            next()
        }

        private fun next() {
            val info = synchronized(waiting) {
                if (busy || stopped || waiting.isEmpty()) return
                busy = true
                waiting.removeAt(0)
            }
            @Suppress("DEPRECATION")
            runCatching { nsd.resolveService(info, Reading()) }.onFailure { done() }
        }

        private fun done() {
            synchronized(waiting) { busy = false }
            next()
        }

        private inner class Reading : NsdManager.ResolveListener {
            override fun onResolveFailed(info: NsdServiceInfo, error: Int) = done()

            @SuppressLint("NewApi")
            override fun onServiceResolved(info: NsdServiceInfo) {
                fun text(key: String) = info.attributes[key]?.let { String(it) }.orEmpty()
                @Suppress("DEPRECATION")
                val hosts = if (Build.VERSION.SDK_INT >= 34) info.hostAddresses else listOfNotNull(info.host)
                val id = text("id")
                if (id.isNotEmpty() && !stopped) for (h in hosts.filter { it.isNearby() }.sortedBy { it.address.size }.take(3)) {
                    found(Found(id, text("name").ifEmpty { info.serviceName }, text("kind"), written(h, info.port)))
                }
                done()
            }
        }
    }
}
