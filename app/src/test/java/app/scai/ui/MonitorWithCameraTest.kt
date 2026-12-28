package app.scai.ui

import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import app.scai.MainActivity
import app.scai.ScaiApplication
import app.scai.core.camera.FocusFrame
import app.scai.core.camera.FocusFrameKind
import app.scai.domain.TestCameraSession
import app.scai.settings.MonitorSettings
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the real app (MainActivity) with a scripted camera attached (see [ScriptedCamera]):
 * the monitor screen in both orientations and the adjustment panels, and checks that the panels
 * drive the camera through the same actions as the Control tab.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class MonitorWithCameraTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private lateinit var cam: TestCameraSession

    private fun settle(ms: Long = 600) { Thread.sleep(ms); compose.waitForIdle(); compose.mainClock.advanceTimeBy(800); compose.waitForIdle() }

    private fun attach(session: TestCameraSession = ScriptedCamera.session(), prepare: (TestCameraSession) -> Unit = {}) {
        val graph = (compose.activity.application as ScaiApplication).graph
        cam = session.also(prepare)
        compose.runOnIdle { graph.connection.attachForTest(cam) }
        settle(1500); settle()
    }

    private fun shot(name: String) = compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    private fun cell(prefix: String) = compose.onAllNodes(hasContentDescription(prefix, substring = true)).onFirst().also { runCatching { it.performScrollTo() } }

    private fun page(name: String) { compose.onAllNodes(androidx.compose.ui.test.hasText(name) and androidx.compose.ui.test.SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab)).onFirst().performClick(); settle() }

    /**
     * Everything SCAI draws on the picture must also show where the picture is white, like an overexposed sky: the zebra
     * stripes (which mark just that), the grid, the centre mark and the camera's focus frame. Until 0.7.1 all of them were
     * plain white; the stripes were missed on a picture from the emulator, with the tool switched on.
     */
    @Test fun marksShowOnAWhitePicture() {
        val graph = (compose.activity.application as ScaiApplication).graph
        val frame = FocusFrame(.10f, .40f, .22f, .60f, FocusFrameKind.OTHER, focused = false, main = false)
        fun look(name: String, change: (MonitorSettings) -> MonitorSettings): Picture {
            graph.settings.updateMonitor { change(it.copy(tools = 0, scopes = 0, grid = false, centerMark = false, overlaysVisible = true)) }
            settle(900); shot(name); return Picture("build/screenshots/$name.png")
        }
        attach(ScriptedCamera.session(ScriptedCamera.whiteJpeg()) { listOf(frame) })

        val zebra = look("white_picture_zebra") { it.copy(tools = 1, zebraLevel = 100, focusIndicators = false) }
        val striped = zebra.share(.3f, .9f, .1f, .9f) { it >= 3 }
        assertTrue("stripes cover about 3 parts of 8: $striped", striped in .25..(.45))

        val lines = look("white_picture_lines") { it.copy(grid = true, centerMark = true, focusIndicators = true) }
        assertEquals("the two upright lines of the grid", 2, lines.lines(.24f, 1f, .42f..(.46f), 2.0))
        assertTrue("centre mark", lines.share(.49f, .51f, .47f, .53f) { it >= 3 } > .05)
        assertEquals("the two sides of the focus frame", 2, lines.lines(.02f, .28f, .45f..(.55f), 2.0))
    }

    /**
     * Each tool and guide must change the picture on the screen where it should: switched on is not enough. The pictures are
     * kept as `tool_*.png` to be looked at.
     */
    @Test fun everyToolShowsOnThePicture() {
        val graph = (compose.activity.application as ScaiApplication).graph
        val dir = java.io.File(compose.activity.filesDir, "luts").apply { mkdirs() }
        java.io.File(dir, "warm.cube").writeText("TITLE \"Warm look\"\nLUT_3D_SIZE 2\n" +
            (0..7).joinToString("\n") { i -> "${i and 1} ${((i shr 1) and 1) * .9} ${((i shr 2) and 1) * .6}" } + "\n")
        kotlinx.coroutines.runBlocking { graph.luts.refresh() }
        val frame = FocusFrame(.30f, .15f, .44f, .35f, FocusFrameKind.FACE, focused = true, main = true)
        var focus = emptyList<FocusFrame>()
        attach(ScriptedCamera.session(focus = { focus }))
        fun look(name: String, change: (MonitorSettings) -> MonitorSettings): android.graphics.Bitmap {
            graph.settings.updateMonitor { change(MonitorSettings(scopes = 0)) }
            settle(700); shot("tool_$name"); return android.graphics.BitmapFactory.decodeFile("build/screenshots/tool_$name.png")
        }
        val plain = look("0_none") { it }
        // Upright, the picture fills the width right below the info bar, 16:9; the middle of it is compared.
        val w = plain.width; val h = w * 9 / 16; val top = 180
        val tools = listOf<Triple<String, ClosedFloatingPointRange<Double>, (MonitorSettings) -> MonitorSettings>>(
            Triple("peaking", .002..(.2), { it.copy(tools = 4) }),
            Triple("zebra", .003..(.1), { it.copy(tools = 1, zebraLevel = 90) }),
            Triple("zebra_shadows", .01..(.6), { it.copy(tools = 1, zebraLowLevel = 15) }),
            Triple("false_colour", .3..1.0, { it.copy(tools = 2) }),
            Triple("clipping", .01..(.9), { it.copy(clipWarning = true, highlightWarnLevel = 92, shadowWarnLevel = 12) }),
            Triple("s_log3", .3..1.0, { it.copy(profile = app.scai.settings.InputProfile.SLog3) }),
            Triple("hlg", .02..1.0, { it.copy(profile = app.scai.settings.InputProfile.Hlg) }),
            Triple("lut", .2..1.0, { it.copy(lutFile = "warm.cube") }),
            Triple("lut_before_after", .1..(.7), { it.copy(lutFile = "warm.cube", lutCompare = true) }),
            Triple("sharpening", .001..(.3), { it.copy(sharpen = 1f) }),
            Triple("grid", .003..(.1), { it.copy(grid = true) }),
            Triple("diagonals", .003..(.1), { it.copy(diagonals = true) }),
            Triple("centre", .0003..(.02), { it.copy(centerMark = true) }),
            Triple("safe_areas", .002..(.1), { it.copy(safeAreas = true) }),
            Triple("frame_2_39", .05..(.6), { it.copy(aspect = app.scai.settings.AspectGuide.Scope) }),
            Triple("frame_9_16", .3..(.9), { it.copy(aspect = app.scai.settings.AspectGuide.Vertical) }),
            Triple("anamorphic", .05..1.0, { it.copy(anamorphic = 1.33f) }),
            Triple("mirror", .05..1.0, { it.copy(mirror = true) }),
            Triple("turned", .1..1.0, { it.copy(extraRotation = 1) }),
            Triple("fill", .1..1.0, { it.copy(previewLayout = app.scai.settings.PreviewLayout.Fill) }),
            Triple("focus_frame", .001..(.05), { focus = listOf(frame); it }),
        )
        val wrong = tools.mapNotNull { (name, expected, change) ->
            focus = emptyList()
            val b = look(name, change)
            var n = 0; var changed = 0
            for (y in top until top + h step 2) for (x in 0 until w step 2) {
                val p = plain.getPixel(x, y); val q = b.getPixel(x, y); n++
                if (maxOf(kotlin.math.abs((p shr 16 and 255) - (q shr 16 and 255)), kotlin.math.abs((p shr 8 and 255) - (q shr 8 and 255)), kotlin.math.abs((p and 255) - (q and 255))) > 16) changed++
            }
            val share = changed.toDouble() / n
            println("tool on the picture: %-18s changes %6.2f %% of it".format(name, share * 100))
            if (share in expected) null else "$name: $share, expected $expected"
        }
        assertEquals("tools without the effect they should have", emptyList<String>(), wrong)
    }

    /** The live picture in a screenshot of the page: all white, edge to edge, 16:9, in the middle of the space for it. */
    private class Picture(file: String) {
        private val b = android.graphics.BitmapFactory.decodeFile(file)
        private val top: Int; private val height = b.width * 9 / 16
        init {
            fun white(y: Int) = (0 until b.width step 3).count { light(it, y) > .95 } * 3 > b.width / 3
            top = (0 until b.height - 8).first { y -> white(y) && white(y + 8) }
        }
        private fun light(x: Int, y: Int): Double {
            fun part(v: Int) = (v / 255.0).let { if (it <= .04045) it / 12.92 else Math.pow((it + .055) / 1.055, 2.4) }
            val c = b.getPixel(x, y); return .2126 * part(c shr 16 and 255) + .7152 * part(c shr 8 and 255) + .0722 * part(c and 255)
        }
        /** Contrast with white, 1 to 21. */
        private fun ratio(x: Int, y: Int) = 1.05 / (light(x, y) + .05)
        private fun x(v: Float) = (v * b.width).toInt().coerceIn(0, b.width - 1)
        private fun y(v: Float) = top + (v * height).toInt()
        fun share(l: Float, r: Float, t: Float, u: Float, test: (Double) -> Boolean): Double {
            var n = 0; var yes = 0
            for (yy in y(t) until y(u)) for (xx in x(l) until x(r)) { n++; if (test(ratio(xx, yy))) yes++ }
            return yes.toDouble() / n
        }
        /** How many upright lines with at least this contrast lie between [l] and [r], in every row of [rows]. */
        fun lines(l: Float, r: Float, rows: ClosedFloatingPointRange<Float>, contrast: Double): Int {
            val dark = (x(l) until x(r)).map { xx -> (y(rows.start)..y(rows.endInclusive)).all { ratio(xx, it) >= contrast } }
            // The light middle of a line between its two dark edges does not make two lines of it.
            var found = 0; var gap = Int.MAX_VALUE / 2
            for (d in dark) if (d) { if (gap > 12) found++; gap = 0 } else gap++
            return found
        }
    }

    /** Phase 10: scopes dock with hue/saturation, LUT before/after split, the tools panel and the LUT library. */
    @Test fun phase10ScopesLutAndLibrary() {
        val graph = (compose.activity.application as ScaiApplication).graph
        val dir = java.io.File(compose.activity.filesDir, "luts").apply { mkdirs() }
        val sb = StringBuilder("TITLE \"Warm look\"\nLUT_3D_SIZE 2\n")
        for (b in 0..1) for (g in 0..1) for (r in 0..1) sb.append("${minOf(1.0, r * 1.0 + 0.08)} ${g * 0.95} ${b * 0.8}\n")
        java.io.File(dir, "warm.cube").writeText(sb.toString())
        java.io.File(dir, "invert.cube").writeText("TITLE \"Invert\"\nLUT_3D_SIZE 2\n" +
            (0..7).joinToString("\n") { i -> "${1 - (i and 1)} ${1 - ((i shr 1) and 1)} ${1 - ((i shr 2) and 1)}" } + "\n")
        kotlinx.coroutines.runBlocking { graph.luts.refresh(); graph.luts.setFavorite("warm.cube", true); graph.luts.setCategory("warm.cube", "Creative") }
        graph.settings.updateMonitor { it.copy(scopes = 6, hueSatPanel = true, scopeMode = app.scai.settings.ScopeMode.RGB_PARADE,
            lutFile = "warm.cube", lutEnabled = true, lutCompare = true) }
        attach()
        shot("phase10_monitor_lut_split_scopes")
        compose.onAllNodes(hasContentDescription("Monitoring tools")).onFirst().performClick(); settle()
        shot("phase10_tools_panel")
        page("Scopes")
        compose.onAllNodes(androidx.compose.ui.test.hasText("Waveform scale", substring = true)).onFirst().assertExists()
        shot("phase10_tools_panel_scopes")
        page("Guides"); shot("phase10_tools_panel_guides")
        page("Colour")
        compose.onAllNodes(androidx.compose.ui.test.hasText("LUT library")).onFirst().assertExists()
        shot("phase10_tools_panel_colour")
    }

    /**
     * DISABLED (P15-K8): since 2026-12-15 the LUT library dialog never lets Compose idle under Robolectric
     * on the build host ("pending measure/layout"). Bisected to the dialog's BasicTextField (search field):
     * without it the dialog idles. The same code passed on 2026-12-14 and on Phase 14's commit it now fails
     * too, so the trigger is the environment, not a code change. Whether a phone shows continuous layout
     * there is NOT VERIFIED; it is a step of the hardware session. Re-enable when the cause is found.
     */
    @org.junit.Ignore("P15-K8: BasicTextField in a dialog never idles under Robolectric on this host; see docs/phase15 known issues")
    @Test fun phase10LutLibraryDialog() {
        val graph = (compose.activity.application as ScaiApplication).graph
        val dir = java.io.File(compose.activity.filesDir, "luts").apply { mkdirs() }
        java.io.File(dir, "invert.cube").writeText("TITLE \"Invert\"\nLUT_3D_SIZE 2\n" +
            (0..7).joinToString("\n") { i -> "${1 - (i and 1)} ${1 - ((i shr 1) and 1)} ${1 - ((i shr 2) and 1)}" } + "\n")
        kotlinx.coroutines.runBlocking { graph.luts.refresh() }
        attach()
        compose.onAllNodes(hasContentDescription("Monitoring tools")).onFirst().performClick(); settle()
        page("Colour")
        compose.onAllNodes(androidx.compose.ui.test.hasText("LUT library")).onFirst().performScrollTo().performClick(); settle()
        shot("phase10_lut_library")
        compose.onAllNodes(hasContentDescription("LUT information")).onFirst().performClick(); settle(1200)
        shot("phase10_lut_information")
    }

    @Test fun monitorPortrait() {
        attach(); shot("step8_monitor_portrait")
        cell("ISO: ").performClick(); settle(); shot("step8_panel_iso")
        cell("Shutter speed: ").performClick(); settle(); shot("step8_panel_shutter")
        cell("White balance: ").performClick(); settle(); shot("step8_panel_wb")
        cell("Drive mode: ").performClick(); settle(); shot("step8_panel_drive")
        cell("Exposure mode: ").performClick(); settle(); shot("step8_panel_mode")
    }

    /** "Glass transparency" from solid over the design to the clearest, on the live picture and on the pages; for the eye. The numbers are in GlassTransparencyTest. */
    @Test fun glassFromSolidToClear() {
        val settings = (compose.activity.application as ScaiApplication).graph.settings; attach(); cell("White balance: ").performClick(); settle()
        for (v in listOf(0f, 1f, 2f)) { settings.updateUi { it.copy(glassIntensity = v) }; settle(); shot("glass_monitor_${(v * 50).toInt()}") }
        for (light in listOf(false, true)) { compose.tab("Settings").performClick(); settle(); for (v in listOf(0f, 1f, 2f)) { settings.updateUi { it.copy(glassIntensity = v, theme = if (light) app.scai.settings.ThemeMode.LIGHT else app.scai.settings.ThemeMode.DARK) }; settle(); shot("glass_settings_${if (light) "light_" else ""}${(v * 50).toInt()}") } }
    }

    @Test @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun monitorLandscape() {
        attach(); shot("step8_monitor_landscape")
        cell("Aperture: ").performClick(); settle(); shot("step8_panel_aperture_land")
    }

    private fun bounds(description: String) = compose.onAllNodes(hasContentDescription(description)).onFirst().fetchSemanticsNode().boundsInRoot
    private fun panelTop() = compose.onAllNodes(androidx.compose.ui.test.hasText("Monitoring tools")).onFirst().fetchSemanticsNode().boundsInRoot.top

    /** Upright: the picture (16:9, right under the info bar) is what the tools change, so at least its top half stays visible. */
    @Test fun toolsPanelLeavesHalfOfThePictureAndEveryControl() {
        attach()
        val tools = listOf("Lock the screen", "Shutter button", "ISO: 800"); val before = tools.map { bounds(it) }
        val bar = bounds("Full screen"); val picture = compose.onRoot().fetchSemanticsNode().size.width * 9f / 16f
        compose.onAllNodes(hasContentDescription("Monitoring tools")).onFirst().performClick(); settle()
        for (p in listOf("Exposure", "Scopes", "Guides", "Colour")) {
            page(p)
            assertTrue("$p: panel at ${panelTop()}", panelTop() >= bar.bottom + picture / 2)
            org.junit.Assert.assertEquals("$p: the controls keep their place and size", before, tools.map { bounds(it) })
        }
    }

    /** Held sideways there is little height: the panel takes the place of the camera strip, never of the tool buttons. */
    @Test @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun panelsFitInALowWindow() {
        attach()
        val before = bounds("Lock the screen")
        compose.onAllNodes(hasContentDescription("Monitoring tools")).onFirst().performClick(); settle(); page("Scopes")
        shot("tools_panel_landscape")
        org.junit.Assert.assertEquals(before, bounds("Lock the screen"))
        assertTrue("panel below the info bar", panelTop() >= bounds("Full screen").bottom - 1f)
        compose.onAllNodes(hasContentDescription("Monitoring tools")).onFirst().performClick(); settle()
        cell("White balance: ").performClick(); settle(); shot("wb_panel_landscape")
        assertTrue("the strip stays whole", bounds("ISO: 800").height >= 45 * compose.activity.resources.displayMetrics.density)
    }

    /** Sideways the picture runs behind the read-outs: a tap sets the focus wherever the picture is seen, and only there. */
    @Test @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun aTapSetsTheFocusOnThePictureAndNowhereElse() {
        val graph = (compose.activity.application as ScaiApplication).graph
        graph.settings.updateMonitor { it.copy(scopes = 1) }
        attach()
        fun touches() = cam.calls.count { it.startsWith("touch") }
        // The picture waits for a second tap before it counts one, and the command then leaves the screen's thread.
        fun react() { settle(100); settle(400) }
        fun tap(text: String) { compose.onAllNodes(androidx.compose.ui.test.hasText(text)).onFirst().performTouchInput { click() }; react() }
        // Middle of the picture, beside the histogram, beside the camera settings, beside the tool buttons.
        for ((i, at) in listOf(.5f to .25f, .65f to .5f, .8f to .7f, .8f to .93f).withIndex()) {
            compose.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(width * at.first, height * at.second)) }; react()
            org.junit.Assert.assertEquals("a tap on the picture at $at", i + 1, touches())
        }
        tap("Histogram")
        org.junit.Assert.assertEquals("a tap on the histogram", 4, touches())
        compose.onAllNodes(hasContentDescription("Monitoring tools")).onFirst().performClick(); settle()
        tap("Monitoring tools")
        compose.onAllNodes(androidx.compose.ui.test.hasText("Monitoring tools")).onFirst().assertExists("a tap on its title closed the panel")
        org.junit.Assert.assertEquals("a tap on the open panel", 4, touches())
    }

    /** Upper half of a phone held upright, next to another app. */
    @Test @Config(qualifiers = "w411dp-h412dp-port-xxhdpi")
    fun panelsFitInSplitScreen() {
        attach(); shot("split_monitor_camera")
        val before = bounds("Shutter button")
        compose.onAllNodes(hasContentDescription("Monitoring tools")).onFirst().performClick(); settle(); page("Exposure")
        shot("tools_panel_split")
        org.junit.Assert.assertEquals(before.size, bounds("Shutter button").size)
        compose.onAllNodes(hasContentDescription("Monitoring tools")).onFirst().performClick(); settle()
        cell("ISO: ").performClick(); settle(); shot("iso_panel_split")
        org.junit.Assert.assertEquals(before.size, bounds("Shutter button").size)
    }

    @Test @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun panelsFitOnASmallPhone() {
        attach()
        val before = bounds("Shutter button")
        compose.onAllNodes(hasContentDescription("Monitoring tools")).onFirst().performClick(); settle(); page("Colour")
        shot("tools_panel_small")
        org.junit.Assert.assertEquals(before.size, bounds("Shutter button").size)
        compose.onAllNodes(hasContentDescription("Monitoring tools")).onFirst().performClick(); settle()
        cell("ISO: ").performClick(); settle(); shot("iso_panel_small")
        org.junit.Assert.assertEquals(before.size, bounds("Shutter button").size)
    }

    private fun count(text: String) = compose.onAllNodes(androidx.compose.ui.test.hasText(text, substring = true)).fetchSemanticsNodes().size
    private fun textBounds(text: String) = compose.onAllNodes(androidx.compose.ui.test.hasText(text, substring = true)).onFirst().fetchSemanticsNode().boundsInRoot
    private fun until(what: String, ms: Long = 12_000, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (!cond()) { assertTrue(what, System.currentTimeMillis() < end); settle(200) }
    }

    /**
     * A photo that arrives over the same cable holds up the picture, for many seconds with a RAW file over Wi-Fi. One line
     * says so; no button invites the user to break it off. Real trouble is named under the bar, and no note covers another.
     */
    @Test fun aPhotoThatArrivesIsTheOnlyNoteAndNoNoteCoversAnother() {
        val graph = (compose.activity.application as ScaiApplication).graph
        graph.settings.updateTransfer { it.copy(autoTransfer = true, destination = app.scai.settings.StorageDestination.SCAI_PRIVATE) }
        val hold = java.util.concurrent.atomic.AtomicBoolean()
        attach { c -> val frames = c.liveFrames; c.liveFrames = { kotlinx.coroutines.flow.flow { frames().collect { if (!hold.get()) emit(it) } } } }
        until("live") { graph.liveView.status.value.phase == app.scai.domain.LiveViewPhase.LIVE }
        val photo = graph.transfers.open(app.scai.core.camera.IncomingFile("DSC09001.ARW", 26_000_000, app.scai.core.camera.MediaKind.RAW,
            app.scai.core.camera.TransferOrigin.REMOTE_CAPTURE, cam.identity, "notes1"))
        hold.set(true)
        until("paused") { graph.liveView.status.value.phase == app.scai.domain.LiveViewPhase.PAUSED && graph.liveView.status.value.frameAgeMillis > 3500 }
        settle()
        shot("photo_arrives_portrait")
        org.junit.Assert.assertEquals("one note", 1, count("The picture pauses while a photo is downloaded"))
        org.junit.Assert.assertEquals("nothing about an old picture", 0, count("This picture is old"))
        org.junit.Assert.assertEquals("no button that would break it off", 0, count("Start again"))
        photo.fail("The link was lost")
        cam.status.value = cam.status.value.copy(propertiesStale = true)
        until("stalled") { count("Start again") == 1 && count("Settings could not be read") == 1 }
        shot("stalled_with_note_portrait")
        assertTrue("the note stands under the banner", textBounds("Settings could not be read").top >= maxOf(textBounds("Start again").bottom, textBounds("This picture is old").bottom))
        hold.set(false)
        until("live again") { count("This picture is old") == 0 }
        assertTrue("and moves up again", textBounds("Settings could not be read").top < bounds("Full screen").bottom + 40 * compose.activity.resources.displayMetrics.density)
    }

    @Test fun uiShowsTheAttachedCameraNotAnEarlierOne() {
        attach()
        // Each test attaches a fresh camera at ISO 800; an earlier test changes ISO on its own camera.
        compose.onAllNodes(hasContentDescription("ISO: 800")).onFirst().assertExists()
    }

    @Test fun panelValuesAreSentToTheCamera() {
        attach()
        cell("ISO: ").performClick(); settle()
        compose.onAllNodes(hasContentDescription("Next value")).onFirst().performClick(); settle()
        cell("Metering mode: ").performClick(); settle()
        compose.onAllNodes(androidx.compose.ui.test.hasText("Spot (standard)")).onFirst().performClick(); settle()
        val calls = cam.calls.toList()
        assertTrue(calls.toString(), calls.any { it.startsWith("set 0xD21E=") })   // ISO next value
        assertTrue(calls.toString(), calls.any { it.startsWith("set 0x500B=") })   // metering mode
    }
}
