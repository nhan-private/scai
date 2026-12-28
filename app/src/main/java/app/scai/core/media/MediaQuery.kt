package app.scai.core.media

import app.scai.core.camera.MediaKind
import app.scai.core.camera.RemoteMediaItem

/**
 * Phase 12: file format from the name (and MIME type when known). Classification only: it says
 * nothing about whether this phone can decode the file (see PHASE_12_FORMAT_COMPATIBILITY_MATRIX).
 */
enum class MediaFormat(val label: String) {
    JPEG("JPEG"), HEIF("HEIF"), RAW("RAW"), PNG("PNG"), TIFF("TIFF"), MP4("MP4"), MOV("MOV"), MTS("AVCHD"), MXF("MXF"), OTHER("Other");

    val isVideo get() = this == MP4 || this == MOV || this == MTS || this == MXF

    companion object {
        fun of(name: String, mime: String = ""): MediaFormat = when (name.substringAfterLast('.', "").lowercase()) {
            "jpg", "jpeg" -> JPEG
            "hif", "heif", "heic" -> HEIF
            "arw", "srf", "sr2", "dng" -> RAW
            "png" -> PNG
            "tif", "tiff" -> TIFF
            "mp4", "m4v" -> MP4
            "mov" -> MOV
            "mts", "m2ts" -> MTS
            "mxf" -> MXF
            else -> when {
                mime == "image/jpeg" -> JPEG
                mime == "image/heif" || mime == "image/heic" -> HEIF
                mime == "video/mp4" -> MP4
                mime == "video/quicktime" -> MOV
                else -> OTHER
            }
        }
    }
}

/** Library collections (brief §3A). */
enum class MediaCollection { ALL, PHOTOS, VIDEOS, RAW, JPEG, HEIF, RECENT, FAVORITES, DOWNLOADS }

enum class MediaSort { NEWEST, OLDEST, NAME, SIZE, TYPE }

enum class MediaGrouping { NONE, DATE, TYPE }

/** Long-edge resolution buckets. UNKNOWN = Android did not report the size for this file. */
enum class ResolutionBucket(val label: String) { UHD("4K and above"), FHD("Full HD to below 4K"), SMALLER("Below Full HD"), UNKNOWN("Unknown") ;
    companion object {
        fun of(w: Int, h: Int): ResolutionBucket {
            val e = maxOf(w, h)
            return when { e <= 0 -> UNKNOWN; e >= 3840 -> UHD; e >= 1920 -> FHD; else -> SMALLER }
        }
    }
}

enum class SizeBucket(val label: String, val min: Long, val max: Long) {
    SMALL("Under 10 MB", 0, 10L shl 20), MEDIUM("10–100 MB", 10L shl 20, 100L shl 20),
    LARGE("100 MB – 1 GB", 100L shl 20, 1L shl 30), HUGE("1 GB and above", 1L shl 30, Long.MAX_VALUE);
    fun contains(b: Long) = b >= min && b < max
}

/** Date filter: [fromMillis, toMillis). Null bound = open. */
data class DateRange(val fromMillis: Long? = null, val toMillis: Long? = null) {
    fun contains(t: Long) = (fromMillis == null || t >= fromMillis) && (toMillis == null || t < toMillis)
}

/**
 * Every filter combines with AND; within a set (models, resolutions, sizes) values combine with OR.
 * An empty set means "no restriction".
 */
data class MediaFilter(
    val collection: MediaCollection = MediaCollection.ALL,
    val query: String = "",
    val dates: DateRange = DateRange(),
    val models: Set<String> = emptySet(),
    val resolutions: Set<ResolutionBucket> = emptySet(),
    val sizes: Set<SizeBucket> = emptySet(),
) {
    val refined: Boolean get() = dates != DateRange() || models.isNotEmpty() || resolutions.isNotEmpty() || sizes.isNotEmpty()
}

/** One section of a grouped result (empty title = ungrouped). */
data class MediaSection<T>(val title: String, val items: List<T>)

object MediaQuery {
    const val RECENT_DAYS = 7
    const val UNKNOWN_MODEL = "Unknown camera"

    fun formatOf(m: LocalMedia) = MediaFormat.of(m.name, m.mime)

    fun inCollection(m: LocalMedia, c: MediaCollection, favorites: Set<String>, now: Long): Boolean = when (c) {
        MediaCollection.ALL -> true
        MediaCollection.PHOTOS -> m.kind == MediaKind.PHOTO || m.kind == MediaKind.RAW
        MediaCollection.VIDEOS -> m.kind == MediaKind.VIDEO
        MediaCollection.RAW -> m.kind == MediaKind.RAW
        MediaCollection.JPEG -> formatOf(m) == MediaFormat.JPEG
        MediaCollection.HEIF -> formatOf(m) == MediaFormat.HEIF
        MediaCollection.RECENT -> m.addedMillis >= now - RECENT_DAYS * 86_400_000L
        MediaCollection.FAVORITES -> m.key in favorites
        MediaCollection.DOWNLOADS -> m.cameraModel != null
    }

    fun modelOf(m: LocalMedia) = m.cameraModel ?: UNKNOWN_MODEL

    fun matches(m: LocalMedia, f: MediaFilter, favorites: Set<String>, now: Long): Boolean =
        inCollection(m, f.collection, favorites, now) &&
            (f.query.isBlank() || m.name.contains(f.query.trim(), ignoreCase = true)) &&
            f.dates.contains(m.dateMillis) &&
            (f.models.isEmpty() || modelOf(m) in f.models) &&
            (f.resolutions.isEmpty() || ResolutionBucket.of(m.width, m.height) in f.resolutions) &&
            (f.sizes.isEmpty() || f.sizes.any { it.contains(m.size) })

    fun sorted(list: Sequence<LocalMedia>, s: MediaSort): List<LocalMedia> = when (s) {
        MediaSort.NEWEST -> list.sortedWith(compareByDescending<LocalMedia> { it.dateMillis }.thenBy { it.name })
        MediaSort.OLDEST -> list.sortedWith(compareBy<LocalMedia> { it.dateMillis }.thenBy { it.name })
        MediaSort.NAME -> list.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
        MediaSort.SIZE -> list.sortedWith(compareByDescending<LocalMedia> { it.size }.thenBy { it.name })
        MediaSort.TYPE -> list.sortedWith(compareBy<LocalMedia> { formatOf(it).ordinal }.thenByDescending { it.dateMillis })
    }.toList()

    /** Filter + sort in one pass over the metadata list (no file is opened). */
    fun run(items: List<LocalMedia>, f: MediaFilter, s: MediaSort, favorites: Set<String>, now: Long = System.currentTimeMillis()): List<LocalMedia> =
        sorted(items.asSequence().filter { matches(it, f, favorites, now) }, s)

    /** Groups an already sorted list; order of sections follows the list. */
    fun group(list: List<LocalMedia>, g: MediaGrouping, dayKey: (Long) -> String): List<MediaSection<LocalMedia>> = when (g) {
        MediaGrouping.NONE -> listOf(MediaSection("", list))
        // Bucket by local calendar day first, then format one title per section (not one per file).
        MediaGrouping.DATE -> list.groupBy { localDay(it.dateMillis) }.map { (_, v) -> MediaSection(dayKey(v.first().dateMillis), v) }
        MediaGrouping.TYPE -> list.groupBy { formatOf(it).label }.map { (k, v) -> MediaSection(k, v) }
    }

    private val tz: java.util.TimeZone = java.util.TimeZone.getDefault()
    /** Day number in the phone's time zone (DST-aware via the offset at that instant). */
    fun localDay(millis: Long): Long = Math.floorDiv(millis + tz.getOffset(millis), 86_400_000L)

    /** Camera models present in the library (for the model filter); unknown last. */
    fun models(items: List<LocalMedia>): List<String> =
        items.map { modelOf(it) }.distinct().sortedWith(compareBy<String> { it == UNKNOWN_MODEL }.thenBy { it })

    // ---------------------------------------------------------------- camera card list

    /** Same name / type / size rules for the camera card list (no RAM-heavy data involved). */
    fun runCard(items: List<RemoteMediaItem>, query: String, c: MediaCollection, s: MediaSort): List<RemoteMediaItem> {
        val f = items.asSequence().filter { i ->
            (query.isBlank() || i.name.contains(query.trim(), true)) && when (c) {
                MediaCollection.PHOTOS -> i.kind == MediaKind.PHOTO || i.kind == MediaKind.RAW
                MediaCollection.VIDEOS -> i.kind == MediaKind.VIDEO
                MediaCollection.RAW -> i.kind == MediaKind.RAW
                MediaCollection.JPEG -> MediaFormat.of(i.name) == MediaFormat.JPEG
                MediaCollection.HEIF -> MediaFormat.of(i.name) == MediaFormat.HEIF
                else -> true
            }
        }
        return when (s) {
            MediaSort.NEWEST -> f.sortedByDescending { it.dateMillis ?: 0 }
            MediaSort.OLDEST -> f.sortedBy { it.dateMillis ?: Long.MAX_VALUE }
            MediaSort.NAME -> f.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
            MediaSort.SIZE -> f.sortedByDescending { it.size }
            MediaSort.TYPE -> f.sortedBy { MediaFormat.of(it.name).ordinal }
        }.toList()
    }

    /** Card collections that can be decided from the listing alone. */
    val cardCollections = listOf(MediaCollection.ALL, MediaCollection.PHOTOS, MediaCollection.VIDEOS, MediaCollection.RAW, MediaCollection.JPEG, MediaCollection.HEIF)
}
