package app.scai.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import app.scai.MainActivity
import app.scai.ScaiApplication
import app.scai.core.frames.FrameTemplates
import app.scai.core.frames.GearShelf
import app.scai.core.frames.SamplePhoto
import app.scai.core.frames.Slot
import app.scai.core.transfer.MediaWriter
import app.scai.domain.DraftPhoto
import app.scai.settings.ThemeMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** One card at the top of the settings: the name and the portrait that the frames with a name show. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h851dp-xhdpi", shadows = [app.scai.RealImageDecoder::class, app.scai.RealRegionDecoder::class])
class ProfileUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app get() = compose.activity.application as ScaiApplication
    private val frames get() = app.graph.frames
    private var lang = "vi"

    @Before fun shelf() = GearShelf.open()
    @After fun unplug() = GearShelf.close()

    private fun settle(ms: Long = 400) { Thread.sleep(ms); compose.waitForIdle(); compose.mainClock.advanceTimeBy(700); compose.waitForIdle() }
    private fun shown(text: String) = compose.onAllNodes(hasText(tr(lang, text), substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun tap(text: String) { compose.onAllNodes(hasText(tr(lang, text))).onLast().also { runCatching { it.performScrollTo() } }.performClick(); settle() }
    private fun shot(name: String) { settle(); compose.runOnUiThread { ScreenPicture.save("build/screenshots/profile_$name.png") } }
    private fun example() { compose.waitUntil(20_000) { Thread.sleep(50); compose.waitForIdle(); compose.onAllNodes(hasContentDescription(tr(lang, "Example: %s").substringBefore("%s"), substring = true)).fetchSemanticsNodes().isNotEmpty() }; settle(900) }
    private fun settings(language: String, theme: ThemeMode) { lang = language; app.graph.settings.setLanguage(lang); app.graph.settings.updateUi { it.copy(theme = theme) }; settle(); compose.tab("Settings", lang).performClick(); settle() }
    private fun portrait(): Uri = File(MediaWriter.privateDir(app).apply { mkdirs() }, "portrait.jpg").also { f -> f.outputStream().use { SamplePhoto.of(app, FrameTemplates["author_card"]).portrait!!.compress(Bitmap.CompressFormat.JPEG, 92, it) } }.let(Uri::fromFile)

    @Test fun nameAndPortraitOnceForAllFrames() {
        settings("vi", ThemeMode.DARK); assertTrue(shown("Add your name and portrait")); shot("empty_vi")
        tap("Add your name and portrait"); example(); shot("dialog_empty_vi")
        compose.onAllNodes(hasSetTextAction()).onLast().performTextReplacement("Trần Đắc Nhân"); settle(900); shot("dialog_letter_vi")
        val made = frames.pictures.add(portrait(), cut = false); compose.runOnUiThread { frames.avatar(made) }; compose.waitUntil(10_000) { frames.memory.value.avatar != null }; settle(900); assertTrue(shown("Another portrait")); shot("dialog_vi")
        tap("Done"); compose.waitUntil(5_000) { frames.memory.value.author == "Trần Đắc Nhân" }; settle(600); assertTrue("the card has the name", shown("Trần Đắc Nhân")); shot("card_vi")
        // The frames with a name, in the gallery and in the editor.
        val m = frames.memory.value; val f = FrameTemplates["author_card"]; assertEquals("Trần Đắc Nhân", frames.designed(f).texts[Slot.AUTHOR]); assertEquals(m.avatar, frames.designed(f).avatar)
        assertEquals("a frame without a name stays as it is", FrameTemplates["white_plain"].style(), frames.designed(FrameTemplates["white_plain"]))
        compose.runOnUiThread { frames.start(listOf(DraftPhoto(portrait().toString(), "DSC01001.JPG")), "author_card") }; assertEquals("Trần Đắc Nhân", frames.draft.value!!.style.texts[Slot.AUTHOR]); assertEquals(m.avatar, frames.draft.value!!.style.avatar); compose.runOnUiThread { frames.close() }; settle()
        compose.tab("Library", lang).performClick(); settle(); tap("Frames"); tap("With your name"); settle(2500); shot("gallery_vi")
    }

    @Test fun theWrittenNameIsKeptWhenTheDialogIsLeft() {
        settings("en", ThemeMode.LIGHT); tap("Add your name and portrait"); example(); compose.onAllNodes(hasSetTextAction()).onLast().performTextReplacement(" Linh "); settle(700); shot("dialog_en")
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher }; androidx.test.espresso.Espresso.pressBack(); compose.waitUntil(5_000) { frames.memory.value.author == "Linh" }; settle(); assertTrue(shown("Linh")); shot("card_en")
        tap("Linh"); compose.onAllNodes(hasSetTextAction()).onLast().performTextReplacement(""); settle(); tap("Done"); compose.waitUntil(5_000) { frames.memory.value.author.isEmpty() }; settle(); assertTrue(shown("Add your name and portrait")); assertNull(frames.memory.value.avatar)
    }

    @Test @Config(fontScale = 2f) fun largeText() { settings("vi", ThemeMode.DARK); compose.runOnUiThread { frames.author("Nguyễn Hoàng Phương Linh") }; settle(900); shot("large_vi"); tap("Nguyễn Hoàng Phương Linh"); example(); shot("dialog_large_vi") }
}
