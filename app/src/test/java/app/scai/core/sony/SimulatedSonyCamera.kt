package app.scai.core.sony

import app.scai.core.ptp.PtpFormat
import app.scai.core.ptp.PtpOp
import app.scai.core.ptp.PtpRc
import app.scai.core.ptp.PtpType
import app.scai.core.ptp.PtpValue
import app.scai.core.ptp.PtpWriter
import java.io.DataInputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlin.random.Random

/**
 * Test double: a PTP/IP responder that behaves like a Sony body in "PC Remote" mode, following
 * the same protocol description SCAI implements (libgphoto2's Sony PTP notes). It validates SCAI's
 * framing, session handling and capture/transfer logic end-to-end. It cannot prove that a real
 * camera behaves identically — that requires hardware testing.
 */
class SimulatedSonyCamera(private val twoEnumLists: Boolean = false) : AutoCloseable {
    private val server = ServerSocket(0)
    val port: Int get() = server.localPort

    data class StoredFile(val name: String, val bytes: ByteArray)

    val pending = ConcurrentLinkedDeque<StoredFile>()
    val delivered = CopyOnWriteArrayList<StoredFile>()
    val setCalls = CopyOnWriteArrayList<Pair<Int, Long>>()
    val buttonCalls = CopyOnWriteArrayList<Pair<Int, Int>>()
    @Volatile var iso = 400L
    @Volatile var saveDest = 0x0010L
    @Volatile var recording = false
    /** What the next shutter release produces. */
    @Volatile var produceRawPlusJpeg = true
    private var shotNo = 1
    val liveJpeg: ByteArray = fakeJpeg(3000)
    @Volatile private var running = true

    /** When set, the PTP/IP handshake is refused with this InitFail reason (e.g. authentication required). */
    @Volatile var rejectInitReason: Int? = null
    /** Number of completed PTP/IP handshakes (each reconnection adds one). */
    @Volatile var connections = 0
    private val live = CopyOnWriteArrayList<Socket>()

    init {
        thread(isDaemon = true, name = "sim-accept") {
            while (running) {
                val cmd = runCatching { server.accept() }.getOrNull() ?: break
                runCatching { session(cmd) }
                live.forEach { runCatching { it.close() } }; live.clear()
            }
        }
    }

    private fun session(cmd: Socket) {
        live += cmd
        val cin = DataInputStream(cmd.getInputStream()); val cout = cmd.getOutputStream()
        // Init Command Request
        val len = le32(cin); val type = le32(cin)
        check(type == 1) { "expected init command request" }
        cin.skipBytes(len - 8)
        rejectInitReason?.let { reason ->
            cout.write(ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).putInt(12).putInt(5).putInt(reason).array()); cout.flush()
            return
        }
        val name = "ILCE-7M4\u0000".toByteArray(Charsets.UTF_16LE)
        val ack = ByteBuffer.allocate(8 + 4 + 16 + name.size + 4).order(ByteOrder.LITTLE_ENDIAN)
        ack.putInt(ack.capacity()).putInt(2).putInt(1).put(ByteArray(16)).put(name).putInt(0x00010000)
        cout.write(ack.array()); cout.flush()
        val evt = server.accept()
        live += evt
        val ein = DataInputStream(evt.getInputStream())
        val elen = le32(ein); le32(ein); ein.skipBytes(elen - 8)
        evt.getOutputStream().apply { write(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putInt(8).putInt(4).array()); flush() }
        connections++
        serve(cin, cout)
    }

    /** Simulates the camera vanishing (power off, out of Wi-Fi range): the active link is cut. */
    fun dropLink() { live.forEach { runCatching { it.close() } } }

    private fun serve(cin: DataInputStream, out: OutputStream) {
        while (running) {
            val len = runCatching { le32(cin) }.getOrNull() ?: return
            val type = le32(cin)
            if (type != 6) { cin.skipBytes(len - 8); continue }
            val phase = le32(cin); val op = le16(cin); val tid = le32(cin)
            val params = IntArray((len - 18) / 4) { le32(cin) }
            var dataOut: ByteArray? = null
            if (phase == 2) {
                // StartData
                val sl = le32(cin); le32(cin); cin.skipBytes(sl - 8)
                // EndData with payload
                val el = le32(cin); le32(cin); le32(cin)
                dataOut = ByteArray(el - 12).also { cin.readFully(it) }
            }
            handle(op, tid, params, dataOut, out)
        }
    }

    private fun handle(op: Int, tid: Int, p: IntArray, data: ByteArray?, out: OutputStream) {
        when (op) {
            PtpOp.GetDeviceInfo -> sendData(out, tid, deviceInfo())
            PtpOp.OpenSession, PtpOp.CloseSession -> {}
            PtpOp.SonySdioConnect -> sendData(out, tid, ByteArray(8))
            PtpOp.SonyGetSdioExtDeviceInfo -> sendData(out, tid, PtpWriter().u16(if (twoEnumLists) 300 else 200)
                .u32(4).u16(SonyCode.Iso).u16(SonyCode.ShutterSpeed).u16(SonyCode.FNumber).u16(SonyCode.ObjectInMemory)
                .u32(3).u16(SonyCode.ShutterButton).u16(SonyCode.AutoFocusButton).u16(SonyCode.MovieButton).toByteArray())
            PtpOp.SonyGetAllDevicePropData -> sendData(out, tid, allProps())
            PtpOp.SonySetControlDeviceA -> {
                val v = ByteBuffer.wrap(data!!).order(ByteOrder.LITTLE_ENDIAN).let { b -> when (data.size) { 1 -> b.get().toLong(); 2 -> b.short.toLong() and 0xFFFF; else -> b.int.toLong() and 0xFFFFFFFFL } }
                setCalls += p[0] to v
                when (p[0]) { SonyCode.Iso -> iso = v; SonyCode.StillImageSaveDestination -> saveDest = v }
            }
            PtpOp.SonySetControlDeviceB -> {
                val v = ByteBuffer.wrap(data!!).order(ByteOrder.LITTLE_ENDIAN).short.toInt()
                buttonCalls += p[0] to v
                if (p[0] == SonyCode.ShutterButton && v == 1 && (saveDest and 0x0001L) != 0L) shoot()
                if (p[0] == SonyCode.MovieButton) recording = v == 2
            }
            PtpOp.GetObjectInfo -> {
                val f = pending.peekFirst()
                if (p[0] != 0xFFFFC001.toInt() || f == null) return respond(out, tid, PtpRc.InvalidObjectHandle)
                sendData(out, tid, PtpWriter().u32(0).u16(if (f.name.endsWith("ARW")) PtpFormat.SonyRaw else PtpFormat.ExifJpeg).u16(0)
                    .u32(f.bytes.size.toLong()).u16(0).u32(0).u32(0).u32(0).u32(6000).u32(4000).u32(0).u32(0).u16(0).u32(0).u32(0)
                    .string(f.name).string("20261130T120000").string("").string("").toByteArray())
            }
            PtpOp.GetObject -> when (p[0]) {
                0xFFFFC001.toInt() -> {
                    val f = pending.pollFirst() ?: return respond(out, tid, PtpRc.InvalidObjectHandle)
                    sendData(out, tid, f.bytes, chunk = 4096)
                    delivered += f
                }
                0xFFFFC002.toInt() -> sendData(out, tid, PtpWriter().u32(16).u32(liveJpeg.size.toLong()).u32(0).u32(0).bytes(liveJpeg).toByteArray())
                else -> return respond(out, tid, PtpRc.InvalidObjectHandle)
            }
            else -> return respond(out, tid, PtpRc.OperationNotSupported)
        }
        respond(out, tid, PtpRc.OK)
    }

    private fun shoot() {
        val n = "DSC%05d".format(shotNo++)
        if (produceRawPlusJpeg) pending += StoredFile("$n.ARW", fakeArw(250_000))
        pending += StoredFile("$n.JPG", fakeJpeg(180_000))
    }

    private fun prop(w: PtpWriter, code: Int, type: Int, cur: Long, enumVals: List<Long>?, writable: Boolean = true) {
        w.u16(code).u16(type).u8(if (writable) 1 else 0).u8(1)
        w.value(PtpValue.Num(cur, type), type).value(PtpValue.Num(cur, type), type)
        if (enumVals == null) { w.u8(0); return }
        w.u8(2).u16(enumVals.size); enumVals.forEach { w.value(PtpValue.Num(it, type), type) }
        if (twoEnumLists) { w.u16(enumVals.size); enumVals.forEach { w.value(PtpValue.Num(it, type), type) } }
    }

    private fun allProps(): ByteArray {
        val w = PtpWriter().u32(7).u32(0)
        prop(w, SonyCode.Iso, PtpType.UINT32, iso, listOf(100, 200, 400, 800, 1600, 0x00FFFFFF))
        prop(w, SonyCode.ShutterSpeed, PtpType.UINT32, (1L shl 16) or 125, listOf((1L shl 16) or 60, (1L shl 16) or 125, (1L shl 16) or 250))
        prop(w, SonyCode.FNumber, PtpType.UINT16, 400, listOf(280, 400, 560))
        prop(w, SonyCode.ObjectInMemory, PtpType.UINT16, if (pending.isEmpty()) 0 else 0x8000L + pending.size, null, writable = false)
        prop(w, SonyCode.BatteryLevel, PtpType.INT8, 77, null, writable = false)
        prop(w, SonyCode.StillImageSaveDestination, PtpType.UINT16, saveDest, listOf(0x0001, 0x0010, 0x0011))
        prop(w, SonyCode.ExposureBias, PtpType.INT16, 0, listOf(-1000L and 0xFFFF, 0, 1000))
        return w.toByteArray()
    }

    private fun deviceInfo(): ByteArray = PtpWriter().u16(100).u32(0x11).u16(100).string("").u16(0)
        .u32(8).u16(PtpOp.GetDeviceInfo).u16(PtpOp.OpenSession).u16(PtpOp.GetObjectInfo).u16(PtpOp.GetObject)
        .u16(PtpOp.SonySdioConnect).u16(PtpOp.SonyGetSdioExtDeviceInfo).u16(PtpOp.SonySetControlDeviceA).u16(PtpOp.SonySetControlDeviceB)
        .u32(1).u16(0xC201).u32(1).u16(SonyCode.MovieButton).u32(0).u32(0)
        .string("Sony Corporation").string("ILCE-7M4").string("3.00").string("SIM0001").toByteArray()

    private fun sendData(out: OutputStream, tid: Int, payload: ByteArray, chunk: Int = payload.size.coerceAtLeast(1)) {
        val start = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN).putInt(20).putInt(9).putInt(tid).putLong(payload.size.toLong())
        out.write(start.array())
        var off = 0
        while (payload.size - off > chunk) {
            val h = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).putInt(12 + chunk).putInt(10).putInt(tid)
            out.write(h.array()); out.write(payload, off, chunk); off += chunk
        }
        val h = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).putInt(12 + payload.size - off).putInt(12).putInt(tid)
        out.write(h.array()); out.write(payload, off, payload.size - off)
    }

    private fun respond(out: OutputStream, tid: Int, code: Int) {
        val b = ByteBuffer.allocate(14).order(ByteOrder.LITTLE_ENDIAN).putInt(14).putInt(7).putShort(code.toShort()).putInt(tid)
        out.write(b.array()); out.flush()
    }

    override fun close() { running = false; runCatching { server.close() }; dropLink() }

    companion object {
        private fun le32(i: DataInputStream) = Integer.reverseBytes(i.readInt())
        private fun le16(i: DataInputStream) = java.lang.Short.reverseBytes(i.readShort()).toInt() and 0xFFFF

        fun fakeJpeg(size: Int): ByteArray = Random(size).nextBytes(size).also {
            it[0] = 0xFF.toByte(); it[1] = 0xD8.toByte(); it[size - 2] = 0xFF.toByte(); it[size - 1] = 0xD9.toByte()
        }

        fun fakeArw(size: Int): ByteArray = Random(size + 1).nextBytes(size).also {
            it[0] = 0x49; it[1] = 0x49; it[2] = 0x2A; it[3] = 0x00
        }
    }
}
