package app.scai.ui

import android.app.Application
import android.content.Intent
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.view.SurfaceView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.test.core.app.ApplicationProvider
import app.scai.core.camera.MediaKind
import app.scai.core.media.LocalMedia
import app.scai.core.media.MediaLocation
import app.scai.ui.screens.Playback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource

/** The video player of the full-screen viewer, with Robolectric's stand-in for Android's MediaPlayer (no picture is decoded). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class VideoPageTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val uri: Uri = Uri.parse("content://media/external/video/media/7")
    private val holder get() = SurfaceView(app).holder
    private val players = mutableListOf<ShadowMediaPlayer>()

    private fun media(name: String = "C0001.MP4", mime: String = "video/mp4", at: Uri = uri) =
        LocalMedia(at, name, mime, 1000, 0, 1920, 1080, 6000, MediaKind.VIDEO, MediaLocation.GALLERY, "")

    private fun idle() = ShadowLooper.idleMainLooper()

    @Before fun setUp() {
        ShadowMediaPlayer.resetStaticState()
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(app, uri), ShadowMediaPlayer.MediaInfo(6000, 0))
        ShadowMediaPlayer.setCreateListener { _, shadow -> players += shadow }
    }

    private fun started(): Playback = Playback(app, media()).apply { toggle(); surfaceCreated(holder); idle() }

    @Test fun oneTapStartsAndTheNextOnePauses() {
        val video = Playback(app, media())
        assertFalse("no decoder is taken before the first tap", video.open)
        video.toggle(); assertTrue(video.open); assertTrue(video.waiting)
        video.surfaceCreated(holder); idle()
        assertTrue(video.playing); assertEquals(6000, video.duration)
        players.single().invokeInfoListener(MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START, 0)
        assertTrue(video.visible); assertFalse(video.waiting)
        video.toggle(); assertFalse(video.playing); assertEquals(ShadowMediaPlayer.State.PAUSED, players.single().state)
        video.toggle(); assertTrue(video.playing)
    }

    @Test fun thePositionIsKeptWhileTheAppIsInTheBackground() {
        val video = started()
        video.seek(2500, exact = true); idle()
        video.surfaceDestroyed(holder)
        assertEquals("the decoder is given back", ShadowMediaPlayer.State.END, players.single().state)
        assertFalse(video.playing); assertEquals(2500, video.position)
        video.surfaceCreated(holder); idle()
        assertFalse("it does not start by itself", video.playing)
        assertEquals(2500, players.last().currentPositionRaw)
    }

    @Test fun unpluggedHeadphonesPauseTheVideo() {
        val video = started()
        app.sendBroadcast(Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY)); idle()
        assertFalse(video.playing); assertEquals(ShadowMediaPlayer.State.PAUSED, players.single().state)
        video.toggle(); assertTrue(video.playing)
        video.surfaceDestroyed(holder)
        assertEquals("nothing listens any more", 0, shadowOf(app).registeredReceivers.count { it.intentFilter.hasAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY) })
    }

    @Test fun afterTheEndItStartsAgainFromTheBeginning() {
        val video = started()
        ShadowLooper.idleMainLooper(7, java.util.concurrent.TimeUnit.SECONDS)
        assertFalse(video.playing); assertEquals(6000, video.position)
        video.surfaceDestroyed(holder)
        assertEquals(0, video.position)
    }

    @Test fun aFileWithoutADecoderIsExplained() {
        val video = started()
        players.single().invokeErrorListener(MediaPlayer.MEDIA_ERROR_UNKNOWN, -1010)
        assertNotNull(video.error); assertFalse(video.open); assertFalse(video.playing)
        assertEquals(ShadowMediaPlayer.State.END, players.single().state)
    }

    @Test fun aFileThatCannotBeOpenedIsExplainedToo() {
        val video = Playback(app, media(at = Uri.parse("content://media/external/video/media/99")))
        ShadowMediaPlayer.addException(DataSource.toDataSource(app, Uri.parse("content://media/external/video/media/99")), java.io.IOException("gone"))
        video.toggle(); video.surfaceCreated(holder); idle()
        assertNotNull(video.error); assertFalse(video.open)
    }

    @Test fun mxfIsRefusedBeforeAnythingIsOpened() {
        val video = Playback(app, media("C0002.MXF", "application/mxf"))
        assertNotNull(video.error); assertTrue(players.isEmpty())
    }
}
