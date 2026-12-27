package app.scai.core.video

import android.media.MediaCodec
import android.view.Surface
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.transformer.Codec
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** [SoftDecoder] in the shape that Media3 expects of a decoder: coded pictures in, shown pictures on [surface]. */
@OptIn(UnstableApi::class)
internal class SoftCodec(private val format: Format, kind: SoftDecoder.Kind, setup: ByteArray?, tag: Int, /** Bytes of the largest coded picture; 0 = not known. */ largest: Int, private val deep: Boolean, private val surface: Surface) : Codec {
    private val decoder = format.colorInfo.let { c ->
        SoftDecoder(kind, setup, format.width, format.height, tag, matrix = c?.colorSpace?.takeIf { it != Format.NO_VALUE }?.let(ColorInfo::colorSpaceToIsoMatrixCoefficients) ?: SoftDecoder.NOT_SAID,
            transfer = when (c?.colorTransfer) { C.COLOR_TRANSFER_HLG -> 18; C.COLOR_TRANSFER_ST2084 -> 16; else -> SoftDecoder.NOT_SAID })
    }
    private var painter: PlanePainter? = null
    private val input = ByteBuffer.allocateDirect(maxOf(format.maxInputSize, largest).takeIf { it > 0 }?.plus(1024) ?: ROOM).order(ByteOrder.nativeOrder())
    private val info = MediaCodec.BufferInfo()
    private var picture: SoftDecoder.Picture? = null
    /** Time of the coded picture in [input] that the decoder could not take yet. */
    private var waiting: Long? = null
    private var fed = false

    override fun getConfigurationFormat() = format
    override fun getName() = "SCAI ${SoftDecoder.version ?: ""}".trim()
    override fun getInputSurface(): Surface = throw UnsupportedOperationException()
    override fun getMaxPendingFrameCount() = 1

    override fun maybeDequeueInputBuffer(b: DecoderInputBuffer): Boolean {
        push(); if (fed || waiting != null) return false
        input.clear(); b.data = input
        return true
    }

    override fun queueInputBuffer(b: DecoderInputBuffer) {
        if (b.isEndOfStream) { fed = true; decoder.finish() }
        else b.data?.takeIf { it.hasRemaining() }?.let { waiting = b.timeUs; push() }
        b.data = null
    }
    private fun push() { waiting?.let { if (decoder.send(input, input.remaining(), it)) waiting = null } }

    override fun signalEndOfInputStream() = throw UnsupportedOperationException()
    override fun getInputFormat() = format
    /** Already in the colours of an ordinary screen, see [PlanePainter]. */
    override fun getOutputFormat(): Format = format.buildUpon().setColorInfo(ColorInfo.SDR_BT709_LIMITED).build()
    override fun getOutputBuffer(): ByteBuffer? = throw UnsupportedOperationException()

    override fun getOutputBufferInfo(): MediaCodec.BufferInfo? {
        val p = picture ?: decoder.next()?.also { picture = it; push() } ?: return null
        info.set(0, 1, p.timeUs, if (p.key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
        return info
    }

    override fun releaseOutputBuffer(render: Boolean) { if (render) picture?.let { show(it, it.timeUs) }; picture = null }
    override fun releaseOutputBuffer(renderPresentationTimeUs: Long) { picture?.let { show(it, renderPresentationTimeUs) }; picture = null }
    private fun show(p: SoftDecoder.Picture, timeUs: Long) {
        // A surface keeps the size that it had when the painter began.
        painter?.takeIf { it.width != p.width || it.height != p.height }?.let { it.close(); painter = null }
        (painter ?: PlanePainter(surface, p.width, p.height, format.rotationDegrees, deep).also { painter = it }).draw(p, timeUs * 1000)
    }

    override fun isEnded() = decoder.ended && picture == null
    override fun release() { picture = null; painter?.close(); painter = null; decoder.close() }

    private companion object { const val ROOM = 16 shl 20 }
}
