package app.scai.core.sony

/** The photo files that should reach the phone, from SCAI's own saving settings. */
data class WantedFiles(
    /** The exact file from the camera, not a small copy of it. */
    val original: Boolean = true,
    val raw: Boolean = true,
    /** The finished picture: JPEG or HEIF. */
    val picture: Boolean = true,
)

/**
 * Which files a camera hands over after a shot is a setting of the camera, and as delivered it is a small copy of the
 * finished picture only (FX30 Help Guide, "List of default setting values": Save Image Size 2M, RAW+J Save Image JPEG
 * Only). Without changing that, "Original file" in SCAI would save a small picture under the name of the original.
 *
 * Both settings only count while the photo goes to the phone and to the card (Help Guide, "Remote Shoot Setting"); a
 * camera that keeps no copy itself sends the original. Values as in libgphoto2 (sony_pc_save_image_size,
 * sony_pc_save_image_format). NOT VERIFIED on a camera.
 */
internal object SonySaving {
    const val PHONE_AND_CARD = 0x0011L
    const val CARD_ONLY = 0x0010L

    /** In this order: the destination decides whether the camera lets the other two be set. */
    val codes = listOf(SonyCode.StillImageSaveDestination, SonyCode.PcSaveImageSize, SonyCode.PcSaveImageFormat)

    private const val ORIGINAL = 1L
    private const val SMALL = 2L
    private const val RAW_AND_JPEG = 1L
    private const val JPEG = 2L
    private const val RAW = 3L
    private const val RAW_AND_HEIF = 4L
    private const val HEIF = 5L

    /** The camera sends a small copy: it is set to 2M, and the setting counts because the card keeps the original. */
    fun sendsSmallCopies(destination: Long?, size: Long?) = destination == PHONE_AND_CARD && size == SMALL

    /** The new value for Save Image Size, or null when nothing has to change. An empty [choices] means that the camera gave no list. */
    fun size(now: Long, choices: List<Long>, files: WantedFiles): Long? =
        ORIGINAL.takeIf { files.original && now != ORIGINAL && offered(it, choices) }

    /**
     * The new value for RAW+J / RAW+H Save Image, or null when the camera already sends every wanted type (it may send
     * more: SCAI leaves out what is not wanted) or offers nothing better.
     */
    fun format(now: Long, choices: List<Long>, files: WantedFiles): Long? {
        fun covers(v: Long) = (!files.raw || v == RAW || v == RAW_AND_JPEG || v == RAW_AND_HEIF) && (!files.picture || v != RAW)
        if (now !in RAW_AND_JPEG..HEIF || covers(now)) return null
        // The exact type first, then both. The camera lists the pair that fits its file format, JPEG or HEIF.
        val heif = now == HEIF || now == RAW_AND_HEIF || (RAW_AND_HEIF in choices && RAW_AND_JPEG !in choices)
        val both = if (heif) RAW_AND_HEIF else RAW_AND_JPEG
        return listOf(if (files.raw) RAW else if (heif) HEIF else JPEG, both).firstOrNull { covers(it) && offered(it, choices) }
    }

    private fun offered(v: Long, choices: List<Long>) = choices.isEmpty() || v in choices
}
