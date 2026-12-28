package app.scai.core.video

import android.media.MediaCodec
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Codec
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Fewer pictures per second: which ones stay, and their new, even times. */
internal class Pace(from: Double, private val to: Double) {
    private val slack = .5e6 / from; private var first = Long.MIN_VALUE; private var n = 0L

    /** The new time of the picture at [timeUs], or null when it is left out. Pictures must come in the order of showing. */
    fun keep(timeUs: Long): Long? {
        if (first == Long.MIN_VALUE) first = timeUs
        val t = (timeUs - first).toDouble(); if (t + slack <= n * 1e6 / to) return null
        // Where the recording itself has a gap, the numbers that fall into it are left out.
        n = maxOf(n, ((t + slack) * to / 1e6 - 1e-6).toLong())
        return first + (n++ * 1e6 / to).roundToLong()
    }

    companion object {
        /** 23.976, 29.97, 59.94 and 119.88 are 24, 30, 60 and 120 times 1000/1001. */
        fun drops(fps: Double) = abs(fps - fps.roundToInt()) > .005 && abs(fps * 1.001 - (fps * 1.001).roundToInt()) < .005

        /**
         * [wanted] pictures per second out of [from]: never more than there are. 59.94 gives 29.97 with every second picture and 14.99 with every fourth, so that they
         * follow each other evenly, and 23.98 as the rate of the cinema that belongs to it. 25 is always 25.
         */
        fun of(from: Double, wanted: Int?): Double = when {
            wanted == null || from <= 0 || wanted >= from - .01 -> from
            drops(from) && (most(from) % wanted == 0 || wanted % 24 == 0) -> wanted / 1.001
            else -> wanted.toDouble()
        }
        /** The largest number that can be chosen. */
        fun most(from: Double): Int = (if (drops(from)) from * 1.001 else from).roundToInt().coerceAtLeast(1)
    }
}

/** A decoder that hands on only the pictures that [pace] keeps. */
@OptIn(UnstableApi::class)
internal class PacedCodec(private val codec: Codec, private val pace: Pace) : Codec by codec {
    private var ready: MediaCodec.BufferInfo? = null
    // Kotlin does not hand on what has a body in the interface.
    override fun getMaxPendingFrameCount() = codec.maxPendingFrameCount
    override fun getOutputBufferInfo(): MediaCodec.BufferInfo? {
        ready?.let { return it }
        while (true) {
            val i = codec.outputBufferInfo ?: return null; val t = pace.keep(i.presentationTimeUs)
            if (t == null) codec.releaseOutputBuffer(false) else return MediaCodec.BufferInfo().also { it.set(i.offset, i.size, t, i.flags); ready = it }
        }
    }
    override fun releaseOutputBuffer(render: Boolean) { ready = null; codec.releaseOutputBuffer(render) }
    override fun releaseOutputBuffer(renderPresentationTimeUs: Long) { ready = null; codec.releaseOutputBuffer(renderPresentationTimeUs) }
}
