package app.scai.core.remoteapi

import android.net.Network
import app.scai.core.compat.CameraDatabase
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import java.net.URL

/** A camera found on the local network. */
data class DiscoveredCamera(
    val host: String,
    val friendlyName: String,
    val modelName: String,
    /** Camera Remote API endpoint, e.g. http://192.168.122.1:8080/sony (null if not offered). */
    val remoteApiBase: String?,
    /** True when the camera advertises PTP/IP (Sony "PC Remote" over Wi-Fi). */
    val ptpIp: Boolean,
    val location: String,
) {
    /** The model. Sony cameras write it as their friendly name, and "SonyImagingDevice" as the model name. */
    val camera: String get() = listOf(modelName, friendlyName).firstOrNull { CameraDatabase.find(it) != null }
        ?: friendlyName.ifBlank { modelName.ifBlank { "Sony camera" } }
}

/** SSDP (UPnP) discovery for Sony cameras. */
object SsdpDiscovery {
    const val ST_SCALAR_WEB_API = "urn:schemas-sony-com:service:ScalarWebAPI:1"
    const val ST_PTP_IP = "urn:microsoft-com:service:MtpNullService:1"
    private const val ADDRESS = "239.255.255.250"
    private const val PORT = 1900

    private fun request(st: String) = (
        "M-SEARCH * HTTP/1.1\r\n" +
            "HOST: $ADDRESS:$PORT\r\n" +
            "MAN: \"ssdp:discover\"\r\n" +
            "MX: 2\r\n" +
            "ST: $st\r\n\r\n"
        ).toByteArray()

    /** Blocking; call from an IO dispatcher. [via] is the interface to ask on when the cameras are on no network Android lists, as on the phone's own hotspot. */
    fun search(network: Network?, timeoutMs: Int = 3500, via: NetworkInterface? = null): List<DiscoveredCamera> {
        val locations = LinkedHashMap<String, MutableSet<String>>()
        (if (via == null) DatagramSocket(null) else MulticastSocket(null).apply { networkInterface = via }).use { socket ->
            socket.reuseAddress = true
            socket.bind(InetSocketAddress(0))
            network?.bindSocket(socket)
            socket.soTimeout = 500
            val group = InetAddress.getByName(ADDRESS)
            repeat(2) {
                for (st in listOf(ST_SCALAR_WEB_API, ST_PTP_IP, "ssdp:all")) {
                    val b = request(st)
                    socket.send(DatagramPacket(b, b.size, group, PORT))
                }
            }
            val buf = ByteArray(2048)
            val deadline = System.currentTimeMillis() + timeoutMs
            while (System.currentTimeMillis() < deadline) {
                try {
                    val p = DatagramPacket(buf, buf.size)
                    socket.receive(p)
                    val text = String(p.data, 0, p.length)
                    val headers = text.split("\r\n").mapNotNull { line ->
                        val i = line.indexOf(':'); if (i <= 0) null else line.substring(0, i).trim().uppercase() to line.substring(i + 1).trim()
                    }.toMap()
                    val loc = headers["LOCATION"] ?: continue
                    val st = headers["ST"] ?: headers["NT"] ?: ""
                    locations.getOrPut(loc) { mutableSetOf() } += st
                } catch (_: SocketTimeoutException) {
                }
            }
        }
        val out = LinkedHashMap<String, DiscoveredCamera>()
        for ((loc, sts) in locations) {
            val desc = runCatching { fetch(network, loc) }.getOrNull() ?: continue
            val cam = parseDescription(loc, desc, sts) ?: continue
            val prev = out[cam.host]
            out[cam.host] = if (prev == null) cam else prev.copy(
                remoteApiBase = prev.remoteApiBase ?: cam.remoteApiBase,
                ptpIp = prev.ptpIp || cam.ptpIp,
                modelName = prev.modelName.ifBlank { cam.modelName },
            )
        }
        return out.values.toList()
    }

    fun fetch(network: Network?, url: String): String {
        val u = app.scai.core.net.LocalAddress.requireLocalHttp(url)
        val c = (network?.openConnection(u) ?: u.openConnection()) as HttpURLConnection
        c.connectTimeout = 3000; c.readTimeout = 4000
        return try { c.inputStream.use { app.scai.core.net.LocalAddress.readTextBounded(it, app.scai.core.net.LocalAddress.MAX_DESCRIPTION_BYTES) } } finally { c.disconnect() }
    }

    private fun tag(xml: String, name: String): String? =
        Regex("<(?:[A-Za-z0-9_]+:)?$name>([^<]*)</(?:[A-Za-z0-9_]+:)?$name>").find(xml)?.groupValues?.get(1)?.trim()

    fun parseDescription(location: String, xml: String, sts: Set<String>): DiscoveredCamera? {
        val manufacturer = tag(xml, "manufacturer") ?: ""
        val isSony = manufacturer.contains("Sony", true) || xml.contains("schemas-sony-com", true)
        if (!isSony) return null
        val host = runCatching { URL(location).host }.getOrDefault("")
        // There may be several services (camera, guide, avContent); take the camera's action list URL.
        var api: String? = null
        Regex("<(?:av:)?X_ScalarWebAPI_Service>(.*?)</(?:av:)?X_ScalarWebAPI_Service>", RegexOption.DOT_MATCHES_ALL)
            .findAll(xml).forEach { m ->
                val block = m.groupValues[1]
                if (tag(block, "X_ScalarWebAPI_ServiceType") == "camera") api = tag(block, "X_ScalarWebAPI_ActionList_URL")
            }
        if (api == null) api = tag(xml, "X_ScalarWebAPI_ActionList_URL")
        val ptp = sts.any { it.contains("MtpNullService", true) } || xml.contains("MtpNullService", true)
        return DiscoveredCamera(
            host = host,
            friendlyName = tag(xml, "friendlyName") ?: "",
            modelName = tag(xml, "modelName") ?: "",
            remoteApiBase = api?.trimEnd('/'),
            ptpIp = ptp,
            location = location,
        )
    }
}
