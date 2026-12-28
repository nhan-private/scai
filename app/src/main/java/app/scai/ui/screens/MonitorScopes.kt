package app.scai.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.scai.core.analysis.ExposureTool
import app.scai.core.analysis.FalseColorTool
import app.scai.core.analysis.FrameAnalyzer
import app.scai.core.analysis.ScopeData
import app.scai.core.analysis.WaveformGraticule
import app.scai.core.live.MonitorFrame
import app.scai.core.uvc.AudioLevels
import app.scai.settings.HistogramChannels
import app.scai.settings.InputProfile
import app.scai.settings.MonitorSettings
import app.scai.settings.ScopeMode
import app.scai.settings.ScopePosition
import app.scai.settings.WaveformScale
import app.scai.ui.AppViewModel
import app.scai.ui.decimal
import app.scai.ui.glass.GlassKind
import app.scai.ui.glass.GlassSurface
import app.scai.ui.t
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

/** Text inside a scope: small, so the signal keeps the space. */
private val ScopeText get() = ScaiType.caption.copy(fontSize = 10.5.sp, lineHeight = 13.sp)

/** Exposure against 18% grey for the info bar. */
@Composable
internal fun EvReadout(frameState: State<MonitorFrame?>) {
    // Recompose only when the shown value (0.1 EV steps) changes, not on every frame.
    val ev by remember { derivedStateOf { frameState.value?.scopes?.evOffset?.let { round(it * 10) / 10 } } }
    val e = ev ?: return
    Text(String.format(Locale.US, "%+.1f EV", e), style = ScaiType.mono, color = evColor(e))
}

@Composable
internal fun ScopesDock(frameState: State<MonitorFrame?>, m: MonitorSettings, vm: AppViewModel, scale: Float = 1f) {
    val audio by vm.graph.audio.levels.collectAsState()
    if (!(m.histogram || m.rgbHistogram || m.falseColor || m.waveform || m.vectorscope || m.hueSatPanel || m.exposureMeter || m.audioMeters)) return
    // Recompose when a new scope analysis arrives, not on every frame (frames reuse the newest scopes).
    val scopesState = remember { derivedStateOf { frameState.value?.scopes } }
    val scopes = scopesState.value
    val end = m.scopePosition == ScopePosition.BottomEnd || m.scopePosition == ScopePosition.TopEnd
    val top = m.scopePosition == ScopePosition.TopStart || m.scopePosition == ScopePosition.TopEnd
    val k = m.scopeSize.factor * scale
    // Only the panels take touches. The rest of the row is picture, where a tap sets the focus.
    Box(Modifier.fillMaxWidth(), contentAlignment = if (end) Alignment.CenterEnd else Alignment.CenterStart) {
        // The opacity goes into every stroke instead of a layer of its own: a layer ends at the row and cut the panels' shadows off in a hard edge.
        Row(Modifier.horizontalScroll(rememberScrollState()).graphicsLayer { alpha = m.scopeOpacity; compositingStrategy = CompositingStrategy.ModulateAlpha }, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = if (top) Alignment.Top else Alignment.Bottom) {
            if (m.histogram && scopes?.hasLumaHistogram == true) ScopePanel(t("Histogram"), scale = k) { Histogram(scopes, rgb = false) }
            if (m.rgbHistogram && scopes?.hasRgbHistogram == true) ScopePanel(t(histogramTitle(m.histogramChannels)), scale = k) { Histogram(scopes, rgb = true, channels = m.histogramChannels) }
            if (m.falseColor) ScopePanel(t("False Color"), width = 160) { FalseColorLegend(ExposureTool.curveFor(m.scopesSource, m.profile)) }
            if (m.waveform && scopes?.waveform != null) ScopePanel(t(waveformTitle(m.scopeMode)), scale = k) { Waveform(scopes, m.waveformScale) }
            if (m.vectorscope && scopes?.vectorscope != null) ScopePanel(t("Vectorscope") + if (m.vectorscopeZoom == 2) " 2×" else "", square = true, scale = k) { Vectorscope(scopes, m.vectorscopeZoom) }
            if (m.hueSatPanel && scopes?.hueHist != null) ScopePanel(t("Hue and saturation"), scale = k) { HueSaturation(scopes) }
            if (m.exposureMeter && scopes != null) ScopePanel(t("Exposure"), width = 142) { ExposureMeter(scopes) }
            if (m.audioMeters) ScopePanel(t("Audio"), width = 96) {
                if (audio.available) AudioMeter(audio) else Text(t(audio.message ?: "No USB audio input"), style = ScopeText, color = ScaiColors.TextSecondary)
            }
        }
    }
}

/** Dark panel around one scope. It does not blur the picture behind it: scopes update many times a second. */
@Composable
private fun ScopePanel(title: String, square: Boolean = false, width: Int = 178, scale: Float = 1f, content: @Composable () -> Unit) {
    GlassSurface(Modifier.width(((if (square) 154 else width) * scale).dp), radius = 18.dp, kind = GlassKind.Overlay, blur = false) {
        Column(Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = ScaiType.label, fontSize = 10.5.sp, lineHeight = 13.sp, color = ScaiColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.fillMaxWidth().height(((if (square) 134 else 96) * scale).dp)) { content() }
        }
    }
}

@Composable
internal fun Histogram(s: ScopeData, rgb: Boolean, channels: HistogramChannels = HistogramChannels.RGB) {
    val low = ScaiColors.Info
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        // Height = sqrt(count / max) so small populations stay visible. RGB channels share one scale
        // and add up (Plus blend): where R, G and B coincide the curve is white, as on a reference scope.
        fun curve(h: IntArray, c: Color, max: Float, blend: BlendMode = BlendMode.SrcOver) {
            val path = Path().apply {
                moveTo(0f, size.height)
                for (i in 0 until 256) lineTo(i / 255f * size.width, size.height - (sqrt(h[i] / max)) * size.height)
                lineTo(size.width, size.height); close()
            }
            drawPath(path, c, blendMode = blend)
        }
        fun peak(vararg hs: IntArray) = hs.maxOf { it.max() }.coerceAtLeast(1).toFloat()
        if (rgb) when (channels) {
            HistogramChannels.RGB -> {
                val m = peak(s.rHist, s.gHist, s.bHist)
                curve(s.rHist, Color(0xFFD03030), m, BlendMode.Plus); curve(s.gHist, Color(0xFF30D030), m, BlendMode.Plus); curve(s.bHist, Color(0xFF3030D0), m, BlendMode.Plus)
            }
            // One channel on its own scale (its own peak), so a weak channel is still readable.
            HistogramChannels.RED -> curve(s.rHist, Color(0xFFE04848), peak(s.rHist))
            HistogramChannels.GREEN -> curve(s.gHist, Color(0xFF48D060), peak(s.gHist))
            HistogramChannels.BLUE -> curve(s.bHist, Color(0xFF5A8CFF), peak(s.bHist))
        } else curve(s.lumaHist, Color.White.copy(alpha = 0.8f), peak(s.lumaHist))
        for (f in listOf(0.25f, 0.5f, 0.75f)) drawLine(Color.White.copy(alpha = 0.12f), Offset(size.width * f, 0f), Offset(size.width * f, size.height), 1f)
        if (s.clippedPercent > 0.5) drawRect(ScaiColors.Rec, Offset(size.width - 3.dp.toPx(), 0f), Size(3.dp.toPx(), size.height))
        if (s.crushedPercent > 0.5) drawRect(low, Offset.Zero, Size(3.dp.toPx(), size.height))
    }
}

@Composable
internal fun Waveform(s: ScopeData, scale: WaveformScale = WaveformScale.PERCENT) {
    val img = rememberScopeBitmap(s.waveform, s.waveW, 256, s.sequence)
    val measurer = rememberTextMeasurer()
    val labelStyle = ScaiType.caption.copy(color = Color.White.copy(alpha = 0.55f), fontSize = 8.sp, lineHeight = 9.5.sp)
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        // Graticule: the same five levels labelled in percent of full scale or in 8-bit codes (WaveformGraticule).
        for ((fraction, label) in WaveformGraticule.lines(scale)) {
            val y = size.height * (1f - fraction)
            drawLine(Color.White.copy(alpha = if (fraction == 0f || fraction == 1f) 0.3f else 0.12f), Offset(0f, y), Offset(size.width, y), 1f)
            // Label just above its line, kept inside the panel (the 0 line's label sits above the bottom edge).
            val layout = measurer.measure(label, labelStyle)
            val th = layout.size.height.toFloat()
            drawText(layout, topLeft = Offset(2f, (y - th).coerceIn(0f, (size.height - th).coerceAtLeast(0f))))
        }
        img?.let { drawImage(it, dstSize = IntSize(size.width.toInt(), size.height.toInt())) }
    }
}

/** Hue (10° bins, coloured by hue) and saturation (5 % bins of the vectorscope radius) distributions. */
@Composable
internal fun HueSaturation(s: ScopeData) {
    val hue = s.hueHist ?: return; val sat = s.satHist ?: return
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        val half = size.height / 2 - 4f
        val hMax = hue.max().coerceAtLeast(1).toFloat(); val sMax = sat.max().coerceAtLeast(1).toFloat()
        val bw = size.width / hue.size
        hue.forEachIndexed { i, n ->
            // Colour of the hue at this vectorscope angle (centre of the bin), shown at mid brightness.
            val a = Math.toRadians(i * 10.0 + 5.0)
            val cb = (cos(a) * 0.35).toFloat(); val cr = (sin(a) * 0.35).toFloat()
            val c = Color((0.6f + 1.5748f * cr).coerceIn(0f, 1f), (0.6f - 0.1873f * cb - 0.4681f * cr).coerceIn(0f, 1f), (0.6f + 1.8556f * cb).coerceIn(0f, 1f))
            val hgt = sqrt(n / hMax) * half
            drawRect(c, Offset(i * bw, half - hgt), Size(bw - 1f, hgt))
        }
        val sw = size.width / sat.size
        sat.forEachIndexed { i, n ->
            val hgt = sqrt(n / sMax) * half
            drawRect(Color.White.copy(alpha = 0.7f), Offset(i * sw, size.height - hgt), Size(sw - 1f, hgt))
        }
        drawLine(Color.White.copy(alpha = 0.15f), Offset(0f, half + 4f), Offset(size.width, half + 4f), 1f)
    }
}

private fun waveformTitle(m: ScopeMode) = when (m) {
    ScopeMode.LUMA -> "Waveform"; ScopeMode.RGB_OVERLAY -> "RGB Waveform"; ScopeMode.RGB_PARADE -> "RGB Parade"
    ScopeMode.RED -> "Red waveform"; ScopeMode.GREEN -> "Green waveform"; ScopeMode.BLUE -> "Blue waveform"
}

internal fun waveformModeLabel(m: ScopeMode) = when (m) {
    ScopeMode.LUMA -> "Luma"; ScopeMode.RGB_OVERLAY -> "RGB"; ScopeMode.RGB_PARADE -> "RGB Parade"
    ScopeMode.RED -> "Red"; ScopeMode.GREEN -> "Green"; ScopeMode.BLUE -> "Blue"
}

@Composable
internal fun Vectorscope(s: ScopeData, zoom: Int = 1) {
    val img = rememberScopeBitmap(s.vectorscope, 256, 256, s.sequence)
    val targets = remember { FrameAnalyzer.vectorTargets() }
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        val side = minOf(size.width, size.height)
        val o = Offset((size.width - side) / 2, (size.height - side) / 2)
        drawCircle(Color.White.copy(alpha = 0.18f), side / 2, o + Offset(side / 2, side / 2), style = Stroke(1f))
        drawLine(Color.White.copy(alpha = 0.1f), o + Offset(side / 2, 0f), o + Offset(side / 2, side), 1f)
        drawLine(Color.White.copy(alpha = 0.1f), o + Offset(0f, side / 2), o + Offset(side, side / 2), 1f)
        // Skin-tone line through a typical skin colour.
        val (sr, sg, sb) = Triple(224, 172, 138)
        val cb = (-29 * sr - 99 * sg + 128 * sb) shr 8; val cr = (128 * sr - 116 * sg - 12 * sb) shr 8
        val dir = Offset(cb.toFloat(), -cr.toFloat()).let { it / it.getDistance() }
        drawLine(Color(0x66FFC9A8), o + Offset(side / 2, side / 2), o + Offset(side / 2, side / 2) + dir * (side / 2), 1f)
        img?.let { drawImage(it, dstOffset = IntOffset(o.x.toInt(), o.y.toInt()), dstSize = IntSize(side.toInt(), side.toInt())) }
        // Targets move outwards with the zoom (same scale as the trace); ones beyond the edge are not drawn.
        for ((_, x, y) in targets) {
            val zx = 128f + (x - 128f) * zoom; val zy = 128f + (y - 128f) * zoom
            if (zx !in 0f..255f || zy !in 0f..255f) continue
            val p = o + Offset(zx / 255f * side, zy / 255f * side)
            drawRect(Color.White.copy(alpha = 0.55f), p - Offset(4f, 4f), Size(8f, 8f), style = Stroke(1f))
        }
    }
}

/** Reuses one Bitmap per scope (pixels replaced each frame) instead of allocating a new one per frame. */
@Composable
private fun rememberScopeBitmap(pixels: IntArray?, w: Int, h: Int, seq: Long): ImageBitmap? {
    val holder = remember { arrayOfNulls<Bitmap>(1) }
    return remember(seq, pixels, w, h) {
        if (pixels == null || pixels.size < w * h) return@remember null
        val b = holder[0]?.takeIf { it.width == w && it.height == h } ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { holder[0] = it }
        b.setPixels(pixels, 0, w, 0, 0, w, h)
        b.asImageBitmap()
    }
}

private fun histogramTitle(c: HistogramChannels) = when (c) {
    HistogramChannels.RGB -> "RGB Histogram"; HistogramChannels.RED -> "Red channel"
    HistogramChannels.GREEN -> "Green channel"; HistogramChannels.BLUE -> "Blue channel"
}

@Composable
internal fun FalseColorLegend(curve: InputProfile = InputProfile.Rec709) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        FalseColorTool.bandsFor(curve).asReversed().forEach { b ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(9.dp).background(Color(b.color), RoundedCornerShape(2.5.dp)))
                Text("${b.fromPercent}–${b.toPercent}% ${t(b.label)}", style = ScopeText, color = ScaiColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun evColor(ev: Double): Color = if (abs(ev) < 0.7) ScaiColors.Good else ScaiColors.Warn

@Composable
internal fun ExposureMeter(s: ScopeData) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Text(String.format(Locale.US, "%+.1f EV", s.evOffset), style = ScaiType.title, color = evColor(s.evOffset))
        Text(t("against 18%% grey (%s)", s.exposureCurve), style = ScopeText, color = ScaiColors.TextTertiary)
        Text("${t("Average")} ${(s.meanLuma / 2.55).toInt()} IRE", style = ScopeText, color = ScaiColors.TextSecondary)
        Text("${t("Clipped")} ${decimal(s.clippedPercent)}% · ${t("Crushed")} ${decimal(s.crushedPercent)}%", style = ScopeText, color = ScaiColors.TextSecondary)
    }
}

@Composable
private fun AudioMeter(a: AudioLevels) {
    // Why the meters are empty (no USB audio, no permission, device busy) is shown, never hidden.
    a.message?.let { msg ->
        if (!a.available) { Text(t(msg), style = ScopeText, color = ScaiColors.Warn); return }
    }
    val levels = listOf(ScaiColors.Rec, ScaiColors.Warn, ScaiColors.Good)
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        val bw = size.width / 2 - 6.dp.toPx()
        for (c in 0..1) {
            val x = c * (bw + 12.dp.toPx())
            drawRect(Color.White.copy(alpha = 0.08f), Offset(x, 0f), Size(bw, size.height))
            fun y(db: Float) = size.height * (1f - ((db + 60f) / 60f).coerceIn(0f, 1f))
            val top = y(a.peakDb[c])
            drawRect(Brush.verticalGradient(levels, 0f, size.height),
                Offset(x, top), Size(bw, size.height - top))
            drawLine(Color.White, Offset(x, y(a.holdDb[c])), Offset(x + bw, y(a.holdDb[c])), 2f)
        }
        for (db in listOf(-6f, -12f, -20f, -40f)) {
            val yy = size.height * (1f - (db + 60f) / 60f)
            drawLine(Color.White.copy(alpha = 0.2f), Offset(0f, yy), Offset(size.width, yy), 1f)
        }
    }
}
