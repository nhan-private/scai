package app.scai.core.log

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The diagnostic report as a text file for another app. Android passes at most about 1 MB of plain text from one
 * app to another and stops the sender above that; a report written after a long session with a camera can be larger.
 */
object ReportFile {
    private const val KEEP = 5

    /** Longest report put on the clipboard, which has the same limit. */
    const val MAX_COPIED = 100_000

    fun name(at: Date = Date()): String = "SCAI-report-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(at)}.txt"

    /** Writes [report] to the app's cache, keeps the last few reports, and returns an intent that sends the file. */
    fun shareIntent(context: Context, report: String): Intent {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        dir.listFiles().orEmpty().sortedByDescending { it.lastModified() }.drop(KEEP - 1).forEach { it.delete() }
        val file = File(dir, name()).apply { writeText(report) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, file.name)
        send.clipData = ClipData.newRawUri("", uri)
        return send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
