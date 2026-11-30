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

    fun open(url: String): HttpURLConnection {
        val u = URL(url)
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
            val text = c.inputStream.bufferedReader().use { it.readText() }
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

    data class Packet(val type: Int, val sequence: Int, val data: ByteArray, val size: Int)

    /**
     * Returns the next packet, or null at end of stream. On corrupt data the parser pushes the
     * bytes back and advances one byte at a time, so a valid header is never skipped.
     */
    fun next(buffer: ByteArray? = null): Packet? {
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
                val buf = if (buffer != null && buffer.size >= size) buffer else ByteArray(size)
                din.readFully(buf, 0, size)
                if (padding > 0) din.skipBytes(padding)
                return Packet(type, seq, buf, size)
            }
        } catch (_: EOFException) {
            return null
        }
    }
}
