package app.scai.domain

import app.scai.core.camera.CameraProp
import app.scai.core.camera.CameraSession
import app.scai.core.camera.Capability
import app.scai.core.camera.ModeKind
import app.scai.core.camera.PropId
import app.scai.core.camera.PropOption
import app.scai.core.camera.ValueTag
import app.scai.core.compat.ModeSelector
import app.scai.core.compat.ShootingModes
import app.scai.core.connection.LinkState
import app.scai.core.error.ErrorCategory
import app.scai.core.error.ErrorReporter
import app.scai.core.error.ScaiError
import app.scai.core.sony.SonyFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/** The mode dial of cameras without one: which modes it shows, and what a change does to the camera. */
class ModeDialTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @After fun tearDown() = scope.cancel()

    private fun exposure(options: List<PropOption>, tag: String?, writable: Boolean = true, key: String? = null): CameraProp {
        val now = if (key != null) options.firstOrNull { it.key == key } else options.firstOrNull { it.tag == tag }
        return CameraProp(PropId.EXPOSURE_MODE, "0x500E", "Exposure mode", now?.label ?: "?", now?.key ?: key ?: "-1", options, writable, true, currentTag = now?.tag ?: tag)
    }
    /** As a camera in protocol 2.00 gets them that sends no list of its own. */
    private fun all(model: String) = SonyFormat.modeOptions(ShootingModes.of(model)!!.tags.filter { ModeKind.of(it) != ModeKind.RECALL })
    private fun priority(phone: Boolean) = listOf(PropOption("0", "Camera", ValueTag.PRIORITY_CAMERA), PropOption("1", "Phone", ValueTag.PRIORITY_PHONE)).let { o ->
        CameraProp(PropId.CONTROL_PRIORITY, "0xD25A", "Priority", if (phone) "Phone" else "Camera", if (phone) "1" else "0", o, true, true, currentTag = o[if (phone) 1 else 0].tag)
    }
    private fun api(id: PropId, code: String, now: String, vararg options: Pair<String, String>, writable: Boolean = true) =
        CameraProp(id, code, code, now, now, options.map { PropOption(it.first, it.first, it.second) }, writable, true, currentTag = options.firstOrNull { it.first == now }?.second)
    private fun ModeDial.kinds() = positions.map { it.kind }
    private fun ModeDial.at(kind: ModeKind) = positions.first { it.kind == kind }
    private fun ModePosition.details() = choices.map { it.detail }

    // --- what is on it

    @Test fun onlyForCamerasWithoutAModeDial() {
        val o = all("ILME-FX30")
        for (model in listOf("ILCE-7M4", "ILCE-6700", "ILCE-7RM6", "DSC-RX10M5", "ILCE-9M3", "Unknown", "")) assertNull(model, ModeDial.of(model, listOf(exposure(o, ValueTag.EXPO_M))))
        for (model in listOf("ILME-FX30", "ILME-FX3", "ILME-FX3A", "ILME-FX2", "ILME-FX2B", "ZV-E1", "ZV-E10", "ZV-E10M2", "ZV-1", "ZV-1A", "ZV-1M2", "ZV-1F", "DSC-RX0M2", "ILX-LR1", "ILCE-5100"))
            assertNotNull(model, ModeDial.of(model, listOf(exposure(o, ValueTag.EXPO_M))))
        assertNull("while the camera says nothing about its mode", ModeDial.of("ILME-FX30", emptyList()))
    }

    @Test fun anFx30HasEveryModeOfItsGuide() {
        val d = ModeDial.of("ILME-FX30", listOf(exposure(all("ILME-FX30"), ValueTag.EXPO_MOVIE_M)))!!
        assertEquals(listOf(ModeKind.AUTO, ModeKind.P, ModeKind.A, ModeKind.S, ModeKind.M, ModeKind.MOVIE, ModeKind.SQ, ModeKind.RECALL), d.kinds())
        assertEquals(ModeSelector.BUTTON, d.selector); assertTrue(d.changeable)
        assertEquals(ModeKind.MOVIE, d.current!!.kind); assertEquals("M", d.current!!.current!!.detail)
        assertEquals(setOf("P", "A", "S", "M", "F"), d.at(ModeKind.MOVIE).details().toSet()); assertEquals(setOf("P", "A", "S", "M", "F"), d.at(ModeKind.SQ).details().toSet())
        assertTrue("stored settings are only on the camera", d.at(ModeKind.RECALL).choices.isEmpty())
        assertEquals("Stored settings (MR) can only be recalled on the camera.", ShootingModeController.whyNot(d, d.at(ModeKind.RECALL)))
    }

    @Test fun everyCameraGetsItsOwnModes() {
        fun d(model: String) = ModeDial.of(model, listOf(exposure(all(model), ValueTag.EXPO_AUTO)))!!
        assertEquals(9, d("ZV-E10").at(ModeKind.SCENE).choices.size); assertEquals(7, d("ZV-E1").at(ModeKind.SCENE).choices.size); assertEquals(13, d("ZV-1").at(ModeKind.SCENE).choices.size)
        assertTrue(ModeKind.HFR in d("ZV-1").kinds() && ModeKind.SQ !in d("ZV-1").kinds()); assertTrue(ModeKind.HFR !in d("ZV-E10").kinds() && ModeKind.SQ in d("ZV-E10").kinds())
        assertTrue(ModeKind.PANORAMA in d("ZV-E10").kinds() && ModeKind.AUTO_PLUS in d("ZV-E10").kinds()); assertTrue(ModeKind.PANORAMA !in d("ZV-E1").kinds())
        assertEquals("no A and S on this one", listOf(ModeKind.AUTO, ModeKind.AUTO_PLUS, ModeKind.P, ModeKind.M, ModeKind.MOVIE, ModeKind.HFR, ModeKind.RECALL), d("DSC-RX0M2").kinds())
        for ((code, body) in ShootingModes.all) for (tag in body.tags) assertNotNull("$code: $tag", ModeKind.of(tag))
    }

    @Test fun theListOfTheCameraDecidesWhatCanBeChosen() {
        // The switch stands at photo: the camera offers photo modes only.
        val now = all("ZV-E1").filter { ModeKind.of(it.tag)!!.rolls.not() } + PropOption("999", "Interval REC Auto", "expo.interval.auto")
        val d = ModeDial.of("ZV-E1", listOf(exposure(now, ValueTag.EXPO_P)))!!
        assertTrue(d.at(ModeKind.MOVIE).choices.isEmpty() && d.at(ModeKind.SQ).choices.isEmpty())
        assertTrue(ShootingModeController.whyNot(d, d.at(ModeKind.MOVIE)).contains("switch"))
        assertEquals("a mode that the guide does not name is there too", 1, d.at(ModeKind.INTERVAL).choices.size)
        // Read-only, and nobody to hand it over: all are there, none can be chosen.
        val fixed = ModeDial.of("ZV-E1", listOf(exposure(now, ValueTag.EXPO_P, writable = false)))!!
        assertFalse(fixed.changeable); assertTrue(fixed.positions.all { it.choices.isEmpty() }); assertEquals(ModeKind.P, fixed.current!!.kind)
        // Read-only because the camera decides: SCAI can ask for it.
        assertTrue(ModeDial.of("ZV-E1", listOf(exposure(now, ValueTag.EXPO_P, writable = false), priority(phone = false)))!!.changeable)
    }

    @Test fun aModeWithoutANameIsShownAsOther() {
        val o = all("ILME-FX30") + PropOption("32853", "Code 0x8055")
        val d = ModeDial.of("ILME-FX30", listOf(exposure(o, null, key = "32853")))!!
        assertNull(d.current!!.kind); assertEquals("Code 0x8055", d.current!!.current!!.label); assertNull("last on the dial", d.positions.last().kind)
    }

    @Test fun aTapGoesToTheClosestVariant() {
        val o = all("ILME-FX30")
        fun from(tag: String, to: ModeKind, last: String? = null) = ModeDial.of("ILME-FX30", listOf(exposure(o, tag)))!!.let { d -> d.pick(d.at(to), last)!!.tag }
        assertEquals("expo.movie.A", from(ValueTag.EXPO_A, ModeKind.MOVIE)); assertEquals("expo.sq.M", from(ValueTag.EXPO_MOVIE_M, ModeKind.SQ))
        assertEquals("Auto has no automatic movie mode on this camera: flexible", "expo.movie.F", from(ValueTag.EXPO_AUTO, ModeKind.MOVIE))
        assertEquals("the one used last", "expo.movie.S", from(ValueTag.EXPO_A, ModeKind.MOVIE, "expo.movie.S"))
        val z = ModeDial.of("ZV-E1", listOf(exposure(all("ZV-E1"), ValueTag.EXPO_AUTO)))!!
        assertEquals("expo.movie.auto", z.pick(z.at(ModeKind.MOVIE))!!.tag)
    }

    // --- older cameras over Wi-Fi: two settings, one dial

    private val shootQx = arrayOf("still" to "expo.still", "movie" to "expo.movie")
    private val expoQx = arrayOf("Intelligent Auto" to "expo.auto", "Superior Auto" to "expo.autoplus", "Program Auto" to "expo.P", "Aperture" to "expo.A", "Shutter" to "expo.S")

    @Test fun wifiCamerasGetOneDialFromTwoSettings() {
        val still = ModeDial.of("DSC-QX100", listOf(api(PropId.SHOOT_MODE, "shootMode", "still", *shootQx), api(PropId.EXPOSURE_MODE, "exposureMode", "Program Auto", *expoQx)))!!
        assertEquals(listOf(ModeKind.AUTO, ModeKind.AUTO_PLUS, ModeKind.P, ModeKind.A, ModeKind.S, ModeKind.MOVIE), still.kinds())
        assertEquals(ModeKind.P, still.current!!.kind); assertEquals(listOf(ModeStep(PropId.SHOOT_MODE, key = "movie")), still.at(ModeKind.MOVIE).choices.single().steps)
        assertEquals(listOf(ModeStep(PropId.EXPOSURE_MODE, key = "Aperture")), still.at(ModeKind.A).choices.single().steps)
        val movie = ModeDial.of("DSC-QX100", listOf(api(PropId.SHOOT_MODE, "shootMode", "movie", *shootQx), api(PropId.EXPOSURE_MODE, "exposureMode", "Program Auto", "Program Auto" to "expo.P")))!!
        assertEquals("the same dial", still.kinds(), movie.kinds()); assertEquals(ModeKind.MOVIE, movie.current!!.kind)
        assertEquals(listOf(ModeStep(PropId.SHOOT_MODE, key = "still"), ModeStep(PropId.EXPOSURE_MODE, tag = "expo.S")), movie.at(ModeKind.S).choices.single().steps)
    }

    @Test fun anActionCamHasItsFourModes() {
        val d = ModeDial.of("FDR-X3000", listOf(api(PropId.SHOOT_MODE, "shootMode", "movie", *shootQx, "intervalstill" to "expo.timelapse", "looprec" to "expo.loop")))!!
        assertEquals(listOf(ModeKind.STILL, ModeKind.MOVIE, ModeKind.TIMELAPSE, ModeKind.LOOP), d.kinds()); assertTrue(d.positions.all { it.choices.size == 1 })
    }

    // --- changing it

    private class Rig(val cam: TestCameraSession, scope: CoroutineScope, verifyMs: Long = 600, waitMs: Long = 600) {
        val errors = ErrorReporter(); val store = CameraStateStore(MutableStateFlow<LinkState>(LinkState.Connected(cam)), MutableStateFlow<CameraSession?>(cam), scope)
        val modes = ShootingModeController(store, CameraControlsController(store, errors, scope, verifyTimeoutMs = 200), errors, scope, verifyMs, waitMs)
        val seen = CopyOnWriteArrayList<ScaiError>(); val notices = CopyOnWriteArrayList<String>()
        init {
            scope.launch(start = CoroutineStart.UNDISPATCHED) { errors.errors.collect { seen += it } }
            scope.launch(start = CoroutineStart.UNDISPATCHED) { modes.notices.collect { notices += it } }
            runBlocking { withTimeout(3000) { modes.dial.first { it != null } } }
        }
        val dial get() = modes.dial.value!!
        /** Reports reach their reader a moment later. */
        fun reports(n: Int): List<ScaiError> { val t = System.currentTimeMillis(); while (seen.size < n && System.currentTimeMillis() - t < 2000) Thread.sleep(5); return seen.toList() }
        fun tap(kind: ModeKind) = runBlocking { withTimeout(8000) { modes.choose(dial.positions.first { it.kind == kind })?.join() } }
        fun until(kind: ModeKind) = runBlocking { withTimeout(3000) { modes.dial.first { it?.current?.kind == kind } } }
    }
    private fun rig(vararg props: CameraProp, model: String = "ILME-FX30") = Rig(TestCameraSession(setOf(Capability.PROPERTY_CONTROL), props.toList(), model = model), scope)

    @Test fun theModeCountsOnlyOnceTheCameraReportsIt() {
        val r = rig(exposure(all("ILME-FX30"), ValueTag.EXPO_M)); r.cam.setLatencyMs = { 350 }
        val job = r.modes.choose(r.dial.positions.first { it.kind == ModeKind.MOVIE })!!
        assertEquals("expo.movie.M", r.modes.pending.value!!.tag); assertEquals("still in the old mode", ModeKind.M, r.dial.current!!.kind)
        runBlocking { withTimeout(5000) { job.join() } }
        r.until(ModeKind.MOVIE); assertNull(r.modes.pending.value); assertTrue(r.seen.toString(), r.seen.isEmpty())
        // Back to photos and to movies again: the variant used last.
        r.tap(ModeKind.A); r.until(ModeKind.A); r.tap(ModeKind.MOVIE)
        assertEquals("expo.movie.M", r.until(ModeKind.MOVIE)!!.current!!.current!!.tag)
    }

    @Test fun aCameraThatDecidesItselfIsAskedToHandOver() {
        val r = rig(exposure(all("ILME-FX30"), ValueTag.EXPO_M, writable = false), priority(phone = false))
        r.cam.onSet = { id, key -> if (id == PropId.CONTROL_PRIORITY && key == "1") r.cam.properties.update { l -> l.map { if (it.id == PropId.EXPOSURE_MODE) it.copy(writable = true) else it } } }
        r.tap(ModeKind.SQ)
        assertEquals("expo.sq.M", r.until(ModeKind.SQ)!!.current!!.current!!.tag)
        assertEquals("priority first, then the mode", listOf("set 0xD25A=1", "set 0x500E="), r.cam.calls.mapIndexed { i, c -> if (i == 0) c else c.take(11) })
        Thread.sleep(50); assertEquals("the user is told", 1, r.notices.size); assertTrue(r.seen.isEmpty())
    }

    @Test fun aCameraThatKeepsItsModeIsNotReportedAsChanged() {
        val r = rig(exposure(all("ILME-FX30"), ValueTag.EXPO_M)); r.cam.applySets = false
        r.tap(ModeKind.MOVIE)
        assertEquals(ModeKind.M, r.dial.current!!.kind); assertEquals(ErrorCategory.NOT_APPLIED, r.reports(1).single().category); assertNull(r.modes.pending.value)
    }

    @Test fun whileRecordingAndForModesOnTheCameraOnlyNothingIsSent() {
        val r = rig(exposure(all("ILME-FX30"), ValueTag.EXPO_MOVIE_M))
        r.tap(ModeKind.RECALL)
        assertEquals("Stored settings (MR) can only be recalled on the camera.", r.reports(1).single().message)
        r.cam.status.update { it.copy(recording = true) }; runBlocking { withTimeout(2000) { r.store.status.first { it.recording } } }
        r.tap(ModeKind.P)
        assertEquals("Stop recording before you change the mode.", r.reports(2).last().message); assertTrue(r.cam.calls.isEmpty())
    }

    @Test fun ofSeveralTapsTheLastOneWins() {
        val r = rig(exposure(all("ILME-FX30"), ValueTag.EXPO_M)); r.cam.setLatencyMs = { 200 }
        val jobs = listOf(ModeKind.P, ModeKind.A, ModeKind.S, ModeKind.MOVIE).mapNotNull { k -> r.modes.choose(r.dial.positions.first { it.kind == k }) }
        runBlocking { withTimeout(8000) { jobs.joinAll() } }
        r.until(ModeKind.MOVIE); assertTrue("at most the one under way and the last: ${r.cam.calls}", r.cam.calls.size <= 2)
    }

    /** The former mode is still the one shown while the new one is on its way: a tap on it is a change of mind, not a tap on nothing. */
    @Test fun aTapOnTheModeStillShownGoesBackToIt() {
        val r = rig(exposure(all("ILME-FX30"), ValueTag.EXPO_M)); r.cam.setLatencyMs = { 200 }
        val shown = r.dial
        assertNull("nothing to do", r.modes.choose(shown.current!!))
        val there = r.modes.choose(shown.at(ModeKind.MOVIE))!!
        Thread.sleep(100); val back = r.modes.choose(shown.current!!)!!
        runBlocking { withTimeout(8000) { listOf(there, back).joinAll() } }
        r.until(ModeKind.M); assertEquals(r.cam.calls.toString(), 2, r.cam.calls.size); assertNull(r.modes.pending.value); assertTrue(r.seen.toString(), r.seen.isEmpty())
    }

    /** Over Wi-Fi the way to a photo mode is longer once the camera is in movies: the way is found when it is gone, not when it was tapped. */
    @Test fun theWayIsFoundFromTheModeTheCameraIsInByThen() {
        val r = rig(api(PropId.SHOOT_MODE, "shootMode", "still", *shootQx), api(PropId.EXPOSURE_MODE, "exposureMode", "Program Auto", *expoQx), model = "DSC-QX100"); r.cam.setLatencyMs = { 150 }
        r.cam.onSet = { id, key -> if (id == PropId.SHOOT_MODE) r.cam.properties.update { l -> l.map {
            if (it.id != PropId.EXPOSURE_MODE) it else if (key == "still") api(PropId.EXPOSURE_MODE, "exposureMode", "Program Auto", *expoQx)
            else api(PropId.EXPOSURE_MODE, "exposureMode", "Program Auto", "Program Auto" to "expo.P", writable = false)
        } } }
        val shown = r.dial
        val there = r.modes.choose(shown.at(ModeKind.MOVIE))!!; Thread.sleep(60); val then = r.modes.choose(shown.at(ModeKind.A))!!
        runBlocking { withTimeout(8000) { listOf(there, then).joinAll() } }
        r.until(ModeKind.A); assertEquals(listOf("set shootMode=movie", "set shootMode=still", "set exposureMode=Aperture"), r.cam.calls.toList()); assertTrue(r.seen.toString(), r.seen.isEmpty())
    }

    @Test fun fromMoviesToAPhotoModeTakesTwoSteps() {
        val r = rig(api(PropId.SHOOT_MODE, "shootMode", "movie", *shootQx), api(PropId.EXPOSURE_MODE, "exposureMode", "Program Auto", "Program Auto" to "expo.P", writable = false), model = "DSC-QX100")
        // The camera only lists its exposure modes for photos once it takes photos, and that takes it a moment.
        r.cam.onSet = { id, key -> if (id == PropId.SHOOT_MODE && key == "still") scope.launch {
            kotlinx.coroutines.delay(150); r.cam.properties.update { l -> l.map { if (it.id == PropId.EXPOSURE_MODE) api(PropId.EXPOSURE_MODE, "exposureMode", "Program Auto", *expoQx) else it } }
        } }
        r.tap(ModeKind.A)
        r.until(ModeKind.A); assertEquals(listOf("set shootMode=still", "set exposureMode=Aperture"), r.cam.calls.toList()); assertTrue(r.seen.toString(), r.seen.isEmpty())
    }
}
