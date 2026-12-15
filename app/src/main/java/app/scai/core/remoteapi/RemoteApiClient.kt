package app.scai.core.remoteapi

import android.net.Network
import org.json.JSONArray
import org.json.JSONObject
import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger

class RemoteApiException(val code: Int, message: String) : Exception("$message (Remote API error $code)")

/** JSON-RPC client for the Sony Camera Remote API (ScalarWebAPI). */
class RemoteApiClient(val base: String, private val network: Network?) {
    private val ids = AtomicInteger(1)

    init { app.scai.core.net.LocalAddress.requireLocalHttp(base) }

    /** Opens [url] (the API base or a URL the camera returned) after checking it points at a local camera address. */
    fun open(url: String): HttpURLConnection {
        val u = app.scai.core.net.LocalAddress.requireLocalHttp(url)
        return (network?.openConnection(u) ?: u.openConnection()) as HttpURLConnection
    }

    /** Calls [method] on the given service ("camera", "avContent", "system"). Returns the result array. */
    fun call(service: String, method: String, params: JSONArray = JSONArray(), version: String = "1.0", timeoutMs: Int = 10_000): JSONArray {
        val body = JSONObject()
            .put("method", method).put("params", params).put("id", ids.getAndIncrement()).put("version", version)
        val c = open("$base/$service")
        try {
            c.requestMethod = "POST"
            c.doOutput = true
            c.connectTimeout = 4000
            c.readTimeout = timeoutMs
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val text = c.inputStream.use { app.scai.core.net.LocalAddress.readTextBounded(it, app.scai.core.net.LocalAddress.MAX_JSON_BYTES) }
            val json = JSONObject(text)
            json.optJSONArray("error")?.let { err ->
                throw RemoteApiException(err.optInt(0), err.optString(1, method))
            }
            return json.optJSONArray("result") ?: json.optJSONArray("results") ?: JSONArray()
        } finally {
            c.disconnect()
        }
    }

    fun camera(method: String, vararg params: Any?, version: String = "1.0", timeoutMs: Int = 10_000): JSONArray {
        val arr = JSONArray(); params.forEach { arr.put(it) }
        return call("camera", method, arr, version, timeoutMs)
    }

    fun avContent(method: String, vararg params: Any?, version: String = "1.0"): JSONArray {
        val arr = JSONArray(); params.forEach { arr.put(it) }
        return call("avContent", method, arr, version)
    }

    companion object {
        const val ERR_LONG_SHOOTING = 40403
        const val ERR_NOT_AVAILABLE_NOW = 1
        const val ERR_ILLEGAL_REQUEST = 5
        const val ERR_NO_SUCH_METHOD = 12
    }
}

/**
 * Parser for the Remote API live view stream.
 * Each packet: 8-byte common header (0xFF, payload type, u16 sequence, u32 timestamp),
 * 128-byte payload header (start code 24 35 68 79, u24 data size, u8 padding size, ...),
 * then [data size] bytes of JPEG (type 0x01) or frame information (type 0x02) and padding.
 */
class LiveviewStreamParser(input: InputStream) {
    private val pin = java.io.PushbackInputStream(input, 256)
    private val din = DataInputStream(pin)
    private val common = ByteArray(8)
    private val payloadHeader = ByteArray(128)

    /** [header] is the 128-byte payload header (needed for frame-information packets). */
    data class Packet(val type: Int, val sequence: Int, val data: ByteArray, val size: Int, val header: ByteArray? = null)

    /**
     * Returns the next packet, or null at end of stream. On corrupt data the parser pushes the
     * bytes back and advances one byte at a time, so a valid header is never skipped.
     */
    fun next(buffer: ByteArray? = null): Packet? = next { size -> if (buffer != null && buffer.size >= size) buffer else ByteArray(size) }

    /** Like [next], with the payload array supplied by [alloc] (called with the payload size). */
    fun next(alloc: (Int) -> ByteArray): Packet? {
        try {
            while (true) {
                din.readFully(common)
                val type = common[1].toInt() and 0xFF
                if (common[0] != 0xFF.toByte() || (type != 0x01 && type != 0x02)) { pin.unread(common, 1, 7); continue }
                din.readFully(payloadHeader)
                if (payloadHeader[0] != 0x24.toByte() || payloadHeader[1] != 0x35.toByte() ||
                    payloadHeader[2] != 0x68.toByte() || payloadHeader[3] != 0x79.toByte()
                ) {
                    pin.unread(payloadHeader); pin.unread(common, 1, 7); continue
                }
                val seq = ((common[2].toInt() and 0xFF) shl 8) or (common[3].toInt() and 0xFF)
                val size = ((payloadHeader[4].toInt() and 0xFF) shl 16) or
                    ((payloadHeader[5].toInt() and 0xFF) shl 8) or (payloadHeader[6].toInt() and 0xFF)
                val padding = payloadHeader[7].toInt() and 0xFF
                val buf = alloc(size)
                din.readFully(buf, 0, size)
                if (padding > 0) din.skipBytes(padding)
                return Packet(type, seq, buf, size, if (type == 0x02) payloadHeader.copyOf() else null)
            }
        } catch (_: EOFException) {
            return null
        }
    }
}

/**
 * Frame-information packets of the Remote API live view stream (payload type 0x02), enabled with
 * `setLiveviewFrameInfo`. Layout per Sony's Camera Remote API reference: payload header bytes
 * 8–9 data version, 10–11 frame count, 12–13 single frame size (big-endian); each frame is
 * top-left x/y and bottom-right x/y (u16, 0–10000), category, status, additional status.
 */
object LiveviewFrameInfo {
    fun parse(header: ByteArray, data: ByteArray, size: Int): List<app.scai.core.camera.FocusFrame> {
        if (header.size < 14) return emptyList()
        fun u16(b: ByteArray, o: Int) = ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)
        val count = u16(header, 10)
        val frameSize = u16(header, 12)
        if (frameSize < 11 || count <= 0 || count * frameSize > size) return emptyList()
        val out = ArrayList<app.scai.core.camera.FocusFrame>(count)
        for (i in 0 until count) {
            val o = i * frameSize
            val l = u16(data, o) / 10000f; val t = u16(data, o + 2) / 10000f
            val r = u16(data, o + 4) / 10000f; val b = u16(data, o + 6) / 10000f
            val category = data[o + 8].toInt() and 0xFF
            val status = data[o + 9].toInt() and 0xFF
            if (category == 0 || status == 0 || r <= l || b <= t || r > 1.0001f || b > 1.0001f) continue
            val kind = when (category) {
                0x01 -> app.scai.core.camera.FocusFrameKind.CONTRAST_AF
                0x04 -> app.scai.core.camera.FocusFrameKind.PHASE_AF
                0x05 -> app.scai.core.camera.FocusFrameKind.FACE
                0x06 -> app.scai.core.camera.FocusFrameKind.TRACKING
                else -> app.scai.core.camera.FocusFrameKind.OTHER
            }
            out += app.scai.core.camera.FocusFrame(l, t, r, b, kind, focused = status == 0x04, main = status == 0x02 || status == 0x04)
        }
        return out
    }
}
