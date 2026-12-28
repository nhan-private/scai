package app.scai.domain

import androidx.test.core.app.ApplicationProvider
import app.scai.ScaiApplication
import app.scai.core.camera.CameraSession
import app.scai.core.camera.Capability
import app.scai.core.camera.MediaKind
import app.scai.core.camera.RemoteMediaItem
import app.scai.core.connection.LinkState
import app.scai.core.error.ErrorReporter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

/** The files of a card are those of the camera that is connected now, whatever a slower answer brings. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MediaControllerTest {
    private val graph = ApplicationProvider.getApplicationContext<ScaiApplication>().graph
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val session = MutableStateFlow<CameraSession?>(null)
    private val media = MediaController(CameraStateStore(MutableStateFlow(LinkState.Idle), session, scope), graph.transfers, graph.media, ErrorReporter(), scope)
    @After fun tearDown() = scope.cancel()

    private fun file(name: String) = RemoteMediaItem(name, name, 10L, null, MediaKind.PHOTO)
    private fun camera(card: suspend () -> List<RemoteMediaItem>) = TestCameraSession(setOf(Capability.CONTENT_BROWSE)).also { it.card = card }
    private fun shows(vararg names: String) = runBlocking { withTimeout(3000) { media.cardItems.first { l -> l.orEmpty().map { it.name } == names.toList() } } }

    @Test fun aListThatComesAfterTheNextCameraIsNotShown() {
        val slow = CompletableDeferred<List<RemoteMediaItem>>()
        session.value = camera { slow.await() }
        val old = media.loadCard()
        runBlocking { withTimeout(3000) { media.cardLoading.first { it } } }
        session.value = camera { listOf(file("B.JPG")) }
        runBlocking { media.loadCard().join() }
        shows("B.JPG")
        assertTrue("the first list is still being read", runBlocking { withTimeout(3000) { media.cardLoading.first { it } } })
        slow.complete(listOf(file("A.JPG"))); runBlocking { old.join() }
        shows("B.JPG")
        assertFalse(runBlocking { withTimeout(3000) { media.cardLoading.first { !it } } })
    }

    /** "The camera reports no photos" may be said only of a camera that was asked and answered. */
    @Test fun aCardThatWasNotReadIsNotAnEmptyOne() {
        fun card(read: Boolean) = runBlocking { withTimeout(3000) { media.cardItems.first { (it != null) == read } } }
        var card: () -> List<RemoteMediaItem> = { throw IOException("the camera is busy") }
        session.value = camera { card() }
        card(false)
        runBlocking { media.loadCard().join() }
        assertNull("the camera did not answer", media.cardItems.value)
        card = { emptyList() }
        runBlocking { media.loadCard().join() }
        assertEquals(emptyList<RemoteMediaItem>(), card(true))
        session.value = null; card(false)
    }

    @Test fun theListGoesWithTheCamera() {
        repeat(200) { n ->
            session.value = camera { listOf(file("$n.JPG")) }
            runBlocking { media.loadCard().join() }
            shows("$n.JPG"); Thread.sleep(1); assertEquals("$n.JPG", media.cardItems.value!!.single().name)
            session.value = null; shows()
        }
    }
}
