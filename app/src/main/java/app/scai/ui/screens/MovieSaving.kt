package app.scai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.scai.core.frames.FramePhoto
import app.scai.core.frames.Movie
import app.scai.core.frames.MovieExporter
import app.scai.core.frames.MovieLoader
import app.scai.core.frames.MoviePlan
import app.scai.core.media.LocalMediaRepository
import app.scai.core.video.MovieSettings
import app.scai.core.video.Pace
import app.scai.domain.FrameDraft
import app.scai.domain.FrameSaving
import app.scai.ui.AppViewModel
import app.scai.ui.I18n
import app.scai.ui.LocalLanguage
import app.scai.ui.components.ButtonKind
import app.scai.ui.components.DialogTitle
import app.scai.ui.components.GlassButton
import app.scai.ui.components.GlassChip
import app.scai.ui.components.GlassDialog
import app.scai.ui.components.GlassSegmented
import app.scai.ui.components.GlassSlider
import app.scai.ui.components.GlassTextField
import app.scai.ui.components.Hairline
import app.scai.ui.components.LiquidProgress
import app.scai.ui.components.LiquidSwitch
import app.scai.ui.icons.Glyph
import app.scai.ui.icons.ScaiIcon
import app.scai.ui.t
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.roundToInt

/** Numbers of a video in words, the same ones everywhere and in the way of the language of the page. */
internal class MovieWords(private val locale: Locale) {
    private fun number(v: Double, digits: Int): String = "%.${digits}f".format(locale, v).let { if (digits > 0) it.trimEnd('0').trimEnd(',', '.') else it }
    fun fps(v: Double): String = number(v, if (abs(v - v.roundToInt()) < .005) 0 else 2)
    fun mbps(bits: Long): String = (bits / 1e6).let { number(it, if (it < 20) 1 else 0) }
    fun decimal(v: Double): String = number(v, 1)
    fun size(bytes: Long): String = LocalMediaRepository.formatBytes(bytes, locale)
    /** Facts side by side, each on one line with its unit. */
    fun facts(vararg parts: String): String = parts.joinToString(" · ") { if (it.length > 14) it else it.replace(' ', '\u00A0') }
    fun time(millis: Long): String = LocalMediaRepository.formatDuration(millis)
    fun codec(mime: String): String = when (mime) { "video/avc" -> "H.264"; "video/hevc" -> "H.265"; MovieLoader.PRORES -> "ProRes"; "video/x-vnd.on2.vp9" -> "VP9"; "video/av01" -> "AV1"; else -> mime.substringAfter('/').uppercase() }
    fun codec(mime: String, tenBit: Boolean, intra: Boolean): String = codec(mime) + (if (tenBit) " 10-bit" else "") + if (intra) " All-Intra" else ""
    /** For example "H.264 4:2:2 10-bit All-Intra". */
    fun kind(m: Movie): String = listOfNotNull(codec(m.mime), when (m.chroma) { 2 -> "4:2:2"; 3 -> "4:4:4"; else -> null }, if (m.tenBit) "10-bit" else null, if (m.pq) "HDR (PQ)" else if (m.hdr) "HDR (HLG)" else null, if (m.intra && m.mime != MovieLoader.PRORES) "All-Intra" else null).joinToString(" ")
}

internal val words: MovieWords @Composable @ReadOnlyComposable get() = MovieWords(I18n.locale(LocalLanguage.current))

/** How the video is saved: as close to the recording as this phone can, or smaller. Shows beforehand what comes out of it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MovieSaveDialog(vm: AppViewModel, draft: FrameDraft, photo: FramePhoto, onDismiss: () -> Unit) {
    val frames = vm.graph.frames; val m = photo.movie ?: return
    var s by remember { mutableStateOf(vm.graph.settings.current.movie) }
    var typing by remember { mutableStateOf<Typing?>(null) }
    val plan by produceState<Result<MoviePlan?>?>(null, photo, draft.style, s) { value = runCatching { frames.plan(photo, draft.style, s) } }
    val p = plan?.getOrNull(); val small = s.mode == MovieSettings.Mode.SMALLER; val many = draft.photos.size > 1
    fun save(all: Boolean) { onDismiss(); vm.graph.settings.setMovie(s); frames.save(all, s) }
    GlassDialog(onDismiss, maxWidth = 440.dp, gap = 12.dp, footer = {
        if (p != null) Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val less = if (small && m.bytes > 0) ((1 - p.bytes.toDouble() / m.bytes) * 100).roundToInt() else 0
            Text(t("File size"), style = ScaiType.headline, color = ScaiColors.TextPrimary)
            Text(if (less >= 5) t("about %1\$s · %2\$d%% smaller", words.size(p.bytes), less) else t("about %s", words.size(p.bytes)), style = ScaiType.headline, color = ScaiColors.TextPrimary, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        }
        if (many) GlassButton(t("Save all %d files", draft.photos.size), { save(true) }, Modifier.fillMaxWidth(), icon = Glyph.SelectAll, enabled = p != null)
        GlassButton(if (many) t("Only this video") else t("Save"), { save(false) }, Modifier.fillMaxWidth(), icon = Glyph.Download, kind = ButtonKind.Primary, enabled = p != null)
        GlassButton(t("Cancel"), onDismiss, Modifier.fillMaxWidth(), kind = ButtonKind.Plain)
    }) {
        DialogTitle(t("Save the video"))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(photo.name, style = ScaiType.headline, color = ScaiColors.TextPrimary)
            Text(words.facts("${photo.width} × ${photo.height}", words.kind(m), t("%s fps", words.fps(m.fps)), t("%s Mbps", words.mbps(m.bitrate)), words.time(m.millis), words.size(m.bytes)), style = ScaiType.caption, color = ScaiColors.TextSecondary)
        }
        GlassSegmented(listOf(t("Straight"), t("Compress")), if (small) 1 else 0, { s = s.copy(mode = if (it == 1) MovieSettings.Mode.SMALLER else MovieSettings.Mode.STRAIGHT) })
        Text(if (small) t("A smaller file with the bitrate and the frame rate that you choose.") else t("Follows the resolution, the bitrate and the frame rate of the original."), style = ScaiType.caption, color = ScaiColors.TextSecondary)
        if (small) Smaller(m, s, p, { s = it }) { typing = it }
        if (p != null) Outcome(photo, m, p)
        else if (plan != null) Text(t(MovieExporter.NO_ENCODER), style = ScaiType.body, color = ScaiColors.Warn)
        if (m.camera) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(t("Keep the camera data"), style = ScaiType.headline, color = ScaiColors.TextPrimary)
                Text(t("ISO, shutter speed, aperture and white balance of every picture, as the camera recorded them. The place is left out."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
            }
            LiquidSwitch(s.cameraData, { on -> s = s.copy(cameraData = on) })
        }
        if (p != null) Notes(photo, m, p, small)
    }
    when (typing) {
        Typing.BITRATE -> NumberDialog(t("Bitrate in Mbps"), words.mbps((p?.bitrate ?: 0).toLong()), "20", .1, 2000.0, "2000", t("The original has %s Mbps.", words.mbps(m.bitrate)), { typing = null }) { typing = null; s = s.copy(mbps = it) }
        Typing.FPS -> Pace.most(m.fps).let { top ->
            NumberDialog(t("Frame rate (fps)"), words.fps(p?.fps ?: m.fps), "24", 1.0, top.toDouble(), words.fps(m.fps), t("The original has %s fps. More would only show pictures twice.", words.fps(m.fps)), { typing = null }) { v ->
                typing = null; s = s.copy(fps = v.roundToInt().takeIf { it < top })
            }
        }
        null -> {}
    }
}

private enum class Typing { BITRATE, FPS }

/** Slider position for a bitrate and back: every step of the hand changes the number by the same share. */
private const val LEAST = .5
private fun toSlider(mbps: Double, most: Double) = (ln(mbps.coerceIn(LEAST, most) / LEAST) / ln(most / LEAST)).toFloat()
private fun fromSlider(x: Float, most: Double): Double = (LEAST * exp(x * ln(most / LEAST))).let { v -> if (v < 10) (v * 2).roundToInt() / 2.0 else if (v < 100) v.roundToInt().toDouble() else (v / 5).roundToInt() * 5.0 }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Smaller(m: Movie, s: MovieSettings, p: MoviePlan?, onChange: (MovieSettings) -> Unit, onType: (Typing) -> Unit) {
    val now = s.mbps ?: ((p?.bitrate ?: 0) / 1e6); val most = maxOf(m.bitrate / 1e6, now, 2.0)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Bitrate"), style = ScaiType.headline, color = ScaiColors.TextPrimary, modifier = Modifier.weight(1f))
            GlassChip(t("Suggested"), s.mbps == null, { onChange(s.copy(mbps = null)) })
            GlassChip(t("%s Mbps", words.mbps((now * 1e6).toLong())), s.mbps != null, { onType(Typing.BITRATE) }, icon = Glyph.Edit)
        }
        GlassSlider(toSlider(now, most), { onChange(s.copy(mbps = fromSlider(it, most))) }, range = 0f..1f, label = t("Bitrate"), valueText = t("%s Mbps", words.mbps((now * 1e6).toLong())))
    }
    val top = Pace.most(m.fps)
    if (top > 1) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val fps = s.fps?.coerceAtMost(top) ?: top; val shown = words.fps(Pace.of(m.fps, if (fps == top) null else fps))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Frame rate"), style = ScaiType.headline, color = ScaiColors.TextPrimary, modifier = Modifier.weight(1f))
            GlassChip(t("%s fps", shown), s.fps != null, { onType(Typing.FPS) }, icon = Glyph.Edit)
        }
        GlassSlider(fps.toFloat(), { v -> onChange(s.copy(fps = v.roundToInt().takeIf { it < top })) }, range = 1f..top.toFloat(), steps = (top - 2).coerceAtLeast(0), label = t("Frame rate"), valueText = t("%s fps", shown))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassChip(t("As recorded"), s.fps == null, { onChange(s.copy(fps = null)) })
            listOf(100, 60, 50, 30, 25, 24, 15, 10).filter { it < top }.take(6).forEach { n -> GlassChip(words.fps(Pace.of(m.fps, n)), s.fps == n, { onChange(s.copy(fps = n)) }) }
        }
    }
    // Only sizes below that of the video with its frame: a larger one would add pixels, not detail.
    val side = p?.let { (min(it.fit.w, it.fit.h) / it.scale).roundToInt() }; val offered = MovieSettings.Size.entries.filter { z -> val n = z.side; n == null || side == null || n < side }
    if (offered.size > 1) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val on = s.size.takeIf { it in offered } ?: MovieSettings.Size.SAME
        Text(t("Resolution"), style = ScaiType.headline, color = ScaiColors.TextPrimary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            offered.forEach { z -> GlassChip(when (z) { MovieSettings.Size.SAME -> t("As recorded"); MovieSettings.Size.UHD -> "4K"; else -> "${z.side}p" }, on == z, { onChange(s.copy(size = z)) }) }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(t("Format"), style = ScaiType.headline, color = ScaiColors.TextPrimary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { MovieSettings.Codec.entries.forEach { c -> GlassChip(words.codec(c.mime), s.codec == c, { onChange(s.copy(codec = c)) }) } }
        Text(if (s.codec == MovieSettings.Codec.HEVC) t("About a third smaller at the same quality.") else t("Opens on nearly every device and in every app."), style = ScaiType.caption, color = ScaiColors.TextSecondary)
    }
}

/** What the new file will be. */
@Composable
private fun Outcome(photo: FramePhoto, m: Movie, p: MoviePlan) = Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
    Hairline(Modifier.padding(bottom = 3.dp))
    @Composable fun line(name: String, value: String) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(name, style = ScaiType.caption, color = ScaiColors.TextTertiary); Text(value, style = ScaiType.caption, fontWeight = FontWeight.SemiBold, color = ScaiColors.TextPrimary, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
    line(t("With the frame"), "${p.fit.w} × ${p.fit.h}")
    if (p.scale < .999f) line(t("The video inside it"), "${(photo.width * p.scale).roundToInt()} × ${(photo.height * p.scale).roundToInt()}")
    line(t("Format"), words.codec(p.encoder.mime, p.deep || p.hdr, p.intra))
    line(t("Bitrate"), t("%s Mbps", words.mbps(p.bitrate.toLong()))); line(t("Frame rate"), t("%s fps", words.fps(p.fps)))
    if (m.sound != null) line(t("Sound"), when (p.sound) { MoviePlan.Sound.NONE -> t("None"); MoviePlan.Sound.AAC -> "AAC 256 kbps"; else -> t("Copied without a change") })
}

/** What cannot stay as it was recorded, and why. */
@Composable
private fun Notes(photo: FramePhoto, m: Movie, p: MoviePlan, small: Boolean) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (!small) Remark(t("The frame becomes part of the picture, so the video has to be encoded once more; no app can avoid that. At the bitrate of the original only little is lost."))
    movieNotes(p.notes, m, p.bitrate.toLong(), p.encoder.mime, small).forEach { Remark(it) }
    if (small && m.bitrate > 0 && p.bitrate > m.bitrate * 1.02) Remark(t("More than the %s Mbps of the original makes the file larger, not better.", words.mbps(m.bitrate)))
}

@Composable
private fun Remark(text: String) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Box(Modifier.padding(top = 2.dp)) { ScaiIcon(Glyph.Info, null, Modifier.size(14.dp), tint = ScaiColors.TextTertiary) }; Text(text, style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.weight(1f))
}

@Composable
internal fun movieNotes(notes: Set<MoviePlan.Note>, m: Movie, bitrate: Long, mime: String, small: Boolean): List<String> = MoviePlan.Note.entries.filter { it in notes }.map { n ->
    when (n) {
        MoviePlan.Note.SIZE -> t("This phone cannot encode so many pixels, so the video gets smaller.")
        MoviePlan.Note.CODEC -> if (small) t("This phone cannot write %1\$s in this size, so the video is saved as %2\$s.", words.codec(MovieSettings.Codec.entries.first { it.mime != mime }.mime), words.codec(mime))
            else if (m.mime == "video/avc" && m.tenBit && !m.hdr && MoviePlan.Note.BITS !in notes) t("Saved as %1\$s to keep all 10 bits: a phone writes %2\$s with only 8.", words.codec(mime), words.codec(m.mime))
            else t("Saved as %1\$s instead of %2\$s: this phone cannot write the original format in this size or quality.", words.codec(mime), words.codec(m.mime))
        MoviePlan.Note.BITRATE -> t("The original has %1\$s Mbps; this phone writes at most %2\$s Mbps.", words.mbps(m.bitrate), words.mbps(bitrate))
        MoviePlan.Note.INTRA -> t("Not All-Intra: at this bitrate the video looks better when pictures build on one another.")
        MoviePlan.Note.CHROMA -> t("4:2:2 becomes 4:2:0, because phones only encode 4:2:0. The brightness keeps every pixel; the colours lose fine detail.")
        MoviePlan.Note.BITS -> t("10 bits become 8. Grade S-Log3 first and add the frame afterwards.")
        MoviePlan.Note.HDR -> t("HDR becomes ordinary colours (SDR).")
        MoviePlan.Note.SOFT -> t("The phone has no decoder for this format, so SCAI reads it with its own. That takes much longer; keep the phone on the charger for long videos.")
        MoviePlan.Note.SILENT -> t("This phone cannot read the sound of the original, so the new video has none.")
    }
}

/** A number between [from] and [to], typed exactly. */
@Composable
private fun NumberDialog(title: String, start: String, hint: String, from: Double, to: Double, most: String, note: String, onDismiss: () -> Unit, onDone: (Double) -> Unit) {
    var text by remember { mutableStateOf(start) }
    val v = text.trim().replace(',', '.').toDoubleOrNull(); val good = v != null && v in from..to
    GlassDialog(onDismiss, maxWidth = 380.dp) {
        DialogTitle(title)
        GlassTextField(text, { if (it.length <= 7) text = it }, hint, keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { if (good) onDone(v!!) }), error = !good)
        Text(if (good) note else t("Enter a number from %1\$s to %2\$s.", words.decimal(from), most), style = ScaiType.caption, color = if (good) ScaiColors.TextTertiary else ScaiColors.Bad, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            GlassButton(t("Use"), { onDone(v!!) }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, enabled = good)
            GlassButton(t("Cancel"), onDismiss, Modifier.fillMaxWidth(), kind = ButtonKind.Plain)
        }
    }
}

/** While a video is being written. */
@Composable
internal fun MovieWorkingDialog(vm: AppViewModel, s: FrameSaving.Working) = GlassDialog({}, maxWidth = 380.dp) {
    val part = s.part ?: 0f; val view = LocalView.current
    DisposableEffect(view) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    DialogTitle(if (s.all == 1) t("Saving the video…") else t("Saving file %1\$d of %2\$d…", s.done + 1, s.all))
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("${(part * 100).toInt()}%", style = ScaiType.title, color = ScaiColors.TextPrimary)
        Text(s.left?.let { l -> if (l >= 90) t("about %d min left", (l / 60f).roundToInt()) else t("about %d s left", ((l + 4) / 5 * 5).coerceAtLeast(5)) }.orEmpty(), style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.weight(1f).padding(bottom = 3.dp), textAlign = TextAlign.End)
    }
    LiquidProgress(s.whole)
    Text(t("You can leave SCAI meanwhile; it goes on in the background."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
    GlassButton(t("Stop"), vm.graph.frames::stopSaving, Modifier.fillMaxWidth(), kind = ButtonKind.Plain)
}

/** What was really written. */
@Composable
internal fun MovieFacts(m: MovieExporter.Saved) = Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
    Text(words.facts("${m.width} × ${m.height}", words.codec(m.mime, m.tenBit, m.intra), t("%s fps", words.fps(m.fps)), t("%s Mbps", words.mbps(m.bitrate)), words.size(m.bytes)), style = ScaiType.body, color = ScaiColors.TextPrimary)
    if (m.camera) Text(t("The camera data is in the new file too."), style = ScaiType.caption, color = ScaiColors.TextSecondary)
}

/** What was announced before saving and did not come out, with the reason. Nothing when everything did. */
@Composable
internal fun MovieLess(films: List<MovieExporter.Saved>) {
    val all = films.flatMap { f ->
        val p = f.planned; val less = f.less
        if (p == null) emptyList() else MoviePlan.Note.entries.filter { it in less }.mapNotNull { n ->
            when (n) {
                MoviePlan.Note.CODEC -> t("This phone could not encode the video as %1\$s, so it was saved as %2\$s.", words.codec(p.encoder.mime), words.codec(f.mime))
                MoviePlan.Note.HDR -> t("This phone could not save HDR, so the video has ordinary colours (SDR).")
                MoviePlan.Note.BITS -> t("This phone could not save 10 bits, so the video has 8.")
                MoviePlan.Note.INTRA -> t("Not All-Intra: this phone's encoder did not make every picture independent.")
                // With several videos the numbers would not say which one they belong to.
                MoviePlan.Note.BITRATE -> if (films.size > 1) null else t("This phone's encoder used %1\$s of the %2\$s Mbps it was given.", words.mbps(f.bitrate), words.mbps(p.bitrate.toLong()))
                else -> null
            }
        }
    }.distinct()
    if (all.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { all.forEach { Remark(it) } }
}
