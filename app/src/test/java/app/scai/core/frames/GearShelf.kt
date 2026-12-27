package app.scai.core.frames

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import app.scai.settleNativeRuntime
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** What a web server answers. */
internal class Reply(u: URL, private val code: Int, private val type: String, private val bytes: ByteArray) : HttpURLConnection(u) {
    override fun connect() {}; override fun disconnect() {}; override fun usingProxy() = false
    override fun getResponseCode() = code; override fun getContentType() = type; override fun getInputStream() = ByteArrayInputStream(bytes)
}

/**
 * Stands in for the makers' servers, so that no test needs the internet. Every product looks the same: a dark block on white. To look at the
 * pages with the real pictures, SCAI_GEAR_PICTURES names a folder that holds them, Sony's under Sony's own names, those of the other makers
 * in a folder "others" under the SHA-1 of their address; they are not part of SCAI.
 */
internal object GearShelf {
    private val real = System.getenv("SCAI_GEAR_PICTURES")?.let(::File)?.takeIf { it.isDirectory }
    private val block by lazy {
        val b = Bitmap.createBitmap(626, 470, Bitmap.Config.ARGB_8888); val c = Canvas(b); val p = Paint().apply { isAntiAlias = true }
        c.drawColor(Color.WHITE); p.color = 0xFF24262B.toInt(); c.drawRoundRect(110f, 120f, 516f, 370f, 26f, 26f, p); p.color = 0xFF3C4048.toInt(); c.drawCircle(313f, 250f, 92f, p); p.color = 0xFF101216.toInt(); c.drawCircle(313f, 250f, 66f, p)
        ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }.toByteArray()
    }

    fun answer(u: URL): HttpURLConnection {
        val name = u.path.substringAfterLast('/').removeSuffix(".jpg")
        if (real == null) return Reply(u, 200, "image/jpeg", block)
        if (!u.host.startsWith("www.sony") && !u.host.startsWith("sony.")) {
            val at = MessageDigest.getInstance("SHA-1").digest("$u".toByteArray()).joinToString("") { "%02x".format(it) }
            return File(real, "others/$at").takeIf { it.exists() }?.let { Reply(u, 200, "image/jpeg", it.readBytes()) } ?: Reply(u, 404, "text/html", ByteArray(0))
        }
        val f = listOf(if ("scene7" in u.host) "$name.webp" else "$name.jpg").map { File(real, it) }.firstOrNull { it.exists() } ?: return Reply(u, 404, "text/html", ByteArray(0))
        return Reply(u, 200, "image/jpeg", f.readBytes())
    }

    private val before = GearPictures.web
    fun open() { settleNativeRuntime(); GearPictures.web = { u, _ -> answer(u) } }
    fun offline() { GearPictures.web = { _, _ -> throw java.io.IOException("offline") } }
    fun close() { GearPictures.web = before }
}
