package app.scai.core.video

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLES30
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.GlObjectsProvider
import androidx.media3.common.GlTextureInfo
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.DefaultGlObjectsProvider

/**
 * Lets Media3 keep ten bits of every colour in a video that is not HDR, above all in S-Log3. Media3 works with eight as soon as a video is no HDR one,
 * and a flat picture that is graded later would show steps in the sky. Here every picture in between gets numbers with sixteen bits, and the encoder
 * gets ten. The colours themselves stay the values that they are.
 */
@OptIn(UnstableApi::class)
internal class DeepColour : GlObjectsProvider {
    private val own = DefaultGlObjectsProvider()

    override fun createEglContext(display: EGLDisplay, version: Int, attributes: IntArray): EGLContext = own.createEglContext(display, version, GlUtil.EGL_CONFIG_ATTRIBUTES_RGBA_1010102)
    /** For Media3 HLG only means "ten bits" here; to an encoder's surface it says nothing about the light. */
    override fun createEglSurface(display: EGLDisplay, surface: Any, transfer: Int, encoder: Boolean): EGLSurface = own.createEglSurface(display, surface, C.COLOR_TRANSFER_HLG, true)
    override fun createFocusedPlaceholderEglSurface(context: EGLContext, display: EGLDisplay): EGLSurface = own.createFocusedPlaceholderEglSurface(context, display)

    override fun createBuffersForTexture(texture: Int, width: Int, height: Int): GlTextureInfo {
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES30.GL_RGBA16F, width, height, 0, GLES20.GL_RGBA, GLES30.GL_HALF_FLOAT, null); GlUtil.checkGlError()
        return own.createBuffersForTexture(texture, width, height)
    }

    override fun release(display: EGLDisplay) = own.release(display)

    companion object {
        /** Whether this phone's graphics chip can draw onto surfaces with ten bits per colour at all. */
        val possible: Boolean by lazy {
            runCatching {
                val d = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY); val v = IntArray(2); val n = IntArray(1)
                EGL14.eglInitialize(d, v, 0, v, 1) && EGL14.eglChooseConfig(d, GlUtil.EGL_CONFIG_ATTRIBUTES_RGBA_1010102, 0, arrayOfNulls<EGLConfig>(1), 0, 1, n, 0) && n[0] > 0
            }.getOrDefault(false)
        }
    }
}
