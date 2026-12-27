package app.scai.core.video

import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.Metadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.container.MdtaMetadataEntry
import androidx.media3.container.Mp4LocationData
import androidx.media3.container.Mp4OrientationData
import androidx.media3.container.XmpData
import androidx.media3.muxer.BufferInfo
import androidx.media3.muxer.Mp4Muxer
import androidx.media3.muxer.Muxer
import androidx.media3.muxer.SeekableMuxerOutput
import com.google.common.collect.ImmutableList
import java.io.FileDescriptor
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.channels.SeekableByteChannel

/** An open file for reading and writing at any place. Java's own channels for a descriptor can each do only one of both. The descriptor stays open; it belongs to whoever opened it. */
internal class WholeFile(val fd: FileDescriptor) : SeekableByteChannel {
    private val from = FileInputStream(fd); private val to = FileOutputStream(fd); private var at = 0L
    override fun read(b: ByteBuffer): Int = from.channel.read(b, at).also { if (it > 0) at += it }
    override fun write(b: ByteBuffer): Int { val n = b.remaining(); while (b.hasRemaining()) at += to.channel.write(b, at); return n }
    override fun position() = at
    override fun position(n: Long) = apply { at = n }
    override fun size() = from.channel.size()
    override fun truncate(n: Long) = apply { to.channel.truncate(n); if (at > n) at = n }
    override fun isOpen() = true
    override fun close() {}
    /** Everything written so far is on the storage and not only in memory. */
    fun sync() = fd.sync()
}

/** Media3's writer of MP4 files, for a file that is already open. The place where the recording was made is not written. */
@OptIn(UnstableApi::class)
internal class MovieWriter(private val file: WholeFile) : Muxer.Factory {
    override fun create(path: String): Muxer = Into(Mp4Muxer.Builder(Output(file)).build())
    override fun getSupportedSampleMimeTypes(type: Int): ImmutableList<String> = Media3.getSupportedSampleMimeTypes(type)
    override fun supportsWritingNegativeTimestampsInEditList() = true

    private class Into(private val m: Mp4Muxer) : Muxer {
        override fun addTrack(f: Format): Int = m.addTrack(f).also { if (MimeTypes.isVideo(f.sampleMimeType)) m.addMetadataEntry(Mp4OrientationData(f.rotationDegrees)) }
        override fun writeSampleData(track: Int, b: ByteBuffer, info: BufferInfo) = m.writeSampleData(track, b, info)
        override fun addMetadataEntry(e: Metadata.Entry) { if (e !is Mp4LocationData && e !is XmpData && !(e is MdtaMetadataEntry && "location" in e.key.lowercase())) runCatching { m.addMetadataEntry(e) } }
        override fun close() = m.close()
    }
    private class Output(private val f: WholeFile) : SeekableMuxerOutput {
        override fun write(b: ByteBuffer) = f.write(b)
        override fun getPosition() = f.position()
        override fun setPosition(at: Long) { f.position(at) }
        override fun getSize() = f.size()
        override fun truncate(n: Long) { f.truncate(n) }
        override fun isOpen() = true
        override fun close() {}
    }
    private companion object { val Media3 = androidx.media3.transformer.InAppMp4Muxer.Factory() }
}
