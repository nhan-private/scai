package app.scai.core.frames

import android.graphics.Bitmap
import android.graphics.RectF
import android.opengl.GLES20
import android.opengl.GLES30
import android.opengl.GLUtils
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Puts one picture of a video into its frame with the phone's graphics chip: first everything that moves, from the lowest part to the
 * highest, then the sheet that stands still. In full size the pixels of the video are taken over one by one; otherwise they are resized
 * with the same filter as photos (Lanczos). [draw] works in the current GL context and draws into the frame buffer that is bound then.
 *
 * An HDR video comes in linear light with the colours of BT.2020 and leaves in the same way. In between it is put together in values like
 * those of an ordinary picture, so that a veil or a shade looks the same as in one.
 */
internal class MovieGl(private val sheet: MovieSheet, private val hdr: Boolean, /** Works with sixteen bits per colour instead of eight. */ private val fine: Boolean = hdr) {
    /** A picture on the graphics chip that something can be drawn into. */
    private inner class Target(val w: Int, val h: Int) {
        val tex = texture(); val buffer = IntArray(1).also { GLES20.glGenFramebuffers(1, it, 0) }[0]
        init {
            if (fine) GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES30.GL_RGBA16F, w, h, 0, GLES20.GL_RGBA, GLES30.GL_HALF_FLOAT, null)
            else GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, buffer)
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, tex, 0)
            val s = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER); check(s == GLES20.GL_FRAMEBUFFER_COMPLETE) { "frame buffer $w x $h: 0x${s.toString(16)}" }
        }
        fun close() { GLES20.glDeleteTextures(1, intArrayOf(tex), 0); GLES20.glDeleteFramebuffers(1, intArrayOf(buffer), 0) }
    }

    /** One small program of the graphics chip. All of them count in pixels from the upper left corner. */
    private class Program(fragment: String) {
        private val id = GLES20.glCreateProgram()
        init {
            val parts = listOf(GLES20.GL_VERTEX_SHADER to VERTEX, GLES20.GL_FRAGMENT_SHADER to fragment).map { (kind, text) ->
                val s = GLES20.glCreateShader(kind); GLES20.glShaderSource(s, text); GLES20.glCompileShader(s)
                val ok = IntArray(1); GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
                check(ok[0] != 0) { "shader: ${GLES20.glGetShaderInfoLog(s)}" }
                GLES20.glAttachShader(id, s); s
            }
            GLES20.glBindAttribLocation(id, 0, "aAt"); GLES20.glLinkProgram(id)
            val ok = IntArray(1); GLES20.glGetProgramiv(id, GLES20.GL_LINK_STATUS, ok, 0); check(ok[0] != 0) { "program: ${GLES20.glGetProgramInfoLog(id)}" }
            parts.forEach { GLES20.glDeleteShader(it) }
        }
        private fun at(name: String) = GLES20.glGetUniformLocation(id, name)
        fun use(): Program { GLES20.glUseProgram(id); return this }
        fun set(name: String, vararg v: Float): Program { when (v.size) { 1 -> GLES20.glUniform1f(at(name), v[0]); 2 -> GLES20.glUniform2f(at(name), v[0], v[1]); else -> GLES20.glUniform4f(at(name), v[0], v[1], v[2], v[3]) }; return this }
        fun set(name: String, r: RectF) = set(name, r.left, r.top, r.right, r.bottom)
        fun texture(name: String, unit: Int, tex: Int): Program { GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex); GLES20.glUniform1i(at(name), unit); return this }
        /** Fills [r] of a target with [w] x [h] pixels. */
        fun fill(r: RectF, w: Int, h: Int) {
            set("uFill", r); set("uSize", w.toFloat(), h.toFloat())
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0); GLES20.glEnableVertexAttribArray(0); GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, QUAD)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        }
        fun close() = GLES20.glDeleteProgram(id)
    }

    /** The way of a window from the video to its place: straight, or over two targets that give it its size. */
    private class Way(val window: MovieSheet.Window, val across: Target?, val down: Target?)

    private var inW = 0; private var inH = 0
    private val programs = HashMap<String, Program>()
    private val targets = ArrayList<Target>()
    private var ways = emptyList<Way>()
    private var ground: Soft? = null; private var haze: Soft? = null; private var mist: Soft? = null
    private var whole: Target? = null
    private var still = 0; private var mask = 0

    /** A blurred small copy of the picture, as [Blur.copy] makes it for a photo. */
    private inner class Soft(long: Int, part: Float) {
        private val w: Int; private val h: Int; private val sigma: Float
        init {
            val f = min(1f, long.toFloat() / max(inW, inH)); w = max(2, (inW * f).roundToInt()); h = max(2, (inH * f).roundToInt())
            // Three box blurs with this radius have the width of one Gaussian blur.
            val r = max(1, (max(w, h) * part).roundToInt()); sigma = sqrt(r * (r + 1f))
        }
        private val a = target(w, h); private val b = target(w, h)
        val tex get() = a.tex
        fun make(input: Int) {
            val sx = inW.toFloat() / w; val sy = inH.toFloat() / h
            into(a) { program("shrink", SHRINK, raw = true, "N" to ceil(max(sx, sy) / 2).toInt().coerceIn(1, 8)).texture("uTex", 0, input).set("uTexSize", inW.toFloat(), inH.toFloat()).set("uStep", sx, sy) }
            val reach = ceil(sigma * 3).toInt()
            fun blur(from: Target, to: Target, x: Float, y: Float) = into(to) { program("blur$reach", BLUR, raw = false, "R" to reach).texture("uTex", 0, from.tex).set("uTexSize", w.toFloat(), h.toFloat()).set("uDir", x, y).set("uSigma", sigma) }
            blur(a, b, 1f, 0f); blur(b, a, 0f, 1f)
        }
    }

    private fun target(w: Int, h: Int) = Target(w, h).also { targets += it }
    private inline fun into(t: Target, p: () -> Program) { GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, t.buffer); GLES20.glViewport(0, 0, t.w, t.h); p().fill(RectF(0f, 0f, t.w.toFloat(), t.h.toFloat()), t.w, t.h) }

    /** [raw]: reads the video itself, which in HDR still has to be brought into the values that everything is put together in. */
    private fun program(name: String, text: String, raw: Boolean, vararg numbers: Pair<String, Int>): Program = programs.getOrPut(name + numbers.joinToString { it.second.toString() }) {
        Program(buildString {
            append("precision highp float;\n"); if (fine) append("#define FINE\n"); if (hdr) append("#define HDR\n"); if (hdr && raw) append("#define RAW\n")
            numbers.forEach { (n, v) -> append("#define $n $v\n") }; append(COMMON); append(text)
        })
    }.use()

    private fun input(w: Int, h: Int) {
        if (w == inW && h == inH) return
        targets.forEach { it.close() }; targets.clear(); inW = w; inH = h
        ways = sheet.windows.map { p ->
            val sw = p.crop.width() * w; val sh = p.crop.height() * h
            fun near(a: Float, b: Float) = abs(a - b) < .02f
            // On whole pixels in full size there is nothing to calculate: each pixel stays what it is.
            if (near(sw, p.to.width()) && near(sh, p.to.height()) && near(p.to.left, p.to.left.roundToInt().toFloat()) && near(p.to.top, p.to.top.roundToInt().toFloat()) &&
                near(p.crop.left * w, (p.crop.left * w).roundToInt().toFloat()) && near(p.crop.top * h, (p.crop.top * h).roundToInt().toFloat())) Way(p, null, null)
            else { val tw = max(1, p.to.width().roundToInt()); Way(p, target(tw, h), target(tw, max(1, p.to.height().roundToInt()))) }
        }
        ground = if (sheet.parts.any { it is MovieSheet.Ground }) Soft(260, .042f) else null
        val glass = sheet.parts.any { it is MovieSheet.Pane }
        haze = if (glass) Soft(420, .016f) else null; mist = if (glass) Soft(640, .0035f) else null
        whole = if (hdr) target(sheet.width, sheet.height) else null
    }

    private fun resize(input: Int, way: Way) {
        val a = way.across ?: return; val d = way.down ?: return; val c = way.window.crop
        fun pass(to: Target, tex: Int, w: Int, h: Int, raw: Boolean, from: Float, step: Float, x: Float, y: Float) {
            val wide = max(1f, step)
            into(to) { program(if (raw) "across" else "down", RESIZE, raw, "TAPS" to ceil(wide * 6).toInt() + 1).texture("uTex", 0, tex).set("uTexSize", w.toFloat(), h.toFloat()).set("uFrom", from).set("uStep", step).set("uWide", wide).set("uDir", x, y) }
        }
        pass(a, input, inW, inH, true, c.left * inW, c.width() * inW / a.w, 1f, 0f)
        pass(d, a.tex, a.w, a.h, false, c.top * inH, c.height() * inH / d.h, 0f, 1f)
    }

    /** Draws the picture [texture] of the video, which has [w] x [h] pixels. */
    fun draw(texture: Int, w: Int, h: Int) {
        val out = IntArray(1).also { GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING, it, 0) }[0]
        GLES20.glDisable(GLES20.GL_BLEND)
        if (still == 0) { still = upload(sheet.still); mask = sheet.mask?.let(::upload) ?: 0 }
        input(w, h)
        ground?.make(texture); haze?.make(texture); mist?.make(texture); ways.forEach { resize(texture, it) }

        val width = sheet.width.toFloat(); val height = sheet.height.toFloat(); val all = RectF(0f, 0f, width, height)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, whole?.buffer ?: out); GLES20.glViewport(0, 0, sheet.width, sheet.height)
        GLES20.glClearColor(0f, 0f, 0f, 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFuncSeparate(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ZERO, GLES20.GL_ONE)
        var n = 0
        for (p in sheet.parts) when (p) {
            is MovieSheet.Ground -> program("ground", GROUND, false).texture("uTex", 0, ground!!.tex).set("uTo", p.to).fill(all, sheet.width, sheet.height)
            is MovieSheet.Window -> {
                val way = ways[n++]; val straight = way.down == null
                // A pixel more on each side: the sheet above closes the edge, also where it runs through a pixel.
                val r = RectF(p.to).apply { inset(-1f, -1f); intersect(all) }
                program(if (straight) "window" else "ready", WINDOW, raw = straight).texture("uTex", 0, way.down?.tex ?: texture).texture("uMask", 1, if (mask != 0) mask else still).set("uMasked", if (mask != 0) 1f else 0f)
                    .set("uTo", p.to).set("uCrop", if (straight) p.crop else RectF(0f, 0f, 1f, 1f)).set("uTexSize", (way.down?.w ?: w).toFloat(), (way.down?.h ?: h).toFloat()).fill(r, sheet.width, sheet.height)
            }
            is MovieSheet.Pane -> program("pane", PANE, raw = true).texture("uHaze", 0, haze!!.tex).texture("uMist", 1, mist!!.tex).texture("uTex", 2, texture).set("uAt", p.at).set("uOn", p.on).set("uCorner", p.corner).set("uRim", p.rim).set("uClear", p.clear)
                .fill(RectF(p.at).apply { inset(-1f, -1f) }, sheet.width, sheet.height)
        }
        GLES20.glBlendFuncSeparate(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ZERO, GLES20.GL_ONE)
        program("still", STILL, false).texture("uTex", 0, still).fill(all, sheet.width, sheet.height)
        GLES20.glDisable(GLES20.GL_BLEND)
        whole?.let { t ->
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, out); GLES20.glViewport(0, 0, sheet.width, sheet.height)
            program("light", LIGHT, false).texture("uTex", 0, t.tex).fill(all, sheet.width, sheet.height)
        }
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        val e = GLES20.glGetError(); check(e == GLES20.GL_NO_ERROR) { "OpenGL error 0x${e.toString(16)}" }
    }

    fun close() {
        targets.forEach { it.close() }; targets.clear(); programs.values.forEach { it.close() }; programs.clear(); inW = 0; inH = 0
        GLES20.glDeleteTextures(2, intArrayOf(still, mask), 0); still = 0; mask = 0
    }

    private fun texture(): Int {
        val t = IntArray(1); GLES20.glGenTextures(1, t, 0); GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t[0])
        for (k in listOf(GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_TEXTURE_MAG_FILTER)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, k, GLES20.GL_LINEAR)
        for (k in listOf(GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, k, GLES20.GL_CLAMP_TO_EDGE)
        return t[0]
    }
    private fun upload(b: Bitmap): Int = texture().also {
        // The lines of a mask have one byte per pixel and need not end at a multiple of four.
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1); GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0); GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4)
    }

    private companion object {
        val QUAD = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f)); position(0) }

        const val VERTEX = """
attribute vec2 aAt; uniform vec4 uFill; uniform vec2 uSize; varying vec2 vPx;
void main() { vPx = mix(uFill.xy, uFill.zw, aAt); gl_Position = vec4(vPx.x / uSize.x * 2.0 - 1.0, 1.0 - vPx.y / uSize.y * 2.0, 0.0, 1.0); }
"""
        /** Pictures of the video and everything drawn from them have their first line at the top of the texture's range, uploaded ones at the bottom. */
        val COMMON = """
varying vec2 vPx; uniform vec2 uSize; uniform sampler2D uTex; uniform vec2 uTexSize;
vec3 values(vec3 c) {
#ifdef RAW
  c = pow(max(c, 0.0), vec3(1.0 / 2.4));
#endif
  return c;
}
vec3 look(vec2 px) { return values(texture2D(uTex, vec2(px.x / uTexSize.x, 1.0 - px.y / uTexSize.y)).rgb); }
vec3 vivid(vec3 c) { float l = dot(c, vec3(0.213, 0.715, 0.072)); return clamp(l + (c - l) * ${"%.3f".format(Locale.US, Kit.VIVIDNESS)}, 0.0, 1.0); }
"""
        const val SHRINK = """
uniform vec2 uStep;
void main() {
  vec3 sum = vec3(0.0);
  for (int y = 0; y < N; y++) for (int x = 0; x < N; x++) sum += look((floor(vPx) + (vec2(float(x), float(y)) + 0.5) / float(N)) * uStep);
  gl_FragColor = vec4(sum / float(N * N), 1.0);
}
"""
        const val BLUR = """
uniform vec2 uDir; uniform float uSigma;
void main() {
  vec3 sum = vec3(0.0); float all = 0.0;
  for (int i = -R; i <= R; i++) { float x = float(i); float w = exp(-0.5 * x * x / (uSigma * uSigma)); sum += w * look(vPx + uDir * x); all += w; }
  gl_FragColor = vec4(sum / all, 1.0);
}
"""
        const val RESIZE = """
uniform vec2 uDir; uniform float uFrom; uniform float uStep; uniform float uWide;
float lanczos(float x) { x = abs(x); if (x < 0.0001) return 1.0; if (x >= 3.0) return 0.0; float p = 3.14159265 * x; return 3.0 * sin(p) * sin(p / 3.0) / (p * p); }
void main() {
  float centre = uFrom + dot(vPx, uDir) * uStep; float first = floor(centre - 3.0 * uWide) + 0.5; vec3 sum = vec3(0.0); float all = 0.0;
  for (int i = 0; i < TAPS; i++) { float at = first + float(i); float w = lanczos((at - centre) / uWide); sum += w * look(mix(vPx, vec2(at), uDir)); all += w; }
  gl_FragColor = vec4(clamp(sum / all, 0.0, 1.0), 1.0);
}
"""
        const val WINDOW = """
uniform sampler2D uMask; uniform float uMasked; uniform vec4 uTo; uniform vec4 uCrop;
void main() {
  vec2 px = clamp(vPx, uTo.xy + 0.5, uTo.zw - 0.5);
  vec2 at = uCrop.xy + (px - uTo.xy) / (uTo.zw - uTo.xy) * (uCrop.zw - uCrop.xy);
  gl_FragColor = vec4(look(at * uTexSize), uMasked > 0.5 ? texture2D(uMask, vPx / uSize).a : 1.0);
}
"""
        const val GROUND = """
uniform vec4 uTo;
void main() {
  vec2 at = (vPx - uTo.xy) / (uTo.zw - uTo.xy);
  // A trace of noise that stands still: without it a large soft ground shows steps.
  float n = fract(sin(dot(floor(vPx), vec2(12.9898, 78.233))) * 43758.5453) - 0.5;
#ifdef FINE
  n /= 4.0;
#endif
  gl_FragColor = vec4(vivid(values(texture2D(uTex, vec2(at.x, 1.0 - at.y)).rgb)) + n / 255.0, 1.0);
}
"""
        val PANE = """
uniform sampler2D uHaze; uniform sampler2D uMist; uniform vec4 uAt; uniform vec4 uOn; uniform float uCorner; uniform float uRim; uniform float uClear;
vec2 behind(float f) { vec2 mid = (uAt.xy + uAt.zw) * 0.5; return (mid + (vPx - mid) / f - uOn.xy) / (uOn.zw - uOn.xy); }
void main() {
  vec2 d = abs(vPx - (uAt.xy + uAt.zw) * 0.5) - (uAt.zw - uAt.xy) * 0.5 + uCorner;
  float inside = uCorner - length(max(d, 0.0)) - min(max(d.x, d.y), 0.0);
  float ring = floor(max(inside, 0.0) / uRim * 5.0);
  vec2 at = behind(${Kit.RIM} + ring * ${Kit.RIM_STEP}); vec3 c;
  if (ring < 5.0 && at.x >= 0.0 && at.y >= 0.0 && at.x <= 1.0 && at.y <= 1.0) c = texture2D(uMist, vec2(at.x, 1.0 - at.y)).rgb;
  else { at = behind(${Kit.HAZE}); at.y = 1.0 - at.y; c = mix(texture2D(uHaze, at).rgb, texture2D(uMist, at).rgb, min(uClear * 2.0, 1.0)); }
  c = vivid(c);
  // Clear glass shows the video itself.
  if (uClear > 0.5 && (ring >= 5.0)) c = mix(c, values(texture2D(uTex, at).rgb), uClear * 2.0 - 1.0);
  gl_FragColor = vec4(c, clamp(inside + 0.5, 0.0, 1.0));
}
"""
        /** White in the frame is as bright as white paper in an HDR picture: 203 of 1000 cd/m² (ITU-R BT.2408). */
        const val STILL = """
float light(float v) { return v <= 0.04045 ? v / 12.92 : pow((v + 0.055) / 1.055, 2.4); }
void main() {
  vec4 c = texture2D(uTex, vPx / uSize);
#ifdef HDR
  if (c.a > 0.0) {
    vec3 s = c.rgb / c.a; s = vec3(light(s.r), light(s.g), light(s.b));
    s = vec3(dot(s, vec3(0.6274, 0.3293, 0.0433)), dot(s, vec3(0.0691, 0.9195, 0.0114)), dot(s, vec3(0.0164, 0.0880, 0.8956)));
    c.rgb = pow(s * 0.203, vec3(1.0 / 2.4)) * c.a;
  }
#endif
  gl_FragColor = c;
}
"""
        const val LIGHT = """
void main() { gl_FragColor = vec4(pow(max(texture2D(uTex, vec2(vPx.x / uSize.x, 1.0 - vPx.y / uSize.y)).rgb, 0.0), vec3(2.4)), 1.0); }
"""
    }
}
