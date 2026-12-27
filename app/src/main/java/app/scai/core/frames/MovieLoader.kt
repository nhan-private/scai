package app.scai.core.frames

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodecInfo.CodecProfileLevel
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import app.scai.core.camera.MediaKind
import app.scai.core.error.UserFacingException
import app.scai.core.log.ScaiLog
import app.scai.core.media.M2tsDataSource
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
    val fps: Float,
    /** Bits per second of the picture alone. */
    val bitrate: Long,
    val mime: String, val bytes: Long,
    /** HLG or PQ. */
    val hdr: Boolean,
    val tenBit: Boolean,
    /** For example "audio/raw"; null for a video without sound. */
    val sound: String?,
    val channels: Int,
)

/** Opens videos for framing: one still picture for the screen, and what the file says about itself. The file is only ever read. */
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

    fun open(uri: Uri, name: String, long: Int = FramePhoto.SMALL): FramePhoto {
        var video: MediaFormat? = null; var audio: MediaFormat? = null
        try {
            val x = MediaExtractor()
            try {
                val ts = if (isTs(name)) ts(uri) else null
                if (ts != null) x.setDataSource(ts) else x.setDataSource(context, uri, null)
                for (i in 0 until x.trackCount) x.getTrackFormat(i).let { f ->
                    val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (video == null && mime.startsWith("video/")) video = f else if (audio == null && mime.startsWith("audio/")) audio = f
                }
            } finally { x.release() }
        } catch (e: Exception) { ScaiLog.w("Frames", "$name: ${e.javaClass.simpleName}: ${e.message}") }
        val v = video ?: throw UserFacingException(UNREADABLE)
        return try {
            retriever(uri, name) { r ->
                val millis = r.number(MediaMetadataRetriever.METADATA_KEY_DURATION) ?: (v.long(MediaFormat.KEY_DURATION) / 1000)
                val still = still(r, millis, long) ?: throw UserFacingException(UNREADABLE)
                val turned = (r.number(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) ?: 0L) % 180 != 0L
                var w = v.int(MediaFormat.KEY_WIDTH); var h = v.int(MediaFormat.KEY_HEIGHT)
                if (turned) w = h.also { h = w }
                if (w <= 0 || h <= 0) { w = still.width; h = still.height }
                // Some recordings store narrower pixels than they show (1440 × 1080 for 16:9); the still picture has the right shape.
                val shape = still.width.toFloat() / still.height; if (abs(w.toFloat() / h / shape - 1) > .02f) w = (h * shape).roundToInt()
                val bytes = runCatching { resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } }.getOrNull() ?: 0L
                val frames = r.number(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)
                val fps = if (frames != null && frames > 1 && millis > 0) frames * 1000f / millis else runCatching { v.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }.getOrNull() ?: 0f
                val a = audio; val sound = a?.getString(MediaFormat.KEY_MIME); val channels = a?.int(MediaFormat.KEY_CHANNEL_COUNT) ?: 0
                val all = r.number(MediaMetadataRetriever.METADATA_KEY_BITRATE) ?: if (millis > 0) bytes * 8000 / millis else 0L
                val heard = if (sound == "audio/raw") channels.toLong() * (a?.int(MediaFormat.KEY_SAMPLE_RATE) ?: 0) * 16 else 0L
                val transfer = v.int(MediaFormat.KEY_COLOR_TRANSFER); val hdr = transfer == MediaFormat.COLOR_TRANSFER_HLG || transfer == MediaFormat.COLOR_TRANSFER_ST2084
                val mime = v.getString(MediaFormat.KEY_MIME).orEmpty()
                val movie = Movie(millis, fps, max(0L, all - heard), mime, bytes, hdr, hdr || tenBit(mime, v.int(MediaFormat.KEY_PROFILE)), sound, channels)
                FramePhoto(uri.toString(), name, still, w, h, details(uri, r), movie = movie)
            }
        } catch (e: UserFacingException) { throw e } catch (e: Exception) { ScaiLog.w("Frames", "$name: ${e.javaClass.simpleName}: ${e.message}"); throw UserFacingException(UNREADABLE) }
    }

    /** The picture in the middle of the video, which is also the one that a gallery shows. */
    private fun still(r: MediaMetadataRetriever, millis: Long, long: Int): Bitmap? {
        val at = millis * 500 // half the length, in microseconds
        val b = runCatching { r.getScaledFrameAtTime(at, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, long, long) }.getOrNull()
            ?: runCatching { r.getFrameAtTime(at, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) }.getOrNull() ?: runCatching { r.frameAtTime }.getOrNull() ?: return null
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
        const val UNREADABLE = "This phone cannot open the video: it has no decoder for this format. That is common with 4:2:2 10-bit, All-Intra and MXF recordings. Use the proxy file, or record in 4:2:0."

        internal fun isTs(name: String) = name.substringAfterLast('.', "").lowercase() in setOf("mts", "m2ts")
        private fun MediaMetadataRetriever.number(key: Int): Long? = extractMetadata(key)?.toLongOrNull()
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
