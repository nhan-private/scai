package app.scai.core.media

import android.graphics.ImageDecoder
import android.media.MediaCodecInfo.CodecProfileLevel
import android.media.MediaCodecList
import android.os.Build

/**
 * Phase 17.5: what this phone's decoders report, for the diagnostics export.
 *
 * Sony bodies record H.264 (XAVC S / XAVC S-I, up to High 4:2:2 Intra 10-bit) and H.265 (XAVC HS, up to
 * 4:2:2 10-bit). Android only guarantees H.264 Baseline/Main/High and HEVC Main; 10-bit and 4:2:2 profiles are
 * optional per device (developer.android.com "Supported media formats"). Rather than guess, SCAI lists the
 * profiles each decoder declares via [MediaCodecList] so one export answers "can this phone play the file?".
 * The list is what the decoder *declares*; actual playback of a given file is NOT VERIFIED until tried.
 */
object DecoderSupport {

    private val avcProfiles = mapOf(
        CodecProfileLevel.AVCProfileBaseline to "Baseline", CodecProfileLevel.AVCProfileMain to "Main",
        CodecProfileLevel.AVCProfileExtended to "Extended", CodecProfileLevel.AVCProfileHigh to "High",
        CodecProfileLevel.AVCProfileHigh10 to "High 10", CodecProfileLevel.AVCProfileHigh422 to "High 4:2:2",
        CodecProfileLevel.AVCProfileHigh444 to "High 4:4:4", CodecProfileLevel.AVCProfileConstrainedBaseline to "Constrained Baseline",
        CodecProfileLevel.AVCProfileConstrainedHigh to "Constrained High",
    )
    private val hevcProfiles = mapOf(
        CodecProfileLevel.HEVCProfileMain to "Main", CodecProfileLevel.HEVCProfileMain10 to "Main 10",
        CodecProfileLevel.HEVCProfileMainStill to "Main Still", CodecProfileLevel.HEVCProfileMain10HDR10 to "Main 10 HDR10",
        CodecProfileLevel.HEVCProfileMain10HDR10Plus to "Main 10 HDR10+",
    )

    fun profileName(mime: String, profile: Int): String =
        (if (mime == "video/avc") avcProfiles[profile] else if (mime == "video/hevc") hevcProfiles[profile] else null)
            ?: "profile $profile"

    fun report(): String = buildString {
        appendLine("--- phone decoders (declared by the device; Phase 17.5) ---")
        val infos = runCatching { MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.toList() }.getOrDefault(emptyList())
        for (mime in listOf("video/avc", "video/hevc", "video/mpeg2", "video/x-vnd.on2.vp9", "video/av01")) {
            val decoders = infos.filter { !it.isEncoder && it.supportedTypes.any { t -> t.equals(mime, true) } }
            if (decoders.isEmpty()) { appendLine("$mime: no decoder"); continue }
            decoders.forEach { info ->
                val caps = runCatching { info.getCapabilitiesForType(mime) }.getOrNull()
                val profiles = caps?.profileLevels?.map { profileName(mime, it.profile) }?.distinct().orEmpty()
                val sizes = caps?.videoCapabilities?.let { "max ${it.supportedWidths.upper}×${it.supportedHeights.upper}" } ?: ""
                val hw = if (Build.VERSION.SDK_INT >= 29) (if (info.isHardwareAccelerated) "hardware" else "software") else "?"
                appendLine("$mime: ${info.name} ($hw, $sizes) profiles: ${profiles.joinToString().ifBlank { "none declared" }}")
            }
        }
        appendLine("HEIF still images: ${runCatching { ImageDecoder.isMimeTypeSupported("image/heif") }.getOrNull() ?: "unknown"}")
        appendLine("Note: 4:2:2 and HEVC range-extension profiles have no Android constant; they appear as \"profile N\" when declared.")
    }
}
