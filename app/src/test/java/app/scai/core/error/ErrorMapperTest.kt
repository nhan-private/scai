package app.scai.core.error

import app.scai.core.camera.UnsupportedByCameraException
import app.scai.core.ptp.PtpException
import app.scai.core.ptp.PtpRc
import app.scai.core.remoteapi.RemoteApiClient
import app.scai.core.remoteapi.RemoteApiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

class ErrorMapperTest {
    private fun cat(t: Throwable) = ErrorMapper.map(t, "ISO").category

    @Test fun ptpResponseCodesMapToCategories() {
        assertEquals(ErrorCategory.CAMERA_BUSY, cat(PtpException("x", PtpRc.DeviceBusy)))
        assertEquals(ErrorCategory.UNSUPPORTED, cat(PtpException("x", PtpRc.OperationNotSupported)))
        assertEquals(ErrorCategory.CAMERA_REFUSED, cat(PtpException("x", PtpRc.ParameterNotSupported)))
        assertEquals(ErrorCategory.CONNECTION_LOST, cat(PtpException("USB read timed out or failed")))
        assertEquals(ErrorCategory.PROTOCOL, cat(PtpException("Dataset truncated at 4")))
    }

    @Test fun remoteApiCodesMapToCategories() {
        assertEquals(ErrorCategory.CAMERA_BUSY, cat(RemoteApiException(RemoteApiClient.ERR_NOT_AVAILABLE_NOW, "x")))
        assertEquals(ErrorCategory.UNSUPPORTED, cat(RemoteApiException(RemoteApiClient.ERR_NO_SUCH_METHOD, "x")))
    }

    @Test fun platformExceptionsMapToCategories() {
        assertEquals(ErrorCategory.TIMEOUT, cat(SocketTimeoutException()))
        assertEquals(ErrorCategory.PERMISSION, cat(SecurityException("CAMERA")))
        assertEquals(ErrorCategory.STORAGE, cat(IOException("No space left on device")))
        assertEquals(ErrorCategory.CONNECTION_LOST, cat(IOException("PTP/IP connection closed during data phase")))
        assertEquals(ErrorCategory.UNSUPPORTED, cat(UnsupportedByCameraException("nope")))
        assertEquals(ErrorCategory.NOT_APPLIED, cat(NotAppliedException("kept 400")))
        assertEquals(ErrorCategory.NOT_CONNECTED, cat(NotConnectedException()))
    }

    @Test fun displayIncludesActionAndRetryability() {
        val e = ErrorMapper.map(PtpException("x", PtpRc.DeviceBusy), "Capture")
        assertTrue(e.display.startsWith("Capture: "))
        assertTrue(e.retryable)
        assertFalse(ErrorMapper.map(UnsupportedByCameraException("x")).retryable)
    }

    /** People read SCAI's own sentences; the technical text of an exception only goes to the log. */
    @Test fun technicalTextsStayOutOfTheMessage() {
        val raw = "write failed: EIO (I/O error)"
        val e = ErrorMapper.map(IOException(raw), "Library", ErrorMapper.FILE)
        assertEquals(ErrorMapper.FILE, e.message)
        assertTrue(e.detail.orEmpty().contains(raw))
        assertEquals(ErrorMapper.PHONE_FULL, ErrorMapper.map(IOException("write failed: ENOSPC (No space left on device)")).message)
        assertEquals(ErrorMapper.MEMORY, ErrorMapper.map(OutOfMemoryError("Failed to allocate a 100663312 byte allocation"), fallback = ErrorMapper.FILE).message)
        assertEquals(ErrorMapper.UNEXPECTED, ErrorMapper.map(IllegalArgumentException("index 7 out of bounds")).message)
        assertEquals("The file is protected.", ErrorMapper.map(UserFacingException("The file is protected.")).message)
    }

    @Test fun reporterPublishesButIgnoresCancellation() = runBlocking {
        val r = ErrorReporter()
        assertNull(r.report(CancellationException("stop")))
        val got = launch { assertEquals(ErrorCategory.CAMERA_BUSY, r.errors.first().category) }
        yield()
        r.report(PtpException("x", PtpRc.DeviceBusy), "ISO")
        got.join()
    }

    @Test fun guardReturnsNullAndReportsOnFailure() = runBlocking {
        val r = ErrorReporter()
        assertEquals(5, r.guard("x") { 5 })
        assertNull(r.guard<Int>("x") { throw IOException("disk") })
    }
}
