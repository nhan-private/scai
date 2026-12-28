package app.scai.core.video

import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.SeekableByteChannel
import kotlin.math.max
import kotlin.math.min

/** A box of an MP4 or QuickTime file: [from] is where its contents begin. */
internal class Mp4Box(val type: String, val at: Long, val head: Int, val size: Long) { val from get() = at + head; val end get() = at + size }

/** The boxes that lie between two places of a file; stops at the first one that makes no sense. */
internal fun SeekableByteChannel.boxes(from: Long, to: Long): List<Mp4Box> {
    val out = ArrayList<Mp4Box>(); var at = from
    while (at + 8 <= to && out.size < 10_000) {
        val h = bytes(at, min(16, to - at).toInt()); var size = h.u32(0); var head = 8
        if (size == 1L) { if (h.size < 16) break; size = h.i64(8); head = 16 } else if (size == 0L) size = to - at
        if (size < head || at + size > to) break
        out += Mp4Box(String(h, 4, 4, Charsets.ISO_8859_1), at, head, size); at += size
    }
    return out
}
internal fun SeekableByteChannel.bytes(at: Long, n: Int): ByteArray {
    val b = ByteBuffer.allocate(n); position(at); while (b.hasRemaining()) if (read(b) < 0) throw IOException("the file ends too early")
    return b.array()
}
internal fun ByteArray.u8(at: Int): Int = if (at in indices) this[at].toInt() and 255 else 0
internal fun ByteArray.u16(at: Int): Int = (u8(at) shl 8) or u8(at + 1)
internal fun ByteArray.u32(at: Int): Long = (u16(at).toLong() shl 16) or u16(at + 2).toLong()
internal fun ByteArray.i64(at: Int): Long = (u32(at) shl 32) or u32(at + 4)

/**
 * What the index of an MP4 or QuickTime file says about the recording: exact numbers, where Android's own reader rounds them or says nothing.
 * Reads the index only, never the pictures.
 */
internal class Mp4Index(val video: Video?, val sounds: List<Sound>, /** Holds Sony's settings for every picture. */ val camera: Boolean) {
    class Video(
        /** The four letters of the format, for example "avc1", "hvc1" or "apch". */
        val entry: String, val width: Int, val height: Int, val coding: Coding,
        val pictures: Int, val bytes: Long, val seconds: Double, val fps: Double,
        /** Bits in the busiest second. */
        val peak: Long,
        /** The largest coded picture. */
        val largest: Int,
        /** Every picture stands for itself (All-Intra). */
        val intra: Boolean,
        /** Where the letters of [entry] stand in the file. */
        val entryAt: Long,
    ) { val bitrate: Long get() = if (seconds > 0) (bytes * 8 / seconds).toLong() else 0L }

    class Sound(val entry: String, val channels: Int, val rate: Int, val bytes: Long, val seconds: Double) { val bitrate: Long get() = if (seconds > 0) (bytes * 8 / seconds).toLong() else 0L }

    companion object {
        /** Null when the file is no MP4 or QuickTime file or has no index, for example because the recording was cut off. */
        fun read(f: SeekableByteChannel): Mp4Index? {
            val top = f.boxes(0, min(f.size(), Long.MAX_VALUE)); val moov = top.firstOrNull { it.type == "moov" } ?: return null
            var video: Video? = null; val sounds = ArrayList<Sound>(); var camera = false
            for (t in f.boxes(moov.from, moov.end)) if (t.type == "trak") runCatching {
                val media = f.boxes(t.from, t.end).firstOrNull { it.type == "mdia" } ?: return@runCatching; val m = f.boxes(media.from, media.end)
                val table = m.firstOrNull { it.type == "minf" }?.let { i -> f.boxes(i.from, i.end).firstOrNull { it.type == "stbl" } } ?: return@runCatching
                val s = f.boxes(table.from, table.end).associateBy { it.type }; val head = m.first { it.type == "mdhd" }.let { f.bytes(it.from, min(36, it.size - it.head).toInt()) }
                val kind = m.first { it.type == "hdlr" }.let { String(f.bytes(it.from + 8, 4), Charsets.ISO_8859_1) }
                val list = s["stsd"] ?: return@runCatching; val at = list.from + 8; val entry = f.bytes(at, min(MOST_ENTRY, list.end - at).toInt()).let { it.copyOf(min(it.size.toLong(), it.u32(0)).toInt()) }; val name = String(entry, 4, 4, Charsets.ISO_8859_1)
                if (name == "rtmd") { camera = true; return@runCatching }
                val wide = head.u8(0) == 1; val scale = head.u32(if (wide) 20 else 12); val long = if (wide) head.i64(24) else head.u32(16); val seconds = if (scale > 0) long.toDouble() / scale else 0.0
                val sizes = s["stsz"] ?: return@runCatching; val sz = f.bytes(sizes.from, 12); val same = sz.u32(4); val count = sz.u32(8).toInt()
                if (count < 1 || count > MOST_PICTURES) return@runCatching
                if (kind == "soun") {
                    val bytes = if (same > 0) same * count else f.bytes(sizes.from + 12, count * 4).let { b -> var n = 0L; for (i in 0 until count) n += b.u32(i * 4); n }
                    // Uncompressed sound counts every single value, and some writers put 1 as its size.
                    val v2 = entry.u16(16) == 2; val channels = if (v2) entry.u32(48).toInt() else entry.u16(24); val rate = if (v2) Double.fromBits(entry.i64(40)).toInt() else entry.u16(32)
                    val pcm = name in PCM; sounds += Sound(name, channels, rate, if (pcm) (seconds * rate).toLong() * channels * (if (v2) entry.u32(56).toInt() else soundBits(entry)).coerceIn(8, 64) / 8 else bytes, seconds)
                } else if (kind == "vide" && video == null) {
                    val each = if (same > 0) LongArray(count) { same } else f.bytes(sizes.from + 12, count * 4).let { b -> LongArray(count) { b.u32(it * 4) } }
                    val times = s["stts"]?.let { f.bytes(it.from, min(MOST_TIMES, it.size - it.head).toInt()) }; val one = times != null && times.u32(4) in 1..2 && times.u32(12) > 0 && (times.u32(4) == 1L || times.u32(16) <= 1)
                    val fps = if (one && scale > 0) scale.toDouble() / times!!.u32(12) else if (seconds > 0) count / seconds else 0.0
                    video = Video(name, entry.u16(32), entry.u16(34), Coding.of(name, entry, 86), count, each.sum(), if (one && scale > 0) count / fps else seconds, fps, peak(each, fps), each.max().toInt(), s["stss"]?.let { f.bytes(it.from, 8).u32(4) >= count } ?: true, at + 4)
                }
            }
            return Mp4Index(video, sounds, camera)
        }

        private fun peak(sizes: LongArray, fps: Double): Long {
            val n = max(1, Math.round(fps).toInt()); if (sizes.size <= n) return if (fps > 0) (sizes.sum() * 8 * fps / sizes.size).toLong() else 0L
            var now = 0L; var most = 0L
            for (i in sizes.indices) { now += sizes[i]; if (i >= n) now -= sizes[i - n]; if (i >= n - 1) most = max(most, now) }
            return (most * 8 * fps / n).toLong()
        }

        /** Names of uncompressed sound and its bits per value; 0: the entry says it. */
        private val PCM = mapOf("sowt" to 0, "twos" to 0, "raw " to 8, "NONE" to 0, "in24" to 24, "in32" to 32, "fl32" to 32, "fl64" to 64, "lpcm" to 0, "ipcm" to 0, "fpcm" to 0)
        internal fun uncompressed(entry: String) = entry in PCM
        /** Bits of one value, from an entry for uncompressed sound (not of version 2): its name says it, or its own box, or its head. */
        internal fun soundBits(e: ByteArray): Int { val name = String(e, 4, 4, Charsets.ISO_8859_1); return PCM[name]?.takeIf { it > 0 } ?: (if (name == "ipcm" || name == "fpcm") Coding.find(e, 36, "pcmC")?.u8(5)?.takeIf { it > 0 } else null) ?: e.u16(26).coerceAtLeast(8) }
        /** Bytes for one moment of all channels, from an entry for uncompressed sound. */
        internal fun soundFrame(e: ByteArray): Int? { val name = String(e, 4, 4, Charsets.ISO_8859_1); if (!uncompressed(name)) return null; return if (e.u16(16) == 2) e.u32(64).toInt().takeIf { it > 0 } else e.u16(24) * soundBits(e) / 8 }
        private const val MOST_ENTRY = 1L shl 20; private const val MOST_TIMES = 1L shl 20; private const val MOST_PICTURES = 20_000_000
    }
}

/** How a video stream is coded. [chroma]: 1 = 4:2:0, 2 = 4:2:2, 3 = 4:4:4, 0 = without colours or not known. */
internal class Coding(val kind: SoftDecoder.Kind?, val chroma: Int, val bits: Int) {
    /** Nearly every phone's video chip knows only 4:2:0. */
    val unusual get() = kind == SoftDecoder.Kind.PRORES || chroma > 1 || kind == SoftDecoder.Kind.AVC && bits > 8

    companion object {
        private val AVC = setOf("avc1", "avc2", "avc3", "avc4", "ai12", "ai15", "ai16", "ai1p", "ai1q", "ai5p", "ai5q", "ai52", "ai53", "ai55", "ai56", "xalg", "xaf2", "xaf3")
        private val HEVC = setOf("hvc1", "hev1", "hvc2", "hev2", "dvh1", "dvhe"); val PRORES = mapOf("apco" to 2, "apcs" to 2, "apcn" to 2, "apch" to 2, "ap4h" to 3, "ap4x" to 3)

        fun of(entry: String, e: ByteArray, from: Int): Coding = when (entry) {
            in PRORES -> Coding(SoftDecoder.Kind.PRORES, PRORES.getValue(entry), if (entry == "ap4x" || entry == "ap4h") 12 else 10)
            in AVC -> find(e, from, "avcC")?.let(::avc) ?: Coding(SoftDecoder.Kind.AVC, if (entry.startsWith("a") && entry[1] == 'i') 2 else 1, if (entry.startsWith("ai")) 10 else 8)
            in HEVC -> find(e, from, "hvcC")?.let(::hevc) ?: Coding(SoftDecoder.Kind.HEVC, 1, 8)
            else -> Coding(null, 0, if (entry == "av01") find(e, from, "av1C")?.let { c -> if (c.u8(2) and 0x40 != 0) 10 else 8 } ?: 8 else if (entry == "apv1") 10 else 8)
        }

        internal fun find(e: ByteArray, from: Int, type: String): ByteArray? {
            var at = from
            while (at + 8 <= e.size) { val n = e.u32(at); if (n < 8 || at + n > e.size) return null; if (String(e, at + 4, 4, Charsets.ISO_8859_1) == type) return e.copyOfRange(at + 8, (at + n).toInt()); at += n.toInt() }
            return null
        }

        /** From "hvcC": colours and bits have places of their own there. */
        fun hevc(c: ByteArray) = Coding(SoftDecoder.Kind.HEVC, if (c.size > 16) c.u8(16) and 3 else 1, 8 + (c.u8(17) and 7))

        /** From "avcC": the first set of parameters says it. */
        fun avc(c: ByteArray): Coding {
            val n = c.u16(6); if (c.u8(5) and 31 > 0 && n > 3 && 8 + n <= c.size) return avcSet(c.copyOfRange(8, 8 + n))
            return avcProfile(c.u8(1))
        }
        private fun avcProfile(p: Int) = when (p) { 110 -> Coding(SoftDecoder.Kind.AVC, 1, 10); 122 -> Coding(SoftDecoder.Kind.AVC, 2, 10); 244, 44 -> Coding(SoftDecoder.Kind.AVC, 3, 8); else -> Coding(SoftDecoder.Kind.AVC, 1, 8) }

        /** A sequence parameter set of H.264, without a start code. */
        fun avcSet(s: ByteArray): Coding {
            val p = s.u8(1); if (p !in setOf(100, 110, 122, 244, 44, 83, 86, 118, 128, 138, 139, 134, 135)) return Coding(SoftDecoder.Kind.AVC, 1, 8)
            // The byte 3 after two zeros is only there to avoid a false start code.
            val d = ArrayList<Byte>(); for (i in 4 until min(s.size, 64)) if (!(s[i].toInt() == 3 && s[i - 1].toInt() == 0 && s[i - 2].toInt() == 0)) d += s[i]
            var at = 0
            fun bit() = (d.getOrElse(at shr 3) { 0x80.toByte() }.toInt() shr (7 - (at and 7)) and 1).also { at++ }
            fun number(): Int { var z = 0; while (bit() == 0 && z < 31) z++; var v = 1; repeat(z) { v = v shl 1 or bit() }; return v - 1 }
            number(); val chroma = number(); if (chroma == 3) bit(); val bits = 8 + number()
            return if (chroma in 0..3 && bits in 8..14) Coding(SoftDecoder.Kind.AVC, chroma, bits) else avcProfile(p)
        }
    }
}
