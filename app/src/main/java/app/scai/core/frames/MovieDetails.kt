package app.scai.core.frames

import java.nio.ByteBuffer
import java.nio.channels.SeekableByteChannel
import java.time.LocalDateTime
import java.time.OffsetDateTime
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * What a Sony camera writes about a recording into its MP4 file: camera, lens and date as a text in XML ("NonRealTimeMeta"), and for every
 * picture the settings of the lens and the exposure (the track "rtmd"). The numbers of these entries and the form of their values follow
 * ExifTool and telemetry-parser; see docs/PHOTO_FRAMES.md. Reads only the few kilobytes it needs, however long the video is.
 */
internal class MovieDetails(private val file: SeekableByteChannel) {
    private class Box(val type: String, val start: Long, val end: Long)

    /** Null when the file is no MP4 or says nothing about its camera. */
    fun read(): PhotoInfo? {
        val top = boxes(0, file.size()); val moov = top.firstOrNull { it.type == "moov" }
        val inside = moov?.let { boxes(it.start, it.end) }.orEmpty()
        val xml = (top + inside).filter { it.type == "meta" }.firstNotNullOfOrNull { m -> runCatching { text(m) }.getOrNull()?.takeIf { "NonRealTimeMeta" in it } }
        val frame = inside.filter { it.type == "trak" }.firstNotNullOfOrNull { t -> runCatching { entries(t) }.getOrNull() }
        if (xml == null && frame == null) return null
        fun of(element: String, name: String) = xml?.let { Regex("<$element\\b[^>]*\\b$name=\"([^\"]*)\"").find(it) }?.groupValues?.get(1)?.let(::plain)?.trim()?.takeIf { v -> v.any { it.isLetterOrDigit() } }
        val i = frame ?: PhotoInfo()
        return i.copy(
            make = of("Device", "manufacturer") ?: i.make, model = of("Device", "modelName") ?: i.model, lens = of("Lens", "modelName"),
            taken = of("CreationDate", "value")?.let { d -> runCatching { OffsetDateTime.parse(d).toLocalDateTime() }.recoverCatching { LocalDateTime.parse(d) }.getOrNull() } ?: i.taken,
        )
    }

    // ---- the boxes of the file

    private fun bytes(at: Long, n: Int): ByteArray? {
        if (at < 0 || n < 0 || at + n > file.size()) return null
        val b = ByteBuffer.allocate(n); file.position(at)
        while (b.hasRemaining()) if (file.read(b) < 0) return null
        return b.array()
    }

    private fun boxes(from: Long, to: Long): List<Box> {
        val out = ArrayList<Box>(); var at = from
        while (at + 8 <= to && out.size < MOST_BOXES) {
            val h = bytes(at, 8) ?: break
            var size = h.u32(0); var head = 8
            if (size == 1L) { size = bytes(at + 8, 8)?.i64(0) ?: break; head = 16 } else if (size == 0L) size = to - at
            if (size < head || at + size > to) break
            out += Box(String(h, 4, 4, Charsets.ISO_8859_1), at + head, at + size); at += size
        }
        return out
    }
    private fun inside(b: Box, vararg path: String): Box? = path.fold(b as Box?) { x, type -> x?.let { boxes(it.start, it.end) }?.firstOrNull { it.type == type } }

    private fun text(meta: Box): String? {
        // In MP4 four bytes with version and flags come first, in QuickTime they do not.
        val first = if (bytes(meta.start + 4, 4)?.let { String(it, Charsets.ISO_8859_1) } == "hdlr") meta.start else meta.start + 4
        val b = boxes(first, meta.end).firstOrNull { it.type == "xml " } ?: return null
        return bytes(b.start + 4, min(b.end - b.start - 4, MOST_TEXT).toInt())?.let { String(it, Charsets.UTF_8) }
    }

    /** The camera's entries for the picture in the middle of the video, which is also the one that SCAI shows; null for any other track. */
    private fun entries(track: Box): PhotoInfo? {
        val table = inside(track, "mdia", "minf", "stbl") ?: return null
        val t = boxes(table.start, table.end).associateBy { it.type }
        if (bytes((t["stsd"] ?: return null).start + 12, 4)?.let { String(it, Charsets.ISO_8859_1) } != "rtmd") return null
        return sample(t)?.let(::entries)
    }

    private fun sample(t: Map<String, Box>): ByteArray? {
        val sizes = t["stsz"] ?: return null; val runs = t["stsc"] ?: return null; val chunks = t["co64"] ?: t["stco"] ?: return null
        fun u32(b: Box, at: Long) = if (b.start + at + 4 > b.end) null else bytes(b.start + at, 4)?.u32(0)
        val same = u32(sizes, 4) ?: return null; val count = u32(sizes, 8) ?: return null; val all = u32(chunks, 4) ?: return null
        if (count < 1) return null
        fun size(i: Long): Long? = if (same > 0) same else u32(sizes, 12 + i * 4)
        val want = count / 2; var before = 0L; val n = min(u32(runs, 4) ?: return null, 10_000)
        for (i in 0 until n) {
            val first = u32(runs, 8 + i * 12) ?: return null; val per = (u32(runs, 12 + i * 12) ?: return null).coerceAtLeast(1)
            val next = if (i + 1 < n) u32(runs, 8 + (i + 1) * 12) ?: return null else all + 1
            if (want < before + (next - first) * per) {
                val chunk = first - 1 + (want - before) / per; val start = want - (want - before) % per
                var at = (if (chunks.type == "co64") bytes(chunks.start + 8 + chunk * 8, 8)?.i64(0) else u32(chunks, 8 + chunk * 4)) ?: return null
                for (s in start until want) at += size(s) ?: return null
                return bytes(at, min(size(want) ?: return null, MOST_ENTRIES).toInt())
            }
            before += (next - first) * per
        }
        return null
    }

    private fun entries(d: ByteArray): PhotoInfo? {
        var i = PhotoInfo(); var at = d.u16(0)
        while (at in 2..d.size - 4) {
            val tag = d.u16(at); if (tag == 0) break
            if (tag == 0x060E) { at += 16; continue } // the name of a group, without a length
            val n = d.u16(at + 2); at += 4
            if (tag == 0x8300) continue // a group: its entries follow
            if (at + n > d.size) break
            when {
                tag == 0x8000 && n >= 2 -> i = i.copy(aperture = stop(2.0.pow(8 - d.u16(at) / 8192.0)).takeIf { it in .5..64.0 } ?: i.aperture)
                tag == 0x8005 && n >= 2 -> i = i.copy(focal = (short(d.u16(at)) * 1000).takeIf { it in 2.0..3000.0 }?.let { (it * 10).roundToInt() / 10.0 })
                tag == 0x8109 && n >= 8 -> i = i.copy(exposure = d.u32(at + 4).takeIf { it > 0 }?.let { d.u32(at).toDouble() / it }?.takeIf { it > 0 && it <= 60 })
                tag == 0x810B && n >= 2 -> i = i.copy(iso = d.u16(at).takeIf { it > 0 } ?: i.iso)
                tag == 0xE301 && n >= 4 && i.iso == null -> i = i.copy(iso = d.u32(at).takeIf { it in 1..4_000_000 }?.toInt())
                tag == 0x8114 && n in 2..64 -> i = i.copy(make = "SONY", model = String(d, at, n, Charsets.ISO_8859_1).trim('\u0000', ' ').substringBefore(' ').takeIf { it.length > 2 })
                tag == 0xE304 && n >= 8 -> i = i.copy(taken = d.date(at + 1))
            }
            at += n
        }
        return i.takeIf { it != PhotoInfo() }
    }

    companion object {
        private const val MOST_BOXES = 10_000; private const val MOST_TEXT = 262_144L; private const val MOST_ENTRIES = 262_144L

        private fun ByteArray.u16(at: Int): Int = if (at + 2 > size) 0 else (this[at].toInt() and 255 shl 8) or (this[at + 1].toInt() and 255)
        private fun ByteArray.u32(at: Int): Long = (u16(at).toLong() shl 16) or u16(at + 2).toLong()
        private fun ByteArray.i64(at: Int): Long = (u32(at) shl 32) or u32(at + 4)
        /** Year, month, day, hour, minute and second, two digits to a byte. */
        private fun ByteArray.date(at: Int): LocalDateTime? {
            fun two(i: Int) = this[at + i].toInt().let { (it shr 4 and 15) * 10 + (it and 15) }
            return runCatching { LocalDateTime.of(two(0) * 100 + two(1), two(2), two(3), two(4), two(5), two(6)) }.getOrNull()
        }
        private fun plain(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")

        /** Sony's short number: four bits for a power of ten, twelve for the value. 0xC15E is 350 × 10⁻⁴. */
        internal fun short(v: Int): Double { val e = v shr 12 and 15; return (v and 0xFFF) * 10.0.pow(if (e > 7) e - 16 else e) }

        /** The f-number as it stands on a lens: a camera counts exactly (3.56), the lens says 3.5. */
        internal fun stop(v: Double): Double { val k = (log2(v) * 6).roundToInt(); return if (k in STOPS.indices && abs(2.0.pow(k / 6.0) - v) / v < .02) STOPS[k] else (v * 10).roundToInt() / 10.0 }
        private val STOPS = doubleArrayOf(1.0, 1.1, 1.2, 1.4, 1.6, 1.8, 2.0, 2.2, 2.5, 2.8, 3.2, 3.5, 4.0, 4.5, 5.0, 5.6, 6.3, 7.1, 8.0, 9.0, 10.0, 11.0, 13.0, 14.0, 16.0, 18.0, 20.0, 22.0, 25.0, 29.0, 32.0)
    }
}
