package app.scai.core.net

import java.io.IOException
import java.io.InputStream
import java.net.URL

/**
 * Rules for SCAI's plain-HTTP traffic (Sony Camera Remote API, SSDP device descriptions).
 *
 * Android blocks cleartext HTTP by default; the Remote API has no HTTPS, so SCAI's network security
 * config permits cleartext and this guard limits it in code to **IP literals on a local network**
 * (private, link-local or loopback). A URL a device on the network hands back (SSDP location,
 * postview or live-view URL) is checked too, so a spoofed reply cannot point SCAI at an internet host.
 * Host names are refused without a DNS lookup.
 */
object LocalAddress {

    /** True for an IPv4 literal in 10/8, 172.16/12, 192.168/16, 169.254/16, 127/8, or an IPv6 loopback, link-local or unique-local literal. */
    fun isLocalLiteral(host: String?): Boolean {
        val h = host?.trim()?.removePrefix("[")?.removeSuffix("]") ?: return false
        if (h.isEmpty()) return false
        ipv4(h)?.let { (a, b) ->
            return a == 10 || a == 127 || (a == 172 && b in 16..31) || (a == 192 && b == 168) || (a == 169 && b == 254)
        }
        if (':' in h && h.all { it.isLetterOrDigit() || it == ':' || it == '.' || it == '%' }) {
            val l = h.lowercase().substringBefore('%')
            return l == "::1" || l.startsWith("fe8") || l.startsWith("fe9") || l.startsWith("fea") || l.startsWith("feb") ||
                l.startsWith("fc") || l.startsWith("fd")
        }
        return false
    }

    /** First two octets of a dotted-quad IPv4 literal, or null. */
    private fun ipv4(h: String): Pair<Int, Int>? {
        val parts = h.split('.')
        if (parts.size != 4) return null
        val n = parts.map { p -> if (p.isEmpty() || p.length > 3 || !p.all(Char::isDigit)) return null else p.toInt() }
        if (n.any { it > 255 }) return null
        return n[0] to n[1]
    }

    /** Throws [SecurityException] unless [url] is http(s) to a local IP literal. */
    fun requireLocalHttp(url: String): URL {
        val u = runCatching { URL(url) }.getOrElse { throw SecurityException("Not a valid camera address: $url") }
        if (u.protocol != "http" && u.protocol != "https") throw SecurityException("Unsupported scheme ${u.protocol} for a camera address")
        if (!isLocalLiteral(u.host)) throw SecurityException("Refusing ${u.host}: SCAI only talks plain HTTP to cameras on the local network")
        return u
    }

    /** Reads at most [max] bytes as text; a larger reply is an error rather than a memory spike. */
    fun readTextBounded(input: InputStream, max: Int): String {
        val buf = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        while (true) {
            val n = input.read(chunk)
            if (n < 0) break
            if (buf.size() + n > max) throw IOException("Reply larger than ${max / 1024} KB")
            buf.write(chunk, 0, n)
        }
        return buf.toString(Charsets.UTF_8.name())
    }

    /** JSON replies of the Remote API are small; 2 MB is far above any documented reply. */
    const val MAX_JSON_BYTES = 2 * 1024 * 1024
    const val MAX_DESCRIPTION_BYTES = 512 * 1024
}
