package app.scai.core.ptp

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.ArrayDeque
import kotlin.random.Random

/**
 * Tests the PTP-over-USB framing against a scripted USB device that follows bulk-transfer
 * semantics: a transfer ends with a short packet, or with a zero-length packet (ZLP) when its
 * size is a multiple of wMaxPacketSize; a read returns at most the requested length.
 */
class UsbPtpTransportTest {

    data class Reply(
        val data: ByteArray? = null,
        val code: Int = PtpRc.OK,
        val unknownLength: Boolean = false,
        /** Response for an earlier transaction id queued before the real one. */
        val staleFirst: Boolean = false,
        /** Device stops answering (simulated timeout) after the command. */
        val hang: Boolean = false,
        val params: LongArray = LongArray(0),
    )

    class ScriptedDevice(
        override val inPacketSize: Int = 512,
        /** false: no zero-length packet after a whole-packet transfer, so the next container joins the same transfer. */
        val sendsZlp: Boolean = true,
        val reply: (op: Int, params: LongArray, dataOut: ByteArray?) -> Reply,
    ) : UsbPipes {
        override val description = "scripted USB"
        override val outPacketSize = inPacketSize
        override val hasInterruptIn = true
        override val interfaceNumber = 0
        private val transfers = ArrayDeque<ByteArray>()
        private var cur: ByteArray? = null
        private var curPos = 0
        private val out = java.io.ByteArrayOutputStream()
        val commands = mutableListOf<Pair<Int, Int>>() // (op, tid)
        val controlRequests = mutableListOf<Int>()
        val zlpsWritten get() = zlps
        private var zlps = 0
        private var pendingOp: Triple<Int, Int, LongArray>? = null
        var deviceStatus = PtpRc.OK

        private fun container(type: Int, code: Int, tid: Int, payload: ByteArray, lenField: Long = (12 + payload.size).toLong()): ByteArray =
            ByteBuffer.allocate(12 + payload.size).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(lenField.toInt()).putShort(type.toShort()).putShort(code.toShort()).putInt(tid).put(payload).array()

        private fun queueTransfer(bytes: ByteArray) {
            val last = transfers.lastOrNull()
            if (!sendsZlp && last != null && last.isNotEmpty() && last.size % inPacketSize == 0) {
                // The host's read only ends at a short packet: the two containers arrive as one transfer.
                transfers.removeLast(); transfers += last + bytes; return
            }
            transfers += bytes
            if (sendsZlp && bytes.isNotEmpty() && bytes.size % inPacketSize == 0) transfers += ByteArray(0) // ZLP
        }

        override fun bulkOut(buf: ByteArray, offset: Int, length: Int, timeoutMs: Int): Int {
            if (length == 0) { zlps++; return 0 }
            out.write(buf, offset, length)
            val b = out.toByteArray()
            if (b.size < 12) return length
            val bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
            val len = bb.getInt(0); val type = bb.getShort(4).toInt(); val code = bb.getShort(6).toInt() and 0xFFFF; val tid = bb.getInt(8)
            if (b.size < len) return length
            out.reset()
            when (type) {
                PtpContainer.COMMAND -> {
                    val params = LongArray((len - 12) / 4) { (bb.getInt(12 + it * 4).toLong() and 0xFFFFFFFFL) }
                    commands += code to tid
                    pendingOp = Triple(code, tid, params)
                    if (!expectsDataOut(code)) respond(null)
                }
                PtpContainer.DATA -> respond(b.copyOfRange(12, len))
            }
            return length
        }

        private fun expectsDataOut(op: Int) = op == PtpOp.SonySetControlDeviceA || op == PtpOp.SonySetControlDeviceB
        private fun respond(dataOut: ByteArray?) {
            val (op, tid, params) = pendingOp ?: return
            val r = reply(op, params, dataOut)
            if (r.hang) return
            if (r.staleFirst) queueTransfer(container(PtpContainer.RESPONSE, PtpRc.OK, tid - 1, ByteArray(0)))
            r.data?.let { d ->
                queueTransfer(container(PtpContainer.DATA, op, tid, d, if (r.unknownLength) 0xFFFFFFFFL else (12L + d.size)))
            }
            val p = ByteBuffer.allocate(r.params.size * 4).order(ByteOrder.LITTLE_ENDIAN).also { b -> r.params.forEach { b.putInt(it.toInt()) } }.array()
            queueTransfer(container(PtpContainer.RESPONSE, r.code, tid, p))
        }

        override fun bulkIn(buf: ByteArray, length: Int, timeoutMs: Int): Int {
            val t = cur ?: transfers.pollFirst()?.also { cur = it; curPos = 0 } ?: return -1 // nothing queued → timeout
            val n = minOf(length, t.size - curPos)
            System.arraycopy(t, curPos, buf, 0, n)
            curPos += n
            if (curPos >= t.size) cur = null
            return n
        }

        val events = ArrayDeque<ByteArray>()
        override fun interruptIn(buf: ByteArray, length: Int, timeoutMs: Int): Int {
            val e = events.pollFirst() ?: return -1
            System.arraycopy(e, 0, buf, 0, e.size); return e.size
        }
        fun queueEvent(code: Int, vararg p: Long) {
            events += ByteBuffer.allocate(12 + p.size * 4).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(12 + p.size * 4).putShort(PtpContainer.EVENT.toShort()).putShort(code.toShort()).putInt(0)
                .also { b -> p.forEach { b.putInt(it.toInt()) } }.array()
        }

        override fun control(requestType: Int, request: Int, value: Int, index: Int, buf: ByteArray?, length: Int, timeoutMs: Int): Int {
            controlRequests += request
            if (request == UsbPtpTransport.REQ_CANCEL) { transfers.clear(); cur = null; return length }
            if (request == UsbPtpTransport.REQ_GET_DEVICE_STATUS && buf != null) {
                ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN).putShort(4).putShort(deviceStatus.toShort()); return 4
            }
            return -1
        }
        override fun close() {}
    }

    private fun bytes(n: Int) = Random(n).nextBytes(n)

    @Test fun responseWithoutDataPhase() {
        val t = UsbPtpTransport(ScriptedDevice { _, _, _ -> Reply(params = longArrayOf(7)) })
        val r = t.transaction(PtpOp.OpenSession, longArrayOf(1), null, null, 1000)
        assertEquals(PtpRc.OK, r.code)
        assertEquals(0, r.transactionId) // OpenSession uses transaction id 0
        assertEquals(7L, r.param(0))
    }

    @Test fun dataPhasesOfEveryAlignmentAreReceivedExactly() {
        // 0 bytes, < 1 packet, exact packet multiples (ZLP), and multi-chunk payloads.
        val small = UsbPtpTransport.SMALL_READ; val large = UsbPtpTransport.LARGE_OBJECT
        for (size in listOf(0, 1, 499, 500, 512 - 12, 1024 - 12, 4096, small - 13, small - 12, small - 11, small, 2 * small - 12, 2 * small - 11, 512 * 1024 - 12,
            512 * 1024, large - 1, large, large + small - 12, large + 1, 1_300_001)) {
            val payload = bytes(size)
            val t = UsbPtpTransport(ScriptedDevice { _, _, _ -> Reply(payload) })
            val sink = ByteArraySink()
            val r = t.transaction(PtpOp.GetObject, longArrayOf(1), null, sink, 1000)
            assertEquals("size $size", PtpRc.OK, r.code)
            assertArrayEquals("size $size", payload, sink.bytes())
            // The next transaction must not be confused by a leftover ZLP.
            assertEquals(PtpRc.OK, t.transaction(PtpOp.GetDeviceInfo, LongArray(0), null, ByteArraySink(), 1000).code)
        }
    }

    /** A device without ZLPs: the RESPONSE arrives in the same transfer as a whole-packet data phase. */
    @Test fun responseMergedIntoDataTransferIsNotLost() {
        for (size in listOf(512 - 12, 1024 - 12, 4096 - 12, 32 * 1024 - 12, 64 * 1024 - 12, 300_000 - 12 - (300_000 - 12) % 512 + 500, 512 * 1024 - 12, 1_048_576 - 12, 1_572_864 - 12, 2_000_384 - 12)) {
            val payload = bytes(size)
            val dev = ScriptedDevice(sendsZlp = false) { _, _, _ -> Reply(payload) }
            val t = UsbPtpTransport(dev)
            val sink = ByteArraySink()
            val started = System.nanoTime()
            val r = t.transaction(PtpOp.GetObject, longArrayOf(1), null, sink, 3000)
            assertEquals("size $size", PtpRc.OK, r.code)
            assertArrayEquals("size $size", payload, sink.bytes())
            assertTrue("size $size: no timeout wait", (System.nanoTime() - started) / 1_000_000 < 1000)
            assertEquals(PtpRc.OK, t.transaction(PtpOp.GetDeviceInfo, LongArray(0), null, ByteArraySink(), 1000).code)
        }
    }

    @Test fun endlessEmptyTransfersFailInsteadOfSpinning() {
        val base = ScriptedDevice { _, _, _ -> Reply(ByteArray(0)) }
        val dev = object : UsbPipes by base {
            var reads = 0
            override fun bulkIn(buf: ByteArray, length: Int, timeoutMs: Int): Int {
                reads++
                if (reads == 1) { // DATA container announcing 10,000 bytes, then nothing but empty transfers
                    ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN).putInt(10_012).putShort(PtpContainer.DATA.toShort()).putShort(PtpOp.GetObject.toShort()).putInt(1)
                    return 12
                }
                return 0
            }
        }
        val r = runCatching { UsbPtpTransport(dev).transaction(PtpOp.GetObject, longArrayOf(1), null, ByteArraySink(), 1000) }
        assertTrue(r.exceptionOrNull()?.message, r.exceptionOrNull()?.message?.contains("stalled") == true)
    }

    /** Reads larger than [most] are refused at once, as Android does when its memory is too broken up; nothing is lost then. */
    private class ShortOfMemory(val base: ScriptedDevice, val most: () -> Int) : UsbPipes by base {
        val asked = mutableListOf<Int>()
        override fun bulkIn(buf: ByteArray, length: Int, timeoutMs: Int): Int {
            asked += length
            return if (length > most()) -1 else base.bulkIn(buf, length, timeoutMs)
        }
    }

    @Test fun aPhoneThatRefusesLargeReadsIsReadInSmallerPieces() {
        for (most in listOf(256, 128, 64, 32)) for (unknown in listOf(false, true)) {
            val payloads = listOf(bytes(3_000_000), bytes(180_000), bytes(20_000), bytes(1_048_576), bytes(1_100_000))
            var n = 0
            val base = ScriptedDevice { _, _, _ -> Reply(payloads[n], unknownLength = unknown) }
            val phone = ShortOfMemory(base) { most * 1024 }
            val t = UsbPtpTransport(phone)
            for (i in payloads.indices) {
                n = i
                val sink = ByteArraySink()
                assertEquals("$most KB, object $i", PtpRc.OK, t.transaction(PtpOp.GetObject, longArrayOf(1), null, sink, 3000).code)
                assertArrayEquals("$most KB, object $i", payloads[i], sink.bytes())
            }
            assertEquals(most * 1024, t.smallestRead)
            assertEquals("no failed transaction, so nothing is cancelled", emptyList<Int>(), base.controlRequests)
            // Per file: the sizes above the limit are tried once each, then the size that works is kept.
            val files = if (unknown) 4 else 3
            assertEquals("$most KB, length unknown: $unknown", files.toLong(), t.refusedReads)
            assertTrue(t.linkInfo, t.linkInfo.contains("large reads refused by Android: $files (then at least $most KB at a time)"))
            assertTrue("few refused tries", phone.asked.count { it > most * 1024 } <= files * Integer.numberOfTrailingZeros(512 / most))
        }
    }

    /** Memory that was short for one photo is asked for again with the next one. */
    @Test fun theNextPhotoIsReadInLargePiecesAgain() {
        var most = 64 * 1024
        val phone = ShortOfMemory(ScriptedDevice { _, _, _ -> Reply(bytes(2_000_000)) }) { most }
        val t = UsbPtpTransport(phone)
        assertEquals(PtpRc.OK, t.transaction(PtpOp.GetObject, longArrayOf(1), null, ByteArraySink(), 1000).code)
        most = Int.MAX_VALUE; phone.asked.clear()
        assertEquals(PtpRc.OK, t.transaction(PtpOp.GetObject, longArrayOf(1), null, ByteArraySink(), 1000).code)
        assertEquals(UsbPtpTransport.LARGE_READ, phone.asked.max())
        assertEquals(1L, t.refusedReads)
    }

    /** Answers, settings and live pictures never ask for more than the kernel always finds; only photos and videos do. */
    @Test fun readsAskForNoMoreThanTheyNeed() {
        fun largest(size: Int): Int {
            val phone = ShortOfMemory(ScriptedDevice { _, _, _ -> Reply(bytes(size)) }) { Int.MAX_VALUE }
            val t = UsbPtpTransport(phone)
            assertEquals(PtpRc.OK, t.transaction(PtpOp.GetObject, longArrayOf(1), null, ByteArraySink(), 1000).code)
            assertEquals(0L, t.refusedReads)
            return phone.asked.max()
        }
        assertEquals("a list of settings", UsbPtpTransport.SMALL_READ, largest(20_000))
        assertEquals("a live picture", UsbPtpTransport.SMALL_READ, largest(250_000))
        assertEquals("a photo", UsbPtpTransport.LARGE_READ, largest(5_000_000))
    }

    /** A camera that does not answer is waited for once: a read that ran out of time is not repeated in smaller pieces. */
    @Test fun aTimedOutReadIsNotRepeated() {
        var reads = 0
        val base = ScriptedDevice { _, _, _ -> Reply(bytes(2_000_000)) }
        val t = UsbPtpTransport(object : UsbPipes by base {
            override fun bulkIn(buf: ByteArray, length: Int, timeoutMs: Int): Int {
                if (length <= UsbPtpTransport.SMALL_READ) return base.bulkIn(buf, length, timeoutMs)
                reads++; Thread.sleep(timeoutMs.toLong()); return -1
            }
        })
        assertTrue(runCatching { t.transaction(PtpOp.GetObject, longArrayOf(1), null, ByteArraySink(), 120) }.exceptionOrNull() is PtpException)
        assertEquals(1, reads)
        assertEquals(0L, t.refusedReads)
    }

    /** The cable is out: every read fails at once. The transaction ends quickly instead of trying for long. */
    @Test fun aReadThatAlwaysFailsEndsTheTransactionAtOnce() {
        val base = ScriptedDevice { _, _, _ -> Reply(bytes(5_000_000)) }
        var reads = 0
        val t = UsbPtpTransport(object : UsbPipes by base {
            override fun bulkIn(buf: ByteArray, length: Int, timeoutMs: Int): Int = if (reads++ == 0) base.bulkIn(buf, length, timeoutMs) else -1
        })
        val started = System.nanoTime()
        assertTrue(runCatching { t.transaction(PtpOp.GetObject, longArrayOf(1), null, ByteArraySink(), 3000) }.exceptionOrNull() is PtpException)
        assertTrue("few tries", reads < 10)
        assertTrue("no waiting", (System.nanoTime() - started) / 1_000_000 < 1000)
        assertEquals("the size was not the reason", 0L, t.refusedReads)
    }

    /** A bad cable: a read fails after it has taken data from the camera. The repeated read must not turn that into a shorter "good" file. */
    @Test fun dataLostInAFailedReadIsNoticed() {
        for (failAt in listOf(2, 3, 5)) {
            val base = ScriptedDevice { _, _, _ -> Reply(bytes(3_000_000)) }
            var reads = 0
            val t = UsbPtpTransport(object : UsbPipes by base {
                override fun bulkIn(buf: ByteArray, length: Int, timeoutMs: Int): Int {
                    val n = base.bulkIn(buf, length, timeoutMs)
                    return if (++reads == failAt) -1 else n
                }
            })
            val e = runCatching { t.transaction(PtpOp.GetObject, longArrayOf(1), null, ByteArraySink(), 3000) }.exceptionOrNull()
            assertTrue("read $failAt: $e", e is PtpException && e.message!!.contains("ended after"))
            assertTrue("the camera is told to stop", UsbPtpTransport.REQ_CANCEL in base.controlRequests)
        }
    }

    @Test fun superSpeedPacketSizeWorks() {
        val payload = bytes(1024 * 3 - 12)
        val t = UsbPtpTransport(ScriptedDevice(inPacketSize = 1024) { _, _, _ -> Reply(payload) })
        val sink = ByteArraySink()
        t.transaction(PtpOp.GetObject, longArrayOf(1), null, sink, 1000)
        assertArrayEquals(payload, sink.bytes())
    }

    @Test fun unknownLengthDataPhaseForObjectsOver4GB() {
        // Container length 0xFFFFFFFF: the data phase ends at the short packet / ZLP.
        for (size in listOf(100, 512 - 12, 32 * 1024 - 12, 32 * 1024, 700_000, 1024 * 1024 - 12)) {
            val payload = bytes(size)
            val t = UsbPtpTransport(ScriptedDevice { _, _, _ -> Reply(payload, unknownLength = true) })
            val sink = StreamSink(java.io.ByteArrayOutputStream())
            var total = -2L
            val probe = object : PtpDataSink {
                override fun begin(totalLength: Long) { total = totalLength }
                override fun write(buf: ByteArray, off: Int, len: Int) = sink.write(buf, off, len)
            }
            t.transaction(PtpOp.GetObject, longArrayOf(1), null, probe, 1000)
            assertEquals(-1L, total)
            assertEquals("size $size", size.toLong(), sink.written)
        }
    }

    @Test fun dataOutPhaseIsFramedAndTerminated() {
        var got: ByteArray? = null
        val dev = ScriptedDevice { _, _, d -> got = d; Reply() }
        val t = UsbPtpTransport(dev)
        t.transaction(PtpOp.SonySetControlDeviceA, longArrayOf(0xD21E), byteArrayOf(0x90.toByte(), 1, 0, 0), null, 1000)
        assertArrayEquals(byteArrayOf(0x90.toByte(), 1, 0, 0), got)
        // A data container that is an exact multiple of the packet size needs a ZLP.
        t.transaction(PtpOp.SonySetControlDeviceA, longArrayOf(0xD21E), ByteArray(512 - 12), null, 1000)
        assertEquals(1, dev.zlpsWritten)
    }

    @Test fun transactionIdsIncrementAndOpenSessionResets() {
        val dev = ScriptedDevice { _, _, _ -> Reply() }
        val t = UsbPtpTransport(dev)
        t.transaction(PtpOp.GetDeviceInfo, LongArray(0), null, null, 1000)
        t.transaction(PtpOp.GetStorageIDs, LongArray(0), null, null, 1000)
        t.resetTransactions()
        t.transaction(PtpOp.OpenSession, longArrayOf(1), null, null, 1000)
        t.transaction(PtpOp.GetStorageIDs, LongArray(0), null, null, 1000)
        assertEquals(listOf(1, 2, 0, 1), dev.commands.map { it.second })
    }

    @Test fun staleResponseFromEarlierTransactionIsDiscarded() {
        var n = 0
        val dev = ScriptedDevice { _, _, _ -> Reply(code = PtpRc.OK, staleFirst = n++ == 1) }
        val t = UsbPtpTransport(dev)
        t.transaction(PtpOp.GetDeviceInfo, LongArray(0), null, null, 1000)
        val r = t.transaction(PtpOp.GetStorageIDs, LongArray(0), null, null, 1000)
        assertEquals(2, r.transactionId)
    }

    @Test fun timeoutTriggersCancelAndStatusResyncThenNextTransactionWorks() {
        var hang = true
        val dev = ScriptedDevice { _, _, _ -> if (hang) Reply(hang = true) else Reply(bytes(10)) }
        val t = UsbPtpTransport(dev)
        try { t.transaction(PtpOp.GetObject, longArrayOf(0xFFFFC002L), null, ByteArraySink(), 100); fail() } catch (e: PtpException) {
            assertTrue(e.message!!.contains("timed out"))
        }
        assertEquals(listOf(UsbPtpTransport.REQ_CANCEL, UsbPtpTransport.REQ_GET_DEVICE_STATUS), dev.controlRequests)
        hang = false
        assertEquals(PtpRc.OK, t.transaction(PtpOp.GetObject, longArrayOf(1), null, ByteArraySink(), 100).code)
    }

    @Test fun cancelledDownloadResynchronisesTheDevice() {
        val dev = ScriptedDevice { _, _, _ -> Reply(bytes(2_000_000)) }
        val t = UsbPtpTransport(dev)
        var calls = 0
        val sink = StreamSink(java.io.ByteArrayOutputStream(), cancelled = { calls++ > 1 })
        try { t.transaction(PtpOp.GetObject, longArrayOf(5), null, sink, 1000); fail() } catch (_: PtpException) {}
        assertTrue(UsbPtpTransport.REQ_CANCEL in dev.controlRequests)
        // The device's queued remainder was cancelled; the session continues.
        assertEquals(PtpRc.OK, t.transaction(PtpOp.GetObject, longArrayOf(6), null, ByteArraySink(), 1000).code)
    }

    @Test fun nonOkResponsesArePassedThrough() {
        val t = UsbPtpTransport(ScriptedDevice { _, _, _ -> Reply(code = PtpRc.DeviceBusy) })
        assertEquals(PtpRc.DeviceBusy, t.transaction(PtpOp.GetObject, longArrayOf(0xFFFFC002L), null, ByteArraySink(), 1000).code)
    }

    @Test fun eventsAreReadFromInterruptEndpoint() {
        val dev = ScriptedDevice { _, _, _ -> Reply() }
        dev.queueEvent(0xC201, 0xFFFFC001L)
        val t = UsbPtpTransport(dev)
        val e = t.pollEvent(10)!!
        assertEquals(0xC201, e.code)
        assertEquals(0xFFFFC001L, e.param(0))
        assertEquals(null, t.pollEvent(10))
    }

    @Test fun closedTransportRejectsTransactions() {
        val t = UsbPtpTransport(ScriptedDevice { _, _, _ -> Reply() })
        t.close()
        try { t.transaction(PtpOp.GetDeviceInfo, LongArray(0), null, null, 100); fail() } catch (_: IllegalStateException) {}
    }
}
