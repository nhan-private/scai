package app.scai.core.analysis

import app.scai.settings.MonitorSettings
import java.util.concurrent.atomic.AtomicLong

/**
 * Results of analysing one frame. Arrays belong to one of the analyzer's three result slots and are
 * reused three frames later (no per-frame allocation): one slot is on screen, one is being written,
 * one is spare for a late draw.
 */
class ScopeData(
    val lumaHist: IntArray,
    val rHist: IntArray,
    val gHist: IntArray,
    val bHist: IntArray,
    val histMax: Int,
    /** ARGB image, [waveW] × 256 (row 0 = 100 %), or null when the waveform is off. */
    val waveform: IntArray?,
    val waveW: Int,
    /** ARGB image, 256 × 256 centred on (128,128), or null when the vectorscope is off. */
    val vectorscope: IntArray?,
    val meanLuma: Double,
    val clippedPercent: Double,
    val crushedPercent: Double,
    val evOffset: Double,
    /** Transfer curve the exposure reading assumed ("Rec.709", "S-Log3", "HLG"). */
    val exposureCurve: String = "Rec.709",
    val hasLumaHistogram: Boolean = true,
    val hasRgbHistogram: Boolean = true,
    /** Increments per analysed frame (UI uses it to refresh scope bitmaps). */
    val sequence: Long = 0,
    /** Hue distribution ([VectorscopeTool.HUE_BINS] bins), or null when the hue/saturation panel is off. */
    val hueHist: IntArray? = null,
    /** Saturation distribution ([VectorscopeTool.SAT_BINS] bins), or null when the panel is off. */
    val satHist: IntArray? = null,
    /** Samples behind the vectorscope / hue / saturation data. */
    val chromaSamples: Int = 0,
)

/**
 * Orchestrates the monitoring tools for one frame: computes the luma plane once (shared), then runs
 * only the tools that are switched on, each in its own module ([HistogramTool], [WaveformTool],
 * [VectorscopeTool], [ZebraTool], [PeakingTool], [FalseColorTool], [ExposureTool]).
 * Thread-confined: call [analyze] from one worker thread.
 */
class FrameAnalyzer(
    /**
     * Optional second thread for the per-pixel overlay pass. When set, luma and the overlay tools run
     * on two row bands at once (the calling thread does the top band). Each band writes only its own
     * rows; the luma plane is complete before any tool reads it (peaking reads neighbouring rows).
     */
    private val helper: java.util.concurrent.ExecutorService? = null,
    /** True while the screen still shows this result or is about to: its arrays are then not written again. */
    private val inUse: (ScopeData) -> Boolean = { false },
) {
    private var luma = IntArray(0)
    private var edgeMask = ByteArray(0)
    private val waveformTool = WaveformTool()
    private val vectorscopeTool = VectorscopeTool()
    private var frame = 0L

    private class Slot {
        val luma = IntArray(256); val r = IntArray(256); val g = IntArray(256); val b = IntArray(256)
        var wave = IntArray(0)
        val vec = IntArray(256 * 256)
        val hue = IntArray(VectorscopeTool.HUE_BINS); val sat = IntArray(VectorscopeTool.SAT_BINS)
        var result: ScopeData? = null
    }
    /** Used again and again, the one written longest ago first. Three do while the screen keeps up, a page that falls behind keeps more. */
    private val slots = ArrayList<Slot>(MOST_SLOTS)

    private fun nextSlot(): Slot {
        val again = if (slots.size < USUAL_SLOTS) null else slots.firstOrNull { s -> s.result?.let(inUse) != true }
        if (again != null) { slots.remove(again); slots.add(again); return again }
        allocations.incrementAndGet()
        return Slot().also { if (slots.size < MOST_SLOTS) slots.add(it) }
    }

    /**
     * Runs [block] over rows [0, h): on two bands in parallel when a helper thread is available and the
     * frame is large enough, otherwise in one call. Returns when both bands are done; a failure in the
     * helper band is rethrown here.
     */
    private inline fun inBands(h: Int, crossinline block: (y0: Int, y1: Int) -> Unit) {
        val ex = helper
        if (ex == null || h < MIN_PARALLEL_ROWS) { block(0, h); return }
        val mid = h / 2
        val other = ex.submit { block(mid, h) }
        try { block(0, mid) } finally {
            try { other.get() } catch (e: java.util.concurrent.ExecutionException) { throw e.cause ?: e }
        }
    }

    /** Large buffers allocated so far (frame-size or scope images); stays constant in steady state. */
    val allocations = AtomicLong()

    /**
     * @param px pixels to measure (camera signal or displayed image, see MonitorSettings.scopesSource)
     * @param overlay output ARGB overlay (zebra + peaking), same size as [px]; may be null
     * @param falseColorOut output false-colour image, same size as [px]; may be null
     * @param overlays run the per-pixel display effects (zebra, peaking, false colour)
     * @param scopes run the scopes and meters (histograms, waveform, vectorscope, exposure)
     * @return scope data, or null when no scope or meter is enabled (or [scopes] is false)
     */
    fun analyze(
        px: IntArray, w: Int, h: Int, s: MonitorSettings, overlay: IntArray?, falseColorOut: IntArray?,
        overlays: Boolean = true, scopes: Boolean = true,
    ): ScopeData? {
        val n = w * h
        frame++
        val needLuma = (scopes && (s.histogram || s.exposureMeter || s.waveform)) || (overlays && wantsOverlays(s))
        if (needLuma) {
            if (luma.size < n) { luma = IntArray(n); allocations.incrementAndGet() }
            val l = luma
            inBands(h) { y0, y1 -> LumaPlane.compute(px, y0 * w, y1 * w, l) }
        }
        val drawOverlay = overlays && overlay != null && wantsOverlayLayer(s)
        val drawFalse = overlays && s.falseColor && falseColorOut != null
        if (drawOverlay || drawFalse) {
            val l = luma
            val phase = ((frame / 2) % ZebraTool.period(w)).toInt()
            val fcTable = if (drawFalse) FalseColorTool.tableFor(ExposureTool.curveFor(s.scopesSource, s.profile)) else null
            val filtered = drawOverlay && s.peaking && s.peakingNoiseFilter
            if (filtered && edgeMask.size < n) { edgeMask = ByteArray(n); allocations.incrementAndGet() }
            val mask = edgeMask
            inBands(h) { y0, y1 ->
                if (drawOverlay) {
                    // Zebra writes every pixel of its rows; otherwise clear them. Clip warnings and peaking draw on top.
                    if (s.zebra) ZebraTool.render(l, w, h, s.zebraLevel, s.zebraLowLevel, phase, overlay!!, y0, y1)
                    else overlay!!.fill(0, y0 * w, y1 * w)
                    if (s.clipWarning) ClipWarningTool.render(l, w, h, s.highlightWarnLevel, s.shadowWarnLevel, overlay, y0, y1)
                    if (s.peaking) {
                        if (filtered) PeakingTool.mask(l, w, h, s.peakingSensitivity, mask, y0, y1)
                        else PeakingTool.render(l, w, h, s.peakingSensitivity, s.peakingColor, overlay, y0, y1)
                    }
                }
                if (drawFalse) FalseColorTool.render(l, y0 * w, y1 * w, falseColorOut!!, fcTable!!)
            }
            // The filter reads neighbouring rows of the mask, so it runs after the whole mask is ready.
            if (filtered) inBands(h) { y0, y1 -> PeakingTool.draw(mask, w, h, s.peakingColor, overlay!!, y0, y1) }
        }

        if (!scopes || !wantsScopes(s)) return null
        val slot = nextSlot()
        val lumaHist = s.histogram || s.exposureMeter
        if (lumaHist) HistogramTool.luma(luma, n, slot.luma)
        if (s.rgbHistogram) HistogramTool.rgb(px, n, slot.r, slot.g, slot.b)
        val waveW = minOf(w, WAVEFORM_MAX_WIDTH)
        val wave = if (s.waveform) {
            if (slot.wave.size != waveW * 256) { slot.wave = IntArray(waveW * 256); allocations.incrementAndGet() }
            waveformTool.render(px, luma, w, h, s.scopeMode, waveW, slot.wave); slot.wave
        } else null
        var chroma = 0
        if (s.vectorscope || s.hueSatPanel) chroma = vectorscopeTool.render(px, w, h, if (s.vectorscope) slot.vec else null, s.vectorscopeZoom)
        val vec = if (s.vectorscope) slot.vec else null
        if (s.hueSatPanel) vectorscopeTool.hueSaturation(slot.hue, slot.sat)
        val exposure = if (lumaHist) ExposureTool.measure(slot.luma, n, ExposureTool.curveFor(s.scopesSource, s.profile)) else null
        return ScopeData(
            slot.luma, slot.r, slot.g, slot.b, maxOf(slot.luma.max(), 1), wave, waveW, vec,
            exposure?.meanLuma ?: 0.0, exposure?.clippedPercent ?: 0.0, exposure?.crushedPercent ?: 0.0, exposure?.evOffset ?: 0.0,
            exposure?.curve ?: "Rec.709", hasLumaHistogram = lumaHist, hasRgbHistogram = s.rgbHistogram, sequence = frame,
            hueHist = if (s.hueSatPanel) slot.hue else null, satHist = if (s.hueSatPanel) slot.sat else null, chromaSamples = chroma,
        ).also { slot.result = it }
    }

    companion object {
        const val WAVEFORM_MAX_WIDTH = 360
        /** Below this height the hand-over to the helper costs more than it saves [EST]. */
        const val MIN_PARALLEL_ROWS = 96
        private const val USUAL_SLOTS = 3
        private const val MOST_SLOTS = 6

        /** True when any scope or meter is switched on. */
        fun wantsScopes(s: MonitorSettings) = s.histogram || s.rgbHistogram || s.waveform || s.vectorscope || s.exposureMeter || s.hueSatPanel

        /** True when any per-pixel display effect is switched on. */
        fun wantsOverlays(s: MonitorSettings) = s.zebra || s.peaking || s.falseColor || s.clipWarning

        /** Names of the pipeline tools switched on in [s] (for the diagnostics report). */
        fun activeTools(s: MonitorSettings): List<String> = buildList {
            if (s.zebra) add("zebra ${s.zebraLevel}%" + if (s.zebraLowLevel > 0) "/${s.zebraLowLevel}%" else "")
            if (s.peaking) add("peaking ${(s.peakingSensitivity * 100).toInt()}%" + if (s.peakingNoiseFilter) " (noise filter)" else "")
            if (s.falseColor) add("false colour")
            if (s.clipWarning) add("highlight ≥${s.highlightWarnLevel}% / shadow ≤${s.shadowWarnLevel}%")
            if (s.histogram) add("histogram")
            if (s.rgbHistogram) add("RGB histogram (${s.histogramChannels})")
            if (s.waveform) add("waveform ${s.scopeMode}")
            if (s.vectorscope) add("vectorscope" + if (s.vectorscopeZoom == 2) " 2×" else "")
            if (s.hueSatPanel) add("hue/saturation")
            if (s.exposureMeter) add("exposure meter")
            if (s.sharpen > 0f) add("sharpening ${(s.sharpen * 100).toInt()}%")
            if (s.profile != app.scai.settings.InputProfile.Rec709) add("${s.profile} view")
            if (s.lutFile != null && s.lutEnabled) add("LUT")
        }

        /** True when the transparent overlay layer (zebra, clip warnings, peaking) has something to draw. */
        fun wantsOverlayLayer(s: MonitorSettings) = s.zebra || s.peaking || s.clipWarning

        /** False-colour mapping of a luma value (see [FalseColorTool.bands]). */
        fun falseColor(l: Int): Int = FalseColorTool.color(l)

        /** Vectorscope target positions (75 % bars, BT.709) as (x, y) in 0..255 space. */
        fun vectorTargets(): List<Triple<String, Float, Float>> = VectorscopeTool.targets()
    }
}
