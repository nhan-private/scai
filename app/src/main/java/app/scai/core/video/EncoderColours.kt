package app.scai.core.video

import android.media.MediaCodec
import android.media.MediaFormat
import android.opengl.EGL14
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.os.SystemClock
import android.view.Surface
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.UnstableApi
import app.scai.core.log.ScaiLog
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlin.math.abs

/**
 * Finds out how an encoder counts. From red, green and blue it works out brightness and colour by one of two rules, BT.709 or BT.601, and
 * notes in the file which one it was. SCAI asks for BT.709. The encoder of Android 10 that runs on the processor uses BT.601 all the same
 * and still notes BT.709: a green of 216 became 182 in every player. So the encoder gets a few green pictures first, and SCAI's decoder
 * looks at the numbers that come out. If they follow BT.601, the file is marked as BT.601, and its colours are right again.
 */
@OptIn(UnstableApi::class)
internal object EncoderColours {
    /** For each of the two tries. A phone needs a fraction of a second; an overloaded one that encodes on its processor has taken twelve. */
    private const val PATIENCE = 20_000L
    private val known = HashMap<String, Pair<Boolean?, Boolean?>>()

    /** Whether the encoder [name] uses BT.601 although [format] asks for BT.709; [deep] for ten bits. False when that cannot be found out. With [careful] both tries must say so. */
    fun byOldRule(name: String, format: MediaFormat, deep: Boolean, careful: Boolean = false): Boolean {
        if (!SoftDecoder.available) return false
        val key = listOf(name, format.getInteger(MediaFormat.KEY_WIDTH), format.getInteger(MediaFormat.KEY_HEIGHT), deep).joinToString()
        val (first, second) = synchronized(known) { known[key] } ?: tries(name, format, deep).also { synchronized(known) { known[key] = it } }
        return verdict(first, second, careful)
    }

    /** What the encoder does as asked for, and whether it still does so when the file is marked as BT.601. Null for a try that was not ready in time. */
    private fun tries(name: String, format: MediaFormat, deep: Boolean): Pair<Boolean?, Boolean?> {
        val first = AtomicReference<Boolean?>(null); val second = AtomicReference<Boolean?>(null)
        fun one(f: MediaFormat) = runCatching { green(name, f, deep)?.let(::isOld) }.getOrElse { ScaiLog.w("Video", "Colours of $name: ${it.javaClass.simpleName}: ${it.message}"); false }
        // On a thread of its own: the one that asks may be in the middle of drawing the video.
        thread(name = "encoder-colours", isDaemon = true) { first.set(one(format)); if (first.get() == true) second.set(one(MediaFormat(format).also(::note))) }.join(PATIENCE * 2)
        return first.get() to second.get()
    }

    /** The first try says how the encoder counts, the second one that the other mark changes nothing. If only that is not ready in time, the first one decides, unless one has to be [careful]. */
    fun verdict(first: Boolean?, second: Boolean?, careful: Boolean) = first == true && (second == true || second == null && !careful)

    /** Marks a video as BT.601. The variant for 625 lines has practically the same red, green and blue as BT.709; only the rule is another one. */
    fun note(m: MediaFormat) {
        m.setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT601_PAL); m.setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
        m.setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
    }

    /** Pure green is 145, 54, 34 by BT.601 and 173, 42, 26 by BT.709. */
    fun isOld(v: FloatArray?): Boolean {
        fun off(vararg to: Float) = to.indices.sumOf { abs(v!![it] - to[it]).toDouble() }
        return v != null && off(145f, 54f, 34f) < 16 && off(173f, 42f, 26f) > 32
    }

    /** What the encoder [name] makes of pure green: brightness and the two colours, from 0 to 255. */
    private fun green(name: String, format: MediaFormat, deep: Boolean): FloatArray? {
        val w = format.getInteger(MediaFormat.KEY_WIDTH); val h = format.getInteger(MediaFormat.KEY_HEIGHT); val kind = MovieDecoders.kind(format.getString(MediaFormat.KEY_MIME)) ?: return null
        val codec = MediaCodec.createByCodecName(name)
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); val surface = codec.createInputSurface()
            try {
                codec.start(); paint(surface, w, h, deep); codec.signalEndOfInputStream(); val (setup, pictures) = coded(codec)
                return middle(kind, w, h, setup, pictures).also { v -> ScaiLog.i("Video", "Colours of $name: green is ${v?.joinToString { "%.0f".format(java.util.Locale.ROOT, it) }} with standard ${format.getInteger(MediaFormat.KEY_COLOR_STANDARD)}") }
            } finally { surface.release() }
        } finally { codec.release() }
    }

    /** Three green pictures, drawn in the way in which Media3 draws the video. */
    private fun paint(surface: Surface, w: Int, h: Int, deep: Boolean) {
        val display = GlUtil.getDefaultEglDisplay()
        try {
            val context = GlUtil.createEglContext(EGL14.EGL_NO_CONTEXT, display, 2, if (deep) GlUtil.EGL_CONFIG_ATTRIBUTES_RGBA_1010102 else GlUtil.EGL_CONFIG_ATTRIBUTES_RGBA_8888)
            var window: EGLSurface? = null
            try {
                window = GlUtil.createEglSurface(display, surface, if (deep) C.COLOR_TRANSFER_HLG else C.COLOR_TRANSFER_SDR, true); GlUtil.focusEglSurface(display, context, window, w, h)
                for (n in 0L..2L) { GLES20.glClearColor(0f, 1f, 0f, 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT); EGLExt.eglPresentationTimeANDROID(display, window, n * 40_000_000); EGL14.eglSwapBuffers(display, window) }
            } finally { GlUtil.destroyEglContext(display, context); GlUtil.destroyEglSurface(display, window) }
        } finally { GlUtil.terminate(display) }
    }

    /** What the encoder writes: its parameter sets, and the pictures. */
    private fun coded(codec: MediaCodec): Pair<ByteArray, List<ByteArray>> {
        val info = MediaCodec.BufferInfo(); var setup = ByteArray(0); val pictures = ArrayList<ByteArray>(); val until = SystemClock.elapsedRealtime() + PATIENCE
        while (SystemClock.elapsedRealtime() < until) {
            val i = codec.dequeueOutputBuffer(info, 50_000); if (i < 0) continue
            val data = codec.getOutputBuffer(i)?.takeIf { info.size > 0 }?.let { b -> b.position(info.offset); ByteArray(info.size).also { b.get(it) } }; codec.releaseOutputBuffer(i, false)
            if (data != null) { if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) setup += data else pictures += data }
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
        }
        return setup to pictures
    }

    /** The three numbers in the middle of the first picture, from 0 to 255. */
    fun middle(kind: SoftDecoder.Kind, w: Int, h: Int, setup: ByteArray, pictures: List<ByteArray>): FloatArray? = SoftDecoder(kind, setup.takeIf { it.isNotEmpty() }, w, h, threads = 1).use { d ->
        fun read(p: SoftDecoder.Picture) = FloatArray(3) { i ->
            val x = p.width / 2 shr (if (i == 0) 0 else p.halfX); val y = p.height / 2 shr (if (i == 0) 0 else p.halfY); val line = y * p.strides[i]
            if (p.bits > 8) (p.planes[i].getShort(line + x * 2).toInt() and 0xFFFF) / (1 shl (p.bits - 8)).toFloat() else (p.planes[i].get(line + x).toInt() and 255).toFloat()
        }
        for (data in pictures) { val b = ByteBuffer.allocateDirect(data.size); b.put(data); b.flip(); d.send(b, data.size, 0); d.next()?.let { return@use read(it) } }
        d.finish(); d.next()?.let(::read)
    }
}
