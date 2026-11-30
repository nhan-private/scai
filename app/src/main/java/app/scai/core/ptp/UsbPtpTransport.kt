package app.scai.core.ptp

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * PTP over USB (PIMA 15740 "Still Image" class, bulk-only transport).
 * Implemented directly on [UsbDeviceConnection] because Android's MtpDevice API cannot send
 * vendor operations, which Sony's remote-control protocol requires.
 */
class UsbPtpTransport private constructor(
    private val device: UsbDevice,
    private val connection: UsbDeviceConnection,
    private val intf: UsbInterface,
    private val epIn: UsbEndpoint,
    private val epOut: UsbEndpoint,
    private val epEvent: UsbEndpoint?,
) : PtpTransport {

    override val description: String =
        "USB %04X:%04X %s".format(device.vendorId, device.productId, device.productName ?: "")

    @Volatile private var open = true
    override val isOpen: Boolean get() = open

    private var tid = 1
    private val inBuf = ByteArray(IN_CHUNK)
    private val evBuf = ByteArray(64)
    private val packetSize = epIn.maxPacketSize.coerceAtLeast(64)

    override fun resetTransactions() { tid = 1 }

    override fun transaction(op: Int, params: LongArray, dataOut: ByteArray?, sink: PtpDataSink?, timeoutMs: Int): PtpResponse {
        check(open) { "USB transport closed" }
        val id = if (op == PtpOp.OpenSession) 0 else tid++
        writeContainer(PtpContainer.COMMAND, op, id, params, null)
        if (dataOut != null) writeContainer(PtpContainer.DATA, op, id, LongArray(0), dataOut)

        // Read first container: either DATA followed by RESPONSE, or RESPONSE directly.
        var n = readNonEmpty(timeoutMs)
        var type = u16(inBuf, 4)
        if (type == PtpContainer.DATA) {
            val containerLen = u32(inBuf, 0)
            val unknownLength = containerLen == 0xFFFFFFFFL
            val payloadTotal = if (unknownLength) -1L else containerLen - PtpContainer.HEADER
            sink?.begin(payloadTotal)
            val firstPayload = n - PtpContainer.HEADER
            if (firstPayload > 0) sink?.write(inBuf, PtpContainer.HEADER, firstPayload)
            var received = firstPayload.toLong()
            var lastWasShort = n % packetSize != 0
            while (if (unknownLength) !lastWasShort else received < payloadTotal) {
                val want = if (unknownLength) IN_CHUNK else minOf(IN_CHUNK.toLong(), payloadTotal - received).toInt().let { roundUp(it) }
                val r = connection.bulkTransfer(epIn, inBuf, want, timeoutMs)
                if (r < 0) throw PtpException("USB read failed during data phase of 0x%04X after %d bytes".format(op, received))
                if (r == 0) { if (unknownLength) break else continue }
                sink?.write(inBuf, 0, r)
                received += r
                lastWasShort = r % packetSize != 0
            }
            n = readNonEmpty(timeoutMs)
            type = u16(inBuf, 4)
        }
        if (type != PtpContainer.RESPONSE) throw PtpException("Expected response container, got type $type for op 0x%04X".format(op))
        val len = u32(inBuf, 0).toInt().coerceAtMost(n)
        val code = u16(inBuf, 6)
        val rtid = u32(inBuf, 8).toInt()
        val nParams = ((len - PtpContainer.HEADER) / 4).coerceIn(0, 5)
        val p = LongArray(nParams) { u32(inBuf, PtpContainer.HEADER + it * 4) }
        return PtpResponse(code, rtid, p)
    }

    private fun roundUp(n: Int): Int {
        // Read in whole packets so a short final packet cannot overflow our buffer.
        val r = ((n + packetSize - 1) / packetSize) * packetSize
        return r.coerceAtMost(IN_CHUNK)
    }

    /** Reads a container, skipping zero-length packets that terminate a previous data phase. */
    private fun readNonEmpty(timeoutMs: Int): Int {
        repeat(4) {
            val n = connection.bulkTransfer(epIn, inBuf, IN_CHUNK, timeoutMs)
            if (n < 0) throw PtpException("USB read timed out or failed")
            if (n >= PtpContainer.HEADER) return n
        }
        throw PtpException("USB device returned no container")
    }

    private fun writeContainer(type: Int, code: Int, id: Int, params: LongArray, payload: ByteArray?) {
        val payloadLen = payload?.size ?: (params.size * 4)
        val total = PtpContainer.HEADER + payloadLen
        val bb = ByteBuffer.allocate(PtpContainer.HEADER + (if (payload == null) params.size * 4 else 0)).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(total).putShort(type.toShort()).putShort(code.toShort()).putInt(id)
        if (payload == null) params.forEach { bb.putInt(it.toInt()) }
        val header = bb.array()
        if (payload == null) {
            bulkOut(header, header.size)
        } else {
            val all = ByteArray(total)
            System.arraycopy(header, 0, all, 0, PtpContainer.HEADER)
            System.arraycopy(payload, 0, all, PtpContainer.HEADER, payload.size)
            bulkOut(all, all.size)
        }
        if (total % epOut.maxPacketSize == 0) connection.bulkTransfer(epOut, ByteArray(0), 0, 1000)
    }

    private fun bulkOut(buf: ByteArray, len: Int) {
        var off = 0
        while (off < len) {
            val chunk = minOf(OUT_CHUNK, len - off)
            val r = connection.bulkTransfer(epOut, buf, off, chunk, 5000)
            if (r < 0) throw PtpException("USB write failed")
            off += r
        }
    }

    override fun pollEvent(timeoutMs: Int): PtpEventData? {
        val ep = epEvent ?: return null
        if (!open) return null
        val n = connection.bulkTransfer(ep, evBuf, evBuf.size, timeoutMs)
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
        runCatching { connection.releaseInterface(intf) }
        runCatching { connection.close() }
    }

    companion object {
        private const val IN_CHUNK = 512 * 1024
        private const val OUT_CHUNK = 256 * 1024
        const val SONY_VENDOR_ID = 0x054C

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

        fun open(usbManager: UsbManager, device: UsbDevice): UsbPtpTransport {
            val intf = findPtpInterface(device) ?: throw PtpException("No PTP interface on ${device.deviceName}")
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
            return UsbPtpTransport(device, conn, intf, epIn!!, epOut!!, epEv)
        }
    }
}
