package com.rigatoni534.pastaplayer.sync

import android.content.Context
import android.util.Log
import com.rigatoni534.pastaplayer.PcFiles
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.concurrent.Executors
import javax.jmdns.JmDNS
import javax.jmdns.ServiceEvent
import javax.jmdns.ServiceInfo
import javax.jmdns.ServiceListener

/** Another device with PastaPlayer's sync on, on this network. */
data class Found(val id: String, val name: String, val kind: String, val address: String)

/** Finds other devices, and lets them find this one: mDNS, on every network the PC is on. */
object Nearby {
    /** Windows asks by itself, the first time (see the Sync page). */
    const val permission = ""
    fun allowed(@Suppress("UNUSED_PARAMETER") context: Context) = true

    fun name(@Suppress("UNUSED_PARAMETER") context: Context): String =
        System.getenv("COMPUTERNAME")?.takeIf { PcFiles.windows && it.isNotBlank() } ?: runCatching { InetAddress.getLocalHost().hostName.substringBefore('.') }.getOrDefault("PC")

    fun kind(@Suppress("UNUSED_PARAMETER") context: Context) = "pc"

    private const val Type = "_pastaplayer._tcp.local."
    // Starting and stopping take seconds: on a thread of their own, in order.
    private val line = Executors.newSingleThreadExecutor { Thread(it, "pasta-nearby").apply { isDaemon = true } }
    private var open = emptyList<JmDNS>()

    fun start(@Suppress("UNUSED_PARAMETER") context: Context, id: String, name: String, kind: String, port: Int, found: (Found) -> Unit) {
        line.execute {
            close()
            val listener = object : ServiceListener {
                override fun serviceAdded(e: ServiceEvent) = e.dns.requestServiceInfo(e.type, e.name)
                override fun serviceRemoved(e: ServiceEvent) = Unit
                override fun serviceResolved(e: ServiceEvent) {
                    val other = e.info.getPropertyString("id")?.takeIf { it.isNotEmpty() } ?: return
                    for (h in e.info.inet4Addresses.filter { it.isNearby() }) {
                        found(Found(other, e.info.getPropertyString("name") ?: e.name, e.info.getPropertyString("kind").orEmpty(), written(h, e.info.port)))
                    }
                }
            }
            open = networks().mapNotNull { address ->
                runCatching {
                    JmDNS.create(address, null).also {
                        it.registerService(ServiceInfo.create(Type, "PastaPlayer ${id.take(8)}", port, 0, 0, mapOf("id" to id, "name" to name.take(60), "kind" to kind)))
                        it.addServiceListener(Type, listener)
                    }
                }.onFailure { Log.w("Nearby", "Can't be found on $address", it) }.getOrNull()
            }
        }
    }

    private fun networks(): List<InetAddress> = runCatching {
        NetworkInterface.getNetworkInterfaces().asSequence().filter { it.isUp && !it.isLoopback && it.supportsMulticast() }
            .mapNotNull { n -> n.inetAddresses.asSequence().firstOrNull { it is Inet4Address && it.isNearby() } }.take(6).toList()
    }.getOrDefault(emptyList())

    fun stop() = line.execute(::close)

    private fun close() {
        open.forEach { runCatching { it.close() } }
        open = emptyList()
    }
}
