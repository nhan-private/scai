package app.scai.core.frames

import androidx.exifinterface.media.ExifInterface
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * What a photo says about itself: as the camera wrote it into the file, or as the person changed it in the editor. A value that is not
 * known stays null and no frame prints it; nothing is guessed.
 */
data class PhotoInfo(
    val make: String? = null,
    val model: String? = null,
    val lens: String? = null,
    val focal: Double? = null,
    val aperture: Double? = null,
    val exposure: Double? = null,
    val iso: Int? = null,
    val taken: LocalDateTime? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    /** Printed in place of the name of the camera or the lens; its picture and its marks stay. */
    val cameraText: String? = null,
    val lensText: String? = null,
) {
    val body: Body? get() = GearDatabase.body(model)
    val glass: Lens? get() = GearDatabase.lensNamed(lens)
    val hasSettings: Boolean get() = aperture != null || exposure != null || iso != null || focal != null

    /** "α7 IV" for a camera that SCAI knows, otherwise what the file says; the person's own words come first. */
    val cameraName: String? get() = cameraText ?: body?.label ?: model
    val lensName: String? get() = lensText ?: glass?.label ?: lens

    val focalText: String? get() = focal?.takeIf { it > 0 }?.let { "${number(it)}mm" }
    val apertureText: String? get() = aperture?.takeIf { it > 0 }?.let(::number)
    /** "f/2.8", or "T2" for a cinema lens, which is marked with the light that really passes. */
    val stopText: String? get() = apertureText?.let { (if (glass?.stop == "T") "T" else "f/") + it }
    val isoText: String? get() = iso?.takeIf { it > 0 }?.toString()
    val exposureText: String? get() = exposure?.takeIf { it > 0 }?.let(::shutter)

    /** The same photo with the camera [b]; [file] is what the photo itself says. A camera with a built-in lens has no other lens beside it; the next camera brings the lens back. */
    fun with(b: Body, file: PhotoInfo): PhotoInfo {
        if (b == file.body) return copy(make = file.make, model = file.model, cameraText = null, lens = lens ?: file.lens)
        val i = copy(make = "SONY", model = b.code, cameraText = null)
        return if (b.fixed) i.copy(lens = null, lensText = null) else if (body?.fixed == true && glass == null && lensText == null) i.copy(lens = file.lens.takeIf { file.body?.fixed != true }) else i
    }

    /**
     * The same photo with the lens [l]. A focal length or an f-number that this lens does not have moves to the nearest one it has. What the
     * person typed counts first, otherwise the value in the [file]: going back to the first lens brings back its values. A lens without zoom
     * has one focal length, known also when the photo says nothing.
     */
    fun with(l: Lens, file: PhotoInfo): PhotoInfo {
        val was = glass; val own = l == file.glass
        val f = if (focal == file.focal || focal == was.focal(file.focal)) file.focal else focal
        val a = if (aperture == file.aperture || aperture == was.opening(file.aperture)) file.aperture else aperture
        return copy(lens = if (own) file.lens else l.label, lensText = null, focal = if (own) f else l.focal(f), aperture = if (own) a else l.opening(a))
    }

    private fun Lens?.focal(v: Double?): Double? = if (this == null || wide <= 0) v else v?.coerceIn(wide, tele) ?: wide.takeIf { !zoom }
    private fun Lens?.opening(v: Double?): Double? = this?.aperture?.let { v?.coerceAtLeast(it) } ?: v

    val coordinates: String? get() {
        val la = latitude ?: return null; val lo = longitude ?: return null
        return "${degrees(la)}${if (la >= 0) "N" else "S"} ${degrees(lo)}${if (lo >= 0) "E" else "W"}"
    }

    companion object {
        /** Camera values keep the decimal point, as on the camera. */
        fun number(v: Double): String = if (abs(v - v.roundToLong()) < .05) v.roundToLong().toString() else String.format(Locale.US, "%.1f", v)

        /** 1/250, 0.4″, 2.5″, 30″: the way a Sony camera shows it. */
        fun shutter(s: Double): String = if (s >= .35) number(s) + "″" else "1/" + (1 / s).let { d -> STEPS.minBy { abs(it - d) / it }.let { near -> if (abs(near - d) / near < .04) near else d.roundToInt() } }
        private val STEPS = listOf(3, 4, 5, 6, 8, 10, 13, 15, 20, 25, 30, 40, 50, 60, 80, 100, 125, 160, 200, 250, 320, 400, 500, 640, 800, 1000, 1250, 1600, 2000, 2500, 3200, 4000, 5000, 6400, 8000,
            10000, 12800, 16000, 20000, 25600, 32000, 40000, 51200, 64000, 80000)

        private fun degrees(v: Double): String { val a = abs(v); val d = a.toInt(); val m = ((a - d) * 60).toInt(); val s = ((a - d) * 3600 - m * 60).toInt(); return "%d°%02d′%02d″".format(Locale.US, d, m, s) }

        private val EXIF_DATE = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss", Locale.US)

        fun of(e: ExifInterface): PhotoInfo {
            fun text(tag: String) = e.getAttribute(tag)?.trim { it <= ' ' }?.takeIf { it.isNotEmpty() && it.any { c -> c.isLetterOrDigit() } }
            fun value(tag: String) = e.getAttributeDouble(tag, 0.0).takeIf { it > 0 && it.isFinite() }
            val place = e.latLong
            return PhotoInfo(
                make = text(ExifInterface.TAG_MAKE), model = text(ExifInterface.TAG_MODEL),
                // "0.0 mm f/0" and dashes stand for a lens without contacts.
                lens = text(ExifInterface.TAG_LENS_MODEL)?.takeUnless { it.startsWith("0") && LensName.numbers(it).focal.start <= 0 || it.startsWith("-") },
                focal = value(ExifInterface.TAG_FOCAL_LENGTH),
                aperture = value(ExifInterface.TAG_F_NUMBER), exposure = value(ExifInterface.TAG_EXPOSURE_TIME),
                iso = e.getAttributeInt(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, 0).takeIf { it > 0 },
                taken = (text(ExifInterface.TAG_DATETIME_ORIGINAL) ?: text(ExifInterface.TAG_DATETIME))?.let { d -> runCatching { LocalDateTime.parse(d, EXIF_DATE) }.getOrNull() },
                latitude = place?.get(0), longitude = place?.get(1),
            )
        }
    }
}
