package app.scai.core.camera

/**
 * Remote shooting and media-transfer support for the connected session (Phase 08).
 *
 * As with [ControlSupport], the level is derived only from what the session reports (capabilities,
 * connection kind, whether a recording-state property exists), never from the model name, and
 * hardware verification is kept separate: no feature has been confirmed on a physical camera.
 */
enum class MediaFeature(val label: String) {
    REMOTE_PHOTO_CAPTURE("Remote photo capture"),
    REMOTE_VIDEO_RECORDING("Remote video recording"),
    MEDIA_LISTING("Media listing (camera card)"),
    THUMBNAILS("Thumbnails from the camera"),
    PHOTO_TRANSFER("Photo transfer"),
    VIDEO_TRANSFER("Video transfer"),
    RAW_TRANSFER("RAW transfer"),
    HEIF_TRANSFER("HEIF transfer"),
    DELETE_ON_CAMERA("Delete files on the camera"),
}

data class MediaFeatureSupport(
    val feature: MediaFeature,
    val level: SupportLevel,
    val reason: String,
    /** True only when confirmed on a physical camera (none yet). */
    val hardwareVerified: Boolean = false,
)

object MediaSupport {
    fun evaluate(caps: Set<Capability>, kind: ConnectionKind, recordingStateReported: Boolean): List<MediaFeatureSupport> =
        MediaFeature.entries.map { evaluate(it, caps, kind, recordingStateReported) }

    fun evaluate(f: MediaFeature, caps: Set<Capability>, kind: ConnectionKind, recordingStateReported: Boolean): MediaFeatureSupport {
        fun full(why: String) = MediaFeatureSupport(f, SupportLevel.FULL, why)
        fun partial(why: String) = MediaFeatureSupport(f, SupportLevel.PARTIAL, why)
        fun none(why: String) = MediaFeatureSupport(f, SupportLevel.UNSUPPORTED, why)
        val remoteApi = kind == ConnectionKind.WIFI_REMOTE_API
        val originals = Capability.DIRECT_TRANSFER_ORIGINAL in caps
        val card = Capability.CONTENT_TRANSFER in caps
        return when (f) {
            MediaFeature.REMOTE_PHOTO_CAPTURE ->
                if (Capability.STILL_CAPTURE in caps) full("camera reports still capture on this connection") else none("no still capture on this connection")
            MediaFeature.REMOTE_VIDEO_RECORDING -> when {
                Capability.MOVIE_RECORD !in caps -> none("no movie recording on this connection")
                recordingStateReported -> full("start/stop, confirmed from the camera's recording state")
                else -> partial("start/stop works, but the camera reports no recording state: SCAI cannot confirm that recording started")
            }
            MediaFeature.MEDIA_LISTING ->
                if (Capability.CONTENT_BROWSE in caps) full("the card can be listed") else none("the card cannot be listed on this connection (PC Remote mode lists nothing; use MTP)")
            MediaFeature.THUMBNAILS ->
                if (Capability.CONTENT_BROWSE in caps) partial("when the camera embeds a thumbnail in the file; the low-resolution camera thumbnail only")
                else none("no card listing on this connection")
            MediaFeature.PHOTO_TRANSFER -> when {
                originals || card -> full(if (originals) "new captures are delivered as originals" else "card files can be imported")
                Capability.DIRECT_TRANSFER_POSTVIEW in caps -> partial("only a reduced postview is delivered, not the original")
                else -> none("no photo transfer on this connection")
            }
            MediaFeature.VIDEO_TRANSFER ->
                if (Capability.MOVIE_TRANSFER in caps) full("movie files can be imported from the card")
                else none("movies stay on the card (PC Remote mode cannot transfer them; use MTP)")
            MediaFeature.RAW_TRANSFER -> when {
                remoteApi -> none("the Wi-Fi Remote API never delivers RAW files")
                originals || card -> full("RAW files are transferred byte for byte when the camera records them")
                else -> none("no original-file transfer on this connection")
            }
            MediaFeature.HEIF_TRANSFER -> when {
                originals || card -> full("HEIF (.HIF) files are transferred byte for byte when the camera records them")
                else -> none("no original-file transfer on this connection")
            }
            MediaFeature.DELETE_ON_CAMERA ->
                if (Capability.CONTENT_DELETE in caps) full("the camera lists DeleteObject; each deletion needs the user's confirmation")
                else none("the camera does not offer deleting files on this connection")
        }
    }

    /** Plain-text table for the diagnostics report. */
    fun report(caps: Set<Capability>, kind: ConnectionKind, recordingStateReported: Boolean): String = buildString {
        appendLine("Media support (this connection; hardware verification: NOT VERIFIED for every feature):")
        for (s in evaluate(caps, kind, recordingStateReported)) {
            appendLine("  ${s.level.name.padEnd(11)} ${s.feature.label}: ${s.reason}")
        }
    }
}
