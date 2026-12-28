package app.scai.ui

import app.scai.forgetFileProviderPaths
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.longClick
import androidx.test.core.app.ApplicationProvider
import app.scai.MainActivity
import app.scai.ScaiApplication
import app.scai.core.camera.Capability
import app.scai.core.camera.MediaKind
import app.scai.core.camera.RemoteMediaItem
import app.scai.core.media.MediaAccess
import app.scai.core.transfer.MediaWriter
import app.scai.domain.TestCameraSession
import androidx.exifinterface.media.ExifInterface
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch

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
        forgetFileProviderPaths()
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

    private fun shot(name: String) { compose.waitForIdle(); compose.mainClock.advanceTimeBy(1200); compose.waitForIdle(); compose.onRoot().captureRoboImage("build/screenshots/$name.png") }

    private fun button(name: String) = compose.onAllNodes(hasContentDescription(name)).onFirst()

    private fun open(lang: String) {
        seed()
        app.graph.settings.setLanguage(lang)
        compose.waitForIdle()
        compose.tab("Library", lang).performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription("DSC00001.JPG")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun run(lang: String) {
        open(lang)
        assertTrue(compose.onAllNodes(hasContentDescription("DSC00009.JPG")).fetchSemanticsNodes().isEmpty())
        shot("phase12_library_grid_$lang")
        button(tr(lang, "Show as a list")).performClick()
        shot("phase12_library_list_by_date_$lang")
        button(tr(lang, "Sort and filter")).performClick(); shot("phase12_library_filters_$lang")
        compose.onAllNodes(hasText(tr(lang, "Done"))).onFirst().performClick(); compose.waitForIdle()
        button(tr(lang, "Storage")).performClick(); shot("phase12_library_storage_$lang")
        button(tr(lang, "Close")).performClick(); compose.waitForIdle()
        compose.onAllNodes(hasText("DSC00002.JPG")).onFirst().performTouchInput { longClick() }; shot("phase12_library_selection_$lang")
        button(tr(lang, "Delete")).performClick()
        val question = tr(lang, "Delete %s from this phone?").format("DSC00002.JPG")
        compose.waitUntil(3_000) { compose.onAllNodes(hasText(question)).fetchSemanticsNodes().isNotEmpty() }
        shot("phase12_library_delete_confirm_$lang")
        // Nothing is deleted until the user confirms.
        assertTrue(File(MediaWriter.privateDir(app), "DSC00002.JPG").exists())
    }

    /** One finger turns to the next photo at normal size (the zoom gesture used to swallow it) and moves an enlarged one. */
    @Test fun swipingInTheViewerShowsTheNextPhoto() {
        open("en")
        button("DSC00001.JPG").performClick(); compose.waitForIdle()
        fun shown(name: String) = compose.onAllNodes(hasText(name)).fetchSemanticsNodes().isNotEmpty()
        compose.waitUntil(5_000) { shown("DSC00001.JPG") && compose.onAllNodes(hasContentDescription("DSC00001.JPG") and hasAnyAncestor(isDialog())).fetchSemanticsNodes().isNotEmpty() }
        shot("library_viewer")
        val photo = compose.onNode(hasContentDescription("DSC00001.JPG") and hasAnyAncestor(isDialog()))
        photo.performTouchInput { doubleClick() }; compose.waitForIdle()
        photo.performTouchInput { swipeLeft(startX = centerX + 60f, endX = centerX - 60f) }; compose.waitForIdle()
        assertTrue("an enlarged photo moves, it does not turn the page", shown("DSC00001.JPG") && !shown("DSC00002.JPG"))
        photo.performTouchInput { doubleClick() }; compose.waitForIdle()
        photo.performTouchInput { swipeLeft() }
        compose.waitUntil(5_000) { shown("DSC00002.JPG") }
        button("File details").performClick(); compose.waitForIdle(); shot("library_viewer_details")
    }

    /** An album is made, a file taken out of it again, and the album deleted. The files themselves stay. */
    @Test fun albums() {
        open("vi")
        fun t(text: String) = tr("vi", text)
        fun text(s: String) = compose.onAllNodes(hasText(s)).onFirst()
        fun shown(s: String) = compose.onAllNodes(hasText(s)).fetchSemanticsNodes().isNotEmpty()
        fun file(n: Int) = compose.onAllNodes(hasContentDescription("DSC0000$n.JPG")).fetchSemanticsNodes().isNotEmpty()
        fun picture(name: String) { compose.waitForIdle(); compose.mainClock.advanceTimeBy(1200); compose.waitForIdle(); ScreenPicture.save("build/screenshots/$name.png") }
        button("DSC00001.JPG").performTouchInput { longClick() }; compose.waitForIdle()
        button("DSC00002.JPG").performClick(); compose.waitForIdle()
        button(t("Add to album")).performClick(); compose.waitForIdle()
        text(t("New album…")).performClick(); compose.waitForIdle()
        compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextInput("Đám cưới"); compose.waitForIdle()
        compose.onNode(hasText(t("Create album")) and hasAnyAncestor(isDialog())).performClick()
        compose.waitUntil(5_000) { shown("Đám cưới · 2") }
        text("Đám cưới · 2").performClick()
        compose.waitUntil(5_000) { file(1) && !file(3) }
        shot("library_album_vi")
        button("DSC00001.JPG").performTouchInput { longClick() }; compose.waitForIdle()
        button(t("Add to album")).performClick(); picture("library_album_choice_vi")
        text(t("Remove from “%s”").format("Đám cưới")).performClick()
        compose.waitUntil(5_000) { shown("Đám cưới · 1") && !file(1) && file(2) }
        text(t("Delete album")).performClick(); picture("library_album_delete_vi")
        compose.onNode(hasText(t("Delete album")) and hasAnyAncestor(isDialog())).performClick()
        compose.waitUntil(5_000) { !shown("Đám cưới · 1") && (1..4).all(::file) }
        assertEquals("the files stay", 4, MediaWriter.privateDir(app).listFiles()!!.count { it.name.endsWith(".JPG") })
    }

    /** Android 14 and later: only some files were picked. SCAI shows those and offers to pick more, instead of reporting "no access". */
    @Test fun pickedPhotosAreShownWithAWayToPickMore() {
        shadowOf(app).grantPermissions(MediaAccess.PICKED)
        open("vi")
        fun shown(text: String) = compose.onAllNodes(hasText(tr("vi", text))).fetchSemanticsNodes().isNotEmpty()
        assertFalse(shown("SCAI sees only the photos and videos you chose."))
        button(tr("vi", "Sort and filter")).performClick(); compose.waitForIdle()
        compose.onAllNodes(hasText(tr("vi", "Everything on this phone"))).onFirst().performClick(); compose.waitForIdle()
        assertFalse("not reported as refused", shown("Allow access to photos and videos in Android settings to see files that SCAI did not save."))
        compose.onAllNodes(hasText(tr("vi", "Done"))).onFirst().performClick(); compose.waitForIdle()
        compose.waitUntil(5_000) { shown("SCAI sees only the photos and videos you chose.") }
        shot("library_picked_photos")
        compose.onAllNodes(hasText(tr("vi", "Choose more"))).onFirst().performClick(); compose.waitForIdle()
        val asked = shadowOf(compose.activity).lastRequestedPermission
        assertEquals(MediaAccess.permissions(35), asked.requestedPermissions.toList())
    }

    private fun shown(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    /**
     * Seen in an emulator: the page said "Nothing found" about files that it had just read, because they were still being sorted and
     * grouped. Here nothing can be sorted for a while, so what a fast phone shows for one or two pictures stays on the screen.
     */
    @Test fun filesThatWereJustReadAreNotMissing() {
        forgetFileProviderPaths(); MediaWriter.privateDir(app).listFiles()?.forEach { it.delete() }
        app.graph.settings.setLanguage("en"); compose.waitForIdle()
        compose.tab("Library", "en").performClick()
        compose.waitUntil(5_000) { shown("No photos or videos yet") }
        seed()
        val go = CountDownLatch(1); val others = CoroutineScope(Dispatchers.Default)
        try {
            repeat(256) { others.launch { go.await() } }
            runBlocking { app.graph.media.refresh(false) }
            Thread.sleep(300); compose.waitForIdle(); compose.mainClock.advanceTimeBy(300); compose.waitForIdle()
            assertFalse("no search was made", shown("Nothing found"))
            assertFalse("there are files now", shown("No photos or videos yet"))
            assertTrue(shown("Loading your photos and videos…"))
        } finally { go.countDown() }
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription("DSC00001.JPG")).fetchSemanticsNodes().isNotEmpty() }
        assertFalse(shown("Loading your photos and videos…"))
        compose.onNode(hasSetTextAction()).performTextInput("no such name")
        compose.waitUntil(5_000) { shown("Nothing found") }
    }

    /** Only the camera's answer makes its memory card empty, not a reading that failed or has not begun. */
    @Test fun theCardIsEmptyOnlyWhenTheCameraSaysSo() {
        var answer: suspend () -> List<RemoteMediaItem> = { throw IOException("the camera is busy") }
        app.graph.settings.setLanguage("en")
        compose.runOnIdle { app.graph.connection.attachForTest(TestCameraSession(setOf(Capability.CONTENT_BROWSE)).also { it.card = { answer() } }) }
        compose.waitUntil(5_000) { app.graph.connection.session.value != null }
        compose.tab("Library", "en").performClick(); compose.waitForIdle()
        compose.onAllNodes(hasText("Camera")).onFirst().performClick()
        compose.waitUntil(5_000) { shown("The card has not been read yet") }
        shot("library_card_not_read")
        assertFalse(shown("No files on the card") || shown("0 files on the card"))
        answer = { emptyList() }
        button("Read the card again").performClick()
        compose.waitUntil(5_000) { shown("No files on the card") }
        assertFalse(shown("The card has not been read yet"))
        answer = { listOf(RemoteMediaItem("1", "DSC07001.JPG", 10L, null, MediaKind.PHOTO)) }
        button("Read the card again").performClick()
        compose.waitUntil(5_000) { shown("1 file on the card") }
        assertFalse(shown("No files on the card"))
        compose.onNode(hasSetTextAction()).performTextInput("no such name")
        compose.waitUntil(5_000) { shown("Nothing found") }
    }

    @Test fun libraryEnglish() = run("en")
    @Test fun libraryVietnamese() = run("vi")
}
