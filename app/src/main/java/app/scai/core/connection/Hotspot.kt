package app.scai.core.connection

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

/**
 * The phone's own hotspot. Without a shared Wi-Fi network a camera can join that instead. Android does not tell apps that it
 * is on, and the phone is then on no Wi-Fi network itself. It shows as a network interface with a private address that
 * belongs to none of the networks Android lists.
 */
object Hotspot {
    data class Link(val name: String, val address: String, val itf: NetworkInterface? = null) {
        private val subnet = address.substringBeforeLast('.') + "."

        /** True when [host] is an address in the hotspot. Names are not looked up. */
        fun contains(host: String): Boolean = host.startsWith(subnet) && host.removePrefix(subnet).toIntOrNull() in 1..254

        /** Every address a device in the hotspot can have (Android gives out addresses of one /24 network). */
        fun others(): List<String> = neighbours(address, 24)
    }

    /** The other addresses in the network of [address], whose first [prefix] bits are the same for all. Of a larger network only the nearest 253. */
    fun neighbours(address: String, prefix: Int): List<String> {
        val own = address.split('.').fold(0) { n, part -> (n shl 8) or part.toInt() }
        val size = 1 shl (32 - prefix.coerceIn(24, 32))
        val first = own and -size
        return (first + 1 until first + size - 1).filter { it != own }.map { n -> listOf(24, 16, 8, 0).joinToString(".") { ((n ushr it) and 255).toString() } }
    }

    /** Interfaces phones use for their hotspot: wlan0/1/2, ap0, swlan0, softap0, wigig0, ap_br_wlan2. Not mobile data, USB, Bluetooth, VPN or Wi-Fi Direct. */
    private val names = Regex("^(ap|swlan|softap|wlan|wifi|wigig)[a-z0-9_-]*$")

    /** The hotspot, or null when it is off. [listed] are the interfaces of the networks Android lists. */
    fun find(listed: Set<String>): Link? = runCatching {
        pick(NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().filter { it.isUp && !it.isLoopback && !it.isPointToPoint }.mapNotNull { i ->
            i.inetAddresses.toList().firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress?.let { Link(i.name, it, i) }
        }, listed)
    }.getOrNull()

    internal fun pick(links: List<Link>, listed: Set<String>): Link? = links.firstOrNull { it.name !in listed && names.matches(it.name) }

    /** The addresses of [hosts] where something answers on [port]: about five seconds for 253. A question that got lost is asked again after one second. */
    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun answering(hosts: List<String>, port: Int, timeoutMs: Int = 1200): List<String> = coroutineScope {
        val io = Dispatchers.IO.limitedParallelism(64)
        hosts.map { h -> async(io) { h.takeIf { runCatching { Socket().use { s -> s.connect(InetSocketAddress(h, port), timeoutMs) } }.isSuccess } } }.awaitAll().filterNotNull()
    }
}
