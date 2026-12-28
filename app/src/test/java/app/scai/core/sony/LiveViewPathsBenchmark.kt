package app.scai.core.sony

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import app.scai.core.camera.LiveFrame
import app.scai.core.live.MonitorPipeline
import app.scai.core.ptp.PtpContainer
import app.scai.core.ptp.PtpOp
import app.scai.core.ptp.PtpRc
import app.scai.core.ptp.PtpSession
import app.scai.core.ptp.UsbPipes
import app.scai.core.ptp.UsbPtpTransport
import app.scai.core.ptp.ByteArraySink
import app.scai.core.remoteapi.LiveviewStreamParser
import app.scai.settings.InputProfile
import app.scai.settings.SettingsRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.locks.LockSupport
import kotlin.concurrent.thread
import kotlin.random.Random

/**
 * Cross-path measurements of the components that every Sony camera shares, using SCAI's real code:
 *  A  MonitorPipeline (decode + tools) ceiling, shared by PTP, Remote API and UVC-with-LUT paths
 *  B  UsbPtpTransport + PtpSession framing/copy cost, with an explicit link model (packet size, bandwidth)
 *  C  Remote API live-view stream parser over a real TCP socket, pushed vs paced
 * No camera is involved. Link bandwidths and camera delays are explicit INPUTS, not measurements of
 * any camera. Decode/analysis timings are from the build host's JVM, not a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class LiveViewPathsBenchmark {
    private val out = StringBuilder()
    private fun line(s: String = "") { out.appendLine(s); println(s) }

    private fun photoJpeg(w: Int, h: Int, quality: Int = 80): ByteArray {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val px = IntArray(w * h); val r = Random(7)
        for (y in 0 until h) for (x in 0 until w) {
            val n = r.nextInt(-14, 15)
            px[y * w + x] = Color.rgb(((x * 255 / w) + n).coerceIn(0, 255), ((y * 255 / h) + n).coerceIn(0, 255), (128 + n + (x xor y and 31)).coerceIn(0, 255))
        }
        b.setPixels(px, 0, w, 0, 0, w, h)
        Canvas(b).drawCircle(w / 2f, h / 2f, h / 4f, Paint().apply { color = Color.WHITE })
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
    }

    // ------------------------------------------------------------------ A
    private fun pipelineCeiling(w: Int, h: Int, mode: Int): String {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val settings = SettingsRepository(ctx).apply {
            updateMonitor { when (mode) { 2 -> it.copy(tools = 7, scopes = 7, exposureMeter = true, profile = InputProfile.SLog3); 1 -> it.copy(tools = 0, scopes = 1, exposureMeter = false, profile = InputProfile.Rec709); else -> it.copy(tools = 0, scopes = 0, exposureMeter = false, profile = InputProfile.Rec709) } }
            setProcessingWidth(960)
        }
        val p = MonitorPipeline(settings) { null }
        val jpg = photoJpeg(w, h)
        // Source as fast as the pipeline will take it (conflated, newest wins): displayed/s = 1/(decode+analysis).
        val frames = flow { val end = System.nanoTime() + 4_000_000_000L; while (System.nanoTime() < end) { emit(LiveFrame(jpg, 0, jpg.size, System.nanoTime())); delay(1) } }
        val t0 = System.nanoTime()
        runBlocking { p.runJpeg(frames) }
        val dt = (System.nanoTime() - t0) / 1e9
        val f = p.frames.value!!; val c = p.counters()
        return "%4dx%-5d %-9s max %6.1f fps | decode %5.1f ms  analysis %5.1f ms | bitmap allocations %d".format(w, h, when (mode) { 2 -> "all tools"; 1 -> "DEFAULT"; else -> "none" }, c.displayed / dt, f.decodeMillis, f.analysisMillis, c.bitmapAllocations)
    }

    // ------------------------------------------------------------------ B
    /** USB pipes that serve a canned live-view GetObject and charge time for the link: bytes / bandwidth. */
    private class LinkPipes(override val inPacketSize: Int, val jpeg: ByteArray, val bytesPerSec: Double, val perTransferUs: Long) : UsbPipes {
        override val description = "link model"
        override val outPacketSize = inPacketSize
        override val hasInterruptIn = false
        override val interfaceNumber = 0
        private val q = ArrayDeque<ByteArray>()
        private var cur: ByteArray? = null; private var pos = 0
        private var tid = 0
        private fun container(type: Int, code: Int, payload: ByteArray) =
            ByteBuffer.allocate(12 + payload.size).order(ByteOrder.LITTLE_ENDIAN).putInt(12 + payload.size).putShort(type.toShort()).putShort(code.toShort()).putInt(tid).put(payload).array()
        override fun bulkOut(buf: ByteArray, offset: Int, length: Int, timeoutMs: Int): Int {
            if (length == 0) return 0
            tid = ByteBuffer.wrap(buf, offset, length).order(ByteOrder.LITTLE_ENDIAN).getInt(offset + 8)
            q += container(PtpContainer.DATA, PtpOp.GetObject, jpeg)
            q += container(PtpContainer.RESPONSE, PtpRc.OK, ByteArray(0))
            return length
        }
        override fun bulkIn(buf: ByteArray, length: Int, timeoutMs: Int): Int {
            val t = cur ?: q.removeFirstOrNull()?.also { cur = it; pos = 0 } ?: return -1
            val n = minOf(length, t.size - pos)
            System.arraycopy(t, pos, buf, 0, n); pos += n
            if (pos >= t.size) cur = null
            if (bytesPerSec.isFinite()) LockSupport.parkNanos((n / bytesPerSec * 1e9).toLong() + perTransferUs * 1000)
            return n
        }
        override fun interruptIn(buf: ByteArray, length: Int, timeoutMs: Int) = -1
        override fun control(requestType: Int, request: Int, value: Int, index: Int, buf: ByteArray?, length: Int, timeoutMs: Int) = 0
        override fun close() {}
    }

    private fun usbLoop(packet: Int, jpg: ByteArray, mbps: Double, perTransferUs: Long, seconds: Int): String {
        val pipes = LinkPipes(packet, jpg, mbps * 1e6, perTransferUs)
        val session = PtpSession(UsbPtpTransport(pipes))
        val n = if (mbps.isFinite()) 0 else 3000
        var frames = 0
        val t0 = System.nanoTime(); val end = t0 + seconds * 1_000_000_000L
        runBlocking {
            while (if (n > 0) frames < n else System.nanoTime() < end) {
                session.exclusive { tx(PtpOp.GetObject, 0xFFFFC002L, sink = ByteArraySink(), timeoutMs = 3000) }
                frames++
            }
        }
        val dt = (System.nanoTime() - t0) / 1e9
        return "%.0f fps  (%.2f ms per frame)".format(frames / dt, dt * 1000 / frames)
    }

    // ------------------------------------------------------------------ C
    private fun remoteApiStream(jpg: ByteArray, frameIntervalMs: Long, seconds: Int): String {
        val packet = run {
            val o = ByteArrayOutputStream()
            fun p(seq: Int): ByteArray {
                val b = ByteArrayOutputStream()
                b.write(byteArrayOf(0xFF.toByte(), 1, (seq shr 8).toByte(), seq.toByte(), 0, 0, 0, 0))
                val ph = ByteArray(128); ph[0] = 0x24; ph[1] = 0x35; ph[2] = 0x68; ph[3] = 0x79
                ph[4] = (jpg.size shr 16).toByte(); ph[5] = (jpg.size shr 8).toByte(); ph[6] = jpg.size.toByte(); ph[7] = 4
                b.write(ph); b.write(jpg); b.write(ByteArray(4)); return b.toByteArray()
            }
            { seq: Int -> p(seq) }
        }
        val server = ServerSocket(0)
        val srv = thread(isDaemon = true) {
            runCatching {
                server.accept().use { s ->
                    s.tcpNoDelay = true
                    val inp = s.getInputStream(); var last = 0; while (true) { val c = inp.read(); if (c < 0) break; last = (last shl 8) or c; if (last == 0x0D0A0D0A) break }
                    val o = s.getOutputStream()
                    o.write("HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nConnection: close\r\n\r\n".toByteArray())
                    var seq = 0; val end = System.nanoTime() + (seconds + 1) * 1_000_000_000L
                    while (System.nanoTime() < end) { o.write(packet(seq++ and 0xFFFF)); o.flush(); if (frameIntervalMs > 0) Thread.sleep(frameIntervalMs) }
                }
            }
        }
        val c = URL("http://127.0.0.1:${server.localPort}/liveview").openConnection() as HttpURLConnection
        c.connectTimeout = 5000; c.readTimeout = 8000
        val parser = LiveviewStreamParser(c.inputStream.buffered(256 * 1024))
        var frames = 0; var bytes = 0L
        val t0 = System.nanoTime(); val end = t0 + seconds * 1_000_000_000L
        while (System.nanoTime() < end) { val p = parser.next() ?: break; if (p.type == 1) { frames++; bytes += p.size } }
        val dt = (System.nanoTime() - t0) / 1e9
        c.disconnect(); server.close(); srv.join(2000)
        return "%.0f fps  %.1f MB/s".format(frames / dt, bytes / dt / 1e6)
    }

    @Test fun report() {
        line("CROSS-PATH LIVE VIEW COMPONENT MEASUREMENTS (SCAI code; no camera; host JVM)")
        line("Link bandwidths and camera delays are INPUTS. Nothing here is a measurement of any Sony body or of a phone.")
        line()
        line("A  Shared downstream pipeline (MonitorPipeline: BitmapFactory decode + analysis), source as fast as accepted")
        for ((w, h) in listOf(640 to 424, 1024 to 680, 1920 to 1080)) for (t in listOf(0, 1, 2)) line("   " + pipelineCeiling(w, h, t))
        line()
        line("B  USB PTP transport + session, per-frame software cost and link-model ceiling (no camera latency)")
        val j1 = photoJpeg(1024, 680); val j2 = photoJpeg(1920, 1080); val j3 = photoJpeg(3840, 2160)
        line("   frame sizes: 1024x680 = ${j1.size} B, 1920x1080 = ${j2.size} B, 3840x2160 = ${j3.size} B")
        for (pk in listOf(512, 1024)) line("   packet %4d, unlimited link, 1024x680: %s".format(pk, usbLoop(pk, j1, Double.POSITIVE_INFINITY, 0, 0)))
        for ((name, mb) in listOf("USB 2.0 high-speed, 35 MB/s assumed" to 35.0, "Wi-Fi PTP/IP-class, 5 MB/s assumed" to 5.0, "Wi-Fi PTP/IP-class, 2 MB/s assumed" to 2.0)) {
            for ((sn, j) in listOf("1024x680" to j1, "1920x1080" to j2, "3840x2160" to j3)) line("   %-38s %-10s %s".format(name, sn, usbLoop(512, j, mb, 100, 3)))
        }
        line()
        line("C  Remote API (Wi-Fi HTTP) live-view stream parser over a real TCP socket, 1024x680 frames")
        line("   pushed as fast as possible : " + remoteApiStream(j1, 0, 3))
        line("   camera paces at 33 ms      : " + remoteApiStream(j1, 33, 3))
        line("   camera paces at 100 ms     : " + remoteApiStream(j1, 100, 3))
        File("build/reports").mkdirs()
        File("build/reports/scai-liveview-paths.txt").writeText(out.toString())
    }
}
