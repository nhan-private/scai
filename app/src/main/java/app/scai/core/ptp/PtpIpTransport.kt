package app.scai.core.ptp

import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import javax.net.SocketFactory

/**
 * PTP/IP (CIPA DC-005) client: command channel + event channel on TCP 15740.
 * Used for Sony "PC Remote" over Wi-Fi. Cameras that enforce Sony's newer
 * "Access Authentication" (SSH-based) reject this handshake; the caller reports that clearly.
 */
class PtpIpTransport private constructor(
    private val host: String,
    private val cmd: Socket,
    private val evt: Socket,
    val connectionNumber: Long,
    val responderName: String,
) : PtpTransport {

    override val description = "PTP/IP $host ($responderName)"
    override val linkSpeed: LinkSpeed get() = LinkSpeed.WIFI
    override val linkInfo: String get() = "TCP ${cmd.inetAddress?.hostAddress}:${cmd.port} (PTP/IP, no authentication)"
    @Volatile private var open = true
    override val isOpen get() = open && !cmd.isClosed

    private val cmdIn = DataInputStream(BufferedInputStream(cmd.getInputStream(), 256 * 1024))
    private val cmdOut: OutputStream = cmd.getOutputStream()
    private val evtIn = DataInputStream(BufferedInputStream(evt.getInputStream()))
    private val evtOut: OutputStream = evt.getOutputStream()
    private var tid = 1
    private val chunk = ByteArray(256 * 1024)

    override fun resetTransactions() { tid = 1 }

    override fun transaction(op: Int, params: LongArray, dataOut: ByteArray?, sink: PtpDataSink?, timeoutMs: Int): PtpResponse {
        check(isOpen) { "PTP/IP transport closed" }
        val id = if (op == PtpOp.OpenSession) 0 else tid++
        cmd.soTimeout = timeoutMs
        // Operation Request
        val req = ByteBuffer.allocate(18 + params.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        req.putInt(18 + params.size * 4).putInt(TYPE_OPERATION_REQUEST)
            .putInt(if (dataOut != null) 2 else 1).putShort(op.toShort()).putInt(id)
        params.forEach { req.putInt(it.toInt()) }
        cmdOut.write(req.array())
        if (dataOut != null) {
            val start = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN)
            start.putInt(20).putInt(TYPE_START_DATA).putInt(id).putLong(dataOut.size.toLong())
            cmdOut.write(start.array())
            val end = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
            end.putInt(12 + dataOut.size).putInt(TYPE_END_DATA).putInt(id)
            cmdOut.write(end.array())
            cmdOut.write(dataOut)
        }
        cmdOut.flush()

        while (true) {
            val len = readIntLE(cmdIn)
            val type = readIntLE(cmdIn)
            val body = len - 8
            when (type) {
                TYPE_START_DATA -> {
                    readIntLE(cmdIn) // tid
                    val total = readLongLE(cmdIn)
                    sink?.begin(total)
                }
                TYPE_DATA, TYPE_END_DATA -> {
                    readIntLE(cmdIn) // tid
                    pump(cmdIn, body - 4, sink)
                }
                TYPE_OPERATION_RESPONSE -> {
                    val code = readShortLE(cmdIn)
                    val rtid = readIntLE(cmdIn)
                    val np = ((body - 6) / 4).coerceIn(0, 5)
                    val p = LongArray(np) { readIntLE(cmdIn).toLong() and 0xFFFFFFFFL }
                    val rest = body - 6 - np * 4
                    if (rest > 0) cmdIn.skipBytes(rest)
                    return PtpResponse(code, rtid, p)
                }
                TYPE_PROBE_REQUEST -> { cmdIn.skipBytes(body); sendProbeResponse(cmdOut) }
                else -> cmdIn.skipBytes(body)
            }
        }
    }

    private fun pump(input: InputStream, length: Int, sink: PtpDataSink?) {
        var left = length
        while (left > 0) {
            val n = input.read(chunk, 0, minOf(chunk.size, left))
            if (n < 0) throw PtpException("PTP/IP connection closed during data phase")
            sink?.write(chunk, 0, n)
            left -= n
        }
    }

    override fun pollEvent(timeoutMs: Int): PtpEventData? {
        if (!isOpen) return null
        return try {
            evt.soTimeout = timeoutMs
            val len = readIntLE(evtIn)
            val type = readIntLE(evtIn)
            val body = len - 8
            when (type) {
                TYPE_EVENT -> {
                    val code = readShortLE(evtIn)
                    val id = readIntLE(evtIn)
                    val np = ((body - 6) / 4).coerceIn(0, 3)
                    val p = LongArray(np) { readIntLE(evtIn).toLong() and 0xFFFFFFFFL }
                    val rest = body - 6 - np * 4
                    if (rest > 0) evtIn.skipBytes(rest)
                    PtpEventData(code, id, p)
                }
                TYPE_PROBE_REQUEST -> { evtIn.skipBytes(body); synchronized(evtOut) { sendProbeResponse(evtOut) }; null }
                else -> { evtIn.skipBytes(body); null }
            }
        } catch (_: SocketTimeoutException) {
            null
        }
    }

    override fun close() {
        if (!open) return
        open = false
        runCatching { evt.close() }
        runCatching { cmd.close() }
    }

    companion object {
        const val PORT = 15740
        private const val TYPE_INIT_COMMAND_REQUEST = 1
        private const val TYPE_INIT_COMMAND_ACK = 2
        private const val TYPE_INIT_EVENT_REQUEST = 3
        private const val TYPE_INIT_EVENT_ACK = 4
        private const val TYPE_INIT_FAIL = 5
        private const val TYPE_OPERATION_REQUEST = 6
        private const val TYPE_OPERATION_RESPONSE = 7
        private const val TYPE_EVENT = 8
        private const val TYPE_START_DATA = 9
        private const val TYPE_DATA = 10
        private const val TYPE_END_DATA = 12
        private const val TYPE_PROBE_REQUEST = 13
        private const val TYPE_PROBE_RESPONSE = 14

        private fun sendProbeResponse(out: OutputStream) {
            val b = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putInt(8).putInt(TYPE_PROBE_RESPONSE)
            out.write(b.array()); out.flush()
        }

        private fun readIntLE(i: DataInputStream): Int = Integer.reverseBytes(i.readInt())
        private fun readShortLE(i: DataInputStream): Int = (java.lang.Short.reverseBytes(i.readShort()).toInt() and 0xFFFF)
        private fun readLongLE(i: DataInputStream): Long = java.lang.Long.reverseBytes(i.readLong())

        /** A stable GUID per installation so the camera remembers the pairing. */
        fun guidBytes(uuid: UUID): ByteArray = ByteBuffer.allocate(16)
            .putLong(uuid.mostSignificantBits).putLong(uuid.leastSignificantBits).array()

        fun connect(
            host: String,
            guid: UUID,
            friendlyName: String,
            socketFactory: SocketFactory = SocketFactory.getDefault(),
            port: Int = PORT,
            timeoutMs: Int = 8000,
        ): PtpIpTransport {
            val cmd = socketFactory.createSocket()
            cmd.tcpNoDelay = true
            cmd.keepAlive = true // detect a vanished camera network on idle links
            cmd.connect(InetSocketAddress(host, port), timeoutMs)
            // Pairing may require confirmation on the camera screen; allow time for that.
            cmd.soTimeout = 60_000
            val nameBytes = (friendlyName + "\u0000").toByteArray(Charsets.UTF_16LE)
            val initLen = 8 + 16 + nameBytes.size + 4
            val init = ByteBuffer.allocate(initLen).order(ByteOrder.LITTLE_ENDIAN)
            init.putInt(initLen).putInt(TYPE_INIT_COMMAND_REQUEST).put(guidBytes(guid)).put(nameBytes).putInt(0x00010000)
            cmd.getOutputStream().apply { write(init.array()); flush() }
            val ci = DataInputStream(cmd.getInputStream())
            val len = readIntLE(ci)
            val type = readIntLE(ci)
            if (type == TYPE_INIT_FAIL) {
                val reason = if (len >= 12) readIntLE(ci) else 0
                cmd.close()
                throw PtpException("Camera rejected the PTP/IP connection (reason 0x%08X). Check that remote control is enabled and access authentication is off.".format(reason))
            }
            if (type != TYPE_INIT_COMMAND_ACK) { cmd.close(); throw PtpException("Unexpected PTP/IP init reply type $type") }
            val connNo = readIntLE(ci).toLong() and 0xFFFFFFFFL
            ci.skipBytes(16)
            val rest = ByteArray(len - 8 - 4 - 16)
            ci.readFully(rest)
            val name = runCatching {
                val strBytes = rest.copyOf((rest.size - 4).coerceAtLeast(0))
                String(strBytes, Charsets.UTF_16LE).trimEnd('\u0000')
            }.getOrDefault("")

            val evt = socketFactory.createSocket()
            evt.tcpNoDelay = true
            evt.keepAlive = true
            evt.connect(InetSocketAddress(host, port), timeoutMs)
            val er = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).putInt(12).putInt(TYPE_INIT_EVENT_REQUEST).putInt(connNo.toInt())
            evt.getOutputStream().apply { write(er.array()); flush() }
            evt.soTimeout = timeoutMs
            val ei = DataInputStream(evt.getInputStream())
            val elen = readIntLE(ei)
            val etype = readIntLE(ei)
            if (etype != TYPE_INIT_EVENT_ACK) {
                evt.close(); cmd.close()
                throw PtpException("PTP/IP event channel rejected (type $etype)")
            }
            if (elen > 8) ei.skipBytes(elen - 8)
            return PtpIpTransport(host, cmd, evt, connNo, name)
        }
    }
}
