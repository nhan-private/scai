package app.scai.core.remoteapi

import app.scai.core.camera.PropId
import app.scai.core.sony.SimulatedSonyCamera
import app.scai.core.sony.SonyPtpCameraSimulationTest.RecordingReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicInteger

class RemoteApiSimulationTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @After fun tearDown() = scope.cancel()

    /** Minimal Camera Remote API responder (camera service + postview + liveview). */
    private class Sim(val originalPostview: Boolean, @Volatile var shootMode: String = "still", val shootModes: List<String> = listOf("still", "movie")) : AutoCloseable {
        val jpeg = SimulatedSonyCamera.fakeJpeg(150_000)
        val liveFrame = SimulatedSonyCamera.fakeJpeg(4000)
        val calls = mutableListOf<String>()
        var postviewSize = "2M"
        /** The live view goes on until the app hangs up, as on a camera. */
        @Volatile var endless = false
        fun sent(method: String) = synchronized(calls) { calls.count { it == method } }
        val server = MiniHttpServer { path, body, out -> route(path, body, out) }
        val base get() = "http://127.0.0.1:${server.port}"

        private fun route(path: String, body: ByteArray, out: MiniHttpServer.Response) {
            when {
                path.startsWith("/sony/camera") -> {
                    val req = JSONObject(body.decodeToString())
                    val m = req.getString("method")
                    synchronized(calls) { calls += m }
                    val result: Any = when (m) {
                        "getAvailableApiList" -> JSONArray().put(JSONArray(listOf("getEvent", "actTakePicture", "startLiveview", "stopLiveview", "setIsoSpeedRate",
                            "setPostviewImageSize", "getAvailablePostviewImageSize", "startMovieRec", "stopMovieRec", "setShootMode", "getApplicationInfo")))
                        "getApplicationInfo" -> JSONArray().put("Smart Remote Control").put("4.30")
                        "getAvailablePostviewImageSize" -> JSONArray().put(postviewSize).put(JSONArray(if (originalPostview) listOf("2M", "Original") else listOf("2M")))
                        "setPostviewImageSize" -> { postviewSize = req.getJSONArray("params").getString(0); JSONArray().put(0) }
                        "getEvent" -> {
                            if (req.getJSONArray("params").getBoolean(0)) Thread.sleep(300)
                            JSONArray().put(JSONObject().put("type", "availableApiList").put("names", JSONArray(listOf("actTakePicture", "setIsoSpeedRate", "startLiveview", "setShootMode", "startMovieRec", "stopMovieRec"))))
                                .put(JSONObject().put("type", "cameraStatus").put("cameraStatus", "IDLE"))
                                .put(JSONObject().put("type", "isoSpeedRate").put("currentIsoSpeedRate", "200").put("isoSpeedRateCandidates", JSONArray(listOf("AUTO", "100", "200", "400"))))
                                .put(JSONObject().put("type", "shootMode").put("currentShootMode", shootMode).put("shootModeCandidates", JSONArray(shootModes)))
                                .put(JSONObject().put("type", "postviewImageSize").put("currentPostviewImageSize", postviewSize).put("postviewImageSizeCandidates", JSONArray()))
                                .put(JSONArray().put(JSONObject().put("type", "batteryInfo").put("levelNumer", 3).put("levelDenom", 4)))
                                .put(JSONArray().put(JSONObject().put("type", "storageInformation").put("numberOfRecordableImages", 812).put("recordableTime", 95)))
                        }
                        "setShootMode" -> { shootMode = req.getJSONArray("params").getString(0); JSONArray().put(0) }
                        "actTakePicture" -> JSONArray().put(JSONArray().put("$base/postview/pict20261130_120000_0.JPG"))
                        "startLiveview" -> JSONArray().put("$base/liveview/liveviewstream")
                        else -> JSONArray().put(0)
                    }
                    out.send(JSONObject().put("result", result).put("id", req.getInt("id")).toString().toByteArray())
                }
                path.startsWith("/postview") -> out.send(jpeg, "image/jpeg")
                path.startsWith("/liveview") -> out.stream { o -> var s = 0; while (endless || s < 5) { o.write(packet(s++, liveFrame)); o.flush(); if (endless) Thread.sleep(10) } }
            }
        }

        override fun close() = server.close()
    }

    @Test fun captureDownloadsOriginalWhenCameraOffersIt() {
        Sim(originalPostview = true).use { sim ->
            val rx = RecordingReceiver()
            val cam = RemoteApiCamera(RemoteApiClient("${sim.base}/sony", null), DiscoveredCamera("127.0.0.1", "DSC-RX100M5", "DSC-RX100M5", "${sim.base}/sony", false, ""), rx, scope)
            runBlocking { cam.start() }
            assertEquals("Original", sim.postviewSize)
            assertEquals("200", cam.properties.value.first { it.id == PropId.ISO }.valueLabel)
            assertEquals(75, cam.status.value.batteryPercent)
            assertEquals(812L, cam.status.value.remainingShots)
            runBlocking { cam.capture() }
            assertEquals(1, rx.files.size)
            val g = rx.files[0]
            assertEquals("pict20261130_120000_0.JPG", g.req.name)
            assertFalse(g.req.reducedPostview)
            assertArrayEquals(sim.jpeg, g.bytes)
            assertEquals(sim.jpeg.size.toLong(), g.req.expectedSize)
            runBlocking { cam.close() }
        }
    }

    @Test fun reducedPostviewIsLabelledNeverSilentlyDowngraded() {
        Sim(originalPostview = false).use { sim ->
            val rx = RecordingReceiver()
            val cam = RemoteApiCamera(RemoteApiClient("${sim.base}/sony", null), null, rx, scope)
            runBlocking { cam.start(); cam.capture() }
            assertTrue(rx.files.single().req.reducedPostview)
            runBlocking { cam.close() }
        }
    }

    /**
     * An Action Cam records loops and takes photos at intervals with commands of their own. Until 0.7.2 SCAI switched it to
     * "movie" and started an ordinary recording, whatever was set on the camera.
     */
    @Test fun everyWayOfRecordingHasItsOwnCommand() {
        val modes = listOf("movie", "still", "intervalstill", "looprec")
        for ((mode, start, stop) in listOf(Triple("movie", "startMovieRec", "stopMovieRec"), Triple("looprec", "startLoopRec", "stopLoopRec"), Triple("intervalstill", "startIntervalStillRec", "stopIntervalStillRec")))
            Sim(originalPostview = false, shootMode = mode, shootModes = modes).use { sim ->
                val cam = RemoteApiCamera(RemoteApiClient("${sim.base}/sony", null), DiscoveredCamera("127.0.0.1", "HDR-AS50", "HDR-AS50", "${sim.base}/sony", false, ""), RecordingReceiver(), scope)
                runBlocking { cam.start(); cam.startRecording() }
                assertTrue(mode, cam.status.value.recording); assertEquals(mode, sim.shootMode)
                runBlocking { cam.stopRecording() }
                assertFalse(mode, cam.status.value.recording)
                val sent = synchronized(sim.calls) { sim.calls.filter { it.endsWith("Rec") } }
                assertEquals(listOf(start, stop), sent)
                runBlocking { cam.close() }
            }
    }

    /** One page closes while the next one opens: the stream that is just ending must not switch off the live view of the new one. */
    @Test fun aStreamThatEndsLeavesTheNextOneAlone() {
        Sim(originalPostview = true).use { sim ->
            sim.endless = true
            val cam = RemoteApiCamera(RemoteApiClient("${sim.base}/sony", null), null, RecordingReceiver(), scope)
            runBlocking {
                cam.start()
                val a = AtomicInteger(); val b = AtomicInteger()
                suspend fun until(what: () -> Boolean) = withTimeout(10_000) { while (!what()) delay(5) }
                val first = scope.launch { cam.liveView().collect { a.incrementAndGet(); it.release() } }
                until { a.get() > 2 }
                val second = scope.launch { cam.liveView().collect { b.incrementAndGet(); it.release() } }
                until { b.get() > 0 }
                first.cancelAndJoin()
                assertEquals("switched off by the first", 0, sim.sent("stopLiveview"))
                val now = b.get(); until { b.get() > now + 3 }
                second.cancelAndJoin()
                assertEquals(1, sim.sent("stopLiveview"))
                cam.close()
            }
        }
    }

    @Test fun liveViewStreamYieldsFrames() {
        Sim(originalPostview = true).use { sim ->
            val cam = RemoteApiCamera(RemoteApiClient("${sim.base}/sony", null), null, RecordingReceiver(), scope)
            runBlocking { cam.start() }
            val f = runBlocking { withTimeout(10_000) { cam.liveView().first() } }
            assertArrayEquals(sim.liveFrame, f.jpeg.copyOfRange(f.offset, f.offset + f.length))
            runBlocking { cam.close() }
        }
    }

    /** Phase 06: the stream reuses receive arrays when the consumer releases frames, and is measured. */
    @Test fun liveViewReusesBuffersAndReportsCounters() {
        Sim(originalPostview = true).use { sim ->
            val cam = RemoteApiCamera(RemoteApiClient("${sim.base}/sony", null), null, RecordingReceiver(), scope)
            runBlocking { cam.start() }
            var frames = 0
            runBlocking {
                withTimeout(10_000) {
                    // buffer(0) as in MonitorPipeline: no hidden queue, so at most one frame is in flight.
                    cam.liveView().buffer(0).collect { f ->
                        assertArrayEquals(sim.liveFrame, f.jpeg.copyOfRange(f.offset, f.offset + f.length))
                        f.release(); frames++
                    }
                }
            }
            val c = cam.liveViewCounters()!!
            assertEquals(5, frames)
            assertEquals(5L, c.frames)
            assertTrue("arrays allocated ${c.receiveBuffersAllocated}", c.receiveBuffersAllocated <= 3)
            assertTrue("reused ${c.receiveBuffersReused}", c.receiveBuffersReused >= 2)
            assertTrue(cam.liveViewSummary()!!.startsWith("Remote API live view"))
            assertTrue("pushed-stream flag", c.pushed)
            runBlocking { cam.close() }
        }
    }

    /** Phase 05: a camera that never answers must not become a connected session. */
    @Test fun startFailsWhenTheCameraDoesNotAnswer() {
        val port = java.net.ServerSocket(0).use { it.localPort } // closed again: nothing listens
        val cam = RemoteApiCamera(RemoteApiClient("http://127.0.0.1:$port/sony", null), null, RecordingReceiver(), scope)
        val failure = runCatching { runBlocking { cam.start() } }.exceptionOrNull()
        assertTrue("start() must throw, got $failure", failure != null)
        assertTrue(cam.capabilities.value.isEmpty())
        runBlocking { cam.close() }
    }

    @Test fun parserResynchronisesAfterGarbage() {
        val frame = SimulatedSonyCamera.fakeJpeg(1000)
        val stream = ByteArrayOutputStream().apply {
            write(byteArrayOf(1, 2, 3, 0x24, 0x35))
            write(packet(1, frame)); write(packet(2, frame, type = 2)); write(packet(3, frame))
        }.toByteArray()
        val p = LiveviewStreamParser(ByteArrayInputStream(stream))
        val a = p.next()!!; val b = p.next()!!; val c = p.next()!!
        assertEquals(1, a.type); assertEquals(2, b.type); assertEquals(1, c.type)
        assertArrayEquals(frame, c.data.copyOf(c.size))
        assertEquals(null, p.next())
    }

    @Test fun parsesDeviceDescription() {
        val xml = """<?xml version="1.0"?><root><device><manufacturer>Sony Corporation</manufacturer><friendlyName>ILCE-6000</friendlyName>
            <modelName>SonyImagingDevice</modelName><av:X_ScalarWebAPI_DeviceInfo xmlns:av="urn:schemas-sony-com:av"><av:X_ScalarWebAPI_ServiceList>
            <av:X_ScalarWebAPI_Service><av:X_ScalarWebAPI_ServiceType>guide</av:X_ScalarWebAPI_ServiceType><av:X_ScalarWebAPI_ActionList_URL>http://192.168.122.1:8080/sony</av:X_ScalarWebAPI_ActionList_URL></av:X_ScalarWebAPI_Service>
            <av:X_ScalarWebAPI_Service><av:X_ScalarWebAPI_ServiceType>camera</av:X_ScalarWebAPI_ServiceType><av:X_ScalarWebAPI_ActionList_URL>http://192.168.122.1:8080/sony</av:X_ScalarWebAPI_ActionList_URL></av:X_ScalarWebAPI_Service>
            </av:X_ScalarWebAPI_ServiceList></av:X_ScalarWebAPI_DeviceInfo></device></root>"""
        val d = SsdpDiscovery.parseDescription("http://192.168.122.1:64321/dd.xml", xml, setOf(SsdpDiscovery.ST_SCALAR_WEB_API))
        assertNotNull(d)
        assertEquals("192.168.122.1", d!!.host)
        assertEquals("http://192.168.122.1:8080/sony", d.remoteApiBase)
        assertEquals("ILCE-6000", d.friendlyName)
    }

    companion object {
        fun packet(seq: Int, data: ByteArray, type: Int = 1): ByteArray {
            val out = ByteArrayOutputStream()
            out.write(byteArrayOf(0xFF.toByte(), type.toByte(), (seq shr 8).toByte(), seq.toByte(), 0, 0, 0, 0))
            val ph = ByteArray(128)
            ph[0] = 0x24; ph[1] = 0x35; ph[2] = 0x68; ph[3] = 0x79
            ph[4] = (data.size shr 16).toByte(); ph[5] = (data.size shr 8).toByte(); ph[6] = data.size.toByte(); ph[7] = 4
            out.write(ph); out.write(data); out.write(ByteArray(4))
            return out.toByteArray()
        }
    }
}
