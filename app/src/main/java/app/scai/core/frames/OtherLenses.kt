package app.scai.core.frames

/**
 * One picture on a maker's site. [outline]: where the lens lies in it, when the picture shows more than one or the floor below them.
 * [veil]: its compression has left nearly white pixels around the lens; this plays no part in a picture that is transparent there.
 */
internal class Shot(val address: String, val outline: Outline? = null, val veil: Boolean = false)

/** Points around a lens, x and y in turn, in pixels of a picture of [width] x [height]. [open]: the ground also shows below its foot. */
internal class Outline(val width: Int, val height: Int, val points: IntArray, val open: Boolean)

/**
 * The lenses of other makers that a frame can show on a Sony camera: those of SIGMA, TAMRON and VILTROX for the E-mount, and the cinema
 * lenses of ZEISS and ARRI for the PL mount of VENICE, BURANO and others. The names are the makers' own; names and addresses were read on
 * their sites on 2026-12-27 (docs/PHOTO_FRAMES.md). No picture is part of SCAI: the phone loads it from the maker when the person asks.
 *
 * TAMRON and VILTROX show their lenses with the E-mount. SIGMA does so for its 12, 15 and 50-120 mm; it shows the others with another mount.
 * Of some cinema lenses the makers show only one focal length of the line: [Lens.like] then names the lens that stands in the picture.
 */
internal object OtherLenses {
    private val shots = HashMap<String, List<Shot>>()
    /** The pictures of a lens, one for each colour. */
    fun shots(code: String): List<Shot> = shots[code].orEmpty()

    // ---------------------------------------------------------------- lenses for the E-mount

    /** [code]: line, year and numbers as in the address of the lens' page; [pictures]: their number there, "i" for a second folder. */
    private fun s(code: String, name: String, vararg pictures: String): Lens {
        val line = when (code[0]) { 'a' -> "Art"; 'c' -> "Contemporary"; else -> "Sports" }
        val at = pictures.map { p -> if (p.startsWith("/")) p else "/lenses/${if (p.startsWith("i")) "images/" else ""}${code}_product_img0${p.last()}.png" }
        return lens("SIGMA-$code", "SIGMA $name | $line", LensLine.SIGMA, Maker.SIGMA, at.map { "https://www.sigma-global.com$it" })
    }
    /** [code]: TAMRON's model number, which also stands in the photos. */
    private fun t(code: String, name: String, picture: String = "${code.lowercase()}_main.webp") =
        lens("TAMRON-$code", "TAMRON $name", LensLine.TAMRON, Maker.TAMRON, listOf("https://www.tamron.com/global/consumer/pc_file/file/$picture"))
    private fun v(code: String, name: String, vararg pictures: String) = lens("VILTROX-$code", "VILTROX $name", LensLine.VILTROX, Maker.VILTROX, pictures.map { "https://viltrox.com/cdn/shop/files/$it?width=1000" })
    private fun lens(code: String, label: String, line: LensLine, maker: Maker, at: List<String>): Lens { if (at.isNotEmpty()) shots[code] = at.map { Shot(it, veil = true) }; return Lens(code, label, line, maker) }

    /** SIGMA shows no picture of the three oldest. */
    val sigma: List<Lens> = listOf(
        s("c023_10_18_28", "10-18mm F2.8 DC DN", "4"), s("a019_14_24_28", "14-24mm F2.8 DG DN", "2"), s("c022_16_28_28", "16-28mm F2.8 DG DN", "4"), s("c025_16_300_35_67", "16-300mm F3.5-6.7 DC OS", "3"),
        s("a025_17_40_18", "17-40mm F1.8 DC", "3"), s("c021_18_50_28", "18-50mm F2.8 DC DN", "1"), s("c026_20_60_28_4", "20-60mm F2.8-4 DG", "i3"), s("c025_20_200_35_63", "20-200mm F3.5-6.3 DG", "3"),
        s("a019_24_70_28", "24-70mm F2.8 DG DN", "1"), s("a024_24_70_28_ii", "24-70mm F2.8 DG DN II", "3"), s("a024_28_45_18", "28-45mm F1.8 DG DN", "4"), s("c021_28_70_28", "28-70mm F2.8 DG DN", "i3"),
        s("a024_28_105_28", "28-105mm F2.8 DG DN", "3"), s("c026_50_120_28", "50-120mm F2.8 DC OS", "/lenses/images/05_PPhoto_50_120_28_dc_os_026_Emt_show%20front%20lens_1000px.png"),
        s("s023_60_600_45_63", "60-600mm F4.5-6.3 DG DN OS", "3"), s("s023_70_200_28", "70-200mm F2.8 DG DN OS", "4"), s("c020_100_400_5_63", "100-400mm F5-6.3 DG DN OS", "3"), s("s021_150_600_5_63", "150-600mm F5-6.3 DG DN OS", "3"),
        s("s025_300_600_4", "300-600mm F4 DG OS", "3"), s("c025_12_14", "12mm F1.4 DC", "3"), s("a023_14_14", "14mm F1.4 DG DN", "3"), s("a023_14_14_re", "14mm F1.4 DG", "i1"), s("a017_14_18", "14mm F1.8 DG HSM", "2"),
        s("a024_15_14", "15mm F1.4 DG DN DIAGONAL FISHEYE", "3"), s("c026_15_14", "15mm F1.4 DC", "i3"), s("c017_16_14", "16mm F1.4 DC DN", "1"), s("c023_17_4", "17mm F4 DG DN", "3"), s("c023_17_4_re", "17mm F4 DG", "4", "2"),
        s("a013_19_28", "19mm F2.8 DN"), s("a015_20_14", "20mm F1.4 DG HSM", "2"), s("a022_20_14", "20mm F1.4 DG DN", "3"), s("c022_20_2", "20mm F2 DG DN", "3"), s("c022_20_2_re", "20mm F2 DG", "4", "2"),
        s("c023_23_14", "23mm F1.4 DC DN", "3"), s("a015_24_14", "24mm F1.4 DG HSM", "3"), s("a022_24_14", "24mm F1.4 DG DN", "3"), s("c021_24_2", "24mm F2 DG DN", "3"), s("c021_24_2_re", "24mm F2 DG", "4", "2"),
        s("c021_24_35", "24mm F3.5 DG DN", "3"), s("c021_24_35_re", "24mm F3.5 DG", "i3", "i2"), s("a019_28_14", "28mm F1.4 DG HSM", "2"), s("c016_30_14", "30mm F1.4 DC DN", "1"), s("a013_30_28", "30mm F2.8 DN"),
        s("a019_35_12", "35mm F1.2 DG DN", "2"), s("a025_35_12", "35mm F1.2 DG II", "3"), s("a012_35_14", "35mm F1.4 DG HSM", "3"), s("a021_35_14", "35mm F1.4 DG DN", "3"), s("a026_35_14", "35mm F1.4 DG II", "i3"),
        s("c020_35_2", "35mm F2 DG DN", "3"), s("c020_35_2_re", "35mm F2 DG", "4", "2"), s("a018_40_14", "40mm F1.4 DG HSM", "1"), s("c019_45_28", "45mm F2.8 DG DN", "2"), s("c019_45_28_re", "45mm F2.8 DG", "4", "2"),
        s("a024_50_12", "50mm F1.2 DG DN", "3"), s("a014_50_14", "50mm F1.4 DG HSM", "1"), s("a023_50_14", "50mm F1.4 DG DN", "3"),
        s("c027_50_14", "50mm F1.4 CL DG", "/lenses/images/08_PPhoto_Iseries2026_50mm_f14_CL_black_Lmt_show%20front%20lens_1000px.png",
            "/lenses/images/03_PPhoto_Iseries2026_50mm_f14_CL_silver_Lmt_show%20front%20lens_1000px.png"),
        s("c023_50_2", "50mm F2 DG DN", "3"), s("c023_50_2_re", "50mm F2 DG", "4", "2"), s("c018_56_14", "56mm F1.4 DC DN", "1"), s("a013_60_28", "60mm F2.8 DN"), s("c020_65_2", "65mm F2 DG DN", "3"),
        s("c020_65_2_re", "65mm F2 DG", "4", "2"), s("a018_70_28", "70mm F2.8 DG MACRO", "3"), s("a026_85_12", "85mm F1.2 DG", "i3"), s("a016_85_14", "85mm F1.4 DG HSM", "3"), s("a020_85_14", "85mm F1.4 DG DN", "2"),
        s("c021_90_28", "90mm F2.8 DG DN", "i3"), s("c021_90_28_re", "90mm F2.8 DG", "4", "2"), s("a018_105_14", "105mm F1.4 DG HSM", "3"), s("a020_105_28", "105mm F2.8 DG DN MACRO", "3"), s("a025_135_14", "135mm F1.4 DG", "3"),
        s("a017_135_18", "135mm F1.8 DG HSM", "1"), s("s025_200_2", "200mm F2 DG OS", "3"), s("s024_500_56", "500mm F5.6 DG DN OS", "3"),
    )

    val tamron: List<Lens> = listOf(
        t("B060", "11-20mm F/2.8 Di III-A RXD"), t("A084", "12-20mm F2.8"), t("A064", "16-30mm F/2.8 Di III VXD G2"), t("B091", "16-50mm F2.8 A"), t("A046", "17-28mm F/2.8 Di III RXD"), t("A068", "17-50mm F/4 Di III VXD"),
        t("B070", "17-70mm F/2.8 Di III-A VC RXD"), t("B011", "18-200mm F/3.5-6.3 Di III VC"), t("B061", "18-300mm F/3.5-6.3 Di III-A VC VXD"), t("A062", "20-40mm F/2.8 Di III VXD"), t("A075", "25-200mm F/2.8-5.6 Di III VXD G2"),
        t("A036", "28-75mm F/2.8 Di III RXD"), t("A063", "28-75mm F/2.8 Di III VXD G2"), t("A071", "28-200mm F/2.8-5.6 Di III RXD"), t("A074", "28-300mm F/4-7.1 Di III VC VXD", "a074_main.jpg"),
        t("A078", "35-100mm F/2.8 Di III VXD", "a078s%20main.webp"), t("A058", "35-150mm F/2-2.8 Di III VXD"), t("A069", "50-300mm F/4.5-6.3 Di III VC VXD"), t("A067", "50-400mm F/4.5-6.3 Di III VC VXD"),
        t("A056", "70-180mm F/2.8 Di III VXD"), t("A065", "70-180mm F/2.8 Di III VC VXD G2"), t("A047", "70-300mm F/4.5-6.3 Di III RXD"), t("A057", "150-500mm F/5-6.7 Di III VC VXD"), t("F050", "20mm F/2.8 Di III OSD M1:2"),
        t("F051", "24mm F/2.8 Di III OSD M1:2"), t("F053", "35mm F/2.8 Di III OSD M1:2"), t("F072", "90mm F/2.8 Di III MACRO VXD"),
    )

    /** The last word of each name is the line. Four older lenses are no longer on VILTROX's site; cameras still write their names. */
    val viltrox: List<Lens> = listOf(
        v("AF-9-F28-AIR", "AF 9mm F2.8 Air", "AF_9mm_F2.8_Air_E-front_view2.png"), v("AF-13-F14", "AF 13mm F1.4", "AF_13mm_F1.4_E_3b4a6f9f-2386-454a-be0d-d39c3ac4a875-389948.png"),
        v("AF-14-F40-AIR", "AF 14mm F4.0 Air", "AF_14mm_F4.0_Air_FE-front_view.png"), v("AF-15-F17-AIR", "AF 15mm F1.7 Air", "AF_15mm_F1.7_Air_E-front_view.png"), v("AF-16-F18", "AF 16mm F1.8", "AF16mm_F1.8_FE-444322.png"),
        v("AF-20-F28-AIR", "AF 20mm F2.8 Air", "AF20mm_F2.8_FE-540811.png", "20mm_F2.8_E_white_-front_view_a1e61a38-8a48-4805-8590-a172d3720149-416788.png"), v("MF-20-F18", "MF 20mm F1.8", "MF20mmF1.8FE-560489.jpg"),
        v("MF-20-T20", "MF 20mm T2.0", "FE_-S-20mm-T2.0-FE-418203.png"), v("AF-23-F14", "AF 23mm F1.4"), v("AF-24-F18", "AF 24mm F1.8"), v("AF-25-F17-AIR", "AF 25mm F1.7 Air", "AF25mmF1.7E8.png"),
        v("AF-26-F28-EVO", "AF 26mm F2.8 EVO", "AF_26mm_F2.8_EVO_FE-front_view.png"), v("AF-27-F12-PRO", "AF 27mm F1.2 Pro", "27F1.2E-frontview-338177.png"), v("AF-28-F18", "AF 28mm F1.8", "AF28mm_F1.8_FE-522563.png"),
        v("AF-28-F45", "AF 28mm F4.5", "28mm_F4.5_FE_front_details-new.png"), v("AF-33-F14", "AF 33mm F1.4", "AF33mm_F1.4_E-262479.png"), v("AF-35-F12-LAB", "AF 35mm F1.2 LAB", "AF35mmF1.2FE-Frontview2.png"),
        v("AF-35-F14-PRO", "AF 35mm F1.4 Pro", "AF_35mm_F1.4_Pro_FE-front_view.png"), v("AF-35-F17-AIR", "AF 35mm F1.7 Air", "35mmF1.7Efrontview-318523.png"), v("AF-35-F18", "AF 35mm F1.8"),
        v("AF-35-F18-EVO", "AF 35mm F1.8 EVO", "AF_35mm_F1.8_II_EVO_FE-_front_view.png"), v("AF-40-F12-PRO", "AF 40mm F1.2 Pro", "AF_40mm_F1.2_Pro_E-front_view.png"),
        v("AF-40-F25-AIR", "AF 40mm F2.5 Air", "40mm_F2.5_E__-front_view-176970.png", "40mmF2.5white-2-691935.png"), v("AF-50-F14-PRO", "AF 50mm F1.4 Pro", "AF_50mm_F1.4_Pro_FE-front_view.png"), v("AF-50-F18", "AF 50mm F1.8"),
        v("AF-50-F20-AIR", "AF 50mm F2.0 Air", "AF50mmF2.0AirFE-14.png"), v("AF-55-F18-EVO", "AF 55mm F1.8 EVO", "AF_55mm_F1.8_II_EVO_FE-_front_view.png"), v("AF-56-F12-PRO", "AF 56mm F1.2 Pro", "AF_56mm_F1.2_Pro_E-Front_view2.png"),
        v("AF-56-F14", "AF 56mm F1.4", "AF56mm_F1.4_E-330658.png"),
        v("AF-56-F17-AIR", "AF 56mm F1.7 Air", "56mm_F1.7_APS-C_E_mount_front_view-275193.png", "56mm_F1.7_E_white_-front_view_3bd2960e-22ee-4bba-a83b-16c967b8f2bd-917995.png"),
        v("AF-75-F12-PRO", "AF 75mm F1.2 Pro", "AF_75mm_F1.2_Pro_E.jpg"), v("AF-75-F18-EVO", "AF 75mm F1.8 EVO", "AF75mmF1.8EVOE-frontview.png"), v("AF-85-F14-PRO", "AF 85mm F1.4 Pro", "AF_85mm_F1.4_Pro_FE_-_front_view.png"),
        v("AF-85-F18-II", "AF 85mm F1.8 II", "AF85mm_F1.8_II_FE-762051.png"), v("AF-85-F20-EVO", "AF 85mm F2.0 EVO", "AF_85mm_F2.0_EVO_FE-front_view.png"), v("AF-90-F22-EVO", "AF 90mm F2.2 EVO", "AF90mmF2.2EVOE-frontview.png"),
        v("AF-135-F18-LAB", "AF 135mm F1.8 LAB", "AF135mm_F1.8_LAB_FE-_front_view-426409.png"), v("EPIC-35-T20", "EPIC 35mm T2.0 1.33X", "EPIC_35mm-1.png"), v("EPIC-50-T20", "EPIC 50mm T2.0 1.33X", "EPIC_50mm-1.png"),
        v("EPIC-75-T20", "EPIC 75mm T2.0 1.33X", "EPIC_75mm-1.png"),
    )

    /** ZEISS's own lenses with autofocus or contacts for the E-mount; the ones that ZEISS made with Sony stand among Sony's. */
    val zeissPhoto: List<Lens> = run {
        val folder = "${ZEISS}photography/products/lenses-for-mirrorless-system-cameras/"
        mapOf(
            "BATIS-18" to "batis-2818", "BATIS-25" to "batis-225", "BATIS-40" to "batis-240cf", "BATIS-85" to "batis-1885", "BATIS-135" to "batis-28135", "LOXIA-25" to "loxia-2425", "LOXIA-35" to "loxia-235", "LOXIA-50" to "loxia-250",
            "LOXIA-85" to "loxia-2485", "OTUS-35" to "otus-ml-1435", "OTUS-50" to "otus-ml-1450", "OTUS-85" to "otus-ml-1485",
        ).forEach { (code, at) ->
            val f = "zeiss-$at-lens-slider-01.jpg"
            shots[code] = listOf(Shot("$folder${at.replace(Regex("-\\d.*"), "")}-lenses/lens-slider/$at/$f$RENDITION.1440.1440.file/$f", veil = true))
        }
        // The pictures of the Touit in that series show it for Fujifilm's X-mount. These show it for the E-mount, on a mirror: the outline ends at its foot.
        mapOf(
            "TOUIT-12" to "2812 430,0 1490,0 1490,1400 1166,1418 1160,1424 1116,1435 1071,1440 1027,1443 982,1444 938,1445 894,1444 849,1443 805,1440 760,1435 716,1424 710,1418 430,1400",
            "TOUIT-32" to "1832 430,0 1490,0 1490,1400 1213,1424 1207,1428 1158,1436 1108,1440 1058,1442 1009,1443 960,1443 910,1443 860,1442 811,1440 762,1436 712,1428 706,1424 430,1400",
            "TOUIT-50" to "2850m 430,0 1490,0 1490,1400 1192,1406 1186,1415 1140,1432 1095,1440 1049,1445 1004,1447 958,1448 912,1447 867,1445 821,1440 776,1432 730,1415 724,1406 430,1400",
        ).forEach { (code, s) ->
            val f = "zeiss-touit-${s.substringBefore(' ')}.jpg"
            shots[code] = listOf(Shot("${folder}touit-lenses/models/$f$RENDITION.1024.1024.file/$f", outline("1920x1920 " + s.substringAfter(' '), false), veil = true))
        }
        listOf(
            "BATIS-18" to "Batis 18mm F2.8", "BATIS-25" to "Batis 25mm F2", "BATIS-40" to "Batis 40mm F2 CF", "BATIS-85" to "Batis 85mm F1.8", "BATIS-135" to "Batis 135mm F2.8",
            "LOXIA-21" to "Loxia 21mm F2.8", "LOXIA-25" to "Loxia 25mm F2.4", "LOXIA-35" to "Loxia 35mm F2", "LOXIA-50" to "Loxia 50mm F2", "LOXIA-85" to "Loxia 85mm F2.4",
            "OTUS-35" to "Otus ML 35mm F1.4", "OTUS-50" to "Otus ML 50mm F1.4", "OTUS-85" to "Otus ML 85mm F1.4", "TOUIT-12" to "Touit 12mm F2.8", "TOUIT-32" to "Touit 32mm F1.8", "TOUIT-50" to "Touit 50mm F2.8 Macro",
        ).map { (code, name) -> Lens(code, "ZEISS $name", LensLine.ZEISS, Maker.ZEISS, like = if (code == "LOXIA-21") "LOXIA-25" else null) }
    }

    // ---------------------------------------------------------------- cinema lenses

    private class Size(val text: String, val address: String?, val like: String?)
    private infix fun String.at(address: String) = Size(this, address, null)
    /** The maker shows only [other] of this line, which looks the same but for the numbers on it. */
    private infix fun String.like(other: String) = Size(this, null, other)

    private fun line(name: String, code: String, maker: Maker, line: LensLine, mount: Mount, sizes: Array<out Size>, shot: (String) -> Shot): List<Lens> = sizes.map { s ->
        // "9.5-18/T2.9" is "9_5-18", "35mm T1.5" is "35".
        val c = "$code-${s.text.substringBefore('/').substringBefore("mm").replace('.', '_')}"
        if (s.address != null) shots[c] = listOf(shot(s.address))
        Lens(c, "$name ${s.text}", line, maker, mount, s.like?.let { "$code-$it" })
    }
    private fun arri(name: String, code: String, mount: Mount, vararg sizes: Size) = line(name, "ARRI-$code", Maker.ARRI, LensLine.ARRI, mount, sizes) { Shot("https://www.arri.com/resource/$it") }

    /** ARRI's lenses, with the ones that ARRI made with ZEISS and FUJINON. Signature and Ensō lenses have ARRI's wider LPL mount. */
    val arri: List<Lens> =
        arri("ARRI Signature Prime", "SP", Mount.LPL,
            "12/T1.8" at "image/348760/landscape_ratio16x9/1920/1080/21b849fe060e64d9c1f23ad81edea15e/32CEDC6188B98D963D119131141E28C9/kk-0019183-arri-signature-prime-lens-12-t1-8-f-horizontally.jpg",
            "15/T1.8" at "image/348794/landscape_ratio16x9/1920/1080/3335eb676f69187e77a2fa36a7954a2d/3AFED5E13408121D260BDF98D0CC48DC/kk-0019187-arri-signature-prime-lens-15-t1-8-f-horizontally.jpg",
            "18/T1.8" at "image/348796/landscape_ratio16x9/1920/1080/8216c8d2ddd9caf2c2f176d5a2f88b65/411061563A83F17E8CEDC1A74927A2A5/kk-0019189-arri-signature-prime-lens-18-t1-8-f-horizontally.jpg",
            "21/T1.8" at "image/348802/landscape_ratio16x9/1920/1080/ee157b1e633ffbe159e47c9a15c545d1/9710E638B4D63C88AC43050BB698DF20/kk-0019192-arri-signature-prime-lens-21-t1-8-f-horizontally.jpg",
            "25/T1.8" at "image/348804/landscape_ratio16x9/1920/1080/eebe55eae4e8d37ab28acdf0979cf431/C1A4CDD1D4E70A5EDF6591E07252BA12/kk-0019194-arri-signature-prime-lens-25-t1-8-f-horizontally.jpg",
            "29/T1.8" at "image/348806/landscape_ratio16x9/1920/1080/fca60b12966d5f458542121b65781a28/5057FE6EF7825E82BDB41479296B7AFB/kk-0019197-arri-signature-prime-lens-29-t1-8-f-horizontally.jpg",
            "35/T1.8" at "image/348808/landscape_ratio16x9/1920/1080/458977dad7c3649ed22b83957a4e23f9/0A3D1D4967ECD8C91CCCA6D5877E8EF6/kk-0019099-arri-signature-prime-lens-35-t1-8-f-horizontally.jpg",
            "40/T1.8" at "image/348810/landscape_ratio16x9/1920/1080/79e06d33fa599427553c6f244c9b74d7/E193B1F9A001AA8ACD0E1C2809BDDA0D/kk-0019200-arri-signature-prime-lens-40-t1-8-f-horizontally.jpg",
            "47/T1.8" at "image/348812/landscape_ratio16x9/1920/1080/7c36bbca5b4aefb81e68f7d33b4cb076/95C8213881BC08356EC2FD9B39B5EFD3/kk-0019104-arri-signature-prime-lens-47-t1-8-f-horizontally.jpg",
            "58/T1.8" at "image/348814/landscape_ratio16x9/1920/1080/d62df508807df49cda664cbaa7e26d4b/81A6A596F3E5DB0161D1CFD6A74AD163/kk-0019202-arri-signature-prime-lens-58-t1-8-f-horizontally.jpg",
            "75/T1.8" at "image/348820/landscape_ratio16x9/1920/1080/b81a9e71aee6f0a4614fd7ea1dcb6ae9/580B8EDF3A357D31B15D4F9F88ACAF8E/kk-0019106-arri-signature-prime-lens-75-t1-8-f-horizontally.jpg",
            "95/T1.8" at "image/348822/landscape_ratio16x9/1920/1080/deaacf37d6054f949f2bbf1204e6c5c9/4FDDC4D43A09DB89EAF616E06A625AF6/kk-0019204-arri-signature-prime-lens-95-t1-8-f-horizontally.jpg",
            "125/T1.8" at "image/348824/landscape_ratio16x9/1920/1080/4e45c087604c958c80d1ce330cc7e396/40C4A2BD07B355490DC4C36AFE9F8431/kk-0019108-arri-signature-prime-lens-125-t1-8-f-horizontally.jpg",
            "150/T1.8" at "image/348826/landscape_ratio16x9/1920/1080/ba33f70d347956698107b9cd29a3f23a/3115750F57BE784A686E207D716AFB5E/kk-0019206-arri-signature-prime-lens-150-t1-8-f-horizontally.jpg",
            "200/T2.5" at "image/348830/landscape_ratio16x9/1920/1080/a59aee6c79c03abe52eb57bc62afaba5/2D71796D1E851FC620762AAFCA73AEE7/kk-0019209-arri-signature-prime-lens-200-t2-5-f-horizontally.jpg",
            "280/T2.8" at "image/348832/landscape_ratio16x9/1920/1080/af0629c9ea30017fe33940fa53502e2c/3A621390F5F8C66C3E0F01ED72E5DEB5/kk-0019211-arri-signature-prime-lens-280-t2-8-f-horizontally.jpg"
        ) +
        arri("ARRI Signature Zoom", "SZ", Mount.LPL,
            "16-32/T2.8" at "image/348878/landscape_ratio16x9/1920/1080/565027ab74459c3952144dcbc1bcda92/2D8AAE0741F9C52B94E21EDA9EED0905/kk-0038601-arri-signature-zoom-16-32-t2-8-front.jpg",
            "24-75/T2.8" at "image/348880/landscape_ratio16x9/1920/1080/be39a7c76e25eabcd98e88aa43500910/C63FDEB16350223672C2C01E110671C0/kk-0038603-arri-signature-zoom-24-75-t2-8-front.jpg",
            "45-135/T2.8" at "image/348884/landscape_ratio16x9/1920/1080/784d9425ea155246b3d6ca25262949e0/D27A7F10F2368752B936C4F001EBC2B3/kk-0038605-arri-signature-zoom-45-135-t2-8-front.jpg",
            "65-300/T2.8" at "image/348882/landscape_ratio16x9/1920/1080/47ac56d57f9532821bd08cdc337ab8dd/DFC92A7FAE7C712B29C5E9FBE18722C8/kk-0038607-arri-signature-zoom-65-300-t2-8-front.jpg"
        ) +
        arri("ARRI Ensō Prime", "ENSO", Mount.LPL,
            "10.5/T2.8" at "image/386106/portrait_ratio1x1_48/450/665/96b0213e37032e7ed6d84aa31d37e011/ADA659CD90550760F1EFCABFD5648A09/enso-10-5.png",
            "14/T2.5" at "image/386112/portrait_ratio1x1_48/450/665/a08fb8f5744e57f348ba4dd1dcd54a50/097273C21EFFB612D08458C8702C5AB8/enso-14.png",
            "18/T2.1" at "image/386114/portrait_ratio1x1_48/450/665/7fe828dcfca607e0569c3e83e2a86303/09B40D62F955B05414CBE37FE704EF0E/enso-18.png",
            "21/T2.1" at "image/386116/portrait_ratio1x1_48/450/665/e2528f5980b0296f5598fda77bde69b2/B7C826510884769569697398BECDB78E/enso-21.png",
            "24/T2.1" at "image/386118/portrait_ratio1x1_48/450/665/86ab011810b8ecb830f3ad5f94319082/F36CB7B0D41F9CD4E6738AE2B8887670/enso-24.png",
            "28/T2.1" at "image/386122/portrait_ratio1x1_48/450/665/d213f61bc99cee4e1f219190ca3612b3/82048F042C1C1A9C3DF3A1DE9192DF97/enso-28.png",
            "32/T2.1" at "image/386124/portrait_ratio1x1_48/450/665/f1190bf40abb20da0492b16f94fad9a8/AC6530C218CBDF7E4F7E96FE1D611488/enso-32.png",
            "40/T2.1" at "image/386126/portrait_ratio1x1_48/450/665/fb2b0d985aaab352c9086f6382220699/0E5674486371094CF0D3DC1B7F4C1D56/enso-40.png",
            "47/T2.1" at "image/386128/portrait_ratio1x1_48/450/665/47cb23ecff3a1b5159e42d437fdae3be/1703422F6851E36BFBCB9FECEB6A712D/enso-47.png",
            "58/T2.1" at "image/386130/portrait_ratio1x1_48/450/665/d37d8c49ae5454f367966f576276fa78/7E55DB183C0770605DA09FD833049F0C/enso-58.png",
            "75/T2.1" at "image/386132/portrait_ratio1x1_48/450/665/f0744dec2c7087b2f256949bb6a07203/DAE629B4C1F6D0D56894446CB0166DE9/enso-75.png",
            "105/T2.1" at "image/386154/portrait_ratio1x1_48/450/665/78bb625ee0552a4c24f3da5b3180dd1a/31125088981BFBBDC0F867EA5302603F/enso-105.png",
            "150/T2.5" at "image/386134/portrait_ratio1x1_48/450/665/6e7c606008eac73b5c3efe8ed10f5415/496B6DF382877650C4F48A2B8FAD5BC9/enso-150.png",
            "250/T2.8" at "image/386136/portrait_ratio1x1_48/450/665/d08a5c98b4663135a5c5a0929cde1dbd/7D3CB6E634DA5B96AC804023A1A1ABB5/enso-250.png"
        ) +
        arri("ARRI/ZEISS Master Prime", "MP", Mount.PL,
            "12/T1.3" like "100", "14/T1.3" like "100", "16/T1.3" like "100", "18/T1.3" like "100", "21/T1.3" like "100", "25/T1.3" like "100", "27/T1.3" like "100", "32/T1.3" like "100", "35/T1.3" like "100", "40/T1.3" like "100",
            "50/T1.3" like "100", "65/T1.3" like "100", "75/T1.3" like "100", "100/T1.3" at "blob/33968/d9111f73fd01ce31dc944f281e036c6c/lenses-master-primes-overview-image-data.jpg", "135/T1.3" like "100", "150/T1.3" like "100"
        ) +
        arri("ARRI Master Macro", "MM", Mount.PL,
            "100/T2.0" at "image/34190/landscape_ratio1x0_38/1920/737/6a3752ffcd51d7fb93c320301c18e11a/B86330901D7D621FBCD7086EC7294FB5/lenses-master-macro-100-overview-image.jpg"
        ) +
        arri("ARRI/ZEISS Master Anamorphic", "MA", Mount.PL,
            "28/T1.9" like "135", "35/T1.9" like "135", "40/T1.9" like "135", "50/T1.9" like "135", "60/T1.9" like "135", "75/T1.9" like "135", "100/T1.9" like "135",
            "135/T1.9" at "blob/34204/332ea10ab4f4078e7acd2a1c9544fa45/lenses-master-anamorphics-overview-image-data.jpg", "180/T2.8" like "135"
        ) +
        arri("ARRI/ZEISS Ultra Prime", "UP", Mount.PL,
            "8R/T2.8" at "image/34150/landscape_ratio1x0_38/1920/737/b3747b274da7909b516e98794d94ddfe/84A356B7BA81574A6432BF12EE3E8D4E/lenses-ultra-prime-8r-overview-image.jpg", "12/T2.0" like "100", "14/T1.9" like "100",
            "16/T1.9" like "100", "20/T1.9" like "100", "24/T1.9" like "100", "28/T1.9" like "100", "32/T1.9" like "100", "40/T1.9" like "100", "50/T1.9" like "100", "65/T1.9" like "100", "85/T1.9" like "100",
            "100/T1.9" at "blob/183110/f940fd237c8cbfb4a7d9a381be364c04/lenses-ultra-primes-overview-image-data.jpg", "135/T1.9" like "100", "180/T1.9" like "100"
        ) +
        arri("ARRI/ZEISS LDS Ultra Prime", "LDS", Mount.PL,
            "12/T2.0" like "50", "14/T1.9" like "50", "16/T1.9" like "50", "20/T1.9" like "50", "24/T1.9" like "50", "28/T1.9" like "50", "32/T1.9" like "50", "40/T1.9" like "50",
            "50/T1.9" at "blob/34138/931860d5e18b11f898e81666bd4dc9ee/lenses-lds-ultra-primes-overview-image-data.jpg", "65/T1.9" like "50", "85/T1.9" like "50", "100/T1.9" like "50", "135/T1.9" like "50", "180/T1.9" like "50"
        ) +
        arri("ARRI/FUJINON Alura Zoom", "ALURA", Mount.PL,
            "15.5-45/T2.8" at "blob/34084/a3f999da82127647beeca93378661c17/lenses-alura-lightweight-zoom-overview-image-data.jpg",
            "18-80/T2.6" at "blob/34066/a822edd6af4ed8927ff3d064c474c165/lenses-alura-studio-zoom-overview-image-data.jpg", "30-80/T2.8" like "15_5-45", "45-250/T2.6" like "18-80"
        ) +
        arri("ARRI Ultra Wide Zoom", "UWZ", Mount.PL,
            "9.5-18/T2.9" at "blob/34120/6314ab99b28532fd69689e329bde12b8/lenses-ultra-wide-zoom-overview-image-data.jpg"
        ) +
        arri("ARRI Anamorphic Ultra Wide Zoom", "AUWZ", Mount.PL,
            "19-36/T4.2" at "image/34110/landscape_ratio1x0_38/1920/737/805381e00934f68fe19c632024ecdd1f/A98F41B87E44B8DDD53E6C3B36B373C9/lenses-anamorphic-ultra-wide-zoom-overview-image.jpg"
        )

    /** An address on ZEISS's site: folder and file, size and crop of the rendition, name of the outline. */
    private fun zeiss(name: String, code: String, mount: Mount, vararg sizes: Size) = line(name, "ZEISS-$code", Maker.ZEISS, LensLine.ZEISS, mount, sizes) { a ->
        val (file, size, outline) = a.split(' ') + ""; Shot("$ZEISS$file$RENDITION.$size.file/${file.substringAfterLast('/')}", outlines[outline]?.let { outline(it, outline in OPEN) }, veil = true)
    }
    private const val ZEISS = "https://www.zeiss.com/content/dam/pno/images/"
    private const val RENDITION = "/_jcr_content/renditions/original.image_file"
    /** ZEISS photographed these on their foot or on a stand. */
    private val OPEN = setOf("sp200", "pan40")
    private fun outline(s: String, open: Boolean): Outline {
        val n = s.split(' '); val (w, h) = n[0].split('x').map(String::toInt)
        return Outline(w, h, n.drop(1).flatMap { p -> p.split(',').map(String::toInt) }.toIntArray(), open)
    }

    /** ZEISS shows most cinema lenses in a group or on a mirror: the way around each of them, measured in the picture. */
    private val outlines = mapOf(
        "sp15" to "1920x1440 348,721 372,750 397,774 398,782 404,799 427,839 448,870 477,897 509,918 524,926 564,943 602,961 624,982 649,1000 687,1020 729,1035 747,1039 774,1042 797,1049 884,1089 905,1098 953,1121 1012,1147 1042,1158 1074,1173 1094,1180 1116,1185 1164,1186 1184,1191 1211,1194 1223,1194 1255,1190 1276,1185 1327,1168 1379,1137 1392,1123 1432,1088 1453,1065 1455,1041 1491,995 1510,966 1538,919 1920,923 1920,0 0,0 0,720",
        "sp21" to "1920x1440 384,721 402,768 418,794 438,820 465,848 486,862 504,870 526,900 549,925 571,942 606,964 659,987 694,998 743,1020 755,1028 774,1047 794,1061 817,1074 860,1091 884,1097 904,1101 936,1103 979,1118 1043,1148 1085,1165 1112,1173 1139,1177 1163,1177 1193,1174 1245,1163 1297,1147 1306,1142 1329,1133 1353,1121 1386,1101 1413,1080 1451,1045 1460,1028 1460,1009 1497,956 1518,922 1541,878 1564,826 1920,827 1920,0 0,0 0,720",
        "sp200" to "1920x1440 216,880 220,929 225,948 230,963 284,964 294,965 296,975 301,985 763,987 777,984 798,979 800,986 1039,987 1043,987 1044,995 1048,1003 1081,1004 1093,1002 1096,994 1102,986 1220,987 1220,1032 1225,1037 1231,1040 1327,1041 1340,1040 1350,1030 1384,965 1395,939 1398,936 1430,917 1439,903 1455,898 1464,886 1472,889 1477,896 1483,900 1496,904 1511,895 1520,880 1920,880 1920,0 0,0 0,880",
        "spr18" to "1920x1280 139,958 139,990 140,993 145,996 149,1002 162,1005 178,1007 234,1010 294,1007 310,1005 321,1001 329,992 330,958 494,958 494,250 0,250 0,958",
        "spr35" to "3000x1688 507,1412 509,1435 514,1443 519,1450 544,1461 574,1469 604,1471 634,1468 655,1462 676,1452 687,1450 690,1444 693,1420 695,1411 713,1402 717,1399 718,1395 721,1390 727,1388 745,1379 758,1366 766,1356 770,1344 772,1325 786,1296 789,1286 791,1265 792,1211 795,1199 797,1186 801,1170 801,1148 796,1130 795,1124 797,1040 795,1029 791,1019 783,1011 777,1007 768,983 747,966 713,955 660,946 604,943 568,944 524,950 485,960 452,974 438,991 434,1002 434,1008 432,1017 424,1026 412,1045 411,1122 405,1143 403,1160 404,1170 409,1184 411,1193 412,1222 415,1234 412,1252 413,1280 429,1322 431,1330 430,1340 439,1360 459,1378 483,1393 486,1401 507,1411",
        "spr40" to "1920x1280 628,958 628,991 638,1002 648,1006 668,1009 731,1011 779,1009 800,1006 811,1002 820,992 820,958 964,958 964,250 494,250 494,958",
        "spr65u" to "3000x1688 1784,1392 1785,1418 1790,1427 1798,1438 1824,1453 1855,1460 1880,1461 1902,1460 1922,1456 1940,1450 1963,1436 1968,1427 1971,1417 1973,1392 1991,1385 1994,1382 1999,1373 2013,1365 2021,1358 2040,1332 2048,1325 2052,1317 2049,1305 2059,1292 2068,1273 2070,1211 2068,1196 2078,1164 2079,1152 2078,1134 2073,1120 2072,1114 2074,1032 2071,1016 2063,1006 2053,1003 2050,991 2051,983 2046,974 2038,964 2023,954 2009,947 1986,940 1948,931 1910,927 1880,926 1830,929 1802,933 1780,938 1739,953 1726,963 1717,971 1710,987 1712,1005 1706,1013 1699,1018 1692,1024 1688,1032 1689,1112 1688,1118 1681,1137 1682,1160 1690,1182 1691,1211 1693,1226 1690,1244 1692,1277 1709,1317 1708,1332 1713,1344 1721,1356 1741,1371 1762,1382 1764,1393 1780,1399 1785,1391",
        "spr100" to "3000x1688 2446,1217 2449,1229 2450,1239 2460,1257 2482,1272 2512,1281 2542,1284 2572,1282 2603,1273 2625,1259 2636,1240 2636,1216 2641,1212 2651,1209 2659,1203 2663,1195 2682,1184 2704,1165 2715,1143 2711,1134 2712,1128 2723,1115 2730,1098 2732,1092 2734,1062 2735,1032 2733,1019 2743,987 2745,977 2745,967 2744,957 2739,943 2738,937 2740,857 2738,842 2737,838 2723,833 2717,828 2715,811 2710,799 2690,783 2656,769 2612,760 2588,757 2552,756 2518,757 2470,762 2442,768 2421,775 2404,783 2384,798 2377,814 2376,824 2377,833 2376,837 2358,861 2355,866 2354,934 2346,967 2347,981 2354,1010 2355,1033 2358,1048 2355,1064 2357,1094 2358,1103 2374,1142 2374,1157 2383,1173 2388,1181 2402,1190 2426,1204 2429,1215 2444,1221 2446,1216",
        "spr135" to "1920x1280 1601,958 1602,991 1611,1002 1623,1006 1649,1009 1697,1011 1752,1009 1769,1006 1778,1000 1784,1000 1793,992 1793,958 1920,958 1920,250 1442,250 1442,958",
        "szr1530" to "1920x1440 187,732 197,776 211,825 227,867 256,932 274,966 305,1016 337,1055 359,1081 382,1100 413,1125 442,1140 465,1150 493,1154 533,1155 553,1160 569,1162 589,1162 610,1159 641,1150 701,1124 767,1104 779,1102 801,1101 822,1098 850,1089 877,1078 897,1073 952,1036 1006,1016 1030,1004 1045,994 1064,978 1137,931 1185,915 1218,911 1243,904 1255,893 1292,875 1308,866 1370,844 1405,827 1429,808 1456,777 1461,774 1476,774 1482,771 1512,743 1549,722 1573,696 1588,677 1601,651 1614,619 1625,560 1920,560 1920,0 0,0 0,732",
        "szr2880" to "1920x1440 235,733 245,774 254,784 257,794 258,800 256,808 268,845 291,897 314,940 337,977 367,1018 387,1041 402,1055 413,1058 433,1074 476,1099 483,1111 487,1112 515,1119 553,1123 595,1131 614,1129 628,1126 649,1118 701,1090 785,1071 807,1070 832,1067 845,1063 868,1054 887,1045 896,1043 936,1015 1014,985 1025,980 1111,920 1173,893 1199,890 1229,884 1245,875 1251,870 1262,863 1296,845 1376,816 1407,803 1430,784 1488,726 1506,717 1532,697 1546,679 1562,656 1572,631 1583,599 1588,560 1920,560 1920,0 0,0 0,732",
        "szr70200" to "1920x1440 150,675 163,756 172,794 182,825 195,863 213,906 242,963 269,1006 297,1042 315,1064 348,1093 374,1112 401,1125 421,1132 441,1136 487,1132 509,1137 533,1139 555,1135 587,1125 652,1097 870,1022 902,1021 929,1016 963,1001 972,992 1001,970 1015,957 1068,949 1076,947 1099,937 1118,925 1146,901 1187,876 1206,869 1219,862 1241,853 1274,850 1300,844 1328,831 1365,806 1458,773 1477,760 1488,751 1543,695 1561,686 1581,673 1609,638 1620,617 1630,592 1638,559 1920,560 1920,0 0,0 0,674",
        "aa25" to "1920x1440 447,661 455,714 472,787 479,804 488,814 508,865 534,916 545,933 558,941 578,969 598,992 617,1012 654,1041 660,1052 678,1061 701,1069 711,1081 739,1096 776,1105 792,1106 810,1105 828,1101 859,1088 877,1085 902,1072 962,1057 1030,1056 1061,1047 1074,1041 1081,1032 1102,1016 1124,1006 1135,997 1157,986 1166,985 1181,988 1187,988 1233,975 1252,968 1281,948 1306,923 1312,918 1346,909 1357,903 1368,895 1381,892 1410,874 1427,859 1449,832 1453,822 1451,810 1452,806 1457,801 1462,792 1472,784 1476,778 1487,746 1495,714 1500,660 1920,660 1920,0 0,0 0,660",
        "aa35" to "1920x1440 591,996 602,1014 617,1032 651,1060 671,1073 698,1087 706,1104 713,1112 720,1116 730,1117 743,1122 748,1122 750,1129 751,1153 754,1169 751,1193 779,1211 807,1224 822,1228 856,1239 894,1248 947,1252 1001,1248 1043,1239 1068,1230 1096,1217 1134,1197 1140,1184 1140,1172 1144,1161 1146,1133 1147,1126 1155,1124 1166,1115 1180,1110 1183,1106 1185,1100 1188,1097 1197,1093 1207,1085 1214,1078 1229,1070 1241,1058 1265,1040 1280,1035 1285,1025 1295,1017 1305,1002 1920,1000 1920,0 0,0 0,1000",
        "aa40" to "1920x1440 478,660 482,703 492,749 497,767 506,789 520,819 534,838 556,862 591,888 612,894 654,933 683,953 729,970 763,974 773,977 790,986 811,994 832,1007 848,1012 862,1023 880,1033 897,1041 941,1054 954,1056 977,1057 990,1054 1059,1063 1071,1066 1086,1077 1096,1082 1116,1087 1140,1098 1181,1104 1217,1102 1245,1093 1269,1082 1282,1074 1305,1068 1318,1070 1329,1066 1361,1046 1390,1020 1413,995 1432,971 1455,935 1481,887 1492,863 1503,837 1521,784 1532,741 1537,713 1544,660 1920,660 1920,0 0,0 0,660",
        "cp318" to "1920x1440 665,1082 667,1107 674,1117 686,1130 705,1146 706,1155 734,1165 754,1169 842,1177 904,1178 1004,1178 1068,1177 1150,1169 1170,1165 1207,1150 1209,1141 1236,1115 1242,1105 1245,1097 1245,1072 1920,1072 1920,0 0,0 0,1082",
        "cp3135" to "1920x1440 757,1120 757,1157 770,1173 786,1185 795,1194 877,1202 954,1204 1026,1204 1080,1200 1139,1193 1148,1183 1162,1171 1170,1162 1175,1153 1175,1120 1920,1120 1920,0 0,0 0,1120",
        "cz1530" to "1920x1440 0,0 1919,0 1919,985 922,985 922,999 796,999 796,985 0,985",
        "cz2880" to "1920x1440 0,0 1919,0 1919,1027 0,1027",
        "cz70200" to "1921x1440 0,0 1919,0 1919,975 0,975",
        "lwz3" to "1920x1440 88,934 94,987 100,1002 108,1011 172,1011 181,1010 201,986 211,978 219,974 374,975 385,973 391,968 399,964 504,965 520,964 580,966 653,965 658,945 663,940 677,931 719,911 732,901 749,892 767,886 793,886 795,919 810,921 810,943 813,952 834,956 862,958 888,955 904,951 905,927 907,920 925,918 924,895 926,886 1139,887 1207,886 1219,884 1236,887 1278,887 1289,885 1291,878 1296,872 1320,873 1386,873 1399,869 1412,874 1420,880 1426,882 1472,882 1483,879 1492,870 1538,870 1550,869 1555,867 1564,856 1572,850 1579,851 1587,855 1602,855 1613,850 1619,850 1623,844 1628,840 1756,841 1767,836 1772,836 1776,833 1789,829 1920,828 1920,0 0,0 0,934",
        "hor40" to "1440x1080 168,730 174,762 179,766 222,766 230,771 304,772 304,799 319,807 346,809 375,807 388,799 389,772 564,771 581,773 975,773 988,771 1022,771 1034,751 1040,740 1044,730 1440,730 1440,0 0,0 0,730",
        "hor50" to "1440x1080 169,730 176,762 222,763 230,767 304,768 304,796 319,804 346,806 375,804 388,796 389,768 572,768 575,770 985,770 988,768 1023,767 1035,747 1042,730 1440,730 1440,0 0,0 0,730",
        "hor75" to "1440x1080 397,760 406,778 417,795 446,795 465,797 857,797 876,795 1044,795 1050,796 1051,821 1065,831 1093,832 1121,831 1135,823 1136,796 1211,794 1214,790 1263,790 1271,760 1440,760 1440,0 0,0 0,760",
        "pan35" to "1919x1439 823,1115 824,1125 828,1137 838,1152 862,1168 891,1181 920,1187 950,1189 980,1187 1011,1182 1029,1176 1046,1167 1069,1147 1081,1130 1082,1115 1082,1104 1101,1084 1110,1079 1113,1074 1115,1060 1138,1045 1161,1025 1178,1000 1184,980 1185,964 1181,942 1182,924 1186,904 1187,858 1186,850 1188,842 1194,835 1196,832 1199,805 1196,775 1198,753 1195,738 1201,650 1202,606 1201,600 1197,590 1198,560 1196,549 1191,539 1177,531 1173,527 1170,518 1172,495 1166,484 1166,476 1148,458 1119,446 1070,434 1030,428 998,425 960,424 914,425 882,427 830,436 803,444 793,450 782,454 757,470 749,481 746,488 749,504 749,524 734,534 720,551 717,564 716,575 719,708 717,716 710,730 714,746 710,766 711,772 716,785 718,799 721,830 726,852 722,872 723,902 728,936 723,959 722,970 725,984 731,999 753,1027 790,1053 792,1057 792,1068 794,1080 800,1090 807,1097 820,1108 823,1115",
        "pan40" to "1440x1080 217,773 269,775 279,797 285,809 290,814 610,813 620,827 652,827 657,813 759,813 759,855 763,857 839,857 849,857 868,850 879,842 899,800 953,800 958,813 966,815 980,813 1000,791 1024,769 1440,770 1440,0 0,0 0,770",
    )

    /** CP.3 and CZ.2 also come with the E-mount, Nano Primes only with it (and others for mirrorless cameras). Horizon and Panoptes have the LPL mount. */
    val zeissCine: List<Lens> =
        zeiss("ZEISS Supreme Prime", "SP", Mount.PL,
            "15mm T1.8" at "cinematography/products/supreme-prime-lenses/product-slideshow/zeiss-supreme-prime-lenses-product-01.jpg 1920.1440 sp15", "18mm T1.5" like "15",
            "21mm T1.5" at "cinematography/products/supreme-prime-lenses/product-slideshow/zeiss-supreme-prime-lenses-product-06.jpg 1920.1440 sp21", "25mm T1.5" like "21", "29mm T1.5" like "21", "35mm T1.5" like "21",
            "40mm T1.5" like "21", "50mm T1.5" like "21", "65mm T1.5" like "21", "85mm T1.5" like "21", "100mm T1.5" like "21", "135mm T1.5" like "200", "150mm T1.8" like "200",
            "200mm T2.2" at "cinematography/products/supreme-prime-lenses/product-slideshow/zeiss-supreme-prime-lenses-product-08.jpg 1920.1440 sp200"
        ) +
        zeiss("ZEISS Supreme Prime Radiance", "SPR", Mount.PL,
            "18mm T1.5" at "_home/_content/newsroom/2021/033_zeiss-supreme-prime-radiance/zeiss_supreme_prime_radiance_4-lens.jpg 1920.1280.108,73,2885,1925 spr18", "21mm T1.5" like "35", "25mm T1.5" like "35", "29mm T1.5" like "35",
            "35mm T1.5" at "_home/_content/newsroom/2021/033_zeiss-supreme-prime-radiance/zeiss_supreme_prime_radiance_11-lens.jpg 3000.1688.0,152,3000,1840 spr35",
            "40mm T1.5" at "_home/_content/newsroom/2021/033_zeiss-supreme-prime-radiance/zeiss_supreme_prime_radiance_4-lens.jpg 1920.1280.108,73,2885,1925 spr40", "50mm T1.5" like "35",
            "65mm T1.5" at "_home/_content/newsroom/2021/033_zeiss-supreme-prime-radiance/zeiss_supreme_prime_radiance_11-lens.jpg 3000.1688.0,152,3000,1840 spr65u", "85mm T1.5" like "100",
            "100mm T1.5" at "_home/_content/newsroom/2021/033_zeiss-supreme-prime-radiance/zeiss_supreme_prime_radiance_11-lens.jpg 3000.1688.0,152,3000,1840 spr100",
            "135mm T1.5" at "_home/_content/newsroom/2021/033_zeiss-supreme-prime-radiance/zeiss_supreme_prime_radiance_4-lens.jpg 1920.1280.108,73,2885,1925 spr135"
        ) +
        zeiss("ZEISS Supreme Zoom Radiance", "SZR", Mount.PL,
            "15-30mm T2.9" at "cinematography/products/supreme-zoom-radiance-lenses/product-slideshow/zeiss-supreme-zoom-radiance-lenses-product-02.jpg 1920.1440 szr1530",
            "28-80mm T2.9" at "cinematography/products/supreme-zoom-radiance-lenses/product-slideshow/zeiss-supreme-zoom-radiance-lenses-product-03.jpg 1920.1440 szr2880",
            "70-200mm T2.9" at "cinematography/products/supreme-zoom-radiance-lenses/product-slideshow/zeiss-supreme-zoom-radiance-lenses-product-04.jpg 1920.1440 szr70200"
        ) +
        zeiss("ZEISS Aatma", "AATMA", Mount.PL,
            "18mm T1.5" like "25", "25mm T1.5" at "cinematography/products/aatma-lenses/product/zeiss-aatma-lenses-product-02.jpg 1920.1440 aa25",
            "35mm T1.5" at "cinematography/products/aatma-lenses/product/zeiss-aatma-lenses-product-03.jpg 1920.1440 aa35", "40mm T1.5" at "cinematography/products/aatma-lenses/product/zeiss-aatma-lenses-product-04.jpg 1920.1440 aa40",
            "50mm T1.5" like "40", "65mm T1.5" like "40", "85mm T1.5" like "40", "100mm T1.5" like "40", "135mm T1.5" like "40"
        ) +
        zeiss("ZEISS Compact Prime CP.3", "CP3", Mount.PL,
            "15mm T2.9" like "18", "18mm T2.9" at "cinematography/products/compact-prime-cp-3-lenses/product-slideshow/zeiss-compact-prime-cp-3-lenses-product-01.jpg 1920.1440 cp318", "21mm T2.9" like "18", "25mm T2.1" like "18",
            "28mm T2.1" like "18", "35mm T2.1" like "18", "50mm T2.1" like "18", "85mm T2.1" like "18", "100mm T2.1 CF" like "135",
            "135mm T2.1" at "cinematography/products/compact-prime-cp-3-lenses/product-slideshow/zeiss-compact-prime-cp-3-lenses-product-07.jpg 1920.1440 cp3135"
        ) +
        zeiss("ZEISS Cinema Zoom CZ.2", "CZ2", Mount.PL,
            "15-30mm T2.9" at "cinematography/products/cinema-zoom-lenses/product-slideshow/zeiss-cinema-zoom-lenses-product-01.jpg 1920.1440.915,690,2928,2199 cz1530",
            "28-80mm T2.9" at "cinematography/products/cinema-zoom-lenses/product-slideshow/zeiss-cinema-zoom-lenses-product-02.jpg 1920.1440.924,684,2916,2178 cz2880",
            "70-200mm T2.9" at "cinematography/products/cinema-zoom-lenses/product-slideshow/zeiss-cinema-zoom-lenses-product-03.jpg 1920.1440.651,498,3156,2379 cz70200"
        ) +
        zeiss("ZEISS Lightweight Zoom LWZ.3", "LWZ3", Mount.PL,
            "21-100mm T2.9-3.9" at "cinematography/products/lightweight-zoom-lwz-3/product-slideshow/zeiss-lightweight-zoom-lwz3-product-01.jpg 1920.1440 lwz3"
        ) +
        zeiss("ZEISS Nano Prime", "NANO", Mount.E,
            "18mm T1.5" at "cinematography/_content/nano-prime-lenses/product-images/zeiss-nano-prime-18-mm.png 768.768", "24mm T1.5" at "cinematography/_content/nano-prime-lenses/product-images/zeiss-nano-prime-24-mm.png 768.768",
            "35mm T1.5" at "cinematography/_content/nano-prime-lenses/product-images/zeiss-nano-prime-35-mm.png 768.768", "50mm T1.5" at "cinematography/_content/nano-prime-lenses/product-images/zeiss-nano-prime-50-mm.png 768.768",
            "75mm T1.5" at "cinematography/_content/nano-prime-lenses/product-images/zeiss-nano-prime-75-mm.png 768.768", "100mm T1.5" at "cinematography/_content/nano-prime-lenses/product-images/zeiss-nano-prime-100-mm.png 768.768"
        ) +
        zeiss("ZEISS Horizon Anamorphic", "HORIZON", Mount.LPL,
            "35mm T2.3" like "40", "40mm T2.3" at "cinematography/products/horizon-anamorphic-lenses/product/zeiss_horizon_anamorphic_40mm.jpg 1440.1080 hor40",
            "50mm T2.3" at "cinematography/products/horizon-anamorphic-lenses/product/zeiss_horizon_anamorphic_50mm.jpg 1440.1080 hor50",
            "75mm T2.3" at "cinematography/products/horizon-anamorphic-lenses/product/zeiss_horizon_anamorphic_75mm.jpg 1440.1080 hor75", "100mm T2.3" like "75", "150mm T2.3" like "75", "200mm T2.9" like "75"
        ) +
        zeiss("ZEISS Panoptes 65", "PANOPTES", Mount.LPL,
            "25mm T2.2" like "40", "35mm T2.2" at "cinematography/products/panoptes-65-lenses/product/03_zeiss_panoptes_65_35_55_70mm.jpg 1919.1439.1,0,1920,1439 pan35",
            "40mm T2.2" at "cinematography/products/panoptes-65-lenses/product/02_zeiss_panoptes_65_40mm.jpg 1440.1080 pan40", "45mm T2.2" like "35", "55mm T2.2" like "35", "70mm T2.2" like "35", "90mm T2.2" like "40",
            "110mm T2.2" like "35", "135mm T2.2" like "35", "180mm T2.2" like "40"
        )
}
