package app.scai.core.frames

import android.media.MediaFormat
import app.scai.core.video.Encoder
import app.scai.core.video.Encoders
import app.scai.core.video.MovieSettings
import app.scai.core.video.Pace
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** What will be written for a framed video, worked out from the recording, the frame, the person's wishes and what this phone can do. */
internal class MoviePlan(
    val encoder: Encoder, val fit: Fit,
    /** Pixels of the finished video for one pixel of the recording. */
    val scale: Float,
    /** Bits per second of the picture. */
    val bitrate: Int, val fps: Double,
    /** Every picture stands for itself. */
    val intra: Boolean,
    val sound: Sound,
    val hdr: Boolean,
    /** Ten bits for every colour of a video that is not HDR. */
    val deep: Boolean,
    /** Bytes of the finished file, more or less. */
    val bytes: Long,
    val notes: Set<Note>,
    /** The file is to keep the bitrate of the recording, even where the encoder thinks that fewer bits would do. */
    val exact: Boolean,
) {
    /** Where the finished video cannot be what the recording is. */
    enum class Note { SIZE, CODEC, BITRATE, INTRA, CHROMA, BITS, HDR, SOFT, SILENT }

    /** The same with another encoder, after the planned one refused. */
    fun with(e: Encoder) = MoviePlan(e, fit, scale, min(bitrate, e.most), fps, false, sound, false, false, bytes, notes + buildSet { if (deep) add(Note.BITS); if (e.mime != encoder.mime) add(Note.CODEC); if (e.most < bitrate) add(Note.BITRATE); if (intra) add(Note.INTRA); if (hdr) add(Note.HDR) }, exact)

    enum class Sound { NONE, /** Bit by bit as recorded, by Media3. */ SAME, /** Bit by bit as recorded, by [app.scai.core.video.CameraData]: Media3 cannot write it. */ COPIED, AAC }

    companion object {
        private const val AVC = MediaFormat.MIMETYPE_VIDEO_AVC; private const val HEVC = MediaFormat.MIMETYPE_VIDEO_HEVC
        const val SOUND = 256_000
        /** Media3 keeps this many bytes free at the start of a file, for the list of its pictures. */
        const val HEAD = 400_000L
        private val WRITABLE = setOf("audio/mp4a-latm", "audio/3gpp", "audio/amr-wb", "audio/opus", "audio/vorbis")

        /** Null when the phone has no encoder that can do it. */
        fun of(m: Movie, width: Int, height: Int, comp: Comp, s: MovieSettings, encoders: Encoders): MoviePlan? {
            val straight = s.mode == MovieSettings.Mode.STRAIGHT; val full = Kit.unit(width, height)
            val limit = s.size.side.takeIf { !straight }; val f = if (limit == null) full else min(full, limit / min(comp.w, comp.h))
            val wanted = if (straight) listOf(m.mime.takeIf { it == AVC } ?: HEVC, HEVC, AVC) else listOf(s.codec.mime, HEVC, AVC)
            val fps = if (straight) m.fps else Pace.of(m.fps, s.fps)
            val all = wanted.distinct().flatMap { encoders.of(it) }.mapNotNull { e -> fit(comp, f, e, exact = limit != null)?.let { e to it } }; if (all.isEmpty()) return null
            // The video chip rather than the processor, which is slow and weak at this, unless the chip takes only a much smaller picture.
            val ways = all.filter { it.first.hardware }.takeIf { h -> h.isNotEmpty() && h.maxOf { it.second.f } > .9f * all.maxOf { it.second.f } } ?: all
            fun hdr(e: Encoder) = m.hdr && !m.soft && (if (m.pq) e.pq else e.hlg)
            fun deep(e: Encoder) = m.tenBit && !m.hdr && e.deep
            fun largest(w: List<Pair<Encoder, Fit>>) = w.maxOf { it.second.f }.let { most -> w.filter { it.second.f > most * .999f } }
            val (e, fit) = if (straight) {
                // Every pixel of the recording first, then its light and all of its bits, then its format and its bitrate. HEVC needs a third less for the same look.
                val same = largest(ways).let { w -> w.filter { hdr(it.first) }.ifEmpty { w.filter { deep(it.first) } }.ifEmpty { w } }
                same.firstOrNull { it.first.most >= m.bitrate * .95 } ?: same.maxBy { it.first.most * if (it.first.mime == HEVC) 1.5 else 1.0 }
            } else {
                // The chosen format. Only if the phone's H.265 takes a much smaller picture than its H.264, the picture counts more. H.264 is chosen because it opens everywhere, so that stays.
                val chosen = ways.filter { it.first.mime == s.codec.mime }.takeIf { c -> c.isNotEmpty() && (s.codec == MovieSettings.Codec.AVC || c.maxOf { it.second.f } > .9f * ways.maxOf { it.second.f }) }
                largest(chosen ?: ways).let { w -> w.firstOrNull { hdr(it.first) } ?: w.firstOrNull { deep(it.first) } ?: w.first() }
            }
            val target = if (straight) max(m.bitrate, LEAST) else (s.mbps?.let { (it * 1e6).toLong() } ?: suggested(m, fit.w, fit.h, fps, e.mime))
            val bitrate = min(target, e.most.toLong()).toInt()
            val enough = bitrate >= target * .95
            // Pictures that all stand for themselves need the bits of the recording; with fewer bits they would look worse than a chain of pictures.
            val intra = straight && m.intra && enough
            val hdr = hdr(e); val deep = deep(e)
            val plain = m.sound == "audio/raw" && m.soundBits == 16
            val sound = when { m.sound == null -> Sound.NONE; m.soundTracks > 1 && m.indexed -> Sound.COPIED; !straight && plain && m.channels in 1..2 -> Sound.AAC; plain || m.sound in WRITABLE -> Sound.SAME; m.indexed -> Sound.COPIED; encoders.hears(m.sound) -> Sound.AAC; else -> Sound.NONE }
            val notes = buildSet {
                if (m.soft) add(Note.SOFT)
                if (fit.f < f * .999f) add(Note.SIZE)
                if (e.mime != if (straight) m.mime else s.codec.mime) add(Note.CODEC)
                if (straight && !enough) add(Note.BITRATE)
                if (straight && m.intra && !intra) add(Note.INTRA)
                if (m.chroma > 1) add(Note.CHROMA)
                if (m.hdr && !hdr) add(Note.HDR) else if (m.tenBit && !hdr && !deep) add(Note.BITS)
                if (m.sound != null && sound == Sound.NONE) add(Note.SILENT)
            }
            val heard = when (sound) { Sound.NONE -> 0L; Sound.AAC -> SOUND.toLong(); else -> m.soundBitrate }
            return MoviePlan(e, fit, fit.f / full, bitrate, fps, intra, sound, hdr, deep, (bitrate + heard) * m.millis / 8000 + HEAD, notes, straight)
        }

        /** The frame with [f] pixels per unit, or with fewer if the encoder does not take so many. */
        private fun fit(c: Comp, f: Float, e: Encoder, exact: Boolean): Fit? {
            val at = c.photo; val wide = c.w >= c.h; val stepW = if (wide) e.stepLong else e.stepShort; val stepH = if (wide) e.stepShort else e.stepLong
            // Many video chips work on blocks of 16 pixels. Where the frame has a margin it grows a little to match; the picture is never cut for that.
            fun round(step: Int, free: Boolean) = if (exact || !free || step % 16 == 0) step else step * 16 / gcd(step, 16)
            val w = round(stepW, at != null && !(at.left < .01f && c.w - at.right < .01f)); val h = round(stepH, at != null && !(at.top < .01f && c.h - at.bottom < .01f))
            Fit.of(c, f, w, h).let { if (e.takes(it.w, it.h)) return it }
            // Too large for the encoder: the picture gets the next smaller width that is a multiple of 16 pixels.
            val inside = at?.width() ?: c.w; var n = (f * inside / 16 - .001f).toInt()
            while (n >= 10) { Fit.of(c, n * 16 / inside, stepW, stepH).let { if (e.takes(it.w, it.h)) return it }; n-- }
            return null
        }
        private tailrec fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)

        /**
         * A bitrate that keeps the look with a much smaller file: 18 Mbps for 1920 × 1080 with 30 pictures per second in H.264, 50 for 3840 × 2160, 73 for 60 pictures
         * of it, and a third less in HEVC. That lies in the middle of what CapCut and other apps for phones recommend. Never more than the recording has.
         */
        fun suggested(m: Movie, w: Int, h: Int, fps: Double, mime: String): Long {
            val r = 18e6 * (w.toDouble() * h / 2_073_600).pow(.737) * (max(1.0, fps) / 30).pow(.55) * if (mime == HEVC) .67 else 1.0
            val whole = max(1.0, Math.round(r / 1e6).toDouble()) * 1e6
            return if (m.bitrate > 0) min(whole.toLong(), max(m.bitrate, LEAST)) else whole.toLong()
        }
        const val LEAST = 1_000_000L
    }
}
