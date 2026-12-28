package app.scai.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.scai.core.live.Box as FrameBox
import app.scai.core.live.LiveViewGeometry
import app.scai.core.live.MonitorFrame
import app.scai.core.live.MonitorPipeline
import app.scai.core.live.PreviewFit
import app.scai.core.live.ViewTransform
import app.scai.ui.AppViewModel
import app.scai.ui.t

/**
 * The newest live picture for one page. Reading [value] is enough for everything except drawing the picture itself: the drawing
 * calls [draw], and the picture then keeps its pixels until this page has drawn a newer one.
 */
@Stable
class LivePicture(private val viewer: MonitorPipeline.Viewer) : State<MonitorFrame?>, RememberObserver {
    private val newest = mutableStateOf(viewer.take())
    override val value get() = newest.value

    fun draw(): MonitorFrame? = value.also(viewer::drew)
    internal fun next() { newest.value = viewer.take() }

    override fun onRemembered() {}
    override fun onForgotten() = viewer.close()
    override fun onAbandoned() = viewer.close()
}

@Composable
fun rememberLivePicture(vm: AppViewModel): LivePicture {
    val picture = remember(vm) { LivePicture(vm.liveViewer()) }
    LaunchedEffect(picture) { vm.frames.collect { picture.next() } }
    return picture
}

/** Where a frame sits in a small preview: whole, centred, never stretched. */
private fun MonitorFrame.placeIn(w: Float, h: Float): FrameBox =
    LiveViewGeometry.imageRect(w, h, LiveViewGeometry.displayAspect(sourceWidth, sourceHeight, 1f, 0), PreviewFit.FIT)

/**
 * Small live picture for the Capture and Control pages. Frames are read while drawing, so a new frame only redraws
 * this canvas. [onFocus] (null when the camera has no touch AF) receives the touched point in picture coordinates;
 * touches on the black bars beside the picture do nothing.
 */
@Composable
fun CameraPicture(vm: AppViewModel, modifier: Modifier = Modifier, onFocus: ((Float, Float) -> Unit)? = null, empty: @Composable BoxScope.() -> Unit = {}) {
    val frame = rememberLivePicture(vm)
    val hasPicture by remember { derivedStateOf { frame.value?.image != null } }
    val focus by rememberUpdatedState(onFocus)
    val name = t("Live view")
    Box(
        modifier.background(Color.Black).semantics { contentDescription = name }.then(if (onFocus == null) Modifier else Modifier.pointerInput(Unit) {
            detectTapGestures { p ->
                val f = frame.value ?: return@detectTapGestures
                val w = size.width.toFloat(); val h = size.height.toFloat()
                LiveViewGeometry.viewToFrame(p.x, p.y, f.placeIn(w, h), ViewTransform(), w, h)?.let { (u, v) -> focus?.invoke(u, v) }
            }
        }),
    ) {
        // A layer of its own: a new picture leaves the card around it as it is.
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            val f = frame.draw() ?: return@Canvas
            val picture = f.image ?: return@Canvas
            val at = f.placeIn(size.width, size.height)
            drawImage(picture.asImageBitmap(), IntOffset.Zero, IntSize(picture.width, picture.height), IntOffset(at.left.toInt(), at.top.toInt()), IntSize(at.width.toInt(), at.height.toInt()), filterQuality = FilterQuality.Low)
        }
        if (!hasPicture) empty()
    }
}
