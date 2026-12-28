package app.scai.core.video

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLExt
import android.opengl.GLES20
import android.opengl.GLES30
import android.view.Surface
import java.io.Closeable
import java.nio.ByteBuffer

/**
 * Shows the pictures of [SoftDecoder] on a surface: joins brightness and colours of every pixel, from all bits of the video. Has its own
 * GL context and belongs to one thread, the one that creates it.
 */
internal class PlanePainter(surface: Surface, /** Size of the pictures as they are stored. */ val width: Int, val height: Int, /** Degrees that the picture must be turned to the right to stand upright. */ private val turn: Int = 0, /** Hands on ten bits of every colour instead of eight. */ private val deep: Boolean = false) : Closeable {
    private val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    private val context: android.opengl.EGLContext
    private val window: android.opengl.EGLSurface
    private val program: Int
    private val textures = IntArray(3)
    private var sizes = emptyList<Int>()

    init {
        val v = IntArray(2); check(EGL14.eglInitialize(display, v, 0, v, 1)) { "EGL" }
        val configs = arrayOfNulls<EGLConfig>(1); val n = IntArray(1)
        val bits = if (deep) 10 else 8
        val want = intArrayOf(EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT, EGL14.EGL_RED_SIZE, bits, EGL14.EGL_GREEN_SIZE, bits, EGL14.EGL_BLUE_SIZE, bits, EGL14.EGL_ALPHA_SIZE, if (deep) 2 else 8, EGL14.EGL_NONE)
        check(EGL14.eglChooseConfig(display, want, 0, configs, 0, 1, n, 0) && n[0] > 0) { "EGL configuration" }
        // Without this the surface would have the size that its owner gave it, and with Media3 that is one single pixel.
        (turn % 180 == 0).let { on -> check(size(surface, if (on) width else height, if (on) height else width) == 0) { "size of the surface" } }
        context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
        check(context != EGL14.EGL_NO_CONTEXT) { "EGL context: ${EGL14.eglGetError()}" }
        window = EGL14.eglCreateWindowSurface(display, configs[0], surface, intArrayOf(EGL14.EGL_NONE), 0)
        check(window != EGL14.EGL_NO_SURFACE) { "EGL surface: ${EGL14.eglGetError()}" }
        current()
        program = GLES20.glCreateProgram()
        for ((kind, text) in listOf(GLES20.GL_VERTEX_SHADER to CORNERS, GLES20.GL_FRAGMENT_SHADER to JOIN)) {
            val s = GLES20.glCreateShader(kind); GLES20.glShaderSource(s, text); GLES20.glCompileShader(s)
            GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, n, 0); check(n[0] != 0) { "shader: ${GLES20.glGetShaderInfoLog(s)}" }
            GLES20.glAttachShader(program, s); GLES20.glDeleteShader(s)
        }
        GLES20.glLinkProgram(program); GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, n, 0); check(n[0] != 0) { "program: ${GLES20.glGetProgramInfoLog(program)}" }
        GLES20.glGenTextures(3, textures, 0)
        for (t in textures) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t)
            for (p in intArrayOf(GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_TEXTURE_MAG_FILTER)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, p, GLES20.GL_NEAREST)
            for (p in intArrayOf(GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, p, GLES20.GL_CLAMP_TO_EDGE)
        }
    }

    private fun current() = check(EGL14.eglMakeCurrent(display, window, window, context)) { "EGL: ${EGL14.eglGetError()}" }

    /** Draws [p] and hands it on, to be shown at [timeNs]. */
    fun draw(p: SoftDecoder.Picture, timeNs: Long) {
        current(); GLES20.glUseProgram(program)
        val wide = p.bits > 8; val cw = p.width + p.halfX shr p.halfX; val ch = p.height + p.halfY shr p.halfY
        val now = listOf(p.width, p.height, cw, ch, if (wide) 2 else 1); val fresh = now != sizes; sizes = now
        for (i in 0..2) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + i); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[i])
            val w = if (i == 0) p.width else cw; val h = if (i == 0) p.height else ch
            // Two bytes of a number become the two colours of one texel; they are put together again in the shader without any loss.
            val inside = if (wide) GLES30.GL_RG8 else GLES30.GL_R8; val format = if (wide) GLES30.GL_RG else GLES30.GL_RED
            if (fresh) GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, inside, w, h, 0, format, GLES20.GL_UNSIGNED_BYTE, null)
            GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1); GLES20.glPixelStorei(GLES30.GL_UNPACK_ROW_LENGTH, p.strides[i] / (if (wide) 2 else 1))
            GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, w, h, format, GLES20.GL_UNSIGNED_BYTE, p.planes[i].position(0) as ByteBuffer)
            GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uPlane[$i]"), i)
        }
        GLES20.glPixelStorei(GLES30.GL_UNPACK_ROW_LENGTH, 0)
        val m = SoftDecoder.colours(p)
        fun at(name: String) = GLES20.glGetUniformLocation(program, name)
        GLES20.glUniform2f(at("uBytes"), 255f, 255f * 256f); GLES20.glUniform2i(at("uSize"), p.width, p.height); GLES20.glUniform2i(at("uColours"), cw, ch); GLES20.glUniform2i(at("uHalf"), p.halfX, p.halfY)
        GLES20.glUniform4fv(at("uTo"), 3, m, 0)
        GLES20.glUniform1f(at("uGrain"), if (wide && !deep) 1f / 255 else 0f)
        GLES20.glUniform1i(at("uLight"), when (p.transfer) { 18 -> 1; 16 -> 2; else -> 0 }); GLES20.glUniform1i(at("uTurn"), (turn / 90 % 4 + 4) % 4)
        val on = turn % 180 == 0; GLES20.glViewport(0, 0, if (on) p.width else p.height, if (on) p.height else p.width); GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        val e = GLES20.glGetError(); check(e == 0) { "GL error 0x${e.toString(16)}" }
        EGLExt.eglPresentationTimeANDROID(display, window, timeNs)
        check(EGL14.eglSwapBuffers(display, window)) { "EGL: ${EGL14.eglGetError()}" }
    }

    override fun close() {
        if (EGL14.eglMakeCurrent(display, window, window, context)) { GLES20.glDeleteTextures(3, textures, 0); GLES20.glDeleteProgram(program) }
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(display, window); EGL14.eglDestroyContext(display, context); EGL14.eglReleaseThread()
    }

    companion object {
        /** In the same library as [SoftDecoder]. */
        @JvmStatic private external fun size(surface: Surface, width: Int, height: Int): Int

        private const val CORNERS = """#version 300 es
void main() { gl_Position = vec4(float(gl_VertexID & 1) * 2.0 - 1.0, float(gl_VertexID >> 1) * 2.0 - 1.0, 0.0, 1.0); }"""

        /**
         * Colours lie on every second pixel from the left and, with 4:2:0, between two lines; what is between them is mixed, as decoders do it.
         * The grain of half a step hides the borders between two shades when ten bits become eight.
         * Light for an HDR screen (HLG, PQ) is brought to an ordinary one: white of paper stays white, brighter light is held back softly.
         */
        private const val JOIN = """#version 300 es
precision highp float; precision highp int; precision highp sampler2D;
uniform sampler2D uPlane[3]; uniform vec2 uBytes; uniform ivec2 uSize, uColours, uHalf; uniform vec4 uTo[3]; uniform float uGrain; uniform int uLight, uTurn;
out vec4 colour;
float v(vec4 t) { return dot(floor(t.rg * 255.0 + 0.5), vec2(1.0, uBytes.y / uBytes.x)); }
vec2 pair(ivec2 p) { p = clamp(p, ivec2(0), uColours - 1); return vec2(v(texelFetch(uPlane[1], p, 0)), v(texelFetch(uPlane[2], p, 0))); }
vec2 line(ivec2 p, int y) { if (uHalf.x == 0) return pair(ivec2(p.x, y)); int x = p.x >> 1; return (p.x & 1) == 0 ? pair(ivec2(x, y)) : (pair(ivec2(x, y)) + pair(ivec2(x + 1, y))) * 0.5; }
vec3 ordinary(vec3 c) {
  c = clamp(c, 0.0, 1.0); vec3 l;
  if (uLight == 1) { l = mix(c * c / 3.0, (exp((c - 0.55991073) / 0.17883277) + 0.28466892) / 12.0, step(0.5, c)); l *= pow(max(dot(l, vec3(0.2627, 0.678, 0.0593)), 1e-5), 0.2); l *= 1000.0 / 203.0; }
  else { vec3 p = pow(c, vec3(1.0 / 78.84375)); l = pow(max(p - 0.8359375, 0.0) / (18.8515625 - 18.6875 * p), vec3(1.0 / 0.1593017578125)) * 10000.0 / 203.0; }
  l = mat3(1.6605, -0.1246, -0.0182, -0.5876, 1.1329, -0.1006, -0.0728, -0.0083, 1.1187) * l;
  float m = max(max(l.r, l.g), max(l.b, 1e-5)); float k = m <= 0.75 ? m : 0.75 + 0.25 * (1.0 - exp((0.75 - m) / 0.25)); l = max(l * k / m, 0.0);
  return mix(l * 12.92, 1.055 * pow(max(l, 1e-6), vec3(1.0 / 2.4)) - 0.055, step(0.0031308, l));
}
void main() {
  ivec2 at = ivec2(gl_FragCoord.xy); ivec2 far = uSize - 1; at.y = ((uTurn & 1) == 0 ? far.y : far.x) - at.y;
  ivec2 p = uTurn == 0 ? at : uTurn == 1 ? ivec2(at.y, far.y - at.x) : uTurn == 2 ? far - at : ivec2(far.x - at.y, at.x);
  vec2 c;
  if (uHalf.y == 0) c = line(p, p.y); else { int y = p.y >> 1; c = (p.y & 1) == 0 ? line(p, y) * 0.75 + line(p, y - 1) * 0.25 : line(p, y) * 0.75 + line(p, y + 1) * 0.25; }
  vec4 all = vec4(v(texelFetch(uPlane[0], p, 0)), c, 1.0);
  vec3 rgb = vec3(dot(uTo[0], all), dot(uTo[1], all), dot(uTo[2], all));
  if (uLight != 0) rgb = ordinary(rgb);
  float grain = fract(52.9829189 * fract(dot(vec2(p), vec2(0.06711056, 0.00583715)))) - 0.5;
  colour = vec4(rgb + grain * uGrain, 1.0);
}"""
    }
}
