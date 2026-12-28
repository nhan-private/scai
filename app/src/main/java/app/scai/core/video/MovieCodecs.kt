package app.scai.core.video

import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaCodecInfo.CodecProfileLevel
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.metrics.LogSessionId
import android.os.Build
import android.view.Surface
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.util.MediaFormatUtil
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.AudioEncoderSettings
import androidx.media3.transformer.Codec
import androidx.media3.transformer.DefaultCodec
import androidx.media3.transformer.DefaultDecoderFactory
import androidx.media3.transformer.DefaultEncoderFactory
import app.scai.core.log.ScaiLog
import kotlin.math.max
import kotlin.math.roundToInt

/** The decoder for a video: the phone's own one, or with [soft] SCAI's, which keeps ten bits if [deep]. With [pace] some pictures are left out. */
@OptIn(UnstableApi::class)
internal class MovieDecoders(context: Context, private val source: MovieSource, private val soft: Boolean, private val deep: Boolean, private val pace: () -> Pace?) : Codec.DecoderFactory {
    private val phone = DefaultDecoderFactory.Builder(context).setEnableDecoderFallback(true).setListener { name, errors -> errors.forEach { ScaiLog.w("Video", "Decoder before $name: ${it.message}") } }.build()

    override fun createForAudioDecoding(format: Format, id: LogSessionId?): Codec = phone.createForAudioDecoding(format, id)
    override fun createForVideoDecoding(format: Format, surface: Surface, toSdr: Boolean, id: LogSessionId?): Codec {
        val c = if (soft) soft(format, surface) else phone.createForVideoDecoding(format, surface, toSdr, id)
        ScaiLog.i("Video", "Decoder ${c.name}: ${Format.toLogString(format)}")
        return pace()?.let { PacedCodec(c, it) } ?: c
    }

    private fun soft(f: Format, surface: Surface): Codec {
        val v = source.index?.video; val prores = v?.coding?.kind == SoftDecoder.Kind.PRORES
        val kind = if (prores) SoftDecoder.Kind.PRORES else kind(f.sampleMimeType) ?: throw IllegalArgumentException("no software decoder for ${f.sampleMimeType}")
        val setup = f.initializationData.takeIf { it.isNotEmpty() && !prores }?.reduce(ByteArray::plus)
        return SoftCodec(f, kind, setup, if (prores) MovieStill.tag(v.entry) else 0, v?.largest ?: 0, deep, surface)
    }

    companion object {
        fun kind(mime: String?) = when (mime) { MediaFormat.MIMETYPE_VIDEO_AVC -> SoftDecoder.Kind.AVC; MediaFormat.MIMETYPE_VIDEO_HEVC -> SoftDecoder.Kind.HEVC; else -> null }
    }
}

/** What a video encoder is asked for. */
internal class Order(
    val encoder: Encoder, val bitrate: Int, val fps: Double, val intra: Boolean, val hdr: Boolean, /** Ordinary colours with ten bits. */ val deep: Boolean,
    /** Only what every encoder understands; for a second try. */
    val plain: Boolean,
    /** Use the whole bitrate; see [app.scai.core.frames.MoviePlan.exact]. */
    val exact: Boolean,
    /** SCAI's own decoder reads the video. */
    val soft: Boolean,
)

/** Sets up exactly the encoder that was planned, instead of leaving size, bitrate and choice to Media3. */
@OptIn(UnstableApi::class)
internal class MovieEncoders(private val context: Context, private val order: Order, private val sound: Int?) : Codec.EncoderFactory {
    private val audio = DefaultEncoderFactory.Builder(context).apply { sound?.let { setRequestedAudioEncoderSettings(AudioEncoderSettings.Builder().setBitrate(it).build()) } }.build()

    override fun createForAudioEncoding(format: Format, id: LogSessionId?): Codec = audio.createForAudioEncoding(format, id)
    override fun audioNeedsEncoding() = sound != null
    override fun videoNeedsEncoding() = true

    override fun createForVideoEncoding(format: Format, id: LogSessionId?): Codec {
        val o = order; val f = format.buildUpon().setSampleMimeType(o.encoder.mime).setFrameRate(o.fps.toFloat()).setAverageBitrate(o.bitrate).build()
        val m = MediaFormatUtil.createMediaFormatFromFormat(f); val can = capabilities(o.encoder)
        m.setInteger(MediaFormat.KEY_BIT_RATE, o.bitrate); m.setInteger(MediaFormat.KEY_FRAME_RATE, max(1, o.fps.roundToInt()))
        m.setFloat(MediaFormat.KEY_I_FRAME_INTERVAL, if (o.intra) 0f else 1f)
        m.setInteger(MediaFormat.KEY_COLOR_FORMAT, if (o.hdr || o.deep) MediaCodecInfo.CodecCapabilities.COLOR_Format32bitABGR2101010 else MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
        // All-Intra gets the same number of bits for every picture, as in the camera. Otherwise difficult pictures may take more than easy ones.
        val mode = if (o.intra) MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR else MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR
        if (can?.encoderCapabilities?.isBitrateModeSupported(mode) == true) m.setInteger(MediaFormat.KEY_BITRATE_MODE, mode)
        // By itself an encoder stops at some fineness and leaves the rest of the bitrate unused. Here it may go down to the finest one.
        if (o.exact && !o.plain && Build.VERSION.SDK_INT >= 31 && can?.isFeatureSupported(MediaCodecInfo.CodecCapabilities.FEATURE_QpBounds) == true) m.setInteger(MediaFormat.KEY_VIDEO_QP_MIN, 1)
        val hevc = o.encoder.mime == MediaFormat.MIMETYPE_VIDEO_HEVC
        // The best kind of the format that the encoder has, with its highest level: a low level would forbid a high bitrate.
        val wish = if (o.hdr) (if (f.colorInfo?.colorTransfer == C.COLOR_TRANSFER_ST2084) CodecProfileLevel.HEVCProfileMain10HDR10 else CodecProfileLevel.HEVCProfileMain10) else if (o.deep) CodecProfileLevel.HEVCProfileMain10 else if (hevc) CodecProfileLevel.HEVCProfileMain else CodecProfileLevel.AVCProfileHigh
        if (!o.plain) can?.profileLevels?.filter { it.profile == wish }?.maxOfOrNull { it.level }?.let { m.setInteger(MediaFormat.KEY_PROFILE, wish); m.setInteger(MediaFormat.KEY_LEVEL, it) } else if (o.hdr || o.deep) m.setInteger(MediaFormat.KEY_PROFILE, wish)
        // Not in real time: as well as the encoder can, however long it takes.
        if (!o.plain) m.setInteger(MediaFormat.KEY_PRIORITY, 1)
        // The colours that SCAI's own decoder hands over are right, so the file must say how this encoder counts them. A phone's decoder may err in the same way as its encoder, which evens out.
        if (o.soft && !o.hdr && EncoderColours.byOldRule(o.encoder.name, m, o.deep, careful = o.plain)) EncoderColours.note(m)
        ScaiLog.i("Video", "Encoder ${o.encoder.name}: ${f.width}x${f.height} ${o.bitrate / 1000} kbps ${"%.3f".format(o.fps)} fps${if (o.intra) " all-intra" else ""}${if (o.hdr) " HDR" else if (o.deep) " 10-bit" else ""}${if (o.plain) " (plain)" else ""}")
        return DefaultCodec(context, f, m, o.encoder.name, false, null)
    }

    private fun capabilities(e: Encoder) = runCatching { MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.first { it.name == e.name }.getCapabilitiesForType(e.mime) }.getOrNull()
}
