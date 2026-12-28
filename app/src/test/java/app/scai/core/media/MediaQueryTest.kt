package app.scai.core.media

import android.app.Application
import android.net.Uri
import app.scai.core.camera.MediaKind
import app.scai.core.camera.RemoteMediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Phase 12: library filter / sort / group engine on metadata only. Synthetic LocalMedia rows
 * exist only in this test; the real library is built from Android storage.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MediaQueryTest {
    private val day = 86_400_000L
    private val now = 1_765_000_000_000L

    private fun m(name: String, size: Long = 1_000, date: Long = now, added: Long = date, w: Int = 0, h: Int = 0, model: String? = null): LocalMedia {
        val kind = MediaKind.fromName(name)
        return LocalMedia(Uri.parse("content://test/$name"), name, "", size, date, w, h, 0, kind, MediaLocation.GALLERY, "DCIM/SCAI",
            addedMillis = added, cameraModel = model)
    }

    private val lib = listOf(
        m("DSC00001.JPG", 8_000_000, now - 1 * day, w = 6192, h = 4128, model = "ILCE-FX30"),
        m("DSC00001.ARW", 40_000_000, now - 1 * day, model = "ILCE-FX30"),
        m("DSC00002.HIF", 6_000_000, now - 10 * day, added = now - 1 * day, w = 6192, h = 4128),
        m("C0001.MP4", 2_000_000_000, now - 2 * day, w = 3840, h = 2160, model = "ILCE-7M4"),
        m("clip.mov", 300_000_000, now - 40 * day, w = 1920, h = 1080),
        m("phone.png", 500_000, now - 3 * day, w = 1080, h = 2400),
    )
    private fun names(l: List<LocalMedia>) = l.map { it.name }

    @Test fun formatsComeFromTheExtensionThenTheMimeType() {
        assertEquals(MediaFormat.JPEG, MediaFormat.of("a.JPG"))
        assertEquals(MediaFormat.HEIF, MediaFormat.of("a.HIF"))
        assertEquals(MediaFormat.HEIF, MediaFormat.of("a.heic"))
        assertEquals(MediaFormat.RAW, MediaFormat.of("a.ARW"))
        assertEquals(MediaFormat.MTS, MediaFormat.of("00001.MTS"))
        assertEquals(MediaFormat.MXF, MediaFormat.of("a.MXF"))
        assertEquals(MediaFormat.JPEG, MediaFormat.of("noext", "image/jpeg"))
        assertEquals(MediaFormat.OTHER, MediaFormat.of("notes.txt", "text/plain"))
        assertTrue(MediaFormat.MOV.isVideo); assertFalse(MediaFormat.HEIF.isVideo)
    }

    @Test fun collections() {
        fun c(col: MediaCollection, favs: Set<String> = emptySet()) = names(MediaQuery.run(lib, MediaFilter(col), MediaSort.NAME, favs, now))
        assertEquals(6, c(MediaCollection.ALL).size)
        assertEquals(listOf("DSC00001.ARW", "DSC00001.JPG", "DSC00002.HIF", "phone.png"), c(MediaCollection.PHOTOS))
        assertEquals(listOf("C0001.MP4", "clip.mov"), c(MediaCollection.VIDEOS))
        assertEquals(listOf("DSC00001.ARW"), c(MediaCollection.RAW))
        assertEquals(listOf("DSC00001.JPG"), c(MediaCollection.JPEG))
        assertEquals(listOf("DSC00002.HIF"), c(MediaCollection.HEIF))
        // Recently added uses the date the file was added, not the capture date (HIF was captured 10 days ago, added yesterday).
        assertEquals(listOf("C0001.MP4", "DSC00001.ARW", "DSC00001.JPG", "DSC00002.HIF", "phone.png"), c(MediaCollection.RECENT))
        assertEquals(listOf("clip.mov"), c(MediaCollection.FAVORITES, setOf("content://test/clip.mov")))
        // "From camera" = files with a SCAI transfer record.
        assertEquals(listOf("C0001.MP4", "DSC00001.ARW", "DSC00001.JPG"), c(MediaCollection.DOWNLOADS))
    }

    @Test fun filtersCombineWithAndValuesWithinAGroupWithOr() {
        val f = MediaFilter(models = setOf("ILCE-FX30", "ILCE-7M4"), sizes = setOf(SizeBucket.SMALL, SizeBucket.HUGE))
        assertEquals(listOf("C0001.MP4", "DSC00001.JPG"), names(MediaQuery.run(lib, f, MediaSort.NAME, emptySet(), now)))
        val f2 = f.copy(collection = MediaCollection.PHOTOS)
        assertEquals(listOf("DSC00001.JPG"), names(MediaQuery.run(lib, f2, MediaSort.NAME, emptySet(), now)))
        val f3 = MediaFilter(query = "  dsc0000 ", dates = DateRange(now - 5 * day, null))
        assertEquals(listOf("DSC00001.ARW", "DSC00001.JPG"), names(MediaQuery.run(lib, f3, MediaSort.NAME, emptySet(), now)))
        assertTrue(f.refined); assertFalse(MediaFilter(query = "x").refined)
        val unknown = MediaFilter(models = setOf(MediaQuery.UNKNOWN_MODEL))
        assertEquals(listOf("clip.mov", "DSC00002.HIF", "phone.png"), names(MediaQuery.run(lib, unknown, MediaSort.NAME, emptySet(), now)))
    }

    @Test fun resolutionAndSizeBucketBoundaries() {
        assertEquals(ResolutionBucket.UHD, ResolutionBucket.of(3840, 2160))
        assertEquals(ResolutionBucket.UHD, ResolutionBucket.of(2160, 3840))
        assertEquals(ResolutionBucket.FHD, ResolutionBucket.of(3839, 2159))
        assertEquals(ResolutionBucket.FHD, ResolutionBucket.of(1920, 1080))
        assertEquals(ResolutionBucket.SMALLER, ResolutionBucket.of(1919, 1080))
        assertEquals(ResolutionBucket.UNKNOWN, ResolutionBucket.of(0, 0))
        assertTrue(SizeBucket.SMALL.contains(10L * 1024 * 1024 - 1)); assertFalse(SizeBucket.SMALL.contains(10L * 1024 * 1024))
        assertTrue(SizeBucket.MEDIUM.contains(10L * 1024 * 1024)); assertTrue(SizeBucket.HUGE.contains(1L shl 30))
        assertEquals(1, SizeBucket.entries.count { it.contains(123_456_789) })
        val r = MediaFilter(resolutions = setOf(ResolutionBucket.UNKNOWN))
        assertEquals(listOf("DSC00001.ARW"), names(MediaQuery.run(lib, r, MediaSort.NAME, emptySet(), now)))
    }

    @Test fun dateRangeIsHalfOpen() {
        val r = DateRange(100, 200)
        assertTrue(r.contains(100)); assertTrue(r.contains(199)); assertFalse(r.contains(200)); assertFalse(r.contains(99))
        assertTrue(DateRange().contains(Long.MIN_VALUE))
    }

    @Test fun sortsAreDeterministic() {
        assertEquals("DSC00001.ARW", MediaQuery.run(lib, MediaFilter(), MediaSort.NEWEST, emptySet(), now).first().name) // same date: name breaks the tie
        assertEquals("clip.mov", MediaQuery.run(lib, MediaFilter(), MediaSort.OLDEST, emptySet(), now).first().name)
        assertEquals("C0001.MP4", MediaQuery.run(lib, MediaFilter(), MediaSort.SIZE, emptySet(), now).first().name)
        assertEquals(listOf("C0001.MP4", "clip.mov", "DSC00001.ARW", "DSC00001.JPG", "DSC00002.HIF", "phone.png"),
            names(MediaQuery.run(lib, MediaFilter(), MediaSort.NAME, emptySet(), now)))
        val byType = names(MediaQuery.run(lib, MediaFilter(), MediaSort.TYPE, emptySet(), now))
        assertEquals(listOf("DSC00001.JPG", "DSC00002.HIF", "DSC00001.ARW", "phone.png", "C0001.MP4", "clip.mov"), byType)
    }

    @Test fun groupingKeepsTheSortOrder() {
        val sorted = MediaQuery.run(lib, MediaFilter(), MediaSort.NEWEST, emptySet(), now)
        val byDay = MediaQuery.group(sorted, MediaGrouping.DATE) { (it / day).toString() }
        assertEquals(sorted, byDay.flatMap { it.items })
        assertEquals(5, byDay.size)
        val byType = MediaQuery.group(sorted, MediaGrouping.TYPE) { "" }
        assertEquals(setOf("JPEG", "RAW", "HEIF", "MP4", "MOV", "PNG"), byType.map { it.title }.toSet())
        assertEquals(listOf(MediaSection("", sorted)), MediaQuery.group(sorted, MediaGrouping.NONE) { "" })
    }

    @Test fun modelListPutsUnknownLast() {
        assertEquals(listOf("ILCE-7M4", "ILCE-FX30", MediaQuery.UNKNOWN_MODEL), MediaQuery.models(lib))
    }

    @Test fun cameraCardListUsesTheSameRules() {
        fun r(name: String, size: Long, date: Long?) = RemoteMediaItem(name, name, size, date, MediaKind.fromName(name), 0, 0, "DCIM", true)
        val card = listOf(r("DSC1.JPG", 5, 3), r("DSC1.ARW", 50, 3), r("C1.MP4", 500, 1), r("DSC2.HIF", 4, null))
        assertEquals(listOf("DSC1.ARW"), MediaQuery.runCard(card, "", MediaCollection.RAW, MediaSort.NAME).map { it.name })
        assertEquals(listOf("C1.MP4", "DSC1.ARW", "DSC1.JPG", "DSC2.HIF"), MediaQuery.runCard(card, "", MediaCollection.ALL, MediaSort.NAME).map { it.name })
        assertEquals(listOf("DSC1.JPG", "DSC1.ARW"), MediaQuery.runCard(card, "dsc1", MediaCollection.ALL, MediaSort.NEWEST).map { it.name })
        // Unknown date sorts last when oldest-first.
        assertEquals("DSC2.HIF", MediaQuery.runCard(card, "", MediaCollection.ALL, MediaSort.OLDEST).last().name)
        assertEquals(listOf("DSC2.HIF"), MediaQuery.runCard(card, "", MediaCollection.HEIF, MediaSort.NAME).map { it.name })
    }

    @Test fun fileNameValidation() {
        assertNull(LocalMediaRepository.validateName("Wedding 2026-06 #1"))
        assertNull(LocalMediaRepository.validateName("Đà Lạt"))
        listOf("", "  ", ".hidden", "a/b", "a\\b", "a:b", "a*b", "a?b", "a\"b", "a<b", "a|b", "x.part", "tab\there", "x".repeat(121))
            .forEach { assertTrue("'$it' should be rejected", LocalMediaRepository.validateName(it) != null) }
    }

    @Test fun metadataFormatting() {
        assertEquals("H.265 / HEVC", LocalMediaRepository.videoCodecName("video/hevc"))
        assertEquals("H.264 / AVC", LocalMediaRepository.videoCodecName("video/avc"))
        assertEquals("video/x-unknown", LocalMediaRepository.videoCodecName("video/x-unknown"))
        assertEquals("-0.7 EV", LocalMediaRepository.exposureBias("-7/10"))
        assertEquals("+1.0 EV", LocalMediaRepository.exposureBias("1"))
    }

    /** Large library: 50,000 metadata rows filtered, sorted and grouped without opening any file. */
    @Test fun largeLibraryBenchmark() {
        val n = 50_000
        System.gc(); val before = usedHeap()
        val big = List(n) { i ->
            val ext = listOf("JPG", "ARW", "HIF", "MP4")[i % 4]
            m("DSC%05d.$ext".format(i), 1_000_000L + i * 997L, now - (i % 365) * day, w = if (i % 3 == 0) 6192 else 0, h = 4128,
                model = if (i % 2 == 0) "ILCE-FX30" else null)
        }
        System.gc(); val perItem = (usedHeap() - before).toDouble() / n
        val favs = big.filterIndexed { i, _ -> i % 50 == 0 }.map { it.key }.toSet()
        val cases = listOf(
            "all · newest" to { MediaQuery.run(big, MediaFilter(), MediaSort.NEWEST, favs, now) },
            "photos · name" to { MediaQuery.run(big, MediaFilter(MediaCollection.PHOTOS), MediaSort.NAME, favs, now) },
            "search 'DSC1' · size" to { MediaQuery.run(big, MediaFilter(query = "DSC1"), MediaSort.SIZE, favs, now) },
            "FX30 + 4K-up + 30 days · type" to { MediaQuery.run(big, MediaFilter(models = setOf("ILCE-FX30"), resolutions = setOf(ResolutionBucket.UHD), dates = DateRange(now - 30 * day)), MediaSort.TYPE, favs, now) },
            "favourites · oldest" to { MediaQuery.run(big, MediaFilter(MediaCollection.FAVORITES), MediaSort.OLDEST, favs, now) },
        )
        val out = StringBuilder("SCAI Phase 12 library query benchmark (JVM/Robolectric on the build machine; not a phone)\n")
        out.append("items: $n · retained heap ≈ %.0f bytes per metadata row (measured, includes Uri)\n".format(perItem))
        for ((label, f) in cases) {
            repeat(3) { f() }
            val times = LongArray(7) { val t0 = System.nanoTime(); f(); System.nanoTime() - t0 }.sorted()
            val size = f().size
            out.append("%-34s results %6d · median %6.1f ms · max %6.1f ms\n".format(label, size, times[3] / 1e6, times.last() / 1e6))
        }
        val sorted = MediaQuery.run(big, MediaFilter(), MediaSort.NEWEST, favs, now)
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val t0 = System.nanoTime(); val groups = MediaQuery.group(sorted, MediaGrouping.DATE) { fmt.format(java.util.Date(it)) }; val gt = (System.nanoTime() - t0) / 1e6
        out.append("group by date: %d sections · %.1f ms\n".format(groups.size, gt))
        File("build/reports").mkdirs(); File("build/reports/scai-library-query.txt").writeText(out.toString())
        println(out)
        assertEquals(n, sorted.size)
        assertTrue("retained per row was $perItem", perItem < 2_000)
    }

    private fun usedHeap() = Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() }
}
