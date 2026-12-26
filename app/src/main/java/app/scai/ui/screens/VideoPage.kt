package app.scai.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.ParcelFileDescriptor
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import app.scai.core.media.LocalMedia
import app.scai.core.media.LocalMediaRepository
import app.scai.core.media.M2tsDataSource
import app.scai.core.media.MediaFormat
import app.scai.ui.AppViewModel
import app.scai.ui.components.GlassIconButton
import app.scai.ui.components.GlassSlider
import app.scai.ui.components.Spinner
import app.scai.ui.glass.GlassKind
import app.scai.ui.glass.GlassSurface
import app.scai.ui.icons.Glyph
import app.scai.ui.t
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import kotlinx.coroutines.delay
import java.io.FileInputStream

/**
 * One video of the phone in the full-screen viewer. The picture is a layer of its own below the window, so 4K and HDR keep
 * their quality and drawing the controls never costs a frame. A tap shows or hides the buttons as on a photo; while the video
 * plays they leave by themselves, except for people who use a keyboard or a screen reader. [stay] keeps them, for example
 * while the file details are open.
 */
@Composable
internal fun VideoPage(vm: AppViewModel, m: LocalMedia, active: Boolean, chrome: Boolean, stay: Boolean, onChrome: (Boolean) -> Unit) {
    val context = LocalContext.current
    val video = remember(m.key) { Playback(context.applicationContext, m) }
    val poster by produceState<Bitmap?>(vm.graph.media.cachedThumb(m.key), m.key) { vm.graph.media.poster(m)?.let { value = it } }
    var dragging by remember { mutableStateOf(false) }
    val show by rememberUpdatedState(onChrome)
    val shown by rememberUpdatedState(chrome)
    val byTouch = LocalInputModeManager.current.inputMode == InputMode.Touch && context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled != true
    DisposableEffect(video) { onDispose { video.close() } }
    LaunchedEffect(active) { if (!active) video.open = false }
    LaunchedEffect(video.playing) {
        if (!video.playing && video.open) show(true)
        while (video.playing) { if (!dragging) video.look(); delay(200) }
    }
    LaunchedEffect(video.playing, chrome, dragging, stay) { if (video.playing && chrome && !dragging && !stay && byTouch) { delay(3000); show(false) } }

    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { show(!shown) } }, contentAlignment = Alignment.Center) {
        val problem = video.error
        if (problem != null) { Text(t(problem), style = ScaiType.body, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(32.dp)); return@Box }
        // The outline keeps the opening for the video layer as large as the video: on Android 10 and 11 it would clear the whole window.
        if (video.open && active) AndroidView({ SurfaceView(it).apply { clipToOutline = true; holder.addCallback(video) } }, Modifier.aspectRatio(video.ratio))
        if (!video.visible) poster?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
        if (video.waiting) Spinner(size = 34.dp)
        AnimatedVisibility(!video.waiting && (chrome || !video.playing), enter = fadeIn(Motion.fade()), exit = fadeOut(Motion.fade())) {
            GlassIconButton(if (video.playing) Glyph.Pause else Glyph.Play, t(if (video.playing) "Pause" else "Play"), video::toggle, size = 84.dp, onPicture = true)
        }
        AnimatedVisibility(chrome && video.open && video.duration > 0, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(start = 12.dp, end = 12.dp, bottom = 84.dp),
            enter = fadeIn(Motion.fade()), exit = fadeOut(Motion.fade())) {
            GlassSurface(Modifier.widthIn(max = 640.dp).fillMaxWidth(), radius = 24.dp, kind = GlassKind.Overlay, blur = false) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val at = LocalMediaRepository.formatDuration(video.position.toLong()); val all = LocalMediaRepository.formatDuration(video.duration.toLong())
                    Text(at, style = ScaiType.mono, color = ScaiColors.TextPrimary)
                    GlassSlider(video.position.toFloat(), { dragging = true; video.seek(it.toInt(), exact = false) }, Modifier.weight(1f), 0f..video.duration.toFloat(),
                        label = t("Position in the video"), valueText = "$at / $all") { video.seek(video.position, exact = true); dragging = false }
                    Text(all, style = ScaiType.mono, color = ScaiColors.TextSecondary)
                }
            }
        }
    }
}

/**
 * Android's player for one file, with the state that the buttons show. It holds a decoder of the phone, so it exists only from
 * the first tap on and only while the page is on the screen; the position is kept when the app was in the background.
 * AVCHD (.MTS/.M2TS, 192-byte packets) goes through Android's own MPEG-TS reader and [M2tsDataSource], without a copy.
 */
@Stable
internal class Playback(private val context: Context, private val m: LocalMedia) : SurfaceHolder.Callback {
    private val format = MediaFormat.of(m.name, m.mime)
    private val sound = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build()
    private val audio = context.getSystemService(AudioManager::class.java)
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(sound).setOnAudioFocusChangeListener { if (it < 0) pause() }.build()
    /** Headphones unplugged: the video pauses instead of going on through the loudspeaker. */
    private val headphonesOut = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = pause() }
    private var listening = false
    private var player: MediaPlayer? = null
    private var file: ParcelFileDescriptor? = null
    private var ready = false
    private var seeking = false
    private var wanted by mutableStateOf(false)

    // MXF (XAVC Intra of cinema cameras) has no reader in Android: say so instead of a system error.
    var error by mutableStateOf(if (format == MediaFormat.MXF) MXF_NOT_PLAYABLE else null); private set
    var open by mutableStateOf(false)
    var playing by mutableStateOf(false); private set
    /** A picture of the video itself is on the screen. */
    var visible by mutableStateOf(false); private set
    var position by mutableIntStateOf(0); private set
    var duration by mutableIntStateOf(m.durationMs.toInt()); private set
    var ratio by mutableFloatStateOf(if (m.width > 0 && m.height > 0) m.width.toFloat() / m.height else 16f / 9f); private set
    val waiting get() = open && wanted && !visible

    fun toggle() {
        if (playing) pause() else { wanted = true; open = true; if (ready) play() }
    }

    fun seek(ms: Int, exact: Boolean) {
        position = ms
        // While the finger moves, the next step waits for the last one, so that a slow file cannot fall behind.
        if (!ready || seeking && !exact) return
        seeking = true
        player?.seekTo(ms.toLong(), if (exact) MediaPlayer.SEEK_CLOSEST else MediaPlayer.SEEK_PREVIOUS_SYNC)
    }

    /** Reads the current position. */
    fun look() { if (ready && !seeking) player?.let { position = it.currentPosition.coerceIn(0, duration) } }

    private fun play() {
        if (!listening) { ContextCompat.registerReceiver(context, headphonesOut, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED); listening = true }
        audio?.requestAudioFocus(focus); player?.start(); playing = true
    }

    private fun pause() { look(); wanted = false; if (playing) player?.pause(); playing = false }

    override fun surfaceCreated(holder: SurfaceHolder) {
        val p = MediaPlayer(); player = p
        runCatching {
            p.setAudioAttributes(sound)
            if (format == MediaFormat.MTS) {
                val f = context.contentResolver.openFileDescriptor(m.uri, "r")!!.also { file = it }
                val source = runCatching { M2tsDataSource.open(FileInputStream(f.fileDescriptor).channel) }.getOrNull() ?: return fail("This is not a valid AVCHD file, so it cannot be played.")
                p.setDataSource(source)
            } else p.setDataSource(context, m.uri)
            p.setDisplay(holder); p.setScreenOnWhilePlaying(true)
            p.setOnVideoSizeChangedListener { _, w, h -> if (w > 0 && h > 0) ratio = w.toFloat() / h }
            p.setOnInfoListener { _, what, _ -> if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) visible = true; false }
            p.setOnSeekCompleteListener { seeking = false }
            p.setOnPreparedListener { ready = true; duration = it.duration.coerceAtLeast(0); if (position in 1 until duration) seek(position, exact = true); if (wanted) play() }
            p.setOnCompletionListener { playing = false; wanted = false; position = duration }
            p.setOnErrorListener { _, _, _ -> fail(VIDEO_NOT_PLAYABLE); true }
            p.prepareAsync()
        }.onFailure { fail(VIDEO_NOT_PLAYABLE) }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
    override fun surfaceDestroyed(holder: SurfaceHolder) = close()

    private fun fail(why: String) { close(); open = false; error = why }

    fun close() {
        look()
        if (position >= duration) position = 0
        ready = false; seeking = false; playing = false; wanted = false; visible = false
        runCatching { player?.release() }; player = null
        runCatching { file?.close() }; file = null
        audio?.abandonAudioFocusRequest(focus)
        if (listening) { context.unregisterReceiver(headphonesOut); listening = false }
    }
}

private const val VIDEO_NOT_PLAYABLE = "This phone cannot play the video because it lacks a decoder for it. The file is fine; you can still share or copy it."
private const val MXF_NOT_PLAYABLE = "Android cannot play MXF files. You can still share or copy the file."
