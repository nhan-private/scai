package app.scai.ui

import app.scai.core.compat.CameraDatabase
import app.scai.core.compat.Family
import app.scai.core.compat.Generation
import app.scai.core.compat.Support
import app.scai.core.ptp.PtpValue
import app.scai.core.sony.SonyCode
import app.scai.core.sony.SonyFormat
import app.scai.domain.PhotoSection
import app.scai.domain.PhotoSetting
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Everything the app writes on the screen needs Vietnamese: the interface, the messages of the engine, the camera
 * list and the values a Sony camera reports. The checks read the source and the real tables, so a new English
 * text without Vietnamese fails here instead of showing up in the app.
 */
class TranslationCoverageTest {
    private val source = listOf(File("src/main/java/app/scai"), File("app/src/main/java/app/scai")).first { it.isDirectory }

    /** Same in both languages: names, and words printed on the camera. */
    private val same = Regex("Wi-Fi|AndroidX, Jetpack Compose, Media3, Kotlin, Guava|Apache License 2\\.0|SIL Open Font License 1\\.1|Remote Shooting|Remote API|PC Remote|Wi-Fi Remote API|Wi-Fi PC Remote|Bluetooth LE|IP 7|SCAI 7|REC 7+|ISO AUTO|ProRes|All-Intra|" +
        "Interval REC|Rec\\.?709|Hlg|HLG → Rec\\.709|Tiếng Việt|English|Bracket C|Sony|Lv7|Movie 7|Logo|" +
        "Việt Nam|Hà Nội|Lâm Đồng|.*[À-ỹ].*|Poetry of light|Color Walk|Some days are made for walking slowly|The last light of the day|MMMM yyyy|(Vario-)?(Sonnar|Tessar|Planar|Distagon) T\\* .*")

    /** Never shown to people: log, report, file formats, internal names. */
    private val technical = Regex("LUT 7 at .*|SCAI 7 \\(7\\) on .*|SCAI crash report|Unknown start-up error|Controls|LiveView|MonitorPipeline|TransferManager|" +
        "SonyBleRemote|SonyPtpCamera|Connection|MissingPermission|SCAI private|API < 33|Hardware test 7.*|USB / Wi-Fi|MtpNullService|Content-Type|" +
        "No PTP interface|No space left|(Interval|Loop)Recording|Not enough free space on this phone|Saving over 7 is off|Focused|MovieRecording|StillCapturing|SavingPicture|This connection cannot transfer files from the card|" +
        "Sony documentation.*|DeviceInfo lists .*|MTP DeviceInfo .*|The camera answered getAvailableApiList without an API list|NonRealTimeMeta|CreationDate|Remote API live view|Contents Transfer|No\\. |Di III")
    private val technicalFiles = Regex("core/(ptp|log|net|diag)/.*|core/live/LiveViewMetrics.kt|core/camera/(CameraProfile|MediaSupport|ControlSupport).kt|core/sony/(SonyProps|SonyCapabilityDetector).kt|" +
        "core/compat/(CameraDatabase|CompatibilityEvidence|EvidenceImporter|EvidenceClassifier|EvidenceLevel|AdapterDescriptor).kt|core/media/(DecoderSupport|ArwDecoder).kt|" +
        "core/transfer/(TransferDatabase|MediaWriter).kt|core/analysis/(MonitorTools|FrameAnalyzer).kt|core/remoteapi/(RemoteApiClient|Ssdp).kt|core/frames/OtherLenses.kt|ui/(Vi|I18n).kt|ui/icons/Glyph.kt")
    private val logging = Regex("ScaiLog\\.|\\bLog\\.[diwe]|\\blog\\(|\\bevent\\(|\\bappendLine|\\bappend\\(|\\bcheck\\(|\\brequire\\(|\\berror\\(|\\b(guard|report|requireCapability)\\(|capabilityEvidence|IllegalStateException\\(|PtpException\\(|IOException\\(|Exception\\(\"(?!The camera)")

    private fun vietnamese(s: String) = s in Vi.table || s in Vi.values || I18n.value("vi", s) != s

    @Test fun everyTextInTheSourceHasVietnamese() {
        val found = ArrayList<String>(); val missing = ArrayList<String>()
        source.walkTopDown().filter { it.extension == "kt" }.forEach { f ->
            val path = f.relativeTo(source).invariantSeparatorsPath
            if (technicalFiles.matches(path)) return@forEach
            texts(f.readText()).forEach { (line, text) ->
                found += text
                if (!vietnamese(text) && !same.matches(text) && !technical.matches(text)) missing += "$path:$line  $text"
            }
        }
        assertTrue("too few texts found (${found.size}); is the search broken?", found.size > 900)
        assertTrue("No Vietnamese for ${missing.size} texts:\n" + missing.joinToString("\n"), missing.isEmpty())
    }

    /** A word such as "Connection" is also a name in the log. What goes through t(…) is shown to people, so nothing excuses it. */
    @Test fun everyTextGivenToTheTranslatorHasVietnamese() {
        val call = Regex("""\bt\("((?:[^"\\]|\\.)*)"""")
        val texts = source.walkTopDown().filter { it.extension == "kt" }
            .flatMap { f -> call.findAll(f.readText()).map { it.groupValues[1].replace("\\\"", "\"").replace("\\n", "\n").replace("\\$", "$") } }.toSet()
        assertTrue("texts found: ${texts.size}", texts.size > 400)
        report(texts.filter { READS_LIKE_TEXT.containsMatchIn(it) && !same.matches(it) })
    }

    @Test fun everyCameraModelAndFunctionHasVietnamese() {
        val texts = Family.entries.map { it.label } + Generation.entries.map { it.description } + Support.entries.map { it.label } +
            CameraDatabase.models.flatMap { it.notes } +
            (CameraDatabase.models + null).flatMap { CameraDatabase.features(it) }.flatMap { listOf(it.feature, it.via, it.note) } +
            PhotoSetting.entries.map { it.title } + PhotoSection.entries.map { it.title }
        val names = Regex("—|(USB|Wi-Fi|Bluetooth|USB Streaming)(, (USB|Wi-Fi|Bluetooth|USB Streaming))*|Bluetooth LE|USB PC Remote|USB MTP|USB Streaming|Wi-Fi Remote API|Wi-Fi PC Remote|USB / Wi-Fi|HDMI")
        report(texts.filter { it.isNotBlank() && !names.matches(it) })
    }

    @Test fun everyCameraSettingAndValueHasVietnamese() {
        val codes = SonyCode::class.java.declaredFields.filter { it.type == Int::class.javaPrimitiveType }.map { it.isAccessible = true; it.getInt(null) }
        assertTrue("setting codes found: ${codes.size}", codes.size > 100)
        val hidden = codes.filter { it in SonyCode.buttons || it == SonyCode.ObjectInMemory || it == SonyCode.FocusFound || it == SonyCode.MovieRecordingState }
        report((codes - hidden.toSet()).map { SonyCode.name(it) })
        // Every value of the documented tables, asked for the way the camera sends it.
        val numbers = (0L..0x40L) + (0x8000L..0x8400L) + (0x00010001L..0x00010010L) + (0x00020001L..0x00090100L step 1) // exposure programs pack a group and an index
        val values = (codes - hidden.toSet()).flatMap { c -> numbers.take(1200).map { SonyFormat.format(c, PtpValue.Num(it, 6)) } }.toSet()
        val printed = Regex("[^\\p{L}]*|0x[0-9A-F]+|P|P \\([AS]\\)|A|S|M|L|DRO\\+|MF|AF-[SCAD]|DMF|BULB|Bulb|HFR [PASM]|S&Q [PASM]|Interval REC [PASM]|ISO AUTO|ISO.*|AUTO|" +
            "(RAW|JPEG|HEIF)( [+&] (JPEG|HEIF))?( \\(.+\\))?|(JPEG|RAW) only|Light|Standard|Fine|Extra fine|X\\.Fine|DRO Lv\\d|Auto HDR|HDR .+ EV|Multi Frame NR.*|" +
            "[\\d.,×x/+-]+ ?(K|EV|s|mm|%|M|min|fps)?|f/?[\\d.]+|F[\\d.]+|[ABGM]\\d.*|PP\\d+|LUT\\d+|Timelapse|MotionShot|[A-Z]{2}\\d?|Super 35.*|XAVC (S|HS|S-I) (HD|4K|8K)")
        report(values.filter { !printed.matches(it) })
    }

    private fun report(texts: Collection<String>) {
        val missing = texts.filter { !vietnamese(it) }.toSortedSet()
        assertTrue("No Vietnamese for ${missing.size} texts:\n" + missing.joinToString("\n"), missing.isEmpty())
    }

    /**
     * Texts written in Kotlin source that read like words for people: they start with a capital and a small letter.
     * "a" + "b" counts as one text, and every inserted part becomes the sample "7".
     */
    private fun texts(code: String): List<Pair<Int, String>> {
        val out = ArrayList<Pair<Int, String>>()
        // Joining split texts must not change line numbers much; the line is only a hint for the reader.
        val joined = code.replace(Regex("\"[ \\t]*\\+[ \\t]*\\n?[ \\t]*\""), "")
        joined.lines().forEachIndexed { i, raw ->
            val line = raw.trim()
            if (line.startsWith("*") || line.startsWith("//") || line.startsWith("/*") || logging.containsMatchIn(line)) return@forEachIndexed
            literals(line.replace(Regex(" // .*$"), "")).filter { READS_LIKE_TEXT.containsMatchIn(it) }.forEach { out += i + 1 to it }
        }
        return out
    }

    private fun literals(line: String): List<String> {
        val out = ArrayList<String>()
        var i = 0
        while (i < line.length) {
            if (line[i] == '\'' && i + 2 < line.length) { i += if (line[i + 1] == '\\') 4 else 3; continue } // a character such as '"'
            if (line[i] != '"') { i++; continue }
            val sb = StringBuilder(); i++
            while (i < line.length && line[i] != '"') {
                when {
                    line[i] == '\\' && i + 1 < line.length -> { sb.append(when (line[i + 1]) { 'n' -> '\n'; else -> line[i + 1] }); i += 2 }
                    line[i] == '$' && i + 1 < line.length && line[i + 1] == '{' -> {
                        var depth = 0
                        val from = i
                        while (i < line.length) { if (line[i] == '{') depth++; if (line[i] == '}' && --depth == 0) break; i++ }
                        sb.append(if (line.startsWith("\${files(", from)) "7 files" else "7"); i++
                    }
                    line[i] == '$' && i + 1 < line.length && (line[i + 1].isLetter() || line[i + 1] == '_') -> {
                        i++; while (i < line.length && (line[i].isLetterOrDigit() || line[i] == '_')) i++
                        sb.append('7')
                    }
                    else -> { sb.append(line[i]); i++ }
                }
            }
            i++
            out += sb.toString()
        }
        return out
    }

    private companion object { val READS_LIKE_TEXT = Regex("^[A-Z][a-z]|^[A-Z]\\w* [a-z]") }
}
