package com.gameocr.app.ocr

import com.gameocr.app.data.OcrEngineKind
import kotlin.math.roundToInt

/** Detector input sizes that worked best on Burmese test screenshots. */
internal object MyanmarDetectionSizing {
    private const val FULL_SCREEN_SIDE = 1800
    private const val FULL_SCREEN_INPUT = 960

    /** A whole screen is read once; a small region twice, because its letters may be large or small. */
    fun maxSides(width: Int, height: Int): List<Int> {
        val longest = maxOf(width, height)
        if (longest >= FULL_SCREEN_SIDE) return listOf(FULL_SCREEN_INPUT)
        fun side(ratio: Float) = ((longest * ratio / 32f).roundToInt() * 32).coerceAtLeast(64)
        return listOf(side(0.4f), side(0.7f)).distinct()
    }
}

/** Which ML Kit lines are worth keeping on a Burmese screen. */
internal object MyanmarOtherScriptPolicy {
    private const val MIN_CONFIDENCE = 0.5f

    /** ML Kit answers Burmese letters with stray Latin or Chinese ones, so only convincing text stays. */
    fun keep(text: String, confidence: Float, targetLang: String): Boolean {
        if (confidence < MIN_CONFIDENCE) return false
        val han = text.count(MyanmarTextPolicy::isHan)
        if (han >= 2) {
            // Chinese labels need no translation for someone reading Chinese.
            return !targetLang.startsWith("zh", ignoreCase = true)
        }
        val latin = text.count { it in 'a'..'z' || it in 'A'..'Z' }
        val visible = text.count { !it.isWhitespace() }
        return latin >= 3 && latin * 10 >= visible * 7 && Regex("[A-Za-z]{3,}").containsMatchIn(text)
    }

    fun sameLine(burmese: MyanmarBox, other: MyanmarBox): Boolean {
        val x = minOf(burmese.right, other.right) - maxOf(burmese.left, other.left)
        val y = minOf(burmese.bottom, other.bottom) - maxOf(burmese.top, other.top)
        if (x <= 0 || y <= 0) return false
        val area = minOf(burmese.width.toLong() * burmese.height, other.width.toLong() * other.height)
        return x.toLong() * y >= area * 0.3
    }
}

/** Keeps the recognizer in step with the chosen source language, whichever screen it was changed on. */
internal object MyanmarOcrRouting {
    private val mlKitKinds = setOf(
        OcrEngineKind.ML_KIT_AUTO,
        OcrEngineKind.ML_KIT_LATIN,
        OcrEngineKind.ML_KIT_JAPANESE,
        OcrEngineKind.ML_KIT_CHINESE,
        OcrEngineKind.ML_KIT_KOREAN,
        OcrEngineKind.ML_KIT_DEVANAGARI,
    )

    fun isBurmese(sourceLang: String): Boolean =
        sourceLang.trim().replace('_', '-').substringBefore('-').equals("my", ignoreCase = true)

    /**
     * ML Kit cannot read Burmese at all, so a Burmese source always uses the Burmese recognizer unless
     * a cloud or Paddle engine was picked on purpose. A leftover Burmese recognizer steps aside when the
     * source is changed to a language it cannot read.
     */
    fun effectiveKind(kind: OcrEngineKind, sourceLang: String): OcrEngineKind = when {
        kind in mlKitKinds && isBurmese(sourceLang) -> OcrEngineKind.MYANMAR
        kind == OcrEngineKind.MYANMAR && !isBurmese(sourceLang) &&
            !sourceLang.equals("auto", ignoreCase = true) && sourceLang.isNotBlank() -> OcrEngineKind.ML_KIT_AUTO
        else -> kind
    }
}
