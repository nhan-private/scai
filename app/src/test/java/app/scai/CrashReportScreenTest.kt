package app.scai

import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** A crash from the previous run is shown once with plain views, then the app opens normally. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class CrashReportScreenTest {
    private val app get() = ApplicationProvider.getApplicationContext<ScaiApplication>()

    @After fun cleanUp() = ScaiApplication.clearCrash(app)

    private fun texts(v: View): List<String> = when (v) {
        is TextView -> listOf(v.text.toString())
        is ViewGroup -> (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
        else -> emptyList()
    }

    private fun buttons(v: View): List<Button> = when (v) {
        is Button -> listOf(v)
        is ViewGroup -> (0 until v.childCount).flatMap { buttons(v.getChildAt(it)) }
        else -> emptyList()
    }

    @Test fun previousCrashIsShownOnceThenTheAppOpens() {
        ScaiApplication.writeCrash(app, Thread.currentThread(), IllegalStateException("boom at start"))
        assertTrue(ScaiApplication.crashReportPending(app))

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<ViewGroup>(android.R.id.content)
        val all = texts(root).joinToString("\n")
        assertTrue(all, all.contains("boom at start"))
        assertTrue(all, all.contains("SCAI " + BuildConfig.VERSION_NAME))
        assertFalse("shown only once", ScaiApplication.crashReportPending(app))

        // "Open SCAI" replaces the report with the normal Compose UI.
        val open = buttons(root).last()
        open.performClick()
        val after = texts(activity.findViewById(android.R.id.content)).joinToString("\n")
        assertFalse(after.contains("boom at start"))

        // The next launch goes straight to the app (not opened here: Compose's endless animations keep
        // Robolectric's looper from idling); the report stays available in diagnostics.
        assertFalse(ScaiApplication.crashReportPending(app))
        assertNotNull(ScaiApplication.lastCrash(app))
    }

    @Test fun crashFileHoldsVersionDeviceAndStack() {
        ScaiApplication.writeCrash(app, Thread.currentThread(), RuntimeException("x"))
        val text = File(app.filesDir, "last_crash.txt").readText()
        assertTrue(text.contains("(${BuildConfig.VERSION_CODE})"))
        assertTrue(text.contains("RuntimeException: x"))
    }
}
