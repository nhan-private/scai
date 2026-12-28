package app.scai.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Vietnamese of the app follows docs/localization (glossary and writing rules). */
class VietnameseTextTest {

    private val rules = VietnameseRules(File("../docs/localization"))
    /** Names of buttons, screens and values: they keep their capital inside a sentence. */
    private val labels = (Vi.table.values + Vi.values.values).filter { it.length < 40 && !it.endsWith(".") && it.first().isUpperCase() }.toSet()

    private fun report(findings: List<VietnameseRules.Finding>) =
        assertTrue("${findings.size} câu cần xem lại:\n" + findings.joinToString("\n"), findings.isEmpty())

    @Test fun interfaceTexts() = report(Vi.table.toSortedMap().flatMap { (en, vi) -> rules.check(vi, en, labels) })

    @Test fun textsWithChangingParts() = report(Vi.patterns.flatMap { (pattern, vi) -> rules.check(vi, plain(pattern), labels) })

    @Test fun cameraValues() = report(
        Vi.values.toSortedMap().flatMap { (en, vi) -> rules.check(vi, en, labels) } +
            Vi.valuePatterns.flatMap { (pattern, vi) -> rules.check(vi, plain(pattern), labels) })

    @Test fun androidTexts() {
        val file = File("src/main/res/values-vi/strings.xml").readText()
        val texts = Regex("<string name=\"([^\"]+)\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL).findAll(file).map { it.groupValues[2] }.toList()
        assertTrue(texts.size >= 5)
        report(texts.flatMap { rules.check(it.replace("\\'", "'").replace("\\\"", "\""), null, labels) })
    }

    @Test fun oneTranslationPerText() = assertEquals("cùng một câu tiếng Anh, hai cách viết", emptyList<String>(), Vi.conflicts)

    /** Every word in the glossary names where it comes from, and the source registry describes that source. */
    @Test fun glossaryNamesItsSources() {
        assertEquals(emptySet<String>(), rules.unknownSources)
        val registry = File("../docs/localization/sources-registry.md").readText()
        for (code in listOf("S1", "S2", "A1", "C1")) assertTrue(code, "### $code. " in registry)
    }

    /** Everything the rules accept or refuse, so that a mistake in the rules themselves is noticed. */
    @Test fun rulesKnowGoodFromBad() {
        assertTrue(rules.termCount > 60 && rules.keepCount > 120)
        val good = listOf("máy", "ảnh", "nghiêng", "ghép", "quét", "khuỷu", "quý", "giữ", "giết", "gì", "huỳnh", "thủy", "hòa", "khỏe", "xoáy", "ngoài",
            "được", "chuyển", "kết", "thuở", "người", "tuần", "khuya", "quốc", "oái", "yêu", "ống")
        for (w in good) assertNull(w, Syllable.fault(w))
        for (w in listOf("hoà", "khoẻ", "thuỷ", "đuợc", "ngườì")) assertTrue(w, Syllable.fault(w) != null)
        for (w in listOf("nghanh", "cết", "ngiêng", "gê", "kông", "mat", "sãc", "file", "zoom")) assertTrue(w, Syllable.fault(w) != null)

        fun codes(vi: String, en: String? = null) = rules.check(vi, en, labels).map { it.rule }.distinct()
        assertEquals(emptyList<String>(), codes("Đã lưu 3 tệp vào thư viện ảnh"))
        assertEquals(listOf("TU-TRANH"), codes("Đã lưu 3 tập tin"))
        assertEquals(listOf("THUAT-NGU"), codes("Bật thiết bị", "Turn on the phone"))
        assertEquals(listOf("DAU-CACH"), codes("Chọn thư mục , rồi lưu"))
        assertEquals(listOf("PHAN-TRAM"), codes("Xám 18 %"))
        assertEquals(listOf("BA-CHAM"), codes("Đang lưu..."))
        assertEquals(listOf("NGOAC-KEP"), codes("Xóa \"LUT\"?"))
        assertEquals(listOf("CHAM-THAN"), codes("Đã lưu!"))
        assertEquals(listOf("PHAY-VA"), codes("Chép ảnh, video, và LUT"))
        assertEquals(listOf("DAU-CUOI"), codes("Đã lưu.", "Saved"))
        assertEquals(listOf("VIET-HOA"), codes("Đang Lưu tệp Vào máy"))
        assertEquals("a name from the camera menu", emptyList<String>(), codes("Đổi mục Save Image Size sang Original", "Set Save Image Size to Original").minus("THUAT-NGU"))
        assertTrue("one word of it alone", "CHINH-TA" in codes("Đang save ảnh"))
        assertEquals(listOf("UNICODE"), codes("Ta\u0323o album").filter { it == "UNICODE" })
        assertTrue("CAU-DAI" in codes((1..45).joinToString(" ") { "ảnh" }))
    }

    /** A readable English sentence from a pattern: groups become samples, escapes disappear. */
    private fun plain(pattern: Regex): String = pattern.pattern
        .replace(Regex("\\((?:[^()\\\\]|\\\\.)*\\)"), "7").replace("s?", "s").replace(Regex("(?<!\\\\)\\.\\+"), "7.").replace(Regex("\\\\([^d])"), "$1")
}
