package app.scai.core.frames

import android.graphics.Bitmap
import android.graphics.RectF
import kotlin.math.max
import kotlin.math.min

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
    /** How bright the darkest and the brightest third of an area are: letters have to be readable on both. */
    internal fun extremes(area: RectF): Pair<Float, Float> { val l = lights(area).sorted(); val n = (l.size / 3).coerceAtLeast(1); return l.take(n).average().toFloat() to l.takeLast(n).average().toFloat() }

    /** The same photo with details that the person changed. */
    fun with(info: PhotoInfo) = FramePhoto(key, name, small, width, height, info, portrait, file, movie)

    companion object {
        private const val GRID = 40
        const val SMALL = 1600
        fun fits(w: Int, h: Int, long: Int) = min(1f, long.toFloat() / max(1, max(w, h)))
    }
}
