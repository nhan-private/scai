package app.scai.core.frames

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.annotation.DrawableRes
import app.scai.R
import java.time.LocalDateTime

/**
 * The photographs of the frame gallery, until the person chooses one of their own. They are real photographs that their makers gave away
 * free of rights (CC0; names and sources in docs/PHOTO_FRAMES.md). The camera and lens written below them are examples: they show
 * what a frame looks like and do not say what the photo was taken with.
 */
object SamplePhoto {
    const val KEY = "sample:"

    private class Shot(val name: String, @param:DrawableRes val id: Int, val focal: Double, val aperture: Double, val shutter: Double, val iso: Int, val at: LocalDateTime)
    private class Kit(val model: String, val lens: String)

    private fun at(month: Int, day: Int, hour: Int, minute: Int) = LocalDateTime.of(2026, month, day, hour, minute)
    private val SHOTS = listOf(
        Shot("dunes", R.drawable.sample_dunes, 24.0, 2.8, 1 / 60.0, 1600, at(4, 18, 18, 42)), Shot("lake", R.drawable.sample_lake, 24.0, 8.0, 1 / 125.0, 100, at(10, 9, 7, 26)),
        Shot("canyon", R.drawable.sample_canyon, 35.0, 5.6, 1 / 80.0, 100, at(9, 27, 18, 12)), Shot("moon", R.drawable.sample_moon, 200.0, 8.0, 1 / 250.0, 200, at(8, 28, 19, 5)),
        Shot("bridge", R.drawable.sample_bridge, 15.0, 1.4, 1 / 50.0, 800, at(11, 14, 20, 37)), Shot("pier", R.drawable.sample_pier, 24.0, 4.0, 1 / 30.0, 200, at(6, 21, 18, 58)),
        Shot("ridge", R.drawable.sample_ridge, 55.0, 5.6, 1 / 640.0, 100, at(1, 17, 9, 40)), Shot("rock", R.drawable.sample_rock, 35.0, 5.6, 1 / 200.0, 100, at(5, 3, 16, 24)),
        Shot("forest", R.drawable.sample_forest, 50.0, 2.8, 1 / 160.0, 200, at(7, 12, 8, 8)), Shot("pool", R.drawable.sample_pool, 24.0, 8.0, 1 / 100.0, 100, at(3, 22, 7, 45)),
        Shot("coffee", R.drawable.sample_coffee, 40.0, 2.5, 1 / 125.0, 400, at(12, 6, 9, 15)), Shot("gull", R.drawable.sample_gull, 200.0, 2.8, 1 / 2000.0, 160, at(9, 5, 17, 31)),
        Shot("sea", R.drawable.sample_sea, 70.0, 4.0, 1 / 1000.0, 100, at(2, 11, 10, 52)), Shot("pastel", R.drawable.sample_pastel, 35.0, 8.0, 1 / 60.0, 100, at(5, 30, 5, 48)),
        Shot("grass", R.drawable.sample_grass, 85.0, 1.8, 1 / 800.0, 100, at(10, 18, 17, 24)), Shot("rose", R.drawable.sample_rose, 90.0, 2.8, 1 / 250.0, 200, at(4, 2, 8, 33)),
        Shot("tunnel", R.drawable.sample_tunnel, 24.0, 4.0, 1 / 80.0, 400, at(11, 1, 11, 20)), Shot("fruit", R.drawable.sample_fruit, 50.0, 2.0, 1 / 100.0, 320, at(12, 20, 15, 6)),
        Shot("fisher", R.drawable.sample_fisher, 135.0, 5.6, 1 / 1250.0, 100, at(7, 25, 17, 55)), Shot("hikers", R.drawable.sample_hikers, 40.0, 8.0, 1 / 1000.0, 100, at(1, 24, 10, 10)),
        Shot("boats", R.drawable.sample_boats, 50.0, 4.0, 1 / 500.0, 100, at(6, 14, 17, 47)),
    ).associateBy { it.name }

    private val A7M4 = Kit("ILCE-7M4", "FE 35mm F1.4 GM"); private val A1M2 = Kit("ILCE-1M2", "FE 50mm F1.2 GM"); private val A7M5 = Kit("ILCE-7M5", "FE 24-70mm F2.8 GM II")
    private val A7CM2 = Kit("ILCE-7CM2", "FE 40mm F2.5 G"); private val A7RM5 = Kit("ILCE-7RM5", "FE 70-200mm F2.8 GM OSS II"); private val FX30 = Kit("ILME-FX30", "E 15mm F1.4 G")
    private val A7M3 = Kit("ILCE-7M3", "Sonnar T* FE 55mm F1.8 ZA"); private val A7SM3 = Kit("ILCE-7SM3", "FE 24mm F2.8 G"); private val A6700 = Kit("ILCE-6700", "E 15mm F1.4 G"); private val FX3 = Kit("ILME-FX3", "FE 24-70mm F2.8 GM II")
    private val A7M4T = Kit("ILCE-7M4", "FE 70-200mm F2.8 GM OSS II"); private val FX6 = Kit("ILME-FX6V", "FE 70-200mm F2.8 GM OSS II"); private val FX9 = Kit("PXW-FX9", "FE C 16-35mm T3.1 G")
    private val VENICE2 = Kit("MPC-3628", "FE C 16-35mm T3.1 G"); private val BURANO = Kit("MPC-2610", "FE 50mm F1.4 GM")

    /** Photo and camera for each design; neighbours in the gallery look different. */
    private val PLAN: Map<String, Pair<String, Kit>> = mapOf(
        "gear_pair" to ("lake" to A1M2), "gear_lens" to ("gull" to A7RM5), "gear_master" to ("canyon" to A7M5), "gear_zeiss" to ("ridge" to A7M3), "gear_cinema" to ("bridge" to VENICE2), "gear_alpha" to ("moon" to A7M4T),
        "shot_classic" to ("fisher" to FX30), "shot_mark" to ("sea" to A7M4), "shot_bar" to ("pool" to FX30), "shot_line" to ("dunes" to FX3), "shot_details" to ("canyon" to A1M2), "shot_camera" to ("pier" to FX3), "shot_name" to ("grass" to A7CM2),
        "shot_time" to ("bridge" to FX30), "shot_cinema" to ("ridge" to VENICE2), "shot_format" to ("gull" to FX6), "shot_glass" to ("forest" to A7M4),
        "white_settings" to ("sea" to A7M4), "white_plain" to ("rose" to A1M2), "white_mark" to ("fruit" to A7CM2), "white_line" to ("hikers" to A7SM3),
        "blur_date" to ("grass" to A7M4), "blur_details" to ("pool" to A7M5), "blur_plain" to ("forest" to A7M4),
        "device_viewfinder" to ("boats" to A7M5), "device_below" to ("canyon" to FX30), "device_stand" to ("sea" to A7CM2), "device_right" to ("dunes" to A7RM5), "device_left" to ("rose" to A7M4), "device_both_sides" to ("rock" to A1M2),
        "image_space" to ("boats" to A7M5), "image_centre" to ("pier" to A7M4), "image_gradient" to ("rock" to A7CM2),
        "glass_bar" to ("lake" to A7M4), "glass_travel" to ("dunes" to A7SM3), "glass_minimal" to ("gull" to A7RM5), "glass_three" to ("ridge" to A7M3), "glass_palette" to ("forest" to A7M4),
        "bar_two_lines" to ("lake" to A7M4), "bar_both_sides" to ("fruit" to A7CM2), "bar_one_line" to ("moon" to A7RM5), "bar_mark" to ("tunnel" to A1M2), "bar_on_photo" to ("fisher" to A7M5),
        "side_glass" to ("pier" to A7M4), "side_left" to ("coffee" to A7CM2), "side_classic" to ("tunnel" to A1M2), "side_right" to ("forest" to A7M5), "side_strip" to ("grass" to A7M4),
        "card_classic" to ("boats" to A7M5), "card_mark" to ("rose" to A1M2), "card_settings" to ("sea" to A7M4), "card_row" to ("rock" to A6700),
        "color_classic" to ("pastel" to A7M4), "color_fine" to ("fruit" to A1M2), "color_base" to ("canyon" to A7M5), "color_art" to ("dunes" to A7CM2),
        "ticket_classic" to ("pastel" to A7M4), "ticket_train" to ("pool" to A7M5),
        "light_four" to ("moon" to A7M4), "light_walk" to ("ridge" to A7M4),
        "corner_top_left" to ("dunes" to FX3), "corner_top_right" to ("forest" to A1M2), "corner_bottom_left" to ("bridge" to FX9), "corner_bottom_right" to ("tunnel" to A7CM2),
        "movie_subtitles" to ("fisher" to FX6), "movie_wide" to ("boats" to BURANO),
        "author_card" to ("lake" to A7M4), "author_top" to ("pool" to A7M5), "author_simple" to ("rose" to A7CM2), "author_inside" to ("grass" to A1M2), "author_immersive" to ("coffee" to A7M4),
        "graduation_script" to ("gull" to A7M4T), "graduation_year" to ("forest" to A1M2),
    )

    /** The cameras and lenses that the gallery's examples show, each with whether its back is needed, too. */
    val gear: List<Pair<Gear, Boolean>> by lazy {
        FrameTemplates.all.filter { Control.DEVICE in it.uses || it.showsBack }.flatMap { t ->
            val k = PLAN.getValue(t.id).second; val lens = t.category == Category.GEAR && t.id != "gear_cinema" && t.id != "gear_alpha"; val body = t.category == Category.DEVICE || !lens || t.id == "gear_pair"
            listOfNotNull(GearDatabase.body(k.model).takeIf { body }?.let { it to t.showsBack }, GearDatabase.lensNamed(k.lens).takeIf { lens }?.let { it to false })
        }.groupBy({ it.first }, { it.second }).map { (g, b) -> g to b.any { it } }
    }

    private val pictures = object : LruCache<String, Bitmap>(6) {}
    private val cache = object : LruCache<String, FramePhoto>(8) {}

    private fun picture(context: Context, name: String): Bitmap = pictures.get(name) ?: BitmapFactory.decodeResource(context.resources, SHOTS.getValue(name).id, BitmapFactory.Options().apply { inScaled = false }).also { pictures.put(name, it) }

    /** The example for one design. */
    fun of(context: Context, t: FrameTemplate): FramePhoto = synchronized(cache) {
        cache.get(t.id) ?: run {
            val (name, kit) = PLAN[t.id] ?: ("lake" to A7M4); val s = SHOTS.getValue(name); val b = picture(context, name)
            // The focal length has to be one that the lens has.
            val own = LensName.numbers(kit.lens); val focal = if (own.focal.start > 0) s.focal.coerceIn(own.focal) else s.focal; val aperture = maxOf(s.aperture, own.aperture ?: 0.0)
            val info = PhotoInfo("SONY", kit.model, kit.lens, focal, aperture, s.shutter, s.iso, s.at, 21.0285, 105.8542)
            FramePhoto("$KEY${t.id}", "DSC0${4100 + PLAN.keys.indexOf(t.id) * 7}.JPG", b, b.width, b.height, info, if (Control.AVATAR in t.uses) avatar(context) else null).also { cache.put(t.id, it) }
        }
    }

    private fun avatar(context: Context): Bitmap = picture(context, "gull").let { b -> val a = b.height * 62 / 100; Bitmap.createBitmap(b, (b.width - a) / 2, b.height * 12 / 100, a, a) }
}
