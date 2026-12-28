package app.scai.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.view.SurfaceView
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import app.scai.core.frames.FramePhoto
import app.scai.core.frames.FrameStyle
import app.scai.core.frames.MovieEffect
import app.scai.core.frames.MovieLoader
import app.scai.core.frames.MovieSheet
import app.scai.core.log.ScaiLog
import app.scai.core.media.LocalMediaRepository
import app.scai.core.video.MovieSource
import app.scai.ui.AppViewModel
import app.scai.ui.ToastKind
import app.scai.ui.components.GlassIconButton
import app.scai.ui.components.Spinner
import app.scai.ui.components.StatusPill
import app.scai.ui.icons.Glyph
import app.scai.ui.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Plays the video inside its frame, with sound and with the same drawing that makes the file. A change of the frame ends it; the button
 * goes on at the same moment. It holds a decoder of the phone, so it exists only while something is really playing.
 * [still] is the picture that stays until the first one of the video is there.
 */
@Composable
internal fun BoxScope.FramedVideo(vm: AppViewModel, photo: FramePhoto, style: FrameStyle, room: IntSize, still: Bitmap) {
    val frames = vm.graph.frames; val m = photo.movie ?: return
    var at by remember(photo) { mutableLongStateOf(0L) }
    var on by remember(photo, style, room) { mutableStateOf(false) }
    if (on) {
        val sheet by produceState<MovieSheet?>(null, photo, style, room) { value = withContext(Dispatchers.Default) { runCatching { frames.renderer.moving(photo, style, room.width, room.height) }.getOrNull() } }
        // While a slow phone still works on the last pictures, the player's clock runs on past the end.
        sheet?.let { s -> Playing(photo, s, still, at, { at = if (m.millis > 0) it.coerceAtMost(m.millis) else it }) { problem -> on = false; problem?.let { vm.toast(it, ToastKind.PROBLEM) } } } ?: Spinner(size = 28.dp, color = Color.White)
    }
    Row(Modifier.align(Alignment.BottomEnd).padding(4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatusPill(if (on) LocalMediaRepository.formatDuration(at) + " / " + LocalMediaRepository.formatDuration(m.millis) else LocalMediaRepository.formatDuration(m.millis), Color.White, onPicture = true)
        GlassIconButton(if (on) Glyph.Pause else Glyph.Play, if (on) t("Pause") else t("Play"), { if (m.soft) vm.toast(NOT_PLAYABLE, ToastKind.INFO) else on = !on }, size = 44.dp, onPicture = true)
    }
}

private const val NOT_PLAYABLE = "This phone has no decoder for this video, so it cannot be played here. Saving works."
private const val STOPPED = "The video stopped. Press Play to go on."

@Composable
private fun Playing(photo: FramePhoto, sheet: MovieSheet, still: Bitmap, from: Long, onTime: (Long) -> Unit, onEnd: (problem: String?) -> Unit) {
    val context = LocalContext.current.applicationContext
    val film = remember(photo, sheet) { Film(context, photo, sheet, from) { onEnd(it) } }
    DisposableEffect(film) { onDispose { film.close() } }
    // At once and not with the next drawing: behind another app or on a dark screen there is none, and the sound would go on.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { film.close(); onEnd(null) }
    LaunchedEffect(film) { while (true) { film.time()?.let(onTime); delay(200) } }
    // The outline keeps the opening for the video layer as large as the video: on Android 10 and 11 it would clear the whole window.
    AndroidView({ SurfaceView(it).apply { clipToOutline = true; film.show(this) } }, Modifier.aspectRatio(sheet.width.toFloat() / sheet.height).pointerInput(film) { detectTapGestures { onEnd(null) } })
    // Until its first picture the video layer is black, so the still picture stays in front of it.
    if (!film.visible) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Image(still.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit); Spinner(size = 28.dp, color = Color.White)
    }
}

/** Android's video library with the frame as an effect. */
@Stable
@OptIn(UnstableApi::class)
private class Film(context: Context, photo: FramePhoto, private val sheet: MovieSheet, from: Long, private val fail: (String) -> Unit) : Player.Listener {
    private val source = runCatching { MovieSource.open(context, Uri.parse(photo.key), photo.name) }.getOrNull()
    private var closed = false
    var visible by mutableStateOf(false); private set
    private val player: ExoPlayer? = source?.let { s ->
        ExoPlayer.Builder(context).build().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true); setHandleAudioBecomingNoisy(true)
            addListener(this@Film); setVideoEffects(listOf(MovieEffect(sheet))); repeatMode = Player.REPEAT_MODE_ONE
            setMediaSource(s.media().createMediaSource(s.item()), from); playWhenReady = true; prepare()
        }
    }
    init { if (player == null) fail(MovieLoader.UNREADABLE) }

    fun show(view: SurfaceView) { player?.setVideoSurfaceView(view) }
    fun time(): Long? = if (closed) null else player?.currentPosition
    override fun onRenderedFirstFrame() { visible = true }
    /** On a slow phone the decoder needs longer to stop than the player waits for it. The player calls that an error too, but by then the video has been closed on purpose. */
    override fun onPlayerError(error: PlaybackException) {
        ScaiLog.w("Video", "Playing with a frame: ${error.errorCodeName}${if (closed) " while closing" else ""}"); if (closed) return
        fail(when (error.errorCode) {
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED, PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED, PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES, PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED -> NOT_PLAYABLE
            in 2000..3999 -> MovieLoader.UNREADABLE
            else -> STOPPED
        })
    }
    fun close() { if (closed) return; closed = true; player?.release(); source?.close(); sheet.recycle() }
}
