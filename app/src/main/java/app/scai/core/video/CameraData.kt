package app.scai.core.video

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.SeekableByteChannel
import kotlin.math.max
import kotlin.math.min

/**
 * Takes along what a Sony camera recorded beside picture and sound: the track "rtmd" with the settings of every single picture (ISO, shutter,
 * aperture, white balance, movement of the camera …) and the text about camera, lens and recording ("NonRealTimeMeta"). Both are copied
 * byte for byte from the recording into the finished MP4 file; only the place where it was made is left out. The recording is only read.
 * Sound that Media3 cannot write (24 bits, for example) can go the same way.
 */
internal object CameraData {
    /** What was copied. */
    class Copied(val pictures: Int, val text: Boolean, val sounds: Int = 0) { val any get() = pictures > 0 || text || sounds > 0 }

    fun copy(from: SeekableByteChannel, to: SeekableByteChannel, camera: Boolean = true, sound: Boolean = false, cancelled: () -> Boolean = { false }): Copied {
        val source = from.boxes(0, from.size()); val old = source.firstOrNull { it.type == "moov" } ?: return Copied(0, false)
        val inOld = from.boxes(old.from, old.end); fun wanted(kind: String?) = kind == "rtmd" && camera || kind == "soun" && sound
        val tracks = inOld.filter { it.type == "trak" && it.size <= MOST_TRACK }.map { b -> Node.read(from.bytes(b.at, b.size.toInt())) }.filter { wanted(it.kind()) }.mapNotNull { t -> pieces(t)?.let { t to it } }
        val note = if (!camera) null else (source + inOld).filter { it.type == "meta" && it.size <= MOST_TEXT }.firstNotNullOfOrNull { b -> from.bytes(b.at, b.size.toInt()).takeIf { "NonRealTimeMeta" in String(it, Charsets.ISO_8859_1) } }
        if (tracks.isEmpty() && note == null) return Copied(0, false)

        val made = to.boxes(0, to.size()); val moovAt = made.firstOrNull { it.type == "moov" && it.size <= MOST_TRACK } ?: throw IOException("the new file has no index")
        val moov = Node.read(to.bytes(moovAt.at, moovAt.size.toInt()))
        val last = moovAt === made.last(); var end = if (last) moovAt.at else to.size()
        val oldScale = inOld.firstOrNull { it.type == "mvhd" }?.let { scale(from.bytes(it.at, it.size.toInt()), 8) } ?: 1000L
        for ((t, p) in tracks) { val (starts, e) = write(from, p, t.kind() == "rtmd", to, end, cancelled); end = e; join(moov, t, starts, oldScale) }
        val index = moov.bytes(); to.position(end); write(to, index); end += index.size
        val text = note?.let(::withoutPlace)
        if (text != null) { write(to, text); end += text.size }
        // Only now, when the new index is complete, does the old one lose its meaning.
        if (last) { if (to.size() > end) to.truncate(end) } else { to.position(moovAt.at + 4); write(to, "free".toByteArray()) }
        return Copied(tracks.filter { it.first.kind() == "rtmd" }.sumOf { (_, p) -> p.sumOf { it.sizes?.size ?: 0 } }, text != null, tracks.count { it.first.kind() == "soun" })
    }

    // ---- the data of a track

    /** Samples that lie behind each other. [sizes]: of every single one, where they differ. */
    private class Piece(val at: Long, val size: Long, val sizes: IntArray?)

    private fun pieces(t: Node): List<Piece>? {
        val table = t["mdia", "minf", "stbl"] ?: return null
        val sizes = table["stsz"]?.data ?: return null; val runs = table["stsc"]?.data ?: return null; val wide = table["co64"]; val chunks = (wide ?: table["stco"])?.data ?: return null
        var same = sizes.u32(4); val count = sizes.u32(8); if (count !in 1..MOST_SAMPLES || same == 0L && (count > MOST_PICTURES || sizes.size < 12 + count * 4)) return null
        // Some writers count uncompressed sound in single bytes.
        if (same == 1L) same = table["stsd"]?.data?.let { d -> Mp4Index.soundFrame(d.copyOfRange(min(8, d.size), d.size)) }?.toLong() ?: 1L
        val all = chunks.u32(4).toInt(); if (chunks.size < 8 + all.toLong() * (if (wide != null) 8 else 4)) return null
        val n = runs.u32(4).toInt(); if (n < 1 || runs.size < 8 + n * 12L) return null
        val out = ArrayList<Piece>(all); var run = 0; var used = 0L
        for (c in 0 until all) {
            while (run + 1 < n && runs.u32(8 + (run + 1) * 12) <= c + 1) run++
            val at = if (wide != null) chunks.i64(8 + c * 8) else chunks.u32(8 + c * 4); val k = min(runs.u32(12 + run * 12), count - used)
            if (same > 0) out += Piece(at, k * same, null)
            else { val each = IntArray(k.toInt()) { sizes.u32(12 + (used.toInt() + it) * 4).toInt() }; if (each.any { it !in 0..MOST_SAMPLE }) return null; out += Piece(at, each.sumOf { it.toLong() }, each) }
            used += k
        }
        return if (used == count) out else null
    }

    /** Writes the pieces behind each other into a box of their own; gives their new places and the new end of the file. */
    private fun write(from: SeekableByteChannel, pieces: List<Piece>, camera: Boolean, to: SeekableByteChannel, at: Long, cancelled: () -> Boolean): Pair<LongArray, Long> {
        val size = 16 + pieces.sumOf { it.size }
        to.position(at); write(to, ByteBuffer.allocate(16).putInt(1).put("mdat".toByteArray()).putLong(size).array())
        val room = ByteBuffer.allocate(1 shl 20); var end = at + 16
        fun out() { room.flip(); while (room.hasRemaining()) to.write(room); room.clear() }
        val starts = LongArray(pieces.size) { i ->
            val p = pieces[i]; val start = end; if (cancelled()) throw IOException("Cancelled")
            if (camera && p.sizes != null) { var a = p.at; for (n in p.sizes) { if (n > 0) { val b = from.bytes(a, n); blankPlace(b); if (room.remaining() < n) out(); if (n > room.capacity()) write(to, b) else room.put(b) }; a += n } }
            else { var left = p.size; from.position(p.at); while (left > 0) { if (!room.hasRemaining()) out(); val stop = room.limit(); room.limit(min(stop.toLong(), room.position() + left).toInt()); val n = from.read(room); room.limit(stop); if (n < 0) throw IOException("the recording ends too early"); left -= n } }
            end += p.size; start
        }
        out(); return starts to end
    }

    /** Blanks the entries about the place (numbers 0x8500 to 0x85FF), which keep their room. The form of the entries is that of ExifTool's "Process_rtmd". */
    private fun blankPlace(d: ByteArray) {
        var at = d.u16(0)
        while (at in 2..d.size - 4) {
            val tag = d.u16(at); if (tag == 0) return
            if (tag == 0x060E) { at += 16; continue }
            val n = d.u16(at + 2); at += 4; if (tag == 0x8300) continue
            if (at + n > d.size) return
            if (tag in 0x8500..0x85FF) d.fill(0, at, at + n)
            at += n
        }
    }

    /** The text as a box, without the group that holds the place. */
    internal fun withoutPlace(meta: ByteArray): ByteArray {
        val s = String(meta, Charsets.ISO_8859_1); val cut = PLACE.replace(s, ""); if (cut.length == s.length) return meta
        val b = cut.toByteArray(Charsets.ISO_8859_1); val less = s.length - cut.length
        // The box itself and the one with the text in it have become shorter.
        val x = cut.indexOf("xml "); if (x < 4) return ByteArray(0)
        b.put32(0, b.size.toLong()); b.put32(x - 4, b.u32(x - 4) - less)
        return b
    }
    private val PLACE = Regex("<Group\\s+name=\"ExifGPS\"[^>]*>.*?</Group>\\s*", RegexOption.DOT_MATCHES_ALL)

    // ---- the index of the finished file

    private fun join(moov: Node, track: Node, chunks: LongArray, oldScale: Long) {
        val head = moov["mvhd"]?.data ?: throw IOException("the new file has no index")
        val tracks = moov.children.orEmpty().filter { it.type == "trak" }
        val id = tracks.maxOf { it["tkhd"]!!.data.trackId() } + 1; val scale = scale(head, 0)
        head.put32(head.size - 4, id + 1)
        fun again(d: Long) = d * scale / max(1, oldScale)
        track["tkhd"]?.data?.let { d ->
            val wide = d[0].toInt() == 1; d.put32(if (wide) 20 else 12, id); val long = again(if (wide) d.i64(28) else d.u32(20)); if (wide) d.put64(28, long) else d.put32(20, long)
            // The film is as long as its longest track.
            if (head[0].toInt() == 1) { if (long > head.i64(24)) head.put64(24, long) } else if (long > head.u32(16)) head.put32(16, long)
        }
        track["edts", "elst"]?.data?.let { d ->
            val wide = d[0].toInt() == 1; for (i in 0 until d.u32(4).toInt()) if (wide) d.put64(8 + i * 20, again(d.i64(8 + i * 20))) else d.put32(8 + i * 12, again(d.u32(8 + i * 12)))
        }
        // The camera's data says to which picture it belongs. What other tracks refer to (time codes) is not there any more.
        val video = tracks.firstOrNull { it.kind() == "vide" }?.get("tkhd")?.data?.trackId()
        if (track.kind() == "rtmd" && video != null) track["tref"]?.children?.forEach { r -> for (i in 0 until r.data.size / 4) r.data.put32(i * 4, video) } else track.children?.removeAll { it.type == "tref" }
        track["mdia", "minf", "stbl"]!!.children!!.replaceAll { b ->
            when (b.type) {
                "stco", "co64" -> Node("co64", ByteBuffer.allocate(8 + chunks.size * 8).putInt(0).putInt(chunks.size).also { o -> chunks.forEach { o.putLong(it) } }.array())
                "stsd" -> Node("stsd", iso(b.data))
                else -> b
            }
        }
        val after = moov.children!!.indexOfLast { it.type == "trak" }; moov.children!!.add(after + 1, track)
    }

    /** QuickTime's own longer descriptions of uncompressed sound become the one of the MP4 standard (ISO/IEC 23003-5), which players of MP4 files understand. */
    internal fun iso(stsd: ByteArray): ByteArray {
        val e = stsd.copyOfRange(min(8, stsd.size), stsd.size); val v = e.u16(16); val name = String(e, 4, 4, Charsets.ISO_8859_1); if (stsd.u32(4) != 1L || v !in 1..2 || !Mp4Index.uncompressed(name)) return stsd
        val channels = if (v == 2) e.u32(48).toInt() else e.u16(24); val rate = if (v == 2) Double.fromBits(e.i64(40)).toInt() else e.u16(32); val flags = if (v == 2) e.u32(60).toInt() else 0
        val bits = if (v == 2) e.u32(56).toInt() else Mp4Index.soundBits(e); val real = if (v == 2) flags and 1 != 0 else name.startsWith("fl")
        val small = if (v == 2) flags and 2 == 0 else name == "sowt" || String(e, Charsets.ISO_8859_1).indexOf("enda").let { it > 0 && e.u16(it + 4) == 1 }
        val form = ByteBuffer.allocate(14).putInt(14).put("pcmC".toByteArray()).putInt(0).put(if (small) 1 else 0).put(bits.toByte()).array()
        val entry = ByteArray(36) + form
        ByteBuffer.wrap(entry).putInt(entry.size).put((if (real) "fpcm" else "ipcm").toByteArray()).putShort(14, 1).putShort(24, channels.toShort()).putShort(26, 16).putInt(32, rate shl 16)
        return ByteBuffer.allocate(8 + entry.size).putInt(0).putInt(1).put(entry).array()
    }

    private fun scale(mvhd: ByteArray, head: Int) = mvhd.u32(head + if (mvhd[head].toInt() == 1) 20 else 12)
    private fun ByteArray.trackId() = u32(if (this[0].toInt() == 1) 20 else 12)

    /** A box in memory. Only those that hold what is needed here are opened, all others stay as they are. */
    private class Node(val type: String, var data: ByteArray, var children: MutableList<Node>? = null) {
        operator fun get(vararg path: String): Node? = path.fold(this as Node?) { n, t -> n?.children?.firstOrNull { it.type == t } }
        /** "vide", "soun" or, for Sony's data, "rtmd". */
        fun kind(): String? = this["mdia", "minf", "stbl", "stsd"]?.data?.let { if (it.size >= 16) String(it, 12, 4, Charsets.ISO_8859_1) else null }?.takeIf { it == "rtmd" } ?: this["mdia", "hdlr"]?.data?.let { if (it.size >= 12) String(it, 8, 4, Charsets.ISO_8859_1) else null }
        fun bytes(): ByteArray {
            val inside = children?.fold(ByteArrayOutputStream()) { o, c -> o.write(c.bytes()); o }?.toByteArray() ?: data
            return ByteBuffer.allocate(8 + inside.size).putInt(8 + inside.size).put(type.toByteArray(Charsets.ISO_8859_1)).put(inside).array()
        }
        companion object {
            private val OPEN = setOf("moov", "trak", "mdia", "minf", "stbl", "edts", "tref")
            fun read(b: ByteArray, at: Int = 0, size: Int = b.size): Node {
                val head = if (b.u32(at) == 1L) 16 else 8; val type = String(b, at + 4, 4, Charsets.ISO_8859_1)
                if (type !in OPEN) return Node(type, b.copyOfRange(at + head, at + size))
                val inside = ArrayList<Node>(); var p = at + head
                while (p + 8 <= at + size) {
                    var n = b.u32(p); if (n == 1L) n = b.i64(p + 8) else if (n == 0L) n = (at + size - p).toLong()
                    if (n < 8 || p + n > at + size) throw IOException("a damaged box in $type")
                    inside += read(b, p, n.toInt()); p += n.toInt()
                }
                return Node(type, ByteArray(0), inside)
            }
        }
    }

    // ---- writing

    private fun write(f: SeekableByteChannel, b: ByteArray) { val o = ByteBuffer.wrap(b); while (o.hasRemaining()) f.write(o) }
    private fun ByteArray.put32(at: Int, v: Long) { for (i in 0..3) this[at + i] = (v shr (24 - 8 * i)).toByte() }
    private fun ByteArray.put64(at: Int, v: Long) { put32(at, v ushr 32); put32(at + 4, v) }

    private const val MOST_TRACK = 64L shl 20; private const val MOST_TEXT = 1L shl 20; private const val MOST_SAMPLES = 1L shl 32; private const val MOST_PICTURES = 5_000_000; private const val MOST_SAMPLE = 1 shl 20
}
