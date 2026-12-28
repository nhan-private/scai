package app.scai.core.video

import org.json.JSONObject

/** How a framed video is saved. */
data class MovieSettings(
    val mode: Mode = Mode.STRAIGHT,
    // ---- only for a smaller file
    val size: Size = Size.SAME,
    val codec: Codec = Codec.HEVC,
    /** Megabits per second; null: what SCAI suggests for this video. */
    val mbps: Double? = null,
    /** Pictures per second; null: as many as the video has. */
    val fps: Int? = null,
    // ---- for both
    /** What a Sony camera noted for every picture goes along. */
    val cameraData: Boolean = true,
) {
    enum class Mode { /** Bitrate, pictures per second, sound and camera data as in the recording. */ STRAIGHT, SMALLER }
    /** The shorter side of the finished picture. */
    enum class Size(val side: Int?) { SAME(null), UHD(2160), QHD(1440), FHD(1080), HD(720) }
    enum class Codec(val mime: String) { HEVC("video/hevc"), AVC("video/avc") }

    /** Bitrate and pictures per second belong to one video, so they are not kept for the next one. */
    fun toJson(): JSONObject = JSONObject().put("mode", mode.name).put("size", size.name).put("codec", codec.name).put("cameraData", cameraData)

    companion object {
        fun of(o: JSONObject) = MovieSettings(
            Mode.entries.firstOrNull { it.name == o.optString("mode") } ?: Mode.STRAIGHT, Size.entries.firstOrNull { it.name == o.optString("size") } ?: Size.SAME,
            Codec.entries.firstOrNull { it.name == o.optString("codec") } ?: Codec.HEVC, cameraData = o.optBoolean("cameraData", true))
    }
}
