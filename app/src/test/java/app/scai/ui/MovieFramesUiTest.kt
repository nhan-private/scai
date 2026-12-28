package app.scai.ui

import android.media.MediaCodecInfo
import android.media.MediaCodecInfo.CodecProfileLevel
import android.media.MediaFormat
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import app.scai.HostVideo
import app.scai.MainActivity
import app.scai.RealImageDecoder
import app.scai.RealRegionDecoder
import app.scai.ScaiApplication
import app.scai.core.frames.Fit
import app.scai.core.frames.MovieExporter
import app.scai.core.frames.GearDatabase
import app.scai.core.frames.MoviePlan
import app.scai.core.frames.PhotoInfo
import app.scai.core.frames.Letters
import app.scai.core.frames.Spot
import app.scai.core.transfer.MediaWriter
import app.scai.core.video.Encoder
import app.scai.core.video.MovieSettings
import app.scai.core.video.PhoneEncoders
import app.scai.domain.FrameSaving
import app.scai.forgetFileProviderPaths
import app.scai.settings.StorageDestination
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.MediaCodecInfoBuilder
import org.robolectric.shadows.ShadowMediaCodecList
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration

/** Videos in the frames editor: what the pages show and what they promise. Writing itself needs a phone's own decoder and encoder and is tried on Android. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h851dp-xhdpi", shadows = [RealImageDecoder::class, RealRegionDecoder::class])
class MovieFramesUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app get() = compose.activity.application as ScaiApplication
    private val frames get() = app.graph.frames
    private var lang = "vi"

    /** The encoders of an ordinary phone: H.264 and H.265 up to 4K at 60 pictures per second. */
    @Before fun phone() {
        assumeTrue("no libraries for this computer", HostVideo.ready); encoders(CodecProfileLevel.HEVCMainTierLevel52)
    }
    private fun encoders(hevc: Int, reader: Boolean = false) {
        fun encoder(name: String, mime: String, profile: Int, level: Int, writes: Boolean = true) = MediaCodecInfoBuilder.newBuilder().setName(name).setIsEncoder(writes).setIsHardwareAccelerated(true).setCapabilities(
            MediaCodecInfoBuilder.CodecCapabilitiesBuilder.newBuilder().setIsEncoder(writes).setMediaFormat(MediaFormat().apply { setString(MediaFormat.KEY_MIME, mime) })
                .setProfileLevels(arrayOf(CodecProfileLevel().apply { this.profile = profile; this.level = level })).setColorFormats(intArrayOf(MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)).build()).build()
        ShadowMediaCodecList.reset(); ShadowMediaCodecList.addCodec(encoder("c2.phone.hevc.encoder", "video/hevc", CodecProfileLevel.HEVCProfileMain, hevc))
        ShadowMediaCodecList.addCodec(encoder("c2.phone.avc.encoder", "video/avc", CodecProfileLevel.AVCProfileHigh, CodecProfileLevel.AVCLevel52))
        if (reader) ShadowMediaCodecList.addCodec(encoder("c2.phone.avc.decoder", "video/avc", CodecProfileLevel.AVCProfileHigh, CodecProfileLevel.AVCLevel52, false)); forget()
    }
    @After fun away() { ShadowMediaCodecList.reset(); forget() }
    private fun forget() { (PhoneEncoders::class.java.getDeclaredField("known").apply { isAccessible = true }.get(PhoneEncoders) as MutableMap<*, *>).clear() }

    private fun s(text: String) = tr(lang, text)
    private fun settle(ms: Long = 400) { Thread.sleep(ms); compose.waitForIdle(); compose.mainClock.advanceTimeBy(700); compose.waitForIdle() }
    /** Numbers stay on one line with their unit, so there the space is one that does not break. */
    private fun shown(text: String) = listOf(text, text.replace(' ', '\u00A0')).any { compose.onAllNodes(hasText(it, substring = true)).fetchSemanticsNodes().isNotEmpty() }
    private fun has(description: String) = compose.onAllNodes(hasContentDescription(description)).fetchSemanticsNodes().isNotEmpty()
    /** Presses the control with this text; a number can stand on a button and in the summary below it. */
    private fun tap(text: String) {
        val buttons = compose.onAllNodes(hasText(text) and hasClickAction()); val it = if (buttons.fetchSemanticsNodes().isNotEmpty()) buttons.onLast() else compose.onAllNodes(hasText(text)).onLast()
        runCatching { it.performScrollTo() }; it.performClick(); settle()
    }
    private fun shot(name: String) { settle(); compose.runOnUiThread { ScreenPicture.save("build/screenshots/frames_ui_movie_$name.png") } }
    @Suppress("UNCHECKED_CAST") private fun saving(s: FrameSaving) { (frames.javaClass.getDeclaredField("_saving").apply { isAccessible = true }.get(frames) as MutableStateFlow<FrameSaving>).value = s; settle() }

    private fun open(vararg clips: Pair<String, String>, template: String = "device_below", language: String = "vi") {
        forgetFileProviderPaths(); lang = language
        val dir = MediaWriter.privateDir(app); dir.listFiles()?.forEach { it.delete() }; app.graph.settings.updateTransfer { it.copy(destination = StorageDestination.SCAI_PRIVATE) }; app.graph.settings.setLanguage(lang); settle()
        val files = clips.map { (clip, name) -> File(dir, name).also { f -> javaClass.getResourceAsStream("/video/$clip")!!.use { i -> f.outputStream().use(i::copyTo) } } }
        frames.open(files.map(Uri::fromFile), template); compose.waitUntil(40_000) { frames.draft.value != null }; settle(900)
    }
    private fun ready() = compose.waitUntil(60_000) { Thread.sleep(50); compose.waitForIdle(); has(s("Preview: %s").substringBefore("%s") + s("Camera below")) || compose.onAllNodes(hasContentDescription(s("Preview: %s").substringBefore("%s"), substring = true)).fetchSemanticsNodes().isNotEmpty() }

    @Test fun likeTheOriginal() {
        open("plain.mp4" to "C0001.MP4"); ready(); assertTrue(shown("Khung video")); assertTrue("a button to play", has("Phát")); shot("editor_vi")
        tap("Lưu"); compose.waitUntil(40_000) { Thread.sleep(50); compose.waitForIdle(); shown("Tính cả khung") }; shot("straight_vi")
        assertTrue(shown("Xuất thẳng")); assertTrue(shown("320 × 180")); assertTrue("numbers as in Vietnamese", shown("29,97 fps")); assertTrue(shown("H.264")); assertTrue("the sound stays", shown("Giữ nguyên, không nén lại"))
        assertTrue("why it is encoded once more", shown("mã hóa lại một lần")); assertFalse("no camera data in this file", shown("Giữ dữ liệu của máy ảnh"))
    }

    /** Seen in emulators: H.265 only for tiny pictures. The video keeps its size then, in H.264, and the dialog says why. */
    @Test fun compressedOnAPhoneThatHardlyWritesH265() {
        encoders(CodecProfileLevel.HEVCMainTierLevel1); open("plain.mp4" to "C0001.MP4"); ready(); tap("Lưu"); tap("Nén"); compose.waitUntil(40_000) { Thread.sleep(50); compose.waitForIdle(); shown("Tính cả khung") }
        assertTrue(shown("không ghi được H.265 ở độ phân giải này nên video được lưu bằng H.264")); assertTrue(shown("368 × 224")); assertFalse(shown("thu nhỏ"))
    }

    private fun press(description: String) { compose.onAllNodes(hasContentDescription(description)).onLast().performClick(); settle() }
    private fun players() = Thread.getAllStackTraces().keys.filterIsInstance<HandlerThread>().filter { it.isAlive && it.name.startsWith("ExoPlayer:Playback") }
    private fun playing(): HandlerThread {
        val before = players(); press("Phát"); compose.waitUntil(20_000) { Thread.sleep(50); compose.waitForIdle(); (players() - before).isNotEmpty() }
        assertTrue(has("Tạm dừng")); return (players() - before).single()
    }

    /** Seen on slow emulated phones: pausing said that the phone had no decoder for the video, only because the decoder needed more than half a second to stop. */
    @Test fun aSlowDecoderIsNotAMissingOne() {
        encoders(CodecProfileLevel.HEVCMainTierLevel52, reader = true); open("plain.mp4" to "C0001.MP4"); ready(); val busy = Handler(playing().looper)
        busy.post { Thread.sleep(300); ShadowSystemClock.advanceBy(Duration.ofMillis(700)); Thread.sleep(900) }
        press("Tạm dừng"); assertTrue(has("Phát")); assertFalse(shown("không phát được ở đây")); assertFalse(shown("bị dừng giữa chừng"))
    }

    @Test fun theSoundEndsWhenAnotherAppIsOpened() {
        encoders(CodecProfileLevel.HEVCMainTierLevel52, reader = true); open("plain.mp4" to "C0001.MP4"); ready(); val player = playing()
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED); player.join(5000); assertFalse("the player goes on in the background", player.isAlive)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED); settle(); assertTrue("it can go on", has("Phát"))
    }

    @Test fun compressed() {
        open("plain.mp4" to "C0001.MP4"); ready(); tap("Lưu"); tap("Nén"); compose.waitUntil(40_000) { Thread.sleep(50); compose.waitForIdle(); shown("Tính cả khung") }; shot("smaller_vi")
        assertFalse("no size above that of the video", shown("1080p")); assertTrue("the size without scrolling", shown("Dung lượng"))
        tap("23,98"); assertTrue(shown("23,98 fps")); tap("H.264"); assertTrue(shown("Mở được trên hầu hết thiết bị"))
        tap("23,98 fps"); assertTrue(shown("Tốc độ khung hình (fps)")); val number = compose.onAllNodes(hasSetTextAction()).onLast()
        number.performTextReplacement("60"); settle(); assertTrue(shown("Nhập một số từ 1 đến 29,97.")); number.performTextReplacement("12"); settle(); shot("fps_vi"); tap("Dùng"); assertTrue(shown("12 fps")); tap("23,98")
        compose.onAllNodes(hasText("Mbps", substring = true) and hasContentDescription("").not()).fetchSemanticsNodes()
        val chips = compose.onAllNodes(hasText("Mbps", substring = true)); chips[1].performScrollTo().performClick(); settle(); assertTrue(shown("Bitrate (Mbps)"))
        compose.onAllNodes(hasSetTextAction()).onLast().performTextReplacement("0"); settle(); assertTrue(shown("Nhập một số từ 0,1 đến 2000.")); compose.onAllNodes(hasSetTextAction()).onLast().performTextReplacement("6,5"); settle(); shot("bitrate_vi"); tap("Dùng")
        assertTrue(shown("6,5 Mbps")); shot("smaller_set_vi")
        assertTrue("more than the recording has", shown("chỉ làm tệp nặng thêm")); tap("Hủy"); assertEquals("nothing is kept that was not saved", MovieSettings.Mode.STRAIGHT, app.graph.settings.current.movie.mode)
    }

    @Test fun aRecordingThatPhonesCannotRead() {
        open("intra422.mov" to "C0002.MOV"); ready(); tap("Lưu"); compose.waitUntil(40_000) { Thread.sleep(50); compose.waitForIdle(); shown("Tính cả khung") }; shot("intra_vi")
        assertTrue(shown("H.264 4:2:2 10-bit All-Intra")); assertTrue(shown("4:2:0")); assertTrue(shown("8-bit")); assertTrue(shown("bộ giải mã riêng")); tap("Hủy"); compose.onAllNodes(hasContentDescription("Phát")).onLast().performClick(); settle(); assertTrue(shown("không phát được ở đây"))
    }

    @Test fun photosAndVideosTogether() {
        open("plain.mp4" to "C0001.MP4", "hevc422.mp4" to "C0002.MP4", language = "en"); ready(); tap("Save"); compose.waitUntil(40_000) { Thread.sleep(50); compose.waitForIdle(); shown("With the frame") }; shot("two_en")
        assertTrue(shown("Save all 2 files")); assertTrue(shown("Only this video")); assertTrue(shown("29.97 fps"))
    }

    /** "Shot on …": the place of the mark, the colour of its letters, and the way to a camera when the file names none. */
    @Test fun shotOn() {
        open("plain.mp4" to "C0001.MP4", template = "shot_classic"); compose.waitUntil(60_000) { Thread.sleep(50); compose.waitForIdle(); has(s("Preview: %s").substringBefore("%s") + s("Two lines")) }
        assertTrue("the file names no camera", shown("Tệp này không ghi tên máy ảnh.")); shot("shot_nameless_vi"); tap("Chọn máy ảnh"); assertTrue(shown("Máy ảnh")); shot("shot_device_vi")
        // The camera of an earlier file is one tap away.
        frames.seen(GearDatabase.body("ILME-FX3")); compose.waitUntil(30_000) { frames.memory.value.body == "ILME-FX3" }; tap("Khung"); shot("shot_known_vi"); assertTrue(shown("Máy khác")); tap("FX3"); assertEquals("ILME-FX3", frames.draft.value!!.photo.info?.model)
        frames.details(PhotoInfo(make = "SONY", model = "ILME-FX30")); settle(900); assertFalse(shown("Tệp này không ghi tên máy ảnh.")); tap("Vị trí"); shot("shot_place_vi")
        assertEquals("as designed at first", null, frames.draft.value!!.style.spot)
        compose.onAllNodes(hasContentDescription("Trên bên phải")).onLast().performClick(); settle(); assertEquals(Spot.TOP_RIGHT, frames.draft.value!!.style.spot); tap("Chữ đen"); assertEquals(Letters.BLACK, frames.draft.value!!.style.letters); shot("shot_moved_vi")
        tap("Theo thiết kế"); assertEquals(null, frames.draft.value!!.style.spot); assertEquals(Letters.AUTO, frames.draft.value!!.style.letters)
        tap("Lưu"); compose.waitUntil(40_000) { Thread.sleep(50); compose.waitForIdle(); shown("Tính cả khung") }; assertTrue("the video keeps its size", shown("320 × 176") || shown("320 × 180")); shot("shot_save_vi")
    }

    @Test fun aBrokenFile() {
        val dir = MediaWriter.privateDir(app).apply { mkdirs() }; open("plain.mp4" to "C0001.MP4"); ready()
        val bad = File(dir, "C0009.MP4").apply { writeBytes(ByteArray(5000) { it.toByte() }) }; frames.open(listOf(Uri.fromFile(bad)), null)
        compose.waitUntil(60_000) { Thread.sleep(50); compose.waitForIdle(); shown("SCAI không mở được video này.") }; assertTrue(shown("MXF")); shot("broken_vi")
    }

    @Test fun whileSavingAndAfterwards() {
        open("plain.mp4" to "C0001.MP4"); ready()
        saving(FrameSaving.Working(0, 1, .42f, 75)); assertTrue(shown("42%")); assertTrue(shown("còn khoảng 75 giây")); assertTrue(shown("lưu tiếp trong nền")); shot("saving_vi")
        saving(FrameSaving.Working(1, 3, .1f, 300)); assertTrue(shown("Đang lưu tệp 2/3")); assertTrue(shown("còn khoảng 5 phút")); shot("saving_many_vi")
        val uri = Uri.parse("content://media/1"); val one = MovieExporter.Saved(uri, "C0001_SCAI.mp4", "Movies/SCAI", 3840, 2560, 612_000_000, 98_400_000, 59.94, "video/hevc", false, true, setOf(MoviePlan.Note.CHROMA))
        saving(FrameSaving.Done(listOf(uri), "Movies/SCAI", false, emptyList(), 1, one)); assertTrue(shown("Đã lưu video")); assertTrue(shown("3840 × 2560")); assertTrue(shown("98 Mbps")); assertTrue(shown("Dữ liệu của máy ảnh")); shot("saved_vi")
        // The phone refused what had been announced: 10 bits of H.265, all intra, 98 Mbps.
        val plan = MoviePlan(Encoder("chip", "video/hevc", true, 200_000_000, 2, 2, false, false, true) { _, _ -> true }, Fit(1f, 3840, 2560, 0f, 0f, 0f), 1f, 98_000_000, 59.94, true, MoviePlan.Sound.SAME, false, true, 700_000_000, setOf(MoviePlan.Note.CHROMA), true)
        fun other(mime: String, mbps: Long) = MovieExporter.Saved(uri, "C0001_SCAI.mp4", "Movies/SCAI", 3840, 2560, 400_000_000, mbps * 1_000_000, 59.94, mime, false, false, setOf(MoviePlan.Note.CHROMA, MoviePlan.Note.BITS, MoviePlan.Note.INTRA), planned = plan)
        val codec = "không mã hóa được video bằng H.265 nên SCAI đã lưu bằng H.264"; val bits = "không lưu được màu 10-bit"; val intra = "Không phải All-Intra"; val rate = "chỉ dùng 60 trong 98 Mbps"
        assertFalse(listOf(codec, bits, intra, rate).any { shown(it) })
        saving(FrameSaving.Done(listOf(uri), "Movies/SCAI", false, emptyList(), 1, other("video/avc", 60))); listOf(codec, bits, intra, rate).forEach { assertTrue(it, shown(it)) }; assertFalse("known before", shown("4:2:2")); shot("saved_less_vi")
        saving(FrameSaving.Done(listOf(uri, uri), "Movies/SCAI", false, emptyList(), 2, films = listOf(other("video/hevc", 60), other("video/hevc", 97)))); assertTrue(shown(bits)); assertTrue(shown(intra)); assertFalse(shown(codec)); assertFalse(shown("Mbps")); shot("saved_many_less_vi")
        saving(FrameSaving.Done(emptyList(), "", false, listOf("C0001.MP4: " + MovieExporter.NO_ENCODER))); assertTrue(shown("Chưa lưu được tệp nào")); assertTrue(shown("C0001.MP4: Điện thoại này không mã hóa được video.")); shot("failed_vi")
    }
}
