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
    private val displayPool = BitmapRing(4)
    private val smallPool = BitmapRing(4)
    private val overlayPool = BitmapRing(4)
    private val falsePool = BitmapRing(4)
    private var px = IntArray(0)
    private var overlayPx = IntArray(0)
    private var falsePx = IntArray(0)
    private var seq = 0L
    private var toneTable: IntArray? = null
    private var toneFor: InputProfile? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val argbInput = Channel<ArgbFrame>(Channel.CONFLATED)

    fun clear() { _frames.value = null }

    /** Collects JPEG live view until cancelled. */
    suspend fun runJpeg(source: Flow<LiveFrame>) {
        source.buffer(1).conflate().collect { f ->
            runCatching { processJpeg(f) }.onFailure { ScaiLog.d(TAG, "Frame dropped", it) }
        }
    }

    fun submitArgb(frame: ArgbFrame) { argbInput.trySend(frame) }

    fun startArgbWorker(scope: CoroutineScope) = scope.launch(Dispatchers.Default) {
        while (isActive) {
            val f = argbInput.receive()
            runCatching { processArgb(f) }.onFailure { ScaiLog.d(TAG, "UVC frame dropped", it) }
        }
    }

    private fun needsAnalysis(s: MonitorSettings, lut: Lut?) =
        s.tools != 0 || s.scopes != 0 || s.exposureMeter || (lut != null && s.lutEnabled) || s.profile != InputProfile.Rec709

    private fun processJpeg(f: LiveFrame) {
        val t0 = System.nanoTime()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(f.jpeg, f.offset, f.length, bounds)
        if (bounds.outWidth <= 0) return
        val target = displayPool.next(bounds.outWidth, bounds.outHeight)
        val opts = BitmapFactory.Options().apply {
            inMutable = true; inBitmap = target; inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val full = runCatching { BitmapFactory.decodeByteArray(f.jpeg, f.offset, f.length, opts) }.getOrNull()
            ?: BitmapFactory.decodeByteArray(f.jpeg, f.offset, f.length) ?: return
        val t1 = System.nanoTime()
        val s = settings.current.monitor
        val lut = lutProvider()
        if (!needsAnalysis(s, lut)) {
            _frames.value = MonitorFrame(full, null, null, null, full.width, full.height, ++seq, (t1 - t0) / 1e6f, 0f)
            return
        }
        val pw = minOf(settings.current.processingWidth, full.width)
        val ph = (full.height.toLong() * pw / full.width).toInt().coerceAtLeast(1)
        val small = smallPool.next(pw, ph)
        Canvas(small).drawBitmap(full, null, Rect(0, 0, pw, ph), paint)
        ensure(pw * ph)
        small.getPixels(px, 0, pw, 0, 0, pw, ph)
        val transformed = transform(px, pw * ph, s, lut)
        if (transformed) small.setPixels(px, 0, pw, 0, 0, pw, ph)
        finish(if (transformed) small else full, pw, ph, s, full.width, full.height, t0, t1)
    }

    private fun processArgb(f: ArgbFrame) {
        val t0 = System.nanoTime()
        val s = settings.current.monitor
        val lut = lutProvider()
        val n = f.width * f.height
        ensure(n)
        System.arraycopy(f.pixels, 0, px, 0, n)
        val transformed = transform(px, n, s, lut)
        // UVC: the TextureView shows the untouched picture; we only provide a display image when
        // the user asked for a transformed view (LUT / log conversion).
        val img = if (transformed) smallPool.next(f.width, f.height).also { it.setPixels(px, 0, f.width, 0, 0, f.width, f.height) } else null
        finish(img, f.width, f.height, s, f.sourceWidth, f.sourceHeight, t0, t0)
    }

    private fun transform(p: IntArray, n: Int, s: MonitorSettings, lut: Lut?): Boolean {
        if (lut != null && s.lutEnabled) { lut.apply(p, n, s.lutIntensity); return true }
        if (s.profile != InputProfile.Rec709) {
            if (toneFor != s.profile) { toneTable = ToneCurves.table(s.profile); toneFor = s.profile }
            toneTable?.let { ToneCurves.applyTable(p, n, it); return true }
        }
        return false
    }

    private fun finish(image: Bitmap?, w: Int, h: Int, s: MonitorSettings, srcW: Int, srcH: Int, t0: Long, t1: Long) {
        val wantOverlay = s.zebra || s.peaking
        val ov = if (wantOverlay) overlayPx else null
        val fc = if (s.falseColor) falsePx else null
        val scopes = analyzer.analyze(px, w, h, s, ov, fc)
        val overlayBmp = if (wantOverlay) overlayPool.next(w, h).also { it.setPixels(overlayPx, 0, w, 0, 0, w, h) } else null
        val falseBmp = if (fc != null) falsePool.next(w, h).also { it.setPixels(falsePx, 0, w, 0, 0, w, h) } else null
        val t2 = System.nanoTime()
        _frames.value = MonitorFrame(image, falseBmp, overlayBmp, scopes, srcW, srcH, ++seq, (t1 - t0) / 1e6f, (t2 - t1) / 1e6f)
    }

    private fun ensure(n: Int) {
        if (px.size < n) { px = IntArray(n); overlayPx = IntArray(n); falsePx = IntArray(n) }
    }

    /** Small ring of reusable bitmaps so the UI can draw one while the next is being written. */
    private class BitmapRing(private val size: Int) {
        private val ring = arrayOfNulls<Bitmap>(size)
        private var i = 0
        fun next(w: Int, h: Int): Bitmap {
            i = (i + 1) % size
            val b = ring[i]
            if (b != null && b.width == w && b.height == h) return b
            return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { ring[i] = it }
        }
    }

    companion object { private const val TAG = "MonitorPipeline" }
}
