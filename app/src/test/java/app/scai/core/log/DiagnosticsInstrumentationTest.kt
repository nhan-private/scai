package app.scai.core.log

import app.scai.core.live.JpegInfo
import app.scai.core.live.LiveViewMetrics
import app.scai.core.ptp.PtpOp
import app.scai.core.ptp.PtpRc
import app.scai.core.ptp.UsbPtpTransport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Phase 1 (read-only diagnostics): statistics, JPEG size reading, live-view metrics, link labels. */
class DiagnosticsInstrumentationTest {
    private val lv = 0xFFFFC002L

    private fun tx(op: Int, p: Long?, micros: Long, bytes: Long, rc: Int? = PtpRc.OK, at: Long = 0, err: String? = null) =
        TraceEntry(at, TraceEntry.Direction.TRANSACTION, op, listOfNotNull(p), rc, 0, bytes, micros, err)

    @Test fun statisticsCoverSummarisedRepeats() {
        val t = ProtocolTrace(capacity = 10)
        t.summarise(PtpOp.GetObject, lv)
        for (i in 1..100) t.record(tx(PtpOp.GetObject, lv, micros = i * 100L, bytes = 20_000L + i, at = i * 50L))
        t.record(tx(PtpOp.GetObject, lv, micros = 5_000, bytes = 0, rc = PtpRc.DeviceBusy, at = 5_100))
        t.record(tx(PtpOp.GetObject, lv, micros = 3_000_000, bytes = 0, rc = null, at = 8_200, err = "timeout"))
        val s = t.stats(PtpOp.GetObject, lv)
        assertNotNull(s); s!!
        assertEquals("every request counted, although only the first is stored", 102, s.count)
        assertEquals(2, s.failures)
        assertTrue(s.failureCodes.keys.toString(), s.failureCodes.keys.any { it.startsWith("0x2019") } && "exception" in s.failureCodes)
        assertEquals(100, s.minMicros)
        assertEquals(3_000_000, s.maxMicros)
        assertTrue("p95 within the recorded range: ${s.percentileMicros(95)}", s.percentileMicros(95) in 9_000..3_000_000)
        assertEquals(20_100L, s.maxBytesIn)
        assertTrue(t.dump().contains("Per-operation statistics"))
        assertTrue(t.dump().contains("0x1009(0xFFFFC002)"))
        assertTrue("the ring keeps few entries but stats keep all", t.snapshot().size <= 10)
    }

    /** A minimal baseline JPEG header: SOI, APP0, DQT stub, SOF0 640×360. */
    private fun jpegHeader(w: Int, h: Int): ByteArray = byteArrayOf(
        0xFF.toByte(), 0xD8.toByte(),
        0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01, 0x01, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00,
        0xFF.toByte(), 0xDB.toByte(), 0x00, 0x04, 0x00, 0x00,
        0xFF.toByte(), 0xC0.toByte(), 0x00, 0x11, 0x08, (h shr 8).toByte(), h.toByte(), (w shr 8).toByte(), w.toByte(), 0x03,
        0x01, 0x22, 0x00, 0x02, 0x11, 0x01, 0x03, 0x11, 0x01,
        0xFF.toByte(), 0xDA.toByte(), 0x00, 0x02, 0x00, 0x00, 0xFF.toByte(), 0xD9.toByte(),
    )

    @Test fun jpegDimensionsAreReadFromTheHeader() {
        assertEquals(640 to 360, JpegInfo.dimensions(jpegHeader(640, 360)))
        assertEquals(1024 to 576, JpegInfo.dimensions(byteArrayOf(1, 2, 3) + jpegHeader(1024, 576), 3))
        assertNull(JpegInfo.dimensions(byteArrayOf(0, 1, 2, 3, 4, 5)))
        assertNull(JpegInfo.dimensions(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())))
    }

    @Test fun liveViewMetricsReportWhatHappened() {
        val m = LiveViewMetrics()
        assertNull(m.summary())
        val j = jpegHeader(640, 360)
        repeat(10) { m.request(lockWaitMicros = 2_000, requestMicros = 30_000); m.frame(j, j.size + 16, 0, j.size) }
        m.request(1_000, 5_000); m.noJpeg(8)
        m.request(1_000, 5_000); m.notOk(PtpRc.DeviceBusy)
        val r = m.report()
        assertTrue(r, r.contains("requests 12") && r.contains("frames 10") && r.contains("non-JPEG replies 1") && r.contains("0x2019"))
        assertTrue(r, r.contains("JPEG size first 640×360"))
        assertTrue(m.summary()!!.contains("640×360"))
    }

    @Test fun usbSpeedIsDerivedFromThePacketSize() {
        assertEquals("SuperSpeed (USB 3.x)", UsbPtpTransport.usbSpeedLabel(1024))
        assertEquals("High Speed (USB 2.0)", UsbPtpTransport.usbSpeedLabel(512))
        assertEquals("Full Speed (USB 1.1)", UsbPtpTransport.usbSpeedLabel(64))
        assertEquals("unknown", UsbPtpTransport.usbSpeedLabel(0))
    }
}
