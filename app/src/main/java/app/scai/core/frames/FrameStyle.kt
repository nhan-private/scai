package app.scai.core.frames

import org.json.JSONArray
import org.json.JSONObject

/** The mark beside the details. AUTO is Sony's word mark, or the mark of the lens where a frame is about the lens. */
enum class Mark(val label: String) {
    AUTO("Automatic"), NONE("No logo"), SONY("SONY"), ALPHA("α"), G_MASTER("G Master"), G("G lens"), ZEISS("ZEISS"), CINEMA_LINE("Cinema Line"), CINE_ALTA("CineAlta"), OWN("Your logo"),
    SIGMA("SIGMA"), TAMRON("TAMRON"), VILTROX("VILTROX"), ARRI("ARRI")
}

enum class Device(val label: String) { BODY("Camera"), LENS("Lens"), BOTH("Camera and lens"), OWN("Your picture"), NONE("No picture") }

enum class Field(val label: String) {
    MODEL("Camera"), LENS("Lens"), FOCAL("Focal length"), APERTURE("Aperture"), SHUTTER("Shutter speed"), ISO("ISO"), DATE("Date"), TIME("Time"), PLACE("Place"), COORDINATES("Coordinates"), AUTHOR("Photographer")
}

enum class Ground(val label: String) {
    WHITE("White"), PAPER("Paper"), GREY("Grey"), BLACK("Black"), BLUR_LIGHT("Blurred, light"), BLUR_DARK("Blurred, dark"), GRADIENT("Gradient from the photo"), PHOTO("Colour from the photo"), COLOR("Your colour")
}

/** Shape of the whole picture; ORIGINAL is whatever the frame needs. */
enum class Ratio(val label: String, val value: Float?) { ORIGINAL("Automatic", null), SQUARE("1:1", 1f), PORTRAIT("4:5", .8f), CLASSIC("3:4", .75f), STORY("9:16", .5625f), LANDSCAPE("3:2", 1.5f), WIDE("16:9", 16 / 9f) }

/** Texts that a person can write into a frame. */
enum class Slot(val label: String) { TITLE("Title"), LINE("Second line"), PLACE("Place"), AUTHOR("Photographer") }

/** Where a mark lies on the photo; [x] and [y] are 0 at the left and the top, 1 at the right and the bottom. */
enum class Spot(val label: String, val x: Float, val y: Float) {
    TOP_LEFT("Top left", 0f, 0f), TOP("Top", .5f, 0f), TOP_RIGHT("Top right", 1f, 0f),
    LEFT("Left", 0f, .5f), MIDDLE("Middle", .5f, .5f), RIGHT("Right", 1f, .5f),
    BOTTOM_LEFT("Bottom left", 0f, 1f), BOTTOM("Bottom", .5f, 1f), BOTTOM_RIGHT("Bottom right", 1f, 1f),
}

/** The colour of letters on the photo; AUTO takes the one that can be read there. */
enum class Letters(val label: String) { AUTO("Automatic letter colour"), WHITE("White letters"), BLACK("Dark letters") }

/** What can be changed in a frame. A frame names the ones that have an effect; the editor shows only those. */
enum class Control { MARK, DEVICE, FIELDS, GROUND, SHADOW, CORNER, MARGIN, TEXT_SIZE, AVATAR, SPOT, LETTERS, GLASS }

/**
 * Everything a person can change in a frame, and nothing about one particular photo: a saved style (a "recipe") fits every photo.
 * Null means "as the frame is designed".
 */
data class FrameStyle(
    val template: String,
    val mark: Mark = Mark.AUTO,
    val device: Device? = null,
    val hidden: Set<Field> = emptySet(),
    val ground: Ground? = null,
    val color: Int = 0xFFE9E2D6.toInt(),
    /** 0..1, from none to the strongest; see [Kit.shadow] and [Kit.corner]. */
    val shadow: Float? = null,
    val corner: Float? = null,
    /** 0..1; .5 is the designed value for the sizes and margins. */
    val margin: Float = .5f,
    val markSize: Float = .5f,
    val deviceSize: Float = .5f,
    val textSize: Float = .5f,
    val ratio: Ratio = Ratio.ORIGINAL,
    val texts: Map<Slot, String> = emptyMap(),
    /** Names of the person's own pictures (see [GearPictures]). */
    val ownMark: String? = null,
    val ownDevice: String? = null,
    val avatar: String? = null,
    val spot: Spot? = null,
    val letters: Letters = Letters.AUTO,
    /** How much the glass of a frame lets through: 0 = milky, .5 = as designed, 1 = clear. */
    val glass: Float = .5f,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("template", template); put("mark", mark.name); device?.let { put("device", it.name) }
        put("hidden", JSONArray(hidden.map { it.name })); ground?.let { put("ground", it.name) }; put("color", color)
        shadow?.let { put("shadow", it.toDouble()) }; corner?.let { put("corner", it.toDouble()) }; put("margin", margin.toDouble())
        put("markSize", markSize.toDouble()); put("deviceSize", deviceSize.toDouble()); put("textSize", textSize.toDouble()); put("ratio", ratio.name)
        put("texts", JSONObject(texts.mapKeys { it.key.name }))
        ownMark?.let { put("ownMark", it) }; ownDevice?.let { put("ownDevice", it) }; avatar?.let { put("avatar", it) }
        spot?.let { put("spot", it.name) }; put("letters", letters.name); put("glass", glass.toDouble())
    }

    companion object {
        /** Reads what [toJson] wrote; an entry that this version does not know is left out, so that an older or newer recipe still opens. */
        fun of(o: JSONObject): FrameStyle? {
            val template = o.optString("template").takeIf { id -> FrameTemplates.all.any { it.id == id } } ?: return null
            fun <T : Enum<T>> pick(all: List<T>, key: String): T? = o.optString(key).let { n -> all.firstOrNull { it.name == n } }
            fun part(key: String, default: Float) = o.optDouble(key, default.toDouble()).toFloat().let { if (it.isFinite()) it.coerceIn(0f, 1f) else default }
            fun text(key: String) = o.optString(key).takeIf { it.isNotEmpty() }
            val hidden = o.optJSONArray("hidden")?.let { a -> (0 until a.length()).mapNotNull { i -> Field.entries.firstOrNull { it.name == a.optString(i) } }.toSet() }.orEmpty()
            val texts = o.optJSONObject("texts")?.let { t -> Slot.entries.mapNotNull { s -> if (t.has(s.name)) s to t.optString(s.name) else null }.toMap() }.orEmpty()
            return FrameStyle(template, pick(Mark.entries, "mark") ?: Mark.AUTO, pick(Device.entries, "device"), hidden, pick(Ground.entries, "ground"), o.optInt("color", 0xFFE9E2D6.toInt()),
                if (o.has("shadow")) part("shadow", .3f) else null, if (o.has("corner")) part("corner", .3f) else null, part("margin", .5f), part("markSize", .5f), part("deviceSize", .5f), part("textSize", .5f),
                pick(Ratio.entries, "ratio") ?: Ratio.ORIGINAL, texts, text("ownMark"), text("ownDevice"), text("avatar"),
                pick(Spot.entries, "spot"), pick(Letters.entries, "letters") ?: Letters.AUTO, part("glass", .5f))
        }
    }
}

enum class Category(val label: String) {
    GEAR("Cameras and lenses"), SHOT_ON("Shot on"), WHITE("White border"), BLUR("Blurred background"), DEVICE("With the camera"), IMAGE("Picture frames"), GLASS("Liquid glass"), BAR("Information bar"),
    SIDE("Beside the photo"), CARD("Cards"), COLOR("Colours of the photo"), TICKET("Travel tickets"), LIGHT("Light and colour"), CORNER("In the corner"), MOVIE("Film subtitles"), AUTHOR("With your name"), GRADUATION("Graduation"),
}

enum class Badge { HOT, NEW }
