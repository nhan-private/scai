package app.scai.core.live

import app.scai.core.camera.FocusFrameKind
import app.scai.core.remoteapi.LiveviewFrameInfo
import app.scai.settings.AspectGuide
import app.scai.settings.GridType
import app.scai.settings.MonitorSettings
import app.scai.settings.PreviewLayout
import app.scai.settings.SafeAreaPreset
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer

class GuideGeometryTest {
    private val frame = Box(0f, 0f, 1920f, 1080f)
    private fun near(a: Float, b: Float) = assertEquals(a, b, 0.01f)
    private fun vertical(g: Guides) = g.lines.filter { it.x1 == it.x2 }.map { it.x1 }.sorted()
    private fun horizontal(g: Guides) = g.lines.filter { it.y1 == it.y2 }.map { it.y1 }.sorted()

    @Test fun ruleOfThirds() {
        val g = GuideGeometry.compute(frame, MonitorSettings(grid = true, gridType = GridType.Thirds))
        assertEquals(listOf(640f, 1280f), vertical(g))
        assertEquals(listOf(360f, 720f), horizontal(g))
    }

    @Test fun quartersCrosshairAndCustom() {
        assertEquals(3, vertical(GuideGeometry.compute(frame, MonitorSettings(grid = true, gridType = GridType.Quarters))).size)
        val cross = GuideGeometry.compute(frame, MonitorSettings(grid = true, gridType = GridType.Crosshair))
        assertEquals(listOf(960f), vertical(cross)); assertEquals(listOf(540f), horizontal(cross))
        val custom = GuideGeometry.compute(frame, MonitorSettings(grid = true, gridType = GridType.Custom, gridCols = 6, gridRows = 3))
        assertEquals(5, vertical(custom).size); assertEquals(2, horizontal(custom).size)
    }

    @Test fun squareGridHasSquareCells() {
        val g = GuideGeometry.compute(frame, MonitorSettings(grid = true, gridType = GridType.Square, gridRows = 4))
        val h = horizontal(g); val v = vertical(g)
        assertEquals(listOf(270f, 540f, 810f), h)
        // Column spacing equals row spacing (270 px), centred.
        v.zipWithNext().forEach { (a, b) -> near(270f, b - a) }
        near(960f, (v.first() + v.last()) / 2)
    }

    @Test fun diagonalsRunCornerToCorner() {
        val g = GuideGeometry.compute(frame, MonitorSettings(diagonals = true))
        assertEquals(listOf(Segment(0f, 0f, 1920f, 1080f), Segment(1920f, 0f, 0f, 1080f)), g.lines)
    }

    @Test fun aspectGuideMasksAndGuidesFollowTheDeliveredArea() {
        val g = GuideGeometry.compute(frame, MonitorSettings(aspect = AspectGuide.Scope, grid = true, gridType = GridType.Thirds))
        val h = 1920f / 2.39f
        assertEquals(2, g.masks.size)
        near(h, g.area.height)
        // Thirds lines are inside the 2.39 area, not the full 16:9 frame.
        near(g.area.top + h / 3, horizontal(g).first())
        // Vertical (9:16) guide on a 16:9 frame masks the sides.
        val v = GuideGeometry.compute(frame, MonitorSettings(aspect = AspectGuide.Vertical))
        near(1080f * 0.5625f, v.area.width)
        assertTrue(v.masks.all { it.height == 1080f })
    }

    @Test fun safeAreaPresets() {
        val classic = GuideGeometry.compute(frame, MonitorSettings(safeAreas = true))
        near(1920f * 0.9f, classic.safeAreas[0].first.width); near(1920f * 0.8f, classic.safeAreas[1].first.width)
        val modern = GuideGeometry.compute(frame, MonitorSettings(safeAreas = true, safeAreaPreset = SafeAreaPreset.Modern))
        near(1920f * 0.93f, modern.safeAreas[0].first.width); near(1080f * 0.9f, modern.safeAreas[1].first.height)
    }

    @Test fun masterSwitchHidesEverything() {
        val all = MonitorSettings(grid = true, diagonals = true, safeAreas = true, centerMark = true, aspect = AspectGuide.Scope, overlaysVisible = false)
        val g = GuideGeometry.compute(frame, all)
        assertTrue(g.lines.isEmpty() && g.masks.isEmpty() && g.safeAreas.isEmpty() && g.centerMark.isEmpty())
    }

    @Test fun newSettingsPersistAndOldJsonGetsDefaults() {
        val s = MonitorSettings(diagonals = true, gridType = GridType.Custom, gridCols = 7, gridRows = 5, guideOpacity = 0.8f,
            safeAreaPreset = SafeAreaPreset.Modern, previewLayout = PreviewLayout.Fill, overlaysVisible = false, focusIndicators = false)
        assertEquals(s, MonitorSettings.fromJson(JSONObject(s.toJson().toString())))
        val old = MonitorSettings.fromJson(JSONObject("""{"tools":4,"scopes":1,"grid":true,"aspect":"Scope"}"""))
        assertTrue(old.overlaysVisible); assertEquals(PreviewLayout.Fit, old.previewLayout); assertEquals(SafeAreaPreset.Classic, old.safeAreaPreset)
    }

    @Test fun remoteApiFrameInformationIsParsed() {
        val header = ByteArray(128)
        header[10] = 0; header[11] = 2   // two frames
        header[12] = 0; header[13] = 16  // 16 bytes each
        val data = ByteBuffer.allocate(32)
            .putShort(2500).putShort(2500).putShort(5000).putShort(5000).put(0x04).put(0x04).put(0).put(ByteArray(5)) // phase AF, focused
            .putShort(6000).putShort(1000).putShort(8000).putShort(4000).put(0x05).put(0x01).put(0).put(ByteArray(5)) // face, normal
            .array()
        val frames = LiveviewFrameInfo.parse(header, data, data.size)
        assertEquals(2, frames.size)
        near(0.25f, frames[0].left); near(0.5f, frames[0].bottom)
        assertEquals(FocusFrameKind.PHASE_AF, frames[0].kind); assertTrue(frames[0].focused)
        assertEquals(FocusFrameKind.FACE, frames[1].kind); assertTrue(!frames[1].focused)
        // Malformed: declared frames exceed the data → nothing, never garbage.
        header[11] = 9
        assertTrue(LiveviewFrameInfo.parse(header, data, data.size).isEmpty())
    }
}
