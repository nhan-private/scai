package app.scai.core.log

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Parcel
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ReportFileTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    @Before fun freshProvider() {
        runCatching {
            val f = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
            (f.get(null) as MutableMap<*, *>).clear()
        }
    }

    @Test fun aVeryLongReportTravelsAsASmallIntentWithTheWholeTextInAFile() {
        val report = "0x9209 -> Access_Denied in=0 3.2ms\n".repeat(40_000)
        val send = ReportFile.shareIntent(app, report)
        val parcel = Parcel.obtain().also { send.writeToParcel(it, 0) }
        assertTrue("about 1 MB is Android's limit; this intent has ${parcel.dataSize()} bytes", parcel.dataSize() < 10_000)
        parcel.recycle()
        @Suppress("DEPRECATION") val uri = send.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)!!
        assertEquals("content", uri.scheme); assertEquals("${app.packageName}.files", uri.authority)
        assertEquals(report, File(app.cacheDir, "reports/${uri.lastPathSegment}").readText())
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test fun onlyTheLastReportsAreKept() {
        val dir = File(app.cacheDir, "reports").apply { mkdirs() }
        repeat(9) { File(dir, "old$it.txt").apply { writeText("x"); setLastModified(1_000_000L * (it + 1)) } }
        ReportFile.shareIntent(app, "new")
        val left = dir.list().orEmpty().toSet()
        assertEquals(5, left.size); assertTrue(left.containsAll(listOf("old8.txt", "old7.txt", "old6.txt", "old5.txt")))
    }
}
