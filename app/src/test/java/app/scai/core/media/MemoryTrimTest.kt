package app.scai.core.media

import android.content.ComponentCallbacks2
import androidx.test.core.app.ApplicationProvider
import app.scai.ScaiApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Phase 16 (P16-D6): memory pressure drops only re-creatable in-memory caches. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MemoryTrimTest {
    private val app get() = ApplicationProvider.getApplicationContext<ScaiApplication>()

    @Test
    fun foregroundPressureBelowUiHiddenKeepsCaches() {
        assertFalse(app.graph.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE))
    }

    @Test
    fun uiHiddenAndAboveClearThumbnailCachesWithoutTouchingFiles() {
        val keep = java.io.File(app.filesDir, "presets.json").apply { writeText("[]") }
        assertTrue(app.graph.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN))
        assertTrue(app.graph.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE))
        assertEquals(0L, app.graph.media.storageReport().thumbnailMemoryBytes)
        assertTrue(keep.exists())
        // Application callback path must not crash either.
        app.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)
    }
}
