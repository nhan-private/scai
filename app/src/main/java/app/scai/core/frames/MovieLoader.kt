package app.scai.core.frames

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.media.AudioFormat
import android.media.MediaCodecInfo.CodecProfileLevel
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.inspector.MediaExtractorCompat
import app.scai.core.camera.MediaKind
import app.scai.core.error.UserFacingException
import app.scai.core.log.ScaiLog
import app.scai.core.media.M2tsDataSource
import app.scai.core.video.Mp4Index
import app.scai.core.video.MovieSource
import app.scai.core.video.MovieStill
import app.scai.core.video.SoftDecoder
import java.io.FileInputStream
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** What a video is made of; its upright size stands in [FramePhoto]. */
data class Movie(
    val millis: Long,
    /** Pictures per second. */
    val fps: Double,
    /** Bits per second of the picture alone. */
    val bitrate: Long,
    val mime: String, val bytes: Long,
    /** Light for an HDR screen: HLG, or PQ with [pq]. */
    val hdr: Boolean = false, val pq: Boolean = false,
    val tenBit: Boolean = false,
    /** 1 = 4:2:0, 2 = 4:2:2, 3 = 4:4:4, 0 = not known. */
    val chroma: Int = 1,
    /** Every picture stands for itself (All-Intra). */
    val intra: Boolean = false,
    /** Too unusual for the phone's own decoder: SCAI reads it on the processor. */
    val soft: Boolean = false,
    /** For example "audio/raw"; null for a video without sound. */
    val sound: String? = null,
    val channels: Int = 0, val soundBitrate: Long = 0,
    /** Bits of one value of uncompressed sound. */
    val soundBits: Int = 16,
    val soundTracks: Int = 1,
    /** Holds what a Sony camera noted for every picture. */
    val camera: Boolean = false,
    /** An MP4 or QuickTime file, whose tracks can be copied as they are. */
    val indexed: Boolean = true,
    /** How many pictures there are; 0 = not known. */
    val pictures: Int = 0,
    /** The moment that [FramePhoto.small] shows, in microseconds. */
    val stillAt: Long = 0,
)

/** Opens videos for framing: one still picture for the screen, and what the file says about itself. The file is only ever read. */
@OptIn(UnstableApi::class)
class MovieLoader(private val context: Context) {
    private val resolver: ContentResolver = context.contentResolver

    fun isMovie(uri: Uri, name: String): Boolean = runCatching { resolver.getType(uri) }.getOrNull().let { t -> t?.startsWith("video/") == true || (t == null || t == "application/octet-stream" || t == "application/mxf") && MediaKind.fromName(name) == MediaKind.VIDEO }

    /** What the recording says about camera, lens, exposure and time, without opening the picture. */
    fun details(uri: Uri): PhotoInfo = details(uri, null)

    private fun details(uri: Uri, r: MediaMetadataRetriever?): PhotoInfo {
        val own = runCatching { resolver.openFileDescriptor(uri, "r")?.use { f -> FileInputStream(f.fileDescriptor).use { MovieDetails(it.channel).read() } } }
            .onFailure { ScaiLog.w("Frames", "Recording data: ${it.javaClass.simpleName}: ${it.message}") }.getOrNull() ?: PhotoInfo()
        fun with(m: MediaMetadataRetriever): PhotoInfo {
            val place = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION)?.let(::place)
            return own.copy(taken = own.taken ?: m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)?.let(::date), latitude = place?.first, longitude = place?.second)
        }
        return runCatching { if (r != null) with(r) else retriever(uri, "") { with(it) } }.getOrDefault(own)
    }

    fun open(uri: Uri, name: String, long: Int = FramePhoto.SMALL): FramePhoto = try { MovieSource.open(context, uri, name).use { read(it, name, long) } }
        catch (e: UserFacingException) { throw e } catch (e: Exception) { ScaiLog.w("Frames", "$name: ${e.javaClass.simpleName}: ${e.message}"); throw UserFacingException(UNREADABLE) }

    private fun read(m: MovieSource, name: String, long: Int): FramePhoto {
        val v = m.index?.video; if (v != null && v.entry in RAW) throw UserFacingException(IS_RAW)
        val x = m.extractor(); val tracks: List<MediaFormat>; val still: Still?; val soft: Boolean
        try {
            tracks = (0 until x.trackCount).map(x::getTrackFormat); val at = tracks.indexOfFirst { it.mime().startsWith("video/") }; if (at < 0) throw UserFacingException(UNREADABLE)
            val f = tracks[at]; x.selectTrack(at)
            // The picture in the middle of the video, which is also the one that a gallery shows.
            val millis = millis(v, f); x.seekTo(millis * 500, MediaExtractorCompat.SEEK_TO_CLOSEST_SYNC); val moment = max(0L, x.sampleTime)
            val kind = v?.coding?.kind ?: when (f.mime()) { MediaFormat.MIMETYPE_VIDEO_AVC -> SoftDecoder.Kind.AVC; MediaFormat.MIMETYPE_VIDEO_HEVC -> SoftDecoder.Kind.HEVC; else -> null }
            val own = v?.coding?.unusual == true
            val phone = if (own) null else runCatching { retriever(m.uri, name) { r -> r.still(moment, long) } }.onFailure { ScaiLog.w("Frames", "$name: ${it.javaClass.simpleName}: ${it.message}") }.getOrNull()
            // That Android's reader gave no picture can have other causes than the video: a busy phone, or an Android that refuses ten bits there.
            soft = own || phone == null && !decodes(f); still = phone?.let { Still(it, moment) } ?: kind?.takeIf { SoftDecoder.available }?.let { k -> MovieStill.read(x, f, k, v?.entry?.takeIf { _ -> k == SoftDecoder.Kind.PRORES }, long)?.let { (b, t) -> Still(b, t) } }
        } finally { x.release() }
        if (still == null) throw UserFacingException(UNREADABLE)
        val f = tracks.first { it.mime().startsWith("video/") }; val a = tracks.firstOrNull { it.mime().startsWith("audio/") }; val s = m.index?.sounds?.firstOrNull()
        val turned = f.int(MediaFormat.KEY_ROTATION) % 180 != 0; var w = f.int(MediaFormat.KEY_WIDTH); var h = f.int(MediaFormat.KEY_HEIGHT)
        if (turned) w = h.also { h = w }
        if (w <= 0 || h <= 0) { w = still.picture.width; h = still.picture.height }
        // Some recordings store narrower pixels than they show (1440 × 1080 for 16:9); the still picture has the right shape.
        val shape = still.picture.width.toFloat() / still.picture.height; if (abs(w.toFloat() / h / shape - 1) > .02f) w = (h * shape).roundToInt()
        val millis = millis(v, f); val bytes = m.read { it.size() } ?: runCatching { resolver.openAssetFileDescriptor(m.uri, "r")?.use { it.length } }.getOrNull() ?: 0L
        val details = details(m.uri)
        val transfer = f.int(MediaFormat.KEY_COLOR_TRANSFER); val pq = transfer == MediaFormat.COLOR_TRANSFER_ST2084; val hdr = pq || transfer == MediaFormat.COLOR_TRANSFER_HLG
        val pcm = a?.mime() == "audio/raw" || a == null && s != null && Mp4Index.uncompressed(s.entry); val channels = a?.int(MediaFormat.KEY_CHANNEL_COUNT) ?: s?.channels ?: 0; val rate = a?.int(MediaFormat.KEY_SAMPLE_RATE) ?: 0
        val bits = when (a?.int(MediaFormat.KEY_PCM_ENCODING)) { AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24; AudioFormat.ENCODING_PCM_32BIT, AudioFormat.ENCODING_PCM_FLOAT -> 32; else -> if (s != null && pcm && s.channels > 0 && s.rate > 0) (s.bitrate.toDouble() / s.channels / s.rate).roundToInt().coerceIn(8, 64) else 16 }
        val heard = s?.bitrate ?: if (pcm) channels.toLong() * rate * bits else if (a != null) 256_000L else 0L
        // Without an index of its own (AVCHD) the numbers are what Android finds out.
        val fps = v?.fps?.takeIf { it > 0 } ?: runCatching { f.getNumber(MediaFormat.KEY_FRAME_RATE)?.toDouble() }.getOrNull()?.takeIf { it > 0 } ?: runCatching { retriever(m.uri, name) { r -> (r.number(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT) ?: 0L) * 1000.0 / max(1L, millis) } }.getOrNull() ?: 0.0
        val bitrate = v?.bitrate?.takeIf { it > 0 } ?: if (millis > 0) max(0L, bytes * 8000 / millis - heard) else 0L
        val mime = if (v?.coding?.kind == SoftDecoder.Kind.PRORES) PRORES else f.mime()
        val movie = Movie(millis, fps, bitrate, mime, bytes, hdr, pq, hdr || (v?.coding?.bits ?: 8) > 8 || tenBit(mime, f.int(MediaFormat.KEY_PROFILE)), v?.coding?.chroma ?: 1, v?.intra == true, soft,
            // Media3 has no name for some kinds of sound in QuickTime files; they can still be copied as they are.
            a?.mime() ?: s?.let { if (pcm && bits != 16) "audio/raw" else "audio/x-unknown" }, channels, heard, bits, m.index?.sounds?.size ?: 1, m.index?.camera == true, m.index != null, v?.pictures ?: 0, still.at)
        return FramePhoto(m.uri.toString(), name, still.picture, w, h, details, movie = movie)
    }

    private class Still(val picture: Bitmap, val at: Long)
    /** Whether the phone says that it has a decoder for this kind of video in this size; how fast that one is does not matter for making a file. */
    private fun decodes(f: MediaFormat): Boolean = runCatching {
        val q = MediaFormat.createVideoFormat(f.mime(), f.int(MediaFormat.KEY_WIDTH), f.int(MediaFormat.KEY_HEIGHT)); f.int(MediaFormat.KEY_PROFILE).takeIf { it > 0 }?.let { q.setInteger(MediaFormat.KEY_PROFILE, it) }
        MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(q) != null
    }.getOrDefault(false)
    private fun millis(v: Mp4Index.Video?, f: MediaFormat): Long = v?.seconds?.takeIf { it > 0 }?.let { (it * 1000).toLong() } ?: (f.long(MediaFormat.KEY_DURATION) / 1000)

    private fun MediaMetadataRetriever.still(at: Long, long: Int): Bitmap? {
        val b = runCatching { getScaledFrameAtTime(at, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, long, long) }.getOrNull()
            ?: runCatching { getFrameAtTime(at, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) }.getOrNull() ?: runCatching { frameAtTime }.getOrNull() ?: return null
        val f = FramePhoto.fits(b.width, b.height, long)
        // Also brings an HDR picture into the colours of the screen.
        return if (f >= 1f && b.config == Bitmap.Config.ARGB_8888 && b.colorSpace?.isSrgb != false) b else Raster.scaled(b, max(1, (b.width * f).roundToInt()), max(1, (b.height * f).roundToInt()))
    }

    private fun <T> retriever(uri: Uri, name: String, use: (MediaMetadataRetriever) -> T): T {
        val r = MediaMetadataRetriever()
        try {
            val ts = if (isTs(name)) ts(uri) else null
            if (ts != null) r.setDataSource(ts) else r.setDataSource(context, uri)
            return use(r)
        } finally { runCatching { r.release() } }
    }

    /** AVCHD has packets of 192 bytes, which Android's own reader does not know. */
    private fun ts(uri: Uri): M2tsDataSource? = resolver.openFileDescriptor(uri, "r")?.let { f -> android.os.ParcelFileDescriptor.AutoCloseInputStream(f).channel.let { c -> runCatching { M2tsDataSource.open(c) }.getOrNull() ?: null.also { runCatching { c.close() } } } }

    companion object {
        const val UNREADABLE = "The file is damaged, was cut off while recording, or has a format that neither the phone nor SCAI can read, such as MXF."
        const val IS_RAW = "RAW video has to be developed on a computer first, for example to ProRes 422 or H.265."
        const val PRORES = "video/prores"
        /** ProRes RAW, Blackmagic RAW, REDCODE and Canon's Cinema RAW Light. */
        private val RAW = setOf("aprn", "aprh", "brxq", "brst", "brvn", "brs2", "brxh", "CRAW", "REDC")

        internal fun isTs(name: String) = name.substringAfterLast('.', "").lowercase() in setOf("mts", "m2ts")
        private fun MediaMetadataRetriever.number(key: Int): Long? = extractMetadata(key)?.toLongOrNull()
        private fun MediaFormat.mime(): String = getString(MediaFormat.KEY_MIME).orEmpty()
        private fun MediaFormat.int(key: String): Int = runCatching { getInteger(key) }.getOrDefault(0)
        private fun MediaFormat.long(key: String): Long = runCatching { getLong(key) }.getOrDefault(0L)

        private fun tenBit(mime: String, profile: Int): Boolean = when (mime) {
            MediaFormat.MIMETYPE_VIDEO_AVC -> profile == CodecProfileLevel.AVCProfileHigh10 || profile == CodecProfileLevel.AVCProfileHigh422
            MediaFormat.MIMETYPE_VIDEO_HEVC -> profile == CodecProfileLevel.HEVCProfileMain10 || profile == CodecProfileLevel.HEVCProfileMain10HDR10 || profile == CodecProfileLevel.HEVCProfileMain10HDR10Plus
            else -> false
        }

        /** "20260917T061503.000Z", always in universal time; a file without a date says 1904 or 1970. */
        internal fun date(s: String, zone: ZoneId = ZoneId.systemDefault()): LocalDateTime? = runCatching {
            LocalDateTime.parse(s.substringBefore('.').removeSuffix("Z"), DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss", Locale.US)).atZone(ZoneOffset.UTC).withZoneSameInstant(zone).toLocalDateTime()
        }.getOrNull()?.takeIf { it.year > 1990 }

        /** "+10.7626+106.6602/" */
        internal fun place(s: String): Pair<Double, Double>? = Regex("^([+-]\\d+(?:\\.\\d+)?)([+-]\\d+(?:\\.\\d+)?)").find(s)?.let { m ->
            val la = m.groupValues[1].toDouble(); val lo = m.groupValues[2].toDouble(); if (abs(la) <= 90 && abs(lo) <= 180 && (la != 0.0 || lo != 0.0)) la to lo else null
        }
    }
}
