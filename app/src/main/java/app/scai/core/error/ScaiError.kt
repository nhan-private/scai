package app.scai.core.error

import android.database.sqlite.SQLiteFullException
import app.scai.core.camera.UnsupportedByCameraException
import app.scai.core.log.ScaiLog
import app.scai.core.ptp.PtpException
import app.scai.core.ptp.PtpRc
import app.scai.core.remoteapi.RemoteApiClient
import app.scai.core.remoteapi.RemoteApiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException

enum class ErrorCategory {
    /** No camera session. */
    NOT_CONNECTED,
    /** The camera/protocol does not offer this function (not an app fault). */
    UNSUPPORTED,
    /** Temporarily unavailable (camera busy, writing to card, menu open…). Retrying may work. */
    CAMERA_BUSY,
    /** The camera explicitly rejected the request (response code or API error). */
    CAMERA_REFUSED,
    /** The camera accepted the command but did not apply the requested value. */
    NOT_APPLIED,
    /** The link dropped or the transport was closed. */
    CONNECTION_LOST,
    TIMEOUT,
    /** Android permission missing or revoked. */
    PERMISSION,
    /** Writing/reading Android storage failed. */
    STORAGE,
    /** Malformed or unexpected protocol data. */
    PROTOCOL,
    UNKNOWN,
}

/** A user-presentable error with enough technical detail for diagnostics. */
data class ScaiError(
    val category: ErrorCategory,
    /** What the user tried to do, e.g. "ISO" or "Capture". May be null. */
    val action: String?,
    /** Short explanation suitable for a toast/banner. */
    val message: String,
    /** Technical detail (exception class/message, PTP response code) for logs. */
    val detail: String,
) {
    val retryable: Boolean get() = category in setOf(ErrorCategory.CAMERA_BUSY, ErrorCategory.TIMEOUT, ErrorCategory.CONNECTION_LOST)
    val display: String get() = if (action.isNullOrBlank()) message else "$action: $message"
}

class NotConnectedException(message: String = "Connect a camera first") : Exception(message)

/** Raised when the camera accepted a value change but reports a different value afterwards. */
class NotAppliedException(message: String) : Exception(message)

/**
 * Thrown where SCAI itself wrote [message] as a full sentence for the person using the app. Every other
 * exception text is technical: people read the fallback of [ErrorMapper.map], and the text goes to the log.
 */
open class UserFacingException(message: String, val category: ErrorCategory = ErrorCategory.STORAGE) : IOException(message)

/** Single place that turns exceptions into [ScaiError]s. Pure Kotlin; unit-tested. */
object ErrorMapper {
    const val UNEXPECTED = "SCAI ran into an unexpected problem. Try again."
    const val FILE = "The file could not be read or written."
    const val PICTURE = "The picture from the camera could not be shown."
    const val PHONE_FULL = "This phone is full. Free some space, then try again."
    const val MEMORY = "The phone does not have enough memory left. Close other apps, then try again."

    /** [fallback] is what people read when the exception only carries a technical text. */
    fun map(t: Throwable, action: String? = null, fallback: String = UNEXPECTED): ScaiError {
        val detail = "${t.javaClass.simpleName}: ${t.message}"
        fun err(c: ErrorCategory, msg: String) = ScaiError(c, action, msg, detail)
        return when (t) {
            is UserFacingException -> err(t.category, t.message ?: fallback)
            is NotConnectedException -> err(ErrorCategory.NOT_CONNECTED, t.message ?: "Connect a camera first")
            is UnsupportedByCameraException -> err(ErrorCategory.UNSUPPORTED, t.message ?: "Not supported by this camera")
            is NotAppliedException -> err(ErrorCategory.NOT_APPLIED, t.message ?: "The camera did not apply the change")
            is PtpException -> when (t.responseCode) {
                PtpRc.DeviceBusy -> err(ErrorCategory.CAMERA_BUSY, "The camera is busy. Try again in a moment.")
                PtpRc.OperationNotSupported -> err(ErrorCategory.UNSUPPORTED, "This camera cannot do this.")
                PtpRc.SessionNotOpen -> err(ErrorCategory.CONNECTION_LOST, "Lost contact with the camera.")
                PtpRc.StoreFull -> err(ErrorCategory.CAMERA_REFUSED, "The camera's memory card is full.")
                0 -> if (looksLikeLinkLoss(t.message)) err(ErrorCategory.CONNECTION_LOST, "Lost contact with the camera.")
                    else err(ErrorCategory.PROTOCOL, "SCAI did not understand the camera's answer.")
                else -> err(ErrorCategory.CAMERA_REFUSED, "The camera refused the request (${PtpRc.name(t.responseCode)}).")
            }
            is RemoteApiException -> when (t.code) {
                RemoteApiClient.ERR_NOT_AVAILABLE_NOW -> err(ErrorCategory.CAMERA_BUSY, "The camera cannot do this right now.")
                RemoteApiClient.ERR_NO_SUCH_METHOD -> err(ErrorCategory.UNSUPPORTED, "This camera cannot do this.")
                else -> err(ErrorCategory.CAMERA_REFUSED, "The camera refused the request (${t.code}).")
            }
            is TimeoutCancellationException, is SocketTimeoutException -> err(ErrorCategory.TIMEOUT, "The camera did not answer in time.")
            is SecurityException -> err(ErrorCategory.PERMISSION, "SCAI needs a permission from Android for this.")
            is ConnectException, is EOFException, is SocketException -> err(ErrorCategory.CONNECTION_LOST, "Lost contact with the camera.")
            is IOException -> if (looksLikeLinkLoss(t.message)) err(ErrorCategory.CONNECTION_LOST, "Lost contact with the camera.")
                else err(ErrorCategory.STORAGE, if (isPhoneFull(t.message)) PHONE_FULL else fallback)
            is SQLiteFullException -> err(ErrorCategory.STORAGE, PHONE_FULL)
            is OutOfMemoryError -> err(ErrorCategory.UNKNOWN, MEMORY)
            is IllegalStateException -> if (looksLikeLinkLoss(t.message)) err(ErrorCategory.CONNECTION_LOST, "Lost contact with the camera.")
                else err(ErrorCategory.UNKNOWN, fallback)
            else -> err(ErrorCategory.UNKNOWN, fallback)
        }
    }

    private fun isPhoneFull(msg: String?) = msg != null && ("ENOSPC" in msg || "No space left" in msg)

    private fun looksLikeLinkLoss(msg: String?): Boolean {
        val m = msg?.lowercase() ?: return false
        return listOf("closed", "usb read", "usb write", "connection", "timed out", "no container").any { it in m }
    }
}

/**
 * Collects errors from every feature module: logs them once and publishes them to the UI.
 * Cancellation is never reported (it is how coroutines stop, not a failure).
 */
class ErrorReporter {
    private val _errors = MutableSharedFlow<ScaiError>(extraBufferCapacity = 32)
    val errors: SharedFlow<ScaiError> = _errors.asSharedFlow()

    fun report(t: Throwable, action: String? = null, tag: String = "SCAI", fallback: String = ErrorMapper.UNEXPECTED): ScaiError? {
        if (t is CancellationException && t !is TimeoutCancellationException) return null
        val e = ErrorMapper.map(t, action, fallback)
        val level = if (e.category == ErrorCategory.UNSUPPORTED || e.category == ErrorCategory.NOT_CONNECTED) "W" else "E"
        if (level == "W") ScaiLog.w(tag, "${e.display} [${e.category}] ${e.detail}") else ScaiLog.e(tag, "${e.display} [${e.category}]", t)
        _errors.tryEmit(e)
        return e
    }

    fun report(error: ScaiError) {
        ScaiLog.w("SCAI", "${error.display} [${error.category}] ${error.detail}")
        _errors.tryEmit(error)
    }

    /** Runs [block], reporting any failure. Returns the result or null on failure. */
    suspend fun <T> guard(action: String?, block: suspend () -> T): T? = try {
        block()
    } catch (t: Throwable) {
        if (t is CancellationException && t !is TimeoutCancellationException) throw t
        report(t, action); null
    }
}
