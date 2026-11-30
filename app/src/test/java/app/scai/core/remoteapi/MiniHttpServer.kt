package app.scai.core.remoteapi

import java.io.BufferedInputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/** Minimal HTTP/1.1 server for tests (one request per connection). */
class MiniHttpServer(private val handler: (path: String, body: ByteArray, out: Response) -> Unit) : AutoCloseable {
    private val server = ServerSocket(0)
    val port get() = server.localPort

    class Response(private val out: OutputStream) {
        fun send(body: ByteArray, contentType: String = "application/json") {
            out.write("HTTP/1.1 200 OK\r\nContent-Type: $contentType\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
            out.write(body); out.flush()
        }
        /** Streams without Content-Length (like a live view stream). */
        fun stream(block: (OutputStream) -> Unit) {
            out.write("HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nConnection: close\r\n\r\n".toByteArray())
            block(out); out.flush()
        }
    }

    init {
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val s = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { runCatching { serve(s) }; runCatching { s.close() } }
            }
        }
    }

    private fun serve(s: Socket) {
        val input = BufferedInputStream(s.getInputStream())
        fun line(): String { val sb = StringBuilder(); while (true) { val c = input.read(); if (c < 0 || c == '\n'.code) break; if (c != '\r'.code) sb.append(c.toChar()) }; return sb.toString() }
        val request = line()
        var length = 0
        while (true) { val h = line(); if (h.isEmpty()) break; if (h.startsWith("Content-Length:", true)) length = h.substringAfter(':').trim().toInt() }
        val body = ByteArray(length); var off = 0
        while (off < length) { val n = input.read(body, off, length - off); if (n < 0) break; off += n }
        handler(request.split(' ').getOrElse(1) { "/" }, body, Response(s.getOutputStream()))
    }

    override fun close() = server.close()
}
