package app.scai.core.video

import android.graphics.Bitmap
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaMetadataRetriever
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.MediaDataSourceAdapter
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.inspector.MediaExtractorCompat
import app.scai.core.frames.Raster
import java.nio.ByteBuffer
import kotlin.math.abs

/** Looks at a finished video before anyone is told that it was saved. */
@OptIn(UnstableApi::class)
internal object MovieCheck {
    /** The picture at [timeUs], small; read by the phone, or by SCAI's own decoder if the phone cannot. */
    fun picture(f: WholeFile, timeUs: Long): Bitmap? = runCatching {
        val r = MediaMetadataRetriever()
        try { r.setDataSource(Bytes(f)); r.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST, SIDE, SIDE) } finally { r.release() }
    }.getOrNull() ?: runCatching { own(f, timeUs) }.getOrNull()

    private fun own(f: WholeFile, timeUs: Long): Bitmap? {
        val x = MediaExtractorCompat(DefaultExtractorsFactory(), DataSource.Factory { MediaDataSourceAdapter(Bytes(f), false) })
        try {
            x.setDataSource(android.net.Uri.EMPTY, 0); val i = (0 until x.trackCount).first { x.getTrackFormat(it).getString(android.media.MediaFormat.KEY_MIME)!!.startsWith("video/") }; x.selectTrack(i); x.seekTo(timeUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            val m = x.getTrackFormat(i); return MovieStill.read(x, m, MovieDecoders.kind(m.getString(android.media.MediaFormat.KEY_MIME)) ?: return null, null, SIDE)?.first
        } finally { x.release() }
    }

    /** How far two pictures of the same thing are apart, on average for a colour of a pixel, from 0 to 255. Fine detail does not count. */
    fun difference(a: Bitmap, b: Bitmap): Float {
        val w = 24; val h = 24; fun small(p: Bitmap) = IntArray(w * h).also { px -> Raster.scaled(p, w, h).getPixels(px, 0, w, 0, 0, w, h) }
        val x = small(a); val y = small(b); var sum = 0L
        for (i in x.indices) for (s in intArrayOf(0, 8, 16)) sum += abs((x[i] shr s and 255) - (y[i] shr s and 255))
        return sum.toFloat() / (x.size * 3)
    }

    private class Bytes(private val f: WholeFile) : MediaDataSource() {
        override fun getSize() = f.size()
        override fun readAt(at: Long, b: ByteArray, offset: Int, size: Int): Int = synchronized(f) { if (size == 0) 0 else { f.position(at); f.read(ByteBuffer.wrap(b, offset, size)) } }
        override fun close() {}
    }
    private const val SIDE = 320
}
