package app.scai.ui

import java.io.File
import java.text.Normalizer

/**
 * The rules of docs/localization as code. It reads the glossary and the tables of the writing rules, so changing a
 * word in the documents changes the check. It only reports: a person decides how to write the sentence.
 */
internal class VietnameseRules(docs: File) {

    data class Finding(val rule: String, val text: String, val what: String) {
        override fun toString() = "$rule  “$text”  → $what"
    }

    /** One line of the glossary. */
    private data class Term(val english: Regex, val accepted: List<String>, val name: String, val strict: Boolean)

    private val glossary = File(docs, "vi-VN-glossary.md").readText()
    private val rules = File(docs, "vi-VN-writing-rules.md").readText()

    private val terms: List<Term> = rows(glossary, "term").map { r ->
        val name = r.getValue("term")
        // "Gallery" with a capital is a name; "gallery apps" is not.
        Term(Regex((if (name.first().isUpperCase()) "" else "(?i)") + "(?<![\\p{L}-])${Regex.escape(name)}s?(?![\\p{L}-])"),
            (listOf(r.getValue("preferred_translation")) + list(r.getValue("alternatives"))).map { it.lowercase() }, name, r.getValue("confidence") == "cao")
    }.sortedByDescending { it.name.length } // "file size" before "file"

    /** Word to avoid → what to write instead. */
    private val avoid: Map<Regex, String> =
        (rows(glossary, "term").flatMap { r -> list(r.getValue("avoid")).map { it to "“${r.getValue("preferred_translation")}”" } } +
            rows(rules, "từ cần tránh").map { r -> r.getValue("từ cần tránh") to r.getValue("nên viết") })
            .associate { (word, better) -> Regex("(?i)(?<!\\p{L})${Regex.escape(word)}(?!\\p{L})") to "tránh “$word”, viết $better" }

    /** Names from the camera's menu, accepted only as a whole: "Save Image Size" is one, "save" alone is a word left in English. */
    private val menuNames: List<String> = rows(glossary, "keep").filter { it.getValue("category") == MENU_NAMES }
        .flatMap { list(it.getValue("keep")) }.filter { ' ' in it }.sortedByDescending { it.length }

    /** Words that may stay in English, taken apart ("Focus Peaking" → focus, peaking). */
    private val keep: Set<String> = rows(glossary, "keep").flatMap { r ->
        if (r.getValue("category") == MENU_NAMES) list(r.getValue("keep")).filter { ' ' !in it } else words(r.getValue("keep"))
    }.map { it.lowercase() }.toSet()

    /** (text, rule) pairs that a person has looked at and accepted. */
    val exceptions: Set<Pair<String, String>> = rows(rules, "câu được chấp nhận").map { it.getValue("câu được chấp nhận") to it.getValue("quy tắc") }.toSet()

    /** Codes in the glossary's "sources" column that the glossary does not explain at its end. */
    val unknownSources: Set<String> = run {
        val known = rows(glossary, "Mã").map { it.getValue("Mã") }.toSet()
        (rows(glossary, "term") + rows(glossary, "keep")).flatMap { it.getValue("sources").split(" ") }.filter { it.isNotEmpty() && it !in known }.toSet()
    }

    val termCount get() = terms.size
    val keepCount get() = keep.size + menuNames.size

    private fun withoutMenuNames(text: String) = menuNames.fold(text) { s, name -> s.replace(name, "MENU") }

    /** All findings for one text; [english] is null for texts without an English counterpart. */
    fun check(text: String, english: String?, labels: Set<String> = emptySet()): List<Finding> = buildList {
        fun report(rule: String, what: String) { if ((text to rule) !in exceptions) add(Finding(rule, text, what)) }
        val plain = withoutMenuNames(PLACEHOLDER.replace(text, "7"))

        if (Normalizer.normalize(text, Normalizer.Form.NFC) != text) report("UNICODE", "chữ có dấu phải ở dạng dựng sẵn (NFC)")
        avoid.forEach { (word, better) -> if (word.containsMatchIn(plain)) report("TU-TRANH", better) }
        var open = withoutMenuNames(english.orEmpty())
        for (t in terms) {
            if (!t.english.containsMatchIn(open)) continue
            open = t.english.replace(open, "·")
            if (t.strict && t.accepted.none { plain.lowercase().contains(it) })
                report("THUAT-NGU", "“${t.name}” phải là ${t.accepted.joinToString(" / ") { "“$it”" }}")
        }

        for (word in words(FILE_ENDING.replace(plain, " "))) {
            if (word.lowercase() in keep) continue
            when (val fault = Syllable.fault(word.lowercase())) {
                null -> Unit
                Syllable.TONE_PLACE -> report("KIEU-DAU", "“$word” đặt dấu sai chỗ")
                else -> report("CHINH-TA", "“$word”: $fault")
            }
        }

        if ("  " in text || text != text.trim()) report("DAU-CACH", "thừa dấu cách")
        if (SPACE_BEFORE.containsMatchIn(plain)) report("DAU-CACH", "không để dấu cách trước dấu câu")
        if (NO_SPACE_AFTER.containsMatchIn(plain)) report("DAU-CACH", "thiếu dấu cách sau dấu câu")
        if (Regex("\\d\\s+%").containsMatchIn(plain)) report("PHAN-TRAM", "viết liền “18%”")
        if ("..." in text) report("BA-CHAM", "dùng “…”")
        if (Regex("[\"']").containsMatchIn(APOSTROPHE.replace(text, "")) && "< >" !in text) report("NGOAC-KEP", "dùng “ ”")
        if ("!" in text) report("CHAM-THAN", "không dùng dấu chấm than")
        if (Regex(",[^,.:]{1,30}, (và|hoặc) ").containsMatchIn(plain)) report("PHAY-VA", "bỏ dấu phẩy trước “và/hoặc” cuối danh sách")
        if (english != null && !ABBREVIATION.containsMatchIn(english) && (english.trimEnd().endsWith(".") != text.trimEnd().endsWith("."))) report("DAU-CUOI", "dấu chấm cuối phải giống câu tiếng Anh")
        for (sentence in plain.split(SENTENCE_END)) {
            val n = words(sentence).size
            if (n > MAX_WORDS) report("CAU-DAI", "$n tiếng trong một câu (tối đa $MAX_WORDS)")
        }
        if (english != null) {
            val first = plain.firstOrNull { it.isLetterOrDigit() }; val firstEn = PLACEHOLDER.replace(english, "7").firstOrNull { it.isLetterOrDigit() }
            val name = Regex("^\\p{Lu}{2,}\\b").containsMatchIn(english) // "RAW data …" says nothing about the start of a sentence
            if (first != null && firstEn != null && !name && firstEn.isUpperCase() && first.isLowerCase()) report("VIET-HOA", "viết hoa chữ đầu")
        }
        // A capital in the middle of a sentence: a name kept in English, or the name of a button or screen.
        for (m in CAPITAL.findAll(plain)) {
            val rest = plain.substring(m.range.last)
            val word = Regex("^\\p{L}+").find(rest)!!.value
            if (word.lowercase() in keep || word.all { it.isUpperCase() }) continue
            if (labels.none { rest.startsWith(it) }) report("VIET-HOA", "“$word” viết hoa giữa câu mà không phải tên nút hay màn hình")
        }
    }

    companion object {
        const val MAX_WORDS = 38
        private const val MENU_NAMES = "mục menu"
        private val PLACEHOLDER = Regex("%(?:\\d+\\$)?[ds]|\\{[tv]?\\d\\}")
        private val FILE_ENDING = Regex("(?<![\\p{L}\\p{N}])[._]\\p{L}+")
        private val SPACE_BEFORE = Regex("\\s[,.;:?](?!\\p{L}|\\s*\\d)|\\s…")
        private val NO_SPACE_AFTER = Regex("\\p{L}[,;?]\\p{L}|\\p{Ll}[.:]\\p{Lu}")
        private val APOSTROPHE = Regex("Creators' App")
        private val ABBREVIATION = Regex("\\b(avg|Cont)\\.$")
        private val SENTENCE_END = Regex("(?<=[.?:…])\\s+|\\n")
        private val CAPITAL = Regex("(?<=[\\p{L}\\d,)”%] )\\p{Lu}(?=\\p{L})")

        fun words(text: String): List<String> = Regex("\\p{L}+").findAll(text).map { it.value }.toList()

        private fun list(cell: String) = cell.split(";").map { it.trim() }.filter { it.isNotEmpty() }

        /** The rows of every Markdown table whose first column is called [first]. */
        fun rows(markdown: String, first: String): List<Map<String, String>> {
            val out = ArrayList<Map<String, String>>()
            var head: List<String>? = null
            for (line in markdown.lines()) {
                if (!line.startsWith("|")) { head = null; continue }
                val cells = line.trim().removePrefix("|").removeSuffix("|").split(Regex("(?<!\\\\)\\|")).map { it.trim().replace("\\|", "|") }
                when {
                    head == null -> head = cells
                    cells.all { c -> c.isNotEmpty() && c.all { it == '-' || it == ':' } } -> Unit
                    head.first() == first -> {
                        check(cells.size == head.size) { "bảng sai số cột: $line" }
                        out += head.zip(cells).toMap()
                    }
                }
            }
            check(out.isNotEmpty()) { "không thấy bảng “$first”" }
            return out
        }
    }
}

/** Vietnamese syllables: which letters may stand together, which tones they take, and where the tone mark goes. */
internal object Syllable {
    const val TONE_PLACE = "tone place"

    private const val TONES = "\u0300\u0301\u0303\u0309\u0323"
    private val onsets = listOf("ngh", "ng", "nh", "gh", "gi", "kh", "ph", "th", "tr", "ch", "qu", "b", "c", "d", "đ", "g", "h", "k", "l", "m",
        "n", "p", "r", "s", "t", "v", "x", "")
    private val rimes = ("a ac ach ai am an ang anh ao ap at au ay ăc ăm ăn ăng ăp ăt âc âm ân âng âp ât âu ây e ec em en eng eo ep et ê êch êm " +
        "ên ênh êp êt êu i ia ich iêc iêm iên iêng iêp iêt iêu im in inh ip it iu o oa oac oach oai oam oan oang oanh oao oap oat oay oăc oăm oăn " +
        "oăng oăt oc oe oen oeo oet oi om on ong ooc oong op ot ô ôc ôi ôm ôn ông ôp ôt ơ ơi ơm ơn ơp ơt u ua uân uâng uât uây uc uê uêch uênh ui " +
        "um un ung uơ uôc uôi uôm uôn uông uôt up ut uy uya uych uyên uyêt uynh uyp uyt uyu ư ưa ưc ưi ưm ưn ưng ươc ươi ươm ươn ương ươp ươt ươu " +
        "ưt ưu y yêm yên yêng yêt yêu ych ynh yt").split(" ").toSet()
    private const val VOWELS = "aăâeêioôơuưy"
    private const val MARKED = "ăâêôơ"
    private const val FRONT = "eêiy"

    /** What is wrong with [word] (lower case), or null when it is a possible Vietnamese syllable. */
    fun fault(word: String): String? {
        val letters = ArrayList<Pair<Char, Boolean>>() // letter without tone, carries the tone
        var tone: Char? = null
        for (c in word) {
            val parts = Normalizer.normalize(c.toString(), Normalizer.Form.NFD)
            val t = parts.firstOrNull { it in TONES }
            if (t != null) { if (tone != null) return "hai dấu thanh trong một tiếng"; tone = t }
            letters += Normalizer.normalize(parts.filter { it !in TONES }, Normalizer.Form.NFC).single() to (t != null)
        }
        val bare = letters.joinToString("") { it.first.toString() }
        val splits = onsets.filter { bare.startsWith(it) && bare.removePrefix(it) in rimes }
        if (splits.isEmpty()) return "không phải tiếng Việt, cũng không có trong danh sách giữ nguyên tiếng Anh"
        val fits = splits.filter { onset -> spelling(onset, bare.removePrefix(onset).first()) }
        if (fits.isEmpty()) return "sai quy tắc c/k, g/gh hoặc ng/ngh"
        if (Regex("(c|ch|p|t)$").containsMatchIn(bare) && tone != '\u0301' && tone != '\u0323') return "tiếng tận cùng bằng c, ch, p, t chỉ có thanh sắc hoặc nặng"
        if (tone == null) return null
        val at = letters.indexOfFirst { it.second }
        return if (fits.any { onset -> onset.length + tonePlace(bare.removePrefix(onset)) == at }) null else TONE_PLACE
    }

    private fun spelling(onset: String, next: Char): Boolean = when (onset) {
        "k", "gh", "ngh" -> next in FRONT
        "c", "g", "ng" -> next !in FRONT || (onset == "g" && next == 'i')
        else -> true
    }

    /** Index of the letter that carries the tone, in the older style: hòa, khỏe, thủy. */
    private fun tonePlace(rime: String): Int {
        val vowels = rime.takeWhile { it in VOWELS }
        val marked = vowels.indexOfLast { it in MARKED }
        return when {
            marked >= 0 -> marked
            'ư' in vowels -> vowels.indexOf('ư')
            vowels.length == 1 -> 0
            vowels.length == 3 -> 1
            else -> if (rime.length > vowels.length) 1 else 0
        }
    }
}
