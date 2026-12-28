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
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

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
    /**
     * The decoded camera picture before any LUT / log view, when [image] is a transformed copy (for the
     * before/after split view). Null when nothing was transformed or the source draws itself.
     */
    val original: Bitmap? = null,
    /** Phase 17: true when [image] went through a LUT or log/HLG view conversion. */
    val transformed: Boolean = false,
) {
    /**
     * The camera picture with no colour transform, or null when only a transformed copy exists
     * (USB Streaming / UVC with a LUT on). Used as the base for LUT previews so a LUT is never stacked
     * on an already converted picture.
     */
    fun untransformedPicture(): Bitmap? = original ?: image?.takeIf { !transformed }
}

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
    /** Frames replaced in the latest-frame mailbox before the decoder took them (newest wins). */
    val mailboxDrops: Long = 0,
    /** Scope/meter analyses completed on the analysis worker. */
    val scopeRuns: Long = 0,
    /** Frames whose scopes were skipped because the analysis worker was still busy. */
    val scopeSkips: Long = 0,
    /** Duration of the last scope analysis, ms. */
    val lastScopeMillis: Float = 0f,
)

/** Raw ARGB frame from a UVC / HDMI capture source, already at processing resolution. */
class ArgbFrame(val pixels: IntArray, val width: Int, val height: Int, val sourceWidth: Int, val sourceHeight: Int)

/**
 * Live view processing. JPEG frames (PTP / Remote API) are decoded into a small bitmap pool;
 * analysis runs on a down-scaled copy at the user's processing resolution.
 *
 * Hand-offs keep only the newest frame (design §4 rule 1): a one-slot mailbox sits between the
 * camera link and the decoder, and frames it replaces are released to their receive pool.
 *
 * Present before analyse (design §4 rule 2, Phase 06): the frame thread does only what must match
 * the picture — decode, LUT / log conversion, and the per-pixel effects (zebra, peaking, false
 * colour) — then publishes. Scopes and meters (histograms, waveform, vectorscope, exposure) run on a
 * separate worker on a copy of the pixels; while it is busy, new frames skip scopes. Each published
 * frame carries the newest finished scopes, so scopes may lag the picture by about one frame.
 */
class MonitorPipeline(
    private val settings: SettingsRepository,
    private val lutProvider: () -> Lut?,
) {
    private val _frames = MutableStateFlow<MonitorFrame?>(null)
    /** The newest picture. To draw it, use a [Viewer]: without one, its pixels may change while they are read. */
    val frames: StateFlow<MonitorFrame?> = _frames

    /** Guards which bitmaps and scopes may be written: those of the newest picture and everything the pages still show may not. */
    private val using = Any()
    private val viewers = ArrayList<Viewer>(2)

    /**
     * Overlay pass; confined to the frame thread, which may hand the bottom half of each frame to one
     * helper thread (phones have ≥ 4 cores; the thread is created on first use).
     */
    private val helper: java.util.concurrent.ExecutorService? =
        if (Runtime.getRuntime().availableProcessors() >= 4)
            java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "lv-overlay").apply { isDaemon = true } }
        else null
    private val analyzer = FrameAnalyzer(helper)
    /** Scope pass; confined to the scope worker. */
    private val scopeAnalyzer = FrameAnalyzer(inUse = { d -> synchronized(using) { d === latestScopes || d === nextScopes || shown { it.scopes === d } } })
    private val allocations = java.util.concurrent.atomic.AtomicLong()
    private val displayPool = BitmapPool()
    private val smallPool = BitmapPool()
    private val overlayPool = BitmapPool()
    private val falsePool = BitmapPool()
    private val sharpPool = BitmapPool()
    private var sharpIn = IntArray(0)
    private var sharpOut = IntArray(0)
    @Volatile private var lastSharpenMillis = 0f
    @Volatile private var lastLutMillis = 0f
    /** Duration of the last LUT pass, ms (0 = never ran). */
    val lutMillis: Float get() = lastLutMillis
    private val received = java.util.concurrent.atomic.AtomicLong()
    private val displayed = java.util.concurrent.atomic.AtomicLong()
    private val corrupt = java.util.concurrent.atomic.AtomicLong()
    private val mainThread = java.util.concurrent.atomic.AtomicLong()
    private val mailboxDrops = java.util.concurrent.atomic.AtomicLong()

    // Scope worker hand-off. The frame thread may write scopeIn/scopeW/scopeH/scopeSettings only after
    // winning scopeBusy (false → true); the worker reads them and clears scopeBusy when finished.
    private val scopeBusy = java.util.concurrent.atomic.AtomicBoolean(false)
    private val scopeSignal = Channel<Unit>(Channel.CONFLATED)
    private val scopeLoopLock = kotlinx.coroutines.sync.Mutex()
    private var scopeIn = IntArray(0)
    private var scopeW = 0
    private var scopeH = 0
    private var scopeSettings = MonitorSettings()
    @Volatile private var scopesWanted = false
    @Volatile private var latestScopes: ScopeData? = null
    /** The ones that go with the picture in the making. */
    private var nextScopes: ScopeData? = null
    private val scopeRuns = java.util.concurrent.atomic.AtomicLong()
    private val scopeSkips = java.util.concurrent.atomic.AtomicLong()
    @Volatile private var lastScopeMillis = 0f
    @Volatile private var lastDisplayedNanos = 0L
    @Volatile private var currentFocus: List<app.scai.core.camera.FocusFrame> = emptyList()
    @Volatile private var currentReceived = 0L

    fun counters() = PipelineCounters(received.get(), displayed.get(), corrupt.get(), lastDisplayedNanos, allocations.get(), mainThread.get(),
        mailboxDrops.get(), scopeRuns.get(), scopeSkips.get(), lastScopeMillis)
    private var px = IntArray(0)
    private var overlayPx = IntArray(0)
    private var falsePx = IntArray(0)
    private var seq = 0L
    private var toneTable: IntArray? = null
    private var toneFor: InputProfile? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val argbInput = Channel<ArgbFrame>(Channel.CONFLATED)

    /** Call it after the stream has been cancelled: then a picture that is still in the making is not shown any more either. */
    fun clear() { synchronized(using) { _frames.value = null } }

    /** Held while a picture is made. When one stream follows another, both may be at work for a moment, and they share the buffers. */
    private val work = Any()
    /** The stream whose picture is being made. */
    private var stream: Job? = null
    private inline fun make(of: Job, picture: () -> Unit) = synchronized(work) { if (of.isActive) { stream = of; picture() } }

    /** Clears the display and frees the bitmap pools (live view stopped). */
    fun release() {
        clear()
        synchronized(using) { latestScopes = null; nextScopes = null }
        listOf(displayPool, smallPool, overlayPool, falsePool, sharpPool).forEach { it.clear() }
    }

    /**
     * Collects JPEG live view until cancelled or until [source] fails (the failure is rethrown).
     * Frames are counted on arrival. The one-slot mailbox drops frames the decoder cannot keep up
     * with (always showing the newest), so latency never accumulates; every frame is released to its
     * receive pool exactly once, whether decoded or dropped.
     */
    suspend fun runJpeg(source: Flow<LiveFrame>) = coroutineScope {
        val mailbox = Channel<LiveFrame>(Channel.CONFLATED) { dropped -> dropped.release(); mailboxDrops.incrementAndGet() }
        val scopes = launch(Dispatchers.Default) { scopeLoop() }; val me = coroutineContext.job
        launch {
            // buffer(0): no hidden queue between the camera loop and the mailbox (flowOn would add one).
            try { source.buffer(0).collect { received.incrementAndGet(); mailbox.send(it) } } finally { mailbox.close() }
        }
        try {
            for (f in mailbox) {
                if (isMainThread()) mainThread.incrementAndGet()
                try {
                    runCatching { make(me) { processJpeg(f) } }.onFailure { corrupt.incrementAndGet(); ScaiLog.d(TAG, "Frame dropped", it) }
                } finally { f.release() }
            }
        } finally {
            mailbox.cancel()
            scopes.cancel()
        }
    }

    /** Runs scope analyses handed over by the frame thread until cancelled. One loop at a time. */
    private suspend fun scopeLoop() = scopeLoopLock.withLock {
        // A hand-over signalled to a previous (cancelled) loop must not be analysed now: the frame
        // thread may already be refilling the buffer. Drop it first, then accept new hand-overs.
        scopeSignal.tryReceive()
        scopeBusy.set(false)
        try {
            for (u in scopeSignal) {
                try {
                    val t0 = System.nanoTime()
                    val r = runCatching { scopeAnalyzer.analyze(scopeIn, scopeW, scopeH, scopeSettings, null, null, overlays = false, scopes = true) }
                        .onFailure { ScaiLog.d(TAG, "Scope analysis failed", it) }.getOrNull()
                    lastScopeMillis = (System.nanoTime() - t0) / 1e6f
                    scopeRuns.incrementAndGet()
                    latestScopes = if (scopesWanted) r else null
                } finally { scopeBusy.set(false) }
            }
        } finally { scopeBusy.set(false) }
    }

    /** Hands [p] to the scope worker if it is idle; otherwise this frame's scopes are skipped. */
    private fun offerScopes(p: IntArray, w: Int, h: Int, s: MonitorSettings) {
        if (!scopeBusy.compareAndSet(false, true)) { scopeSkips.incrementAndGet(); return }
        val n = w * h
        if (scopeIn.size < n) scopeIn = IntArray(n)
        System.arraycopy(p, 0, scopeIn, 0, n)
        scopeW = w; scopeH = h; scopeSettings = s
        scopeSignal.trySend(Unit)
    }

    private fun isMainThread(): Boolean = runCatching { android.os.Looper.getMainLooper()?.isCurrentThread == true }.getOrDefault(false)

    fun submitArgb(frame: ArgbFrame) { argbInput.trySend(frame) }

    fun startArgbWorker(scope: CoroutineScope) = scope.launch(Dispatchers.Default) {
        val scopes = launch { scopeLoop() }; val me = coroutineContext.job
        try {
            while (isActive) {
                val f = argbInput.receive()
                runCatching { make(me) { processArgb(f) } }.onFailure { ScaiLog.d(TAG, "UVC frame dropped", it) }
            }
        } finally { scopes.cancel() }
    }

    private fun needsAnalysis(s: MonitorSettings, lut: Lut?) =
        s.tools != 0 || s.scopes != 0 || s.rgbHistogram || s.exposureMeter || s.clipWarning || (lut != null && s.lutEnabled) || s.profile != InputProfile.Rec709

    /**
     * Display sharpening (Phase 09): a sharpened copy of [img] in a pooled bitmap, or [img] itself when
     * sharpening is off. Runs after the tools have read their pixels, so it never changes a measurement.
     *
     * [known] (Phase 14): an array that already holds exactly the pixels [img] shows (w × h, row stride w),
     * so they need not be read back from the bitmap. With [known] set, [img] itself may be unfilled: only
     * its size is used.
     */
    private fun sharpened(img: Bitmap?, s: MonitorSettings, known: IntArray? = null): Bitmap? {
        if (img == null || s.sharpen <= 0f) return img
        val t0 = System.nanoTime()
        val w = img.width; val h = img.height; val n = w * h
        if (sharpOut.size < n) sharpOut = IntArray(n)
        val dst = sharpOut
        val src = if (known != null && known.size >= n) known else {
            if (sharpIn.size < n) sharpIn = IntArray(n)
            sharpIn.also { img.getPixels(it, 0, w, 0, 0, w, h) }
        }
        val ex = helper
        if (ex != null && h >= FrameAnalyzer.MIN_PARALLEL_ROWS) {
            val mid = h / 2
            val other = ex.submit { app.scai.core.analysis.SharpenTool.apply(src, dst, w, h, s.sharpen, mid, h) }
            try { app.scai.core.analysis.SharpenTool.apply(src, dst, w, h, s.sharpen, 0, mid) } finally {
                try { other.get() } catch (e: java.util.concurrent.ExecutionException) { throw e.cause ?: e }
            }
        } else app.scai.core.analysis.SharpenTool.apply(src, dst, w, h, s.sharpen)
        val out = sharpPool.next(w, h)
        out.setPixels(dst, 0, w, 0, 0, w, h)
        lastSharpenMillis = (System.nanoTime() - t0) / 1e6f
        return out
    }

    /** Duration of the last display sharpening pass, ms (0 = never ran). */
    val sharpenMillis: Float get() = lastSharpenMillis

    private fun processJpeg(f: LiveFrame) {
        val t0 = System.nanoTime()
        currentFocus = f.focusFrames
        currentReceived = f.timestampNanos
        // Frame size from the SOF header (a few bytes), falling back to a bounds-only decode.
        val size = JpegInfo.dimensions(f.jpeg, f.offset, f.length) ?: run {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(f.jpeg, f.offset, f.length, bounds)
            bounds.outWidth to bounds.outHeight
        }
        if (size.first <= 0 || size.second <= 0) { corrupt.incrementAndGet(); return }
        val target = displayPool.next(size.first, size.second)
        val opts = BitmapFactory.Options().apply {
            inMutable = true; inBitmap = target; inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val full = runCatching { BitmapFactory.decodeByteArray(f.jpeg, f.offset, f.length, opts) }.getOrNull()
            ?: BitmapFactory.decodeByteArray(f.jpeg, f.offset, f.length) ?: run { corrupt.incrementAndGet(); return }
        val t1 = System.nanoTime()
        val s = settings.current.monitor
        val lut = lutProvider()
        scopesWanted = FrameAnalyzer.wantsScopes(s)
        if (!scopesWanted) latestScopes = null
        if (!needsAnalysis(s, lut)) {
            val shown = sharpened(full, s)
            // With only sharpening on, "analysis" time is the sharpening pass.
            publish(MonitorFrame(shown, null, null, null, full.width, full.height, ++seq, (t1 - t0) / 1e6f, (System.nanoTime() - t1) / 1e6f, currentFocus, currentReceived))
            return
        }
        val pw = processingWidthFor(full.width, settings.current.processingWidth)
        val ph = (full.height.toLong() * pw / full.width).toInt().coerceAtLeast(1)
        val small = smallPool.next(pw, ph)
        ensure(pw * ph)
        if (pw == full.width) {
            // Phase 09: the frame is already at (or within 10 % of) the processing width, so read its
            // pixels directly instead of drawing a scaled copy first (one full-frame pass saved).
            full.getPixels(px, 0, pw, 0, 0, pw, ph)
        } else {
            Canvas(small).drawBitmap(full, null, Rect(0, 0, pw, ph), paint)
            small.getPixels(px, 0, pw, 0, 0, pw, ph)
        }
        // Tools measure either the camera signal (before LUT / log curve) or the displayed image.
        val signalFirst = s.scopesSource == ScopesSource.Signal
        val early = if (signalFirst) analyse(pw, ph, s) else null
        val transformed = transform(px, pw * ph, s, lut)
        // Phase 14: px now holds exactly the pixels of the image to show when the frame was transformed
        // (into the processing-size image) or read at full width. Sharpening then reads px instead of
        // reading the bitmap back, and a transformed image that sharpening replaces is not filled at all.
        val shownPx = if (transformed || pw == full.width) px else null
        if (transformed && !(s.sharpen > 0f)) small.setPixels(px, 0, pw, 0, 0, pw, ph)
        finish(if (transformed) small else full, pw, ph, s, full.width, full.height, t0, t1, early, if (transformed) full else null, shownPx, transformed)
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
        scopesWanted = FrameAnalyzer.wantsScopes(s)
        if (!scopesWanted) latestScopes = null
        val early = if (s.scopesSource == ScopesSource.Signal) analyse(f.width, f.height, s) else null
        val transformed = transform(px, n, s, lut)
        // UVC: the TextureView shows the untouched picture; we only provide a display image when
        // the user asked for a transformed view (LUT / log conversion).
        // Phase 14: when sharpening follows, it reads px directly and the unsharpened image is never shown.
        val img = if (transformed) smallPool.next(f.width, f.height).also { if (!(s.sharpen > 0f)) it.setPixels(px, 0, f.width, 0, 0, f.width, f.height) } else null
        finish(img, f.width, f.height, s, f.sourceWidth, f.sourceHeight, t0, t0, early, shownPx = if (transformed) px else null, transformed = transformed)
    }

    private fun transform(p: IntArray, n: Int, s: MonitorSettings, lut: Lut?): Boolean {
        if (lut != null && s.lutEnabled) {
            // A LUT replaces the S-Log3 / HLG tone conversion (never both: no double transform).
            val t0 = System.nanoTime()
            val ex = helper
            if (ex != null && n >= LUT_PARALLEL_PIXELS) {
                lut.prepare(s.lutIntensity)
                val mid = n / 2
                val other = ex.submit { lut.apply(p, mid, n, s.lutIntensity) }
                try { lut.apply(p, 0, mid, s.lutIntensity) } finally {
                    try { other.get() } catch (e: java.util.concurrent.ExecutionException) { throw e.cause ?: e }
                }
            } else lut.apply(p, n, s.lutIntensity)
            lastLutMillis = (System.nanoTime() - t0) / 1e6f
            return true
        }
        if (s.profile != InputProfile.Rec709) {
            if (toneFor != s.profile) { toneTable = ToneCurves.table(s.profile); toneFor = s.profile }
            toneTable?.let { ToneCurves.applyTable(p, n, it); return true }
        }
        return false
    }

    private class Analysis(val scopes: ScopeData?, val overlay: Bitmap?, val falseColor: Bitmap?)

    /**
     * Renders the enabled per-pixel effects of the current [px] into pooled bitmaps (frame thread),
     * hands [px] to the scope worker, and returns the newest finished scopes.
     */
    private fun analyse(w: Int, h: Int, s: MonitorSettings): Analysis {
        val wantOverlay = FrameAnalyzer.wantsOverlayLayer(s)
        val ov = if (wantOverlay) overlayPx else null
        val fc = if (s.falseColor) falsePx else null
        if (FrameAnalyzer.wantsOverlays(s)) analyzer.analyze(px, w, h, s, ov, fc, overlays = true, scopes = false)
        if (scopesWanted) offerScopes(px, w, h, s)
        val overlayBmp = if (wantOverlay) overlayPool.next(w, h).also { it.setPixels(overlayPx, 0, w, 0, 0, w, h) } else null
        val falseBmp = if (fc != null) falsePool.next(w, h).also { it.setPixels(falsePx, 0, w, 0, 0, w, h) } else null
        val scopes = synchronized(using) { (if (scopesWanted) latestScopes else null).also { nextScopes = it } }
        return Analysis(scopes, overlayBmp, falseBmp)
    }

    private fun finish(image: Bitmap?, w: Int, h: Int, s: MonitorSettings, srcW: Int, srcH: Int, t0: Long, t1: Long, early: Analysis? = null,
                       original: Bitmap? = null, shownPx: IntArray? = null, transformed: Boolean = false) {
        val a = early ?: analyse(w, h, s)
        // shownPx is w × h; it matches the image only when the image has that size too.
        val shown = sharpened(image, s, shownPx?.takeIf { image != null && image.width == w && image.height == h })
        val t2 = System.nanoTime()
        publish(MonitorFrame(shown, a.falseColor, a.overlay, a.scopes, srcW, srcH, ++seq, (t1 - t0) / 1e6f, (t2 - t1) / 1e6f, currentFocus, currentReceived, original, transformed))
    }

    /** Large analysis buffers allocated so far (constant in steady state). */
    val analysisAllocations: Long get() = analyzer.allocations.get()
    /** The same for the scopes. */
    val scopeAllocations: Long get() = scopeAnalyzer.allocations.get()

    private fun publish(f: MonitorFrame) {
        synchronized(using) { if (stream?.isActive == false) return; _frames.value = f }
        displayed.incrementAndGet()
        lastDisplayedNanos = System.nanoTime()
    }

    private fun ensure(n: Int) {
        if (px.size < n) { px = IntArray(n); overlayPx = IntArray(n); falsePx = IntArray(n) }
    }

    /**
     * One page that draws the pictures. Android reads the pixels of a bitmap only when it draws the window, and on a busy phone
     * that comes much later than the page asked for the picture. Until then the bitmap must not be written again, or the screen
     * shows parts of two pictures. All calls come from the main thread.
     */
    inner class Viewer {
        /** Given to the page, which draws it the next time. */
        private var next: MonitorFrame? = null
        /** Part of the window since the page was last drawn. */
        private var shown: MonitorFrame? = null
        /** Replaced by [shown] in a drawing that may not be over yet. */
        private val leaving = ArrayList<MonitorFrame>(2)
        private var closed = false

        init { synchronized(using) { viewers.add(this) } }

        /** The newest picture. Never called while the window is drawn, so the pictures replaced in earlier drawings are free now. */
        fun take(): MonitorFrame? {
            val frame: MonitorFrame?
            synchronized(using) {
                frame = _frames.value
                leaving.clear()
                if (closed || frame === next) return frame
                next = frame
            }
            // Starts the copy to the graphics chip now, on Android's drawing thread, instead of in the middle of the drawing.
            frame?.run { image?.prepareToDraw(); overlay?.prepareToDraw(); falseColor?.prepareToDraw() }
            return frame
        }

        /** The page has just put [frame] into the window. */
        fun drew(frame: MonitorFrame?) = synchronized(using) {
            if (frame !== shown && !closed) { shown?.let(leaving::add); shown = frame }
        }

        /** The page is gone. */
        fun close() = synchronized(using) { closed = true; viewers.remove(this); next = null; shown = null; leaving.clear() }

        internal fun any(test: (MonitorFrame) -> Boolean) = next?.let(test) == true || shown?.let(test) == true || leaving.any(test)
    }

    /** True when the newest picture or one that a page still shows passes the [test]. */
    private fun shown(test: (MonitorFrame) -> Boolean) = _frames.value?.let(test) == true || viewers.any { it.any(test) }

    /**
     * The bitmaps of one stage, used again and again. Three do while the screen keeps up: one on the screen, one that comes next,
     * one being written. A page that falls behind keeps more of them, so there may be [MOST_BITMAPS]; if even those are all in use,
     * a picture gets a bitmap of its own.
     */
    private inner class BitmapPool {
        /** The one written longest ago comes first. */
        private val all = ArrayList<Bitmap>(MOST_BITMAPS)

        fun next(w: Int, h: Int): Bitmap = synchronized(using) {
            all.removeAll { (it.width != w || it.height != h) && !inUse(it) }
            val again = if (all.size < USUAL_BITMAPS) null else all.firstOrNull { it.width == w && it.height == h && !inUse(it) }
            if (again != null) { all.remove(again); all.add(again); return again }
            allocations.incrementAndGet()
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { if (all.size < MOST_BITMAPS) all.add(it) }
        }

        private fun inUse(b: Bitmap) = shown { it.image === b || it.original === b || it.overlay === b || it.falseColor === b }

        /** Drops references so the GC can reclaim the buffers (bitmaps may still be on screen, so no recycle()). */
        fun clear() { synchronized(using) { all.clear() } }
    }

    companion object {
        /**
         * Width the tools work at: the user's processing width, but never more than the frame, and the
         * frame's own width when it is at most 10 % wider (scaling 1024 → 960 cost more than the 7 %
         * extra pixels it saved, Phase 09 benchmark).
         */
        fun processingWidthFor(frameWidth: Int, processingWidth: Int): Int =
            if (frameWidth <= processingWidth * 11 / 10) frameWidth else processingWidth

        private const val TAG = "MonitorPipeline"
        /** Below this many pixels a LUT pass is not split over two threads. */
        private const val LUT_PARALLEL_PIXELS = 50_000
        private const val USUAL_BITMAPS = 3
        private const val MOST_BITMAPS = 5
    }
}
