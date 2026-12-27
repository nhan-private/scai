package app.scai.core.video

import android.content.Context
import android.media.MediaDataSource
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.MediaDataSourceAdapter
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.inspector.MediaExtractorCompat
import app.scai.core.log.ScaiLog
import app.scai.core.media.M2tsDataSource
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * A video on this phone, only for reading. Two kinds of files are put right on the way, without a copy: AVCHD has four more bytes in every packet,
 * and the name of ProRes in the index is replaced by one that Media3's reader does not skip; what it really is stands in [index].
 */
@OptIn(UnstableApi::class)
internal class MovieSource private constructor(private val context: Context, val uri: Uri, private val file: MediaDataSource?, private val channel: FileChannel?, val index: Mp4Index?) : Closeable {
    /** Null for a file that has no name of its own on this phone. */
    fun <T> read(f: (FileChannel) -> T): T? = channel?.let { c -> synchronized(c) { f(c) } }

    private val data: DataSource.Factory = file?.let { f -> DataSource.Factory { MediaDataSourceAdapter(f, false) } } ?: DefaultDataSource.Factory(context)
    /** For Media3's player and exporter. */
    fun media(): MediaSource.Factory = DefaultMediaSourceFactory(data, DefaultExtractorsFactory()).setEnableClippingInMediaPeriod(true)
    fun item(): MediaItem = MediaItem.fromUri(uri)
    /** Reads the coded pictures one by one. */
    fun extractor(): MediaExtractorCompat = MediaExtractorCompat(DefaultExtractorsFactory(), data).also { it.setDataSource(uri, 0) }

    override fun close() { runCatching { file?.close() }; runCatching { channel?.close() } }

    /** The bytes of a file with four of them replaced. */
    private class Renamed(private val c: FileChannel, private val at: Long, private val name: ByteArray) : MediaDataSource() {
        override fun getSize() = c.size()
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            val n = c.read(ByteBuffer.wrap(buffer, offset, size), position); if (at < 0) return n
            for (i in name.indices) { val o = at + i - position; if (o in 0 until n) buffer[offset + o.toInt()] = name[i] }
            return n
        }
        override fun close() {}
    }

    companion object {
        fun open(context: Context, uri: Uri, name: String): MovieSource {
            val fd = runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull() ?: return MovieSource(context, uri, null, null, null)
            val c = ParcelFileDescriptor.AutoCloseInputStream(fd).channel
            return try {
                c.position(c.position()); of(context, uri, c, name)
            } catch (e: Exception) { // a stream from another app that cannot be read from any place
                ScaiLog.w("Video", "$name: read as a stream: ${e.javaClass.simpleName}: ${e.message}"); runCatching { c.close() }; MovieSource(context, uri, null, null, null)
            }
        }

        internal fun of(context: Context, uri: Uri, c: FileChannel, name: String): MovieSource {
            if (name.substringAfterLast('.', "").lowercase() in setOf("mts", "m2ts")) M2tsDataSource.open(c)?.let { return MovieSource(context, uri, it, c, null) }
            val i = runCatching { Mp4Index.read(c) }.onFailure { ScaiLog.w("Video", "$name: index: ${it.javaClass.simpleName}: ${it.message}") }.getOrNull()
            val prores = i?.video?.takeIf { it.coding.kind == SoftDecoder.Kind.PRORES }
            return MovieSource(context, uri, Renamed(c, prores?.entryAt ?: -1, "H263".toByteArray()), c, i)
        }
    }
}
