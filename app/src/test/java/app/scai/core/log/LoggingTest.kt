package app.scai.core.log

import app.scai.core.ptp.ByteArraySink
import app.scai.core.ptp.PtpDataSink
import app.scai.core.ptp.PtpEventData
import app.scai.core.ptp.PtpException
import app.scai.core.ptp.PtpOp
import app.scai.core.ptp.PtpRc
import app.scai.core.ptp.PtpResponse
import app.scai.core.ptp.PtpTransport
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class LoggingTest {

    /** Minimal scripted transport: answers every op with [code] and [payload]. */
    private class ScriptedTransport(var code: Int = PtpRc.OK, var payload: ByteArray = ByteArray(0), var throwOn: Int? = null) : PtpTransport {
        override val description = "scripted"
        override val isOpen = true
        override fun transaction(op: Int, params: LongArray, dataOut: ByteArray?, sink: PtpDataSink?, timeoutMs: Int): PtpResponse {
            if (op == throwOn) throw PtpException("USB read failed")
            sink?.begin(payload.size.toLong()); sink?.write(payload, 0, payload.size)
            return PtpResponse(code, 1, LongArray(0))
        }
        override fun pollEvent(timeoutMs: Int): PtpEventData? = PtpEventData(0xC203, 0, longArrayOf(0xD21E))
        override fun resetTransactions() {}
        override fun close() {}
    }

    @Before fun reset() { ScaiLog.clear(); ScaiLog.minRingLevel = LogLevel.INFO }

    @Test fun logRingKeepsInfoAndAboveAndFeedsSinks() {
        val seen = mutableListOf<LogEntry>()
        val sink = LogSink { e, _ -> seen += e }
        ScaiLog.addSink(sink)
        try {
            ScaiLog.d("T", "debug")
            ScaiLog.i("T", "info")
            ScaiLog.e("T", "boom", IllegalStateException("x"))
        } finally { ScaiLog.removeSink(sink) }
        assertEquals(3, seen.size)
        val ring = ScaiLog.entries.value
        assertEquals(listOf("info", "boom"), ring.map { it.message })
        assertEquals("IllegalStateException: x", ring.last().error)
    }

    @Test fun logRingIsBounded() {
        repeat(ScaiLog.CAPACITY + 50) { ScaiLog.i("T", "m$it") }
        val ring = ScaiLog.snapshot()
        assertEquals(ScaiLog.CAPACITY, ring.size)
        assertEquals("m${ScaiLog.CAPACITY + 49}", ring.last().message)
    }

    @Test fun tracingTransportRecordsTransactionsWithoutChangingThem() {
        val trace = ProtocolTrace()
        val inner = ScriptedTransport(payload = byteArrayOf(1, 2, 3, 4))
        val t = TracingPtpTransport(inner, trace)
        val sink = ByteArraySink()
        val r = t.transaction(PtpOp.GetDeviceInfo, LongArray(0), null, sink, 1000)
        assertEquals(PtpRc.OK, r.code)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), sink.bytes())
        t.transaction(PtpOp.SonySetControlDeviceA, longArrayOf(0xD21E), byteArrayOf(9, 9), null, 1000)
        t.pollEvent(10)
        val entries = trace.snapshot()
        assertEquals(3, entries.size)
        assertEquals(4L, entries[0].bytesIn)
        assertEquals(2, entries[1].bytesOut)
        assertEquals(listOf(0xD21EL), entries[1].params)
        assertEquals(TraceEntry.Direction.EVENT, entries[2].direction)
        assertTrue(trace.dump().contains("OP  0x9205(0xD21E) -> OK"))
    }

    @Test fun failuresAreRecordedAndRethrown() {
        val trace = ProtocolTrace()
        val t = TracingPtpTransport(ScriptedTransport(throwOn = PtpOp.GetObject), trace)
        try { t.transaction(PtpOp.GetObject, longArrayOf(1), null, null, 1000); fail() } catch (_: PtpException) {}
        val e = trace.snapshot().single()
        assertNull(e.responseCode)
        assertEquals("USB read failed", e.error)
    }

    @Test fun highRateOperationsAreCountedNotStored() {
        val trace = ProtocolTrace().apply { summarise(PtpOp.GetObject, 0xFFFFC002L) }
        val t = TracingPtpTransport(ScriptedTransport(), trace)
        repeat(100) { t.transaction(PtpOp.GetObject, longArrayOf(0xFFFFC002L), null, ByteArraySink(), 1000) }
        t.transaction(PtpOp.GetObject, longArrayOf(0xFFFFC001L), null, ByteArraySink(), 1000) // a capture download is kept
        assertEquals(2, trace.snapshot().size)
        assertEquals(100L, trace.summary()["0x1009(0xFFFFC002)"])
    }

    @Test fun refusedSummarisedOperationsAreAlwaysStored() {
        val trace = ProtocolTrace().apply { summarise(PtpOp.GetObject, 0xFFFFC002L) }
        val inner = ScriptedTransport(code = PtpRc.DeviceBusy)
        val t = TracingPtpTransport(inner, trace)
        repeat(5) { t.transaction(PtpOp.GetObject, longArrayOf(0xFFFFC002L), null, ByteArraySink(), 1000) }
        assertEquals(5, trace.snapshot().size)
    }
}
