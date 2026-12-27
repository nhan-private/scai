package app.scai.core.video

import android.media.MediaCodecInfo
import android.media.MediaCodecInfo.CodecProfileLevel
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import app.scai.core.log.ScaiLog

/** What one of the phone's encoders promises. */
internal class Encoder(
    val name: String, val mime: String, /** Runs on the video chip. */ val hardware: Boolean,
    /** The most bits per second. */
    val most: Int,
    /** The numbers that the longer and the shorter side must be multiples of. */
    val stepLong: Int, val stepShort: Int,
    /** Takes HLG and PQ with ten bits. */
    val hlg: Boolean, val pq: Boolean,
    /** Takes ordinary colours with ten bits. */
    val deep: Boolean,
    private val sizes: (Int, Int) -> Boolean,
) {
    /** An upright picture is encoded lying on its side, with a note for the player to turn it: that works on more phones. */
    fun takes(w: Int, h: Int) = sizes(maxOf(w, h), minOf(w, h))
}

/** What this phone can write. */
internal fun interface Encoders {
    /** The encoders for a kind of video, the best one first. */
    fun of(mime: String): List<Encoder>
    /** Whether the phone can read this kind of sound. */
    fun hears(mime: String): Boolean = true
}

/** The encoders of this phone, as Android describes them. */
internal object PhoneEncoders : Encoders {
    private val known = HashMap<String, List<Encoder>>()

    @Synchronized override fun of(mime: String): List<Encoder> = known.getOrPut(mime) {
        runCatching { MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { it.isEncoder && !it.isAlias && it.supportedTypes.any { t -> t.equals(mime, true) } }.mapNotNull { c -> runCatching { read(c, mime) }.getOrNull() } }
            .onFailure { ScaiLog.w("Video", "Encoders: ${it.message}") }.getOrDefault(emptyList()).sortedByDescending { it.hardware }
    }

    override fun hears(mime: String) = runCatching { MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { !it.isEncoder && it.supportedTypes.any { t -> t.equals(mime, true) } } }.getOrDefault(false)

    private fun read(c: MediaCodecInfo, mime: String): Encoder? {
        val can = c.getCapabilitiesForType(mime); val v = can.videoCapabilities ?: return null
        if (MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface !in can.colorFormats) return null
        val ten = Build.VERSION.SDK_INT >= 33 && MediaCodecInfo.CodecCapabilities.COLOR_Format32bitABGR2101010 in can.colorFormats && DeepColour.possible
        val profiles = can.profileLevels.map { it.profile }
        fun feature(name: String) = runCatching { can.isFeatureSupported(name) }.getOrDefault(false)
        val any = ten && Build.VERSION.SDK_INT >= 33 && feature(MediaCodecInfo.CodecCapabilities.FEATURE_HdrEditing)
        val hlg = any || ten && Build.VERSION.SDK_INT >= 35 && feature(MediaCodecInfo.CodecCapabilities.FEATURE_HlgEditing)
        val hevc = mime == MediaFormat.MIMETYPE_VIDEO_HEVC
        return Encoder(c.name, mime, c.isHardwareAccelerated, v.bitrateRange.upper, v.widthAlignment.coerceAtLeast(2), v.heightAlignment.coerceAtLeast(2),
            hlg && hevc && CodecProfileLevel.HEVCProfileMain10 in profiles, any && hevc && CodecProfileLevel.HEVCProfileMain10HDR10 in profiles, ten && hevc && CodecProfileLevel.HEVCProfileMain10 in profiles, v::isSizeSupported)
    }
}
