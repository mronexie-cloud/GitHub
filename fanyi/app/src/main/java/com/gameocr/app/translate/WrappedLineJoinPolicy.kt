package com.gameocr.app.translate

/**
 * zlc fork: OCR reads a paragraph line by line, so one sentence often reaches the translator as
 * "...the quick brown\nfox jumps over...". Sentence-level engines (Google, ML Kit) then translate
 * each half on its own and the result reads like nonsense. Before such an engine sees the text,
 * join a line break back into the sentence when the break is clearly only a visual wrap:
 *
 * - Latin-like text: the next line starts in lower case, the line ends with a comma or dash, or
 *   multi-word ALL-CAPS lines run on; a hyphenated word split across lines is glued back together.
 * - Chinese / Japanese / Korean: the line does not end with sentence-final punctuation
 *   (Korean lines are joined with a space, Chinese and Japanese without one).
 * - Burmese: the line does not end with the full stop ။.
 *
 * Breaks after a full stop, question mark, colon and the like are kept, so separate sentences,
 * list items and labels stay separate.
 */
internal object WrappedLineJoinPolicy {
    private val lineBreak = Regex("\\r\\n|[\\r\\n]")

    fun join(text: String): String {
        if ('\n' !in text && '\r' !in text) return text
        val lines = text.split(lineBreak).map(String::trim).filter(String::isNotEmpty)
        if (lines.size <= 1) return lines.firstOrNull() ?: ""
        val out = StringBuilder(text.length)
        out.append(lines.first())
        for (i in 1 until lines.size) {
            val next = lines[i]
            val prevLast = out.codePointBefore(out.length)
            val nextFirst = next.codePointAt(0)
            when {
                // "transla-\ntion" -> "translation"
                prevLast == '-'.code && out.length >= 2 &&
                    Character.isLowerCase(out.codePointBefore(out.length - 1)) &&
                    Character.isLowerCase(nextFirst) -> {
                    out.setLength(out.length - 1)
                    out.append(next)
                }
                // Korean puts spaces between words; Chinese and Japanese do not.
                isCjk(prevLast) && isCjk(nextFirst) && !isSentenceEnd(prevLast) ->
                    if (isHangul(prevLast) || isHangul(nextFirst)) out.append(' ').append(next) else out.append(next)
                isMyanmar(prevLast) && isMyanmar(nextFirst) && prevLast != MYANMAR_FULL_STOP ->
                    out.append(' ').append(next)
                continuesLatin(prevLast, nextFirst, lines[i - 1]) -> out.append(' ').append(next)
                else -> out.append('\n').append(next)
            }
        }
        return out.toString()
    }

    private fun continuesLatin(prevLast: Int, nextFirst: Int, prevLine: String): Boolean {
        if (isCjk(prevLast) || isCjk(nextFirst)) return false
        if (isSentenceEnd(prevLast)) return false
        // The next line starting in lower case is the strongest sign of a wrapped sentence.
        if (Character.isLowerCase(nextFirst)) return true
        return when (prevLast) {
            ','.code, ';'.code, '-'.code, '–'.code, '—'.code, '('.code, '"'.code -> true
            // ALL-CAPS comic or game text: a multi-word line running on into the next one.
            // Single words stacked on top of each other (menus, buttons) stay separate.
            else -> Character.isUpperCase(prevLast) && Character.isUpperCase(nextFirst) &&
                ' ' in prevLine && prevLine.none(Character::isLowerCase)
        }
    }

    private fun isSentenceEnd(codePoint: Int): Boolean = when (codePoint) {
        '.'.code, '!'.code, '?'.code, ':'.code, '…'.code,
        '。'.code, '！'.code, '？'.code, '：'.code, '」'.code, '』'.code, '）'.code,
        '｡'.code, '．'.code -> true
        else -> false
    }

    private const val MYANMAR_FULL_STOP = 0x104B

    private fun isMyanmar(codePoint: Int): Boolean =
        Character.UnicodeScript.of(codePoint) == Character.UnicodeScript.MYANMAR

    private fun isHangul(codePoint: Int): Boolean =
        Character.UnicodeScript.of(codePoint) == Character.UnicodeScript.HANGUL

    private fun isCjk(codePoint: Int): Boolean = when (Character.UnicodeScript.of(codePoint)) {
        Character.UnicodeScript.HAN,
        Character.UnicodeScript.HIRAGANA,
        Character.UnicodeScript.KATAKANA,
        Character.UnicodeScript.HANGUL -> true
        else -> Character.UnicodeBlock.of(codePoint) == Character.UnicodeBlock.CJK_SYMBOLS_AND_PUNCTUATION ||
            Character.UnicodeBlock.of(codePoint) == Character.UnicodeBlock.HALFWIDTH_AND_FULLWIDTH_FORMS
    }
}
