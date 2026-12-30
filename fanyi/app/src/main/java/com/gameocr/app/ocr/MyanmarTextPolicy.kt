package com.gameocr.app.ocr

/** One word returned by the recognizer. [left]..[right] are x positions inside the prepared line image. */
internal data class MyanmarWord(val text: String, val confidence: Float, val left: Int, val right: Int)

/**
 * zlc 全能翻譯: text rules for Burmese screen OCR. Kept free of Android classes for JVM tests.
 *
 * A line is read with the Burmese + English models together. The English model sometimes takes over
 * round Burmese letters ("ဟုတ်တယ်။" -> "0205090511"), so words without any Burmese letter that were
 * read with low confidence are replaced by what the Burmese model alone reads at the same place.
 */
internal object MyanmarTextPolicy {
    /** Real Latin words score 90 or more; digits and letters guessed from Burmese shapes stay below 80. */
    const val TRUSTED_LATIN_CONFIDENCE = 80f
    /** Below this a word without Burmese letters inside a Burmese line is only a misread shape. */
    private const val NOISE_CONFIDENCE = 50f
    private const val MIN_REPLACEMENT_CONFIDENCE = 30f
    private const val TRUSTED_BURMESE_DIGITS = 60f
    private const val MIN_LINE_CONFIDENCE = 45f
    private const val MIN_PURE_CONFIDENCE = 15f

    fun isMyanmar(char: Char): Boolean = char in '\u1000'..'\u109f' || char in '\uaa60'..'\uaa7f'

    fun isHan(char: Char): Boolean = char in '\u3400'..'\u9fff' || char in '\uf900'..'\ufaff'

    fun hasMyanmar(text: String): Boolean = text.any(::isMyanmar)

    private fun isDoubtful(word: MyanmarWord): Boolean =
        !hasMyanmar(word.text) && word.text.length >= 2 && word.confidence < TRUSTED_LATIN_CONFIDENCE

    /** ၁၅၀၀၀ can come back as a confident "99000"; the Burmese model alone keeps the two scripts apart. */
    private fun isPlainNumber(word: MyanmarWord): Boolean =
        word.text.any { it in '0'..'9' } && word.text.none { it.isLetter() || isMyanmar(it) }

    /** [mixed] is a reading of a line by the Burmese + English models. */
    fun needsSecondOpinion(mixed: List<MyanmarWord>): Boolean = mixed.isEmpty() ||
        mixed.any { hasMyanmar(it.text) } && mixed.any { isDoubtful(it) || isPlainNumber(it) }

    /** [burmese] is the reading of the same image by the Burmese model alone. */
    fun merge(mixed: List<MyanmarWord>, burmese: List<MyanmarWord>): List<MyanmarWord> {
        if (mixed.isEmpty()) return burmese
        val used = mutableSetOf<Int>()
        val out = mutableListOf<MyanmarWord>()
        for (word in mixed) {
            val doubtful = isDoubtful(word)
            if (!doubtful && !isPlainNumber(word)) {
                out += word
                continue
            }
            val covered = burmese.indices.filter { index ->
                val other = burmese[index]
                minOf(word.right, other.right) - maxOf(word.left, other.left) >
                    0.5f * (other.right - other.left).coerceAtLeast(1)
            }
            val readable = covered.isNotEmpty() && covered.all { hasMyanmar(burmese[it].text) }
            val confidence = if (covered.isEmpty()) 0.0 else covered.map { burmese[it].confidence }.average()
            val needed = when {
                !doubtful -> TRUSTED_BURMESE_DIGITS
                word.confidence < NOISE_CONFIDENCE -> 0f
                else -> MIN_REPLACEMENT_CONFIDENCE
            }
            when {
                readable && confidence >= needed -> covered.filter(used::add).forEach { out += burmese[it] }
                doubtful && word.confidence < NOISE_CONFIDENCE && !isPlainNumber(word) -> Unit
                else -> out += word
            }
        }
        return out
    }

    /** Mean word confidence weighted by length, 0..100. */
    fun confidence(words: List<MyanmarWord>): Float {
        val letters = words.sumOf { it.text.length }
        return if (letters == 0) 0f
        else (words.sumOf { (it.confidence * it.text.length).toDouble() } / letters).toFloat()
    }

    /** Letters and signs, without the digits ၀-၉ that round shapes and Chinese strokes are mistaken for. */
    private fun isMyanmarLetter(char: Char): Boolean = isMyanmar(char) && char !in '\u1040'..'\u1049' &&
        char !in '\u1090'..'\u1099'

    /**
     * Whether a line really is Burmese. The recognizer also returns something for Chinese lines, icons
     * and clocks: mostly Latin letters and digits, or a few Burmese letters with low confidence. Correct
     * Burmese lines can score as low as 35, so a line made of Burmese letters only needs little confidence.
     */
    fun isBurmeseLine(words: List<MyanmarWord>): Boolean {
        val letters = words.sumOf { word -> word.text.count(::isMyanmarLetter) }
        val total = words.sumOf { word -> word.text.count { it.isLetterOrDigit() || isMyanmar(it) } }
        if (letters < 2 || letters * 10 < total * 3) return false
        val needed = if (letters >= 5 && letters * 10 >= total * 8) MIN_PURE_CONFIDENCE else MIN_LINE_CONFIDENCE
        return confidence(words) >= needed
    }

    private val stopForOther = Regex("(?<=[\\u1000-\\u103f]) ?[#1lI|\\]\\[t](?=\\s|$)")
    private val commaForMark = Regex("(?<=[\\u1000-\\u103f])[!;](?=\\s\\S)")
    private val commaForLetter = Regex("(?<=[\\u1000-\\u103f])[\\u1088\\u1094\\u109e](?=\\s|$)")
    private val stopAtEnd = Regex("(?<=[\\u1000-\\u103f])[\\u1094\\u109e]?[!;#]+$")
    private val genitive = Regex("(?<=[\\u1000-\\u1038])\\u1007\\u1062?\\u103a(?=\\s|$)")
    private val zeroForWa = Regex("(?<=[\\u1000-\\u103f])\\u1040(?=[\\u1000-\\u103f])")
    private val medialAfterAsat = Regex("\\u103a([\\u103b-\\u103e]+)")
    private val edgeNoise = Regex("^[|`\"'\\u201c\\u201d\\u2018\\u2019]+\\s*|\\s*[|`]+$")
    private val spaces = Regex("\\s+")

    /** Fixes the few marks the recognizer keeps confusing: ။ ၊ ၍ ၏. */
    fun clean(text: String): String {
        var out = spaces.replace(text.trim(), " ")
        out = stopAtEnd.replace(out, "\u104b")
        out = commaForLetter.replace(out, "\u104a")
        out = stopForOther.replace(out, "\u104b")
        out = commaForMark.replace(out, "\u104a")
        out = out.replace("\u101b\u103e\u103a", "\u104d")
        out = genitive.replace(out, "\u104f")
        // The digit zero and the letter wa look the same; between letters it is the letter.
        out = zeroForWa.replace(out, "\u101d")
        // ခ်ျ -> ချ်: the medial sign is typed before the asat
        out = medialAfterAsat.replace(out) { it.groupValues[1] + "\u103a" }
        // ဈ and စ + ျ look the same on screen; only the first one is a word translators know.
        out = out.replace("\u1005\u103b", "\u1008")
        out = edgeNoise.replace(out, "")
        return out.trim()
    }

    fun text(words: List<MyanmarWord>): String = clean(words.joinToString(" ") { it.text.trim() })
}
