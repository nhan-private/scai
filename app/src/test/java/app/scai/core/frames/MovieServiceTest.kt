package app.scai.core.frames

import android.content.pm.ServiceInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The service that lets SCAI finish a framed video while another app is on the screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MovieServiceTest {
    /** androidx.core 1.18.0 passed "no type" on, and Android 15 refused the service: the video was only as safe as SCAI's window. */
    @Test fun `Android is told what the service does`() {
        val s = Robolectric.buildService(MovieService::class.java).create()
        assertNotNull("in the foreground, with its notification", shadowOf(s.get()).lastForegroundNotification)
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING, s.get().foregroundServiceType)
        s.destroy()
    }
}
