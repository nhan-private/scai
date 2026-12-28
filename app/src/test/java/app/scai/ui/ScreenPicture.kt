package app.scai.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.Handler
import android.os.HandlerThread
import android.view.PixelCopy
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.view.inspector.WindowInspector
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Everything on the screen, one window above the other, as a person sees it. The pictures of a dialog that Roborazzi takes show the window
 * below it when that window is itself a dialog, like the editor of the frames.
 */
internal object ScreenPicture {
    fun save(path: String) { File(path).apply { parentFile!!.mkdirs() }.outputStream().use { take().compress(Bitmap.CompressFormat.PNG, 100, it) } }

    fun take(): Bitmap {
        val views = WindowInspector.getGlobalWindowViews().filter { it.width > 0 && it.height > 0 && it.isShown }
        val whole = Bitmap.createBitmap(views.maxOf { it.width }, views.maxOf { it.height }, Bitmap.Config.ARGB_8888); val c = Canvas(whole); val at = IntArray(2)
        for (v in views) {
            val p = v.layoutParams as? WindowManager.LayoutParams
            if (p != null && p.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND != 0) c.drawColor(Color.argb((p.dimAmount * 255).toInt(), 0, 0, 0))
            v.getLocationOnScreen(at); c.drawBitmap(copy(v), at[0].toFloat(), at[1].toFloat(), Paint())
        }
        return whole
    }

    private fun copy(v: View): Bitmap {
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        val window = runCatching { v.javaClass.getDeclaredField("mWindow").apply { isAccessible = true }.get(v) as Window }.getOrNull() ?: return b.also { v.draw(Canvas(it)) }
        val thread = HandlerThread("copy").apply { start() }; val done = CountDownLatch(1); var how = -1
        try { PixelCopy.request(window, Rect(0, 0, v.width, v.height), b, { how = it; done.countDown() }, Handler(thread.looper)); done.await(10, TimeUnit.SECONDS) } finally { thread.quitSafely() }
        if (how != PixelCopy.SUCCESS) { println("ScreenPicture: copy $how, drawn instead"); v.draw(Canvas(b)) }
        return b
    }
}
