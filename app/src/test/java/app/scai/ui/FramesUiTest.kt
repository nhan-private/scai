package app.scai.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.exifinterface.media.ExifInterface
import app.scai.MainActivity
import app.scai.RealImageDecoder
import app.scai.RealRegionDecoder
import app.scai.ScaiApplication
import app.scai.core.frames.Field
import app.scai.core.frames.GearDatabase
import app.scai.core.frames.GearPicture
import app.scai.core.frames.GearShelf
import app.scai.core.frames.Letters
import app.scai.core.frames.Maker
import app.scai.core.frames.PhotoInfo
import app.scai.core.frames.Slot
import app.scai.core.transfer.MediaWriter
import app.scai.forgetFileProviderPaths
import app.scai.settings.StorageDestination
import app.scai.settings.ThemeMode
import app.scai.ui.screens.DetailText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

/** Photo frames in the running app: the gallery, the editor and saving. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h851dp-xhdpi", shadows = [RealImageDecoder::class, RealRegionDecoder::class])
class FramesUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app get() = compose.activity.application as ScaiApplication
    private val frames get() = app.graph.frames
    private lateinit var lang: String

    @Before fun shelf() = GearShelf.open()
    @After fun unplug() = GearShelf.close()

    private fun s(text: String) = tr(lang, text)
    /** What the editor shows, drawn anew. On another thread while the main one goes on: the editor may still be opening the photo and needs the main thread for that, so the two would wait for each other. */
    private fun picture(): Bitmap {
        val f = frames; val d = f.draft.value!!; val b = CoroutineScope(Dispatchers.Default).async { f.renderer.preview(f.photo(d.photo), d.style, 700, 700) }
        compose.waitUntil(30_000) { Thread.sleep(20); compose.waitForIdle(); b.isCompleted }; return runBlocking { b.await() }
    }
    private fun settle(ms: Long = 400) { Thread.sleep(ms); compose.waitForIdle(); compose.mainClock.advanceTimeBy(700); compose.waitForIdle() }
    private fun shown(text: String) = compose.onAllNodes(hasText(s(text), substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun has(description: String) = compose.onAllNodes(hasContentDescription(description)).fetchSemanticsNodes().isNotEmpty()
    private fun tap(text: String) { compose.onAllNodes(hasText(s(text))).onLast().also { runCatching { it.performScrollTo() } }.performClick(); settle() }
    private fun button(description: String) { compose.onAllNodes(hasContentDescription(description)).onLast().also { runCatching { it.performScrollTo() } }.performClick(); settle() }
    private fun shot(name: String) { settle(); compose.runOnUiThread { ScreenPicture.save("build/screenshots/frames_ui_$name.png") } }

    /** Waits for the pictures of these cameras and lenses. */
    private fun pictured(vararg codes: String) {
        val gear = codes.map { GearDatabase.body(it) ?: GearDatabase.lens(it)!! }
        compose.waitUntil(30_000) { Thread.sleep(50); compose.waitForIdle(); gear.all { frames.pictures.state(it) is GearPicture.Ready } }; settle(1200)
    }

    private fun seed(n: Int) {
        forgetFileProviderPaths()
        val dir = MediaWriter.privateDir(app); dir.listFiles()?.forEach { it.delete() }
        listOf(intArrayOf(0xFF1D3F66.toInt(), 0xFFE9B07B.toInt(), 0xFF6B3A2E.toInt()), intArrayOf(0xFFBFD9EA.toInt(), 0xFF6F9A6B.toInt(), 0xFF23402B.toInt())).take(n).forEachIndexed { i, c ->
            val w = if (i == 0) 1500 else 1000; val h = if (i == 0) 1000 else 1500
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); Canvas(b).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, w * .2f, h.toFloat(), c, null, Shader.TileMode.CLAMP) })
            val f = File(dir, "DSC0100${i + 1}.JPG"); f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            ExifInterface(f).run {
                setAttribute(ExifInterface.TAG_MAKE, "SONY"); setAttribute(ExifInterface.TAG_MODEL, if (i == 0) "ILME-FX30" else "ILCE-7M4"); setAttribute(ExifInterface.TAG_LENS_MODEL, if (i == 0) "Sonnar T* FE 55mm F1.8 ZA" else "FE 24-70mm F2.8 GM II")
                setAttribute(ExifInterface.TAG_F_NUMBER, "2.8"); setAttribute(ExifInterface.TAG_EXPOSURE_TIME, "0.004"); setAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, "800"); setAttribute(ExifInterface.TAG_FOCAL_LENGTH, "55/1"); setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2026:12:26 17:30:00"); saveAttributes()
            }
        }
        app.graph.settings.updateTransfer { it.copy(destination = StorageDestination.SCAI_PRIVATE) }
    }
    private fun start(language: String, n: Int = 1) { lang = language; seed(n); app.graph.settings.setLanguage(lang); settle(); compose.tab("Library", lang).performClick(); settle() }
    private fun openEditor(language: String, n: Int = 1, template: String? = null) {
        start(language, n)
        frames.open((1..n).map { Uri.fromFile(File(MediaWriter.privateDir(app), "DSC0100$it.JPG")) }, template)
        compose.waitUntil(10_000) { frames.draft.value != null }; settle(900)
        compose.waitUntil(15_000) { compose.onAllNodes(hasContentDescription(s("Preview: %s").substringBefore("%s"), substring = true)).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun theGallery() {
        start("vi"); tap("Frames")
        settle(2500); shot("gallery_vi")
        compose.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(hasText(s("Old ticket"))); settle(900); shot("gallery_down_vi")
        // The tab bar floats over the end of the wall: move the card out from under it.
        compose.onAllNodes(hasScrollToNodeAction()).onLast().performTouchInput { swipeUp(centerY, centerY - 500, 400) }; settle(600)
        button(s("Favourite: %s").format(s("Old ticket"))); shot("gallery_marked_vi"); compose.waitUntil(5_000) { "ticket_classic" in frames.memory.value.favorites }
        compose.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(hasText(s("Favourites"))); settle()
        tap("Favourites"); settle(600); shot("gallery_liked_vi")
        tap("Travel tickets"); settle(1500); shot("gallery_tickets_vi")
    }

    @Test fun fromTheLibraryToASavedFile() {
        start("vi", 2)
        compose.waitUntil(5_000) { has("DSC01001.JPG") }
        val original = File(MediaWriter.privateDir(app), "DSC01001.JPG").readBytes()
        compose.onAllNodes(hasContentDescription("DSC01001.JPG")).onFirst().performTouchInput { longClick() }; settle()
        button(s("Photo frame")); compose.waitUntil(10_000) { frames.draft.value != null }; settle(1500); shot("editor_vi")
        tap("Device"); settle(800); shot("editor_device_vi")
        tap("Settings shown"); shot("editor_details_vi")
        compose.onAllNodes(hasText("Lưu") and hasAnyAncestor(isDialog())).onFirst().performClick()
        compose.waitUntil(20_000) { Thread.sleep(50); shown("Photo saved") }; shot("editor_saved_vi")
        val f = File(MediaWriter.privateDir(app), "DSC01001_SCAI.jpg"); assertTrue(f.length() > 10_000); assertTrue(original.contentEquals(File(MediaWriter.privateDir(app), "DSC01001.JPG").readBytes()))
        tap("Done"); assertNull(frames.draft.value)
    }

    @Test fun everyTabShowsWhatTheFrameHas() {
        openEditor("en", 2, "device_below")
        compose.waitUntil(20_000) { Thread.sleep(50); frames.pictures.state(GearDatabase.body("ILME-FX30")!!) is GearPicture.Ready }; settle(900); shot("editor_en")
        tap("Device"); settle(1500); shot("editor_device_en"); assertTrue("the camera of the photo", shown("FX30")); button("FX3"); assertEquals("ILME-FX3", frames.draft.value!!.photo.info!!.model)
        settle(900); shot("editor_other_body_en"); button("As in the photo"); assertNull(frames.draft.value!!.photo.info)
        tap("Lens"); settle(1500); shot("editor_lens_en"); tap("Picture"); settle(); shot("editor_picture_en"); tap("No picture"); assertEquals("NONE", frames.draft.value!!.style.device!!.name); settle(500); shot("editor_no_picture_en"); tap("Both"); assertEquals("BOTH", frames.draft.value!!.style.device!!.name)
        // A camera below the photo needs no logo beside it; a camera beside the settings has one.
        assertFalse(shown("Logo")); compose.runOnIdle { frames.switchTo("gear_lens") }; settle(900)
        tap("Logo"); settle(900); shot("editor_logo_en"); button("ZEISS"); assertEquals("ZEISS", frames.draft.value!!.style.mark.name); tap("Size"); shot("editor_size_en"); tap("Mine"); shot("editor_mine_en")
        tap("Background"); settle(600); shot("editor_background_en"); tap("Margins"); shot("editor_margins_en"); tap("4:5"); assertEquals("PORTRAIT", frames.draft.value!!.style.ratio.name); settle(700); shot("editor_ratio_en")
        tap("Drop shadow"); shot("editor_shadow_en")
        tap("Styles"); tap("Save this style"); compose.onAllNodes(hasSetTextAction()).onLast().performTextReplacement("Travel"); settle(200)
        compose.onAllNodes(hasText("Save")).onLast().performClick(); compose.waitUntil(5_000) { frames.memory.value.recipes.size == 1 }; settle(900); shot("editor_styles_en")
        // Two photos: saving asks which.
        compose.onAllNodes(hasText("Save") and hasAnyAncestor(isDialog())).onFirst().performClick(); settle(); assertTrue(shown("Which photos?")); shot("editor_which_en")
        tap("Cancel"); button("Back"); assertNull(frames.draft.value)
    }

    @Test fun withoutInternetTheFrameIsWholeAndSaysWhy() {
        GearShelf.offline(); openEditor("vi", 1, "device_below"); tap("Device"); settle(900); shot("editor_offline_vi")
        assertTrue(shown("The picture could not be loaded. Check the phone's internet connection, then try again."))
        GearShelf.open(); tap("Try again"); compose.waitUntil(20_000) { Thread.sleep(50); compose.waitForIdle(); !shown("Try again") }; settle(900); shot("editor_online_vi")
    }

    @Test fun picturesCanBeTurnedOffAndOn() {
        app.graph.settings.setGearPictures(false); openEditor("vi", 1, "gear_lens"); tap("Device"); settle(); assertTrue(shown("Loading Sony's pictures is turned off.")); shot("editor_off_vi")
        assertEquals(GearPicture.Unknown, frames.pictures.state(GearDatabase.body("ILME-FX30")!!))
        tap("Turn on"); assertTrue(app.graph.settings.current.gearPictures); compose.waitUntil(20_000) { Thread.sleep(50); frames.pictures.state(GearDatabase.lens("SEL55F18Z")!!) is GearPicture.Ready }
    }

    @Test fun detailsCanBeCorrected() {
        openEditor("en", 1, "bar_two_lines"); tap("Settings shown")
        tap("Aperture"); val field = compose.onAllNodes(hasSetTextAction()).onLast(); field.performTextReplacement("abc"); settle(200); assertTrue(shown("SCAI cannot read this.")); shot("details_error_en")
        field.performTextReplacement("1,8"); settle(200); tap("Apply"); assertEquals(1.8, frames.draft.value!!.photo.info!!.aperture!!, .001)
        tap("Lens"); compose.onAllNodes(hasSetTextAction()).onLast().performTextReplacement("24-70 gm"); settle(500); shot("details_lens_en")
        compose.onAllNodes(hasText("FE 24-70mm F2.8 GM II")).onLast().performClick(); settle(); assertEquals("FE 24-70mm F2.8 GM II", frames.draft.value!!.photo.info!!.lensName)
        tap("Details from the file"); assertNull(frames.draft.value!!.photo.info)
    }

    @Test fun wordsOfAFrameCanBeChanged() {
        openEditor("vi", 1, "graduation_script"); shot("editor_words_before_vi")
        val before = picture()
        tap("Settings shown"); assertTrue("the words stand in the list", shown("Tốt nghiệp")); shot("editor_words_list_vi")
        compose.onAllNodes(hasText("Tốt nghiệp", substring = true)).onLast().also { runCatching { it.performScrollTo() } }.performClick(); settle()
        compose.onAllNodes(hasSetTextAction()).onLast().performTextReplacement("Kỷ yếu 12A1"); settle(200); tap("Apply"); settle(900)
        assertEquals("Kỷ yếu 12A1", frames.draft.value!!.style.texts[Slot.TITLE]); shot("editor_words_after_vi")
        val after = picture()
        assertFalse("the picture shows the new words", before.sameAs(after))
        // Empty words leave the picture.
        compose.onAllNodes(hasText("Kỷ yếu 12A1", substring = true)).onLast().also { runCatching { it.performScrollTo() } }.performClick(); settle()
        compose.onAllNodes(hasSetTextAction()).onLast().performTextReplacement(""); settle(200); tap("Apply"); settle(900); shot("editor_words_none_vi")
        assertEquals("", frames.draft.value!!.style.texts[Slot.TITLE])
    }

    @Test fun theRowsAreGroupedAndOpenAtThisCamera() {
        openEditor("vi", 1, "gear_cinema"); tap("Device"); settle(1500)
        assertTrue("the neighbours of the FX30", has("FX3") && has("FX30") && has("FX5")); shot("editor_groups_vi")
        tap("CineAlta"); settle(1500); assertTrue("the CineAlta cameras", has("VENICE 2") && has("VENICE") && has("BURANO")); shot("editor_cinealta_vi")
        button("VENICE 2"); assertEquals("MPC-3628", frames.draft.value!!.photo.info!!.model); pictured("MPC-3628"); shot("editor_venice2_vi")
        tap("Lens"); settle(900); tap("ZEISS Cine"); settle(900); shot("editor_venice2_lens_vi"); assertTrue("cinema lenses for the PL mount", has("ZEISS Supreme Prime 15mm T1.8"))
        tap("ARRI"); settle(900); compose.onAllNodes(hasContentDescription("ARRI Signature Prime", substring = true)).onFirst().performClick(); settle(900)
        assertEquals("ARRI", frames.draft.value!!.photo.info!!.glass!!.maker.label); shot("editor_venice2_arri_vi")
    }

    /** The person's own example: taken with an α7 III and the FE 50mm F1.8, shown as an α1 II with the FE 50-150mm F2 GM. */
    @Test fun anotherCameraAndAnotherLens() {
        lang = "vi"; seed(1); val f = File(MediaWriter.privateDir(app), "DSC01001.JPG")
        ExifInterface(f).run { setAttribute(ExifInterface.TAG_MODEL, "ILCE-7M3"); setAttribute(ExifInterface.TAG_LENS_MODEL, "FE 50mm F1.8"); setAttribute(ExifInterface.TAG_F_NUMBER, "1.8"); setAttribute(ExifInterface.TAG_FOCAL_LENGTH, "50/1"); saveAttributes() }
        val original = f.readBytes(); app.graph.settings.setLanguage(lang); settle(); frames.open(listOf(Uri.fromFile(f)), "gear_pair"); compose.waitUntil(10_000) { frames.draft.value != null }; settle(1800)
        val before = picture(); tap("Device"); settle(900); shot("device_before_vi"); assertTrue(shown("α7 III"))
        button(s("Choose the camera")); compose.onAllNodes(hasSetTextAction()).onLast().performTextReplacement("a1 ii"); settle(400); shot("device_search_vi"); compose.onAllNodes(hasText("α1 II")).onLast().performClick(); pictured("ILCE-1M2"); shot("device_camera_vi")
        tap("Lens"); settle(900); button(s("Choose the lens")); compose.onAllNodes(hasSetTextAction()).onLast().performTextReplacement("50-150"); settle(400); compose.onAllNodes(hasText("FE 50-150mm F2 GM")).onLast().performClick(); settle(1500)
        val i = frames.draft.value!!.photo.info!!; assertEquals(listOf("α1 II", "FE 50-150mm F2 GM", "50mm", "2", "1/250", "800"), listOf(i.cameraName, i.lensName, i.focalText, i.apertureText, i.exposureText, i.isoText)); assertEquals("ILCE-1M2", i.body!!.code); assertEquals("SEL50150GM", i.glass!!.code)
        assertTrue("says which values are not the photo's", shown("50mm, f/1.8") && shown("50mm, f/2")); pictured("SEL50150GM"); shot("device_lens_vi"); assertFalse("the frame shows them", before.sameAs(picture()))
        // An own name in place of the official one.
        button(s("Change the printed name")); compose.onAllNodes(hasSetTextAction()).onLast().performTextReplacement("50-150 F2 GM"); settle(200); shot("device_name_vi"); tap("Apply"); settle(900); assertEquals("50-150 F2 GM", frames.draft.value!!.photo.info!!.lensName); assertEquals("SEL50150GM", frames.draft.value!!.photo.info!!.glass!!.code); shot("device_named_vi")
        tap("Keep the photo's values"); assertEquals("1.8", frames.draft.value!!.photo.info!!.apertureText)
        compose.onAllNodes(hasText("Lưu") and hasAnyAncestor(isDialog())).onFirst().performClick(); compose.waitUntil(20_000) { Thread.sleep(50); shown("Photo saved") }; tap("Keep editing")
        val saved = ExifInterface(File(MediaWriter.privateDir(app), "DSC01001_SCAI.jpg")); assertEquals("the file keeps the true camera", "ILCE-7M3", saved.getAttribute(ExifInterface.TAG_MODEL)); assertEquals("FE 50mm F1.8", saved.getAttribute(ExifInterface.TAG_LENS_MODEL)); assertTrue("the photo is untouched", original.contentEquals(f.readBytes()))
        button(s("As in the photo")); assertEquals("FE 50mm F1.8", frames.draft.value!!.photo.info!!.lensName); tap("Camera"); button(s("As in the photo")); assertNull("everything as in the photo", frames.draft.value!!.photo.info)
    }

    @Test fun picturesOfOtherMakersAreLoadedAfterOneQuestion() {
        openEditor("vi", 1, "gear_lens"); tap("Device"); settle(900); val lens = GearDatabase.lenses.first { it.maker == Maker.SIGMA }
        tap("SIGMA"); settle(900); assertTrue(shown(s("SCAI has not loaded pictures of %s yet.").format("SIGMA"))); shot("makers_before_vi"); assertEquals(GearPicture.Unknown, frames.pictures.state(lens))
        tap("Load pictures"); assertTrue(shown("Load pictures of other lenses?")); shot("makers_question_vi"); tap("Not now"); assertFalse(app.graph.settings.current.makerPictures)
        tap("Load pictures"); compose.onAllNodes(hasText(s("Load pictures")) and hasAnyAncestor(isDialog())).onLast().performClick(); settle(); assertTrue(app.graph.settings.current.makerPictures)
        compose.waitUntil(20_000) { Thread.sleep(50); compose.waitForIdle(); frames.pictures.state(lens) !in listOf(GearPicture.Unknown, GearPicture.Loading) }; settle(1500); shot("makers_sigma_vi"); assertFalse(shown(s("SCAI has not loaded pictures of %s yet.").format("SIGMA")))
        tap("TAMRON"); settle(1500); shot("makers_tamron_vi"); tap("VILTROX"); settle(1500); shot("makers_viltrox_vi"); compose.onAllNodes(hasContentDescription("VILTROX AF", substring = true)).onFirst().performClick(); settle(1200); assertEquals(Maker.VILTROX, frames.draft.value!!.photo.info!!.glass!!.maker); shot("makers_picked_vi")
    }

    @Test @Config(qualifiers = "w851dp-h393dp-land-xhdpi") fun heldSideways() { openEditor("vi", 2, "blur_details"); shot("editor_land_vi"); tap("Device"); settle(700); shot("editor_land_device_vi"); tap("Logo"); shot("editor_land_logo_vi") }
    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi") fun smallPhone() { start("vi"); tap("Frames"); settle(1500); shot("gallery_small_vi"); frames.open(listOf(Uri.fromFile(File(MediaWriter.privateDir(app), "DSC01001.JPG"))), "white_settings"); compose.waitUntil(10_000) { frames.draft.value != null }; settle(1200); shot("editor_small_vi"); tap("Device"); settle(700); shot("editor_small_device_vi") }
    @Test @Config(fontScale = 2f) fun largeText() { openEditor("vi", 1, "glass_bar"); shot("editor_large_vi"); tap("Settings shown"); shot("editor_large_details_vi"); tap("Device"); settle(700); shot("editor_large_device_vi") }
    @Test fun lightAppearance() { start("vi"); app.graph.settings.updateUi { it.copy(theme = ThemeMode.LIGHT) }; settle(); tap("Frames"); settle(2500); shot("gallery_light_vi") }

    /** The tab of the frames with a pane: how clear their glass is, and whether it is dark or light. */
    @Test fun theGlassOfAFrame() {
        openEditor("vi", 1, "glass_bar"); tap("Glass"); shot("glass_vi"); assertTrue(shown("Glass transparency"))
        fun pull(to: Float) { compose.onNode(hasContentDescription(s("Glass transparency")) and SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)).performSemanticsAction(SemanticsActions.SetProgress) { it(to) }; settle(700) }
        pull(100f); assertEquals(1f, frames.draft.value!!.style.glass, .01f); shot("glass_clear_vi"); pull(0f); assertEquals(0f, frames.draft.value!!.style.glass, .01f); shot("glass_milky_vi")
        tap("Light glass"); assertEquals(Letters.BLACK, frames.draft.value!!.style.letters); shot("glass_light_vi")
        // Another frame with glass keeps both; one without has no such tab.
        compose.runOnUiThread { frames.switchTo("glass_travel") }; settle(700); assertEquals(0f, frames.draft.value!!.style.glass, .01f); assertEquals(Letters.BLACK, frames.draft.value!!.style.letters); assertTrue(shown("Light glass"))
        compose.runOnUiThread { frames.switchTo("shot_classic") }; settle(700); assertEquals(Letters.AUTO, frames.draft.value!!.style.letters); assertFalse(shown("Light glass"))
        compose.runOnUiThread { frames.switchTo("glass_bar") }; settle(700); tap("Glass"); tap("As designed"); assertEquals(.5f, frames.draft.value!!.style.glass, .001f)
        compose.runOnUiThread { frames.switchTo("shot_glass") }; settle(700); tap("Glass"); pull(80f); assertEquals(.8f, frames.draft.value!!.style.glass, .01f); shot("glass_label_vi"); tap("Position"); assertFalse("the colour is chosen with the glass", shown("White letters"))
    }

    /** Only pages that hold something; the colour of the letters stands where the text or the mark of the frame is changed; what is chosen stays on the screen. */
    @Test fun pagesThatFitTheFrame() {
        fun use(id: String) { compose.runOnUiThread { frames.switchTo(id) }; settle(700) }
        fun letters() = frames.draft.value!!.style.letters
        // The last names of a row were cut off at the edge of the phone.
        fun whole(text: String) { val r = compose.onAllNodes(hasText(s(text))).onLast().fetchSemanticsNode().boundsInRoot; assertTrue("$text $r", r.left >= 0 && r.right <= compose.activity.resources.displayMetrics.widthPixels && r.width > 0) }
        openEditor("vi", 1, "graduation_year"); whole("Graduation"); shot("last_group_vi")
        for (tab in listOf("Drop shadow", "Styles", "Settings shown", "Margins", "Frame")) { compose.onAllNodes(hasText(s(tab))).onLast().performSemanticsAction(SemanticsActions.OnClick); settle(900); whole(tab) }
        use("corner_top_left"); tap("Settings shown"); shot("details_letters_vi"); tap("Dark letters"); assertEquals(Letters.BLACK, letters())
        use("white_mark"); assertEquals("a new frame starts with the colour that can be read", Letters.AUTO, letters()); assertFalse("no page without content", shown("Settings shown"))
        tap("Logo"); tap("Size"); shot("logo_letters_vi"); tap("White letters"); assertEquals(Letters.WHITE, letters())
        use("color_classic"); listOf("Logo", "Device", "Settings shown").forEach { assertFalse(it, shown(it)) }
    }

    @Test fun typedDetailsAreUnderstood() {
        val i = PhotoInfo(model = "ILME-FX30")
        assertEquals(1 / 250.0, DetailText.apply(Field.SHUTTER, "1/250", i)!!.exposure!!, 1e-9); assertEquals(2.5, DetailText.apply(Field.SHUTTER, "2,5 s", i)!!.exposure!!, 1e-9)
        assertNull(DetailText.apply(Field.SHUTTER, "1/0", i)); assertNull(DetailText.apply(Field.SHUTTER, "1/x", i)); assertNull(DetailText.apply(Field.ISO, "-3", i)); assertEquals(800, DetailText.apply(Field.ISO, "ISO 800", i)!!.iso)
        assertEquals(2.8, DetailText.apply(Field.APERTURE, "f/2.8", i)!!.aperture!!, 1e-9); assertEquals(1.5, DetailText.apply(Field.APERTURE, "T1.5", i)!!.aperture!!, 1e-9)
        assertEquals("f/2.8", i.copy(aperture = 2.8).stopText); assertEquals("T2.8", i.copy(aperture = 2.8, lens = GearDatabase.lens("ZEISS-SP-50")!!.label).stopText); assertEquals(35.0, DetailText.apply(Field.FOCAL, "35mm", i)!!.focal!!, 1e-9); assertNull(DetailText.apply(Field.FOCAL, "NaN", i))
        val d = DetailText.apply(Field.DATE, "26/12/2026", i)!!; assertEquals("26/12/2026", DetailText.of(Field.DATE, d)); assertEquals("17:30", DetailText.of(Field.TIME, DetailText.apply(Field.TIME, "17:30", d)!!)); assertNull(DetailText.apply(Field.DATE, "31/2/x", i))
        // What the dialog shows first can always be applied as it is.
        val full = PhotoInfo(model = "ILCE-7M4", lens = "FE 24-70mm F2.8 GM II", focal = 55.0, aperture = 2.8, exposure = 1 / 60.0, iso = 100, taken = java.time.LocalDateTime.of(2026, 12, 26, 9, 5))
        Field.entries.filter { it !in setOf(Field.PLACE, Field.AUTHOR, Field.COORDINATES) }.forEach { f -> assertEquals(f.name, DetailText.of(f, full), DetailText.of(f, DetailText.apply(f, DetailText.of(f, full), full)!!)) }
        listOf(30.0, 1.3, .5, 1 / 8000.0).forEach { t -> val p = full.copy(exposure = t); assertEquals(DetailText.of(Field.SHUTTER, p), DetailText.of(Field.SHUTTER, DetailText.apply(Field.SHUTTER, DetailText.of(Field.SHUTTER, p), p)!!)) }
    }
}
