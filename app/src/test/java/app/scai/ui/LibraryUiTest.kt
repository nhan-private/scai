package app.scai.ui

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.hasAnyAncestor
import androidx.test.core.app.ApplicationProvider
import app.scai.MainActivity
import app.scai.ScaiApplication
import app.scai.core.transfer.MediaWriter
import androidx.exifinterface.media.ExifInterface
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Phase 12: the real Library screen (MainActivity + app graph) with files written into SCAI's
 * private library by the test. Rendering only; no camera, no MediaStore (needs a device).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class LibraryUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<ScaiApplication>()

    private fun seed() {
        // FileProvider caches its path strategy per authority across Robolectric app instances.
        runCatching {
            val f = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
            (f.get(null) as MutableMap<*, *>).clear()
        }
        val dir = MediaWriter.privateDir(app)
        dir.listFiles()?.forEach { it.delete() }
        val colours = listOf(Color.rgb(200, 120, 60), Color.rgb(40, 90, 160), Color.rgb(60, 140, 80), Color.rgb(150, 50, 120))
        colours.forEachIndexed { i, c ->
            val f = File(dir, "DSC0000${i + 1}.JPG")
            val bmp = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(c) }
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            ExifInterface(f).apply { setAttribute(ExifInterface.TAG_MODEL, "ILCE-FX30"); setAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, "800"); saveAttributes() }
            f.setLastModified(1_765_000_000_000L - i * 86_400_000L * 2)
        }
        File(dir, ".DSC00009.JPG.part").writeBytes(ByteArray(4096)) // must never appear
    }

    private fun tab(label: String) = compose.onAllNodes(hasContentDescription(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).onFirst()
    private fun shot(name: String) { compose.waitForIdle(); compose.mainClock.advanceTimeBy(1200); compose.waitForIdle(); compose.onRoot().captureRoboImage("build/screenshots/$name.png") }
    private fun click(text: String) = compose.onAllNodes(hasText(text)).onFirst().performScrollTo().performClick()

    private fun run(lang: String) {
        seed()
        app.graph.settings.setLanguage(lang)
        compose.waitForIdle()
        val vi = lang == "vi"
        tab("Library").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription("DSC00001.JPG")).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(compose.onAllNodes(hasContentDescription("DSC00009.JPG")).fetchSemanticsNodes().isEmpty())
        shot("phase12_library_grid_$lang")
        click(if (vi) "Theo ngày" else "By date"); click(if (vi) "Lưới" else "Grid")
        shot("phase12_library_list_by_date_$lang")
        click(if (vi) "Bộ lọc" else "Filters"); shot("phase12_library_filters_$lang")
        compose.onAllNodes(hasText(if (vi) "Xong" else "Done")).onFirst().performClick()
        click(if (vi) "Bộ nhớ" else "Storage"); shot("phase12_library_storage_$lang")
        compose.onAllNodes(hasText(if (vi) "Đóng" else "Close")).onFirst().performClick()
        compose.onAllNodes(hasText("DSC00002.JPG")).onFirst().performTouchInput { longClick() }
        compose.onAllNodes(hasContentDescription(if (vi) "Xóa" else "Delete")).onFirst().performScrollTo().performClick()
        compose.waitUntil(3_000) { compose.onAllNodes(hasText(if (vi) "Xóa DSC00002.JPG khỏi điện thoại này?" else "Delete DSC00002.JPG from this phone?")).fetchSemanticsNodes().isNotEmpty() }
        shot("phase12_library_delete_confirm_$lang")
        // Nothing is deleted until the user confirms.
        assertTrue(File(MediaWriter.privateDir(app), "DSC00002.JPG").exists())
    }

    @Test fun libraryEnglish() = run("en")
    @Test fun libraryVietnamese() = run("vi")
}
