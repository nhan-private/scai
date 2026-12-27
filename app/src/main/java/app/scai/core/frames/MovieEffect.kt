package app.scai.core.frames

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram

/** The frame as an effect for Android's video library (Media3): the player on the screen and the file that is saved use the same drawing. */
@OptIn(UnstableApi::class)
internal class MovieEffect(private val sheet: MovieSheet, /** With more than eight bits per colour, see [app.scai.core.video.DeepColour]. */ private val deep: Boolean = false, /** Gets the moment of every finished picture, in microseconds. */ private val drawn: (Long) -> Unit = {}) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram = Shader(sheet, useHdr, useHdr || deep, drawn)

    private class Shader(private val sheet: MovieSheet, hdr: Boolean, fine: Boolean, private val drawn: (Long) -> Unit) : BaseGlShaderProgram(fine, 1) {
        private val gl = MovieGl(sheet, hdr, fine)
        private var w = 0; private var h = 0
        override fun configure(inputWidth: Int, inputHeight: Int): Size { w = inputWidth; h = inputHeight; return Size(sheet.width, sheet.height) }
        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) { try { gl.draw(inputTexId, w, h); drawn(presentationTimeUs) } catch (e: RuntimeException) { throw VideoFrameProcessingException(e, presentationTimeUs) } }
        override fun release() { super.release(); gl.close() }
    }
}
