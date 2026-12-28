package app.scai.domain

import app.scai.core.camera.CameraProp
import app.scai.core.camera.CameraSession
import app.scai.core.camera.Capability
import app.scai.core.camera.PropId
import app.scai.core.camera.PropOption
import app.scai.core.camera.SupportLevel
import app.scai.core.camera.ValueTag
import app.scai.core.camera.Workflow
import app.scai.core.camera.WorkflowSupport
import app.scai.core.connection.LinkState
import app.scai.core.error.ErrorReporter
import app.scai.ui.components.ExposureStripSettings
import app.scai.ui.components.stripLayoutOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Phase 11 workflow and preset rules. Logic only, against an in-memory test session: these tests
 * say nothing about any physical camera (hardware: NOT VERIFIED).
 */
class Phase11WorkflowTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @get:Rule val tmp = TemporaryFolder()
    @After fun tearDown() = scope.cancel()

    private fun choice(id: PropId, code: String, label: String, cur: String, vararg opts: Triple<String, String, String?>, writable: Boolean = true) =
        CameraProp(id, code, label, opts.first { it.first == cur }.second, cur, opts.map { PropOption(it.first, it.second, it.third) },
            writable = writable, enabled = true, currentTag = opts.first { it.first == cur }.third)

    private fun modeProp(cur: String = "1", writable: Boolean = true) = choice(PropId.EXPOSURE_MODE, "0x500E", "Exposure mode", cur,
        Triple("1", "M", ValueTag.EXPO_M), Triple("2", "P", ValueTag.EXPO_P), Triple("3", "A", ValueTag.EXPO_A), Triple("4", "S", ValueTag.EXPO_S),
        Triple("32768", "Intelligent Auto", ValueTag.EXPO_AUTO), Triple("32848", "Movie P", ValueTag.EXPO_MOVIE_P), Triple("32851", "Movie M", ValueTag.EXPO_MOVIE_M),
        Triple("32857", "S&Q P", ValueTag.EXPO_SQ_P), Triple("32860", "S&Q M", ValueTag.EXPO_SQ_M), writable = writable)

    private fun iso(cur: String = "800") = choice(PropId.ISO, "0xD21E", "ISO", cur, Triple("100", "100", null), Triple("800", "800", null),
        Triple("3200", "3200", null), Triple("16777215", "ISO AUTO", ValueTag.ISO_AUTO))

    private fun wb(cur: String = "2") = choice(PropId.WHITE_BALANCE, "0x5005", "White balance", cur,
        Triple("2", "Auto", ValueTag.WB_AUTO), Triple("4", "Daylight", null), Triple("32786", "Colour temp.", ValueTag.WB_COLOR_TEMP))

    private fun kelvin(cur: String = "5600") = CameraProp(PropId.COLOR_TEMP, "0xD20F", "Colour temperature", "${cur}K", cur,
        listOf("3200", "4300", "5600", "6500").map { PropOption(it, "${it}K") }, writable = true, enabled = true)

    private fun pp(cur: String = "0") = choice(PropId.PICTURE_PROFILE, "0xD23F", "Picture profile", cur,
        Triple("0", "Code 0x00", null), Triple("8", "Code 0x08", null), Triple("9", "Code 0x09", null))

    private fun movieQuality() = choice(PropId.MOVIE_QUALITY, "0xD241", "Record setting", "1", Triple("1", "Code 0x01", null), Triple("2", "Code 0x02", null))

    private fun zoom() = CameraProp(PropId.ZOOM, "0xD25F", "Zoom", "1x", "1", listOf(PropOption("1", "1x"), PropOption("2", "2x")), writable = true, enabled = true)

    private fun store(cam: TestCameraSession): CameraStateStore {
        val s = CameraStateStore(MutableStateFlow<LinkState>(LinkState.Connected(cam)), MutableStateFlow<CameraSession?>(cam), scope)
        runBlocking { withTimeout(2000) { s.state.first { it.session === cam && it.properties.isNotEmpty() } } }
        return s
    }

    private fun presets(cam: TestCameraSession): Pair<PresetController, CameraStateStore> {
        val st = store(cam)
        val controls = CameraControlsController(st, ErrorReporter(), scope, verifyTimeoutMs = 400)
        val c = PresetController(st, controls, PresetStore(tmp.newFile("presets.json").also { it.delete() }), ErrorReporter(), scope)
        return c to st
    }

    private fun awaitPresets(c: PresetController, n: Int) = runBlocking { withTimeout(2000) { c.presets.first { it.size == n } } }

    // ------------------------------------------------------------------ workflow classification

    @Test fun modesAreSplitIntoPhotoAndVideoFromTheCamerasOwnList() {
        val r = WorkflowSupport.evaluate(listOf(modeProp("2")), setOf(Capability.PROPERTY_CONTROL))
        assertEquals(listOf("M", "P", "A", "S", "Intelligent Auto"), r.photoModes.map { it.label })
        assertEquals(listOf("Movie P", "Movie M", "S&Q P", "S&Q M"), r.videoModes.map { it.label })
        assertEquals(Workflow.PHOTO, r.currentWorkflow)
        assertEquals(Workflow.VIDEO, WorkflowSupport.evaluate(listOf(modeProp("32857")), emptySet()).currentWorkflow)
    }

    @Test fun nothingIsListedWhenTheCameraReportsNoModeProperty() {
        val r = WorkflowSupport.evaluate(emptyList(), emptySet())
        assertTrue(r.photoModes.isEmpty() && r.videoModes.isEmpty())
        assertNull(r.currentWorkflow)
        val sq = r.cinema.first { it.name == "Slow and quick motion (S&Q)" }
        assertEquals(SupportLevel.UNSUPPORTED, sq.level)
        assertEquals(SupportLevel.UNSUPPORTED, r.cinema.first { it.name == "Start and stop recording" }.level)
    }

    @Test fun cinemaFeaturesAreNeverClaimedWithoutAKnownCommand() {
        val r = WorkflowSupport.evaluate(listOf(modeProp(), pp(), movieQuality()), setOf(Capability.PROPERTY_CONTROL, Capability.MOVIE_RECORD))
        val by = r.cinema.associateBy { it.name }
        for (n in listOf("S-Log2, S-Log3, S-Cinetone, HLG", "Gamma and colour mode", "Cine EI", "Cine EI Quick", "Base ISO", "Project frame rate")) {
            assertEquals(n, SupportLevel.UNSUPPORTED, by.getValue(n).level)
        }
        // Raw-code picture profile and record setting: selectable, so Partial, never Full.
        assertEquals(SupportLevel.PARTIAL, by.getValue("Picture Profile").level)
        assertEquals(SupportLevel.PARTIAL, by.getValue("Frame rate, resolution, bitrate").level)
        assertEquals(SupportLevel.PARTIAL, by.getValue("Slow and quick motion (S&Q)").level)
        assertEquals(SupportLevel.FULL, by.getValue("Start and stop recording").level)
        assertEquals(SupportLevel.UNSUPPORTED, r.extras.first { it.name == "Exposure lock (AEL)" }.level)
        assertTrue((r.cinema + r.extras).none { it.hardwareVerified })
    }

    @Test fun dialOnlyModeIsPartialAndDiagnosticsSayNotVerified() {
        val r = WorkflowSupport.evaluate(listOf(modeProp(writable = false)), emptySet())
        assertEquals(SupportLevel.PARTIAL, r.extras.first { it.name == "Switch between photo and movie" }.level)
        val text = WorkflowSupport.report(listOf(modeProp()), emptySet())
        assertTrue(text, text.contains("NOT VERIFIED") && text.contains("video modes offered: Movie P"))
    }

    // ------------------------------------------------------------------ presets: capture and plan

    @Test fun captureStoresOnlyWritableReportedValuesOfTheRightWorkflow() {
        val props = listOf(modeProp(), iso(), wb(), kelvin(), pp(), movieQuality(), zoom(),
            choice(PropId.METERING, "0x500B", "Metering", "1", Triple("1", "Multi", null), writable = false))
        val photo = Presets.capture("Studio", PresetKind.PHOTO, props, "ILME-FX30")
        val ids = photo.values.map { it.propId }.toSet()
        assertTrue(PropId.ISO in ids && PropId.WHITE_BALANCE in ids)
        assertFalse("zoom never stored", PropId.ZOOM in ids)
        assertFalse("read-only not stored", PropId.METERING in ids)
        assertFalse("video-only not in photo preset", PropId.MOVIE_QUALITY in ids || PropId.PICTURE_PROFILE in ids)
        val video = Presets.capture("Log", PresetKind.VIDEO, props, "ILME-FX30")
        assertTrue(video.values.any { it.propId == PropId.PICTURE_PROFILE } && video.values.any { it.propId == PropId.MOVIE_QUALITY })
        assertEquals("ILME-FX30", video.cameraModel)
    }

    @Test fun planMarksEveryValueTheCameraCannotTakeNow() {
        val saved = Presets.capture("A", PresetKind.PHOTO, listOf(modeProp("3"), iso("100"), wb("4"), kelvin("3200")), "X")
        val now = listOf(modeProp("3"), iso("800").copy(writable = false), wb("2").copy(options = wb().options.filter { it.key != "4" }))
        val plan = Presets.plan(saved, now, "X", null)
        val s = plan.items.associate { it.value.propId to it.status }
        assertEquals(PlanStatus.ALREADY, s[PropId.EXPOSURE_MODE])
        assertEquals(PlanStatus.READ_ONLY, s[PropId.ISO])
        assertEquals(PlanStatus.NOT_OFFERED, s[PropId.WHITE_BALANCE])
        assertEquals(PlanStatus.NOT_REPORTED, s[PropId.COLOR_TEMP])
        assertEquals(0, plan.toSend)
        assertEquals(PropId.EXPOSURE_MODE, plan.items.first().value.propId)
    }

    /** The same camera in Sony's other protocol: another code for ISO, another number for the same mode, today's names for focus areas. */
    @Test fun aPresetFromTheOtherProtocolIsMatchedByNameAndOnlyWhenOneFits() {
        fun v(id: PropId, code: String, key: String, label: String) = PresetValue(id, code, id.name, key, label)
        val mode = choice(PropId.EXPOSURE_MODE, "0x500E", "Exposure mode", "65538", Triple("65538", "P", ValueTag.EXPO_P), Triple("491603", "Movie M", ValueTag.EXPO_MOVIE_M))
        val drive = choice(PropId.DRIVE_MODE, "0x5013", "Drive mode", "1", Triple("1", "Single", null), Triple("65538", "Continuous", null), Triple("98323", "Continuous", null))
        val area = choice(PropId.FOCUS_AREA, "0xD22C", "Focus area", "1", Triple("1", "Wide", null), Triple("258", "Spot M", null))
        val quality = choice(PropId.MOVIE_QUALITY, "0xD242", "Movie recording setting", "61", Triple("61", "Code 0x3D", null), Triple("63", "Code 0x3F", null))
        val now = listOf(mode, iso(), drive, area, quality)
        assertEquals("491603", Presets.find(v(PropId.EXPOSURE_MODE, "0x500E", "32851", "Movie M"), now)!!.second)
        assertEquals("0xD21E" to "3200", Presets.find(v(PropId.ISO, "0xD226", "3200", "3200"), now)!!.let { it.first.code to it.second })
        assertEquals("258", Presets.find(v(PropId.FOCUS_AREA, "0xD22C", "258", "Flexible Spot M"), now)!!.second)
        assertEquals("two values with this name", PlanStatus.NOT_OFFERED, Presets.planItem(v(PropId.DRIVE_MODE, "0x5013", "2", "Continuous"), now).status)
        assertEquals("a number is no name", PlanStatus.NOT_OFFERED, Presets.planItem(v(PropId.MOVIE_QUALITY, "0xD242", "62", "Code 0x3D"), now).status)
        assertEquals("already there under its other number", PlanStatus.ALREADY, Presets.planItem(v(PropId.EXPOSURE_MODE, "0x500E", "2", "P"), now).status)
        assertEquals(PlanStatus.NOT_REPORTED, Presets.planItem(v(PropId.METERING, "0x500B", "1", "Multi"), now).status)
        // It is sent the way the camera writes it now.
        val cam = TestCameraSession(setOf(Capability.PROPERTY_CONTROL), now)
        val (c, _) = presets(cam)
        val r = runBlocking { withTimeout(5000) { c.apply(ShootingPreset("1", "Old", PresetKind.VIDEO, listOf(v(PropId.EXPOSURE_MODE, "0x500E", "32851", "Movie M")), "", 0)) } }
        assertTrue(r.items.toString(), r.complete)
        assertEquals("491603", cam.properties.value.first { it.id == PropId.EXPOSURE_MODE }.currentKey)
    }

    /** The lists for the screens follow the camera's state a moment later. A preset used in that moment must not find every setting missing. */
    @Test fun aPresetUsedInTheMomentOfConnectingKnowsTheSettings() {
        val saved = Presets.capture("One", PresetKind.PHOTO, listOf(iso()), "TEST")
        repeat(400) { n ->
            val (c, _) = presets(TestCameraSession(setOf(Capability.PROPERTY_CONTROL), listOf(iso())))
            assertEquals("connection $n", PlanStatus.ALREADY, c.plan(saved).items.single().status)
        }
    }

    @Test fun presetsSurviveAppRestartAndCorruptEntriesAreDropped() {
        val f = tmp.newFile("p.json")
        val a = Presets.capture("One", PresetKind.PHOTO, listOf(modeProp(), iso()), "M1")
        val b = Presets.capture("Two", PresetKind.VIDEO, listOf(modeProp("32848"), pp()), "M1")
        PresetStore(f).save(listOf(a, b))
        assertEquals(listOf(a, b), PresetStore(f).load())
        f.writeText(f.readText().replace("\"kind\":\"VIDEO\"", "\"kind\":\"NOPE\""))
        assertEquals(listOf(a), PresetStore(f).load())
        f.writeText("{broken")
        assertTrue(PresetStore(f).load().isEmpty())
        assertTrue("unreadable file kept for diagnosis", java.io.File(f.parentFile, "p.json.unreadable").exists())
    }

    // ------------------------------------------------------------------ presets: apply

    @Test fun applySendsModeFirstVerifiesEachValueAndReportsComplete() {
        val cam = TestCameraSession(setOf(Capability.PROPERTY_CONTROL), listOf(modeProp("1"), iso("800"), wb("2"), kelvin("5600")))
        val (c, _) = presets(cam)
        val saved = Presets.capture("A", PresetKind.PHOTO, listOf(modeProp("3"), iso("100"), wb("32786"), kelvin("3200")), "TEST")
        val r = runBlocking { c.apply(saved) }
        assertTrue(r.items.toString(), r.complete)
        assertEquals(4, r.applied)
        val sets = cam.calls.filter { it.startsWith("set ") }
        assertEquals("set 0x500E=3", sets.first())
        assertTrue(sets.indexOf("set 0x5005=32786") < sets.indexOf("set 0xD20F=3200"))
        assertEquals("3200", cam.properties.value.first { it.id == PropId.COLOR_TEMP }.currentKey)
    }

    @Test fun ignoredValuesMakeThePresetPartialNeverComplete() {
        val cam = TestCameraSession(setOf(Capability.PROPERTY_CONTROL), listOf(modeProp("1"), iso("800")), applySets = false)
        val (c, _) = presets(cam)
        val saved = Presets.capture("A", PresetKind.PHOTO, listOf(modeProp("1"), iso("100")), "TEST")
        val r = runBlocking { c.apply(saved) }
        assertFalse(r.complete)
        assertEquals(ApplyStatus.ALREADY, r.items.first { it.value.propId == PropId.EXPOSURE_MODE }.status)
        val isoItem = r.items.first { it.value.propId == PropId.ISO }
        assertEquals(ApplyStatus.FAILED, isoItem.status)
        assertTrue(isoItem.detail.orEmpty(), isoItem.detail.orEmpty().contains("kept"))
        assertTrue(c.report(), c.report().contains("(partial)"))
    }

    @Test fun unsupportedValuesAreSkippedWithoutSendingAnything() {
        val cam = TestCameraSession(setOf(Capability.PROPERTY_CONTROL), listOf(iso("800").copy(options = iso().options.filter { it.key != "100" })))
        val (c, _) = presets(cam)
        val saved = Presets.capture("Other body", PresetKind.PHOTO, listOf(modeProp("3"), iso("100")), "ILCE-7M4")
        val plan = c.plan(saved)
        assertFalse(plan.modelMatches)
        val r = runBlocking { c.apply(saved) }
        assertTrue(r.items.all { it.status == ApplyStatus.SKIPPED })
        assertTrue(cam.calls.none { it.startsWith("set ") })
        assertFalse(r.complete)
    }

    @Test fun nothingIsSentWhileRecordingAndApplyStopsIfRecordingStarts() {
        val cam = TestCameraSession(setOf(Capability.PROPERTY_CONTROL), listOf(modeProp("1"), iso("800"), wb("2")))
        cam.status.update { it.copy(recording = true) }
        val (c, st) = presets(cam)
        runBlocking { withTimeout(2000) { st.status.first { it.recording } } }
        val saved = Presets.capture("A", PresetKind.PHOTO, listOf(modeProp("3"), iso("100"), wb("4")), "TEST")
        val blocked = runBlocking { c.apply(saved) }
        assertTrue(blocked.blockedReason.orEmpty().contains("recording"))
        assertTrue(cam.calls.none { it.startsWith("set ") })
        // Recording starts after the first value: the rest is skipped, not sent.
        cam.status.update { it.copy(recording = false) }
        runBlocking { withTimeout(2000) { st.status.first { !it.recording } } }
        cam.setLatencyMs = { k -> if (k == "3") { cam.status.update { it.copy(recording = true) }; 60 } else 30 }
        val r = runBlocking { c.apply(saved) }
        assertEquals(ApplyStatus.APPLIED, r.items.first().status)
        assertTrue(r.items.drop(1).all { it.status == ApplyStatus.SKIPPED })
        assertEquals(1, cam.calls.count { it.startsWith("set ") })
    }

    @Test fun onlyOnePresetAppliesAtATime() {
        val cam = TestCameraSession(setOf(Capability.PROPERTY_CONTROL), listOf(modeProp("1"), iso("800")), setLatencyMs = { 150 })
        val (c, _) = presets(cam)
        val saved = Presets.capture("A", PresetKind.PHOTO, listOf(modeProp("3"), iso("100")), "TEST")
        runBlocking {
            val first = async { c.apply(saved) }
            delay(40)
            val second = c.apply(saved)
            assertEquals("Another preset is still being applied.", second.blockedReason)
            assertTrue(first.await().complete)
        }
        assertEquals(2, cam.calls.count { it.startsWith("set ") })
    }

    @Test fun saveRenameDeletePersistThroughTheController() {
        val cam = TestCameraSession(setOf(Capability.PROPERTY_CONTROL), listOf(modeProp("1"), iso("800")))
        val st = store(cam)
        val f = tmp.newFile("c.json").also { it.delete() }
        val c = PresetController(st, CameraControlsController(st, ErrorReporter(), scope), PresetStore(f), ErrorReporter(), scope)
        assertTrue(c.saveCurrent("Day", PresetKind.PHOTO) != null)
        assertNull("blank name refused", c.saveCurrent("  ", PresetKind.PHOTO))
        val p = awaitPresets(c, 1).single()
        c.rename(p.id, "Daylight")
        runBlocking { withTimeout(2000) { c.presets.first { it.single().name == "Daylight" } } }
        assertEquals("Daylight", PresetStore(f).load().single().name)
        c.delete(p.id)
        awaitPresets(c, 0)
        assertTrue(PresetStore(f).load().isEmpty())
        // Nothing was sent to the camera by saving, renaming or deleting.
        assertTrue(cam.calls.none { it.startsWith("set ") })
    }

    // ------------------------------------------------------------------ strip layout

    @Test fun stripLayoutDefaultsAndIgnoresUnknownNames() {
        assertEquals(ExposureStripSettings, stripLayoutOf(null))
        assertEquals(listOf(PhotoSetting.ISO, PhotoSetting.SHUTTER), stripLayoutOf(listOf("ISO", "BOGUS", "SHUTTER", "ISO")))
        assertTrue(stripLayoutOf(emptyList()).isEmpty())
    }
}
