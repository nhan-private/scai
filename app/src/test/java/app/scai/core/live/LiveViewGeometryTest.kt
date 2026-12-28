package app.scai.core.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LiveViewGeometryTest {
    private val vw = 1080f; private val vh = 2340f // portrait phone
    private fun near(a: Float, b: Float, eps: Float = 0.01f) = assertEquals(a, b, eps)

    @Test fun fitLetterboxesAndFillCrops() {
        val a = 3f / 2f
        val fit = LiveViewGeometry.imageRect(vw, vh, a, PreviewFit.FIT)
        near(vw, fit.width); near(vw / a, fit.height); near(vh / 2, fit.centerY)
        val fill = LiveViewGeometry.imageRect(vw, vh, a, PreviewFit.FILL)
        near(vh, fill.height); near(vh * a, fill.width); near(vw / 2, fill.centerX)
        // Landscape view (2.17:1) is wider than 16:9: fit uses the full height with side bars.
        val land = LiveViewGeometry.imageRect(2340f, 1080f, 16f / 9f, PreviewFit.FIT)
        near(1080f, land.height); near(1920f, land.width)
    }

    @Test fun displayAspectAppliesDesqueezeAndRotation() {
        near(1.5f, LiveViewGeometry.displayAspect(1024, 683, 1f, 0), 0.01f)
        near(3f, LiveViewGeometry.displayAspect(1000, 500, 1.5f, 0))
        near(0.5f, LiveViewGeometry.displayAspect(1000, 500, 1f, 1))
        near(2f, LiveViewGeometry.displayAspect(1000, 500, 1f, 2))
    }

    @Test fun tapAtCentreIsFrameCentreForEveryTransform() {
        val r = LiveViewGeometry.imageRect(vw, vh, 1.5f, PreviewFit.FIT)
        for (q in 0..3) for (mirror in listOf(false, true)) {
            val (u, v) = LiveViewGeometry.viewToFrame(vw / 2, vh / 2, r, ViewTransform(2f, 0f, 0f, q, mirror), vw, vh)!!
            near(0.5f, u); near(0.5f, v)
        }
    }

    @Test fun tapMappingInvertsZoomPanRotationAndMirror() {
        val rnd = Random(42)
        for (fit in PreviewFit.entries) for (q in 0..3) for (mirror in listOf(false, true)) {
            val aspect = LiveViewGeometry.displayAspect(1024, 576, 1f, q)
            val r = LiveViewGeometry.imageRect(vw, vh, aspect, fit)
            repeat(50) {
                val t = ViewTransform(1f + rnd.nextFloat() * 5f, rnd.nextFloat() * 400 - 200, rnd.nextFloat() * 400 - 200, q, mirror)
                val u = rnd.nextFloat(); val v = rnd.nextFloat()
                val (x, y) = LiveViewGeometry.frameToView(u, v, r, t, vw, vh)
                val back = LiveViewGeometry.viewToFrame(x, y, r, t, vw, vh)
                assertNotNull(back)
                near(u, back!!.first, 0.001f); near(v, back.second, 0.001f)
            }
        }
    }

    @Test fun knownCornersUnderRotationAndMirror() {
        val r = LiveViewGeometry.imageRect(vw, vh, LiveViewGeometry.displayAspect(1600, 900, 1f, 1), PreviewFit.FIT)
        // Rotated 90° clockwise: the frame's top-left corner appears at the view's top-right.
        val (x, y) = LiveViewGeometry.frameToView(0f, 0f, r, ViewTransform(quarterTurns = 1), vw, vh)
        near(r.right, x, 0.5f); near(r.top, y, 0.5f)
        // Mirrored: the frame's left edge appears on the right.
        val r0 = LiveViewGeometry.imageRect(vw, vh, 16f / 9f, PreviewFit.FIT)
        val (mx, _) = LiveViewGeometry.frameToView(0f, 0.5f, r0, ViewTransform(mirror = true), vw, vh)
        near(r0.right, mx, 0.5f)
    }

    @Test fun tapsOutsideTheFrameAreIgnored() {
        val r = LiveViewGeometry.imageRect(vw, vh, 16f / 9f, PreviewFit.FIT)
        assertNull(LiveViewGeometry.viewToFrame(vw / 2, r.top - 50f, r, ViewTransform(), vw, vh))
        assertNull(LiveViewGeometry.viewToFrame(vw / 2, r.bottom + 50f, r, ViewTransform(), vw, vh))
    }

    @Test fun zoomedTapTargetsTheMagnifiedSubject() {
        val r = LiveViewGeometry.imageRect(vw, vh, 16f / 9f, PreviewFit.FIT)
        // At 4× zoom with no pan, tapping the right edge of the view hits 0.5 + 0.5/4 of the frame.
        val (u, _) = LiveViewGeometry.viewToFrame(vw - 1f, vh / 2, r, ViewTransform(zoom = 4f), vw, vh)!!
        near(0.5f + 0.5f / 4f, u, 0.002f)
    }

    @Test fun panIsClampedToTheMagnifiedFrame() {
        val r = LiveViewGeometry.imageRect(vw, vh, 16f / 9f, PreviewFit.FIT)
        assertEquals(0f to 0f, LiveViewGeometry.clampPan(1f, 300f, 300f, r, vw, vh))
        val (px, py) = LiveViewGeometry.clampPan(4f, 1e6f, 1e6f, r, vw, vh)
        // Max horizontal pan puts the magnified frame's left edge at the view's left edge.
        near((vw * 4 - vw) / 2, px, 0.5f)
        // Magnified height (≈2430 px) slightly exceeds the view (2340): a small vertical pan is allowed.
        assertTrue(py > 0f && py < 100f)
        val (nx, _) = LiveViewGeometry.clampPan(4f, -1e6f, 0f, r, vw, vh)
        near(-(vw * 4 - vw) / 2, nx, 0.5f)
    }

    @Test fun frameBoxMapsToViewPixels() {
        val r = LiveViewGeometry.imageRect(vw, vh, 16f / 9f, PreviewFit.FIT)
        val b = LiveViewGeometry.frameBoxToView(0.25f, 0.25f, 0.75f, 0.75f, r, ViewTransform(), vw, vh)
        near(r.left + r.width / 4, b.left, 0.5f); near(r.top + r.height * 0.75f, b.bottom, 0.5f)
    }
}
