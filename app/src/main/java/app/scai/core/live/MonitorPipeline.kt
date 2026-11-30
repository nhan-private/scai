package app.scai.core.live

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import app.scai.core.log.ScaiLog
import app.scai.core.analysis.FrameAnalyzer
import app.scai.core.analysis.Lut
import app.scai.core.analysis.ScopeData
import app.scai.core.analysis.ToneCurves
import app.scai.core.camera.LiveFrame
import app.scai.settings.InputProfile
import app.scai.settings.MonitorSettings
import app.scai.settings.SettingsRepository
import app.scai.settings.ScopesSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.onEach

/** One frame ready for display. [image] null = the source renders itself (UVC TextureView). */
class MonitorFrame(
    val image: Bitmap?,
    val falseColor: Bitmap?,
    val overlay: Bitmap?,
    val scopes: ScopeData?,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val sequence: Long,
    val decodeMillis: Float,
    val analysisMillis: Float,
    /** Focus/face frames the camera reported with this frame (normalised coordinates). */
    val focusFrames: List<app.scai.core.camera.FocusFrame> = emptyList(),
    /** System.nanoTime() when the frame arrived from the camera. */
    val receivedNanos: Long = 0,
)

/** Monotonic pipeline counters, sampled by the live view controller for health and statistics. */
data class PipelineCounters(
    /** Frames received from the camera link. */
    val received: Long,
    /** Frames decoded and published for display. */
    val displayed: Long,
    /** Frames that failed to decode. */
    val corrupt: Long,
    /** System.nanoTime() of the last published frame (0 = none yet). */
    val lastDisplayedNanos: Long,
    /** Bitmaps allocated so far (a bounded number means buffers are reused, not leaked). */
    val bitmapAllocations: Long,
    /** Frames processed on the Android main thread (must stay 0). */
    val mainThreadFrames: Long,
)

/** Raw ARGB frame from a UVC / HDMI capture source, already at processing resolution. */
class ArgbFrame(val pixels: IntArray, val width: Int, val height: Int, val sourceWidth: Int, val sourceHeight: Int)

/**
 * Live view processing. JPEG frames (PTP / Remote API) are decoded into a small bitmap pool;
 * analysis runs on a down-scaled copy at the user's processing resolution. Inputs are conflated,
 * so slow analysis never back-pressures the camera link or adds latency: stale frames are dropped.
 */
class MonitorPipeline(
    private val settings: SettingsRepository,
    private val lutProvider: () -> Lut?,
) {
    private val _frames = MutableStateFlow<MonitorFrame?>(null)
    val frames: StateFlow<MonitorFrame?> = _frames

    private val analyzer = FrameAnalyzer()
    private val allocations = java.util.concurrent.atomic.AtomicLong()
    // Three buffers per stage: one on screen, one being written, one spare for a late draw.
    private val displayPool = BitmapRing(RING, allocations)
    private val smallPool = BitmapRing(RING, allocations)
    private val overlayPool = BitmapRing(RING, allocations)
    private val falsePool = BitmapRing(RING, allocations)
    private val received = java.util.concurrent.atomic.AtomicLong()
    private val displayed = java.util.concurrent.atomic.AtomicLong()
    private val corrupt = java.util.concurrent.atomic.AtomicLong()
    private val mainThread = java.util.concurrent.atomic.AtomicLong()
    @Volatile private var lastDisplayedNanos = 0L
    @Volatile private var currentFocus: List<app.scai.core.camera.FocusFrame> = emptyList()
    @Volatile private var currentReceived = 0L

    fun counters() = PipelineCounters(received.get(), displayed.get(), corrupt.get(), lastDisplayedNanos, allocations.get(), mainThread.get())
    private var px = IntArray(0)
    private var overlayPx = IntArray(0)
    private var falsePx = IntArray(0)
    private var seq = 0L
    private var toneTable: IntArray? = null
    private var toneFor: InputProfile? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val argbInput = Channel<ArgbFrame>(Channel.CONFLATED)

    fun clear() { _frames.value = null }

    /** Clears the display and frees the bitmap pools (live view stopped). */
    fun release() {
        clear()
        listOf(displayPool, smallPool, overlayPool, falsePool).forEach { it.clear() }
    }

    /**
     * Collects JPEG live view until cancelled. Frames are counted on arrival; the conflated buffer
     * drops frames the decoder cannot keep up with (always showing the newest), so latency never
     * accumulates.
     */
    suspend fun runJpeg(source: Flow<LiveFrame>) {
        source.onEach { received.incrementAndGet() }.buffer(1).conflate().collect { f ->
            if (isMainThread()) mainThread.incrementAndGet()
            runCatching { processJpeg(f) }.onFailure { corrupt.incrementAndGet(); ScaiLog.d(TAG, "Frame dropped", it) }
        }
    }

    private fun isMainThread(): Boolean = runCatching { android.os.Looper.getMainLooper()?.isCurrentThread == true }.getOrDefault(false)

    fun submitArgb(frame: ArgbFrame) { argbInput.trySend(frame) }

    fun startArgbWorker(scope: CoroutineScope) = scope.launch(Dispatchers.Default) {
        while (isActive) {
            val f = argbInput.receive()
            runCatching { processArgb(f) }.onFailure { ScaiLog.d(TAG, "UVC frame dropped", it) }
        }
    }

    private fun needsAnalysis(s: MonitorSettings, lut: Lut?) =
        s.tools != 0 || s.scopes != 0 || s.rgbHistogram || s.exposureMeter || (lut != null && s.lutEnabled) || s.profile != InputProfile.Rec709

    private fun processJpeg(f: LiveFrame) {
        val t0 = System.nanoTime()
        currentFocus = f.focusFrames
        currentReceived = f.timestampNanos
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(f.jpeg, f.offset, f.length, bounds)
        if (bounds.outWidth <= 0) { corrupt.incrementAndGet(); return }
        val target = displayPool.next(bounds.outWidth, bounds.outHeight)
        val opts = BitmapFactory.Options().apply {
            inMutable = true; inBitmap = target; inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val full = runCatching { BitmapFactory.decodeByteArray(f.jpeg, f.offset, f.length, opts) }.getOrNull()
            ?: BitmapFactory.decodeByteArray(f.jpeg, f.offset, f.length) ?: run { corrupt.incrementAndGet(); return }
        val t1 = System.nanoTime()
        val s = settings.current.monitor
        val lut = lutProvider()
        if (!needsAnalysis(s, lut)) {
            publish(MonitorFrame(full, null, null, null, full.width, full.height, ++seq, (t1 - t0) / 1e6f, 0f, currentFocus, currentReceived))
            return
        }
        val pw = minOf(settings.current.processingWidth, full.width)
        val ph = (full.height.toLong() * pw / full.width).toInt().coerceAtLeast(1)
        val small = smallPool.next(pw, ph)
        Canvas(small).drawBitmap(full, null, Rect(0, 0, pw, ph), paint)
        ensure(pw * ph)
        small.getPixels(px, 0, pw, 0, 0, pw, ph)
        // Scopes measure either the camera signal (before LUT / log curve) or the displayed image.
        val signalFirst = s.scopesSource == ScopesSource.Signal
        val early = if (signalFirst) analyse(pw, ph, s) else null
        val transformed = transform(px, pw * ph, s, lut)
        if (transformed) small.setPixels(px, 0, pw, 0, 0, pw, ph)
        finish(if (transformed) small else full, pw, ph, s, full.width, full.height, t0, t1, early)
    }

    private fun processArgb(f: ArgbFrame) {
        received.incrementAndGet()
        currentFocus = emptyList()
        val t0 = System.nanoTime()
        currentReceived = t0
        val s = settings.current.monitor
        val lut = lutProvider()
        val n = f.width * f.height
        ensure(n)
        System.arraycopy(f.pixels, 0, px, 0, n)
        val early = if (s.scopesSource == ScopesSource.Signal) analyse(f.width, f.height, s) else null
        val transformed = transform(px, n, s, lut)
        // UVC: the TextureView shows the untouched picture; we only provide a display image when
        // the user asked for a transformed view (LUT / log conversion).
        val img = if (transformed) smallPool.next(f.width, f.height).also { it.setPixels(px, 0, f.width, 0, 0, f.width, f.height) } else null
        finish(img, f.width, f.height, s, f.sourceWidth, f.sourceHeight, t0, t0, early)
    }

    private fun transform(p: IntArray, n: Int, s: MonitorSettings, lut: Lut?): Boolean {
        if (lut != null && s.lutEnabled) { lut.apply(p, n, s.lutIntensity); return true }
        if (s.profile != InputProfile.Rec709) {
            if (toneFor != s.profile) { toneTable = ToneCurves.table(s.profile); toneFor = s.profile }
            toneTable?.let { ToneCurves.applyTable(p, n, it); return true }
        }
        return false
    }

    private class Analysis(val scopes: ScopeData?, val overlay: Bitmap?, val falseColor: Bitmap?)

    /** Runs the enabled tools on the current [px] and renders their overlays into pooled bitmaps. */
    private fun analyse(w: Int, h: Int, s: MonitorSettings): Analysis {
        val wantOverlay = s.zebra || s.peaking
        val ov = if (wantOverlay) overlayPx else null
        val fc = if (s.falseColor) falsePx else null
        val scopes = analyzer.analyze(px, w, h, s, ov, fc)
        val overlayBmp = if (wantOverlay) overlayPool.next(w, h).also { it.setPixels(overlayPx, 0, w, 0, 0, w, h) } else null
        val falseBmp = if (fc != null) falsePool.next(w, h).also { it.setPixels(falsePx, 0, w, 0, 0, w, h) } else null
        return Analysis(scopes, overlayBmp, falseBmp)
    }

    private fun finish(image: Bitmap?, w: Int, h: Int, s: MonitorSettings, srcW: Int, srcH: Int, t0: Long, t1: Long, early: Analysis? = null) {
        val a = early ?: analyse(w, h, s)
        val t2 = System.nanoTime()
        publish(MonitorFrame(image, a.falseColor, a.overlay, a.scopes, srcW, srcH, ++seq, (t1 - t0) / 1e6f, (t2 - t1) / 1e6f, currentFocus, currentReceived))
    }

    /** Large analysis buffers allocated so far (constant in steady state). */
    val analysisAllocations: Long get() = analyzer.allocations.get()

    private fun publish(f: MonitorFrame) {
        _frames.value = f
        displayed.incrementAndGet()
        lastDisplayedNanos = System.nanoTime()
    }

    private fun ensure(n: Int) {
        if (px.size < n) { px = IntArray(n); overlayPx = IntArray(n); falsePx = IntArray(n) }
    }

    /** Small ring of reusable bitmaps so the UI can draw one while the next is being written. */
    private class BitmapRing(private val size: Int, private val allocations: java.util.concurrent.atomic.AtomicLong) {
        private val ring = arrayOfNulls<Bitmap>(size)
        private var i = 0
        @Synchronized fun next(w: Int, h: Int): Bitmap {
            i = (i + 1) % size
            val b = ring[i]
            if (b != null && b.width == w && b.height == h) return b
            allocations.incrementAndGet()
            return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { ring[i] = it }
        }
        /** Drops references so the GC can reclaim the buffers (bitmaps may still be on screen, so no recycle()). */
        @Synchronized fun clear() { ring.fill(null) }
    }

    companion object {
        private const val TAG = "MonitorPipeline"
        private const val RING = 3
    }
}
