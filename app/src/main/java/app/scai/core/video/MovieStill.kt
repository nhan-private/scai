package app.scai.core.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.inspector.MediaExtractorCompat
import app.scai.core.frames.FramePhoto
import app.scai.core.frames.Raster
import app.scai.core.log.ScaiLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/** One picture of a video that the phone's own decoder does not know, read by SCAI's. */
@OptIn(UnstableApi::class)
internal object MovieStill {
    /** A picture of 4K needs 70 MB for a moment, and a page of the library asks for a dozen of them at once. */
    private val one = Mutex()

    /**
     * The middle of a video in a format that phones show in wrong colours or not at all (4:2:2, 4:4:4, ProRes: what an FX30 records in 10 bits);
     * null for every other video, of which Android makes a good picture itself, unless [any] is set: Android was asked and gave none.
     * At most [long] pixels at its longer side.
     */
    suspend fun poster(context: Context, uri: Uri, name: String, long: Int, any: Boolean = false): Bitmap? = if (!SoftDecoder.available) null else try {
        MovieSource.open(context, uri, name).use { m ->
            val v = m.index?.video
            if (!any && v?.coding?.unusual != true) null else one.withLock {
                val x = m.extractor()
                try {
                    val at = (0 until x.trackCount).firstOrNull { x.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/") }
                    val f = at?.let(x::getTrackFormat); val kind = if (v != null) v.coding.kind else MovieDecoders.kind(f?.getString(MediaFormat.KEY_MIME))
                    if (f == null || kind == null) null else {
                        val half = v?.let { (it.seconds * 500_000).toLong() } ?: runCatching { f.getLong(MediaFormat.KEY_DURATION) / 2 }.getOrDefault(0L)
                        x.selectTrack(at); x.seekTo(half, MediaExtractorCompat.SEEK_TO_CLOSEST_SYNC)
                        read(x, f, kind, v?.entry?.takeIf { kind == SoftDecoder.Kind.PRORES }, long)?.first
                    }
                } finally { x.release() }
            }
        }
    } catch (e: CancellationException) { throw e } catch (e: Throwable) { ScaiLog.w("Video", "$name: small picture: ${e.javaClass.simpleName}: ${e.message}"); null }

    /** The next picture from where [x] stands, which must be a key picture of the chosen track; at most [long] pixels at its longer side, upright. With its time in microseconds. */
    fun read(x: MediaExtractorCompat, f: MediaFormat, kind: SoftDecoder.Kind, entry: String?, long: Int): Pair<Bitmap, Long>? {
        val w = f.getInteger(MediaFormat.KEY_WIDTH); val h = f.getInteger(MediaFormat.KEY_HEIGHT)
        // One thread: more of them would each want a picture before the first one comes out.
        SoftDecoder(kind, setup(f), w, h, tag(entry), threads = 1, matrix = matrix(f), transfer = transfer(f)).use { d ->
            val room = ByteBuffer.allocateDirect(max(1 shl 20, runCatching { f.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) }.getOrDefault(0) + 1024).coerceAtLeast(w * h * 2)).order(ByteOrder.nativeOrder())
            for (n in 0 until 40) {
                room.clear(); val size = x.readSampleData(room, 0)
                if (size < 0) d.finish() else { room.position(0).limit(size); d.send(room, size, x.sampleTime); x.advance() }
                d.next()?.let { return picture(d, it, long, runCatching { f.getInteger(MediaFormat.KEY_ROTATION) }.getOrDefault(0)) to it.timeUs }
                if (size < 0) return null
            }
        }
        return null
    }

    private fun picture(d: SoftDecoder, p: SoftDecoder.Picture, long: Int, turn: Int): Bitmap {
        val all = ByteBuffer.allocateDirect(p.width * p.height * 4).order(ByteOrder.LITTLE_ENDIAN); d.rgba(p, all); all.rewind()
        val b = Bitmap.createBitmap(p.width, p.height, Bitmap.Config.ARGB_8888); b.setHasAlpha(false); val row = IntArray(p.width); val from = all.asIntBuffer()
        for (y in 0 until p.height) { from.get(row); for (i in row.indices) { val v = row[i]; row[i] = 255 shl 24 or (v and 255 shl 16) or (v and 0xFF00) or (v shr 16 and 255) }; b.setPixels(row, 0, p.width, 0, y, p.width, 1) }
        val s = FramePhoto.fits(p.width, p.height, long); val small = if (s >= 1f) b else Raster.scaled(b, max(1, (p.width * s).roundToInt()), max(1, (p.height * s).roundToInt())).also { b.recycle() }
        if (p.transfer == 18 || p.transfer == 16) ordinary(small, p.transfer == 16)
        return if (turn % 360 == 0) small else Bitmap.createBitmap(small, 0, 0, small.width, small.height, Matrix().apply { postRotate(turn.toFloat()) }, true)
    }

    /** From light for an HDR screen to an ordinary one, with the same rule as [PlanePainter]. */
    private fun ordinary(b: Bitmap, pq: Boolean) {
        val px = IntArray(b.width); val light = FloatArray(256) { i -> val c = i / 255f; if (pq) pq(c) else if (c <= .5f) c * c / 3 else (exp((c - .55991073f) / .17883277f) + .28466892f) / 12 }
        for (y in 0 until b.height) {
            b.getPixels(px, 0, px.size, 0, y, px.size, 1)
            for (i in px.indices) {
                val c = px[i]; var r = light[c shr 16 and 255]; var g = light[c shr 8 and 255]; var l = light[c and 255]
                val k = if (pq) 1f else max(.2627f * r + .678f * g + .0593f * l, 1e-5f).pow(.2f) * 1000 / 203; r *= k; g *= k; l *= k
                val r2 = 1.6605f * r - .5876f * g - .0728f * l; val g2 = -.1246f * r + 1.1329f * g - .0083f * l; val b2 = -.0182f * r - .1006f * g + 1.1187f * l
                val m = max(max(r2, g2), max(b2, 1e-5f)); val to = (if (m <= .75f) m else .75f + .25f * (1 - exp((.75f - m) / .25f))) / m
                px[i] = 255 shl 24 or (byte(r2 * to) shl 16) or (byte(g2 * to) shl 8) or byte(b2 * to)
            }
            b.setPixels(px, 0, px.size, 0, y, px.size, 1)
        }
    }
    private fun pq(c: Float): Float { val p = c.pow(1 / 78.84375f); return (max(p - .8359375f, 0f) / (18.8515625f - 18.6875f * p)).pow(1 / .1593017578125f) * 10000 / 203 }
    private fun byte(l: Float): Int { val v = l.coerceIn(0f, 1f); return ((if (v <= .0031308f) v * 12.92f else 1.055f * v.pow(1 / 2.4f) - .055f) * 255 + .5f).toInt() }

    /** The parameter sets, one after the other. */
    fun setup(f: MediaFormat): ByteArray? = listOf("csd-0", "csd-1", "csd-2").mapNotNull { k -> f.getByteBuffer(k)?.duplicate()?.let { b -> ByteArray(b.remaining()).also(b::get) } }.takeIf { it.isNotEmpty() }?.reduce(ByteArray::plus)
    /** The four letters of the format as a number, the first one lowest. */
    fun tag(entry: String?): Int = entry?.foldIndexed(0) { i, n, c -> n or (c.code shl (8 * i)) } ?: 0
    private fun matrix(f: MediaFormat) = when (runCatching { f.getInteger(MediaFormat.KEY_COLOR_STANDARD) }.getOrDefault(0)) { MediaFormat.COLOR_STANDARD_BT709 -> 1; MediaFormat.COLOR_STANDARD_BT2020 -> 9; MediaFormat.COLOR_STANDARD_BT601_NTSC, MediaFormat.COLOR_STANDARD_BT601_PAL -> 6; else -> SoftDecoder.NOT_SAID }
    private fun transfer(f: MediaFormat) = when (runCatching { f.getInteger(MediaFormat.KEY_COLOR_TRANSFER) }.getOrDefault(0)) { MediaFormat.COLOR_TRANSFER_HLG -> 18; MediaFormat.COLOR_TRANSFER_ST2084 -> 16; else -> SoftDecoder.NOT_SAID }
}
