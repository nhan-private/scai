package app.scai.core.sony

import app.scai.core.camera.Capability
import app.scai.core.camera.UnsupportedByCameraException
import app.scai.core.error.UserFacingException
import app.scai.core.ptp.PtpIpTransport
import app.scai.core.ptp.PtpSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.io.OutputStream
import java.security.MessageDigest
import java.util.UUID

/**
 * Card browsing, download and deletion (MTP mode) with SCAI's real [PtpCardSession] against the
 * simulated camera's card over PTP/IP. The card behaviour is scripted; these tests prove SCAI's
 * handling (guards, confirmation, streaming), not that a Sony body behaves this way.
 */
class CardMediaSimTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @After fun tearDown() = scope.cancel()

    private fun connect(sim: SimulatedSonyCamera): PtpCardSession = runBlocking {
        val t = PtpIpTransport.connect("127.0.0.1", UUID.randomUUID(), "card-test", port = sim.port)
        PtpCardSession(PtpSession(t), scope) { false }.also { it.start() }
    }

    private fun cardWith(sim: SimulatedSonyCamera, vararg names: String) =
        names.forEachIndexed { i, n -> sim.card += SimulatedSonyCamera.CardFile(100 + i, n, SimulatedSonyCamera.fakeJpeg(20_000 + i)) }

    private inline fun <reified T : Throwable> expect(block: () -> Unit): T {
        try { block() } catch (e: Throwable) { if (e is T) return e; throw e }
        fail("expected ${T::class.simpleName}"); throw IllegalStateException()
    }

    @Test fun deleteIsOfferedOnlyWhenTheCameraListsDeleteObject() = SimulatedSonyCamera(mtp = true, cardDelete = false).use { sim ->
        cardWith(sim, "DSC00001.JPG")
        val s = connect(sim)
        assertFalse(Capability.CONTENT_DELETE in s.capabilities.value)
        val item = runBlocking { s.listMedia() }.single()
        expect<UnsupportedByCameraException> { runBlocking { s.deleteMedia(item) } }
        assertEquals("nothing sent to the camera", 0, sim.deleteCalls.get())
        assertEquals(1, sim.card.size)
    }

    @Test fun deletedFileIsGoneFromTheCameraAndTheList() = SimulatedSonyCamera(mtp = true, cardDelete = true).use { sim ->
        cardWith(sim, "DSC00001.JPG", "DSC00002.JPG")
        val s = connect(sim)
        assertTrue(Capability.CONTENT_DELETE in s.capabilities.value)
        assertTrue(s.diagnostics(), s.diagnostics().contains("DeleteObject offered: yes"))
        val items = runBlocking { s.listMedia() }
        runBlocking { s.deleteMedia(items.first { it.name == "DSC00001.JPG" }) }
        assertEquals(listOf("DSC00002.JPG"), sim.card.map { it.name })
        assertEquals(listOf("DSC00002.JPG"), runBlocking { s.listMedia() }.map { it.name })
    }

    @Test fun cameraThatAnswersOkButKeepsTheFileIsReportedAsNotDeleted() = SimulatedSonyCamera(mtp = true, cardDelete = true).use { sim ->
        cardWith(sim, "DSC00001.JPG")
        sim.deleteKeepsFile = true
        val s = connect(sim)
        val e = expect<UserFacingException> { runBlocking { s.deleteMedia(runBlocking { s.listMedia() }.single()) } }
        assertTrue(e.message, e.message!!.contains("still on the memory card"))
    }

    @Test fun protectedFileIsNotSentForDeletion() = SimulatedSonyCamera(mtp = true, cardDelete = true).use { sim ->
        cardWith(sim, "DSC00001.JPG")
        sim.card.single().protected = true
        val s = connect(sim)
        val e = expect<UserFacingException> { runBlocking { s.deleteMedia(runBlocking { s.listMedia() }.single()) } }
        assertTrue(e.message, e.message!!.contains("protected"))
        assertEquals(0, sim.deleteCalls.get())
        assertEquals(1, sim.card.size)
    }

    /** Object handles are only valid per session: a stale listing must never delete another file. */
    @Test fun staleListingNeverDeletesADifferentFile() = SimulatedSonyCamera(mtp = true, cardDelete = true).use { sim ->
        cardWith(sim, "DSC00001.JPG")
        val s = connect(sim)
        val stale = runBlocking { s.listMedia() }.single()
        // The card changed behind SCAI's back: another file now has the same handle.
        sim.card.clear()
        sim.card += SimulatedSonyCamera.CardFile(stale.id.toInt(), "DSC09999.JPG", SimulatedSonyCamera.fakeJpeg(30_000))
        val e = expect<UserFacingException> { runBlocking { s.deleteMedia(stale) } }
        assertTrue(e.message, e.message!!.contains("card has changed"))
        assertEquals(0, sim.deleteCalls.get())
        assertEquals("DSC09999.JPG", sim.card.single().name)
    }

    /** ObjectInfo has 32 bits for the size. The real one is asked for only where the camera lists the operation, and only for such files. */
    @Test fun theRealSizeOfAMovieFrom4GBOnIsAskedFor() {
        val real = 5_368_709_120L
        for (offered in listOf(true, false)) SimulatedSonyCamera(mtp = true, cardDelete = true, objectProps = offered).use { sim ->
            sim.card += SimulatedSonyCamera.CardFile(300, "C0001.MP4", ByteArray(64), statedSize = real)
            sim.card += SimulatedSonyCamera.CardFile(301, "C0002.MP4", ByteArray(64))
            val s = connect(sim)
            val items = runBlocking { s.listMedia() }.associateBy { it.name }
            assertEquals(if (offered) real else 0xFFFFFFFFL, items.getValue("C0001.MP4").size)
            assertEquals(64L, items.getValue("C0002.MP4").size)
            // Deleting compares the size again, so it must see the same one.
            runBlocking { s.deleteMedia(items.getValue("C0001.MP4")) }
            assertEquals(listOf("C0002.MP4"), sim.card.map { it.name })
        }
    }

    /** A large movie streams to its destination in chunks; SCAI never holds the file in memory. */
    @Test fun largeFileStreamsByteForByteWithoutBufferingTheWholeFile() = SimulatedSonyCamera(mtp = true).use { sim ->
        val size = 96 * 1024 * 1024
        val bytes = ByteArray(size).also { java.util.Random(7).nextBytes(it) }
        bytes[4] = 'f'.code.toByte(); bytes[5] = 't'.code.toByte(); bytes[6] = 'y'.code.toByte(); bytes[7] = 'p'.code.toByte()
        sim.card += SimulatedSonyCamera.CardFile(200, "C0001.MP4", bytes)
        val expected = MessageDigest.getInstance("SHA-256").digest(bytes)
        val s = connect(sim)
        val item = runBlocking { s.listMedia() }.single()
        val digest = MessageDigest.getInstance("SHA-256")
        var count = 0L
        val sink = object : OutputStream() {
            override fun write(b: Int) { digest.update(b.toByte()); count++ }
            override fun write(b: ByteArray, off: Int, len: Int) { digest.update(b, off, len); count += len }
        }
        val rt = Runtime.getRuntime()
        System.gc(); val before = rt.totalMemory() - rt.freeMemory()
        var peak = before
        var progressCalls = 0
        var firstProgressAt = -1L
        val t0 = System.nanoTime()
        val written = runBlocking { s.download(item, sink) { _, _ ->
            if (firstProgressAt < 0) firstProgressAt = count
            progressCalls++; peak = maxOf(peak, rt.totalMemory() - rt.freeMemory()) } }
        val secs = (System.nanoTime() - t0) / 1e9
        assertEquals(size.toLong(), written)
        assertEquals(size.toLong(), count)
        assertArrayEquals(expected, digest.digest())
        assertTrue("progress reported while streaming ($progressCalls; throttled to one per 100 ms)", progressCalls >= 2)
        // Streaming: the destination had received data long before the transfer ended.
        assertTrue("first bytes reached the destination early ($firstProgressAt)", firstProgressAt in 0 until size / 10)
        val growthMb = (peak - before) / 1_048_576.0
        val line = ("Large file [SIM]: %d MB over PTP/IP loopback in %.2f s (%.0f MB/s), progress callbacks %d, first data at %d KB, " +
            "peak heap growth %.1f MB (includes uncollected garbage; informative only)")
            .format(size / 1_048_576, secs, size / 1_048_576.0 / secs, progressCalls, firstProgressAt / 1024, growthMb)
        println(line)
        File("build/reports").mkdirs(); File("build/reports/scai-card-large-file.txt").writeText(line + "\n")
    }
}
