package app.scai.core.sony

import app.scai.core.camera.CameraProp
import app.scai.core.camera.Capability
import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.LensInfo
import app.scai.core.camera.PropId
import app.scai.core.camera.SessionEvent
import app.scai.core.camera.ValueTag
import app.scai.core.ptp.PtpIpTransport
import app.scai.core.ptp.PtpSession
import app.scai.core.ptp.PtpType
import app.scai.core.sony.SimulatedSonyCamera.SimProp
import app.scai.core.sony.SimulatedSonyCamera.Trouble
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Which of Sony's two protocol levels SCAI speaks, and how it changes ISO, shutter speed and aperture in each. The simulated
 * camera follows libgphoto2's description and the replies recorded from real bodies; it is not a real camera.
 */
class SonyProtocolLevelTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Before fun forget() { SonyPtpCamera.onlyOlderProtocol.clear(); SonyPtpCamera.lostInNewest.clear() }
    @After fun tearDown() { scope.cancel(); forget() }

    private fun open(sim: SimulatedSonyCamera, newest: Boolean = true) = SonyPtpCamera(
        PtpSession(PtpIpTransport.connect("127.0.0.1", UUID.randomUUID(), "level-test", port = sim.port)),
        ConnectionKind.WIFI_PTP_IP, SonyPtpCameraSimulationTest.RecordingReceiver(), scope, { 0x0011 }, pollIntervalMs = { 60_000 },
        newestProtocol = { newest })
    private fun connect(sim: SimulatedSonyCamera, newest: Boolean = true) = open(sim, newest).also { runBlocking { withTimeout(20_000) { it.start() } } }
    private fun SonyPtpCamera.prop(id: PropId): CameraProp = properties.value.first { it.id == id }
    private fun SonyPtpCamera.set(id: PropId, key: String) = runBlocking { withTimeout(20_000) { setProperty(id, prop(id).code, key) } }
    private fun shutter(n: Int, d: Int) = (n.toLong() shl 16) or d.toLong()

    // --- finding the level

    @Test fun aCameraFrom2020OnIsSpokenToInProtocol3() = SimulatedSonyCamera().use { sim ->
        val cam = connect(sim)
        assertEquals(listOf(300), sim.versionRequests.toList())
        assertEquals(300, cam.protocolLevel)
        cam.set(PropId.ISO, "1600")
        assertEquals("the value itself, not steps", SonyCode.Iso to 1600L, sim.setCalls.last()); assertTrue(sim.stepCalls.isEmpty())
        assertEquals("1600", cam.prop(PropId.ISO).currentKey)
        assertTrue(runBlocking { cam.diagnostics() }.contains("protocol 3.0 (asked for 3.00)"))
        runBlocking { cam.close() }
    }

    @Test fun anOlderCameraAnswersWithProtocol2AndIsNotAskedAgain() = SimulatedSonyCamera(knowsNewest = false).use { sim ->
        val cam = connect(sim)
        assertEquals(listOf(300), sim.versionRequests.toList()); assertEquals(200, cam.protocolLevel)
        assertEquals("one session is enough", 1, sim.sessions.get())
        runBlocking { cam.close() }
    }

    @Test fun aCameraThatRefusesTheQuestionIsAskedForProtocol2() = SimulatedSonyCamera().use { sim ->
        sim.troubleInNewest = Trouble.REFUSED
        val cam = connect(sim)
        assertEquals(listOf(300, 200), sim.versionRequests.toList()); assertEquals(200, cam.protocolLevel)
        assertEquals("within the same handshake", 1, sim.sessions.get())
        runBlocking { cam.close() }
    }

    @Test fun anEmptyListRightAfterTheHandshakeIsAskedForAgain() = SimulatedSonyCamera().use { sim ->
        sim.emptyVersionReplies.set(3)
        val cam = connect(sim)
        assertEquals(listOf(300, 300, 300, 300), sim.versionRequests.toList()); assertEquals(300, cam.protocolLevel)
        runBlocking { cam.close() }
    }

    @Test fun whenProtocol3DoesNotWorkSCAIStartsAgainWithProtocol2() {
        for (trouble in listOf(Trouble.HANDSHAKE, Trouble.NO_TABLE, Trouble.CUT_TABLE, Trouble.STRANGE_TABLE)) SimulatedSonyCamera(serial = trouble.name).use { sim ->
            sim.troubleInNewest = trouble
            val cam = connect(sim)
            assertEquals("$trouble", listOf(300, 200), sim.versionRequests.toList())
            assertEquals("$trouble", 200, cam.protocolLevel); assertEquals("$trouble", 2, sim.sessions.get())
            assertTrue("$trouble", cam.properties.value.isNotEmpty())
            assertTrue("$trouble: ${cam.capabilities.value}", Capability.LIVE_VIEW in cam.capabilities.value)
            assertEquals("$trouble", 2, runBlocking { withTimeout(10_000) { cam.liveView().take(2).toList() } }.size)
            assertTrue("$trouble", runBlocking { cam.diagnostics() }.contains("after 3.00 did not work"))
            runBlocking { cam.close() }
            // The next connection does not try again what did not work.
            val again = connect(sim)
            assertEquals("$trouble", listOf(300, 200, 200), sim.versionRequests.toList())
            runBlocking { again.close() }
        }
    }

    /** Entries that cannot be read at the end of a long table are no reason to give up all the others. */
    @Test fun oneStrangeEntryBehindTheImportantOnesIsNoTrouble() = SimulatedSonyCamera().use { sim ->
        sim.props += SimProp(0xD0FF, STRANGE_TYPE, 1)
        val cam = connect(sim)
        assertEquals(listOf(300), sim.versionRequests.toList())
        assertTrue(cam.properties.value.any { it.id == PropId.ISO })
        assertTrue(runBlocking { cam.diagnostics() }.contains("stopped after"))
        runBlocking { cam.close() }
    }

    /** A cable that was pulled says nothing about the protocol. A camera that hangs up each time SCAI asks for 3.00 does. */
    @Test fun onlyAConnectionThatIsLostEachTimeLeadsToAnotherProtocol() = SimulatedSonyCamera().use { sim ->
        fun lose() {
            sim.emptyVersionReplies.set(19)
            val before = sim.versionRequests.size
            val cam = open(sim)
            Thread { while (sim.versionRequests.size < before + 3) Thread.sleep(5); sim.dropLink() }.apply { isDaemon = true; start() }
            assertNotNull(runCatching { runBlocking { withTimeout(20_000) { cam.start() } } }.exceptionOrNull())
            runCatching { runBlocking { cam.close() } }
            assertFalse(200 in sim.versionRequests)
        }
        lose()
        assertTrue(SonyPtpCamera.onlyOlderProtocol.isEmpty())
        sim.emptyVersionReplies.set(0)
        connect(sim).let { cam -> assertEquals(300, cam.protocolLevel); runBlocking { cam.close() } }
        lose(); lose()
        val cam = connect(sim)
        assertEquals(200, sim.versionRequests.last()); assertEquals(200, cam.protocolLevel)
        runBlocking { cam.close() }
    }

    @Test fun theUserCanStayWithProtocol2() = SimulatedSonyCamera().use { sim ->
        val cam = connect(sim, newest = false)
        assertEquals(listOf(200), sim.versionRequests.toList()); assertEquals(200, cam.protocolLevel)
        assertTrue(runBlocking { cam.diagnostics() }.contains("as set in SCAI"))
        runBlocking { cam.close() }
    }

    // --- 3.00: values

    /** The first list is what can be set now, the second all there is; a locked setting is shown and cannot be changed. */
    @Test fun offersWhatCanBeSetNow() = SimulatedSonyCamera(photoProps = true).use { sim ->
        sim.prop(SonyCode.ExposureProgram).settable = listOf(0x0001, 0x0002)
        sim.prop(SonyCode.FocusMode).enabled = 0
        val cam = connect(sim)
        assertEquals(listOf("1", "2"), cam.prop(PropId.EXPOSURE_MODE).options.map { it.key })
        val focus = cam.prop(PropId.FOCUS_MODE)
        assertFalse(focus.writable); assertFalse(focus.enabled); assertEquals("its values stay as information", 5, focus.options.size)
        runBlocking { cam.close() }
    }

    /** libgphoto2 sends 32 bits though the camera describes 16. A camera that insists on 16 gets them. */
    @Test fun theApertureIsSentWithTheWidthTheCameraTakes() {
        for (refused in listOf(0, 4)) SimulatedSonyCamera().use { sim ->
            sim.refusedWidth = refused
            val cam = connect(sim)
            cam.set(PropId.APERTURE, "560")
            assertEquals(560L, sim.prop(SonyCode.FNumber).current); assertEquals(if (refused == 4) 2 else 4, sim.setWidths[SonyCode.FNumber])
            runBlocking { cam.close() }
        }
    }

    @Test fun aSettingWithoutValuesIsNotChangedInProtocol3() = SimulatedSonyCamera().use { sim ->
        sim.props += SimProp(SonyCode.PictureEffect, PtpType.UINT16, 0x8000)
        val cam = connect(sim)
        val p = cam.properties.value.first { it.code == "0xD21B" }
        assertFalse(p.stepOnly); assertFalse(p.writable)
        runBlocking { cam.close() }
    }

    /** What nobody has a name for is shown with its number, and SCAI never changes it. */
    @Test fun unnamedEntriesAreOnlyShown() = SimulatedSonyCamera().use { sim ->
        sim.props += SimProp(0xD1F0, PtpType.UINT8, 2, listOf(1, 2, 3))
        val p = connect(sim).let { cam -> cam.properties.value.first { it.code == "0xD1F0" }.also { runBlocking { cam.close() } } }
        assertFalse(p.known); assertFalse(p.writable); assertTrue(p.options.isEmpty()); assertEquals(PropId.OTHER, p.id)
    }

    // --- 2.00: steps

    /** The replies recorded from an α7 IV in 2.00: only 36 entries, no lists, and limits with a step of 1 for shutter and aperture. */
    private fun newBodyInProtocol2() = SimulatedSonyCamera(photoProps = true).also { sim ->
        sim.olderProps = listOf(
            SimProp(SonyCode.ShutterSpeed, PtpType.UINT32, shutter(1, 125), range = Triple(shutter(1, 8000), shutter(30, 1), 1), stepList = SHUTTER),
            SimProp(SonyCode.FNumber, PtpType.UINT16, 560, range = Triple(560, 3200, 1), stepList = APERTURE),
            SimProp(SonyCode.Iso, PtpType.UINT32, 800, emptyList(), stepList = ISO),
            SimProp(SonyCode.ExposureBias, PtpType.INT16, 0, emptyList(), stepList = EV),
            SimProp(SonyCode.ObjectInMemory, PtpType.UINT16, 0, writable = false),
            SimProp(SonyCode.BatteryLevel, PtpType.INT8, 77, writable = false),
        )
    }

    @Test fun protocol2TurnsToTheChosenShutterSpeed() = newBodyInProtocol2().use { sim ->
        val cam = connect(sim, newest = false)
        val p = cam.prop(PropId.SHUTTER)
        assertTrue(p.writable); assertFalse(p.stepOnly)
        assertEquals("30\"", p.options.first().label); assertEquals("1/8000", p.options.last().label)
        assertEquals("1/125", p.options.first { it.key == p.currentKey }.label)
        cam.set(PropId.SHUTTER, "${shutter(1, 1000)}")
        assertEquals(shutter(1, 1000), sim.olderProps!![0].current)
        assertEquals("nine steps at once", listOf(SonyCode.ShutterSpeed to 9), sim.stepCalls.toList())
        assertTrue("no value is sent", sim.setCalls.none { it.first == SonyCode.ShutterSpeed })
        // Half a second and slower: the camera writes 2 s as 20/10, the list as 2/1.
        cam.set(PropId.SHUTTER, "${shutter(2, 1)}")
        assertEquals(shutter(20, 10), sim.olderProps!![0].current)
        val slow = cam.prop(PropId.SHUTTER)
        assertEquals("2\"", slow.valueLabel); assertEquals("found in the list", "2\"", slow.options.first { it.key == slow.currentKey }.label)
        runBlocking { cam.close() }
    }

    @Test fun protocol2TurnsTheApertureOneByOne() = newBodyInProtocol2().use { sim ->
        val cam = connect(sim, newest = false)
        val p = cam.prop(PropId.APERTURE)
        assertEquals("F5.6", p.options.first().label); assertEquals("F32", p.options.last().label)
        cam.set(PropId.APERTURE, "800")
        assertEquals(800L, sim.olderProps!![1].current)
        assertEquals(List(3) { SonyCode.FNumber to 1 }, sim.stepCalls.toList())
        cam.set(PropId.APERTURE, "560")
        assertEquals(560L, sim.olderProps!![1].current)
        runBlocking { cam.close() }
    }

    /** An older body needs up to 0.7 s for a turn: SCAI waits for the value instead of turning on and on. */
    @Test fun slowBodiesAreWaitedFor() = newBodyInProtocol2().use { sim ->
        sim.turnDelayMs = 700
        val cam = connect(sim, newest = false)
        cam.set(PropId.APERTURE, "710")
        assertEquals(710L, sim.olderProps!![1].current); assertEquals(2, sim.stepCalls.size)
        runBlocking { cam.close() }
    }

    /** ISO and exposure compensation without a list: nobody can choose a value, but every turn of the dial works. */
    @Test fun withoutAListOnlyTurningIsOffered() = newBodyInProtocol2().use { sim ->
        val cam = connect(sim, newest = false)
        for (id in listOf(PropId.ISO, PropId.EXPOSURE_COMP)) assertTrue("$id", cam.prop(id).run { writable && stepOnly && options.isEmpty() })
        runBlocking { cam.stepProperty(PropId.ISO, cam.prop(PropId.ISO).code, +1) }
        assertEquals("1000", cam.prop(PropId.ISO).currentKey)
        runBlocking { cam.close() }
    }

    @Test fun anIsoListIsWalkedByItsOrder() = SimulatedSonyCamera(knowsNewest = false).use { sim ->
        // AUTO stands first and has the highest number.
        sim.props[0] = SimProp(SonyCode.Iso, PtpType.UINT32, 0xFFFFFF, listOf(0xFFFFFF, 100, 200, 400, 800, 1600))
        val cam = connect(sim)
        cam.set(PropId.ISO, "800")
        assertEquals(800L, sim.iso); assertEquals(listOf(SonyCode.Iso to 4), sim.stepCalls.toList())
        cam.set(PropId.ISO, "${0xFFFFFF}")
        assertEquals(0xFFFFFFL, sim.iso)
        runBlocking { cam.close() }
    }

    /** The camera does not offer every usual value in every mode. SCAI stops where the camera goes past it, and shows where that is. */
    @Test fun aValueTheCameraSkipsIsNotChasedForever() = newBodyInProtocol2().use { sim ->
        val whole = listOf(560L, 800, 1100, 1600)
        sim.olderProps = sim.olderProps!!.map { if (it.code == SonyCode.FNumber) SimProp(it.code, it.type, 560, range = Triple(560, 3200, 1), stepList = whole) else it }
        val cam = connect(sim, newest = false)
        cam.set(PropId.APERTURE, "900")
        assertEquals("one past", "1100", cam.prop(PropId.APERTURE).currentKey); assertEquals(2, sim.stepCalls.size)
        runBlocking { cam.close() }
    }

    /** Bodies of 2019 to 2021 in 2.00: the usual codes carry no list, three newer ones do and take the value itself. */
    @Test fun theCodesThatTakeValuesReplaceThoseThatDoNot() = SimulatedSonyCamera(knowsNewest = false).use { sim ->
        sim.props[0] = SimProp(SonyCode.Iso, PtpType.UINT32, 400, emptyList(), stepList = ISO)
        sim.props[1] = SimProp(SonyCode.ShutterSpeed, PtpType.UINT32, shutter(1, 125), range = Triple(0, 0xFFFFFFFFL, 1), stepList = SHUTTER)
        sim.props += SimProp(SonyCode.Iso2, PtpType.UINT32, 400, listOf(100, 200, 400, 800))
        sim.props += SimProp(SonyCode.ShutterSpeed2, PtpType.UINT32, shutter(1, 125), listOf(shutter(1, 60), shutter(1, 125), shutter(1, 250)))
        val cam = connect(sim)
        assertEquals("0xD226", cam.prop(PropId.ISO).code); assertEquals("0xD229", cam.prop(PropId.SHUTTER).code)
        assertTrue("one ISO on the screen, not two", cam.properties.value.none { it.code == "0xD21E" || it.code == "0xD20D" })
        cam.set(PropId.ISO, "800"); cam.set(PropId.SHUTTER, "${shutter(1, 250)}")
        assertEquals(listOf(SonyCode.Iso2 to 800L, SonyCode.ShutterSpeed2 to shutter(1, 250)), sim.setCalls.takeLast(2))
        runBlocking { cam.close() }
    }

    @Test fun limitsThatSayNothingGiveNoList() = SimulatedSonyCamera(knowsNewest = false).use { sim ->
        sim.props[1] = SimProp(SonyCode.ShutterSpeed, PtpType.UINT32, shutter(1, 125), range = Triple(0, 0xFFFFFFFFL, 1), stepList = SHUTTER)
        sim.props[2] = SimProp(SonyCode.FNumber, PtpType.UINT16, 560, range = Triple(0, 0xFFFF, 1), stepList = APERTURE)
        val cam = connect(sim)
        for (id in listOf(PropId.SHUTTER, PropId.APERTURE)) assertTrue("$id", cam.prop(id).run { writable && stepOnly && options.isEmpty() })
        runBlocking { cam.stepProperty(PropId.SHUTTER, "0xD20D", +1) }
        assertEquals("1/160", cam.prop(PropId.SHUTTER).valueLabel)
        runBlocking { cam.close() }
    }

    // --- handing over the dials

    @Test fun thePriorityTheUserGaveSCAIGoesBackToTheCamera() = SimulatedSonyCamera().use { sim ->
        sim.props += SimProp(SonyCode.PriorityMode, PtpType.UINT8, 0, listOf(0, 1))
        val cam = connect(sim)
        assertTrue("SCAI does not take it by itself", sim.setCalls.none { it.first == SonyCode.PriorityMode })
        val dials = cam.prop(PropId.CONTROL_PRIORITY)
        assertEquals(ValueTag.PRIORITY_CAMERA, dials.currentTag)
        cam.set(PropId.CONTROL_PRIORITY, dials.options.first { it.tag == ValueTag.PRIORITY_PHONE }.key)
        assertEquals(1L, sim.prop(SonyCode.PriorityMode).current)
        runBlocking { cam.close() }
        assertEquals(0L, sim.prop(SonyCode.PriorityMode).current)
    }

    @Test fun aPriorityThatWasWithTheComputerBeforeStaysThere() = SimulatedSonyCamera().use { sim ->
        sim.props += SimProp(SonyCode.PriorityMode, PtpType.UINT8, 1, listOf(0, 1))
        val cam = connect(sim)
        runBlocking { cam.close() }
        assertEquals(1L, sim.prop(SonyCode.PriorityMode).current); assertNull(sim.setCalls.firstOrNull { it.first == SonyCode.PriorityMode })
    }

    // --- focus where the finger is

    @Test fun aTouchSendsThePointAndTellsOnceWhichAreaItNeeds() = SimulatedSonyCamera(photoProps = true).use { sim ->
        sim.props += SimProp(SonyCode.FocusFound, PtpType.UINT8, 2, writable = false)
        val cam = connect(sim)
        val told = CopyOnWriteArrayList<String>()
        scope.launch(start = CoroutineStart.UNDISPATCHED) { cam.events.collect { if (it is SessionEvent.Message) told += it.text } }
        runBlocking { withTimeout(20_000) { cam.touchFocus(0f, 0f); cam.touchFocus(1f, 1f); cam.touchFocus(0.5f, 0.25f) } }
        assertEquals("on the grid of 640 × 480 that libgphoto2 describes", listOf(0 to 0, 639 to 479, 319 to 119), sim.focusPoints.toList())
        assertEquals("the area is Wide", listOf(SonyPtpCamera.SPOT_AREA), told.toList())
        assertEquals("half press, then released", listOf(2, 1), sim.buttonCalls.filter { it.first == SonyCode.AutoFocusButton }.map { it.second }.take(2))
        runBlocking { cam.close() }
    }

    @Test fun withASpotThereIsNothingToTell() = SimulatedSonyCamera(photoProps = true).use { sim ->
        sim.props += SimProp(SonyCode.FocusFound, PtpType.UINT8, 2, writable = false)
        sim.prop(SonyCode.FocusArea).current = 0x0102
        val cam = connect(sim)
        val told = CopyOnWriteArrayList<SessionEvent>()
        scope.launch(start = CoroutineStart.UNDISPATCHED) { cam.events.collect { if (it is SessionEvent.Message) told += it } }
        runBlocking { withTimeout(20_000) { cam.touchFocus(0.5f, 0.5f) } }
        assertTrue("$told", told.isEmpty())
        runBlocking { cam.close() }
    }

    // --- the lens

    @Test fun theLensIsNamedInProtocol3Only() = SimulatedSonyCamera().use { sim ->
        sim.props += SimProp(SonyCode.LensName, PtpType.STR, 0, writable = false, text = "24-70mm F2.8 DG DN | Art 019")
        sim.props += SimProp(SonyCode.ZoomFocalLength, PtpType.UINT32, 35_000_000, writable = false)
        val cam = connect(sim)
        val lens = LensInfo.of(cam.properties.value, cam.protocolLevel)!!
        assertEquals("24-70mm F2.8 DG DN | Art 019", lens.name); assertEquals(35f, lens.focalLengthMm)
        assertNull(LensInfo.of(cam.properties.value, 200))
        assertTrue("the support report names the lens", runBlocking { cam.diagnostics() }.contains("\"24-70mm F2.8 DG DN | Art 019\""))
        runBlocking { cam.close() }
        sim.prop(SonyCode.LensName).text = "----"
        connect(sim).let { none -> assertNull("no lens", LensInfo.of(none.properties.value, none.protocolLevel)); runBlocking { none.close() } }
    }

    // --- the first photo

    @Test fun theFirstPhotoWaitsUntilTheShutterWorks() = SimulatedSonyCamera().use { sim ->
        SonyPtpCamera.shutterReadyMs = 1_500
        try {
            val cam = connect(sim)
            val connected = System.nanoTime()
            runBlocking { withTimeout(20_000) { cam.capture() } }
            val pressed = sim.pressedAt.first()
            assertTrue("after ${(pressed - connected) / 1_000_000} ms", (pressed - connected) / 1_000_000 in 1_300..4_000)
            val second = System.nanoTime()
            runBlocking { withTimeout(20_000) { cam.capture() } }
            assertTrue("no wait later", (sim.pressedAt.last() - second) / 1_000_000 < 700)
            runBlocking { cam.close() }
        } finally { SonyPtpCamera.shutterReadyMs = 0 }
    }

    private companion object {
        const val STRANGE_TYPE = 0x0077
        val ISO = listOf(100L, 125, 160, 200, 250, 320, 400, 500, 640, 800, 1000, 1250, 1600)
        val EV = listOf(-1000L and 0xFFFF, -700L and 0xFFFF, -300L and 0xFFFF, 0, 300, 700, 1000)
        val APERTURE = listOf(280L, 320, 350, 400, 450, 500, 560, 630, 710, 800, 900, 1000, 1100, 1300, 1400, 1600)
        val SHUTTER = listOf(30L shl 16 or 1, 25L shl 16 or 1, 20L shl 16 or 1, 15L shl 16 or 1, 13L shl 16 or 1, 10L shl 16 or 1, 8L shl 16 or 1, 6L shl 16 or 1,
            5L shl 16 or 1, 4L shl 16 or 1, 32L shl 16 or 10, 25L shl 16 or 10, 20L shl 16 or 10, 16L shl 16 or 10, 13L shl 16 or 10, 10L shl 16 or 10,
            8L shl 16 or 10, 6L shl 16 or 10, 5L shl 16 or 10, 4L shl 16 or 10) +
            listOf(3, 4, 5, 6, 8, 10, 13, 15, 20, 25, 30, 40, 50, 60, 80, 100, 125, 160, 200, 250, 320, 400, 500, 640, 800, 1000, 1250, 1600, 2000, 2500,
                3200, 4000, 5000, 6400, 8000).map { (1L shl 16) or it.toLong() }
    }
}
