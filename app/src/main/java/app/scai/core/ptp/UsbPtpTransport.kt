package app.scai.core.ptp

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import app.scai.core.log.ScaiLog
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The raw USB pipes of a PTP ("Still Image") interface. Implemented over Android's
 * [UsbDeviceConnection] by [AndroidUsbPipes]; tests supply a scripted implementation so the PTP
 * framing logic in [UsbPtpTransport] is verified without hardware.
 * All methods return the number of bytes transferred, or a negative value on error/timeout,
 * exactly like [UsbDeviceConnection].
 */
interface UsbPipes {
    val description: String
    /** wMaxPacketSize of the bulk-in endpoint (512 on USB 2.0 high speed, 1024 on SuperSpeed). */
    val inPacketSize: Int
    val outPacketSize: Int
    val hasInterruptIn: Boolean
    /** PTP interface number (wIndex of class-specific requests). */
    val interfaceNumber: Int
    fun bulkIn(buf: ByteArray, length: Int, timeoutMs: Int): Int
    fun bulkOut(buf: ByteArray, offset: Int, length: Int, timeoutMs: Int): Int
    fun interruptIn(buf: ByteArray, length: Int, timeoutMs: Int): Int
    fun control(requestType: Int, request: Int, value: Int, index: Int, buf: ByteArray?, length: Int, timeoutMs: Int): Int
    fun close()
}

/**
 * PTP over USB (PIMA 15740 / USB Still Image Capture Device Definition 1.0, bulk-only transport).
 * Implemented directly on USB pipes because Android's MtpDevice API cannot send vendor
 * operations, which Sony's remote-control protocol requires.
 *
 * Robustness rules (all from the USB Still Image class definition):
 *  - a data phase ends when the announced length is reached, or for an unknown length
 *    (0xFFFFFFFF, objects ≥ 4 GB) with a short packet / zero-length packet;
 *  - zero-length packets left over from a previous data phase are skipped;
 *  - a response whose transaction id belongs to an earlier transaction is discarded;
 *  - after a failed/timed-out transaction the device is resynchronised with the class requests
 *    Cancel (0x64) and Get Device Status (0x67), so the next transaction does not read stale data;
 *  - only photos and videos are read in large pieces. Before every synchronous read Linux (usbfs) sets aside one unbroken
 *    piece of memory of the size asked for, however little arrives, and refuses the read when the phone's memory is too
 *    broken up for it. Answers, settings and live pictures use [SMALL_READ], which is not refused; [largeBulkIn] handles
 *    a refusal in the middle of a photo.
 */
class UsbPtpTransport(private val pipes: UsbPipes) : PtpTransport {

    override val description: String get() = pipes.description

    override val linkSpeed: LinkSpeed get() = LinkSpeed.fromUsbPacketSize(pipes.inPacketSize)
    override val linkInfo: String get() = "bulk-in max packet ${pipes.inPacketSize} B → ${usbSpeedLabel(pipes.inPacketSize)}" +
        (if (mergedResponses > 0) "; responses merged into data transfers: $mergedResponses" else "") +
        (if (refusedReads > 0) "; large reads refused by Android: $refusedReads (then at least ${smallestRead / 1024} KB at a time)" else "")

    @Volatile private var open = true
    override val isOpen: Boolean get() = open

    private var tid = 1
    private val inBuf = ByteArray(LARGE_READ)
    /**
     * Bytes read past the end of a data phase in the same USB transfer. A device that does not send
     * the zero-length packet after a data phase that fills whole packets lets the following RESPONSE
     * container arrive in the same transfer (the read only ends at a short packet). Without this
     * buffer that response was lost and the next read waited for the full timeout (3 s in live view).
     */
    private val carry = ByteArray(CARRY_MAX)
    private var carryLen = 0
    private val evBuf = ByteArray(64)
    private val packetSize = pipes.inPacketSize.coerceAtLeast(64)

    override fun resetTransactions() { tid = 1 }

    /** Transfers in which a RESPONSE followed the data phase without a zero-length packet (diagnostics). */
    @Volatile var mergedResponses = 0L; private set

    /** What one read of the photo or video on its way asks for; smaller once Android has refused a read of it. */
    private var largeRead = LARGE_READ
    /** Times Android refused a read because of its size, and the smallest size it then accepted (diagnostics). */
    @Volatile var refusedReads = 0L; private set
    @Volatile var smallestRead = LARGE_READ; private set

    override fun transaction(op: Int, params: LongArray, dataOut: ByteArray?, sink: PtpDataSink?, timeoutMs: Int): PtpResponse {
        check(open) { "USB transport closed" }
        val id = if (op == PtpOp.OpenSession) 0 else tid++
        try {
            return exchange(op, id, params, dataOut, sink, timeoutMs)
        } catch (e: PtpException) {
            if (open) recover(id, op)
            throw e
        }
    }

    private fun exchange(op: Int, id: Int, params: LongArray, dataOut: ByteArray?, sink: PtpDataSink?, timeoutMs: Int): PtpResponse {
        writeContainer(PtpContainer.COMMAND, op, id, params, null)
        if (dataOut != null) writeContainer(PtpContainer.DATA, op, id, LongArray(0), dataOut)

        var stale = 0
        while (true) {
            // First container: DATA (followed by RESPONSE) or RESPONSE directly.
            var n = readNonEmpty(timeoutMs)
            var type = u16(inBuf, 4)
            if (type == PtpContainer.DATA) {
                readDataPhase(op, n, sink, timeoutMs)
                n = readNonEmpty(timeoutMs)
                type = u16(inBuf, 4)
            }
            if (type == PtpContainer.EVENT) continue // some devices echo events on bulk-in; ignore
            if (type != PtpContainer.RESPONSE) throw PtpException("Expected response container, got type $type for op 0x%04X".format(op))
            val len = u32(inBuf, 0).toInt().coerceAtMost(n)
            val code = u16(inBuf, 6)
            val rtid = u32(inBuf, 8).toInt()
            if (rtid != id && id != 0 && rtid < id && stale++ < MAX_STALE_RESPONSES) {
                ScaiLog.w(TAG, "Discarding stale response 0x%04X for transaction %d (expected %d)".format(code, rtid, id))
                continue
            }
            val nParams = ((len - PtpContainer.HEADER) / 4).coerceIn(0, 5)
            val p = LongArray(nParams) { u32(inBuf, PtpContainer.HEADER + it * 4) }
            return PtpResponse(code, rtid, p)
        }
    }

    private fun readDataPhase(op: Int, firstRead: Int, sink: PtpDataSink?, timeoutMs: Int) {
        val containerLen = u32(inBuf, 0)
        val unknownLength = containerLen == 0xFFFFFFFFL
        val payloadTotal = if (unknownLength) -1L else containerLen - PtpContainer.HEADER
        sink?.begin(payloadTotal)
        val firstPayload = if (unknownLength) firstRead - PtpContainer.HEADER
        else minOf((firstRead - PtpContainer.HEADER).toLong(), payloadTotal).toInt()
        if (firstPayload > 0) sink?.write(inBuf, PtpContainer.HEADER, firstPayload)
        if (!unknownLength) keepExcess(PtpContainer.HEADER + firstPayload, firstRead)
        var received = firstPayload.toLong()
        var lastWasShort = firstRead % packetSize != 0
        var emptyReads = 0
        val large = unknownLength || payloadTotal >= LARGE_OBJECT
        largeRead = LARGE_READ // memory that was short for the last photo may be there again
        val refusedBefore = refusedReads
        // Known length: stop at the announced size. Unknown length: stop at a short packet.
        while (if (unknownLength) !lastWasShort else received < payloadTotal) {
            val left = if (unknownLength) Long.MAX_VALUE else payloadTotal - received
            val r = if (large) largeBulkIn(left, timeoutMs) else pipes.bulkIn(inBuf, wholePackets(left, SMALL_READ), timeoutMs)
            if (r < 0) throw PtpException("USB read failed during data phase of 0x%04X after %d bytes".format(op, received))
            if (r == 0) {
                if (unknownLength) break
                // A device that keeps answering with empty transfers would otherwise spin here forever.
                if (++emptyReads > MAX_EMPTY_READS) throw PtpException("USB data phase of 0x%04X stalled after %d bytes".format(op, received))
                continue
            }
            emptyReads = 0
            val use = minOf(r.toLong(), left).toInt()
            lastWasShort = r % packetSize != 0
            // After a repeated read the data must still add up: an early end means that the failed read had taken some of it.
            if (lastWasShort && r < left && refusedReads != refusedBefore && !unknownLength) {
                throw PtpException("USB data phase of 0x%04X ended after %d of %d bytes".format(op, received + r, payloadTotal))
            }
            sink?.write(inBuf, 0, use)
            if (!unknownLength) keepExcess(use, r)
            received += use
        }
    }

    /** Reads are made in whole packets, so that a short final packet cannot overflow the buffer. */
    private fun wholePackets(left: Long, most: Int): Int = ((minOf(left, most.toLong()).toInt() + packetSize - 1) / packetSize * packetSize).coerceAtMost(inBuf.size)

    /**
     * One large read of a photo or video. Android's driver first sets aside one unbroken piece of memory of the size asked for
     * (`kmalloc` in `do_proc_bulk`, Linux drivers/usb/core/devio.c). Above 32 KB the kernel does not insist on finding it: the
     * read then fails at once, before anything was taken from the camera. Such a read is repeated with a smaller size, and the
     * size that works is kept for the rest of the file. A time-out is no refusal. If the camera is gone, the smaller reads
     * fail just as fast.
     */
    private fun largeBulkIn(left: Long, timeoutMs: Int): Int {
        var most = largeRead
        while (true) {
            val size = wholePackets(left, most)
            val started = System.nanoTime()
            val n = pipes.bulkIn(inBuf, size, timeoutMs)
            if (n >= 0) {
                if (most < largeRead) { // the same read worked with a smaller size, so the size was the reason
                    if (refusedReads == 0L) ScaiLog.w(TAG, "Android refused a large USB read; the rest of this file comes in pieces of ${most / 1024} KB")
                    refusedReads++; largeRead = most; smallestRead = minOf(smallestRead, most)
                }
                return n
            }
            val waited = (System.nanoTime() - started) / 1_000_000
            if (size <= SMALL_READ || waited > REFUSAL_MAX_MS || waited >= timeoutMs / 2) return n
            most = SMALL_READ
            while (most * 2 < size) most *= 2 // the kernel hands out memory in powers of two
        }
    }

    /** Keeps inBuf[from until to) (bytes past the data phase in the same transfer) for [readNonEmpty]. */
    private fun keepExcess(from: Int, to: Int) {
        val n = to - from
        if (n <= 0) return
        if (n > CARRY_MAX) throw PtpException("USB transfer overran the data phase by $n bytes")
        System.arraycopy(inBuf, from, carry, 0, n)
        carryLen = n
        mergedResponses++
    }

    /** Reads a container, skipping zero-length packets that terminate a previous data phase. */
    private fun readNonEmpty(timeoutMs: Int): Int {
        if (carryLen > 0) {
            val n = carryLen
            System.arraycopy(carry, 0, inBuf, 0, n)
            carryLen = 0
            if (n >= PtpContainer.HEADER) return n
            // A partial container: complete it with the next transfer (rare; allocation is fine here).
            val more = ByteArray(SMALL_READ)
            val m = pipes.bulkIn(more, more.size, timeoutMs)
            if (m < 0) throw PtpException("USB read timed out or failed")
            System.arraycopy(more, 0, inBuf, n, m)
            if (n + m >= PtpContainer.HEADER) return n + m
            throw PtpException("USB device returned an incomplete container")
        }
        repeat(4) {
            val n = pipes.bulkIn(inBuf, SMALL_READ, timeoutMs)
            if (n < 0) throw PtpException("USB read timed out or failed")
            if (n >= PtpContainer.HEADER) return n
        }
        throw PtpException("USB device returned no container")
    }

    private fun writeContainer(type: Int, code: Int, id: Int, params: LongArray, payload: ByteArray?) {
        val payloadLen = payload?.size ?: (params.size * 4)
        val total = PtpContainer.HEADER + payloadLen
        val all = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
        all.putInt(total).putShort(type.toShort()).putShort(code.toShort()).putInt(id)
        if (payload == null) params.forEach { all.putInt(it.toInt()) } else all.put(payload)
        val bytes = all.array()
        var off = 0
        while (off < total) {
            val r = pipes.bulkOut(bytes, off, minOf(OUT_CHUNK, total - off), 5000)
            if (r < 0) throw PtpException("USB write failed")
            off += r
        }
        // A transfer that is an exact multiple of the packet size is terminated with a ZLP.
        if (total % pipes.outPacketSize.coerceAtLeast(1) == 0) pipes.bulkOut(ByteArray(0), 0, 0, 1000)
    }

    /**
     * Resynchronises the device after a failed transaction: Cancel Request for [id], drain
     * bulk-in, then poll Get Device Status until the device reports OK (or give up after ~2 s).
     */
    private fun recover(id: Int, op: Int) {
        carryLen = 0
        runCatching {
            ScaiLog.w(TAG, "Resynchronising USB after failed op 0x%04X (transaction %d)".format(op, id))
            val cancel = ByteBuffer.allocate(6).order(ByteOrder.LITTLE_ENDIAN).putShort(CANCEL_CODE.toShort()).putInt(id).array()
            pipes.control(REQ_TYPE_CLASS_OUT, REQ_CANCEL, 0, pipes.interfaceNumber, cancel, cancel.size, 1000)
            val drain = ByteArray(SMALL_READ)
            for (i in 0 until DRAIN_READS) if (pipes.bulkIn(drain, drain.size, 50) <= 0) break
            val status = ByteArray(32)
            val deadline = System.currentTimeMillis() + 2000
            while (System.currentTimeMillis() < deadline) {
                val n = pipes.control(REQ_TYPE_CLASS_IN, REQ_GET_DEVICE_STATUS, 0, pipes.interfaceNumber, status, status.size, 500)
                if (n >= 4 && u16(status, 2) == PtpRc.OK) { ScaiLog.i(TAG, "USB device ready after resync"); return@runCatching }
                if (n < 0) break // device does not implement the request; nothing more to do
                Thread.sleep(50)
            }
            ScaiLog.w(TAG, "USB device did not report ready after resync")
        }
    }

    override fun pollEvent(timeoutMs: Int): PtpEventData? {
        if (!open || !pipes.hasInterruptIn) return null
        val n = pipes.interruptIn(evBuf, evBuf.size, timeoutMs)
        if (n < PtpContainer.HEADER) return null
        if (u16(evBuf, 4) != PtpContainer.EVENT) return null
        val code = u16(evBuf, 6)
        val id = u32(evBuf, 8).toInt()
        val np = ((n - PtpContainer.HEADER) / 4).coerceIn(0, 3)
        return PtpEventData(code, id, LongArray(np) { u32(evBuf, PtpContainer.HEADER + it * 4) })
    }

    override fun close() {
        if (!open) return
        open = false
        runCatching { pipes.close() }
    }

    companion object {
        private const val TAG = "UsbPtp"
        /**
         * One read of an answer, of settings or of a live picture (a few reads per picture). Up to 32 KB (order 3) the kernel
         * keeps looking for memory instead of refusing (PAGE_ALLOC_COSTLY_ORDER, Linux mm/page_alloc.c).
         */
        internal const val SMALL_READ = 32 * 1024
        /** One read of a photo or video: fewer pauses between the reads. */
        internal const val LARGE_READ = 512 * 1024
        /** Data from this size on is read in [LARGE_READ] pieces. */
        internal const val LARGE_OBJECT = 1024 * 1024
        /** A refused read fails at once, even if the kernel tidies up its memory first; later failures have another reason. */
        private const val REFUSAL_MAX_MS = 250
        /** 8 MB: what may still be on its way when a transfer is given up. */
        private const val DRAIN_READS = 256
        private const val OUT_CHUNK = 256 * 1024
        private const val MAX_STALE_RESPONSES = 3
        private const val MAX_EMPTY_READS = 16
        /** Largest tail kept after a data phase: a RESPONSE container is at most 32 bytes. */
        private const val CARRY_MAX = 1024
        const val SONY_VENDOR_ID = 0x054C

        // USB Still Image Capture Device Definition 1.0, class-specific requests.
        const val REQ_CANCEL = 0x64
        const val REQ_GET_DEVICE_STATUS = 0x67
        const val REQ_TYPE_CLASS_OUT = 0x21 // host-to-device, class, interface
        const val REQ_TYPE_CLASS_IN = 0xA1  // device-to-host, class, interface
        const val CANCEL_CODE = 0x4001

        private fun u16(b: ByteArray, o: Int) = (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)
        private fun u32(b: ByteArray, o: Int): Long =
            ((b[o].toLong() and 0xFF) or ((b[o + 1].toLong() and 0xFF) shl 8) or
                ((b[o + 2].toLong() and 0xFF) shl 16) or ((b[o + 3].toLong() and 0xFF) shl 24))

        /** Finds the PTP/MTP still-image interface (class 6) or a vendor interface with the right endpoints. */
        fun findPtpInterface(device: UsbDevice): UsbInterface? {
            var fallback: UsbInterface? = null
            for (i in 0 until device.interfaceCount) {
                val intf = device.getInterface(i)
                if (!hasPtpEndpoints(intf)) continue
                if (intf.interfaceClass == UsbConstants.USB_CLASS_STILL_IMAGE) return intf
                if (intf.interfaceClass == UsbConstants.USB_CLASS_VENDOR_SPEC && fallback == null) fallback = intf
            }
            return fallback
        }

        /**
         * USB speed implied by a bulk endpoint's max packet size (USB 2.0 spec: 64 B full speed,
         * 512 B high speed; USB 3.x: 1024 B SuperSpeed). Android has no direct speed API.
         */
        fun usbSpeedLabel(bulkMaxPacket: Int): String = when {
            bulkMaxPacket >= 1024 -> "SuperSpeed (USB 3.x)"
            bulkMaxPacket >= 512 -> "High Speed (USB 2.0)"
            bulkMaxPacket > 0 -> "Full Speed (USB 1.1)"
            else -> "unknown"
        }

        /** True when the device exposes a UVC (video class) interface, i.e. "USB Streaming". */
        fun hasVideoInterface(device: UsbDevice): Boolean =
            (0 until device.interfaceCount).any { device.getInterface(it).interfaceClass == UsbConstants.USB_CLASS_VIDEO }

        /** True when the device is in mass-storage mode. */
        fun hasMassStorageInterface(device: UsbDevice): Boolean =
            (0 until device.interfaceCount).any { device.getInterface(it).interfaceClass == UsbConstants.USB_CLASS_MASS_STORAGE }

        private fun hasPtpEndpoints(intf: UsbInterface): Boolean {
            var bin = false; var bout = false
            for (e in 0 until intf.endpointCount) {
                val ep = intf.getEndpoint(e)
                if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                    if (ep.direction == UsbConstants.USB_DIR_IN) bin = true else bout = true
                }
            }
            return bin && bout
        }

        fun open(usbManager: UsbManager, device: UsbDevice): UsbPtpTransport =
            UsbPtpTransport(AndroidUsbPipes.open(usbManager, device))
    }
}

/** [UsbPipes] over Android's USB host API. */
class AndroidUsbPipes private constructor(
    device: UsbDevice,
    private val connection: UsbDeviceConnection,
    private val intf: UsbInterface,
    private val epIn: UsbEndpoint,
    private val epOut: UsbEndpoint,
    private val epEvent: UsbEndpoint?,
) : UsbPipes {
    override val description: String =
        "USB %04X:%04X %s".format(device.vendorId, device.productId, device.productName ?: "")
    override val inPacketSize: Int = epIn.maxPacketSize
    override val outPacketSize: Int = epOut.maxPacketSize
    override val hasInterruptIn: Boolean = epEvent != null
    override val interfaceNumber: Int = intf.id

    override fun bulkIn(buf: ByteArray, length: Int, timeoutMs: Int) = connection.bulkTransfer(epIn, buf, length, timeoutMs)
    override fun bulkOut(buf: ByteArray, offset: Int, length: Int, timeoutMs: Int) = connection.bulkTransfer(epOut, buf, offset, length, timeoutMs)
    // Linux usbfs accepts interrupt endpoints for "bulk" URBs; this is how Android apps read them synchronously.
    override fun interruptIn(buf: ByteArray, length: Int, timeoutMs: Int) = epEvent?.let { connection.bulkTransfer(it, buf, length, timeoutMs) } ?: -1
    override fun control(requestType: Int, request: Int, value: Int, index: Int, buf: ByteArray?, length: Int, timeoutMs: Int) =
        connection.controlTransfer(requestType, request, value, index, buf, length, timeoutMs)

    override fun close() {
        runCatching { connection.releaseInterface(intf) }
        runCatching { connection.close() }
    }

    companion object {
        fun open(usbManager: UsbManager, device: UsbDevice): AndroidUsbPipes {
            val intf = UsbPtpTransport.findPtpInterface(device) ?: throw PtpException("No PTP interface on ${device.deviceName}")
            var epIn: UsbEndpoint? = null
            var epOut: UsbEndpoint? = null
            var epEv: UsbEndpoint? = null
            for (e in 0 until intf.endpointCount) {
                val ep = intf.getEndpoint(e)
                when {
                    ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK && ep.direction == UsbConstants.USB_DIR_IN -> epIn = ep
                    ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK && ep.direction == UsbConstants.USB_DIR_OUT -> epOut = ep
                    ep.type == UsbConstants.USB_ENDPOINT_XFER_INT && ep.direction == UsbConstants.USB_DIR_IN -> epEv = ep
                }
            }
            val conn = usbManager.openDevice(device) ?: throw PtpException("USB openDevice failed (permission or device busy)")
            if (!conn.claimInterface(intf, true)) {
                conn.close()
                throw PtpException("Could not claim the camera's USB interface. Another app (e.g. Files) may be using it.")
            }
            return AndroidUsbPipes(device, conn, intf, epIn!!, epOut!!, epEv)
        }
    }
}
