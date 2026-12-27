package app.scai.core.frames

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A photo opened for framing. [small] is an upright copy for previews and for everything that is worked out from the photo (colours,
 * blurred grounds); [width] and [height] are the upright size of the file itself. [portrait] stands for the person in the gallery's examples.
 * [info] is what a frame prints, [file] what the photo itself says. For a video, [movie] says what it is made of and [small] is one of its pictures.
 */
class FramePhoto(val key: String, val name: String, val small: Bitmap, val width: Int, val height: Int, val info: PhotoInfo, internal val portrait: Bitmap? = null, val file: PhotoInfo = info, val movie: Movie? = null) {
    /** One of SCAI's own example pictures in the gallery. */
    val example: Boolean get() = key.startsWith(SamplePhoto.KEY)
    val palette: List<Swatch> by lazy { Palette.of(small) }
    /** Strongly blurred, for the ground behind the photo. */
    internal val ground: Bitmap by lazy { Blur.copy(small, 260, .042f) }
    /** What thick glass shows of the photo behind it. */
    internal val haze: Bitmap by lazy { Blur.copy(small, 420, .016f) }
    /** The same at the rim of the glass, where the picture is bent but hardly blurred. */
    internal val mist: Bitmap by lazy { Blur.copy(small, 640, .0035f) }

    private val light: FloatArray by lazy {
        val px = IntArray(GRID * GRID).also { Raster.scaled(small, GRID, GRID).getPixels(it, 0, GRID, 0, 0, GRID, GRID) }
        FloatArray(px.size) { Shade.luminance(px[it]) }
    }

    private fun lights(area: RectF): List<Float> {
        val x0 = (area.left * GRID).toInt().coerceIn(0, GRID - 1); val x1 = (area.right * GRID).toInt().coerceIn(x0, GRID - 1)
        val y0 = (area.top * GRID).toInt().coerceIn(0, GRID - 1); val y1 = (area.bottom * GRID).toInt().coerceIn(y0, GRID - 1)
        return (y0..y1).flatMap { y -> (x0..x1).map { x -> light[y * GRID + x] } }
    }
    internal fun brightness(area: RectF): Float = lights(area).average().toFloat()
    /** The colour of an area as a whole. */
    internal fun colour(area: RectF): Int {
        val r = RectF(area.left.coerceIn(0f, 1f), area.top.coerceIn(0f, 1f), area.right.coerceIn(0f, 1f), area.bottom.coerceIn(0f, 1f)); var red = 0; var green = 0; var blue = 0
        for (i in 0 until 25) { val c = ground.getPixel(((r.left + r.width() * (i % 5 + .5f) / 5) * ground.width).toInt().coerceIn(0, ground.width - 1), ((r.top + r.height() * (i / 5 + .5f) / 5) * ground.height).toInt().coerceIn(0, ground.height - 1)); red += Color.red(c); green += Color.green(c); blue += Color.blue(c) }
        return Color.rgb(red / 25, green / 25, blue / 25)
    }
    /** How bright the darkest and the brightest third of an area are, seen about as finely as the letters that stand there: they have to be readable on both. */
    internal fun extremes(area: RectF): Pair<Float, Float> {
        val x0 = (area.left * small.width).toInt().coerceIn(0, small.width - 1); val w = (area.right * small.width).roundToInt().coerceIn(x0 + 1, small.width) - x0
        val y0 = (area.top * small.height).toInt().coerceIn(0, small.height - 1); val h = (area.bottom * small.height).roundToInt().coerceIn(y0 + 1, small.height) - y0
        val px = IntArray(w * h).also { small.getPixels(it, 0, w, x0, y0, w, h) }; val cell = max(1, w / 48); val l = ArrayList<Float>()
        for (y in 0 until h step cell) for (x in 0 until w step cell) {
            var sum = 0f; var n = 0; for (v in y until min(h, y + cell)) for (u in x until min(w, x + cell)) { sum += Shade.luminance(px[v * w + u]); n++ }
            l += sum / n
        }
        l.sort(); val n = max(1, l.size / 3); return l.take(n).average().toFloat() to l.takeLast(n).average().toFloat()
    }

    /** The same photo with details that the person changed. */
    fun with(info: PhotoInfo) = FramePhoto(key, name, small, width, height, info, portrait, file, movie)

    companion object {
        private const val GRID = 40
        const val SMALL = 1600
        fun fits(w: Int, h: Int, long: Int) = min(1f, long.toFloat() / max(1, max(w, h)))
    }
}
