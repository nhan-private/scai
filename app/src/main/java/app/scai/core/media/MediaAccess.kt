package app.scai.core.media

/** What Android lets SCAI see of the photos and videos that other apps saved. SCAI's own files need no permission. */
enum class MediaAccess {
    NONE,

    /** Android 14 and later: only the photos and videos that were picked in Android's question. */
    SELECTED,
    ALL;

    companion object {
        const val STORAGE = "android.permission.READ_EXTERNAL_STORAGE"
        const val IMAGES = "android.permission.READ_MEDIA_IMAGES"
        const val VIDEO = "android.permission.READ_MEDIA_VIDEO"
        const val PICKED = "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"

        /**
         * What to ask for, by Android API level. When only some files were picked, asking again opens Android's picker,
         * so that others can be added (developer.android.com, "Grant partial access to photos and videos").
         */
        fun permissions(sdk: Int): List<String> = when {
            sdk >= 34 -> listOf(IMAGES, VIDEO, PICKED)
            sdk >= 33 -> listOf(IMAGES, VIDEO)
            else -> listOf(STORAGE)
        }

        fun of(sdk: Int, granted: (String) -> Boolean): MediaAccess = when {
            sdk < 33 -> if (granted(STORAGE)) ALL else NONE
            granted(IMAGES) || granted(VIDEO) -> ALL
            sdk >= 34 && granted(PICKED) -> SELECTED
            else -> NONE
        }
    }
}
