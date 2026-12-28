package app.scai.core.frames

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Clock
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.DefaultVideoFrameProcessor
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExoPlayerAssetLoader
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import app.scai.core.camera.MediaKind
import app.scai.core.error.UserFacingException
import app.scai.core.log.ScaiLog
import app.scai.core.transfer.MediaWriter
import app.scai.core.transfer.TransferManager
import app.scai.core.video.CameraData
import app.scai.core.video.DeepColour
import app.scai.core.video.MovieCheck
import app.scai.core.video.MovieDecoders
import app.scai.core.video.MovieEncoders
import app.scai.core.video.MovieSettings
import app.scai.core.video.MovieSource
import app.scai.core.video.MovieWriter
import app.scai.core.video.Mp4Index
import app.scai.core.video.Order
import app.scai.core.video.Pace
import app.scai.core.video.PhoneEncoders
import app.scai.core.video.SoftDecoder
import app.scai.core.video.WholeFile
import app.scai.settings.TransferSettings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max

/** Writes a framed video as a new MP4 file. The recording itself is only read. */
@OptIn(UnstableApi::class)
class MovieExporter(private val context: Context, private val renderer: FrameRenderer, private val writer: MediaWriter, private val settings: () -> TransferSettings) {
    /** What was really written, read from the finished file. */
    class Saved internal constructor(val uri: Uri, val name: String, val place: String, val width: Int, val height: Int, val bytes: Long, val bitrate: Long, val fps: Double, val mime: String, val intra: Boolean, /** The settings of the camera went along. */ val camera: Boolean, internal val notes: Set<MoviePlan.Note>, val tenBit: Boolean = false, /** What was announced before. */ internal val planned: MoviePlan? = null) {
        /** Where the file is less than what was announced, because this phone refused something on the way. */
        internal val less: Set<MoviePlan.Note> get() = planned?.let { p ->
            buildSet {
                if (mime != p.encoder.mime) add(MoviePlan.Note.CODEC)
                for (n in listOf(MoviePlan.Note.HDR, MoviePlan.Note.BITS)) if (n in notes && n !in p.notes) add(n)
                if (p.intra && !intra) add(MoviePlan.Note.INTRA)
                if (p.exact && bitrate < p.bitrate * .9) add(MoviePlan.Note.BITRATE)
            }
        }.orEmpty()
    }

    internal fun plan(photo: FramePhoto, style: FrameStyle, wishes: MovieSettings): MoviePlan? = MoviePlan.of(photo.movie!!, photo.width, photo.height, renderer.compose(photo, style), wishes, PhoneEncoders)

    /** One way to do it. When something in this phone refuses, [next] gives another one. */
    private class Way(val plan: MoviePlan, val soft: Boolean, val hdr: Boolean, val plain: Boolean = false, val deep: Boolean = plan.deep)

    /** [progress]: the finished part, from 0 to 1. */
    suspend fun save(photo: FramePhoto, style: FrameStyle, wishes: MovieSettings, progress: (Float) -> Unit): Saved {
        val m = photo.movie ?: throw IllegalArgumentException("no video"); val first = plan(photo, style, wishes) ?: throw UserFacingException(NO_ENCODER)
        val to = settings(); writer.availableBytes(to)?.let { free -> if (free < first.bytes + first.bytes / 10 + ROOM) throw UserFacingException(FULL) }
        val name = photo.name.substringBeforeLast('.').take(100) + "_SCAI.mp4"
        val target = writer.create(to, name, MediaKind.VIDEO, photo.info.taken?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli())
        var temp: File? = null
        try {
            // Straight into its place, if that can be written like a file on a disk; otherwise by way of a copy.
            val fd = target.open() ?: File.createTempFile("movie", ".mp4", context.cacheDir).let { temp = it; ParcelFileDescriptor.open(it, ParcelFileDescriptor.MODE_READ_WRITE) }
            val made = fd.use { MovieSource.open(context, Uri.parse(photo.key), photo.name).use { source -> write(source, photo, m, style, first, wishes, WholeFile(it.fileDescriptor), progress) } }
            temp?.let { t -> target.output.use { o -> t.inputStream().use { it.copyTo(o, 1 shl 20) } } }
            val stored = target.storedSize(); if (stored >= 0 && stored != made.bytes) throw UserFacingException(TransferManager.NOT_WRITTEN)
            return Saved(target.publish(), name, target.label, made.width, made.height, made.bytes, made.bitrate, made.fps, made.mime, made.intra, made.camera, made.notes, made.tenBit, first)
        } catch (e: Throwable) { target.abort(); throw e } finally { temp?.delete() }
    }

    internal class Made(val width: Int, val height: Int, val bytes: Long, val bitrate: Long, val fps: Double, val mime: String, val intra: Boolean, val camera: Boolean, val notes: Set<MoviePlan.Note>, val tenBit: Boolean)

    internal suspend fun write(source: MovieSource, photo: FramePhoto, m: Movie, style: FrameStyle, first: MoviePlan, wishes: MovieSettings, file: WholeFile, progress: (Float) -> Unit): Made {
        var way = Way(first, m.soft, first.hdr); var tries = 0
        while (true) {
            currentCoroutineContext().ensureActive(); progress(0f); file.truncate(0); file.position(0)
            val plan = way.plan; val sheet = renderer.movie(photo, style, plan.fit)
            val problem: Throwable? = try {
                run(source, sheet, m, way, file) { progress(it * .98f) }
                val extra = source.read { CameraData.copy(it, file, m.camera && wishes.cameraData, plan.sound == MoviePlan.Sound.COPIED) }
                if (plan.sound == MoviePlan.Sound.COPIED && (extra?.sounds ?: 0) == 0) throw UserFacingException(TransferManager.INCOMPLETE)
                file.sync()
                val v = check(file, photo, m, style, plan) ?: return made(file, plan, way, extra?.text == true || (extra?.pictures ?: 0) > 0)
                IllegalStateException(v)
            } catch (e: ExportException) { e } catch (e: UserFacingException) { throw e } finally { sheet.recycle() }
            currentCoroutineContext().ensureActive()
            ScaiLog.w("Video", "Attempt ${++tries}: ${problem?.let { "${(it as? ExportException)?.errorCodeName ?: it.javaClass.simpleName}: ${it.message} ${it.cause ?: ""}" }}")
            way = next(way, problem, m)?.takeIf { tries < 6 } ?: throw UserFacingException(if (problem is ExportException) reason(problem) else DIFFERENT)
        }
    }

    /** What to do differently after [e]: read with SCAI's own decoder, ask the encoder for less, take another encoder, leave HDR out. */
    private fun next(w: Way, e: Throwable?, m: Movie): Way? {
        val code = (e as? ExportException)?.errorCode ?: 0
        val canSoft = !w.soft && SoftDecoder.available && MovieDecoders.kind(m.mime) != null
        if (code in 2000..2999 || code in 7000..7999) return null
        if (code in 3000..3999) return if (canSoft) Way(w.plan, true, false, w.plain, w.deep) else null
        if (code in 4000..4999) {
            if (w.deep) return Way(w.plan, w.soft, w.hdr, w.plain, false)
            if (!w.plain) return Way(w.plan, w.soft, w.hdr, true, false)
            val other = PhoneEncoders.of(w.plan.encoder.mime).plus(PhoneEncoders.of(MimeTypes.VIDEO_H264)).dropWhile { it.name != w.plan.encoder.name }.drop(1).firstOrNull { it.takes(w.plan.fit.w, w.plan.fit.h) } ?: return if (w.hdr) Way(w.plan, w.soft, false, false, false) else null
            return Way(w.plan.with(other), w.soft, false)
        }
        // Drawing failed or the result looks wrong: without HDR or the additional bits first, then with SCAI's own decoder.
        if (w.hdr || w.deep) return Way(w.plan, w.soft, false, w.plain, false)
        return if (canSoft) Way(w.plan, true, false, w.plain, false) else null
    }

    private suspend fun run(source: MovieSource, sheet: MovieSheet, m: Movie, way: Way, file: WholeFile, progress: (Float) -> Unit) {
        val thread = HandlerThread("movie").apply { start() }; val work = Handler(thread.looper).asCoroutineDispatcher(); val p = way.plan
        try {
            withContext(work) {
                val end = CompletableDeferred<ExportResult>(); val whole = max(1L, m.millis * 1000); val job = currentCoroutineContext()
                val pace = { if (p.fps < m.fps - .01) Pace(m.fps, p.fps) else null }
                val t = Transformer.Builder(context)
                    .setAssetLoaderFactory(ExoPlayerAssetLoader.Factory(context, MovieDecoders(context, source, way.soft, way.deep, pace), Clock.DEFAULT, source.media()))
                    .setEncoderFactory(MovieEncoders(context, Order(p.encoder, p.bitrate, p.fps, p.intra, way.hdr, way.deep, way.plain, p.exact, way.soft), if (p.sound == MoviePlan.Sound.AAC) MoviePlan.SOUND else null))
                    .setMuxerFactory(MovieWriter(file)).setVideoMimeType(p.encoder.mime).apply { if (p.sound == MoviePlan.Sound.AAC) setAudioMimeType(MimeTypes.AUDIO_AAC) }
                    // On the processor one large picture can take seconds, and the first one waits for several.
                    .apply { if (way.deep) setVideoFrameProcessorFactory(DefaultVideoFrameProcessor.Factory.Builder().setGlObjectsProvider(DeepColour()).build()) }
                    .setMaxDelayBetweenMuxerSamplesMs(120_000).setUsePlatformDiagnostics(false).setLooper(thread.looper)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(c: Composition, r: ExportResult) { end.complete(r) }
                        override fun onError(c: Composition, r: ExportResult, e: ExportException) { end.completeExceptionally(e) }
                    }).build()
                val item = EditedMediaItem.Builder(source.item()).setRemoveAudio(p.sound == MoviePlan.Sound.NONE || p.sound == MoviePlan.Sound.COPIED)
                    .setEffects(Effects(emptyList(), listOf(MovieEffect(sheet, way.deep) { at -> if (job.isActive) progress((at.toFloat() / whole).coerceIn(0f, 1f)) }))).build()
                val c = Composition.Builder(EditedMediaItemSequence.Builder(item).build())
                    .setHdrMode(if (!m.hdr || way.hdr) Composition.HDR_MODE_KEEP_HDR else if (way.soft) Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_MEDIACODEC else Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL).build()
                var done = false
                try { t.start(c, "scai"); val r = end.await(); done = true; ScaiLog.i("Video", "Written: ${r.width}x${r.height}, ${r.videoFrameCount} pictures, ${r.averageVideoBitrate / 1000} kbps, ${r.approximateDurationMs} ms") }
                // Nothing may write to the file any more when it is closed.
                finally { if (!done) withContext(NonCancellable) { runCatching { t.cancel() } } }
            }
        } finally { thread.quitSafely() }
    }

    /** Null when the finished file is complete and shows what the preview showed. */
    private fun check(file: WholeFile, photo: FramePhoto, m: Movie, style: FrameStyle, p: MoviePlan): String? {
        val v = Mp4Index.read(file)?.video ?: throw UserFacingException(TransferManager.INCOMPLETE)
        if (v.width.toLong() * v.height != p.fit.w.toLong() * p.fit.h) return "size ${v.width}x${v.height} instead of ${p.fit.w}x${p.fit.h}"
        val wanted = if (p.fps < m.fps - .01) m.millis / 1000.0 * p.fps else m.pictures.toDouble()
        if (wanted > 0 && v.pictures < wanted * .98 - 3) { ScaiLog.w("Video", "${v.pictures} pictures instead of $wanted"); throw UserFacingException(TransferManager.INCOMPLETE) }
        val now = MovieCheck.picture(file, m.stillAt) ?: return "the finished video cannot be read"
        val should = renderer.preview(photo, style, 160, 160); val off = MovieCheck.difference(should, now)
        ScaiLog.i("Video", "Check: ${v.pictures} pictures, difference to the preview $off")
        return if (off > MOST_DIFFERENT) "difference to the preview: $off" else null
    }

    private fun made(file: WholeFile, p: MoviePlan, way: Way, camera: Boolean): Made {
        val v = Mp4Index.read(file)!!.video!!; val turned = p.fit.w < p.fit.h; val notes = p.notes.toMutableSet()
        if (way.soft) notes += MoviePlan.Note.SOFT; if (p.hdr && !way.hdr) notes += MoviePlan.Note.HDR; if (p.deep && v.coding.bits < 10) notes += MoviePlan.Note.BITS; if (MoviePlan.Note.INTRA !in notes && p.intra && !v.intra) notes += MoviePlan.Note.INTRA
        return Made(if (turned) minOf(v.width, v.height) else max(v.width, v.height), if (turned) max(v.width, v.height) else minOf(v.width, v.height), file.size(), v.bitrate, v.fps, if (v.coding.kind == SoftDecoder.Kind.HEVC) MimeTypes.VIDEO_H265 else MimeTypes.VIDEO_H264, v.intra, camera, notes, v.coding.bits >= 10)
    }

    private fun reason(e: ExportException) = when (e.errorCode) { in 2000..2999 -> UNREADABLE; in 3000..3999 -> MovieLoader.UNREADABLE; in 7000..7999 -> TransferManager.NOT_WRITTEN; else -> NO_ENCODER }

    companion object {
        const val NO_ENCODER = "This phone could not encode the video. Choose a smaller size or H.264, then try again."
        const val FULL = "The phone does not have enough free space for this video. Free some space, or choose a lower bitrate."
        const val UNREADABLE = "The video could not be read to the end. Check whether it plays, then try again."
        const val DIFFERENT = "The saved video did not look like the preview, so SCAI deleted it. Choose H.264 or a smaller size, then try again."
        private const val ROOM = 100L shl 20
        private const val MOST_DIFFERENT = 28f
    }
}
